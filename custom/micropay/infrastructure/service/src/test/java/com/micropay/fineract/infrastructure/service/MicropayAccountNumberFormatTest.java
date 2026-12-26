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
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import com.micropay.fineract.infrastructure.interbranch.MicropayCrossBranchTransactionAccessService;
import com.micropay.fineract.platform.configuration.MicropayConfigurationService;
import jakarta.persistence.PersistenceException;
import java.util.List;
import java.util.Optional;
import org.apache.fineract.infrastructure.accountnumberformat.data.AccountNumberFormatData;
import org.apache.fineract.infrastructure.accountnumberformat.data.AccountNumberFormatDataValidator;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormat;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatEnumerations.AccountNumberPrefixType;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepository;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberFormatRepositoryWrapper;
import org.apache.fineract.infrastructure.accountnumberformat.domain.AccountNumberSequenceScope;
import org.apache.fineract.infrastructure.accountnumberformat.domain.EntityAccountType;
import org.apache.fineract.infrastructure.accountnumberformat.exception.AccountNumberFormatNotFoundException;
import org.apache.fineract.infrastructure.accountnumberformat.service.AccountNumberStructuredGenerationService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.ApiParameterError;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.security.exception.NoAuthorizationException;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.useradministration.domain.AppUser;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** Account number formats, account numbers typed by hand, and which branch services a transaction. */
class MicropayAccountNumberFormatTest {

    private final AccountNumberFormatRepositoryWrapper formats = mock(AccountNumberFormatRepositoryWrapper.class);
    private final MicropayAccountNumberFormatWritePlatformServiceJpaRepositoryImpl writes = new MicropayAccountNumberFormatWritePlatformServiceJpaRepositoryImpl(
            this.formats, new AccountNumberFormatDataValidator(new FromJsonHelper()));
    private final AccountNumberStructuredGenerationService generator = mock(AccountNumberStructuredGenerationService.class);
    private final MicropayAccountNumberFormatReadPlatformServiceImpl reads = new MicropayAccountNumberFormatReadPlatformServiceImpl(
            MicropayReportsTest.database(), this.generator);
    private final MicropayConfigurationService configuration = mock(MicropayConfigurationService.class);

    // ---- writes

    @Test
    void aFormatIsCreatedAndChanged() {
        this.writes.createAccountNumberFormat(command("{'accountType':1,'prefixType':1}"));
        this.writes.createAccountNumberFormat(command("{'accountType':1,'prefixCharacter':'A','formatPattern':'{officeCode:3}{sequence:6}',"
                + "'sequenceScope':2,'checkDigitAlgorithm':1,'structuredEnabled':true}"));
        verify(this.formats, org.mockito.Mockito.times(2)).saveAndFlush(any());

        final AccountNumberFormat format = stored(EntityAccountType.CLIENT);
        this.writes.updateAccountNumberFormat(1L,
                command("{'prefixType':1,'prefixCharacter':' B ','formatPattern':'{officeCode:3}{sequence:6}',"
                        + "'sequenceScope':2,'checkDigitAlgorithm':1,'structuredEnabled':true}"));
        assertEquals("B", format.getPrefixCharacter());
        assertEquals(AccountNumberPrefixType.OFFICE_NAME.getValue(), format.getPrefixEnum());
        assertEquals(AccountNumberSequenceScope.OFFICE, format.getSequenceScope());
        assertTrue(format.getStructuredEnabled());
        this.writes.updateAccountNumberFormat(1L, command("{'prefixType':null,'structuredEnabled':null}"));
        assertNull(format.getPrefixEnum());
        assertEquals(false, format.getStructuredEnabled(), "empty means off");
        verify(this.formats, org.mockito.Mockito.times(4)).saveAndFlush(any());
        this.writes.updateAccountNumberFormat(1L, command("{'prefixCharacter':'B'}"));
        verify(this.formats, org.mockito.Mockito.times(4)).saveAndFlush(any());
        this.writes.deleteAccountNumberFormat(1L);
        verify(this.formats).delete(format);
    }

    @Test
    void whatAFormatMayHold() {
        stored(EntityAccountType.CLIENT);
        final String shortName = AccountNumberPrefixType.PREFIX_SHORT_NAME.getValue().toString();
        assertThat(refused("{'prefixCharacter':'" + "x".repeat(51) + "'}")).contains("prefixCharacter.exceeds.max.length");
        assertThat(refused("{'structuredEnabled':true,'formatPattern':'{nope:3}'}")).contains("formatPattern");
        final AccountNumberFormat loan = stored(EntityAccountType.LOAN);
        assertThat(refused("{'prefixType':" + shortName + "}")).contains("prefixCharacter.required");
        assertThat(refused("{'prefixType':" + shortName + ",'prefixCharacter':'" + "x".repeat(11) + "'}")).contains("exceeds.max.length");
        loan.setPrefix(null);
        this.writes.updateAccountNumberFormat(1L, command("{'structuredEnabled':true,'formatPattern':null}"));
        verify(this.formats).saveAndFlush(any());
    }

