# Test coverage goal

Goal: 80% or more of lines and of branches over all custom Micropay modules, and no business module below 70% of lines.
Unit tests only; integration tests are not counted. Commit messages are in `commits.md`, open decisions in `decisions.md`.

| Date | Lines | Branches | After |
|---|---|---|---|
| 2026-12-26 | 83% | 74% | start (`client/refdata` not measured) |
| 2026-12-26 | 88% | 80% | steps 1 to 6 |
| 2026-12-26 | 91% | 82% | step 7: goal reached |
| 2026-12-26 | 93% | 84% | steps 9 and 10 (all modules measured again) |
| 2026-12-28 | 95% | 85% | step 12 |
| 2026-12-28 | 96% | 87% | step 13 |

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
- [x] 12. Areas below 80% of branches: savings and shares 97% / 87% (was 75% of branches), job sequences 97% / 80%,
      `platform/core` 100% / 100%, `monitoring/sentry` 98% / 100%; no defects found
- [x] 13. Security 98% / 92% (was 83% / 80%), scoring 99% / 88%, fraud engine 98% / 91%; three defects fixed

The lowest business module is loan, 88% of lines. Two modules still show less than 80% of branches in the report,
GL balances (57%) and workflow (72%), because the report counts methods that EclipseLink generates (`_persistence_*`).
Without those, they are at 97% and 92%, and job sequences at 90%. The lowest of the others is transaction batches, 82%.
