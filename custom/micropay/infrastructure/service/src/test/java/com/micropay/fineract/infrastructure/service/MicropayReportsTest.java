/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.infrastructure.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.core.config.FineractProperties;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.core.service.database.DatabaseIndependentQueryService;
import org.apache.fineract.infrastructure.core.service.database.DatabaseSpecificSQLGenerator;
import org.apache.fineract.infrastructure.core.service.database.DatabaseType;
import org.apache.fineract.infrastructure.core.service.database.DatabaseTypeResolver;
import org.apache.fineract.infrastructure.core.service.database.IndexDetail;
import org.apache.fineract.infrastructure.dataqueries.data.ReportData;
import org.apache.fineract.infrastructure.dataqueries.data.ReportParameterData;
import org.apache.fineract.infrastructure.dataqueries.data.ResultsetColumnHeaderData;
import org.apache.fineract.infrastructure.dataqueries.exception.DatatableNotFoundException;
import org.apache.fineract.infrastructure.dataqueries.exception.ReportNotFoundException;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableColumnValidationReadService;
import org.apache.fineract.infrastructure.dataqueries.service.DatatableKeywordGenerator;
import org.apache.fineract.infrastructure.report.service.ReportParameterTypeResolver;
import org.apache.fineract.infrastructure.security.exception.InputValidationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.infrastructure.security.service.SqlInjectionPreventerService;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

/** Reports and datatable reads, run in memory on reporting-schema.sql. */
class MicropayReportsTest {

    private static final String REPORT = "Samples (all)";

    @TempDir
    private Path folder;
    private final JdbcTemplate jdbc = database();
    private final DatabaseIndependentQueryService tables = mock(DatabaseIndependentQueryService.class);
    private final DatatableColumnValidationReadService columnRules = mock(DatatableColumnValidationReadService.class);
    private final DatabaseTypeResolver type = mock(DatabaseTypeResolver.class);
    private final ReportParameterTypeResolver parameters = mock(ReportParameterTypeResolver.class);
    private MicropayGenericDataServiceImpl data;
    private MicropayReadReportingServiceImpl reports;

