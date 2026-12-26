package com.lushprojects.circuitjs1.client.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** [SP_MEN_02_06] The order of the search results. */
public class SearchRankTest {

    private static int rank(String query, String label, String english) {
        return new SearchRank(label, english, "main:DiodeElm Active").of(query);
    }

    @Test
    public void theBetterNameComesFirst() {
        int whole = rank("diode", "Diode", "Diode");
        int start = rank("diode", "Diode Bridge", "Diode Bridge");
        int word = rank("diode", "Zener Diode", "Zener Diode");
        int inside = rank("diode", "Photodiode", "Photodiode");
        int english = rank("diode", "\u0434\u0456\u043e\u0434", "Diode");
        int englishWord = rank("diode", "\u0441\u0442\u0430\u0431\u0456\u043b\u0456\u0442\u0440\u043e\u043d", "Zener Diode");
        int keyword = rank("diodeelm", "Add Diode", "Add Diode");
        assertTrue(whole < english && english < start && start < word && word < englishWord && englishWord < inside && inside < keyword);
        assertTrue(keyword < SearchRank.NONE);
    }

    @Test
    public void everyWordHasToBeFound() {
        assertTrue(rank("zener add", "Add Zener Diode", "") < SearchRank.NONE);
        assertTrue(rank("active zener", "Add Zener Diode", "") < SearchRank.NONE);
        assertEquals(SearchRank.NONE, rank("zener lamp", "Add Zener Diode", ""));
        assertEquals(rank("diode", "Add Diode", ""), rank("  DIODE ", "Add Diode", ""));
    }
}
