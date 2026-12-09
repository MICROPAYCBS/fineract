/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.security.service;

import org.apache.fineract.infrastructure.security.constants.TwoFactorConstants;
import org.apache.fineract.infrastructure.security.data.AuthenticatedOauthUserData;
import org.apache.fineract.infrastructure.security.data.AuthenticatedUserData;
import org.apache.fineract.useradministration.domain.AppUser;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

@Component
public class TwoFactorAuthResponseHelper {

    private final ObjectProvider<TwoFactorConfigurationService> twoFactorConfigurationService;

    public TwoFactorAuthResponseHelper(final ObjectProvider<TwoFactorConfigurationService> twoFactorConfigurationService) {
        this.twoFactorConfigurationService = twoFactorConfigurationService;
    }

    public AuthenticatedUserData apply(final AuthenticatedUserData data, final AppUser user, final boolean twoFactorRequired) {
        data.setTwoFactorAuthenticationRequired(twoFactorRequired);
        data.setTotpEnabled(user.isTotpEnabled());
        if (!twoFactorRequired) {
            data.setDeliveryMethod(null);
            data.setTotpEnrollmentRequired(false);
            return data;
        }
        final TwoFactorConfigurationService config = twoFactorConfigurationService.getIfAvailable();
        if (config == null) {
            data.setDeliveryMethod(null);
            data.setTotpEnrollmentRequired(false);
            return data;
        }
        final String deliveryMethod = config.getDeliveryMethod();
        data.setDeliveryMethod(deliveryMethod);
        data.setTotpEnrollmentRequired(TwoFactorConstants.TOTP_DELIVERY_METHOD_NAME.equals(deliveryMethod) && !user.isTotpEnabled());
        return data;
    }

    public AuthenticatedOauthUserData apply(final AuthenticatedOauthUserData data, final AppUser user, final boolean twoFactorRequired) {
        data.setTwoFactorAuthenticationRequired(twoFactorRequired);
        data.setTotpEnabled(user.isTotpEnabled());
        if (!twoFactorRequired) {
            data.setDeliveryMethod(null);
            data.setTotpEnrollmentRequired(false);
            return data;
        }
        final TwoFactorConfigurationService config = twoFactorConfigurationService.getIfAvailable();
        if (config == null) {
            data.setDeliveryMethod(null);
            data.setTotpEnrollmentRequired(false);
            return data;
        }
        final String deliveryMethod = config.getDeliveryMethod();
        data.setDeliveryMethod(deliveryMethod);
        data.setTotpEnrollmentRequired(TwoFactorConstants.TOTP_DELIVERY_METHOD_NAME.equals(deliveryMethod) && !user.isTotpEnabled());
        return data;
    }
}
