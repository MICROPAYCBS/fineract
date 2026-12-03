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
package com.micropay.fraud.engine.api;

import com.micropay.fraud.engine.privacy.ClientPrivacyService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * For Fineract's erasure of a customer's personal data: open alerts block an erasure, and an erased customer's name and
 * notes are scrubbed here too. Requires the X-API-Key header (see {@link ApiKeyFilter}).
 */
@RestController
@RequestMapping("/api/v1/privacy/clients/{clientId}")
@RequiredArgsConstructor
public class PrivacyController {

    private final ClientPrivacyService privacyService;

    @GetMapping("/alerts")
    public ClientPrivacyService.ClientAlerts openAlerts(@PathVariable long clientId,
            @RequestParam(defaultValue = "default") String tenantId) {
        return privacyService.openAlerts(tenantId, clientId);
    }

    @PostMapping("/scrub")
    public ClientPrivacyService.ScrubResult scrub(@PathVariable long clientId, @RequestParam(defaultValue = "default") String tenantId) {
        return privacyService.scrub(tenantId, clientId);
    }
}
