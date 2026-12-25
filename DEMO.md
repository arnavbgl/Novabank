# NovaBank demo walkthrough

## Start the demo (one command after building)

```bash
./build.sh    # first time only: builds Angular UI + all 10 microservices, runs tests
./start.sh    # starts everything; Ctrl+C stops it
```

Open **http://localhost:8080** in your browser.

Demo password for every account: **`DemoBank42!`**

| Portal | Email | Who |
| --- | --- | --- |
| Customer | customer@nova.test | Aarav Shah, account 10001, ₹82,550 opening balance after the seeded electricity bill |
| Customer | mira@nova.test | Mira Rao, account 10002 |
| Employee | employee@nova.test | Riya Das |
| Admin | admin@nova.test | Neil Roy |

> Tip: use separate browser windows/profiles (or sign out between roles) so you
> can approve your own requests as employee/admin and see them land as customer.
> Action buttons ask you to click twice to confirm — that is intentional.

## 1. Customer portal (2 minutes)

1. Sign in as **customer@nova.test**. You land on the Customer portal:
   Overview shows the balance, account status and recent activity.
2. **Services → Transfer**: send ₹500 to account **10002**, click Confirm twice.
   The Transactions page shows the entry; Export CSV downloads the statement.
3. **Services → Deposit**: request ₹1,000. It appears under My requests as Pending
   (it needs employee approval — see step 3 below).
4. **Services → Loan**: apply for ₹50,000 with purpose/income details.
5. **Services → Fixed deposit**: invest ₹10,000. My requests shows the maturity
   date and 6.50% p.a. rate; Redeem returns principal plus accrued interest.

## 2. New customer + KYC (2 minutes)

1. Sign out, choose **Open an account**, register with a new email and password.
2. You are taken to the full **KYC Verification** form. Fill it with fictional
   details: name, date of birth (18+), mobile, PAN `ABCDE1234F` (or tick
   Form 60), an identity document (e.g. Aadhaar `123456789012`), current and
   permanent address with a 6-digit PIN code, occupation details, the three
   declaration/consent checkboxes, a typed signature (or signature image) and
   an initial deposit of ₹5,000.
3. Click **Send OTP** for your mobile. This is a simulator — no real SMS is
   sent; the demo code `123456` is shown on screen and is valid for 5 minutes,
   single use. Enter it, upload an identity-proof file (PDF/JPG/PNG, max 5 MB;
   photograph/signature/selfie are optional JPG/PNG) and submit.
   Banking is locked until approval; note ID, PAN and mobile are only ever
   shown masked (`••••9012`), even to staff.
4. Leave this window open — you will approve it as employee next.

## 3. Employee portal (2 minutes)

1. Sign in as **employee@nova.test** in another window. The Employee portal
   shows the customer directory and the Review queue.
2. **Review queue**: approve the new customer's **KYC** (initial deposit is
   credited), approve the **Deposit** from step 1, and **Recommend** the Loan.
   Notice government IDs appear masked (`••••1234`) even to staff.
3. **Overview**: search for a customer, open their profile and statement.
   Employees cannot freeze accounts or see the audit log.

## 4. Admin portal (2 minutes)

1. Sign in as **admin@nova.test**. The Admin portal adds the **Audit log**
   (every action, including failed attempts) and account freeze controls.
2. **Review queue**: give final **Approve** on the recommended Loan — it becomes
   an Offer for the customer to accept.
3. **Overview**: open a customer and try **Freeze account**; their transfers
   will be rejected until you unfreeze. Check the Audit log afterwards.

## 5. Back as customer (1 minute)

1. Return to the new customer window and Refresh: KYC is Verified and the
   initial deposit is in the balance. Transfer some money to 10001.
2. As the first customer, open **My requests**: Accept the loan offer (money is
   disbursed), then Repay part of it with the repayment amount box.

## Ports (for the curious)

Gateway/UI 8080 · identity 8081 · customer 8082 · account 8083 · ledger 8084 ·
payment 8085 · loan 8086 · card 8087 · fixed-deposit 8088 · review 8089.
Each service answers `GET /health` (gateway: `GET /api/health`).
Logs are in `logs/`, databases in `data/` (delete `data/` to reset the demo).
