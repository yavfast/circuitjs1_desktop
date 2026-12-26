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

package com.lushprojects.circuitjs1.client.dialog;

import com.google.gwt.core.client.Scheduler;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.event.dom.client.KeyDownEvent;
import com.google.gwt.safehtml.shared.SafeHtmlUtils;
import com.google.gwt.user.client.DOM;
import com.google.gwt.user.client.Event;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.HTML;
import com.google.gwt.user.client.ui.HasHorizontalAlignment;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.MenuCommand;
import com.lushprojects.circuitjs1.client.OptionsManager;
import com.lushprojects.circuitjs1.client.util.Locale;
import com.lushprojects.circuitjs1.client.util.SearchRank;

import java.util.ArrayList;
import java.util.List;

/** [SP_MEN_02_06] Finds an element, a menu command or an example circuit and does what its menu item does. */
public class SearchDialog extends Dialog {

    private static final int MAX_ROWS = 100;
    private static final int PAGE = 10;
    private static final int MAX_RECENT = 8;
    private static final String RECENT_KEY = "recentCommands";
    /** Between the ids in the storage: a file name may hold any other sign. */
    private static final String SEPARATOR = "\n";

    private final List<MenuCommand> commands;
    private final List<MenuCommand> shown = new ArrayList<>();
    private final List<HTML> rows = new ArrayList<>();
    private final TextBox textBox = new TextBox() {
        @Override
        public void onBrowserEvent(Event event) {
            super.onBrowserEvent(event);
            // whatever changes the text: a key, a paste, a drop, an input method
            if ("input".equals(event.getType())) {
                searchIfChanged();
            }
        }
    };
    private final FlowPanel list = new FlowPanel();
    private int selected;
    /** What the list shows the matches of. */
    private String query = "";

    public SearchDialog(CirSim sim) {
        super();
        commands = sim.menuManager.listCommands();
        setText(Locale.LS("Find Component or Command"));
        VerticalPanel vp = new VerticalPanel();
        setWidget(vp);

        textBox.setStyleName("commandSearch");
        textBox.getElement().setAttribute("placeholder", Locale.LS("Element, command or example"));
        DOM.sinkBitlessEvent(textBox.getElement(), "input");
        textBox.addKeyDownHandler(this::onKeyDown);
        vp.add(textBox);
        list.setStyleName("commandList");
        vp.add(list);

        HorizontalPanel hp = new HorizontalPanel();
        hp.setWidth("100%");
        hp.setStyleName("topSpace");
        vp.add(hp);
        hp.add(new Button(Locale.LS("OK"), (ClickEvent event) -> enterPressed()));
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_RIGHT);
        hp.add(new Button(Locale.LS("Cancel"), (ClickEvent event) -> closeDialog()));