    @Test
    void oneFormatPerAccountType() {
        final IllegalStateException duplicate = new IllegalStateException("duplicate key c_account_number_format_account_type_enum_key");
        doThrow(new DataIntegrityViolationException("x", duplicate)).when(this.formats).saveAndFlush(any());
        assertThat(assertThrows(PlatformDataIntegrityException.class,
                () -> this.writes.createAccountNumberFormat(command("{'accountType':1}"))).getGlobalisationMessageCode())
                .contains("duplicate.account.type");
        doThrow(new PersistenceException(new IllegalStateException(duplicate))).when(this.formats).saveAndFlush(any());
        assertThrows(PlatformDataIntegrityException.class, () -> this.writes.createAccountNumberFormat(command("{'accountType':1}")));
        stored(EntityAccountType.CLIENT);
        doThrow(new PersistenceException(new IllegalStateException(new IllegalStateException("other")))).when(this.formats)
                .saveAndFlush(any());
        assertThrows(RuntimeException.class, () -> this.writes.updateAccountNumberFormat(1L, command("{'prefixCharacter':'A'}")));
        doThrow(new DataIntegrityViolationException("x", new IllegalStateException("other"))).when(this.formats).saveAndFlush(any());
        assertThrows(RuntimeException.class, () -> this.writes.updateAccountNumberFormat(1L, command("{'prefixCharacter':'C'}")));
    }

    // ---- reads

    @Test
    void formatsAndTemplates() {
        assertThat(this.reads.getAllAccountNumberFormats()).hasSize(2);
        final AccountNumberFormatData one = this.reads.getAccountNumberFormat(1L);
        assertThat(one).extracting("prefixCharacter", "formatPattern", "structuredEnabled").containsExactly("X", "{sequence:9}", true);
        assertThat(this.reads.getAccountNumberFormat(2L)).extracting("structuredEnabled").isNull();
        assertThrows(AccountNumberFormatNotFoundException.class, () -> this.reads.getAccountNumberFormat(9L));
        assertThat(prefixes(this.reads.retrieveTemplate(null))).hasSize(EntityAccountType.values().length);
        assertThat(prefixes(this.reads.retrieveTemplate(EntityAccountType.SHARES))).hasSize(1);
    }

    @Test
    void previews() {
        when(this.generator.preview(any(), any(), any(), any(), any())).thenReturn("0011");
        assertThat(this.reads.previewAccountNumber(1, 1L, null, null, null, null, null)).extracting("accountNumber", "accountType")
                .containsExactly("0011", 1);
        assertThat(this.reads.previewAccountNumber(1, 1L, null, null, "{officeCode:3}{sequence:6}", 2, 1)).extracting("formatPattern")
                .isEqualTo("{officeCode:3}{sequence:6}");
        assertThrows(PlatformApiDataValidationException.class,
                () -> this.reads.previewAccountNumber(1, 1L, null, null, "{nope:1}", null, null));
        assertThrows(PlatformApiDataValidationException.class, () -> this.reads.previewAccountNumber(null, 1L, null, null, null, null, null));
        assertThrows(PlatformApiDataValidationException.class, () -> this.reads.previewAccountNumber(99, 1L, null, null, null, null, null));
    }

    // ---- numbers typed by hand

    @Test
    void aTypedNumberHasTheLengthOfTheFormat() {
        final AccountNumberFormatRepository repository = mock(AccountNumberFormatRepository.class);
        final MicropayAccountNumberManualEntryValidator validator = new MicropayAccountNumberManualEntryValidator(this.configuration,
                repository);
        final AccountNumberFormat format = new AccountNumberFormat(EntityAccountType.CLIENT, null, null);
        assertDoesNotThrow(() -> validator.validateManualAccountNumberIfStructuredModeEnabled(EntityAccountType.CLIENT, "1"));
        when(this.configuration.isStructuredAccountNumberFormatsEnabled()).thenReturn(true);
        assertDoesNotThrow(() -> validator.validateManualAccountNumberIfStructuredModeEnabled(EntityAccountType.CLIENT, "1"));
        when(repository.findOneByAccountTypeEnum(anyInt())).thenReturn(format);
        assertDoesNotThrow(() -> validator.validateManualAccountNumberIfStructuredModeEnabled(EntityAccountType.CLIENT, "1"));
        format.setStructuredEnabled(true);
        assertDoesNotThrow(() -> validator.validateManualAccountNumberIfStructuredModeEnabled(EntityAccountType.CLIENT, " "));
        assertDoesNotThrow(() -> validator.validateManualAccountNumberIfStructuredModeEnabled(EntityAccountType.CLIENT, "1234567890123"));
        format.setFormatPattern("{sequence:6}");
        assertThrows(PlatformApiDataValidationException.class,
                () -> validator.validateManualAccountNumberIfStructuredModeEnabled(EntityAccountType.CLIENT, "1234567"));
    }

