# Step 2 money-path resolutions for joint review (fork: g-money)

## 1. Savings reversals now mirror stored journal entries (FINERACT-3047)
- Files: AccrualBasedAccountingProcessorForSavings, CashBasedAccountingProcessorForSavings.
- Upstream: a reversed savings transaction books the opposite of every unreversed system entry stored for it
  (`createJournalEntriesForReversedSavingsTransaction`), instead of rebuilding entries from the current rules.
- Micropay: cross-branch postings and GL substitution (GL_TO_SAVINGS / SAVINGS_TO_GL) rebuilt reversals with `isReversal`.
- Chosen: Micropay's branch-closure checks first (cross-branch validates both offices), then upstream's mirror for every
  reversal, then Micropay's posting chain for originals. Each mirrored entry keeps its own office, so cross-branch and
  clearing legs reverse correctly. Micropay's `isReversal` paths in those processors are now only reached for originals.
- Review: a reversal now nets the GL exactly against what was booked, even if mappings changed since.
  System savings entries carry no department, so nothing is lost by the mirror.

## 2. Client charges paid from savings (FINERACT-3195)
- Files: AccountingProcessorHelperImpl, CashBasedAccountingProcessorForClientTransactions, InterBranchAccountingHelper
  (Micropay file, edited because the helper signature changed).
- Upstream: a client charge funded from a savings account debits LIABILITY_TRANSFER instead of ASSET_FUND_SOURCE.
- Micropay: cross-branch client charge payments debit the fund source at the servicing office plus a clearing bridge.
- Chosen: both. `savingsFunded` is carried on the DTO alongside Micropay's transactionOfficeId and passed to both the
  same-branch and the cross-branch debit, so a savings-funded cross-branch charge debits liability transfer at the
  servicing office.
- Review: confirm liability transfer at the servicing office is right for a cross-branch savings-funded charge.

## 3. Withhold tax booked by the Post Interest For Savings job (FINERACT-2908)
- File: SavingsSchedularInterestPoster.
- Upstream: the job now withholds tax and books it (debit savings control, credit each tax component's credit account,
  falling back to savings reference), plus reversal mirrors for withhold-tax transactions it replaces.
- Micropay: interest entries only when all four GL ids (control, interest on savings, debit, credit) are non-zero.
- Chosen: upstream's withhold-tax branch first, then Micropay's null-safe guard for interest entries.
- Review: accounts on products with withhold tax will get tax deducted and posted by the job from this release.

## 4. Manual journal entries reject zero-amount lines (FINERACT-3300)
- File: JournalEntryCommand.
- Upstream: credit/debit lines must be > 0 (opening balances still accept 0 via validateForOpeningBalance).
- Micropay: added the per-line officeId check (inter-branch journal entries).
- Chosen: both.
- Review: Micropay's journal entry twin must call validateForOpeningBalance for opening balances (see twins), or zero
  opening lines will start failing.

## 5. Withdrawal: transaction type + force-withdrawal flag (FINERACT-2797)
- File: SavingsAccount.
- Upstream: `withdraw(..., boolean isForceWithdrawal)` marks the transaction as forced.
- Micropay: `withdraw(..., SavingsAccountTransactionType)` for SAVINGS_TO_GL.
- Chosen: a full overload taking both; each short overload delegates with WITHDRAWAL / false. No posting change.

## 6. Savings summary: GL substitution totals (FINERACT-2968 refactor)
- File: SavingsAccountSummary.
- Upstream split the pivot summary into a totals record (interest-posting path) and a per-transaction method.
- Chosen: upstream's structure; Micropay's GL_TO_SAVINGS (adds to deposits/balance) and SAVINGS_TO_GL (adds to
  withdrawals, reduces balance) cases re-added to the per-transaction method. Behaviour unchanged.

## 7. Tiered savings charge amount kept (SavingsAccountCharge)
- Upstream converted the switch to arrow form and removed JsonCommand factory (createNew now takes values).
- Chosen: Micropay's tiered `effectiveChargeAmount` for FLAT and PERCENT_OF_AMOUNT kept; recurrence-ended and channel
  payment type fields kept. No behaviour change.

## 8. Deposit activation funding (FINERACT-3160 split)
- Upstream split DepositAccountWritePlatformServiceJpaRepositoryImpl into FD, RD, closure and transaction services.
- Micropay's activation-funding hook (custom funding source on FD/RD activation) moved into
  FixedDepositAccountWritePlatformService.activateFDAccount and RecurringDepositAccountWritePlatformService.activateRDAccount,
  wired through SavingsConfiguration. Same behaviour.
