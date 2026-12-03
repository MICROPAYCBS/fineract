# Micropay privacy controls

Hides clients' personal data from users who do not need it, lets permitted users show one client's data for a while with a reason, and logs who viewed which client's data. It works on the API responses as they leave Fineract (JAX-RS filters registered by `JerseyConfig`, which picks up every `@Provider` bean), so no Fineract core class is changed and every caller with the same user (the staff app, an integration, curl) gets the same result.

- `service`: the filters, the reveal command, the access log, the API (package `com.micropay.fineract.privacy`), `micropay-privacy.properties` and the Liquibase changelog `micropay_privacy_0001_privacy_controls.xml`.

`fineract.module.privacy.enabled` (`FINERACT_MODULE_PRIVACY_ENABLED`, default `true`) switches it off.

Steps 1 (masking) and 2 (read-access log) are built. Consent records, personal data export, retention and erasure, and the encryption and backup notes are later steps.

## Permissions

| Code | Entity / action | Meaning |
| --- | --- | --- |
| `READ_CLIENTPII` | `CLIENTPII` / `READ` | Sees every client's personal data in full |
| `REVEAL_CLIENTPII` | `CLIENTPII` / `REVEAL` | May show one client's data for `reveal-minutes`, giving a reason (a normal audited command) |
| `READ_PRIVACYACCESSLOG` | `PRIVACYACCESSLOG` / `READ` | Reads the access log |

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
| `EXPORT` | `POST /v1/privacy/accesslog/exports` `{what, clientId?, rows?}`: the staff app calls it for its CSV downloads |
| `REVEAL` | Each reveal (detail: the reason) |

A view repeated by the same user for the same client, item, detail and masking within `access-log-dedup-minutes` adds no row; `REVEAL` and `EXPORT` are always written. Client lists and search are not logged (no personal data beyond names). A failure to write the log is logged as an error and does not fail the response.

`GET /v1/privacy/accesslog?clientId=&userId=&item=&fromDate=&toDate=&offset=&limit=` (dates `yyyy-MM-dd`, UTC, inclusive; limit at most 500) needs `READ_PRIVACYACCESSLOG` and returns `{totalFilteredRecords, pageItems}`, newest first.

*Assumption — to be confirmed by compliance/management:* views are deduplicated over 15 minutes; the log is kept 10 years (nothing purges it yet); a log write failure does not block the view; the log is not limited by office.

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

## Assumptions to confirm

> **Assumption — to be confirmed by compliance/management.** Safe defaults where the requirements left the choice open.

- The Fineract API is reachable only through the staff app and the integrations, not directly from staff computers. *Assumption — to be confirmed by compliance/management.*
- The masked field list is as above; names and account numbers stay visible. *Assumption — to be confirmed by compliance/management.*
- A reveal lasts 15 minutes and needs a reason. *Assumption — to be confirmed by compliance/management.*
- The access log deduplicates views over 15 minutes and is kept for 10 years. *Assumption — to be confirmed by compliance/management.*
- Default roles get no new permissions. *Assumption — to be confirmed by compliance/management.*
