#!/usr/bin/env python3
#
# Copyright (c) 2026 Micropay. All rights reserved.
#
# PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
# proprietary software and is not licensed under the Apache License.
# No part of it may be copied, modified, distributed, sublicensed or
# used without the prior written permission of Micropay. See the
# LICENSE file in the root of this repository.
#
"""Seed the credit scoring demo (Amina Nakato, Brian Okello, P1, P2, DEMO_AGENT, DEMO_AGENT_BEHAVIOUR).

See guide.md, section 5. Python 3.9+, standard library only. Safe to run again: it looks up what
exists by name or code and only adds what is missing.

    python demo_seed.py --url https://localhost:8443/fineract-provider/api/v1 --tenant default \
        --user mifos --password password [--data-only] [--check]
"""

import argparse
import base64
import calendar
import datetime as dt
import json
import ssl
import sys
import time
import urllib.error
import urllib.parse
import urllib.request

DATE_FORMAT = "dd MMMM yyyy"
DATES = {"locale": "en", "dateFormat": DATE_FORMAT}

OFFICER_ROLE = "Demo loan officer"
CHECKER_ROLE = "Demo approver"
WORKFLOW_NAME = "Demo loan approval"
SAVINGS_PRODUCT = "Demo agent float savings"
P1_NAME, P2_NAME = "Agent instant loan", "Agent float loan"
OVERRIDE_REASON = "Float verified at branch"

READ_SCORING = ["READ_SCORECARD", "READ_SCORING_PRODUCT_CONFIG", "READ_SCORING_DECISION", "READ_SCORING_AUTHORITY_RULE",
                "READ_SCORING_LIMIT_POLICY", "READ_SCORING_LIMIT"]
OFFICER_PERMISSIONS = ["ALL_FUNCTIONS_READ", "CREATE_LOAN", "APPROVE_LOAN", "DISBURSE_LOAN", "UNDOAPPROVAL_LOAN", "SCORE_LOAN",
                       "OVERRIDE_SCORING_DECISION", "CREATE_SCORECARD", "UPDATE_SCORECARD", "ACTIVATE_SCORECARD", "RETIRE_SCORECARD",
                       "UPDATE_SCORING_PRODUCT_CONFIG", "CREATE_SCORING_AUTHORITY_RULE", "UPDATE_SCORING_AUTHORITY_RULE",
                       "DELETE_SCORING_AUTHORITY_RULE", "CREATE_SCORING_LIMIT_POLICY", "UPDATE_SCORING_LIMIT_POLICY"] + READ_SCORING
CHECKER_PERMISSIONS = ["ALL_FUNCTIONS_READ", "APPROVE_LOAN_CHECKER", "OVERRIDE_SCORING_DECISION_CHECKER", "ACTIVATE_SCORECARD_CHECKER",
                       "RETIRE_SCORECARD_CHECKER", "UPDATE_SCORING_PRODUCT_CONFIG_CHECKER", "CREATE_SCORING_AUTHORITY_RULE_CHECKER",
                       "UPDATE_SCORING_AUTHORITY_RULE_CHECKER", "DELETE_SCORING_AUTHORITY_RULE_CHECKER",
                       "CREATE_SCORING_LIMIT_POLICY_CHECKER", "UPDATE_SCORING_LIMIT_POLICY_CHECKER"] + READ_SCORING

