/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.portfolio.customerclass;

import static org.apache.fineract.portfolio.industry.RefdataFixture.command;
import static org.apache.fineract.portfolio.industry.RefdataFixture.refused;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.portfolio.client.domain.Client;
import org.apache.fineract.portfolio.client.domain.ClientComplianceProfile;
import org.apache.fineract.portfolio.client.domain.ClientComplianceProfileRepository;
import org.apache.fineract.portfolio.customerclass.data.CustomerClassTemplateData;
import org.apache.fineract.portfolio.customerclass.domain.CustomerClass;
import org.apache.fineract.portfolio.customerclass.domain.CustomerClassRepository;
import org.apache.fineract.portfolio.customerclass.exception.CustomerClassNotFoundException;
import org.apache.fineract.portfolio.customerclass.serialization.CustomerClassCommandFromApiJsonDeserializer;
import org.apache.fineract.portfolio.customerclass.service.CustomerClassClientValidationServiceImpl;
import org.apache.fineract.portfolio.customerclass.service.CustomerClassReadPlatformServiceImpl;
import org.apache.fineract.portfolio.customerclass.service.CustomerClassWritePlatformServiceImpl;
import org.apache.fineract.portfolio.industry.RefdataFixture;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Customer classes: their settings, and which clients may be in them and be activated. */
class CustomerClassTest {

    private final RefdataFixture fixture = new RefdataFixture();
    private final CustomerClassRepository classes = mock(CustomerClassRepository.class);
    private final ClientComplianceProfileRepository profiles = mock(ClientComplianceProfileRepository.class);
    private final CustomerClassWritePlatformServiceImpl writes = new CustomerClassWritePlatformServiceImpl(this.fixture.context,
            this.classes, new CustomerClassCommandFromApiJsonDeserializer(this.fixture.json), this.fixture.json, this.fixture.jdbc);
    private final CustomerClassClientValidationServiceImpl rules = new CustomerClassClientValidationServiceImpl(this.fixture.jdbc,
            this.profiles);
    private final CustomerClass customerClass = new CustomerClass();
    private final Client client = mock(Client.class);

    @BeforeEach
    void setUp() {
        this.customerClass.setId(5L);
        this.customerClass.setClassCode("YTH");
        this.customerClass.setClassName("Youth");
        when(this.classes.findById(5L)).thenReturn(Optional.of(this.customerClass));
        when(this.client.getId()).thenReturn(20L);
        when(this.client.getLegalForm()).thenReturn(1);
        when(this.client.getImageId()).thenReturn(null);
    }

    @AfterEach
    void tearDown() {
        RefdataFixture.close();
    }

    // ---- settings

    @Test
    void aClassIsCreatedAndChanged() {
        when(this.classes.saveAndFlush(any())).thenAnswer(call -> {
            final CustomerClass saved = call.getArgument(0);
            assertEquals("Y", saved.getLoanEligible());
            assertEquals("N", saved.getAutoCreateAccount());
            assertEquals(1, saved.getLegalFormEnum());
            assertEquals("ACTIVE", saved.getStatus());
            return saved;
        });
        this.writes.createCustomerClass(command("{'classCode':'A','className':'n','legalFormId':1,'customerType':'GROUP'}"));

        doAnswer(call -> call.getArgument(0)).when(this.classes).saveAndFlush(any());
        this.writes.updateCustomerClass(5L,
                command("{'classCode':'B','className':'new','description':'d','legalFormId':1,'customerType':'INDIVIDUAL','riskLevel':'LOW',"
                        + "'kycLevel':'BASIC','loanEligible':false,'restrictionId':1,'overdraftAllowed':true,'enhancedDueDiligence':true,"
                        + "'reclassificationAllowed':false,'minAge':18,'maxAge':30,'enforceCustPhoto':false,'enforceCustSignature':false,"
                        + "'enforceCustDocument':false,'autoCreateAccount':true,'status':'INACTIVE'}"));
        assertEquals("B", this.customerClass.getClassCode());
        assertEquals("N", this.customerClass.getLoanEligible());
        assertEquals("Y", this.customerClass.getOverdraftAllowed());
        assertEquals("N", this.customerClass.getEnforceCustPhoto());
        assertEquals(1L, this.customerClass.getRestrictionId());
        assertEquals(30, this.customerClass.getMaxAge());
        assertEquals("INACTIVE", this.customerClass.getStatus());
        this.writes.updateCustomerClass(5L, command("{}"));
        assertEquals("new", this.customerClass.getClassName());
    }

