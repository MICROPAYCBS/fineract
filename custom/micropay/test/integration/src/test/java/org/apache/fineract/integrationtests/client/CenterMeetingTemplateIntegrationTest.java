/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.client;

import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.util.List;
import org.apache.fineract.client.models.ClientData;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignCenterHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignGroupHelper;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.junit.jupiter.api.Test;

/** The centre meeting form lists the active clients of the centre's groups, each of them once. */
public class CenterMeetingTemplateIntegrationTest extends FeignIntegrationTest {

    @Test
    void aClientInTwoGroupsOfTheCentreIsListedOnce() {
        final FeignCenterHelper centers = new FeignCenterHelper(fineractClient());
        final FeignGroupHelper groups = new FeignGroupHelper(fineractClient());
        final PostClientsRequest request = ClientRequestBuilders.defaultClient();
        request.setOfficeId(1L);
        final Long clientId = MicropayClientHelper.createClient(request).getClientId();
        final Long firstGroup = groups.createActiveGroup().getGroupId();
        final Long secondGroup = groups.createActiveGroup().getGroupId();
        groups.associateClient(firstGroup, clientId);
        groups.associateClient(secondGroup, clientId);
        final Long centerId = centers.createActiveCenter().getResourceId();
        centers.associateGroups(centerId, List.of(firstGroup, secondGroup));

        final var template = ok(() -> fineractClient().meetings().retrieveTemplateMeeting("centers", centerId, (Long) null));

        assertThat(template.getClients().stream().map(ClientData::getId).toList()).isEqualTo(List.of(clientId));
    }
}
