/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.micropay.fineract.organisation.OrganisationDatabase;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.domain.ExternalId;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.SearchParameters;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.infrastructure.security.service.InputValidator;
import org.apache.fineract.organisation.monetary.service.CurrencyReadPlatformService;
import org.apache.fineract.organisation.office.data.OfficeCreateRequest;
import org.apache.fineract.organisation.office.data.OfficeData;
import org.apache.fineract.organisation.office.data.OfficeUpdateRequest;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.organisation.office.exception.OfficeNotFoundException;
import org.apache.fineract.organisation.office.mapper.OfficeDataMapper;
import org.apache.fineract.organisation.office.service.OfficeExtensionWritePlatformService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.context.expression.MethodBasedEvaluationContext;
import org.springframework.core.StandardReflectionParameterNameDiscoverer;
import org.springframework.expression.spel.standard.SpelExpressionParser;

class OfficeReadWriteTest {

    private final OrganisationDatabase db = new OrganisationDatabase();
    private final InputValidator validator = mock(InputValidator.class);
    private final OfficeRepository repository = mock(OfficeRepository.class);
    private final OfficeDataMapper mapper = mock(OfficeDataMapper.class);
    private final MicropayOfficeReadPlatformServiceImpl offices = new MicropayOfficeReadPlatformServiceImpl(this.db.jdbc, this.db.sql,
            this.db.context, mock(CurrencyReadPlatformService.class), this.validator, this.repository, this.mapper);

    @BeforeEach
    void setTenant() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private static SearchParameters orderBy(final String column, final String direction) {
        return SearchParameters.builder().orderBy(column).sortOrder(direction).build();
    }

    private static List<String> names(final java.util.Collection<OfficeData> offices) {
        return offices.stream().map(OfficeData::getName).toList();
    }

    @Test
    void officesOfTheUserOrAllAreListed() {
        assertThat(names(this.offices.retrieveAllOffices(false, orderBy(null, null)))).containsExactly("Head Office", "Kampala", "Jinja");
        this.db.userOf(2, null, 100L);
        assertThat(names(this.offices.retrieveAllOffices(false, null))).containsExactly("Kampala");
        assertThat(this.offices.retrieveAllOffices(true, null)).hasSize(3);
        assertThat(names(this.offices.retrieveAllOfficesForDropdown())).containsExactly("Kampala");
    }

    @Test
    void officesAreOrderedByACheckedColumn() {
        assertThat(names(this.offices.retrieveAllOffices(false, orderBy("o.name", null)))).containsExactly("Head Office", "Jinja",
                "Kampala");
        assertThat(names(this.offices.retrieveAllOffices(false, orderBy("o.name", "desc")))).containsExactly("Kampala", "Jinja",
                "Head Office");
        assertThatThrownBy(() -> this.offices.retrieveAllOffices(false, orderBy("o.name", "desc; drop")))
                .isInstanceOf(InputValidationException.class);
        doThrow(new InputValidationException("no")).when(this.validator).validate("office-order-by", "1; drop");
        assertThatThrownBy(() -> this.offices.retrieveAllOffices(false, orderBy("1; drop", null)))
                .isInstanceOf(InputValidationException.class);
    }

    /** The cached list is one per branch, so it must hold only that branch's offices in the usual order. */
    @Test
    void onlyTheUsualListOfOfficesIsCached() throws NoSuchMethodException {
        final var method = MicropayOfficeReadPlatformServiceImpl.class.getMethod("retrieveAllOffices", boolean.class,
                SearchParameters.class);
        final var condition = new SpelExpressionParser().parseExpression(method.getAnnotation(Cacheable.class).condition());
        final java.util.function.BiFunction<Boolean, SearchParameters, Boolean> cached = (all, search) -> condition
                .getValue(new MethodBasedEvaluationContext(this.offices, method, new Object[] { all, search },
                        new StandardReflectionParameterNameDiscoverer()), Boolean.class);
        assertThat(cached.apply(false, null)).isTrue();
        assertThat(cached.apply(false, orderBy(null, null))).isTrue();
        assertThat(cached.apply(false, orderBy("o.name", null))).isFalse();
        assertThat(cached.apply(true, null)).isFalse();
    }

