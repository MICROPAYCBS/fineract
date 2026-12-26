# Micropay fraud detection

Fineract streams every money movement out to the fraud engine, and analysts or the engine can put a fraud hold on a client, savings account or loan. Scoring, watchlist screening and the dashboard run outside Fineract and reach it only through the event stream and the hold API, so no upstream service is replaced.

- `service`: fraud hold API, command handlers, validation and JDBC storage, and the engine connection setting and the engine API through Fineract (package `org.apache.fineract.fraud`).
- `starter`: auto-configuration, `micropay-fraud.properties` and the Liquibase changelogs.
- `engine`: the fraud engine, a separate Spring Boot service that scores every transaction, screens clients against sanctions lists, and raises alerts (see [Fraud engine](#fraud-engine) and [Watchlist screening](#watchlist-screening)). It is not part of the Fineract jar or image.
- `local`: a Docker Compose file with Kafka and the engine's database for a developer machine (see [Run it locally](#run-it-locally)).

`fineract.module.fraud.enabled` (`FINERACT_MODULE_FRAUD_ENABLED`, default `true`) switches the hold API off for a deployment.

## Transaction stream

`micropay_fraud_0001_external_events.xml` enables these external events for every tenant:

| Event | Why fraud needs it |
| --- | --- |
| `ClientCreateBusinessEvent`, `ClientActivateBusinessEvent` | Watchlist screening at onboarding |
| `SavingsDepositBusinessEvent` | Deposits, including incoming transfers |
| `SavingsWithdrawalBusinessEvent` | Withdrawals, including outgoing transfers |
| `SavingsAccountForceWithdrawalBusinessEvent` | Withdrawals that bypass balance checks |
| `LoanDisbursalTransactionBusinessEvent` | Disbursements |
| `LoanTransactionMakeRepaymentPostBusinessEvent` | Repayments, including transfers to loans |
| `LoanAdjustTransactionBusinessEvent` | Reversed or adjusted loan transactions |

An account transfer shows up as a savings withdrawal plus a savings deposit or loan repayment, so it needs no event of its own. Nothing is sent until a producer is configured. For Kafka:

```properties
FINERACT_EXTERNAL_EVENTS_ENABLED=true
FINERACT_EXTERNAL_EVENTS_KAFKA_ENABLED=true
FINERACT_EXTERNAL_EVENTS_KAFKA_BOOTSTRAP_SERVERS=kafka:9092
FINERACT_EXTERNAL_EVENTS_KAFKA_TOPIC_NAME=external-events
```

Messages are Avro `MessageV1` (schemas in `fineract-avro-schemas`). Events can be switched per tenant at runtime with `PUT /v1/externalevents/configuration`.

## Fraud holds

A hold uses Fineract's own controls, so every existing check keeps working:

| Hold on | Effect |
| --- | --- |
| `SAVINGS_ACCOUNT` | Blocks debits on the account; credits still go in |
| `CLIENT` | Blocks debits on all of the client's active savings accounts |
| `LOAN` | Flags the loan as fraud |

Each hold records what it actually changed in `m_fraud_hold_effect`. Releasing a hold reverts only those changes, and hands a change over to another active hold that still needs it. An account someone had already blocked stays blocked.

```http
POST /v1/fraud/holds
{ "entityType": "CLIENT", "entityId": 42, "reason": "Sanctions list match",
  "source": "WATCHLIST", "externalReference": "alert-1093" }

POST /v1/fraud/holds/7?command=release
{ "note": "Customer identity verified" }

GET  /v1/fraud/holds?entityType=CLIENT&entityId=42&status=ACTIVE
GET  /v1/fraud/holds/7
```

`source` is `MANUAL` (default), `FRAUD_ENGINE` or `WATCHLIST`. Only one active hold is allowed per client, account or loan. Placing and releasing go through the command pipeline, so both are in the audit trail.

Permissions (grouping `fraud`): `READ_FRAUD_HOLD`, `CREATE_FRAUD_HOLD`, `RELEASE_FRAUD_HOLD`. Create and release can be put under maker-checker.

## Known limits

- A client hold does not block savings accounts opened after it was placed.
- Blocking debits on a dormant account clears its dormant sub-status, as Fineract's own debit block does.
- Holds do not publish events of their own yet; the dashboard reads them from the API.

## Fraud engine

`engine` reads Fineract's external events from Kafka, scores every savings and loan transaction, and stores an alert with its reasons whenever the score reaches the alert threshold. It flags after posting and never blocks a transaction itself. It has its own PostgreSQL database and runs as its own process.

```bash
./gradlew :custom:micropay:fraud:engine:test        # FRAUD_TEST_DB_URL=<an empty test database> adds the PostgreSQL tests
./gradlew :custom:micropay:fraud:engine:bootJar     # build/libs/micropay-fraud-engine-<version>.jar
java -jar micropay-fraud-engine-<version>.jar
```

The `STANDALONE_SERVICE` file in the module keeps it out of `app/boot` and `custom/docker`. Fineract must publish events to Kafka (see [Transaction stream](#transaction-stream)) and the "Send Asynchronous Events" job must be active, since that job sends the queued events.

### Settings

All settings are in `fraud-engine.properties` and can be set by environment variable. The alert threshold, auto-hold, alert email (on/off, severity, recipients), rule and watchlist matching settings below are only the fallback for a tenant whose [fraud rules](#fraud-rules) were never read.

| Variable | Default | Meaning |
| --- | --- | --- |
| `FRAUD_DB_URL`, `FRAUD_DB_USERNAME`, `FRAUD_DB_PASSWORD` | `jdbc:postgresql://localhost:5432/fraud_engine` | The engine's database; Liquibase creates the `fe_*` tables |
| `FRAUD_KAFKA_BOOTSTRAP_SERVERS`, `FRAUD_KAFKA_TOPIC`, `FRAUD_KAFKA_GROUP_ID` | `localhost:9092`, `external-events`, `fraud-engine` | Where Fineract publishes |
| `FRAUD_ENGINE_PORT` | `8090` | HTTP port |
| `FRAUD_API_KEY` | none | Required `X-API-Key` header; the API refuses every call while it is unset |
| `FRAUD_TIME_ZONE` | `Africa/Kampala` | Used by the odd hours rule |
| `FRAUD_ALERTS_THRESHOLD` | `40` | Lowest score that raises an alert; 60 and up is medium, 80 and up is high |
| `FRAUD_FINERACT_ENABLED`, `FRAUD_FINERACT_BASE_URL`, `FRAUD_FINERACT_USERNAME`, `FRAUD_FINERACT_PASSWORD` | off | Fineract API access, used to find the client behind an account and to place holds |
| `FRAUD_FINERACT_TIMEOUT_MS` | `30000` | How long to wait for Fineract before a call counts as failed |
| `FRAUD_AUTO_HOLD_ENABLED` | off | Place a `FRAUD_ENGINE` hold on the account for alerts scoring 90 or more |
| `FRAUD_NOTIFY_ENABLED` | off | Email each new alert (transaction or watchlist) at `FRAUD_NOTIFY_MIN_SEVERITY` or above |
| `FRAUD_NOTIFY_TO`, `FRAUD_NOTIFY_FROM` | none | Comma-separated recipients, and the sender address |
| `FRAUD_NOTIFY_MIN_SEVERITY` | `HIGH` | `LOW`, `MEDIUM` or `HIGH` |
| `FRAUD_NOTIFY_ALERT_URL` | none | The staff app's alert page with `{id}` for the alert id, e.g. `https://cbs.example.com/fraud/alerts/{id}`; no link when empty |
| `FRAUD_NOTIFY_SMTP_HOST`, `FRAUD_NOTIFY_SMTP_PORT`, `FRAUD_NOTIFY_SMTP_USERNAME`, `FRAUD_NOTIFY_SMTP_PASSWORD` | port `587` | The mail server; no username means no login |
| `FRAUD_NOTIFY_SMTP_START_TLS`, `FRAUD_NOTIFY_SMTP_SSL` | `true`, `false` | STARTTLS on port 587, or TLS from the start on port 465 |

Alert emails are sent after the alert is stored, on a thread of their own, so a slow or failing mail server never delays scoring. A failed send is logged and not retried; the alert itself is unaffected. The staff app also shows the count of new high alerts on the Fraud menu and a pop-up when one arrives, so email is for analysts who are not in the app.

`fraud.rules.material-amount.<currency>` is the smallest amount worth an alert (UGX 1,000,000, KES 40,000, USD 300). `fraud.rules.reporting-threshold.<currency>` is the large transaction reporting limit that the structuring rule watches (UGX 20,000,000, KES 1,000,000, USD 10,000; the UGX value still needs confirming with compliance). Other currencies use the `DEFAULT` entries.

### How a transaction is scored

Each transaction is compared with the history of the same account: the usual amount in the same direction, how many transactions came before it in the last hour and day, what came in during the last hour, how long the account was quiet, the local hour, and how long ago the client was activated. Every rule that fires adds a reason with a score:

| Rule | Score | Fires when |
| --- | --- | --- |
| `STRUCTURING` | 60 | 3 or more transactions within 24 hours between 90% and 100% of the reporting threshold |
| `RAPID_IN_OUT` | 55 | A withdrawal takes at least 80% of what came in during the last hour |
| `DORMANT_REACTIVATION` | 50 | A material withdrawal from an account quiet for 180 days or more |
| `LARGE_AMOUNT` | 45 | A material amount 4 or more standard deviations above the account's usual amount |
| `VELOCITY_HOUR` / `VELOCITY_DAY` | 40 / 30 | 10 transactions in an hour, or 30 in a day |
| `FIRST_LARGE_AMOUNT` | 35 | 5x the material amount with fewer than 5 past transactions to compare with |
| `NEW_CLIENT_HIGH_VALUE` | 35 | 5x the material amount from a client activated less than 30 days ago |
| `ODD_HOURS` | 20 | A material withdrawal between 00:00 and 05:00 local time |
| `ANOMALY` | 25 to 60 | The anomaly model rates the transaction as unusual for the tenant |

Scores combine so that several weak signals add up without passing 100: two 50s make 75, not 100. The points, thresholds and on/off switches are in the [fraud rules](#fraud-rules) in force; the `fraud.rules.*` properties only apply to a tenant whose rules were never read.

The anomaly model is an isolation forest trained per tenant on recent transactions, with no fraud labels needed. It starts scoring once a tenant has 500 transactions and retrains every 6 hours (`fraud.anomaly.*`). Analyst verdicts are stored with each alert so a supervised model can be trained on them later.

Loan reversals and adjustments are stored but not scored. Client events record when each client was activated.

### Alerts API

All calls need the `X-API-Key` header.

```http
GET   /api/v1/alerts?type=TRANSACTION&status=NEW&severity=HIGH&tenantId=default&clientId=42&assignedTo=jane&from=2026-10-01T00:00:00Z&sort=SCORE&offset=0&limit=50
GET   /api/v1/alerts/17
PATCH /api/v1/alerts/17
{ "status": "IN_REVIEW", "assignedTo": "jane", "note": "Calling the customer", "actor": "jane" }

PATCH /api/v1/alerts/17
{ "verdict": "FRAUD", "note": "Confirmed account takeover", "actor": "jane" }

GET   /api/v1/stats?tenantId=default&from=2026-10-01T00:00:00Z&to=2026-11-01T00:00:00Z
```

`type` is `TRANSACTION` or `WATCHLIST`. `status` is `NEW`, `IN_REVIEW` or `CLOSED`; setting a `verdict` (`FRAUD` or `NOT_FRAUD`) closes the alert. `sort` is `SCORE` (highest first, the default) or `NEWEST`; `from` and `to` filter on when the transaction happened. A transaction alert carries the transaction, its score and severity, and every reason. A watchlist alert has no transaction fields; it carries the client, the screening time in `occurredAt`, and its `watchlistMatches`. In the list only the strongest reason is included; `GET /api/v1/alerts/{id}` returns them all.

Every change is kept in the alert's `history`, with the `actor` who made it (the fraud dashboard sends the signed-in user).

`/api/v1/stats` is what the dashboard's overview and reports are built from: alerts raised in the period (default the last 30 days) by type, severity, status and verdict, per day (UTC), and per reason with how many were judged fraud or not fraud, plus the open backlog by severity whatever its age.

### Engine limits

- Fineract's savings and loan events do not name the client, so the engine looks the client up through the Fineract API once per account. While `FRAUD_FINERACT_ENABLED` is off, rules that need the client (new client) only work for transfers.
- Every event is processed once per tenant; replays from Kafka are skipped.
- Auto-hold is off until the thresholds are agreed.

### Engine connection and the API through Fineract

Only Fineract holds the engine's key. The staff app never calls the engine; it calls `/v1/fraud/engine/...`, where Fineract checks the user's permissions, forces the tenant to the signed-in tenant, adds `X-API-Key` and forwards the call (`org.apache.fineract.fraud.engine`).

**Connection setting** (per tenant). The engine's base URL and key are stored as the `FRAUD_ENGINE` external service (`c_external_service` / `c_external_service_properties`, rows `base_url` and `api_key`, seeded empty by `micropay_fraud_0009_engine_connection.xml`, which also widens `c_external_service_properties.value` to 500 characters). The upstream `/externalservice` API does not accept this name, so the rows are only reachable here.

```http
GET /v1/fraud/engine/connection     { "baseUrl": "https://fraud.example:8090", "apiKeySet": true, "configured": true, "source": "SETTING" }
PUT /v1/fraud/engine/connection     { "baseUrl": "https://fraud.example:8090", "apiKey": "..." }
```

- `GET` never returns the key. `configured` means a valid http(s) address and a key. `source` is `SETTING` (an address is stored), `PROPERTIES` (no address stored, so the properties below apply) or `NONE`.
- `PUT` is the command `FRAUDENGINE` / `UPDATE`; send `baseUrl`, `apiKey` or both. `baseUrl` `""` clears it; otherwise an absolute `http://` or `https://` address without user name, query or fragment, at most 500 characters (trailing slashes are dropped). `apiKey` left out keeps the key, `""` clears it, otherwise at most 500 characters. The key is masked (`***`) in the audit trail and `changes` show `baseUrl` and `apiKeyChanged`, never the key. Error codes: `validation.msg.fraudengine.baseUrl.invalid`, `.baseUrl.too.long`, `.apiKey.too.long`, `.apiKey.invalid` (not text), `.no.parameters.for.update` (empty body).
- **Fallback.** When no address is stored: `fineract.module.fraud.engine-url` / `fineract.module.fraud.engine-api-key` (`FINERACT_MODULE_FRAUD_ENGINE_URL` / `FINERACT_MODULE_FRAUD_ENGINE_API_KEY`), then the privacy module's legacy `fineract.module.privacy.fraud-engine-url` / `-api-key`. The stored setting always wins, the key included.
- The resolved connection is cached per tenant for 60 seconds; a change clears that tenant's entry at once. The privacy module's erasure checks use the same connection.
- **Permissions** (grouping `configuration`, no maker-checker): `READ_FRAUDENGINE` (or `ALL_FUNCTIONS_READ`), `UPDATE_FRAUDENGINE`.

**Engine API through Fineract.** Success bodies are the engine's JSON unchanged. These calls are not commands: no audit rows and no maker-checker; the engine keeps the alert history.

| Fineract | Engine | Allowed (`ALL_FUNCTIONS` always) |
| --- | --- | --- |
| `GET /v1/fraud/engine/alerts?type&status&severity&clientId&assignedTo&from&to&sort&offset&limit` | `GET /api/v1/alerts?tenantId=<tenant>&...`; any other parameter (`tenantId` included) is refused with 400 | `READ_FRAUD_HOLD` or `ALL_FUNCTIONS_READ` |
| `GET /v1/fraud/engine/alerts/{id}` | `GET /api/v1/alerts/{id}`; 404 when the alert is another tenant's | `READ_FRAUD_HOLD`, `ALL_FUNCTIONS_READ`, `CREATE_FRAUD_HOLD`, `CREATE_CLIENTBLACKLIST`, `READ_FIAREPORT`, `CREATE_FIAREPORT`, `UPDATE_FIAREPORT`, `MARKSUBMITTED_FIAREPORT` |
| `PUT /v1/fraud/engine/alerts/{id}` (status, verdict, assignedTo, note) | the tenant check above, then `PATCH /api/v1/alerts/{id}` with `actor` set to the signed-in user | `READ_FRAUD_HOLD` held by a role (`ALL_FUNCTIONS_READ` is not enough) or `MARKSUBMITTED_FIAREPORT` |
| `GET /v1/fraud/engine/stats?from&to` | `GET /api/v1/stats?tenantId=<tenant>&...` | `READ_FRAUD_HOLD` or `ALL_FUNCTIONS_READ` |
| `GET /v1/fraud/engine/watchlist/sources` | `GET /api/v1/watchlist/sources` | `READ_FRAUD_HOLD` or `ALL_FUNCTIONS_READ` |
| `POST /v1/fraud/engine/watchlist/refresh` | `POST /api/v1/watchlist/refresh`; answers `{"status":"started"}`, or `{"status":"running"}` when the engine says 409 | `READ_FRAUD_HOLD` held by a role |
| `POST /v1/fraud/engine/watchlist/check` (name, dateOfBirth, partyType) | `POST /api/v1/watchlist/check` | `READ_FRAUD_HOLD`, `ALL_FUNCTIONS_READ`, `CREATE_CLIENT`, `CREATE_CLIENTUBO`, `UPDATE_CLIENTUBO`, `CREATE_CLIENTBLACKLIST`, `UPDATE_CLIENTBLACKLIST` |
| `GET /v1/fraud/engine/rules/status` | `GET /api/v1/rules/status?tenantId=<tenant>` | `READ_FRAUDRULESET` or `ALL_FUNCTIONS_READ` |
| `POST /v1/fraud/engine/rules/refresh` | `POST /api/v1/rules/refresh?tenantId=<tenant>` | `READ_FRAUDRULESET`, `APPROVE_FRAUDRULESET` or `CANCEL_FRAUDRULESET` held by a role |

Errors use Fineract's error JSON with the code below as `userMessageGlobalisationCode` (and in `errors[0]`). They never contain the key, the engine's address or its response body; the log has the method, the engine path and the outcome only.

| Situation | HTTP | Code |
| --- | --- | --- |
| No valid address or no key | 503 | `error.msg.fraud.engine.unconfigured` |
| Connect failure or timeout (10 s each); after one, calls for the same tenant and address fail at once for 30 s | 503 | `error.msg.fraud.engine.unreachable` |
| The engine answered 401 or 403 (wrong key) | 503 | `error.msg.fraud.engine.rejected` |
| The engine answered 404, or the alert is another tenant's | 404 | `error.msg.fraud.engine.not.found` |
| The engine answered 400 | 400 | `error.msg.fraud.engine.bad.request` |
| Any other answer, or a success that is not JSON | 502 | `error.msg.fraud.engine.failed` |
| The user lacks the permission | 403 | `error.msg.not.authorized` |

## Fraud rules

The engine's rules, scores and thresholds, and the large cash report settings, are kept in Fineract as numbered **rule set versions** (`org.apache.fineract.fraud.ruleset`, table `m_fraud_rule_set`) and changed in the staff app under **Fraud › Rules**, with a second user approving. One version is in force per tenant at any time; the engine reads it without a restart.

- **Version 1** is seeded by `micropay_fraud_0008_fraud_rule_sets.xml` with the values the engine and the LCTR job used before (the table under [How a transaction is scored](#how-a-transaction-is-scored), the `fraud.rules.*` amounts and the old `fineract.module.fraud.fia.lctr.*` defaults), approved and in force from 2000-01-01, so nothing changes on upgrade.
- **Lifecycle.** `POST /v1/fraud/rulesets` copies the version in force into a `DRAFT` (one draft or pending version at a time). `PUT` changes it (only the settings sent; `null` removes a currency or watchlist), `DELETE` discards it. `?command=submit` makes it `PENDING`; `?command=approve` with an optional `effectiveFrom` (ISO time with offset; empty is now, up to 5 minutes past counts as now) makes it `APPROVED`; `?command=reject` with a `reason` sends it back to `DRAFT`; `?command=cancel` withdraws an approved version that is not yet in force. The approver must not be the user who created, last changed or submitted it.
- **Which version is in force.** The `APPROVED` version with the latest `effective_from_utc` at or before now (the higher version wins a tie). The API shows approved versions as `SCHEDULED`, `ACTIVE` or `RETIRED`. `GET /v1/fraud/rulesets/effective` returns the current and next scheduled version with the server time; the engine reads it.
- **Settings.** `alerts` (threshold and severity bands), `rules.<CODE>` (on/off, points and each rule's own numbers), `anomaly`, `autoHold`, `watchlist` (match threshold, auto-hold, the lists screened), `riskTiers`, `notifications` (on/off, minimum severity, recipients), `largeCash` (daily aggregation, period, working days to the due date) and `amounts.materialAmount` / `amounts.reportingThreshold` per currency with a `DEFAULT`. Bounds and checks between settings are in `FraudRuleSettings` and `FraudRuleSetDataValidator`.
- **One reporting threshold.** `amounts.reportingThreshold` is both the amount the structuring rule watches and the LCTR threshold (in the local currency, `fineract.module.fraud.fia.local-currency`). The `fineract.module.fraud.fia.lctr.*` properties are no longer read.
- **Permissions** (grouping `fraud`): `READ_FRAUDRULESET`, `CREATE_`, `UPDATE_`, `DELETE_`, `SUBMIT_`, `APPROVE_`, `REJECT_`, `CANCEL_FRAUDRULESET`. The engine's Fineract user needs `READ_FRAUDRULESET`.

### How the engine reads the rules

`RuleSetSync` reads `/fraud/rulesets/effective` for each tenant in `fraud.watchlist.tenants` every `fraud.rule-sets.sync-interval-ms` (60 s) and `RuleSetProvider` keeps the current and next version; the next one takes over at its effective time even if Fineract cannot be reached then. Every read is saved in `fe_rule_set_cache`, so after a restart with Fineract down the engine scores with the last version it read (source `CACHE`). A tenant never read uses the engine's own `fraud.*` properties (source `PROPERTIES`). A read that fails or does not parse keeps the version the engine has and is reported as the last error.

Each scored transaction (`fe_transaction.rule_set_version`) and each alert (`fe_alert.rule_set_version`, shown on the alert page) records the version it was scored with.

```http
GET  /api/v1/rules/status?tenantId=default      (X-API-Key) version, source, next version, last read, last error, stale
POST /api/v1/rules/refresh?tenantId=default     read now; the staff app calls it after an approval or cancel
```

| Property | Default | Meaning |
| --- | --- | --- |
| `fraud.rule-sets.enabled` (`FRAUD_RULE_SETS_ENABLED`) | `true` | Read the rules from Fineract (needs `FRAUD_FINERACT_ENABLED`) |
| `fraud.rule-sets.sync-interval-ms` | `60000` | How often |
| `fraud.rule-sets.stale-after-ms` | `300000` | When the status shows the rules as out of date |

Once a tenant's rules are read, the alert, rule, anomaly, auto-hold, watchlist match, risk tier and notification **properties no longer apply to it**: change them under Fraud › Rules. Properties still set the database, Kafka, Fineract access, SMTP server, sender, alert link and time zone. An installation that switched on auto-hold or alert emails through environment variables must set the same in a new rule set version, since version 1 has them off.

## Watchlist screening

The engine screens every client against sanctions lists and raises a `WATCHLIST` alert, in the same queue as transaction alerts, when a client's name matches a listed person or organisation.

| List | Source | Format |
| --- | --- | --- |
| `OFAC` | US Treasury Specially Designated Nationals | `SDN.XML` |
| `UN` | UN Security Council Consolidated List | `consolidated.xml` |
| `EU` | EU consolidated financial sanctions list | XML 1.1 |
| any name | A local CSV file, for a domestic list, PEPs or an internal blacklist | see below |

### When clients are screened

- When Fineract reports a client created or activated (`ClientCreateBusinessEvent`, `ClientActivateBusinessEvent`).
- Every night at 02:00 Kampala time (`FRAUD_WATCHLIST_REFRESH_CRON`). The engine downloads every list, keeps the stored copy when a download fails or a list shrinks by more than half, copies all clients from Fineract (when `FRAUD_FINERACT_ENABLED` is on), and re-screens every client whose name changed or who was not yet screened against the current lists with the match level and choice of lists now in force. So a new match level, or a list switched on under Fraud › Rules, reaches existing clients in the next run; matches already alerted are not alerted again. Copying from Fineract is how clients created before the engine ran, and renamed clients, get screened; Fineract sends no event for a client update.
- On the first start, the lists are loaded straight away instead of waiting for the night.
- On demand: `POST /api/v1/watchlist/refresh` starts the same run in the background.

### How names are matched

Names are compared after removing accents, punctuation, titles (Mr, Dr, Hajji) and company suffixes (Ltd, Limited). Words are paired in any order, small spelling differences and initials are tolerated, and a missing or extra middle name costs little. A single-word name only matches the same single word. A person is only compared with listed people, and an organisation with listed organisations; listed vessels and aircraft are skipped. Weak aliases (OFAC) and low quality aliases (UN) are left out.

The name score runs from 0 to 100. The date of birth then adjusts it: a matching date adds 5, and a date more than a year away from every listed date takes off 25. A score of `FRAUD_WATCHLIST_MATCH_THRESHOLD` (85) or more raises an alert. Severity is high from 95, medium from 90, low below that.

Each client is alerted once per listed entry. An analyst who marks the alert `NOT_FRAUD` will not see the same match again after the next refresh, but will see a new entry the client matches.

### Settings

| Variable | Default | Meaning |
| --- | --- | --- |
| `FRAUD_WATCHLIST_ENABLED` | `true` | Screening on or off |
| `FRAUD_WATCHLIST_MATCH_THRESHOLD` | `85` | Lowest score that raises an alert |
| `FRAUD_WATCHLIST_REFRESH_CRON` | `0 0 2 * * *` | When the nightly run starts, in `FRAUD_TIME_ZONE` |
| `FRAUD_WATCHLIST_OFAC_ENABLED`, `_UN_ENABLED`, `_EU_ENABLED` | `true` | Each published list on or off |
| `FRAUD_WATCHLIST_OFAC_URL`, `_UN_URL`, `_EU_URL` | the publishers' URLs | Where to download from; a local file path also works |
| `FRAUD_WATCHLIST_SYNC_CLIENTS`, `FRAUD_WATCHLIST_TENANTS` | `true`, `default` | Copy clients of these tenants from Fineract each night |
| `FRAUD_WATCHLIST_AUTO_HOLD_ENABLED` | off | Place a `WATCHLIST` hold on the client for matches scoring 95 or more |

The engine needs outbound https access to the three publishers. A local list is added with `fraud.watchlist.files.<NAME>=<path>`. Its first row names the columns, multiple values are separated by `|`, and lines starting with `#` are ignored:

```csv
uid,type,name,aliases,birth_dates,programs
L-1,PERSON,Brian Mugisha Okello,Brian Okello|B. M. Okello,1985-11-20,Internal blacklist
L-2,ENTITY,Quick Cash Ventures Ltd,,,FIA notice
```

A paid provider (World-Check, Dow Jones, LexisNexis and the like) is added as a Spring bean implementing `WatchlistProvider`. It is refreshed, stored and matched like the built-in lists.

### Watchlist API

```http
GET  /api/v1/watchlist/sources        # each list's version, entry count, last load and last error
POST /api/v1/watchlist/refresh        # 202 when started, 409 when a run is already going
POST /api/v1/watchlist/check
{ "name": "Brian Okello", "dateOfBirth": "1985-11-20", "partyType": "PERSON" }
```

`check` screens a name without storing anything or raising an alert, for use during onboarding before the client exists. `partyType` is `PERSON`, `ENTITY` or left out.

### Privacy API (erasure)

Fineract's privacy module calls these when a closed customer's personal data is erased (custom/micropay/privacy, Retention and erasure):

```http
GET  /api/v1/privacy/clients/{clientId}/alerts?tenantId=default   # { openAlerts, openWatchlistAlerts }: open alerts block the erasure
POST /api/v1/privacy/clients/{clientId}/scrub?tenantId=default    # after the erasure: name and notes replaced or cleared
```

The scrub replaces the name and clears the date of birth in the client copy (`fe_client_profile`), replaces the client name on watchlist matches and in watchlist alert reasons with `Erased client {id}`, and clears the analysts' notes on the client's alerts and their history. Alerts, scores, amounts and the listed entries' names stay. It can be repeated. *Assumption — to be confirmed by compliance/management:* this scope is enough.

`LiveListsTest` downloads and parses the real lists; it runs only with `FRAUD_WATCHLIST_LIVE_TEST=true` and is worth running when a publisher changes its format.

### Watchlist limits

- A name in another script (for example Cyrillic or Arabic) only matches a listed name in the same script; there is no transliteration yet.
- Screening covers client names only, not guarantors, signatories or transfer counterparties.
- Matching is name-based and tuned to favour recall; expect analysts to clear common-name false positives.

## FIA reports

Reports to the Financial Intelligence Authority (FIA), in `org.apache.fineract.fraud.fia`. It covers **suspicious transaction reports (STR)**, prepared by hand about one customer, and **large cash transaction reports (LCTR)**, prepared each night by a job (see below). The old `m_aml_*` tables are left unused.

A report moves through these statuses:

| Status | Who | What can change |
| --- | --- | --- |
| `DRAFT` | Preparer (`CREATE_FIAREPORT`, `UPDATE_FIAREPORT`) | Everything; can be deleted |
| `PENDING_APPROVAL` | Sent by `SUBMIT_FIAREPORT`; grounds need 30 characters | Nothing |
| `REJECTED` | Approver (`REJECT_FIAREPORT`) with a reason | Everything again; can be deleted |
| `APPROVED` | Approver (`APPROVE_FIAREPORT`) | Nothing; the goAML XML and its SHA-256 are stored |
| `SUBMITTED` | `MARKSUBMITTED_FIAREPORT` with FIA's reference and date | Nothing |

The user who created, last changed or sent a report cannot approve or reject it, whatever their permissions. This check is in the service, so it holds without Fineract's maker-checker. Every step is a command (entity `FIAREPORT`), so it is in the audit trail, and each step and every download is also recorded in `m_fia_report_event`.

**Due date.** An STR is due 2 working days after the date suspicion was formed (`str-due-working-days`). Saturdays and Sundays are always skipped, as are active Fineract holidays of the customer's office. The tenant's working-days setting is not used, because it is set to all seven days locally. A report is overdue while it is not submitted and the due date has passed.

**Contents.** A report is about one customer. It holds the grounds, the action taken, copies of fraud engine alerts (the staff app sends a snapshot of each alert) and transactions copied from Fineract: savings deposits and withdrawals and loan disbursements and repayments of that customer, not reversed. Foreign currency amounts are converted with the active treasury MID rate. A transaction paid with a payment type marked as cash is cash.

**goAML XML.** `FiaGoAmlWriter` writes the file on approval from the report and the customer record as they are then. The codes come from `fineract.module.fraud.fia.goaml.*` in `micropay-fraud.properties`. When `xsd-path` points to the goAML schema, the XML is checked against it and approval fails if it does not validate. Approval also fails when a foreign currency transaction has no local value (no treasury rate). Missing customer details (date of birth, identity document, address) do not stop approval; the staff app shows them as "Not recorded" so the preparer can fix the customer record first, and the XSD check (when set) refuses a file the schema requires them in. The XML can only be downloaded once stored; a CSV of the report can be downloaded at any time. Formulas are neutralised in the CSV.

An address from the location picker is written with the sub-county as `city`, the district as `state`, and street, village, parish and county in `address`. The picker keeps the district in `m_address.city` and the county in `county_district`. Any address without all six levels is written as its columns say. To be confirmed against the FIA schema.

```http
GET  /v1/fia/reports?type=STR&status=DRAFT,REJECTED&overdue=true&search=…&orderBy=due&offset=0&limit=50
GET  /v1/fia/reports/12
GET  /v1/fia/reports/transactions?clientId=3&fromDate=2026-09-01&toDate=2026-12-03
GET  /v1/fia/reports/party?clientId=3
GET  /v1/fia/reports/alerts/5
POST /v1/fia/reports
{ "reportType": "STR", "clientId": 3, "suspicionFormedOn": "2026-12-03", "dateFormat": "yyyy-MM-dd", "locale": "en",
  "grounds": "…", "actionTaken": "…", "alerts": [{ "alertId": 5, "snapshot": { … } }],
  "transactions": [{ "accountType": "SAVINGS", "transactionId": 41 }] }
PUT  /v1/fia/reports/12            (same body; DRAFT or REJECTED only)
DELETE /v1/fia/reports/12          (DRAFT or REJECTED only)
POST /v1/fia/reports/12?command=submit         { "note": "…" }
POST /v1/fia/reports/12?command=approve        { "note": "…" }
POST /v1/fia/reports/12?command=reject         { "reason": "…" }
POST /v1/fia/reports/12?command=markSubmitted  { "fiaReference": "…", "submittedOn": "2026-12-04", "dateFormat": "yyyy-MM-dd", "locale": "en" }
GET  /v1/fia/reports/12/export?format=xml|csv|xlsx  (EXPORT_FIAREPORT)
```

Permissions (grouping `compliance`): `READ_FIAREPORT`, `CREATE_FIAREPORT`, `UPDATE_FIAREPORT`, `DELETE_FIAREPORT`, `SUBMIT_FIAREPORT`, `APPROVE_FIAREPORT`, `REJECT_FIAREPORT`, `MARKSUBMITTED_FIAREPORT`, `EXPORT_FIAREPORT`, `EXCLUDE_FIAREPORT`, and `RUN_FIALCTR` for the large cash run.

When a report is marked submitted, the staff app adds "Reported to FIA as STR-… on … (FIA reference …)." to the note of each fraud engine alert in it. Fineract does not call the engine.

Settings (`fineract.module.fraud.fia.*`):

| Key | Default | Meaning |
| --- | --- | --- |
| `str-due-working-days` | `2` | Working days from suspicion to the due date |
| `local-currency` | `UGX` | Currency of `amount_local` and the goAML local amounts |
| `lctr.*` | (removed) | The large cash threshold, daily aggregation, period and due working days are now in the [fraud rules](#fraud-rules) (`amounts.reportingThreshold` for the local currency and `largeCash.*`) |
| `goaml.rentity-id` | `TO-BE-CONFIRMED` | The institution's goAML reporting entity id |
| `goaml.rentity-branch` | empty | Branch code, if FIA issued one |
| `goaml.submission-code` | `E` | Electronic submission |
| `goaml.report-code.str`, `.lctr` | `STR`, `LCTR` | goAML report codes |
| `goaml.funds-code.cash`, `.other` | `K`, `A` | Funds type for cash and other transactions |
| `goaml.transmode.cash`, `.other` | `CASH`, `TRANSFER` | Transaction mode codes |
| `goaml.identifier-types` | `National ID=NID;…` | Fineract document types to goAML identifier types |
| `goaml.genders`, `goaml.country-codes` | | Value maps; countries also match English country names |
| `goaml.indicators`, `goaml.default-indicator` | empty | Report indicators by alert reason code |
| `goaml.xsd-path` | empty | goAML schema file; empty skips the check |

### Large cash transaction reports (LCTR)

`FiaLctrService` builds the LCTR of a period; the **FIA Large Cash Transactions** job (`FIA_LARGE_CASH_TRANSACTIONS`, short name `FRD_LCTR`, nightly at 02:00) runs it as the system user for the previous business day, and `POST /v1/fia/reports/lctr/run` (command `FIALCTR`/`RUN`, permission `RUN_FIALCTR`) runs it for a chosen day.

- **What is read.** Every customer's savings deposits and withdrawals and loan disbursements and repayments in the period up to the day, not reversed, whose payment type has `is_cash_payment`. Accounts of groups (no `client_id`) are left out. Foreign currency is converted with the active treasury MID rate on or before the transaction date.
- **What is reported.** A line is `SINGLE` when its local amount is at or above the reporting threshold of the fraud rules in force, `AGGREGATE` when (with `largeCash.aggregateDaily`) the customer's cash on that day in the same direction (IN: deposits and repayments; OUT: withdrawals and disbursements) reaches it together, and `NO_RATE` when it is in a foreign currency with no rate; the reason is stored in `m_fia_report_transaction.lctr_basis`.
- **One report per period.** `m_fia_report` with `report_type = 'LCTR'`, `period_from`/`period_to` and no client; reference `LCTR-<year>-<n>`. `largeCash.period` is `DAILY` (default), `WEEKLY` (Monday to Sunday) or `MONTHLY`. The due date is `largeCash.dueWorkingDays` working days after the period ends, skipping weekends and the head office's holidays. A period with nothing at the threshold gets no report.
- **Running again.** A `DRAFT` or `REJECTED` report is built again from the transactions as they are now; lines that were excluded stay excluded. A report that is `PENDING_APPROVAL`, `APPROVED` or `SUBMITTED` is left as it is (`changes.outcome` `UNCHANGED`). Each build is a `BUILT` event in the history.
- **Review.** An LCTR cannot be edited (`PUT`) or deleted. A line is excluded with a reason, or included again, with `POST /v1/fia/reports/{id}?command=exclude` (`EXCLUDE_FIAREPORT`, also usable on an STR); the user then counts as a preparer and a rejected report goes back to `DRAFT`. Sending for approval needs no grounds.
- **Approval.** The goAML XML has one transaction per included line, each with its own customer (read from the customer record at approval) and branch. A line without a local amount blocks approval unless a rate has been recorded since. With every line excluded the XML has no transactions (a nil report).
- **Exports.** `format=xml`, `csv` (with customer and reason columns) and `xlsx` (Apache POI: a Report sheet and a Transactions sheet with numeric amounts).

```http
POST /v1/fia/reports/lctr/run                   { "date": "2026-12-02" }    (default: the previous business day)
POST /v1/fia/reports/7?command=exclude          { "accountType": "SAVINGS", "transactionId": 41, "excluded": true, "reason": "…" }
GET  /v1/fia/reports/7/export?format=xlsx
```

## Assumptions to confirm

> **Assumption — to be confirmed by compliance/management.** Each item below is a safe default chosen where the requirements left the choice open. All of them can be changed through settings or configuration. Confirm or replace them before go-live and record the decision here.

### Fraud engine

- **Structuring threshold.** Structuring is measured against a large-transaction reporting limit of UGX 20,000,000 (KES 1,000,000, USD 10,000). *Assumption — to be confirmed by compliance/management.*
- **Material amounts and alert bands.** The smallest amount worth an alert is UGX 1,000,000, KES 40,000 or USD 300. An alert is raised from a score of 40; it is medium from 60 and high from 80. *Assumption — to be confirmed by compliance/management.*
- **Flag after posting.** Transactions are scored after Fineract posts them, so the engine flags rather than stops them. Automatic holds are off; when switched on, they apply from a transaction score of 90 and a watchlist score of 95. *Assumption — to be confirmed by compliance/management.*
- **Anomaly model.** The model starts scoring once a tenant has 500 transactions and retrains every 6 hours. *Assumption — to be confirmed by compliance/management.*
- **Email alerts.** Email is off by default; when switched on, only high-severity alerts are sent. *Assumption — to be confirmed by compliance/management.*

### Fraud rules

- **One approver.** A rule set version needs one approval by a user other than the one who created, last changed or sent it; no second approval level. *Assumption — to be confirmed by compliance/management.*
- **Who may change and approve.** The eight `*_FRAUDRULESET` permissions are given to roles by the administrator; no role has them by default except super users. Compliance is expected to hold approve, and analysts create and submit. *Assumption — to be confirmed by compliance/management.*
- **Effective times.** An approval can take effect at once or from a chosen future time (to the minute); up to 5 minutes in the past counts as now, and a version cannot be backdated. Times are stored in UTC and shown in the user's time zone. *Assumption — to be confirmed by compliance/management.*
- **Up to a minute's delay.** The engine reads the rules every 60 seconds; a scheduled version takes over at its time from what the engine already read. Transactions scored in the minute after an approval made "now" may still use the previous version (the staff app asks the engine to read at once after an approval). *Assumption — to be confirmed by compliance/management.*
- **Fineract down.** The engine keeps scoring with the last version it read, also after a restart, and the status shows it as out of date after 5 minutes. *Assumption — to be confirmed by compliance/management.*
- **Shared reporting threshold.** The structuring rule and the large cash report use the same reporting threshold (UGX 20,000,000 for the local currency). *Assumption — to be confirmed by compliance/management.*
- **Ranges.** The editor's limits (for example alert threshold 1 to 100, watchlist match 50 to 100, dormancy 30 to 1,095 days, at least one rule or the anomaly model on) are sanity limits, not policy. *Assumption — to be confirmed by compliance/management.*
- **Version 1 has auto-hold and alert emails off,** as the engine's defaults were. Installations that switched them on by environment variable must do so again in a new version. *Assumption — to be confirmed by compliance/management.*
- **Not in the rule set.** The anomaly model's training settings (500 transactions, every 6 hours), the watchlist download schedule, the time zone for odd hours, customer risk scoring settings (already versioned separately) and FIA goAML codes stay in configuration. *Assumption — to be confirmed by compliance/management.*

### Watchlist screening

- **Match threshold.** A name is a match from a similarity score of 85. *Assumption — to be confirmed by compliance/management.*
- **New customers.** A watchlist name match only warns and must be ticked as reviewed; only a blacklisted identification number stops onboarding. *Assumption — to be confirmed by compliance/management.*

### Fraud holds and blacklist

- **Maker-checker.** Holds and blacklist changes can go through maker-checker, but it is off by default. *Assumption — to be confirmed by compliance/management.*
- **Block transfers.** "Block transfers" blocks all money going out of the customer's savings accounts, not only transfers. *Assumption — to be confirmed by compliance/management.*
- **Digital channel and card blocks.** These blocks are recorded on the entry but not enforced, because Fineract has no digital channel or card to stop. *Assumption — to be confirmed by compliance/management.*
- **Overdue reviews.** An entry whose review date has passed keeps blocking until someone reviews or removes it. *Assumption — to be confirmed by compliance/management.*
- **Beneficial owners.** An organisation without an owner at or above 25% gets a warning, and the owners' shares cannot add up to more than 100%. *Assumption — to be confirmed by compliance/management.*

### Customer risk scoring

- **Weights and tier bands.** The starting settings (version 1) give, for example: politically exposed customer 25, politically exposed owner 20, high-risk country 20, medium 10, high-risk industry 15, blacklist 30, confirmed fraud 20, open watchlist match 15, open alerts 10, new customer 5 (first 6 months), cash-heavy deposits 10 (60% cash over 90 days). Medium starts at 30 and High at 60. A blacklist entry in force or confirmed fraud gives Very high. *Assumption — to be confirmed by compliance/management.*
- **Alerts and matches count once.** Open alerts, confirmed fraud and open watchlist matches add their points once per customer, however many there are. *Assumption — to be confirmed by compliance/management.*
- **FATF country list.** The list was seeded from a secondary source dated 30 October 2026 (FATF black list as High, grey list as Medium), because the FATF site could not be read automatically. Every row is marked unconfirmed. *Assumption — to be confirmed by compliance/management.*
- **Review periods.** High and Very high customers are reviewed every 12 months, Medium every 24 and Low every 36. *Assumption — to be confirmed by compliance/management.*
- **Tighter engine rules for high-risk customers.** For High and Very high customers the engine halves the material amount, raises alerts from a score of 30 and doubles the new-client window (`fraud.risk-tiers.*`). *Assumption — to be confirmed by compliance/management.*
- **Scoring details.** Expected turnover is read as monthly and scaled to the look-back period. Only the highest-risk country among the nationality and active addresses counts, and a prohibited industry counts as high. Customers pending activation are scored; closed, rejected and withdrawn ones are not. *Assumption — to be confirmed by compliance/management.*

### FIA reports

- **goAML format, uploaded by hand.** Reports are made as goAML XML and uploaded to the FIA portal by a user; there is no direct submission. *Assumption — to be confirmed by compliance/management.*
- **goAML codes are placeholders.** The reporting entity id (`TO-BE-CONFIRMED`), submission code, report codes, funds and transaction mode codes, identifier types and indicators must be replaced with the values FIA issues, and the goAML XSD set in `xsd-path`. *Assumption — to be confirmed by compliance/management.*
- **STR due in 2 working days** from the date suspicion was formed; weekends and the office's holidays do not count. *Assumption — to be confirmed by compliance/management.*
- **Large cash threshold UGX 20,000,000** per transaction, the same value as the structuring reporting threshold (`amounts.reportingThreshold` in the fraud rules). *Assumption — to be confirmed by compliance/management.*
- **Cash is the payment type's cash flag.** A transaction is cash when its payment type is marked as cash. *Assumption — to be confirmed by compliance/management.*
- **Same-day aggregation** of a customer's cash for the large cash threshold, counting deposits and repayments apart from withdrawals and disbursements (`largeCash.aggregateDaily`). *Assumption — to be confirmed by compliance/management.*
- **Savings and loan transactions only.** Share accounts and GL journal entries are not reported. *Assumption — to be confirmed by compliance/management.*
- **LCTR prepared daily**, for the previous business day, and due 5 working days after it (head office holidays skipped). A day with nothing at the threshold needs no nil report. *Assumption — to be confirmed by compliance/management.*
- **Closing rate is the MID rate.** Treasury has no closing rate type, so the active MID rate in effect on the transaction date is used; a line with no rate is reported for review (`NO_RATE`) and blocks approval until a rate is recorded or the line is excluded. *Assumption — to be confirmed by compliance/management.*
- **Groups left out.** Savings and loan accounts of groups, which have no individual customer, are not in large cash reports. *Assumption — to be confirmed by compliance/management.*
- **No rebuild while waiting for approval.** A large cash report waiting for approval is not built again by a later run; the approver rejects it to have it rebuilt. *Assumption — to be confirmed by compliance/management.*
- **One approver who is not the preparer.** A single approval by another user is enough; the creator, last editor and sender cannot approve or reject. *Assumption — to be confirmed by compliance/management.*
- **Confidentiality.** Only users with the FIA permissions see reports; nothing about a report shows on the customer's general pages, and the customer must not be told. Users who can start reports see the **Report to FIA** button on the customer's Risk tab. *Assumption — to be confirmed by compliance/management.*
- **Kept 10 years, never changed.** Approved and submitted reports cannot be edited or deleted, the XML is kept with its SHA-256, and no purge job exists yet; records are meant to be kept for at least 10 years. *Assumption — to be confirmed by compliance/management.*
- **Other FIA reports out of scope.** Electronic funds transfer and terrorist financing reports are not built. *Assumption — to be confirmed by compliance/management.*
- **Old AML tables unused.** The `m_aml_*` tables are left in place and not used. *Assumption — to be confirmed by compliance/management.*

## Run it locally

The whole chain on one machine: Fineract publishes events to Kafka, the engine scores them and raises alerts, and the staff app (`apps/web` in mifos-web-next) shows them under **Fraud**. The commands are for PowerShell on Windows, run from the Fineract repository root; the same steps work in a POSIX shell with `export` in place of `$env:`.

| Part | Port | Started with |
| --- | --- | --- |
| Kafka (single node, KRaft) | 9092 | `local/compose.yml` |
| Engine database (`fraud_engine`) | 5433 | `local/compose.yml` |
| Fineract | 8443 | `gradlew :custom:micropay:app:boot:devRun` |
| Fraud engine | 8090 | `java -jar` on the engine's bootJar |
| Staff app | 3000 | `pnpm dev` in mifos-web-next `apps/web` |

You need JDK 25, Docker Desktop, Node with pnpm, and the PostgreSQL on `localhost:5432` that Fineract normally runs against. Fineract does not start without it ("Connection to localhost:5432 refused"); on Windows that is usually the `postgresql-x64-18` service, which only an administrator can start. With everything running the machine needs about 6 GB of free memory.

### 1. Kafka and the engine database

```powershell
docker compose -f custom/micropay/fraud/local/compose.yml up -d
```

This starts `micropay-kafka` on 9092 and `micropay-fraud-db` (PostgreSQL 18, `postgres`/`postgres`, database `fraud_engine`) on 5433. Both keep their data in Docker volumes and restart with Docker Desktop. If the first image pull fails with "no such host", Docker Desktop's network was not ready yet; run the command again.

To keep the engine's tables in the PostgreSQL you already have instead, run `CREATE DATABASE fraud_engine;` there, start only Kafka (`... up -d kafka`) and point `FRAUD_DB_URL` at port 5432 in step 3.

No topic needs to be created: Fineract creates `external-events` (10 partitions) when it starts.

### 2. Fineract with events going to Kafka

In the PowerShell window you start Fineract from (after your usual TLS keystore settings, if you use your own):

```powershell
$env:FINERACT_EXTERNAL_EVENTS_ENABLED = 'true'
$env:FINERACT_EXTERNAL_EVENTS_KAFKA_ENABLED = 'true'
$env:FINERACT_EXTERNAL_EVENTS_KAFKA_BOOTSTRAP_SERVERS = 'localhost:9092'
$env:FINERACT_EXTERNAL_EVENTS_KAFKA_TOPIC_NAME = 'external-events'
.\gradlew.bat :custom:micropay:app:boot:devRun
```

It is up when the log shows `Started ServerApplication` (about 3 minutes including the compile). On a machine short of memory, cap the Gradle daemon for this run with `"-Dorg.gradle.jvmargs=-Xmx4g <the other flags from gradle.properties>"` and `--max-workers=2`; `gradle.properties` asks for 12 GB.

The events the engine needs are switched on by the module's changelog. The "Send Asynchronous Events" job is what actually sends them; it runs every minute and is active by default. To check:

```powershell
curl.exe -s -k -u mifos:password -H "Fineract-Platform-TenantId: default" https://localhost:8443/fineract-provider/api/v1/jobs
```

### 3. The fraud engine

Build it once (and after engine changes):

```powershell
.\gradlew.bat :custom:micropay:fraud:engine:bootJar -x test
```

The engine calls Fineract over HTTPS, so its JVM has to trust Fineract's self-signed certificate. Make a truststore from the JDK's own (so the sanctions list downloads keep working) plus the certificate Fineract presents. Keep it outside the repository:

```powershell
$ts = "$env:USERPROFILE\.fineract\fraud-engine-truststore.jks"
$jdk = Split-Path -Parent (Split-Path -Parent (Get-Command java).Source)
Copy-Item "$jdk\lib\security\cacerts" $ts
keytool -printcert -sslserver localhost:8443 -rfc | Out-File -Encoding ascii "$env:TEMP\fineract.pem"
keytool -importcert -noprompt -alias fineract-localhost -file "$env:TEMP\fineract.pem" -keystore $ts -storepass changeit
```

Redo the import whenever Fineract's certificate changes. Then start the engine. `FRAUD_API_KEY` is any long random value; the staff app sends the same value (step 4).

```powershell
$env:FRAUD_API_KEY = '<a long random value>'
$env:FRAUD_DB_URL = 'jdbc:postgresql://localhost:5433/fraud_engine'
$env:FRAUD_DB_USERNAME = 'postgres'
$env:FRAUD_DB_PASSWORD = 'postgres'
$env:FRAUD_FINERACT_ENABLED = 'true'
$env:FRAUD_FINERACT_USERNAME = 'mifos'
$env:FRAUD_FINERACT_PASSWORD = 'password'
java -Xmx512m "-Djavax.net.ssl.trustStore=$ts" "-Djavax.net.ssl.trustStorePassword=changeit" -jar custom/micropay/fraud/engine/build/libs/micropay-fraud-engine-<version>.jar
```

Quote the `-D` arguments: PowerShell splits them at the dot otherwise, and Java fails with "Could not find or load main class". The engine is up after about 20 seconds (`Started FraudEngineApplication`), creates its `fe_*` tables on first start, and starts downloading the sanctions lists. Check it with:

```powershell
curl.exe -s -H "X-API-Key: <the same value>" http://localhost:8090/api/v1/alerts
curl.exe -s -H "X-API-Key: <the same value>" http://localhost:8090/api/v1/watchlist/sources
```

Without the header the API answers 401. A list whose download fails shows its error in `watchlist/sources` and on the Watchlists page; the others still load. If OFAC cannot be reached from your network, download `SDN.XML` yourself and set `FRAUD_WATCHLIST_OFAC_URL` to its path.

### 4. The staff app

The staff app reaches the engine through Fineract, so Fineract needs the engine's address and key (see [Engine connection and the API through Fineract](#engine-connection-and-the-api-through-fineract)). Either set them for the tenant once Fineract is up:

```powershell
curl.exe -k -u mifos:password -H "Fineract-Platform-TenantId: default" -H "Content-Type: application/json" -X PUT `
  https://localhost:8443/fineract-provider/api/v1/fraud/engine/connection `
  -d '{\"baseUrl\":\"http://localhost:8090\",\"apiKey\":\"<the same value as FRAUD_API_KEY>\"}'
```

or start Fineract with `FINERACT_MODULE_FRAUD_ENGINE_URL=http://localhost:8090` and `FINERACT_MODULE_FRAUD_ENGINE_API_KEY=<the same value as FRAUD_API_KEY>`. The staff app needs no engine settings of its own. Then start the app:

```powershell
cd <mifos-web-next>\apps\web
pnpm dev
```

`pnpm dev` accepts Fineract's self-signed certificate on its own (Node prints a `NODE_TLS_REJECT_UNAUTHORIZED` warning once). With `FINERACT_STRICT_TLS=true` it checks certificates; then set `$env:NODE_EXTRA_CA_CERTS = "$env:TEMP\fineract.pem"` (the PEM file from step 3) before `pnpm dev`.

On the sign-in page, add a server with URL `https://localhost:8443/fineract-provider/api/v1` and tenant `default` (the tenant box is already filled in; typing over it without clearing it gives `defaultdefault` and sign-in fails with HTTP 400). Sign in with a user that has `READ_FRAUD_HOLD` or `ALL_FUNCTIONS`, then open **Fraud**: overview, alerts, watchlists and reports.

### 5. Smoke test

Two checks that exercise the whole chain. Alerts appear within about a minute, after the next run of the "Send Asynchronous Events" job.

1. **Transaction alert.** Create a client, a savings product and a savings account, approve and activate the account, deposit an amount, then withdraw 80% or more of it within the hour. The withdrawal raises a `RAPID_IN_OUT` alert (in USD, 5,000 in and 4,500 out scores 81, high, with `FIRST_LARGE_AMOUNT` and `NEW_CLIENT_HIGH_VALUE`).
2. **Watchlist alert.** Pick a name from a list that loaded (`POST /api/v1/watchlist/check` or the Watchlists page shows whether it matches) and create a client with it. A `WATCHLIST` alert follows, with the matched entries.

Micropay's own validation applies to the test data: a person client needs at least one identifier and a `Mobile` and an `Email` contact, and savings deposits and withdrawals need a `paymentTypeId`. A minimal client:

```json
{
  "officeId": 1, "legalFormId": 1, "firstname": "Fraud", "lastname": "Test",
  "active": true, "activationDate": "02 December 2026", "submittedOnDate": "02 December 2026",
  "dateFormat": "dd MMMM yyyy", "locale": "en",
  "clientIdentifiers": [{ "documentTypeId": 4, "documentKey": "FT-0001", "status": "Active" }],
  "contacts": [
    { "contactTypeId": 1, "contactValue": "+256700000001", "primary": true },
    { "contactTypeId": 2, "contactValue": "fraud.test@example.test", "primary": false }
  ]
}
```

`documentTypeId` is a value of the `Customer Identifier` code (`GET /codes/1/codevalues`); one that is not a national ID avoids the ID number format check.
