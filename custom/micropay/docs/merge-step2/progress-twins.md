# Step 2: twin rework progress (2026-12-14)

Twins rebuilt for upstream's new architecture. "Decorator" = a Micropay `@Service` that builds upstream's impl with
`new` and adds Micropay rules around it (upstream's cache evictions are repeated on the decorator).

## Done

| Area | Micropay class | How |
|---|---|---|
| Payment type write | MicropayPaymentTypeWriteServiceImpl | FINERACT-3213 ported (omitted field keeps value) |
| User write | MicropayAppUserWritePlatformServiceJpaRepositoryImpl | rebuilt from new upstream + resetUserTotp |
| Charge read/write | MicropayChargeReadServiceImpl, MicropayChargeWriteServiceImpl, ChargeTierRules | read = copy of ChargeReadServiceImpl + tiers; write = decorator; amount 0 allowed for tiered in ChargeCreate/UpdateValidator |
| Client identifier | MicropayClientIdentifierWriteServiceImpl | decorator (document type in CUSTOMER_IDENTIFIER, document key rules, nested create) |
| Address | MicropayAddressDomainServiceImpl | decorator (primary-address rules, nested create read with Gson) |
| Client write | MicropayClientCreateUpdateWriteService + facade MicropayClientWritePlatformServiceJpaRepositoryImpl | copy of ClientCreateUpdateWritePlatformService + Micropay fields; facade delegates lifecycle/assignment to upstream |
| Office | MicropayOfficeWriteServiceImpl | decorator over OfficeWriteServiceImpl; `branchProfile` (Map) added to OfficeCreate/UpdateRequest |
| Family members | MicropayClientFamilyMembers{Write,Read}PlatformServiceImpl | rebuilt from new upstream + email/address (now reset per member) |
| Journal entry write | MicropayJournalEntryWritePlatformServiceJpaRepositoryImpl | upstream hunks ported (see review 1, 2) |
| Journal entry read | MicropayJournalEntryReadPlatformServiceImpl | createdDate, entrySource, hierarchy filters ported; stays on native SQL (department columns are not in QueryDSL) |
| Audit read | MicropayAuditReadPlatformServiceImpl | rebuilt from new upstream (QueryDSL) + org-wide audit scope, status names |
| Savings product / FD / RD write | Micropay*ProductWritePlatformServiceJpaRepositoryImpl | lock-in validation, currency check on currency change |
| Savings domain | MicropaySavingsAccountDomainServiceJpa | interest via SavingsAccountInterestCalculationService; force-withdrawal config; saveAllAndFlush |
| Savings write | MicropaySavingsAccountWritePlatformServiceJpaRepositoryImpl | 3-way merge (git merge-file), 3 conflicts resolved |
| Savings read | MicropaySavingsAccountReadPlatformServiceImpl | rebuilt from new upstream + cross-branch scope; mapper columns moved into SavingAccountMapper / SavingAccountMapperForInterestPosting (now public) |
| Loan product write | MicropayLoanProductWritePlatformServiceJpaRepositoryImpl | 3-way merge, 1 conflict |
| Job sequence | JobSequenceExecutionServiceImpl | Date -> Instant |
| Loan read | MicropayLoanReadPlatformServiceImpl | rebuilt from new upstream (thin facade); keeps cross-branch scope (retrieveOne, by account number, retrieveAll) and the periodic-accrual payoff on the pre-payment template |

Upstream classes edited (Micropay modification header) because upstream moved the code there:

- Savings: SavingAccountMapper (office name, activity types 22/23, now public), SavingAccountMapperForInterestPosting
  (22/23, payment type active flag), SavingAccountMapperForLookup (public), SavingsAccountReadPlatformServiceImpl (drops
  its own office join; the mapper joins it).
- Loan: LoanAccountDataMapper (NPA fields, public), LoanTemplateReadPlatformServiceImpl (active payment types only),
  LoanTransactionsMapper and LoanTransactionDataReadServiceImpl (submittedByUsername), MusoniOverdueLoanScheduleMapper
  (public).
- Two-factor swagger: took upstream's schema names (GetTwoFactorDeliveryMethodsResponse,
  PostTwoFactorRequestTokenResponse); header is now Apache + Micropay block.
- Image API tests: Micropay's @Tag puts the image calls in ClientAndStaffImagesApi, not DefaultApi.

Tests changed: ScheduledJobDetailTest (update(JsonCommand) gone, tests updateDescription), ReportTest (validation moved
to ReportDataValidator), MicropayLoanPrePaymentTemplateTest (builds LoanTemplateReadPlatformServiceImpl), plus
constructor changes. Deleted: ClientIdentifierCommandTest, AddressCommandFromApiJsonDeserializerTest (rules moved to
the typed requests / write services).

## Where we stopped (2026-12-14)

- Worktree `D:\projects\micropay\fineract-merge`, branch `merge/upstream`, merge still in progress (MERGE_HEAD set).
  Do not run `git merge --abort`. Nothing committed; step 2 waits for the joint review below.
- `compileJava compileTestJava` passes for all modules. `spotlessApply` done.
- The unit test run was stopped (machine low on memory) after fineract-accounting, account-transfer, branch and
  charge: no failures up to there. Restart it with one worker, one module at a time, Micropay modules first:
  `./gradlew :custom:micropay:<module>:test --max-workers=1`, then `:fineract-provider:test --max-workers=1`, then the
  other fineract-* modules. Skip integration-tests, twofactor-tests, oauth2-*, e2e and custom:micropay:test:integration
  (they need a running server).

## Unit test run (2026-12-14, later)