    @Test
    void agesAreComparedWithWhatIsStored() {
        this.customerClass.setMaxAge(30);
        assertThat(refused(() -> this.writes.updateCustomerClass(5L, command("{'minAge':31}")))).containsExactly("maxAge");
        assertThat(refused(() -> this.writes.updateCustomerClass(5L, command("{'minAge':3,'maxAge':2}")))).containsExactly("maxAge");
        this.customerClass.setMinAge(18);
        assertThat(refused(() -> this.writes.updateCustomerClass(5L, command("{'legalFormId':2}")))).as("companies have no age")
                .containsExactlyInAnyOrder("minAge", "maxAge");
        assertThat(refused(() -> this.writes.updateCustomerClass(5L, command("{'legalFormId':2,'minAge':1,'maxAge':2}"))))
                .containsExactlyInAnyOrder("minAge", "maxAge");
        this.customerClass.setLegalFormEnum(1);
        this.writes.updateCustomerClass(5L, command("{'legalFormId':2,'minAge':null,'maxAge':null}"));
        assertEquals(2, this.customerClass.getLegalFormEnum());
    }

    @Test
    void whatAClassMayHold() {
        final String text = "x".repeat(256);
        assertThat(refused(() -> this.writes.createCustomerClass(command("{'customerType':'INDIVIDUAL'}"))))
                .containsExactlyInAnyOrder("classCode", "className", "legalFormId", "customerType");
        assertThat(refused(() -> this.writes.updateCustomerClass(0L,
                command("{'classCode':'" + text + "','className':'" + text + "','description':'" + text + "','legalFormId':3,"
                        + "'customerType':'X','riskLevel':'X','kycLevel':'X','restrictionId':0,'minAge':-1,'maxAge':0,'status':'X'}"))))
                .containsExactlyInAnyOrder("id", "classCode", "className", "description", "legalFormId", "customerType", "riskLevel",
                        "kycLevel", "restrictionId", "minAge", "maxAge", "status");
        assertThat(refused(() -> this.writes.createCustomerClass(command("{'color':1}")))).containsExactly("color");
        assertThrows(InvalidJsonException.class,
                () -> new CustomerClassCommandFromApiJsonDeserializer(this.fixture.json).validateForCreate(""));
    }

    @Test
    void whatTheDatabaseWouldRefuseHasAMessage() {
        final String json = "{'classCode':'A','className':'n','legalFormId':1}";
        assertEquals("error.msg.customer.class.restriction.not.found",
                refusal(() -> this.writes.updateCustomerClass(5L, command("{'restrictionId':99}"))));
        when(this.classes.existsByClassCode("A")).thenReturn(true);
        when(this.classes.existsByClassCodeAndIdNot("A", 5L)).thenReturn(true);
        assertEquals("error.msg.customer.class.duplicate.code", refusal(() -> this.writes.createCustomerClass(command(json))));
        assertEquals("error.msg.customer.class.duplicate.code", refusal(() -> this.writes.updateCustomerClass(5L, command(json))));
        assertThrows(CustomerClassNotFoundException.class, () -> this.writes.updateCustomerClass(6L, command("{}")));

        this.writes.deleteCustomerClass(5L, command("{}"));
        doThrow(new DataIntegrityViolationException("in use")).when(this.classes).flush();
        assertEquals("error.msg.customer.class.in.use", refusal(() -> this.writes.deleteCustomerClass(5L, command("{}"))));
        assertThrows(CustomerClassNotFoundException.class, () -> this.writes.deleteCustomerClass(6L, command("{}")));
    }

