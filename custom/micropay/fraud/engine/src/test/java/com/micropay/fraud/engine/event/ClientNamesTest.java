/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.event;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ClientNamesTest {

    @Test
    void aPersonIsScreenedUnderAllTheirNames() {
        assertThat(ClientNames.fullName(" Jane ", null, "Doe", "ignored", "ignored")).isEqualTo("Jane Doe");
        assertThat(ClientNames.fullName("Jane", "A.", " ", null, null)).isEqualTo("Jane A.");
    }

    @Test
    void aCompanyUnderItsFullNameAndOtherwiseTheNameShown() {
        assertThat(ClientNames.fullName(null, "", null, " Ace Traders ", "Ace")).isEqualTo("Ace Traders");
        assertThat(ClientNames.fullName(null, null, null, " ", " Ace ")).isEqualTo("Ace");
        assertThat(ClientNames.fullName(null, null, null, null, " ")).isNull();
        assertThat(ClientNames.fullName(null, null, null, null, null)).isNull();
    }

    @Test
    void theLegalFormGivesTheParty() {
        assertThat(ClientNames.partyType(1L)).isEqualTo(PartyType.PERSON);
        assertThat(ClientNames.partyType(2L)).isEqualTo(PartyType.ENTITY);
        assertThat(ClientNames.partyType(3L)).isEqualTo(PartyType.UNKNOWN);
        assertThat(ClientNames.partyType(null)).isEqualTo(PartyType.UNKNOWN);
    }
}
