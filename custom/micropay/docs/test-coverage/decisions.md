# Decisions needed

Things found on the way that change business rules, permissions or the database. Numbers 1, 3 and 6 are decided; 2, 4 and 5
are still open and nothing is done for them yet.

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
3. **Clearing an optional value on reference data. Approved and done on 2026-12-26 (commit 1).** An update of a sector,
   industry, sub-industry or customer class that sends null for an optional value now clears it. So a class with ages becomes
   Entity when `minAge` and `maxAge` are sent as null. A null for a code, name, flag, legal form or status is still ignored.
   The web form for customer classes already sent null for an emptied field; the sector and industry forms do so since
   2026-12-26 as well, and the drop-downs of all three offer None (`mifos-web-next`).
4. **Risk level of sectors and industries is free text.** "BANANA" is accepted. Proposal: allow LOW, MEDIUM and HIGH only,
   as customer classes do. Existing values need a check first.
5. **Prohibited industries.** The flag only raises the fraud score. Should a prohibited industry also block onboarding, or
   need an approval?
6. **Address check. Approved and done on 2026-12-26 (commit 1).** It belongs to the KYC level ENHANCED of a customer class, not
   to its enhanced due diligence flag as written here before. Activating a client in such a class now needs an address that is
   active. Clients that are already active are not checked again.

For information, already changed: one user could reject a workflow step twice and so reach a threshold of two rejections
alone. Rejections now count per person, as approvals did.
