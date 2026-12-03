# Micropay privacy controls

Hides clients' personal data from users who do not need it, lets permitted users show one client's data for a while with a reason, logs who viewed which client's data, keeps clients' consent records and exports a client's personal data for a data subject access request. It works on the API responses as they leave Fineract (JAX-RS filters registered by `JerseyConfig`, which picks up every `@Provider` bean), so no Fineract core class is changed and every caller with the same user (the staff app, an integration, curl) gets the same result.

- `service`: the filters, the reveal command, the access log, consent records, the API (package `com.micropay.fineract.privacy`), `micropay-privacy.properties` and the Liquibase changelogs `micropay_privacy_0001_privacy_controls.xml`, `micropay_privacy_0002_client_consent.xml` and `micropay_privacy_0003_personal_data_export.xml`.

`fineract.module.privacy.enabled` (`FINERACT_MODULE_PRIVACY_ENABLED`, default `true`) switches it off.

Steps 1 (masking), 2 (read-access log), 3 (consent records) and 4 (personal data export) are built. Retention and erasure, and the encryption and backup notes are later steps.

## Permissions

| Code | Entity / action | Meaning |
| --- | --- | --- |
| `READ_CLIENTPII` | `CLIENTPII` / `READ` | Sees every client's personal data in full |
| `REVEAL_CLIENTPII` | `CLIENTPII` / `REVEAL` | May show one client's data for `reveal-minutes`, giving a reason (a normal audited command) |
| `READ_PRIVACYACCESSLOG` | `PRIVACYACCESSLOG` / `READ` | Reads the access log |
| `READ_CLIENTCONSENT` | `CLIENTCONSENT` / `READ` | Reads a client's consent records |
| `CREATE_CLIENTCONSENT` (+ `_CHECKER`) | `CLIENTCONSENT` / `CREATE` | Records that a client gave consent |
| `WITHDRAW_CLIENTCONSENT` (+ `_CHECKER`) | `CLIENTCONSENT` / `WITHDRAW` | Records that a client withdrew consent |
| `EXPORT_CLIENTPERSONALDATA` | `CLIENTPERSONALDATA` / `EXPORT` | Exports a client's personal data, unmasked, giving a reason (never under maker-checker) |

`ALL_FUNCTIONS` sees everything. `ALL_FUNCTIONS_READ` does not imply `READ_CLIENTPII`. No role gets the new permissions from the changelog. *Assumption — to be confirmed by compliance/management.*

## Masking

`PrivacyRequestFilter` (request filter) notes GET requests for client data; `PrivacyResponseFilter` decides, on a 200 response, whether the user sees the client's data (READ_CLIENTPII, or an unexpired row in `m_privacy_reveal_grant`); `PrivacyWriterInterceptor` rewrites the body as it is written (JSON, or CSV for reports), whatever the resource returned.

| Path (below `/v1`) | Masked |
| --- | --- |
| `clients`, `clients/{id}`, `clients/external-id/{id}` | `mobileNo`, `alternativeMobileNo`, `emailAddress`, `alternativeEmailAddress`, `taxIdentificationNumber`; `dateOfBirth` becomes null with `dateOfBirthYear` beside it. In a list, each client the user has no reveal for. |
| `clients/{id}/identifiers` | `documentKey` |
| `client/{id}/addresses` | `street`, `addressLine1`–`3` (district, city and the rest stay) |
| `clients/{id}/familymembers` | `mobileNumber`; `dateOfBirth` as above |
| `clients/{id}/contacts` | `contactValue` |
| `clients/{id}/complianceprofile` | `otherBankAccounts[].accountNumber`, `dpfAlternativeAccountNumber`, `fatcaRegistrationNo` |
| `clients/{id}/images`, `clients/{id}/documents/{doc}/attachment`, `client_identifiers/{id}/documents/{doc}/attachment` | Withheld: 403 `error.msg.privacy.pii.hidden` (the photo, the signature and other files) |
| `datatables/{table}/{clientId}` (tables registered on `m_client`) | The columns in `datatable-pii-columns` |
| `runreports/{name}` (JSON and `exportCSV`) | Columns whose heading matches `report-pii-column-pattern`; a birth date column keeps its year (`1988-**-**`) |

