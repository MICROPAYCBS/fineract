/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.fraud.fia.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.LocalDate;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.apache.fineract.fraud.fia.data.FiaReportType;
import org.apache.fineract.fraud.fia.service.FiaReportDataValidator.TransactionRef;
import org.apache.fineract.infrastructure.core.exception.InvalidJsonException;
import org.apache.fineract.infrastructure.core.exception.PlatformApiDataValidationException;
import org.apache.fineract.infrastructure.core.exception.UnsupportedParameterException;
import org.apache.fineract.infrastructure.core.serialization.FromJsonHelper;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class FiaReportDataValidatorTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 3);
    private static final String DATES = ",\"dateFormat\":\"yyyy-MM-dd\",\"locale\":\"en\"";

    private final FiaReportDataValidator underTest = new FiaReportDataValidator(new FromJsonHelper());

    @Test
    void aReportKeepsWhatWasSentOnce() {
        final var values = underTest.validateCreate("{\"clientId\":3,\"suspicionFormedOn\":\"2026-12-02\",\"grounds\":\" Many deposits \","
                + "\"alerts\":[{\"alertId\":7,\"snapshot\":{\"score\":80}},{\"alertId\":7},{\"alertId\":8,\"snapshot\":\"text\"}],"
                + "\"transactions\":[{\"accountType\":\"savings\",\"transactionId\":41},{\"accountType\":\"SAVINGS\",\"transactionId\":41},"
                + "{\"accountType\":\"LOAN\",\"transactionId\":41}]" + DATES + "}", TODAY);
        assertThat(values.type()).isEqualTo(FiaReportType.STR);
        assertThat(values.grounds()).isEqualTo("Many deposits");
        assertThat(values.suspicionFormedOn()).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(values.alerts()).extracting(a -> a.alertId()).containsExactly(7L, 8L);
        assertThat(values.alerts().get(0).snapshot()).containsEntry("score", 80d);
        assertThat(values.alerts().get(1).snapshot()).isNull();
        assertThat(values.transactions()).containsExactly(new TransactionRef("SAVINGS", 41L), new TransactionRef("LOAN", 41L));
    }

    @Test
    void aChangeTellsWhatWasSentFromWhatWasNot() {
        final var nothing = underTest.validateUpdate("{\"alerts\":null,\"transactions\":null}", TODAY);
        assertThat(nothing.clientSent() || nothing.groundsSent() || nothing.actionTakenSent() || nothing.suspicionFormedOnSent()).isFalse();
        assertThat(nothing.alerts()).isNull();
        assertThat(nothing.transactions()).isNull();

        final var cleared = underTest.validateUpdate("{\"grounds\":\"\",\"alerts\":[],\"transactions\":[]}", TODAY);
        assertThat(cleared.groundsSent()).isTrue();
        assertThat(cleared.grounds()).isNull();
        assertThat(cleared.alerts()).isEmpty();
        assertThat(cleared.transactions()).isEmpty();
        assertThat(errors(() -> underTest.validateUpdate("{\"clientId\":null}", TODAY))).containsExactly("clientId");
    }

    @Test
    void aReportThatCannotBeUsedIsRefused() {
        assertThat(errors(() -> underTest.validateCreate("{\"reportType\":\"SAR\"}", TODAY))).containsExactly("reportType", "clientId");
        assertThat(errors(() -> underTest.validateCreate("{\"reportType\":\"LCTR\",\"clientId\":0}", TODAY))).containsExactly("reportType",
                "clientId");
        assertThat(errors(() -> underTest.validateUpdate("{\"suspicionFormedOn\":\"2026-12-04\",\"grounds\":\"" + "g".repeat(8001)
                + "\",\"actionTaken\":\"" + "a".repeat(2001) + "\"" + DATES + "}", TODAY)))
                .containsExactly("suspicionFormedOn", "grounds", "actionTaken");
    }

    @Test
    void alertsMustBeAListOfKnownAlerts() {
        assertThat(errors(() -> underTest.validateUpdate("{\"alerts\":{}}", TODAY))).containsExactly("alerts");
        assertThat(errors(() -> underTest.validateUpdate("{\"alerts\":[5,{\"alertId\":0},{}]}", TODAY))).containsExactly("alerts.alertId",
                "alerts.alertId", "alerts.alertId");
        assertThat(errors(
                () -> underTest.validateUpdate("{\"alerts\":[{\"alertId\":1,\"snapshot\":{\"a\":\"" + "x".repeat(8000) + "\"}}]}", TODAY)))
                .containsExactly("alerts.snapshot");
        assertThat(errors(() -> underTest.validateUpdate("{\"alerts\":[" + many(51, "{\"alertId\":%d}") + "]}", TODAY)))
                .containsExactly("alerts");
        assertThat(underTest.validateUpdate("{\"alerts\":[" + many(50, "{\"alertId\":%d}") + "]}", TODAY).alerts()).hasSize(50);
    }

    @Test
    void transactionsMustBeAListOfSavingsOrLoanTransactions() {
        assertThat(errors(() -> underTest.validateUpdate("{\"transactions\":\"all\"}", TODAY))).containsExactly("transactions");
        assertThat(errors(() -> underTest.validateUpdate("{\"transactions\":[5,{\"accountType\":\"SHARE\",\"transactionId\":1},"
                + "{\"accountType\":\"LOAN\"},{\"accountType\":\"LOAN\",\"transactionId\":-1}]}", TODAY))).containsExactly(
                        "transactions.accountType", "transactions.accountType", "transactions.transactionId", "transactions.transactionId");
        assertThat(errors(() -> underTest
                .validateUpdate("{\"transactions\":[" + many(501, "{\"accountType\":\"LOAN\",\"transactionId\":%d}") + "]}", TODAY)))
                .containsExactly("transactions");
    }

    @Test
    void aLineIsLeftOutOnlyWithAReason() {
        final var out = underTest
                .validateExclusion("{\"accountType\":\"savings\",\"transactionId\":41,\"excluded\":true,\"reason\":\" Teller error \"}");
        assertThat(out.accountType()).isEqualTo("SAVINGS");
        assertThat(out.reason()).isEqualTo("Teller error");
        assertThat(underTest.validateExclusion("{\"accountType\":\"LOAN\",\"transactionId\":41,\"excluded\":false}").excluded()).isFalse();

        assertThat(errors(() -> underTest.validateExclusion("{\"accountType\":\"LOAN\",\"transactionId\":41,\"excluded\":true}")))
                .containsExactly("reason");
        assertThat(errors(() -> underTest.validateExclusion("{\"accountType\":\"SHARE\",\"transactionId\":0}")))
                .containsExactly("accountType", "transactionId", "excluded");
    }

    @Test
    void theLargeCashRunCoversADayThatHasCome() {
        assertThat(underTest.validateRunDate(null, TODAY)).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(underTest.validateRunDate("{}", TODAY)).isEqualTo(LocalDate.of(2026, 12, 2));
        assertThat(underTest.validateRunDate("{\"date\":\"2026-11-30\"}", TODAY)).isEqualTo(LocalDate.of(2026, 11, 30));
        assertThat(underTest.validateRunDate("{\"date\":\"2026-12-03\"}", TODAY)).isEqualTo(TODAY);
        assertThat(errors(() -> underTest.validateRunDate("{\"date\":\"2026-12-04\"}", TODAY))).containsExactly("date");
        assertThat(errors(() -> underTest.validateRunDate("{\"date\":\"30/11/2026\"}", TODAY))).containsExactly("date");
    }

    @Test
    void theSubmissionToTheAuthorityIsBetweenApprovalAndToday() {
        final var values = underTest.validateSubmitted("{\"fiaReference\":\" FIA-1 \",\"submittedOn\":\"2026-12-03\"" + DATES + "}", TODAY,
                TODAY);
        assertThat(values.fiaReference()).isEqualTo("FIA-1");
        assertThat(values.submittedOn()).isEqualTo(TODAY);
        assertThat(errors(() -> underTest.validateSubmitted("{\"note\":\"" + "n".repeat(1001) + "\"}", TODAY, null)))
                .containsExactly("fiaReference", "submittedOn", "note");
        assertThat(errors(
                () -> underTest.validateSubmitted("{\"fiaReference\":\"F\",\"submittedOn\":\"2026-12-04\"" + DATES + "}", TODAY, TODAY)))
                .containsExactly("submittedOn");
        assertThat(errors(() -> underTest.validateSubmitted("{\"fiaReference\":\"F\",\"submittedOn\":\"2026-12-01\"" + DATES + "}", TODAY,
                LocalDate.of(2026, 12, 2)))).containsExactly("submittedOn");
    }

    @Test
    void notesAndReasons() {
        assertThat(underTest.validateNote(null)).isNull();
        assertThat(underTest.validateNote("{\"note\":\" ok \"}")).isEqualTo("ok");
        assertThat(errors(() -> underTest.validateNote("{\"note\":\"" + "n".repeat(1001) + "\"}"))).containsExactly("note");
        assertThat(underTest.validateReject("{\"reason\":\"Add the loan\"}")).isEqualTo("Add the loan");
        assertThat(errors(() -> underTest.validateReject("{\"reason\":\" \"}"))).containsExactly("reason");
        assertThatThrownBy(() -> underTest.validateReject(" ")).isInstanceOf(InvalidJsonException.class);
        assertThatThrownBy(() -> underTest.validateReject("{\"reson\":\"typo\"}")).isInstanceOf(UnsupportedParameterException.class);
    }

    private static String many(int count, String item) {
        return IntStream.rangeClosed(1, count).mapToObj(item::formatted).collect(Collectors.joining(","));
    }

    private static List<String> errors(ThrowingCallable call) {
        final PlatformApiDataValidationException refused = catchThrowableOfType(PlatformApiDataValidationException.class, call);
        assertThat(refused).isNotNull();
        return refused.getErrors().stream().map(e -> e.getParameterName()).toList();
    }
}
