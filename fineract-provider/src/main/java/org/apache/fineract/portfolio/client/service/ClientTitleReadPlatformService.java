/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.service;

import java.util.List;
import org.apache.fineract.portfolio.client.data.ClientTitleData;

public interface ClientTitleReadPlatformService {

    List<ClientTitleData> retrieveAll();

    ClientTitleData retrieveOne(Long clientTitleId);

    List<ClientTitleData> retrieveActiveForClientDropdown();
}
