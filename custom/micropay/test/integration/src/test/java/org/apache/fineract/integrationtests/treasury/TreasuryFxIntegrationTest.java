/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.integrationtests.treasury;

import static org.apache.fineract.client.feign.util.FeignCalls.fail;

import com.micropay.fineract.integrationtests.MicropayCurrencyHelper;
import feign.Headers;
import feign.Param;
import feign.RequestLine;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.apache.fineract.client.feign.services.JournalEntriesApi;
import org.apache.fineract.client.feign.services.TreasuryFxApi;
import org.apache.fineract.client.models.CommandProcessingResult;
import org.apache.fineract.client.models.JournalEntryCommand;
import org.apache.fineract.client.models.SingleDebitOrCreditEntryCommand;
import org.apache.fineract.client.models.TreasuryFxPositionCurrency;
import org.apache.fineract.client.models.TreasuryFxRevaluationData;
import org.apache.fineract.integrationtests.client.FeignIntegrationTest;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignAccountHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignBusinessDateHelper;
import org.apache.fineract.integrationtests.client.feign.helpers.FeignOfficeHelper;
import org.junit.jupiter.api.Test;

/**
 * FX revaluation against the real GL: a dollar balance is revalued in shillings, a rerun posts nothing, a corrected
 * rate posts the difference, and the latest revaluation can be reversed.
 */
public class TreasuryFxIntegrationTest extends FeignIntegrationTest {

    private static final LocalDate DAY1 = LocalDate.of(2026, 3, 1);
    private static final LocalDate DAY2 = LocalDate.of(2026, 3, 2);

    /** The endpoints whose bodies the generated client leaves out. */
    interface FxCommands {

        @RequestLine("POST /v1/treasury/fx-rates")
        @Headers("Content-Type: application/json")
        CommandProcessingResult createRate(Map<String, Object> body);

        @RequestLine("PUT /v1/treasury/fx/revaluation-config")
        @Headers("Content-Type: application/json")
        CommandProcessingResult updateConfig(Map<String, Object> body);

        @RequestLine("POST /v1/treasury/fx/revaluations?command=run")
        @Headers("Content-Type: application/json")
        CommandProcessingResult run(Map<String, Object> body);

        @RequestLine("POST /v1/treasury/fx/revaluations/{id}?command=reverse")
        @Headers("Content-Type: application/json")
        CommandProcessingResult reverse(@Param("id") Long id, Map<String, Object> body);
    }

