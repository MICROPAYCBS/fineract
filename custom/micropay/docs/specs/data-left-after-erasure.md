# Personal data that stays after an erasure

Status: decided and built on 2026-12-26 (decision 2 in `../test-coverage/decisions.md`). The answers are at the end. The list below
describes the state before the change.

## How the list was made

A test customer was given unusual, easy-to-find details in the profile, contacts, address, family, notes, identifier, PEP
details, a savings account with payments, a blacklist entry, a risk override, a fraud hold and a legal hold. It was closed and
erased on the local server with the normal request and approval. Every text column in the database was searched before and after.
Places marked "found" turned up in that search. Places marked "code" were not covered by the test and come from reading the
code.

The erasure itself did what it should: profile, contacts, identifier, address, family, notes and PEP details were gone.

## What stays

| # | Place | What it holds | How known | Proposal |
|---|---|---|---|---|
| 1 | Audit trail, `m_portfolio_command_source` (request and result) | Every request as it was sent: the full profile when the customer was created, notes, payment details, reasons | found, 18 entries | Mask |
| 2 | **Second audit table, `m_command`** (request) | The same for family members, addresses and customer notes. Family members are other people | found, 3 entries | Mask |
| 3 | Events waiting for or sent to Kafka, `m_external_event` | Name, phone, email and date of birth in customer events | found for another customer | Delete after 30 days |
| 4 | Payment details, `m_payment_detail` | Account, cheque, bank and receipt numbers typed at the counter | found | Mask account and cheque number, keep the receipt number |
| 5 | External ids of savings accounts, loans and shares | Whatever another system calls the account | found (savings) | Clear |
| 6 | Documents attached to loans and savings accounts, `m_document` and their files | Any scan: contracts, IDs, payslips | code | **Keep** (decided: documents are never deleted) |
| 7 | Guarantors on the customer's loans who are not customers, `m_guarantor` | Another person's name, address, phone, national ID, date of birth | code | Clear once the loan is closed (already a condition for erasure) |
| 8 | Phone number or email linked to an account for payments between systems, `interop_identifier` | Phone number, email | code | Delete |
| 9 | Credit bureau reports, `m_creditreport` | National ID and the report | code | Keep for now: it is a stored report, and no Micropay screen uses it |
| 10 | Removed blacklist entries, `m_client_blacklist` | Customer name, reference, comments | found | Replace the name, clear the free text, keep reason code, dates and users |
| 11 | Fraud holds, `m_fraud_hold` | Free text: reason, reference, release note | found | Clear the free text, keep the rest |
| 12 | Risk overrides and review note, `m_client_risk_override`, `m_client_risk_score` | Free text: reason, decision note, review note | found | Clear the free text, keep tier, dates and users |
| 13 | Other free text on accounts: collateral, reschedule comment, NPA note, block reason, transfer description, batch lines | May name the customer | code | Clear, except batch lines and transfers (accounting records) |
| 14 | FIA reports, `m_fia_report` (grounds, action, XML) and `m_fia_report_alert` | The full identity of the customer, as reported | code | **Keep** (decided) |
| 15 | Erasure and legal hold reasons, privacy access log | Free text typed by staff | found | Keep: they are the proof. Tell staff on the form not to write names |
| 16 | Scoring decisions and risk factors | Figures and codes, no names seen | found, looked at | Keep |
| 17 | Backups, server logs, Kafka | Everything above | known, in the help pages | Expires by itself |

## Corrections to the decision as first written

- The AML alert tables of the core banking database (`m_aml_alert_queue`, `m_aml_regulatory_report`) are not used by any code.
  Alerts live in the fraud engine, where the erasure already clears the name and the analysts' notes.
- The help pages say addresses, family members and the text of notes are erased. That is true for the customer page, but copies
  stay in the audit tables (1 and 2). The administrators' page mentions the audit trail; the page for staff does not.

## Points for the audit trail (1 and 2)

- **Mask, not delete.** Keep who, when, which action and which customer. Replace only the values of personal fields (names,
  dates of birth, phones, emails, ID and tax numbers, addresses, notes, comments, reasons) with "Erased".
- **Some entries do not name the customer in their own column.** The entry that created the customer is one of them, and so are
  deposits, holds and account openings. They must be found through the result, the request, or the account.
- The existing job **Purge Processed Commands** is not the answer: it deletes the whole audit trail of the bank after a number
  of days. It is off and should stay off.

## Order proposed

1. Places 4 to 13, as part of the erasure (except batch lines and transfers).
2. The two audit tables, as part of the erasure.
3. Switch on **Purge External Events** (30 days) and set `purge-external-events-older-than-days`. This is a setting, no code.
4. A one-off run for customers erased before this change.
5. Help pages.

Masking cannot be undone. It would run only inside an approved erasure, after the retention period, with every existing block
still in place.

## Answers

| | Question | Answer |
|---|---|---|
| A | Mask personal values in both audit tables at erasure? | Yes |
| B | Clear free text on removed blacklist entries, released holds and overrides, and keep the codes, dates and users? | Yes |
| C | Delete documents attached to the customer's loans and savings accounts? | No. Documents submitted are not deleted, regardless of the retention period |
| D | What happens to an FIA report once its own 10 years are over? | It is kept |

## What was built

- `LinkedDataEraser`: places 4, 5, 7, 8 and 10 to 13, plus the reason of industry approvals (`m_client_industry_approval`).
- `AuditTrailMasker`: places 1 and 2. Entries about FIA reports, erasures, legal holds and scoring decisions are left alone.
- `ClientAnonymiser` no longer deletes the customer's own documents, which it did before. Following answer C they stay with
  their files, and so does the link from a consent to its evidence. Scans of identity documents move to the customer's own
  documents, because the identity record they were attached to is removed. The photo is kept too, so an
  erasure no longer deletes any stored file.
- Customers erased before this change get places 4 to 13 and the audit tables once, in the nightly **Privacy Retention** job
  (`ClientErasureService.completeEarlierErasures`), unless a legal hold is in force. Documents deleted by those earlier
  erasures cannot be brought back.

## What still stays

- Place 3, `m_external_event`: a setting for the administrator, not code. Switch on **Purge External Events** and
  `purge-external-events-older-than-days`. It deletes sent events only.
- A request to create the customer that **failed**: it was never linked to a customer, so it cannot be found by customer.
- Because documents and ID scans are kept, an erased customer can still be identified by someone who may open them. The
  result is therefore a reduction of personal data, not full anonymity. Compliance should confirm that this is acceptable and
  write down why the documents are kept.

Masking cannot be undone. Compliance should confirm A to D. This document is not legal advice.
