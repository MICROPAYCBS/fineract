# UI Agent Prompt: Term deposit account opening, approval and activation

Copy everything below the line into the coding agent working on the frontend repository (`mifos-web-next`).

---

## Task

Make the fixed deposit (FD) and recurring deposit (RD) application screens cover the whole backend contract for
**submit, modify, approve, reject, withdraw, undo approval, activate and delete**. Extend the existing screens. Do not
rebuild the client account navigation.

Files you will touch:

| Area | File |
|---|---|
| Create sheet | `apps/web/src/components/clients/accounts/create-client-deposit-account-sheet.tsx` |
| Edit sheet | `apps/web/src/components/clients/accounts/edit-client-deposit-account-sheet.tsx` |
| Form state, template defaults | `apps/web/src/components/clients/accounts/create-client-deposit-account-form-state.ts` |
| Zod schemas | `packages/validation/src/clients/create-client-deposit-account.schema.ts` (+ manifest entry) |
| Payload builders | `apps/web/src/lib/fineract/client-deposit-account-payload.ts` |
| Template normaliser | `apps/web/src/lib/fineract/client-deposit-account-normalize.ts` (+ `ClientDepositAccountTemplate` type in `@mifos/api-client`) |
| Edit-form loader | `apps/web/src/actions/client-deposit-account.ts` (`depositFormFromAccountRaw`) |
| Lifecycle actions | `apps/web/src/lib/fineract/deposit-account-display.ts`, `deposit-account-command-meta.ts`, `deposit-account-commands.ts`, `components/clients/accounts/actions/deposit-account-actions.tsx`, `deposit-account-lifecycle-dialog.tsx` |

Backend sources (Micropay Fineract repo, `micropay` branch) are the validation truth:
`DepositsApiConstants` (allowed parameter sets), `DepositAccountDataValidator` (submit/update rules),
`DepositAccountAssembler` (what is read), `DepositApplicationProcessWritePlatformServiceJpaRepositoryImpl`
(submit, modify, approve, reject, withdraw, undo, delete), `DepositAccountWritePlatformServiceJpaRepositoryImpl`
(activate), `SavingsAccountApplicationTransitionApiJsonValidator` (lifecycle bodies). Cite them in the manifest.

## 1. Fix first (broken today)

### 1.1 Remove "Undo activation"

`deposit-account-display.ts` sets `undoActivation: active`, and the action posts
`POST /v1/{fixed|recurring}depositaccounts/{id}?command=undoactivate`. **That command does not exist** on either
resource. The backend answers with an unrecognised-command error. Remove the action, its dialog entry, toast, schema
(`depositAccountUndoActivationCommandSchema`), `DEPOSIT_UNDO_ACTIVATION_API_COMMAND` and the test assertion
(`deposit-account-display.test.ts`). There is no undo of activation for term deposits; the activation deposit is
reversed by undoing that transaction (`POST .../transactions/{txId}?command=undo`), which is out of scope here.

### 1.2 RD: deposit amount is not an input

`createClientRecurringDepositAccountSchema` requires `depositAmount`. For RD the backend derives it:
`mandatoryRecommendedDepositAmount × number of instalments + minimum opening balance`. Remove the field from the RD
form, schema and payload. After a successful submit, show the computed `depositAmount` / `maturityAmount` from
`GET /v1/recurringdepositaccounts/{id}` instead. FD keeps `depositAmount` (required, positive).

## 2. Endpoints

| Action | Call | Permission |
|---|---|---|
| Template | `GET /v1/fixeddepositaccounts/template?clientId=&productId=` (RD: `recurringdepositaccounts`) | `READ_FIXEDDEPOSITACCOUNT` / `READ_RECURRINGDEPOSITACCOUNT` |
| Submit | `POST /v1/fixeddepositaccounts` | `CREATE_…` |
| Account + edit options | `GET /v1/fixeddepositaccounts/{id}?template=true&associations=charges` | `READ_…` |
| Modify | `PUT /v1/fixeddepositaccounts/{id}` (only while *Submitted and pending approval*) | `UPDATE_…` |
| Approve | `POST /v1/fixeddepositaccounts/{id}?command=approve` | `APPROVE_…` |
| Undo approval | `POST …?command=undoapproval` | `APPROVALUNDO_…` |
| Reject | `POST …?command=reject` | `REJECT_…` |
| Withdrawn by applicant | `POST …?command=withdrawnByApplicant` | `WITHDRAW_…` |
| Activate | `POST …?command=activate` | `ACTIVATE_…` |
| Delete | `DELETE /v1/fixeddepositaccounts/{id}` (only while pending approval) | `DELETE_…` |

All writes are maker-checker capable; a success may be a pending command. Commands match case-insensitively.

Every write body carries `locale` and `dateFormat`. `charges[].feeOnMonthDay` also needs `monthDayFormat` (e.g. `"dd MMMM"`).

**Unknown keys are rejected** (`checkForUnsupportedParameters`). Never send: `minRequiredOpeningBalance`,
`withdrawalFeeForTransfers`, `chartId`, `allowOverdraft`, overdraft fields, `enforceMinRequiredBalance`,
`minRequiredBalance` (the savings-only fields in `DepositFormState`). `charts` is allowed but ignored; do not send it.

