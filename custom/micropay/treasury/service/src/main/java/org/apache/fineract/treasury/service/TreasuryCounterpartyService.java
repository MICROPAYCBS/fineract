/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.service;

import static org.apache.fineract.treasury.api.TreasuryApiConstants.MODULE_ENABLED_PROPERTY;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.COUNTERPARTY_RATING_CODE;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.COUNTERPARTY_TYPE_PARAM;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.EXPOSURE_LIMIT_PARAM;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.LIMIT_CURRENCY_CODE_PARAM;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.NAME_PARAM;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.RATING_CODE_VALUE_ID_PARAM;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.RATING_PARAM;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.SHORT_CODE_PARAM;
import static org.apache.fineract.treasury.api.TreasuryDealApiConstants.WARNING_PERCENT_PARAM;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.apache.fineract.infrastructure.core.api.JsonCommand;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResult;
import org.apache.fineract.infrastructure.core.data.CommandProcessingResultBuilder;
import org.apache.fineract.infrastructure.core.service.DateUtils;
import org.apache.fineract.treasury.data.TreasuryCounterpartyData;
import org.apache.fineract.treasury.data.TreasuryExposureData;
import org.apache.fineract.treasury.deal.DealStatus;
import org.apache.fineract.treasury.deal.LimitCheck;
import org.apache.fineract.treasury.domain.TreasuryCounterparty;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyRepository;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyStatus;
import org.apache.fineract.treasury.domain.TreasuryCounterpartyType;
import org.apache.fineract.treasury.domain.TreasuryDeal;
import org.apache.fineract.treasury.domain.TreasuryDealRepository;
import org.apache.fineract.treasury.exception.TreasuryWorkflowException;
import org.apache.fineract.treasury.serialization.TreasuryDealDataValidator;
import org.apache.fineract.treasury.serialization.TreasuryDealDataValidator.Request;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Counterparties and their exposure. Exposure is the sum, over the counterparty's asset deals that are approved,
 * confirmed or settled, of what each adds: principal, or face value for bills and bonds. Liability deals (borrowing
 * from the counterparty) and balances in treasury accounts held with it are not counted. Deals in another currency than
 * the limit are converted to it at the latest MID rates.
 */
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(value = MODULE_ENABLED_PROPERTY, havingValue = "true")
public class TreasuryCounterpartyService {

    static final String ENTITY = "counterparty";
    /** The limit status of an exposure that cannot be converted in full. */
    static final String RATE_MISSING = "RATE_MISSING";
    static final BigDecimal DEFAULT_WARNING_PERCENT = BigDecimal.valueOf(80);
    private static final List<DealStatus> OPEN = Arrays.stream(DealStatus.values()).filter(DealStatus::isOpen).toList();
    private static final List<DealStatus> EXPOSED = Arrays.stream(DealStatus.values()).filter(DealStatus::countsTowardsExposure).toList();

    private final TreasuryDealDataValidator validator;
    private final TreasuryCounterpartyRepository counterpartyRepository;
    private final TreasuryDealRepository dealRepository;
    private final TreasuryReferenceDataLookup referenceDataLookup;
    private final JdbcTemplate jdbcTemplate;
    private final TreasuryFxRateService fxRateService;

    @Transactional
    public CommandProcessingResult create(final JsonCommand command) {
        final Request request = this.validator.validateCounterparty(command.json(), true);
        final String shortCode = request.get(SHORT_CODE_PARAM);
        if (this.counterpartyRepository.existsByShortCode(shortCode)) {
            throw new TreasuryWorkflowException(ENTITY, "duplicate.short.code",
                    "A counterparty with short code " + shortCode + " already exists", shortCode);
        }
        final TreasuryCounterparty counterparty = new TreasuryCounterparty();
        counterparty.setShortCode(shortCode);
        counterparty.setStatus(TreasuryCounterpartyStatus.ACTIVE);
        counterparty.setWarningPercent(DEFAULT_WARNING_PERCENT);
        apply(counterparty, request);
        this.counterpartyRepository.saveAndFlush(counterparty);
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(counterparty.getId()).build();
    }

