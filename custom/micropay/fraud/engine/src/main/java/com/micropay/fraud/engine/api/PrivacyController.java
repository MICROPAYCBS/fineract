/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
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
