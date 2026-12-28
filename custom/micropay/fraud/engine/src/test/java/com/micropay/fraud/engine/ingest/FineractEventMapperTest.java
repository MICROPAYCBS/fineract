/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.event.AccountType;
import com.micropay.fraud.engine.event.ClientEvent;
import com.micropay.fraud.engine.event.FineractEvent;
import com.micropay.fraud.engine.event.PartyType;
import com.micropay.fraud.engine.event.TransactionEvent;
import com.micropay.fraud.engine.event.TransactionKind;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import org.apache.fineract.avro.client.v1.ClientDataV1;
import org.apache.fineract.avro.generic.v1.CurrencyDataV1;
import org.apache.fineract.avro.generic.v1.EnumOptionDataV1;
import org.apache.fineract.avro.loan.v1.LoanTransactionAdjustmentDataV1;
import org.apache.fineract.avro.loan.v1.LoanTransactionDataV1;
import org.apache.fineract.avro.loan.v1.LoanTransactionEnumDataV1;
import org.apache.fineract.avro.payment.v1.PaymentDetailDataV1;
import org.apache.fineract.avro.payment.v1.PaymentTypeDataV1;
import org.apache.fineract.avro.savings.v1.AccountTransferDataV1;
import org.apache.fineract.avro.savings.v1.SavingsAccountTransactionDataV1;
import org.apache.fineract.avro.savings.v1.SavingsAccountTransactionEnumDataV1;
import org.junit.jupiter.api.Test;

class FineractEventMapperTest {

    private static final String DEPOSIT = "SavingsDepositBusinessEvent";
    private static final String WITHDRAWAL = "SavingsWithdrawalBusinessEvent";
    private static final String DISBURSAL = "LoanDisbursalTransactionBusinessEvent";

    private final FineractEventMapper mapper = new FineractEventMapper();

    private Optional<FineractEvent> map(String type, Object payload) {
        return mapper.map("default", "key", type, payload, "2026-10-20T09:15:00", "2026-10-19");
    }

    private TransactionEvent transaction(String type, Object payload) {
        return (TransactionEvent) map(type, payload).orElseThrow();
    }

    private static SavingsAccountTransactionDataV1 savings(boolean deposit) {
        final SavingsAccountTransactionEnumDataV1 type = new SavingsAccountTransactionEnumDataV1();
        type.setDeposit(deposit);
        type.setWithdrawal(!deposit);
        final SavingsAccountTransactionDataV1 txn = new SavingsAccountTransactionDataV1();
        txn.setId(1L);
        txn.setAccountId(12L);
        txn.setAmount(new BigDecimal("500"));
        txn.setTransactionType(type);
        return txn;
    }

    private static LoanTransactionDataV1 loan(boolean disbursement) {
        final LoanTransactionEnumDataV1 type = new LoanTransactionEnumDataV1();
        type.setDisbursement(disbursement);
        final LoanTransactionDataV1 txn = new LoanTransactionDataV1();
        txn.setId(2L);
        txn.setLoanId(9L);
        txn.setAmount(new BigDecimal("700"));
        txn.setType(type);
        return txn;
    }

    private static AccountTransferDataV1 transfer(Long from, Long to) {
        final AccountTransferDataV1 transfer = new AccountTransferDataV1();
        transfer.setFromClient(client(from));
        transfer.setToClient(client(to));
        return transfer;
    }

    private static ClientDataV1 client(Long id) {
        if (id == null) {
            return null;
        }
        final ClientDataV1 client = new ClientDataV1();
        client.setId(id);
        return client;
    }

    @Test
    void aTransferBelongsToTheSideWhoseAccountMoved() {
        final SavingsAccountTransactionDataV1 in = savings(true);
        in.setTransfer(transfer(1L, 2L));
        final SavingsAccountTransactionDataV1 out = savings(false);
        out.setTransfer(transfer(1L, 2L));

        assertThat(transaction(DEPOSIT, in)).satisfies(e -> {
            assertThat(e.kind()).isEqualTo(TransactionKind.DEPOSIT);
            assertThat(e.clientId()).isEqualTo(2L);
            assertThat(e.transfer()).isTrue();
        });
        assertThat(transaction(WITHDRAWAL, out)).satisfies(e -> {
            assertThat(e.kind()).isEqualTo(TransactionKind.WITHDRAWAL);
            assertThat(e.clientId()).isEqualTo(1L);
            assertThat(e.businessDate()).isEqualTo(LocalDate.of(2026, 10, 19));
        });
        // to or from a group's account
        in.setTransfer(transfer(1L, null));
        assertThat(transaction(DEPOSIT, in).clientId()).isNull();
    }

    @Test
    void reversedSavingsTransactionsAreReversals() {
        final SavingsAccountTransactionDataV1 reversed = savings(false);
        reversed.setReversed(true);
        final SavingsAccountTransactionDataV1 reversal = savings(true);
        reversal.setIsReversal(true);
        assertThat(transaction(WITHDRAWAL, reversed).kind()).isEqualTo(TransactionKind.REVERSAL);
        assertThat(transaction(DEPOSIT, reversal).kind()).isEqualTo(TransactionKind.REVERSAL);
    }

