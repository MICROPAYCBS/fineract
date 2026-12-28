# Commits

Run these from the repository root, in this order. Each block can be pasted whole into Git Bash or PowerShell.
No two commits share a file.

## 1. 20 files

```
git add -- custom/micropay/client/refdata/dependencies.gradle
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/customerclass/api/CustomerClassApiResource.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/customerclass/serialization/CustomerClassCommandFromApiJsonDeserializer.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/customerclass/service/CustomerClassClientValidationServiceImpl.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/customerclass/service/CustomerClassWritePlatformServiceImpl.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/industry/api/IndustryApiResource.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/industry/serialization/IndustryCommandFromApiJsonDeserializer.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/industry/service/IndustryWritePlatformServiceImpl.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/sector/api/SectorApiResource.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/sector/serialization/SectorCommandFromApiJsonDeserializer.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/sector/service/SectorWritePlatformServiceImpl.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/subindustry/api/SubIndustryApiResource.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/subindustry/serialization/SubIndustryCommandFromApiJsonDeserializer.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/subindustry/service/SubIndustryWritePlatformServiceImpl.java
git add -- custom/micropay/client/refdata/src/main/java/org/apache/fineract/portfolio/refdata/UpdateBody.java
git add -- custom/micropay/client/refdata/src/test/java/org/apache/fineract/portfolio/customerclass/CustomerClassTest.java
git add -- custom/micropay/client/refdata/src/test/java/org/apache/fineract/portfolio/industry/IndustryTreeTest.java
git add -- custom/micropay/client/refdata/src/test/java/org/apache/fineract/portfolio/industry/RefdataFixture.java
git add -- custom/micropay/client/refdata/src/test/java/org/apache/fineract/portfolio/refdata/UpdateBodyTest.java
git add -- custom/micropay/client/refdata/src/test/resources/refdata-schema.sql
git commit -m "Refuse sector loops, reversed amounts and unknown restrictions in reference data, let optional values be cleared, count only active addresses for enhanced KYC, and add tests" -m "- a sector cannot be placed under one of its own sub-sectors
- industry and sub-industry amounts: not negative, not above what the column holds, minimum not above maximum, also against the stored value
- customer class: minimum and maximum age are compared with the stored values, an entity class has no ages, the restriction must exist
- deleting a sector, industry, sub-industry or class in use says so instead of showing the database message
- a null in an update clears an optional value (parent, ages, restriction, risk levels, amounts); it was dropped before
- a customer class with KYC level ENHANCED needs an active address at activation; inactive ones no longer count"
```

## 2. 6 files

```
git add -- custom/micropay/loan/service/dependencies.gradle
git add -- custom/micropay/loan/service/src/main/java/com/micropay/fineract/loan/service/MicropayLoanProductWritePlatformServiceJpaRepositoryImpl.java
git add -- custom/micropay/loan/service/src/main/java/com/micropay/fineract/loan/service/MicropayLoanReadPlatformServiceImpl.java
git add -- custom/micropay/loan/service/src/test/java/com/micropay/fineract/loan/service/MicropayLoanProductWritesTest.java
git add -- custom/micropay/loan/service/src/test/java/com/micropay/fineract/loan/service/MicropayLoanReadsTest.java
git add -- custom/micropay/loan/service/src/test/resources/loan-schema.sql
git commit -m "List group loans of a branch, recalculate interest on loans without a pending disbursement, check loan product dates against the stored ones, refuse unknown loan product values, and add loan tests" -m "- the loan list with a branch filter left out loans of groups
- the Recalculate Interest For Loans job skipped every loan without a planned disbursement still to pay out; the first run after deployment recalculates those that are overdue (see decisions.md)
- a close date before the stored start date is refused, and the other way round
- unknown refund types and malformed rates are a 400 instead of a server error"
```

## 3. 3 files

```
git add -- custom/micropay/organisation/service/src/main/java/com/micropay/fineract/organisation/service/MicropayTellerManagementReadPlatformServiceImpl.java
git add -- custom/micropay/organisation/service/src/test/java/com/micropay/fineract/organisation/service/TellerManagementReadTest.java
git add -- fineract-branch/src/main/java/org/apache/fineract/organisation/teller/api/TellerApiResource.java
git commit -m "Apply the from and to date filter on the cashier list of a teller" -m "- fromdate and todate were read but not used; a missing one is now open instead of the business date (as FINERACT-3427)"
```

## 4. 9 files

