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

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import com.micropay.fineract.integrationtests.MicropayClientHelper;
import java.util.Collections;
import java.util.List;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.ClientFamilyMembersData;
import org.apache.fineract.client.models.FamilyMemberCreateRequest;
import org.apache.fineract.client.models.PostClientsFamilyMember;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostCodeValuesDataRequest;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.common.Utils;
import org.junit.jupiter.api.Test;

/** Family members sent with a new client follow the rules of the family member endpoint. */
public class ClientCreateFamilyMemberIntegrationTest extends FeignIntegrationTest {

    @Test
    void aMemberWithoutARequiredDetailStopsTheClientCreate() {
        final Long relationshipId = createRelationship();

        final CallFailedRuntimeException noRelationship = createExpectingError(new PostClientsFamilyMember().firstName("Ada"));
        assertThat(noRelationship.getStatus()).isEqualTo(400);
        assertThat(noRelationship.getMessage()).contains("relationshipId");

        final CallFailedRuntimeException noName = createExpectingError(
                new PostClientsFamilyMember().firstName(" ").relationshipId(relationshipId));
        assertThat(noName.getStatus()).isEqualTo(400);
        assertThat(noName.getMessage()).contains("firstName");

        final CallFailedRuntimeException unborn = createExpectingError(new PostClientsFamilyMember().firstName("Ada")
                .relationshipId(relationshipId).dateOfBirth("01 January 2199").dateFormat("dd MMMM yyyy").locale("en"));
        assertThat(unborn.getStatus()).isEqualTo(400);
        assertThat(unborn.getMessage()).contains("dateOfBirth");
    }

    @Test
    void aMemberWithBlankOptionalDetailsIsSaved() {
        final Long clientId = MicropayClientHelper.createClient(clientWith(
                new PostClientsFamilyMember().firstName("Ada").middleName("").mobileNumber("").age(0).relationshipId(createRelationship())))
                .getClientId();

        final List<ClientFamilyMembersData> members = ok(
                () -> fineractClient().clientFamilyMember().retrieveAllClientFamilyMembers(clientId));
        assertThat(members.stream().map(ClientFamilyMembersData::getFirstName).toList()).isEqualTo(List.of("Ada"));
        assertThat(members.getFirst().getAge()).isEqualTo(0L);
    }

    @Test
    void textsOfTheLongestAllowedLengthAreSaved() {
        final Long relationshipId = createRelationship();
        final String longest = "x".repeat(100);

        final Long clientId = MicropayClientHelper.createClient(clientWith(new PostClientsFamilyMember().firstName(longest)
                .middleName(longest).lastName(longest).qualification(longest).mobileNumber(longest).relationshipId(relationshipId)))
                .getClientId();
        ok(() -> fineractClient().clientFamilyMember().createClientFamilyMember(clientId, new FamilyMemberCreateRequest().firstName(longest)
                .middleName(longest).lastName(longest).qualification(longest).mobileNumber(longest).relationshipId(relationshipId)));

        final List<ClientFamilyMembersData> members = ok(
                () -> fineractClient().clientFamilyMember().retrieveAllClientFamilyMembers(clientId));
        assertThat(members.size()).isEqualTo(2);
        members.forEach(member -> assertThat(List.of(member.getFirstName(), member.getMiddleName(), member.getLastName(),
                member.getQualification(), member.getMobileNumber())).isEqualTo(Collections.nCopies(5, longest)));
    }

    private CallFailedRuntimeException createExpectingError(final PostClientsFamilyMember member) {
        final PostClientsRequest request = MicropayClientHelper.withOnboardingDefaults(clientWith(member));
        return fail(() -> fineractClient().clients().createClient(request));
    }

    private static PostClientsRequest clientWith(final PostClientsFamilyMember member) {
        final PostClientsRequest request = ClientRequestBuilders.defaultClient();
        request.setOfficeId(1L);
        return request.familyMembers(List.of(member));
    }

    private Long createRelationship() {
        return ok(() -> fineractClient().codeValues().createCodeValueByCodeName("RELATIONSHIP",
                new PostCodeValuesDataRequest().name(Utils.uniqueRandomStringGenerator("IT_", 8)).position(1).isActive(true)))
                .getSubResourceId();
    }
}
