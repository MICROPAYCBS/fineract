# Micropay privacy controls

Hides clients' personal data from users who do not need it, lets permitted users show one client's data for a while with a reason, logs who viewed which client's data, keeps clients' consent records, exports a client's personal data for a data subject access request, and erases closed clients' personal data once the retention period has ended. It works on the API responses as they leave Fineract (JAX-RS filters registered by `JerseyConfig`, which picks up every `@Provider` bean), so no Fineract core class is changed and every caller with the same user (the staff app, an integration, curl) gets the same result.

- `service`: the filters, the reveal command, the access log, consent records, the API (package `com.micropay.fineract.privacy`), `micropay-privacy.properties` and the Liquibase changelogs `micropay_privacy_0001_privacy_controls.xml`, `micropay_privacy_0002_client_consent.xml`, `micropay_privacy_0003_personal_data_export.xml` and `micropay_privacy_0004_retention_erasure.xml`.

`fineract.module.privacy.enabled` (`FINERACT_MODULE_PRIVACY_ENABLED`, default `true`) switches it off.

Steps 1 (masking), 2 (read-access log), 3 (consent records), 4 (personal data export) and 5 (retention and erasure) are built. Step 6 is documentation only: protecting the data in the deployment (encryption at rest, encrypted and tested backups, backup retention matching erasure, TLS to the databases, Kafka and the fraud engine, S3 encryption, Kafka retention, secrets).

User and operator documentation (documentation repository, `content/docs`):

- `administrators/system/privacy-overview.mdx`: every privacy feature in one table, and the known gaps (batch requests and PDF/Excel reports not masked, credit bureau consent not enforced, erasure not tested against accounting entries).
- `administrators/system/privacy-controls.mdx`: permissions, what is hidden, the access log, consent, export, retention and erasure, settings and limits.
- `administrators/system/data-protection.mdx`: data protection in deployment, with an operator checklist. *Assumption — to be confirmed by compliance/management: the operator is responsible for encryption at rest and backups; backups are kept 35 days daily and 12 months monthly; the `external-events` topic keeps events 7 days.*
- `end-users/clients/hidden-customer-details.mdx`, `customer-consent.mdx`, `export-personal-data.mdx`, `erase-personal-data.mdx`: how staff use each feature.

## Permissions

| Code | Entity / action | Meaning |
| --- | --- | --- |
| `READ_CLIENTPII` | `CLIENTPII` / `READ` | Sees every client's personal data in full |
| `REVEAL_CLIENTPII` (+ `_CHECKER`) | `CLIENTPII` / `REVEAL` | May show one client's data for `reveal-minutes`, giving a reason (a normal audited command) |
| `READ_PRIVACYACCESSLOG` | `PRIVACYACCESSLOG` / `READ` | Reads the access log |
| `READ_CLIENTCONSENT` | `CLIENTCONSENT` / `READ` | Reads a client's consent records |
| `CREATE_CLIENTCONSENT` (+ `_CHECKER`) | `CLIENTCONSENT` / `CREATE` | Records that a client gave consent |
| `WITHDRAW_CLIENTCONSENT` (+ `_CHECKER`) | `CLIENTCONSENT` / `WITHDRAW` | Records that a client withdrew consent |
| `EXPORT_CLIENTPERSONALDATA` | `CLIENTPERSONALDATA` / `EXPORT` | Exports a client's personal data, unmasked, giving a reason (never under maker-checker) |
| `READ_PRIVACYERASURE` | `PRIVACYERASURE` / `READ` | Sees the erasure queue and a client's retention, legal hold and erasure status |
| `REQUEST_PRIVACYERASURE` | `PRIVACYERASURE` / `REQUEST` | Requests erasure of a closed client's personal data, giving a reason |
| `APPROVE_PRIVACYERASURE` | `PRIVACYERASURE` / `APPROVE` | Approves an erasure someone else requested; the client is anonymised |
| `REJECT_PRIVACYERASURE` | `PRIVACYERASURE` / `REJECT` | Rejects an erasure request, giving a reason |
| `SET_LEGALHOLD` | `LEGALHOLD` / `SET` | Places or releases a legal hold on a client's data, giving a reason |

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

It can be put under maker-checker (off by default: `can_maker_checker` false). The reveal then goes to the user who asked for it, never to the approver, and the minutes start at the approval. The client must be in both users' office hierarchy. The access log names the requester, without an IP address; the approver is in `m_portfolio_command_source`.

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
| `ERASURE` | An erasure request, approval or rejection, with the reason |

