package com.lushprojects.circuitjs1.client.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

/** [SP_EIC_02_04] Numbers as a person types them into a dialog. */
class UnitValuesTest {

    private static void reads(String text, String unit, double value) {
        assertEquals(value, UnitValues.parseTyped(text, unit), Math.abs(value) * 1e-15, text);
    }

    @Test
    void numbersAndPrefixes() {
        reads(" 12.5 ", null, 12.5);
        reads("-3", null, -3);
        reads("+.5", null, .5);
        reads("4.416e-8", null, 4.416e-8);
        reads("1.5E+3", null, 1500);
        reads("2e1k", null, 20000);
        reads("2k2", null, 2200);
        reads("-4u7", null, -4.7e-6);
        reads("1meg", null, 1e6);
        reads("5m", null, .005);
        reads("5M", null, 5e6);
        reads("10U", null, 10e-6);
        reads("3g", null, 3e9);
        reads("47\u00b5", null, 47e-6);
        reads("47\u03bc", null, 47e-6);
        reads("7F", null, 7e-15);
    }

    @Test
    void commas() {
        reads("3,3k", null, 3300);
        reads("0,047", null, .047);
        reads("-1,5e-3", null, -.0015);
        reads("1,000", null, 1000);
        reads("12,500.5", null, 12500.5);
        reads("1,234,567", null, 1234567);
        reads("1,000k", null, 1e6);
    }

    @Test
    void units() {
        reads("5 V", "V", 5);
        reads("10uF", "F", 10e-6);
        reads("1F", "F", 1);
        reads("4.7 k\u03a9", "Ohm", 4700);
        reads("3,3 mV", "V", .0033);
        reads("2k2\u03a9", "Ohm", 2200);
        reads("4u7F", "F", 4.7e-6);
        reads("10 ohms", "Ohm", 10);
        reads("10kohm", "Ohm", 1e4);
        reads("1Megohm", "Ohm", 1e6);
        reads("1000pf", "F", 1e-9);
        reads("10UF", "F", 10e-6);
        reads("5v", "V", 5);
        reads("1khz", "Hz", 1000);
        reads("3MHz", "Hz", 3e6);
        assertNull(UnitValues.parseTyped("1mhz", "Hz"));
    }

    @Test
    void notANumber() {
        for (String text : new String[] { "", " ", "abc", "1.2.3", "1,5,2", "1,2.5", "5 V", "k", "1e999", "2k2k", "5rms", "1 000", ".", "-" })
            assertNull(UnitValues.parseTyped(text, null), text);
    }
}
