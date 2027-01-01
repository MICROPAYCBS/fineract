# Micropay fork patch set (Category C)

This is the inventory of what the `micropay` branch still changes **inside upstream-owned
directories** after the Category A moves and Category B replacements. These files are the
merge-conflict surface when pulling `upstream/develop`; everything else lives under
`custom/micropay/` and merges cleanly.

Baseline: `upstream/develop` `7b90ff0d09` (2026-12-11), merged on `merge/upstream` in two steps
(`42624d4073` to `b19d1fbf46`, the 1.16.1 release merge; `3f64ed4962` to `7b90ff0d09`), see
`upstream-merge-plan.md`. Prior baselines: `origin/develop` `71681f2d88` (JDK 25 / Boot 4.1),
pre-JDK-25 `3c97339d9c`, Apache Fineract 1.15.0 `f188505b8b`.

The treasury module (`custom/micropay/treasury`, P1.1 to P4.3) adds nothing to this inventory: it lives
entirely under `custom/micropay/`, reads upstream tables through its own SQL and repositories, posts
through the upstream journal entry services, and its Liquibase changelogs (0001 to 0016) only add
`m_treasury_*` tables, permissions, jobs, reports and indexes. It patches no upstream file.

Regenerate the raw numbers at any time (PowerShell, from the repo root):

