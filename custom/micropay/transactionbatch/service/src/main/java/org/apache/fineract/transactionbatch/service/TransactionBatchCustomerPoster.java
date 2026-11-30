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
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements. Licensed under the Apache License, Version 2.0.
 */
package org.apache.fineract.transactionbatch.service;

import static org.apache.fineract.transactionbatch.api.TransactionBatchApiConstants.MODULE_ENABLED_PROPERTY;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.micropay.fineract.infrastructure.interbranch.MicropayCrossBranchTransactionAccessService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformService;
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItem;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Customer line through glToSavings or savingsToGl. The GL is clearing on a normal post and suspense on a repair.
 *
 * <p>
 * Savings transaction external ids are unique across the tenant ({@code uk_m_sat_external_id}), so each posting uses
 * its own id ({@code TB-{batch}-{run}-{item}}, {@code TBR-...} on repair), never the line reference: a recurring line
 * posts once per run and a repair posts again. The line reference goes in the transaction note.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class TransactionBatchCustomerPoster {

    private final SavingsAccountWritePlatformService savingsAccountWritePlatformService;
    private final MicropayCrossBranchTransactionAccessService crossBranch;
    private final OfficeRepositoryWrapper officeRepository;
    private final FromJsonHelper jsonHelper;
    private final TransactionBatchAccess access;
    private final TransactionBatchAccountRules accountRules;

    public Long post(final TransactionBatch batch, final TransactionBatchItem item, final Long glAccountId, final LocalDate date,
            final String externalId) {
        this.access.requireCrossBranchServicingForPosting(batch.getOfficeId(), this.accountRules.postingOfficeId(batch, item));
        final Office origin = this.officeRepository.findOneWithNotFoundDetection(batch.getOfficeId());
        final JsonCommand command = command(item, glAccountId, date, externalId);
        // The batch's branch services every customer line, sub-branches included, so the clearing (or suspense) entry
        // stays
        // in the batch's branch and inter-branch entries bridge to the customer's branch.
        final CommandProcessingResult result = this.crossBranch.withForcedServicingOffice(origin,
                () -> item.isDebit() ? this.savingsAccountWritePlatformService.savingsToGl(item.getSavingsAccountId(), command)
                        : this.savingsAccountWritePlatformService.glToSavings(item.getSavingsAccountId(), command));
        return result.getResourceId();
    }

    static String note(final TransactionBatchItem item) {
        final String reference = item.getReference();
        final String narrative = item.getNarrative();
        if (reference == null || reference.isBlank()) {
            return narrative;
        }
        return narrative == null || narrative.isBlank() ? "Ref " + reference : narrative + " (Ref " + reference + ")";
    }

    JsonCommand command(final TransactionBatchItem item, final Long glAccountId, final LocalDate date, final String externalId) {
        final JsonObject body = new JsonObject();
        body.addProperty("locale", "en");
        body.addProperty("dateFormat", "yyyy-MM-dd");
        body.addProperty("transactionDate", date.toString());
        body.addProperty("transactionAmount", item.getAmount());
        body.addProperty("glAccountId", glAccountId);
        body.addProperty("note", note(item));
        body.addProperty("externalId", externalId);
        final String json = body.toString();
        final JsonElement parsed = this.jsonHelper.parse(json);
        return JsonCommand.from(json, parsed, this.jsonHelper, null, null, null, null, null, null, item.getSavingsAccountId(), null, null,
                null, null, null, null, null);
    }
}