A view repeated by the same user for the same client, item, detail and masking within `access-log-dedup-minutes` adds no row; `REVEAL`, `EXPORT` and `ERASURE` are always written. Client lists and search are not logged (no personal data beyond names). A failure to write the log is logged as an error and does not fail the response.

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

## Retention and erasure

A closed client's personal data is kept for `privacy-retention-years` (global configuration, per tenant, default 10) after the closure date. After that it may be erased; it is never erased automatically. *Assumption — to be confirmed by compliance/management.*

**Queue.** The nightly **Privacy Retention** job (`PRV_RETN`, 00:45) adds a `QUEUED` row to `m_privacy_erasure` for every closed client (`status_enum` 600) whose closure date is at least the retention period ago and who is not already queued, requested or erased. It also retries the fraud engine scrub of erased clients whose scrub is still `PENDING`. It erases nothing.

**Request and approval.** One user requests the erasure with a reason (`POST /v1/privacy/erasure/clients/{clientId}?command=request`, `REQUEST_PRIVACYERASURE`); a different user approves it (`POST /v1/privacy/erasure/requests/{id}?command=approve`, `APPROVE_PRIVACYERASURE`, optional note) or anyone with `REJECT_PRIVACYERASURE` rejects it with a reason (`command=reject`). The approver cannot be the requester. A client can be requested without being queued if the retention period has ended. A rejected request stays as evidence and the client is queued again the next night. All four are normal audited commands (`PRIVACYERASURE` / `REQUEST`, `APPROVE`, `REJECT`; `LEGALHOLD` / `SET`), never under maker-checker, and request, approval and rejection are written to the access log (`ERASURE`, always).

**Blocks.** Checked at the request and again at the approval; the refusal lists every reason (`error.msg.privacy.erasure.blocked`):

| Code | Blocks while |
| --- | --- |
| `NOT_CLOSED` | the client is not closed |
| `RETENTION` | the retention period has not ended (the message gives the legal reason and the date) |
| `OPEN_ACCOUNTS` | a savings, deposit, loan or share account is not closed (withdrawn, rejected and closed count as closed) |
| `GUARANTOR` | the client is an active guarantor (existing customer) on a loan that is not closed |
| `FRAUD_HOLD` | a fraud hold is active on the client or one of its accounts |
| `BLACKLIST` | a blacklist entry is not `REMOVED` |
| `FIA_REPORT` | an FIA report names the client (as subject or in its transactions) and is within `fia-report-retention-years` of its submission (or creation, if not submitted) |
| `OPEN_ALERTS` | the fraud engine has open (not closed) alerts on the client; an engine that cannot be reached blocks too. Without an engine connection, the counts the engine last reported (`m_client_fraud_signal`) are used |
| `PENDING_APPROVALS` | a maker-checker command on the client or its accounts is waiting for approval |
| `LEGAL_HOLD` | a legal hold is in force (`m_privacy_legal_hold`; `POST /v1/privacy/erasure/clients/{clientId}/legalhold` with `{active, reason}`, `SET_LEGALHOLD`) |
| `ERASED` | the client is already erased |

*Assumption — to be confirmed by compliance/management:* the block list is complete.

**Anonymise, not delete.** On approval, in one transaction (JDBC, no core change):

- `m_client`: the display name becomes `Erased client {id}` (first name `Erased`, last name `client {id}`; for an organisation the full name); middle name, date of birth, mobile and other mobile, email and other email, external id, TIN and photo are cleared.
- Deleted: identification documents, addresses (and their `m_address` rows), contacts, family members, accounts at other banks, documents of the client and of its identification documents (signature included) with their stored files, and the photo with its file.
- Cleared: employer name and address, occupation, supporting document and remarks of income sources; PEP position, PEP relative, FATCA number and alternative bank details of the compliance profile; beneficial owners' names (`Erased`), ID type, ID number and nationality; incorporation number and remarks of an organisation; consent notes and evidence document; the text of notes on the client and its accounts (`[Erased]`); outbound SMS numbers and texts and email addresses and texts; the columns of client data tables listed in `datatable-pii-columns`.
- Kept: the client row and id, accounts, transactions, the general ledger, consent records (purpose, status, dates), FIA reports, blacklist history, risk scores, the audit trail and the access log.