```
git add -- custom/micropay/infrastructure/service/dependencies.gradle
git add -- custom/micropay/infrastructure/service/src/main/java/com/micropay/fineract/infrastructure/service/MicropayAccountNumberFormatWritePlatformServiceJpaRepositoryImpl.java
git add -- custom/micropay/infrastructure/service/src/main/java/com/micropay/fineract/infrastructure/service/MicropayGenericDataServiceImpl.java
git add -- custom/micropay/infrastructure/service/src/main/java/com/micropay/fineract/infrastructure/service/MicropayReadReportingServiceImpl.java
git add -- fineract-core/src/main/java/org/apache/fineract/infrastructure/dataqueries/service/DatatableColumnValidationValidator.java
git add -- fineract-core/src/test/java/org/apache/fineract/infrastructure/dataqueries/service/DatatableColumnValidationValidatorTest.java
git add -- custom/micropay/infrastructure/service/src/test/java/com/micropay/fineract/infrastructure/service/MicropayAccountNumberFormatTest.java
git add -- custom/micropay/infrastructure/service/src/test/java/com/micropay/fineract/infrastructure/service/MicropayReportsTest.java
git add -- custom/micropay/infrastructure/service/src/test/resources/reporting-schema.sql
git commit -m "Give each PDF report export its own file, return datatable text with line breaks as valid JSON, check account number prefixes, and add reporting tests" -m "- two users exporting the same report at once could receive each other's rows; empty cells no longer shift a row; report names with spaces can be exported
- a line break, tab or backslash in a text made the whole answer invalid JSON
- text can be saved in datatable columns without a length
- an invalid report date is a clear error; a prefix that is too long is refused"
```

## 5. 4 files

```
git add -- custom/micropay/privacy/service/dependencies.gradle
git add -- custom/micropay/privacy/service/src/main/java/com/micropay/fineract/privacy/erasure/ClientAnonymiser.java
git add -- custom/micropay/privacy/service/src/test/java/com/micropay/fineract/privacy/erasure/ErasureDatabaseTest.java
git add -- custom/micropay/privacy/service/src/test/resources/erasure-schema.sql
git commit -m "Let customers who were ever emailed be erased, and add erasure tests" -m "- erasure set the address, subject and message of sent emails to null, which the table does not allow, so the whole erasure failed; they now become [Erased]"
```

## 6. 10 files

```
git add -- custom/micropay/workflow/service/src/main/java/org/apache/fineract/workflow/domain/WorkflowDefinitionRepository.java
git add -- custom/micropay/workflow/service/src/main/java/org/apache/fineract/workflow/domain/WorkflowInstanceActionRepository.java
git add -- custom/micropay/workflow/service/src/main/java/org/apache/fineract/workflow/serialization/WorkflowDefinitionDataValidator.java
git add -- custom/micropay/workflow/service/src/main/java/org/apache/fineract/workflow/service/WorkflowDefinitionAssembler.java
git add -- custom/micropay/workflow/service/src/main/java/org/apache/fineract/workflow/service/WorkflowDefinitionReadPlatformServiceImpl.java
git add -- custom/micropay/workflow/service/src/main/java/org/apache/fineract/workflow/service/WorkflowDefinitionWritePlatformServiceImpl.java
git add -- custom/micropay/workflow/service/src/main/java/org/apache/fineract/workflow/service/WorkflowInstanceProcessServiceImpl.java
git add -- custom/micropay/workflow/service/src/test/java/org/apache/fineract/workflow/service/WorkflowInstanceProcessServiceImplTest.java
git add -- custom/micropay/workflow/service/src/test/java/org/apache/fineract/workflow/WorkflowCheckersTest.java
git add -- custom/micropay/workflow/service/src/test/java/org/apache/fineract/workflow/WorkflowDefinitionsTest.java
git commit -m "Let workflow definitions be changed, count a rejection once per person, refuse incomplete stages, and add workflow tests" -m "- an update that kept any stage code always failed
- one person rejecting twice could reach a threshold of two rejections alone
- duplicate names, null or duplicate stages, too long texts and an unknown status filter are a clear 400"
```

## 7. 3 files

```
git add -- custom/micropay/jobs/sequence/src/main/java/org/apache/fineract/infrastructure/jobs/sequence/serialization/JobSequenceCommandFromApiJsonDeserializer.java
git add -- custom/micropay/jobs/sequence/src/main/java/org/apache/fineract/infrastructure/jobs/sequence/service/JobSequenceExecutionServiceImpl.java
git add -- custom/micropay/jobs/sequence/src/test/java/org/apache/fineract/infrastructure/jobs/sequence/JobSequencesTest.java
git commit -m "Refuse a job sequence step that is not an object, and add job sequence tests" -m "- it was a server error"
```

## 8. 16 files