DEMO_AGENT = {
    "code": "DEMO_AGENT", "name": "Agent instant loan", "type": "APPLICATION", "basePoints": 300,
    "bins": [
        {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "upper": 500000, "points": 0, "reasonCode": "LOW_DEPOSITS"},
        {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 500000, "upper": 2000000, "points": 60, "reasonCode": "MODERATE_DEPOSITS"},
        {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 2000000, "points": 120},
        {"characteristic": "CLIENT_MONTHS_ACTIVE", "upper": 6, "points": 0, "reasonCode": "SHORT_TENURE"},
        {"characteristic": "CLIENT_MONTHS_ACTIVE", "lower": 6, "upper": 24, "points": 40, "reasonCode": "MEDIUM_TENURE"},
        {"characteristic": "CLIENT_MONTHS_ACTIVE", "lower": 24, "points": 80},
        {"characteristic": "CLIENT_MAX_DAYS_LATE_HISTORY", "missing": True, "points": 30, "reasonCode": "NO_HISTORY"},
        {"characteristic": "CLIENT_MAX_DAYS_LATE_HISTORY", "upper": 1, "points": 100},
        {"characteristic": "CLIENT_MAX_DAYS_LATE_HISTORY", "lower": 1, "upper": 30, "points": 50, "reasonCode": "PAST_LATE_PAYMENT"},
        {"characteristic": "CLIENT_MAX_DAYS_LATE_HISTORY", "lower": 30, "points": 0, "reasonCode": "SERIOUS_PAST_ARREARS"},
    ],
    "gradeBands": [
        {"grade": "A", "minScore": 560, "maxScore": 1000, "expectedPd": 0.01, "outcome": "APPROVE"},
        {"grade": "B", "minScore": 480, "maxScore": 559, "expectedPd": 0.03, "outcome": "APPROVE"},
        {"grade": "C", "minScore": 420, "maxScore": 479, "expectedPd": 0.07, "outcome": "REFER"},
        {"grade": "D", "minScore": 360, "maxScore": 419, "expectedPd": 0.15, "outcome": "REFER"},
        {"grade": "E", "minScore": 0, "maxScore": 359, "expectedPd": 0.30, "outcome": "DECLINE"},
    ],
    "rules": [
        {"ruleType": "EXPIRED_ID", "outcome": "DECLINE", "reasonCode": "ID_EXPIRED"},
        {"ruleType": "BLACKLISTED", "outcome": "DECLINE", "reasonCode": "BLACKLISTED"},
        {"ruleType": "CUSTOMER_CLASS_NOT_ELIGIBLE", "outcome": "DECLINE", "reasonCode": "CLASS_NOT_ELIGIBLE"},
        {"ruleType": "CHARACTERISTIC", "characteristic": "CLIENT_IS_STAFF", "operator": "NEQ", "value": "true",
         "outcome": "DECLINE", "reasonCode": "NOT_AN_AGENT"},
        {"ruleType": "CHARACTERISTIC", "characteristic": "CLIENT_CURRENT_DAYS_IN_ARREARS", "operator": "GT", "value": "30",
         "outcome": "DECLINE", "reasonCode": "IN_ARREARS"},
    ],
}

DEMO_AGENT_BEHAVIOUR = {
    "code": "DEMO_AGENT_BEHAVIOUR", "name": "Agent behaviour", "type": "BEHAVIOURAL", "basePoints": 300,
    "bins": [
        {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 0, "upper": 500000, "points": 0},
        {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 500000, "upper": 2000000, "points": 100},
        {"characteristic": "SAVINGS_MONTHLY_DEPOSITS_6M", "lower": 2000000, "points": 200},
        {"characteristic": "CLIENT_MONTHS_ACTIVE", "lower": 0, "upper": 24, "points": 0},
        {"characteristic": "CLIENT_MONTHS_ACTIVE", "lower": 24, "points": 100},
    ],
    "gradeBands": [
        {"grade": "A", "minScore": 560, "maxScore": 1000, "expectedPd": 0.01, "outcome": "APPROVE"},
        {"grade": "B", "minScore": 480, "maxScore": 559, "expectedPd": 0.03, "outcome": "APPROVE"},
        {"grade": "C", "minScore": 0, "maxScore": 479, "expectedPd": 0.10, "outcome": "REFER"},
    ],
    "rules": [],
}

AUTHORITY_RULES = [
    {"stageCode": "HEAD_OF_CREDIT", "minAmount": 5000000.01, "description": "Demo: above 5m"},
    {"stageCode": "HEAD_OF_CREDIT", "outcomes": ["REFER"], "description": "Demo: any referral"},
    {"stageCode": "CREDIT_COMMITTEE", "minAmount": 50000000.01, "description": "Demo: above 50m"},
    {"stageCode": "CREDIT_COMMITTEE", "grades": ["D", "E"], "description": "Demo: poor grades"},
    {"stageCode": "CREDIT_COMMITTEE", "overridden": True, "description": "Demo: overridden"},
]

STAGES = [("CREDIT_OFFICER", "Credit officer", "REVIEW"), ("BRANCH_MANAGER", "Branch manager", "APPROVAL"),
          ("HEAD_OF_CREDIT", "Head of credit", "APPROVAL"), ("CREDIT_COMMITTEE", "Credit committee", "APPROVAL")]


class FineractError(Exception):
    pass


