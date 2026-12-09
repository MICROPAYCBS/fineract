/**
 * Copyright (c) 2026 Micropay. All rights reserved.
 *
 * PROPRIETARY AND CONFIDENTIAL. This file is part of Micropay's
 * proprietary software and is not licensed under the Apache License.
 * No part of it may be copied, modified, distributed, sublicensed or
 * used without the prior written permission of Micropay. See the
 * LICENSE file in the root of this repository.
 */
package com.micropay.fraud.engine.watchlist;

import com.micropay.fraud.engine.event.PartyType;
import java.util.ArrayList;
import java.util.List;

/**
 * One listed person, organisation, vessel or aircraft.
 *
 * @param uid
 *            the entry's id within its list, so an alert can point back to it
 * @param aliases
 *            other names the entry is known by, without weak aliases
 * @param birthDates
 *            as {@code yyyy-MM-dd} when the list gives the full date, otherwise {@code yyyy}
 * @param programs
 *            the sanctions programmes or list types the entry is listed under
 */
public record WatchlistEntry(String source, String uid, PartyType partyType, String primaryName, List<String> aliases,
        List<String> birthDates, List<String> programs) {

    public WatchlistEntry {
        aliases = List.copyOf(aliases);
        birthDates = List.copyOf(birthDates);
        programs = List.copyOf(programs);
    }

    public List<String> names() {
        final List<String> names = new ArrayList<>(aliases.size() + 1);
        names.add(primaryName);
        names.addAll(aliases);
        return names;
    }
}
