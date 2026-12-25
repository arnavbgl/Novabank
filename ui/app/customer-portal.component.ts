import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { BankStateService } from './bank-state.service';
import { BankRequest } from './models';
import { KycFormComponent } from './kyc-form.component';

@Component({
  selector: 'customer-portal',
  standalone: true,
  imports: [CommonModule, FormsModule, KycFormComponent],
  template: `
  @if (bank.state) {
  <header><strong>◈ NovaBank</strong><span>Customer portal · {{bank.state.me.name}}</span>
    <button (click)="logout()">Sign out</button></header>
  <main>
    <nav>@for (x of pages; track x) {
      <button [class.on]="bank.page===x" (click)="bank.page=x;bank.notice=''">{{x}}</button>}</nav>
    @if (bank.notice) { <p class="alert">{{bank.notice}}</p> }

    @if (bank.page==='KYC Verification') {
      <section><small>ACCOUNT VERIFICATION</small><h2>Complete your KYC</h2>
      @if (bank.state.account?.kyc==='Pending') {
        <p>Your verification and initial deposit are awaiting employee or admin review.
           Banking services unlock after approval.</p>
        <button class="soft" (click)="refresh()">Refresh status</button>
      } @else {
        <kyc-form></kyc-form>
      }</section>
    }

    @if (bank.page==='Overview') {
      <div class="grid">
        <section class="art"><small>Customer · #{{bank.state.selected.id}}</small>
          <h2>{{bank.state.selected.name}}</h2>{{bank.state.selected.email}}
          <p>Available balance</p><h1>{{bank.state.balance|currency:'INR'}}</h1></section>
        <section><small>SAVINGS ACCOUNT</small>
          <h2>{{bank.state.account?.frozen ? 'Frozen'
              : bank.state.account?.kyc==='Verified' ? 'Active' : 'Restricted'}}</h2>
          <p>KYC · {{bank.state.account?.kyc}}</p>
          @if (bank.state.account?.kyc==='Required') {
            <button (click)="bank.page='KYC Verification'">Complete KYC</button>}
          @if (bank.state.account?.kyc==='Verified') {
            @for (k of operations.slice(0,3); track k) {
              <button (click)="open(k)">{{k}}</button>}}
          <button class="soft" (click)="refresh()">Refresh</button></section>
      </div>
      <section><button style="float:right" class="soft" (click)="bank.downloadStatement()">Export CSV</button>
        <h2>Recent activity</h2>
        @for (h of (bank.state.history||[]).slice(0,5); track h.ref) {
          <article><div>{{h.memo}} · {{(h.src===bank.state.selected.id?h.dst:h.src)||'Bank'}}
            <sub>{{h.created|date:'medium'}} · {{h.ref}}</sub></div>
          <b [class.plus]="h.dst===bank.state.selected.id">
            {{h.dst===bank.state.selected.id?'+':'−'}}{{h.amount|currency:'INR'}}</b></article>
        } @empty { No transactions yet. }
      </section>
    }

    @if (bank.page==='Transactions') {
      <section><button style="float:right" class="soft" (click)="bank.downloadStatement()">Export CSV</button>
        <h2>Statement</h2>
        @for (h of bank.state.history||[]; track h.ref) {
          <article><div>{{h.memo}} · {{(h.src===bank.state.selected.id?h.dst:h.src)||'Bank'}}
            <sub>{{h.created|date:'medium'}} · {{h.ref}}</sub></div>
          <b [class.plus]="h.dst===bank.state.selected.id">
            {{h.dst===bank.state.selected.id?'+':'−'}}{{h.amount|currency:'INR'}}</b></article>
        } @empty { No transactions yet. }
      </section>
    }

    @if (bank.page==='Services') {
      <section><h2>Banking services</h2>
        @for (k of operations; track k) {
          <button [class.soft]="kind!==k" (click)="choose(k)">{{k}}</button>}
        <form (ngSubmit)="bank.submit(kind, recipient||0, amount||0, detail)">
          <h2>{{kind}}</h2>
          @if (kind==='Transfer') {
            <label>Recipient account number<input type="number" required name="to" [(ngModel)]="recipient"></label>}
          @if (operations.slice(0,6).includes(kind)) {
            <label>Amount (₹)<input type="number" min=".01" step=".01" required name="amount" [(ngModel)]="amount"></label>}
          <label>{{kind==='Loan' ? 'Loan type and income'
                  : kind==='Bill payment' ? 'Biller and reference' : 'Details'}}
            <input name="detail" maxlength="250" [(ngModel)]="detail"></label>
          <button [disabled]="bank.busy">Confirm {{kind}}</button>
        </form></section>
    }

    @if (bank.page==='My requests') {
      <section><h2>My requests</h2>
        @for (r of bank.state.requests; track r.source + r.id) {
          <article><div>{{r.kind}} #{{r.id}} · {{r.status}}
            {{r.amount ? (r.amount|currency:'INR') : ''}}
            <sub>{{r.detail}}</sub>
            @if (r.kind==='KYC') {
              <sub>{{r.government_id_type}}: {{r.government_id_number}}</sub>}
          </div>
          @if (buttons[r.status]) {
            @if (r.status==='Outstanding') {
              <input type="number" min=".01" step=".01" placeholder="Repayment ₹"
                [(ngModel)]="repayAmount" [name]="'repay'+r.id" style="width:160px">
            }
            <button (click)="requestAction(r)">{{buttons[r.status]}}</button>}
          </article>
        } @empty { No requests. }
      </section>
    }
  </main>}`,
})
export class CustomerPortalComponent {
  operations = ['Transfer', 'Deposit', 'Withdraw', 'Bill payment', 'Fixed deposit',
    'Loan', 'Debit card', 'Credit card', 'Cheque book', 'Support'];
  buttons: Record<string, string> = {
    Issued: 'Activate', Active: 'Block', Offered: 'Accept',
    Outstanding: 'Repay', Invested: 'Redeem',
  };
  kind = 'Transfer';
  detail = '';
  amount: number | null = null;
  recipient: number | null = null;
  repayAmount: number | null = null;

  bank = inject(BankStateService);

  get pages(): string[] {
    return this.bank.state?.account?.kyc === 'Verified'
      ? ['Overview', 'Transactions', 'Services', 'My requests']
      : ['KYC Verification'];
  }

  choose(k: string): void {
    this.kind = k; this.detail = ''; this.amount = null; this.recipient = null;
  }

  open(k: string): void {
    this.choose(k); this.bank.page = 'Services'; this.bank.notice = '';
  }

  refresh(): void {
    void this.bank.run(async () => { await this.bank.load(); });
  }

  logout(): void {
    void this.bank.run(async () => {
      try { await this.bank.api('logout', {}); }
      finally { this.bank.state = null; this.bank.token = ''; }
    });
  }

  requestAction(r: BankRequest): void {
    const action = this.buttons[r.status];
    const amount = action === 'Repay' ? (this.repayAmount ?? 0) : 0;
    void this.bank.submit(action, r.id, amount, r.kind);
  }
}
