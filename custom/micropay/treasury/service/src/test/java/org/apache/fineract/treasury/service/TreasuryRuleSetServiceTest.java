/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.apache.fineract.treasury.service.StoredEntities.assertRefused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.stream.Stream;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryRuleSetData;
import org.apache.fineract.treasury.domain.TreasuryAssetClassRule;
import org.apache.fineract.treasury.domain.TreasuryAssetClassRuleRepository;
import org.apache.fineract.treasury.domain.TreasuryBucket;
import org.apache.fineract.treasury.domain.TreasuryBucketRepository;
import org.apache.fineract.treasury.domain.TreasuryRatioComponent;
import org.apache.fineract.treasury.domain.TreasuryRatioComponentRepository;
import org.apache.fineract.treasury.domain.TreasuryRatioDefinition;
import org.apache.fineract.treasury.domain.TreasuryRatioDefinitionRepository;
import org.apache.fineract.treasury.domain.TreasuryRuleSet;
import org.apache.fineract.treasury.domain.TreasuryRuleSetRepository;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.serialization.TreasuryLiquidityDataValidator;
import org.apache.fineract.treasury.setup.TreasuryRuleSetActivationHook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

/** A rule set's ratios and asset classes: saved, copied to a new version, replaced in a draft, and checked together. */
class TreasuryRuleSetServiceTest {

