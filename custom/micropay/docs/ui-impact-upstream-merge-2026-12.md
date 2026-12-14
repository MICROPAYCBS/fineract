# Staff UI impact of the December upstream merge (2026-12-14)

Merge: `micropay` `24e201d67f` -> `645e079722` (upstream `7b90ff0d09`). UI: `mifos-web-next`.

How this was checked:

- **API spec:** the Micropay OpenAPI spec before the merge (boot build of 2026-12-13) was compared with the spec of
  the merged code (`:custom:micropay:app:boot:resolve`). Result: 1,352 -> 1,358 operations, none removed, 6 added,
  427 with field-level differences.
- **Following up the differences:** each one was checked against the server code and against the UI's use of it,
  which removed most of them as documentation-only.
- **Validation manifests:** the 232 Java classes cited by `packages/validation/manifests` were classified (97 same,
  71 changed, 17 moved module, 3 deleted, 44 already wrong before the merge).
- **Already passing:** the e2e suite (approval workflows, 7/7) and the API smoke test.

## Must fix

1. **Business date read now needs `READ_BUSINESS_DATE`.**
   - **What changed:** upstream's URL rules (FINERACT-2968) protect `GET /businessdate`, which was open before.
   - **The failure:** `getBusinessDateContext()` (`apps/web/src/lib/fineract/business-date.ts`) calls
     `listBusinessDates()` without a fallback. A user who can read the global configuration but lacks
     `READ_BUSINESS_DATE` (or `ALL_FUNCTIONS`/`ALL_FUNCTIONS_READ`) therefore gets an error wherever the business date
     is loaded, including the header label.
   - **Who has it on the dev tenant:** Super user, FIA approver, Walkthrough analyst, Walkthrough approver.
   - **Options:**
     - (a) Server: let any signed-in user read the business date, as was done for the client form lookups. It is not
       sensitive, and the server enforces it on every posting anyway.
     - (b) Roles: grant `READ_BUSINESS_DATE` to every role that posts transactions.
     - (c) UI: catch the failure and fall back to today, as the code already does when the configuration is unreadable.
   - **Recommendation:** (a) plus (c). Under (c) alone, a teller's form proposes today while the server books on the
     business date.

## Should fix

2. **Upstream URL-level 403s carry no Fineract error body.**
   - The body is `{timestamp, status, error, path}`, so `mapFineractErrors` finds neither `errors` nor
     `defaultUserMessage` and the user sees a generic failure instead of a "no permission" message.
   - Fix in `packages/api-client/src/fineract-client.ts`: map a 403 without a Fineract body to the permission message.
3. **Reads that now need a permission the UI never checks.**
   - The codes: `READ_INTERBRANCHRULE` (Micropay decision), `READ_PROVISIONCATEGORY`, `READ_PROVISIONCRITERIA`,
     `READ_PROVISIONENTRIES`, `READ_INTERESTRATECHART`, `READ_CHARTSLAB`, `READ_COLLATERAL_PRODUCT`,
     `READ_CLIENT_COLLATERAL_PRODUCT`, `READ_MEETING`, `READ_LOOKUPTABLE`, `READ_IMPORT`, `READ_CACHE`, `READ_EMAIL`,
     `READ_SMS`, `READ_EXTERNAL_ASSET_OWNER`, and the group/savings/share/loan-transaction note reads.
   - Each page that calls one of these should be gated in `permissions.manifest.json`, so users don't see a page that
     fails.
   - Full list (with the write codes, which were already enforced): 79 codes in the URL rules that the UI never
     mentions.
4. **Validation errors from commands on upstream's new dispatcher** (groups, family members, addresses, jobs; also
   charges and client identifiers):
   - The codes are new (for example `org.apache.fineract.portfolio.client.familymember.firstname.not-blank`).
   - `parameterName` is a bean property path, so field mapping may fall back to the form-level message.
   - Low impact, because the UI validates with the same rules first.
   - Add the new codes to `translateFineractCode` when convenient.

## Checked, no change needed

- **Removed or renamed fields:** no endpoints were removed. The removed request fields are interoperation (unused),
  family member ids (now in the path), journal `accountingRuleId` (still read by the server) and the standing
  instruction name (documentation only).
- **Moved commands:** unknown request fields are still ignored (`FAIL_ON_UNKNOWN_PROPERTIES` off), and numbers sent as
  strings are still accepted. The UI reads only `resourceId` from moved commands, and that is still returned.
- **Response fields:**
  - Enum option `description` is still returned (the class did not change).
  - Family member dates are unchanged: they were already serialized by Jackson.
  - The removed `changes` on moved commands is not read by the UI.
- **Dates:** the UI's shared date helpers accept arrays, ISO strings and epoch values. Client nested-object dates
  (groups, embedded address, office and staff options) are not read with `fromFineractDateArray`.
