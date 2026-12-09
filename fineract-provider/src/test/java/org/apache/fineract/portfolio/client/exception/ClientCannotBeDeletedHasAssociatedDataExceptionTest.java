/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.client.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.apache.fineract.portfolio.client.exception.ClientCannotBeDeletedHasAssociatedDataException.AssociatedDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ClientCannotBeDeletedHasAssociatedDataExceptionTest {

    private static final Long CLIENT_ID = 25L;

    @ParameterizedTest
    @EnumSource(AssociatedDataType.class)
    void fromForeignKeyConstraintName_mapsKnownConstraint(final AssociatedDataType type) {
        final String postgresMessage = "ERROR: update or delete on table \"m_client\" violates RESTRICT setting of foreign key constraint \""
                + type.foreignKeyConstraintName() + "\" on table \"example\"";

        assertEquals(type, AssociatedDataType.fromForeignKeyConstraintName(postgresMessage));
    }

    @Test
    void fromForeignKeyConstraintName_returnsNullForUnknownConstraint() {
        assertNull(AssociatedDataType.fromForeignKeyConstraintName("ERROR: unknown constraint"));
    }

    @Test
    void fromForeignKeyConstraintName_returnsNullForNullMessage() {
        assertNull(AssociatedDataType.fromForeignKeyConstraintName(null));
    }

    @ParameterizedTest
    @EnumSource(AssociatedDataType.class)
    void exceptionExposesSpecificErrorCodeAndMessage(final AssociatedDataType type) {
        final ClientCannotBeDeletedHasAssociatedDataException exception = new ClientCannotBeDeletedHasAssociatedDataException(CLIENT_ID,
                type);

        assertEquals(type.errorCode(), exception.getGlobalisationMessageCode());
        assertEquals(type.message(CLIENT_ID), exception.getDefaultUserMessage());
    }
}
