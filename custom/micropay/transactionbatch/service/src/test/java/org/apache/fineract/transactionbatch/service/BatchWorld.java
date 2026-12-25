/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.transactionbatch.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;

import com.google.gson.JsonParser;
import com.micropay.fineract.infrastructure.interbranch.MicropayCrossBranchTransactionAccessService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.apache.fineract.accounting.closure.domain.GLClosure;
import org.apache.fineract.accounting.closure.domain.GLClosureRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccount;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepository;
import org.apache.fineract.accounting.glaccount.domain.GLAccountRepositoryWrapper;
import org.apache.fineract.accounting.glaccount.domain.GLAccountUsage;
import org.apache.fineract.accounting.journalentry.domain.JournalEntry;
import org.apache.fineract.accounting.journalentry.domain.JournalEntryRepository;
import org.apache.fineract.commands.domain.CommandSourceRepository;
import org.apache.fineract.infrastructure.businessdate.domain.BusinessDateType;
import org.apache.fineract.infrastructure.configuration.domain.ConfigurationDomainService;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.domain.AbstractPersistableCustom;
import org.apache.fineract.infrastructure.core.domain.FineractPlatformTenant;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.apache.fineract.infrastructure.core.service.ThreadLocalContextUtil;
import org.apache.fineract.infrastructure.interbranch.service.InterBranchGlAccountReadService;
import org.apache.fineract.infrastructure.security.service.PlatformSecurityContext;
import org.apache.fineract.organisation.monetary.domain.MonetaryCurrency;
import org.apache.fineract.organisation.monetary.domain.OrganisationCurrency;
import org.apache.fineract.organisation.monetary.domain.OrganisationCurrencyRepository;
import org.apache.fineract.organisation.office.domain.Office;
import org.apache.fineract.organisation.office.domain.OfficeRepository;
import org.apache.fineract.organisation.office.domain.OfficeRepositoryWrapper;
import org.apache.fineract.portfolio.savings.DepositAccountType;
import org.apache.fineract.portfolio.savings.domain.SavingsAccount;
import org.apache.fineract.portfolio.savings.domain.SavingsAccountRepository;
import org.apache.fineract.portfolio.savings.domain.SavingsProduct;
import org.apache.fineract.portfolio.savings.service.SavingsAccountWritePlatformService;
import org.apache.fineract.transactionbatch.domain.TransactionBatch;
import org.apache.fineract.transactionbatch.domain.TransactionBatchConfig;
import org.apache.fineract.transactionbatch.domain.TransactionBatchConfigRepository;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItem;
import org.apache.fineract.transactionbatch.domain.TransactionBatchItemRepository;
import org.apache.fineract.transactionbatch.domain.TransactionBatchPosting;
import org.apache.fineract.transactionbatch.domain.TransactionBatchPostingRepository;
import org.apache.fineract.transactionbatch.domain.TransactionBatchRepository;
import org.apache.fineract.transactionbatch.domain.TransactionBatchRun;
import org.apache.fineract.transactionbatch.domain.TransactionBatchRunRepository;
import org.apache.fineract.transactionbatch.domain.TransactionBatchSetting;
import org.apache.fineract.transactionbatch.domain.TransactionBatchSettingRepository;
import org.apache.fineract.useradministration.domain.AppUser;
import org.mockito.Answers;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * The module's own services wired together over repositories that keep their rows in memory. Head office (1) has the
 * branches Kampala (2) and Jinja (3), the user sits in head office, and USD has a clearing and a suspense account.
 */
