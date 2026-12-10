-- National ID for customers. NULL for admins and for customers who registered before this column existed.
ALTER TABLE customers ADD COLUMN nid VARCHAR(17) NULL UNIQUE;

-- A REVERSAL row undoes one earlier row. UNIQUE means a row can only be reversed once.
ALTER TABLE transactions
    MODIFY COLUMN type ENUM('DEPOSIT', 'WITHDRAW', 'TRANSFER', 'INTEREST', 'FEE', 'REVERSAL') NOT NULL;
ALTER TABLE transactions
    ADD COLUMN reverses_id BIGINT NULL UNIQUE,
    ADD CONSTRAINT fk_transactions_reverses FOREIGN KEY (reverses_id) REFERENCES transactions (id);
