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
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.micropay.fraud.engine.event.PartyType;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class ListParsersTest {

    static InputStream resource(String name) {
        return ListParsersTest.class.getResourceAsStream("/watchlist/" + name);
    }

    @Test
    void readsOfacSdn() throws IOException {
        final List<WatchlistEntry> entries = new OfacSdnParser().parse("OFAC", resource("ofac-sdn.xml"));

        assertThat(entries).hasSize(3);
        final WatchlistEntry kony = entries.get(0);
        assertThat(kony.uid()).isEqualTo("9001");
        assertThat(kony.partyType()).isEqualTo(PartyType.PERSON);
        assertThat(kony.primaryName()).isEqualTo("Joseph KONY");
        assertThat(kony.aliases()).containsExactly("Joseph KONI");
        assertThat(kony.birthDates()).containsExactly("1961", "1964-09-18");
        assertThat(kony.programs()).containsExactly("CAR", "SDGT");
        assertThat(entries.get(1).partyType()).isEqualTo(PartyType.ENTITY);
        assertThat(entries.get(2).partyType()).isEqualTo(PartyType.OTHER);
    }

    @Test
    void readsUnConsolidated() throws IOException {
        final List<WatchlistEntry> entries = new UnConsolidatedParser().parse("UN", resource("un-consolidated.xml"));

        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).uid()).isEqualTo("QDi.900");
        assertThat(entries.get(0).primaryName()).isEqualTo("AMINA HASSAN ABDI");
        assertThat(entries.get(0).aliases()).containsExactly("Amina Hassan");
        assertThat(entries.get(0).birthDates()).containsExactly("1979-03-02");
        assertThat(entries.get(1).partyType()).isEqualTo(PartyType.ENTITY);
        assertThat(entries.get(1).aliases()).containsExactly("GLRF");
    }

    @Test
    void readsEuConsolidated() throws IOException {
        final List<WatchlistEntry> entries = new EuConsolidatedParser().parse("EU", resource("eu-consolidated.xml"));

        assertThat(entries).hasSize(2);
        final WatchlistEntry person = entries.get(0);
        assertThat(person.uid()).isEqualTo("EU.900.1");
        assertThat(person.primaryName()).isEqualTo("Ivan Petrovich Sidorov");
        assertThat(person.aliases()).containsExactly("Иван Петрович Сидоров");
        assertThat(person.birthDates()).containsExactly("1970-06-01");
        assertThat(person.programs()).containsExactly("RUS");
        assertThat(entries.get(1).partyType()).isEqualTo(PartyType.ENTITY);
    }

    @Test
    void readsLocalCsv() throws IOException {
        final List<WatchlistEntry> entries = new CsvListParser().parse("LOCAL", resource("local.csv"));

        assertThat(entries).hasSize(2);
        assertThat(entries.get(0).primaryName()).isEqualTo("Okello, Brian Mugisha");
        assertThat(entries.get(0).aliases()).containsExactly("Brian Okello", "B. M. Okello");
        assertThat(entries.get(0).birthDates()).containsExactly("1985-11-20");
        assertThat(entries.get(1).programs()).containsExactly("FIA notice, 2026");
        assertThat(entries.get(1).partyType()).isEqualTo(PartyType.ENTITY);
    }

    @Test
    void refusesDtdsAndBrokenXml() {
        final String xxe = "<?xml version=\"1.0\"?><!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]>"
                + "<sdnList><sdnEntry><uid>1</uid><lastName>&e;</lastName></sdnEntry></sdnList>";
        assertThatThrownBy(() -> new OfacSdnParser().parse("OFAC", new ByteArrayInputStream(xxe.getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(IOException.class);
        assertThatThrownBy(
                () -> new OfacSdnParser().parse("OFAC", new ByteArrayInputStream("<sdnList><sdnEntry>".getBytes(StandardCharsets.UTF_8))))
                .isInstanceOf(IOException.class);
    }

    private static InputStream text(String content) {
        return new ByteArrayInputStream(content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void aLocalCsvMayBeShortCommentedOrIncomplete() throws IOException {
        assertThat(new CsvListParser().parse("LOCAL", text("\n# nothing yet\n"))).isEmpty();
        assertThatThrownBy(() -> new CsvListParser().parse("LOCAL", text("uid,type\n1,PERSON\n"))).isInstanceOf(IOException.class)
                .hasMessageContaining("uid and name");
        assertThatThrownBy(() -> new CsvListParser().parse("LOCAL", text("name\nJane\n"))).isInstanceOf(IOException.class);

        final List<WatchlistEntry> entries = new CsvListParser().parse("LOCAL", text(
                "\uFEFFUID, Name ,type,aliases\n# comment\n\n1,Jane,individual,Janey||\n2,\"Ace \"\"A\"\" Traders\",Company\n3,Boat,vessel\n"
                        + "4,Unknown\n5\n,No Id\n"));

        assertThat(entries).extracting(WatchlistEntry::primaryName).containsExactly("Jane", "Ace \"A\" Traders", "Boat", "Unknown");
        assertThat(entries).extracting(WatchlistEntry::partyType).containsExactly(PartyType.PERSON, PartyType.ENTITY, PartyType.OTHER,
                PartyType.UNKNOWN);
        assertThat(entries.get(0).aliases()).containsExactly("Janey");
    }

    /**
     * A listing without an id or a name cannot be matched or pointed back to; one bad record must not stop the list.
     */
    @Test
    void incompleteListingsAreLeftOutAndWeakAliasesToo() throws IOException {
        final List<WatchlistEntry> ofac = new OfacSdnParser().parse("OFAC", text("<sdnList><sdnEntry><lastName>No Id</lastName></sdnEntry>"
                + "<sdnEntry><uid>1</uid></sdnEntry><sdnEntry><uid>2</uid><lastName> </lastName></sdnEntry><sdnEntry><uid>3</uid>"
                + "<lastName><![CDATA[Doe]]></lastName><akaList><aka><category>weak</category><lastName>Dee</lastName></aka><aka/></akaList>"
                + "</sdnEntry></sdnList>"));
        assertThat(ofac).singleElement().satisfies(entry -> {
            assertThat(entry.primaryName()).isEqualTo("Doe");
            assertThat(entry.aliases()).isEmpty();
        });

        final List<WatchlistEntry> un = new UnConsolidatedParser().parse("UN", text(
                "<L><INDIVIDUAL><FIRST_NAME>No Id</FIRST_NAME></INDIVIDUAL><ENTITY><DATAID>1</DATAID></ENTITY><INDIVIDUAL><DATAID>2</DATAID>"
                        + "<FIRST_NAME>Jane</FIRST_NAME><INDIVIDUAL_ALIAS><QUALITY>Low</QUALITY><ALIAS_NAME>J</ALIAS_NAME></INDIVIDUAL_ALIAS>"
                        + "<INDIVIDUAL_ALIAS><QUALITY>Good</QUALITY></INDIVIDUAL_ALIAS></INDIVIDUAL></L>"));
        assertThat(un).singleElement().satisfies(entry -> {
            assertThat(entry.uid()).isEqualTo("2");
            assertThat(entry.aliases()).isEmpty();
        });

        final List<WatchlistEntry> eu = new EuConsolidatedParser().parse("EU",
                text("<export><sanctionEntity><nameAlias wholeName='No Id'/></sanctionEntity><sanctionEntity logicalId='1'/>"
                        + "<sanctionEntity logicalId='2'><nameAlias firstName='Jane' lastName='Doe' strong='false'/><nameAlias wholeName='JD' "
                        + "strong='false'/><nameAlias wholeName='Janet Doe' strong='true'/><nameAlias/><birthdate year='1970'/><regulation/>"
                        + "</sanctionEntity></export>"));
        assertThat(eu).singleElement().satisfies(entry -> {
            assertThat(entry.uid()).isEqualTo("2");
            assertThat(entry.primaryName()).as("the first name stays, or the listing would have none").isEqualTo("Jane Doe");
            assertThat(entry.aliases()).containsExactly("Janet Doe");
            assertThat(entry.birthDates()).containsExactly("1970");
            assertThat(entry.programs()).isEmpty();
            assertThat(entry.partyType()).isEqualTo(PartyType.OTHER);
        });
    }
}