    @Transactional
    public CommandProcessingResult update(final Long counterpartyId, final JsonCommand command) {
        final TreasuryCounterparty counterparty = active(counterpartyId);
        final Map<String, Object> changes = apply(counterparty, this.validator.validateCounterparty(command.json(), false));
        if (!changes.isEmpty()) {
            this.counterpartyRepository.saveAndFlush(counterparty);
        }
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(counterpartyId).with(changes).build();
    }

    /** Only a counterparty without open deals can be closed. */
    @Transactional
    public CommandProcessingResult close(final Long counterpartyId, final JsonCommand command) {
        final TreasuryCounterparty counterparty = active(counterpartyId);
        final long open = this.dealRepository.countByCounterpartyIdAndStatusIn(counterpartyId, OPEN);
        if (open > 0) {
            throw new TreasuryWorkflowException(ENTITY, "open.deals",
                    "Counterparty " + counterparty.getShortCode() + " has " + open + " open deals and cannot be closed", counterpartyId,
                    open);
        }
        counterparty.setStatus(TreasuryCounterpartyStatus.CLOSED);
        this.counterpartyRepository.saveAndFlush(counterparty);
        return new CommandProcessingResultBuilder().withCommandId(command.commandId()).withEntityId(counterpartyId)
                .with(Map.of("status", TreasuryCounterpartyStatus.CLOSED.name())).build();
    }

    @Transactional(readOnly = true)
    public List<TreasuryCounterpartyData> retrieveAll() {
        return this.counterpartyRepository.findAllByOrderByNameAsc().stream().map(TreasuryCounterpartyData::from).toList();
    }

    @Transactional(readOnly = true)
    public TreasuryCounterpartyData retrieveOne(final Long counterpartyId) {
        return TreasuryCounterpartyData.from(find(counterpartyId));
    }

    @Transactional(readOnly = true)
    public TreasuryExposureData exposure(final Long counterpartyId) {
        final TreasuryCounterparty counterparty = find(counterpartyId);
        final List<TreasuryDeal> deals = exposedDeals(counterpartyId);
        final String currency = exposureCurrency(counterparty, deals);
        final Function<TreasuryDeal, Optional<BigDecimal>> converter = converter(currency);
        final List<String> withoutRate = withoutRate(deals, converter);
        final BigDecimal exposure = sum(deals, converter);
        final LimitCheck.Result result = withoutRate.isEmpty()
                ? LimitCheck.evaluate(counterparty.getExposureLimit(), counterparty.getWarningPercent(), exposure, BigDecimal.ZERO)
                : LimitCheck.evaluateKnownPart(counterparty.getExposureLimit(), counterparty.getWarningPercent(), exposure);
        final boolean unknown = !withoutRate.isEmpty() && result.outcome() != LimitCheck.Outcome.EXCEEDED;
        return new TreasuryExposureData(counterpartyId, counterparty.getShortCode(), counterparty.getName(),
                counterparty.getLimitCurrencyCode(), counterparty.getExposureLimit(), counterparty.getWarningPercent(), currency, exposure,
                result.utilisation(), result.available(), unknown ? RATE_MISSING : result.outcome().name(), withoutRate,
                deals.stream().map(deal -> new TreasuryExposureData.DealExposure(deal.getId(), deal.getStatus().name(),
                        deal.getCurrencyCode(), deal.getExposureAmount(), converter.apply(deal).orElse(null), deal.getMaturityDate()))
                        .toList());
    }

