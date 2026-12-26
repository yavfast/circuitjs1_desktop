package com.lushprojects.circuitjs1.client;

import com.google.gwt.user.client.ui.Button;
import com.google.gwt.user.client.ui.FlowPanel;
import com.google.gwt.user.client.ui.InlineLabel;
import com.lushprojects.circuitjs1.client.util.Locale;

/** [SP_EDI_02_14] The line above the canvas while the inside of a subcircuit is shown: the way back and the name. */
class SubcircuitBar extends FlowPanel {

    private final InlineLabel name = new InlineLabel();
    private String path;

    SubcircuitBar(Runnable back) {
        setStyleName("subcircuitBar");
        Button button = new Button("\u25c0 " + Locale.LS("Back"), (com.google.gwt.event.dom.client.ClickHandler) event -> back.run());
        button.setTitle("Esc");
        add(button);
        add(name);
    }

    /** @return true when another text is shown now, or the line appears or goes */
    boolean setPath(String newPath) {
        if (newPath == null ? path == null : newPath.equals(path)) {
            return false;
        }
        path = newPath;
        name.setText(path == null ? "" : path);
        return true;
    }

    boolean isEmpty() {
        return path == null;
    }
}
