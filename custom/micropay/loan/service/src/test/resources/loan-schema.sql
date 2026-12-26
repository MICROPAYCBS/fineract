-- Only the tables and columns that the loan queries under test use.
CREATE TABLE m_office (id BIGINT PRIMARY KEY, hierarchy VARCHAR(50));
CREATE TABLE m_client (id BIGINT PRIMARY KEY, office_id BIGINT);
CREATE TABLE m_product_loan (id BIGINT PRIMARY KEY, hold_guarantee_funds BOOLEAN);
CREATE TABLE m_loan (id BIGINT PRIMARY KEY, client_id BIGINT, product_id BIGINT, loan_status_id INT, is_npa BOOLEAN DEFAULT FALSE, is_charged_off BOOLEAN DEFAULT FALSE, interest_recalculation_enabled BOOLEAN DEFAULT TRUE, interest_recalcualated_on DATE, is_floating_interest_rate BOOLEAN DEFAULT FALSE);
CREATE TABLE m_loan_repayment_schedule (id BIGINT, loan_id BIGINT, installment INT, fromdate DATE, duedate DATE, obligations_met_on_date DATE, completed_derived BOOLEAN DEFAULT FALSE, recalculated_interest_component BOOLEAN DEFAULT FALSE, principal_amount DECIMAL(19,6), principal_completed_derived DECIMAL(19,6), principal_writtenoff_derived DECIMAL(19,6), interest_amount DECIMAL(19,6), interest_completed_derived DECIMAL(19,6), interest_waived_derived DECIMAL(19,6), interest_writtenoff_derived DECIMAL(19,6), fee_charges_amount DECIMAL(19,6), fee_charges_completed_derived DECIMAL(19,6), fee_charges_waived_derived DECIMAL(19,6), fee_charges_writtenoff_derived DECIMAL(19,6), penalty_charges_amount DECIMAL(19,6), penalty_charges_completed_derived DECIMAL(19,6), penalty_charges_waived_derived DECIMAL(19,6), penalty_charges_writtenoff_derived DECIMAL(19,6), total_paid_in_advance_derived DECIMAL(19,6), total_paid_late_derived DECIMAL(19,6));
CREATE TABLE m_loan_disbursement_detail (loan_id BIGINT, expected_disburse_date DATE, disbursedon_date DATE, is_reversed BOOLEAN DEFAULT FALSE);
CREATE TABLE m_loan_recalculation_details (loan_id BIGINT, disallow_interest_calc_on_past_due BOOLEAN DEFAULT FALSE, is_compounding_to_be_posted_as_transaction BOOLEAN);
CREATE TABLE m_product_loan_floating_rates (loan_product_id BIGINT, floating_rates_id BIGINT);
CREATE TABLE m_floating_rates (id BIGINT, is_active BOOLEAN, is_base_lending_rate BOOLEAN);
CREATE TABLE m_floating_rates_periods (id BIGINT, floating_rates_id BIGINT, is_active BOOLEAN, created_on_utc TIMESTAMP WITH TIME ZONE, is_differential_to_base_lending_rate BOOLEAN, from_date DATE);
CREATE TABLE m_loan_reschedule_request (loan_id BIGINT);
CREATE TABLE m_product_loan_charge (product_loan_id BIGINT, charge_id BIGINT);
CREATE TABLE m_charge (id BIGINT, amount DECIMAL(19,6), charge_applies_to_enum INT, charge_time_enum INT);
CREATE TABLE m_loan_transaction (loan_id BIGINT, transaction_type_enum INT, transaction_date DATE, is_reversed BOOLEAN DEFAULT FALSE);
CREATE TABLE m_loan_interest_recalculation_additional_details (loan_repayment_schedule_id BIGINT, effective_date DATE);

INSERT INTO m_office VALUES (1, '.'), (2, '.2.'), (3, '.3.');
INSERT INTO m_client VALUES (20, 2), (30, 3);
INSERT INTO m_product_loan VALUES (5, TRUE), (6, FALSE), (7, NULL);
