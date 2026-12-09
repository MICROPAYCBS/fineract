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

import static org.apache.fineract.workflow.api.WorkflowApiConstants.MODULE_ENABLED_PROPERTY;

import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Marks a terminal workflow instance completed only after the held command has been executed.
 *
 * <p>
 * The stage update commits inside processCheckerApprove, which returns before approveEntry runs the command. Completing
 * the instance in that earlier transaction would leave it completed when execution fails and the command is still
 * awaiting approval.
 */
@Aspect
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class TerminalStageExecutionAspect {

    private final TerminalStageExecution terminalStageExecution;

    @Around("execution(* org.apache.fineract.commands.service.PortfolioCommandSourceWritePlatformService+.approveEntry(..))")
    public Object completeTerminalStageAfterCommandSucceeds(final ProceedingJoinPoint joinPoint) {
        final Object result = proceedAndDisarmOnFailure(joinPoint);
        this.terminalStageExecution.completeIfArmed();
        return result;
    }

    private Object proceedAndDisarmOnFailure(final ProceedingJoinPoint joinPoint) {
        try {
            return joinPoint.proceed();
        } catch (RuntimeException e) {
            this.terminalStageExecution.disarm();
            throw e;
        } catch (Throwable e) {
            this.terminalStageExecution.disarm();
            throw new RuntimeException(e);
        }
    }
}
