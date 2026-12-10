/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.setup;

import com.google.common.collect.ImmutableList;
import java.util.List;

/**
 * The kind of institution a tenant is: it picks the regulatory rule set template, the regulatory limits and the default
 * roles that {@code apply-template} sets up.
 */
public enum ClientType {

    /** A payment service provider issuing e-money: NPS Act 2020 and Regulations 2021 (the e-money trust). */
    PSP("BOU_NPS_2021", List.of("TRUST_COVERAGE_MIN", "TRUST_BANK_CONCENTRATION_MAX", "TRUST_SHORTFALL_MAX")),
    /** A bank or credit institution: FI (Liquidity) Regulations 2023. */
    BANK("BOU_FI_2023", List.of("BANK_LAR_MIN", "BANK_LCR_MIN", "BANK_NSFR_MIN", "FX_AGGREGATE_NOP_MAX")),
    /** A microfinance deposit-taking institution: MDI Regulations 2004. */
    MDI("BOU_MDI_2004", List.of("LIQUID_ASSETS_TO_DEPOSITS_MIN", "FX_AGGREGATE_NOP_MAX")),
    /** A SACCO or Tier 4 microfinance institution: Tier 4 MFI and Money Lenders Act 2016, UMRA. */
    SACCO_MFI("UMRA_SACCO", List.of("SACCO_LIQUIDITY_MIN", "SACCO_CORE_CAPITAL_MIN", "SACCO_NON_EARNING_ASSETS_MAX",
            "SACCO_EXTERNAL_BORROWING_MAX", "SACCO_NON_GOVT_SECURITIES_MAX"));

    private final String ruleSetCode;
    private final ImmutableList<String> regulatoryLimits;

    ClientType(final String ruleSetCode, final List<String> regulatoryLimits) {
        this.ruleSetCode = ruleSetCode;
        this.regulatoryLimits = ImmutableList.copyOf(regulatoryLimits);
    }

    public String ruleSetCode() {
        return this.ruleSetCode;
    }

    /** The codes of the limits the template sets up or relies on; active exactly when the template rule set is. */
    public List<String> regulatoryLimits() {
        return this.regulatoryLimits;
    }
}