        search();
        center();
        textBox.setFocus(true);
    }

    private void onKeyDown(KeyDownEvent event) {
        int step = 0;
        switch (event.getNativeKeyCode()) {
            case KeyCodes.KEY_DOWN:
                step = 1;
                break;
            case KeyCodes.KEY_UP:
                step = -1;
                break;
            case KeyCodes.KEY_PAGEDOWN:
                step = PAGE;
                break;
            case KeyCodes.KEY_PAGEUP:
                step = -PAGE;
                break;
            default:
                return;
        }
        event.preventDefault();
        if (!rows.isEmpty()) {
            select(Math.max(0, Math.min(rows.size() - 1, selected + step)));
            rows.get(selected).getElement().scrollIntoView();
        }
    }

    /** Runs the chosen command after the dialog has closed: the command may open a dialog of its own. */
    @Override
    boolean apply() {
        searchIfChanged();
        if (selected >= shown.size() || !shown.get(selected).enabled) {
            return false;
        }
        MenuCommand command = shown.get(selected);
        remember(command.id);
        Scheduler.get().scheduleDeferred(command::execute);
        return true;
    }

    private void searchIfChanged() {
        if (!textBox.getText().trim().equals(query)) {
            search();
        }
    }

    private void search() {
        query = textBox.getText().trim();
        list.clear();
        list.getElement().setScrollTop(0);
        shown.clear();
        rows.clear();
        if (query.isEmpty()) {
            showRecentAndModes();
        } else {
            showMatches();
        }
        select(0);
    }

    private void showRecentAndModes() {
        for (String id : recentIds()) {
            for (MenuCommand command : commands) {
                if (command.id.equals(id)) {
                    if (rows.isEmpty()) {
                        addNote(Locale.LS("Recent"));
                    }
                    addRow(command);
                    break;
                }
            }
        }
        if (!rows.isEmpty()) {
            addNote(Locale.LS("Elements"));
        }
        for (MenuCommand command : commands) {
            if (command.isMode) {
                addRow(command);
            }
        }
    }

    private void showMatches() {
        List<MenuCommand> found = new ArrayList<>();
        for (MenuCommand command : commands) {
            if (command.rank(query) != SearchRank.NONE) {
                found.add(command);
            }
        }
        // the order of the menu stays among equals
        found.sort((a, b) -> Integer.compare(a.rank(query), b.rank(query)));
        for (int i = 0; i < Math.min(MAX_ROWS, found.size()); i++) {
            addRow(found.get(i));
        }
        if (found.isEmpty()) {
            addNote(Locale.LS("Nothing found"));
        } else if (found.size() > MAX_ROWS) {
            addNote(Locale.LS("More found:") + " " + (found.size() - MAX_ROWS));
        }
    }

    private void addNote(String text) {
        Label note = new Label(text);
        note.setStyleName("commandNote");
        list.add(note);
    }

    private void addRow(MenuCommand command) {
        int index = rows.size();
        HTML row = new HTML(SafeHtmlUtils.fromTrustedString("<span class=\"commandLabel\">"
                + (command.checked ? "\u2714 " : "") + marked(command.label) + "</span><span class=\"commandPath\">"
                + SafeHtmlUtils.htmlEscape(command.path) + "</span><span class=\"commandKey\">"
                + SafeHtmlUtils.htmlEscape(command.shortcut) + "</span>"));
        row.setStyleName("commandRow");
        row.setStyleDependentName("disabled", !command.enabled);
        row.addClickHandler(event -> {
            select(index);
            enterPressed();
        });
        list.add(row);
        rows.add(row);
        shown.add(command);
    }

    /** The label as HTML, the text typed in bold. */
    private String marked(String label) {
        String lower = label.toLowerCase();
        // a letter may become two in lower case, the places would not be the same then
        int i = query.isEmpty() || lower.length() != label.length() ? -1 : lower.indexOf(query.toLowerCase());
        if (i < 0) {
            return SafeHtmlUtils.htmlEscape(label);
        }
        int end = i + query.length();
        return SafeHtmlUtils.htmlEscape(label.substring(0, i)) + "<b>" + SafeHtmlUtils.htmlEscape(label.substring(i, end))
                + "</b>" + SafeHtmlUtils.htmlEscape(label.substring(end));
    }

    private void select(int index) {
        if (selected < rows.size()) {
            rows.get(selected).setStyleDependentName("selected", false);
        }
        selected = index;
        if (selected < rows.size()) {
            rows.get(selected).setStyleDependentName("selected", true);
        }
    }

    private static List<String> recentIds() {
        List<String> ids = new ArrayList<>();
        for (String id : OptionsManager.getOptionFromStorage(RECENT_KEY, "").split(SEPARATOR)) {
            if (!id.isEmpty()) {
                ids.add(id);
            }
        }
        return ids;
    }

    private static void remember(String id) {
        List<String> ids = recentIds();
        ids.remove(id);
        ids.add(0, id);
        OptionsManager.setOptionInStorage(RECENT_KEY,
                String.join(SEPARATOR, ids.subList(0, Math.min(MAX_RECENT, ids.size()))));
    }
}
