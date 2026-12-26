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

package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.lushprojects.circuitjs1.client.Checkbox;
import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public abstract class GraphicElm extends CircuitElm {

    /** What the JSON calls the colour of an element that has none of its own. */
    static final String DEFAULT_COLOR = "default";

    public GraphicElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public GraphicElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int flags) {
        super(circuitDocument, xa, ya, xb, yb, flags);
    }

    public int getPostCount() {
        return 0;
    }

    // [SP_EGR_01_05] a colour of the element's own: "#rrggbb", null for the one every such element has

    /** @return the colour as "#rrggbb", or null when the text is no colour */
    static String normalizeColor(String s) {
        return s != null && s.matches("#[0-9a-fA-F]{6}") ? s.toLowerCase() : null;
    }

    static String dumpColor(String color) {
        return color == null ? "-" : CustomLogicModel.escape(color);
    }

    /** The next field of the line as a colour. */
    static String readColor(StringTokenizer st) {
        return st.hasMoreTokens() ? normalizeColor(CustomLogicModel.unescape(st.nextToken())) : null;
    }

    static String getJsonColor(java.util.Map<String, Object> properties, String current) {
        String s = getJsonString(properties, "color", null);
        if (DEFAULT_COLOR.equals(s)) {
            return null;
        }
        String color = normalizeColor(s);
        return color != null ? color : current;
    }

    /** The two last rows of the dialog: a box "Own Color" and, when it is ticked, the colour. */
    static EditInfo getColorRow(int n, String color, Color usual) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Own Color", color != null);
            return ei;
        }
        if (n == 1 && color != null) {
            EditInfo ei = new EditInfo("Color", color);
            ei.isColor = true;
            return ei;
        }
        return null;
    }

    /** @return the colour after a change of one of these rows */
    static String readColorRow(int n, EditInfo ei, String color, Color usual) {
        if (n == 0) {
            if (ei.checkbox.getState() == (color != null)) {
                return color;
            }
            ei.newDialog = true;
            if (color != null) {
                return null;
            }
            // begins with the colour it has now
            String now = normalizeColor(usual.getHexValue());
            return now != null ? now : "#808080";
        }
        String chosen = normalizeColor(ei.textf.getText());
        return chosen != null ? chosen : color;
    }

    /**
     * For graphic elements (no pins), always export _startpoint.
     */
    @Override
    public Point getJsonStartPoint() {
        return new Point(getX(), getY());
    }

    /**
     * For graphic elements (no pins), always export _endpoint.
     */
    @Override
    public Point getJsonEndPoint() {
        return new Point(getX2(), getY2());
    }
}