## 3. Template: what to load

Extend `normalizeClientDepositAccountTemplate` to keep these keys (they are dropped today):

| Key | Use |
|---|---|
| `savingsAccounts` | Options for the linked savings account and for "transfer to savings" at maturity. Active savings of this client. |
| `maturityInstructionOptions` | Maturity instruction dropdown. Only the FD template fills it; the RD template returns null, so for RD use the fixed list in §4.1. |
| `chargeOptions` | Add-charge picker at submit. |
| `charges` | Product charges preloaded on the template once `productId` is given. Prefill the charges table with them. |
| `preClosurePenalInterestOnTypeOptions` | Penalty basis dropdown. |
| `preClosurePenalApplicable`, `preClosurePenalInterest`, `preClosurePenalInterestOnType` | Product defaults for the penalty section. |
| `minDepositTerm`, `maxDepositTerm`, `minDepositTermType`, `maxDepositTermType`, `inMultiplesOfDepositTerm`, `inMultiplesOfDepositTermType` | Hint and client-side check next to *Deposit period*. |
| `depositAmount` | FD default for *Deposit amount*. The limits `minDepositAmount` / `maxDepositAmount` are **not** on the account template; read them from `GET /v1/fixeddepositproducts/{productId}` (RD: `recurringdepositproducts`), which the create flow already loads for the validity dates. |
| `withHoldTax`, `taxGroup` | Withholding tax default; show the toggle only when the product has a tax group. |
| `isMandatoryDeposit`, `allowWithdrawal`, `adjustAdvanceTowardsFuturePayments` | RD defaults. |
| interest fields (`nominalAnnualInterestRate`, `interestCompoundingPeriodType`, `interestPostingPeriodType`, `interestCalculationType`, `interestCalculationDaysInYearType`) and `lockinPeriodFrequency(+Type)` | Already normalised for savings; apply them as defaults for FD/RD too (`applyDepositTemplateDefaults` only does this for `savings` today). |

Dates in responses are `[year, month, day]`.

## 4. Submit and modify: fields to add

Today the form sends only product, submitted date, deposit amount, period + frequency, external ID, field officer
(+ the four RD recurring fields). Add the following. Group them: **Terms** (main), **Funding & maturity**, **Charges**,
**Advanced** (collapsed). Keep the Simple-form rule in mind; this is a wide sheet or a page, not a `FormSheet`.

### 4.1 Funding & maturity (FD and RD)

| Field | Param | Rules |
|---|---|---|
| Linked savings account | `linkAccountId` | Optional. Options: template `savingsAccounts`. Must be active and belong to the same client (`validation.msg.deposit.linked.savings.account.is.not.active`, `…not.belongs.to.same.client`). **Explain in the UI: with a linked account, activation moves the deposit from that savings account (it must hold enough balance); without one, activation records it as cash.** |
| Transfer interest to linked account | `transferInterestToSavings` | FD only. Boolean. When `true`, `linkAccountId` is required (`validation.msg.fixeddepositaccount.linkAccountId.cannot.be.blank`). |
| On maturity | `maturityInstructionId` | Optional. `100` withdraw deposit, `200` transfer to savings, `300` reinvest principal and interest, `400` reinvest principal only. Labels from `maturityInstructionOptions` (FD); for RD use these four values with your own labels. The account response returns the saved choice as `onAccountClosure` (`{id, code, value}`) and the target as `transferToSavingsId`. |
| Transfer maturity proceeds to | `transferToSavingsId` | Required when `maturityInstructionId = 200`. Options: `savingsAccounts`. |

**Modify semantics for `linkAccountId`:** omit the key to keep the current link; send `null` to remove it (refused
when `transferInterestToSavings` is true); send an id to set or change it. Prefill the edit form from
`linkedAccount.id` on the account response.

### 4.2 Charges (submit only)

`charges: [{ chargeId, amount, dueDate?, feeOnMonthDay?, feeInterval? }]`. `amount` positive; `feeInterval` 1–12;
`dueDate` uses `dateFormat`, `feeOnMonthDay` uses `monthDayFormat`. Which of `dueDate` / `feeOnMonthDay` /
`feeInterval` to ask for depends on the charge's `chargeTimeType` (specified due date → `dueDate`; annual fee →
`feeOnMonthDay`; monthly fee → `feeOnMonthDay` + `feeInterval`). Reuse the savings add-charge field logic.

**Modify does not process `charges`** (validation is disabled for update). On the edit sheet, do not show a charges
table; charges on a pending application are managed with the existing add-charge action (`/savingsaccounts/{id}/charges`).

### 4.3 RD recurring details

