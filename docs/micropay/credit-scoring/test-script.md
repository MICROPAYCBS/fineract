# Credit scoring: functional test script

**MicroPay Banking · for functionality testers · version 1, December 2026**

This script tests the credit scoring module through the app only. You do not need any technical tools. You click through the screens, compare what you see with the expected result, and tick Pass or Fail.

It follows one story. Amina Nakato is an agent with steady savings. Brian Okello is a new customer who is not an agent. You will build a scorecard, score their loans, see approvals routed by risk, override a declined loan, and give Amina a pre-approved limit.

Allow about three hours. Do the parts in order, because each part uses what the one before it created.

All amounts are in UGX. The points and cut-offs are test values, not a real credit policy.

---

## How to record results

- Tick **Pass** when what you see matches the expected result exactly.
- Tick **Fail** when it does not. Write what you saw in **Notes**, take a screenshot, and add a line to the defect log at the end.
- If a step fails and you cannot go on, stop and report it. Later parts depend on earlier ones.
- Each part ends with a reference screenshot. Your screen may differ in layout, but the values should match.

| Tester | Date | Environment (URL and tenant) | App version |
| --- | --- | --- | --- |
| | | | |

---

## Before you start

### A. Ask your administrator to confirm these settings

You cannot do these yourself. Tick each one when the administrator confirms it.

| # | Setting | Confirmed |
| --- | --- | --- |
| A1 | Maker-checker is turned on for the tenant | ☐ |
| A2 | **Approve loan** is a maker-checker task | ☐ |
| A3 | Approval workflows are turned on (configuration *enable-approval-workflows*) | ☐ |
| A4 | One active loan approval workflow with four stages in this order: Credit officer (CREDIT_OFFICER), Branch manager (BRANCH_MANAGER), Head of credit (HEAD_OF_CREDIT), Credit committee (CREDIT_COMMITTEE). One approval per stage | ☐ |
| A5 | Two loan products in UGX: **Agent instant loan** and **Agent float loan**. Principal 500,000 to 20,000,000, 3 monthly repayments. Neither has credit scoring set up yet | ☐ |
| A6 | A savings product in UGX that you can open for a customer | ☐ |
| A7 | The value **Float verified at branch** is in the code list *ScoringOverrideReason* | ☐ |
| A8 | Two test users, described below | ☐ |
| A9 | The job **Credit Scoring Behavioural Run** exists (it is created inactive) | ☐ |

The two test users:

| User | What they do | Must have | Must not have |
| --- | --- | --- | --- |
| **Officer** (maker) | Every step unless the script says Checker | Read access to everything; create, approve and disburse loans; all credit scoring setup permissions; score and override decisions | Super user (*ALL_FUNCTIONS*) or *CHECKER_SUPER_USER* |
| **Checker** | Approves held items in the Checker inbox | Read access; *APPROVE_LOAN_CHECKER*; the checker permissions for scorecards, product scoring, authority rules, limit policies and overrides | Super user or *CHECKER_SUPER_USER* |

> **Important:** Do not test with the administrator account. A super user skips maker-checker and the approval stages, so Parts 5 and 6 would not show what they should.

### B. Work out your test dates

Scores depend on dates counted back from the business date. Find the business date in the app (it is shown in the top bar, or ask your administrator). Fill in this table before you start and use these dates in Part 0.

| Name | Rule | Your date |
| --- | --- | --- |
| T | The business date | |
| T − 30 months | Amina joins | |
| T − 2 months | Brian joins | |
| T − 12 months | Amina's savings account opens | |
| T − 150 days | Deposit 1 | |
| T − 120 days | Deposit 2 | |
| T − 90 days | Deposit 3 | |
| T − 60 days | Deposit 4 | |
| T − 30 days | Deposit 5 | |
| T − 10 days | Deposit 6 | |
| T + 34 days | Amina's limit expires (Part 7) | |

Example: if T is 16 October 2026, Amina joins on 16 April 2024 and her limit expires on 19 November 2026.

---

## Part 0 — Create the test customers

Log in as the **Officer**.

| # | Step | Expected result | Pass | Fail | Notes |
| --- | --- | --- | --- | --- | --- |
| 0.1 | Create a customer: first name **Amina**, last name **Nakato**, person, head office. Turn on **Is staff**. Submitted and activation date: **T − 30 months** | Amina is active, marked as staff | ☐ | ☐ | |
| 0.2 | Open a savings account for Amina on the UGX savings product, submitted, approved and activated on **T − 12 months** | The account is active | ☐ | ☐ | |
| 0.3 | Deposit on Amina's savings: 2,000,000 on each of deposit dates 1 to 5, and 3,000,000 on deposit date 6 | Six deposits, total 13,000,000 | ☐ | ☐ | |
| 0.4 | Create a customer: **Brian Okello**, person, head office. Leave **Is staff** off. Submitted and activation date: **T − 2 months**. Do not open savings for him | Brian is active, not staff, no accounts | ☐ | ☐ | |

