# Review: upstream merge to `7b90ff0d09` (December 2026)

Branch `merge/upstream` (worktree `D:\projects\micropay\fineract-merge`), 8 commits on top of `micropay`
(`24e201d67f`). Nothing is pushed. When approved: fast-forward `micropay` to `merge/upstream`.

## What it is

Apache Fineract `upstream/develop` up to `7b90ff0d09` (2026-12-11): **1,444 upstream commits**, merged in two steps.
The reason was the two sign-in fixes the staff UI's token sign-in needs (FINERACT-3236, FINERACT-3306), and not
falling further behind.

| Commit | What |
|---|---|
| `42624d4073` | Step 1: merge to `b19d1fbf46` (the 1.16.1 release merge, 309 commits, 20 conflicts) |
| `72e5405534` | Step 1 test fixes (cashier lookup, savings office checks) |
| `3f64ed4962` | Step 2: merge to `7b90ff0d09` (about 1,135 commits, ~90 conflicts, the twin rework) |
| `d551586b47` | `fork-patch-set.md` updated to the new baseline |
| `1c61bf70ce` | Regression fix: cashier self-read vs upstream's new URL rules; fork ITs ported off removed helpers |
| `0988155b92` | Client delete fix (risk scores) and the pre-existing fork IT failures |
| `6b483704a3`, `5284368772` | Verification results in `upstream-merge-plan.md` |

Size against `micropay`: 4,236 files, +266,562 / −83,435 lines. Only 80 of those files are under `custom/`.

## The main risk, and how it was handled

Upstream deleted or split several services that Micropay replaces with twins (charges, client identifiers, addresses
moved to the new command dispatcher; client write, loan read, savings read, family members, office write split up).
Upstream's code then reaches the work through new handlers and **silently bypasses the old twin**. The decision was
to rebuild Micropay's behaviour on upstream's new classes, not to keep twins of the old ones:

- **Decorators** (wrap upstream's new service, add Micropay rules): charge write (tier rules in `ChargeTierRules`),
  client identifier write, address, office write.
- **Copies** of the new upstream class plus Micropay changes: charge read (tiers), client create/update (behind a
  facade that delegates the lifecycle to upstream), family members, user write, audit read, savings read, loan read.
- Re-synced (upstream hunks ported): journal entry read/write, savings write and domain, savings/FD/RD product
  write, loan product write, payment type write, and step 1's 12 services.
- Some Micropay behaviour now sits in upstream classes because upstream moved the code there (savings and loan
  mappers, loan template, loan transaction mapper); each carries the Micropay modification header.

The startup check (`MicropayReplacementReport`) confirms 44 upstream interfaces are served by Micropay classes, none
missing. Per-twin detail: `merge-step2/progress-twins.md`; inventory: `fork-patch-set.md`.

## Behaviour changes to know about

Decided with you in the joint accounting review (2026-12-14):

- **Client charge paid from savings at another branch:** booked entirely at the client's home office, no clearing
  bridge (as merged it left non-zero balances on liability-transfer and clearing accounts).
- **Share purchase from savings** (`useSavings`): the payment type is ignored for the share entry.
- **Scheduled interest on a product missing a GL mapping:** still posted without a journal entry, now with a warning.
  (The merge had briefly made the job post interest with no journal entries for every product; fixed.)
- Accepted as upstream behaviour: savings reversals mirror the stored entries; the interest job withholds and books
  tax; zero-amount manual journal lines are rejected (opening balances exempt); VAT on savings charges
  (FINERACT-2744); `applyChargeDue` pays one instalment per call; settling a loan clears `isNpa` but keeps the
  deliberate-NPA details; recurring deposits with no interest chart use the nominal rate.
- Noted, not decided (upstream FINERACT-2639/2705): for **cash-based** savings products the interest job now debits
  interest on savings (expense) instead of interest payable, and overdraft interest credits income from interest
  instead of interest receivable. Accrual products are unchanged.

Security:

- Upstream now enforces URL-level permission rules on every route (FINERACT-2968). Decided ("split"): Micropay's
  department and inter-branch GL rule reads now need `READ_DEPARTMENT` / `READ_INTERBRANCHRULE`; the client form
  lookups (titles, contact types, identity types, legal tenders) stay open. **Regression found and fixed:** the new
  teller rule blocked users holding only `READ_MY_CASHIER`; the teller/cashier read routes now accept it.

Fixed along the way (bugs that were already on `micropay`):

- Deleting a draft or pending client always failed on the fraud module's risk score; the score and its history now
  go with the client (`micropay_fraud_0010`).
- Report parameter fallback labels ("End date" instead of "EndDateSelect").

Database:

- Upstream changelog `0275` and Micropay's `micropay_3000_02` add the same two columns; `0275` now has a
  precondition so it is skipped on existing Micropay databases (a recorded exception to "never edit upstream
  changelogs").

API contract:

- Client responses now go through Jackson. Top-level client fields are unchanged, but **dates inside nested objects**
  (groups, embedded address, office and staff options) are ISO strings instead of `[y,m,d]` arrays, and a few
  keys are new. `mifos-web-next` is unaffected; the legacy Angular `web-app` was not checked.

## Verification (all against the merged code)

| Check | Result |
|---|---|
| Unit tests | All 18 Micropay modules and all upstream modules pass (`fineract-provider` 3,452; needs `forkEvery`) |
| Server start | Clean; replacement check 44/44 |
| Fork integration tests | 118 tests, 0 failures, 2 skipped (Pentaho; a disabled web-hook test) |
| API smoke test | 308 endpoints, 0 failures (269 pass after the ITs created data); the 2 status changes are data rules |
| Staff UI e2e (`mifos-web-next`) | 7/7 pass |
| Upgrade of `fineract-existing-proof.dump` (Oct 9, 2,141 changesets) | 953 changesets ran, 7 skipped by their preconditions; GL totals, loan, savings and client data identical before and after; smoke test 0 failures |

## Before go-live

1. List the savings products with **withhold tax** and the savings charges with a **tax group**: from this release
   their interest and fee income post net of tax.
2. Upstream `0260` folds `force-withdrawal-on-savings-account-limit` into `allow-force-withdrawal-on-savings-account`;
   check the staff UI does not still use the old name.
3. Check the legacy Angular `web-app`, if still in use, against the nested date change in client responses.
4. In `mifos-web-next`, the `test:e2e` script looks for Playwright in the repo root `node_modules`; it is installed
   under `apps/web`.

## Known open items (not blockers)

- The client create/update copy must be re-synced by hand on every merge (upstream changes there will not show as
  conflicts).
- Pre-existing debt listed in `fork-patch-set.md` §5.
- `merge-step2/` working notes: keep as history or delete after the fast-forward.

## How to review

```powershell
cd D:\projects\micropay\fineract-merge
git log --first-parent --oneline 24e201d67f..merge/upstream
git diff 24e201d67f merge/upstream -- custom/            # Micropay's own changes (80 files)
git show 1c61bf70ce 0988155b92                           # post-merge fixes
git diff 7b90ff0d09 merge/upstream --stat -- . ':!custom' # what Micropay still changes in upstream files
```

The money-path code (accounting processors, `AccountingProcessorHelperImpl`, interest poster) was already reviewed
jointly; the decisions are above.