    @Test
    void readsShowTheRestrictionAndFlags() {
        final CustomerClassReadPlatformServiceImpl reads = new CustomerClassReadPlatformServiceImpl(this.fixture.context,
                this.fixture.jdbc);
        assertThat(reads.retrieveAll()).hasSize(2);
        assertThat(reads.retrieveActiveForClientDropdown()).hasSize(1);
        assertEquals("No restriction", reads.retrieveOne(1L).getRestrictionName());
        assertEquals(false, reads.retrieveOne(1L).getLoanEligible());
        assertEquals(true, reads.retrieveOne(2L).getOverdraftAllowed());
        assertThat(reads.retrieveTemplate().getRestrictionOptions())
                .extracting(CustomerClassTemplateData.RestrictionOption::getRestrictionCode).doesNotContain("OFF").hasSize(4);
        assertThrows(CustomerClassNotFoundException.class, () -> reads.retrieveOne(9L));
        this.fixture.allNeedReadPermission(List.of(reads::retrieveAll, () -> reads.retrieveOne(1L), reads::retrieveTemplate));
    }

    // ---- which client may be in a class

    @Test
    void aMatchingClientIsAccepted() {
        assertThat(assignment()).isEmpty();
        this.customerClass.setLegalFormEnum(null);
        this.customerClass.setRestrictionId(5L);
        this.customerClass.setMinAge(18);
        this.customerClass.setMaxAge(18);
        when(this.client.getDateOfBirth()).thenReturn(LocalDate.of(2008, 12, 15));
        assertThat(assignment()).as("18 today").isEmpty();
        when(this.client.getId()).thenReturn(null);
        assertThat(assignment()).as("a client not saved yet").isEmpty();
    }

    @Test
    void ageAndLegalForm() {
        this.customerClass.setMinAge(18);
        this.customerClass.setMaxAge(30);
        assertThat(assignment()).containsExactly("dateOfBirth.required");
        when(this.client.getDateOfBirth()).thenReturn(LocalDate.of(2008, 12, 16));
        assertThat(assignment()).containsExactly("age.below.minimum");
        when(this.client.getDateOfBirth()).thenReturn(LocalDate.of(1995, 12, 15));
        assertThat(assignment()).containsExactly("age.above.maximum");
        this.customerClass.setMaxAge(null);
        assertThat(assignment()).isEmpty();
        this.customerClass.setLegalFormEnum(2);
        assertThat(assignment()).containsExactly("legalForm.mismatch");
        when(this.client.getLegalForm()).thenReturn(null);
        assertThat(assignment()).containsExactly("legalForm.required");
    }

    @Test
    void statusRestrictionAndBlacklist() {
        this.customerClass.setStatus("INACTIVE");
        this.customerClass.setRestrictionId(2L);
        assertThat(assignment()).containsExactly("inactive", "restriction.inactive");
        this.customerClass.setStatus("active");
        this.customerClass.setRestrictionId(3L);
        assertThat(assignment()).containsExactly("restriction.not.effective");
        this.customerClass.setRestrictionId(4L);
        assertThat(assignment()).containsExactly("restriction.expired");
        this.customerClass.setRestrictionId(99L);
        assertThat(assignment()).containsExactly("restriction.not.found");
        this.customerClass.setRestrictionId(null);

        this.fixture.jdbc.update("INSERT INTO m_client_blacklist VALUES (20, 'REMOVED', 'Y', '2020-01-01', NULL), (20, 'ACTIVE', 'N',"
                + " '2020-01-01', NULL), (20, 'ACTIVE', 'Y', '2020-01-01', '2026-12-14'), (20, 'ACTIVE', 'Y', '2026-12-16', NULL)");
        assertThat(assignment()).isEmpty();
        this.fixture.jdbc.update("INSERT INTO m_client_blacklist VALUES (20, 'PENDING_REVIEW', 'Y', '2026-12-15', '2026-12-15')");
        assertThat(assignment()).containsExactly("blacklisted");
    }

    @Test
    void aClassMayForbidMovingToAnother() {
        final CustomerClass other = new CustomerClass();
        other.setId(6L);
        this.customerClass.setReclassificationAllowed("N");
        assertDoesNotThrow(() -> {
            this.rules.validateReclassification(null, other);
            this.rules.validateReclassification(this.customerClass, null);
            this.rules.validateReclassification(this.customerClass, this.customerClass);
        });
        assertThrows(PlatformApiDataValidationException.class, () -> this.rules.validateReclassification(this.customerClass, other));
        this.customerClass.setReclassificationAllowed("Y");
        assertDoesNotThrow(() -> this.rules.validateReclassification(this.customerClass, other));
    }