```powershell
$mb = '7b90ff0d09'
git diff $mb --name-status -M | Where-Object { $_ -notmatch "`tcustom/" }   # A/M/D per file
git diff $mb --numstat     | Where-Object { $_ -notmatch "`tcustom/" }      # +/- per file
```

## Headline numbers

| | Before (plan, Oct 2026) | After JDK 25 / Boot 4.1 merge | After Dec 2026 merge (`7b90ff0d09`) |
| --- | ---: | ---: | ---: |
| Upstream files modified | 369 | 285 | 344 |
| Fork-added files under upstream dirs | 841 | 385 (of which 39 are `docs/**` and 3 `scripts/**`) | 434 (of which 88 are `docs/**` and 4 `scripts/**`) |
| Liquibase changelogs under `fineract-provider` | 220 | 1 (`0217_force_withdrawal_configs.xml` validCheckSum only; all other Micropay changelogs live in `custom/micropay/platform/db`, `workflow/starter`) | 2 (`0217` validCheckSum; `0275` column-exists precondition, §3.6) |
| `CommandWrapperBuilder` additions | +63 methods | +41 methods (callers still in upstream API resources, see below) | +41 methods |
| `GlobalConfigurationConstants` / `ConfigurationDomainService` additions | +17 keys / +14 methods | 0 (Micropay keys live in `MicropayGlobalConfigurationConstants` / `MicropayConfigurationService`) | 0 |
| Service impls modified in place | 75 | 22 carry a one-line seam annotation; behaviour changes left in place are the bug fixes in §4 | 19 seam annotations (upstream deleted the address write and client identifier write impls); the new decorators need none (§1.1) |

Upstream files modified or added, by module (Dec 2026): `fineract-provider` 334 (includes fork-added
files under that tree), `fineract-core` 122, `docs` 88, `fineract-savings` 70, `fineract-security` 35,
`fineract-loan` 27, `fineract-branch` 22, `fineract-accounting` 18, `fineract-charge` 17,
`fineract-shares` 5, `fineract-document` 5, `scripts` 4, `fineract-working-capital-loan` 3,
`fineract-report` 3, `fineract-account-transfer` 3, `fineract-client` 2, `fineract-client-feign` 2, one each
in `integration-tests`, `fineract-war`, `fineract-validation`, `fineract-progressive-loan`,
`fineract-avro-schemas`, `kubernetes`, `config`, `buildSrc`, root `build.gradle`, `README.md`, `LICENSE`,
`NOTICE_SOURCE`, `NOTICE_RELEASE`, `MICROPAY_LICENSETEXT.md`, `MICROPAY_MODIFICATIONS_LICENSETEXT.md`,
`.gitignore`, `.gitattributes`, `.cursor`.

## 1. Seams added to upstream (small, upstream-PR candidates)

These are the only edits made to upstream service implementations. They change no behaviour and
are the kind of change upstream already uses (13 pre-existing usages of the same annotation form,
e.g. `NoteWritePlatformServiceImpl`).

### 1.1 `@ConditionalOnMissingBean(value = <Iface>.class, ignored = <Impl>.class)` on `@Service` impls

| Module | Implementation | Replaced by |
| --- | --- | --- |
| fineract-accounting | `GLAccountWritePlatformServiceJpaRepositoryImpl` | `accounting/service` |
| fineract-document | `ImageReadPlatformServiceImpl` | seam only (fork change is `Optional` handling, kept in place) |
| fineract-provider | `AccountNumberFormatReadPlatformServiceImpl`, `AccountNumberFormatWritePlatformServiceJpaRepositoryImpl` | `infrastructure/service` |
| fineract-provider | `SmsCampaignWritePlatformServiceJpaImpl` | seam only (bug fix kept in place, see §4) |
| fineract-provider | `GenericDataServiceImpl`, `ReadReportingServiceImpl` | `infrastructure/service` |
| fineract-provider | `TwoFactorServiceImpl`, `TwoFactorConfigurationServiceImpl` | `security/service` |
| fineract-provider | `AddressReadPlatformServiceImpl` | `client/service` |
| fineract-provider | `ClientReadPlatformServiceImpl`, `ClientWritePlatformServiceJpaRepositoryImpl`, `ClientTemplateReadPlatformServiceImpl`, `ClientIdentifierReadPlatformServiceImpl`, `ClientFamilyMembersRead/WritePlatformServiceImpl` | `client/service` |
| fineract-provider | `LoanAccountDomainServiceJpa` | seam only (3-line hook, see §3) |
| fineract-provider | `SavingsAccountDomainServiceJpa` | `savings/service` |
| fineract-report | `ReportParameterTypeResolverImpl` | seam only (`loadParamDefaults` change kept in place) |

Dropped in the Dec 2026 merge: `AddressWritePlatformServiceImpl` and
`ClientIdentifierWritePlatformServiceJpaRepositoryImpl` (deleted upstream, FINERACT-2293 / 2294),
`CollectionSheetReadPlatformServiceImpl` (upstream fixed the PostgreSQL bug, FINERACT-2871; the file is
upstream's again).

Upstream's new services need no seam: `ChargeReadServiceImpl`, `ChargeWriteServiceImpl`,
`ClientIdentifierWriteServiceImpl` and `OfficeWriteServiceImpl` are registered by upstream configuration
beans that are skipped when another bean of the interface exists, and `AddressDomainServiceImpl` carries
upstream's own `@ConditionalOnMissingBean`. The Micropay `@Service` replaces each of them (§2).

### 1.2 `default` methods on upstream interfaces (fork-added operations)

Upstream interfaces gained fork-only operations as `default` methods that throw
`UnsupportedOperationException` (or delegate), so the restored upstream impl still compiles and the
Micropay twin overrides them:

`ClientWritePlatformService.submitClient` (`ClientIdentifierWritePlatformService.addClientIdentifiers` went
with the interface, which upstream deleted),
`TwoFactorService.createAccessTokenFromOTP(user, otp, ip, userAgent)` / `fetchActiveSessionsForUser` /
`revokeSessionForUser`, `TwoFactorConfigurationService.isTotpDeliveryEnabled` / `getDeliveryMethod`,
`AccountNumberFormatReadPlatformService.previewAccountNumber`,
`SavingsAccountDomainService.handleGlToSavings` / `handleSavingsToGl`,
`SavingsAccountWritePlatformService.glToSavings` / `savingsToGl`,
`JournalEntryWritePlatformService.updateJournalEntryNarration` / `…LineNarration` / `…LineNarrations`,
`JournalEntryReadPlatformService.retrieveAll(..., currencyCode, departmentId)`,
`TellerManagementReadPlatformService.retrieveCashierNetCash`,
`PaymentTypeReadService.retrieveActivePaymentTypes`,
`AppUserReadPlatformService.retrieveAllSearchTemplate`, `AppUserWritePlatformService.resetUserTotp`.

### 1.3 Additive overloads (upstream signatures re-added next to fork signatures)

So the restored upstream impls compile against fork-extended DTOs/entities:
`ReportParameterJoinData` 13-arg ctor, `ReportParameterData(Long, Long, String, String)`,
`AccountNumberFormatData(Long, EnumOptionData, EnumOptionData, String)`,
`ClientAddress.fromJson(isActive, client, address, type)`, `ClientFamilyMembers.fromJson(...)` without
email/address, `AddressData.instance(...)` 23-arg, `ClientData.instance(...)` 31-arg,
`Client.instance(..., CodeValue gender, ...)`, `Client.updateGender(CodeValue)`.

### 1.4 Hook / reporter interfaces

- `fineract-core/.../commands/service/ApprovalWorkflowHook`, `ApprovalWorkflowDecision`,
  `NoOpApprovalWorkflowHook` + the call in `PortfolioCommandSourceWritePlatformServiceImpl`
  (used by `workflow/service`).
- `fineract-core/.../infrastructure/core/monitoring/ServerExceptionReporter` + the call in
  `DefaultExceptionMapper` / `PlatformInternalServerExceptionMapper` (used by `monitoring/sentry`).
- `fineract-core/.../accountnumberformat/service/AccountNumberManualEntryValidator` +
  `NoOpAccountNumberManualEntryValidator` (used by `infrastructure/service`
  `MicropayAccountNumberManualEntryValidator`). Injected into `LoanAssemblerImpl`,
  `LoanAccountConfiguration`, `GroupingTypesWritePlatformServiceJpaRepositoryImpl`,
  `GroupConfiguration`, `SavingsAccountAssembler`, `WorkingCapitalLoanAssemblerImpl`.
- `fineract-core/.../interbranch/service/CrossBranchTransactionAccessService` +
  `NoOpCrossBranchTransactionAccessService` (used by `infrastructure/service`
  `MicropayCrossBranchTransactionAccessService`). Injected into
  `ClientChargeWritePlatformServiceImpl`, `LoanAccountDomainServiceJpa`, `ClientRepositoryWrapper`,
  `SavingsAccountRepositoryWrapper`, `LoanRepositoryWrapper`.
  Upstream loads accounts for every write within the user's own offices (FINERACT-2639). `findOneForTellerTransaction`
  in the last two also lets a user with `TRANSACT_CROSSOFFICE` through while cross-branch servicing is on. Only deposits,
  withdrawals and ordinary loan repayments use it; keep every other write on `findOneInUserScope`. `LoanTransaction`
  copies and `LoanJournalEntryPosterImpl` carry `transactionOffice`, so the cash is booked in the servicing branch.
- `fineract-provider/.../client/service/ClientIdentifierValidationService` +
  `NoOpClientIdentifierValidationService` (used by `client/service`
  `MicropayClientIdentifierValidationServiceImpl`). Injected into `ClientDataValidator`.
- `fineract-provider/.../savings/service/DepositAccountActivationFundingService` +
  `NoOpDepositAccountActivationFundingService` (used by `savings/service`
  `MicropayDepositAccountActivationFundingService`: `fundingSource` `TRANSFER`/`CASH` on the FD/RD activate command).
  Called from `FixedDepositAccountWritePlatformService.activateFDAccount` /
  `RecurringDepositAccountWritePlatformService.activateRDAccount` (upstream split the deposit account write service,
  FINERACT-3160) before the standard linked-account/no-payment-detail funding; injected through `SavingsConfiguration`. Its extra parameters are
  accepted by the new `DepositAccountTransactionDataValidator.validateActivation(command, additionalParameters)`
  overload (the one-argument form is unchanged).
- `CommandSourceService` (+5) maker-checker hook, `CommandStrategyProvider` (+2) batch strategy.
  After 1.15.0, `CommandSourceService` threads `JsonCommand` into `validateMakerChecker` so the
  hook still receives the command extracted from `processCommandAndSaveResult`.
- `AccountingProcessorHelper` gained savings/client/GL methods that live on
  `AccountingProcessorHelperImpl` (`getLinkedGLAccountForSavingsProduct`,
  `createDebit/CreditJournalEntryForSavings`, `createDebit/CreditJournalEntryForClientPayments`,
  `getGLAccountById`, `createSavingsJournalReplacingReference`) so
  `InterBranchAccountingHelper` and the savings processors keep compiling against the interface.

### 1.5 Interface injection in API resources

- `fineract-provider/.../client/api/ClientAddressApiResource` injects `AddressReadPlatformService`
  instead of the concrete `AddressReadPlatformServiceImpl`, so the `client/service` twin
  (`MicropayAddressReadPlatformServiceImpl`) is the bean the resource sees. Without it the upstream
  impl was instantiated next to the twin and the `MicropayReplacementReport` startup check failed.
  Since the Dec 2026 merge upstream's own resource injects the interface, so this is no longer a fork change.

## 2. Replaced services (Micropay twins that must be re-synced on upstream change)

| Micropay module | Twin of upstream impl |
| --- | --- |
| accounting/service | `JournalEntryWritePlatformServiceJpaRepositoryImpl`, `JournalEntryReadPlatformServiceImpl`, `GLAccountWritePlatformServiceJpaRepositoryImpl` |
| client/service | `ClientWritePlatformServiceJpaRepositoryImpl` (facade: lifecycle and assignment delegate to upstream) + `ClientCreateUpdateWritePlatformService` (copy, as `MicropayClientCreateUpdateWriteService`), `ClientReadPlatformServiceImpl`, `ClientTemplateReadPlatformServiceImpl`, `ClientIdentifierWriteServiceImpl` (decorator), `ClientIdentifierReadPlatformServiceImpl`, `ClientFamilyMembersWritePlatformServiceImpl`, `ClientFamilyMembersReadPlatformServiceImpl`, `AddressDomainServiceImpl` (decorator), `AddressReadPlatformServiceImpl` |
| infrastructure/service | `AccountNumberFormatWritePlatformServiceJpaRepositoryImpl`, `AccountNumberFormatReadPlatformServiceImpl`, `ReadReportingServiceImpl`, `GenericDataServiceImpl` |
| loan/service | `LoanReadPlatformServiceImpl` (thin facade, like upstream's), `LoanProductWritePlatformServiceJpaRepositoryImpl` |
| organisation/service | `OfficeReadPlatformServiceImpl`, `OfficeWriteServiceImpl` (decorator), `TellerManagementReadPlatformServiceImpl`, `TellerWritePlatformServiceJpaImpl`, `ChargeReadServiceImpl` (copy + tiers), `ChargeWriteServiceImpl` (decorator, rules in `ChargeTierRules`), `PaymentTypeWriteServiceImpl`, `SearchReadServiceImpl` |
| savings/service | `SavingsAccountWritePlatformServiceJpaRepositoryImpl`, `SavingsAccountReadPlatformServiceImpl`, `SavingsAccountDomainServiceJpa`, `SavingsProductWritePlatformServiceJpaRepositoryImpl`, `SavingsProductReadPlatformServiceImpl`, `DepositProductReadPlatformServiceImpl`, `FixedDepositProductWritePlatformServiceJpaRepositoryImpl`, `RecurringDepositProductWritePlatformServiceJpaRepositoryImpl`, `ShareAccountWritePlatformServiceJpaRepositoryImpl` |
| security/service | `AppUserReadPlatformServiceImpl`, `AppUserWritePlatformServiceJpaRepositoryImpl`, `RoleWritePlatformServiceJpaRepositoryImpl` (subclass; copy of `updateRolePermissions` only), `AuditReadPlatformServiceImpl`, `TwoFactorServiceImpl`, `TwoFactorConfigurationServiceImpl` |

User and role changes follow `MicropayUserAccessRules` (security/service), also when a checker approves them:

- Users are managed only within the caller's office and the offices below it.
- Any ordinary role or permission may be given, held or not. Upstream lets a user add only permissions they hold
  (FINERACT-3340), which does not fit IT administrators; the twin replaces that rule.
- Protected: `ALL_FUNCTIONS`, `CHECKER_SUPER_USER`, `BYPASS_TWOFACTOR` and every non-`READ_` permission on users, roles and
  permissions (with their `_CHECKER`). Only `ALL_FUNCTIONS` may give these, or change a role or user that has one. Do not
  put `CHANGEPWD_USER` in ordinary roles: users change their own password without it.
- Without `ALL_FUNCTIONS`, nobody adds permissions to a role they hold.

Users under maker-checker (`CREATE_USER`, `UPDATE_USER`, `CHANGEPWD_USER`), with approval workflows if they are enabled:

- A request without a password waits for approval. One with a password for someone else is refused, because passwords are
  not stored. Users always change their own details and password without approval.
- A new user must be sent with `sendPasswordToEmail: true`. The password is generated and emailed when the user is approved.
- An approved update is checked against the maker's `UPDATE_USER`, and against the access rules of the checker.

The share account twin differs from upstream on purpose:

- Undoing an approval frees the product's subscribed shares and puts money taken from savings back into the savings
  account, on the business date. A withdrawal fee charged on the way out is not refunded.
- Closing an account frees its shares too.
- A redemption fee is booked once; upstream books it twice against equity.

Re-sync procedure after an upstream merge: run
`.\custom\micropay\tools\Show-TwinDrift.ps1 -From <prev-step> -To <step>`
then `git diff <old-upstream>:<upstream path> <new-upstream>:<upstream path>`
and apply the hunks to the `Micropay…` twin. Compare the **step commits**
(`f188505b8b` / `3c97339d9c`, not `HEAD`) so fork seams such as `@ConditionalOnMissingBean` are not
counted as drift. Step 1 (1.15.0) re-synced `ClientReadPlatformServiceImpl`,
`ClientFamilyMembersReadPlatformServiceImpl`, `LoanReadPlatformServiceImpl`,
`OfficeReadPlatformServiceImpl`, `SavingsAccountWritePlatformServiceJpaRepositoryImpl`,
`SavingsAccountDomainServiceJpa`, `AuditReadPlatformServiceImpl`. Step 2 (pre-JDK-25)
re-synced `ClientWritePlatformServiceJpaRepositoryImpl`, `ClientIdentifierReadPlatformServiceImpl`,
`AddressWritePlatformServiceImpl`, `LoanReadPlatformServiceImpl` (`FloatingRatesReadService`),
`TellerManagementReadPlatformServiceImpl`, `TellerWritePlatformServiceJpaImpl`,
`SavingsAccountWritePlatformServiceJpaRepositoryImpl`, `SavingsAccountDomainServiceJpa`,
`JournalEntryWritePlatformServiceJpaRepositoryImpl` (DTO package move +
`createJournalEntriesForLoanTransaction(AccountingBridgeDataDTO, boolean)`; upstream of
`JournalEntryWritePlatformServiceImpl`). Step 3 (`origin/develop` / JDK 25) re-synced
`ReadReportingServiceImpl` (untyped integer bind; below head office, `officeId` must be the user's own office or one under it, and defaults to the own office), `AppUserWritePlatformServiceJpaRepositoryImpl`
(office/staff check), `SearchReadServiceImpl` (transaction-search SQL/columns),
`ChargeReadPlatformServiceImpl` (WC loan charge-time filter),
`ChargeWritePlatformServiceJpaRepositoryImpl` (exists SQL),
`ClientFamilyMembersWritePlatformServiceImpl` (`relationshipId`),
`LoanReadPlatformServiceImpl` (`overpaidOnDate` on the timeline),
`GenericDataServiceImpl` (`jspecify` `@NonNull`), `TwoFactorConfigurationServiceImpl`
(`Reader.of`), plus the "Error occurred" log-message twins. The JournalEntry write impl
was renamed upstream to `JournalEntryWritePlatformServiceImpl` after 1.15.0; the script
diffs the old path at merge-base against the new path.

A **decorator** is a Micropay `@Service` that builds upstream's implementation with `new` and adds
Micropay's rules around it (it repeats upstream's cache evictions). It only needs re-syncing when
upstream changes the interface or the constructor, not on every change to the implementation.
**Copies** (all the others) need every upstream hunk.

Step 4 (Dec 2026, two merges to `7b90ff0d09`): step 1 (`b19d1fbf46`) re-synced the office write, teller
write, search, FD/RD product write, app user write, loan read, charge read, savings account read/write,
savings domain service and savings product read twins. Step 2 rebuilt the twins of services that upstream
deleted or split (command dispatcher, e.g. FINERACT-2240, 2293, 2294, 3154, 3160): charge read/write, client identifier,
address, office, client write, family members, app user write, audit read, savings read, loan read. It
re-synced journal entry read/write, savings write, savings domain, savings/FD/RD product write, loan
product write and payment type write. The per-twin details are in
`custom/micropay/docs/merge-step2/progress-twins.md`. Some Micropay behaviour had to move into upstream
classes, because upstream moved the code there: `SavingAccountMapper`, `SavingAccountMapperForInterestPosting`,
`SavingAccountMapperForLookup`, `LoanAccountDataMapper`, `LoanTemplateReadPlatformServiceImpl`,
`LoanTransactionsMapper`, `LoanTransactionDataReadServiceImpl`, `MusoniOverdueLoanScheduleMapper`
(each with the Micropay modification header).

## 3. Residual in-place changes (true Category C)

Grouped by why they cannot move. Counts are files (modified / fork-added under upstream dirs).

### 3.1 JPA entities, enums and `persistence.xml` (cannot move: scanned by upstream, columns on upstream tables)

- `Client` (TIN, alt phone/email, marital status, title, nationality, customer class, customer risk profile, sub-industry, draft status), `ClientIdentifier`, `ClientAddress` (primary flag), `ClientFamilyMembers` (email, address), `Address`; `Gender` enum, `ClientStatus` (draft).
- `Loan` (deliberate NPA, structured account number), `LoanProduct`, `Guarantor` (national id), `LoanTransaction`/`LoanAccountData`.
- `SavingsAccount`, `SavingsAccountCharge`, `SavingsAccountTransaction` (GL account), `SavingsProduct` (validity dates, channel links, charge override), `SavingsAccountTransactionType` (GL posting), `AccountTransferDetails`.
- `Charge` (+ `ChargeTier` entity), `JournalEntry` (line narration, department, transaction comment), `PaymentType` (+ `PaymentTypeHold`), `AppUser` (TOTP), `TFAccessToken` (sessions, ip/user-agent), `AccountNumberFormat` (+ `AccountNumberSequence`), `ScheduledJobDetail` (description), `Office` (branch profile), `Group`, `ShareAccount`/`ShareAccountTransaction`, `FineractEntityType`/`FineractEntityAccessType` (departments), `SelfServiceUserClientMapping`.
- `persistence.xml` is generated by `static-weaving.gradle` from 1.15.0 (FINERACT-2421). Checked-in
  module files (11 upstream + 4 custom) were deleted. Generated
  `build/tmp/compileJava/static-weaving/META-INF/persistence.xml` lists `ChargeTier`,
  `AccountNumberSequence`, and the workflow / glbalance / refdata / sequence entities.
- Alternative for the `Client` cluster (documented in the plan, not done): a Micropay-owned 1:1 satellite entity with its own read service. This is a redesign.

### 3.2 Response DTOs and API resources of existing endpoints (cannot move: frontend contract)

- DTOs: `ClientData`, `ClientIdentifierData`, `AddressData`, `LoanAccountData`, `LoanTransactionData` (+ `LoanTransactionDataV1.avsc`; `periodicAccrualPayoff` is set only on a periodic-accrual prepay template and is otherwise null), `SavingsAccountData`, `SavingsProductData`, `DepositProductData`, `ChargeData`, `GuarantorData`, `JournalEntryData`, `OfficeData`, `AppUserData`, `AuthenticatedUserData`, `JobDetailData`, `ResultsetColumnHeaderData`, `ReportParameterData`, `PaymentTypeData`, `CashierTransactionData`.
- API resources (+ Swagger twins): `ClientsApiResource` (+481), `LoansApiResource`, `LoanTransactionsApiResource`, `JournalEntriesApiResource`, `SavingsAccountsApiResource`, `SavingsAccountTransactionsApiResource`, `SavingsProductsApiResource`, `UsersApiResource`, `UserSessionsApiResource`, `UserSessionHistoryApiResource`, `AuthenticationApiResource`, `TwoFactorApiResource`, `AccountNumberFormatsApiResource`, `AuditsApiResource`, `DatatablesApiResource`, `ImagesApiResource`, `ChargesApiResource`, `TellerApiResource`, `GLAccountsApiResource`, `SchedulerJobApiConstants`.
- Cashier journal date range (Dec 2026): `TellerApiResource.getTransactionsForCashier` and `getTransactionsWithSummaryForCashier` read optional `fromdate` / `todate` query parameters (`yyyyMMdd`, inclusive, on the transaction date) and pass them to the read service, which until then always received `null`. `CashierTransactionsWithSummaryData` gains a nullable `periodSummary` (opening balance, the range's allocated / inward / outward / settled, closing balance), filled only when a date is given; the `sum*` and `netCash` fields stay all-time. The SQL lives in the twin `MicropayTellerManagementReadPlatformServiceImpl`.
- Cashier shortages and overages (Dec 2026, module code in `custom/micropay/organisation/service/.../cashvariance`, tables in `micropay_3109_cashier_cash_variance.xml`, maker-checker permissions and seeded GL accounts `MP-10013` / `MP-20011` in `micropay_3110_cash_variance_maker_checker_and_accounts.xml`; approval is the platform maker-checker on `DECLARE_CASHVARIANCE`, no upstream change needed for that): `AccountingConstants.FinancialActivity` gains `CASHIER_SHORTAGES` (104, asset) and `CASHIER_OVERAGES` (204, liability), and `FinancialActivityAccountDataValidator` accepts them; `CashierTxnType` gains `SHORTAGE` (106) and `OVERAGE` (107); `CashierTransactionsWithSummaryData` gains `sumCashShortage`, `sumCashOverage` (`withVariances`, which also corrects `netCash`) and `PeriodSummary.cashShortage` / `cashOverage`. Net cash is now allocated + inward + overage − outward − settled − shortage, computed in the twin `MicropayTellerManagementReadPlatformServiceImpl`.
- Cash payouts from a till (Dec 2026, module code in `custom/micropay/organisation/service/.../cashpayout`, table and permissions in `micropay_3111_cashier_cash_payout.xml`). A payout is an ordinary `OUTWARD_CASH_TXN` (104) cashier transaction with entity type `cashpayout`, so the till query and net cash need nothing new. One upstream touch: `CashierLegalTenderReadPlatformService.isCashierFundMovement` (fineract-provider) also loads the denominations of `cashpayout` rows.
- Cash pay-ins to a till (Dec 2026, same package, `/v1/cashpayins`, permissions and the `direction` column in `micropay_3112_cashier_cash_payin.xml`). A pay-in is an `INWARD_CASH_TXN` (103) with entity type `cashpayin`, debit Cash at teller, credit an income, asset or liability account (asset and liability accounts that a product posts to are refused, so control accounts stay in step). Same upstream touch: `isCashierFundMovement` also loads the denominations of `cashpayin` rows.
- Till rules (Dec 2026, only in the organisation twins and `TillPostingDates`, no upstream touch): till balances count every cash movement of the assignment whatever its date, customer cash from the first to the last day of the assignment, cash refunded on a loan as cash out, and a repayment replaced by reprocessing for the teller who took it. Allocations, settlements, payouts, pay-ins and variances are refused on a future date or in a closed accounting period of the branch. Teller and cashier changes and reads are limited to the user's own office hierarchy, and a cashier with cash transactions cannot be deleted. The advanced loan search and the group accounts in the search have the same office limit.
- These API resources are also why 41 methods remain in `CommandWrapperBuilder`: the upstream-modified resources call them. Moving them requires splitting the fork-added endpoints out into Micropay resource paths (frontend change).

### 3.3 Accounting processors and transaction DTOs (cannot move: concrete classes wired by `AccountingProcessorHelper`)

`AccountingProcessorHelper`, `CashBasedAccountingProcessorFor{Loan,Savings,Shares,ClientTransactions}`,
`AccrualBasedAccountingProcessorForLoan`, `*TransactionDTO`, `JournalEntryWritePlatformService`
(interbranch posting, GL-to-savings, shares paid from savings, department on P&L lines).
Fork-added helpers that these call remain under `fineract-provider/.../infrastructure/interbranch/service`
(`InterBranchAccountingHelper`) and `fineract-core/.../infrastructure/interbranch`.

Money-path decisions from the Dec 2026 joint review (details in `merge-step2/progress-twins.md`):

- `CashBasedAccountingProcessorForClientTransactions`: a client charge paid from savings is booked entirely
  at the client's home office, with no inter-branch clearing bridge (`isCrossBranch` is false when
  `isSavingsFunded()`).
- `AccountingProcessorHelperImpl.populateSharesDtoFromMap`: a share purchase with `useSavings` ignores the
  payment type, so the debit goes to savings control, not the payment type's fund source.
- `SavingsSchedularInterestPoster` (fineract-savings): interest-posting legs take their GL accounts from the
  product mapping (`SavingsInterestPostingLegs`); when a leg's account is not mapped, the interest is
  posted without journal entries and a warning is logged (it used to be skipped silently, and the merge
  had briefly left it writing no entries at all).

### 3.4 Fork-added groups still under upstream dirs because an upstream-existing file references them

| Group | Files (A/M) | Blocking upstream references |
| --- | ---: | --- |
| Client sub-entities (titles, contact types, identity types, contacts, income sources, compliance profile, UBO/AML, draft submit) | 106 / 39 | `ClientData`, `ClientIdentifierData`, `ClientIdentifiersApiResource`, `ClientsApiResource`, `ClientDataValidator`, `ClientMapper`, `Gender` enum, `ClientIdentifierValidationService` |
| Savings payment channels, channel limits, fee holds, legal tender lines | 58 / 41 | `SavingsProductData`, `SavingsAccountTransactionsApiResource`, `SavingsProductsApiResource`, `SavingsAccountCharge`, `SavingsPaymentChannelFeeHoldService` ↔ `PaymentTypeHold` |
| Interbranch servicing (GL rules, office servicing access, helper) | 25 / 0 | accounting processors, `ClientRepositoryWrapper`, `SearchingClientRepositoryImpl`, `LoanAccountDomainServiceJpa` |
| Structured account numbers (`AccountNumberStructuredGenerationService`, `CheckDigitCalculator`, pattern parser/validator, sequences) | 23 / 9 | `AccountNumberFormat` entity, `AccountNumberGenerator` (injected by concrete type into Group/Loan/Savings/WorkingCapital assemblers), `AccountNumberManualEntryValidator` |
| Teller currency / denominations / legal tender (`organisation/monetary`, `organisation/teller`) | 35 / 6 | `CashierTransactionData`/`Request`/`Validator` (`fineract-branch`), `CashPaymentHelper` |
| Security: TOTP, sessions, idle policy | 18 / 18 | `AuthenticationApiResource`, `TwoFactorApiResource`, `UserDetailsApiResource`, `TFAccessToken`, `TwoFactorAuthenticationFilter`, `SecurityConfig` |
| Departments | 17 / 0 | `FineractEntityDataValidator`, `JournalEntry`, `FineractEntityType` |
| Charge tiers | 14 / 6 | `Charge`, `ChargeData`, `ChargeTierCalculator`, `ProductChargeLinkAssembler`, `ChargeDefinitionCommandFromApiJsonDeserializer` |
| Datatable column validation, report parameter labels | 10 / 7 | `ResultsetColumnHeaderData`, `DatatablesApiResource`, `GenericDataServiceImpl` |
| Office branch profile | 6 / 2 | `OfficeData`, `OfficeCommandFromApiJsonDeserializer` |

Counts are from the Oct 2026 baseline; the groups and their blockers are unchanged after the Dec 2026
merge.

Each of these can be moved later by adding one more seam on the referencing upstream file
(e.g. an interface for `AccountNumberGenerator`, a `ClientData` extension map); the blocker column is
the file to seam.

### 3.5 Validators, deserializers, bulk import, misc

`ClientDataValidator`, `LoanTransactionValidatorImpl`, `ProgressiveLoanTransactionValidatorImpl`,
`LoanProductDataValidator`, `SavingsProductDataValidator`, `SavingsAccountTransactionDataValidator`
(payment type optional on GL substitution; `SavingsAccountConstant` already lists `glAccountId`),
`ShareAccountDataSerializer`,
`*CommandFromApiJsonDeserializer` (address, charge, guarantor, journal entry, teller, office,
collection sheet, financial activity account), bulk-import handlers (+4/-3 total),
`AccountingConstants`, `DepositsApiConstants`, `SavingsApiConstants`, `ClientApiConstants`,
`ShareAccountApiConstants`, `InterestRateChartApiConstants`.

### 3.6 Build, config, docs

- `buildSrc` (+3: Sentry dependency versions in the BOM, consumed only by `monitoring/sentry`;
  Boot 4 uses `io.sentry:sentry-spring-boot-4:8.46.0`), `fineract-security/dependencies.gradle`
  (+4: `com.eatthepath:java-otp:0.4.0` for TOTP).
- `custom/docker/build.gradle` (+2): skips modules with a `STANDALONE_SERVICE` marker file, so the fraud engine
  (`custom/micropay/fraud/engine`, a separate Spring Boot service) is not put inside the Fineract image.
  `custom/micropay/app/boot` skips them the same way.
- `config/docker/env`, `fineract-war/setenv.sh`, `kubernetes/fineract-server-deployment.yml`: default tenant timezone `Africa/Kampala`, Sentry env placeholders.
- `README.md` (+14, "Create an additional tenant" section; it still names `:fineract-provider:createNewTenant`, the task now lives at `:custom:micropay:app:boot:createNewTenant`), `.gitignore` (+3), `.gitattributes` (new).
- `fineract-provider/src/main/resources/db/changelog/tenant/parts/0217_force_withdrawal_configs.xml`: one `validCheckSum` line, needed by databases migrated before the custom changelog existed. Keep.
- `fineract-provider/src/main/resources/db/changelog/tenant/parts/0275_add_deposit_product_validity_dates.xml`
  (Dec 2026): a `preConditions onFail="MARK_RAN"` (column `start_date` does not exist), because
  `micropay_3000_02` already added the same two columns on existing Micropay databases. Recorded exception
  to "never edit upstream changelogs" (preconditions are not part of the checksum); `micropay_3000_02` has
  the matching guard for fresh databases.
- `logback-spring.xml` is no longer patched: upstream fixed the same Logback 1.5 problem in the Dec 2026 merge.
- `ApiAuthorizationRules` (upstream FINERACT-2968 URL rules), each change marked `Micropay` and mirrored in
  `ApiAuthorizationCoverageTest.ALLOWED` where a route is left open:
  - `READ_DEPARTMENT` and `READ_INTERBRANCHRULE` rules for Micropay's configuration reads. Client titles, contact
    types, identity types and legal tenders have no rule (open lookups), and neither have TOTP enrol/confirm (own data).
  - Teller and cashier reads also accept `READ_MY_CASHIER` (`1c61bf70ce`).
  - `GET /businessdate` has no rule, so every signed-in user can read the business date: every posting form in the
    staff UI defaults to it. Changing it still needs `UPDATE_BUSINESS_DATE`.
- Root `build.gradle`: the generated clients are built from the boot application's spec
  (`custom/micropay/app/boot`, `swaggerResolveTask`), and RAT accepts the Micropay proprietary header.
  `fineract-client` / `fineract-client-feign` `build.gradle` use that task and `skipOperationExample = true`
  (fixes the SDK out-of-memory error, §5); two client tests follow.
- `LICENSE`, `MICROPAY_LICENSETEXT.md`, `MICROPAY_MODIFICATIONS_LICENSETEXT.md`, `NOTICE_*`,
  `scripts/micropay-license-headers.mjs`: the proprietary licence and the header on every modified file.
- `docs/**` (88 files) and `scripts/**` (4): non-conflicting, could move under `custom/micropay/docs` at any time.
- `integration-tests` (1 modified, `FeignTellerHelper`): the fork-owned HTTP tests, now on Feign, and their
  helpers live in `:custom:micropay:test:integration` (see §6.3).

## 4. Genuine bug fixes kept in place (upstream PR candidates)

Not opened yet; each needs to be rebased onto a clean `upstream/develop` branch and submitted with a
FINERACT Jira ticket. Ordered by independence from Micropay-specific code.

| # | File | Change | Fork commit |
| --- | --- | --- | --- |
| 1 | `SmsCampaignWritePlatformServiceJpaImpl` | case-insensitive row/column handling of report results | `f57451a76` |
| 2 | ~~`CollectionSheetReadPlatformServiceImpl`~~ | fixed upstream (FINERACT-2871), file is upstream's since Dec 2026 | — |
| 3 | ~~`HookWritePlatformServiceImpl`~~ | fixed upstream (FINERACT-2931), file is upstream's since Dec 2026 | `cd94ead21` |
| 4 | `GenericDataServiceImpl`, `LoanScheduleHistoryReadPlatformServiceImpl` | `Timestamp` to `LocalDate`/`OffsetDateTime` conversion, logging | `9b854d56c` |
| 5 | `DateUtils` | `parseLocalDateTime` handles offset-bearing strings (`OffsetDateTime.from(parsed)`) and shares one `parseDateTimeString` helper | `58e857f4f` |
| 6 | ~~`UpdateTrialBalanceDetailsTasklet`~~ | no longer patched: the file matches upstream; check the trial balance job on PostgreSQL in §6 | `96df01ed3` |
| 7 | `JpaUserDomainService` | send the welcome email after the commit, so a user held for approval gets none and a mail problem does not undo or fail the creation | `cae497044` |
| 8 | `ClientMapper` | NPE on null code values | `76fbc45fe` |
| 9 | `CommandSourceService` | stamp office/client/loan ids (`updateForAudit`) on held maker-checker commands so the inbox can scope by office (the `ApprovalWorkflowHook` call in the same hunk is Micropay-specific); mark a command as sanitized only if a value was masked, so user requests without a password can be held | `14ce0c201` |
| 10 | `DatabaseSpecificSQLGenerator` | `caseInsensitiveLike(column)` (ILIKE on PostgreSQL, `LOWER() LIKE LOWER()` on MySQL) | `3bfd0154d` |
| 11 | `JournalEntryRunningBalanceUpdateServiceImpl` | constructor-arity follow-up of the `JournalEntryData` change; not a standalone PR | — |
| 12 | `UpdateNpaTasklet`, `SavingsSchedularInterestPoster` | job robustness fixes (partly Micropay-specific: deliberate NPA, GL accounts, see §3.3). `PostInterestForSavingTasklet` is upstream's again: it now collects the worker errors itself | — |
| 13 | `ImageReadPlatformServiceImpl` | `retrieveImage` returns `Optional<DocumentContent>` instead of throwing `DocumentNotFoundException` (API-breaking for callers; `ImagesApiResource` adjusted) | — |
| 14 | `ReportParameterTypeResolverImpl.loadParamDefaults` | reads `stretchy_parameter.parameter_default` per report | — |
| 15 | `LoanChargeAssembler.createNewFromJson`, `LoanChargeService.update(loanCharge, amount, dueDate, numberOfRepayments)` | tiered *flat* charges (fork feature, `Charge.isTiered()`) added to a loan via `POST /loans/{id}/charges` used `0` as the tier lookup base and always resolved the first band; both paths now use the loan principal (or the `principal` parameter). Found by `TieredChargesTest` during §6. | `e1ec52f40a` |
| 16 | `ReportParameterData.formatParameterName` (fineract-core) | report parameter labels: strips the `Select`/`SelectOne`/`SelectAll` suffix and returns sentence case ("Office" not "OfficeSelectOne"); the Dec 2026 merge finished it so `ReportParameterDataTest` passes | `de097d758a` + step 2 |
| 17 | `LoanProductUpdateUtil` (fineract-loan) | the changes map gets the external-id type's string value, not the enum object, so the update response serialises cleanly | `2a016011cf` |
| 18 | `DatatableColumnValidationValidator` (fineract-core) | a column length of 0 means "no limit" (PostgreSQL reports it for `text` columns), so text can be saved in a datatable `Text` column | — |
| 19 | `TellerApiResource.getCashierData` (fineract-branch) | a missing `fromdate` / `todate` stays open instead of becoming the business date (as FINERACT-3427); the twin `MicropayTellerManagementReadPlatformServiceImpl` filters on the window | — |
| 20 | `FeignRawHttpHelper` (integration-tests) | `delete(path)` for the fork integration tests | — |
| 21 | `COBFilterApiMatcher` (fineract-loan), new `InvalidJsonRequestFilter` (fineract-core) and `InvalidJsonRequestFilterConfig` (fineract-provider) | a `/v1/batches` body that is not a list of complete requests is answered with 400 instead of 500: the loan filters read it before the JAX-RS exception mappers are reached | — |

Seam PRs (also upstream candidates, zero behaviour change): the 19 `@ConditionalOnMissingBean`
annotations in §1.1, `ApprovalWorkflowHook`, `ServerExceptionReporter`, `DepositAccountActivationFundingService`.

A related upstream bug is fixed only in the Micropay twin, not in place: a transfer into a recurring deposit
(`/accounttransfers`, standing instructions) goes through `SavingsAccountDomainService.handleDeposit` and never pays
the RD instalments or refreshes maturity/overdue figures. `MicropaySavingsAccountDomainServiceJpa.handleDeposit` now
does that for account transfers into a `RecurringDepositAccount` (`applyTransferToRecurringDepositSchedule`).
Upstream PR candidate: the same three calls in `SavingsAccountDomainServiceJpa.handleDeposit`.

## 5. Known debt

- Checkstyle on the moved modules: a handful of pre-existing `Cause exception 'e' was lost`
  warnings (`client/refdata` write services, `glenquiry`, `jobs/sequence`, `organisation/service`)
  and `DatatableColumnValidationValidator`, `AccountNumberGenerationContext`, `AccountNumberFormat`
  import-order debt in `fineract-core`. These pre-date the restructuring.
- Spotless reformatted several fork-owned files under `fineract-savings`/`fineract-security` when
  run over the tree; the content is unchanged, but the diff vs. merge-base is slightly larger than
  the functional change.
- Windows checkouts with `core.autocrlf=true` show CRLF-only checkstyle errors; they are not
  present on LF checkouts or CI.
- `custom/acme/**` (upstream sample modules) is still included by `custom/docker/build.gradle`;
  exclude or delete it before building a production image.
- ~~`:fineract-client:buildJavaSdk` out of memory~~ (fixed 2026-12-10, `8783a3876d`): the response
  examples built from the cyclic `ClientData` schemas made `api/openapi.yaml` exceed 1 GB;
  `skipOperationExample = true` in the client builds avoids it. The fork ITs moved to Feign
  (`154415bb28`).
- `MicropayClientWritePlatformServiceJpaRepositoryImpl` is a facade: create/update run in the Micropay copy
  of upstream's `ClientCreateUpdateWritePlatformService`, the rest delegates to upstream. Re-sync that copy
  by hand on every merge; upstream's later splits of the client write service will not show up as conflicts.
- Nested dates in client responses (groups, address, office and staff options) are ISO strings since the
  Dec 2026 merge (Jackson instead of Gson for nested objects); top-level `ClientData` fields are unchanged.
  `mifos-web-next` is unaffected; the legacy Angular `web-app` was not checked.
  See `merge-step2/progress-twins.md`, "Client JSON vs the web app".
- `SavingsChannelLimitServiceTest.updateLimitReturnsFlushedResourceId` failed on `micropay` before the
  merge (missing cooling-hours config stub); fixed in the test only.
- `POST /tellers/{tellerId}/cashiers` answers `resourceId` = teller id and no `subResourceId`
  (the cashier id is only assigned at flush; same in upstream). Clients have to look the new
  cashier up by staff id, as `CashierSelfReadIntegrationTest.createCashier` now does.

## 6. Verification

Run after every upstream merge, module move or twin change.

**Dec 2026 merge (`7b90ff0d09`), status 2026-12-14:** unit tests only so far.

- All 18 Micropay test modules pass (`fraud:engine` is a standalone service, run separately).
- All upstream modules pass. That includes `fineract-provider` with 3,452 tests, which only works with
  `forkEvery`. Without it the test JVM runs out of memory and about 1,000 tests are skipped silently,
  with no failure. Use an init script containing
  `allprojects { tasks.withType(Test).configureEach { forkEvery = 150 } }` and `--max-workers=1`.
- Not yet run: the server start and Liquibase upgrade (also on a copy of a production-like database,
  including the `0275` / `micropay_3000_02` guard), `MicropayReplacementReport`, the API smoke test,
  the fork ITs (§6.3), and the web-app e2e (§6.4).

Step 3 (`origin/develop` / JDK 25 / Boot 4.1) was last verified on **2026-10-19**:

- `:custom:micropay:app:boot:bootJar` succeeded (`micropay-fineract-boot-1.16.0-SNAPSHOT.jar`).
  Swagger `resolve` must run on JDK 25 (class file 69); Gradle on JDK 21 fails that task.
- Liquibase finished on tenant `default` (existing) and on a freshly created `mergeverify`
  tenant (`:custom:micropay:app:boot:createNewTenant -PtenantIdentifier=mergeverify`).
  Fresh-tenant changeset `3065-widen-account-no-columns` no longer ALTERs `m_wc_loan` before
  that table exists.
- `MicropayReplacementReport` passed: 10 auto-configurations, 43 twins, no missing replacements.
- `Invoke-ApiSmoke.ps1 -Baseline`: 226 endpoints, **PASS 206 / WARN 0 / FAIL 0 / SKIP 20**.
  Baseline diffs were empty-list → 200 (tenant now has more seed data) plus
  `/accountnumberformats/preview` 403 → 200; no 5xx or new 404s.
- The nine fork ITs did not compile in this environment: `:fineract-client:buildJavaSdk` fails
  with OpenAPI Generator `UTF16 String size is 1080885715` on the Boot 4 spec, and the custom
  test module depends on `:integration-tests` Feign helpers that need those generated types.
- Web-app e2e was not run (`localhost:3000` was down).

The previous full IT/e2e pass was **2026-10-17** against the boot jar (PostgreSQL tenant
`default`, `-Dspring.profiles.active=test`).

### 6.1 Start the right server

`:fineract-provider:bootRun`/`devRun` start upstream Fineract **without** `custom/micropay/**` and
are now guarded (`custom/micropay/app/boot/dev-run.gradle`): they fail unless `-PupstreamOnly` is
passed. A bare `gradlew devRun`/`bootRun`/`bootJar` from the root matches both projects' tasks; the
provider one is then skipped and the Micropay one runs. `:fineract-provider:bootJar` still builds when
it is only a dependency (`build`, `jib`), and warns that the resulting jar has no Micropay modules.
Use `:custom:micropay:app:boot:devRun` (or `bootRun`, or `java -jar` of
`custom/micropay/app/boot/build/libs/micropay-fineract-boot-<version>.jar`). On
start-up `MicropayReplacementReport` (`platform/starter`) logs every upstream interface and the
Micropay twin that implements it, and fails the context (`micropay.replacements.fail-on-missing`,
default `true`) if an upstream implementation is still the active bean. The 404 on
`/organization/customer-classes` that triggered this section was a server started from
`:fineract-provider`.

### 6.2 API smoke test (`custom/micropay/tools/`)

```powershell
# PowerShell 5.1 or 7+, no build needed; server on https://localhost:8443, tenant default, mifos/password
.\custom\micropay\tools\Invoke-ApiSmoke.ps1 -Baseline .\custom\micropay\tools\api-smoke-baseline.json
# re-baseline after an intentional change:
.\custom\micropay\tools\Invoke-ApiSmoke.ps1 -Output .\custom\micropay\tools\api-smoke-baseline.json
```

- `api-smoke-endpoints.json`: 226 GET endpoints, every path the web-app's `src/lib/fineract/*` and
  the parity docs call. Path parameters are resolved from list endpoints at run time (`{clientId}`
  from `GET /clients?limit=1`, …). Each entry may carry an `allow` list of acceptable non-200
  statuses; anything else, any 404 and any 5xx is a FAIL.
- Outcomes: `PASS`, `WARN` (allowed non-200), `FAIL`, `SKIP` (a path parameter could not be
  resolved because the tenant has no such record). With `-Baseline` the run also reports
  `NEW`/`CHANGED`/`REMOVED` per endpoint, on status only.
- Baseline `api-smoke-baseline.json` (2026-10-17): 226 endpoints, **PASS 200 / WARN 0 / FAIL 0 /
  SKIP 26**. The SKIPs are empty lists on a fresh tenant (centers, groups, tellers, hooks, funds,
  holidays, share/FD/RD products, workflow definitions, surveys, templates, floating rates, loan
  originators, datatables, standing instructions, collateral, GL closures, delinquency
  buckets/ranges, SMS campaigns, accounting rules, adhoc queries, provisioning criteria). After the
  integration-test run below they drop to 20 (PASS 206) because the tests create tellers,
  datatables, collateral and delinquency data; those show up as `CHANGED … -> 200`, not as
  regressions.
- No endpoint changed status between the `:custom:micropay:app:boot:devRun` run and the boot-jar
  run; both differ from the `:fineract-provider:devRun` server only in the moved endpoints that
  were 404 there. Allow-list entries (non-200 statuses that are correct for a dev tenant, verified
  against the server log) and why they are there:

| Endpoint | Allowed | Reason |
| --- | --- | --- |
| `/twofactor`, `/twofactor/configure`, `/users/{id}/sessions`, `/usersessions/history` | 400/403/404 | resources exist only with `fineract.security.2fa.enabled=true` |
| `/userdetails` | 404 | resource exists only with `fineract.security.oauth2.enabled=true` |
| `/workflow-instances/by-command/1` | 404 | the only GET route; 404 also means "no instance for command source 1" (`/workflow-definitions` is the module reachability check) |
| `/accountnumberformats/preview?accountType=1&officeId=…` | 400/403 | 403 = domain rule "Office code must be configured on office 1 before generating structured account numbers" |
| `/glaccounts/{id}/ledger`, `/glaccounts/enquiry`, `/accounttransfers/template`, `/journalentries/provisioning` | 400 | validation: date range / at least one filter required (currently 200 where the defaults suffice) |
| `/loans/{id}/template?templateType=repayment`, `/loans/{id}/transactions/template?command=repayment` | 400/403 | depends on the state of the first loan on the tenant (403 = "template type 'repayment' is not supported" for a closed loan) |
| `/runreports/GroupSummaryCounts?R_officeId=…` | 400/403 | 403 = "unknown report parameter 'officeId' is not registered for report" — upstream FINERACT-2624 validates `R_*` parameters against `stretchy_report_parameter`; the report has no `officeId` parameter on this tenant |
| `/smscampaigns/template` | 403 | upstream `PlatformDataIntegrityException` "Mobile service provider not available" when no SMS gateway is configured |

### 6.3 Fork integration tests

Since `154415bb28` (2026-12-10) these tests use the Feign client, and the module also holds
`TransactionBatchIntegrationTest` and seven treasury ITs (17 classes). The command and the result below are
from 2026-10-17, before that change; re-check the `-x` list and the `--tests` filter on the next run.

The nine fork-owned classes live in `:custom:micropay:test:integration` (they exercise moved
endpoints, twins and fork rules): `TieredChargesTest`, `StructuredGlAccountCodeIntegrationTest`,
`OrganizationWideAuditViewIntegrationTest`, `CrossBranchClientVisibilityIntegrationTest`,
`CashierSelfReadIntegrationTest`, `HookIntegrationTest`, `BatchApiTest`, `ReportsTest`,
`FeignClientLifecycleTest`. Identifier and currency helpers used by those tests are
`MicropayClientHelper`, `MicropayCurrencyHelper` and `MicropayFeignClientHelper`.

```powershell
# 1. server from the boot jar (a Gradle bootRun would hold the build lock the test task needs)
.\gradlew.bat :custom:micropay:app:boot:bootJar
java -Dspring.profiles.active=test -Dfineract.events.external.enabled=true `
     -jar custom\micropay\app\boot\build\libs\micropay-fineract-boot-0.1.0-SNAPSHOT.jar
# 2. tests against it (-PcargoDisabled: do not let Gradle start the upstream war)
$flags = ((Get-Content gradle.properties | Where-Object { $_ -match '^org.gradle.jvmargs' }) -replace '^org.gradle.jvmargs=','' -split '\s+' | Where-Object { $_ -like '--add-*' }) -join ' '
$jvm = "-Xmx3g -XX:MaxMetaspaceSize=768m $flags"     # 12g default does not fit next to the server on a 16 GB laptop
.\gradlew.bat :custom:micropay:test:integration:test -PcargoDisabled --max-workers=1 --no-parallel "-Dorg.gradle.jvmargs=$jvm" `
   -x spotlessCheck -x checkstyleTest -x spotbugsTest `
   -x :fineract-client:buildJavaSdk -x :fineract-client:buildTypescriptAngularSdk -x :fineract-client:buildAsciidoc -x :fineract-client-feign:buildJavaSdk `
   --tests '*.TieredChargesTest' --tests '*.StructuredGlAccountCodeIntegrationTest' --tests '*.OrganizationWideAuditViewIntegrationTest' `
   --tests '*.CrossBranchClientVisibilityIntegrationTest' --tests '*.CashierSelfReadIntegrationTest' --tests '*.HookIntegrationTest' `
   --tests '*.BatchApiTest' --tests '*.ReportsTest' --tests '*.FeignClientLifecycleTest' *> "$env:TEMP\itests.log"
```

`spring.profiles.active=test` is required: `BatchApiTest`/`FeignClientLifecycleTest` call
`/v1/internal/...` resources that are `@Profile(FineractProfiles.TEST)`. The `-x` list skips the
OpenAPI generators, which need more heap than is available next to a running server; the clients
compile from the generated sources already in `build/`.

Result (2026-10-17): **96 tests, 95 passed, 0 failed, 1 skipped** (`ReportsTest.runExpectedPaymentsPentahoReport`,
Pentaho is not installed). The restructuring itself only broke the test compile (two shared
helpers, first two rows); the 74 runtime failures of the first run were pre-existing drift between
the fork tests and fork rules, plus one product bug. All were fixed:

| Cause | Fix |
| --- | --- |
| **Restructuring:** `OrganizationWideAuditConstants` and the three Micropay keys in `GlobalConfigurationConstants` moved to `custom/micropay/security/service`; `integration-tests` has no dependency on custom modules | new `integration-tests/.../common/MicropayConfigurationNames` with the string constants; `OrganizationWideAuditViewIntegrationTest`, `StructuredGlAccountCodeIntegrationTest`, `GlobalConfigurationHelper` use it |
| **Restructuring:** `JournalEntriesApi.retrieveAll` grew `departmentId`, `currencyCode`, `createdByUserId` (22 params) | `JournalEntryHelper.retrieveAllJournalEntries` passes the extra `null`s |
| Fork rule (since Jul 2026): a person client needs at least one identifier, validated against the active identity types' `validationRegex`; a client with identifiers cannot be deleted | `ClientHelper.withDefaultIdentifierIfPerson` / `defaultClientIdentifier` (picks an active `IdentityType` and generates a key matching its regex) applied in `ClientHelper`, `BatchHelper`, `ClientRequestBuilders`, `FeignClientHelper`; `FeignClientHelper.deleteClient` removes identifiers first |
| Fork read model: `MicropayChargeReadPlatformServiceImpl` joins `m_organisation_currency`, so charges in a currency the tenant has not selected are invisible (`GET /charges/{id}` 404) | `CurrencyHelper.ensureSelected(...)` in `@BeforeAll` of `TieredChargesTest` (USD, EUR) and `BatchApiTest` (USD) |
| Fork rule (MicroPay-3049): string report parameters in `'${param}' AS alias` position are accepted as escaped literals (200), no longer rejected (403) | `ReportsTest` expectations aligned (value echoed, injection payload neutralised, other endpoints still answer) |
| `PostTellersRequest.status` is generated as the `TellerStatus` enum string while the server reads the numeric code | `CashierSelfReadIntegrationTest.createTeller` posts JSON with `status: 300` |
| `POST /tellers/{id}/cashiers` returns the teller id as `resourceId` (see §5) | cashier id resolved from `GET /tellers/{id}/cashiers` by staff id |
| `IncomeAccountTags` has no code values on this tenant | `StructuredGlAccountCodeIntegrationTest` no longer sends `tagId` (not what the test checks) |
| Loan/savings charge validators require `amount > 0` even for tiered charges, whose amount comes from the tiers | tests send a placeholder `1`; expected savings balance corrected to 49900 (200000 − 150000 − 100) |
| `create4IProgressive()` caps principal at 10000, the open-ended tier starts at 100000 | product created with `principal 150000`, `maxPrincipal 200000` |
| **Product bug:** tiered flat loan charge added before disbursement resolved the first band (base 0) | §4 #15 (`LoanChargeAssembler`, `LoanChargeService`) |

Tenant data these tests rely on: at least one active identity type (`GET /identitytypes`), the
`mifos` super user, office 1. Everything else they create themselves.

### 6.4 Web-app end-to-end (`mifos-web-next`)

```powershell
# D:\projects\micropay\web-app\mifos-web-next\apps\web, dev server already on :3000, Fineract on :8443
$env:E2E_SKIP_WEB_SERVER='1'; $env:E2E_BASE_URL='http://localhost:3000'
$env:FINERACT_API_URL='https://localhost:8443/fineract-provider/api/v1'; $env:FINERACT_TENANT_ID='default'
pnpm run test:e2e        # = playwright test --project=chromium (auth.setup + approval-workflows.spec)
```

Result (2026-10-17): **7 passed** (`auth.setup`, 6 approval-workflow tests). Precondition in the
tenant: maker-checker enabled for `CREATE_LOAN` (`PUT /permissions {"permissions":{"CREATE_LOAN":true}}`),
otherwise activating a workflow is rejected with
`error.msg.workflow.configuration.task.not.maker.checker.enabled`. Three spec fixes were needed in
the web-app repo (`apps/web/e2e/approval-workflows.spec.ts`), none backend-related: exact link
matching (the list grew an "Edit …" link whose aria-label contains the workflow name), deactivating
the workflow left active by the third test so the serial fourth can activate its own, and the
create form is now a wizard with the task behind a select (`CREATE_LOAN` is asserted as an option).
