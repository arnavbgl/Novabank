import { Injectable } from '@angular/core';
import { ActionPayload, BankState, KycOtpResponse } from './models';

/**
 * Shared session/state for the three role portals.
 * A submission reference is generated once per logical action and reused on
 * retry, so a network retry can never double-pay (server is idempotent too).
 */
@Injectable({ providedIn: 'root' })
export class BankStateService {
  state: BankState | null = null;
  token = '';
  busy = false;
  notice = '';
  page = 'Overview';
  private pendingRefs = new Map<string, string>();
  private confirmKey = '';

  get customer(): boolean { return this.state?.me.role === 'Customer'; }
  get admin(): boolean { return this.state?.me.role === 'Admin'; }
  get employee(): boolean { return this.state?.me.role === 'Employee'; }

  async api<T>(path: string, body?: unknown): Promise<T> {
    const response = await fetch('/api/' + path, {
      method: body ? 'POST' : 'GET',
      headers: { Authorization: this.token, 'Content-Type': 'application/json' },
      body: body ? JSON.stringify(body) : undefined,
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) this.fail(path, response.status, data);
    return data as T;
  }

  /**
   * Surface the server's actual error message. Only an authenticated call
   * (token present, not login/register) whose 401 message says the session
   * expired clears state/token: a failed login 401 ("Invalid credentials")
   * and downstream staff-endpoint 401s during state load must show their
   * real message, not a misleading "Session expired".
   */
  private fail(path: string, status: number, data: unknown): never {
    const serverMessage = (data as { message?: string; error?: string })?.message
      || (data as { error?: string })?.error;
    const authEndpoint = path.startsWith('login') || path.startsWith('register');
    if (status === 401 && this.token && !authEndpoint
        && /session expired/i.test(serverMessage ?? '')) {
      this.state = null;
      this.token = '';
      throw new Error('Session expired');
    }
    throw new Error(serverMessage || (status >= 500
      ? 'Unable to complete request. Check the current status.'
      : 'Request denied'));
  }

  /** Multipart POST (KYC application + documents). No JSON content-type:
   *  the browser sets multipart/form-data with the correct boundary. */
  async apiForm<T>(path: string, form: FormData): Promise<T> {
    const response = await fetch('/api/' + path, {
      method: 'POST',
      headers: { Authorization: this.token },
      body: form,
    });
    const data = await response.json().catch(() => ({}));
    if (!response.ok) this.fail(path, response.status, data);
    return data as T;
  }

  /** POST /api/kyc/otp — simulator returns the code as demoCode. */
  async requestKycOtp(channel: 'mobile' | 'email', destination: string): Promise<KycOtpResponse> {
    return this.api<KycOtpResponse>('kyc/otp', { channel, destination });
  }

  /** POST /api/kyc with the "application" JSON part plus document file parts. */
  async submitKyc(form: FormData): Promise<{ message?: string }> {
    return this.apiForm<{ message?: string }>('kyc', form);
  }

  async run(fn: () => Promise<void>): Promise<void> {
    if (this.busy) return;
    this.busy = true;
    this.notice = '';
    try { await fn(); } catch (e) { this.notice = (e as Error).message; }
    finally { this.busy = false; }
  }

  async load(id = 0): Promise<void> {
    this.state = await this.api<BankState>('state?id=' + id);
  }

  /** Two-step inline confirmation instead of browser confirm() dialogs. */
  confirmed(key: string, label: string): boolean {
    if (this.confirmKey === key) { this.confirmKey = ''; return true; }
    this.confirmKey = key;
    this.notice = `Click again to confirm: ${label}`;
    return false;
  }

  private referenceFor(payload: ActionPayload): string {
    const key = [payload.kind, payload.id ?? 0, payload.amount ?? 0, payload.detail ?? ''].join('|');
    let ref = this.pendingRefs.get(key);
    if (!ref) {
      ref = crypto.randomUUID();
      this.pendingRefs.set(key, ref);
    }
    return ref;
  }

  async action(payload: ActionPayload): Promise<void> {
    const key = [payload.kind, payload.id ?? 0, payload.amount ?? 0, payload.detail ?? ''].join('|');
    await this.api('action', { ...payload, ref: payload.ref ?? this.referenceFor(payload) });
    this.pendingRefs.delete(key);
  }

  async submit(kind: string, id = 0, amount = 0, detail = ''): Promise<void> {
    const label = kind + (amount ? ' ₹' + amount : '') + (id ? ' · #' + id : '');
    if (!this.confirmed(kind + id + amount + detail, label)) return;
    await this.run(async () => {
      await this.action({ kind, id, amount, detail });
      await this.load(this.state!.selected.id);
      this.notice = kind + ' completed';
      if (this.customer) {
        this.page = ['Transfer', 'Bill payment'].includes(kind) ? 'Transactions' : 'My requests';
      }
    });
  }

  downloadStatement(): void {
    const quote = (v: unknown) => '"' + String(v ?? '').replace(/"/g, '""') + '"';
    const rows = (this.state?.history ?? []).map(h =>
      [h.ref, h.created, h.src, h.dst, h.amount, h.memo].map(quote).join(','));
    const csv = ['Reference,Date,From,To,INR,Memo', ...rows].join('\n');
    const a = document.createElement('a');
    a.href = URL.createObjectURL(new Blob([csv], { type: 'text/csv' }));
    a.download = 'statement.csv';
    a.click();
    URL.revokeObjectURL(a.href);
  }
}
