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
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.domain.ActionContext;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeCreateRequest;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeDeleteRequest;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeUpdateRequest;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeHold;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeHoldRepository;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeRepository;
import org.apache.fineract.portfolio.paymenttype.exception.PaymentTypeNotFoundException;
import org.apache.fineract.portfolio.paymenttype.mapper.PaymentTypeCreateRequestMapper;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeReactivatedHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.jpa.domain.Specification;

class PaymentTypeWriteTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

    private final PaymentTypeRepository repository = mock(PaymentTypeRepository.class);
    private final PaymentTypeCreateRequestMapper mapper = mock(PaymentTypeCreateRequestMapper.class);
    private final PaymentTypeHoldRepository holds = mock(PaymentTypeHoldRepository.class);
    private final PaymentTypeReactivatedHandler reactivated = mock(PaymentTypeReactivatedHandler.class);
    private final MicropayPaymentTypeWriteServiceImpl service = new MicropayPaymentTypeWriteServiceImpl(this.repository, this.mapper,
            this.holds, List.of(this.reactivated));
    private final PaymentType mobile = new PaymentType();

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setActionContext(ActionContext.DEFAULT);
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, TODAY)));
        this.mobile.setId(5L);
        this.mobile.setName("Mobile money");
        this.mobile.setDescription("Phone");
        this.mobile.setPosition(3L);
        when(this.repository.findById(5L)).thenReturn(Optional.of(this.mobile));
        when(this.mapper.map(any())).thenReturn(this.mobile);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    private void update(final PaymentTypeUpdateRequest request) {
        request.setId(5L);
        if (request.getName() == null) {
            request.setName("Mobile money");
        }
        this.service.updatePaymentType(request);
    }

    private void active(final boolean active) {
        final PaymentTypeUpdateRequest request = new PaymentTypeUpdateRequest();
        request.setIsActive(active);
        update(request);
    }

    @Test
    void aNewPaymentTypeIsActiveUnlessSaidOtherwise() {
        assertThat(this.service.createPaymentType(new PaymentTypeCreateRequest()).getResourceId()).isEqualTo(5L);
        assertThat(this.mobile.getIsActive()).isTrue();
        verify(this.holds, never()).save(any());

        this.mobile.setIsActive(false);
        this.service.createPaymentType(new PaymentTypeCreateRequest());
        final ArgumentCaptor<PaymentTypeHold> hold = ArgumentCaptor.forClass(PaymentTypeHold.class);
        verify(this.holds).save(hold.capture());
        assertThat(hold.getValue().getStartedOnDate()).isEqualTo(TODAY);

        this.mobile.setId(null);
        this.service.createPaymentType(new PaymentTypeCreateRequest());
        verify(this.holds).save(any());
    }

    @Test
    void whatTheRequestLeavesOutStaysAsItIs() {
        update(new PaymentTypeUpdateRequest());
        assertThat(this.mobile.getDescription()).isEqualTo("Phone");
        assertThat(this.mobile.getPosition()).isEqualTo(3L);

        final PaymentTypeUpdateRequest all = new PaymentTypeUpdateRequest();
        all.setName("Wallet");
        all.setDescription("App");
        all.setCodeName("WAL");
        all.setPosition(4L);
        all.setIsCashPayment(true);
        all.setIsSystemDefined(true);
        update(all);
        assertThat(this.mobile.getName()).isEqualTo("Wallet");
        assertThat(this.mobile.getDescription()).isEqualTo("App");
        assertThat(this.mobile.getCodeName()).isEqualTo("WAL");
        assertThat(this.mobile.getPosition()).isEqualTo(4L);
        assertThat(this.mobile.getIsCashPayment()).isTrue();
        assertThat(this.mobile.getIsSystemDefined()).isTrue();
    }

    @Test
    void theTimeAPaymentTypeIsInactiveIsKept() {
        active(false);
        verify(this.holds).save(any());
        final PaymentTypeHold open = PaymentTypeHold.open(this.mobile, TODAY.minusDays(3));
        when(this.holds.findByPaymentType_IdAndEndedOnDateIsNull(5L)).thenReturn(Optional.of(open));
        active(false);
        verify(this.holds).save(any());
        verify(this.reactivated, never()).onPaymentTypeReactivated(any());

        active(true);
        assertThat(open.getEndedOnDate()).isEqualTo(TODAY);
        verify(this.reactivated).onPaymentTypeReactivated(5L);
        active(true);
        verify(this.reactivated).onPaymentTypeReactivated(5L);
    }

    @Test
    void anUnusedPaymentTypeIsDeletedWithTheTimesItWasInactive() {
        final List<PaymentTypeHold> past = List.of(PaymentTypeHold.open(this.mobile, TODAY));
        when(this.holds.findAll(ArgumentMatchers.<Specification<PaymentTypeHold>>any())).thenReturn(past);
        assertThat(this.service.deletePaymentType(delete()).getResourceId()).isEqualTo(5L);
        final InOrder order = inOrder(this.holds, this.repository);
        order.verify(this.holds).deleteAll(past);
        order.verify(this.repository).delete(this.mobile);
    }

    @Test
    void aPaymentTypeInUseIsKeptWithAClearMessage() {
        for (String message : List.of("ERROR: update or delete on table \"m_payment_type\" violates foreign key constraint \"FK_1\"",
                "Cannot delete or update a parent row: a foreign key constraint fails")) {
            doThrow(new DataIntegrityViolationException("x", new IllegalStateException(message))).when(this.repository).flush();
            assertThatThrownBy(() -> this.service.deletePaymentType(delete())).isInstanceOfSatisfying(PlatformDataIntegrityException.class,
                    e -> assertThat(e.getGlobalisationMessageCode()).isEqualTo("error.msg.payment.type.association.exist"));
        }
        doThrow(new DataIntegrityViolationException("x", new IllegalStateException())).when(this.repository).flush();
        assertThatThrownBy(() -> this.service.deletePaymentType(delete())).hasMessageContaining("Unknown data integrity issue");
        when(this.repository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("x"));
        assertThatThrownBy(() -> active(true)).hasMessageContaining("Unknown data integrity issue");
    }

    @Test
    void anUnknownPaymentTypeIsNotFound() {
        when(this.repository.findById(5L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> active(true)).isInstanceOf(PaymentTypeNotFoundException.class);
        assertThatThrownBy(() -> this.service.deletePaymentType(delete())).isInstanceOf(PaymentTypeNotFoundException.class);
    }

    private static PaymentTypeDeleteRequest delete() {
        return PaymentTypeDeleteRequest.builder().id(5L).build();
    }
}
