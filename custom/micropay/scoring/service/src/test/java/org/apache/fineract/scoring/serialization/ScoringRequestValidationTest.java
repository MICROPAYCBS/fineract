/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.serialization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.scoring.data.ScorecardRequest;
import org.apache.fineract.scoring.data.ScoringAuthorityRuleRequest;
import org.apache.fineract.scoring.data.ScoringLimitPolicyRequest;
import org.junit.jupiter.api.Test;

/** What the scoring requests may hold. In the JSON here ' stands for ". */
class ScoringRequestValidationTest {

    private final FromJsonHelper json = new FromJsonHelper();
    private final ScorecardDataValidator scorecards = new ScorecardDataValidator(this.json);
    private final ScoringAuthorityDataValidator authority = new ScoringAuthorityDataValidator(this.json);
    private final ScoringLimitPolicyDataValidator limits = new ScoringLimitPolicyDataValidator(this.json);

    @Test
    void listedValuesAreAcceptedInAnyCase() {
        final ScorecardRequest card = this.scorecards.validateAndParseScorecard(quoted("{'code':'A','name':'n','type':'application',"
                + "'basePoints':1,'gradeBands':[{'grade':'A','minScore':0,'maxScore':1,'outcome':'approve'}],'rules':[{'ruleType':"
                + "'characteristic','characteristic':'CLIENT_ACTIVE_LOANS','operator':'gt','value':'2','outcome':'refer','reasonCode':'R'},"
                + "{'ruleType':'blacklisted','outcome':'decline','reasonCode':'B'},{'ruleType':'CHARACTERISTIC','characteristic':"
                + "'CLIENT_MONTHLY_INCOME','operator':'missing','outcome':'REFER','reasonCode':'M'}]}"));
        assertEquals("APPLICATION", card.getType());
        assertEquals("APPROVE", card.getGradeBands().get(0).getOutcome());
        assertEquals("CHARACTERISTIC", card.getRules().get(0).getRuleType());
        assertEquals("GT", card.getRules().get(0).getOperator());
        assertEquals("DECLINE", card.getRules().get(1).getOutcome());
        assertEquals("ENFORCED",
                this.scorecards.validateAndParseProductConfig(quoted("{'scorecardCode':'A','mode':'enforced'}")).getMode());
        assertEquals("REFER", this.authority.validateAndParseOverride(quoted("{'toOutcome':'refer','reasonId':1}")).getToOutcome());
        assertEquals("ADVISORY", this.limits.validateAndParse(quoted(policy("'mode':'advisory'"))).getMode());
    }

    @Test
    void anEmptyRequestIsRefused() {
        for (String empty : new String[] { null, "", " " }) {
            assertThrows(InvalidJsonException.class, () -> this.scorecards.validateAndParseScorecard(empty));
            assertThrows(InvalidJsonException.class, () -> this.scorecards.validateAndParseProductConfig(empty));
            assertThrows(InvalidJsonException.class, () -> this.authority.validateAndParseRule(empty));
            assertThrows(InvalidJsonException.class, () -> this.authority.validateAndParseOverride(empty));
            assertThrows(InvalidJsonException.class, () -> this.limits.validateAndParse(empty));
        }
    }

    @Test
    void scorecardMandatoryFields() {
        assertThat(card("'x':1")).containsExactlyInAnyOrder("code", "name", "type", "basePoints");
        assertThat(card("'code':'lower case','name':'n','type':'OTHER','basePoints':1")).containsExactlyInAnyOrder("code", "type");
        assertThat(card(VALID + "'bins':[null],'gradeBands':[null],'rules':[null]")).containsExactlyInAnyOrder("bins[0]", "gradeBands[0]",
                "rules[0]");
        assertThat(card(VALID + "'bins':null,'gradeBands':null,'rules':null")).isEmpty();
    }