    static JdbcTemplate database() {
        final DriverManagerDataSource source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource("reporting-schema.sql")).execute(source);
        return new JdbcTemplate(source);
    }

    @BeforeEach
    void setUp() {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "UTC", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, LocalDate.of(2026, 12, 15))));
        when(this.type.databaseType()).thenReturn(DatabaseType.POSTGRESQL);
        when(this.type.isPostgreSQL()).thenReturn(true);
        when(this.columnRules.enrichColumnHeaders(anyString(), any())).thenAnswer(call -> call.getArgument(1));
        this.data = new MicropayGenericDataServiceImpl(this.jdbc, null, this.tables, new DatatableKeywordGenerator(), this.type,
                this.columnRules);
        final AppUser user = mock(AppUser.class);
        final Office office = mock(Office.class);
        when(user.getId()).thenReturn(7L);
        when(user.getOffice()).thenReturn(office);
        when(office.getId()).thenReturn(1L);
        when(office.getHierarchy()).thenReturn(".");
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        when(context.authenticatedUser()).thenReturn(user);
        final SqlInjectionPreventerService quotes = mock(SqlInjectionPreventerService.class);
        when(quotes.quoteIdentifier(anyString())).thenAnswer(call -> call.getArgument(0));
        final FineractProperties properties = mock(FineractProperties.class, Mockito.RETURNS_DEEP_STUBS);
        when(properties.getContent().getFilesystem().getRootFolder()).thenReturn(this.folder.toString());
        this.reports = new MicropayReadReportingServiceImpl(this.jdbc, context, this.data, quotes,
                new DatabaseSpecificSQLGenerator(this.type, null), properties, this.parameters);
    }

    @AfterEach
    void tearDown() {
        ThreadLocalContextUtil.reset();
    }

    // ---- running a report

    @Test
    void serverValuesAndDates() {
        sql("select '${currentUserHierarchy}' as h, ${currentUserId} as u, ${currentDate} as d, curdate() as c, CURRENT_DATE as t from m_office"
                + " where id = 1");
        final List<Object> row = run(Map.of()).get(0);
        assertEquals(".", row.get(0));
        assertThat(row.get(1).toString()).isEqualTo("7");
        assertThat(row.subList(2, 5)).allSatisfy(date -> assertThat(date.toString()).startsWith("2026-12-15"));
        sql("select now() as n from m_office where id = 1");
        assertThat(run(Map.of())).hasSize(1);
    }

    @Test
    void parametersAreBoundByTheirType() {
        when(this.parameters.loadParamFormatTypes(REPORT)).thenReturn(Map.of("amount", "number", "id", "INTEGER", "born", "date"));
        sql("select id from sample where amount = ${amount} and id = '${id}' and born = '${born}' and note = \"${note}\"");
        final Map<String, String> values = new HashMap<>(Map.of("${amount}", "10.50", "id", "1", "born", "2026-12-01", "note", "plain"));
        assertThat(run(values)).hasSize(1);
        values.put("note", "x' or '1'='1");
        assertThat(run(values)).isEmpty();
        values.put("note", null);
        assertThat(run(values)).isEmpty();

        values.put("born", "2026-13-45");
        assertEquals("error.msg.report.invalid.date.parameter", refusal(values));
        values.put("born", "2026-12-01");
        values.put("id", "one");
        assertEquals("error.msg.report.invalid.numeric.parameter", refusal(values));
        values.remove("id");
        assertEquals("error.msg.report.missing.parameter", refusal(values));
        when(this.parameters.loadParamDefaults(REPORT)).thenReturn(Map.of("id", "1", "note", "n/a"));
        values.put("note", "plain");
        assertThat(run(values)).as("the stored default is used").hasSize(1);
    }

    @Test
    void valuesWithoutATypeAreGuessed() {
        sql("select cast(${v} as varchar) as v from sample where id = 1 and 1 = ${one}");
        assertEquals("000123", run(Map.of("v", "000123", "one", "1")).get(0).get(0));
        assertEquals("99999999999999999999", run(Map.of("v", "99999999999999999999", "one", "1")).get(0).get(0));
    }

    @Test
    void aParameterShownAsAColumn() {
        when(this.parameters.loadParamFormatTypes(REPORT)).thenReturn(Map.of("title", "text", "secret", "unknown"));
        sql("select '${title}' AS title, '${secret}' AS other from sample where id = 1");
        assertThrows(InputValidationException.class, () -> run(Map.of("title", "x", "secret", "y")));
        sql("select '${title}' AS title from sample where id = 1");
        assertEquals("O'Brien $1", run(Map.of("title", "O'Brien $1")).get(0).get(0));
        final Map<String, String> none = new HashMap<>();
        none.put("title", null);
        assertEquals("", run(none).get(0).get(0));
        when(this.parameters.loadParamFormatTypes(REPORT)).thenReturn(Map.of());
        assertThrows(InputValidationException.class, () -> run(Map.of("title", "x")));
    }

    @Test
    void unknownReportsAndTypes() {
        assertThrows(ReportNotFoundException.class, () -> this.reports.retrieveGenericResultset("Nope", "report", Map.of()));
        assertThrows(ReportNotFoundException.class, () -> this.reports.retrieveGenericResultset("No type", "report", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> this.reports.retrieveGenericResultset(REPORT, "report; drop", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> this.reports.retrieveGenericResultset(null, "report", Map.of()));
        assertThrows(IllegalArgumentException.class, () -> this.reports.retrieveGenericResultset(REPORT, null, Map.of()));
        assertThat(this.reports.retrieveGenericResultset("officeSelect", "parameter", Map.of()).getData()).hasSize(2);
        assertEquals("Table", this.reports.getReportType(REPORT, false));
        assertEquals("", this.reports.getReportType("No type", false));
        assertEquals("Table", this.reports.getReportType("anything", true));
        assertThrows(ReportNotFoundException.class, () -> this.reports.getReportType("Nope", false));
        sql("select nothing from nowhere");
        assertThrows(RuntimeException.class, () -> run(Map.of()));
        assertThrows(RuntimeException.class, () -> this.data.fillGenericResultSet("select nothing from nowhere"));
    }

    @Test
    void campaignsBindTheirValuesToo() {
        sql("select note from sample where note = '${note}' and id = \"1\"");
        assertThat(this.reports.retrieveGenericResultSetForSmsEmailCampaign(REPORT, "report", Map.of("note", "plain")).getData())
                .hasSize(1);
        assertThat(this.reports.retrieveGenericResultSetForSmsEmailCampaign(REPORT, "report", Map.of("note", "' or 1=1 --")).getData())
                .isEmpty();
        assertNull(this.reports.generatePentahoReportAsOutputStream(REPORT, null, Map.of(), null, null, null));
    }

    // ---- files

    @Test
    void csv() throws Exception {
        this.jdbc.update("update sample set note = 'a, \"b\"' where id = 1");
        final ByteArrayOutputStream out = new ByteArrayOutputStream();
        this.reports.retrieveReportCSV(REPORT, "report", Map.of()).write(out);
        assertThat(out.toString(StandardCharsets.UTF_8).split("\r\n")).containsExactly("id,note,amount", "1,\"a, \"\"b\"\"\",10.50", "2,,");
    }

    @Test
    void everyPdfExportHasItsOwnFile() throws Exception {
        final Path first = Path.of(this.reports.retrieveReportPDF(REPORT, "report", Map.of()));
        assertThat(first.getFileName().toString()).startsWith("Samples_all_-").endsWith(".pdf");
        assertThat(Files.readString(first, StandardCharsets.ISO_8859_1)).startsWith("%PDF");
        Files.setLastModifiedTime(first, FileTime.from(Instant.now().minusSeconds(3700)));
        final Path second = Path.of(this.reports.retrieveReportPDF(REPORT, "report", Map.of()));
        final Path third = Path.of(this.reports.retrieveReportPDF(REPORT, "report", Map.of()));
        assertThat(first).as("removed after an hour").doesNotExist();
        assertThat(second).exists().isNotEqualTo(third);
        assertThrows(RuntimeException.class, () -> this.reports.retrieveReportPDF("Nope", "report", Map.of()));
    }

    // ---- definitions

    @Test
    void reportsWithTheirParameters() {
        final List<ReportData> all = List.copyOf(this.reports.retrieveReportList());
        assertThat(all).hasSize(3);
        final ReportData one = this.reports.retrieveReport(1L);
        assertThat(one).hasNoNullFieldsOrPropertiesExcept("reportSubType", "allowedReportTypes", "allowedReportSubTypes",
                "allowedParameters");
        assertThat(one).extracting("reportParameters").asInstanceOf(org.assertj.core.api.InstanceOfAssertFactories.COLLECTION).hasSize(2);
        assertThat(all.get(1)).extracting("reportParameters").isNull();
        assertNull(this.reports.retrieveReport(99L));
        assertThat(this.reports.getAllowedParameters()).hasSize(2).allSatisfy(p -> assertThat(p).isInstanceOf(ReportParameterData.class));
    }

    // ---- JSON and columns

    @Test
    void anyTextMakesValidJson() {
        final String text = "one\ntwo\t\"three\" back\\slash";
        this.jdbc.update("update sample set note = ? where id = 1", text);
        final JsonArray rows = json("select * from sample order by id");
        final JsonObject first = rows.get(0).getAsJsonObject();
        assertEquals(text, first.get("note").getAsString());
        assertEquals("10.50", first.get("amount").getAsString());
        assertEquals("[2026,12,1]", first.get("born").toString());
        assertEquals("[2026,12,1,10,20,30,0]", first.get("seen").toString());
        assertEquals("[8,15,0,0]", first.get("opened").toString());
        assertEquals("true", first.get("active").getAsString());
        assertTrue(rows.get(1).getAsJsonObject().get("born").isJsonNull());
        assertThat(json("select * from sample where id = 9")).isEmpty();
    }

    @Test
    void columnsOfADatatable() {
        final List<IndexDetail> indexes = List.of(new IndexDetail(new DatatableKeywordGenerator().generateUniqueKeyName("extra", "code")),
                new IndexDetail(new DatatableKeywordGenerator().generateIndexName("extra", "note")));
        when(this.tables.getTableIndexes(any(), eq("extra"))).thenReturn(indexes);
        when(this.tables.getTableColumns(any(), eq("extra"))).thenAnswer(call -> this.jdbc.queryForRowSet("select * from (values "
                + "('id', 'NO', 'bigint', 64, 'TRUE'), ('code', 'NO', 'character varying', 10, 'FALSE'), ('note', 'YES', 'text', null, 'FALSE'),"
                + " ('Gender_cd_x', 'TRUE', 'integer', 32, 'FALSE'), ('odd_cd_x', 'YES', 'date', 0, 'FALSE')) t"));
        final List<ResultsetColumnHeaderData> columns = this.data.fillResultsetColumnHeaders("extra");
        assertTrue(columns.get(0).getIsColumnPrimaryKey());
        assertTrue(columns.get(0).getIsColumnIndexed());
        assertFalse(columns.get(0).getIsColumnNullable());
        assertTrue(columns.get(1).getIsColumnUnique());
        assertFalse(columns.get(2).getIsColumnUnique());
        assertTrue(columns.get(2).getIsColumnIndexed());
        assertTrue(columns.get(3).getIsColumnNullable());
        assertThat(columns.get(3).getColumnValues()).extracting("value").containsExactly("Male", "Female");
        assertFalse(columns.get(4).hasColumnValues());
        assertTrue(this.data.isExplicitlyUnique("extra", "code"));
        assertFalse(this.data.isExplicitlyIndexed("extra", "code"));

        when(this.tables.getTableColumns(any(), eq("gone"))).thenThrow(new IllegalArgumentException("gone"));
        when(this.tables.getTableIndexes(any(), eq("lost"))).thenThrow(new IllegalArgumentException("lost"));
        assertThrows(DatatableNotFoundException.class, () -> this.data.fillResultsetColumnHeaders("gone"));
        assertThrows(DatatableNotFoundException.class, () -> this.data.isExplicitlyUnique("lost", "x"));
    }

    private JsonArray json(final String sql) {
        final var result = this.data.fillGenericResultSet(sql);
        assertThat(this.data.fillResultsetRowData(sql, result.getColumnHeaders())).hasSameSizeAs(result.getData());
        assertThat(this.data.fillResultsetRowData(sql, result.getColumnHeaders(), new Object[0])).hasSameSizeAs(result.getData());
        return JsonParser.parseString(this.data.generateJsonFromGenericResultsetData(result)).getAsJsonArray();
    }

    private List<List<Object>> run(final Map<String, String> values) {
        return this.reports.retrieveGenericResultset(REPORT, "report", values).getData().stream().map(row -> row.getRow()).toList();
    }

    private String refusal(final Map<String, String> values) {
        return assertThrows(PlatformDataIntegrityException.class, () -> run(values)).getGlobalisationMessageCode();
    }

    private void sql(final String sql) {
        this.jdbc.update("update stretchy_report set report_sql = ? where id = 1", sql);
    }
}