    @Test
    void loanDisbursalsReversalsAndAdjustments() {
        final TransactionEvent disbursal = transaction(DISBURSAL, loan(true));
        assertThat(disbursal.kind()).isEqualTo(TransactionKind.LOAN_DISBURSAL);
        assertThat(disbursal.accountType()).isEqualTo(AccountType.LOAN);
        assertThat(disbursal.kind().isCredit()).isTrue();

        final LoanTransactionDataV1 reversed = loan(true);
        reversed.setManuallyReversed(true);
        assertThat(transaction(DISBURSAL, reversed).kind()).isEqualTo(TransactionKind.REVERSAL);

        final LoanTransactionAdjustmentDataV1 adjustment = new LoanTransactionAdjustmentDataV1();
        assertThat(map("LoanAdjustTransactionBusinessEvent", adjustment)).isEmpty();
        adjustment.setTransactionToAdjust(loan(false));
        assertThat(transaction("LoanAdjustTransactionBusinessEvent", adjustment)).satisfies(e -> {
            assertThat(e.kind()).isEqualTo(TransactionKind.REVERSAL);
            assertThat(e.accountId()).isEqualTo(9L);
            assertThat(e.amount()).isEqualByComparingTo("700");
        });
    }

    @Test
    void whatIsNeitherMoneyInNorOutIsIgnored() {
        final SavingsAccountTransactionDataV1 fee = savings(false);
        fee.getTransactionType().setWithdrawal(false);
        assertThat(map(WITHDRAWAL, fee)).isEmpty();
        fee.setTransactionType(null);
        assertThat(map(WITHDRAWAL, fee)).isEmpty();
        assertThat(map(DISBURSAL, loan(false))).isEmpty();
        final LoanTransactionDataV1 untyped = loan(false);
        untyped.setType(null);
        assertThat(map(DISBURSAL, untyped)).isEmpty();
        // the type and the payload do not belong together
        assertThat(map(DISBURSAL, savings(true))).isEmpty();
        assertThat(map("ClientCreateBusinessEvent", savings(true))).isEmpty();
    }

    @Test
    void missingAmountsAndTimesHaveADefault() {
        final SavingsAccountTransactionDataV1 bare = savings(true);
        bare.setAmount(null);
        final Instant before = Instant.now();
        final TransactionEvent event = (TransactionEvent) mapper.map("default", "key", DEPOSIT, bare, null, "not a date").orElseThrow();
        assertThat(event.amount()).isZero();
        assertThat(event.occurredAt()).isAfterOrEqualTo(before);
        assertThat(event.businessDate()).isNull();
        assertThat(event.currency()).isNull();
        assertThat(FineractEventMapper.parseTimestamp("2026-10-20T09:15:00Z")).isEqualTo(Instant.parse("2026-10-20T09:15:00Z"));
    }

    @Test
    void aNewClientIsScreenedUnderNameBirthDateAndLegalForm() {
        final ClientDataV1 client = client(5L);
        client.setFirstname("Jane");
        client.setLastname("Doe");
        client.setDateOfBirth("1980-05-01");
        final ClientEvent bare = (ClientEvent) map("ClientCreateBusinessEvent", client).orElseThrow();
        assertThat(bare.fullName()).isEqualTo("Jane Doe");
        assertThat(bare.dateOfBirth()).isEqualTo(LocalDate.of(1980, 5, 1));
        assertThat(bare.activationDate()).isNull();
        assertThat(bare.partyType()).isEqualTo(PartyType.UNKNOWN);

        final EnumOptionDataV1 form = new EnumOptionDataV1();
        client.setLegalForm(form);
        assertThat(((ClientEvent) map("ClientActivateBusinessEvent", client).orElseThrow()).partyType()).isEqualTo(PartyType.UNKNOWN);
        form.setId(2);
        assertThat(((ClientEvent) map("ClientActivateBusinessEvent", client).orElseThrow()).partyType()).isEqualTo(PartyType.ENTITY);
    }

    @Test
    void aRepaymentKeepsItsCurrencyAndChannel() {
        final LoanTransactionDataV1 repayment = loan(false);
        repayment.getType().setRepayment(true);
        final CurrencyDataV1 currency = new CurrencyDataV1();
        currency.setCode("UGX");
        repayment.setCurrency(currency);
        repayment.setPaymentDetailData(new PaymentDetailDataV1());
        final String type = "LoanTransactionMakeRepaymentPostBusinessEvent";
        assertThat(transaction(type, repayment).channel()).isNull();

        final PaymentTypeDataV1 mobile = new PaymentTypeDataV1();
        mobile.setName("Mobile Money");
        repayment.getPaymentDetailData().setPaymentType(mobile);
        assertThat(transaction(type, repayment)).satisfies(e -> {
            assertThat(e.kind()).isEqualTo(TransactionKind.LOAN_REPAYMENT);
            assertThat(e.currency()).isEqualTo("UGX");
            assertThat(e.channel()).isEqualTo("Mobile Money");
            assertThat(e.transfer()).isFalse();
        });
        repayment.setTransfer(transfer(1L, 2L));
        assertThat(transaction(type, repayment).transfer()).isTrue();
    }

    @Test
    void aTypeThatIsNotSwitchedOnIsIgnored() {
        assertThat(map("SavingsPostInterestBusinessEvent", savings(true))).isEmpty();
        assertThat(map("LoanAdjustTransactionBusinessEvent", savings(true))).isEmpty();
        assertThat(map(DEPOSIT, loan(true))).isEmpty();
    }
}
