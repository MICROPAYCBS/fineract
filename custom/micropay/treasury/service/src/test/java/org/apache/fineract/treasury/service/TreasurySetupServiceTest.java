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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.treasury.data.TreasurySetupData;
import org.apache.fineract.treasury.domain.TreasuryLimit;
import org.apache.fineract.treasury.domain.TreasuryLimitRepository;
import org.apache.fineract.treasury.domain.TreasuryRuleSet;
import org.apache.fineract.treasury.domain.TreasuryRuleSetRepository;
import org.apache.fineract.treasury.limits.LimitStatus;
import org.apache.fineract.treasury.liquidity.ConfigStatus;
import org.apache.fineract.treasury.setup.ClientType;
import org.apache.fineract.useradministration.domain.Permission;
import org.apache.fineract.useradministration.domain.PermissionRepository;
import org.apache.fineract.useradministration.domain.Role;
import org.apache.fineract.useradministration.domain.RoleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;

/** Applying a client-type template, what an activated template rule set switches on, and the onboarding checklist. */
class TreasurySetupServiceTest {

    private static final long USER = 5L;

    private final TreasuryTenantSettingService tenantSettings = mock(TreasuryTenantSettingService.class);
    private final TreasuryRuleSetService ruleSetService = mock(TreasuryRuleSetService.class);
    private final TreasuryRuleSetRepository ruleSets = mock(TreasuryRuleSetRepository.class);
    private final TreasuryLimitService limitService = mock(TreasuryLimitService.class);
    private final TreasuryLimitRepository limits = mock(TreasuryLimitRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final PermissionRepository permissions = mock(PermissionRepository.class);
    private final TreasuryActor actor = mock(TreasuryActor.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final TreasurySetupService service = new TreasurySetupService(this.tenantSettings, this.ruleSetService, this.ruleSets,
            this.limitService, this.limits, this.roles, this.permissions, this.actor, new FromJsonHelper(), this.jdbc);

    private final Permission readDeal = new Permission("treasury", "TREASURYDEAL", "READ");
    private final Permission createDeal = new Permission("treasury", "TREASURYDEAL", "CREATE");
    private final Permission approveDeal = new Permission("treasury", "TREASURYDEAL", "APPROVE");
    private final Permission approveDealChecker = new Permission("treasury", "TREASURYDEAL_CHECKER", "APPROVE");
    private final Permission overLimit = new Permission("treasury", "TREASURYDEAL_OVERLIMIT", "APPROVE");
    private final Permission createLimit = new Permission("treasury_risk", "TREASURYLIMIT", "CREATE");
    private final Permission hold = new Permission("treasury_trust", "TREASURYTRUSTHOLDING", "CREATE");
    private final Permission createLoan = new Permission("portfolio", "LOAN", "CREATE");

    private List<TreasuryRuleSet> storedSets;
    private List<TreasuryLimit> storedLimits;
    private List<Role> storedRoles;

    @BeforeEach
    void setUp() {
        StoredEntities.setTenant();
        when(this.actor.userId(any())).thenReturn(USER);
        this.storedSets = StoredEntities.keep(this.ruleSets);
        when(this.ruleSets.findAll()).thenReturn(this.storedSets);
        when(this.ruleSets.findByCodeOrderByVersionAsc(anyString()))
                .thenAnswer(call -> this.storedSets.stream().filter(s -> s.getCode().equals(call.getArgument(0))).toList());
        this.storedLimits = StoredEntities.keep(this.limits);
        when(this.limits.findByCode(anyString()))
                .thenAnswer(call -> this.storedLimits.stream().filter(l -> l.getCode().equals(call.getArgument(0))).findFirst());
        this.storedRoles = StoredEntities.keep(this.roles);
        when(this.roles.findAll()).thenReturn(this.storedRoles);
        final List<Permission> all = List.of(this.readDeal, this.createDeal, this.approveDeal, this.approveDealChecker, this.overLimit,
                this.createLimit, this.hold, this.createLoan);
        when(this.permissions.findAll()).thenReturn(all);
        when(this.permissions.findOneByCode(anyString()))
                .thenAnswer(call -> all.stream().filter(p -> p.hasCode(call.getArgument(0))).findFirst().orElse(null));

        when(this.ruleSetService.create(any())).thenAnswer(call -> {
            final String code = JsonParser.parseString(call.<JsonCommand>getArgument(0).json()).getAsJsonObject().get("code").getAsString();
            return new CommandProcessingResultBuilder().withEntityId(ruleSet(code, ConfigStatus.DRAFT, USER).getId()).build();
        });
        when(this.limitService.create(any())).thenAnswer(call -> {
            limit(JsonParser.parseString(call.<JsonCommand>getArgument(0).json()).getAsJsonObject().get("code").getAsString());
            return null;
        });
        when(this.limitService.activate(any(), any())).thenAnswer(call -> {
            this.limits.findById(call.getArgument(0)).orElseThrow().setStatus(LimitStatus.ACTIVE);
            return null;
        });
        when(this.limitService.update(any(), any())).thenAnswer(call -> {
            this.limits.findById(call.getArgument(0)).orElseThrow().setNotifyRoleId(
                    JsonParser.parseString(call.<JsonCommand>getArgument(1).json()).getAsJsonObject().get("notifyRoleId").getAsLong());
            return null;
        });
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void aFreshSaccoGetsADraftInactiveLimitsRolesAndMakerChecker() {
        final Map<String, Object> changes = apply("{\"clientType\": \"sacco_mfi\"}");

        verify(this.tenantSettings).setClientType(ClientType.SACCO_MFI, USER);
        assertThat(ruleSetChange(changes)).containsEntry("code", "UMRA_SACCO").containsEntry("action", "DRAFT_CREATED");
        assertThat(changes.get("limitsCreated")).isEqualTo(ClientType.SACCO_MFI.regulatoryLimits());
        assertThat(changes.get("limitsActivated")).isEqualTo(List.of());
        assertThat(this.storedLimits).allMatch(l -> l.getStatus() == LimitStatus.INACTIVE);
        assertThat(changes.get("rolesCreated"))
                .isEqualTo(List.of("Treasury dealer", "Treasury approver", "Treasury operations", "Treasury risk and compliance"));
        assertThat(changes).doesNotContainKey("limitsNotifying").containsEntry("makerCheckerEnabled", 5);
        assertThat(List.of(this.createDeal, this.approveDeal, this.overLimit, this.createLimit, this.hold))
                .allMatch(Permission::hasMakerCheckerEnabled);
        assertThat(List.of(this.readDeal, this.approveDealChecker, this.createLoan)).noneMatch(Permission::hasMakerCheckerEnabled);
        verify(this.ruleSetService, never()).makeDefault(any(Long.class));
    }

    @Test
    void whoMakesADealIsNotWhoApprovesIt() {
        apply("{\"clientType\": \"SACCO_MFI\"}");

        assertThat(granted("Treasury dealer")).containsExactlyInAnyOrder("READ_TREASURYDEAL", "CREATE_TREASURYDEAL");
        assertThat(granted("Treasury approver")).containsExactlyInAnyOrder("READ_TREASURYDEAL", "APPROVE_TREASURYDEAL",
                "APPROVE_TREASURYDEAL_CHECKER", "APPROVE_TREASURYDEAL_OVERLIMIT");
        assertThat(granted("Treasury operations")).containsExactly("READ_TREASURYDEAL");
        assertThat(granted("Treasury risk and compliance")).containsExactlyInAnyOrder("READ_TREASURYDEAL", "CREATE_TREASURYLIMIT");
    }

    @Test
    void applyingAgainChangesNothing() {
        apply("{\"clientType\": \"PSP\"}");
        final Map<String, Object> again = apply("{\"clientType\": \"PSP\"}");

        assertThat(ruleSetChange(again)).containsEntry("action", "DRAFT_KEPT");
        assertThat(again).containsEntry("limitsCreated", List.of()).containsEntry("limitsActivated", List.of())
                .containsEntry("rolesCreated", List.of()).containsEntry("limitsNotifying", List.of())
                .containsEntry("makerCheckerEnabled", 0);
        verify(this.ruleSetService).create(any());
        assertThat(this.storedRoles).hasSize(5);
    }

    @Test
    void theTrustLimitsOfAPspNotifyItsTrustOfficerUnlessTheyNotifySomeoneElse() {
        limit("TRUST_COVERAGE_MIN").setNotifyRoleId(99L);

        final Map<String, Object> changes = apply("{\"clientType\": \"PSP\", \"enableMakerChecker\": false}");

        assertThat(changes).containsEntry("limitsNotifying", List.of("TRUST_BANK_CONCENTRATION_MAX", "TRUST_SHORTFALL_MAX"))
                .containsEntry("makerCheckerEnabled", 0);
        assertThat(this.createDeal.hasMakerCheckerEnabled()).isFalse();
        assertThat(granted("Trust and reconciliation officer")).containsExactlyInAnyOrder("READ_TREASURYDEAL",
                "CREATE_TREASURYTRUSTHOLDING");
        assertThat(this.limits.findByCode("TRUST_COVERAGE_MIN").orElseThrow().getNotifyRoleId()).isEqualTo(99L);
    }

    @Test
    void theSeededDraftIsCompletedButAnEditedOneIsKept() {
        final TreasuryRuleSet seeded = ruleSet("BOU_FI_2023", ConfigStatus.DRAFT, null);

        assertThat(ruleSetChange(apply("{\"clientType\": \"BANK\"}"))).containsEntry("action", "DRAFT_COMPLETED_FROM_TEMPLATE")
                .containsEntry("id", seeded.getId());
        final ArgumentCaptor<JsonCommand> update = ArgumentCaptor.forClass(JsonCommand.class);
        verify(this.ruleSetService).update(eq(seeded.getId()), update.capture());
        assertThat(JsonParser.parseString(update.getValue().json()).getAsJsonObject().keySet()).contains("ratios").doesNotContain("code");

        seeded.setLastEditedBy(USER);
        assertThat(ruleSetChange(apply("{\"clientType\": \"BANK\"}"))).containsEntry("action", "DRAFT_KEPT");
        verify(this.ruleSetService, never()).create(any());
    }

    @Test
    void anActiveRuleSetIsMadeTheDefaultAndItsLimitsActive() {
        final TreasuryRuleSet active = ruleSet("BOU_MDI_2004", ConfigStatus.ACTIVE, USER);

        final Map<String, Object> changes = apply("{\"clientType\": \"MDI\"}");
        assertThat(ruleSetChange(changes)).containsEntry("action", "MADE_DEFAULT");
        verify(this.ruleSetService).makeDefault(active.getId());
        assertThat(changes.get("limitsActivated")).isEqualTo(this.storedLimits.stream().map(TreasuryLimit::getCode).toList());

        active.setDefaultSet(true);
        final Map<String, Object> again = apply("{\"clientType\": \"MDI\"}");
        assertThat(ruleSetChange(again)).containsEntry("action", "ALREADY_DEFAULT");
        assertThat(again).containsEntry("limitsActivated", List.of());
    }

    @Test
    void activatingTheTemplateRuleSetActivatesItsLimitsAndNoOtherDoes() {
        final TreasuryLimit limit = limit("SACCO_LIQUIDITY_MIN");
        when(this.tenantSettings.clientType()).thenReturn(Optional.empty());
        this.service.activated(7L, "UMRA_SACCO");
        when(this.tenantSettings.clientType()).thenReturn(Optional.of(ClientType.SACCO_MFI));
        this.service.activated(7L, "BOU_FI_2023");
        assertThat(limit.getStatus()).isEqualTo(LimitStatus.INACTIVE);
        verify(this.ruleSetService, never()).makeDefault(any(Long.class));

        this.service.activated(7L, "UMRA_SACCO");
        assertThat(limit.getStatus()).isEqualTo(LimitStatus.ACTIVE);
        verify(this.ruleSetService).makeDefault(7L);
    }

    @Test
    void whatCannotBeApplied() {
        assertThatThrownBy(() -> apply("{}")).isInstanceOf(PlatformApiDataValidationException.class);
        assertThatThrownBy(() -> apply("{\"clientType\": \"BAKERY\"}")).isInstanceOf(PlatformApiDataValidationException.class);
        assertThatThrownBy(() -> apply("{\"clientType\": \"BANK\", \"makerChecker\": true}"))
                .isInstanceOf(UnsupportedParameterException.class);
        verify(this.tenantSettings, never()).setClientType(any(), any());
    }

    @Test
    void everyClientTypeHasATemplate() {
        assertThat(this.service.templates()).hasSize(ClientType.values().length)
                .allMatch(t -> t.available() && t.name() != null && !t.regulatoryLimits().isEmpty());
    }

    @Test
    void theChecklistOfATenantNotSetUp() {
        when(this.tenantSettings.clientType()).thenReturn(Optional.empty());
        counts(0);

        final TreasurySetupData checklist = this.service.checklist();
        assertThat(checklist.clientType()).isNull();
        assertThat(status(checklist, "CLIENT_TYPE")).isEqualTo("TODO");
        assertThat(status(checklist, "FX_REVALUATION")).as("one currency at most").isEqualTo("NOT_APPLICABLE");
        assertThat(checklist.items()).extracting(TreasurySetupData.Item::code).doesNotContain("TEMPLATE_RULE_SET", "ROLES");
        assertThat(checklist.total()).isEqualTo(checklist.items().size() - 1);
    }

    @Test
    void theChecklistFollowsTheRuleSetFromDraftToActive() {
        when(this.tenantSettings.clientType()).thenReturn(Optional.of(ClientType.SACCO_MFI));
        counts(2);
        assertThat(detail(this.service.checklist(), "TEMPLATE_RULE_SET")).isEqualTo("missing: apply the template");

        apply("{\"clientType\": \"SACCO_MFI\"}");
        when(this.jdbc.queryForList(contains("GL_ACCOUNT"), eq(String.class), any())).thenReturn(List.of("Member savings"));
        TreasurySetupData checklist = this.service.checklist();
        assertThat(status(checklist, "TEMPLATE_RULE_SET")).isEqualTo("DONE");
        assertThat(status(checklist, "GL_MAPPING")).isEqualTo("TODO");
        assertThat(detail(checklist, "GL_MAPPING")).contains("another user activates it").contains("Member savings");
        assertThat(detail(checklist, "DEFAULT_RULE_SET")).isEqualTo("none");
        assertThat(detail(checklist, "REGULATORY_LIMITS")).startsWith("0 of 5 active");
        assertThat(detail(checklist, "ROLES")).isEqualTo("4 of 4");

        this.storedSets.getFirst().setStatus(ConfigStatus.ACTIVE);
        this.storedSets.getFirst().setDefaultSet(true);
        this.storedLimits.forEach(l -> l.setStatus(LimitStatus.ACTIVE));
        when(this.jdbc.queryForList(contains("GL_ACCOUNT"), eq(String.class), any())).thenReturn(List.of());
        checklist = this.service.checklist();
        assertThat(checklist.items()).allMatch(i -> "DONE".equals(i.status()));
        assertThat(checklist.done()).isEqualTo(checklist.total());
        assertThat(detail(checklist, "DEFAULT_RULE_SET")).isEqualTo("UMRA_SACCO v1");
    }

    @Test
    void makerCheckerIsNotDoneWhileTheInstitutionsSwitchIsOff() {
        when(this.tenantSettings.clientType()).thenReturn(Optional.empty());
        counts(2);
        when(this.jdbc.queryForObject(contains("c_configuration"), eq(Integer.class))).thenReturn(0);

        final TreasurySetupData checklist = this.service.checklist();
        assertThat(status(checklist, "MAKER_CHECKER")).isEqualTo("TODO");
        assertThat(detail(checklist, "MAKER_CHECKER")).startsWith("2 of 2").contains("maker-checker");
    }

    private Map<String, Object> apply(final String json) {
        return this.service.applyTemplate(JsonCommand.from(json)).getChanges();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> ruleSetChange(final Map<String, Object> changes) {
        return (Map<String, Object>) changes.get("ruleSet");
    }

    private List<String> granted(final String role) {
        return new ArrayList<>(this.storedRoles.stream().filter(r -> role.equals(r.getName())).findFirst().orElseThrow().getPermissions()
                .stream().map(Permission::getCode).toList());
    }

    private void counts(final int each) {
        when(this.jdbc.queryForObject(anyString(), eq(Integer.class))).thenReturn(each);
    }

    private TreasuryRuleSet ruleSet(final String code, final ConfigStatus status, final Long createdBy) {
        final TreasuryRuleSet set = new TreasuryRuleSet();
        set.setCode(code);
        set.setVersion(1);
        set.setStatus(status);
        set.setCreatedBy(createdBy);
        return this.ruleSets.saveAndFlush(set);
    }

    private TreasuryLimit limit(final String code) {
        final TreasuryLimit limit = new TreasuryLimit();
        limit.setCode(code);
        limit.setStatus(LimitStatus.INACTIVE);
        return this.limits.saveAndFlush(limit);
    }

    private static String status(final TreasurySetupData checklist, final String code) {
        return item(checklist, code).status();
    }

    private static String detail(final TreasurySetupData checklist, final String code) {
        return item(checklist, code).detail();
    }

    private static TreasurySetupData.Item item(final TreasurySetupData checklist, final String code) {
        return checklist.items().stream().filter(i -> code.equals(i.code())).findFirst().orElseThrow();
    }
}