    /**
     * Exposure of the counterparty with the given deal, in the currency of its limit. A deal is refused when it, or
     * another deal that counts, is in a currency without a MID rate. Without a limit only the deals in the deal's own
     * currency are added up, and no rate is needed.
     */
    LimitCheck.Result check(final TreasuryCounterparty counterparty, final TreasuryDeal deal) {
        final List<TreasuryDeal> deals = new ArrayList<>(exposedDeals(counterparty.getId(), deal.getId(), deal.getRolledFromDealId()));
        deals.add(deal);
        final BigDecimal inDealCurrency = deals.stream().filter(d -> Objects.equals(d.getCurrencyCode(), deal.getCurrencyCode()))
                .map(TreasuryDeal::getExposureAmount).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (counterparty.getExposureLimit() == null) {
            return LimitCheck.evaluate(null, counterparty.getWarningPercent(), inDealCurrency, BigDecimal.ZERO);
        }
        final Function<TreasuryDeal, Optional<BigDecimal>> converter = converter(counterparty.getLimitCurrencyCode());
        final List<String> withoutRate = withoutRate(deals, converter);
        if (!withoutRate.isEmpty()) {
            throw new TreasuryWorkflowException(ENTITY, "limit.rate.missing",
                    "The limit of counterparty " + counterparty.getShortCode() + " is in " + counterparty.getLimitCurrencyCode()
                            + " and its exposure cannot be converted: enter a MID rate for " + String.join(", ", withoutRate),
                    counterparty.getId(), counterparty.getLimitCurrencyCode(), String.join(", ", withoutRate));
        }
        return LimitCheck
                .evaluate(counterparty.getExposureLimit(), counterparty.getWarningPercent(), sum(deals, converter), BigDecimal.ZERO)
                .inDealCurrency(inDealCurrency);
    }

    /** The currency of the limit; without one that of the deals, or the base currency when they are in several. */
    private String exposureCurrency(final TreasuryCounterparty counterparty, final List<TreasuryDeal> deals) {
        if (counterparty.getExposureLimit() != null) {
            return counterparty.getLimitCurrencyCode();
        }
        final List<String> currencies = deals.stream().map(TreasuryDeal::getCurrencyCode).distinct().toList();
        return currencies.size() == 1 ? currencies.getFirst() : this.fxRateService.baseCurrency();
    }

    /**
     * Converts what a deal adds to the currency, at the MID rates in effect on the business date; empty without a rate.
     */
    private Function<TreasuryDeal, Optional<BigDecimal>> converter(final String currency) {
        final Map<String, Optional<BigDecimal>> rates = new HashMap<>();
        return deal -> {
            if (currency.equals(deal.getCurrencyCode())) {
                return Optional.of(deal.getExposureAmount());
            }
            return rates
                    .computeIfAbsent(deal.getCurrencyCode(),
                            from -> this.fxRateService.crossMid(from, currency, DateUtils.getBusinessLocalDate()))
                    .map(rate -> deal.getExposureAmount().multiply(rate).setScale(this.referenceDataLookup.decimalPlaces(currency),
                            RoundingMode.HALF_UP));
        };
    }

    /** The currencies that lack a rate: of the deals that cannot be converted. */
    private static List<String> withoutRate(final List<TreasuryDeal> deals, final Function<TreasuryDeal, Optional<BigDecimal>> converter) {
        return deals.stream().filter(deal -> converter.apply(deal).isEmpty()).map(TreasuryDeal::getCurrencyCode).distinct().sorted()
                .toList();
    }

    /**
     * The given deals (the deal itself and, for a rollover, the deal it replaces) are left out, and so is any deal
     * rolled into a deal that still counts: until the old deal matures they are one exposure, counted by the new deal.
     */
    private List<TreasuryDeal> exposedDeals(final Long counterpartyId, final Long... excludedDealIds) {
        final List<Long> excluded = Arrays.asList(excludedDealIds);
        final List<TreasuryDeal> open = this.dealRepository.findByCounterpartyIdAndStatusIn(counterpartyId, EXPOSED).stream()
                .filter(deal -> deal.getId() == null || !excluded.contains(deal.getId())).toList();
        final Set<Long> replaced = open.stream().map(TreasuryDeal::getRolledFromDealId).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return open.stream().filter(deal -> !replaced.contains(deal.getId()))
                .filter(deal -> deal.getExposureAmount() != null && deal.getExposureAmount().signum() > 0).toList();
    }