    @Test
    void scorecardBins() {
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','lower':1,'upper':2,'points':1")).isEmpty();
        assertThat(bin("'characteristic':'DT:visits.score','points':1")).isEmpty();
        assertThat(bin("'points':1")).containsExactly("bins[0].characteristic");
        assertThat(bin("'characteristic':'NOPE','points':1")).containsExactly("bins[0].characteristic");
        assertThat(bin("'characteristic':'DT:a b.c','points':1")).containsExactly("bins[0].characteristic");
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS'")).containsExactly("bins[0].points");
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'lower':2,'upper':2")).containsExactly("bins[0].lower");
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'missing':true,'lower':2")).containsExactly("bins[0].missing");
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'matchValue':'x','upper':2")).containsExactly("bins[0].matchValue");
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'reasonCode':'A,B'")).containsExactly("bins[0].reasonCode");
    }

    @Test
    void scorecardBands() {
        assertThat(card(VALID + "'gradeBands':[{'grade':'A','minScore':5,'maxScore':1,'expectedPd':2,'outcome':'NO'}]"))
                .containsExactlyInAnyOrder("gradeBands[0].minScore", "gradeBands[0].expectedPd", "gradeBands[0].outcome");
        assertThat(card(VALID + "'gradeBands':[{}]")).containsExactlyInAnyOrder("gradeBands[0].grade", "gradeBands[0].minScore",
                "gradeBands[0].maxScore", "gradeBands[0].outcome");
        assertThat(card(VALID + "'gradeBands':[{'grade':'A,B','minScore':1,'maxScore':1,'outcome':'REFER'}]"))
                .containsExactly("gradeBands[0].grade");
    }

    @Test
    void aRuleThatCouldNeverFireIsRefused() {
        assertThat(rule("CLIENT_CURRENT_DAYS_IN_ARREARS", "GT", "30")).isEmpty();
        assertThat(rule("CLIENT_CURRENT_DAYS_IN_ARREARS", "GT", "thirty")).containsExactly("rules[0].value");
        assertThat(rule("CLIENT_OUTSTANDING_PRINCIPAL", "GTE", "1,000")).containsExactly("rules[0].value");
        assertThat(rule("CLIENT_ACTIVE_LOANS", "EQ", "none")).containsExactly("rules[0].value");
        assertThat(rule("DT:visits.score", "lt", "high")).containsExactly("rules[0].value");
        assertThat(rule("DT:visits.score", "EQ", "high")).isEmpty();
        assertThat(rule("CLIENT_IS_STAFF", "NEQ", "true")).isEmpty();
        assertThat(rule("CLIENT_IS_STAFF", "NEQ", " ")).containsExactly("rules[0].value");
        assertThat(rule("NOPE", "LIKE", "x")).containsExactlyInAnyOrder("rules[0].characteristic", "rules[0].operator");
        assertThat(card(VALID + "'rules':[{'ruleType':'BLACKLISTED','outcome':'APPROVE','reasonCode':'a,b'}]"))
                .containsExactlyInAnyOrder("rules[0].outcome", "rules[0].reasonCode");
    }

    @Test
    void productConfiguration() {
        assertThat(errors(() -> this.scorecards.validateAndParseProductConfig(quoted("{'mode':'SOMETIMES'}"))))
                .containsExactlyInAnyOrder("scorecardCode", "mode");
    }