    // ---- what activation needs

    @Test
    void photoSignatureAndDocument() {
        assertThat(activation()).containsExactly("photo.required", "signature.required", "document.required");
        when(this.client.getId()).thenReturn(null);
        assertThat(activation()).hasSize(3);
        when(this.client.getId()).thenReturn(20L);
        this.fixture.jdbc.update("INSERT INTO m_document VALUES ('clients', 20, 'clientSignature')");
        this.fixture.jdbc.update("INSERT INTO m_client_identifier VALUES (20, 100)");
        when(this.client.getImageId()).thenReturn(1L);
        assertThat(activation()).as("an inactive document does not count").containsExactly("document.required");
        this.fixture.jdbc.update("INSERT INTO m_client_identifier VALUES (20, 200)");
        assertThat(activation()).isEmpty();
    }

    @Test
    void knowYourCustomerLevels() {
        nothingEnforced();
        this.customerClass.setKycLevel("BASIC");
        assertThat(activation()).hasSize(1);
        this.customerClass.setKycLevel("standard");
        assertThat(activation()).hasSize(3);
        this.customerClass.setKycLevel("ENHANCED");
        assertThat(activation()).hasSize(4).containsOnly("kyc.not.met");
        when(this.client.getId()).thenReturn(null);
        assertThat(activation()).hasSize(4);
        when(this.client.getId()).thenReturn(20L);
        this.fixture.jdbc.update("INSERT INTO m_client_identifier VALUES (20, 200)");
        when(this.client.getDateOfBirth()).thenReturn(LocalDate.of(1990, 1, 1));
        when(this.client.getEmailAddress()).thenReturn("a@example.org");
        this.fixture.jdbc.update("INSERT INTO m_client_address VALUES (20, FALSE), (21, TRUE)");
        assertThat(activation()).as("an address no longer in use does not count").containsExactly("kyc.not.met");
        this.fixture.jdbc.update("INSERT INTO m_client_address VALUES (20, TRUE)");
        for (String level : List.of("BASIC", "STANDARD", "ENHANCED", "OTHER")) {
            this.customerClass.setKycLevel(level);
            assertThat(activation()).as(level).isEmpty();
        }
    }

    @Test
    void enhancedDueDiligence() {
        nothingEnforced();
        this.customerClass.setEnhancedDueDiligence("Y");
        assertThat(activation()).containsExactly("edd.profile.required");
        final ClientComplianceProfile profile = mock(ClientComplianceProfile.class);
        when(this.profiles.findByClient_Id(20L)).thenReturn(Optional.of(profile));
        assertThat(activation()).isEmpty();
        when(profile.getIsPep()).thenReturn("Y");
        when(profile.getUsCitizenOrResident()).thenReturn("Y");
        assertThat(activation()).containsExactly("edd.pep.incomplete", "edd.fatca.required");
        when(profile.getPepPosition()).thenReturn("Minister");
        when(profile.getFatcaRegistered()).thenReturn("Y");
        assertThat(activation()).isEmpty();
    }

    private void nothingEnforced() {
        this.customerClass.setEnforceCustPhoto("N");
        this.customerClass.setEnforceCustSignature("N");
        this.customerClass.setEnforceCustDocument("N");
    }

    private List<String> assignment() {
        return problems(() -> this.rules.validateAssignment(this.customerClass, this.client));
    }

    private List<String> activation() {
        return problems(() -> this.rules.validateReadinessForActivation(this.customerClass, this.client));
    }

    private static List<String> problems(final Runnable check) {
        try {
            check.run();
            return List.of();
        } catch (final PlatformApiDataValidationException e) {
            return e.getErrors().stream().map(ApiParameterError::getUserMessageGlobalisationCode)
                    .map(code -> code.replaceFirst("validation\\.msg\\.client\\.customerClass(Id)?\\.", "")).toList();
        }
    }

    private static String refusal(final Runnable request) {
        return assertThrows(PlatformDataIntegrityException.class, request::run).getGlobalisationMessageCode();
    }
}
