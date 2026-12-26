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
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

public class FuseElm extends CircuitElm {
    double resistance;
    double heat;
    double i2t;
    boolean blown;
    final int FLAG_IEC_SYMBOL = 1;
    final double blownResistance = 1e9;

    public FuseElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        // from
        // https://m.littelfuse.com/~/media/electronics/datasheets/fuses/littelfuse_fuse_218_datasheet.pdf.pdf
        i2t = 6.73;
        resistance = .0613;
    }

    public FuseElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        resistance = parseDouble(st.nextToken());
        i2t = parseDouble(st.nextToken());
        heat = parseDouble(st.nextToken());
        blown = parseBool(st.nextToken());
    }

    public String dump() {
        // "true"/"false" as in the original format (Boolean.parseBoolean readers); parseBool also takes 1/0
        return dumpValues(super.dump(), resistance, i2t, heat, String.valueOf(blown));
    }

    int getDumpType() {
        return 404;
    }

    boolean isIECSymbol() {
        return (flags & FLAG_IEC_SYMBOL) != 0;
    }

    public void reset() {
        super.reset();
        heat = 0;
        blown = false;
    }

    public void setPoints() {
        super.setPoints();
        int llen = isIECSymbol() ? 32 : 16;
        calcLeads(llen);
    }

    Color getTempColor(Graphics g) {
        Color c = getVoltageColor(g, getNodeVoltage(0));
        double temp = heat / i2t;
        if (temp < .3333) {
            double val = temp * 3;
            int x = (int) (255 * val);
            if (x < 0)
                x = 0;
            return new Color(x + (255 - x) * c.getRed() / 255, (255 - x) * c.getGreen() / 255,
                    (255 - x) * c.getBlue() / 255);
        }
        if (temp < .6667) {
            int x = (int) ((temp - .3333) * 3 * 255);
            if (x < 0)
                x = 0;
            return new Color(255, x, 0);
        }
        if (temp < 1) {
            int x = (int) ((temp - .6666) * 3 * 255);
            if (x < 0)
                x = 0;
            return new Color(255, 255, x);
        }
        return Color.white;
    }

    public void draw(Graphics g) {
        int segments = 16;
        int i;
        int hs = 6;
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);
        draw2Leads(g);

        // double segf = 1./segments;
        double len = distance(geom().getLead1(), geom().getLead2());
        g.save();
        g.setLineWidth(3.0);
        g.transform(((double) (geom().getLead2().x - geom().getLead1().x)) / len,
                ((double) (geom().getLead2().y - geom().getLead1().y)) / len,
                -((double) (geom().getLead2().y - geom().getLead1().y)) / len,
                ((double) (geom().getLead2().x - geom().getLead1().x)) / len, geom().getLead1().x, geom().getLead1().y);
        g.setStrokeStyle(getTempColor(g).getHexValue());
        if (!isIECSymbol()) {
            if (!blown) {
                g.beginPath();
                g.moveTo(0, 0);
                for (i = 0; i <= segments; i++)
                    g.lineTo(i * len / segments, hs * Math.sin(i * Math.PI * 2 / segments));
                g.stroke();
            }
        } else {
            if (!blown) {
                g.beginPath();
                g.moveTo(0, 0);
                g.lineTo(len, 0);
                g.stroke();
                g.strokeRect(0, -hs, len, 2.0 * hs);
            }
        }
        g.restore();
        doDots(g);
        drawPosts(g);
    }

    void calculateCurrent() {
        current = (getNodeVoltage(0) - getNodeVoltage(1)) / (blown ? blownResistance : resistance);
    }

    public void stamp() {
        CircuitSimulator simulator = simulator();
        simulator.stampNonLinear(getNode(0));
        simulator.stampNonLinear(getNode(1));
    }

    public boolean nonLinear() {
        return true;
    }

    // those of the last finished step
    private double startHeat, startCurrent;
    private boolean startBlown;

    @Override
    public void stepFailed() {
        heat = startHeat;
        blown = startBlown;
        current = startCurrent;
    }

    public void startIteration() {
        CircuitSimulator simulator = simulator();
        double i = getCurrent();
        startHeat = heat;
        startBlown = blown;
        startCurrent = i;
        if (isDcAnalysis())
            return;

        // accumulate heat
        heat += i * i * simulator.timeStep;

        // dissipate heat. we assume the fuse can dissipate its entire i2t in 3 seconds
        heat -= simulator.timeStep * i2t / 3;

        if (heat < 0)
            heat = 0;
        if (heat > i2t)
            blown = true;
    }

    public void doStep() {
        simulator().stampResistor(getNode(0), getNode(1), blown ? blownResistance : resistance);
    }

    public void getInfo(String arr[]) {
        arr[0] = blown ? "fuse (blown)" : "fuse";
        getBasicInfo(arr);
        arr[3] = "R = " + getUnitText(resistance, Locale.ohmString);
        arr[4] = "I2t = " + i2t;
        if (!blown)
            arr[5] = ((int) (heat * 100 / i2t)) + "% " + Locale.LS("melted");
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("I2t", i2t, 0, 0);
        if (n == 1)
            return new EditInfo("Resistance", resistance, 0, 0);
        if (n == 2)
            return EditInfo.createCheckbox("IEC Symbol", isIECSymbol());
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value > 0)
            i2t = ei.value;
        if (n == 1 && ei.value > 0)
            resistance = ei.value;
        if (n == 2) {
            flags = ei.changeFlag(flags, FLAG_IEC_SYMBOL);
            setPoints();
        }
    }

    @Override
    public String getJsonTypeName() {
        return "Fuse";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("resistance", getJsonUnitText(resistance, "Ohm"));
        props.put("i2t", i2t);
        if (blown) {
            props.put("blown", true);
        }
        return props;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("blown", false);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // Same validation as setEditValue: only positive values are accepted.
        double v = getJsonDouble(properties, "resistance", resistance);
        if (v > 0)
            resistance = v;
        v = getJsonDouble(properties, "i2t", i2t);
        if (v > 0)
            i2t = v;
        // "blown" is only exported when true; absent means intact.
        blown = getJsonBoolean(properties, "blown", blown);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "a", "b" };
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        state.put("heat", heat);
        state.put("blown", blown);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        if (state.containsKey("heat"))
            heat = ((Number) state.get("heat")).doubleValue();
        if (state.containsKey("blown"))
            blown = (Boolean) state.get("blown");
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        sheet.resistor(sheet.net(0), sheet.net(1), blown ? blownResistance : resistance);
        sheet.noteSimplified("its present resistance stays the same");
        return true;
    }
}
