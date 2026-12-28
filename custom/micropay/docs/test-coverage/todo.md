# Test coverage goal

Goal: 80% or more of lines and of branches over all custom Micropay modules, and no business module below 70% of lines.
Unit tests only; integration tests are not counted. Commit messages are in `commits.md`, open decisions in `decisions.md`.

| Date | Lines | Branches | After |
|---|---|---|---|
| 2026-12-26 | 83% | 74% | start (`client/refdata` not measured) |
| 2026-12-26 | 88% | 80% | steps 1 to 6 |
| 2026-12-26 | 91% | 82% | step 7: goal reached |
| 2026-12-26 | 93% | 84% | steps 9 and 10 (all modules measured again) |

- [x] 1. `client/refdata`: 92% lines, 96% branches
- [x] 2. Loan 87% / 89%; from/to date filter on a teller's cashier list
- [x] 3. Infrastructure 97% / 91%
- [x] 4. Privacy 93% / 82%
- [x] 5. Workflow 96% / 72%
- [x] 6. Job sequences 93% / 72%
- [x] 7. Treasury 93% / 84%, client 95% / 90%
- [x] 8. Decisions 3 and 6: a null clears an optional value, enhanced KYC needs an active address
- [x] 9. Fraud 95% / 84%: API classes, FIA report checks and export files, life of a fraud rules version
- [x] 10. Privacy erasure API and treasury transfer lists, which had no tests
- [x] 11. Treasury deals: creating and editing 100% / 95%, accrual to maturity 99% / 88%; two defects fixed (treasury now 95% / 86%)

The lowest business module is security, 83% of lines. `platform/core` (2%) and `monitoring/sentry` (25%) hold plumbing
and are counted in the total, but are not business modules.
