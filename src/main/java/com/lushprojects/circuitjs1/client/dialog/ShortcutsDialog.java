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

import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.event.dom.client.KeyDownEvent;
import com.google.gwt.event.dom.client.KeyDownHandler;
import com.google.gwt.event.dom.client.KeyPressEvent;
import com.google.gwt.event.dom.client.KeyPressHandler;
import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.FlexTable;
import com.google.gwt.user.client.ui.HasHorizontalAlignment;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.ScrollPanel;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.CheckboxMenuItem;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.KeyNames;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.HashMap;
import java.util.Vector;

public class ShortcutsDialog extends Dialog {

    VerticalPanel vp;
    CirSim sim;
    Vector<TextBox> textBoxes;
    /** The shortcut of each row: one char, or empty ({@link KeyNames}). */
    Vector<String> shortcuts;
    /** The key of the last key press: a keypress event tells only the character. */
    int downKeyCode;
    Button okButton;

    public ShortcutsDialog(CirSim asim) {
        super();
        sim = asim;
        Button cancelButton;
        vp = new VerticalPanel();
        setWidget(vp);
        vp.add(new Label(Locale.LS("Select a field and press a key or a combination with Ctrl or Alt. Backspace clears the field.")));
        ScrollPanel sp = new ScrollPanel();
        vp.add(sp);
        sp.setHeight("400px");
        sp.setAlwaysShowScrollBars(true);
        setText(Locale.LS("Edit Shortcuts"));
        textBoxes = new Vector<TextBox>();
        shortcuts = new Vector<String>();

        FlexTable table = new FlexTable();
        sp.add(table);
        int i;
        for (i = 0; i != sim.menuManager.mainMenuItems.size(); i++) {
            CheckboxMenuItem item = sim.menuManager.mainMenuItems.get(i);
            if (item.getShortcut().length() > 1)
                break;
            table.setText(i, 0, item.getName());
            TextBox text = new TextBox();
            text.setReadOnly(true);
            text.setText(KeyNames.displayText(item.getShortcut()));
            shortcuts.add(item.getShortcut());
            takeKeys(i, text);
            table.setWidget(i, 1, text);
            textBoxes.add(text);
        }

        HorizontalPanel hp = new HorizontalPanel();
        hp.setWidth("100%");
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_LEFT);
        hp.setStyleName("topSpace");
        vp.add(hp);
        hp.add(okButton = new Button(Locale.LS("OK")));
        hp.setHorizontalAlignment(HasHorizontalAlignment.ALIGN_RIGHT);
        hp.add(cancelButton = new Button(Locale.LS("Cancel")));
        okButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                enterPressed();
            }
        });
        cancelButton.addClickHandler(new ClickHandler() {
            public void onClick(ClickEvent event) {
                closeDialog();
            }
        });
        this.center();
    }

    /** A row takes the key that is pressed in it, whatever the key types. */
    private void takeKeys(final int row, TextBox text) {
        text.addKeyDownHandler(new KeyDownHandler() {
            public void onKeyDown(KeyDownEvent ev) {
                downKeyCode = ev.getNativeKeyCode();
                int code = KeyNames.codeOf(downKeyCode, ev.isShiftKeyDown(), ev.isControlKeyDown(),
                        ev.isAltKeyDown(), ev.isMetaKeyDown());
                boolean clear = downKeyCode == KeyCodes.KEY_BACKSPACE || downKeyCode == KeyCodes.KEY_DELETE;
                if (code < 0 && !clear)
                    return;
                ev.preventDefault();
                setShortcut(row, clear ? "" : String.valueOf((char) code));
            }
        });
        text.addKeyPressHandler(new KeyPressHandler() {
            public void onKeyPress(KeyPressEvent ev) {
                char typed = KeyNames.latin(ev.getCharCode(), downKeyCode);
                if (typed < 32 || typed >= 127)
                    return;
                ev.preventDefault();
                setShortcut(row, String.valueOf(typed));
            }
        });
    }

    private void setShortcut(int row, String shortcut) {
        shortcuts.set(row, shortcut);
        textBoxes.get(row).setText(KeyNames.displayText(shortcut));
        checkForDuplicates();
    }

    public void enterPressed() {
        int i;
        if (checkForDuplicates())
            return;
        // clear existing shortcuts
        sim.menuManager.shortcuts.clear();
        // load new ones
        for (i = 0; i != textBoxes.size(); i++) {
            String str = shortcuts.get(i);
            CheckboxMenuItem item = sim.menuManager.mainMenuItems.get(i);
            item.setShortcut(str);
            if (!str.isEmpty())
                sim.menuManager.shortcuts.put((int) str.charAt(0), sim.menuManager.mainMenuItemNames.get(i));
        }
        // save to local storage
        sim.menuManager.saveShortcuts();
        closeDialog();
    }

    /** Marks the keys given twice and those the program uses itself; OK waits until there are none. */
    boolean checkForDuplicates() {
        HashMap<String, TextBox> boxForShortcut = new HashMap<>();
        boolean result = false;
        for (int i = 0; i != textBoxes.size(); i++) {
            TextBox box = textBoxes.get(i);
            String str = shortcuts.get(i);
            boolean bad = false;
            if (!str.isEmpty()) {
                TextBox other = boxForShortcut.put(str, box);
                if (other != null)
                    other.getElement().getStyle().setColor("red");
                bad = other != null || KeyNames.isReserved(str.charAt(0));
            }
            box.getElement().getStyle().setColor(bad ? "red" : "black");
            result |= bad;
        }
        okButton.setEnabled(!result);
        return result;
    }
}
