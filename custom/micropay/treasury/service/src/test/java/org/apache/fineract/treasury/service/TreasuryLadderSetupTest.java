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

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.domain.TreasuryAssumption;
import org.apache.fineract.treasury.domain.TreasuryAssumptionRepository;
import org.apache.fineract.treasury.domain.TreasuryAssumptionSet;
import org.apache.fineract.treasury.domain.TreasuryAssumptionSetRepository;
import org.apache.fineract.treasury.domain.TreasuryLadderItem;
import org.apache.fineract.treasury.domain.TreasuryLadderItemRepository;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.liquidity.ConfigStatus;
import org.apache.fineract.treasury.liquidity.FixedLadderSource;
import org.apache.fineract.treasury.serialization.TreasuryLiquidityDataValidator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Fixed cash flows and assumption sets, from the request to what is stored. */
class TreasuryLadderSetupTest {

    private static final String SALARIES = "'name':'Salaries','direction':'outflow','amount':500,'currencyCode':'ugx','activeFrom':'2026-01-01'";

    private final TreasuryLiquidityDataValidator validator = new TreasuryLiquidityDataValidator(new FromJsonHelper());
    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final TreasuryReferenceDataLookup lookup = mock(TreasuryReferenceDataLookup.class);
    private final TreasuryLadderItemRepository items = mock(TreasuryLadderItemRepository.class);
    private final TreasuryAssumptionSetRepository sets = mock(TreasuryAssumptionSetRepository.class);
    private final TreasuryAssumptionRepository rows = mock(TreasuryAssumptionRepository.class);
    private final TreasuryLadderItemService itemService = new TreasuryLadderItemService(this.validator, this.actor, this.items,
            this.lookup);
    private final TreasuryAssumptionSetService setService = new TreasuryAssumptionSetService(this.validator, this.actor, this.sets,
            this.rows);
    private final List<TreasuryAssumptionSet> storedSets = new ArrayList<>();
    private final List<TreasuryAssumption> storedRows = new ArrayList<>();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 15))));
        when(this.actor.userId(any())).thenReturn(5L);
        when(this.lookup.isOrganisationCurrency("UGX")).thenReturn(true);
        when(this.lookup.officeExists(1L)).thenReturn(true);
        when(this.items.saveAndFlush(any())).thenAnswer(call -> {
            final TreasuryLadderItem item = call.getArgument(0);
            item.setId(3L);
            when(this.items.findById(3L)).thenReturn(Optional.of(item));
            when(this.items.findAllByOrderByIdAsc()).thenReturn(List.of(item));
            return item;
        });
        when(this.sets.saveAndFlush(any())).thenAnswer(call -> {
            final TreasuryAssumptionSet set = call.getArgument(0);
            if (set.getId() == null) {
                set.setId(this.storedSets.size() + 1L);
                this.storedSets.add(set);
            }
            return set;
        });
        when(this.sets.findById(anyLong()))
                .thenAnswer(call -> this.storedSets.stream().filter(s -> s.getId().equals(call.getArgument(0))).findFirst());
        when(this.sets.findAllByOrderByCodeAscVersionAsc()).thenReturn(this.storedSets);
        when(this.sets.findByCodeOrderByVersionAsc(anyString())).thenReturn(this.storedSets);
        when(this.sets.findByCodeAndStatus(anyString(), any()))
                .thenAnswer(call -> this.storedSets.stream().filter(s -> s.getStatus() == call.getArgument(1)).toList());
        when(this.rows.save(any())).thenAnswer(call -> {
            this.storedRows.add(call.getArgument(0));
            return call.getArgument(0);
        });
        when(this.rows.findByAssumptionSetIdOrderByIdAsc(anyLong()))
                .thenAnswer(call -> this.storedRows.stream().filter(r -> r.getAssumptionSetId().equals(call.getArgument(0))).toList());
        doAnswer(call -> this.storedRows.removeIf(r -> r.getAssumptionSetId().equals(call.getArgument(0)))).when(this.rows)
                .deleteByAssumptionSetId(anyLong());
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aMonthlyItemCanBecomeAOneOff() {
        assertEquals(3L, this.itemService.create(command("{" + SALARIES + ",'dayOfMonth':31,'officeId':1}")).getResourceId());
        assertThat(this.itemService.retrieveOne(3L)).extracting("name", "currencyCode", "dayOfMonth", "officeId", "createdBy")
                .containsExactly("Salaries", "UGX", 31, 1L, 5L);
        final TreasuryLadderItem item = this.items.findById(3L).orElseThrow();
        assertEquals(List.of(LocalDate.of(2026, 1, 31), LocalDate.of(2026, 2, 28), LocalDate.of(2026, 3, 31)),
                FixedLadderSource.dates(item, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 3, 31)), "the last day of a short month");

        assertThat(this.itemService
                .update(3L,
                        command("{'name':'Bonus','direction':'INFLOW','amount':7,'currencyCode':'UGX','officeId':null,'dayOfMonth':null,"
                                + "'oneOffDate':'24/12/2026','activeFrom':'01/12/2026','activeTo':'31/12/2026','dateFormat':'dd/MM/yyyy'}"))
                .getChanges()).containsKeys("name", "direction", "amount", "oneOffDate", "activeTo");
        assertThat(this.itemService.retrieveAll()).hasSize(1).first().extracting("name", "dayOfMonth", "oneOffDate", "officeId")
                .containsExactly("Bonus", null, LocalDate.of(2026, 12, 24), null);
        final LocalDate year = LocalDate.of(2026, 1, 1);
        assertThat(FixedLadderSource.dates(item, year, year.plusYears(1))).containsExactly(LocalDate.of(2026, 12, 24));
        assertThat(FixedLadderSource.dates(item, LocalDate.of(2026, 12, 25), year.plusYears(1))).isEmpty();
        assertThat(FixedLadderSource.dates(item, year, LocalDate.of(2026, 12, 2))).isEmpty();
        assertThat(FixedLadderSource.dates(item, year.plusYears(1), year.plusYears(2))).as("no longer active").isEmpty();
        this.itemService.delete(3L, command("{}"));
        verify(this.items).delete(item);
    }

    @Test
    void anItemThatMakesNoSenseIsRefused() {
        this.itemService.create(command("{" + SALARIES + ",'dayOfMonth':25}"));
        assertRule("ladder.item.schedule.invalid", () -> this.itemService.update(3L, command("{'oneOffDate':'2026-12-24'}")));
        assertRule("ladder.item.schedule.invalid", () -> this.itemService.update(3L, command("{'oneOffDate':null,'dayOfMonth':null}")));
        this.itemService.update(3L, command("{'dayOfMonth':25,'activeTo':'2026-12-31'}"));
        assertRule("ladder.item.window.invalid", () -> this.itemService.update(3L, command("{'activeFrom':'2027-01-01'}")));
        this.itemService.update(3L, command("{'activeFrom':'2026-01-01'}"));
        assertRule("ladder.item.currency.invalid", () -> this.itemService.update(3L, command("{'currencyCode':'EUR'}")));
        this.itemService.update(3L, command("{'currencyCode':'UGX'}"));
        assertRule("ladder.item.office.not.found", () -> this.itemService.update(3L, command("{'officeId':9}")));
        for (final String never : List.of("2025-12-31", "2027-01-01")) {
            assertRule("ladder.item.one.off.date.outside.window",
                    () -> this.itemService.create(command("{" + SALARIES + ",'activeTo':'2026-12-31','oneOffDate':'" + never + "'}")));
        }
        assertRule("ladder.item.not.found", () -> this.itemService.retrieveOne(9L));

        assertThat(itemFaults("{}")).containsExactlyInAnyOrder("name", "direction", "amount", "currencyCode", "activeFrom", "oneOffDate");
        assertThat(itemFaults("{" + SALARIES + ",'oneOffDate':'2026-12-24','dayOfMonth':3}")).containsExactly("oneOffDate");
        assertThat(itemFaults("{'name':'S','direction':'X','amount':'x','currencyCode':'U','activeFrom':'x','activeTo':'2026-01-01',"
                + "'dayOfMonth':1.5,'oneOffDate':'2026-12-24','officeId':0}"))
                .containsExactlyInAnyOrder("direction", "amount", "currencyCode", "activeFrom", "dayOfMonth", "officeId");
        assertThat(itemFaults("{" + SALARIES.replace("500", "10000000000000") + ",'dayOfMonth':32,'activeTo':'2025-01-01'}"))
                .as("more than the column holds").containsExactlyInAnyOrder("amount", "dayOfMonth", "activeTo");
        assertThrows(InvalidJsonException.class, () -> this.itemService.create(command(" ")));
        assertThrows(InvalidJsonException.class, () -> this.itemService.create(command("[]")));
    }

    @Test
    void anAssumptionSetGoesFromDraftToActive() {
        final Long first = this.setService
                .create(command("{'code':'std','name':'Standard','effectiveDate':'2026-12-01','description':'d','assumptions':["
                        + row("RUN_OFF", "SAVINGS", "'bucketCode':'on','rate':40") + "]}"))
                .getResourceId();
        assertThat(this.setService.retrieveOne(first)).extracting("code", "version").containsExactly("STD", 1);
        assertRule("assumption.set.draft.exists",
                () -> this.setService.create(command("{'code':'STD','name':'S','effectiveDate':'2026-12-01'}")));
        this.setService.update(first, command("{'name':'New','effectiveDate':'2026-12-20','description':null,'assumptions':["
                + row("CORE_SHARE", "SAVINGS", "'productId':4,'rate':60") + "]}"));
        final TreasuryAssumptionSet set = this.storedSets.get(0);
        assertEquals("New", set.getName());
        assertNull(set.getDescription());
        assertThat(this.setService.assumptions(first).rows(org.apache.fineract.treasury.liquidity.AssumptionType.CORE_SHARE,
                org.apache.fineract.treasury.liquidity.LadderSourceCode.SAVINGS, 4L)).hasSize(1);
        assertThat(this.storedRows).hasSize(1);

        assertRule("assumption.set.same.user", () -> this.setService.activate(first, command("{}")));
        when(this.actor.userId(any())).thenReturn(6L);
        assertRule("assumption.set.effective.date.in.future", () -> this.setService.activate(first, command("{}")));
        when(this.actor.userId(any())).thenReturn(5L);
        this.setService.update(first, command("{'effectiveDate':'2026-12-15'}"));
        when(this.actor.userId(any())).thenReturn(6L);
        this.setService.activate(first, command("{'note':'ok'}"));
        assertEquals(ConfigStatus.ACTIVE, set.getStatus());

        final Long second = this.setService.create(command("{'code':'STD','name':'S','effectiveDate':'2026-12-01'}")).getResourceId();
        assertEquals(2, this.storedSets.get(1).getVersion());
        when(this.actor.userId(any())).thenReturn(7L);
        assertThat(this.setService.activate(second, command("{}")).getChanges()).containsEntry("supersededVersion", 1);
        assertEquals(ConfigStatus.SUPERSEDED, set.getStatus());
        when(this.sets.findByStatusOrderByActivatedOnDateDescIdDesc(ConfigStatus.ACTIVE)).thenReturn(List.of(this.storedSets.get(1)));
        assertEquals(second, this.setService.activeSet().orElseThrow().getId());
        assertThat(this.setService.retrieveAll()).hasSize(2);
        assertRule("assumption.set.not.draft", () -> this.setService.delete(second, command("{}")));
        assertRule("assumption.set.not.found", () -> this.setService.retrieveOne(9L));

        final Long third = this.setService.create(command("{'code':'STD','name':'S','effectiveDate':'2026-12-01'}")).getResourceId();
        this.setService.delete(third, command("{}"));
        verify(this.sets).delete(this.storedSets.get(2));
    }

    @Test
    void everyAssumptionIsChecked() {
        assertThat(setFaults("")).containsExactly("must.be.an.array");
        assertThat(setFaults("3")).containsExactly("not.an.object");
        assertThat(setFaults(row("X", "SAVINGS", "'rate':1"))).hasSize(1);
        assertThat(setFaults(row("RUN_OFF", "LOANS", "'rate':101"))).contains("not.for.this.type").hasSize(3);
        assertThat(setFaults(row("RUN_OFF", "SAVINGS", "'bucketCode':'" + "X".repeat(21) + "','rate':1"))).hasSize(1);
        assertThat(setFaults(row("CORE_SHARE", "SAVINGS", "'bucketCode':'ON','rate':1"))).containsExactly("only.for.run.off");
        assertThat(setFaults(row("CORE_SHARE", "SAVINGS", "'minDays':1,'rate':1")))
                .containsExactly("only.for.arrears.haircut.or.float.demand");
        assertThat(setFaults(row("ARREARS_HAIRCUT", "LOANS", "'minDays':9,'maxDays':3,'rate':1"))).containsExactly("before.min.days");
        assertThat(setFaults(row("ARREARS_HAIRCUT", "LOANS", "'rate':1"))).hasSize(1);
        assertThat(setFaults(row("FLOAT_DEMAND", "AGENT_FLOAT", "'minDays':400,'maxDays':500,'rate':1"))).hasSize(2)
                .contains("only.for.arrears.haircut");
        assertThat(setFaults(row("FLOAT_DEMAND", "AGENT_FLOAT", "'minDays':'x','rate':'y'"))).contains("not.a.whole.number",
                "not.a.number");

        for (final String clash : List.of(
                row("RUN_OFF", "SAVINGS", "'bucketCode':'A','rate':60") + "," + row("RUN_OFF", "SAVINGS", "'bucketCode':'B','rate':60"),
                row("RUN_OFF", "SAVINGS", "'bucketCode':'A','rate':6") + "," + row("RUN_OFF", "SAVINGS", "'bucketCode':'A','rate':6"),
                row("REPRICING_DIST", "OPENING", "'bucketCode':'A','rate':60") + ","
                        + row("REPRICING_DIST", "OPENING", "'bucketCode':'B','rate':60"),
                row("ARREARS_HAIRCUT", "LOANS", "'productId':2,'minDays':1,'maxDays':30,'rate':6") + ","
                        + row("ARREARS_HAIRCUT", "LOANS", "'productId':2,'minDays':30,'rate':6"),
                row("REPRICING_NON_SENSITIVE", "LOANS", "'minDays':1,'rate':6") + ","
                        + row("REPRICING_NON_SENSITIVE", "LOANS", "'minDays':30,'rate':6"),
                row("FLOAT_DEMAND", "AGENT_FLOAT", "'minDays':7,'rate':6") + ","
                        + row("FLOAT_DEMAND", "AGENT_FLOAT", "'minDays':9,'rate':6"))) {
            assertThat(setFaults(clash)).as(clash).containsExactly("invalid");
        }
        this.setService.create(command("{'code':'OK','name':'S','effectiveDate':'2026-12-01','assumptions':["
                + row("ARREARS_HAIRCUT", "LOANS", "'minDays':31,'rate':6") + ","
                + row("ARREARS_HAIRCUT", "LOANS", "'minDays':1,'maxDays':30,'rate':6") + "]}"));
        assertThat(this.storedRows).hasSize(2);
        assertThat(errors(() -> this.setService.update(1L, command("{'code':'X','name':''}")))).hasSize(2);
        assertThat(errors(() -> this.setService.update(1L, command("{}")))).hasSize(1);
        assertThat(errors(() -> this.setService.create(command("{}")))).hasSize(3);
    }

    @Test
    void rateShocks() {
        final String run = "{'type':'repricing','currencyCode':'UGX'";
        assertEquals(List.of(200, -200), this.validator.validateRun(run + "}").shocksBp());
        assertEquals(List.of(100, -50), this.validator.validateRun(run + ",'shocks':[100,'-50',100]}").shocksBp());
        assertEquals(List.of(100, -50), this.validator.validateRun(run + ",'shocks':'100, -50'}").shocksBp());
        for (final String bad : List.of("[0]", "[2001]", "['x']", "[null]", "'1,2,3,4,5,6,7,8,9,10,11'")) {
            assertThat(errors(() -> this.validator.validateRun(run + ",'shocks':" + bad + "}"))).as(bad).hasSize(1);
        }
        assertThat(errors(() -> this.validator.validateRun("{'currencyCode':'UGX','shocks':'5','scenarioId':1}")))
                .containsExactlyInAnyOrder("only.for.repricing", "only.for.stress");
        assertThat(errors(() -> this.validator.validateRun(null))).hasSize(1);
        assertThat(errors(() -> this.validator.validateActivate("{'note':'" + "x".repeat(1001) + "'}"))).hasSize(1);
    }

    @Test
    void aValueOfTheWrongShapeIsTheCallersMistake() {
        for (final String bad : List.of("'name':{}", "'name':[]", "'direction':{'a':1}", "'officeId':'abc'", "'officeId':1.5")) {
            assertThat(itemFaults("{" + bad + ",'amount':1}")).as(bad).containsExactly(bad.substring(1, bad.indexOf("':")));
        }
        assertThat(setFaults(row("CORE_SHARE", "SAVINGS", "'productId':'x','rate':1"))).containsExactly("not.a.whole.number");
        final String run = "{'type':'repricing','currencyCode':'UGX','shocks':";
        for (final String bad : List.of("{}", "[{}]")) {
            assertThat(errors(() -> this.validator.validateRun(run + bad + "}"))).as(bad).containsExactly("not.text");
        }
    }

    private static String row(final String type, final String source, final String more) {
        return "{'type':'" + type + "','source':'" + source + "'," + more + "}";
    }

    private List<String> setFaults(final String rowsJson) {
        final String assumptions = rowsJson.isEmpty() ? "3" : "[" + rowsJson + "]";
        return errors(() -> this.setService
                .create(command("{'code':'BAD','name':'S','effectiveDate':'2026-12-01','assumptions':" + assumptions + "}")));
    }

    private List<String> itemFaults(final String json) {
        return assertThrows(PlatformApiDataValidationException.class, () -> this.itemService.create(command(json))).getErrors().stream()
                .map(ApiParameterError::getParameterName).distinct().toList();
    }

    /** The last part of each error's code when it is one of the validator's own, or else the whole code. */
    private static List<String> errors(final org.junit.jupiter.api.function.Executable call) {
        return assertThrows(PlatformApiDataValidationException.class, call).getErrors().stream().map(e -> {
            final String code = e.getUserMessageGlobalisationCode();
            final int end = code.lastIndexOf(String.valueOf(e.getParameterName()));
            return end < 0 ? code : code.substring(Math.min(code.length(), end + String.valueOf(e.getParameterName()).length() + 1));
        }).toList();
    }

    private static void assertRule(final String code, final org.junit.jupiter.api.function.Executable call) {
        assertEquals("error.msg.treasury." + code, assertThrows(TreasuryWorkflowException.class, call).getGlobalisationMessageCode());
    }

    private static JsonCommand command(final String json) {
        return JsonCommand.from(json);
    }
}
