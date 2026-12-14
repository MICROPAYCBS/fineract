# Step 2 — infra / security / teller resolutions

## Cash rules (teller)
- CashierTransactionDataValidator: upstream moved the cashier lookup from NamedParameterJdbcTemplate to querydsl
  (SQLQueryFactory). Kept queryFactory + Micropay's ConfigurationReadPlatformService; all Micropay cash rules
  (prevent-cashier-overdraw, require-cashier-for-cash-transactions, active-cashier lookup, cash-out check) unchanged —
  they already sit on upstream's findCashiersOfStaff, which is now querydsl.
- TellerApiResource: upstream's new findCashierOfTeller(tellerId, cashierId) check + pageLimit, plus Micropay's
  fromdate/todate filters on both transaction listings.
- CashierTxnType: upstream's switch-arrow form, plus Micropay's SHORTAGE (106) / OVERAGE (107).
- CashierNotFoundException: upstream added the same (id, cause) constructor; file taken from upstream (no Micropay change left).
- Tests: CashierTransactionDataValidatorTest (upstream) keeps Micropay's config mock; CashierTransactionDataValidatorCashRulesTest
  (Micropay, outside the list but broken by the lookup change) ported to querydsl mocks.

## Security
- AppUser: Micropay TOTP fields/methods kept. Upstream FINERACT-3166 removed JsonCommand from AppUser
  (fromJson, update(command, ..), changePassword(command, ..), getEncodedPassword(command, ..)); followed upstream.
  **Twin breaks**: MicropayAppUserWritePlatformServiceJpaRepositoryImpl calls all four. It must be re-synced with
  upstream AppUserWritePlatformServiceJpaRepositoryImpl (newAppUser(...) and the moved update/password logic), keeping
  Micropay's password-history check, totp reset and lockout behaviour.
- TwoFactorApiResource: upstream returns typed objects (no serializers). Applied to all Micropay endpoints too
  (deliveryMethods, requestToken, validate with client IP/user agent, totp/enroll, totp/confirm). Micropay docs,
  401/403 responses and the HttpServletRequest parameter (session/IP binding) kept. JSON shape unchanged.
- TwoFactorApiResourceSwagger: add/add; kept Micropay's file (superset: TOTP models, error docs). Upstream's model
  names (GetTwoFactorDeliveryMethodsResponse, PostTwoFactorRequestTokenResponse) are not referenced anywhere.
- AuthenticationApiResourceSwagger: both (Micropay session idle fields + upstream isTwoFactorAuthenticationRequired).
- UsersApiResource: upstream's @PartialResponseParameters; added Micropay's "totpEnabled" to all three lists.
  resetTotp endpoint now returns CommandProcessingResult (upstream dropped the serializer field).
- CommandWrapperBuilder/Constants: all Micropay builders/constants kept (resetUserTotp, income sources, compliance,
  client titles, contact types, departments, legal tenders, identity types, inter-branch rules, client contacts).
  Upstream removed address, family-member and office builders + ENTITY_FAMILYMEMBERS (moved to its command
  dispatcher); followed upstream — no Micropay code calls them. If the client fork keeps a legacy family-member
  command path it will need those back.

## Other behaviour moved into upstream's new structure (files outside the list, edited because the Micropay change had to move)
- Datatables: upstream split DatatableWriteServiceImpl into DatatableSchemaService(+Impl) and DatatableEntryWriteService(+Impl).
  Micropay's per-column string validation (DatatableColumnValidationValidator.validateStringValue on insert and update)
  moved into DatatableEntryWriteServiceImpl (Micropay header added).
- Reports: upstream moved Report.validate() to ReportDataValidator. Micropay's SMS report subtype rule
  (Triggered/NonTriggered, SQL required) moved there; Report.java back to pure upstream.
- Jobs: upstream replaced ScheduledJobDetail.update(JsonCommand) with JobUpdateRequest + typed updaters and renamed
  SchedularWritePlatformService -> SchedulerWritePlatformService. Micropay's job description re-applied:
  ScheduledJobDetail.updateDescription, JobUpdateRequest.description (<= 500 chars, new message key in
  fineract-validation ValidationMessages.properties), both update paths in SchedulerWritePlatformServiceJpaRepositoryImpl,
  and "description" in SchedulerJobApiResource's @PartialResponseParameters. JobDetailData keeps description with
  upstream's Instant types. JobExecutionRepository: Micropay markExecutionAbandoned kept + upstream @Override.
- Account number formats: upstream @PartialResponseParameters, extended with Micropay's structured-format fields;
  preview endpoint kept.
- Colliding new tests: kept upstream's SmsCampaignWritePlatformServiceJpaImplTest / JobDetailDataValidatorTest;
  Micropay's moved to ...CaseInsensitiveRowsTest / JobDetailDataValidatorDescriptionTest.

## Expected compile fallout (not fixed — outside scope)
- MicropayAppUserWritePlatformServiceJpaRepositoryImpl (see Security).
- JobDetailData constructor now has description: upstream test JobDetailDataJsonFormatTest (fineract-provider) calls the
  old signature; check the read service / row mapper that builds JobDetailData too.
- ClientIdentifierWritePlatformService was deleted upstream (git paired it with DatatableSchemaService as a rename);
  Micropay's addClientIdentifiers default method went with it — for the client fork / twin rework.
