/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.industry;

import static org.apache.fineract.portfolio.industry.RefdataFixture.command;
import static org.apache.fineract.portfolio.industry.RefdataFixture.refused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.portfolio.industry.data.IndustryData;
import org.apache.fineract.portfolio.industry.domain.Industry;
import org.apache.fineract.portfolio.industry.domain.IndustryRepository;
import org.apache.fineract.portfolio.industry.exception.IndustryNotFoundException;
import org.apache.fineract.portfolio.industry.serialization.IndustryCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.industry.service.IndustryReadPlatformServiceImpl;
import org.apache.fineract.portfolio.industry.service.IndustryWritePlatformServiceImpl;
import org.apache.fineract.portfolio.sector.data.SectorData;
import org.apache.fineract.portfolio.sector.domain.Sector;
import org.apache.fineract.portfolio.sector.domain.SectorRepository;
import org.apache.fineract.portfolio.sector.exception.SectorNotFoundException;
import org.apache.fineract.portfolio.sector.serialization.SectorCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.sector.service.SectorReadPlatformServiceImpl;
import org.apache.fineract.portfolio.sector.service.SectorWritePlatformServiceImpl;
import org.apache.fineract.portfolio.subindustry.data.SubIndustryData;
import org.apache.fineract.portfolio.subindustry.data.SubIndustryOptionData;
import org.apache.fineract.portfolio.subindustry.domain.SubIndustry;
import org.apache.fineract.portfolio.subindustry.domain.SubIndustryRepository;
import org.apache.fineract.portfolio.subindustry.exception.SubIndustryNotFoundException;
import org.apache.fineract.portfolio.subindustry.serialization.SubIndustryCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.subindustry.service.SubIndustryReadPlatformServiceImpl;
import org.apache.fineract.portfolio.subindustry.service.SubIndustryWritePlatformServiceImpl;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.jpa.JpaSystemException;

/** Sectors, the industries in them and their sub-industries. */
class IndustryTreeTest {

    private static final String LONG = "x".repeat(256);

    private final RefdataFixture fixture = new RefdataFixture();
    private final SectorRepository sectors = mock(SectorRepository.class);
    private final IndustryRepository industries = mock(IndustryRepository.class);
    private final SubIndustryRepository subIndustries = mock(SubIndustryRepository.class);
    private final SectorWritePlatformServiceImpl sectorWrites = new SectorWritePlatformServiceImpl(this.fixture.context, this.sectors,
            new SectorCommandFromApiJsonDeserializer(this.fixture.json), this.fixture.json);
    private final IndustryWritePlatformServiceImpl industryWrites = new IndustryWritePlatformServiceImpl(this.fixture.context,
            this.industries, this.sectors, new IndustryCommandFromApiJsonDeserializer(this.fixture.json), this.fixture.json);
    private final SubIndustryWritePlatformServiceImpl subWrites = new SubIndustryWritePlatformServiceImpl(this.fixture.context,
            this.subIndustries, this.industries, new SubIndustryCommandFromApiJsonDeserializer(this.fixture.json), this.fixture.json);
    private final Industry industry = new Industry();
    private final SubIndustry sub = new SubIndustry();
    private Sector sector;

    @BeforeEach
    void setUp() {
        this.sector = sector(5L, null);
        when(this.industries.findById(5L)).thenReturn(Optional.of(this.industry));
        when(this.subIndustries.findById(5L)).thenReturn(Optional.of(this.sub));
        when(this.sectors.existsById(5L)).thenReturn(true);
        when(this.industries.existsById(5L)).thenReturn(true);
    }

    @AfterEach
    void tearDown() {
        RefdataFixture.close();
    }

    // ---- sectors

    @Test
    void aSectorIsCreatedAndChanged() {
        when(this.sectors.saveAndFlush(any())).thenAnswer(call -> {
            final Sector saved = call.getArgument(0);
            assertEquals("AGR", saved.getSectorCode());
            assertEquals("ACTIVE", saved.getStatus());
            assertEquals(5L, saved.getParentId());
            return saved;
        });
        this.sectorWrites.createSector(command("{'sectorCode':'AGR','sectorName':'Farming','parentId':5}"));

        doAnswer(call -> call.getArgument(0)).when(this.sectors).saveAndFlush(any());
        this.sectorWrites.updateSector(5L, command(
                "{'sectorCode':'CRP','sectorName':'n','description':'d','riskLevel':'LOW','regulatoryCode':'r','status':'INACTIVE'}"));
        assertEquals("CRP", this.sector.getSectorCode());
        assertEquals("INACTIVE", this.sector.getStatus());
        assertEquals("r", this.sector.getRegulatoryCode());
        this.sectorWrites.updateSector(5L, command("{'description':null}"));
        assertNull(this.sector.getDescription());
        assertEquals("n", this.sector.getSectorName(), "what is not sent stays");
    }

