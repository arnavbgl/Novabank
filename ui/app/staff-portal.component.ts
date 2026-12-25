import { Component, Input, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { BankStateService } from './bank-state.service';
import { BankRequest, KycDocumentMeta, Person } from './models';

/**
 * Shared employee/admin portal. Admin additionally sees the audit log and can
 * freeze accounts and give final approval on loans and credit cards.
 */
@Component({
  selector: 'staff-portal',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
  @if (bank.state) {
  <header><strong>◈ NovaBank</strong>
    <span>{{admin ? 'Admin' : 'Employee'}} portal · {{bank.state.me.name}}</span>
    <button (click)="logout()">Sign out</button></header>
  <main>
    <nav>@for (x of pages; track x) {
      <button [class.on]="bank.page===x" (click)="bank.page=x;bank.notice=''">{{x}}</button>}</nav>
    @if (bank.notice) { <p class="alert">{{bank.notice}}</p> }

    @if (bank.page==='Overview') {
      <section><small>DIRECTORY</small>
        <input placeholder="Search name, email or ID" [(ngModel)]="search" name="search">
        <div class="directory">
          @for (x of people; track x.id) {
            <button class="soft" (click)="select(x.id)">{{x.name}} · {{x.id}} · {{x.role}}</button>}
        </div></section>
      <div class="grid">
        <section class="art"><small>{{bank.state.selected.role}} · #{{bank.state.selected.id}}</small>
          <h2>{{bank.state.selected.name}}</h2>{{bank.state.selected.email}}
          @if (bank.state.account) {
            <p>Available balance</p><h1>{{bank.state.balance|currency:'INR'}}</h1>}</section>
        @if (bank.state.account) {
          <section><small>SAVINGS ACCOUNT</small>
            <h2>{{bank.state.account.frozen ? 'Frozen'
                : bank.state.account.kyc==='Verified' ? 'Active' : 'Restricted'}}</h2>
            <p>KYC · {{bank.state.account.kyc}}</p>
            @if (admin) {
              <button (click)="bank.submit('Toggle freeze', bank.state.selected.id)">
                {{bank.state.account.frozen ? 'Unfreeze' : 'Freeze'}} account</button>}
            <button class="soft" (click)="select(bank.state.selected.id)">Refresh</button>
          </section>}
      </div>
      @if (bank.state.history) {
        <section><h2>Recent activity</h2>
          @for (h of bank.state.history.slice(0,5); track h.ref) {
            <article><div>{{h.memo}} · {{(h.src===bank.state.selected.id?h.dst:h.src)||'Bank'}}
              <sub>{{h.created|date:'medium'}} · {{h.ref}}</sub></div>
            <b [class.plus]="h.dst===bank.state.selected.id">
              {{h.dst===bank.state.selected.id?'+':'−'}}{{h.amount|currency:'INR'}}</b></article>
          } @empty { No transactions yet. }
        </section>}
    }

    @if (bank.page==='Review queue' || bank.page==='Requests') {
      <section><h2>{{bank.page}}</h2>
        @for (r of (bank.page==='Review queue' ? bank.state.queue||[] : bank.state.requests);
              track r.source + r.id) {
          <article><div>{{r.kind}} #{{r.id}} · {{r.status}}
            {{r.amount ? (r.amount|currency:'INR') : ''}}
            <sub>Account {{r.owner}} · {{r.detail}}</sub>
            @if (r.kind==='KYC') {
              <sub>Applicant: {{r.first_name}} {{r.last_name}} ·
                {{r.government_id_type}}: {{r.government_id_number}} · {{r.address}}</sub>
              @if (kycSummaryLines(r).length) {
                <div class="kyc-summary">
                  @for (line of kycSummaryLines(r); track line) { <sub>{{line}}</sub> }
                </div>}
              @if (kycDocuments(r).length) {
                <div class="kyc-summary"><sub><strong>Documents:</strong></sub>
                  @for (doc of kycDocuments(r); track $index) {
                    <sub>• {{documentLabel(doc)}}</sub>}
                </div>}}
          </div>
          @if (canReview(r)) {
            <div>
              <button (click)="bank.submit('Approve', r.id, 0, r.kind)">{{approveLabel(r)}}</button>
              <button class="soft" (click)="bank.submit('Reject', r.id, 0, r.kind)">Reject</button>
            </div>}
          </article>
        } @empty { No requests. }
      </section>
    }

    @if (bank.page==='Transactions' && bank.state.history) {
      <section><h2>Statement · #{{bank.state.selected.id}}</h2>
        @for (h of bank.state.history; track h.ref) {
          <article><div>{{h.memo}} · {{(h.src===bank.state.selected.id?h.dst:h.src)||'Bank'}}
            <sub>{{h.created|date:'medium'}} · {{h.ref}}</sub></div>
          <b [class.plus]="h.dst===bank.state.selected.id">
            {{h.dst===bank.state.selected.id?'+':'−'}}{{h.amount|currency:'INR'}}</b></article>
        } @empty { No transactions yet. }
      </section>
    }

    @if (admin && bank.page==='Audit log') {
      <section><h2>Audit log</h2>
        @for (a of bank.state.audit||[]; track a.id) {
          <article>{{a.created|date:'medium'}} · User {{a.actor}} · {{a.operation}}
            · target {{a.target}} · {{a.outcome}}
            @if (a.detail) { <sub>{{a.detail}}</sub> }</article>
        } @empty { No audit events yet. }
      </section>
    }
  </main>}`,
})
export class StaffPortalComponent {
  @Input() admin = false;
  search = '';

  bank = inject(BankStateService);

  get pages(): string[] {
    return ['Overview', 'Review queue', 'Transactions', 'Requests',
      ...(this.admin ? ['Audit log'] : [])];
  }

  get people(): Person[] {
    const q = this.search.toLowerCase();
    return (this.bank.state?.people ?? []).filter(x =>
      [x.id, x.name, x.email, x.role].join(' ').toLowerCase().includes(q));
  }

  canReview(r: BankRequest): boolean {
    if (this.admin) {
      return r.status === 'Recommended' || (r.kind === 'KYC' && r.status === 'Pending')
        || (['Deposit', 'Withdraw', 'Debit card', 'Cheque book', 'Support'].includes(r.kind)
            && r.status === 'Pending');
    }
    return r.status === 'Pending';
  }

  /** Flatten the server-provided KYC summary (object or string) for review.
   *  OTP/secret-like keys are never displayed, even if present. */
  kycSummaryLines(r: BankRequest): string[] {
    const summary = r.kycSummary ?? r.kyc_summary;
    if (!summary) {
      // customer-service returns the summary as flat snake_case fields.
      const flat: [string, unknown][] = [
        ['Date of birth', r.date_of_birth], ['Gender', r.gender],
        ['Father / spouse', r.father_or_spouse_name], ['Mother', r.mother_name],
        ['Marital status', r.marital_status], ['Nationality', r.nationality],
        ['Residential status', r.residential_status],
        ['Mobile', r.mobile], ['Alternate mobile', r.alternate_mobile],
        ['Email', r.email], ['PAN', r.pan_number],
        ['Form 60', r.form60], ['Document issue', r.document_issue_date],
        ['Document expiry', r.document_expiry_date],
        ['City', r.city], ['State', r.state], ['PIN', r.pin_code],
        ['Permanent address', r.permanent_address],
        ['Occupation', r.occupation], ['Employment type', r.employment_type],
        ['Employer', r.employer_name], ['Designation', r.designation],
        ['Annual income', r.annual_income_range],
        ['Source of income', r.source_of_income],
        ['Tax residency', r.tax_residency],
        ['Politically exposed', r.politically_exposed],
        ['Signature name', r.signature_name],
        ['Declaration', [r.declaration_place, r.declaration_date]
          .filter(Boolean).join(' · ')],
      ];
      return flat
        .filter(([, v]) => v !== null && v !== undefined && v !== '')
        .map(([label, v]) => `${label}: ${v === true || v === 1 ? 'Yes'
          : v === false || v === 0 ? 'No' : String(v)}`);
    }
    if (typeof summary === 'string') return summary ? [summary] : [];
    const lines: string[] = [];
    for (const [key, value] of Object.entries(summary)) {
      if (/otp|password|token|secret/i.test(key)) continue;
      if (value === null || value === undefined || value === '') continue;
      const label = key.replace(/([a-z])([A-Z])/g, '$1 $2').replace(/_/g, ' ');
      const text = typeof value === 'object'
        ? Object.entries(value as Record<string, unknown>)
            .filter(([, v]) => v !== null && v !== undefined && v !== '')
            .map(([k2, v]) => `${k2.replace(/([a-z])([A-Z])/g, '$1 $2')}: ${String(v)}`)
            .join(', ')
        : String(value);
      if (text) lines.push(`${label}: ${text}`);
    }
    return lines;
  }

  kycDocuments(r: BankRequest): KycDocumentMeta[] {
    return r.documents ?? r.kycDocuments ?? r.kyc_documents ?? [];
  }

  documentLabel(doc: KycDocumentMeta): string {
    const kind = doc.type ?? doc.kind ?? 'Document';
    const name = doc.fileName ?? doc.filename ?? doc.originalFilename ?? doc.name ?? '';
    const contentType = doc.contentType ?? doc.mimeType ?? '';
    const bytes = doc.sizeBytes ?? doc.size;
    const size = typeof bytes === 'number'
      ? (bytes < 1024 * 1024
          ? `${Math.max(1, Math.round(bytes / 1024))} KB`
          : `${(bytes / (1024 * 1024)).toFixed(1)} MB`)
      : '';
    return [kind, name, contentType, size].filter(Boolean).join(' · ');
  }

  approveLabel(r: BankRequest): string {
    return !this.admin && ['Loan', 'Credit card'].includes(r.kind) ? 'Recommend' : 'Approve';
  }

  select(id: number): void {
    void this.bank.run(async () => {
      await this.bank.load(id);
      this.bank.page = 'Overview';
    });
  }

  logout(): void {
    void this.bank.run(async () => {
      try { await this.bank.api('logout', {}); }
      finally { this.bank.state = null; this.bank.token = ''; }
    });
  }
}
