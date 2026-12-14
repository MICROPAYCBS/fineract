/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.integrationtests;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;
import static org.apache.fineract.client.feign.util.FeignCalls.ok;

import java.util.Collections;
import org.apache.fineract.client.feign.FineractFeignClient;
import org.apache.fineract.client.feign.services.ClientContactApi;
import org.apache.fineract.client.feign.util.CallFailedRuntimeException;
import org.apache.fineract.client.models.ClientContactData;
import org.apache.fineract.client.models.ClientIdentifierData;
import org.apache.fineract.client.models.ClientTextSearch;
import org.apache.fineract.client.models.DeleteClientsClientIdResponse;
import org.apache.fineract.client.models.GetClientsClientIdAccountsResponse;
import org.apache.fineract.client.models.GetClientsClientIdResponse;
import org.apache.fineract.client.models.PageClientSearchData;
import org.apache.fineract.client.models.PagedRequestClientTextSearch;
import org.apache.fineract.client.models.PostClientsClientIdRequest;
import org.apache.fineract.client.models.PostClientsClientIdResponse;
import org.apache.fineract.client.models.PostClientsRequest;
import org.apache.fineract.client.models.PostClientsResponse;
import org.apache.fineract.client.models.PutClientsClientIdRequest;
import org.apache.fineract.client.models.PutClientsClientIdResponse;
import org.apache.fineract.integrationtests.client.feign.modules.ClientRequestBuilders;
import org.apache.fineract.integrationtests.client.feign.modules.LoanTestData;
import org.apache.fineract.integrationtests.common.Utils;

public class MicropayFeignClientHelper {

    private static final String ACTIVATE_COMMAND = "activate";
    private static final String SUBMIT_COMMAND = "submit";
    private static final String CLOSE_COMMAND = "close";
    private static final String REJECT_COMMAND = "reject";
    private static final String REACTIVATE_COMMAND = "reactivate";
    private static final String WITHDRAW_COMMAND = "withdraw";
    private static final String UNDO_REJECTION_COMMAND = "undoRejection";
    private static final String UNDO_WITHDRAWAL_COMMAND = "undoWithdrawal";

    private final FineractFeignClient fineractClient;

    public MicropayFeignClientHelper(FineractFeignClient fineractClient) {
        this.fineractClient = fineractClient;
    }

    public Long createClient() {
        return createClient(Utils.dateFormatter.format(Utils.getLocalDateOfTenant()));
    }

    public Long createClient(String activationDate) {
        String externalId = Utils.randomStringGenerator("EXT_", 7);

        PostClientsRequest request = new PostClientsRequest()//
                .officeId(1L)//
                .legalFormId(1L)//
                .firstname(Utils.randomFirstNameGenerator())//
                .lastname(Utils.randomLastNameGenerator())//
                .externalId(externalId)//
                .active(true)//
                .activationDate(activationDate)//
                .dateFormat(LoanTestData.DATETIME_PATTERN)//
                .locale(LoanTestData.LOCALE);

        return createClient(request).getClientId();
    }

    public PostClientsResponse createClient(PostClientsRequest request) {
        // Micropay: person clients need at least one identifier
        return ok(() -> fineractClient.clients().createClient(MicropayClientHelper.withOnboardingDefaults(request)));
    }

    public PostClientsResponse createClientPending() {
        return createClientPending(Utils.dateFormatter.format(Utils.getLocalDateOfTenant()));
    }

    public PostClientsResponse createClientPending(String submittedOnDate) {
        return createClientPending(ClientRequestBuilders.createPendingClient(submittedOnDate));
    }

    public PostClientsResponse createClientPending(PostClientsRequest request) {
        PostClientsResponse draft = ok(() -> fineractClient.clients().createClient(MicropayClientHelper.withOnboardingDefaults(request)));
        submitClient(draft.getClientId());
        return draft;
    }

    public PostClientsResponse createClientDraft() {
        return createClientDraft(Utils.dateFormatter.format(Utils.getLocalDateOfTenant()));
    }

    public PostClientsResponse createClientDraft(String submittedOnDate) {
        return ok(() -> fineractClient.clients()
                .createClient(MicropayClientHelper.withOnboardingDefaults(ClientRequestBuilders.createPendingClient(submittedOnDate))));
    }

