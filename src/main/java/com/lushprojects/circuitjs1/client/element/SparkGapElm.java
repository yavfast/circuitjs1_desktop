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

import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public class SparkGapElm extends CircuitElm {
    double resistance, onresistance, offresistance, breakdown, holdcurrent;
    boolean state;

    /**
     * [SP_ELC_02_06] Loaded while it conducted. The first step after a load has no currents and no
     * voltages to judge by, so it keeps the state.
     */
    private boolean keepsState;

    public SparkGapElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        offresistance = 1e9;
        onresistance = 1e3;
        breakdown = 1e3;
        holdcurrent = 0.001;
        state = false;
    }

    public SparkGapElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        onresistance = parseDouble(st.nextToken());
        offresistance = parseDouble(st.nextToken());
        breakdown = parseDouble(st.nextToken());
        holdcurrent = parseDouble(st.nextToken());
        double[] saved = readSavedState(st, 1);
        state = keepsState = saved != null && saved[0] != 0;
    }

    public boolean nonLinear() {
        return true;
    }

    int getDumpType() {
        return 187;
    }

    public String dump() {
        String line = dumpValues(super.dump(), onresistance, offresistance, breakdown, holdcurrent);
        return state ? dumpValues(line, 1) : line;
    }

    Polygon arrow1, arrow2;
    private Point tmpP;

    public void setPoints() {
        super.setPoints();
        int dist = 16;
        int alen = 8;
        calcLeads(dist + alen);
        if (tmpP == null)
            tmpP = new Point();
        double dn = getDn();
        interpPoint(geom().getPoint1(), geom().getPoint2(), tmpP, (dn - alen) / (2 * dn));
        arrow1 = calcArrow(geom().getPoint1(), tmpP, alen, alen);
        interpPoint(geom().getPoint1(), geom().getPoint2(), tmpP, (dn + alen) / (2 * dn));
        arrow2 = calcArrow(geom().getPoint2(), tmpP, alen, alen);
    }

    public void draw(Graphics g) {
        double v1 = getNodeVoltage(0);
        double v2 = getNodeVoltage(1);
        setBbox(geom().getPoint1(), geom().getPoint2(), 8);
        draw2Leads(g);
        setVoltageColor(g, v1);
        setPowerColor(g, true);
        g.fillPolygon(arrow1);
        setVoltageColor(g, v2);
        setPowerColor(g, true);
        g.fillPolygon(arrow2);
        if (state)
            doDots(g);
        drawPosts(g);
    }

    void calculateCurrent() {
        double vd = getNodeVoltage(0) - getNodeVoltage(1);
        double r = resistance;
        if (!Double.isFinite(r) || r == 0) {
            simulator().converged = false;
            current = 0;
            return;
        }
        current = vd / r;
    }

    public void reset() {
        super.reset();
        state = keepsState = false;
    }

    @Override
    public void stepFinished() {
        keepsState = false;
    }

    public void startIteration() {
        if (keepsState)
            return;
        if (Math.abs(current) < holdcurrent)
            state = false;
        double vd = getNodeVoltage(0) - getNodeVoltage(1);
        if (Math.abs(vd) > breakdown)
            state = true;
    }

    public void doStep() {
        resistance = (state) ? onresistance : offresistance;
        if (!Double.isFinite(resistance) || resistance == 0) {
            simulator().converged = false;
            resistance = 1e-12;
        }
        simulator().stampResistor(getNode(0), getNode(1), resistance);
    }

    public void stamp() {
        simulator().stampNonLinear(getNode(0));
        simulator().stampNonLinear(getNode(1));
    }

    public void getInfo(String arr[]) {
        arr[0] = "spark gap";
        getBasicInfo(arr);
        arr[3] = state ? "on" : "off";
        arr[4] = "Ron = " + getUnitText(onresistance, Locale.ohmString);
        arr[5] = "Roff = " + getUnitText(offresistance, Locale.ohmString);
        arr[6] = "Vbreakdown = " + getUnitText(breakdown, "V");
    }

    public EditInfo getEditInfo(int n) {
        // ohmString doesn't work here on linux
        if (n == 0)
            return new EditInfo("On resistance (ohms)", onresistance, 0, 0);
        if (n == 1)
            return new EditInfo("Off resistance (ohms)", offresistance, 0, 0);
        if (n == 2)
            return new EditInfo("Breakdown voltage", breakdown, 0, 0);
        if (n == 3)
            return new EditInfo("Holding current (A)", holdcurrent, 0, 0);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (ei.value > 0 && n == 0)
            onresistance = ei.value;
        if (ei.value > 0 && n == 1)
            offresistance = ei.value;
        if (ei.value > 0 && n == 2)
            breakdown = ei.value;
        if (ei.value > 0 && n == 3)
            holdcurrent = ei.value;
    }

    @Override
    public String getJsonTypeName() {
        return "SparkGap";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("on_resistance", getJsonUnitText(onresistance, "Ohm"));
        props.put("off_resistance", getJsonUnitText(offresistance, "Ohm"));
        props.put("breakdown_voltage", getJsonUnitText(breakdown, "V"));
        props.put("holding_current", getJsonUnitText(holdcurrent, "A"));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // Same validation as setEditValue: only positive values are accepted.
        double v = getJsonDouble(properties, "on_resistance", onresistance);
        if (v > 0)
            onresistance = v;
        v = getJsonDouble(properties, "off_resistance", offresistance);
        if (v > 0)
            offresistance = v;
        v = getJsonDouble(properties, "breakdown_voltage", breakdown);
        if (v > 0)
            breakdown = v;
        v = getJsonDouble(properties, "holding_current", holdcurrent);
        if (v > 0)
            holdcurrent = v;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "a", "b" };
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        // [audit ITEM-06 / CF-06] serialize the boolean field, not the map itself
        // (the local Map shadows the field name `state`).
        state.put("state", this.state);
        state.put("resistance", resistance);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        // [audit ITEM-06 / CF-06] guard the type before casting: legacy files saved the
        // map-in-itself bug here, so an old "state" value may be a Map, not a Boolean.
        if (state.containsKey("state")) {
            Object s = state.get("state");
            if (s instanceof Boolean)
                this.state = keepsState = (Boolean) s;
        }
        if (state.containsKey("resistance"))
            resistance = ((Number) state.get("resistance")).doubleValue();
    }
}
