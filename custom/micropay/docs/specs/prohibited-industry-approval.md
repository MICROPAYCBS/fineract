# Approval for customers in a prohibited industry

Status: agreed on 2026-12-26 with the recommendations A to D below. Everything is built, with the setting off by default.
What is left is step 4 on the real data. It answers decision 5 in `../test-coverage/decisions.md`.

## Before this change

- An industry or sub-industry can be marked as prohibited. The only effect is on the customer risk score, where it counts as
  HIGH. Nobody is asked and nothing is stopped: such a customer is activated like any other.
- A customer points to a sub-industry (`m_client.sub_industry_id`). It is optional on the web form and in the API.
- A customer becomes active by `?command=activate`, or directly when created with `active: true` (also by the Excel import). A
  closed or rejected customer that is taken back becomes Pending and must be activated again. An edit cannot set the status.

## Why the existing approval workflow is not enough alone

Maker-checker and approval workflows are switched on per task. For "activate customer" that holds **every** activation. Stages
can be skipped per request (credit scoring does this for loans), but `WorkflowStageRouter` always keeps at least one stage. So
ordinary customers would need a second person too, which is a burden for a small institution.

## Proposal

A separate step, "approve prohibited industry", that only these customers need.

1. **Rule.** A customer whose sub-industry is marked as prohibited, or lies under a prohibited industry, cannot become active
   without an approval. This is the same reading of the flags as in the risk score.
2. **Approval.** A user with the new permission `APPROVE_CLIENTINDUSTRY` opens the Pending customer, enters a reason and approves. Stored: customer,
   sub-industry, reason, who and when. To refuse, the existing "reject customer" is used.
3. **Tied to the industry.** The approval counts for that sub-industry only. After a change to another prohibited one, a new
   approval is needed.
4. **Active customers.** Moving an active customer into a prohibited sub-industry is refused until that sub-industry is
   approved for the customer. Otherwise the rule could be avoided by changing the industry after activation. For the same
   reason an active customer cannot lose its sub-industry.
5. **Created as active, and Excel import.** Refused with a clear message: create the customer as not active, get the approval,
   then activate.
6. **Another person.** The approver may not be the user who created the customer, unless the existing setting
   `enable-same-maker-checker` is on.
7. **Several approvers.** The approval is an ordinary task, so an institution that wants more people switches on
   maker-checker or an approval workflow for this task only. No new workflow code is needed.
8. **Setting.** `require-prohibited-industry-approval`, off by default. Off means that everything works as today.
9. **Existing customers** are not touched. A read-only query lists active customers in a prohibited industry for review.

## What it takes

| Part | Work |
|---|---|
| Database | One new table (`m_client_industry_approval`), one permission with its checker permission, one setting. Nothing existing is changed. |
| Server | One check used in three places (activate, create as active, edit of an active customer), the approve request, approvals shown with the customer |
| Privacy | The approval is part of the personal data export; whether the reason stays after erasure belongs to decision 2 |
| Web | A notice on the customer page, an approve form with the reason, the approval in the customer details |
| Tests, help | Unit and integration tests, a help page |

## Gaps to know about

1. **Customers without a sub-industry are not caught.** In the local database none of the 2,574 customers has one. The rule is
   only as good as the data.
2. **The web form used a fixed list.** Fixed: it reads the sub-industries from the server (`GET /subindustries/options`).
3. **There is no web screen for sub-industries,** so only a whole industry can be marked as prohibited there.
4. **Income sources** can name a sub-industry as well. The risk score ignores it, and so does this proposal.
5. **Only the creator is kept from approving.** Someone else who changed the sub-industry afterwards can approve it. Switch on
   maker-checker for the approval if that is not enough.

## Decisions

| | Question | Recommendation |
|---|---|---|
| A | Approval, or block completely? | Approval |
| B | Must a sub-industry be filled in before activation? | Yes, while the setting is on; otherwise leaving it empty avoids the rule |
| C | Read the list from the server first? | Yes, as a separate first step |
| D | May the change to the database be made? | Needed for the approval: only additions |

## Order

1. The web form reads sub-industries from the server.
2. Database, server and tests, with the setting off.
3. Web screens and help page.
4. On the real data: mark the industries, run `custom/micropay/tools/sql/find-customers-in-prohibited-industries.sql`, review and approve
   the customers it lists, then switch the setting on. It also counts the customers without a sub-industry.