| Field | Param | Rules |
|---|---|---|
| Recommended instalment | `mandatoryRecommendedDepositAmount` | Required, positive. Already present. |
| First deposit on | `expectedFirstDepositOnDate` | Optional, `DateField` (planning date, not a posting date). Instalment schedule starts here; defaults to the submitted date. |
| Mandatory deposit | `isMandatoryDeposit` | Boolean. Default from template. |
| Allow withdrawals | `allowWithdrawal` | Boolean. Default from template. |
| Apply advance payments to future instalments | `adjustAdvanceTowardsFuturePayments` | Boolean. Default from template. |
| Inherit calendar | `isCalendarInherited` | Required by the backend on submit (send `false` explicitly). Offer `true` only when the client belongs to a group/centre with a meeting calendar; otherwise hide it and send `false`. |
| Frequency, frequency type | `recurringFrequency`, `recurringFrequencyType` | Required when not inherited. Type values: `0` days, `1` weeks, `2` months, `3` years. **On modify, always send both** when not inherited; the backend rebuilds the calendar from them on every update. |
| Deposit period, period type | `depositPeriod`, `depositPeriodFrequencyId` | Optional for RD on the backend; keep required in the UI (needed for a fixed term and maturity). |

### 4.4 Advanced (collapsed)

| Field | Param | Rules |
|---|---|---|
| Nominal annual interest rate | `nominalAnnualInterestRate` | ≥ 0. Note: the effective FD/RD rate comes from the product's interest chart; label this as an override. |
| Compounding / posting / calculation / days in year | `interestCompoundingPeriodType`, `interestPostingPeriodType`, `interestCalculationType`, `interestCalculationDaysInYearType` | Enum ids from the template option lists. Default from template. |
| Lock-in period | `lockinPeriodFrequency` + `lockinPeriodFrequencyType` | Integer ≥ 0; type 0–3. Send both or neither. |
| Premature-closure penalty | `preClosurePenalApplicable`, `preClosurePenalInterest`, `preClosurePenalInterestOnTypeId` | When applicable is `true`, rate (≥ 0) and basis are required. Basis `1` whole term, `2` till premature withdrawal. |
| Withhold tax | `withHoldTax` | Boolean. `true` is rejected unless the product has a tax group; hide otherwise. |
| External ID | `externalId` | ≤ 100. Already present. |
| Field officer | `fieldOfficerId` | Already present. |

Do **not** add `accountNo` (structured account numbers are generated) or `groupId` (group term deposits are out of
scope; note it as a follow-up).

### 4.5 Client-side checks (mirror, do not replace, server validation)

- FD `depositAmount` within `minDepositAmount`..`maxDepositAmount` when the product sets them.
- `depositPeriod` (converted with its type) within `minDepositTerm`..`maxDepositTerm` and a multiple of
  `inMultiplesOfDepositTerm` when set. Show these as a hint under the field.
- Submitted date within the product validity dates (`startDate`/`closeDate`), as today.

## 5. Approve, reject, withdraw, undo approval, activate

Bodies (already correct, keep them):

| Command | Body |
|---|---|
| `approve` | `approvedOnDate` (required), `note` |
| `reject` | `rejectedOnDate` (required), `note` |
| `withdrawnByApplicant` | `withdrawnOnDate` (required), `note` |
| `undoapproval` | `note` only (no date) |
| `activate` | `activatedOnDate` (required). **No `note`, no payment type** — any extra key is rejected. |

Dates on these dialogs use `TransactionDateField` (business date default).

Visibility (keep): approve / reject / withdraw / delete / modify while *Submitted and pending approval*; activate and
undo approval while *Approved*.

### 5.1 Activation preview

Before the user confirms **Activate**, show what will be posted, from `GET …/{id}?associations=charges` and the linked
account:

- **FD:** "Deposit of {depositAmount} + activation charges {`activationCharge` on the account response}
  {from linked savings account {accountNo} | as cash}". When linked, show the linked account's available balance and
  warn if it is lower than the total (activation will fail).
- **RD:** "Opening deposit of {minRequiredOpeningBalance}" when greater than zero, with the same linked/cash wording;
  otherwise "No deposit is posted on activation; instalments start on {expectedFirstDepositOnDate}".

## 6. Acceptance

1. No UI path calls `command=undoactivate`.
2. RD create/edit never shows or sends `depositAmount`.
3. FD submitted with a linked savings account and `transferInterestToSavings: true`, maturity instruction 200 and a
   transfer account; the account response shows `linkedAccount`, `transferInterestToSavings`, the maturity instruction
   (`onAccountClosure.id = 200`) and `transferToSavingsId`. Activating it debits the linked savings account.
4. FD submitted with one product charge and one added charge; both appear on the account.
5. RD submitted with `expectedFirstDepositOnDate`, `isMandatoryDeposit`, `allowWithdrawal`,
   `adjustAdvanceTowardsFuturePayments`; schedule starts on that date.
6. Modify: changing only the external ID keeps the linked account; clearing the linked account removes it; clearing it
   while transfer-interest is on shows the field error on `linkAccountId`.
7. Penalty override and lock-in round-trip through create → edit form prefill → modify.
8. No request body contains a key outside the allowed set (§2); no `unsupported.parameter` errors.
9. Every server error maps to its field via `mapFineractErrors` (`linkAccountId`, `transferToSavingsId`,
   `preClosurePenalInterest`, `recurringFrequency`, …).
10. Update the operator how-to in `../documentation` (`content/docs/end-users/`) for opening and activating term
    deposits (linked account funding, maturity instruction).
