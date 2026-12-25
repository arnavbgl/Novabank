import { Component, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { BankStateService } from './bank-state.service';
import { CustomerPortalComponent } from './customer-portal.component';
import { StaffPortalComponent } from './staff-portal.component';

/** Root component: login/register, then routes to the role portal. */
@Component({
  selector: 'nova-root',
  standalone: true,
  imports: [CommonModule, FormsModule, CustomerPortalComponent, StaffPortalComponent],
  template: `
  @if (!bank.state) {
    <main class="login">
      <section class="art"><strong>◈ NovaBank</strong>
        <h1>Everyday banking,<br>in one place.</h1>
        <p>INR &nbsp; / &nbsp; Local banking simulator</p></section>
      <form (ngSubmit)="login()">
        <small>PERSONAL &amp; STAFF BANKING</small>
        <h2>{{register ? 'Open an account' : 'Welcome back'}}</h2>
        @if (register) {
          <label>Full name<input required name="name" [(ngModel)]="name"></label>}
        <label>Email<input name="email" required type="email" [(ngModel)]="email"></label>
        <label>Password<input name="password" required minlength="8" type="password"
          [(ngModel)]="password"></label>
        <button [disabled]="bank.busy">{{register ? 'Create account' : 'Sign in →'}}</button>
        <button type="button" class="soft"
          (click)="register=!register;email='';password='';bank.notice=''">
          {{register ? 'Back to sign in' : 'Open an account'}}</button>
        <p>{{bank.notice}}</p>
        <sub>Demo accounts: customer, mira, employee or admin followed by &#64;nova.test.
             Password is in DEMO.md. Use fictional data only.</sub>
      </form>
    </main>
  } @else if (bank.customer) {
    <customer-portal></customer-portal>
  } @else {
    <staff-portal [admin]="bank.admin"></staff-portal>
  }`,
})
export class PortalComponent {
  register = false;
  email = '';
  password = '';
  name = '';

  bank = inject(BankStateService);

  login(): void {
    void this.bank.run(async () => {
      const result = await this.bank.api<{ token: string }>(
        this.register ? 'register' : 'login',
        { email: this.email, password: this.password, name: this.name });
      this.bank.token = result.token;
      this.password = '';
      await this.bank.load();
      this.bank.page = this.bank.customer
        && this.bank.state!.account?.kyc !== 'Verified'
        ? 'KYC Verification' : 'Overview';
    });
  }
}
