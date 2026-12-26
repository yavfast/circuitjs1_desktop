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

import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.HorizontalPanel;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.TextArea;
import com.google.gwt.user.client.ui.VerticalPanel;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.element.SpiceNetlist;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.List;

/** [SP_IOF_02_09] The circuit as a SPICE netlist: what it does not hold, its text, saving and copying. */
public class ExportAsSpiceDialog extends Dialog {

    private static final int SHOWN_NAMES = 12;

    public ExportAsSpiceDialog(SpiceNetlist netlist) {
        closeOnEnter = false;
        setText(Locale.LS("Export as SPICE Netlist"));
        VerticalPanel panel = new VerticalPanel();
        setWidget(panel);
        addList(panel, "Left out, SPICE has no equivalent:", netlist.getLeftOut());
        addList(panel, "Simplified:", netlist.getNotes());

        TextArea text = new TextArea();
        text.setWidth("500px");
        text.setHeight("400px");
        text.setReadOnly(true);
        text.setText(netlist.getText());
        panel.add(text);

        HorizontalPanel buttons = new HorizontalPanel();
        buttons.setStyleName("topSpace");
        buttons.setSpacing(4);
        Button save = new Button(Locale.LS("Save File"));
        save.addClickHandler(e -> CirSim.downloadFile(netlist.getFileName(), "text/plain", netlist.getText()));
        Button copy = new Button(Locale.LS("Copy to Clipboard"));
        copy.addClickHandler(e -> {
            text.setFocus(true);
            text.selectAll();
            copySelection();
        });
        Button close = new Button(Locale.LS("Close"));
        close.addClickHandler(e -> closeDialog());
        buttons.add(save);
        buttons.add(copy);
        buttons.add(close);
        panel.add(buttons);
        center();
    }

    private static void addList(VerticalPanel panel, String title, List<String> names) {
        if (names.isEmpty()) {
            return;
        }
        String s = String.join("; ", names.subList(0, Math.min(names.size(), SHOWN_NAMES)));
        Label label = new Label(Locale.LS(title) + " " + s + (names.size() > SHOWN_NAMES ? "; ..." : ""));
        label.setWidth("500px");
        panel.add(label);
    }

    private static native boolean copySelection() /*-{
        return $doc.execCommand('copy');
    }-*/;
}
