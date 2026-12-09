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
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The US Treasury OFAC Specially Designated Nationals list in its classic XML format ({@code SDN.XML}): one
 * {@code sdnEntry} per listing. Weak aliases are left out, as OFAC advises.
 */
public final class OfacSdnParser implements ListParser {

    @Override
    public List<WatchlistEntry> parse(String source, InputStream in) throws IOException {
        final List<WatchlistEntry> entries = new ArrayList<>();
        XmlRecords.read(in, Set.of("sdnEntry"), node -> {
            final String uid = node.text("uid");
            final String name = XmlNode.join(node.text("firstName"), node.text("lastName"));
            if (uid == null || name == null) {
                return;
            }
            final List<String> aliases = new ArrayList<>();
            for (XmlNode aka : node.descendants("aka")) {
                final String alias = XmlNode.join(aka.text("firstName"), aka.text("lastName"));
                if (alias != null && !"weak".equalsIgnoreCase(aka.text("category"))) {
                    aliases.add(alias);
                }
            }
            final List<String> birthDates = new ArrayList<>();
            for (XmlNode dob : node.descendants("dateOfBirth")) {
                birthDates.addAll(BirthDates.normalise(dob.trimmedText()));
            }
            final List<String> programs = node.descendants("program").stream().map(XmlNode::trimmedText).filter(Objects::nonNull).toList();
            entries.add(new WatchlistEntry(source, uid, partyType(node.text("sdnType")), name, aliases, birthDates, programs));
        });
        return entries;
    }

    private static PartyType partyType(String sdnType) {
        if ("Individual".equalsIgnoreCase(sdnType)) {
            return PartyType.PERSON;
        }
        return "Entity".equalsIgnoreCase(sdnType) ? PartyType.ENTITY : PartyType.OTHER;
    }
}