class Api:

    def __init__(self, url, tenant, user, password, insecure):
        self.url = url.rstrip("/")
        self.tenant = tenant
        self.auth = "Basic " + base64.b64encode(f"{user}:{password}".encode()).decode()
        self.ssl = ssl._create_unverified_context() if insecure else ssl.create_default_context()

    def as_user(self, user, password):
        other = Api.__new__(Api)
        other.url, other.tenant, other.ssl = self.url, self.tenant, self.ssl
        other.auth = "Basic " + base64.b64encode(f"{user}:{password}".encode()).decode()
        return other

    def call(self, method, path, body=None):
        data = None if body is None else json.dumps(body).encode()
        request = urllib.request.Request(self.url + path, data=data, method=method)
        request.add_header("Authorization", self.auth)
        request.add_header("Fineract-Platform-TenantId", self.tenant)
        request.add_header("Content-Type", "application/json")
        request.add_header("Accept", "application/json")
        try:
            with urllib.request.urlopen(request, context=self.ssl, timeout=120) as response:
                text = response.read().decode()
        except urllib.error.HTTPError as e:
            raise FineractError(f"{method} {path} -> HTTP {e.code}\n{e.read().decode(errors='replace')}") from None
        except urllib.error.URLError as e:
            raise FineractError(f"{method} {path} -> {e.reason}. Is Fineract running at {self.url}?") from None
        return json.loads(text) if text.strip() else {}

    def get(self, path):
        return self.call("GET", path)

    def post(self, path, body=None):
        return self.call("POST", path, {} if body is None else body)

    def put(self, path, body):
        return self.call("PUT", path, body)

    def delete(self, path):
        return self.call("DELETE", path)


def step(message):
    print(f"- {message}", flush=True)


def fmt(day):
    return f"{day.day:02d} {calendar.month_name[day.month]} {day.year}"


def add_months(day, months):
    month = day.month - 1 + months
    year = day.year + month // 12
    month = month % 12 + 1
    return dt.date(year, month, min(day.day, calendar.monthrange(year, month)[1]))


def page_items(result):
    return result.get("pageItems", result) if isinstance(result, dict) else result


def completed(api, result):
    """Approve a command that maker-checker held. The admin user is a checker super user, so this rarely runs."""
    if isinstance(result, dict) and result.get("commandId") and result.get("rollbackTransaction"):
        api.post(f"/makercheckers/{result['commandId']}?command=approve")
    return result


# ---------------------------------------------------------------- settings

def business_date(api):
    try:
        value = api.get("/businessdate/BUSINESS_DATE").get("date")
        if isinstance(value, list) and len(value) == 3:
            return dt.date(*value)
        if isinstance(value, str):
            return dt.date.fromisoformat(value[:10])
    except FineractError:
        pass
    return dt.date.today()


def enable_config(api, name):
    config = api.get(f"/configurations/name/{name}")
    if not config.get("enabled"):
        api.put(f"/configurations/{config['id']}", {"enabled": True})
        step(f"turned on global configuration {name}")


def ensure_settings(api):
    enable_config(api, "maker-checker")
    api.put("/permissions", {"permissions": {"APPROVE_LOAN": True}})
    step("APPROVE_LOAN is a maker-checker task")
    enable_config(api, "enable-approval-workflows")
    currencies = api.get("/currencies")
    codes = [c["code"] for c in currencies.get("selectedCurrencyOptions", [])]
    if "UGX" not in codes:
        api.put("/currencies", {"currencies": codes + ["UGX"]})
        step("added UGX to the tenant's currencies")


def head_office(api):
    offices = api.get("/offices")
    return next(o["id"] for o in offices if not o.get("parentId"))


def ensure_override_reason(api):
    code = next((c for c in api.get("/codes") if c["name"] == "ScoringOverrideReason"), None)
    if code is None:
        raise FineractError("Code ScoringOverrideReason is missing: is the scoring module deployed (Liquibase micropay_scoring_0003)?")
    values = api.get(f"/codes/{code['id']}/codevalues")
    if not any(v["name"] == OVERRIDE_REASON for v in values):
        api.post(f"/codes/{code['id']}/codevalues", {"name": OVERRIDE_REASON, "isActive": True, "position": 1})
        step(f"added override reason '{OVERRIDE_REASON}'")
    return code["id"]


# ---------------------------------------------------------------- users

def ensure_role(api, name, permissions):
    role = next((r for r in api.get("/roles") if r["name"] == name), None)
    role_id = role["id"] if role else api.post("/roles", {"name": name, "description": "Credit scoring demo"})["resourceId"]
    api.put(f"/roles/{role_id}/permissions", {"permissions": {p: True for p in permissions}})
    return role_id


