package com.lushprojects.circuitjs1.client.util;

/**
 * [SP_PLT_02_08] The links that carry a circuit. Pure text functions; what an argument of a start
 * is — a link, a file, a link that was too long — is decided by the shell ([SP_DSH_02_06]).
 */
public final class OpenArguments {

    /** The scheme of the links, in lower case. */
    public static final String SCHEME = "circuitjs1:";

    private OpenArguments() {
    }

    /** @return the query of the link with its question mark, without the fragment; empty when it has none */
    public static String query(String link) {
        int start = link.indexOf('?');
        if (start < 0) {
            return "";
        }
        int end = link.indexOf('#', start);
        return end < 0 ? link.substring(start) : link.substring(start, end);
    }
}
