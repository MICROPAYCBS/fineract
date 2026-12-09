/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.workflow.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.aspectj.lang.ProceedingJoinPoint;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TerminalStageExecutionAspectTest {

    @Mock
    private ProceedingJoinPoint joinPoint;

    @Mock
    private TerminalStageExecution terminalStageExecution;

    @InjectMocks
    private TerminalStageExecutionAspect aspect;

    @Test
    void successfulCommandCompletesArmedTerminalStage() {
        stubProceedResult("approved");

        final Object result = this.aspect.completeTerminalStageAfterCommandSucceeds(this.joinPoint);

        assertEquals("approved", result);
        verify(this.terminalStageExecution).completeIfArmed();
        verify(this.terminalStageExecution, never()).disarm();
    }

    @Test
    void failedExecutionDoesNotCompleteTheTerminalStage() {
        stubProceedFailure(new IllegalStateException("business rule"));

        assertThrows(IllegalStateException.class, () -> this.aspect.completeTerminalStageAfterCommandSucceeds(this.joinPoint));

        verify(this.terminalStageExecution).disarm();
        verify(this.terminalStageExecution, never()).completeIfArmed();
    }

    private void stubProceedResult(final Object result) {
        try {
            when(this.joinPoint.proceed()).thenReturn(result);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    private void stubProceedFailure(final RuntimeException failure) {
        try {
            when(this.joinPoint.proceed()).thenThrow(failure);
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }
}
