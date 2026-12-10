# apex_bank_simulator_z

A desktop bank account simulator built with Java 17, JavaFX 21 and MySQL 8.

## Features

- **Customers:** register with a national ID (NID: 10, 13 or 17 digits), log in with a PIN (3 wrong PINs lock the login), change PIN.
- **Accounts:** open Savings, Current or Fixed Deposit accounts; close an account once its balance is zero.
- **Money:** deposit, withdraw and transfer, with each account type's rules:
  - Savings: minimum balance 500, 50,000 a day withdrawal limit, 4% yearly interest.
  - Current: overdraft up to 10,000, with a fee on a negative balance.
  - Fixed Deposit: no further deposits, 7% interest, 2% penalty for withdrawing before one year.
- **Statements:** filter by date and type, see a monthly summary, export to CSV or PDF.
- **Loans:** apply with a live EMI preview, pay installments; an admin approves or rejects requests.
  The dashboard checks every minute and reminds you 3 days before an installment is due (and when it is overdue).
- **Alerts:** low balance and large withdrawal alerts (Observer pattern).
- **Admin panel:** all customers (unlock logins), all accounts (freeze/unfreeze), loan requests, fraud flags, total deposits, a once-a-month interest and fees run, and transaction reversal (a REVERSAL row moves the money back; a transfer is undone on both sides; each row can be reversed only once).
- **Look:** sidebar menu, summary cards, a monthly money in/out chart, coloured amounts and status badges, and a light/dark mode switch.
- **AI helpers (optional, Google Gemini):** "Explain my month" on the dashboard, a short summary on PDF statements, and for admins an explanation of a fraud flag and a suggestion on a loan request. AI only explains and suggests: it never moves money or decides. Prompts contain amounts, dates and types only, never names, NID, phone numbers or account numbers.
- **Safety:** PINs hashed with BCrypt, row locks so parallel transfers never lose money, fraud flags for very large or very frequent withdrawals.

## Set up

1. Install **Java 17+** and **MySQL 8** and start MySQL.
2. Copy `app.properties.example` to `app.properties` (in the project folder) and fill in:
   - `db.password`: your MySQL root password. The `apex_bank` database is created automatically.
   - `admin.pin`: a 4–6 digit PIN for the admin account (`admin.email`).
   - `ai.api.key` (optional): a free Gemini key from [Google AI Studio](https://aistudio.google.com) to switch on the AI helpers. Leave it empty and the app works without them. On the free tier Google may use requests to improve its products.
   `app.properties` is in `.gitignore`, so your password and key never get committed.
3. Start the app:

```
mvnw.cmd javafx:run     # Windows
./mvnw javafx:run       # macOS / Linux
```

On first start the app creates the tables and the admin account. Log in as the admin with `admin.email` and `admin.pin` to see the admin panel; register a customer from the login screen to see the customer dashboard.

## Tests

```
mvnw.cmd test
```

The database tests start a throwaway MySQL in Docker (Testcontainers), so **Docker Desktop must be running**. Without Docker those tests are skipped and only the plain unit tests run.

## Project layout

```
src/main/java/com/bank/
    Main.java      starts the app: config -> database -> migrations -> first screen
    model/         Account types, User, Transaction, Loan ... (business rules live here)
    dao/           JDBC data access, one interface + one Jdbc class per table
    service/       use cases: AuthService, AccountService, TransactionService, LoanService ...
    controller/    one JavaFX controller per screen, plus Navigator, Dialogs, UiTask
    observer/      NotificationCenter and the alert observers
    exception/     BankException and its subclasses
    util/          database connection, transactions, money and time helpers
src/main/resources/
    fxml/          the screens (login, register, dashboard, transaction, statement, loan, admin)
    css/app.css    the look
    db/migration/  SQL that creates the tables
```

How a click flows: **screen (FXML) → controller → service → DAO → MySQL**. Controllers never talk to the database directly, and every money movement runs inside one database transaction.

Logs go to `logs/bank.log`.
