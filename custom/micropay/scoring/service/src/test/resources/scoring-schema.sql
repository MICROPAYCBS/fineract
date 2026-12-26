-- The tables the scoring module reads with plain SQL, with only the columns it uses.
CREATE TABLE m_office (id BIGINT PRIMARY KEY, hierarchy VARCHAR(100));
CREATE TABLE m_group (id BIGINT PRIMARY KEY, office_id BIGINT);
CREATE TABLE m_client (id BIGINT PRIMARY KEY, office_id BIGINT, date_of_birth DATE, activation_date DATE, legal_form_enum INT, is_staff BOOLEAN, customer_class_id BIGINT, status_enum INT DEFAULT 300);
CREATE TABLE m_client_income_source (client_id BIGINT, monthly_income DECIMAL(18,2), start_date DATE, end_date DATE, status VARCHAR(20));
CREATE TABLE m_client_identifier (client_id BIGINT, status INT, expiry_date DATE);
CREATE TABLE m_client_blacklist (client_id BIGINT, status VARCHAR(20), block_loan_application CHAR(1), start_date DATE, end_date DATE);
CREATE TABLE m_customer_class (id BIGINT PRIMARY KEY, loan_eligible CHAR(1));
CREATE TABLE m_product_loan (id BIGINT PRIMARY KEY);
CREATE TABLE m_loan (id BIGINT PRIMARY KEY, client_id BIGINT, group_id BIGINT, product_id BIGINT, currency_code VARCHAR(3) DEFAULT 'USD', loan_status_id INT, principal_amount DECIMAL(19,6), principal_amount_proposed DECIMAL(19,6), approved_principal DECIMAL(19,6), principal_outstanding_derived DECIMAL(19,6), number_of_repayments SMALLINT);
CREATE TABLE m_loan_arrears_aging (loan_id BIGINT, overdue_since_date_derived DATE);
CREATE TABLE m_loan_repayment_schedule (loan_id BIGINT, duedate DATE, obligations_met_on_date DATE);
CREATE TABLE m_savings_account (id BIGINT PRIMARY KEY, client_id BIGINT, status_enum INT, account_balance_derived DECIMAL(19,6));
CREATE TABLE m_savings_account_transaction (savings_account_id BIGINT, transaction_type_enum INT, is_reversed BOOLEAN, transaction_date DATE, amount DECIMAL(19,6));
CREATE TABLE x_registered_table (registered_table_name VARCHAR(50), application_table_name VARCHAR(50));
CREATE TABLE m_code (id BIGINT PRIMARY KEY, code_name VARCHAR(100));
CREATE TABLE m_code_value (id BIGINT PRIMARY KEY, code_id BIGINT, code_value VARCHAR(100), is_active BOOLEAN);

INSERT INTO m_office VALUES (1, '.'), (2, '.2.'), (3, '.3.'), (4, '.2.4.');
INSERT INTO m_group VALUES (30, 3);
INSERT INTO m_customer_class VALUES (1, 'Y'), (2, 'N');
INSERT INTO m_product_loan VALUES (5), (6);
INSERT INTO m_code VALUES (1, 'ScoringOverrideReason'), (2, 'Gender');
INSERT INTO m_code_value VALUES (41, 1, 'Float verified', TRUE), (42, 1, 'Old reason', FALSE), (43, 2, 'Female', TRUE);
