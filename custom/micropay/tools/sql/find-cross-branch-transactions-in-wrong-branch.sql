-- Copyright (c) 2026 Micropay. All rights reserved.
-- PROPRIETARY AND CONFIDENTIAL. See the LICENSE file in the root of this repository.
--
-- Lists cross-branch deposits, withdrawals and loan repayments that are booked in the wrong branch. Changes nothing.
--
-- When a teller serves a customer of another branch, the money must move in the teller's branch and the customer's
-- balance in the customer's branch, with a clearing account between the two. Until commit 17dc40c776 this went wrong in
-- the ways below. That commit does not correct what was already booked.
--
-- problem:
--   branches swapped      - savings withdrawals: the cash left the customer's branch and the balance fell in the
--                           teller's branch. The clearing account is the wrong way round in both branches.
--   teller branch missing - overdrawn savings accounts and loan repayments: everything is booked in the customer's
--                           branch, nothing in the teller's.
--   teller branch lost    - loan repayments that were replaced when the loan was recalculated: the replacement no
--                           longer names the teller's branch, so it is booked in the customer's branch.
--
-- The result is based on the journal entries themselves. Entries that cancel each other, such as those of an undone
-- transaction, are left out, and so are correct bookings. Not listed, because they are rightly booked in one branch:
-- loan repayments by account transfer and goodwill credits. Corrections made by hand with a manual journal entry are not
-- linked to the transaction, so a transaction that was corrected that way is still listed.
--
-- booked_now shows what stands in the books per branch: "Dr" or "Cr", the account code and the amount.
--
-- PostgreSQL, run on each tenant database:
--   psql -d <tenant database> -f find-cross-branch-transactions-in-wrong-branch.sql

BEGIN TRANSACTION READ ONLY;