> **Tip:** If the app refuses a past date, ask the administrator. The scores in this script only come out right with these dates.

---

## Part 1 — Build a scorecard

The credit manager writes the lending policy as a scorecard. You are building one called DEMO_AGENT.

Go to **System → Credit scoring → Scorecards**.

| # | Step | Expected result | Pass | Fail | Notes |
| --- | --- | --- | --- | --- | --- |
| 1.1 | Open the Scorecards tab | The list loads. **New scorecard** is shown | ☐ | ☐ | |
| 1.2 | Click **New scorecard**. Code **DEMO_AGENT**, name **Agent instant loan**, type **Application**, base points **300** | The form accepts the values | ☐ | ☐ | |
| 1.3 | Click **Next** and add the 10 bins in table 1 below | Max possible score shows **600** | ☐ | ☐ | |
| 1.4 | Click **Next** and add the 5 grade bands in table 2 | No gap or overlap warning | ☐ | ☐ | |
| 1.5 | Click **Next** and add the 5 rules in table 3 | All 5 rules listed | ☐ | ☐ | |
| 1.6 | Click **Save draft** | Status **DRAFT**. **Edit draft** is available | ☐ | ☐ | |
| 1.7 | Negative test: click **Edit draft**, change grade band C's minimum score to **400** (so it overlaps D), and save | A warning about overlapping bands. Put it back to **420** and save again | ☐ | ☐ | |

**Table 1: bins.** A range includes its lower value and excludes its upper value. An empty bound means no limit.

| Characteristic | Match | Lower | Upper | Points | Reason code |
| --- | --- | --- | --- | --- | --- |
| SAVINGS_MONTHLY_DEPOSITS_6M | Range | | 500,000 | 0 | LOW_DEPOSITS |
| SAVINGS_MONTHLY_DEPOSITS_6M | Range | 500,000 | 2,000,000 | 60 | MODERATE_DEPOSITS |
| SAVINGS_MONTHLY_DEPOSITS_6M | Range | 2,000,000 | | 120 | |
| CLIENT_MONTHS_ACTIVE | Range | | 6 | 0 | SHORT_TENURE |
| CLIENT_MONTHS_ACTIVE | Range | 6 | 24 | 40 | MEDIUM_TENURE |
| CLIENT_MONTHS_ACTIVE | Range | 24 | | 80 | |
| CLIENT_MAX_DAYS_LATE_HISTORY | Missing | | | 30 | NO_HISTORY |
| CLIENT_MAX_DAYS_LATE_HISTORY | Range | | 1 | 100 | |
| CLIENT_MAX_DAYS_LATE_HISTORY | Range | 1 | 30 | 50 | PAST_LATE_PAYMENT |
| CLIENT_MAX_DAYS_LATE_HISTORY | Range | 30 | | 0 | SERIOUS_PAST_ARREARS |

**Table 2: grade bands**

| Grade | Min score | Max score | PD | Outcome |
| --- | --- | --- | --- | --- |
| A | 560 | 1,000 | 1% | Approve |
| B | 480 | 559 | 3% | Approve |
| C | 420 | 479 | 7% | Refer |
| D | 360 | 419 | 15% | Refer |
| E | 0 | 359 | 30% | Decline |

**Table 3: rules**

| Rule type | Characteristic | Operator | Value | Outcome | Reason code |
| --- | --- | --- | --- | --- | --- |
| Expired ID | | | | Decline | ID_EXPIRED |
| Blacklisted | | | | Decline | BLACKLISTED |
| Customer class not eligible | | | | Decline | CLASS_NOT_ELIGIBLE |
| Characteristic | CLIENT_IS_STAFF | Not equal | true | Decline | NOT_AN_AGENT |
| Characteristic | CLIENT_CURRENT_DAYS_IN_ARREARS | Greater than | 30 | Decline | IN_ARREARS |

![The DEMO_AGENT draft after saving](images/06-draft-saved.png)

---

## Part 2 — Test the scorecard on a loan

Testing scores a real loan with the draft and saves nothing.