```
git add -- custom/micropay/treasury/service/dependencies.gradle
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/RatioConfigParser.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryDealDataValidator.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryFxDataValidator.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryHoldingDataValidator.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryLimitDataValidator.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryLiquidityDataValidator.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryStatementDataValidator.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryStressDataValidator.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryWorkflowDataValidator.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/service/TreasuryLadderItemService.java
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/serialization/TreasuryJson.java
git add -- custom/micropay/treasury/service/src/test/java/org/apache/fineract/treasury/api/TreasuryEndpointsTest.java
git add -- custom/micropay/treasury/service/src/test/java/org/apache/fineract/treasury/liquidity/TreasuryQueriesTest.java
git add -- custom/micropay/treasury/service/src/test/java/org/apache/fineract/treasury/service/TreasuryLadderSetupTest.java
git add -- custom/micropay/treasury/service/src/test/resources/treasury-schema.sql
git commit -m "Refuse treasury values of the wrong type and amounts too large to store, and add treasury query, endpoint and setup tests" -m "- an object where text is expected or letters where an id is were a server error in every treasury request; they are now a 400
- ladder items: amounts above the column's maximum and one-off dates outside the active window are refused
- assumptions: bucket codes are checked
- a test calls every treasury endpoint and checks its permission against the changelogs"
```

## 9. 3 files

```
git add -- custom/micropay/client/service/src/main/java/com/micropay/fineract/client/service/MicropayClientCreateUpdateWriteService.java
git add -- custom/micropay/client/service/src/test/java/com/micropay/fineract/client/service/MicropayClientCreateUpdateWriteServiceTest.java
git add -- custom/micropay/client/service/src/test/java/com/micropay/fineract/client/service/MicropayClientSubmitAndIdentifierTest.java
git commit -m "Name a duplicate client account number, and add client create, update and identifier tests" -m "- on PostgreSQL the database message was shown, because the check looked for the MySQL constraint name"
```

## 10. 6 files

```
git add -- custom/micropay/docs/fork-patch-set.md
git add -- integration-tests/src/test/java/org/apache/fineract/integrationtests/client/feign/helpers/FeignRawHttpHelper.java
git add -- custom/micropay/docs/test-coverage/commits.md
git add -- custom/micropay/docs/test-coverage/decisions.md
git add -- custom/micropay/docs/test-coverage/todo.md
git add -- custom/micropay/test/integration/src/test/java/org/apache/fineract/integrationtests/client/SetupRulesIntegrationTest.java
git commit -m "Add setup rules integration tests and record the test coverage work" -m "- includes the core changes above in the fork patch set"
```

Afterwards `git status` should show nothing left to commit. Then `git push`.

## 11. 16 files (steps 9 and 10)

```
git add -- custom/micropay/docs/test-coverage/commits.md
git add -- custom/micropay/docs/test-coverage/todo.md
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/FraudApi.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/blacklist/api/BlacklistApiResourceTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/fia/goaml/FiaGoAmlWriterTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/fia/service/FiaReportDataValidatorTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/fia/service/FiaStrExportTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/hold/api/FraudHoldsApiResourceTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/riskscore/api/RiskScoreApiResourceTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/ruleset/api/FraudRuleSetApiResourceTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/ruleset/service/FraudRuleSetDataValidatorTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/ruleset/service/FraudRuleSetOnDatabaseTest.java
git add -- custom/micropay/fraud/service/src/test/java/org/apache/fineract/fraud/ubo/api/ClientUboApiResourceTest.java
git add -- custom/micropay/privacy/service/src/test/java/com/micropay/fineract/privacy/api/PrivacyErasureApiResourceTest.java
git add -- custom/micropay/treasury/service/src/test/java/org/apache/fineract/treasury/service/TreasuryTransferReadTest.java
git add -- custom/micropay/treasury/service/src/test/resources/treasury-schema.sql
git commit -m "Add fraud API, FIA report, privacy erasure and treasury transfer tests" -m "- fraud module 95% of lines and 84% of branches, all custom modules 93% and 84%
- tests only, no production code changed"
```

## 12. 6 files (step 11)

```
git add -- custom/micropay/docs/test-coverage/commits.md
git add -- custom/micropay/docs/test-coverage/todo.md
git add -- custom/micropay/treasury/README.md
git add -- custom/micropay/treasury/service/src/main/java/org/apache/fineract/treasury/service/TreasuryDealWriteService.java
git add -- custom/micropay/treasury/service/src/test/java/org/apache/fineract/treasury/service/TreasuryDealLifecycleServiceTest.java
git add -- custom/micropay/treasury/service/src/test/java/org/apache/fineract/treasury/service/TreasuryDealWriteServiceTest.java
git commit -m "Undo a roll-over when its new deal is rejected or cancelled, and add treasury deal tests" -m "- the old deal stayed marked as rolled over and could not be rolled over again
- a new deal sent with an empty frequency takes its deal type's frequency"
```

## 13. 9 files (step 12)

