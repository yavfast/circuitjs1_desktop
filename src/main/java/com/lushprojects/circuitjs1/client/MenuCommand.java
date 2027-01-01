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

package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;
import com.google.gwt.core.client.Scheduler.ScheduledCommand;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.lushprojects.circuitjs1.client.util.SearchRank;

/** [SP_MEN_02_06] A command of the main menu as the search shows it. */
public class MenuCommand {

    /** The same in every language and session, for the list of recent commands. */
    public final String id;
    public final String label;
    /** The menus that lead to the item. */
    public final String path;
    public final String shortcut;
    public final boolean enabled;
    /** For an option: whether it is on now. */
    public final boolean checked;
    /** Chooses an element or a mode of the mouse. */
    public final boolean isMode;
    private final ScheduledCommand command;
    private final SearchRank rank;

    MenuCommand(String id, String label, String english, String keywords, String path, String shortcut,
            boolean enabled, boolean checked, boolean isMode, ScheduledCommand command) {
        this.id = id;
        this.label = label;
        this.path = path;
        this.shortcut = shortcut;
        this.enabled = enabled;
        this.checked = checked;
        this.isMode = isMode;
        this.command = command;
        // "diode" finds Add Diode before the example Diode Limiter
        rank = new SearchRank(isMode ? withoutVerb(label, Locale.LS("Add ")) : label,
                isMode ? withoutVerb(english, "Add ") : english, label + " " + english + " " + keywords + " " + path);
    }

    private static String withoutVerb(String label, String verb) {
        return label.toLowerCase().startsWith(verb.toLowerCase()) ? label.substring(verb.length()).trim() : label;
    }

    /** The place among the results, 0 the best; {@link SearchRank#NONE} when the command does not match. */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public int rank(String query) {
        if (isMode) {
            return rank.of(withoutVerb(withoutVerb(query, "Add "), Locale.LS("Add ")));
        }
        // an element comes before a command and an example that fit as well
        int r = rank.of(query);
        return r == SearchRank.NONE ? r : r + SearchRank.GRADE / 2;
    }

    public void execute() {
        command.execute();
    }
}
