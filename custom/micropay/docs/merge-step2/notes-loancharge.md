# Step 2 joint-review notes: loans, charges, shares

## 1. Tiered charges lost their write path (blocking)

Files: `Charge.java`, `ChargesApiResource.java`, the deleted `ChargeDefinitionCommandFromApiJsonDeserializer.java` and `ChargesApiResourceSwagger.java`, `ChargeCreateRequest` / `ChargeUpdateRequest`.

- **Upstream** (FINERACT-2240 / 3146 / 3171): charge create/update moved to typed `ChargeCreateRequest` / `ChargeUpdateRequest`, Bean Validation (`ChargeCreateValidator` / `ChargeUpdateValidator`) and `ChargeWriteServiceImpl.applyChanges`. `Charge.fromJson`, `Charge.update(JsonCommand)`, the JSON deserializer and `ChargeWritePlatformService` are gone.
- **Micropay**: tier validation lived in the deserializer (`ChargeTierCommandParser.validateMode`: amount zero-or-positive when tiered; min/max caps ignored when tiered). The tier toggle lived in `Charge.update`: setting `useChargeTiers` true clears min/max caps, and caps apply only when not tiered. Tier persistence lives in the twin `MicropayChargeWritePlatformServiceJpaRepositoryImpl`.
- **Done**:
  - The entity keeps `useChargeTiers`, `chargeTiers` (now `@Setter(NONE)`) and the helpers `isTiered`, `clearMinMaxCaps`, `replaceChargeTiers`, `chargeTierData`.
  - `toData` returns tiers alongside upstream's amortization fields.
  - `useChargeTiers` and `chargeTiers` were added to both typed requests.
  - `ChargeTierRequest` moved to `org.apache.fineract.portfolio.charge.data`.
  - The tier descriptions on create and update were kept.
- **Still to do** (twin rework):
  - Micropay's charge write must become a `ChargeWriteService` implementation (or a decorator) that applies tiers and the toggle/cap rules.
  - The validators must accept `amount = 0` when tiered. Today `ChargeCreateRequest.amount` is `@Positive`, so **a tiered charge with amount 0 is rejected**.
  - Tiers sent today are accepted by the DTO but not persisted.
  - `TieredChargesTest` (custom integration) will fail until this is done.

## 2. Loan repayment rules moved into the split services

- **Upstream** (FINERACT-3148 / 3149 / 3150 / 3221) split `LoanWritePlatformServiceJpaRepositoryImpl` into disbursement, transaction, closure, transfer and schedule services.
- **Ported**, as Micropay's own rules:
  - `LoanTransactionWritePlatformServiceImpl.makeLoanRepaymentWithChargeRefundChargeType` again calls `validateDirectLoanRepaymentPermitted(type, isRecoveryRepayment)`.
  - A cash repayment requires an active cashier (`validateActiveCashierRequired`).
  - Two constructor dependencies were added (`CashierTransactionDataValidator`, `LoanWriteServiceHelper`), and `LoanAccountConfiguration` was updated to match.
  - On disbursal, the cash check uses `CashPaymentHelper.isCashPayment` (null-safe) instead of unboxing `getIsCashPayment()`.
- **Already present upstream or carried over**:
  - `assembleFromInUserScope` (FINERACT-2639).
  - `allowPartialTransfer = false` on auto standing instructions.
  - The merchant/payout refund adjust guards.
  - Bulk repayment keeps `validateDirectLoanRepaymentPermitted`.

## 3. Share purchases: useSavings and the new upstream payment detail

Files: `ShareAccountTransaction`, `ShareAccountTransactionData`, `PurchasedSharesReadPlatformServiceImpl`, `ShareAccountReadPlatformServiceImpl`, `ShareAccountDataSerializer`.

- **Upstream** (FINERACT-2105) added a payment detail to share purchase, redeem and close. Its payment type now reaches the share journal entry and routes it to the payment-type fund-source GL.
- **Micropay** has `useSavings`: the purchase is paid from the linked savings account.
- **Kept both**:
  - Both fields exist and are carried on update.
  - `useSavings` is accepted with the payment detail parameters on additional shares and close.
- **To review**: a purchase with `useSavings = true` that also carries a payment detail now gets payment-type GL routing on the share entry, while the money actually comes from savings. Decide whether `useSavings` and a payment detail should be mutually exclusive, or whether the share entry should ignore the payment type when `useSavings` is set.

## 4. Payment type update: omitted fields keep their stored value

- **Upstream** (FINERACT-3213) made `PaymentTypeUpdateRequest.isSystemDefined` nullable (no default false); omitted means keep. Micropay's `isActive` follows the same rule.
- The twin `MicropayPaymentTypeWriteServiceImpl` (line ~103) still copies `isSystemDefined` whenever it differs. **After the merge, an update that omits it will set it to null.** The twin must take upstream's `!= null` guards.

## 5. Loan charge amounts (no behaviour change)

`LoanChargeService` was converted to upstream's arrow switches. The tiered amount and percentage (`effectiveChargeAmount`, principal as the lookup base for tiered flat charges, no min/max cap on tiered charges) are unchanged.
