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
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.KeyNames;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

// SPST switch
public class SwitchElm extends CircuitElm {
    public boolean momentary;
    // position 0 == closed, position 1 == open
    int position, posCount;
    final int FLAG_IEC = 2;
    final int FLAG_LABEL = 4;
    /** A throw switch was mirrored: its throws are numbered from the other side than those of its group. */
    static final int FLAG_FLIPPED = 8;
    /** [SP_ESW_02_04] The line ends with the key of the switch. */
    static final int FLAG_KEY = 16;
    String label;
    /** [SP_ESW_02_04] The key that toggles the switch: one lower-case character, or null. */
    public String key;

    public SwitchElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        momentary = false;
        position = 0;
        posCount = 2;
        label = null;
    }

    SwitchElm(CircuitDocument circuitDocument, int xx, int yy, boolean mm) {
        super(circuitDocument, xx, yy);
        position = (mm) ? 1 : 0;
        momentary = mm;
        posCount = 2;
        label = null;
    }

    public SwitchElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        String str = st.nextToken();
        if (str.compareTo("true") == 0)
            position = (this instanceof LogicInputElm) ? 0 : 1;
        else if (str.compareTo("false") == 0)
            position = (this instanceof LogicInputElm) ? 1 : 0;
        else
            position = parseInt(str);
        momentary = parseBool(st.nextToken());
        posCount = 2;
        label = null;
        if ((flags & FLAG_LABEL) != 0)
            label = unescape(st.nextToken());
        if (getClass() == SwitchElm.class)
            readKey(st);
    }

    /** Reads the key, the last token: a constructor of a subclass calls it after its own tokens. */
    final void readKey(StringTokenizer st) {
        if ((flags & FLAG_KEY) != 0)
            setKey(st.hasMoreTokens() ? unescape(st.nextToken()) : null);
    }

    /** @return a line with the key as its last token, which older versions skip */
    final String dumpKey(String line) {
        return key == null ? line : line + " " + escape(key);
    }

    /** @param text a character, "Space", or nothing for no key */
    final void setKey(String text) {
        if (text != null && !text.equals(" "))
            text = text.trim();
        if (text == null || text.isEmpty())
            key = null;
        else
            key = text.equalsIgnoreCase("Space") ? " " : text.substring(0, 1).toLowerCase();
        flags = key == null ? flags & ~FLAG_KEY : flags | FLAG_KEY;
    }

    private String getKeyText() {
        return key == null ? "" : KeyNames.displayText(key);
    }

    final EditInfo getKeyEditInfo() {
        return new EditInfo("Key that toggles the switch", getKeyText());
    }

    @Override
    public String getIdPrefix() {
        return "SW";
    }

    int getDumpType() {
        return 's';
    }

    public String dump() {
        return dumpKey(dumpSwitch());
    }

    /** @return the part of the line that all switches have in common */
    final String dumpSwitch() {
        // "true"/"false" as in the original format (upstream reads it with Boolean.parseBoolean)
        String s = dumpValues(super.dump(), position, String.valueOf(momentary));
        if ((flags & FLAG_LABEL) != 0) {
            s += " " + escape(label);
        }
        return s;
    }

    Point ps, ps2;
    Point extraPoints[];

    public void setPoints() {
        super.setPoints();
        calcLeads(32);
        ElmGeometry geom = geom();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        if (ps == null) {
            ps = new Point();
        }
        if (ps2 == null) {
            ps2 = new Point();
        }

        if (useIECSymbol()) {
            if (extraPoints == null || extraPoints.length != 7) {
                extraPoints = newPointArray(7);
            }
            interpPoint(lead1, lead2, extraPoints[0], .5, openhs / 2);
            interpPoint(lead1, lead2, extraPoints[1], .5, 24);
            interpPoint(lead1, lead2, extraPoints[2], .5 - .1, 24);
            interpPoint(lead1, lead2, extraPoints[3], .5 + .1, 24);
            interpPoint(lead1, lead2, extraPoints[4], .5, 19);
            interpPoint(lead1, lead2, extraPoints[5], .5 - .1, 16);
            interpPoint(lead1, lead2, extraPoints[6], .5, 13);
        }
    }

    final int openhs = 16;

    /**
     * [SP_AGA_03_13] the label in the units font: right of a vertical switch, centred below
     * (drawn left to right) or above a horizontal one
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        if (label == null)
            return;
        int x = getX();
        int y = getY();
        int x2 = getX2();
        int y2 = getY2();
        int dx = getDx();
        int dy = getDy();
        if (Math.abs(dy) > Math.abs(dx))
            out.add(new TextPlacement(label, unitsFont(), x + 10, (y < y2 ? geom().getLead1() : geom().getLead2()).y - 5));
        else
            out.add(new TextPlacement(label, unitsFont(), (x + x2) / 2, (x2 > x) ? y + 15 : y - 15)
                    .align(TextPlacement.Align.CENTER));
    }

    public void draw(Graphics g) {
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        int x = getX();
        int y = getY();
        int x2 = getX2();
        int y2 = getY2();

        int hs1 = (position == 1) ? 0 : 2;
        int hs2 = (position == 1) ? openhs : 2;
        setBbox(point1, point2, openhs);

        draw2Leads(g);

        if (position == 0)
            doDots(g);

        if (!needsHighlight())
            g.setColor(foregroundColor());
        interpPoint(lead1, lead2, ps, 0, hs1);
        interpPoint(lead1, lead2, ps2, 1, hs2);

        drawThickLine(g, ps, ps2);

        if (label != null) {
            g.setColor(needsHighlight() ? selectColor() : foregroundColor());
            paintTexts(g).paint(0);
        }

        if (useIECSymbol()) {
            g.drawLine(extraPoints[2], extraPoints[3]);
            g.setLineDash(3, 3);
            interpPoint(lead1, lead2, extraPoints[0], .5, position == 1 ? openhs / 2 : 2);
            if (momentary)
                g.drawLine(extraPoints[1], extraPoints[0]);
            else {
                g.drawLine(extraPoints[6], extraPoints[0]);
                g.drawLine(extraPoints[1], extraPoints[4]);
            }
            g.setLineDash(0, 0);
            if (!momentary) {
                g.drawLine(extraPoints[4], extraPoints[5]);
                g.drawLine(extraPoints[6], extraPoints[5]);
            }
        }

        drawPosts(g);
    }

    public Rectangle getSwitchRect() {
        ElmGeometry geom = geom();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        interpPoint(lead1, lead2, ps, 0, openhs);
        return new Rectangle(lead1).union(new Rectangle(lead2)).union(new Rectangle(ps));
    }

    void calculateCurrent() {
        if (position == 1)
            current = 0;
    }

    public void mouseUp() {
        if (momentary)
            toggle();
    }

    /**
     * Moves the axis sideways before a mirroring, for a switch whose posts are not centred on its
     * axis: `distance` is the sum of the offsets of its outermost posts. A switch flipped alone
     * across its axis stays: its posts mirror into each other.
     *
     * @param across the flip leaves the direction of the axis as it is
     * @param count  number of selected elements, 0 when all elements are flipped
     */
    void moveAxisForFlip(int distance, boolean across, int count) {
        if (across && (count == 1 || (count == 0 && simulator().elmList.size() == 1)))
            return;
        int mx = getDx() == 0 ? (int) (getDpx1() * distance) : 0;
        int my = getDy() == 0 ? (int) (getDpy1() * distance) : 0;
        setEndpoints(getX() - mx, getY() - my, getX2() - mx, getY2() - my);
    }

    /** @return true when a toggle of this switch moves the other one too */
    public boolean isLinkedWith(SwitchElm other) {
        return label != null && label.equals(other.label);
    }

    public int getPosition() {
        return position;
    }

    /** Moves this switch alone, not those linked with it. */
    public void setPosition(int position) {
        this.position = position;
    }

    void simpleToggle() {
        position++;
        if (position >= posCount)
            position = 0;
    }

    public void toggle() {
        simpleToggle();
        if (label != null) {
            int i;
            for (i = 0; i != simulator().elmList.size(); i++) {
                Object o = simulator().elmList.get(i);
                if (o instanceof SwitchElm && o != this) {
                    SwitchElm s2 = (SwitchElm) o;
                    if (label.equals(s2.label))
                        s2.simpleToggle();
                }
            }
        }
    }

    public void getInfo(String arr[]) {
        arr[0] = (momentary) ? "push switch (SPST)" : "switch (SPST)";
        if (position == 1) {
            arr[1] = "open";
            arr[2] = "Vd = " + getVoltageDText(getVoltageDiff());
        } else {
            arr[1] = "closed";
            arr[2] = "V = " + getVoltageText(getNodeVoltage(0));
            arr[3] = "I = " + getCurrentDText(getCurrent());
        }
    }

    public boolean getConnection(int n1, int n2) {
        return position == 0;
    }

    public boolean isWireEquivalent() {
        return position == 0;
    }

    public boolean isRemovableWire() {
        return position == 0;
    }

    boolean useIECSymbol() {
        return (flags & FLAG_IEC) != 0;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Momentary Switch", momentary);
            return ei;
        }
        if (n == 1)
            return EditInfo.createCheckbox("IEC Symbol", useIECSymbol());
        if (n == 2)
            return new EditInfo("Label (for linking)", label == null ? "" : label);
        if (n == 3)
            return getKeyEditInfo();
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            momentary = ei.checkbox.getState();
        if (n == 1) {
            flags = ei.changeFlag(flags, FLAG_IEC);
            setPoints();
        }
        if (n == 2) {
            label = ei.textf.getText();
            if (label.length() == 0) {
                label = null;
                flags &= ~FLAG_LABEL;
            } else
                flags |= FLAG_LABEL;
        }
        if (n == 3)
            setKey(ei.textf.getText());
    }

    public int getShortcut() {
        return 's';
    }

    @Override
    public String getJsonTypeName() {
        return momentary ? "PushSwitch" : "Switch";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("state", position == 0 ? "closed" : "open");
        props.put("momentary", momentary);
        if (label != null && !label.isEmpty()) {
            props.put("label", label);
        }
        if (key != null) {
            props.put("key", getKeyText());
        }
        if (useIECSymbol()) {
            props.put("iec_symbol", true);
        }
        return props;
    }

    /** Writes a position above 1, which the key "state" (closed: 0, open: 1) cannot tell. */
    void putThrowPosition(java.util.Map<String, Object> props) {
        if (position > 1)
            props.put("position", position);
    }

    /** Reads the position of {@link #putThrowPosition}; it counts only for the state "open". */
    void applyThrowPosition(java.util.Map<String, Object> props, int positions) {
        int p = getJsonInt(props, "position", position);
        if (position == 1 && p > 1 && p < positions)
            position = p;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("label", "");
        props.put("key", "");
        props.put("iec_symbol", false);
        return props;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "a", "b" };
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        super.applyJsonProperties(props);
        
        // Parse state (open/closed)
        String state = getJsonString(props, "state", "closed");
        position = "open".equals(state) ? 1 : 0;
        
        // Parse momentary
        momentary = getJsonBoolean(props, "momentary", false);
        
        // Parse label
        label = getJsonString(props, "label", null);
        if (label != null && !label.isEmpty()) {
            flags |= FLAG_LABEL;
        } else if (props != null && props.containsKey("label")) {
            flags &= ~FLAG_LABEL;
        }
        
        if (props != null && props.containsKey("key")) {
            setKey(getJsonString(props, "key", null));
        }

        // Parse IEC symbol (a present false clears the bit)
        applyJsonFlagProperty(props, "iec_symbol", FLAG_IEC);
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export switch position
        state.put("position", position);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state != null) {
            position = getJsonInt(state, "position", 0);
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        return true; // a closed switch joins its nets, an open one is nothing
    }

    /** In some position; a switch of several poles is taken as one node. */
    @Override
    public boolean passesDirectCurrent(int a, int b) {
        return true;
    }
}