- **Settings:** the renamed setting `force-withdrawal-on-savings-account-limit` is not used by the UI.
- **Validation manifests:**
  - The 3 deleted classes (`ClientIdentifierCommand`, `ClientIdentifierRequest`,
    `ClientIdentifierCommandFromApiJsonDeserializer`) belong to the client identifier manifest. Its rules now live in
    the typed request and `MicropayClientIdentifierWriteServiceImpl`; re-point the manifest's `fineractSources`.
  - The 71 changed classes are worth a re-read only where a manifest has rules (see the classification file below).

## New upstream capabilities the UI could expose (to decide)

From new request fields and operations. These come from the spec and are not yet confirmed as new features, rather
than newly documented ones.

- **Loans:**
  - semi-monthly repayment days (`firstRepaymentDayOfMonth` / `secondRepaymentDayOfMonth`) and
    `monthEndDueDateStrategy`;
  - fee refund calculation (`supportedFeeRefundTypes`, `feeRefundCalculation`);
  - down-payment fee (`downPaymentFeeAmount`, `skipDownPaymentFee`);
  - charge amortization (`enableChargeAmortization`, `amortization*` on charges);
  - payoff schedule preview (`POST /payoff-schedule-preview`);
  - working capital loans (`READ_WORKINGCAPITALLOAN`).
- **Savings and deposits:**
  - fixed/recurring deposit rate override (`isRateChartOverridden`, `nominalAnnualInterestRate`);
  - free withdrawal charges;
  - `transactionTime` on savings transactions and `transferTime` on transfers.
- **Standing instructions:** `allowPartialTransfer`.
- **Tellers:** cashier shift times (`hourStartTime` / `minStartTime` / `hourEndTime` / `minEndTime`).
- **External asset owners:** loan attributes (`/external-asset-owners/loans/{id}/attributes`).

Working files (scratchpad): `openapi-before.json`, `openapi-after.json`, `api-diff.txt` (full diff),
`cited-status.txt` (manifest classes), `perms-missing-in-ui.txt`.

## Fixes made (2026-12-14)

Server (`micropay`, uncommitted):

- `GET /businessdate` has no URL rule now (Micropay change in `ApiAuthorizationRules`, listed in
  `ApiAuthorizationCoverageTest.ALLOWED`). Coverage test: 5/5.
- Live check on a copy of the dev databases: a user with only `READ_CONFIGURATION` reads the business date (200),
  still cannot change it (403), and still gets 403 on provisioning.

UI (`mifos-web-next`, branch `fix/upstream-merge-api` from `dev`, worktree `../mifos-web-next-upstream`, uncommitted):

1. `business-date.ts`: an unreadable business date falls back to today instead of failing the page (for older
   servers and denied reads).
2. **Correction to "Should fix" 2:** 403s with Spring's body already show the permission message: the resolver falls
   back on the HTTP status and infers the code from the path. A test now covers it. The path table gains
   provisioning criteria and category, imports, collateral management and client collaterals, and corrects
   provisioning entries and delinquency ranges.
3. **Permission codes:** gates are corrected to the codes the server checks. Several were already wrong before the
   merge (codes that do not exist on the server, so only all-functions users passed). The corrections are in
   `permissions.manifest.json` and in the pages and actions that hard-code them:
   - client collateral -> `*_CLIENT_COLLATERAL_PRODUCT`;
   - collateral products -> `*_COLLATERAL_PRODUCT`;
   - provisioning criteria -> `*_PROVISIONCRITERIA`;
   - provisioning entries -> `READ_PROVISIONENTRIES` / `CREATE_PROVISIONENTRIES`;
   - bulk import -> `READ_IMPORT`;
   - business date update -> `UPDATE_BUSINESS_DATE`;
   - password preferences update -> `UPDATE_PASSWORD_PREFERENCES`;
   - delinquency -> `READ_DELINQUENCY_BUCKET`.
   The other newly protected reads (inter-branch rules, savings/group/share notes, meetings, caches, interest rate
   charts, external asset owners, survey lookup tables) are not called by the UI.
4. `normalizeErrorParameterPath` strips the resource-method prefix of bean validation paths (live:
   `addClientFamilyMembers.request.firstName`, `create.request.active`), so errors from typed commands land on
   their form field. The tests cover it.
5. The client identifier manifests cite `ClientIdentifierCreateRequest` / `ClientIdentifierUpdateRequest`,
   `ClientIdentifierWriteServiceImpl` and `MicropayClientIdentifierWriteServiceImpl` instead of the deleted classes.

UI checks: typecheck clean, lint clean, 1,529 unit tests pass.

Left as found (not caused by the merge):

- `system.externalServices` gates on `READ_EXTERNALSERVICES`, but the server checks
  `READ_EXTERNALSERVICECONFIGURATION`, which no permission row defines. Only all-functions users can read it, with
  either code.
- `products.share.delete`: the server has no share product delete endpoint.