    private static BigDecimal sum(final List<TreasuryDeal> deals, final Function<TreasuryDeal, Optional<BigDecimal>> converter) {
        return deals.stream().map(converter).flatMap(Optional::stream).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    TreasuryCounterparty find(final Long counterpartyId) {
        return this.counterpartyRepository.findById(counterpartyId).orElseThrow(() -> new TreasuryWorkflowException(ENTITY, "not.found",
                "Treasury counterparty " + counterpartyId + " does not exist", counterpartyId));
    }

    TreasuryCounterparty active(final Long counterpartyId) {
        final TreasuryCounterparty counterparty = find(counterpartyId);
        if (!counterparty.isActive()) {
            throw new TreasuryWorkflowException(ENTITY, "closed", "Counterparty " + counterparty.getShortCode() + " is closed",
                    counterpartyId);
        }
        return counterparty;
    }

    private Map<String, Object> apply(final TreasuryCounterparty counterparty, final Request request) {
        final Map<String, Object> changes = new LinkedHashMap<>();
        set(request, NAME_PARAM, counterparty.getName(), counterparty::setName, changes);
        if (request.has(COUNTERPARTY_TYPE_PARAM) && counterparty.getCounterpartyType() != request.get(COUNTERPARTY_TYPE_PARAM)) {
            counterparty.setCounterpartyType(request.<TreasuryCounterpartyType>get(COUNTERPARTY_TYPE_PARAM));
            changes.put(COUNTERPARTY_TYPE_PARAM, counterparty.getCounterpartyType().name());
        }
        set(request, RATING_PARAM, counterparty.getRating(), counterparty::setRating, changes);
        if (request.has(RATING_CODE_VALUE_ID_PARAM)
                && !Objects.equals(counterparty.getRatingCodeValueId(), request.get(RATING_CODE_VALUE_ID_PARAM))) {
            final Long ratingId = request.get(RATING_CODE_VALUE_ID_PARAM);
            if (ratingId != null && !isRatingValue(ratingId)) {
                throw new TreasuryWorkflowException(ENTITY, "rating.unknown",
                        "Code value " + ratingId + " is not an active value of code " + COUNTERPARTY_RATING_CODE, ratingId);
            }
            counterparty.setRatingCodeValueId(ratingId);
            changes.put(RATING_CODE_VALUE_ID_PARAM, ratingId);
        }
        if (request.has(EXPOSURE_LIMIT_PARAM) && amountChanged(counterparty.getExposureLimit(), request.get(EXPOSURE_LIMIT_PARAM))) {
            counterparty.setExposureLimit(request.get(EXPOSURE_LIMIT_PARAM));
            changes.put(EXPOSURE_LIMIT_PARAM, counterparty.getExposureLimit());
        }
        set(request, LIMIT_CURRENCY_CODE_PARAM, counterparty.getLimitCurrencyCode(), counterparty::setLimitCurrencyCode, changes);
        if (request.has(WARNING_PERCENT_PARAM) && request.get(WARNING_PERCENT_PARAM) != null
                && amountChanged(counterparty.getWarningPercent(), request.get(WARNING_PERCENT_PARAM))) {
            counterparty.setWarningPercent(request.get(WARNING_PERCENT_PARAM));
            changes.put(WARNING_PERCENT_PARAM, counterparty.getWarningPercent());
        }
        if (counterparty.getExposureLimit() != null && counterparty.getLimitCurrencyCode() == null) {
            throw new TreasuryWorkflowException(ENTITY, "limit.currency.required", "An exposure limit needs a limit currency");
        }
        if (counterparty.getLimitCurrencyCode() != null
                && !this.referenceDataLookup.isOrganisationCurrency(counterparty.getLimitCurrencyCode())) {
            throw new TreasuryWorkflowException(ENTITY, "currency.not.organisation.currency",
                    "Currency " + counterparty.getLimitCurrencyCode() + " is not an organisation currency",
                    counterparty.getLimitCurrencyCode());
        }
        return changes;
    }

    private boolean isRatingValue(final Long codeValueId) {
        final Long count = this.jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM m_code_value cv JOIN m_code c ON c.id = cv.code_id"
                        + " WHERE c.code_name = ? AND cv.id = ? AND cv.is_active = ?",
                Long.class, COUNTERPARTY_RATING_CODE, codeValueId, true);
        return count != null && count > 0;
    }

    private static void set(final Request request, final String parameter, final String current,
            final java.util.function.Consumer<String> setter, final Map<String, Object> changes) {
        if (request.has(parameter) && !Objects.equals(current, request.get(parameter))) {
            setter.accept(request.get(parameter));
            changes.put(parameter, request.get(parameter));
        }
    }

    private static boolean amountChanged(final BigDecimal current, final BigDecimal requested) {
        return current == null ? requested != null : requested == null || current.compareTo(requested) != 0;
    }
}
