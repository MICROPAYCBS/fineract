-- Copyright (c) 2026 Micropay. All rights reserved.
-- PROPRIETARY AND CONFIDENTIAL. See the LICENSE file in the root of this repository.
--
-- Lists lines of one-off transaction batches that were booked more than once. Changes nothing.
--
-- A one-off batch that could not finish on one day (a line dated later, no clearing and suspense accounts, a server
-- stop) used to start again the next day and post its finished lines a second time. The transactions of the first
-- posting are right; those of the later ones are extra. A line that failed counts too, because its suspense entry was
-- also booked again. Recurring batches are not affected.
--
-- MySQL and PostgreSQL, run on each tenant database.

SELECT b.id                                            AS batch_id,
       b.description,
       o.name                                          AS batch_branch,
       i.id                                            AS line_id,
       CASE i.account_type WHEN 1 THEN 'GL' ELSE 'customer' END AS account_type,
       CASE i.side WHEN 1 THEN 'debit' ELSE 'credit' END AS side,
       i.currency_code,
       i.amount,
       i.value_date,
       r.run_no,
       r.run_date,
       coalesce(p.journal_transaction_id, p.suspense_transaction_id) AS journal_transaction_id,
       p.savings_transaction_id
FROM m_txn_batch b
JOIN m_office o ON o.id = b.office_id
JOIN m_txn_batch_item i ON i.batch_id = b.id
JOIN m_txn_batch_posting p ON p.item_id = i.id
JOIN m_txn_batch_run r ON r.id = p.run_id
WHERE b.is_recurring = FALSE
  AND (SELECT count(*) FROM m_txn_batch_posting x WHERE x.item_id = i.id) > 1
ORDER BY b.id, i.id, r.run_no;