    public PostClientsClientIdResponse submitClient(Long clientId) {
        return ok(() -> fineractClient.clients().handleCommandClient(clientId, new PostClientsClientIdRequest(), SUBMIT_COMMAND));
    }

    public CallFailedRuntimeException activateClientExpectingError(Long clientId, PostClientsClientIdRequest request) {
        return fail(() -> fineractClient.clients().handleCommandClient(clientId, request, ACTIVATE_COMMAND));
    }

    public GetClientsClientIdResponse getClient(Long clientId) {
        return ok(() -> fineractClient.clients().retrieveOneClient(clientId, Collections.emptyMap()));
    }

    public CallFailedRuntimeException getClientExpectingError(Long clientId) {
        return fail(() -> fineractClient.clients().retrieveOneClient(clientId, Collections.emptyMap()));
    }

    public GetClientsClientIdAccountsResponse getClientAccounts(Long clientId) {
        return ok(() -> fineractClient.clients().retrieveAllClientAccounts(clientId));
    }

    public PageClientSearchData searchClients(String text) {
        ClientTextSearch clientTextSearch = new ClientTextSearch();
        clientTextSearch.setText(text);
        PagedRequestClientTextSearch request = new PagedRequestClientTextSearch();
        request.setRequest(clientTextSearch);
        return ok(() -> fineractClient.clientSearchV2().searchClientsByText(request));
    }

    public PostClientsClientIdResponse activateClient(Long clientId, PostClientsClientIdRequest request) {
        return ok(() -> fineractClient.clients().handleCommandClient(clientId, request, ACTIVATE_COMMAND));
    }

    public PostClientsClientIdResponse closeClient(Long clientId, PostClientsClientIdRequest request) {
        return ok(() -> fineractClient.clients().handleCommandClient(clientId, request, CLOSE_COMMAND));
    }

    public PostClientsClientIdResponse rejectClient(Long clientId, PostClientsClientIdRequest request) {
        return ok(() -> fineractClient.clients().handleCommandClient(clientId, request, REJECT_COMMAND));
    }

    public PostClientsClientIdResponse reactivateClient(Long clientId, PostClientsClientIdRequest request) {
        return ok(() -> fineractClient.clients().handleCommandClient(clientId, request, REACTIVATE_COMMAND));
    }

    public PostClientsClientIdResponse withdrawClient(Long clientId, PostClientsClientIdRequest request) {
        return ok(() -> fineractClient.clients().handleCommandClient(clientId, request, WITHDRAW_COMMAND));
    }

    public PostClientsClientIdResponse undoRejectClient(Long clientId, PostClientsClientIdRequest request) {
        return ok(() -> fineractClient.clients().handleCommandClient(clientId, request, UNDO_REJECTION_COMMAND));
    }

    public PostClientsClientIdResponse undoWithdrawnClient(Long clientId, PostClientsClientIdRequest request) {
        return ok(() -> fineractClient.clients().handleCommandClient(clientId, request, UNDO_WITHDRAWAL_COMMAND));
    }

    public PutClientsClientIdResponse updateClient(Long clientId, PutClientsClientIdRequest request) {
        return ok(() -> fineractClient.clients().updateClient(clientId, request));
    }

    public DeleteClientsClientIdResponse deleteClient(Long clientId) {
        // Micropay refuses to delete a client that still has identifiers or contacts
        // (error.msg.client.cannot.be.deleted.has.*), and every client created through these helpers has them, so
        // remove them first.
        final ClientContactApi contacts = fineractClient.create(ClientContactApi.class);
        for (ClientContactData contact : ok(() -> contacts.retrieveAllClientContacts(clientId))) {
            ok(() -> contacts.deleteClientContact(clientId, contact.getId()));
        }
        for (ClientIdentifierData identifier : ok(() -> fineractClient.clientIdentifier().retrieveAllClientIdentifiers(clientId))) {
            ok(() -> fineractClient.clientIdentifier().deleteClientIdentifier(clientId, identifier.getId()));
        }
        return ok(() -> fineractClient.clients().deleteClient(clientId));
    }
}