Values keep their last four characters (`StringUtil.maskValue`; six characters or fewer become `****`). Every object with masked values gets `maskedFields: [...]`, which the staff app uses to mark them and offer **Show**.

POST, PUT and PATCH bodies on these paths are refused with 400 `error.msg.privacy.masked.value` when a string looks masked (`^[^*]?\*{2,}[^*]{0,4}$`), so a masked value cannot be saved over the real one.

*Assumption — to be confirmed by compliance/management:* the masked field list above; names and account numbers stay visible; report columns are recognised by heading.

## Reveal

`POST /v1/privacy/clients/{clientId}?command=reveal`, body `{"reason": "..."}` (1–500 characters). Command `CLIENTPII`/`REVEAL`, so it is in `m_portfolio_command_source` like any change. The client must be in the user's office hierarchy. It writes `m_privacy_reveal_grant` (user, client, reason, granted and expiry time, UTC) and an access log row `REVEAL` with the reason; the result's `changes.revealedUntil` says when it ends.

`GET /v1/privacy/clients/{clientId}` returns `{clientId, piiVisible, seesAll, canReveal, revealedUntil, revealMinutes}` for the signed-in user (needs `READ_CLIENT`).

*Assumption — to be confirmed by compliance/management:* a reveal lasts 15 minutes, covers one client and needs a reason.

## Access log

`m_privacy_access_log`: user, client (null for reports and some exports), item, detail, masked (whether the user saw the data masked), time (UTC), IP address (the first `X-Forwarded-For` address, which the staff app sets to its user's address, else the caller's) and correlation id.

| Item | When |
| --- | --- |
| `PROFILE`, `CONTACTS`, `ADDRESSES`, `FAMILY`, `IDENTIFIERS`, `COMPLIANCE_PROFILE`, `DOCUMENTS`, `PHOTO`, `DATATABLE` | A successful GET of that client data (detail: the data table) |
| `PII_REPORT` | A report run that had personal data columns (detail: the report, `(CSV)` for an export) |
| `EXPORT` | a personal data export (detail `Personal data export. Reason: …`), or `POST /v1/privacy/accesslog/exports` `{what, clientId?, rows?}`: the staff app calls it for its CSV downloads |
| `REVEAL` | Each reveal (detail: the reason) |
| `CONSENTS` | A read of the client's consent records |

A view repeated by the same user for the same client, item, detail and masking within `access-log-dedup-minutes` adds no row; `REVEAL` and `EXPORT` are always written. Client lists and search are not logged (no personal data beyond names). A failure to write the log is logged as an error and does not fail the response.

`GET /v1/privacy/accesslog?clientId=&userId=&item=&fromDate=&toDate=&offset=&limit=` (dates `yyyy-MM-dd`, UTC, inclusive; limit at most 500) needs `READ_PRIVACYACCESSLOG` and returns `{totalFilteredRecords, pageItems}`, newest first.

*Assumption — to be confirmed by compliance/management:* views are deduplicated over 15 minutes; the log is kept 10 years (nothing purges it yet); a log write failure does not block the view; the log is not limited by office.

## Consent records