    @Test
    void authorityRules() {
        final ScoringAuthorityRuleRequest rule = this.authority
                .validateAndParseRule(quoted("{'stageCode':'S','currencyCode':'ugx','grades':['A','B'],'outcomes':['refer']}"));
        assertEquals("APPROVE_LOAN", rule.getTaskPermissionCode());
        assertEquals("UGX", rule.getCurrencyCode());

        assertThat(authority("'taskPermissionCode':'A B','currencyCode':'US','minAmount':5,'maxAmount':1,'minExposure':-1"))
                .containsExactlyInAnyOrder("taskPermissionCode", "stageCode", "currencyCode", "minAmount", "minExposure");
        assertThat(authority("'stageCode':'S','grades':['A,B'],'outcomes':['NO']")).containsExactlyInAnyOrder("grades[0]", "outcomes[0]");
        assertThat(authority("'stageCode':'S','grades':[null]")).contains("grades[0]");
        final String many = "'ABCDEFGHI" + "J','ABCDEFGHI".repeat(9) + "J'";
        assertThat(authority("'stageCode':'S','grades':[" + many + "]")).as("longer than the column").containsExactly("grades");
        assertThat(errors(() -> this.authority.validateAndParseOverride("{}"))).containsExactlyInAnyOrder("toOutcome", "reasonId");
    }

    @Test
    void limitPolicies() {
        final ScoringLimitPolicyRequest policy = this.limits.validateAndParse(quoted(policy("'mode':'OFF'")));
        assertEquals(true, policy.getStaffOnly());
        assertEquals(30, policy.getValidDays());

        assertThat(errors(() -> this.limits.validateAndParse("{}"))).containsExactlyInAnyOrder("code", "name", "scorecardCode",
                "loanProductId", "mode", "bands");
        assertThat(limit("'mode':'OFF','validDays':0,'baseCharacteristic':'NOPE','roundingUnit':-1")).containsExactlyInAnyOrder("validDays",
                "baseCharacteristic", "roundingUnit");
        final String policyWithBands = policy("'mode':'OFF','bands':[null,{'grade':'A','maxAmount':1,'multiplier':2},{'grade':'a'}]");
        assertThat(
                errors(() -> this.limits.validateAndParse(quoted(policyWithBands.replace("'bands':[{'grade':'A','maxAmount':5}],", "")))))
                .containsExactlyInAnyOrder("bands[0]", "bands[1].multiplier", "bands[2].grade", "bands[2].maxAmount");
    }

    // ---- requests

    private static final String VALID = "'code':'A','name':'n','type':'APPLICATION','basePoints':1,";

    private static String policy(final String rest) {
        return "{'code':'P','name':'n','scorecardCode':'A','loanProductId':5,'bands':[{'grade':'A','maxAmount':5}]," + rest + "}";
    }

    private List<String> limit(final String rest) {
        return errors(() -> this.limits.validateAndParse(quoted(policy(rest))));
    }

    private List<String> authority(final String fields) {
        return errors(() -> this.authority.validateAndParseRule(quoted("{" + fields + "}")));
    }

    private List<String> card(final String fields) {
        return errors(() -> this.scorecards.validateAndParseScorecard(quoted("{" + fields + "}")));
    }

    private List<String> bin(final String fields) {
        return card(VALID + "'bins':[{" + fields + "}]");
    }

    private List<String> rule(final String characteristic, final String operator, final String value) {
        return card(VALID + "'rules':[{'ruleType':'CHARACTERISTIC','characteristic':'" + characteristic + "','operator':'" + operator
                + "','value':'" + value + "','outcome':'DECLINE','reasonCode':'R'}]");
    }

    private static List<String> errors(final Runnable request) {
        try {
            request.run();
            return List.of();
        } catch (final PlatformApiDataValidationException e) {
            return e.getErrors().stream().map(ApiParameterError::getParameterName).distinct().toList();
        }
    }

    private static String quoted(final String json) {
        return json.replace('\'', '"');
    }

    @Test
    void aBinIsEitherMissingOrAValueOrARange() {
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'missing':true")).isEmpty();
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'missing':true,'upper':2")).containsExactly("bins[0].missing");
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'missing':true,'matchValue':'x'"))
                .containsExactly("bins[0].missing");
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'matchValue':'x','lower':2")).containsExactly("bins[0].matchValue");
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'matchValue':'x'")).isEmpty();
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'lower':2")).isEmpty();
        assertThat(bin("'characteristic':'CLIENT_AGE_YEARS','points':1,'upper':2")).isEmpty();
    }
}
