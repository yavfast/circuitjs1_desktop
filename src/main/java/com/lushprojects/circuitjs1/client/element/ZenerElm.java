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

import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.DiodeModel;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;

// Zener code contributed by J. Mike Rollins
// http://www.camotruck.net/rollins/simulator.html
public class ZenerElm extends DiodeElm {
    static String lastZenerModelName = "default-zener";

    public ZenerElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        modelName = DiodeModel.hasModel(lastZenerModelName) ? lastZenerModelName : "default-zener";
        setup();
    }

    public ZenerElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        if ((f & FLAG_MODEL) == 0) {
            double zvoltage = parseDouble(st.nextToken());
            model = DiodeModel.getModelWithParameters(model.fwdrop, zvoltage);
            modelName = model.name;
        }
        setup();
    }

    @Override
    public String getIdPrefix() {
        return "Z";
    }

    int getDumpType() {
        return 'z';
    }

    final int hs = 8;
    Polygon poly;
    Point cathode[];
    Point wing[];

    public void setPoints() {
        super.setPoints();
        calcLeads(16);
        cathode = newPointArray(2);
        wing = newPointArray(2);
        Point pa[] = newPointArray(2);
        interpPoint2(geom().getLead1(), geom().getLead2(), pa[0], pa[1], 0, hs);
        interpPoint2(geom().getLead1(), geom().getLead2(), cathode[0], cathode[1], 1, hs);
        interpPoint(cathode[0], cathode[1], wing[0], -0.2, -hs);
        interpPoint(cathode[1], cathode[0], wing[1], -0.2, -hs);
        poly = createPolygon(pa[0], pa[1], geom().getLead2());
    }

    public void draw(Graphics g) {
        setBbox(geom().getPoint1(), geom().getPoint2(), hs);

        double v1 = getNodeVoltage(0);
        double v2 = getNodeVoltage(1);

        draw2Leads(g);

        // draw arrow thingy
        setPowerColor(g, true);
        setVoltageColor(g, v1);
        g.fillPolygon(poly);

        // draw thing arrow is pointing to
        setVoltageColor(g, v2);
        drawThickLine(g, cathode[0], cathode[1]);

        // draw wings on cathode
        drawThickLine(g, wing[0], cathode[0]);
        drawThickLine(g, wing[1], cathode[1]);

        doDots(g);
        drawPosts(g);
    }

    final double default_zvoltage = 5.6;

    public void getInfo(String arr[]) {
        super.getInfo(arr);
        arr[0] = "Zener diode";
        arr[5] = "Vz = " + getVoltageText(model.breakdownVoltage);
    }

    public int getShortcut() {
        return 'z';
    }

    void setLastModelName(String n) {
        lastZenerModelName = n;
    }

    @Override
    public String getJsonTypeName() {
        return "ZenerDiode";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("zener_voltage", getJsonUnitText(model.breakdownVoltage, "V"));
        return props;
    }

    // [SP_AGA_01_05] exported but not applied: the breakdown voltage comes from the diode model
    @Override
    public java.util.Set<String> getJsonReadOnlyProperties() {
        java.util.Set<String> keys = super.getJsonReadOnlyProperties();
        keys.add("zener_voltage");
        return keys;
    }

    // [SP_AGA_03_03] "Model names": the user's zener menu lists models with a breakdown voltage
    @Override
    public String getJsonModelCatalogue(String key) {
        return "model".equals(key) ? "zener" : super.getJsonModelCatalogue(key);
    }
}
