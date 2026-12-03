--
-- MICROPAY CBS: default GL accounts for cashier shortages and overages, and their financial activity mappings (PostgreSQL)
-- classification_enum: 1=Asset, 2=Liability; financial_activity_type 104=cashierShortages, 204=cashierOverages
-- An institution that already mapped its own accounts keeps them.

INSERT INTO acc_gl_account (name, parent_id, hierarchy, gl_code, disabled, manual_journal_entries_allowed, account_usage, classification_enum, description)
SELECT 'Cashier Shortages', NULL, NULL, 'MP-10013', false, true, 1, 1,
       'Cash missing at a till close, owed by the cashier until recovered or written off (financial activity cashierShortages 104).'
WHERE NOT EXISTS (SELECT 1 FROM acc_gl_account a WHERE a.gl_code = 'MP-10013');

INSERT INTO acc_gl_account (name, parent_id, hierarchy, gl_code, disabled, manual_journal_entries_allowed, account_usage, classification_enum, description)
SELECT 'Cashier Overages', NULL, NULL, 'MP-20011', false, true, 1, 2,
       'Extra cash found at a till close, held until its owner is known or it is cleared (financial activity cashierOverages 204).'
WHERE NOT EXISTS (SELECT 1 FROM acc_gl_account a WHERE a.gl_code = 'MP-20011');

INSERT INTO acc_gl_financial_activity_account (gl_account_id, financial_activity_type)
SELECT a.id, 104
FROM acc_gl_account a
WHERE a.gl_code = 'MP-10013'
  AND NOT EXISTS (SELECT 1 FROM acc_gl_financial_activity_account f WHERE f.financial_activity_type = 104);

INSERT INTO acc_gl_financial_activity_account (gl_account_id, financial_activity_type)
SELECT a.id, 204
FROM acc_gl_account a
WHERE a.gl_code = 'MP-20011'
  AND NOT EXISTS (SELECT 1 FROM acc_gl_financial_activity_account f WHERE f.financial_activity_type = 204);