- All 18 Micropay modules pass. Savings write twin test: added the `SavingsAccountInterestCalculationService` mock;
  `selectAccountId` now sets only overdraft-interest legs (ordinary interest goes through `SavingsInterestPostingLegs`).
- fineract-provider: 3,452 tests pass. Run it with `-I <init script setting forkEvery = 150>`: without it the 2 GB test
  JVM runs out of memory and about 1,000 tests are silently skipped.
- Upstream tests updated for Micropay additions: `InterBranchAccountingHelper` mock (5 accounting processor tests),
  `ApprovalWorkflowHook` mock (command source test), report parameter `displayLabel`, TOTP and resetUserTotp
  operation ids, savings transaction template (active payment types + channel allow-list).
- `SavingsChannelLimitServiceTest.updateLimitReturnsFlushedResourceId`: missing cooling-hours stub. This bug was
  already on `micropay`.
- **Security (upstream ApiAuthorizationCoverageTest):** Micropay read routes had no permission check (also on
  `micropay`). Decided with the user (split): `ApiAuthorizationRules` now requires READ_DEPARTMENT and
  READ_INTERBRANCHRULE; client titles, contact types, identity types and legal tenders stay open as form lookups,
  and TOTP enroll/confirm as own-data (both recorded in ALLOWED). The seed check also reads Micropay's
  custom-changelog folder.

- Other upstream modules: all pass after these fixes.
  - **Merge bug fixed (money path, joint review item 6):** `SavingsSchedularInterestPoster` kept Micropay's guard
    that the transaction carries debit/credit GL accounts. Interest postings no longer get those from
    `selectAccountId`, so the scheduled job posted interest with no journal entries. Now: interest postings are skipped
    only when a GL account their `SavingsInterestPostingLegs` use is unmapped; overdraft interest still needs the
    transaction's accounts; any other type fails the job (upstream).
  - `LoanProductUpdateUtil`: kept Micropay's plain-string `externalId` in the changes (2a016011cf); upstream's new test
    updated.
  - `ReportParameterData`: a fallback label now strips a bare `Select` and is sentence case ("End date"). The
    test already failed on `micropay`.
  - Working-capital loan assembler test: `AccountNumberManualEntryValidator` mock.

## Still to do

- Client JSON shape against the web app; fork-patch-set.md.

## For the joint review (money paths)

1. Manual journal entries: upstream rejects debit and credit on the same GL account. Micropay rejects only the same
   GL account in the same office, so an inter-branch entry may use one GL in two offices.
2. Opening balances now call `validateForOpeningBalance` (zero lines allowed there only).
3. Savings accounting processors: `isReversal` is fixed to false after the reversal mirror (`continue`), so Micropay's
   GL-substitution / cross-branch chain only books originals (agreed in notes-money.md item 1).
4. Savings: GL-to-savings (22) and savings-to-GL (23) count as activity for dormancy and last-active date (kept).
5. Savings write: withdrawal-fee reversal now also reverses overdraft-fee charges (upstream), with Micropay's channel
   limit release.
6. Scheduled savings interest posting (`SavingsSchedularInterestPoster`): merge bug fixed, see "Unit test run" above.
   Interest postings are booked from `SavingsInterestPostingLegs`; a product missing any GL account the legs use is
   still skipped silently (Micropay's rule), not failed.

## Joint review: decisions (2026-12-14)

All the items above and in `notes-money.md` / `notes-loancharge.md` were reviewed with the user.

**Accepted as merged:** savings reversals mirror the stored journal entries; the interest job withholds and books
tax (go-live check: list the products with withhold tax); zero-amount manual journal lines are rejected (opening
balances exempt); Micropay's same-GL rule kept (rejected only within one office); the cross-branch / GL-substitution
posting chain runs only for originals; GL-to-savings and savings-to-GL count as dormancy activity; withdrawal-fee
reversal also reverses overdraft fees, with the channel limit release; the loan repayment permission and
active-cashier checks are restored.

**Changed:**
1. Client charge paid from savings at another branch: booked entirely at the client's office, with no clearing
   bridge (`CashBasedAccountingProcessorForClientTransactions.isCrossBranch`). The savings account is always in the
   client's office, the withdrawal credits liability transfer there, and no cash moves at the servicing branch. As
   merged, liability transfer was debited at the servicing branch, leaving each branch's liability-transfer and
   clearing accounts with balances that should be zero.
2. Share purchase with `useSavings` and a payment detail: the payment type is ignored for the share entry
   (`AccountingProcessorHelperImpl.populateSharesDtoFromMap`); the API still accepts both.
3. Scheduled interest posting on a product missing a GL account: still posted without a journal entry (Micropay's
   rule), now with a warning naming the transaction, account and product (`warnUnmappedGlAccounts`).

## Client JSON vs the web app (2026-12-14)

`ClientsApiResource` now returns `ClientData` through Jackson (getters) instead of Gson (fields). `ClientData`'s 75
fields are unchanged. A one-off comparison with a fully populated `ClientData` and the production converters
(ExternalId and date converters) found:

- Top-level client fields: identical, dates still `[y,m,d]` arrays (`@JsonLocalDateArrayFormat` on `ClientData`).
- Nested objects write ISO `yyyy-MM-dd` dates instead of arrays: groups (activation, submitted), embedded address
  (created, updated), office options (opening), staff options (joining).
- Extra keys: `rowIndex`, groups `childGroup` / `parentId`; the template's savings account / product options gain
  or lose fields beyond id and name.

mifos-web-next (`feature/oidc-signin`) is not affected: its date helpers parse both arrays and ISO strings; client
groups show only id, name and account number; addresses are loaded from their own endpoint; savings options use only
id, name, accountNo and productName; `?fields=id,displayName` still returns those fields. The legacy Angular
`web-app` was not checked.
