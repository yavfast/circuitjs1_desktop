/*    
    Copyright (C) Paul Falstad and Iain Sharp
    
    This file is part of CircuitJS1.

    CircuitJS1 is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 2 of the License, or
    (at your option) any later version.

    CircuitJS1 is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with CircuitJS1.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.lushprojects.circuitjs1.client.util;

/** [SP_MEN_02_06] How well a text typed into the search fits a command; every word has to be found. */
public class SearchRank {

    public static final int NONE = Integer.MAX_VALUE;

    /** Between two grades; the caller may order equals by numbers below it, {@link #IN_ENGLISH} is taken. */
    public static final int GRADE = 4;
    private static final int IN_ENGLISH = 1;
    private static final int IN_KEYWORDS = 6 * GRADE;

    private final String name;
    private final String english;
    private final String all;

    /**
     * @param name     what the command is about, in the language of the program
     * @param english  the same before the translation
     * @param keywords other words that lead to the command
     */
    public SearchRank(String name, String english, String keywords) {
        this.name = name.toLowerCase();
        this.english = english.toLowerCase();
        all = this.name + " " + this.english + " " + keywords.toLowerCase();
    }

    public int of(String query) {
        String text = query.trim().toLowerCase();
        for (String word : text.split(" +")) {
            if (!all.contains(word)) {
                return NONE;
            }
        }
        // the better of the two names counts: the program knows most elements in both languages
        int own = inName(text, name);
        int source = inName(text, english);
        if (own == NONE && source == NONE) {
            return IN_KEYWORDS;
        }
        return own <= source ? own * GRADE : source * GRADE + IN_ENGLISH;
    }

    private static int inName(String text, String name) {
        if (name.equals(text)) {
            return 0;
        }
        if (name.startsWith(text)) {
            return 1;
        }
        if (isWordStart(text, name)) {
            return 2;
        }
        if (name.contains(text)) {
            return 3;
        }
        boolean starts = true;
        for (String word : text.split(" +")) {
            if (!name.contains(word)) {
                return NONE;
            }
            starts &= name.startsWith(word) || isWordStart(word, name);
        }
        return starts ? 4 : 5;
    }

    private static boolean isWordStart(String text, String name) {
        for (int i = name.indexOf(text, 1); i > 0; i = name.indexOf(text, i + 1)) {
            if (!Character.isLetterOrDigit(name.charAt(i - 1))) {
                return true;
            }
        }
        return false;
    }
}
