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
import com.google.gwt.user.client.ui.TextArea;
import com.google.gwt.user.client.ui.TextBox;
import com.google.gwt.user.client.ui.Widget;
import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.Choice;
import com.lushprojects.circuitjs1.client.util.Locale;

public class EditInfo {

    public String name, text;
    public double value;
    public TextBox textf;
    public Choice choice;
    public Checkbox checkbox;
    public Button button;
    public EditDialogLoadFile loadFile = null; //if non-null, the button will open a file dialog
    public TextArea textArea;
    public Widget widget;
    /** The number of the row, set by the dialog that shows it. */
    int row;
    public boolean newDialog;
    /** A choice or checkbox whose change applies without a circuit analysis (e.g. the solver mode, SP_SLV_02_09). */
    public boolean noAnalyze;
    public boolean dimensionless;
    public boolean noSliders;
    /** The value comes from a slider: the element must not ask the user anything. */
    public boolean fromSlider;
    public double minVal, maxVal;
    public boolean isColor = false;
    public String unit;
    /** Set by the element in setEditValue(): the part of a longer text it could not read; the dialog stays open and tells it. */
    public String unreadable;
    /** The RMS value of the wave by its amplitude; not 0 on a row that takes and shows "rms" values. */
    public double rmsFactor;
    boolean canBeInfinite;
    /** The text the dialog put into {@link #textf}: another one was typed by the user. */
    String shownText;
    /** The entry of {@link #choice} the element has: a list nobody touched may show another one than the element uses. */
    int shownChoice;

    // for slider dialog
    public TextBox minBox, maxBox, labelBox, stepBox;
    public Checkbox logBox;

    public EditInfo(String n, double val, double mn, double mx) {
        this(n, val, mn, mx, null);
    }
    
    public EditInfo(String n, double val, double mn, double mx, String u) {
        name = n;
        value = val;
        dimensionless = false;
        minVal = mn;
        maxVal = mx;
        unit = u;
    }

    public EditInfo(String n, double val) {
        name = n;
        value = val;
        dimensionless = false;
    }

    public EditInfo(String n, String txt) {
        name = n;
        text = txt;
        dimensionless = noSliders = true;
    }

    public static EditInfo createCheckbox(String name, boolean flag) {
        EditInfo ei = new EditInfo("", 0, -1, -1);
        ei.checkbox = new Checkbox(name, flag);
        return ei;
    }

    public EditInfo setDimensionless() {
        dimensionless = true;
        return this;
    }

    /** The number may be infinite, typed as it is shown. */
    public EditInfo allowInfinite() {
        canBeInfinite = true;
        return this;
    }

    public EditInfo setRmsFactor(double factor) {
        rmsFactor = factor;
        return this;
    }

    /** Whether the row is a text box with a number. */
    public boolean isNumber() {
        return text == null && choice == null && checkbox == null && button == null && textArea == null && widget == null;
    }

    /** The unit of the number, {@link #unit} or the one in the label, "Capacitance (F)"; null for one that reads as a prefix. */
    String getUnit() {
        String u = unit;
        if (u == null && name.endsWith(")")) {
            u = name.substring(name.lastIndexOf('(') + 1, name.length() - 1);
        }
        if (u == null || u.isEmpty() || "fpnumkKMGT".contains(u)) {
            return null;
        }
        switch (u) {
            case "ohms":
            case "Ohms":
            case "\u03a9":
                return "Ohm";
            case "volts":
                return "V";
            case "amps":
                return "A";
            default:
                return u;
        }
    }

    /** The label for a message: localised, without the tags of a link. */
    String getPlainName() {
        return Locale.LS(name).replaceAll("<[^>]*>", "");
    }

    public EditInfo disallowSliders() {
        noSliders = true;
        return this;
    }

    public int changeFlag(int flags, int bit) {
        if (checkbox.getState())
            return flags | bit;
        return flags & ~bit;
    }

    public int changeFlagInverted(int flags, int bit) {
        if (!checkbox.getState())
            return flags | bit;
        return flags & ~bit;
    }

    public boolean canCreateAdjustable() {
        return choice == null && checkbox == null && button == null && textArea == null &&
                widget == null && !noSliders;
    }

    public static String makeLink(String file, String text) {
        return "<a href=\"" + file + "\" target=\"_blank\">" + Locale.LS(text) + "</a>";
    }
}