    // ---- which branch services a transaction

    @Test
    void theServicingBranch() {
        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        final MicropayCrossBranchTransactionAccessService access = new MicropayCrossBranchTransactionAccessService(this.configuration,
                context);
        final Office branch = office(2L, ".2.");
        final Office below = office(3L, ".2.3.");
        final Office other = office(4L, ".4.");
        assertThat(access.resolveTransactionOffice(other)).as("nobody signed in").isEmpty();
        final AppUser user = mock(AppUser.class);
        when(user.getOffice()).thenReturn(branch);
        when(context.getAuthenticatedUserIfPresent()).thenReturn(user);
        assertThat(access.resolveTransactionOffice(null)).isEmpty();
        assertThat(access.resolveTransactionOffice(branch)).isEmpty();
        assertThat(access.resolveTransactionOffice(below)).isEmpty();
        assertThrows(NoAuthorizationException.class, () -> access.resolveTransactionOffice(other));
        assertThat(access.<Optional<Office>>withServicingOffice(other, () -> access.resolveTransactionOffice(branch))).as("switched off")
                .isEmpty();

        when(this.configuration.isCrossBranchServicingEnabled()).thenReturn(true);
        assertTrue(access.isCrossBranchServicingEnabled());
        assertFalse(access.isCrossBranchTransactionEnabledForCurrentUser());
        assertThrows(NoAuthorizationException.class, () -> access.resolveTransactionOffice(other));
        when(user.hasSpecificPermissionTo(any())).thenReturn(true);
        assertThat(access.resolveTransactionOffice(other)).contains(branch);
        assertThat(access.<Optional<Office>>withServicingOffice(other, () -> access.resolveTransactionOffice(branch))).contains(other);
        assertThat(access.<Optional<Office>>withServicingOffice(null, () -> access.resolveTransactionOffice(other))).contains(branch);
        assertThat(access.resolveTransactionOffice(branch)).as("the choice ends with the action").isEmpty();
        assertThat(access.<Optional<Office>>withForcedServicingOffice(branch, () -> access.resolveTransactionOffice(below)))
                .as("batches bridge to a sub-office too").contains(branch);
        assertThat(access.<Optional<Office>>withForcedServicingOffice(branch, () -> access.resolveTransactionOffice(branch))).isEmpty();
        when(context.getAuthenticatedUserIfPresent()).thenReturn(null);
        assertFalse(access.isCrossBranchTransactionEnabledForCurrentUser());
    }

    // ---- set-up

    private static Office office(final Long id, final String hierarchy) {
        final Office office = mock(Office.class);
        when(office.getId()).thenReturn(id);
        when(office.getHierarchy()).thenReturn(hierarchy);
        return office;
    }

    private static java.util.Map<?, ?> prefixes(final AccountNumberFormatData template) {
        return assertThat(template).extracting("prefixTypeOptions").actual() instanceof java.util.Map<?, ?> map ? map : java.util.Map.of();
    }

    private AccountNumberFormat stored(final EntityAccountType type) {
        final AccountNumberFormat format = new AccountNumberFormat(type, null, null);
        when(this.formats.findOneWithNotFoundDetection(1L)).thenReturn(format);
        return format;
    }

    private String refused(final String json) {
        final PlatformApiDataValidationException refusal = assertThrows(PlatformApiDataValidationException.class,
                () -> this.writes.updateAccountNumberFormat(1L, command(json)));
        verify(this.formats, never()).saveAndFlush(any());
        return List.copyOf(refusal.getErrors()).stream().map(ApiParameterError::getUserMessageGlobalisationCode).toList().toString();
    }

    private static JsonCommand command(final String text) {
        final String json = text.replace('\'', '"');
        return JsonCommand.fromExistingCommand(1L, json, JsonParser.parseString(json), new FromJsonHelper(), null, null, null, null, null,
                null, null, null, null);
    }
}
