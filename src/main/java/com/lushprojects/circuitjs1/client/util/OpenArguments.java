package com.lushprojects.circuitjs1.client.util;

import java.util.ArrayList;
import java.util.List;

/**
 * [SP_PLT_02_08] What the arguments of the desktop application mean: links that carry a circuit
 * and files. Pure text functions; opening is up to the caller.
 */
public final class OpenArguments {

    /** The scheme of the links, in lower case. */
    public static final String SCHEME = "circuitjs1:";

    /** What {@code open-link.sh} passes in place of a link that would end the running program. */
    private static final String TOO_LONG = "too-long";

    private static final String[] LOCAL_PAGES = { "http://localhost", "http://127.0.0.1", "http://[::1]",
            "https://localhost", "https://127.0.0.1", "https://[::1]" };

    private OpenArguments() {
    }

    /**
     * Splits the command line NW.js reports for a second start: items separated by spaces, an item
     * with special characters in double quotes, {@code \"} and {@code \\} inside them.
     */
    public static List<String> split(String commandLine) {
        List<String> items = new ArrayList<>();
        StringBuilder item = new StringBuilder();
        boolean quoted = false;
        boolean started = false;
        for (int i = 0; i < commandLine.length(); i++) {
            char c = commandLine.charAt(i);
            char next = i + 1 < commandLine.length() ? commandLine.charAt(i + 1) : 0;
            if (quoted && c == '\\' && (next == '"' || next == '\\')) {
                item.append(next);
                i++;
            } else if (c == '"') {
                quoted = !quoted;
                started = true;
            } else if (c == ' ' && !quoted) {
                if (started) {
                    items.add(item.toString());
                }
                item.setLength(0);
                started = false;
            } else {
                item.append(c);
                started = true;
            }
        }
        if (started) {
            items.add(item.toString());
        }
        return items;
    }

    /**
     * @return whether the argument is a link with a circuit: any address of the program's scheme,
     *         or the page of the web version on this computer with {@code ctz} in its query
     */
    public static boolean isLink(String argument) {
        String s = argument.toLowerCase();
        if (s.startsWith(SCHEME)) {
            return true;
        }
        return isLocalPage(s) && (s.contains("?ctz=") || s.contains("&ctz="));
    }

    private static boolean isLocalPage(String s) {
        if (s.startsWith("file://")) {
            return true;
        }
        for (String page : LOCAL_PAGES) {
            // the host ends here: "http://localhost.example.com" is another computer
            if (s.startsWith(page) && s.length() > page.length() && ":/?".indexOf(s.charAt(page.length())) >= 0) {
                return true;
            }
        }
        return false;
    }

    /** @return whether the link stands for one that was too long to be passed on */
    public static boolean isTooLong(String link) {
        return link.toLowerCase().startsWith(SCHEME) && link.contains(TOO_LONG) && link.indexOf('?') < 0;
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
