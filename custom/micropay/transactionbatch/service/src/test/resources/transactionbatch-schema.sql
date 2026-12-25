-- The tables the transaction batch reads use, for tests on an in-memory database. The tables of the module are complete
-- as far as the reads go; of the other tables only the columns they use are here.

CREATE TABLE m_office (id BIGINT PRIMARY KEY, name VARCHAR(50), hierarchy VARCHAR(100));
CREATE TABLE m_appuser (id BIGINT PRIMARY KEY, username VARCHAR(100));
CREATE TABLE m_client (id BIGINT PRIMARY KEY, display_name VARCHAR(160), office_id BIGINT);
CREATE TABLE m_group (id BIGINT PRIMARY KEY, display_name VARCHAR(100), office_id BIGINT);
CREATE TABLE acc_gl_account (id BIGINT PRIMARY KEY, gl_code VARCHAR(45), name VARCHAR(200));
CREATE TABLE m_savings_account (id BIGINT PRIMARY KEY, account_no VARCHAR(20), client_id BIGINT, group_id BIGINT, currency_code VARCHAR(3),
    status_enum SMALLINT, deposit_type_enum SMALLINT);
CREATE TABLE m_portfolio_command_source (id BIGINT PRIMARY KEY, entity_name VARCHAR(50), action_name VARCHAR(50), resource_id BIGINT,
    status SMALLINT);

CREATE TABLE m_txn_batch (
    id BIGINT PRIMARY KEY,
    code VARCHAR(20) UNIQUE,
    description VARCHAR(500) NOT NULL,
    office_id BIGINT NOT NULL,
    is_recurring BOOLEAN NOT NULL,
    effective_date DATE,
    frequency_number INT,
    frequency_unit SMALLINT,
    next_posting_date DATE,
    expiry_date DATE,
    status SMALLINT NOT NULL,
    submitted_by BIGINT,
    submitted_on DATE,
    decided_by BIGINT,
    decided_on DATE,
    posted_by BIGINT,
    posted_on DATE,
    copied_from_batch_id BIGINT,
    created_by BIGINT NOT NULL,
    created_on_utc TIMESTAMP WITH TIME ZONE NOT NULL,
    last_modified_by BIGINT NOT NULL,
    last_modified_on_utc TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE m_txn_batch_item (
    id BIGINT PRIMARY KEY,
    batch_id BIGINT NOT NULL,
    account_type SMALLINT NOT NULL,
    gl_account_id BIGINT,
    savings_account_id BIGINT,
    office_id BIGINT,
    side SMALLINT NOT NULL,
    currency_code VARCHAR(3) NOT NULL,
    amount DECIMAL(19, 6) NOT NULL,
    narrative VARCHAR(500) NOT NULL,
    reference VARCHAR(100) NOT NULL,
    value_date DATE NOT NULL,
    status SMALLINT NOT NULL,
    last_error VARCHAR(1000),
    created_by BIGINT NOT NULL,
    created_on_utc TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE m_txn_batch_posting (id BIGINT PRIMARY KEY, run_id BIGINT NOT NULL, item_id BIGINT NOT NULL, status SMALLINT NOT NULL);

INSERT INTO m_office VALUES (1, 'Head Office', '.1.'), (2, 'Kampala', '.1.2.'), (3, 'Jinja', '.1.3.');
INSERT INTO m_appuser VALUES (7, 'mary'), (8, 'carl');
INSERT INTO m_client VALUES (21, 'Akello Grace', 2), (22, 'Okot John', 3);
INSERT INTO m_group VALUES (31, 'Akiba Group', 2);
INSERT INTO acc_gl_account VALUES (102, '5001', 'Salaries');
INSERT INTO m_savings_account VALUES
    (41, '000000041', 21, NULL, 'UGX', 300, 100),
    (42, '000000042', 22, NULL, 'UGX', 300, 100),
    (43, '000000043', NULL, 31, 'USD', 300, 100),
    (44, '000000044', 21, NULL, 'UGX', 200, 100),
    (45, '000000045', 21, NULL, 'UGX', 300, 200);

-- 51 one-off in Kampala, 52 recurring in Jinja, 53 in Kampala and waiting for approval
INSERT INTO m_txn_batch VALUES
    (51, '10051', 'Salaries', 2, FALSE, '2026-12-20', NULL, NULL, NULL, NULL, 300, 7, '2026-12-01', 8, '2026-12-02', 1, '2026-12-20', 50, 7,
        '2026-12-01 20:59:00+00', 7, '2026-12-01 21:00:00+00'),
    (52, '10052', 'Rent', 3, TRUE, NULL, 1, 2, '2026-12-31', '2027-12-31', 100, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 8,
        '2026-12-01 21:00:00+00', 8, '2026-12-01 21:00:00+00'),
    (53, '10053', 'Bonus', 2, FALSE, NULL, NULL, NULL, NULL, NULL, 0, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 7,
        '2026-12-03 09:00:00+00', 7, '2026-12-03 09:00:00+00');
INSERT INTO m_portfolio_command_source VALUES (900, 'TRANSACTIONBATCH', 'SUBMIT', 53, 2), (901, 'TRANSACTIONBATCH', 'SUBMIT', 51, 1);
INSERT INTO m_txn_batch_item VALUES
    (61, 51, 1, 102, NULL, NULL, 1, 'UGX', 100, 'Pay', 'R1', '2026-12-20', 200, NULL, 7, '2026-12-01 20:59:00+00'),
    (62, 51, 2, NULL, 42, NULL, 2, 'UGX', 60, 'Pay', 'R2', '2026-12-20', 100, 'Account blocked', 7, '2026-12-01 20:59:00+00'),
    (63, 51, 1, 102, NULL, 3, 2, 'UGX', 40, 'Pay', 'R3', '2026-12-20', 200, NULL, 7, '2026-12-01 20:59:00+00'),
    (64, 51, 1, 102, NULL, NULL, 1, 'USD', 5, 'Pay', 'R4', '2026-12-20', 0, NULL, 7, '2026-12-01 20:59:00+00');
INSERT INTO m_txn_batch_posting VALUES (71, 1, 61, 100), (72, 1, 62, 200), (73, 2, 62, 200);
