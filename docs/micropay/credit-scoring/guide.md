# Credit scoring in MicroPay Banking: setup and user guide

This guide explains the credit scoring module in the Micropay Fineract fork. It covers what the module does, how to switch it on for a tenant, and how to try it end to end with one worked example.

It is written for:

- **Micropay staff and partner admins**, who install and configure it;
- **credit managers**, who build scorecards and set the rules;
- **loan officers and approvers**, who use the scores every day;
- **sales**, who need to explain and demo it.

If you only want to see the screens, read the screenshot walkthrough in [README.md](./README.md) in this folder. It follows the same example, with the same people and numbers. This guide adds the setup, the API calls, a demo seed script and troubleshooting.

All amounts are in UGX. The points and cut-offs in the example are placeholders. Each bank or SACCO's credit team must set its own.

---

## Contents

1. [What the module does](#1-what-the-module-does)
2. [Key ideas](#2-key-ideas)
3. [How it fits into the loan lifecycle](#3-how-it-fits-into-the-loan-lifecycle)
4. [Setting it up](#4-setting-it-up)
5. [Try it in minutes: the demo seed](#5-try-it-in-minutes-the-demo-seed)
6. [Worked example, step by step](#6-worked-example-step-by-step)
7. [Going live](#7-going-live)
8. [Reference](#8-reference)
9. [Troubleshooting and FAQ](#9-troubleshooting-and-faq)

---

## 1. What the module does

Credit scoring answers three questions for every loan:

1. **Should we lend?** Each application gets a score, a grade from A to E, an expected chance of default (PD) and an outcome: **APPROVE**, **REFER** or **DECLINE**. Reason codes explain the result in plain terms, such as `LOW_DEPOSITS` or `NOT_AN_AGENT`.
2. **Who must approve it?** Approval stages are added or skipped based on the amount, the client's total exposure, the grade, the outcome, and whether someone overrode the score. A small grade A loan needs two signatures. A large or risky one goes up to the credit committee.
3. **How much can an agent borrow without a fresh application?** A nightly job scores every agent and gives each one a **pre-approved limit** on a chosen loan product. Loans above the limit are stopped at approval and again at disbursal.

In short, for sales: *the bank's own credit policy, written once as a scorecard, applied the same way to every loan, with a full audit trail, and with approval authority that follows risk.*

What it does **not** do yet: credit bureau (CRB) checks and reporting, and statistical scorecards built from historical data. Scorecards are **expert scorecards**: the credit team decides the points. CRB reporting is waiting on UMRA's requirements.

### Where the code lives

| Part | Path |
| --- | --- |
| Scoring engine, APIs, listeners | `custom/micropay/scoring/service` (package `org.apache.fineract.scoring`) |
| Auto-configuration, Liquibase changelogs, the nightly job | `custom/micropay/scoring/starter` |
| Approval workflows (stages, routing hook) | `custom/micropay/workflow` |
| Developer notes | `custom/micropay/scoring/README.md` |

Scoring plugs into Fineract through loan business events and a workflow extension point. It does not replace any upstream loan service.

---

## 2. Key ideas

### Scorecard

A scorecard is a set of rules that turns facts about a client and a loan into a score. It has a **code** (for example `DEMO_AGENT`), a **type** and a **status**.

- **Type** `APPLICATION` scores a loan application. **Type** `BEHAVIOURAL` scores a client overnight for pre-approved limits.
- **Status** `DRAFT` → `ACTIVE` → `RETIRED`. Only a draft can be edited. Activating a draft retires the previous active version of the same code. Posting the same code again creates the next version.

A scorecard has four parts:

| Part | What it does | Example |
| --- | --- | --- |
| **Base points** | Every applicant starts with these | 300 |
| **Bins** | Give points for a characteristic's value. A bin matches a range `[lower, upper)`, an exact text value, or a missing value. A value that matches no bin scores 0 | Monthly deposits of 2,000,000 or more: +120 |
| **Grade bands** | Turn the total into a grade, a PD and an outcome. Bands must not overlap | 480 to 559 → grade B, PD 3%, APPROVE |
| **Rules** | Force an outcome no matter the points (knock-outs) | Client is not an agent → DECLINE |

The final outcome is the **worst** of the grade band's outcome and every rule that fired. DECLINE is worse than REFER, which is worse than APPROVE. A score outside every band gives REFER with reason `SCORE_OUTSIDE_BANDS`.

### Characteristics

Characteristics are the facts a scorecard can use. The built-in list is in [section 8](#characteristics). You can also use any column of a client or loan datatable, written `DT:<datatable>.<column>`, for example `DT:agent_profile.float_balance`.

### Reason codes

Each decision lists reason codes in this order:

1. the reason code of every rule that fired;
2. then up to three bins that cost the client the most points compared with the best bin for that characteristic.

A bin with no reason code never shows up as a reason. Leave the reason code empty on the best bin.

### Modes

Each loan product has a scoring mode:

| Mode | What happens |
| --- | --- |
| `OFF` | The product is not scored. |
| `ADVISORY` | Loans are scored and the result is shown and stored. Nothing is blocked. |
| `ENFORCED` | A DECLINE stops approval and disbursal, unless someone overrides it. If scoring itself fails (for example no active scorecard), approval fails too. This is on purpose: an enforced product is never approved without a decision. |

Limit policies have the same three modes. Start every product and policy in `ADVISORY`.

### Decision

Every scoring run saves a **decision**: trigger, mode, scorecard version, score, grade, PD, outcome, reason codes, every rule result, the points breakdown, and a snapshot of the inputs. Decisions are never changed afterwards. This is the audit trail.

### Override

While a loan waits for approval, an authorised user can change the outcome of its latest decision, with a reason from a code list and a comment. An overridden DECLINE lets an enforced loan go on to the approvers. The override lapses when the loan is re-scored on request, because a re-score means new information. It also lapses when the scoring at approval or disbursal finds something new: a worse outcome than the one that was overridden, or a decline rule that had not fired before, such as a blacklisting.

Users can score and override loans of their own branch and the branches below it only.

### Authority rules

One `APPROVE_LOAN` workflow holds every approval stage, in rising authority. Authority rules say when a stage is needed. A stage a loan does not need is skipped. See [section 4.5](#45-approval-authority-rules).

### Limit policy

A limit policy links a behavioural scorecard to one loan product. Each grade gets a band: a multiplier of a base characteristic (for example average monthly deposits), capped at a maximum. The nightly job writes each client's limit. See [section 4.6](#46-pre-approved-limits).

### Agents

Micropay agents are ordinary clients with the **staff** flag (`is_staff`) turned on. The characteristic `CLIENT_IS_STAFF` reads it, and limit policies can be limited to staff only.

---

## 3. How it fits into the loan lifecycle

| When | Trigger | What happens |
| --- | --- | --- |
| Loan submitted | `SUBMIT` | Scored after the submission is saved. Submission is never blocked, so a declined application stays on record. |
| Approval requested | `APPROVE` | Scored again with the approved amount. In `ENFORCED` mode a DECLINE that was not overridden stops the approval. With maker-checker on, this runs when the approval is first held, so a declined loan never reaches the checkers. It runs again when the last checker approves. |
| Approval held | — | The approval workflow starts. Authority rules decide which stages apply. They are checked again at each stage, so an override made in between changes the route. |
| Disbursal | `DISBURSE` | Scored again just before the money goes out. A client blacklisted or in arrears since approval is caught. An enforced DECLINE stops the disbursal. |
| Approval and disbursal | — | The loan is checked against the client's pre-approved limit on its product, if the product has a limit policy. |
| On request | `MANUAL` | A user re-scores a loan. Any earlier override lapses. |
| Nightly | `NIGHTLY` | The job "Credit Scoring Behavioural Run" scores the clients of every limit policy and writes their limits. |

Only loans with a client are scored. Group loans are skipped.

Each scoring run saves its decision in its own transaction. So a decline that blocks an approval is still on record, and a blocked approval shows up as an `APPROVE` decision in the history.

---

## 4. Setting it up

Do sections 4.1 to 4.3 once per installation. Do 4.4 to 4.6 once per tenant (bank or SACCO).

### 4.1 Build and run

The scoring and workflow modules are part of the Micropay distribution in `custom/micropay/app/boot`. Run the Micropay app, not the plain upstream provider (which starts without any Micropay module):

```bash
./gradlew :custom:micropay:app:boot:devRun     # local run, skips tests and quality checks
./gradlew :custom:micropay:app:boot:bootRun    # local run with checks
./gradlew :custom:micropay:app:boot:bootJar    # build/libs/micropay-fineract-boot-<version>.jar
```

Wait for `APACHE FINERACT IS READY`. The API is then on `https://localhost:8443/fineract-provider/api/v1`.

For a fresh demo tenant:

```bash
./gradlew :custom:micropay:app:boot:createNewTenant -PtenantIdentifier=demo
```

### 4.2 Module switches

Both modules are on by default. They can be turned off for a whole deployment with an environment variable:

| Property | Environment variable | Default |
| --- | --- | --- |
| `fineract.module.scoring.enabled` | `FINERACT_MODULE_SCORING_ENABLED` | `true` |
| `fineract.module.workflow.enabled` | `FINERACT_MODULE_WORKFLOW_ENABLED` | `true` |

There is no separate on/off switch for scoring per tenant. A tenant is "on" when at least one loan product has a scoring mode other than `OFF`, or a limit policy exists.

### 4.3 Database

Liquibase creates everything at startup, for every tenant. The changelogs are in `custom/micropay/scoring/starter/src/main/resources/db/custom-changelog/` (`micropay_scoring_0001` to `0006`).

| Table | Holds |
| --- | --- |
| `m_scoring_scorecard` | Scorecard header: code, version, type, status, base points |
| `m_scoring_scorecard_bin` | Bins |
| `m_scoring_grade_band` | Grade bands |
| `m_scoring_rule` | Rules |
| `m_scoring_product_config` | Scorecard code and mode per loan product |
| `m_scoring_decision` | Every decision, with inputs and breakdown |
| `m_scoring_override` | Overrides, with reason and comment |
| `m_scoring_authority_rule` | Approval authority rules |
| `m_scoring_limit_policy`, `m_scoring_limit_band` | Limit policies and their grade bands |
| `m_scoring_client_limit` | Each client's limit per policy and run |

The changelogs also add:

- the permissions listed in [section 8](#permissions);
- the empty code **`ScoringOverrideReason`**;
- the scheduler job **"Credit Scoring Behavioural Run"** (short name `SCR_BHVR`), **inactive**, scheduled for 03:00.

### 4.4 Tenant checklist

| # | Step | Required for |
| --- | --- | --- |
| 1 | Turn on maker-checker and make `APPROVE_LOAN` a maker-checker task | Approval routing. Micropay policy: on in every tenant. |
| 2 | Turn on approval workflows and create the `APPROVE_LOAN` workflow | Approval routing |
| 3 | Mark agents as staff | Agent scorecards and staff-only limit policies |
| 4 | Add override reasons to `ScoringOverrideReason` | Overrides |
| 5 | Give users the scoring permissions | Everyone |
| 6 | Build, test and activate a scorecard | Scoring |
| 7 | Attach it to a loan product, in `ADVISORY` | Scoring |
| 8 | Add authority rules | Approval routing |
| 9 | Create a behavioural scorecard and a limit policy, then turn on the job | Pre-approved limits |

Each step is described below. In the app, steps 6 to 9 are under **System → Credit scoring**, which has the tabs **Scorecards**, **Products**, **Authority rules** and **Limit policies**.

The API examples use this helper. Set your own URL, tenant and user:

```bash
export FINERACT=https://localhost:8443/fineract-provider/api/v1
export TENANT=default
f() { curl -sk -u "${FUSER:-mifos}:${FPASS:-password}" \
        -H "Fineract-Platform-TenantId: $TENANT" -H "Content-Type: application/json" "$@"; }
```

`-k` accepts the self-signed certificate of a local run. Do not use it against a real server.

#### Step 1: maker-checker on `APPROVE_LOAN`

Approval routing only works on approvals that maker-checker holds. Two settings are needed: the tenant-wide switch and the task.

```bash
# tenant-wide switch
ID=$(f "$FINERACT/configurations/name/maker-checker" | python -c 'import json,sys;print(json.load(sys.stdin)["id"])')
f -X PUT "$FINERACT/configurations/$ID" -d '{"enabled": true}'

# make loan approval a maker-checker task
f -X PUT "$FINERACT/permissions" -d '{"permissions": {"APPROVE_LOAN": true}}'
```

In the app: **System → Configurations** (maker-checker) and **System → Maker checker tasks**.

These scoring tasks are maker-checker tasks by default, so they too wait for a checker once the switch is on: activating and retiring a scorecard, changing a product's scoring, overriding a decision, and creating, changing or deleting authority rules and limit policies.

> **Important:** A user with `ALL_FUNCTIONS` or `CHECKER_SUPER_USER` is never held by maker-checker, and skips workflow stages. Do not test routing with the `mifos` admin user. Use a normal loan officer and a checker.

#### Step 2: the `APPROVE_LOAN` workflow

Turn on approval workflows for the tenant (the global configuration `enable-approval-workflows`, off by default):

```bash
ID=$(f "$FINERACT/configurations/name/enable-approval-workflows" | python -c 'import json,sys;print(json.load(sys.stdin)["id"])')
f -X PUT "$FINERACT/configurations/$ID" -d '{"enabled": true}'
```

One person can approve several stages if their roles allow it. To require a different person at each stage, also turn on `require-different-approver-per-workflow-stage` (off by default). It applies to every workflow and needs at least as many approvers as stages, not counting the maker.

Then create one workflow for `APPROVE_LOAN` with every stage, in rising authority. Put all the stages in one chain. Authority rules will skip the ones a loan does not need.

```bash
f -X POST "$FINERACT/workflow-definitions" -d '{
  "taskPermissionCode": "APPROVE_LOAN",
  "name": "Loan approval",
  "priority": 1,
  "stages": [
    {"stageCode": "CREDIT_OFFICER",   "name": "Credit officer",   "stageType": "REVIEW",   "requiredApprovals": 1, "rejectionPolicy": "ANY", "requireDistinctApprover": true, "actions": ["APPROVE", "REJECT"]},
    {"stageCode": "BRANCH_MANAGER",   "name": "Branch manager",   "stageType": "APPROVAL", "requiredApprovals": 1, "rejectionPolicy": "ANY", "requireDistinctApprover": true, "actions": ["APPROVE", "REJECT"]},
    {"stageCode": "HEAD_OF_CREDIT",   "name": "Head of credit",   "stageType": "APPROVAL", "requiredApprovals": 1, "rejectionPolicy": "ANY", "requireDistinctApprover": true, "allowCrossBranchAccess": true, "actions": ["APPROVE", "REJECT"]},
    {"stageCode": "CREDIT_COMMITTEE", "name": "Credit committee", "stageType": "APPROVAL", "requiredApprovals": 2, "rejectionPolicy": "ANY", "requireDistinctApprover": true, "allowCrossBranchAccess": true, "actions": ["APPROVE", "REJECT"]}
  ],
  "transitions": [
    {"fromStageCode": "CREDIT_OFFICER", "toStageCode": "BRANCH_MANAGER",   "sequenceNo": 1},
    {"fromStageCode": "BRANCH_MANAGER", "toStageCode": "HEAD_OF_CREDIT",   "sequenceNo": 1},
    {"fromStageCode": "HEAD_OF_CREDIT", "toStageCode": "CREDIT_COMMITTEE", "sequenceNo": 1}
  ]
}'
# then activate it (use the resourceId returned above)
f -X POST "$FINERACT/workflow-definitions/<id>?command=activate"
```

Notes:

- In production, set `roleId` on each stage so only that role can act there. Without a role, any user with `APPROVE_LOAN_CHECKER` can act at the stage.
- Activation fails if `APPROVE_LOAN` is not a maker-checker task, or if another workflow for `APPROVE_LOAN` is already active.
- A checker approves a held loan with `POST /makercheckers/{commandId}?command=approve`, once per required stage. `GET /workflow-instances/by-command/{commandId}` shows the current stage.

#### Step 3: agents are staff

Set **Is staff** on each agent's client record (`isStaff: true` on `POST /clients` or `PUT /clients/{id}`). Agent scorecards use `CLIENT_IS_STAFF`, and limit policies default to staff only.

#### Step 4: override reasons

The code `ScoringOverrideReason` starts empty. Add the reasons your credit policy allows. In the app: **System → Manage codes → ScoringOverrideReason**. Or:

```bash
CODE_ID=$(f "$FINERACT/codes" | python -c 'import json,sys;print([c["id"] for c in json.load(sys.stdin) if c["name"]=="ScoringOverrideReason"][0])')
f -X POST "$FINERACT/codes/$CODE_ID/codevalues" -d '{"name": "Float verified at branch", "isActive": true, "position": 1}'
```

#### Step 5: permissions

The scoring permissions are in the `scoring` group, plus `SCORE_LOAN` in `portfolio`. A typical split:

| Role | Permissions |
| --- | --- |
| Credit manager | `CREATE_SCORECARD`, `UPDATE_SCORECARD`, `ACTIVATE_SCORECARD`, `RETIRE_SCORECARD`, `UPDATE_SCORING_PRODUCT_CONFIG`, `CREATE/UPDATE/DELETE_SCORING_AUTHORITY_RULE`, `CREATE/UPDATE_SCORING_LIMIT_POLICY`, all `READ_SCORING_*` and `READ_SCORECARD` |
| Loan officer | `READ_SCORING_DECISION`, `READ_SCORING_LIMIT`, `READ_SCORING_AUTHORITY_RULE` (for the route preview), `SCORE_LOAN`, and `OVERRIDE_SCORING_DECISION` if your policy lets officers request overrides |
| Approver (checker) | `APPROVE_LOAN_CHECKER`, `OVERRIDE_SCORING_DECISION_CHECKER`, `READ_SCORING_DECISION` |
| Second checker for setup changes | the `_CHECKER` variants: `ACTIVATE_SCORECARD_CHECKER`, `UPDATE_SCORING_PRODUCT_CONFIG_CHECKER`, `CREATE_SCORING_AUTHORITY_RULE_CHECKER`, and so on |

#### Step 6: build, test and activate a scorecard

1. List the characteristics: `f "$FINERACT/scoring/characteristics"`.
2. Create a draft: `f -X POST "$FINERACT/scoring/scorecards" -d @scorecard.json`. The full `DEMO_AGENT` example is in [section 6.2](#62-build-and-activate-the-application-scorecard).
3. Test it on a real loan. Nothing is saved: `f -X POST "$FINERACT/scoring/scorecards/<id>?command=test" -d '{"loanId": 123}'`.
4. Activate it: `f -X POST "$FINERACT/scoring/scorecards/<id>?command=activate"`. Activation needs at least one grade band, and bands must not overlap.

To change a live scorecard, post the same code again. That creates a new draft version. Test it, then activate it. The old version is retired, and old decisions keep pointing at the version that made them.

#### Step 7: attach the scorecard to a product

```bash
f -X PUT "$FINERACT/scoring/products/<loanProductId>" -d '{"scorecardCode": "DEMO_AGENT", "mode": "ADVISORY"}'
```

Both fields are required, also when switching to `OFF`. The product always uses the **active** version of the code.

#### Step 8: approval authority rules

See [section 4.5](#45-approval-authority-rules).

#### Step 9: limits and the job

See [section 4.6](#46-pre-approved-limits).

### 4.5 Approval authority rules

The rules follow four principles:

- A stage with **no rules** always applies.
- A stage with rules applies when **at least one** of its rules matches.
- Every condition set on a rule must hold. A condition you leave out matches any loan. Bounds are inclusive.
- When every stage would be skipped, the first stage is kept, so a held approval always needs a checker.

| Condition | Matches on |
| --- | --- |
| `loanProductId` | the loan's product |
| `currencyCode` | the loan's currency |
| `minAmount`, `maxAmount` | the larger of the requested and approved amount |
| `minExposure`, `maxExposure` | that amount plus the client's other active and approved loans |
| `grades` | the decision's grade, for example `["D", "E"]` |
| `outcomes` | the decision's outcome **after** any override, for example `["REFER"]` |
| `overridden` | `true` when the latest decision was overridden |

Each rule names a `stageCode` and optionally a `taskPermissionCode` (default `APPROVE_LOAN`). Rules are keyed by stage code, not by workflow version, so they survive a new version of the workflow.

Safety defaults: if the product is scored but the loan has no decision yet, or the rules cannot be read, every stage applies.

```bash
f -X POST "$FINERACT/scoring/authority-rules" -d '{"stageCode": "HEAD_OF_CREDIT", "minAmount": 5000000.01, "description": "Above 5m"}'
f "$FINERACT/scoring/loans/<loanId>/approval-route"       # which stages this loan needs now, and why
```

### 4.6 Pre-approved limits

1. Build a scorecard of type `BEHAVIOURAL` and activate it. Loan characteristics are empty in a nightly run, because no loan is being scored, so use client and savings characteristics.
2. Create a limit policy:

| Field | Meaning | Default |
| --- | --- | --- |
| `code`, `name` | Capital letters, digits and underscores for the code. The code cannot change | — |
| `scorecardCode` | The behavioural scorecard | — |
| `loanProductId` | The one product the limit applies to | — |
| `mode` | `OFF`, `ADVISORY` or `ENFORCED` | — |
| `staffOnly` | Only clients with the staff flag | `true` |
| `officeId`, `customerClassId` | Narrow the clients scored | all |
| `validDays` | How long a limit lasts, counting the business date (1 to 366) | 30 |
| `baseCharacteristic` | What the multiplier multiplies, for example `SAVINGS_MONTHLY_DEPOSITS_6M` | — |
| `roundingUnit` | Round the limit down to this unit | none |
| `bands` | Per grade: `multiplier` (optional) and `maxAmount` | — |

The limit is `multiplier × base characteristic`, capped at `maxAmount`, rounded down to `roundingUnit`. A band with no multiplier gives `maxAmount`. A DECLINE, a grade with no band, or a missing base gives a limit of zero.

3. Turn on the job and run it once by hand:

```bash
f -X PUT  "$FINERACT/jobs/short-name/SCR_BHVR" -d '{"active": true}'
f -X POST "$FINERACT/jobs/short-name/SCR_BHVR?command=executeJob"
f "$FINERACT/jobs/short-name/SCR_BHVR/runhistory"
```

In the app: **System → Manage jobs**, filter for "Credit Scoring Behavioural Run".

How the limit is enforced:

- Under `ENFORCED`, every loan on the product, whoever the client, must fit inside the client's current limit at approval and again at disbursal.
- Used = outstanding principal of the client's active loans on the product + approved loans on the product not yet disbursed.
- A client with no current limit cannot borrow on the product.
- `ADVISORY` only writes a warning to the server log.
- Each run replaces the client's limit. If a run fails for one client, their old limit stays until it expires.

`GET /scoring/clients/{clientId}/limits` shows the client's latest limit under each policy, with what is used and available today. In the app it is the **Pre-approved limits** card on the client page.

---

## 5. Try it in minutes: the demo seed

The script [`demo_seed.py`](./demo_seed.py) in this folder builds the whole example through the API. It needs Python 3.9 or later and nothing else.

```bash
python docs/micropay/credit-scoring/demo_seed.py \
    --url https://localhost:8443/fineract-provider/api/v1 --tenant default \
    --user mifos --password password
```

By default it does everything in [section 4.4](#44-tenant-checklist) for the example:

| Area | What it creates |
| --- | --- |
| Settings | Turns on maker-checker, `APPROVE_LOAN` as a maker-checker task, and approval workflows. Adds UGX to the tenant's currencies if missing |
| Workflow | "Demo loan approval": `CREDIT_OFFICER → BRANCH_MANAGER → HEAD_OF_CREDIT → CREDIT_COMMITTEE`, activated. Skipped if another `APPROVE_LOAN` workflow is already active |
| Users | `demo.officer` (maker) and `demo.checker` (checker, not a super user), with roles "Demo loan officer" and "Demo approver" |
| Clients | **Amina Nakato**, agent (staff), active for 30 months, with a savings account and 13,000,000 of deposits in the last 180 days. **Brian Okello**, not staff, active for 2 months, no savings |
| Products | **P1 "Agent instant loan"** and **P2 "Agent float loan"**, UGX, 500,000 to 20,000,000, 3 monthly repayments |
| Code | "Float verified at branch" in `ScoringOverrideReason` |
| Scoring | `DEMO_AGENT` (active, on P1 in `ADVISORY`), the five `Demo:` authority rules, `DEMO_AGENT_BEHAVIOUR` (active), policy `DEMO_AGENT_FLOAT` on P2 in `ENFORCED`. Turns on and runs the behavioural job |

Options:

- `--data-only` stops after the clients, products, users and workflow. Use it when you want to build the scorecards yourself in the app, following the screenshot walkthrough from Part 1.
- `--check` also submits Amina's 3,000,000 loan as `demo.officer` and prints its score. You should see 530, grade B, APPROVE.
- `--officer-password` and `--checker-password` set the demo users' passwords. The defaults are printed at the end.

The script can be run again. It finds what already exists by name or code and only adds what is missing. At the end it prints `export` lines (`P1`, `P2`, `AMINA`, `BRIAN`, `T`) to paste into your shell for section 6.

Use a dedicated demo tenant. The script changes tenant settings (maker-checker and workflows) and adds clients and products.

> **Note:** The script was written against the code but not yet run against a live server. If a step fails it stops and prints Fineract's error. The most likely cause is a field the fork's client or loan product validation requires. Add it in the script and run it again.

---

## 6. Worked example, step by step

This is the same story as the screenshot walkthrough. Each step says what to do in the app and the matching API call.

Run the seed first with `--data-only` if you want to build the scorecards yourself, or without it to skip to 6.4. Then paste its `export` lines. The calls below also use:

```bash
OFFICER() { FUSER=demo.officer FPASS="$OFFICER_PASSWORD" f "$@"; }
CHECKER() { FUSER=demo.checker FPASS="$CHECKER_PASSWORD" f "$@"; }
DATES='"locale": "en", "dateFormat": "dd MMMM yyyy"'
```

### 6.1 The example

| | Amina Nakato | Brian Okello |
| --- | --- | --- |
| Agent (staff) | Yes | No |
| Active for | 30 months | 2 months |
| Deposits in the last 180 days | 13,000,000, so about 2,166,667 a month | none |
| Late payment history | none | none |

### 6.2 Build and activate the application scorecard

**In the app:** System → Credit scoring → Scorecards → **New scorecard** (walkthrough Part 1).

Save this as `demo-agent.json`:

```json
{
  "code": "DEMO_AGENT",
  "name": "Agent instant loan",
  "type": "APPLICATION",
  "basePoints": 300,
  "bins": [
    { "characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "upper": 500000, "points": 0, "reasonCode": "LOW_DEPOSITS" },
    { "characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 500000, "upper": 2000000, "points": 60, "reasonCode": "MODERATE_DEPOSITS" },
    { "characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 2000000, "points": 120 },
    { "characteristic": "CLIENT_MONTHS_ACTIVE", "upper": 6, "points": 0, "reasonCode": "SHORT_TENURE" },
    { "characteristic": "CLIENT_MONTHS_ACTIVE", "lower": 6, "upper": 24, "points": 40, "reasonCode": "MEDIUM_TENURE" },
    { "characteristic": "CLIENT_MONTHS_ACTIVE", "lower": 24, "points": 80 },
    { "characteristic": "CLIENT_MAX_DAYS_LATE_HISTORY", "missing": true, "points": 30, "reasonCode": "NO_HISTORY" },
    { "characteristic": "CLIENT_MAX_DAYS_LATE_HISTORY", "upper": 1, "points": 100 },
    { "characteristic": "CLIENT_MAX_DAYS_LATE_HISTORY", "lower": 1, "upper": 30, "points": 50, "reasonCode": "PAST_LATE_PAYMENT" },
    { "characteristic": "CLIENT_MAX_DAYS_LATE_HISTORY", "lower": 30, "points": 0, "reasonCode": "SERIOUS_PAST_ARREARS" }
  ],
  "gradeBands": [
    { "grade": "A", "minScore": 560, "maxScore": 1000, "expectedPd": 0.01, "outcome": "APPROVE" },
    { "grade": "B", "minScore": 480, "maxScore": 559,  "expectedPd": 0.03, "outcome": "APPROVE" },
    { "grade": "C", "minScore": 420, "maxScore": 479,  "expectedPd": 0.07, "outcome": "REFER" },
    { "grade": "D", "minScore": 360, "maxScore": 419,  "expectedPd": 0.15, "outcome": "REFER" },
    { "grade": "E", "minScore": 0,   "maxScore": 359,  "expectedPd": 0.30, "outcome": "DECLINE" }
  ],
  "rules": [
    { "ruleType": "EXPIRED_ID", "outcome": "DECLINE", "reasonCode": "ID_EXPIRED" },
    { "ruleType": "BLACKLISTED", "outcome": "DECLINE", "reasonCode": "BLACKLISTED" },
    { "ruleType": "CUSTOMER_CLASS_NOT_ELIGIBLE", "outcome": "DECLINE", "reasonCode": "CLASS_NOT_ELIGIBLE" },
    { "ruleType": "CHARACTERISTIC", "characteristic": "CLIENT_IS_STAFF", "operator": "NEQ", "value": "true", "outcome": "DECLINE", "reasonCode": "NOT_AN_AGENT" },
    { "ruleType": "CHARACTERISTIC", "characteristic": "CLIENT_CURRENT_DAYS_IN_ARREARS", "operator": "GT", "value": "30", "outcome": "DECLINE", "reasonCode": "IN_ARREARS" }
  ]
}
```

```bash
f -X POST "$FINERACT/scoring/scorecards" -d @demo-agent.json         # returns resourceId, the draft's id
f -X POST "$FINERACT/scoring/scorecards/<id>?command=activate"
```

The highest possible score is 600: 300 + 120 + 80 + 100.

### 6.3 Turn it on for P1, in advisory mode

**In the app:** Credit scoring → **Products** → Agent instant loan → **Edit** (walkthrough Part 3).

```bash
f -X PUT "$FINERACT/scoring/products/$P1" -d '{"scorecardCode": "DEMO_AGENT", "mode": "ADVISORY"}'
```

### 6.4 Score Amina's application

**In the app:** Customers → Amina Nakato → **New loan account** → Agent instant loan, 3,000,000 → **Submit application**. Then the loan's **Credit score** tab (walkthrough Part 4).

```bash
OFFICER -X POST "$FINERACT/loans" -d "{
  \"clientId\": $AMINA, \"productId\": $P1, \"loanType\": \"individual\",
  \"principal\": 3000000, \"loanTermFrequency\": 3, \"loanTermFrequencyType\": 2,
  \"numberOfRepayments\": 3, \"repaymentEvery\": 1, \"repaymentFrequencyType\": 2,
  \"interestRatePerPeriod\": 3, \"amortizationType\": 1, \"interestType\": 1, \"interestCalculationPeriodType\": 1,
  \"transactionProcessingStrategyCode\": \"mifos-standard-strategy\",
  \"submittedOnDate\": \"$T\", \"expectedDisbursementDate\": \"$T\", $DATES }"
# note the loanId, then:
f "$FINERACT/scoring/decisions?loanId=<loanId>"
```

You should see a `SUBMIT` decision in `ADVISORY` mode:

| Piece | Points | Why |
| --- | --- | --- |
| Base | 300 | |
| Deposits, about 2,166,667 a month | 120 | top bin |
| Months active, 30 | 80 | top bin |
| Late history, missing | 30 | `NO_HISTORY` bin |
| **Total** | **530** | grade **B**, PD 3%, **APPROVE** |

The only reason code is `NO_HISTORY`: history scored 30 against a best of 100. No rule fired. The `inputs` field holds the three values above.

### 6.5 Route approvals by risk

**In the app:** Credit scoring → **Authority rules** (walkthrough Part 5).

Create the five rules:

```bash
for r in \
 '{"stageCode":"HEAD_OF_CREDIT","minAmount":5000000.01,"description":"Demo: above 5m"}' \
 '{"stageCode":"HEAD_OF_CREDIT","outcomes":["REFER"],"description":"Demo: any referral"}' \
 '{"stageCode":"CREDIT_COMMITTEE","minAmount":50000000.01,"description":"Demo: above 50m"}' \
 '{"stageCode":"CREDIT_COMMITTEE","grades":["D","E"],"description":"Demo: poor grades"}' \
 '{"stageCode":"CREDIT_COMMITTEE","overridden":true,"description":"Demo: overridden"}'
do f -X POST "$FINERACT/scoring/authority-rules" -d "$r"; done
```

Preview the route of Amina's 3,000,000 loan:

```bash
f "$FINERACT/scoring/loans/<loanId>/approval-route"
```

`CREDIT_OFFICER` and `BRANCH_MANAGER` are required (no rules, so always). `HEAD_OF_CREDIT` and `CREDIT_COMMITTEE` are skipped (no rule matched). Submit a second loan for 7,000,000 and preview it: `HEAD_OF_CREDIT` is now required because "Demo: above 5m" matched.

Approve the 3,000,000 loan as the officer. It is held, not approved:

```bash
OFFICER -X POST "$FINERACT/loans/<loanId>?command=approve" -d "{
  \"approvedOnDate\": \"$T\", \"approvedLoanAmount\": 3000000, \"expectedDisbursementDate\": \"$T\", $DATES }"
# the response has a commandId
```

The checker approves once per required stage (**Checker inbox** in the app):

```bash
CHECKER -X POST "$FINERACT/makercheckers/<commandId>?command=approve"   # CREDIT_OFFICER
CHECKER -X POST "$FINERACT/makercheckers/<commandId>?command=approve"   # BRANCH_MANAGER, then the loan is approved
```

The loan's decisions now show `SUBMIT`, then `APPROVE` (when the approval was held) and `APPROVE` (when the last checker approved).

> In production, give each stage a role (`roleId`) so one person cannot approve at every stage.

### 6.6 An enforced decline, an override and a re-score

**In the app:** walkthrough Part 6.

Switch P1 to enforced:

```bash
f -X PUT "$FINERACT/scoring/products/$P1" -d '{"scorecardCode": "DEMO_AGENT", "mode": "ENFORCED"}'
```

Submit a 1,000,000 P1 loan for Brian (same body as 6.4, with `"clientId": $BRIAN` and `"principal": 1000000`). His decision:

| Piece | Points |
| --- | --- |
| Base | 300 |
| Deposits, none | 0 (`LOW_DEPOSITS`) |
| Months active, 2 | 0 (`SHORT_TENURE`) |
| Late history, missing | 30 (`NO_HISTORY`) |
| **Total** | **330**, grade **E**, **DECLINE** |

The rule `CLIENT_IS_STAFF NEQ true` also fires. Reason codes: `NOT_AN_AGENT`, `LOW_DEPOSITS`, `SHORT_TENURE`, `NO_HISTORY`, in that order.

Try to approve as the officer. It fails with `error.msg.scoring.loan.declined`, and the loan stays submitted.

Override the latest decision to REFER (as the officer; a checker then approves the held override):

```bash
REASON=$(f "$FINERACT/codes/<ScoringOverrideReason id>/codevalues" | python -c 'import json,sys;print(json.load(sys.stdin)[0]["id"])')
OFFICER -X POST "$FINERACT/scoring/decisions/<decisionId>?command=override" \
  -d "{\"toOutcome\": \"REFER\", \"reasonId\": $REASON, \"comment\": \"Agent recruited via branch, float verified\"}"
CHECKER -X POST "$FINERACT/makercheckers/<commandId>?command=approve"
```

The score stays 330 and the grade stays E. The effective outcome is now REFER. The route now needs `HEAD_OF_CREDIT` (outcome REFER) and `CREDIT_COMMITTEE` (grade E, and overridden). The approval can go through those four stages.

Re-score on request and the override lapses:

```bash
OFFICER -X POST "$FINERACT/scoring/loans/<loanId>?command=score"
```

A new `MANUAL` decision says DECLINE, and the earlier override is no longer effective. On an approved, enforced loan this blocks the disbursal. So do not re-score a loan whose override you still need.

### 6.7 Pre-approved limits

**In the app:** walkthrough Part 7.

Create and activate the behavioural scorecard:

```bash
f -X POST "$FINERACT/scoring/scorecards" -d '{
  "code": "DEMO_AGENT_BEHAVIOUR", "name": "Agent behaviour", "type": "BEHAVIOURAL", "basePoints": 300,
  "bins": [
    {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 0, "upper": 500000, "points": 0},
    {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 500000, "upper": 2000000, "points": 100},
    {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 2000000, "points": 200},
    {"characteristic": "CLIENT_MONTHS_ACTIVE", "lower": 0, "upper": 24, "points": 0},
    {"characteristic": "CLIENT_MONTHS_ACTIVE", "lower": 24, "points": 100}
  ],
  "gradeBands": [
    {"grade": "A", "minScore": 560, "maxScore": 1000, "expectedPd": 0.01, "outcome": "APPROVE"},
    {"grade": "B", "minScore": 480, "maxScore": 559, "expectedPd": 0.03, "outcome": "APPROVE"},
    {"grade": "C", "minScore": 0, "maxScore": 479, "expectedPd": 0.10, "outcome": "REFER"}
  ],
  "rules": []
}'
f -X POST "$FINERACT/scoring/scorecards/<id>?command=activate"
```

Create the limit policy on P2:

```bash
f -X POST "$FINERACT/scoring/limit-policies" -d "{
  \"code\": \"DEMO_AGENT_FLOAT\", \"name\": \"Agent float limit\", \"scorecardCode\": \"DEMO_AGENT_BEHAVIOUR\",
  \"loanProductId\": $P2, \"mode\": \"ENFORCED\", \"staffOnly\": true, \"validDays\": 35,
  \"baseCharacteristic\": \"SAVINGS_MONTHLY_DEPOSITS_6M\", \"roundingUnit\": 10000,
  \"bands\": [ {\"grade\": \"A\", \"multiplier\": 2, \"maxAmount\": 5000000},
               {\"grade\": \"B\", \"multiplier\": 1, \"maxAmount\": 2000000} ] }"
```

Run the job (section 4.6), then read Amina's limit:

```bash
f "$FINERACT/scoring/clients/$AMINA/limits"
```

Amina scores 300 + 200 + 100 = 600, grade A. Her limit is 2 × 2,166,666.67 = 4,333,333.34, rounded down to 10,000: **4,330,000**. It is valid for 35 days counting the business date. Brian gets no limit, because he is not staff.

Then, as the officer:

- a P2 loan of **5,000,000** fails at approval with `error.msg.scoring.limit.exceeded` (available 4,330,000);
- a P2 loan of **4,000,000** is approved (with the checkers) and disbursed;
- Amina's limit then shows used **4,000,000** and available **330,000**.

---

## 7. Going live

1. **Agree the scorecard with the credit team.** The points, cut-offs and knock-outs are a credit policy decision. Record who signed it off.
2. **Test it on real loans** with `command=test` before activating. Look at the inputs: most surprises come from data, not from the scorecard.
3. **Run in `ADVISORY` for a few weeks.** Compare the outcomes with what the credit officers decided. Look at the spread of grades.
4. **Switch to `ENFORCED`** when the team trusts the results. Make sure the override reasons and the people allowed to override are in place first.
5. **Start limit policies in `ADVISORY`** too. Breaches are logged as warnings. Turn the job on before switching to `ENFORCED`, or no client will have a limit.
6. **Review regularly.** Pull decisions per product with `GET /scoring/decisions?clientId=` or `?loanId=`, or query `m_scoring_decision` directly for reports (grade mix, decline rate, overrides by user).

To change a scorecard, create a new version, test it, activate it. Never edit the numbers in the database.

---

## 8. Reference

### API

All paths are under `/fineract-provider/api/v1`. "MC" marks a maker-checker task.

| Method and path | Permission | What it does |
| --- | --- | --- |
| `GET /scoring/characteristics` | `READ_SCORECARD` | Built-in characteristics |
| `GET /scoring/scorecards?code=&status=` | `READ_SCORECARD` | All versions |
| `GET /scoring/scorecards/{id}` | `READ_SCORECARD` | One version |
| `POST /scoring/scorecards` | `CREATE_SCORECARD` | New draft, or next version of an existing code |
| `PUT /scoring/scorecards/{id}` | `UPDATE_SCORECARD` | Replace a draft. The code cannot change |
| `POST /scoring/scorecards/{id}?command=test` | `READ_SCORECARD` | Score `{"loanId": n}` with this version; nothing saved |
| `POST /scoring/scorecards/{id}?command=activate` | `ACTIVATE_SCORECARD` (MC) | Activate a draft; retires the previous version |
| `POST /scoring/scorecards/{id}?command=retire` | `RETIRE_SCORECARD` (MC) | Retire |
| `GET /scoring/products/{productId}` | `READ_SCORING_PRODUCT_CONFIG` | Product's scorecard and mode (`OFF` if never set) |
| `PUT /scoring/products/{productId}` | `UPDATE_SCORING_PRODUCT_CONFIG` (MC) | `{"scorecardCode", "mode"}` |
| `GET /scoring/decisions?loanId=` or `?clientId=` | `READ_SCORING_DECISION` | Decisions with overrides; one filter is required |
| `POST /scoring/decisions/{id}?command=override` | `OVERRIDE_SCORING_DECISION` (MC) | `{"toOutcome", "reasonId", "comment"}` |
| `POST /scoring/loans/{loanId}?command=score` | `SCORE_LOAN` | Re-score; records `MANUAL`; lapses overrides |
| `GET /scoring/loans/{loanId}/approval-route?taskPermissionCode=` | `READ_SCORING_AUTHORITY_RULE` | Stages the loan needs now, and why |
| `GET /scoring/authority-rules?taskPermissionCode=` | `READ_SCORING_AUTHORITY_RULE` | Rules |
| `GET /scoring/authority-rules/{id}` | `READ_SCORING_AUTHORITY_RULE` | One rule |
| `POST /scoring/authority-rules` | `CREATE_SCORING_AUTHORITY_RULE` (MC) | New rule |
| `PUT /scoring/authority-rules/{id}` | `UPDATE_SCORING_AUTHORITY_RULE` (MC) | Replace a rule |
| `DELETE /scoring/authority-rules/{id}` | `DELETE_SCORING_AUTHORITY_RULE` (MC) | Delete a rule |
| `GET /scoring/limit-policies`, `GET /scoring/limit-policies/{id}` | `READ_SCORING_LIMIT_POLICY` | Policies |
| `POST /scoring/limit-policies` | `CREATE_SCORING_LIMIT_POLICY` (MC) | New policy |
| `PUT /scoring/limit-policies/{id}` | `UPDATE_SCORING_LIMIT_POLICY` (MC) | Replace a policy; the code cannot change |
| `GET /scoring/clients/{clientId}/limits` | `READ_SCORING_LIMIT` | Latest limit per policy, with used and available |
| `GET/POST/PUT /workflow-definitions[/{id}]`, `POST /workflow-definitions/{id}?command=activate\|deactivate` | workflow permissions | Approval workflows |
| `GET /workflow-instances/by-command/{commandId}` | workflow permissions | Where a held command is in its workflow |

### Characteristics

| Code | Type | Meaning |
| --- | --- | --- |
| `CLIENT_AGE_YEARS` | number | Age in whole years at the business date |
| `CLIENT_MONTHS_ACTIVE` | number | Whole months since the client was activated |
| `CLIENT_LEGAL_FORM` | text | `PERSON` or `ENTITY` |
| `CLIENT_IS_STAFF` | boolean | Staff flag; Micropay agents carry it |
| `CLIENT_MONTHLY_INCOME` | number | Sum of the client's active income sources, per month |
| `CLIENT_HAS_EXPIRED_ID` | boolean | An active identifier expired before the business date |
| `CLIENT_BLACKLISTED_FOR_LOANS` | boolean | Active blacklist entry that blocks loan applications |
| `CLIENT_CLASS_NOT_LOAN_ELIGIBLE` | boolean | The client's customer class is not loan eligible |
| `CLIENT_ACTIVE_LOANS` | number | Active loans, not counting the loan being scored |
| `CLIENT_CLOSED_LOANS` | number | Loans closed with obligations met |
| `CLIENT_OUTSTANDING_PRINCIPAL` | number | Outstanding principal on active loans |
| `CLIENT_CURRENT_DAYS_IN_ARREARS` | number | Days the oldest overdue installment on an active loan is late |
| `CLIENT_MAX_DAYS_LATE_HISTORY` | number | Most days any paid installment was paid late; missing when none was ever paid |
| `SAVINGS_BALANCE` | number | Balance of active savings accounts |
| `SAVINGS_MONTHLY_DEPOSITS_6M` | number | Deposits in the last 180 days, divided by 6 |
| `SAVINGS_TRANSACTIONS_6M` | number | Savings transactions in the last 180 days |
| `LOAN_PRINCIPAL` | number | Approved principal, or the proposed principal before approval |
| `LOAN_NUMBER_OF_REPAYMENTS` | number | Number of repayments |
| `LOAN_PRINCIPAL_TO_MONTHLY_INCOME` | number | Loan principal divided by monthly income |
| `DT:<datatable>.<column>` | any | A column of a client or loan datatable |

### Rule types and operators

| Rule type | Fires when |
| --- | --- |
| `EXPIRED_ID` | `CLIENT_HAS_EXPIRED_ID` is true |
| `BLACKLISTED` | `CLIENT_BLACKLISTED_FOR_LOANS` is true |
| `CUSTOMER_CLASS_NOT_ELIGIBLE` | `CLIENT_CLASS_NOT_LOAN_ELIGIBLE` is true |
| `CHARACTERISTIC` | `characteristic operator value` holds |

Operators: `LT`, `LTE`, `GT`, `GTE`, `EQ`, `NEQ` (numbers are compared as numbers, anything else as text, ignoring case), and `MISSING` (the value is absent). A rule on a missing value never fires, except `MISSING`.

### Enumerations

| Name | Values |
| --- | --- |
| Scorecard type | `APPLICATION`, `BEHAVIOURAL` |
| Scorecard status | `DRAFT`, `ACTIVE`, `RETIRED` |
| Mode | `OFF`, `ADVISORY`, `ENFORCED` |
| Outcome | `APPROVE`, `REFER`, `DECLINE` |
| Trigger | `SUBMIT`, `APPROVE`, `DISBURSE`, `MANUAL`, `NIGHTLY` |
| Client limit status | `ACTIVE`, `SUPERSEDED` |
| Workflow stage type | `REVIEW`, `APPROVAL`, `VERIFICATION` |
| Workflow stage action | `APPROVE`, `REJECT`, `RETURN`, `ESCALATE` |
| Rejection policy | `ANY`, `ALL`, `THRESHOLD` |

### Permissions

Group `scoring`: `CREATE_SCORECARD`, `READ_SCORECARD`, `UPDATE_SCORECARD`, `ACTIVATE_SCORECARD`, `RETIRE_SCORECARD`, `READ_SCORING_PRODUCT_CONFIG`, `UPDATE_SCORING_PRODUCT_CONFIG`, `READ_SCORING_DECISION`, `OVERRIDE_SCORING_DECISION`, `CREATE_SCORING_AUTHORITY_RULE`, `READ_SCORING_AUTHORITY_RULE`, `UPDATE_SCORING_AUTHORITY_RULE`, `DELETE_SCORING_AUTHORITY_RULE`, `CREATE_SCORING_LIMIT_POLICY`, `READ_SCORING_LIMIT_POLICY`, `UPDATE_SCORING_LIMIT_POLICY`, `READ_SCORING_LIMIT`.

Maker-checker by default, each with a `_CHECKER` permission: `ACTIVATE_SCORECARD`, `RETIRE_SCORECARD`, `UPDATE_SCORING_PRODUCT_CONFIG`, `OVERRIDE_SCORING_DECISION`, `CREATE/UPDATE/DELETE_SCORING_AUTHORITY_RULE`, `CREATE/UPDATE_SCORING_LIMIT_POLICY`.

Group `portfolio`: `SCORE_LOAN`.

### Error codes

| Code | When | What to do |
| --- | --- | --- |
| `error.msg.scoring.loan.declined` | Approving or disbursing an `ENFORCED` loan whose effective outcome is DECLINE | Read the reasons. Override if policy allows, or decline the application |
| `error.msg.scoring.limit.exceeded` | Loan plus used amount is above the client's limit | Lower the amount, or wait for the next run |
| `error.msg.scoring.limit.missing` | No current limit under an `ENFORCED` policy | Check staff flag, policy segment, and that the job ran |
| `error.msg.scoring.scorecard.active.not.found` | The product's scorecard code has no active version | Activate a version, or set the product to `OFF` |
| `error.msg.scoring.scorecard.cannot.be.updated` / `.activated` / `.retired` | Wrong status for the action | Create a new version instead of editing an active one |
| `error.msg.scoring.configuration.grade.bands.required` / `.grade.bands.overlap` | Activating a scorecard | Fix the grade bands |
| `error.msg.scoring.configuration.scorecard.code.unknown` | Product config or policy names a code that does not exist | Check the code |
| `error.msg.scoring.configuration.override.loan.not.pending.approval` | Override on a loan that is not waiting for approval | Overrides are only possible before approval |
| `error.msg.scoring.configuration.override.decision.not.latest` | Override on an older decision | Override the latest decision |
| `error.msg.scoring.configuration.override.same.outcome` | The outcome is already the one asked for | — |
| `error.msg.scoring.configuration.override.reason.unknown` | `reasonId` is not an active `ScoringOverrideReason` value | Add the reason in Manage codes |
| `error.msg.scoring.configuration.limit.policy.code.exists` | Creating a policy with a used code | Use `PUT` to change the existing one |
| `error.msg.scoring.configuration.loan.not.scorable` | Re-scoring a loan with no client | Group loans are not scored |
| `error.msg.workflow.configuration.task.not.maker.checker.enabled` | Activating a workflow | Make `APPROVE_LOAN` a maker-checker task first |
| `error.msg.workflow.instance.approver.not.authorized` | A checker acts at a stage | The checker needs `APPROVE_LOAN_CHECKER`, the stage's role, and access to the loan's office |
| `error.msg.workflow.instance.duplicate.approval` | The same checker approves the same stage twice | Another approver must act |

---

## 9. Troubleshooting and FAQ

**No decision appears after I submit a loan.**
Check that the product's mode is not `OFF` (`GET /scoring/products/{id}`), that the loan has a client (group loans are skipped), and that the scorecard code has an **active** version. Scoring at submission never blocks, so failures only show in the server log ("Credit scoring failed for submitted loan").

**The score is not what I expected.**
Open the decision's `inputs`. Most surprises are data: deposits older than 180 days, an activation date later than you thought, or a datatable column that is empty. Then check the `pointsBreakdown`: a value that matches no bin scores 0.

**The approval went straight through, with no stages.**
Either the user is a super user (`ALL_FUNCTIONS` or `CHECKER_SUPER_USER`), maker-checker is off or `APPROVE_LOAN` is not a maker-checker task, or `enable-approval-workflows` is off, or no `APPROVE_LOAN` workflow is active. Test with a normal officer.

**A loan needs every stage, even a small grade A loan.**
Every stage applies when the loan has no decision yet on a scored product, or when the rules could not be read. Check that the loan was scored at submission. A stage with no rules always applies: that is expected for the first stages.

**Why did the route change between stages?**
Rules are checked again at each stage. An override made after the approval was held can add stages, for example the credit committee for overridden loans.

**Approval is blocked but the product is advisory.**
Read the error code. `loan.declined` means the mode is really `ENFORCED`: a mode change is a maker-checker task, so an earlier switch may have been approved, or a switch back may still be waiting for a checker. `limit.exceeded` or `limit.missing` come from a limit policy on the product, which has its own mode.

**I overrode a decline but disbursal is now blocked.**
Someone re-scored the loan after the override, which lapses it. Disbursal also re-scores the loan, and an override does not cover something that came up after it, such as a blacklisting or a new decline rule that fired. If the client is still declined, undo the approval, override again and re-approve.

**I cannot override.**
Overrides work only on the latest decision of a loan that is waiting for approval, need a reason from `ScoringOverrideReason`, and must change the outcome. The user needs `OVERRIDE_SCORING_DECISION`, and a checker with `OVERRIDE_SCORING_DECISION_CHECKER` must approve it when maker-checker is on.

**An agent has no limit.**
Check that the client is active and has the staff flag (when `staffOnly` is true), matches the policy's office and customer class, that the policy is not `OFF`, that the behavioural scorecard is active, and that the job has run since (`GET /jobs/short-name/SCR_BHVR/runhistory`). A DECLINE, a grade with no band, or a missing base characteristic gives a limit of zero.

**The limit seems too low.**
Limits are rounded down to `roundingUnit` and capped at the band's `maxAmount`. "Used" includes approved loans not yet disbursed on the same product.

**Every loan on the float product is blocked, including clients who are not agents.**
That is how `ENFORCED` works: every loan on the product must fit a limit. Use a separate product for non-agents, or keep the policy in `ADVISORY`.

**Can I edit an active scorecard?**
No. Post the same code again to create a new draft version, test it, and activate it.

**Does changing a scorecard change old decisions?**
No. Each decision records the scorecard id and version that made it, with its inputs and breakdown.

**Can a bank use its own data?**
Yes. Add a client or loan datatable, fill it, and use its columns as `DT:<datatable>.<column>` in bins and rules.

**Does it call a credit bureau?**
Not yet. CRB checks and reporting will be added once UMRA's requirements are known.
