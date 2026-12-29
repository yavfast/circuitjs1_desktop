package com.lushprojects.circuitjs1.client.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

/** [SP_PLT_02_08] The arguments of the desktop application. */
class OpenArgumentsTest {

    @Test
    void splitsTheCommandLineOfNwJs() {
        // as NW.js 0.123.0 reports it: only an item with special characters is in quotes
        assertEquals(List.of("/opt/a/nw", "--user-data-dir=/tmp/p", "circuitjs1://open?ctz=AB+C-d$&running=true"),
                OpenArguments.split("/opt/a/nw --user-data-dir=/tmp/p circuitjs1://open?ctz=AB+C-d$&running=true"));
        assertEquals(List.of("nw", "/tmp/a b \"c.txt", "x"), OpenArguments.split("nw \"/tmp/a b \\\"c.txt\"  x"));
        assertEquals(List.of("a\\b", ""), OpenArguments.split("\"a\\\\b\" \"\""));
        assertEquals(List.of(), OpenArguments.split(""));
    }

    @Test
    void knowsLinks() {
        assertTrue(OpenArguments.isLink("circuitjs1://open?ctz=A"));
        assertTrue(OpenArguments.isLink("CircuitJS1://open/?ctz=A"));
        assertTrue(OpenArguments.isLink("http://localhost:8000/circuitjs.html?ctz=A"));
        assertTrue(OpenArguments.isLink("http://[::1]/circuitjs.html?running=true&ctz=A"));
        assertTrue(OpenArguments.isLink("file:///a/circuitjs.html?ctz=A"));
        assertFalse(OpenArguments.isLink("http://localhost.example.com/circuitjs.html?ctz=A"));
        assertFalse(OpenArguments.isLink("https://www.falstad.com/circuit/circuitjs.html?ctz=A"));
        assertFalse(OpenArguments.isLink("http://localhost:8000/circuitjs.html"));
        assertFalse(OpenArguments.isLink("file:///a/b.txt"));
        assertFalse(OpenArguments.isLink("/a/b.txt"));
    }

    @Test
    void readsTheQuery() {
        assertEquals("?ctz=A&running=true", OpenArguments.query("circuitjs1://open?ctz=A&running=true#x"));
        assertEquals("", OpenArguments.query("circuitjs1://open"));
        assertTrue(OpenArguments.isTooLong("circuitjs1://too-long"));
        assertFalse(OpenArguments.isTooLong("circuitjs1://open?ctz=too-long"));
    }
}
