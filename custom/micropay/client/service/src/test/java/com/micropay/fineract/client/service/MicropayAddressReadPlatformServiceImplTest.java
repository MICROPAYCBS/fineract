/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.client.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.endsWith;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.apache.fineract.infrastructure.codes.data.CodeValueData;
import org.apache.fineract.infrastructure.codes.service.CodeValueReadPlatformService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.address.data.AddressData;
import org.apache.fineract.portfolio.address.filter.ClientAddressSearchParam;
import org.apache.fineract.portfolio.client.domain.ClientRepositoryWrapper;
import org.apache.fineract.portfolio.client.exception.ClientNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

/** Reading a client's addresses: which query each combination of filters runs, and how a row is read. */
@ExtendWith(MockitoExtension.class)
class MicropayAddressReadPlatformServiceImplTest {

    private static final long CLIENT_ID = 21L;
    private static final long HOME = 3L;

    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private PlatformSecurityContext context;
    @Mock
    private CodeValueReadPlatformService codeValues;
    @Mock
    private ClientRepositoryWrapper clients;

    private MicropayAddressReadPlatformServiceImpl service;

    @BeforeEach
    void setUp() {
        this.service = new MicropayAddressReadPlatformServiceImpl(this.jdbcTemplate, this.context, this.codeValues, this.clients);
        lenient().when(this.context.officeHierarchy()).thenReturn(".2.");
    }

    private static RowMapper<AddressData> anyMapper() {
        return ArgumentMatchers.any();
    }

    private static AddressData address(final long id) {
        return AddressData.instance1(id, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null, null);
    }

    /** The addresses the query with this condition finds, for these arguments. */
    private List<AddressData> found(final long id, final String condition, final Object... args) {
        final List<AddressData> addresses = List.of(address(id));
        lenient().when(this.jdbcTemplate.query(endsWith(condition), anyMapper(), eq(args))).thenReturn(addresses);
        return addresses;
    }

    @Test
    void eachCombinationOfFiltersFindsItsAddresses() {
        final List<AddressData> all = found(1L, " and ca.client_id=? order by ca.is_primary desc, addr.id", CLIENT_ID);
        final List<AddressData> homes = found(2L, " and ca.client_id=? and ca.address_type_id=?", CLIENT_ID, HOME);
        final List<AddressData> activeHomes = found(3L, " and ca.client_id=? and ca.address_type_id=? and ca.is_active=?", CLIENT_ID, HOME,
                true);
        final List<AddressData> inactive = found(4L, " and ca.client_id=? and ca.is_active=?", CLIENT_ID, false);

        assertThat(this.service.retrieveBySearchParam(new ClientAddressSearchParam(CLIENT_ID, 0L, null))).isEqualTo(all);
        assertThat(this.service.retrieveBySearchParam(new ClientAddressSearchParam(CLIENT_ID, HOME, null))).isEqualTo(homes);
        assertThat(this.service.retrieveBySearchParam(new ClientAddressSearchParam(CLIENT_ID, HOME, "true"))).isEqualTo(activeHomes);
        assertThat(this.service.retrieveBySearchParam(new ClientAddressSearchParam(CLIENT_ID, 0L, "false"))).isEqualTo(inactive);
    }

    @Test
    void addressesOfAClientTheUserMayNotOpenAreNotRead() {
        when(this.clients.getClientByClientIdAndHierarchy(CLIENT_ID, ".2.%")).thenThrow(new ClientNotFoundException(CLIENT_ID));

        assertThrows(ClientNotFoundException.class, () -> this.service.retrieveAllClientAddress(CLIENT_ID));
        assertThrows(ClientNotFoundException.class, () -> this.service.retrieveAddressbyType(CLIENT_ID, HOME));
        assertThrows(ClientNotFoundException.class, () -> this.service.retrieveAddressbyTypeAndStatus(CLIENT_ID, HOME, "true"));
        assertThrows(ClientNotFoundException.class, () -> this.service.retrieveAddressbyStatus(CLIENT_ID, "true"));

        verifyNoInteractions(this.jdbcTemplate);
    }

    /** The staff app refuses to save an address whose country is 0. */
    @Test
    void aMissingRegionAndCountryAreReadAsNone() throws SQLException {
        this.service.retrieveAllClientAddress(CLIENT_ID);
        this.service.retrieveAddressFields(CLIENT_ID);
        final ArgumentCaptor<RowMapper<AddressData>> mappers = ArgumentCaptor.captor();
        verify(this.jdbcTemplate, times(2)).query(any(String.class), mappers.capture(), any(Object[].class));

        for (final RowMapper<AddressData> mapper : mappers.getAllValues()) {
            final AddressData address = mapper.mapRow(new RowStub(new HashMap<>(Map.of("id", 1L))).resultSet(), 0);

            assertThat(address).extracting("stateProvinceId", "countryId").containsOnlyNulls();
        }
    }

    @Test
    void aRowIsReadWithItsTypePlaceAndDates() throws SQLException {
        this.service.retrieveAllClientAddress(CLIENT_ID);
        final ArgumentCaptor<String> sql = ArgumentCaptor.captor();
        final ArgumentCaptor<RowMapper<AddressData>> mapper = ArgumentCaptor.captor();
        verify(this.jdbcTemplate).query(sql.capture(), mapper.capture(), any(Object[].class));
        final Map<String, Object> values = new HashMap<>();
        values.put("id", 1L);
        values.put("client_id", CLIENT_ID);
        values.put("client_address_id", 9L);
        values.put("addresstyp", HOME);
        values.put("addressType", "Home");
        values.put("is_active", true);
        values.put("is_primary", true);
        values.put("street", "Main Street");
        values.put("town_village", "Ntinda");
        values.put("city", "Kampala");
        values.put("country_id", 256L);
        values.put("country_name", "Uganda");
        values.put("latitude", new BigDecimal("0.35"));
        values.put("created_on", Date.valueOf("2026-01-10"));
        final RowStub row = new RowStub(values);

        final AddressData address = mapper.getValue().mapRow(row.resultSet(), 0);

        assertThat(address).extracting("addressId", "clientID", "clientAddressId", "addressTypeId", "addressType", "isActive", "isPrimary")
                .containsExactly(1L, CLIENT_ID, 9L, HOME, "Home", true, true);
        assertThat(address)
                .extracting("street", "townVillage", "city", "countryId", "countryName", "stateName", "latitude", "createdOn", "updatedOn")
                .containsExactly("Main Street", "Ntinda", "Kampala", 256L, "Uganda", null, new BigDecimal("0.35"),
                        LocalDate.of(2026, 1, 10), null);
        assertThat(row.columnsMissingFrom(sql.getValue())).isEmpty();
    }

    @Test
    void theOptionsComeFromTheirCodes() {
        final CodeValueData uganda = mock(CodeValueData.class);
        final CodeValueData central = mock(CodeValueData.class);
        final CodeValueData home = mock(CodeValueData.class);
        when(this.codeValues.retrieveCodeValuesByCode(anyString())).thenAnswer(call -> switch (call.<String>getArgument(0)) {
            case "COUNTRY" -> List.of(uganda);
            case "STATE" -> List.of(central);
            case "ADDRESS_TYPE" -> List.of(home);
            default -> List.of();
        });

        assertThat(this.service.retrieveTemplate()).extracting("countryIdOptions", "stateProvinceIdOptions", "addressTypeIdOptions")
                .containsExactly(List.of(uganda), List.of(central), List.of(home));
    }
}
