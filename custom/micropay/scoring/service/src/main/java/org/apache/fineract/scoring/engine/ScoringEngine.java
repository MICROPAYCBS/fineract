/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.scoring.engine;

import java.util.Map;
import org.apache.fineract.scoring.domain.Scorecard;

/**
 * Turns a scorecard version and the collected inputs into a score, grade and outcome. The default implementation is the
 * in-process expert scorecard; an external model service can replace it by providing another bean.
 */
public interface ScoringEngine {

    ScoringResult evaluate(Scorecard scorecard, Map<String, Object> inputs);
}
