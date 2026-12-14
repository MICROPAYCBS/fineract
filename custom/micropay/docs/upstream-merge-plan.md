# Plan: merge `upstream/develop` into `micropay` (December 2026)

Written 2026-12-14. Merge base: `71681f2d88` (2026-10-18, the JDK 25 / Boot 4.1 step). Target:
`upstream/develop` `7b90ff0d09` (2026-12-11). All numbers below come from an in-memory trial merge
(`git merge-tree`). Nothing was changed.

## Why

- **Sign-in fixes:** FINERACT-3236 (OIDC federation bean cycle) and FINERACT-3306 (OAuth2 + two-factor
  startup failure) are needed for the staff UI's token sign-in (`mifos-web-next` branch `feature/oidc-signin`).
- **Staying current:** we are 1,444 commits behind, so the gap only gets more expensive to close.

## Size

| | Count |
|---|---:|
| Upstream commits to take | 1,444 |
| Micropay commits not upstream | 240 |
| Files that conflict (trial merge) | 110 (`fineract-provider` 56, `fineract-savings` 17, `fineract-core` 11, `fineract-branch` 5, `fineract-charge` 4, the rest ≤ 3; one under `custom/`) |
| Upstream Liquibase changelog files changed | 88 |
| Build changes | Gradle wrapper and plugins (FINERACT-3107), Jackson, hibernate-validator, springdoc, Bouncy Castle, guava, activemq. No JDK or Boot jump |

Textual conflicts are the smaller problem. The bigger risk is **upstream restructuring services that
Micropay twins replace** (`fork-patch-set.md` §2). `Show-TwinDrift.ps1 -From 71681f2d88 -To upstream/develop` shows:

| Upstream change | Twins affected |
|---|---|
| **Deleted** (moved to the new command dispatcher, FINERACT-2240 / -2293) | `ChargeReadPlatformServiceImpl`, `ChargeWritePlatformServiceJpaRepositoryImpl`, `AddressWritePlatformServiceImpl`, `ClientIdentifierWritePlatformServiceJpaRepositoryImpl` |
| **Split up** (FINERACT-3161 and similar) | `ClientWritePlatformServiceJpaRepositoryImpl` (−1022), `LoanReadPlatformServiceImpl` (−1685), `SavingsAccountReadPlatformServiceImpl` (−1077), `ClientFamilyMembersWritePlatformServiceImpl` (−195), `OfficeWritePlatformServiceJpaRepositoryImpl` (−140) |
| **Renamed or moved module** | `JournalEntryWritePlatformServiceImpl` (already known), deposit product services → `fineract-savings` |
| **Large behaviour changes** | `SavingsAccountWritePlatformServiceJpaRepositoryImpl` (+345), `AppUserWritePlatformServiceJpaRepositoryImpl` (+218), `AuditReadPlatformServiceImpl` (+226), `JournalEntryReadPlatformServiceImpl` (+196) |
| Unchanged | `TwoFactorServiceImpl`, `AccountNumberFormatWritePlatformServiceJpaRepositoryImpl` |

Where upstream deleted or split a service, the `@ConditionalOnMissingBean` seam no longer has
anything to replace. Upstream code then reaches the work through new command handlers or smaller services, and **bypasses the twin**. That
compiles cleanly and fails silently, so every Micropay behaviour in those twins (client, address,
identifier, charge, loan read, savings read) has to be moved to the new upstream structure, using
seams on the new classes or new twins.

## Approach

Same method as the October merge: a `merge/upstream` branch (in its own worktree, `D:\projects\micropay\fineract-merge`, so `micropay` stays usable), in steps, re-syncing twins after each step.

**Step 1: `b19d1fbf46`** (2026-10-29, the merge of the 1.16.1 release into develop): 309 commits,
**20 conflicts**. Most of it is the 1.16.x release; this gives a known-good point early.

**Step 2: `upstream/develop`**: the remaining ~1,135 commits, about 90 conflicts, plus the command-dispatcher
migrations and service splits. If this proves too large, add a midpoint just after FINERACT-3306
(2026-11-17), which already includes both sign-in fixes.

For each step:

1. First step: `git worktree add ../fineract-merge -b merge/upstream micropay`; then `git merge <step>` in that worktree.
2. Resolve conflicts. Default rule: take upstream's structure and re-apply the Micropay change on top.
   Check each resolution against `fork-patch-set.md` §3 (residual in-place changes) and §4 (bug fixes kept in place);
   drop a §4 fix if upstream now has an equivalent.
3. Run `Show-TwinDrift.ps1 -From <prev step> -To <step>` and re-apply upstream hunks to the twins. For each
   deleted or split original, find where its logic went upstream, then decide: seam on the new class, new twin, or drop it because
   upstream now covers it.
4. Liquibase:
   - **Collisions:** confirm no id or `logicalFilePath` clashes between upstream's 88 changed changelogs and
     `custom/micropay/platform/db`.
   - **FINERACT-3416:** run its new DML safety check over the Micropay changelogs.
   - **Checksum:** re-check `0217_force_withdrawal_configs.xml`.
5. Build: `./gradlew build -x test` → unit tests → Error Prone clean (see commit `94ae345c81`).
6. Verify per `fork-patch-set.md` §6: start the right server (§6.1), API smoke test (§6.2), fork integration
   tests (§6.3), and the staff UI end-to-end (§6.4).
7. Commit the step, then update the baseline numbers in `fork-patch-set.md`.

After the last step:
- **Sign-in:** re-check the sign-in hardening in `docs/micropay/production-hardening.md`.
  - Login lockout: upstream changed `AppUser` and `SecurityConfig` (FINERACT-2968 request matchers).
  - Two-factor: `TwoFactorApiResource` conflicts.
- **Token sign-in:** re-run the `feature/oidc-signin` end-to-end in both token modes.

## Risks to watch

- **Silent bypass of twins** (see above). This is the main risk; the integration tests in §6.3 and the staff UI end-to-end are the safety net.
- **Command dispatcher:** fork-added `CommandWrapperBuilder` methods (+41) conflict with upstream's move away from
  the old command builder for charges, addresses and clients.
- **Accounting:** conflicts in the accounting processors and `AccountingProcessorHelperImpl` touch money paths. Review
  them line by line and re-run the journal-entry and treasury tests.
- **Database upgrade:** upstream changelogs run against existing Micropay tenant databases. Test the upgrade on a copy of a
  real database, not just on a fresh schema.
- **Frontend contract:** upstream API resources and DTOs that Micropay extended (`ClientsApiResource`, `LoansApiResource`,
  `UsersApiResource`, `SavingsAccountData`) must keep the fields the staff UI uses.

## Decisions (2026-12-14)

1. **Target:** go all the way to `upstream/develop`, not a midpoint.
2. **Services upstream moved to the command dispatcher or split:** adapt Micropay's behaviour to
   the new architecture, using seams or replacements on the new handlers and services. Do not keep
   twins of the old services.
3. **Accounting:** resolve conflicts in the accounting processors, `AccountingProcessorHelperImpl`, journal
   entries and treasury paths, then **pause for a joint review with the user** before committing the step.

## Done when

- **Build:** green, with the Micropay unit and integration tests passing.
- **Verification:** the §6 smoke tests and staff UI end-to-end pass.
- **Database:** the upgrade succeeds on a copy of a production-like database.
- **Fork inventory:** `fork-patch-set.md` is updated to the new baseline.
- **Release:** `micropay` is fast-forwarded to `merge/upstream`, after review and not before.

## Step 1 log (`b19d1fbf46`): in progress

Working tree: `D:\projects\micropay\fineract-merge`, branch `merge/upstream`, merge not yet committed.

### Conflict resolutions (20 files)