| # | Step | Expected result | Pass | Fail | Notes |
| --- | --- | --- | --- | --- | --- |
| 2.1 | Create an **Agent instant loan** application for Amina: 3,000,000, 3 months, submitted on T. Do not approve it. Note its account number: ______ | The loan is submitted and pending approval | ☐ | ☐ | |
| 2.2 | Back on DEMO_AGENT, click **Test against a loan**, enter that loan and click **Run test** | Score **530**, grade **B**, outcome **APPROVE**, PD **3%** | ☐ | ☐ | |
| 2.3 | Read the breakdown | Deposits 120 of 120, months active 80 of 80, days late 30 of 100 with **NO_HISTORY**. No rule fired | ☐ | ☐ | |
| 2.4 | Read the note on the sheet | It says nothing is saved | ☐ | ☐ | |
| 2.5 | Open the loan's **Credit score** tab | No decision yet, because scoring is not on for the product | ☐ | ☐ | |

![Test result for Amina: 530, grade B, APPROVE](images/07-test-result.png)

---

## Part 3 — Turn scoring on for a product

| # | Step | Expected result | Pass | Fail | Notes |
| --- | --- | --- | --- | --- | --- |
| 3.1 | On DEMO_AGENT click **Activate** | The dialog says the current active version of this code will be retired | ☐ | ☐ | |
| 3.2 | Click **Confirm** | **Submitted for approval**. The status is still DRAFT | ☐ | ☐ | |
| 3.3 | **Checker:** open **Checker inbox** and approve the activation | The item leaves the inbox | ☐ | ☐ | |
| 3.4 | **Officer:** reload DEMO_AGENT | Status **ACTIVE**, with who activated it and when. **Edit draft** is gone | ☐ | ☐ | |
| 3.5 | Negative test: look for a way to edit the active scorecard | Not possible. **New version** is offered instead | ☐ | ☐ | |
| 3.6 | Open the **Products** tab. Edit **Agent instant loan**: scorecard **DEMO_AGENT**, mode **Advisory**. Save. If held, the Checker approves it | The row shows DEMO_AGENT and ADVISORY | ☐ | ☐ | |

![Agent instant loan set to DEMO_AGENT in Advisory mode](images/10-product-advisory.png)

---

## Part 4 — Score a loan application

From now on, every new Agent instant loan is scored when it is submitted.

| # | Step | Expected result | Pass | Fail | Notes |
| --- | --- | --- | --- | --- | --- |
| 4.1 | Create a new **Agent instant loan** for Amina: 3,000,000, 3 months. Submit it. Account number: ______ | Submitted and pending approval | ☐ | ☐ | |
| 4.2 | Open its **Credit score** tab | Score **530**, grade **B**, **APPROVE**, PD 3%. The line under the score says **ADVISORY**. Reason **NO_HISTORY** | ☐ | ☐ | |
| 4.3 | Under **History**, open the decision | Trigger **SUBMIT**. Inputs: SAVINGS_MONTHLY_DEPOSITS_6M about **2,166,667**, CLIENT_MONTHS_ACTIVE **30**, CLIENT_MAX_DAYS_LATE_HISTORY blank | ☐ | ☐ | |

> If the deposits or months differ, check the dates from Part 0 first.

