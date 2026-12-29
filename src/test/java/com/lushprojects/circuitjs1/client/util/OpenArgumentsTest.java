package com.lushprojects.circuitjs1.client.util;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** [SP_PLT_02_08] The links of the desktop application; what an argument is: tests/shell/shell-nwjs.test.mjs. */
class OpenArgumentsTest {

    @Test
    void readsTheQuery() {
        assertEquals("?ctz=A&running=true", OpenArguments.query("circuitjs1://open?ctz=A&running=true#x"));
        assertEquals("", OpenArguments.query("circuitjs1://open"));
    }
}