| Area | Resolution |
|---|---|
| Deposit product validity dates (`DepositProductData`, `FixedDepositProductData`, `RecurringDepositProductData`, `DepositProductAssembler`, `FixedDepositProduct`) | Upstream FINERACT-1183 built the same feature for FD/RD: same JSON fields, same `savingsProduct.active` / `inActive` status values. **Upstream's version is adopted for FD/RD.** Micropay's stays for plain savings products, which upstream does not cover. The `start_date` / `close_date` mapping stays only on `SavingsProduct`, and the duplicate fields were removed from `FixedDepositProduct`. |
| `CashierTransactionDataValidator` | Upstream's rewrite (Java-side time checks, overlap rules) is the base. Micropay's cash rules are re-applied on top of upstream's on-duty lookup: active cashier required, overdraw check gated by `prevent-cashier-overdraw`, `validateCashOut`. Upstream's tests run with overdraw on; Micropay's tests moved to `CashierTransactionDataValidatorCashRulesTest`. |
| `RecurringDepositAccount` interest | Upstream's "rate chart overridden" path is kept. Micropay's error when no chart covers the date now applies only when there is also no nominal rate. |
| `Loan` NPA | Micropay's deliberate-NPA methods are kept, and upstream's `clearNpa()` (FINERACT-2999, clear NPA on settlement) is added. |
| `logback-spring.xml` | Upstream's file is taken whole. It fixes the same Logback 1.5 problem Micropay had worked around, so it is one fewer fork patch. |
| `WorkingCapitalLoan.account_no` | Length 34 (Micropay), nullable/unique as upstream now handles it (changelog `0092`). This is safe on PostgreSQL. |
| `SavingsAccount` / `SavingsAccountTransaction` | Transaction time (upstream) combined with transaction type (Micropay). A typed + timed `withdrawal` factory was added. |
| Smaller | `LoansApiResource` (both sets of params and commands), `SavingsAccountDomainService` (both), `ReportsTest` count 82, imports. `RoleWritePlatformServiceJpaRepositoryImplTest`: Micropay's version moved to `…DuplicateNameTest`. |

### Twin re-sync (12 services)

Office write, teller write, search, FD/RD product write, app user write, loan read, charge read, savings account
read/write, savings domain service, savings product read. The charge and savings product reads moved to upstream's Java
office-visibility filter, because upstream removed `getSQLWhereClauseForProductIDsForUserOffice_ifGlobalConfigEnabled`.

### For the joint review (money paths)

1. `RecurringDepositAccount.getEffectiveInterestRateAsFraction`: merged interest-rate logic.
2. `MicropaySavingsAccountWritePlatformServiceJpaRepositoryImpl`:
   - Withdrawal fees are now undone by refNo (upstream), and the channel-limit release is kept.
   - `applyChargeDue` now pays one installment per call (upstream FINERACT-2836), with Micropay's paused-collection and closed-hold skips.
3. `CashBasedAccountingProcessorForSavings`: import-only conflict (upstream `TaxPaymentDTO`); check the auto-merged body.
4. `Loan.clearNpa()` on settlement: should it also clear Micropay's deliberate-NPA fields?

### Decided (2026-12-14): duplicate Liquibase columns, option (a) applied

Upstream `0275_add_deposit_product_validity_dates` adds `m_savings_product.start_date` / `close_date`. Micropay's
`micropay_3000_02` already added them. Upstream changelogs run first (`db.changelog-master.xml` line 33 vs 38), so on
an existing Micropay database `0275` fails with "column already exists"; on a fresh one `micropay_3000_02` fails.
Options:
- **(a) Recommended:** add a `preConditions onFail="MARK_RAN"` (columns do not exist) to upstream `0275`, as a recorded
  exception to "never edit upstream changelogs" (preconditions are not part of the checksum), and the same guard to
  `micropay_3000_02`.
- **(b)** Keep both files untouched and run a pre-upgrade SQL that marks `0275` as run in `DATABASECHANGELOG`.

### Also noted

- Upstream `0260` deletes the `force-withdrawal-on-savings-account-limit` setting and folds its value into
  `allow-force-withdrawal-on-savings-account`. The backend is consistent; check the staff UI for the old name.

### Joint accounting review: decisions (2026-12-14)

1. VAT on savings charges (FINERACT-2744): accepted as upstream behaviour. **Go-live check:** list the production savings
   charges that carry a tax group; their fee income will be posted net of tax from this release.
2. Withdrawal-fee undo by refNo, with the channel-limit release: accepted.
3. `applyChargeDue` one installment per call, with the paused-collection and closed-hold skips: accepted.
4. Recurring-deposit interest: kept as merged (with no chart but a nominal rate, use the nominal rate).
5. Deliberate-NPA details stay on a settled loan (audit trail); only `isNpa` is cleared.

### Step 1 unit tests (2026-12-14)

All 18 Micropay test modules and the touched upstream tests pass after two test fixes:

- Cashier cash rules test: stubs upstream's on-duty cashier lookup instead of the old single-row query.
- Savings write twin test: follows FINERACT-2639 (accounts loaded in user scope, office check on pay charge) and
  FINERACT-2705. **Accounting change to note:** the interest-posting job, for a cash-based savings product, now debits
  interest on savings (expense), not interest payable, which cash products do not map; cash overdraft interest now
  credits income from interest, not interest receivable. Accrual products are unchanged.

## Where we stopped (2026-12-14, end of day)

Worktree `D:\projects\micropay\fineract-merge`, branch `merge/upstream`.

- Step 1 is committed: `42624d4073` (merge to b19d1fbf46) and `72e5405534` (test fixes). The unit tests pass.
- Step 2 (`git merge upstream/develop`, 7b90ff0d09, 1,135 commits) is **in progress and not committed**. All 96
  conflicts are resolved and staged. Do not run `git merge --abort`, which would throw this work away.
- The working notes are in `custom/micropay/docs/merge-step2/` (these are not part of the merge; delete them before
  the final commit or keep them as docs):
  - `notes-money.md`, `notes-loancharge.md`, `notes-client.md` and `notes-infra.md` hold each area's decisions and
    the joint-review items.
  - `twin-drift-step2.txt` is the drift report for the Micropay service copies.
  - `deleted-micropay/` holds the Micropay versions of the files that upstream deleted.
- Security fix applied: upstream FINERACT-2240 and 2298 dropped the read-permission checks from `ChargesApiResource`
  and `StandingInstructionApiResource`. Both checks were put back.
- A main-code compile was started after `spotlessApply`. Its log is in the scratchpad (`c2-1.log`); rerun it if
  that file is gone.

### Next, in order

1. Compile with `./gradlew compileJava --continue --max-workers=2` and list the broken twins.
2. Rework the twins to upstream's new architecture (decision 2):
   - user write (keep password history, TOTP and lockout);
   - charge read and write (`ChargeReadService` and `ChargeWriteService`; keep tiers; allow amount 0 for tiered;
     put back the office-scoped reads);
   - client identifier (`ClientIdentifierWriteService`) and address (`AddressDomainService`);
   - office (save the branch profile through `OfficeWriteService`);
   - family members and client write;
   - journal entry read and write (`createdDate`, entry source, `validateForOpeningBalance`);
   - savings read and write (`SavingsAccountCharge.createNew`, FINERACT-3047, 3195, 2797, 2908);
   - savings, FD and RD product write (lock-in validation and charge currency check);
   - payment type write (an omitted field keeps its value).
3. Fix the tests:
   - delete or move `ChargeDefinitionCommandFromApiJsonDeserializerUpdateTest`;
   - `JobDetailDataJsonFormatTest`;
   - `MicropayClientDataValidatorTest`;
   - `ClientTest` (postal code length).
4. Joint review of the items in the `notes-*.md` files:
   - savings reversals now mirror the stored entries;
   - a client charge paid from savings now debits liability transfer, including cross-branch;
   - withhold tax is now posted;
   - zero-amount journal lines are now rejected;
   - the repayment and cashier checks are restored in `LoanTransactionWritePlatformServiceImpl`;
   - shares bought from savings versus the payment-type GL route.
5. Commit step 2, run the unit tests, check the client JSON shape against the web app, and update `fork-patch-set.md`.

## Step 2 committed (2026-12-14)

The merge of `upstream/develop` (`7b90ff0d09`) is committed on `merge/upstream`. Twins are reworked, all unit tests
pass and the joint review is done (decisions in `merge-step2/progress-twins.md`). Still to do before `micropay` is
fast-forwarded: client JSON against the web app, `fork-patch-set.md`, the §6 server smoke tests and staff UI end-to-end,
and the database upgrade on a copy of a production-like database.

## Server start and API smoke test (2026-12-14)

Boot jar `micropay-fineract-boot-1.17.0-SNAPSHOT.jar` (`-Dspring.profiles.active=test`), run on **copies** of the dev
databases so `fineract_default` stays usable from `micropay`: `fineract_tenants_merge` (its connection row points at
`fineract_merge_default`) and `fineract_merge_default`, made with `pg_dump | pg_restore`. Start with
`FINERACT_HIKARI_JDBC_URL=jdbc:postgresql://localhost:5432/fineract_tenants_merge`.