def ensure_user(api, username, first, last, role_id, office_id, password):
    if any(u["username"] == username for u in api.get("/users")):
        return
    api.post("/users", {"username": username, "firstname": first, "lastname": last, "email": f"{username}@example.com",
                        "officeId": office_id, "roles": [role_id], "sendPasswordToEmail": False, "password": password,
                        "repeatPassword": password, "passwordNeverExpires": True})
    step(f"created user {username}")


# ---------------------------------------------------------------- clients and savings

def ensure_client(api, first, last, is_staff, activated_on, office_id):
    found = page_items(api.get("/clients?" + urllib.parse.urlencode({"displayName": f"{first} {last}"})))
    match = next((c for c in found if c.get("displayName") == f"{first} {last}"), None)
    if match:
        return match["id"]
    result = api.post("/clients", {"officeId": office_id, "legalFormId": 1, "firstname": first, "lastname": last,
                                   "isStaff": is_staff, "active": True, "activationDate": fmt(activated_on),
                                   "submittedOnDate": fmt(activated_on), **DATES})
    step(f"created client {first} {last} (staff={is_staff}, active since {fmt(activated_on)})")
    return result["clientId"] if "clientId" in result else result["resourceId"]


def ensure_savings_product(api):
    product = next((p for p in api.get("/savingsproducts") if p["name"] == SAVINGS_PRODUCT), None)
    if product:
        return product["id"]
    result = api.post("/savingsproducts", {
        "name": SAVINGS_PRODUCT, "shortName": "DAFS", "description": "Credit scoring demo", "currencyCode": "UGX",
        "digitsAfterDecimal": 0, "inMultiplesOf": 1, "nominalAnnualInterestRate": 0, "interestCompoundingPeriodType": 1,
        "interestPostingPeriodType": 4, "interestCalculationType": 1, "interestCalculationDaysInYearType": 365,
        "accountingRule": 1, "locale": "en"})
    step("created savings product")
    return result["resourceId"]


def ensure_amina_savings(api, client_id, product_id, today):
    accounts = api.get(f"/clients/{client_id}/accounts").get("savingsAccounts", [])
    if any(a.get("productId") == product_id for a in accounts):
        return
    opened = fmt(add_months(today, -12))
    account_id = api.post("/savingsaccounts", {"clientId": client_id, "productId": product_id, "submittedOnDate": opened,
                                               **DATES})
    account_id = account_id.get("savingsId") or account_id["resourceId"]
    api.post(f"/savingsaccounts/{account_id}?command=approve", {"approvedOnDate": opened, **DATES})
    api.post(f"/savingsaccounts/{account_id}?command=activate", {"activatedOnDate": opened, **DATES})
    payment_types = api.get("/paymenttypes")
    extra = {"paymentTypeId": payment_types[0]["id"]} if payment_types else {}
    deposits = [(150, 2000000), (120, 2000000), (90, 2000000), (60, 2000000), (30, 2000000), (10, 3000000)]
    for days_ago, amount in deposits:
        api.post(f"/savingsaccounts/{account_id}/transactions?command=deposit",
                 {"transactionDate": fmt(today - dt.timedelta(days=days_ago)), "transactionAmount": amount, **extra, **DATES})
    step("opened Amina's savings and deposited 13,000,000 over the last 180 days")


# ---------------------------------------------------------------- loan products

def ensure_loan_product(api, name, short_name):
    product = next((p for p in api.get("/loanproducts") if p["name"] == name), None)
    if product:
        return product["id"]
    result = api.post("/loanproducts", {
        "name": name, "shortName": short_name, "description": "Credit scoring demo", "currencyCode": "UGX",
        "digitsAfterDecimal": 0, "inMultiplesOf": 0, "principal": 3000000, "minPrincipal": 500000, "maxPrincipal": 20000000,
        "numberOfRepayments": 3, "minNumberOfRepayments": 1, "maxNumberOfRepayments": 12, "repaymentEvery": 1,
        "repaymentFrequencyType": 2, "interestRatePerPeriod": 3, "interestRateFrequencyType": 2, "amortizationType": 1,
        "interestType": 1, "interestCalculationPeriodType": 1, "transactionProcessingStrategyCode": "mifos-standard-strategy",
        "inArrearsTolerance": 0, "accountingRule": 1, "daysInMonthType": 1, "daysInYearType": 1,
        "isInterestRecalculationEnabled": False, "isEqualAmortization": False, "loanScheduleType": "CUMULATIVE",
        "loanScheduleProcessingType": "HORIZONTAL", **DATES})
    step(f"created loan product {name}")
    return result["resourceId"]


