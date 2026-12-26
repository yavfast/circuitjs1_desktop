package com.lushprojects.circuitjs1.client.element;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** [SP_IOF_02_09] Numbers and names of a SPICE netlist. */
class SpiceValueTest {

    @Test
    void aNumberHasTheScaleLetterOfSpice() {
        assertEquals("0", SpiceSheet.value(0));
        assertEquals("1k", SpiceSheet.value(1000));
        assertEquals("999", SpiceSheet.value(999));
        assertEquals("4.7u", SpiceSheet.value(4.7e-6));
        assertEquals("-2.2m", SpiceSheet.value(-2.2e-3));
        assertEquals("1meg", SpiceSheet.value(1e6));
        assertEquals("100f", SpiceSheet.value(1e-13));
        assertEquals(1e-20, Double.parseDouble(SpiceSheet.value(1e-20)), 1e-30);
    }

    @Test
    void whatIsNoNumberIsOneAnyway() {
        assertEquals("0", SpiceSheet.value(Double.NaN));
        assertEquals("1e30", SpiceSheet.value(Double.POSITIVE_INFINITY));
        assertEquals("-1e30", SpiceSheet.value(Double.NEGATIVE_INFINITY));
    }

    @Test
    void aNameHasLettersDigitsAndUnderscores() {
        assertEquals("out_1", SpiceSheet.clean("out 1"));
        assertEquals("_", SpiceSheet.clean(""));
        assertEquals("_", SpiceSheet.clean(null));
    }
}
