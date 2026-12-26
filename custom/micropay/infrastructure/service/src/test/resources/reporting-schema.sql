-- The tables that the reporting and account number format queries read.
CREATE TABLE m_office (id BIGINT PRIMARY KEY, hierarchy VARCHAR(50), name VARCHAR(50));
CREATE TABLE stretchy_report (id BIGINT PRIMARY KEY, report_name VARCHAR(100), report_type VARCHAR(20), report_subtype VARCHAR(20), report_category VARCHAR(45), report_sql VARCHAR(2000), description VARCHAR(200), core_report BOOLEAN, use_report BOOLEAN);
CREATE TABLE stretchy_parameter (id BIGINT PRIMARY KEY, parameter_name VARCHAR(45), parameter_label VARCHAR(45), special VARCHAR(1), parameter_sql VARCHAR(2000));
CREATE TABLE stretchy_report_parameter (id BIGINT PRIMARY KEY, report_id BIGINT, parameter_id BIGINT, report_parameter_name VARCHAR(45));
CREATE TABLE c_account_number_format (id BIGINT PRIMARY KEY, account_type_enum SMALLINT, prefix_type_enum SMALLINT, prefix_character VARCHAR(50), format_pattern VARCHAR(200), sequence_scope_enum SMALLINT, check_digit_algorithm_enum SMALLINT, structured_enabled BOOLEAN);
CREATE TABLE m_code (id BIGINT PRIMARY KEY, code_name VARCHAR(100));
CREATE TABLE m_code_value (id BIGINT PRIMARY KEY, code_id BIGINT, code_value VARCHAR(100), code_score INT, order_position INT);
CREATE TABLE sample (id BIGINT PRIMARY KEY, note VARCHAR(200), amount DECIMAL(19,2), born DATE, seen TIMESTAMP, opened TIME, active BOOLEAN);

INSERT INTO m_office VALUES (1, '.', 'Head Office'), (2, '.2.', 'Branch');
INSERT INTO sample VALUES (1, 'plain', 10.50, '2026-12-01', '2026-12-01 10:20:30', '08:15:00', TRUE), (2, NULL, NULL, NULL, NULL, NULL, NULL);
INSERT INTO stretchy_parameter VALUES (1, 'officeSelect', 'Office', NULL, 'select id, name from m_office order by id'), (2, 'noteSelect', 'Note', NULL, NULL), (3, 'hidden', 'Hidden', 'Y', NULL);
INSERT INTO stretchy_report VALUES (1, 'Samples (all)', 'Table', NULL, 'Client', 'select id, note, amount from sample order by id', 'd', TRUE, TRUE), (2, 'No type', NULL, NULL, NULL, NULL, NULL, FALSE, FALSE), (3, 'Last', 'Table', 'Bar', NULL, 'select 1 as one', NULL, FALSE, TRUE);
INSERT INTO stretchy_report_parameter VALUES (10, 1, 1, 'officeId'), (11, 1, 2, 'note'), (12, 3, 2, NULL);
INSERT INTO c_account_number_format VALUES (1, 1, 1, 'X', '{sequence:9}', 2, 1, TRUE), (2, 2, NULL, NULL, NULL, NULL, NULL, NULL);
INSERT INTO m_code VALUES (1, 'Gender');
INSERT INTO m_code_value VALUES (5, 1, 'Female', 3, 2), (6, 1, 'Male', NULL, 1);
