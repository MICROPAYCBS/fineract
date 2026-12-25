/**
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership. The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License. You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied. See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
/*
 * Modifications Copyright (c) 2026 Micropay. All rights reserved.
 *
 * Micropay has modified this file. Micropay's modifications are
 * proprietary and confidential and are not licensed under the Apache
 * License. See the LICENSE file in the root of this repository.
 */
package com.micropay.fineract.organisation.service;

import jakarta.validation.Valid;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.Strings;
import org.apache.fineract.infrastructure.core.exception.ErrorHandler;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeCreateRequest;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeCreateResponse;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeDeleteRequest;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeDeleteResponse;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeUpdateRequest;
import org.apache.fineract.portfolio.paymenttype.data.PaymentTypeUpdateResponse;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentType;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeHold;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeHoldRepository;
import org.apache.fineract.portfolio.paymenttype.domain.PaymentTypeRepository;
import org.apache.fineract.portfolio.paymenttype.exception.PaymentTypeNotFoundException;
import org.apache.fineract.portfolio.paymenttype.mapper.PaymentTypeCreateRequestMapper;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeReactivatedHandler;
import org.apache.fineract.portfolio.paymenttype.service.PaymentTypeWriteService;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;
import org.springframework.stereotype.Service;

@RequiredArgsConstructor
@Service
public class MicropayPaymentTypeWriteServiceImpl implements PaymentTypeWriteService {

    private final PaymentTypeRepository repository;
    private final PaymentTypeCreateRequestMapper createRequestMapper;
    private final PaymentTypeHoldRepository holdRepository;
    private final List<PaymentTypeReactivatedHandler> reactivationHandlers;

    @Override
    @CacheEvict(value = "payment_types", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('payment_types')")
    public PaymentTypeCreateResponse createPaymentType(@Valid PaymentTypeCreateRequest request) {
        final var paymentType = createRequestMapper.map(request);
        if (paymentType.getIsActive() == null) {
            paymentType.setIsActive(Boolean.TRUE);
        }

        repository.saveAndFlush(paymentType);
        if (Boolean.FALSE.equals(paymentType.getIsActive())) {
            openHold(paymentType);
        }

        return PaymentTypeCreateResponse.builder().resourceId(paymentType.getId()).build();
    }

    @Override
    @CacheEvict(value = "payment_types", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('payment_types')")
    public PaymentTypeUpdateResponse updatePaymentType(@Valid PaymentTypeUpdateRequest request) {
        try {
            final var paymentType = repository.findById(request.getId())
                    .orElseThrow(() -> new PaymentTypeNotFoundException(request.getId()));

            if (!Strings.CS.equals(request.getName(), paymentType.getName())) {
                paymentType.setName(request.getName());
            }
            // A field the request leaves out (null) keeps the stored value
            if (request.getDescription() != null && !Strings.CS.equals(request.getDescription(), paymentType.getDescription())) {
                paymentType.setDescription(request.getDescription());
            }
            if (request.getCodeName() != null && !Strings.CS.equals(request.getCodeName(), paymentType.getCodeName())) {
                paymentType.setCodeName(request.getCodeName());
            }
            if (request.getPosition() != null && !Objects.equals(request.getPosition(), paymentType.getPosition())) {
                paymentType.setPosition(request.getPosition());
            }
            if (request.getIsCashPayment() != null && !Objects.equals(request.getIsCashPayment(), paymentType.getIsCashPayment())) {
                paymentType.setIsCashPayment(request.getIsCashPayment());
            }
            if (request.getIsSystemDefined() != null && !Objects.equals(request.getIsSystemDefined(), paymentType.getIsSystemDefined())) {
                paymentType.setIsSystemDefined(request.getIsSystemDefined());
            }
            final boolean wasActive = !Boolean.FALSE.equals(paymentType.getIsActive());
            if (request.getIsActive() != null) {
                paymentType.setIsActive(request.getIsActive());
            }

            repository.saveAndFlush(paymentType);
            final boolean nowActive = !Boolean.FALSE.equals(paymentType.getIsActive());
            if (wasActive && !nowActive) {
                openHold(paymentType);
            } else if (!wasActive && nowActive) {
                closeHold(paymentType);
            }
        } catch (final JpaSystemException | DataIntegrityViolationException e) {
            throw ErrorHandler.getMappable(e, "error.msg.paymenttypes.unknown.data.integrity.issue",
                    "Unknown data integrity issue with resource.");
        }

        return PaymentTypeUpdateResponse.builder().resourceId(request.getId()).build();
    }

    @Override
    @CacheEvict(value = "payment_types", key = "T(org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil).getTenant().getTenantIdentifier().concat('payment_types')")
    public PaymentTypeDeleteResponse deletePaymentType(@Valid PaymentTypeDeleteRequest request) {
        final var paymentType = repository.findById(request.getId()).orElseThrow(() -> new PaymentTypeNotFoundException(request.getId()));

        try {
            // The periods it was inactive are its own, and would block deleting a type that was never used
            holdRepository.deleteAll(holdRepository.findAll((root, query, builder) -> builder.equal(root.get("paymentType"), paymentType)));
            repository.delete(paymentType);
            repository.flush();
        } catch (final JpaSystemException | DataIntegrityViolationException e) {
            final Throwable throwable = e.getMostSpecificCause();
            handleDataIntegrityIssues(throwable, e);
        }

        return PaymentTypeDeleteResponse.builder().resourceId(paymentType.getId()).build();
    }

    private void openHold(final PaymentType paymentType) {
        if (paymentType.getId() == null) {
            return;
        }
        if (this.holdRepository.findByPaymentType_IdAndEndedOnDateIsNull(paymentType.getId()).isPresent()) {
            return;
        }
        this.holdRepository.save(PaymentTypeHold.open(paymentType, DateUtils.getBusinessLocalDate()));
    }

    private void closeHold(final PaymentType paymentType) {
        this.holdRepository.findByPaymentType_IdAndEndedOnDateIsNull(paymentType.getId()).ifPresent(hold -> {
            hold.setEndedOnDate(DateUtils.getBusinessLocalDate());
            this.holdRepository.saveAndFlush(hold);
            for (final PaymentTypeReactivatedHandler handler : this.reactivationHandlers) {
                handler.onPaymentTypeReactivated(paymentType.getId());
            }
        });
    }

    private void handleDataIntegrityIssues(final Throwable realCause, final Exception dve) {
        // MySQL and PostgreSQL both say "foreign key constraint" when something still refers to the payment type
        if (realCause.getMessage() != null && realCause.getMessage().contains("foreign key constraint")) {
            throw new PlatformDataIntegrityException("error.msg.payment.type.association.exist",
                    "This payment type is in use and cannot be deleted. Make it inactive instead.");
        }

        throw ErrorHandler.getMappable(dve, "error.msg.paymenttypes.unknown.data.integrity.issue",
                "Unknown data integrity issue with resource.");
    }
}