    @Test
    void anOfficeComesWithItsBranchProfile() {
        final OfficeData kampala = this.offices.retrieveOffice(2L);
        assertThat(kampala.getOpeningDate()).isEqualTo(LocalDate.of(2020, 1, 1));
        assertThat(kampala.getBranchProfile().getOfficeCode()).isEqualTo("K01");
        assertThat(kampala.getBranchProfile().getManagerStaffName()).isEqualTo("Akello, Mary");
        assertThat(this.offices.retrieveOffice(3L).getBranchProfile()).isNull();
        assertThatThrownBy(() -> this.offices.retrieveOffice(99L)).isInstanceOf(OfficeNotFoundException.class);
        final ExternalId external = new ExternalId("KLA");
        final Office office = mock(Office.class);
        when(this.repository.findByExternalId(external)).thenReturn(Optional.of(office));
        when(this.mapper.toOfficeData(office)).thenReturn(kampala);
        assertThat(this.offices.retrieveOfficeWithExternalId(external)).isSameAs(kampala);
        assertThatThrownBy(() -> this.offices.retrieveOfficeWithExternalId(new ExternalId("X")))
                .isInstanceOf(OfficeNotFoundException.class);
    }

    @Test
    void anOfficeIsNotItsOwnParent() {
        assertThat(names(this.offices.retrieveAllowedParents(2L))).containsExactly("Head Office", "Jinja");
        assertThat(this.offices.retrieveAllowedParents(1L)).isEmpty();
        assertThat(this.offices.retrieveNewOfficeTemplate().getOpeningDate()).isNotNull();
        assertThat(this.offices.getContext()).isSameAs(this.db.context);
    }

    @Test
    void cashSentBetweenOfficesShowsInBoth() {
        assertThat(this.offices.retrieveAllOfficeTransactions()).hasSize(2);
        this.db.userOf(2, null, 100L);
        assertThat(this.offices.retrieveAllOfficeTransactions()).hasSize(1);
        assertThat(this.offices.retrieveNewOfficeTransactionDetails()).isNotNull();
    }

    // ---- writing

    @Test
    void theBranchProfileIsSavedWithTheOffice() {
        final OfficeRepositoryWrapper wrapper = mock(OfficeRepositoryWrapper.class);
        final OfficeExtensionWritePlatformService profiles = mock(OfficeExtensionWritePlatformService.class);
        final MicropayOfficeWriteServiceImpl writes = new MicropayOfficeWriteServiceImpl(this.db.context, wrapper, profiles);
        final Office head = Office.headOffice("Head Office", LocalDate.of(2009, 1, 1), null);
        head.setId(1L);
        head.setHierarchy(".");
        when(wrapper.findOfficeHierarchy(1L)).thenReturn(head);
        when(wrapper.findOneWithNotFoundDetection(1L)).thenReturn(head);
        when(wrapper.saveAndFlush(any())).thenAnswer(call -> {
            final Office saved = call.getArgument(0);
            if (saved.getId() == null) {
                saved.setId(7L);
            }
            return saved;
        });
        final Map<String, Object> profile = Map.of("officeCode", "G01");
        final OfficeCreateRequest create = new OfficeCreateRequest();
        create.setName("Gulu");
        create.setParentId(1L);
        create.setOpeningDate("2026-01-01");
        create.setDateFormat("yyyy-MM-dd");
        create.setLocale("en");
        create.setBranchProfile(profile);

        assertThat(writes.createOffice(create).getOfficeId()).isEqualTo(7L);
        verify(profiles).saveOrUpdate(7L, profile);

        final OfficeUpdateRequest update = new OfficeUpdateRequest();
        update.setId(1L);
        update.setName("Main Office");
        update.setBranchProfile(profile);
        when(profiles.saveOrUpdate(any(), any())).thenReturn(Map.of()).thenReturn(profile);
        assertThat(writes.updateOffice(update).getChanges()).doesNotContainKey("officeCode");
        assertThat(writes.updateOffice(update).getChanges()).containsEntry("officeCode", "G01");
    }
}
