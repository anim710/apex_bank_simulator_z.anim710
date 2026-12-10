<p align="center">
  <img src="src/main/resources/images/apex-bank-logo-white.jpeg" alt="Apex Bank logo" width="180">
</p>

<h1 align="center">Apex Bank Simulator</h1>

<p align="center">
  A desktop banking app built with <b>Java 17</b>, <b>JavaFX 21</b> and <b>MySQL 8</b>, with optional AI helpers powered by Google Gemini.
</p>

<p align="center">
  <a href="https://github.com/anim710/apex_bank_simulator_z.anim710/actions/workflows/ci.yml">
    <img src="https://github.com/anim710/apex_bank_simulator_z.anim710/actions/workflows/ci.yml/badge.svg" alt="CI status">
  </a>
</p>

Customers open accounts, move money, download statements and apply for loans. An admin manages customers,
approves loans, reviews fraud flags and runs the monthly interest. Every rule a real bank would enforce
(minimum balance, daily limits, overdraft, PIN lockout) is checked in the code and covered by tests.

## Contents

- [Screenshots](#screenshots)
- [Features](#features)
- [Tech stack](#tech-stack)
- [Quick start](#quick-start)
- [Using the app](#using-the-app)
- [AI helpers](#ai-helpers)
- [How it works](#how-it-works)
- [Continuous integration](#continuous-integration)
- [Running the tests](#running-the-tests)
- [Project layout](#project-layout)
- [Troubleshooting](#troubleshooting)

## Screenshots

| Customer dashboard with an AI summary | Admin panel: loan requests |
|---|---|
| ![Customer dashboard with the "Explain my month" AI summary](docs/screenshots/dashboard-ai-summary.png) | ![Admin panel showing the loan requests tab](docs/screenshots/admin-loan-requests.png) |

| AI loan review for the admin | PDF statement with an AI summary |
|---|---|
| ![AI suggestion on a loan request](docs/screenshots/admin-ai-loan-review.png) | ![Exported PDF statement with a summary written by AI](docs/screenshots/pdf-statement.png) |

## Features

**For customers**
- **Sign up and log in:** register with a national ID (NID: 10, 13 or 17 digits) and log in with a PIN. Three wrong PINs lock the login until an admin unlocks it. The PIN can be changed at any time.
- **Accounts:** open Savings, Current or Fixed Deposit accounts, and close an account once its balance is zero.
- **Move money:** deposit, withdraw and transfer. Each account type has its own rules:

  | Account | Rules |
  |---|---|
  | Savings | minimum balance 500, at most 50,000 withdrawn a day, 4% yearly interest |
  | Current | overdraft up to 10,000, with a monthly fee while the balance is negative |
  | Fixed Deposit | no further deposits, 7% yearly interest, 2% penalty for withdrawing before one year |

- **Statements:** filter by date and type, see monthly totals, and export to CSV or PDF.
- **Loans:** apply with a live monthly installment (EMI) preview and pay installments. The dashboard reminds you 3 days before an installment is due, and again when it is overdue.
- **Alerts:** low balance and large withdrawal alerts (Observer pattern).

**For the admin**
- See all customers (and unlock locked logins) and all accounts (freeze or unfreeze them).
- Approve or reject loan requests.
- Review fraud flags, raised automatically for very large or very frequent withdrawals.
- Run the monthly interest and fees, once per month.
- Reverse a transaction. A transfer is undone on both sides, and each transaction can be reversed only once.

**Everywhere**
- Sidebar menu, summary cards, a monthly money in/out chart, coloured amounts and status badges, and a light/dark mode switch.
- PINs are hashed with BCrypt, and database row locks make sure parallel transfers never lose money.

## Tech stack

| Part | Choice |
|---|---|
| Language | Java 17 |
| User interface | JavaFX 21 (FXML screens + CSS) |
| Database | MySQL 8, plain JDBC |
| Build | Maven, through the included wrapper (`mvnw`), so no Maven install is needed |
| PIN hashing | jBCrypt |
| PDF statements | Apache PDFBox |
| AI (optional) | Google Gemini API, called with Java's built-in `HttpClient` and Gson |
| Tests | JUnit 5, Testcontainers (a throwaway MySQL in Docker) |
| CI | GitHub Actions |

## Quick start

**You need:** Java 17 or newer and MySQL 8 (running). Docker Desktop is only needed for the database tests.

1. **Get the code**
   ```bash
   git clone https://github.com/anim710/apex_bank_simulator_z.anim710.git
   cd apex_bank_simulator_z.anim710
   ```

2. **Create your settings file.** Copy `app.properties.example` to `app.properties` and fill it in:

   | Setting | What to put |
   |---|---|
   | `db.password` | your MySQL root password (the `apex_bank` database is created for you) |
   | `admin.pin` | a 4 to 6 digit PIN for the admin account |
   | `admin.email` | the admin's login email (default `admin@apexbank.local`) |
   | `ai.api.key` | optional, see [AI helpers](#ai-helpers); leave empty to run without AI |

   `app.properties` is listed in `.gitignore`, so your password and key are never committed.

3. **Start the app**
   ```bash
   ./mvnw javafx:run        # Git Bash, macOS, Linux
   mvnw.cmd javafx:run      # Windows Command Prompt or PowerShell
   ```
   The first start downloads the dependencies, so it takes a minute. It also creates the tables and the admin account.

## Using the app

1. **Log in as the admin** with `admin.email` and `admin.pin` from your `app.properties`.
2. **Log out, then click "New customer? Create an account"** on the login screen to register a customer.
3. As the customer, **open an account** with an opening deposit, then try deposits, withdrawals and transfers from **Move money**.
4. **Apply for a loan** under **Loans**. Log back in as the admin, approve it under **Loan requests**, and the money arrives in the customer's account.
5. Export a statement as **CSV or PDF** under **Statements**.

> Use made-up details when you try the app. This is a simulator, not a real bank.

## AI helpers

The AI features are optional. Without a key, their buttons are hidden and everything else works the same.

| Where | Button | What you get |
|---|---|---|
| Customer dashboard | **Explain my month (AI)** | a few sentences on this month's money in and out, compared with last month, plus one tip |
| Statements, PDF export | (automatic) | a short summary printed above the transaction table |
| Admin, Loan requests | **AI review** | "Suggestion: approve / reject / needs more information" with up to three reasons |
| Admin, Fraud flags | **Explain selected flag (AI)** | whether the flagged activity looks risky or harmless, and a suggested next step |

**Turn it on**
1. Create a free API key at [Google AI Studio](https://aistudio.google.com) (**Get API key → Create API key**).
2. Add it to `app.properties`:
   ```properties
   ai.api.key=your-key-here
   ai.model=gemini-3.5-flash-lite
   ```
3. Restart the app. The log (`logs/bank.log`) says `AI features are on`.

**What the AI may and may not do**
- **AI only explains and suggests.** Approving loans, freezing accounts and moving money always stay manual.
- **Prompts contain amounts, dates and transaction types only:** never names, emails, phone numbers, NID or account numbers. On Gemini's free tier, Google may use requests to improve its products, so nothing personal is sent. Requests also use `"store": false`, so Google doesn't keep the conversation.
- **Numbers are worked out by the app, not the AI.** For example, the loan review receives the average monthly income and the installment's share of it, so the model does not have to do arithmetic.
- **If the AI is down or the free limit is reached,** you get a clear message, and a PDF statement is still exported, just without the summary.

## How it works

Every click travels through the same layers. Each layer only talks to the one below it.

```mermaid
flowchart LR
    UI["Screen<br/>(FXML + CSS)"] --> C["Controller<br/>(one per screen)"]
    C --> S["Service<br/>(business rules)"]
    S --> D["DAO<br/>(JDBC)"]
    D --> DB[("MySQL")]
    S -. optional .-> AI["AiClient<br/>(Gemini)"]
```

- **Controllers** never touch the database. Slow work runs on a background thread (`UiTask`), so the window never freezes.
- **Services** check permissions on every call (a customer can only see their own accounts; only an admin can approve a loan).
- **Every money movement runs inside one database transaction** with row locks, so money is never lost or created by a failure halfway through.

For example, here is what happens during a transfer:

```mermaid
sequenceDiagram
    actor Customer
    participant Screen as Transfer screen
    participant Service as TransactionService
    participant DB as MySQL
    Customer->>Screen: Enter amount and click Transfer
    Screen->>Service: transfer(from, to, amount)
    Service->>DB: Begin transaction, lock both accounts (always in the same order, so no deadlock)
    Service->>Service: Check owner, balance and daily limit
    Service->>DB: Update both balances, save history rows
    Service->>DB: Fraud check (flags very large transfers)
    Service->>DB: Commit
    Service->>Service: Send low-balance / large-withdrawal alerts
    Service-->>Screen: Done
    Screen-->>Customer: Success message
```

## Continuous integration

Every push to `main` and every pull request runs the workflow in [`.github/workflows/ci.yml`](.github/workflows/ci.yml) on GitHub Actions:

```mermaid
flowchart LR
    P["Push or pull request"] --> CO["Check out the code"]
    CO --> J["Set up Java 17<br/>(with Maven cache)"]
    J --> T["./mvnw test<br/>(compile + all tests)"]
    T --> R{"All tests pass?"}
    R -- yes --> G["Green check ✅"]
    R -- no --> X["Red cross ❌"]
```

- The MySQL tests run there too: GitHub's Linux machines have Docker, so Testcontainers starts a real MySQL.
- CI never calls the real AI service and needs no secrets. AI code is tested with a fake client.
- The badge at the top of this page shows the result of the latest run. Click it to see the details.

## Running the tests

```bash
./mvnw test        # Git Bash, macOS, Linux
mvnw.cmd test      # Windows Command Prompt or PowerShell
```

- **Unit tests** cover the account rules, money maths, the AI request and reply format, and more.
- **Database tests** run against a real, throwaway MySQL in Docker (Testcontainers), so **Docker Desktop must be running**. Without Docker they are skipped and only the unit tests run.
- A screen test checks that every `fx:id` and button handler in the FXML files exists in its controller.

## Project layout

```
src/main/java/com/bank/
    Main.java       starts the app: config -> database -> migrations -> first screen
    model/          Account types, User, Transaction, Loan ... (account rules live here)
    dao/            JDBC data access, one interface + one Jdbc class per table
    service/        use cases: AuthService, AccountService, TransactionService, LoanService,
                    ReportService, InsightService (AI) ...
    ai/             AiClient interface and GeminiClient
    controller/     one JavaFX controller per screen, plus Navigator, Dialogs, UiTask
    observer/       NotificationCenter and the alert observers
    exception/      BankException and its subclasses
    util/           settings, database connection, transactions, money and time helpers
src/main/resources/
    fxml/           the screens (login, register, dashboard, transaction, statement, loan, admin)
    css/            app.css (the look) and dark.css (dark mode)
    images/         logo and login picture
    db/migration/   SQL that creates the tables
src/test/java/      unit, database and screen tests
docs/screenshots/   the pictures in this README
.github/workflows/  the CI workflow
```

Logs go to `logs/bank.log`.

## Troubleshooting

| Problem | Fix |
|---|---|
| `bash: mvnw.cmd: command not found` | In Git Bash, run `./mvnw javafx:run` (with `./`). |
| "app.properties is missing" | Copy `app.properties.example` to `app.properties` in the project folder and fill it in. |
| "Access denied for user 'root'" | `db.password` in `app.properties` doesn't match your MySQL root password. |
| "Communications link failure" | MySQL isn't running. Start the MySQL service (on Windows: `MySQL80` in Services). |
| Database tests are skipped | Start Docker Desktop and run the tests again. |
| No AI buttons | `ai.api.key` is empty or misspelled in `app.properties`. Fix it and restart the app. |
| "The free AI limit has been reached" | Gemini's free quota is used up. Wait and try again later; limits are listed in Google AI Studio. |
| "The AI service refused the request" | Check `ai.api.key` and `ai.model`, then look at `logs/bank.log` for details. |