    private static final long MAKER = 5L;
    private static final long CHECKER = 6L;
    private static final String BONDS = """
            {"code": "bonds", "label": "Bonds", "instrumentKinds": ["GOVERNMENT_BOND"], "dealTypeIds": [12, 13],
             "classifications": ["FVOCI", "FVTPL"], "maxMaturityDays": 91, "haircut": 10}""";
    private static final String RULES = """
            {"code": "RULES", "name": "Rules", "effectiveDate": "2026-10-01", "description": "First", "returnFrequency": "WEEKLY",
             "buckets": [{"code": "ON", "label": "Overnight", "fromDay": 0, "toDay": 1}, {"code": "REST", "label": "Rest", "fromDay": 2}],
             "assetClasses": [%s, {"code": "CASH", "label": "Cash", "accountTypes": ["VAULT", "BANK"], "liquid": false}],
             "ratios": [{"code": "LAR", "name": "Liquid assets", "direction": "MIN", "limit": 20, "warning": 25, "inReturn": true,
              "numeratorLabel": "Assets", "denominatorLabel": "Deposits", "description": "Reg 4", "components": [
              {"part": "NUMERATOR", "type": "ASSET_CLASS", "label": "Bonds", "assetClass": "BONDS", "weight": 85},
              {"part": "NUMERATOR", "type": "LADDER_METRIC", "label": "Net", "ladderMetric": "NET_OUTFLOWS", "metricDays": 30},
              {"part": "DENOMINATOR", "type": "GL_ACCOUNT", "label": "Deposits", "glCodeFrom": "2100", "glCodeTo": "2199"},
              {"part": "DENOMINATOR", "type": "GL_ACCOUNT", "label": "Less", "glCodePrefix": "23", "sign": -1}]}]}""".formatted(BONDS);

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryRuleSetRepository ruleSets = mock(TreasuryRuleSetRepository.class);
    private final TreasuryBucketRepository buckets = mock(TreasuryBucketRepository.class);
    private final TreasuryRatioDefinitionRepository ratios = mock(TreasuryRatioDefinitionRepository.class);
    private final TreasuryRatioComponentRepository components = mock(TreasuryRatioComponentRepository.class);
    private final TreasuryAssetClassRuleRepository assetClasses = mock(TreasuryAssetClassRuleRepository.class);
    private final TreasuryRuleSetActivationHook hook = mock(TreasuryRuleSetActivationHook.class);
    @SuppressWarnings("unchecked")
    private final ObjectProvider<TreasuryRuleSetActivationHook> hooks = mock(ObjectProvider.class);
    private final TreasuryRuleSetService service = new TreasuryRuleSetService(new TreasuryLiquidityDataValidator(new FromJsonHelper()),
            this.actor, this.ruleSets, this.buckets, this.ratios, this.components, this.assetClasses, this.hooks);
    private List<TreasuryRatioComponent> storedComponents;

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        when(this.actor.userId(any())).thenReturn(MAKER);
        when(this.hooks.orderedStream()).thenAnswer(call -> Stream.of(this.hook));
        final List<TreasuryRuleSet> sets = StoredEntities.keep(this.ruleSets);
        when(this.ruleSets.findAllByOrderByCodeAscVersionAsc()).thenReturn(sets);
        when(this.ruleSets.findByCodeOrderByVersionAsc(anyString()))
                .thenAnswer(call -> sets.stream().filter(s -> s.getCode().equals(call.getArgument(0))).toList());
        when(this.ruleSets.findByCodeAndStatus(anyString(), any())).thenAnswer(call -> sets.stream()
                .filter(s -> s.getCode().equals(call.getArgument(0)) && s.getStatus() == call.getArgument(1)).toList());
        when(this.ruleSets.findByDefaultSetTrue()).thenAnswer(call -> sets.stream().filter(TreasuryRuleSet::isDefaultSet).toList());
        when(this.ruleSets.findFirstByDefaultSetTrueAndStatus(any()))
                .thenAnswer(call -> sets.stream().filter(s -> s.isDefaultSet() && s.getStatus() == call.getArgument(0)).findFirst());
        final List<TreasuryBucket> storedBuckets = StoredEntities.keep(this.buckets);
        when(this.buckets.findByRuleSetIdOrderBySequenceNumberAsc(any()))
                .thenAnswer(call -> storedBuckets.stream().filter(b -> b.getRuleSetId().equals(call.getArgument(0))).toList());
        doAnswer(call -> storedBuckets.removeIf(b -> b.getRuleSetId().equals(call.getArgument(0)))).when(this.buckets)
                .deleteByRuleSetId(any());
        final List<TreasuryRatioDefinition> storedRatios = StoredEntities.keep(this.ratios);
        when(this.ratios.findByRuleSetIdOrderBySequenceNumberAsc(any()))
                .thenAnswer(call -> storedRatios.stream().filter(r -> r.getRuleSetId().equals(call.getArgument(0))).toList());
        doAnswer(call -> storedRatios.removeIf(r -> r.getRuleSetId().equals(call.getArgument(0)))).when(this.ratios)
                .deleteByRuleSetId(any());
        this.storedComponents = StoredEntities.keep(this.components);
        when(this.components.findByRatioIdOrderByPartAscSequenceNumberAsc(any()))
                .thenAnswer(call -> this.storedComponents.stream().filter(c -> c.getRatioId().equals(call.getArgument(0))).toList());
        doAnswer(call -> this.storedComponents.removeIf(c -> c.getRatioId().equals(call.getArgument(0)))).when(this.components)
                .deleteByRatioId(any());
        final List<TreasuryAssetClassRule> storedClasses = StoredEntities.keep(this.assetClasses);
        when(this.assetClasses.findByRuleSetIdOrderByIdAsc(any()))
                .thenAnswer(call -> storedClasses.stream().filter(a -> a.getRuleSetId().equals(call.getArgument(0))).toList());
        doAnswer(call -> storedClasses.removeIf(a -> a.getRuleSetId().equals(call.getArgument(0)))).when(this.assetClasses)
                .deleteByRuleSetId(any());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void everythingSentIsReadBack() {
        final TreasuryRuleSetData data = this.service.retrieveOne(create(RULES));
        assertThat(data.status()).isEqualTo("DRAFT");
        assertThat(data.returnFrequency()).isEqualTo("WEEKLY");
        assertThat(data.buckets()).hasSize(2);
        final TreasuryRuleSetData.AssetClassData bonds = data.assetClasses().getFirst();
        assertThat(bonds.code()).isEqualTo("BONDS");
        assertThat(bonds.dealTypeIds()).containsExactly(12L, 13L);
        assertThat(bonds.classifications()).containsExactly("FVOCI", "FVTPL");
        assertThat(bonds.maxMaturityDays()).isEqualTo(91);
        assertThat(bonds.haircut()).isEqualByComparingTo("10");
        assertThat(data.assetClasses().get(1).accountTypes()).containsExactly("VAULT", "BANK");
        assertThat(data.assetClasses().get(1).liquid()).isFalse();
        final TreasuryRuleSetData.RatioData ratio = data.ratios().getFirst();
        assertThat(ratio.limit()).isEqualByComparingTo("20");
        assertThat(ratio.inReturn()).isTrue();
        assertThat(ratio.components()).extracting(TreasuryRuleSetData.ComponentData::type).containsExactly("ASSET_CLASS", "LADDER_METRIC",
                "GL_ACCOUNT", "GL_ACCOUNT");
        assertThat(ratio.components().getFirst().weight()).isEqualByComparingTo("85");
        assertThat(ratio.components().get(3).sign()).isEqualTo(-1);
        assertThat(this.service.retrieveAll()).containsExactly(data);
    }