- Started in 73 s, no ERROR lines. Liquibase ran 155 changesets (2944 -> 3099); upstream `0275` was `MARK_RAN` by the
  new precondition, as intended.
- `MicropayReplacementReport`: 15 Micropay auto-configurations, 44 upstream interfaces replaced, none missing.
- `Invoke-ApiSmoke.ps1 -Baseline`: 308 endpoints, **PASS 238 / WARN 1 / FAIL 0 / SKIP 69**. No 5xx, no 404.
  - The SKIPs are data, not code: the dev tenant now has 0 loans, 0 charges, 0 loan products and no treasury
    records (checked in both `fineract_default` and the copy), so their `{id}` paths cannot be resolved. The
    Oct baseline was taken when that data existed.
  - Two 200 -> 403, both domain rules on this data: `/accountnumberformats/preview` (office 1 has no office code;
    allow-listed) and `/treasury/trust/asset-breakdown?asOfDate=2026-10-16` (no trust reconciliation of that date).
  - NEW: the four `/transactionbatches` endpoints (200).
- Still to do: the smoke test on a tenant with loans, charges and treasury data (or after the fork ITs, which
  create some), the fork ITs, the web-app e2e, and the upgrade on a copy of a production-like database.

## Fork integration tests (2026-12-14)

Run against the merged server on the database copies (`:custom:micropay:test:integration:test`, 17 classes).

To compile, the module had to follow upstream FINERACT-2967 (REST Assured and the old helpers removed):
REST Assured dependency dropped; `ClientHelper` -> `ClientRequestBuilders` / `ClientTestData`, `AccountHelper` ->
`FeignAccountHelper`, `GlobalConfigurationHelper` -> `FeignGlobalConfigurationHelper`; charge models
`ChargeRequest` / `GetChargesResponse` / `GetChargeTier` -> `ChargeCreateRequest` / `ChargeData` / `ChargeTierData`.

First run: 118 tests, 59 failed, 2 skipped.

**Merge regression, fixed:** upstream FINERACT-2968 added `GET /api/*/tellers/** -> READ_TELLER` to
`ApiAuthorizationRules`, which refused users who only hold Micropay's `READ_MY_CASHIER` before the service's own
self-read check ran. Added rules for `/tellers`, `/tellers/*`, `/tellers/*/cashiers`, `/tellers/*/cashiers/*` that
accept `READ_TELLER` or `READ_MY_CASHIER` (the cashier template keeps its in-code `READ_TELLER` check).
`CashierSelfReadIntegrationTest.userWithoutCashierReadPermissionGets403` now also accepts the URL-level 403, which
has no Fineract JSON body. After the fix: `CashierSelfReadIntegrationTest` 5/5. Checked the other Micropay read
permissions (`VIEW_ORGANIZATION_AUDIT`, cross-branch, treasury, cash pay-in/out/variance): none is blocked by a URL
rule.

**Not caused by the merge** (same on `micropay`):
- 49 failures: client creation rejected by Micropay's onboarding rules. Upstream's `FeignLoanTestBase` /
  `FeignClientHelper` send no identifier (Micropay requires one for a person), and the tenant has had mandatory
  MOBILE and EMAIL contact types since 2026-10-29, which no test helper sends. Affects `BatchApiTest`,
  `FeignClientLifecycleTest`, `TieredChargesTest`, `OrganizationWideAuditViewIntegrationTest`,
  `CrossBranchClientVisibilityIntegrationTest`, `ReportsTest`.
- Deleting a client fails on `fk_client_risk_score_client`: the fraud module scores every client and nothing
  removes the score on delete (**product bug**, `FeignClientLifecycleTest` delete tests).
- `ReportsTest.listReports` expects exactly 82 reports; the dev tenant had 88 before the upgrade (91 after: the
  upgrade adds 3).
- `TreasuryTransferIntegrationTest`: the test receives with the sending user, which the product forbids.
- `TreasuryHoldingIntegrationTest`: an earlier test left business dates enabled at 2026-03-02.

### Pre-existing failures fixed (2026-12-14)