# ---------------------------------------------------------------- workflow

def ensure_workflow(api):
    definitions = api.get("/workflow-definitions?taskPermissionCode=APPROVE_LOAN")
    active = next((d for d in definitions if d.get("status") == "ACTIVE"), None)
    if active:
        if active["name"] != WORKFLOW_NAME:
            step(f"kept the active APPROVE_LOAN workflow '{active['name']}'. The demo rules expect stages "
                 "HEAD_OF_CREDIT and CREDIT_COMMITTEE in it")
        return
    ours = next((d for d in definitions if d["name"] == WORKFLOW_NAME), None)
    if ours is None:
        stages = [{"stageCode": code, "name": name, "stageType": kind, "requiredApprovals": 1, "rejectionPolicy": "ANY",
                   "requireDistinctApprover": True, "allowCrossBranchAccess": True, "actions": ["APPROVE", "REJECT"]}
                  for code, name, kind in STAGES]
        transitions = [{"fromStageCode": STAGES[i][0], "toStageCode": STAGES[i + 1][0], "sequenceNo": 1}
                       for i in range(len(STAGES) - 1)]
        ours = {"id": api.post("/workflow-definitions", {
            "taskPermissionCode": "APPROVE_LOAN", "name": WORKFLOW_NAME, "description": "Credit scoring demo", "priority": 1,
            "stages": stages, "transitions": transitions})["resourceId"]}
    api.post(f"/workflow-definitions/{ours['id']}?command=activate")
    step("activated workflow " + " -> ".join(code for code, _, _ in STAGES))


# ---------------------------------------------------------------- scoring

def ensure_scorecard(api, body):
    versions = api.get(f"/scoring/scorecards?code={body['code']}")
    if any(v.get("status") == "ACTIVE" for v in versions):
        return
    draft = next((v for v in versions if v.get("status") == "DRAFT"), None)
    if draft:
        api.put(f"/scoring/scorecards/{draft['id']}", body)
        scorecard_id = draft["id"]
    else:
        scorecard_id = api.post("/scoring/scorecards", body)["resourceId"]
    completed(api, api.post(f"/scoring/scorecards/{scorecard_id}?command=activate"))
    step(f"activated scorecard {body['code']}")


def ensure_authority_rules(api):
    for rule in api.get("/scoring/authority-rules?taskPermissionCode=APPROVE_LOAN"):
        if (rule.get("description") or "").startswith("Demo:"):
            completed(api, api.delete(f"/scoring/authority-rules/{rule['id']}"))
    for rule in AUTHORITY_RULES:
        completed(api, api.post("/scoring/authority-rules", rule))
    step("created the five 'Demo:' authority rules")


def ensure_limit_policy(api, p2):
    body = {"code": "DEMO_AGENT_FLOAT", "name": "Agent float limit", "scorecardCode": "DEMO_AGENT_BEHAVIOUR", "loanProductId": p2,
            "mode": "ENFORCED", "staffOnly": True, "validDays": 35, "baseCharacteristic": "SAVINGS_MONTHLY_DEPOSITS_6M",
            "roundingUnit": 10000, "bands": [{"grade": "A", "multiplier": 2, "maxAmount": 5000000},
                                             {"grade": "B", "multiplier": 1, "maxAmount": 2000000}]}
    existing = next((p for p in api.get("/scoring/limit-policies") if p["code"] == body["code"]), None)
    if existing:
        completed(api, api.put(f"/scoring/limit-policies/{existing['id']}", body))
    else:
        completed(api, api.post("/scoring/limit-policies", body))
    step("limit policy DEMO_AGENT_FLOAT on P2, ENFORCED")


def run_behavioural_job(api, amina):
    api.put("/jobs/short-name/SCR_BHVR", {"active": True})
    api.post("/jobs/short-name/SCR_BHVR?command=executeJob")
    step("turned on and started 'Credit Scoring Behavioural Run'")
    for _ in range(30):
        time.sleep(2)
        limits = [lim for lim in api.get(f"/scoring/clients/{amina}/limits") if lim.get("policyCode") == "DEMO_AGENT_FLOAT"]
        if limits:
            lim = limits[0]
            step(f"Amina's limit: grade {lim.get('grade')}, amount {lim.get('amount')}, valid to {lim.get('validTo')} "
                 "(expected grade A, 4330000)")
            return
    step("no limit for Amina yet. Check the job's run history: GET /jobs/short-name/SCR_BHVR/runhistory")


