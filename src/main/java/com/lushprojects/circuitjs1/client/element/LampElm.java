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

import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Scope;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public class LampElm extends CircuitElm {
    double resistance;
    final double roomTemp = 300;
    double temp, nom_pow, nom_v, warmTime, coolTime;

    public LampElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        temp = roomTemp;
        nom_pow = 100;
        nom_v = 120;
        warmTime = .4;
        coolTime = .4;
        updateResistance();
    }

    public LampElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        temp = parseDouble(st.nextToken());
        if (Double.isNaN(temp))
            temp = roomTemp;
        nom_pow = parseDouble(st.nextToken());
        nom_v = parseDouble(st.nextToken());
        warmTime = parseDouble(st.nextToken());
        coolTime = parseDouble(st.nextToken());
        updateResistance();
    }

    public String dump() {
        return dumpValues(super.dump(), temp, nom_pow, nom_v, warmTime, coolTime);
    }

    int getDumpType() {
        return 181;
    }

    Point bulbLead[], filament[], bulb;
    int bulbR;

    public void reset() {
        super.reset();
        temp = roomTemp;

        updateResistance();
    }

    final int filament_len = 24;

    public void setPoints() {
        super.setPoints();
        int llen = 16;
        calcLeads(llen);
        if (bulbLead == null)
            bulbLead = newPointArray(2);
        if (filament == null)
            filament = newPointArray(2);
        bulbR = 20;
        interpPoint(geom().getLead1(), geom().getLead2(), filament[0], 0, filament_len);
        interpPoint(geom().getLead1(), geom().getLead2(), filament[1], 1, filament_len);
        double br = filament_len - Math.sqrt(bulbR * bulbR - llen * llen);
        interpPoint(geom().getLead1(), geom().getLead2(), bulbLead[0], 0, br);
        interpPoint(geom().getLead1(), geom().getLead2(), bulbLead[1], 1, br);
        if (bulb == null)
            bulb = new Point();
        interpPoint(filament[0], filament[1], bulb, .5);
    }

    Color getTempColor() {
        if (temp < 1200) {
            int x = (int) (255 * (temp - 800) / 400);
            if (x < 0)
                x = 0;
            return new Color(x, 0, 0);
        }
        if (temp < 1700) {
            int x = (int) (255 * (temp - 1200) / 500);
            if (x < 0)
                x = 0;
            return new Color(255, x, 0);
        }
        if (temp < 2400) {
            int x = (int) (255 * (temp - 1700) / 700);
            if (x < 0)
                x = 0;
            return new Color(255, 255, x);
        }
        return Color.white;
    }

    public void draw(Graphics g) {
        double v1 = getNodeVoltage(0);
        double v2 = getNodeVoltage(1);
        setBbox(geom().getPoint1(), geom().getPoint2(), 4);
        adjustBbox(bulb.x - bulbR, bulb.y - bulbR,
                bulb.x + bulbR, bulb.y + bulbR);
        // adjustbbox
        draw2Leads(g);
        setPowerColor(g, true);
        g.setColor(getTempColor());
        g.fillOval(bulb.x - bulbR, bulb.y - bulbR, bulbR * 2, bulbR * 2);
        g.setColor(foregroundColor());
        drawThickCircle(g, bulb.x, bulb.y, bulbR);
        setVoltageColor(g, v1);
        drawThickLine(g, geom().getLead1(), filament[0]);
        setVoltageColor(g, v2);
        drawThickLine(g, geom().getLead2(), filament[1]);
        setVoltageColor(g, (v1 + v2) * .5);
        drawThickLine(g, filament[0], filament[1]);
        updateDotCount();
        if (circuitEditor().dragElm != this) {
            drawDots(g, geom().getPoint1(), geom().getLead1(), curcount);
            double dn = getDn();
            double cc = addCurCount(curcount, (dn - 16) / 2);
            drawDots(g, geom().getLead1(), filament[0], cc);
            cc = addCurCount(cc, filament_len);
            drawDots(g, filament[0], filament[1], cc);
            cc = addCurCount(cc, 16);
            drawDots(g, filament[1], geom().getLead2(), cc);
            cc = addCurCount(cc, filament_len);
            drawDots(g, geom().getLead2(), geom().getPoint2(), curcount);
        }
        drawPosts(g);
    }

    void calculateCurrent() {
        current = (getNodeVoltage(0) - getNodeVoltage(1)) / resistance;
        if (resistance == 0)
            current = 0;
        // sim.console("lampcc " + current + " " + resistance);
    }

    public void stamp() {
        simulator().stampNonLinear(getNode(0));
        simulator().stampNonLinear(getNode(1));
    }

    public boolean nonLinear() {
        return true;
    }

    /** The resistance at the present temperature. */
    private void updateResistance() {
        // based on http://www.intusoft.com/nlpdf/nl11.pdf
        double nom_r = nom_v * nom_v / nom_pow;
        // this formula doesn't work for values over 5390
        double tp = (temp > 5390) ? 5390 : temp;
        resistance = nom_r * (1.26104 -
                4.90662 * Math.sqrt(17.1839 / tp - 0.00318794) -
                7.8569 / (tp - 187.56));
    }

    // those of the last finished step
    private double startTemp, startResistance, startCurrent;

    @Override
    public void stepFailed() {
        temp = startTemp;
        resistance = startResistance;
        current = startCurrent;
    }

    public void startIteration() {
        startTemp = temp;
        startResistance = resistance;
        startCurrent = current;
        updateResistance();
        if (isDcAnalysis())
            return;
        double cap = 1.57e-4 * nom_pow;
        double capw = cap * warmTime / .4;
        double capc = cap * coolTime / .4;
        // System.out.println(nom_r + " " + (resistance/nom_r));
        CircuitSimulator simulator = simulator();
        temp += getPower() * simulator.timeStep / capw;
        double cr = 2600 / nom_pow;
        temp -= simulator.timeStep * (temp - roomTemp) / (capc * cr);
        // sim.console("lampsi " + temp + " " + capc + " " + nom_pow);
    }

    public void doStep() {
        simulator().stampResistor(getNode(0), getNode(1), resistance);
    }

    public void getInfo(String arr[]) {
        arr[0] = "lamp";
        getBasicInfo(arr);
        arr[3] = "R = " + getUnitText(resistance, Locale.ohmString);
        arr[4] = "P = " + getUnitText(getPower(), "W");
        arr[5] = "T = " + ((int) temp) + " K";
    }

    public EditInfo getEditInfo(int n) {
        // ohmString doesn't work here on linux
        if (n == 0)
            return new EditInfo("Nominal Power", nom_pow, 0, 0);
        if (n == 1)
            return new EditInfo("Nominal Voltage", nom_v, 0, 0);
        if (n == 2)
            return new EditInfo("Warmup Time (s)", warmTime, 0, 0);
        if (n == 3)
            return new EditInfo("Cooldown Time (s)", coolTime, 0, 0);
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value > 0)
            nom_pow = ei.value;
        if (n == 1 && ei.value > 0)
            nom_v = ei.value;
        if (n == 2 && ei.value > 0)
            warmTime = ei.value;
        if (n == 3 && ei.value > 0)
            coolTime = ei.value;
    }

    public double getScopeValue(int x) {
        return (x == Scope.VAL_R) ? resistance : super.getScopeValue(x);
    }

    public int getScopeUnits(int x) {
        return (x == Scope.VAL_R) ? Scope.UNITS_OHMS : super.getScopeUnits(x);
    }

    public boolean canShowValueInScope(int x) {
        return x == Scope.VAL_R;
    }

    @Override
    public String getJsonTypeName() {
        return "Lamp";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("nominal_power", getJsonUnitText(nom_pow, "W"));
        props.put("nominal_voltage", getJsonUnitText(nom_v, "V"));
        props.put("warmup_time", getJsonUnitText(warmTime, "s"));
        props.put("cooldown_time", getJsonUnitText(coolTime, "s"));
        return props;
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "a", "b" };
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> props) {
        super.applyJsonProperties(props);

        // Parse nominal power
        nom_pow = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                getJsonString(props, "nominal_power", "100 W"));

        // Parse nominal voltage
        nom_v = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                getJsonString(props, "nominal_voltage", "120 V"));

        // Parse warmup time
        warmTime = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                getJsonString(props, "warmup_time", "0.4 s"));

        // Parse cooldown time
        coolTime = com.lushprojects.circuitjs1.client.io.json.UnitParser.parse(
                getJsonString(props, "cooldown_time", "0.4 s"));
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        if (state == null) {
            state = new java.util.LinkedHashMap<>();
        }
        // Export lamp state (temperature and resistance)
        if (Double.isFinite(temp)) {
            state.put("temperature", temp);
        }
        if (Double.isFinite(resistance)) {
            state.put("resistance", resistance);
        }
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> stateMap) {
        super.applyJsonState(stateMap);
        if (stateMap != null) {
            temp = getJsonDouble(stateMap, "temperature", roomTemp);
            resistance = getJsonDouble(stateMap, "resistance", 0);
            if (resistance == 0) {
                updateResistance();
            }
        }
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.resistor(sheet.net(0), sheet.net(1), resistance);
        sheet.noteSimplified("its present resistance stays the same");
        return true;
    }
}
