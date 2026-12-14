/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.accounting;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Calendar;
import org.apache.fineract.accounting.glaccount.domain.GLAccountType;
import org.apache.fineract.accounting.glaccount.domain.GLAccountUsage;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.PostGLAccountsRequest;
import org.apache.fineract.client.models.PostGLAccountsResponse;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGlobalConfigurationHelper;
import org.apache.fineract.integrationtests.common.FineractFeignClientHelper;
import org.apache.fineract.integrationtests.common.MicropayConfigurationNames;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

public class StructuredGlAccountCodeIntegrationTest {

    private final FeignGlobalConfigurationHelper globalConfigurationHelper = new FeignGlobalConfigurationHelper(
            FineractFeignClientHelper.getFineractFeignClient());
    private final FeignAccountHelper accountHelper = new FeignAccountHelper(FineractFeignClientHelper.getFineractFeignClient());

    @BeforeEach
    void enableStructuredGlCodes() {
        globalConfigurationHelper.manageConfigurations(MicropayConfigurationNames.ENFORCE_STRUCTURED_GL_CODES, true);
    }

    @AfterEach
    void disableStructuredGlCodes() {
        globalConfigurationHelper.manageConfigurations(MicropayConfigurationNames.ENFORCE_STRUCTURED_GL_CODES, false);
    }

    @Test
    void rejectsInvalidGlCodeWhenStructuredEnforcementEnabled() {
        String uniqueName = Utils.uniqueRandomStringGenerator("GL_INVALID" + Calendar.getInstance().getTimeInMillis(), 5);
        CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> accountHelper.createGLAccount(new PostGLAccountsRequest().type(GLAccountType.INCOME.getValue()).glCode("5100")
                        .manualEntriesAllowed(true).usage(1).description(uniqueName).name(uniqueName)));
        assertTrue(exception.getMessage().contains("error.msg.glaccount.glcode.invalid.format")
                || exception.getMessage().contains("error.msg.glaccount.glcode.category.mismatch"));
    }

    @Test
    void acceptsValidStructuredGlCodeWhenEnforcementEnabled() {
        String uniqueName = Utils.uniqueRandomStringGenerator("GL_VALID" + Calendar.getInstance().getTimeInMillis(), 5);
        String glCode = "4" + String.format("%05d", Calendar.getInstance().getTimeInMillis() % 100000);
        final PostGLAccountsResponse newAccount = accountHelper
                .createGLAccount(new PostGLAccountsRequest().type(GLAccountType.INCOME.getValue()).glCode(glCode).manualEntriesAllowed(true)
                        .usage(1).description(uniqueName).name(uniqueName)); // no tagId: IncomeAccountTags code values
                                                                             // are tenant data, not part of this check
        Assertions.assertNotNull(newAccount.getResourceId());
        accountHelper.deleteGLAccount(newAccount.getResourceId());
    }

    @Test
    void acceptsChildGlCodeMatchingHeaderStem() {
        String headerName = Utils.uniqueRandomStringGenerator("GL_HDR" + Calendar.getInstance().getTimeInMillis(), 5);
        String childName = Utils.uniqueRandomStringGenerator("GL_CHD" + Calendar.getInstance().getTimeInMillis(), 5);
        String headerGlCode = "110000";

        final PostGLAccountsResponse header = accountHelper
                .createGLAccount(new PostGLAccountsRequest().type(GLAccountType.ASSET.getValue()).glCode(headerGlCode)
                        .manualEntriesAllowed(false).usage(GLAccountUsage.HEADER.getValue()).description(headerName).name(headerName));

        final PostGLAccountsResponse child = accountHelper.createGLAccount(
                new PostGLAccountsRequest().type(GLAccountType.ASSET.getValue()).glCode("110001").manualEntriesAllowed(true)
                        .usage(GLAccountUsage.DETAIL.getValue()).parentId(header.getResourceId()).description(childName).name(childName));

        Assertions.assertNotNull(child.getResourceId());
        accountHelper.deleteGLAccount(child.getResourceId());
        accountHelper.deleteGLAccount(header.getResourceId());
    }

    @Test
    void rejectsChildGlCodeNotMatchingHeaderStem() {
        String headerName = Utils.uniqueRandomStringGenerator("GL_HDR" + Calendar.getInstance().getTimeInMillis(), 5);
        String childName = Utils.uniqueRandomStringGenerator("GL_CHD" + Calendar.getInstance().getTimeInMillis(), 5);
        String headerGlCode = "110000";

        final PostGLAccountsResponse header = accountHelper
                .createGLAccount(new PostGLAccountsRequest().type(GLAccountType.ASSET.getValue()).glCode(headerGlCode)
                        .manualEntriesAllowed(false).usage(GLAccountUsage.HEADER.getValue()).description(headerName).name(headerName));

        CallFailedRuntimeException exception = assertThrows(CallFailedRuntimeException.class,
                () -> accountHelper.createGLAccount(new PostGLAccountsRequest().type(GLAccountType.ASSET.getValue()).glCode("120001")
                        .manualEntriesAllowed(true).usage(GLAccountUsage.DETAIL.getValue()).parentId(header.getResourceId())
                        .description(childName).name(childName)));
        assertTrue(exception.getMessage().contains("error.msg.glaccount.glcode.header.mismatch"));

        accountHelper.deleteGLAccount(header.getResourceId());
    }
}