    @Test
    void sectorsFormATree() {
        sector(6L, 5L);
        sector(7L, 6L);
        assertEquals("error.msg.sector.invalid.parent", refusal(() -> this.sectorWrites.updateSector(5L, command("{'parentId':5}"))),
                "itself");
        assertEquals("error.msg.sector.invalid.parent", refusal(() -> this.sectorWrites.updateSector(5L, command("{'parentId':7}"))),
                "its own sub-sector");
        assertNull(this.sector.getParentId());
        assertThrows(SectorNotFoundException.class, () -> this.sectorWrites.updateSector(5L, command("{'parentId':99}")));
        assertThrows(SectorNotFoundException.class,
                () -> this.sectorWrites.createSector(command("{'sectorCode':'A','sectorName':'n','parentId':99}")));
        verify(this.sectors, never()).saveAndFlush(any());

        sector(8L, 9L);
        sector(9L, 8L);
        this.sectorWrites.updateSector(5L, command("{'parentId':8}"));
        assertEquals(8L, this.sector.getParentId(), "a loop stored earlier does not hang the request");
    }

    @Test
    void whatASectorMayHold() {
        assertThat(refused(() -> this.sectorWrites.createSector(command("{}")))).containsExactlyInAnyOrder("sectorCode", "sectorName");
        assertThat(refused(() -> this.sectorWrites.updateSector(0L,
                command("{'sectorCode':'" + LONG + "','sectorName':'','description':'" + LONG + "','parentId':0,'riskLevel':'" + LONG
                        + "','regulatoryCode':'" + LONG + "','status':'GONE'}"))))
                .containsExactlyInAnyOrder("id", "sectorCode", "sectorName", "description", "parentId", "riskLevel", "regulatoryCode",
                        "status");
        assertThat(refused(() -> this.sectorWrites.createSector(command("{'color':1}")))).containsExactly("color");
        assertThrows(InvalidJsonException.class, () -> new SectorCommandFromApiJsonDeserializer(this.fixture.json).validateForCreate(" "));
    }

    @Test
    void onlyKnownRiskLevelsAreAccepted() {
        for (String bad : List.of("BANANA", "Moderate", "Very High")) {
            assertThat(refused(() -> this.sectorWrites.updateSector(5L, command("{'riskLevel':'" + bad + "'}")))).as(bad)
                    .containsExactly("riskLevel");
            final String levels = "{'riskLevel':'" + bad + "','amlRiskLevel':'" + bad + "','creditRiskLevel':'" + bad + "'}";
            assertThat(refused(() -> this.industryWrites.updateIndustry(5L, command(levels)))).as(bad)
                    .containsExactlyInAnyOrder("riskLevel", "amlRiskLevel", "creditRiskLevel");
            assertThat(refused(() -> this.subWrites.updateSubIndustry(5L, command(levels)))).as(bad).containsExactlyInAnyOrder("riskLevel",
                    "amlRiskLevel", "creditRiskLevel");
        }

        final String small = "{'riskLevel':'low','amlRiskLevel':'Medium','creditRiskLevel':'high'}";
        this.sectorWrites.updateSector(5L, command("{'riskLevel':'low'}"));
        this.industryWrites.updateIndustry(5L, command(small));
        this.subWrites.updateSubIndustry(5L, command(small));
        assertEquals("LOW", this.sector.getRiskLevel());
        assertThat(List.of(this.industry.getRiskLevel(), this.industry.getAmlRiskLevel(), this.industry.getCreditRiskLevel()))
                .containsExactly("LOW", "MEDIUM", "HIGH");
        assertThat(List.of(this.sub.getRiskLevel(), this.sub.getAmlRiskLevel(), this.sub.getCreditRiskLevel())).containsExactly("LOW",
                "MEDIUM", "HIGH");

        this.sectorWrites.updateSector(5L, command("{'riskLevel':null}"));
        assertNull(this.sector.getRiskLevel());
        this.industryWrites.updateIndustry(5L, command("{'riskLevel':''}"));
        assertNull(this.industry.getRiskLevel(), "an empty text is no level");
    }