    @Test
    void aCopyHasEverythingOfItsSource() {
        final TreasuryRuleSetData source = this.service.retrieveOne(create(RULES));
        final CommandProcessingResult result = this.service.create(
                JsonCommand.from("{\"code\": \"OTHER\", \"name\": \"Copy\", \"effectiveDate\": \"2026-10-05\", \"copyFromId\": 1}"));
        assertThat(result.getChanges()).containsEntry("copiedFrom", "RULES v1").containsEntry("version", 1);
        final TreasuryRuleSetData copy = this.service.retrieveOne(result.getResourceId());
        assertThat(copy.description()).isEqualTo("First");
        assertThat(copy.returnFrequency()).isEqualTo("WEEKLY");
        assertThat(copy.buckets()).isEqualTo(source.buckets());
        assertThat(copy.ratios()).isEqualTo(source.ratios());
        assertThat(copy.assetClasses()).isEqualTo(source.assetClasses());
    }

    @Test
    void whatIsSentWithACopyReplacesThatPart() {
        create(RULES);
        final Long id = create("""
                {"code": "OTHER", "name": "Copy", "effectiveDate": "2026-10-05", "copyFromId": 1, "description": "Mine",
                 "returnFrequency": "MONTHLY", "ratios": [], "buckets": [{"code": "ALL", "label": "All", "fromDay": 0}]}""");
        final TreasuryRuleSetData copy = this.service.retrieveOne(id);
        assertThat(copy.description()).isEqualTo("Mine");
        assertThat(copy.returnFrequency()).isEqualTo("MONTHLY");
        assertThat(copy.ratios()).isEmpty();
        assertThat(copy.buckets()).extracting(TreasuryRuleSetData.BucketData::code).containsExactly("ALL");
        assertThat(copy.assetClasses()).hasSize(2);
        assertRefused("rule.set.not.found",
                () -> create("{\"code\": \"X\", \"name\": \"X\", \"effectiveDate\": \"2026-10-05\", \"copyFromId\": 99}"));
    }

    @Test
    void aDraftIsReplacedPartByPart() {
        final Long id = create(RULES);
        final CommandProcessingResult result = this.service.update(id, JsonCommand.from("""
                {"name": "Renamed", "effectiveDate": "2026-10-02", "description": "Second", "returnFrequency": "DAILY",
                 "buckets": [{"code": "ALL", "label": "All", "fromDay": 0}], "assetClasses": [%s],
                 "ratios": [{"code": "R2", "name": "Two", "direction": "MAX", "limit": 50, "components": [
                  {"part": "NUMERATOR", "type": "ASSET_CLASS", "label": "Bonds", "assetClass": "BONDS"},
                  {"part": "DENOMINATOR", "type": "GL_ACCOUNT", "label": "GL", "glAccountId": 88}]}]}""".formatted(BONDS)));
        assertThat(result.getChanges()).containsEntry("buckets", 1).containsEntry("ratios", 1).containsEntry("assetClasses", 1)
                .containsEntry("returnFrequency", "DAILY");
        final TreasuryRuleSetData data = this.service.retrieveOne(id);
        assertThat(data.name()).isEqualTo("Renamed");
        assertThat(data.ratios()).extracting(TreasuryRuleSetData.RatioData::code).containsExactly("R2");
        assertThat(this.storedComponents).as("the old ratio's components are gone").hasSize(2);
        this.service.update(id, JsonCommand.from("{\"returnFrequency\": null}"));
        assertThat(this.service.retrieveOne(id).returnFrequency()).isNull();
        assertRefused("rule.set.default.not.draft", () -> this.service.update(id, JsonCommand.from("{\"isDefault\": true}")));
    }

