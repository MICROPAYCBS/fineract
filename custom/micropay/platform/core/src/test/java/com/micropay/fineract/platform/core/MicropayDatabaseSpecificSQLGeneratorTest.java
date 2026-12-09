/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.platform.core;

import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.RoutingDataSource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

class MicropayDatabaseSpecificSQLGeneratorTest {

    private final DatabaseTypeResolver databaseTypeResolver = Mockito.mock(DatabaseTypeResolver.class);
    private final RoutingDataSource dataSource = Mockito.mock(RoutingDataSource.class);
    private final DatabaseSpecificSQLGenerator databaseSpecificSQLGenerator = new DatabaseSpecificSQLGenerator(databaseTypeResolver,
            dataSource);

    @Test
    void testCaseInsensitiveLikeOnPostgreSQL() {
        Mockito.when(databaseTypeResolver.isPostgreSQL()).thenReturn(true);
        Mockito.when(databaseTypeResolver.isMySQL()).thenReturn(false);
        Assertions.assertEquals("c.display_name ILIKE :search", databaseSpecificSQLGenerator.caseInsensitiveLike("c.display_name"));
    }

    @Test
    void testCaseInsensitiveLikeOnMySQL() {
        Mockito.when(databaseTypeResolver.isPostgreSQL()).thenReturn(false);
        Mockito.when(databaseTypeResolver.isMySQL()).thenReturn(true);
        Assertions.assertEquals("LOWER(c.display_name) LIKE LOWER(:search)",
                databaseSpecificSQLGenerator.caseInsensitiveLike("c.display_name"));
    }
}
