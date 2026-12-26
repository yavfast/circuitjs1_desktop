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
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class AnalogSwitchElm extends CircuitElm {
    final int FLAG_INVERT = 1;
    final int FLAG_PULLDOWN = 2;

    // Unfortunately we need all three flags to keep track of flipping.
    // FLAG_FLIP_X/Y affect the rounding direction if the elm is an odd grid length.
    // FLAG_FLIP does not.
    final int FLAG_FLIPPED_X = 4;
    final int FLAG_FLIPPED_Y = 8;
    final int FLAG_FLIPPED = 16;

    double resistance, r_on, r_off, threshold;

    public AnalogSwitchElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        r_on = 20;
        r_off = 1e10;
        threshold = 2.5;
        noDiagonal = true;
        flags |= FLAG_PULLDOWN;
    }

    public AnalogSwitchElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                           StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        r_on = 20;
        r_off = 1e10;
        threshold = 2.5;
        noDiagonal = true;
        try {
            r_on = parseDouble(st.nextToken());
            r_off = parseDouble(st.nextToken());
            threshold = parseDouble(st.nextToken());
        } catch (Exception e) {
        }
        justLoaded = true;
    }

    public String dump() {
        return dumpValues(super.dump(), r_on, r_off, threshold);
    }

    int getDumpType() {
        return 159;
    }

    boolean open;
    int openhs;

    Point ps, point3, lead3;

    @Override
    boolean hasGridPins() {
        return true;
    }

    public void setPoints() {
        super.setPoints();
        calcLeads(32);
        adjustLeadsToGrid(isFlippedX(), isFlippedY());
        ElmGeometry geom = geom();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        if (ps == null) {
            ps = new Point();
        }
        openhs = (isFlippedX() != isFlippedY()) != isFlipped() ? -16 : 16;
        if (point3 == null) {
            point3 = new Point();
        }
        if (lead3 == null) {
            lead3 = new Point();
        }
        interpPoint(lead1, lead2, point3, .5, -openhs);
        interpPoint(lead1, lead2, lead3, .5, -openhs / 2);
    }

    boolean isFlippedX() {
        return hasFlag(FLAG_FLIPPED_X);
    }

    boolean isFlippedY() {
        return hasFlag(FLAG_FLIPPED_Y);
    }

    boolean isFlipped() {
        return hasFlag(FLAG_FLIPPED);
    }

    public void flipX(int c2, int count) {
        flags ^= FLAG_FLIPPED_X;
        super.flipX(c2, count);
    }

    public void flipY(int c2, int count) {
        flags ^= FLAG_FLIPPED_Y;
        super.flipY(c2, count);
    }

    public void flipXY(int c2, int count) {
        flags ^= FLAG_FLIPPED;
        // the rounding along X becomes that along Y
        if (isFlippedX() != isFlippedY())
            flags ^= FLAG_FLIPPED_X | FLAG_FLIPPED_Y;
        super.flipXY(c2, count);
    }

    public void draw(Graphics g) {
        int hs = (open) ? openhs : 0;
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        Point lead1 = geom.getLead1();
        Point lead2 = geom.getLead2();
        setBbox(point1, point2, openhs);

        draw2Leads(g);

        g.setColor(elementColor());
        interpPoint(lead1, lead2, ps, 1, hs);
        drawThickLine(g, lead1, ps);

        setVoltageColor(g, getNodeVoltage(2));
        drawThickLine(g, point3, lead3);

        if (!open)
            doDots(g);
        drawPosts(g);
    }

    void calculateCurrent() {
        // no resistance before the first step
        if (resistance == 0 || needsPulldown() && open)
            current = 0;
        else
            current = (getNodeVoltage(0) - getNodeVoltage(1)) / resistance;
    }

    // we need this to be able to change the matrix for each step
    public boolean nonLinear() {
        return true;
    }

    boolean needsPulldown() {
        return hasFlag(FLAG_PULLDOWN);
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        simulator.stampNonLinear(getNode(0));
        simulator.stampNonLinear(getNode(1));
        if (needsPulldown()) {
            // pulldown resistor on each side
            simulator.stampResistor(getNode(0), 0, r_off);
            simulator.stampResistor(getNode(1), 0, r_off);
        }
    }

    /** From a text load to the end of the first step. */
    boolean justLoaded;

    @Override
    public void stepFinished() {
        justLoaded = false;
    }

    @Override
    public void reset() {
        super.reset();
        justLoaded = false;
    }

    public void doStep() {
        if (justLoaded)
            iterateAfterLoad();
        open = (getNodeVoltage(2) < threshold);
        if (hasFlag(FLAG_INVERT))
            open = !open;

        // if pulldown flag is set, resistance is r_on.  Otherwise, no connection.
        // if pulldown flag is unset, resistance is r_on for on, r_off for off.
        if (!(needsPulldown() && open)) {
            resistance = (open) ? r_off : r_on;
            simulator().stampResistor(getNode(0), getNode(1), resistance);
        }
    }

    public int getPostCount() {
        return 3;
    }

    public Point getPost(int n) {
        ElmGeometry geom = geom();
        return (n == 0) ? geom.getPoint1() : (n == 1) ? geom.getPoint2() : point3;
    }

    public void getInfo(String arr[]) {
        arr[0] = "analog switch";
        arr[1] = open ? "open" : "closed";
        arr[2] = "Vd = " + getVoltageDText(getVoltageDiff());
        arr[3] = "I = " + getCurrentDText(getCurrent());
        arr[4] = "Vc = " + getVoltageText(getNodeVoltage(2));
    }

    // we have to just assume current will flow either way, even though that
    // might cause singular matrix errors
    public boolean getConnection(int n1, int n2) {
        if (n1 == 2 || n2 == 2)
            return false;
        return true;
    }

    public boolean hasGroundConnection(int n1) {
        return needsPulldown() && (n1 < 2);
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            ei.checkbox = new Checkbox("Normally closed", hasFlag(FLAG_INVERT));
            return ei;
        }
        if (n == 1)
            return new EditInfo("On Resistance (ohms)", r_on, 0, 0);
        if (n == 2)
            return new EditInfo("Off Resistance (ohms)", r_off, 0, 0);
        if (n == 3)
            return EditInfo.createCheckbox("Pulldown Resistor", needsPulldown());
        if (n == 4)
            return new EditInfo("Threshold", threshold, 10, -10);

        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            flags = (ei.checkbox.getState()) ?
                    (flags | FLAG_INVERT) :
                    (flags & ~FLAG_INVERT);
        if (n == 1 && ei.value > 0)
            r_on = ei.value;
        if (n == 2 && ei.value > 0)
            r_off = ei.value;
        if (n == 3)
            flags = ei.changeFlag(flags, FLAG_PULLDOWN);
        if (n == 4)
            threshold = ei.value;
    }

    public double getCurrentIntoNode(int n) {
        if (n == 2)
            return 0;
        if (n == 0)
            return -current;
        return current;
    }

    @Override
    public String getJsonTypeName() {
        return "AnalogSwitch";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("on_resistance", getJsonUnitText(r_on, "Ohm"));
        props.put("off_resistance", getJsonUnitText(r_off, "Ohm"));
        props.put("threshold", getJsonUnitText(threshold, "V"));
        props.put("normally_closed", hasFlag(FLAG_INVERT));
        props.put("pulldown", needsPulldown());
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // Same validation as setEditValue: only positive resistances are accepted.
        double v = getJsonDouble(properties, "on_resistance", r_on);
        if (v > 0)
            r_on = v;
        v = getJsonDouble(properties, "off_resistance", r_off);
        if (v > 0)
            r_off = v;
        threshold = getJsonDouble(properties, "threshold", threshold);
        // The booleans mirror FLAG_INVERT / FLAG_PULLDOWN (also carried by _flags); keep both in sync.
        if (getJsonBoolean(properties, "normally_closed", hasFlag(FLAG_INVERT)))
            flags |= FLAG_INVERT;
        else
            flags &= ~FLAG_INVERT;
        if (getJsonBoolean(properties, "pulldown", hasFlag(FLAG_PULLDOWN)))
            flags |= FLAG_PULLDOWN;
        else
            flags &= ~FLAG_PULLDOWN;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "in", "out", "control" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        writeSpiceContact(sheet, 0, 1, 2, hasFlag(FLAG_INVERT));
        writeSpicePulldown(sheet, 0, 1);
        return true;
    }

    /** @param offAbove the contact is open while the control voltage is above the threshold */
    void writeSpiceContact(SpiceSheet sheet, int from, int to, int control, boolean offAbove) {
        String off = SpiceSheet.value(needsPulldown() ? 1e12 : r_off);
        String on = SpiceSheet.value(r_on);
        sheet.line(sheet.name("S"), sheet.net(from), sheet.net(to), sheet.net(control), "0",
                sheet.file.model("S", "switch", "SW", "VT=" + SpiceSheet.value(threshold) + " VH=0 RON=" + (offAbove ? off : on)
                        + " ROFF=" + (offAbove ? on : off)));
    }

    void writeSpicePulldown(SpiceSheet sheet, int... posts) {
        for (int i = 0; needsPulldown() && i != posts.length; i++) {
            sheet.resistor(sheet.net(posts[i]), "0", r_off);
        }
    }
}
