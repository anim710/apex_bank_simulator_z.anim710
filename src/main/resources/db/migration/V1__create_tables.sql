-- First version of the bank schema. Never edit this file once it has run anywhere:
-- add a V2__... file instead and list it in DatabaseMigrator.
-- All times are stored in UTC. All money is DECIMAL(15,2).

-- Admins live here too, with role = 'ADMIN'.
CREATE TABLE customers (
    id              BIGINT       AUTO_INCREMENT PRIMARY KEY,
    name            VARCHAR(100) NOT NULL,
    email           VARCHAR(150) NOT NULL UNIQUE,
    phone           VARCHAR(20)  NOT NULL,
    pin_hash        CHAR(60)     NOT NULL,
    failed_attempts INT          NOT NULL DEFAULT 0,
    is_locked       BOOLEAN      NOT NULL DEFAULT FALSE,
    role            ENUM('CUSTOMER', 'ADMIN') NOT NULL,
    created_at      DATETIME(3)  NOT NULL,
    CONSTRAINT chk_customers_attempts CHECK (failed_attempts >= 0)
);

-- Columns that only one account type uses are NULL for the other types.
CREATE TABLE accounts (
    account_number         CHAR(10)      PRIMARY KEY,
    customer_id            BIGINT        NOT NULL,
    type                   ENUM('SAVINGS', 'CURRENT', 'FIXED_DEPOSIT') NOT NULL,
    balance                DECIMAL(15,2) NOT NULL,
    status                 ENUM('ACTIVE', 'FROZEN', 'CLOSED') NOT NULL,
    interest_rate          DECIMAL(6,4)  NULL,
    min_balance            DECIMAL(15,2) NULL,
    daily_withdraw_limit   DECIMAL(15,2) NULL,
    overdraft_limit        DECIMAL(15,2) NULL,
    maturity_date          DATE          NULL,
    early_withdraw_penalty DECIMAL(6,4)  NULL,
    created_at             DATETIME(3)   NOT NULL,
    CONSTRAINT fk_accounts_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    INDEX idx_accounts_customer (customer_id)
);

-- One row per account touched: a transfer writes one row for each side.
CREATE TABLE transactions (
    id             BIGINT        AUTO_INCREMENT PRIMARY KEY,
    account_number CHAR(10)      NOT NULL,
    type           ENUM('DEPOSIT', 'WITHDRAW', 'TRANSFER', 'INTEREST', 'FEE') NOT NULL,
    amount         DECIMAL(15,2) NOT NULL,
    from_account   CHAR(10)      NULL,
    to_account     CHAR(10)      NULL,
    balance_after  DECIMAL(15,2) NOT NULL,
    created_at     DATETIME(3)   NOT NULL,
    CONSTRAINT fk_transactions_account FOREIGN KEY (account_number) REFERENCES accounts (account_number),
    CONSTRAINT chk_transactions_amount CHECK (amount > 0),
    INDEX idx_transactions_account_time (account_number, created_at)
);

CREATE TABLE loans (
    id                BIGINT        AUTO_INCREMENT PRIMARY KEY,
    customer_id       BIGINT        NOT NULL,
    account_number    CHAR(10)      NOT NULL,
    amount            DECIMAL(15,2) NOT NULL,
    rate              DECIMAL(6,4)  NOT NULL,
    months            INT           NOT NULL,
    emi               DECIMAL(15,2) NOT NULL,
    paid_installments INT           NOT NULL DEFAULT 0,
    status            ENUM('PENDING', 'APPROVED', 'REJECTED', 'CLOSED') NOT NULL,
    created_at        DATETIME(3)   NOT NULL,
    CONSTRAINT fk_loans_customer FOREIGN KEY (customer_id) REFERENCES customers (id),
    CONSTRAINT fk_loans_account FOREIGN KEY (account_number) REFERENCES accounts (account_number),
    CONSTRAINT chk_loans_amount CHECK (amount > 0),
    CONSTRAINT chk_loans_months CHECK (months > 0),
    CONSTRAINT chk_loans_paid CHECK (paid_installments >= 0 AND paid_installments <= months),
    INDEX idx_loans_customer (customer_id),
    INDEX idx_loans_status (status)
);

CREATE TABLE fraud_flags (
    id             BIGINT       AUTO_INCREMENT PRIMARY KEY,
    account_number CHAR(10)     NOT NULL,
    reason         VARCHAR(255) NOT NULL,
    created_at     DATETIME(3)  NOT NULL,
    CONSTRAINT fk_fraud_flags_account FOREIGN KEY (account_number) REFERENCES accounts (account_number),
    INDEX idx_fraud_flags_time (created_at)
);

-- One row per month that monthly interest was applied, so it can never run twice for the same month.
CREATE TABLE interest_runs (
    run_month  CHAR(7)     PRIMARY KEY,
    applied_at DATETIME(3) NOT NULL
);
