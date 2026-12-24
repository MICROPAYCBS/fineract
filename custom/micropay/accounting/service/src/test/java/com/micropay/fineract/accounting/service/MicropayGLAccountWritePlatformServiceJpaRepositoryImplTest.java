/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fineract.accounting.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.google.gson.JsonParser;
import java.sql.SQLException;
import java.util.Optional;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepository;
import org.apache.fineract.accounting.glaccount.exception.GLAccountDisableException;
import org.apache.fineract.accounting.glaccount.exception.GLAccountDuplicateException;
import org.apache.fineract.accounting.glaccount.exception.GLAccountInvalidDeleteException;
import org.apache.fineract.accounting.glaccount.exception.GLAccountInvalidParentException;
import org.apache.fineract.accounting.glaccount.exception.GLAccountInvalidUpdateException;
import org.apache.fineract.accounting.glaccount.exception.GLAccountNotFoundException;
import org.apache.fineract.accounting.glaccount.exception.InvalidParentGLAccountHeadException;
import org.apache.fineract.accounting.glaccount.serialization.GLAccountCommandFromApiJsonDeserializer;
import org.apache.fineract.accounting.glaccount.service.GlAccountStructuredCodeValidator;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.accounting.producttoaccountmapping.domain.ProductToGLAccountMapping;
import org.apache.fineract.accounting.producttoaccountmapping.domain.ProductToGLAccountMappingRepository;
import org.apache.fineract.infrastructure.codes.domain.CodeValue;
import org.apache.fineract.infrastructure.codes.domain.CodeValueRepositoryWrapper;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.PlatformDataIntegrityException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class MicropayGLAccountWritePlatformServiceJpaRepositoryImplTest {

    private static final int ASSET = 1;
    private static final int DETAIL = 1;
    private static final int HEADER = 2;
    private static final Long ACCOUNT_ID = 10L;
    private static final Long PARENT_ID = 2L;

    @Mock
    private GLAccountRepository glAccountRepository;
    @Mock
    private JournalEntryRepository glJournalEntryRepository;
    @Mock
    private ProductToGLAccountMappingRepository productToGLAccountMappingRepository;
    @Mock
    private CodeValueRepositoryWrapper codeValueRepositoryWrapper;
    @Mock
    private JdbcTemplate jdbcTemplate;
    @Mock
    private GlAccountStructuredCodeValidator glAccountStructuredCodeValidator;

    private final FromJsonHelper fromJsonHelper = new FromJsonHelper();
    private MicropayGLAccountWritePlatformServiceJpaRepositoryImpl underTest;

    @BeforeEach
    void setUp() {
        this.underTest = new MicropayGLAccountWritePlatformServiceJpaRepositoryImpl(this.glAccountRepository, this.glJournalEntryRepository,
                this.productToGLAccountMappingRepository, new GLAccountCommandFromApiJsonDeserializer(this.fromJsonHelper),
                this.codeValueRepositoryWrapper, this.jdbcTemplate, this.glAccountStructuredCodeValidator);
    }

    @Nested
    class Create {

        @Test
        void aTopLevelAccountIsSavedWithTheRootHierarchy() {
            final GLAccount[] saved = savedAccount();

            final CommandProcessingResult result = underTest.createGLAccount(command(newAccount(ASSET, "")));

            assertThat(result.getResourceId()).isEqualTo(ACCOUNT_ID);
            assertThat(saved[0].getName()).isEqualTo("Cash");
            assertThat(saved[0].getGlCode()).isEqualTo("1001");
            assertThat(saved[0].getHierarchy()).isEqualTo(".");
            assertThat(saved[0].getTagId()).isNull();
            verify(glAccountStructuredCodeValidator).validateIfEnabled("1001", ASSET, null);
        }

        @Test
        void aChildAccountIsPlacedUnderItsHeader() {
            final GLAccount[] saved = savedAccount();
            exists(PARENT_ID, HEADER);

            underTest.createGLAccount(command(newAccount(ASSET, ",\"parentId\":2")));

            assertThat(saved[0].getParent().getId()).isEqualTo(PARENT_ID);
            assertThat(saved[0].getHierarchy()).isEqualTo(".10.");
            verify(glAccountStructuredCodeValidator).validateIfEnabled("1001", ASSET, "GL-2");
        }

        @Test
        void aDetailAccountCannotBeAParent() {
            exists(PARENT_ID, DETAIL);

            assertThatThrownBy(() -> underTest.createGLAccount(command(newAccount(ASSET, ",\"parentId\":2"))))
                    .isInstanceOf(GLAccountInvalidParentException.class);
            verify(glAccountRepository, never()).saveAndFlush(any());
        }

        @Test
        void anUnknownParentIsRefused() {
            assertThatThrownBy(() -> underTest.createGLAccount(command(newAccount(ASSET, ",\"parentId\":2"))))
                    .isInstanceOf(GLAccountNotFoundException.class);
        }

        @ParameterizedTest
        @CsvSource({ "1,AssetAccountTags", "2,LiabilityAccountTags", "3,EquityAccountTags", "4,IncomeAccountTags", "5,ExpenseAccountTags" })
        void theTagMustBelongToTheAccountType(final int type, final String code) {
            final GLAccount[] saved = savedAccount();
            final CodeValue tag = new CodeValue();
            when(codeValueRepositoryWrapper.findOneByCodeNameAndIdWithNotFoundDetection(code, 8L)).thenReturn(tag);

            underTest.createGLAccount(command(newAccount(type, ",\"tagId\":8")));

            assertThat(saved[0].getTagId()).isSameAs(tag);
        }

        @Test
        void aMissingNameIsRefused() {
            assertThatThrownBy(() -> underTest.createGLAccount(command("{\"glCode\":\"1001\",\"type\":1}")))
                    .isInstanceOf(PlatformApiDataValidationException.class);
            verifyNoInteractions(glAccountRepository);
        }

        /** MySQL and PostgreSQL name the unique constraint of the GL code differently. */
        @ParameterizedTest
        @ValueSource(strings = { "Duplicate entry '1001' for key 'acc_gl_account.acc_gl_code'",
                "duplicate key value violates unique constraint \"acc_gl_account_gl_code_key\"" })
        void aDuplicateCodeIsNamedInTheError(final String message) {
            when(glAccountRepository.saveAndFlush(any())).thenThrow(violation(message));

            assertThatThrownBy(() -> underTest.createGLAccount(command(newAccount(ASSET, ""))))
                    .isInstanceOf(GLAccountDuplicateException.class).hasMessageContaining("1001");
        }

        @Test
        void anotherDatabaseErrorIsReportedAsADataProblem() {
            when(glAccountRepository.saveAndFlush(any())).thenThrow(violation("something else"));

            assertThatThrownBy(() -> underTest.createGLAccount(command(newAccount(ASSET, ""))))
                    .isInstanceOf(PlatformDataIntegrityException.class);
        }
    }

    @Nested
    class Update {

        @Test
        void aNewNameIsSavedAndReported() {
            final GLAccount account = exists(ACCOUNT_ID, DETAIL);

            final CommandProcessingResult result = underTest.updateGLAccount(ACCOUNT_ID, command("{\"name\":\"Vault\"}"));

            assertThat(account.getName()).isEqualTo("Vault");
            assertThat(result.getChanges()).containsOnlyKeys("name");
            verify(glAccountRepository).saveAndFlush(account);
            verifyNoInteractions(glAccountStructuredCodeValidator);
        }

        @Test
        void theSameNameSavesNothing() {
            exists(ACCOUNT_ID, DETAIL);

            underTest.updateGLAccount(ACCOUNT_ID, command("{\"name\":\"Account 10\"}"));

            verify(glAccountRepository, never()).saveAndFlush(any());
        }

        @Test
        void anUnknownAccountIsNotFound() {
            assertThatThrownBy(() -> underTest.updateGLAccount(ACCOUNT_ID, command("{\"name\":\"Vault\"}")))
                    .isInstanceOf(GLAccountNotFoundException.class);
        }

        @Test
        void anAccountCannotBeItsOwnParent() {
            assertThatThrownBy(() -> underTest.updateGLAccount(ACCOUNT_ID, command("{\"parentId\":10}")))
                    .isInstanceOf(InvalidParentGLAccountHeadException.class);
        }

        @Test
        void aNewParentMovesTheAccountAndChecksItsCode() {
            final GLAccount account = exists(ACCOUNT_ID, DETAIL);
            final GLAccount parent = exists(PARENT_ID, HEADER);

            underTest.updateGLAccount(ACCOUNT_ID, command("{\"parentId\":2}"));

            assertThat(account.getParent()).isSameAs(parent);
            assertThat(account.getHierarchy()).isEqualTo(".10.");
            verify(glAccountStructuredCodeValidator).validateIfEnabled("GL-10", ASSET, "GL-2");
        }

        @Test
        void aNewCodeIsCheckedWithoutAParent() {
            exists(ACCOUNT_ID, DETAIL);

            underTest.updateGLAccount(ACCOUNT_ID, command("{\"glCode\":\"1002\"}"));

            verify(glAccountStructuredCodeValidator).validateIfEnabled("1002", ASSET, null);
        }

        @Test
        void aNewTagIsLookedUpForTheAccountType() {
            final GLAccount account = exists(ACCOUNT_ID, DETAIL);
            final CodeValue tag = new CodeValue();
            when(codeValueRepositoryWrapper.findOneByCodeNameAndIdWithNotFoundDetection("AssetAccountTags", 8L)).thenReturn(tag);

            underTest.updateGLAccount(ACCOUNT_ID, command("{\"name\":\"Vault\",\"tagId\":8}"));

            assertThat(account.getTagId()).isSameAs(tag);
        }

        @Test
        void anEmptyTagIsRemoved() {
            final GLAccount account = exists(ACCOUNT_ID, DETAIL);
            final CodeValue tag = new CodeValue();
            ReflectionTestUtils.setField(tag, "id", 8L);
            account.setTagId(tag);

            underTest.updateGLAccount(ACCOUNT_ID, command("{\"name\":\"Vault\",\"tagId\":null}"));

            assertThat(account.getTagId()).isNull();
        }

        @Test
        void anAccountWithEntriesCannotBecomeAHeader() {
            exists(ACCOUNT_ID, DETAIL);
            when(glJournalEntryRepository.exists(anyEntry())).thenReturn(true);

            assertThatThrownBy(() -> underTest.updateGLAccount(ACCOUNT_ID, command("{\"name\":\"Vault\",\"usage\":2}")))
                    .isInstanceOf(GLAccountInvalidUpdateException.class);
            verify(glAccountRepository, never()).saveAndFlush(any());
        }

        @Test
        void anAccountWithoutEntriesCanBecomeAHeader() {
            final GLAccount account = exists(ACCOUNT_ID, DETAIL);

            underTest.updateGLAccount(ACCOUNT_ID, command("{\"name\":\"Vault\",\"usage\":2}"));

            assertThat(account.isHeaderAccount()).isTrue();
        }

        @Test
        void anAccountOfAProductCannotBeDisabled() {
            when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(ACCOUNT_ID))).thenReturn(1);

            assertThatThrownBy(() -> underTest.updateGLAccount(ACCOUNT_ID, command("{\"disabled\":true}")))
                    .isInstanceOf(GLAccountDisableException.class);
        }

        @Test
        void anUnusedAccountCanBeDisabledAndEnabledAgain() {
            final GLAccount account = exists(ACCOUNT_ID, DETAIL);
            when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq(ACCOUNT_ID))).thenReturn(0)
                    .thenThrow(new EmptyResultDataAccessException(1));

            underTest.updateGLAccount(ACCOUNT_ID, command("{\"disabled\":true}"));
            assertThat(account.isDisabled()).isTrue();

            underTest.updateGLAccount(ACCOUNT_ID, command("{\"disabled\":false}"));
            assertThat(account.isDisabled()).isFalse();
        }

        @Test
        void aCodeOfAnotherAccountIsRefused() {
            exists(ACCOUNT_ID, DETAIL);
            when(glAccountRepository.saveAndFlush(any())).thenThrow(violation("constraint \"acc_gl_account_gl_code_key\""));

            assertThatThrownBy(() -> underTest.updateGLAccount(ACCOUNT_ID, command("{\"glCode\":\"1002\"}")))
                    .isInstanceOf(GLAccountDuplicateException.class);
        }
    }

    @Nested
    class Delete {

        @Test
        void anUnusedAccountIsDeleted() {
            final GLAccount account = exists(ACCOUNT_ID, HEADER);

            assertThat(underTest.deleteGLAccount(ACCOUNT_ID).getResourceId()).isEqualTo(ACCOUNT_ID);

            verify(glAccountRepository).delete(account);
        }

        @Test
        void anUnknownAccountIsNotFound() {
            assertThatThrownBy(() -> underTest.deleteGLAccount(ACCOUNT_ID)).isInstanceOf(GLAccountNotFoundException.class);
        }

        @Test
        void aHeaderWithAccountsUnderItIsKept() {
            exists(ACCOUNT_ID, HEADER).getChildren().add(account(11L, DETAIL));

            assertRefused("error.msg.glaccount.glcode.invalid.delete.has.children");
        }

        @Test
        void anAccountWithEntriesIsKept() {
            exists(ACCOUNT_ID, DETAIL);
            when(glJournalEntryRepository.exists(anyEntry())).thenReturn(true);

            assertRefused("error.msg.glaccount.glcode.invalid.delete.transactions.logged");
        }

        @Test
        void anAccountOfAProductIsKept() {
            exists(ACCOUNT_ID, DETAIL);
            when(productToGLAccountMappingRepository.exists(org.mockito.ArgumentMatchers.<Specification<ProductToGLAccountMapping>>any()))
                    .thenReturn(true);

            assertRefused("error.msg.glaccount.glcode.invalid.delete.product.mapping");
        }

        private void assertRefused(final String code) {
            assertThatThrownBy(() -> underTest.deleteGLAccount(ACCOUNT_ID)).isInstanceOf(GLAccountInvalidDeleteException.class)
                    .hasFieldOrPropertyWithValue("globalisationMessageCode", code);
            verify(glAccountRepository, never()).delete(any(GLAccount.class));
        }
    }

    private static Specification<JournalEntry> anyEntry() {
        return any();
    }

    /** Gives a saved account its id, as the database does. */
    private GLAccount[] savedAccount() {
        final GLAccount[] saved = new GLAccount[1];
        when(this.glAccountRepository.saveAndFlush(any())).thenAnswer(call -> {
            saved[0] = call.getArgument(0);
            ReflectionTestUtils.setField(saved[0], "id", ACCOUNT_ID);
            return saved[0];
        });
        return saved;
    }

    private GLAccount exists(final Long id, final int usage) {
        final GLAccount account = account(id, usage);
        when(this.glAccountRepository.findById(id)).thenReturn(Optional.of(account));
        return account;
    }

    private static GLAccount account(final Long id, final int usage) {
        final GLAccount account = new GLAccount().setName("Account " + id).setGlCode("GL-" + id).setType(ASSET).setUsage(usage)
                .setHierarchy(".");
        ReflectionTestUtils.setField(account, "id", id);
        return account;
    }

    private static DataIntegrityViolationException violation(final String message) {
        return new DataIntegrityViolationException("could not save", new SQLException(message));
    }

    private static String newAccount(final int type, final String more) {
        return "{\"name\":\"Cash\",\"glCode\":\"1001\",\"manualEntriesAllowed\":true,\"usage\":1,\"type\":" + type + more + "}";
    }

    private JsonCommand command(final String json) {
        final String withLocale = json.replaceFirst("\\{", "{\"locale\":\"en\",");
        return JsonCommand.from(json, JsonParser.parseString(withLocale), this.fromJsonHelper, "GLACCOUNT", null, null, null, null, null,
                null, null, "/glaccounts", null, null, null, null, null);
    }
}