Rerun on the merged server (database copies): **118 tests, 0 failures, 2 skipped** (Pentaho report; the web-hook
echo test, `@Disabled` because its echo service no longer exists).

- **Product fix:** `micropay_fraud_0010_client_delete_cascade.xml`: `m_client_risk_score` and
  `m_client_risk_score_history` now go with their client (`ON DELETE CASCADE`). Every client is scored on create,
  so any delete of a draft or pending client failed on `fk_client_risk_score_client`. Scores are derived data; the
  user-entered data (identifiers, contacts, ...) still blocks a delete (`ClientDeleteAssociatedDataValidator`).
- `MicropayClientHelper.withOnboardingDefaults` (for `PostClientsRequest` and for a raw batch JSON body): an
  identifier for a person and one contact per active mandatory contact type, values generated to match the type's
  regex. Used by the Micropay Feign helper, `BatchApiTest` (its `createClient` overrides and batch create-client
  requests) and `ReportsTest`. The test delete helper removes contacts as well as identifiers first.
- `BatchApiTest`: a client created inactive is a Micropay draft, so a submit step is added between create and
  activate (`executeSubmittingDrafts`, which drops the submit responses so the upstream response indices hold);
  clients for loans are activated on upstream's default date, not today.
- `ReportsTest.listReports`: checks named stock and Micropay reports instead of an exact count.
- `TreasuryTransferIntegrationTest`: a third user receives (the sender may not).
- `TreasuryHoldingIntegrationTest`: the business date moves to 16 March before the 13 March price is posted (a price
  may not be dated after the business date, a rule added with the Feign move).

### Smoke test rerun after the fork ITs (2026-12-14)

308 endpoints, **PASS 269 / WARN 1 / FAIL 0 / SKIP 38**, no 5xx, no 404. The ITs' data resolved the loan, charge,
loan product, collateral, delinquency and most treasury paths that were skipped before (PASS 238 -> 269). The 38
SKIPs are record types the ITs do not create (accounting rules, customer classes, datatables, FD products, standing
instructions, workflow definitions, some treasury records). Status changes against the Oct baseline are the same two
domain-rule 403s as before (`/accountnumberformats/preview`, `/treasury/trust/asset-breakdown`); the script exits 1
because it counts any baseline change.

### Web-app e2e (2026-12-14)

`mifos-web-next` (`feature/oidc-signin`, `apps/web`) against the merged server on the database copies, maker-checker
on `CREATE_LOAN` set on the copy: **7 passed** (`auth.setup`, 6 approval-workflow tests). Run from `apps/web` with
`node node_modules/@playwright/test/cli.js test --project=chromium`: the `test:e2e` script looks for Playwright in the
repo root's `node_modules`, where pnpm does not put it here. Playwright 1.65.2 needed its Chromium build 1255
(`playwright install chromium`).

## Database upgrade on a production-like copy (2026-12-14)

Source: `D:\projects\micropay\fineract-existing-proof.dump` (tenant `fineract_default`, dumped 2026-10-09, before the
JDK 25 merge: 2141 changesets; 3 clients, 5 loans, 5 savings accounts, 2447 journal entries). Restored into
`fineract_upgrade_proof`, with `fineract_tenants_upgrade_proof` (copy of the dev tenant store) pointing at it. Server:
the merged boot jar, default profile (no `test`).

- Started in 72 s, no ERROR lines; `MicropayReplacementReport` 44 replacements, none missing.
- Liquibase: **953 changesets executed, 7 `MARK_RAN`**, 3101 in total. The `MARK_RAN` ones are upstream's own
  preconditions (0242 report parameters x2, 0287 API-authorization permissions, two `0002_permissions`,
  `0054_wc_loan_delinquency_reset`) and our `0275` guard (columns already added by `micropay_3000_02`). The fraud
  cascade changesets ran.
- Data unchanged by the upgrade: GL totals and entry counts per account and entry type, every loan's principal and
  outstanding amounts, every savings balance, every client's status and account number are identical before and
  after.
- `Invoke-ApiSmoke.ps1`: 308 endpoints, **PASS 252 / WARN 1 / FAIL 0 / SKIP 55** (the WARN is the trust reconciliation
  403). Every loan (with associations and the repayment template), savings account and client also reads back 200.
