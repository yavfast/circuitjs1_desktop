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
import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class LogicInputElm extends SwitchElm {
    final int FLAG_TERNARY = 1;
    final int FLAG_NUMERIC = 2;
    double hiV, loV;

    public LogicInputElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy, false);
        hiV = 5;
        loV = 0;

    }

    public LogicInputElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        try {
            hiV = parseDouble(st.nextToken());
            loV = parseDouble(st.nextToken());
        } catch (Exception e) {
            hiV = 5;
            loV = 0;
        }
        readKey(st);
        if (isTernary())
            posCount = 3;
    }

    boolean isTernary() {
        return (flags & FLAG_TERNARY) != 0;
    }

    boolean isNumeric() {
        return (flags & (FLAG_TERNARY | FLAG_NUMERIC)) != 0;
    }

    int getDumpType() {
        return 'L';
    }

    public String dump() {
        return dumpKey(dumpValues(dumpSwitch(), hiV, loV));
    }

    public int getPostCount() {
        return 1;
    }

    public void setPoints() {
        super.setPoints();
        if (geom().getLead1() == null || geom().getLead1() == geom().getPoint1()
                || geom().getLead1() == geom().getPoint2()) {
            geom().setLead1(new Point());
        }
        double dn = getDn();
        interpPoint(geom().getPoint1(), geom().getPoint2(), geom().getLead1(), 1 - 12 / dn);
    }

    /** [SP_AGA_03_13] the level (L/H or the number), centred at the end point */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        String s = position == 0 ? "L" : "H";
        if (isNumeric())
            s = "" + position;
        layoutCentered(out, s, getX2(), getY2(), true, new Font("SansSerif", Font.BOLD, 20), 0);
    }

    public void draw(Graphics g) {
        g.save();
        g.setColor(needsHighlight() ? selectColor() : foregroundColor());
        setBbox(geom().getPoint1(), geom().getLead1(), 0);
        paintTexts(g).paint(0);
        setVoltageColor(g, getNodeVoltage(0));
        drawThickLine(g, geom().getPoint1(), geom().getLead1());
        updateDotCount();
        drawDots(g, geom().getPoint1(), geom().getLead1(), -curcount);
        drawPosts(g);
        g.restore();
    }

    public Rectangle getSwitchRect() {
        return new Rectangle(getX2() - 10, getY2() - 10, 20, 20);
    }

    public void setCurrent(int vs, double c) {
        current = c;
    }

    void calculateCurrent() {
    }

    public void stamp() {
        simulator().stampVoltageSource(0, getNode(0), voltSource);
    }

    public boolean isWireEquivalent() {
        return false;
    }

    public boolean isRemovableWire() {
        return false;
    }

    public void doStep() {
        double v = (position == 0) ? loV : hiV;
        if (isTernary())
            v = loV + position * (hiV - loV) * .5;
        simulator().updateVoltageSource(0, getNode(0), voltSource, v);
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    public void getInfo(String arr[]) {
        arr[0] = "logic input";
        arr[1] = (position == 0) ? "low" : "high";
        if (isNumeric())
            arr[1] = "" + position;
        arr[1] += " (" + getVoltageText(getNodeVoltage(0)) + ")";
        arr[2] = "I = " + getCurrentText(getCurrent());
    }

    @Override
    public boolean isIdealOutput(int n) {
        return true;
    }

    public boolean hasGroundConnection(int n1) {
        return true;
    }

    @Override
    double getLogicVoltage() {
        return hiV;
    }

    @Override
    void setLogicVoltage(double voltage) {
        hiV = voltage;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, 0, 0);
            ei.checkbox = new Checkbox("Momentary Switch", momentary);
            return ei;
        }
        if (n == 1)
            return new EditInfo("High Logic Voltage", hiV, 10, -10);
        if (n == 2)
            return new EditInfo("Low Voltage", loV, 10, -10);
        if (n == 3) {
            EditInfo ei = new EditInfo("", 0, 0, 0);
            ei.checkbox = new Checkbox("Numeric", isNumeric());
            return ei;
        }
        if (n == 4) {
            EditInfo ei = new EditInfo("", 0, 0, 0);
            ei.checkbox = new Checkbox("Ternary", isTernary());
            return ei;
        }
        if (n == 5)
            return getKeyEditInfo();
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            momentary = ei.checkbox.getState();
        if (n == 1)
            hiV = ei.value;
        if (n == 2)
            loV = ei.value;
        if (n == 3) {
            if (ei.checkbox.getState())
                flags |= FLAG_NUMERIC;
            else
                flags &= ~FLAG_NUMERIC;
        }
        if (n == 4) {
            if (ei.checkbox.getState())
                flags |= FLAG_TERNARY;
            else
                flags &= ~FLAG_TERNARY;
            posCount = (isTernary()) ? 3 : 2;
        }
        if (n == 5)
            setKey(ei.textf.getText());
    }

    public int getShortcut() {
        return 'i';
    }

    public double getCurrentIntoNode(int n) {
        return current;
    }

    @Override
    public String getJsonTypeName() {
        return "LogicInput";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        // SwitchElm's IEC bit is FLAG_NUMERIC here (RULE_STYLE_009): "iec_symbol" would be a
        // second key for the same bit, and setting it would fight "numeric"
        props.remove("iec_symbol");
        props.put("high_voltage", getJsonUnitText(hiV, "V"));
        props.put("low_voltage", getJsonUnitText(loV, "V"));
        props.put("ternary", isTernary());
        props.put("numeric", isNumeric());
        // SwitchElm's open/closed "state" cannot express the third (ternary) position
        props.put("position", position);
        return props;
    }

    // [SP_AGA_01_05] "position" is the level; the inherited switch key "state" (closed = 0,
    // open = 1) is exported for older readers but only follows it: applyJsonProperties applies
    // "position" after it, so a "state" alone could not change the level
    @Override
    public java.util.Set<String> getJsonReadOnlyProperties() {
        java.util.Set<String> keys = super.getJsonReadOnlyProperties();
        keys.add("state");
        return keys;
    }

    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.remove("iec_symbol"); // see getJsonProperties
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        if (props != null && props.containsKey("iec_symbol")) {
            // not a LogicInput key (its bit is FLAG_NUMERIC); older exports wrote it
            props = new java.util.LinkedHashMap<>(props);
            props.remove("iec_symbol");
        }
        super.applyJsonProperties(props);
        hiV = getJsonDouble(props, "high_voltage", hiV);
        loV = getJsonDouble(props, "low_voltage", loV);
        if (props != null && props.containsKey("ternary")) {
            if (getJsonBoolean(props, "ternary", false))
                flags |= FLAG_TERNARY;
            else
                flags &= ~FLAG_TERNARY;
        }
        // "numeric" is also true for ternary inputs; only touch FLAG_NUMERIC when it disagrees
        if (props != null && props.containsKey("numeric") && getJsonBoolean(props, "numeric", false) != isNumeric()) {
            flags ^= FLAG_NUMERIC;
        }
        posCount = isTernary() ? 3 : 2;
        int pos = getJsonInt(props, "position", position);
        if (pos >= 0 && pos < posCount)
            position = pos;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "output" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        double v = position == 0 ? loV : hiV;
        if (isTernary()) {
            v = loV + position * (hiV - loV) * .5;
        }
        sheet.line(sheet.name("V"), sheet.net(0), "0", "DC", SpiceSheet.value(v));
        return true;
    }
}
