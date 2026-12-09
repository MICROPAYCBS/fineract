/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package org.apache.fineract.treasury.liquidity;

import java.util.List;

/**
 * A source of ladder cash flows. Each source is a bean; a new source is a new bean, not a change to the engine.
 * Upstream data is read with read-only queries.
 */
public interface LadderSource {

    LadderSourceCode code();

    List<LadderFlow> flows(LadderContext context);
}
