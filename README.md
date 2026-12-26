# NovaBank — professional-grade banking simulator

Built by **Arnav Baghel** · Live demo: https://novabank-arnav.vercel.app · GitHub: https://github.com/arnavbgl/Novabank

NovaBank is a full-stack banking application built as **10 Spring Boot
microservices** with an **Angular + TypeScript** frontend. It simulates the
core workflows of a retail bank — registration, KYC, accounts, transfers,
bill payments, cash deposit/withdrawal approvals, loans, debit/credit cards,
cheque books, fixed deposits, support requests, account freezing and an
audit log — with separate portals for **customers, employees and admins**.

> **Local educational demo only.** Use fictional data. This is not a real
> bank: no real identity checks, cards, money movement, payment rails, OTP/MFA,
> or production compliance controls. Everything binds to loopback.

## Architecture

| Service | Port | Responsibility |
| --- | ---: | --- |
| gateway-service | 8080 | Serves the Angular app, authenticates via identity, aggregates state, routes actions, audits every action |
| identity-service | 8081 | Registration/login (BCrypt), sessions, login rate limiting, user directory |
| customer-service | 8082 | Customer profile and full Indian KYC workflow (OTP verification, document uploads, IDs stored hashed, shown masked) |
| account-service | 8083 | Account status (KYC state, freeze), active-account checks |
| ledger-service | 8084 | Double-entry-style journal, balances, paginated history, idempotent posting |
| payment-service | 8085 | Transfers, bill payments, cash deposit/withdrawal requests |
| loan-service | 8086 | Loan lifecycle: apply → recommend → offer → accept → repay |
| card-service | 8087 | Debit cards, credit cards, cheque books |
| fixed-deposit-service | 8088 | Fixed deposits with term, interest rate and maturity |
| review-service | 8089 | Employee/admin review queue, support requests, audit log |

Each service is a separate Spring Boot application with its own H2 database
file under `data/`. Services talk over REST on loopback with a shared internal
key and actor headers (`X-Actor-Id`, `X-Actor-Role`). The gateway is the only
entry point the browser uses.

Money is `BigDecimal` end to end. Balances are derived from the ledger
journal (account `0` is the simulated bank). Every payment carries a
client-generated reference; posting the same reference twice returns the
original entry instead of double-paying.

## Quick start

Prerequisites: JDK 21, Maven 3.9+, Node 22+.

```bash
./build.sh   # builds the Angular frontend, then all microservices (with tests)
./start.sh   # starts all 10 services; Ctrl+C stops everything
```

Then open <http://localhost:8080>. See **[DEMO.md](DEMO.md)** for the guided
walkthrough with demo credentials for each role.

On Windows, run the build steps manually (`cd ui && npm ci && npm run build`,
then `mvn verify`) and start with `start.bat`.

To reset the demo to a clean state, stop the services and delete `data/`.

## Demo accounts

Seeded only when `NOVA_DEMO=true` (the local default). Password for all:
`DemoBank42!`

| Email | Role | Account |
| --- | --- | ---: |
| customer@nova.test | Customer (Aarav Shah) | 10001 |
| mira@nova.test | Customer (Mira Rao) | 10002 |
| employee@nova.test | Employee (Riya Das) | — |
| admin@nova.test | Admin (Neil Roy) | — |

## KYC

New customers complete a full Indian KYC application (`POST /api/kyc`,
multipart): personal details (18+ date of birth), mobile/email, PAN or a
Form 60 declaration, one identity document (Aadhaar, Passport, Voter ID,
Driving Licence, NREGA Job Card or National Population Register Letter) with
per-type number formats, current and permanent addresses with Indian
state/UT and PIN-code validation, occupation/income details, politically
exposed person flag, declaration/consent/privacy acceptances, typed or
uploaded signature, and the initial deposit. Everything is re-validated
server-side with field-level error messages.

- **Simulator OTP**: `POST /api/kyc/otp` (`{channel, destination}`) returns
  the demo code `123456` in the response — no real SMS/email is sent. Only a
  hash of the code is stored; it expires in 5 minutes, allows 5 attempts and
  is single-use. Mobile OTP is mandatory; email OTP is verified when provided.
- **Documents**: identity proof is required; photograph, PAN card, address
  proof, signature and selfie are optional. Files must be genuine PDF/JPG/PNG
  (photograph/signature/selfie: JPG/PNG only), max 5 MB each, checked by
  extension, content type and magic bytes. They are stored under
  `data/kyc-documents/<ownerId>/` with generated UUID filenames; APIs return
  document metadata only.
- Approval credits the initial deposit via the ledger and marks the account
  Verified; rejection returns it to KYC Required.

## Security notes

- Passwords are BCrypt-hashed; sessions expire after 30 minutes.
- Login is rate-limited per email+IP (5 failures in 10 minutes → 15-minute lockout),
  and unknown users take the same BCrypt path as known users.
- Government ID and PAN numbers are never stored or returned in plain text —
  only a SHA-256 hash and the last four characters; API responses show
  `••••1234`, and mobile numbers are masked to the last four digits too.
- Demo accounts are seeded individually by email, so a partial database still
  gets the employee/admin logins without overwriting existing accounts.
- Internal service-to-service 401s are mapped to 502 at the gateway, so a
  backend wiring problem never looks like the user's session expiring.
- Authorisation is enforced server-side in every service, not just in the UI.
- Transfers are idempotent by client reference; the UI reuses the same
  reference when retrying a submission.
- Every gateway action, including failures, is written to the audit log.
- Security headers (CSP, frame denial, nosniff, no-store on APIs) are set on
  all responses; error responses are structured and never leak internals.
- History/request/queue responses are paginated or capped.

## Development

```bash
mvn verify                 # build + test all services
cd ui && npm ci && npm run build   # type-check and bundle the Angular app
python3 check.py           # smoke-test a running demo (adds fictional data)
```

The Angular build output is written into the gateway's static resources, so
build the UI before packaging the gateway ( `./build.sh` does this in order).

Configuration is via environment variables; see `.env.example`.

## Limitations

Password-only login (no real OTP/MFA/recovery — the KYC OTP is a labelled
simulator with the code shown in the response), in-memory sessions, H2 file
databases, manual cash/support/cheque handling, principal-only loan
repayments, simple-interest fixed deposits, and no external payment rails,
notifications, fraud scoring or regulatory reporting. It is a portfolio-grade
simulator, not production banking software.

## Licence

MIT — see [LICENSE](LICENSE).

## Author

**Arnav Baghel** — https://github.com/arnavbgl
