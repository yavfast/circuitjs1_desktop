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

// SPDT switch

import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class Switch2Elm extends SwitchElm {
    int link;
    int throwCount;
    static final int FLAG_CENTER_OFF = 1;

    public Switch2Elm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy, false);
        noDiagonal = true;
        throwCount = 2;
    }

    Switch2Elm(CircuitDocument circuitDocument, int xx, int yy, boolean mm) {
        super(circuitDocument, xx, yy, mm);
        noDiagonal = true;
        throwCount = 2;
    }

    public Switch2Elm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        link = parseInt(st.nextToken());
        throwCount = 2;
        try {
            // a token that is no number (mr-crossbar.txt has "false") keeps the default; parseInt
            // returns its default instead of throwing, and fewer than 2 throws draws nothing valid
            throwCount = Math.max(2, parseInt(st.nextToken(), 2));
        } catch (Exception e) {
        }
        readKey(st);
        noDiagonal = true;
    }

    int getDumpType() {
        return 'S';
    }

    public String dump() {
        return dumpKey(dumpValues(dumpSwitch(), link, throwCount));
    }

    final int openhs = 16;
    Point swposts[], swpoles[];

    public void setPoints() {
        super.setPoints();
        calcLeads(32);
        if (swposts == null || swposts.length != throwCount) {
            swposts = newPointArray(throwCount);
        }
        int poleCount = 2 + throwCount;
        if (swpoles == null || swpoles.length != poleCount) {
            swpoles = newPointArray(poleCount);
        }
        int i;
        for (i = 0; i != throwCount; i++) {
            int hs = -openhs * (i - (throwCount - 1) / 2);
            if (throwCount == 2 && i == 0)
                hs = openhs;
            // an even number of throws above two is not centred on the axis
            if (hasFlag(FLAG_FLIPPED) && throwCount > 2 && throwCount % 2 == 0)
                hs += openhs;
            interpPoint(geom().getLead1(), geom().getLead2(), swpoles[i], 1, hs);
            interpPoint(geom().getPoint1(), geom().getPoint2(), swposts[i], 1, hs);
        }
        swpoles[i] = geom().getLead2(); // for center off
        posCount = hasCenterOff() ? 3 : throwCount;
    }

    /**
     * [SP_AGA_03_13] This drawing has no label: draw() does not call {@link SwitchElm#draw}, so
     * the switch's label placement is not inherited.
     */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
    }

    public void draw(Graphics g) {
        setBbox(geom().getPoint1(), geom().getPoint2(), openhs);
        adjustBbox(swposts[0], swposts[throwCount - 1]);

        // draw first lead
        setVoltageColor(g, getNodeVoltage(0));
        drawThickLine(g, geom().getPoint1(), geom().getLead1());

        // draw other leads
        int i;
        for (i = 0; i != throwCount; i++) {
            setVoltageColor(g, getNodeVoltage(i + 1));
            drawThickLine(g, swpoles[i], swposts[i]);
        }

        // draw switch
        if (!needsHighlight())
            g.setColor(foregroundColor());
        drawThickLine(g, geom().getLead1(), swpoles[position]);

        updateDotCount();
        drawDots(g, geom().getPoint1(), geom().getLead1(), curcount);
        if (!(position == 2 && hasCenterOff()))
            drawDots(g, swpoles[position], swposts[position], curcount);
        drawPosts(g);
    }

    public double getCurrentIntoNode(int n) {
        if (n == 0)
            return -current;
        if (n == position + 1)
            return current;
        return 0;
    }

    public Rectangle getSwitchRect() {
        return new Rectangle(geom().getLead1()).union(new Rectangle(swpoles[0]))
                .union(new Rectangle(swpoles[throwCount - 1]));
    }

    public Point getPost(int n) {
        return (n == 0) ? geom().getPoint1() : swposts[n - 1];
    }

    public int getPostCount() {
        return 1 + throwCount;
    }

    void calculateCurrent() {
        if (position == 2 && hasCenterOff())
            current = 0;
    }

    public void stamp() {
        if (position == 2 && hasCenterOff()) // in center?
            return;
        stampContact(getNode(0), getNode(position + 1), voltSource);
    }

    public int getVoltageSourceCount() {
        return (position == 2 && hasCenterOff()) ? 0 : 1;
    }

    @Override
    public boolean isLinkedWith(SwitchElm other) {
        return super.isLinkedWith(other) || (link != 0 && other instanceof Switch2Elm && ((Switch2Elm) other).link == link);
    }

    public void toggle() {
        super.toggle();
        if (link != 0) {
            int p = hasFlag(FLAG_FLIPPED) ? mirroredPosition(position) : position;
            int i;
            for (i = 0; i != simulator().elmList.size(); i++) {
                Object o = simulator().elmList.get(i);
                if (o instanceof Switch2Elm) {
                    Switch2Elm s2 = (Switch2Elm) o;
                    if (s2.link == link && s2 != this && p < s2.posCount)
                        s2.position = s2.hasFlag(FLAG_FLIPPED) ? s2.mirroredPosition(p) : p;
                }
            }
        }
    }

    public boolean getConnection(int n1, int n2) {
        if (position == 2 && hasCenterOff())
            return false;
        return comparePair(n1, n2, 0, 1 + position);
    }

    public boolean isWireEquivalent() {
        return true;
    }

    // optimizing out this element is too complicated to be worth it (see #646)
    public boolean isRemovableWire() {
        return false;
    }

    public void getInfo(String arr[]) {
        arr[0] = "switch (" + (link == 0 ? "S" : "D") + "P" +
                ((throwCount > 2) ? throwCount + "T)" : "DT)");
        arr[1] = "I = " + getCurrentDText(getCurrent());
    }

    public EditInfo getEditInfo(int n) {
        /*
         * if (n == 1) {
         * EditInfo ei = new EditInfo("", 0, -1, -1);
         * ei.checkbox = new Checkbox("Center Off", hasCenterOff());
         * return ei;
         * }
         */
        if (n == 1)
            return new EditInfo("Switch Group", link, 0, 100).setDimensionless().disallowSliders();
        if (n == 2)
            return new EditInfo("# of Throws", throwCount, 2, 10).setDimensionless().disallowSliders();
        if (n == 3)
            return getKeyEditInfo();
        return super.getEditInfo(n);
    }

    public void setEditValue(int n, EditInfo ei) {
        /*
         * if (n == 1) {
         * flags &= ~FLAG_CENTER_OFF;
         * if (ei.checkbox.getState())
         * flags |= FLAG_CENTER_OFF;
         * if (hasCenterOff())
         * momentary = false;
         * setPoints();
         * } else
         */
        if (n == 1) {
            link = (int) ei.value;
        } else if (n == 2) {
            if (ei.value >= 2)
                throwCount = (int) ei.value;
            if (throwCount > 2)
                momentary = false;
            allocNodes();
            setPoints();
        } else
            super.setEditValue(n, ei);
    }

    // this is for backwards compatibility only. we only support it if throwCount =
    // 2
    boolean hasCenterOff() {
        return (flags & FLAG_CENTER_OFF) != 0 && throwCount == 2;
    }

    public int getShortcut() {
        return 'S';
    }

    /** Position `p` counted from the other side; the open position in the centre stays. */
    private int mirroredPosition(int p) {
        return p < throwCount ? throwCount - 1 - p : p;
    }

    private void flipThrows() {
        position = mirroredPosition(position);
        flags ^= FLAG_FLIPPED;
    }

    public void flipX(int c2, int count) {
        flipThrows();
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        flipThrows();
        super.flipY(c2, count);
    }

    public void flipXY(int xmy, int count) {
        flipThrows();
        super.flipXY(xmy, count);
    }

    @Override
    public String getJsonTypeName() {
        return "SPDTSwitch";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("link_group", link);
        props.put("throw_count", throwCount);
        props.put("center_off", hasCenterOff());
        putThrowPosition(props);
        return props;
    }

    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("position", 1);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        super.applyJsonProperties(props);
        link = getJsonInt(props, "link_group", link);
        int tc = getJsonInt(props, "throw_count", throwCount);
        if (tc >= 2 && tc != throwCount) {
            // post count depends on throwCount; same re-setup as setEditValue
            throwCount = tc;
            allocNodes();
        }
        // center_off is FLAG_CENTER_OFF (also in _flags); the key wins when given. It only has an
        // effect with two throws, where hasCenterOff() exports it, so other counts keep the bit.
        if (throwCount == 2 && props.containsKey("center_off")) {
            if (getJsonBoolean(props, "center_off", hasCenterOff()))
                flags |= FLAG_CENTER_OFF;
            else
                flags &= ~FLAG_CENTER_OFF;
        }
        applyThrowPosition(props, hasCenterOff() ? 3 : throwCount);
    }

    @Override
    public String[] getJsonPinNames() {
        String[] pins = new String[1 + throwCount];
        pins[0] = "common";
        for (int i = 0; i < throwCount; i++) {
            pins[i + 1] = "throw" + (i + 1);
        }
        return pins;
    }
}