```
git add -- custom/micropay/docs/test-coverage/commits.md
git add -- custom/micropay/docs/test-coverage/todo.md
git add -- custom/micropay/jobs/sequence/src/test/java/org/apache/fineract/infrastructure/jobs/sequence/service/JobSequenceRunFailuresTest.java
git add -- custom/micropay/monitoring/sentry/src/test/java/org/apache/fineract/infrastructure/monitoring/sentry/SentryServerExceptionReporterTest.java
git add -- custom/micropay/platform/core/src/test/java/com/micropay/fineract/platform/command/MicropayCommandWrapperBuilderTest.java
git add -- custom/micropay/platform/core/src/test/java/com/micropay/fineract/platform/configuration/MicropayConfigurationServiceImplTest.java
git add -- custom/micropay/savings/service/src/test/java/com/micropay/fineract/savings/service/MicropaySavingsAccountDomainServiceJpaTest.java
git add -- custom/micropay/savings/service/src/test/java/com/micropay/fineract/savings/service/MicropaySavingsInterestAndUndoTest.java
git add -- custom/micropay/savings/service/src/test/java/com/micropay/fineract/savings/service/MicropayShareAccountCommandsTest.java
git commit -m "Add savings, share account, job sequence, settings and error reporting tests" -m "- savings and shares 87% of branches, all custom modules 95% of lines and 85% of branches
- every command of the Micropay command builder is checked against the permissions in the changelogs
- tests only, no production code changed"
```

## 14. 10 files (step 13)

```
git add -- custom/micropay/security/service/dependencies.gradle
git add -- custom/micropay/security/service/src/main/java/com/micropay/fineract/security/service/MicropayAppUserWritePlatformServiceJpaRepositoryImpl.java
git add -- custom/micropay/security/service/src/test/java/com/micropay/fineract/security/auth/MicropayAuthenticationEventsPostProcessorTest.java
git add -- custom/micropay/security/service/src/test/java/com/micropay/fineract/security/auth/MicropayLoginLockoutExpiryTest.java
git add -- custom/micropay/security/service/src/test/java/com/micropay/fineract/security/config/MicropayProductionConfigGuardTest.java
git add -- custom/micropay/security/service/src/test/java/com/micropay/fineract/security/service/MicropayAppUserWritePlatformServiceTest.java
git add -- custom/micropay/security/service/src/test/java/com/micropay/fineract/security/service/MicropaySecurityReadsOnDatabaseTest.java
git add -- custom/micropay/security/service/src/test/java/com/micropay/fineract/security/service/MicropayTwoFactorConfigurationServiceTest.java
git add -- custom/micropay/security/service/src/test/java/com/micropay/fineract/security/service/MicropayTwoFactorServiceDeliveryTest.java
git add -- custom/micropay/security/service/src/test/resources/security-schema.sql
git commit -m "Report database and email errors on users correctly, and add security tests" -m "- a database error without a cause ended in a NullPointerException that hid it
- a failed email to a new user is reported on the email field, not under the address itself
- sign-in, two-factor, user and audit tests, reads on an in-memory database; security 98% of lines and 92% of branches"
```

## 15. 19 files (step 13)

```
git add -- custom/micropay/docs/test-coverage/commits.md
git add -- custom/micropay/docs/test-coverage/todo.md
git add -- custom/micropay/fraud/engine/src/main/java/com/micropay/fraud/engine/ruleset/RuleSetProvider.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/WatchlistIntegrationTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/api/ApiKeyFilterTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/event/ClientNamesTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/ingest/FineractEventMapperTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/ruleset/RuleSetProviderTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/ruleset/RuleSetSettingsTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/scoring/RuleSetScoringTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/watchlist/ListParsersTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/watchlist/WatchlistIndexTest.java
git add -- custom/micropay/fraud/engine/src/test/java/com/micropay/fraud/engine/watchlist/WatchlistRefresherTest.java
git add -- custom/micropay/scoring/service/src/test/java/org/apache/fineract/scoring/authority/AuthorityRuleEvaluatorTest.java
git add -- custom/micropay/scoring/service/src/test/java/org/apache/fineract/scoring/engine/ExpertScorecardEngineTest.java
git add -- custom/micropay/scoring/service/src/test/java/org/apache/fineract/scoring/input/ScoringInputCollectorTest.java
git add -- custom/micropay/scoring/service/src/test/java/org/apache/fineract/scoring/limit/LimitCalculatorTest.java
git add -- custom/micropay/scoring/service/src/test/java/org/apache/fineract/scoring/listener/LoanScoringListenersTest.java
git add -- custom/micropay/scoring/service/src/test/java/org/apache/fineract/scoring/serialization/ScoringRequestValidationTest.java
git commit -m "Refuse an empty fraud rules answer, and add scoring and fraud engine tests" -m "- the answer null from Fineract stopped the rules sync for every tenant after it
- scoring 88% and fraud engine 91% of branches, all custom modules 96% of lines and 87% of branches"
```