    @Test
    void aRatioMayOnlyUseAssetClassesOfItsRuleSet() {
        assertRefused("rule.set.asset.class.unknown", () -> create(RULES.replace("\"code\": \"bonds\"", "\"code\": \"bills\"")));
    }

    @Test
    void removingAnAssetClassARatioUsesIsRefused() {
        final Long id = create(RULES);
        assertRefused("rule.set.asset.class.unknown", () -> this.service.update(id, JsonCommand.from("{\"assetClasses\": []}")));
    }

    @Test
    void activationChecksTheDateTheBucketsAndTheRatios() {
        final Long id = create(RULES);
        when(this.actor.userId(any())).thenReturn(CHECKER);
        final TreasuryRuleSet set = this.service.find(id);
        set.setEffectiveDate(LimitFixtures.AS_OF.plusDays(1));
        assertRefused("rule.set.effective.date.in.future", () -> this.service.activate(id, JsonCommand.from("{}")));
        set.setEffectiveDate(LimitFixtures.AS_OF);
        this.storedComponents.removeIf(c -> "Deposits".equals(c.getLabel()) || "Less".equals(c.getLabel()));
        assertRefused("rule.set.ratio.incomplete", () -> this.service.activate(id, JsonCommand.from("{}")));
        this.buckets.deleteByRuleSetId(id);
        assertRefused("rule.set.no.buckets", () -> this.service.activate(id, JsonCommand.from("{}")));
        assertThat(this.service.retrieveOne(id).status()).isEqualTo("DRAFT");
    }

    @Test
    void theDefaultMovesAndIsOnlyEverActive() {
        assertRefused("rule.set.no.default", () -> this.service.defaultRuleSet());
        final Long first = create(RULES);
        final Long second = create(RULES.replace("\"code\": \"RULES\"", "\"code\": \"SECOND\""));
        assertRefused("rule.set.default.not.draft", () -> this.service.makeDefault(first));
        when(this.actor.userId(any())).thenReturn(CHECKER);
        this.service.activate(first, JsonCommand.from("{}"));
        verify(this.hook).activated(first, "RULES");
        assertThat(this.service.retrieveOne(first).isDefault()).as("not by itself").isFalse();
        this.service.activate(second, JsonCommand.from("{}"));
        this.service.makeDefault(first);
        this.service.makeDefault(second);
        assertThat(this.service.defaultRuleSet().getId()).isEqualTo(second);
        assertThat(this.service.retrieveOne(first).isDefault()).isFalse();
    }

    @Test
    void whoLastEditedADraftCannotActivateIt() {
        final Long id = create(RULES);
        when(this.actor.userId(any())).thenReturn(CHECKER);
        this.service.update(id, JsonCommand.from("{\"name\": \"Edited\"}"));
        assertRefused("rule.set.same.user", () -> this.service.activate(id, JsonCommand.from("{}")));
    }

    @Test
    void aDeletedDraftLeavesNothing() {
        final Long id = create(RULES);
        this.service.delete(id, JsonCommand.from("{}"));
        assertThat(this.service.retrieveAll()).isEmpty();
        assertThat(this.storedComponents).isEmpty();
        assertThat(this.service.ratios(id)).isEmpty();
        assertThat(this.service.assetClasses(id)).isEmpty();
        assertThat(this.service.buckets(id)).isEmpty();
    }

    private Long create(final String json) {
        return this.service.create(JsonCommand.from(json)).getResourceId();
    }
}
