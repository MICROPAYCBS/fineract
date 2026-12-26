/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.industry.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.client.industry.data.ClientIndustryStatusData;
import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import java.util.Optional;
import java.util.UUID;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.interbranch.service.CrossBranchClientAccessReadService;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/**
 * The approval of a prohibited industry and the rule that asks for it, on a database in memory. Sub-industry 10 is
 * allowed, 11 is prohibited itself, 12 by its industry.
 */
class ClientIndustryApprovalTest {

    private static final long CLIENT = 21L;
    private static final long MAKER = 4L;
    private static final long APPROVER = 5L;

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private final ClientRepositoryWrapper clients = mock(ClientRepositoryWrapper.class);
    private final CrossBranchClientAccessReadService crossBranch = mock(CrossBranchClientAccessReadService.class);
    private final ConfigurationDomainService configuration = mock(ConfigurationDomainService.class);
    private final MicropayConfigurationService micropay = mock(MicropayConfigurationService.class);
    private final AppUser user = mock(AppUser.class);
    private final Client client = mock(Client.class);
    private ProhibitedIndustryRule rule;
    private ClientIndustryApprovalService service;

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("industry-approval-schema.sql")).execute(source);
        final ClientIndustryApprovalRepository repository = new ClientIndustryApprovalRepository(new JdbcTemplate(source));
        this.rule = new ProhibitedIndustryRule(this.micropay, repository);
        this.service = new ClientIndustryApprovalService(this.context, this.clients, this.crossBranch, this.configuration, this.micropay,
                new FromJsonHelper(), repository);
        when(this.micropay.isProhibitedIndustryApprovalRequired()).thenReturn(true);
        when(this.context.authenticatedUser()).thenReturn(this.user);
        when(this.user.getId()).thenReturn(APPROVER);
        when(this.clients.findOneInUserScope(eq(CLIENT), anyBoolean())).thenReturn(this.client);
        when(this.client.isPending()).thenReturn(true);
        when(this.client.getCreatedBy()).thenReturn(Optional.of(MAKER));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void approve(final long subIndustry) {
        this.service.approve(CLIENT, JsonCommand.from("{\"subIndustryId\":" + subIndustry + ",\"reason\":\" Licensed dealer \"}"));
    }

    private static String refusal(final Runnable request) {
        return assertThrows(GeneralPlatformDomainRuleException.class, request::run).getGlobalisationMessageCode();
    }

    // ---- the rule

    @Test
    void nothingIsAskedWhileTheSettingIsOff() {
        when(this.micropay.isProhibitedIndustryApprovalRequired()).thenReturn(false);
        for (Long subIndustry : new Long[] { null, 11L, 12L, 99L }) {
            assertDoesNotThrow(() -> this.rule.requireAllowed(CLIENT, subIndustry));
            assertDoesNotThrow(() -> this.rule.requireAllowedWhenCreatedActive(subIndustry));
        }
    }

    @Test
    void anAllowedIndustryNeedsNoApproval() {
        for (Long subIndustry : new Long[] { 10L, 13L, 14L }) {
            assertDoesNotThrow(() -> this.rule.requireAllowed(CLIENT, subIndustry));
            assertDoesNotThrow(() -> this.rule.requireAllowedWhenCreatedActive(subIndustry));
        }
    }

    @Test
    void theSubIndustryMustBeFilledInAndExist() {
        assertThat(refusal(() -> this.rule.requireAllowed(CLIENT, null))).isEqualTo("error.msg.client.sub.industry.required");
        assertThat(refusal(() -> this.rule.requireAllowedWhenCreatedActive(null))).isEqualTo("error.msg.client.sub.industry.required");
        assertThat(refusal(() -> this.rule.requireAllowed(CLIENT, 99L))).isEqualTo("error.msg.client.sub.industry.id.invalid");
    }

    @Test
    void aProhibitedIndustryNeedsAnApprovalForThatCustomerAndThatIndustry() {
        final String refused = "error.msg.client.prohibited.industry.not.approved";
        assertThat(refusal(() -> this.rule.requireAllowed(CLIENT, 11L))).isEqualTo(refused);
        assertThat(refusal(() -> this.rule.requireAllowed(CLIENT, 12L))).as("prohibited by its industry").isEqualTo(refused);

        approve(11L);

        assertDoesNotThrow(() -> this.rule.requireAllowed(CLIENT, 11L));
        assertThat(refusal(() -> this.rule.requireAllowed(CLIENT, 12L))).as("another industry").isEqualTo(refused);
        assertThat(refusal(() -> this.rule.requireAllowed(CLIENT + 1, 11L))).as("another customer").isEqualTo(refused);
        assertThat(refusal(() -> this.rule.requireAllowedWhenCreatedActive(11L)))
                .isEqualTo("error.msg.client.prohibited.industry.cannot.be.created.active");
    }

    // ---- approving

    @Test
    void theApprovalIsShownWithTheCustomer() {
        when(this.client.getSubIndustryId()).thenReturn(12L);
        final ClientIndustryStatusData before = this.service.retrieve(CLIENT);
        assertThat(before.approvalRequired()).isTrue();
        assertThat(before.prohibited()).isTrue();
        assertThat(before.approved()).isFalse();
        assertThat(before.subIndustryName()).isEqualTo("Betting");
        assertThat(before.approvals()).isEmpty();

        approve(12L);
        approve(11L);

        final ClientIndustryStatusData after = this.service.retrieve(CLIENT);
        assertThat(after.approved()).isTrue();
        assertThat(after.approvals()).extracting("subIndustryName").as("newest first").containsExactly("Arms", "Betting");
        assertThat(after.approvals().get(1).reason()).isEqualTo("Licensed dealer");
        assertThat(after.approvals().get(1).approvedByUsername()).isEqualTo("grace");
        assertThat(after.approvals().get(1).approvedOn()).isNotNull();
    }

    @Test
    void aCustomerWithoutASubIndustryIsShownToo() {
        when(this.client.getSubIndustryId()).thenReturn(null);
        final ClientIndustryStatusData status = this.service.retrieve(CLIENT);
        assertThat(status.subIndustryId()).isNull();
        assertThat(status.prohibited()).isFalse();
        assertThat(status.approved()).isFalse();
    }

    @Test
    void readingNeedsThePermissionAndTheBranch() {
        when(this.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(true);
        when(this.clients.findOneWithNotFoundDetection(CLIENT)).thenReturn(this.client);
        this.service.retrieve(CLIENT);
        verify(this.clients, never()).findOneInUserScope(any(), anyBoolean());

        when(this.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(false);
        when(this.clients.findOneInUserScope(eq(CLIENT), anyBoolean())).thenThrow(new NoAuthorizationException("other branch"));
        assertThrows(NoAuthorizationException.class, () -> this.service.retrieve(CLIENT));
        assertThrows(NoAuthorizationException.class, () -> approve(11L));

        doThrow(new NoAuthorizationException("no permission")).when(this.user).validateHasReadPermission("CLIENT");
        when(this.crossBranch.isCrossBranchClientAccessEnabledForCurrentUser()).thenReturn(true);
        assertThrows(NoAuthorizationException.class, () -> this.service.retrieve(CLIENT));
    }

    @Test
    void whoeverCreatedTheCustomerCannotApproveUnlessTheInstitutionAllowsIt() {
        when(this.user.getId()).thenReturn(MAKER);
        assertThat(refusal(() -> approve(11L))).isEqualTo("error.msg.client.industry.approval.same.user");

        when(this.configuration.isSameMakerCheckerEnabled()).thenReturn(true);
        assertDoesNotThrow(() -> approve(11L));
    }

    @Test
    void onlyAnApprovalThatIsNeededIsStored() {
        assertThat(refusal(() -> approve(10L))).isEqualTo("error.msg.client.industry.approval.not.needed");
        assertThat(refusal(() -> approve(99L))).isEqualTo("error.msg.client.sub.industry.id.invalid");
        approve(11L);
        assertThat(refusal(() -> approve(11L))).isEqualTo("error.msg.client.industry.approval.exists");
    }

    @Test
    void theCustomerIsPendingOrActive() {
        when(this.client.isPending()).thenReturn(false);
        assertThat(refusal(() -> approve(11L))).isEqualTo("error.msg.client.industry.approval.wrong.status");
        when(this.client.isActive()).thenReturn(true);
        assertDoesNotThrow(() -> approve(11L));
    }

    @Test
    void theRequestNeedsASubIndustryAndAReason() {
        for (String json : new String[] { "{}", "{\"subIndustryId\":11}", "{\"subIndustryId\":11,\"reason\":\" \"}",
                "{\"subIndustryId\":0,\"reason\":\"r\"}", "{\"subIndustryId\":11,\"reason\":\"" + "x".repeat(501) + "\"}" }) {
            assertThrows(PlatformApiDataValidationException.class, () -> this.service.approve(CLIENT, JsonCommand.from(json)));
        }
        assertThrows(UnsupportedParameterException.class,
                () -> this.service.approve(CLIENT, JsonCommand.from("{\"subIndustryId\":11,\"reason\":\"r\",\"approvedBy\":4}")));
        assertThrows(InvalidJsonException.class, () -> this.service.approve(CLIENT, JsonCommand.from("")));
    }
}
