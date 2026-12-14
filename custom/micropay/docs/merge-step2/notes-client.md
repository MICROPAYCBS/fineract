# Step 2: client / group / address / office conflicts

All 21 files in g-client.txt are resolved and staged. Copies of the Micropay versions of the files upstream deleted
are in C:/Users/HP/AppData/Local/Temp/claude/s/326194910188/deleted-micropay/ (needed for the twin rework).

## Decisions

- **Client search** (`SearchingClientRepositoryImpl`): upstream skips the office filter for head-office users and
  filters on `client.office.hierarchy`; Micropay's cross-branch client access is kept by also skipping the filter when
  `isCrossBranchClientAccessEnabledForCurrentUser()` is true.
- **Client identifiers** (FINERACT-2294 moved them to typed commands; `ClientIdentifier` is now a plain Lombok entity,
  `ClientIdentifierCommand`, its deserializer and the old write service are deleted). Micropay's rules are ported into
  upstream's `ClientIdentifierWriteServiceImpl` (Micropay header added):
  - create requires `status` (400 if missing; upstream defaulted to Active) and accepts only Active/Inactive, any case
    (upstream threw IllegalArgumentException, a 500, on a bad value);
  - update accepts any case (upstream's raw `valueOf("Inactive")` failed), ignores an unchanged status, keeps the
    `active` column in step with the status (it backs `unique_active_client_identifier`; upstream left it stale);
  - a status-only update is allowed again (upstream rejected it as "no parameters").
  - Micropay's `ClientIdentifierUpdateTest` (entity-level, methods gone) is replaced by
    `fineract-provider/src/test/.../client/service/ClientIdentifierWriteServiceImplStatusTest`.
  - Dropped: the `documentDescription` alias for `description` (nothing in Micropay or the web app sends it).
  - Identifier template still returns Micropay's `identityTypeOptions`.
- **Addresses** (FINERACT-2293: typed `AddressCreateRequest`/`AddressUpdateRequest`, `AddressDomainService`):
  - postal code limit raised 10 -> 20 on both requests and in `ValidationMessages.properties`, matching
    micropay_3093 (`m_address.postal_code` VARCHAR(20)). Upstream IT
    `ClientTest.testClientAddressCreationRejectsPostalCodeLongerThanTheColumn` sends 11 chars and will now fail; it
    needs a 21-char value if upstream ITs are run.
  - `isPrimary` added to both typed requests (Micropay's primary-address rule needs it). The rule itself lives in the
    address twin, which must be rebuilt (see below). Upstream's own `@Size(max=100)` covers Micropay's other length
    checks.
- **Office**: upstream (FINERACT-3051) moved create/update to typed `OfficeCreateRequest`/`OfficeUpdateRequest` and
  `OfficeWriteService`. Micropay's only change to the deleted deserializer was allowing `branchProfile`; the branch
  profile save lives in the office twin, so it moves with the twin rework. **Until then, creating/updating an office
  through the new pipeline does not save the branch profile** (and may reject the `branchProfile` field).
- **Family members** (FINERACT-2292: typed create/update/delete): Micropay's `emailAddress` (50) and `address` (500)
  added to `ClientFamilyMembers` (now Lombok), `FamilyMemberCreateRequest`/`FamilyMemberUpdateRequest` (with `@Length`
  and new messages) and to `FamilyMemberWriteServiceImpl.updateFamilyMember`. The create mapper (MapStruct) picks them
  up by name. The nested-create deserializer keeps Micropay's checks; upstream removed `validateForUpdate`.
- **Groups/centers**: upstream rewrote creation to typed requests. Micropay's structured manual account-number check
  moved into `createAndPersistGroupingType` (covers both groups and centers); `GroupConfiguration` passes
  `accountNumberManualEntryValidator` again.
- **Client charges**: kept Micropay's cross-branch transaction office plus upstream's new pay-from-savings
  (FINERACT-3195, `setFundingSavingsTransactionId`). **Money path for the joint review:** upstream's savings funding
  withdraws from the savings account using the client charge's office, before Micropay sets the cross-branch
  servicing office on the client transaction. Check the journal entries for a cross-branch client charge paid from
  savings.
- **ClientsApiResource**: upstream returns typed `ClientData` / `CommandProcessingResult`; Micropay's ApiResponse docs
  and template fields (title, nationality, risk profile, marital status, customer class + options) are kept; the
  savings lookup uses upstream's `retrieveSavingsAccountsForClientLookup`. **Check the web app**: the client JSON is
  now produced by Jackson from `ClientData` getters instead of the old serializer.
- **ClientApiConstants**: upstream removed unused constants; Micropay keeps only the ones still used
  (`contacts`, `incomeSources`, `complianceProfile`, `clientIdentifiers`, `MARITAL_STATUS`, `maritalStatusIdParamName`).
- **ClientWritePlatformServiceJpaRepositoryImpl**: upstream turned it into a facade over three split services
  (FINERACT-3161 style). The Micropay twin seam (`@ConditionalOnMissingBean`) stays on the facade, so the twin still
  replaces the whole thing and misses upstream's changes in the split services until it is re-synced.
- **ClientAddressApiResource**: taken from upstream (it already uses the `AddressReadPlatformService` interface,
  Micropay's only change).
- **GuarantorTestBuilder** (IT helper): deleted upstream as unused; Micropay only added a national ID to it.

## Twins that must be adapted (not edited here)

- `MicropayClientIdentifierWritePlatformServiceJpaRepositoryImpl`: implements the deleted
  `ClientIdentifierWritePlatformService` and uses the deleted `ClientIdentifierCommand`, its deserializer and
  `ClientIdentifier.create(...)`. Rebuild as a `ClientIdentifierWriteService` bean (create/update/delete typed
  requests) keeping `validateDocumentKey` and Micropay's document-type checks; nested identifiers on client create
  (`addClientIdentifiers(Client, JsonCommand)`) need a home (client twin) and the entity builder.
- `MicropayAddressWritePlatformServiceImpl`: implements the deleted `AddressWritePlatformService`. Rebuild as an
  `AddressDomainService` bean (create/update typed requests) with the primary-address rule (use the new `isPrimary`).
- `MicropayOfficeWritePlatformServiceJpaRepositoryImpl`: uses the deleted `OfficeCommandFromApiJsonDeserializer`;
  create/update now go through `OfficeWriteService`. Move branch-profile saving there (needs a `branchProfile` field
  on the typed office requests or a separate call).
- `MicropayClientFamilyMembersWritePlatformServiceImpl` / `...ReadPlatformServiceImpl`: use the removed
  `validateForUpdate` and the old entity constructor; update/delete now go through `FamilyMemberWriteService`.
- `MicropayClientWritePlatformServiceJpaRepositoryImpl` (+ `...DeleteClientTest`): re-sync with the split client
  services; references removed identifier/family-member APIs.
- `MicropayClientIdentifierValidationServiceImpl`: references removed identifier classes.
- `MicropayClientDataValidatorTest`: constructor now takes `ClientDatatableChecksReadService` instead of
  `EntityDatatableChecksRepository`.
- Any Micropay `SavingsAccountReadPlatformService` twin: `ClientsApiResource` now uses
  `ClientSavingsAccountLookupReadService.retrieveSavingsAccountsForClientLookup` (upstream impl), not the twin's
  `retrieveForLookup` — check Micropay's filtering of that lookup is not lost.