The evidence stays in `m_privacy_erasure`: who queued, requested and approved (or rejected) it, when, the reasons, the retention dates, and `erased_summary` with the counts of what was erased (and files that could not be deleted). `GET /v1/privacy/erasure/queue` (status, clientId, offset, limit) and `GET /v1/privacy/erasure/requests/{id}` read it; `GET /v1/privacy/erasure/clients/{clientId}` gives a client's retention, legal hold, blocks (asking the engine) and history (`READ_PRIVACYERASURE`).

**Fraud engine.** After the approval is saved, Fineract calls the engine (`POST /api/v1/privacy/clients/{clientId}/scrub`, with the `X-API-Key`): the client copy's name and date of birth, the client name on watchlist matches, the analysts' notes on the client's alerts and their history, and the client's name in watchlist alert reasons are replaced or cleared. Alerts, scores, amounts and the listed entries stay. The engine's address and key are the fraud module's engine connection for the tenant (the stored setting, then `fineract.module.fraud.engine-url` / `-api-key`, then the legacy properties below; see `custom/micropay/fraud/README.md`, Engine connection). If the engine cannot be reached the scrub stays `PENDING` and the nightly job retries it. The open-alert check uses `GET /api/v1/privacy/clients/{clientId}/alerts`. *Assumption — to be confirmed by compliance/management:* the engine scrub covers what is listed here.

**Not erased.** Database backups keep the data until they age out under the backup policy; the audit trail (`m_portfolio_command_source`, which holds the JSON of past commands such as the client's creation) and server logs keep what they recorded; the credit report table (`m_creditreport`) is keyed by national ID, not by client. *Assumption — to be confirmed by compliance/management.*


## Settings

| Property (environment variable) | Default |
| --- | --- |
| `fineract.module.privacy.enabled` (`FINERACT_MODULE_PRIVACY_ENABLED`) | `true` |
| `fineract.module.privacy.reveal-minutes` (`FINERACT_MODULE_PRIVACY_REVEAL_MINUTES`) | `15` |
| `fineract.module.privacy.access-log-dedup-minutes` (`FINERACT_MODULE_PRIVACY_ACCESS_LOG_DEDUP_MINUTES`) | `15` |
| `fineract.module.privacy.datatable-pii-columns` (`FINERACT_MODULE_PRIVACY_DATATABLE_PII_COLUMNS`) | empty; `table.column,...` |
| `fineract.module.privacy.report-pii-column-pattern` (`FINERACT_MODULE_PRIVACY_REPORT_PII_COLUMN_PATTERN`) | phone, email, birth, national ID, passport, document number, street, address line |
| `fineract.module.privacy.fraud-engine-url` (`FINERACT_MODULE_PRIVACY_FRAUD_ENGINE_URL`) | empty. Legacy: used only when the tenant has no engine address stored and `fineract.module.fraud.engine-url` is empty. With no engine connection at all the engine is not called; the alert counts it last reported are used and nothing is scrubbed there |
| `fineract.module.privacy.fraud-engine-api-key` (`FINERACT_MODULE_PRIVACY_FRAUD_ENGINE_API_KEY`) | empty; the engine's `fraud.api.key`. Legacy, as above; the engine is only called when the connection has a key |
| `fineract.module.privacy.fia-report-retention-years` (`FINERACT_MODULE_PRIVACY_FIA_REPORT_RETENTION_YEARS`) | `10` |

The retention period itself is the global configuration `privacy-retention-years` (per tenant, default 10; a disabled or empty value means 10).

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
- Retention: a closed client's personal data is kept for 10 years after closure (`privacy-retention-years`), then may be erased. *Assumption — to be confirmed by compliance/management.*
- Erasure anonymises the client (name becomes "Erased client {id}", personal details cleared or deleted); it never deletes the client, accounts, transactions or ledger entries. *Assumption — to be confirmed by compliance/management.*
- Nothing is erased automatically: the nightly job only lists clients; a person requests and a different person approves. *Assumption — to be confirmed by compliance/management.*
- The list of blocks under Retention and erasure is complete (in particular: open AML alerts and credit bureau records are not checked, and FIA reports are kept 10 years from submission). *Assumption — to be confirmed by compliance/management.*
- Erased data stays in database backups until they age out under the backup policy; the audit trail and the logs keep what they recorded. *Assumption — to be confirmed by compliance/management.*
- The fraud engine scrub covers the client copy, watchlist matches, alert notes and the name in watchlist reasons; alerts, scores and amounts stay. *Assumption — to be confirmed by compliance/management.*
- Default roles get no new permissions. *Assumption — to be confirmed by compliance/management.*