    @Test
    void anOldRiskLevelDoesNotBlockOtherChanges() {
        this.sector.setRiskLevel("BANANA");
        this.sectorWrites.updateSector(5L, command("{'description':'d'}"));
        assertEquals("d", this.sector.getDescription());
        assertEquals("BANANA", this.sector.getRiskLevel(), "not sent, so not checked");
    }

    // ---- industries and sub-industries

    private static final String REST = ",'description':'d','regulatoryCode':'r','riskLevel':'LOW','amlRiskLevel':'MEDIUM',"
            + "'creditRiskLevel':'HIGH','requiresEdd':true,'exposureLimit':100.5,'expectedTurnoverMin':5,'expectedTurnoverMax':10";

    @Test
    void anIndustryIsCreatedAndChanged() {
        when(this.industries.saveAndFlush(any())).thenAnswer(call -> {
            assertEquals("ACTIVE", call.<Industry>getArgument(0).getStatus());
            assertEquals("N", call.<Industry>getArgument(0).getProhibitedIndustryFlag());
            return call.getArgument(0);
        });
        this.industryWrites.createIndustry(command("{'industryCode':'COF','industryName':'Coffee','sectorId':5}"));
        this.industryWrites.createIndustry(command("{'industryCode':'COF','industryName':'Coffee'}"));
        this.industryWrites.updateIndustry(5L, command("{'industryCode':'TEA','industryName':'Tea','sectorId':5,'priorityIndustry':true,"
                + "'prohibitedIndustry':false,'status':'ACTIVE'" + REST + "}"));
        assertEquals("TEA", this.industry.getIndustryCode());
        assertEquals(5L, this.industry.getSectorId());
        assertEquals("Y", this.industry.getPriorityIndustryFlag());
        assertEquals("Y", this.industry.getRequiresEdd());
        assertEquals("MEDIUM", this.industry.getAmlRiskLevel());
        assertThat(this.industry.getExposureLimit()).isEqualByComparingTo("100.5");
        this.industryWrites.updateIndustry(5L, command("{}"));
        assertEquals("Tea", this.industry.getIndustryName());
    }