final class BatchWorld {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 15);
    static final long HEAD_OFFICE = 1L;
    static final long KAMPALA = 2L;
    static final long JINJA = 3L;
    static final long USER = 7L;
    static final long CLEARING = 100L;
    static final long SUSPENSE = 101L;
    static final long EXPENSE = 102L;
    static final long INCOME = 103L;
    static final long HEADER_GL = 104L;
    static final long BRIDGE = 105L;
    static final long SAVINGS = 42L;

    final Map<Long, TransactionBatch> batches = new TreeMap<>();
    final Map<Long, TransactionBatchItem> items = new TreeMap<>();
    final Map<Long, TransactionBatchRun> runs = new TreeMap<>();
    final Map<Long, TransactionBatchPosting> postings = new TreeMap<>();
    final Map<String, TransactionBatchSetting> currencySettings = new HashMap<>();
    final List<JournalEntry> entries = new ArrayList<>();
    /** Customer postings: side, account, GL account, amount and external id. */
    final List<String> customerPostings = new ArrayList<>();
    /** Offices closed up to and including a date. */
    final Map<Long, LocalDate> closures = new HashMap<>();
    final Set<Long> closedGl = new HashSet<>();
    TransactionBatchConfig config = config();
    Long pendingCommand;
    RuntimeException customerFailure;
    boolean crossBranchServicing = true;

    private final AtomicLong ids = new AtomicLong(1000);
    private final Map<Long, Office> offices = new HashMap<>();
    private final Map<Long, GLAccount> glAccounts = new HashMap<>();
    private final FromJsonHelper json = new FromJsonHelper();

    final AppUser user = mock(AppUser.class);
    final SavingsAccount savings = mock(SavingsAccount.class);
    final ConfigurationDomainService configuration = mock(ConfigurationDomainService.class);
    final CommandSourceRepository commandSources = mock(CommandSourceRepository.class);
    final TransactionBatchRepository batchRepository = mock(TransactionBatchRepository.class);
    final TransactionBatchItemRepository itemRepository = mock(TransactionBatchItemRepository.class);
    final TransactionBatchPostingRepository postingRepository = mock(TransactionBatchPostingRepository.class);
    final TransactionBatchSettingRepository settingRepository = mock(TransactionBatchSettingRepository.class);
    final MicropayCrossBranchTransactionAccessService crossBranch = mock(MicropayCrossBranchTransactionAccessService.class);

    final TransactionBatchAccess access;
    final TransactionBatchWritePlatformService writes;
    final TransactionBatchSubmitService submits;
    final TransactionBatchPostingService poster;
    final TransactionBatchRunTx runTx;
    final TransactionBatchRepairService repairs;
    final TransactionBatchImportService imports;
    final TransactionBatchSettingService settings;
    final TransactionBatchRejectionCleanupService rejections;

    BatchWorld() {
        today(TODAY);
        office(HEAD_OFFICE, ".1.", "Head Office");
        office(KAMPALA, ".1.2.", "Kampala");
        office(JINJA, ".1.3.", "Jinja");
        for (final long id : new long[] { CLEARING, SUSPENSE, EXPENSE, INCOME, HEADER_GL, BRIDGE }) {
            final GLAccount account = new GLAccount().setGlCode("GL" + id).setDisabled(false).setManualEntriesAllowed(true)
                    .setUsage((id == HEADER_GL ? GLAccountUsage.HEADER : GLAccountUsage.DETAIL).getValue());
            account.setId(id);
            this.glAccounts.put(id, account);
        }
        currency("USD", CLEARING, SUSPENSE);
        lenient().when(this.user.getId()).thenReturn(USER);
        userIn(HEAD_OFFICE);

        final OfficeRepositoryWrapper officeWrapper = mock(OfficeRepositoryWrapper.class);
        lenient().when(officeWrapper.findOneWithNotFoundDetection(anyLong())).thenAnswer(call -> this.offices.get(call.getArgument(0)));
        final OfficeRepository officeRepository = mock(OfficeRepository.class);
        lenient().when(officeRepository.findByExternalId(any())).thenAnswer(call -> this.offices.values().stream().filter(
                o -> o.getName().equals(call.getArgument(0, org.apache.fineract.infrastructure.core.domain.ExternalId.class).getValue()))
                .findFirst());
        final RunStore runStore = new RunStore();
        final GLAccountRepository glRepository = mock(GLAccountRepository.class);
        lenient().when(glRepository.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(this.glAccounts.get(call.getArgument(0))));
        lenient().when(glRepository.findOneByGlCode(anyString()))
                .thenAnswer(call -> this.glAccounts.values().stream().filter(gl -> gl.getGlCode().equals(call.getArgument(0))).findFirst());
        final OrganisationCurrencyRepository currencies = mock(OrganisationCurrencyRepository.class);
        final OrganisationCurrency known = mock(OrganisationCurrency.class);
        lenient().when(currencies.findOneByCode(anyString()))
                .thenAnswer(call -> Set.of("USD", "UGX").contains(call.<String>getArgument(0)) ? known : null);
        final SavingsAccountRepository savingsRepository = savingsRepository();
        wireRows();

        final PlatformSecurityContext context = mock(PlatformSecurityContext.class);
        lenient().when(context.authenticatedUser()).thenReturn(this.user);
        final TransactionBatchConfigRepository configs = mock(TransactionBatchConfigRepository.class);
        lenient().when(configs.findById(1L)).thenAnswer(call -> Optional.ofNullable(this.config));
        lenient().when(configs.save(any())).thenAnswer(call -> this.config = call.getArgument(0));
        lenient().when(this.crossBranch.isCrossBranchServicingEnabled()).thenAnswer(call -> this.crossBranchServicing);
        lenient().when(this.crossBranch.withForcedServicingOffice(any(), any())).thenAnswer(call -> call.<Supplier<?>>getArgument(1).get());
        this.access = new TransactionBatchAccess(context, this.batchRepository, this.itemRepository, configs, officeWrapper,
                this.crossBranch);
        ReflectionTestUtils.setField(this.access, "entityManager", entityManager());

        final GLAccountRepositoryWrapper glWrapper = mock(GLAccountRepositoryWrapper.class);
        lenient().when(glWrapper.findOneWithNotFoundDetection(anyLong())).thenAnswer(call -> {
            if (this.closedGl.contains(call.<Long>getArgument(0))) {
                throw new IllegalStateException("GL account is gone");
            }
            return this.glAccounts.get(call.getArgument(0));
        });
        final JournalEntryRepository journal = mock(JournalEntryRepository.class);
        lenient().when(journal.save(any(JournalEntry.class))).thenAnswer(call -> {
            this.entries.add(call.getArgument(0));
            return call.getArgument(0);
        });
        final GLClosureRepository closureRepository = mock(GLClosureRepository.class);
        lenient().when(closureRepository.getLatestGLClosureByBranch(anyLong())).thenAnswer(call -> closure(call.getArgument(0)));
        final InterBranchGlAccountReadService bridges = mock(InterBranchGlAccountReadService.class);
        lenient().when(bridges.resolveClearingAccount(anyLong(), anyLong(), anyString())).thenReturn(this.glAccounts.get(BRIDGE));

        final TransactionBatchValidator validator = new TransactionBatchValidator(this.json);
        final TransactionBatchAccountRules accountRules = new TransactionBatchAccountRules(glRepository, currencies, savingsRepository);
        final TransactionBatchJournalPoster journalPoster = new TransactionBatchJournalPoster(officeWrapper, glWrapper, journal,
                closureRepository, bridges);
        final TransactionBatchBranchRules branchRules = new TransactionBatchBranchRules(this.access, accountRules, journalPoster);
        final TransactionBatchCustomerPoster customerPoster = new TransactionBatchCustomerPoster(savingsWrites(), this.crossBranch,
                officeWrapper, this.json, this.access, accountRules);
        this.writes = new TransactionBatchWritePlatformService(this.access, this.batchRepository, this.itemRepository, validator,
                accountRules, new TransactionBatchReferenceGenerator(), branchRules);
        this.submits = new TransactionBatchSubmitService(this.access, this.itemRepository, accountRules, branchRules,
                this.settingRepository, this.configuration, this.commandSources);
        this.runTx = new TransactionBatchRunTx(this.batchRepository, runStore.repository, this.postingRepository, this.access);
        this.poster = new TransactionBatchPostingService(this.batchRepository, this.itemRepository, this.postingRepository,
                savingsRepository, journalPoster,
                new TransactionBatchItemPoster(this.itemRepository, runStore.repository, this.postingRepository, this.settingRepository,
                        journalPoster, customerPoster, this.access, accountRules),
                new TransactionBatchSuspensePoster(this.itemRepository, runStore.repository, this.postingRepository, this.settingRepository,
                        journalPoster, this.access),
                this.runTx);
        this.repairs = new TransactionBatchRepairService(this.access, this.itemRepository, this.postingRepository, runStore.repository,
                this.settingRepository, journalPoster, customerPoster, accountRules);
        this.imports = new TransactionBatchImportService(this.access, this.writes, this.itemRepository, glRepository, savingsRepository,
                accountRules, officeRepository);
        this.settings = new TransactionBatchSettingService(validator, accountRules, configs, this.settingRepository, this.access);
        this.rejections = new TransactionBatchRejectionCleanupService(this.batchRepository);
    }

    // ---- what a test does ----

    static void today(final LocalDate date) {
        ThreadLocalContextUtil.setTenant(new FineractPlatformTenant(1L, "default", "Default", "Africa/Kampala", null));
        ThreadLocalContextUtil.setBusinessDates(new HashMap<>(Map.of(BusinessDateType.BUSINESS_DATE, date)));
    }

    void userIn(final long officeId) {
        final Office own = this.offices.get(officeId);
        lenient().when(this.user.getOffice()).thenReturn(own);
    }

    void currency(final String code, final long clearing, final long suspense) {
        final TransactionBatchSetting setting = new TransactionBatchSetting();
        setting.setCurrencyCode(code);
        setting.setClearingGlAccountId(clearing);
        setting.setSuspenseGlAccountId(suspense);
        this.currencySettings.put(code, setting);
    }

    TransactionBatch oneOff() {
        return oneOff("");
    }

    TransactionBatch oneOff(final String more) {
        return create("{\"description\": \"Salaries\", \"recurring\": false" + more + "," + DATES + "}");
    }

    TransactionBatch recurring(final int number, final String unit, final String next, final String expiry) {
        return create("{\"description\": \"Rent\", \"recurring\": true, \"frequencyNumber\": " + number + ", \"frequencyUnit\": \"" + unit
                + "\", \"nextPostingDate\": \"" + next + "\", \"expiryDate\": \"" + expiry + "\"," + DATES + "}");
    }

    private TransactionBatch create(final String body) {
        return this.batches.get(this.writes.create(command(null, null, body)).getResourceId());
    }

    static final String DATES = "\"dateFormat\": \"yyyy-MM-dd\", \"locale\": \"en\"";

    TransactionBatchItem gl(final TransactionBatch batch, final long account, final String side, final String amount,
            final LocalDate date) {
        return add(batch, "\"accountType\": \"GL\", \"glAccountId\": " + account, side, amount, date);
    }

    TransactionBatchItem customer(final TransactionBatch batch, final String side, final String amount, final LocalDate date) {
        return add(batch, "\"accountType\": \"CUSTOMER\", \"savingsAccountId\": " + SAVINGS, side, amount, date);
    }

    TransactionBatchItem add(final TransactionBatch batch, final String account, final String side, final String amount,
            final LocalDate date) {
        return this.items.get(this.writes.addItem(command(batch.getId(), null, item(account, side, amount, date))).getResourceId());
    }

    static String item(final String account, final String side, final String amount, final LocalDate date) {
        return "{" + account + ", \"side\": \"" + side + "\", \"currencyCode\": \"USD\", \"amount\": " + amount + ", \"valueDate\": \""
                + date + "\"," + DATES + "}";
    }

    TransactionBatch active(final TransactionBatch batch) {
        this.submits.submit(command(batch.getId(), null, "{}"));
        return batch;
    }

    JsonCommand command(final Long entityId, final Long subentityId, final String body) {
        return JsonCommand.from(body, JsonParser.parseString(body), this.json, null, entityId, subentityId, null, null, null, null, null,
                null, null, null, null, null, null);
    }

    JsonCommand held(final Long commandId, final Long entityId) {
        return JsonCommand.fromExistingCommand(commandId, "{}", JsonParser.parseString("{}"), this.json, null, entityId, null, null, null,
                null, null, null, null);
    }

    /** Debits less credits per office and GL account, without those that end at 0. */
    Map<String, Integer> books() {
        final Map<String, Integer> books = new TreeMap<>();
        for (final JournalEntry entry : this.entries) {
            books.merge(entry.getOffice().getId() + "/" + entry.getGlAccount().getId(),
                    entry.isDebitEntry() ? entry.getAmount().intValueExact() : -entry.getAmount().intValueExact(), Integer::sum);
        }
        books.values().removeIf(total -> total == 0);
        return books;
    }

    List<LocalDate> runDates() {
        return this.runs.values().stream().map(TransactionBatchRun::getRunDate).toList();
    }

    List<TransactionBatchItem> itemsOf(final TransactionBatch batch) {
        return this.items.values().stream().filter(i -> i.getBatch() == batch).toList();
    }

    // ---- the parts around the module ----

    private void office(final long id, final String hierarchy, final String name) {
        final Office office = mock(Office.class);
        lenient().when(office.getId()).thenReturn(id);
        lenient().when(office.getHierarchy()).thenReturn(hierarchy);
        lenient().when(office.getName()).thenReturn(name);
        this.offices.put(id, office);
    }

    private GLClosure closure(final Long officeId) {
        final LocalDate date = this.closures.get(officeId);
        if (date == null) {
            return null;
        }
        final GLClosure closure = mock(GLClosure.class);
        lenient().when(closure.getClosingDate()).thenReturn(date);
        return closure;
    }

    private SavingsAccountRepository savingsRepository() {
        final SavingsProduct product = mock(SavingsProduct.class);
        lenient().when(product.isCashBasedAccountingEnabled()).thenReturn(true);
        lenient().when(this.savings.getId()).thenReturn(SAVINGS);
        lenient().when(this.savings.isActive()).thenReturn(true);
        lenient().when(this.savings.depositAccountType()).thenReturn(DepositAccountType.SAVINGS_DEPOSIT);
        lenient().when(this.savings.savingsProduct()).thenReturn(product);
        lenient().when(this.savings.getCurrency()).thenReturn(new MonetaryCurrency("USD", 2, null));
        customerIn(HEAD_OFFICE);
        final SavingsAccountRepository repository = mock(SavingsAccountRepository.class);
        lenient().when(repository.findById(SAVINGS)).thenReturn(Optional.of(this.savings));
        lenient().when(repository.findSavingsAccountByAccountNumber("000000042")).thenReturn(this.savings);
        return repository;
    }

    void customerIn(final long officeId) {
        final Office own = this.offices.get(officeId);
        lenient().when(this.savings.officeId()).thenReturn(officeId);
        lenient().when(this.savings.office()).thenReturn(own);
    }

    private SavingsAccountWritePlatformService savingsWrites() {
        final SavingsAccountWritePlatformService service = mock(SavingsAccountWritePlatformService.class);
        lenient().when(service.savingsToGl(anyLong(), any())).thenAnswer(call -> customerPosting("DEBIT", call.getArgument(1)));
        lenient().when(service.glToSavings(anyLong(), any())).thenAnswer(call -> customerPosting("CREDIT", call.getArgument(1)));
        return service;
    }

    private Object customerPosting(final String side, final JsonCommand command) {
        if (this.customerFailure != null) {
            throw this.customerFailure;
        }
        this.customerPostings.add(side + " " + command.longValueOfParameterNamed("glAccountId") + " "
                + command.bigDecimalValueOfParameterNamed("transactionAmount") + " "
                + command.localDateValueOfParameterNamed("transactionDate") + " " + command.stringValueOfParameterNamed("externalId"));
        return new CommandProcessingResultBuilder().withEntityId(this.ids.incrementAndGet()).build();
    }

    @SuppressWarnings("unchecked")
    private EntityManager entityManager() {
        final EntityManager manager = mock(EntityManager.class);
        final TypedQuery<Long> query = mock(TypedQuery.class, Answers.RETURNS_SELF);
        lenient().doAnswer(call -> this.pendingCommand == null ? List.of() : List.of(this.pendingCommand)).when(query).getResultList();
        lenient().when(manager.createQuery(anyString(), any(Class.class))).thenReturn(query);
        return manager;
    }

    private static TransactionBatchConfig config() {
        final TransactionBatchConfig config = new TransactionBatchConfig();
        config.setId(1L);
        config.setCodePrefix("100");
        config.setImportRowCap(5);
        return config;
    }

    // ---- rows in memory ----

    private void wireRows() {
        rows(this.batchRepository, this.batches);
        lenient().when(this.batchRepository.findByIdForUpdate(anyLong()))
                .thenAnswer(call -> Optional.ofNullable(this.batches.get(call.getArgument(0))));
        lenient().when(this.batchRepository.findDueIds(anyInt(), any())).thenAnswer(call -> this.batches.values().stream()
                .filter(TransactionBatch::isActiveStatus).map(AbstractPersistableCustom::getId).toList());
        rows(this.itemRepository, this.items);
        lenient().when(this.itemRepository.findByBatch_IdOrderByIdAsc(anyLong())).thenAnswer(call -> in(call.getArgument(0)).toList());
        lenient().when(this.itemRepository.findByIdAndBatch_Id(anyLong(), anyLong()))
                .thenAnswer(call -> in(call.getArgument(1)).filter(i -> i.getId().equals(call.getArgument(0))).findFirst());
        lenient().when(this.itemRepository.countByBatch_Id(anyLong())).thenAnswer(call -> in(call.getArgument(0)).count());
        lenient().when(this.itemRepository.existsByBatch_IdAndReference(anyLong(), anyString()))
                .thenAnswer(call -> in(call.getArgument(0)).anyMatch(i -> i.getReference().equals(call.getArgument(1))));
        lenient().when(this.itemRepository.existsByBatch_IdAndReferenceAndIdNot(anyLong(), anyString(), anyLong()))
                .thenAnswer(call -> in(call.getArgument(0))
                        .anyMatch(i -> i.getReference().equals(call.getArgument(1)) && !i.getId().equals(call.getArgument(2))));
        lenient().doAnswer(call -> this.items.values().removeIf(i -> i.getBatch().getId().equals(call.getArgument(0))))
                .when(this.itemRepository).deleteByBatch_Id(anyLong());
        rows(this.postingRepository, this.postings);
        lenient().when(this.postingRepository.findByRunIdAndItemId(anyLong(), anyLong())).thenAnswer(call -> this.postings.values().stream()
                .filter(p -> p.getRunId().equals(call.getArgument(0)) && p.getItemId().equals(call.getArgument(1))).findFirst());
        lenient().when(this.postingRepository.findByRunId(anyLong()))
                .thenAnswer(call -> this.postings.values().stream().filter(p -> p.getRunId().equals(call.getArgument(0))).toList());
        lenient().when(this.postingRepository.findItemIdsByRunId(anyLong())).thenAnswer(call -> this.postings.values().stream()
                .filter(p -> p.getRunId().equals(call.getArgument(0))).map(TransactionBatchPosting::getItemId).toList());
        lenient().when(this.postingRepository.findByIdAndItemId(anyLong(), anyLong())).thenAnswer(
                call -> Optional.ofNullable(this.postings.get(call.getArgument(0))).filter(p -> p.getItemId().equals(call.getArgument(1))));
        lenient().when(this.postingRepository.countUnrepaired(anyLong(), anyInt()))
                .thenAnswer(call -> this.postings.values().stream().filter(TransactionBatchPosting::isSuspended)
                        .filter(p -> this.items.get(p.getItemId()).getBatch().getId().equals(call.getArgument(0))).count());
        lenient().when(this.settingRepository.findById(anyString()))
                .thenAnswer(call -> Optional.ofNullable(this.currencySettings.get(call.getArgument(0))));
        lenient().when(this.settingRepository.existsById(anyString()))
                .thenAnswer(call -> this.currencySettings.containsKey(call.getArgument(0)));
        lenient().doAnswer(call -> {
            this.currencySettings.clear();
            return null;
        }).when(this.settingRepository).deleteAll();
        lenient().when(this.settingRepository.saveAll(any())).thenAnswer(call -> {
            call.<Collection<TransactionBatchSetting>>getArgument(0).forEach(s -> this.currencySettings.put(s.getCurrencyCode(), s));
            return call.getArgument(0);
        });
    }

    private Stream<TransactionBatchItem> in(final Object batchId) {
        return this.items.values().stream().filter(i -> Objects.equals(i.getBatch().getId(), batchId));
    }

    private <T extends AbstractPersistableCustom<Long>> void rows(final JpaRepository<T, Long> repository, final Map<Long, T> rows) {
        lenient().when(repository.save(any())).thenAnswer(call -> keep(rows, call.getArgument(0)));
        lenient().when(repository.saveAndFlush(any())).thenAnswer(call -> keep(rows, call.getArgument(0)));
        lenient().when(repository.findById(anyLong())).thenAnswer(call -> Optional.ofNullable(rows.get(call.getArgument(0))));
        lenient().doAnswer(call -> rows.values().remove(call.getArgument(0))).when(repository).delete(any());
    }

    private <T extends AbstractPersistableCustom<Long>> T keep(final Map<Long, T> rows, final T row) {
        if (row.getId() == null) {
            row.setId(this.ids.incrementAndGet());
        }
        rows.put(row.getId(), row);
        return row;
    }

    private final class RunStore {

        private final TransactionBatchRunRepository repository = mock(TransactionBatchRunRepository.class);

        private RunStore() {
            rows(this.repository, BatchWorld.this.runs);
            lenient().when(this.repository.findByBatchIdOrderByRunNoAsc(anyLong())).thenAnswer(call -> of(call.getArgument(0)).toList());
            lenient().when(this.repository.findByBatchIdAndRunDate(anyLong(), any()))
                    .thenAnswer(call -> of(call.getArgument(0)).filter(r -> r.getRunDate().equals(call.getArgument(1))).findFirst());
            lenient().when(this.repository.maxRunNo(anyLong()))
                    .thenAnswer(call -> of(call.getArgument(0)).mapToInt(TransactionBatchRun::getRunNo).max().orElse(0));
        }

        private Stream<TransactionBatchRun> of(final Object batchId) {
            return BatchWorld.this.runs.values().stream().filter(r -> r.getBatchId().equals(batchId))
                    .sorted(Comparator.comparing(TransactionBatchRun::getRunNo));
        }
    }

    static BigDecimal money(final String amount) {
        return new BigDecimal(amount);
    }
}
