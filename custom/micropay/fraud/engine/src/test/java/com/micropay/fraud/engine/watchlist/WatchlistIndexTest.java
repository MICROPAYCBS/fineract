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

import static org.assertj.core.api.Assertions.assertThat;

import com.micropay.fraud.engine.event.PartyType;
import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class WatchlistIndexTest {

    private static WatchlistIndex index;

    @BeforeAll
    static void load() throws IOException {
        final List<WatchlistEntry> entries = new ArrayList<>();
        entries.addAll(new OfacSdnParser().parse("OFAC", ListParsersTest.resource("ofac-sdn.xml")));
        entries.addAll(new UnConsolidatedParser().parse("UN", ListParsersTest.resource("un-consolidated.xml")));
        entries.addAll(new EuConsolidatedParser().parse("EU", ListParsersTest.resource("eu-consolidated.xml")));
        entries.addAll(new CsvListParser().parse("LOCAL", ListParsersTest.resource("local.csv")));
        index = new WatchlistIndex("v1", entries);
    }

    private static List<WatchlistMatch> search(String name, LocalDate dob, PartyType party) {
        return index.search(new ScreeningSubject("default", 1L, name, dob, party), 85);
    }

    @Test
    void findsAListedPersonThroughAnAlias() {
        final List<WatchlistMatch> matches = search("Joseph Koni", LocalDate.of(1964, 9, 18), PartyType.PERSON);

        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).entry().uid()).isEqualTo("9001");
        assertThat(matches.get(0).matchedName()).isEqualTo("Joseph KONI");
        assertThat(matches.get(0).birthDateCheck()).isEqualTo(BirthDateCheck.MATCH);
        assertThat(matches.get(0).score()).isEqualTo(100);
    }

    @Test
    void aClearlyDifferentDateOfBirthDropsTheMatch() {
        assertThat(search("Joseph Kony", LocalDate.of(2001, 1, 1), PartyType.PERSON)).isEmpty();
        assertThat(search("Joseph Kony", null, PartyType.PERSON)).hasSize(1);
    }

    @Test
    void personsAreNotComparedWithOrganisationsOrVessels() {
        assertThat(search("Nile Basin Trading Ltd", null, PartyType.PERSON)).isEmpty();
        assertThat(search("Nile Basin Trading Ltd", null, PartyType.ENTITY)).extracting(m -> m.entry().uid()).containsExactly("9002");
        assertThat(search("Ocean Star", null, PartyType.ENTITY)).isEmpty();
    }

    @Test
    void searchesEveryList() {
        assertThat(search("Amina Hassan Abdi", LocalDate.of(1979, 3, 2), PartyType.PERSON)).extracting(m -> m.entry().source())
                .containsExactly("UN");
        assertThat(search("Ivan Sidorov", null, PartyType.UNKNOWN)).extracting(m -> m.entry().source()).containsExactly("EU");
        assertThat(search("Brian M Okello", LocalDate.of(1985, 11, 20), PartyType.PERSON)).extracting(m -> m.entry().source())
                .containsExactly("LOCAL");
        assertThat(search("Sarah Namubiru", null, PartyType.PERSON)).isEmpty();
    }

    @Test
    void aNameOfNothingButTitlesOrSignsMatchesNobody() {
        final WatchlistEntry blank = new WatchlistEntry("LOCAL", "1", PartyType.UNKNOWN, "The Company Ltd",
                List.of("...", "Madonna", "MADONNA"), List.of(), List.of());
        final WatchlistIndex small = new WatchlistIndex("v", List.of(blank));

        assertThat(small.nameCount()).as("the same alias once").isEqualTo(1);
        for (String name : new String[] { null, "", "Dr.", "Company Ltd", "Madonna Smith" }) {
            assertThat(small.search(new ScreeningSubject("default", 1L, name, null, PartyType.PERSON), 1)).as(name).isEmpty();
        }
        assertThat(small.search(new ScreeningSubject("default", 1L, "madonna", null, PartyType.PERSON), 85)).hasSize(1);
        assertThat(NameMatcher.score(List.of(), List.of("a", "b"))).isZero();
        assertThat(NameMatcher.score(List.of("a", "b"), List.of())).isZero();
        assertThat(NameMatcher.score(List.of("a", "b"), List.of("a"))).isZero();
    }
}
