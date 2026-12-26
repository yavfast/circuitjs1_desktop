/*    
    Copyright (C) Paul Falstad
    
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

/** [SP_ESRC_02_06] Controlled current source: the expression flows from post 0 to post 1 inside it. */
public class ControlledCurrentElm extends ControlledSourceElm {
    private boolean broken;
    private Point shaft1, shaft2;
    private Polygon arrow;

    public ControlledCurrentElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy, ".001*v(in)");
    }

    public ControlledCurrentElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    @Override
    int getDumpType() {
        return 432;
    }

    @Override
    public String getIdPrefix() {
        return "CI";
    }

    @Override
    String getOutputName() {
        return "Output Current";
    }

    /** The validation tells whether the current has a path. */
    public void setBroken(boolean b) {
        broken = b;
    }

    public boolean isBroken() {
        return broken;
    }

    @Override
    public void stamp() {
        if (broken) {
            // no current path; stamping a current source would cause a matrix error
            simulator().stampResistor(getNode(0), getNode(1), 1e8);
            current = 0;
            return;
        }
        simulator().stampNonLinear(getNode(0));
        simulator().stampNonLinear(getNode(1));
    }

    @Override
    public void doStep() {
        if (broken)
            return;
        current = function.solve(simulator(), 1e-9, false);
        simulator().stampCurrentSource(getNode(0), getNode(1), function.getOffset());
    }

    @Override
    public void stampVoltageSlope(int plus, int minus, double slope) {
        simulator().stampVCCurrentSource(getNode(0), getNode(1), plus, minus, slope);
    }

    @Override
    public void stampCurrentSlope(int source, double slope) {
        simulator().stampCCCS(getNode(0), getNode(1), source, slope);
    }

    @Override
    public void stepFinished() {
        function.stepFinished(current);
    }

    @Override
    public void setPoints() {
        super.setPoints();
        Point lead1 = geom().getLead1();
        Point lead2 = geom().getLead2();
        shaft1 = interpPoint(lead1, lead2, .3);
        shaft2 = interpPoint(lead1, lead2, .6);
        arrow = calcArrow(interpPoint(lead1, lead2, .5), interpPoint(lead1, lead2, .75), 7, 6);
    }

    @Override
    void drawSign(Graphics g) {
        drawThickLine(g, shaft1, shaft2);
        g.fillPolygon(arrow);
    }

    @Override
    public void getInfo(String[] arr) {
        arr[0] = "controlled current source";
        super.getInfo(arr);
    }

    @Override
    public String getJsonTypeName() {
        return "ControlledCurrentSource";
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "in", "out" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        if (broken) {
            // without a path for the current the simulator puts a resistor in its place
            sheet.resistor(sheet.net(0), sheet.net(1), 1e8);
            return true;
        }
        String function = this.function.toSpice(sheet, new String[0]);
        if (function == null) {
            return false;
        }
        sheet.line(sheet.name("B"), sheet.net(0), sheet.net(1), "I=" + function);
        return true;
    }
}
