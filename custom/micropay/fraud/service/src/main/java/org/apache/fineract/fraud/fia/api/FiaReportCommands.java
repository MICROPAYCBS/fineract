/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.api;

import java.util.Locale;
import org.apache.fineract.commands.domain.CommandWrapper;
import org.apache.fineract.fraud.fia.service.FiaConstants;

/**
 * The commands of the FIA reports API, built here so the module needs no change to the shared command builder.
 */
final class FiaReportCommands {

    private FiaReportCommands() {}

    static CommandWrapper create(String json) {
        return wrap(FiaConstants.ACTION_CREATE, null, "/fia/reports", json);
    }

    static CommandWrapper update(Long id, String json) {
        return wrap(FiaConstants.ACTION_UPDATE, id, "/fia/reports/" + id, json);
    }

    static CommandWrapper delete(Long id) {
        return wrap(FiaConstants.ACTION_DELETE, id, "/fia/reports/" + id, "{}");
    }

    /** submit, approve, reject or markSubmitted. */
    static CommandWrapper step(String action, Long id, String json) {
        return wrap(action, id, "/fia/reports/" + id + "?command=" + action.toLowerCase(Locale.ROOT), json);
    }

    static CommandWrapper runLctr(String json) {
        return wrap(FiaConstants.LCTR_ENTITY, FiaConstants.ACTION_RUN, null, "/fia/reports/lctr/run", json);
    }

    private static CommandWrapper wrap(String action, Long entityId, String href, String json) {
        return wrap(FiaConstants.ENTITY, action, entityId, href, json);
    }

    private static CommandWrapper wrap(String entity, String action, Long entityId, String href, String json) {
        return new CommandWrapper(null, null, null, null, null, action, entity, entityId, null, href,
                json == null || json.isBlank() ? "{}" : json, null, null, null, null, null, null, null, null, null);
    }
}