WITH RECURSIVE replaced_repayments AS (
    -- repayments that name no teller branch, followed back to the repayments they replaced (relation type 3)
    SELECT t.id AS loan_transaction_id, r.to_loan_transaction_id AS earlier_id
    FROM m_loan_transaction t
    JOIN m_loan_transaction_relation r ON r.from_loan_transaction_id = t.id AND r.relation_type_enum = 3
    WHERE t.transaction_office_id IS NULL
      AND t.transaction_type_enum IN (2, 8, 21, 22, 24, 28)
    UNION
    SELECT p.loan_transaction_id, r.to_loan_transaction_id
    FROM replaced_repayments p
    JOIN m_loan_transaction_relation r ON r.from_loan_transaction_id = p.earlier_id AND r.relation_type_enum = 3
), lost_branches AS (
    SELECT p.loan_transaction_id, max(e.transaction_office_id) AS teller_office_id
    FROM replaced_repayments p
    JOIN m_loan_transaction e ON e.id = p.earlier_id
    WHERE e.transaction_office_id IS NOT NULL
    GROUP BY p.loan_transaction_id
), transactions AS (
    SELECT 'savings' AS product, t.id, a.account_no, t.transaction_date, t.amount,
           CASE t.transaction_type_enum WHEN 1 THEN 'deposit' ELSE 'withdrawal' END AS kind,
           t.office_id AS customer_office_id, t.transaction_office_id AS teller_office_id, false AS branch_lost
    FROM m_savings_account_transaction t
    JOIN m_savings_account a ON a.id = t.savings_account_id
    WHERE t.transaction_type_enum IN (1, 2)
      AND t.transaction_office_id <> t.office_id
    UNION ALL
    SELECT 'loan', t.id, l.account_no, t.transaction_date, t.amount,
           CASE t.transaction_type_enum WHEN 2 THEN 'repayment' WHEN 8 THEN 'recovery' WHEN 28 THEN 'down payment'
                                        ELSE 'refund' END,
           t.office_id, coalesce(t.transaction_office_id, b.teller_office_id), t.transaction_office_id IS NULL
    FROM m_loan_transaction t
    JOIN m_loan l ON l.id = t.loan_id
    LEFT JOIN lost_branches b ON b.loan_transaction_id = t.id
    WHERE t.transaction_type_enum IN (2, 8, 21, 22, 24, 28)
      AND coalesce(t.transaction_office_id, b.teller_office_id) <> t.office_id
      AND NOT EXISTS (SELECT 1 FROM m_account_transfer_transaction x
                      WHERE t.id IN (x.to_loan_transaction_id, x.from_loan_transaction_id))
), linked_entries AS (
    SELECT t.product, t.id, j.office_id, j.account_id, j.currency_code, j.type_enum, j.amount
    FROM transactions t
    JOIN acc_gl_journal_entry j ON j.savings_transaction_id = t.id
    WHERE t.product = 'savings'
    UNION ALL
    SELECT t.product, t.id, j.office_id, j.account_id, j.currency_code, j.type_enum, j.amount
    FROM transactions t
    JOIN acc_gl_journal_entry j ON j.loan_transaction_id = t.id
    WHERE t.product = 'loan'
), entries AS (
    -- what is left per branch and account once cancelled entries are taken out; above zero is a debit
    SELECT product, id, office_id, account_id, currency_code,
           sum(CASE type_enum WHEN 2 THEN amount ELSE -amount END) AS net
    FROM linked_entries
    GROUP BY product, id, office_id, account_id, currency_code
    HAVING sum(CASE type_enum WHEN 2 THEN amount ELSE -amount END) <> 0
), clearing AS (
    -- the clearing account is the one that stands in both branches, on opposite sides
    SELECT t.product, t.id, sum(e.net) AS teller_net
    FROM transactions t
    JOIN entries e ON e.product = t.product AND e.id = t.id AND e.office_id = t.teller_office_id
    JOIN entries o ON o.product = t.product AND o.id = t.id AND o.office_id = t.customer_office_id
                  AND o.account_id = e.account_id AND o.net = -e.net
    GROUP BY t.product, t.id
), branch_lines AS (
    SELECT e.product, e.id, e.office_id, o.name AS office_name, max(e.currency_code) AS currency,
           o.name || ': ' || string_agg(CASE WHEN e.net > 0 THEN 'Dr ' ELSE 'Cr ' END || g.gl_code || ' '
                                        || round(abs(e.net), 2), ', ' ORDER BY e.net DESC, g.gl_code) AS line
    FROM entries e
    JOIN acc_gl_account g ON g.id = e.account_id
    JOIN m_office o ON o.id = e.office_id
    GROUP BY e.product, e.id, e.office_id, o.name
), checked AS (
    SELECT t.product, t.id, t.account_no, t.transaction_date, t.amount, t.kind, t.customer_office_id, t.teller_office_id,
           t.branch_lost,
           max(b.currency)                                     AS currency,
           bool_or(b.office_id = t.teller_office_id)           AS in_teller_branch,
           string_agg(b.line, '; ' ORDER BY b.office_name)     AS booked_now
    FROM transactions t
    JOIN branch_lines b ON b.product = t.product AND b.id = t.id
    GROUP BY t.product, t.id, t.account_no, t.transaction_date, t.amount, t.kind, t.customer_office_id,
             t.teller_office_id, t.branch_lost
), wrong AS (
    SELECT c.*,
           CASE WHEN NOT c.in_teller_branch AND c.branch_lost THEN 'teller branch lost'
                WHEN NOT c.in_teller_branch THEN 'teller branch missing'
                -- clearing must be debited in the teller's branch when money goes out, credited when it comes in
                WHEN (c.kind = 'withdrawal') = (l.teller_net < 0) THEN 'branches swapped' END AS problem
    FROM checked c
    LEFT JOIN clearing l ON l.product = c.product AND l.id = c.id
)
SELECT w.problem,
       w.product || ' ' || w.kind AS transaction_type,
       w.id                       AS transaction_id,
       w.account_no,
       w.transaction_date,
       w.currency,
       round(w.amount, 2)         AS amount,
       customer.name              AS customer_branch,
       teller.name                AS teller_branch,
       w.booked_now
FROM wrong w
JOIN m_office customer ON customer.id = w.customer_office_id
JOIN m_office teller ON teller.id = w.teller_office_id
WHERE w.problem IS NOT NULL
ORDER BY w.problem, w.transaction_date, w.product, w.id;

ROLLBACK;
