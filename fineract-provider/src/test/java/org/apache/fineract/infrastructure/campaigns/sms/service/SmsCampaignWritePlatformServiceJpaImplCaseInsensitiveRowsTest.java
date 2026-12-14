/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.infrastructure.campaigns.sms.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.github.mustachejava.DefaultMustacheFactory;
import com.github.mustachejava.Mustache;
import java.io.Reader;
import java.io.StringWriter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class SmsCampaignWritePlatformServiceJpaImplCaseInsensitiveRowsTest {

    @Test
    void toCaseInsensitiveRowsFindsCamelCaseKeys() {
        final Map<String, Object> row = new HashMap<>();
        row.put("mobileno", "+256700000001");
        row.put("firstname", "Jane");
        row.put("id", 5);

        final Map<String, Object> converted = SmsCampaignWritePlatformServiceJpaImpl.toCaseInsensitiveRows(List.of(row)).get(0);

        assertEquals("+256700000001", converted.get("mobileNo"));
        assertEquals(5, converted.get("ID"));
    }

    @Test
    void templateUsesCaseInsensitiveRow() {
        final Map<String, Object> row = new HashMap<>();
        row.put("mobileno", "+256700000001");
        row.put("firstname", "Jane");
        final Map<String, Object> converted = SmsCampaignWritePlatformServiceJpaImpl.toCaseInsensitiveRows(List.of(row)).get(0);

        final Mustache mustache = new DefaultMustacheFactory().compile(Reader.of("Hi {{firstName}} {{mobileNo}}"), "SmsCampaign");
        final StringWriter writer = new StringWriter();
        mustache.execute(writer, converted);

        assertEquals("Hi Jane +256700000001", writer.toString());
    }
}