def check(officer, admin, amina, p1, today):
    loan = officer.post("/loans", {
        "clientId": amina, "productId": p1, "loanType": "individual", "principal": 3000000, "loanTermFrequency": 3,
        "loanTermFrequencyType": 2, "numberOfRepayments": 3, "repaymentEvery": 1, "repaymentFrequencyType": 2,
        "interestRatePerPeriod": 3, "amortizationType": 1, "interestType": 1, "interestCalculationPeriodType": 1,
        "transactionProcessingStrategyCode": "mifos-standard-strategy", "submittedOnDate": fmt(today),
        "expectedDisbursementDate": fmt(today), **DATES})
    loan_id = loan["loanId"] if "loanId" in loan else loan["resourceId"]
    for _ in range(10):
        decisions = admin.get(f"/scoring/decisions?loanId={loan_id}")
        if decisions:
            d = decisions[0]
            step(f"check: loan {loan_id} scored {d.get('score')}, grade {d.get('grade')}, {d.get('outcome')}, "
                 f"reasons {d.get('reasonCodes')} (expected 530, B, APPROVE, ['NO_HISTORY'])")
            return
        time.sleep(1)
    step(f"check: loan {loan_id} has no decision. Is P1 set to DEMO_AGENT in a mode other than OFF?")


# ---------------------------------------------------------------- main

def main():
    parser = argparse.ArgumentParser(description="Seed the Micropay credit scoring demo")
    parser.add_argument("--url", default="https://localhost:8443/fineract-provider/api/v1")
    parser.add_argument("--tenant", default="default")
    parser.add_argument("--user", default="mifos")
    parser.add_argument("--password", default="password")
    parser.add_argument("--officer-password", default="Demo#Officer2026")
    parser.add_argument("--checker-password", default="Demo#Checker2026")
    parser.add_argument("--secure", action="store_true", help="verify the TLS certificate (off by default for local runs)")
    parser.add_argument("--data-only", action="store_true", help="stop before scorecards, product settings, rules and policies")
    parser.add_argument("--check", action="store_true", help="submit Amina's 3,000,000 P1 loan as demo.officer and print its score")
    args = parser.parse_args()

    api = Api(args.url, args.tenant, args.user, args.password, insecure=not args.secure)
    today = business_date(api)
    print(f"Seeding tenant '{args.tenant}', business date {fmt(today)}")

    ensure_settings(api)
    office = head_office(api)
    ensure_user(api, "demo.officer", "Demo", "Officer", ensure_role(api, OFFICER_ROLE, OFFICER_PERMISSIONS), office,
                args.officer_password)
    ensure_user(api, "demo.checker", "Demo", "Checker", ensure_role(api, CHECKER_ROLE, CHECKER_PERMISSIONS), office,
                args.checker_password)
    ensure_override_reason(api)
    amina = ensure_client(api, "Amina", "Nakato", True, add_months(today, -30), office)
    brian = ensure_client(api, "Brian", "Okello", False, add_months(today, -2), office)
    ensure_amina_savings(api, amina, ensure_savings_product(api), today)
    p1 = ensure_loan_product(api, P1_NAME, "AIL")
    p2 = ensure_loan_product(api, P2_NAME, "AFL")
    ensure_workflow(api)

    if not args.data_only:
        ensure_scorecard(api, DEMO_AGENT)
        completed(api, api.put(f"/scoring/products/{p1}", {"scorecardCode": "DEMO_AGENT", "mode": "ADVISORY"}))
        step("P1 scored by DEMO_AGENT in ADVISORY mode")
        ensure_authority_rules(api)
        ensure_scorecard(api, DEMO_AGENT_BEHAVIOUR)
        ensure_limit_policy(api, p2)
        run_behavioural_job(api, amina)
        if args.check:
            check(api.as_user("demo.officer", args.officer_password), api, amina, p1, today)

    print("\nDone. Users: demo.officer / {0}, demo.checker / {1}".format(args.officer_password, args.checker_password))
    print("Paste these into your shell for guide.md section 6:\n")
    print(f"export P1={p1} P2={p2} AMINA={amina} BRIAN={brian} T='{fmt(today)}'")
    print(f"export OFFICER_PASSWORD='{args.officer_password}' CHECKER_PASSWORD='{args.checker_password}'")


if __name__ == "__main__":
    try:
        main()
    except FineractError as error:
        sys.exit(f"\nStopped: {error}")
