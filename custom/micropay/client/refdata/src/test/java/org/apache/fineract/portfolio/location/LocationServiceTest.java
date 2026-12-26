/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.location;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.file.Path;
import java.util.UUID;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.portfolio.location.api.LocationApiResource;
import org.apache.fineract.portfolio.location.service.LocationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

/** The location list, on an in-memory database that holds the data file the migration loads. */
class LocationServiceTest {

    private static final Path DATA_FILE = Path
            .of("..", "..", "platform", "db", "src", "main", "resources", "db", "custom-data", "uganda_locations_2026_12.csv")
            .toAbsolutePath();

    private final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
    private JdbcTemplate jdbc;
    private LocationService service;

    @BeforeEach
    void setUp() {
        useTenant("default");
        this.jdbc = new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID() + ";DB_CLOSE_DELAY=-1"));
        this.jdbc.execute("CREATE TABLE m_location (code VARCHAR(30) PRIMARY KEY, parent_code VARCHAR(30) REFERENCES m_location(code),"
                + " location_type VARCHAR(20) NOT NULL, name VARCHAR(100) NOT NULL)");
        this.jdbc.execute("INSERT INTO m_location SELECT code, parent_code, location_type, name FROM CSVREAD('" + DATA_FILE
                + "', NULL, 'charset=UTF-8 null=NULL')");
        this.jdbc.execute("CREATE INDEX location_name ON m_location(name)");
        this.jdbc.execute("CREATE TABLE m_code_value (id INT PRIMARY KEY, code_value VARCHAR(100))");
        this.jdbc.execute("INSERT INTO m_code_value VALUES (1, 'Central'), (4, 'Western')");
        this.jdbc.execute(
                "CREATE TABLE m_address (id BIGINT PRIMARY KEY, state_province_id INT, city VARCHAR(100), county_district VARCHAR(100),"
                        + " address_line_1 VARCHAR(100), address_line_2 VARCHAR(100), town_village VARCHAR(100),"
                        + " location_code VARCHAR(30) REFERENCES m_location(code))");
        this.service = new LocationService(this.jdbc, this.context);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
        this.jdbc.execute("SHUTDOWN");
    }

    private static void useTenant(final String identifier) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, identifier, identifier, "Africa/Kampala", null));
    }

    private JsonObject tree() {
        return JsonParser.parseString(new LocationApiResource(this.service).retrieveAll()).getAsJsonObject();
    }

    private String savedCode(final long id) {
        this.service.saveCodeOfAddress(id);
        return this.jdbc.queryForObject("SELECT location_code FROM m_address WHERE id = ?", String.class, id);
    }

    @Test
    void theDataFileHoldsEveryPlaceUnderItsParent() {
        assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM m_location WHERE location_type = 'DISTRICT'", Integer.class))
                .isEqualTo(113);
        assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM m_location WHERE location_type = 'VILLAGE'", Integer.class))
                .isEqualTo(56928);
        assertThat(this.jdbc.queryForObject("SELECT COUNT(*) FROM m_location WHERE location_type <> 'REGION' AND parent_code IS NULL",
                Integer.class)).isZero();
        assertThat(this.jdbc.queryForObject("SELECT name FROM m_location WHERE code = 'UG-409'", String.class)).isEqualTo("Masindi");
    }

    @Test
    void theTreeNestsTheVillagesUnderTheirParish() {
        final JsonObject tree = tree();

        assertThat(tree.keySet()).containsExactly("Central", "Eastern", "Northern", "Western");
        assertThat(tree.getAsJsonObject("Central").getAsJsonObject("Masaka").getAsJsonObject("Bukoto").getAsJsonObject("Kyesiiga")
                .getAsJsonArray("Kitunga")).anyMatch(village -> "Lukono".equals(village.getAsString()));
    }

    @Test
    void theTreeIsKeptPerTenant() {
        tree();
        this.jdbc.update("UPDATE m_location SET name = 'Renamed' WHERE code = 'UG-409'");

        assertThat(tree().getAsJsonObject("Western").has("Masindi")).isTrue();
        useTenant("other");
        assertThat(tree().getAsJsonObject("Western").has("Renamed")).isTrue();
    }

    @Test
    void onlyASignedInUserGetsTheTree() {
        tree();
        when(this.context.authenticatedUser()).thenThrow(new NoAuthorizationException("not signed in"));

        assertThrows(NoAuthorizationException.class, () -> this.service.retrieveTree());
    }

    @Test
    void anAddressGetsTheCodeOfItsVillage() {
        this.jdbc.execute("INSERT INTO m_address VALUES (7, 1, 'Masaka', 'Bukoto', 'Kyesiiga', 'Kitunga', 'Lukono', NULL),"
                + " (8, 1, 'Masaka', 'Bukoto', 'Kyesiiga', 'Kitunga', 'Lukono', NULL)");

        final String code = savedCode(7);

        assertThat(code).startsWith("UG-105-");
        assertThat(this.jdbc.queryForObject("SELECT name FROM m_location WHERE code = ?", String.class, code)).isEqualTo("Lukono");
        assertThat(this.jdbc.queryForObject("SELECT location_code FROM m_address WHERE id = 8", String.class)).isNull();
    }

    @Test
    void anAddressThatIsNoKnownPlaceLosesItsCode() {
        // the right village, but in the wrong region, then an address without a village
        this.jdbc.execute("INSERT INTO m_address VALUES (7, 4, 'Masaka', 'Bukoto', 'Kyesiiga', 'Kitunga', 'Lukono', 'UG-105'),"
                + " (8, 1, 'Masaka', '', '', '', '', 'UG-105')");

        assertThat(savedCode(7)).isNull();
        assertThat(savedCode(8)).isNull();
    }
}