![Credit score tab for Amina's loan](images/12-amina-credit-score.png)

---

## Part 5 — Route approvals by risk

Authority rules decide which approval stages a loan needs. Small, good loans skip the senior stages.

Open **System → Credit scoring → Authority rules**. Leave the task on APPROVE_LOAN.

| # | Step | Expected result | Pass | Fail | Notes |
| --- | --- | --- | --- | --- | --- |
| 5.1 | Click **New rule** and add the 5 rules in table 4. If each is held, the Checker approves it | Head of credit lists 2 rules, Credit committee lists 3. Credit officer and Branch manager show as always required | ☐ | ☐ | |
| 5.2 | In **Preview a loan**, enter Amina's 3,000,000 loan from Part 4 and click **Preview** | Credit officer and Branch manager **Required**. Head of credit and Credit committee **Skipped** | ☐ | ☐ | |
| 5.3 | Submit another Agent instant loan for Amina for **7,000,000** and preview it | Head of credit is now **Required**, because of "Demo: above 5m". Credit committee still **Skipped** | ☐ | ☐ | |
| 5.4 | On the 3,000,000 loan from Part 4, click **Approve**, then **Approve** again | **Submitted for approval**. The loan stays Submitted | ☐ | ☐ | |
| 5.5 | **Checker:** open **Checker inbox** | Amina's approval is listed with grade **B** and **APPROVE**, at stage Credit officer | ☐ | ☐ | |
| 5.6 | **Checker:** open the item | Credit score B / APPROVE. Route: 2 required, 2 skipped | ☐ | ☐ | |
| 5.7 | **Checker:** approve it. Then approve again at Branch manager | After the second approval the item leaves the inbox | ☐ | ☐ | |
| 5.8 | **Officer:** open the loan, then **Credit score** | Loan **Approved**. History has the SUBMIT decision and new **APPROVE** decisions | ☐ | ☐ | |

**Table 4: authority rules**

| Stage | Condition | Description |
| --- | --- | --- |
| Head of credit | Minimum amount 5,000,000.01 | Demo: above 5m |
| Head of credit | Outcome REFER | Demo: any referral |
| Credit committee | Minimum amount 50,000,000.01 | Demo: above 50m |
| Credit committee | Grades D and E | Demo: poor grades |
| Credit committee | Overridden: Yes | Demo: overridden |

![Approval route for the 7,000,000 loan](images/16-route-seven-million.png)

---

## Part 6 — A declined loan and an override

In Enforced mode a decline stops the loan, unless an authorised person overrides it with a reason.

| # | Step | Expected result | Pass | Fail | Notes |
| --- | --- | --- | --- | --- | --- |
| 6.1 | **Products** tab: edit Agent instant loan, mode **Enforced**. Save. Checker approves if held | A warning says declined loans will be stopped at approval and disbursal. Row shows ENFORCED | ☐ | ☐ | |
| 6.2 | Create an Agent instant loan for **Brian**: 1,000,000, 3 months. Submit it. Open **Credit score**. Account number: ______ | Score **330**, grade **E**, **DECLINE**. Reasons in this order: NOT_AN_AGENT, LOW_DEPOSITS, SHORT_TENURE, NO_HISTORY | ☐ | ☐ | |
| 6.3 | Click **Approve**, then **Approve** again | Blocked. The message says credit scoring declined the loan and an authorised user can override it. The loan stays Submitted | ☐ | ☐ | |
| 6.4 | On **Credit score** click **Override**. New outcome **Refer**, reason **Float verified at branch**, comment **Agent recruited via branch, float verified**. Save. Checker approves it | Saved (or Submitted for approval, then approved) | ☐ | ☐ | |
| 6.5 | Reload **Credit score** | Score still **330**, grade still **E**. Outcome shows **REFER** with an **Overridden** badge | ☐ | ☐ | |
| 6.6 | Read **Approval route** on the same tab | Head of credit **Required** (outcome REFER). Credit committee **Required** (grade E and overridden) | ☐ | ☐ | |
| 6.7 | Approve the loan. **Checker:** approve at every stage until it leaves the inbox | Loan **Approved** | ☐ | ☐ | |
| 6.8 | Negative test: try to override the approved loan's decision | Not possible: the Override button is gone, or the app says overrides only work while the loan waits for approval | ☐ | ☐ | |
| 6.9 | Click **Re-score** and confirm | A new **MANUAL** decision with **DECLINE**. The earlier override shows as lapsed | ☐ | ☐ | |
| 6.10 | Try to disburse the loan | Blocked by credit scoring, because the re-score lapsed the override | ☐ | ☐ | |

> 6.10 is expected. A re-score always drops an override. To continue in real life, undo the approval, override again, and re-approve.

![Brian's declined loan](images/22-brian-decline.png)

![Brian's route after the override](images/26-brian-route.png)

---

## Part 7 — Pre-approved limits for agents

A nightly job scores agents and gives each one a limit on the Agent float loan.

| # | Step | Expected result | Pass | Fail | Notes |
| --- | --- | --- | --- | --- | --- |
| 7.1 | **Scorecards → New scorecard**: code **DEMO_AGENT_BEHAVIOUR**, name **Agent behaviour**, type **Behavioural**, base 300, with the bins and bands in table 5 and no rules. Save, activate, Checker approves | Status **ACTIVE**, type **BEHAVIOURAL** | ☐ | ☐ | |
| 7.2 | **Limit policies → New policy**: code **DEMO_AGENT_FLOAT**, name **Agent float limit**, scorecard DEMO_AGENT_BEHAVIOUR, product **Agent float loan**, mode **Enforced**, **Staff only** on, valid days **35**, base characteristic monthly deposits (SAVINGS_MONTHLY_DEPOSITS_6M), rounding unit **10,000**, bands in table 6. Save, Checker approves | The policy is listed as enforced and staff only | ☐ | ☐ | |
| 7.3 | Open **Amina's** customer page | No limit yet: the job has not run | ☐ | ☐ | |
| 7.4 | **System → Manage jobs**. Find **Credit Scoring Behavioural Run**, turn it on if it is inactive, select it and click **Run selected jobs**. Wait a minute and refresh | The job's last run finished without an error | ☐ | ☐ | |
| 7.5 | Open Amina's customer page | **Pre-approved limits**: DEMO_AGENT_FLOAT, Agent float loan, grade **A**, **4,330,000** available, used 0, valid until **T + 34 days** | ☐ | ☐ | |
| 7.6 | Open Brian's customer page | No Pre-approved limits card. He is not staff | ☐ | ☐ | |
| 7.7 | Create an **Agent float loan** for Amina of **5,000,000** and try to approve it | Blocked. The message says the amount is above the available limit and shows **4,330,000** | ☐ | ☐ | |
| 7.8 | Create an Agent float loan for Amina of **4,000,000**. Approve it (Checker approves the stages). Disburse it (Checker approves if held) | Approved and disbursed. The disbursed amount is 4,000,000 | ☐ | ☐ | |
| 7.9 | Open Amina's customer page | Used **4,000,000**, available **330,000** | ☐ | ☐ | |
| 7.10 | Create an Agent float loan for **Brian** of 1,000,000 and try to approve it | Blocked: Brian has no current limit for this product | ☐ | ☐ | |

**Table 5: DEMO_AGENT_BEHAVIOUR bins and bands**

| Characteristic | Lower | Upper | Points |
| --- | --- | --- | --- |
| SAVINGS_MONTHLY_DEPOSITS_6M | 0 | 500,000 | 0 |
| SAVINGS_MONTHLY_DEPOSITS_6M | 500,000 | 2,000,000 | 100 |
| SAVINGS_MONTHLY_DEPOSITS_6M | 2,000,000 | | 200 |
| CLIENT_MONTHS_ACTIVE | 0 | 24 | 0 |
| CLIENT_MONTHS_ACTIVE | 24 | | 100 |

| Grade | Min score | Max score | PD | Outcome |
| --- | --- | --- | --- | --- |
| A | 560 | 1,000 | 1% | Approve |
| B | 480 | 559 | 3% | Approve |
| C | 0 | 479 | 10% | Refer |

**Table 6: DEMO_AGENT_FLOAT bands**

| Grade | Multiplier | Max amount |
| --- | --- | --- |
| A | 2 | 5,000,000 |
| B | 1 | 2,000,000 |

![Amina's pre-approved limit](images/32-amina-limit.png)

![A 5,000,000 loan blocked by the limit](images/34-limit-exceeded.png)

---

## Expected numbers at a glance

**Amina, application score (DEMO_AGENT):** 300 base + 120 deposits + 80 months active + 30 no history = **530**, grade B, Approve.

**Brian, application score (DEMO_AGENT):** 300 base + 0 deposits + 0 months active + 30 no history = **330**, grade E, Decline. The rule NOT_AN_AGENT also declines him.

**Amina, limit (DEMO_AGENT_BEHAVIOUR):** 300 + 200 + 100 = 600, grade A. Average monthly deposits 13,000,000 ÷ 6 = 2,166,666.67. Times 2 = 4,333,333.34. Rounded down to 10,000: **4,330,000**. After a 4,000,000 loan: **330,000** available.

## What the words mean

| Term | Meaning |
| --- | --- |
| Advisory | Loans are scored and the score is shown. Nothing is blocked |
| Enforced | A Decline stops approval and disbursal unless overridden |
| Approve, Refer, Decline | The outcome of a score. Refer means a person should look closely |
| Grade, PD | A to E, with the expected chance of default for that grade |
| Reason code | A short code for why points were lost or a rule fired |
| Override | An authorised change of outcome, with a reason, before approval |
| Authority rule | Says when an approval stage is needed |
| Pre-approved limit | The most an agent can borrow on one product, set by the nightly job |

## Defect log

| # | Step | What you expected | What you saw | Screenshot file | Severity |
| --- | --- | --- | --- | --- | --- |
| 1 | | | | | |
| 2 | | | | | |
| 3 | | | | | |
| 4 | | | | | |
| 5 | | | | | |

## Sign-off

| | Name | Signature | Date |
| --- | --- | --- | --- |
| Tester | | | |
| Reviewed by | | | |

Result: ☐ All steps passed  ☐ Passed with defects  ☐ Failed