    @Test
    void aDollarBalanceIsRevaluedCorrectedAndReversed() {
        MicropayCurrencyHelper.ensureSelected("USD", "UGX");
        new FeignBusinessDateHelper(fineractClient()).runAt("02 March 2026", "dd MMMM yyyy", () -> {
            final FeignAccountHelper glAccounts = new FeignAccountHelper(fineractClient());
            final Long bank = glAccounts.createAssetAccount("TRS_FX_BANK").getAccountID().longValue();
            final Long adjustment = glAccounts.createAssetAccount("TRS_FX_ADJ").getAccountID().longValue();
            final Long gain = glAccounts.createIncomeAccount("TRS_FX_GAIN").getAccountID().longValue();
            final Long loss = glAccounts.createExpenseAccount("TRS_FX_LOSS").getAccountID().longValue();
            final Long funding = glAccounts.createIncomeAccount("TRS_FX_FUND").getAccountID().longValue();
            final Long office = new FeignOfficeHelper(fineractClient()).createOffice(LocalDate.of(2007, 7, 1)).getOfficeId();
            rate(DAY1, 3700);
            rate(DAY2, 3750);
            ok(() -> fineractClient().journalEntries().createGLJournalEntry("",
                    new JournalEntryCommand().officeId(office).currencyCode("USD").locale("en").dateFormat("uuuu-MM-dd")
                            .transactionDate(DAY1)
                            .debits(List.of(new SingleDebitOrCreditEntryCommand().glAccountId(bank).amount(BigDecimal.valueOf(100))))
                            .credits(List.of(new SingleDebitOrCreditEntryCommand().glAccountId(funding).amount(BigDecimal.valueOf(100))))));
            configure(bank, adjustment, gain, loss, true);
            try {
                run();
                assertLatest(bank, "POSTED", "5000");
                assertThat(balance(office, adjustment)).isEqualByComparingTo("5000");
                assertThat(balance(office, gain)).isEqualByComparingTo("-5000");

                run();
                assertLatest(bank, "ZERO", "0");
                assertThat(balance(office, adjustment)).isEqualByComparingTo("5000");

                rate(DAY2, 3720);
                run();
                assertLatest(bank, "POSTED", "-3000");
                assertThat(balance(office, adjustment)).isEqualByComparingTo("2000");
                assertThat(balance(office, loss)).isEqualByComparingTo("3000");

                final List<TreasuryFxRevaluationData> posted = revaluations(bank, "POSTED");
                assertThat(fail(() -> commands().reverse(posted.getLast().getId(), Map.of())).getStatus()).isEqualTo(403);
                ok(() -> commands().reverse(posted.getFirst().getId(), Map.of()));
                assertThat(balance(office, adjustment)).isEqualByComparingTo("5000");
                assertThat(balance(office, loss)).isEqualByComparingTo("0");

                final TreasuryFxPositionCurrency usd = position(office);
                assertThat(usd.getNetPosition()).isEqualByComparingTo("100");
                assertThat(usd.getNetBase()).isEqualByComparingTo("372000");
                assertThat(usd.getSide()).isEqualTo("LONG");
                ok(() -> fx().retrievePositions1(DAY2.toString(), null));
            } finally {
                configure(bank, adjustment, gain, loss, false);
            }
        });
    }

    private TreasuryFxApi fx() {
        return fineractClient().create(TreasuryFxApi.class);
    }

    private FxCommands commands() {
        return fineractClient().create(FxCommands.class);
    }

    private void rate(final LocalDate date, final int value) {
        ok(() -> commands().createRate(Map.of("quoteCurrency", "USD", "rateDate", date.toString(), "rate", value, "source", "BOU")));
    }

    private void configure(final Long gl, final Long adjustment, final Long gain, final Long loss, final boolean active) {
        ok(() -> commands().updateConfig(Map.of("glAccountId", gl, "currencyCode", "USD", "adjustmentGlAccountId", adjustment,
                "gainGlAccountId", gain, "lossGlAccountId", loss, "active", active)));
    }

    private void run() {
        ok(() -> commands().run(Map.of("asOfDate", DAY2.toString(), "currencyCode", "USD")));
    }

    /** Newest first. */
    private List<TreasuryFxRevaluationData> revaluations(final Long gl, final String status) {
        return ok(() -> fx().retrieveRevaluations(null, "USD", gl, status));
    }

    private void assertLatest(final Long gl, final String status, final String adjustment) {
        final TreasuryFxRevaluationData latest = revaluations(gl, null).getFirst();
        assertThat(latest.getStatus()).isEqualTo(status);
        assertThat(latest.getAdjustment()).isEqualByComparingTo(adjustment);
    }

    private TreasuryFxPositionCurrency position(final Long office) {
        return ok(() -> fx().retrievePositions1(DAY2.toString(), office)).getCurrencies().stream()
                .filter(c -> "USD".equals(c.getCurrencyCode())).findFirst().orElseThrow();
    }

    /** Debits less credits in shillings. */
    private BigDecimal balance(final Long office, final Long gl) {
        return ok(() -> fineractClient().journalEntries()
                .retrieveAllJournalEntries(new JournalEntriesApi.RetrieveAllJournalEntriesQueryParams().officeId(office).glAccountId(gl)))
                .getPageItems().stream().filter(e -> "UGX".equals(e.getCurrency().getCode()))
                .map(e -> "DEBIT".equals(e.getEntryType().getValue()) ? BigDecimal.valueOf(e.getAmount())
                        : BigDecimal.valueOf(e.getAmount()).negate())
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
