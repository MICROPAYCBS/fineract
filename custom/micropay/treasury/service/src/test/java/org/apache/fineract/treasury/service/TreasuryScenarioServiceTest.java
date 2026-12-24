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
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasuryScenarioData;
import org.apache.fineract.treasury.domain.TreasuryScenario;
import org.apache.fineract.treasury.domain.TreasuryScenarioRepository;
import org.apache.fineract.treasury.domain.TreasuryScenarioShock;
import org.apache.fineract.treasury.domain.TreasuryScenarioShockRepository;
import org.apache.fineract.treasury.limits.LimitFixtures;
import org.apache.fineract.treasury.serialization.TreasuryStressDataValidator;
import org.apache.fineract.treasury.stress.Shock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;

/** Stress scenarios: one draft per code, a new version supersedes the active one, and copies keep every shock. */
class TreasuryScenarioServiceTest {

    private static final String RUN = """
            {"code": "run", "name": "Deposit run", "scenarioType": "IDIOSYNCRATIC", "severity": "Severe", "description": "First",
             "effectiveDate": "2026-10-01", "shocks": [
             {"type": "ADD_OUTFLOW_PCT_OF_BALANCE", "label": "Run", "source": "SAVINGS", "lineCode": "demand", "productId": 7,
              "bucketCode": "d8", "side": "OUTFLOW", "factor": 20},
             {"type": "HAIRCUT_LIQUID_ASSET", "label": "Bonds", "assetClass": "GOVT_BOND", "factor": 15},
             {"type": "FREEZE_LINE", "label": "Repo", "fundingSourceType": "REPO_BOU"}]}""";

    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryScenarioRepository scenarios = mock(TreasuryScenarioRepository.class);
    private final TreasuryScenarioShockRepository shocks = mock(TreasuryScenarioShockRepository.class);
    private final TreasuryScenarioService service = new TreasuryScenarioService(new TreasuryStressDataValidator(new FromJsonHelper()),
            this.actor, this.scenarios, this.shocks);

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        when(this.actor.userId(any())).thenReturn(7L);
        final List<TreasuryScenario> stored = StoredEntities.keep(this.scenarios);
        when(this.scenarios.findByCodeOrderByVersionAsc(anyString()))
                .thenAnswer(call -> stored.stream().filter(s -> s.getCode().equals(call.getArgument(0))).toList());
        when(this.scenarios.findByCodeAndStatus(anyString(), any())).thenAnswer(call -> stored.stream()
                .filter(s -> s.getCode().equals(call.getArgument(0)) && s.getStatus() == call.getArgument(1)).toList());
        when(this.scenarios.findByStatusOrderByCodeAsc(any()))
                .thenAnswer(call -> stored.stream().filter(s -> s.getStatus() == call.getArgument(0)).toList());
        when(this.scenarios.findAllByOrderByCodeAscVersionAsc()).thenReturn(stored);
        final List<TreasuryScenarioShock> storedShocks = StoredEntities.keep(this.shocks);
        when(this.shocks.findByScenarioIdOrderBySequenceNumberAsc(any()))
                .thenAnswer(call -> storedShocks.stream().filter(s -> s.getScenarioId().equals(call.getArgument(0))).toList());
        doAnswer(call -> storedShocks.removeIf(s -> s.getScenarioId().equals(call.getArgument(0)))).when(this.shocks)
                .deleteByScenarioId(any());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aNewVersionCopiedFromTheActiveOneReplacesIt() {
        final Long first = create(RUN);
        assertRefused("scenario.draft.exists", () -> create(RUN));
        final CommandProcessingResult activated = this.service.activate(first, JsonCommand.from("{}"));
        assertThat(activated.getChanges()).containsEntry("status", "ACTIVE").doesNotContainKey("supersededVersion");

        final CommandProcessingResult copy = this.service.create(JsonCommand.from("{\"copyFromId\": 1, \"severity\": \"Extreme\"}"));
        assertThat(copy.getChanges()).containsEntry("code", "RUN").containsEntry("version", 2).containsEntry("shocks", 3)
                .containsEntry("copiedFrom", "RUN v1");
        final Long second = copy.getResourceId();
        final TreasuryScenarioData data = this.service.retrieveOne(second);
        assertThat(data.name()).isEqualTo("Deposit run");
        assertThat(data.severity()).isEqualTo("Extreme");
        assertThat(data.description()).isEqualTo("First");
        assertThat(data.effectiveDate()).isEqualTo("2026-10-01");
        assertThat(this.service.shocks(second)).as("every field of every shock").isEqualTo(this.service.shocks(first));
        assertThat(data.shocks().getFirst().lineCode()).isEqualTo("DEMAND");

        assertThat(this.service.activate(second, JsonCommand.from("{}")).getChanges()).containsEntry("supersededVersion", 1);
        assertThat(this.service.active()).extracting(TreasuryScenario::getId).containsExactly(second);
        assertThat(this.service.retrieveAll()).extracting(TreasuryScenarioData::status).containsExactly("SUPERSEDED", "ACTIVE");
    }