    @Test
    void aSubIndustryIsCreatedAndChanged() {
        when(this.subIndustries.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        this.subWrites.createSubIndustry(command("{'subIndustryCode':'ROB','subIndustryName':'Robusta','industryId':5}"));
        this.subWrites.createSubIndustry(command("{'subIndustryCode':'ROB','subIndustryName':'Robusta'}"));
        this.subWrites.updateSubIndustry(5L, command("{'subIndustryCode':'ARA','subIndustryName':'Arabica','industryId':5,"
                + "'priority':true,'prohibited':false,'status':'INACTIVE'" + REST + "}"));
        assertEquals("ARA", this.sub.getSubIndustryCode());
        assertEquals("Y", this.sub.getPriorityFlag());
        assertEquals("N", this.sub.getProhibitedFlag());
        assertEquals("INACTIVE", this.sub.getStatus());
        assertEquals("HIGH", this.sub.getCreditRiskLevel());
        this.subWrites.updateSubIndustry(5L, command("{}"));
        assertEquals("Arabica", this.sub.getSubIndustryName());
    }

    @Test
    void anUnknownParentIsNotFoundAndNothingChanges() {
        assertThrows(SectorNotFoundException.class,
                () -> this.industryWrites.updateIndustry(5L, command("{'industryName':'new','sectorId':99}")));
        assertNull(this.industry.getIndustryName());
        assertThrows(IndustryNotFoundException.class,
                () -> this.subWrites.updateSubIndustry(5L, command("{'subIndustryName':'new','industryId':99}")));
        assertNull(this.sub.getSubIndustryName());
    }

    @Test
    void amountsArePositiveAndInOrder() {
        for (String bad : List.of("'exposureLimit':-1", "'exposureLimit':10000000000000000")) {
            assertThat(refused(() -> this.industryWrites.updateIndustry(5L, command("{" + bad + "}")))).containsExactly("exposureLimit");
            assertThat(refused(() -> this.subWrites.updateSubIndustry(5L, command("{" + bad + "}")))).containsExactly("exposureLimit");
        }
        final String reversed = "{'expectedTurnoverMin':11,'expectedTurnoverMax':10}";
        assertThat(refused(() -> this.industryWrites.updateIndustry(5L, command(reversed)))).containsExactly("expectedTurnoverMax");
        assertThat(refused(() -> this.subWrites.updateSubIndustry(5L, command(reversed)))).containsExactly("expectedTurnoverMax");

        this.industry.setExpectedTurnoverMax(BigDecimal.TEN);
        this.sub.setExpectedTurnoverMax(BigDecimal.TEN);
        final String aboveStored = "{'expectedTurnoverMin':11}";
        assertThat(refused(() -> this.industryWrites.updateIndustry(5L, command(aboveStored)))).containsExactly("expectedTurnoverMax");
        assertThat(refused(() -> this.subWrites.updateSubIndustry(5L, command(aboveStored)))).containsExactly("expectedTurnoverMax");
        this.industryWrites.updateIndustry(5L, command("{'expectedTurnoverMin':10}"));
        verify(this.industries).saveAndFlush(this.industry);
    }

    @Test
    void whatAnIndustryMayHold() {
        final String tooLong = "'description':'" + LONG + "','regulatoryCode':'" + LONG + "','riskLevel':'" + LONG + "','amlRiskLevel':'"
                + LONG + "','creditRiskLevel':'" + LONG + "','status':'GONE'";
        final List<String> rest = List.of("description", "regulatoryCode", "riskLevel", "amlRiskLevel", "creditRiskLevel", "status");
        assertThat(refused(() -> this.industryWrites.createIndustry(command("{'sectorId':0," + tooLong + "}")))).containsAll(rest)
                .contains("industryCode", "industryName", "sectorId").hasSize(9);
        assertThat(refused(() -> this.subWrites.createSubIndustry(command("{'industryId':0," + tooLong + "}")))).containsAll(rest)
                .contains("subIndustryCode", "subIndustryName", "industryId").hasSize(9);
        assertThat(refused(() -> this.industryWrites.createIndustry(command("{'color':1}")))).containsExactly("color");
        assertThat(refused(() -> this.subWrites.createSubIndustry(command("{'color':1}")))).containsExactly("color");
        assertThrows(InvalidJsonException.class,
                () -> new IndustryCommandFromApiJsonDeserializer(this.fixture.json).validateForUpdate(5L, null));
        assertThrows(InvalidJsonException.class,
                () -> new SubIndustryCommandFromApiJsonDeserializer(this.fixture.json).validateForUpdate(5L, null));
    }

    // ---- codes and deletes

    @Test
    void codesAreUnique() {
        when(this.sectors.existsBySectorCode("A")).thenReturn(true);
        when(this.sectors.existsBySectorCodeAndIdNot("A", 5L)).thenReturn(true);
        when(this.industries.existsByIndustryCode("A")).thenReturn(true);
        when(this.industries.existsByIndustryCodeAndIdNot("A", 5L)).thenReturn(true);
        when(this.subIndustries.existsBySubIndustryCode("A")).thenReturn(true);
        when(this.subIndustries.existsBySubIndustryCodeAndIdNot("A", 5L)).thenReturn(true);
        final String sectorJson = "{'sectorCode':'A','sectorName':'n'}";
        final String industryJson = "{'industryCode':'A','industryName':'n'}";
        final String subJson = "{'subIndustryCode':'A','subIndustryName':'n'}";
        assertEquals("error.msg.sector.duplicate.code", refusal(() -> this.sectorWrites.createSector(command(sectorJson))));
        assertEquals("error.msg.sector.duplicate.code", refusal(() -> this.sectorWrites.updateSector(5L, command(sectorJson))));
        assertEquals("error.msg.industry.duplicate.code", refusal(() -> this.industryWrites.createIndustry(command(industryJson))));
        assertEquals("error.msg.industry.duplicate.code", refusal(() -> this.industryWrites.updateIndustry(5L, command(industryJson))));
        assertEquals("error.msg.subindustry.duplicate.code", refusal(() -> this.subWrites.createSubIndustry(command(subJson))));
        assertEquals("error.msg.subindustry.duplicate.code", refusal(() -> this.subWrites.updateSubIndustry(5L, command(subJson))));
    }

    @Test
    void whatIsInUseIsNotDeleted() {
        this.sectorWrites.deleteSector(5L, command("{}"));
        final InOrder order = inOrder(this.sectors);
        order.verify(this.sectors).delete(this.sector);
        order.verify(this.sectors).flush();
        this.industryWrites.deleteIndustry(5L, command("{}"));
        this.subWrites.deleteSubIndustry(5L, command("{}"));

        doThrow(new JpaSystemException(new RuntimeException("in use"))).when(this.sectors).flush();
        doThrow(new JpaSystemException(new RuntimeException("in use"))).when(this.industries).flush();
        doThrow(new DataIntegrityViolationException("in use")).when(this.subIndustries).flush();
        assertEquals("error.msg.sector.in.use", refusal(() -> this.sectorWrites.deleteSector(5L, command("{}"))));
        assertEquals("error.msg.industry.in.use", refusal(() -> this.industryWrites.deleteIndustry(5L, command("{}"))));
        assertEquals("error.msg.subindustry.in.use", refusal(() -> this.subWrites.deleteSubIndustry(5L, command("{}"))));
        assertThrows(SectorNotFoundException.class, () -> this.sectorWrites.deleteSector(1L, command("{}")));
        assertThrows(IndustryNotFoundException.class, () -> this.industryWrites.deleteIndustry(1L, command("{}")));
        assertThrows(SubIndustryNotFoundException.class, () -> this.subWrites.deleteSubIndustry(1L, command("{}")));
    }

    // ---- reads

    @Test
    void readsShowNamesAndFlags() {
        final SectorReadPlatformServiceImpl sectorReads = new SectorReadPlatformServiceImpl(this.fixture.context, this.fixture.jdbc);
        final IndustryReadPlatformServiceImpl industryReads = new IndustryReadPlatformServiceImpl(this.fixture.context, this.fixture.jdbc);
        final SubIndustryReadPlatformServiceImpl subReads = new SubIndustryReadPlatformServiceImpl(this.fixture.context, this.fixture.jdbc);
        assertThat(sectorReads.retrieveAll()).extracting(SectorData::getSectorName).containsExactly("Agriculture", "Crops");
        assertEquals("Agriculture", sectorReads.retrieveOne(2L).getParentSectorName());
        assertNull(sectorReads.retrieveOne(1L).getParentId());
        assertThat(industryReads.retrieveAll()).extracting(IndustryData::getIndustryName).containsExactly("Arms", "Coffee");
        assertThat(industryReads.retrieveActiveForDropdown()).extracting(IndustryData::getId).containsExactly(1L);
        final IndustryData coffee = industryReads.retrieveOne(1L);
        assertEquals("Agriculture", coffee.getSectorName());
        assertThat(List.of(coffee.getPriorityIndustry(), coffee.getProhibitedIndustry(), coffee.getRequiresEdd())).containsExactly(true,
                false, false);
        assertThat(subReads.retrieveAll()).extracting(SubIndustryData::getId).containsExactly(2L, 1L);
        final List<SubIndustryOptionData> options = List.of(new SubIndustryOptionData(2L, "OLD", "Old", null, null, false),
                new SubIndustryOptionData(1L, "ROB", "Robusta", "Coffee", "Agriculture", true));
        assertEquals(options, subReads.retrieveOptions());
        assertEquals("Coffee", subReads.retrieveOne(1L).getIndustryName());

        assertThrows(SectorNotFoundException.class, () -> sectorReads.retrieveOne(9L));
        assertThrows(IndustryNotFoundException.class, () -> industryReads.retrieveOne(9L));
        assertThrows(SubIndustryNotFoundException.class, () -> subReads.retrieveOne(9L));
        this.fixture.allNeedReadPermission(List.of(sectorReads::retrieveAll, () -> sectorReads.retrieveOne(1L), industryReads::retrieveAll,
                () -> industryReads.retrieveOne(1L), subReads::retrieveAll, () -> subReads.retrieveOne(1L)));
        assertEquals(options, subReads.retrieveOptions(), "staff who open customers need no permission for the names");
    }

    private Sector sector(final Long id, final Long parent) {
        final Sector row = new Sector();
        row.setId(id);
        row.setParentId(parent);
        when(this.sectors.findById(id)).thenReturn(Optional.of(row));
        return row;
    }

    private static String refusal(final Runnable request) {
        return assertThrows(PlatformDataIntegrityException.class, request::run).getGlobalisationMessageCode();
    }
}
