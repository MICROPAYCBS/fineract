/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.useradministration.domain;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.apache.fineract.infrastructure.core.service.PlatformEmailSendException;
import org.apache.fineract.infrastructure.core.service.PlatformEmailService;
import org.apache.fineract.infrastructure.security.service.PlatformPasswordEncoder;
import org.apache.fineract.organisation.office.domain.Office;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JpaUserDomainServiceTest {

    @Mock
    private AppUserRepository userRepository;
    @Mock
    private PlatformPasswordEncoder passwordEncoder;
    @Mock
    private PlatformEmailService emailService;
    @Mock
    private PlatformTransactionManager transactionManager;
    @InjectMocks
    private JpaUserDomainService service;
    @Mock
    private AppUser user;
    @Mock
    private Office office;

    @BeforeEach
    void setUp() {
        when(user.getOffice()).thenReturn(office);
        when(office.getName()).thenReturn("Head Office");
        when(user.getFirstname()).thenReturn("Jane");
        when(user.getEmail()).thenReturn("jane@example.org");
        when(user.getUsername()).thenReturn("jane");
        when(user.getPassword()).thenReturn("generated");
        when(passwordEncoder.encode(user)).thenReturn("encoded");
    }

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clear();
    }

    /** A user who still has to be approved is rolled back, and must not receive a password. */
    @Test
    void thePasswordIsEmailedOnlyOnceTheUserIsSaved() {
        TransactionSynchronizationManager.initSynchronization();

        service.create(user, true);

        verify(user).updatePassword("encoded");
        verifyNoInteractions(emailService);
        TransactionSynchronizationUtils.triggerAfterCommit();
        verify(emailService).sendToUserAccount("Head Office", "Jane", "jane@example.org", "jane", "generated");
    }

    @Test
    void noEmailIsSentWhenItIsNotAskedFor() {
        service.create(user, false);

        verify(userRepository).saveAndFlush(user);
        verifyNoInteractions(emailService);
    }

    @Test
    void aMailProblemDoesNotFailTheRequest() {
        doThrow(new PlatformEmailSendException(new IllegalStateException("mail server down"))).when(emailService).sendToUserAccount(any(),
                any(), any(), any(), any());

        assertThatCode(() -> service.create(user, true)).doesNotThrowAnyException();
    }
}