    @Test
    void aCopyUnderANewCodeWithItsOwnShocks() {
        create(RUN);
        final Long other = create("""
                {"copyFromId": 1, "code": "MARKET", "name": "Market", "scenarioType": "MARKET_WIDE", "effectiveDate": "2026-10-02",
                 "description": null, "shocks": [{"type": "MULTIPLY", "label": "Half", "source": "LOANS", "factor": 50}]}""");
        final TreasuryScenarioData data = this.service.retrieveOne(other);
        assertThat(data.version()).isEqualTo(1);
        assertThat(data.scenarioType()).isEqualTo("MARKET_WIDE");
        assertThat(data.effectiveDate()).isEqualTo("2026-10-02");
        assertThat(data.description()).as("cleared").isNull();
        assertThat(this.service.shocks(other)).extracting(Shock::label).containsExactly("Half");
    }

    @Test
    void aDraftChangesOnlyInWhatIsSent() {
        final Long id = create(RUN);
        this.service.update(id, JsonCommand.from("{\"severity\": \"Mild\"}"));
        assertThat(this.service.retrieveOne(id).shocks()).hasSize(3);
        final CommandProcessingResult result = this.service.update(id, JsonCommand.from("""
                {"name": "Renamed", "scenarioType": "COMBINED", "effectiveDate": "2026-10-03", "description": "Second",
                 "shocks": [{"type": "REMOVE_ROLLOVER", "label": "No rollover", "source": "DEALS"}]}"""));
        assertThat(result.getChanges()).containsOnlyKeys("name", "scenarioType", "effectiveDate", "description", "shocks");
        final TreasuryScenarioData data = this.service.retrieveOne(id);
        assertThat(data.severity()).isEqualTo("Mild");
        assertThat(data.name()).isEqualTo("Renamed");
        assertThat(data.shocks()).extracting(TreasuryScenarioData.Shock::side).as("the default").containsExactly("BOTH");
    }

    @Test
    void onlyADraftIsChangedActivatedOrDeleted() {
        final Long id = create(RUN);
        this.service.activate(id, JsonCommand.from("{}"));
        assertRefused("scenario.not.draft", () -> this.service.update(id, JsonCommand.from("{\"name\": \"X\"}")));
        assertRefused("scenario.not.draft", () -> this.service.activate(id, JsonCommand.from("{}")));
        assertRefused("scenario.not.draft", () -> this.service.delete(id, JsonCommand.from("{}")));
        this.service.deactivate(id, JsonCommand.from("{}"));
        assertThat(this.service.active()).isEmpty();
        assertRefused("scenario.not.active", () -> this.service.deactivate(id, JsonCommand.from("{}")));
        assertRefused("scenario.not.found", () -> this.service.find(99L));
    }

    @Test
    void aScenarioIsNotActivatedBeforeItsDate() {
        final Long id = create(RUN);
        this.service.update(id, JsonCommand.from("{\"effectiveDate\": \"" + LimitFixtures.AS_OF.plusDays(1) + "\"}"));
        assertRefused("scenario.effective.date.in.future", () -> this.service.activate(id, JsonCommand.from("{}")));
        this.service.update(id, JsonCommand.from("{\"effectiveDate\": \"" + LimitFixtures.AS_OF + "\"}"));
        this.service.activate(id, JsonCommand.from("{}"));
        assertThat(this.service.retrieveOne(id).activatedOnDate()).isEqualTo(LimitFixtures.AS_OF);
    }

    @Test
    void aDeletedDraftTakesItsShocksFirst() {
        final Long id = create(RUN);
        this.service.delete(id, JsonCommand.from("{}"));
        final InOrder order = inOrder(this.shocks, this.scenarios);
        order.verify(this.shocks).deleteByScenarioId(id);
        order.verify(this.shocks).flush();
        order.verify(this.scenarios).delete(any());
        assertThat(this.service.retrieveAll()).isEmpty();
    }

    private Long create(final String json) {
        return this.service.create(JsonCommand.from(json)).getResourceId();
    }
}
