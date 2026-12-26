# Decisions needed

Things found on the way that change business rules, permissions or the database. Numbers 1, 3, 4, 5 and 6 are decided; 2 is
still open: the list and a proposal are ready, nothing is changed yet.

1. **Interest recalculation. Decided on 2026-12-26: the fix stays in the loan commit.** The nightly job "Recalculate Interest
   For Loans", run without an office parameter, skipped every loan with no planned disbursement still to pay out: nearly all
   of them. It is fixed in `fetchLoansForInterestRecalculation()` (`MicropayLoanReadPlatformServiceImpl`). The first run
   afterwards recalculates all overdue loans whose product has interest recalculation on, so their interest can change. Check
   which products have it on before deploying. To hold it back after all, restore `AND dd.is_reversed = FALSE` in the WHERE
   clause of that query (and drop the matching assertion in `MicropayLoanReadsTest`).
2. **Personal data that stays after a customer is erased.** The original requests in the audit log
   (`m_portfolio_command_source.command_as_json`), the customer name on removed blacklist entries, and free text in AML
   alerts, risk overrides and FIA report payloads are not touched by erasure. Some of it may have to be kept by law.
   Decide per place: keep, mask, or mask after a retention period. Masking changes stored data and cannot be undone.
   The full list, found by erasing a test customer and searching the database, and a proposal per place are in
   `../specs/data-left-after-erasure.md`.
3. **Clearing an optional value on reference data. Approved and done on 2026-12-26 (commit 1).** An update of a sector,
   industry, sub-industry or customer class that sends null for an optional value now clears it. So a class with ages becomes
   Entity when `minAge` and `maxAge` are sent as null. A null for a code, name, flag, legal form or status is still ignored.
   The web form for customer classes already sent null for an emptied field; the sector and industry forms do so since
   2026-12-26 as well, and the drop-downs of all three offer None (`mifos-web-next`).
4. **Risk level of sectors and industries. Approved and done on 2026-12-26.** It was free text, and the customer risk score
   counts a level it does not know as no risk. Sectors, industries and sub-industries now accept LOW, MEDIUM and HIGH only,
   for the general, AML and credit risk level; small letters are accepted and kept as capitals. Stored values are not
   changed: list them with `custom/micropay/tools/sql/find-unusual-risk-levels.sql` and correct them before deploying. A
   record with an old value can still be changed as long as that value is not sent again; the web forms
   (`mifos-web-next`) send it, so they ask for a valid level first.
5. **Prohibited industries. Decided on 2026-12-26: an approval, off by default.** The flag only raised the fraud score. With the
   setting `require-prohibited-industry-approval` on, such a customer needs an approval by another user before it is active. The
   server part, the web screens and the query for existing customers are built. See `../specs/prohibited-industry-approval.md`.
6. **Address check. Approved and done on 2026-12-26 (commit 1).** It belongs to the KYC level ENHANCED of a customer class, not
   to its enhanced due diligence flag as written here before. Activating a client in such a class now needs an address that is
   active. Clients that are already active are not checked again.

For information, already changed: one user could reject a workflow step twice and so reach a threshold of two rejections
alone. Rejections now count per person, as approvals did.
