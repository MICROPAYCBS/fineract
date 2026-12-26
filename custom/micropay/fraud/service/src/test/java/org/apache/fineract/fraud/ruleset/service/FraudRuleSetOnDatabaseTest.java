/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.ruleset.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.apache.fineract.fraud.FraudDatabase;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSetData;
import org.apache.fineract.fraud.ruleset.data.FraudRuleSettings;
import org.apache.fineract.fraud.ruleset.exception.FraudRuleSetNotFoundException;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.GeneralPlatformDomainRuleException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The life of a version of the fraud rules, with the module's own SQL. */
class FraudRuleSetOnDatabaseTest {

    private final FraudDatabase db = new FraudDatabase();
    private final AppUser user = mock(AppUser.class);
    private final FraudRuleSetRepository repository = new FraudRuleSetRepository(db.jdbc());
    private final FraudRuleSetReadService reads = new FraudRuleSetReadService(repository);
    private FraudRuleSetWriteService underTest;

    @BeforeEach
    void setUp() {
        FraudDatabase.signIn();
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(user);
        underTest = new FraudRuleSetWriteService(context, repository, new FraudRuleSetDataValidator(new FromJsonHelper()));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    @Test
    void withNoVersionTheStartingValuesApply() {
        assertThat(reads.list()).isEmpty();
        assertThat(reads.inForce()).isEqualTo(FraudRuleSettings.DEFAULTS);
        assertThat(reads.inForceVersion()).isEmpty();
        assertThat(reads.effective().current()).isNull();
        assertThat(reads.effective().next()).isNull();
        assertThatThrownBy(() -> reads.get(99L)).isInstanceOf(FraudRuleSetNotFoundException.class);
        as(FraudDatabase.MAKER);
        assertThatThrownBy(() -> underTest.submit(99L, FraudDatabase.command("{}"))).isInstanceOf(FraudRuleSetNotFoundException.class);
    }

    @Test
    void aDraftIsChangedSentRejectedSentAgainAndApproved() {
        final Long id = draft(35);
        assertThat(reads.get(id).status()).isEqualTo("DRAFT");
        assertThat(reads.get(id).createdBy()).isEqualTo("maker");
        assertThatThrownBy(() -> draft(36)).isInstanceOf(GeneralPlatformDomainRuleException.class);

        final CommandProcessingResult changed = underTest.update(id,
                FraudDatabase.command("{\"description\":\"Lower bar\",\"settings\":{\"alerts\":{\"threshold\":38}}}"));
        assertThat(changed.getChanges()).containsOnlyKeys("alerts.threshold", "description").containsEntry("alerts.threshold", "38");

        underTest.submit(id, FraudDatabase.command("{}"));
        assertThat(reads.get(id).submittedBy()).isEqualTo("maker");
        assertThatThrownBy(() -> underTest.approve(id, FraudDatabase.command("{}"))).isInstanceOf(GeneralPlatformDomainRuleException.class);

        as(FraudDatabase.CHECKER);
        underTest.reject(id, FraudDatabase.command("{\"reason\":\"Too low\"}"));
        assertThat(reads.get(id).status()).isEqualTo("DRAFT");
        assertThat(reads.get(id).rejectedBy()).isEqualTo("checker");
        assertThat(reads.get(id).rejectReason()).isEqualTo("Too low");
        assertThat(reads.inForce()).isEqualTo(FraudRuleSettings.DEFAULTS);

        as(FraudDatabase.MAKER);
        underTest.submit(id, FraudDatabase.command("{}"));
        as(FraudDatabase.CHECKER);
        underTest.approve(id, FraudDatabase.command("{}"));
        final FraudRuleSetData approved = reads.get(id);
        assertThat(approved.status()).isEqualTo("ACTIVE");
        assertThat(approved.approvedBy()).isEqualTo("checker");
        assertThat(approved.effectiveFrom()).endsWith("Z");
        assertThat(reads.inForce().integer("alerts.threshold")).isEqualTo(38);
        assertThatThrownBy(() -> underTest.cancel(id, FraudDatabase.command("{}"))).isInstanceOf(GeneralPlatformDomainRuleException.class);
    }

    @Test
    void aLaterVersionWaitsForItsTimeAndCanBeCancelledUntilThen() {
        final Long first = draft(35);
        approve(first, "{}");
        final Long second = draft(37);
        // the new version starts from the one in force
        assertThat(repository.find(second).orElseThrow().versionNo()).isEqualTo(2);
        final LocalDateTime later = DateUtils.getAuditLocalDateTime().plusDays(1).withNano(0);
        approve(second, "{\"effectiveFrom\":\"" + later + "Z\"}");

        assertThat(reads.effective().current().id()).isEqualTo(first);
        assertThat(reads.effective().next().id()).isEqualTo(second);
        assertThat(reads.effective().next().status()).isEqualTo("SCHEDULED");
        assertThat(reads.effective().next().effectiveFrom()).isEqualTo(FraudRuleSetRepository.isoUtc(later));
        assertThat(repository.findInForce(later).orElseThrow().id()).isEqualTo(second);

        underTest.cancel(second, FraudDatabase.command("{}"));
        assertThat(reads.effective().next()).isNull();
        assertThat(repository.findInForce(later).orElseThrow().id()).isEqualTo(first);
        assertThat(reads.get(second).cancelledBy()).isEqualTo("checker");

        approve(draft(39), "{}");
        assertThat(reads.list()).extracting(FraudRuleSetData::status).containsExactly("ACTIVE", "CANCELLED", "RETIRED");
        assertThat(reads.list()).extracting(FraudRuleSetData::versionNo).containsExactly(3, 2, 1);
    }

    @Test
    void onlyADraftIsDiscarded() {
        final Long id = draft(35);
        underTest.delete(id, FraudDatabase.command("{}"));
        assertThat(repository.find(id)).isEmpty();

        final Long sent = draft(35);
        underTest.submit(sent, FraudDatabase.command("{}"));
        assertThatThrownBy(() -> underTest.delete(sent, FraudDatabase.command("{}")))
                .isInstanceOf(GeneralPlatformDomainRuleException.class);
        repository.delete(sent);
        assertThat(repository.find(sent)).isPresent();
    }

    private Long draft(int threshold) {
        as(FraudDatabase.MAKER);
        return underTest.create(FraudDatabase.command("{\"settings\":{\"alerts\":{\"threshold\":" + threshold + "}}}")).getResourceId();
    }

    private void approve(Long id, String json) {
        as(FraudDatabase.MAKER);
        underTest.submit(id, FraudDatabase.command("{}"));
        as(FraudDatabase.CHECKER);
        underTest.approve(id, FraudDatabase.command(json));
    }

    private void as(Long userId) {
        when(user.getId()).thenReturn(userId);
    }
}