`m_client_consent` keeps one row per change and is never updated: client, purpose and channel (values of the codes `ConsentPurpose` and `ConsentChannel`, system defined), status `GIVEN` or `WITHDRAWN`, the date it was given or withdrawn, an optional evidence document (one of the client's documents), notes, who captured it (the maker of the command), when (UTC) and the command id (set when the change went through approval; empty when it was applied directly, because the command is only saved after it runs). The latest row per client and purpose is in force; a purpose with no row counts as not given.

The code value **description** is the key the module works with; the name can be changed, the description of the purposes cannot:

| Code | Keys |
| --- | --- |
| `ConsentPurpose` | `CORE_PROCESSING` (recorded for information only: the lawful basis is the contract), `MARKETING_SMS`, `MARKETING_EMAIL`, `CREDIT_BUREAU_SHARING`, `THIRD_PARTY_SHARING` |
| `ConsentChannel` | `BRANCH_PAPER`, `BRANCH_DIGITAL`, `USSD`, `APP`, `CALL_CENTRE` |

API (below `/v1/privacy`):

- `GET consents/template`: the active purposes and channels `{id, key, name}`; purposes also have `informationOnly`. Needs any of `READ_`, `CREATE_` or `WITHDRAW_CLIENTCONSENT`.
- `GET clients/{clientId}/consents`: `{clientId, current, history}`. `current` has one row per purpose (`status` `GIVEN`, `WITHDRAWN` or `NOT_RECORDED`, `given`, `givenOnDate`, `withdrawnOnDate`, `lastChange`); `history` lists every row, newest first. Needs `READ_CLIENTCONSENT`; logged in the access log as `CONSENTS`.
- `POST clients/{clientId}/consents` (or `?command=give`) and `?command=withdraw`, body `{purposeId, channelId, consentDate, dateFormat, locale, evidenceDocumentId?, notes?}` (notes up to 500 characters). Commands `CLIENTCONSENT`/`CREATE` and `CLIENTCONSENT`/`WITHDRAW`, so they are audited and can be put under maker-checker (off by default: `can_maker_checker` false).

A change is refused (403, `error.msg.privacy.consent.*`) when consent is already given (`already.given`), when withdrawing consent that is not given (`not.given`), when the date is in the future (`consentDate.in.future`, tenant date) or before the last change for the purpose (`consentDate.before.last.change`). The client must be in the user's office or one below it.

**Using consent elsewhere**

- Java: `ClientConsentService.hasConsent(clientId, ConsentPurpose.CREDIT_BUREAU_SHARING)` is true only when the latest record gives consent. There is no credit bureau integration in Micropay (core's `creditBureauIntegration` is the Myanmar Thitsaworks connector and is not used); a future one must call `hasConsent` before sending a client's data.
- SQL: the view `v_client_consent_current` (`client_id`, `purpose_key`, `purpose_name`, `status`, `consent_date`, `consent_id`) holds the row in force per client and purpose. SMS campaigns select their recipients with a report (core), so the report's SQL filters them:

  ```sql
  AND EXISTS (SELECT 1 FROM v_client_consent_current cc
              WHERE cc.client_id = c.id AND cc.purpose_key = 'MARKETING_SMS' AND cc.status = 'GIVEN')
  ```

  Nothing in core enforces this; a campaign whose report lacks the condition sends to everyone it selects.
- `THIRD_PARTY_SHARING` is recorded only; staff check it before sharing.

*Assumption — to be confirmed by compliance/management:* the purposes and channels above; core processing relies on the contract, not on consent; no record means consent is not given; a withdrawal takes effect immediately.

## Personal data export

`POST /v1/privacy/clients/{clientId}/export` with `{reason}` (at most 500 characters) answers a data subject access request. It needs `EXPORT_CLIENTPERSONALDATA` and the client in the user's office or one below it. It runs the command `CLIENTPERSONALDATA` / `EXPORT` first, so the export is in the audit trail (`m_portfolio_command_source`, with the reason) and in the access log (`EXPORT`, masked `false`), and then returns the data in one JSON document, unmasked: the export is the client's own data. The permission cannot be put under maker-checker, because the export is handed over at once.

It is a `POST`, not a `GET`, so that the reason travels in the body and is audited, not in a URL that proxies and server logs keep.

| Key | Contents |
| --- | --- |
| `export` | when, by whom, the business date and the transaction period |
| `client` | profile: names, title, date of birth, gender, marital status, nationality, phone numbers, emails, TIN, client type and classification, customer class, industry, office, relationship officer, dates; `nonPerson` for an organisation |
| `identifiers` | identification documents: type, number, status, issue and expiry dates |
| `addresses`, `contacts`, `familyMembers`, `incomeSources` | as captured |
| `complianceProfile` | PEP and FATCA answers, other bank |
| `otherBankAccounts`, `beneficialOwners` | as captured |
| `datatables` | every data table registered against `m_client`: its rows for the client (none are registered today) |
| `consents` | `current` and `history`, as on the consent API |
| `savingsAccounts`, `loans` | each account with its product, status, balances and the transactions of the last 12 months to the business date (type, amount, balance after, reversed, payment type, receipt number) |
| `shareAccounts` | product, shares, dates |
| `notes` | notes written on the client (not on its accounts) |
| `documents` | the client's and its identification documents' details (name, file name, type, size, dates), not the files |

**Left out on purpose.** Nothing in the export may tip the client off about an investigation, so these are never read: FIA reports and their transactions (`m_fia_report*`), AML alerts and regulatory reports (`m_aml_*`), fraud signals and alerts, watchlist matches, blacklist entries (`m_client_blacklist`), risk scores, history and overrides (`m_client_risk_*`), the customer risk profile and the client sub-status, credit scoring decisions and overrides (`m_scoring_*`), amount holds and releases with their reasons, account block reasons, and loan fraud and NPA flags. Internal accruals, the privacy access log and the files themselves are also left out. A new table holding investigation data must not be registered as a client data table, or it will be exported.

The staff app turns the JSON into a PDF (and offers the JSON file) on the client's Privacy tab.

*Assumption — to be confirmed by compliance/management:* what is included and left out above; 12 months of transactions; the export is unmasked for authorised staff; staff hand it to the client after checking who they are (there is no self-service); notes written on the client are included, so staff must not write investigation notes there.

## Settings

| Property (environment variable) | Default |
| --- | --- |
| `fineract.module.privacy.enabled` (`FINERACT_MODULE_PRIVACY_ENABLED`) | `true` |
| `fineract.module.privacy.reveal-minutes` (`FINERACT_MODULE_PRIVACY_REVEAL_MINUTES`) | `15` |
| `fineract.module.privacy.access-log-dedup-minutes` (`FINERACT_MODULE_PRIVACY_ACCESS_LOG_DEDUP_MINUTES`) | `15` |
| `fineract.module.privacy.datatable-pii-columns` (`FINERACT_MODULE_PRIVACY_DATATABLE_PII_COLUMNS`) | empty; `table.column,...` |
| `fineract.module.privacy.report-pii-column-pattern` (`FINERACT_MODULE_PRIVACY_REPORT_PII_COLUMN_PATTERN`) | phone, email, birth, national ID, passport, document number, street, address line |

## Gaps (not built)

- **Batch API.** `POST /v1/batches` runs the inner requests inside Fineract without going through the JAX-RS filters, so they are neither masked nor logged. Keep the batch permission away from users who must not see personal data, or add masking there in a later step.
- Client data embedded in other resources (for example `groups/{id}?associations=clientMembers`, loan or savings templates) is not masked.
- Pentaho PDF, XLS and HTML report output is not masked (JSON and CSV are).
- FIA reports (goAML XML) read the database directly and always contain full details.
- SMS campaigns check marketing consent only when their report's SQL filters on `v_client_consent_current` (see Consent records).

## Assumptions to confirm

> **Assumption — to be confirmed by compliance/management.** Safe defaults where the requirements left the choice open.

- The Fineract API is reachable only through the staff app and the integrations, not directly from staff computers. *Assumption — to be confirmed by compliance/management.*
- The masked field list is as above; names and account numbers stay visible. *Assumption — to be confirmed by compliance/management.*
- A reveal lasts 15 minutes and needs a reason. *Assumption — to be confirmed by compliance/management.*
- The access log deduplicates views over 15 minutes and is kept for 10 years. *Assumption — to be confirmed by compliance/management.*
- Consent purposes are core processing (contract, for information only), marketing by SMS, marketing by email, credit bureau sharing and third-party sharing; channels are branch paper, branch digital, USSD, app and call centre. *Assumption — to be confirmed by compliance/management.*
- Core processing relies on the contract, not on consent. No consent record means consent is not given. A withdrawal takes effect immediately. *Assumption — to be confirmed by compliance/management.*
- The personal data export includes and leaves out what is listed under Personal data export, covers 12 months of transactions, is unmasked for staff with the permission, and is handed to the client by staff (no self-service). Client notes are included. *Assumption — to be confirmed by compliance/management.*
- Default roles get no new permissions. *Assumption — to be confirmed by compliance/management.*
