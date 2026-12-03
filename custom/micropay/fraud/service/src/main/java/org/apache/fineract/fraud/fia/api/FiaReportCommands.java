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
