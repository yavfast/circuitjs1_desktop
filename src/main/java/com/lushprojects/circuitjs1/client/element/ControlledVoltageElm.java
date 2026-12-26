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
import com.lushprojects.circuitjs1.client.CircuitSimulator;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;

/** [SP_ESRC_02_06] Controlled voltage source: post 1 is the expression above post 0. */
public class ControlledVoltageElm extends ControlledSourceElm {
    public ControlledVoltageElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy, "v(in)");
    }

    public ControlledVoltageElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
            StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
    }

    @Override
    int getDumpType() {
        return 431;
    }

    @Override
    public String getIdPrefix() {
        return "CV";
    }

    @Override
    String getOutputName() {
        return "Output Voltage";
    }

    @Override
    public int getVoltageSourceCount() {
        return 1;
    }

    // the matrix row of the voltage source
    private int getSourceRow(CircuitSimulator simulator) {
        return simulator.nodeList.size() + voltSource;
    }

    @Override
    public void stamp() {
        simulator().stampNonLinear(getSourceRow(simulator()));
        simulator().stampVoltageSource(getNode(0), getNode(1), voltSource);
    }

    @Override
    public void doStep() {
        function.solve(simulator(), 1e-6, false);
        simulator().stampRightSide(getSourceRow(simulator()), function.getOffset());
    }

    @Override
    public void stampVoltageSlope(int plus, int minus, double slope) {
        simulator().stampMatrix(getSourceRow(simulator()), plus, -slope);
        simulator().stampMatrix(getSourceRow(simulator()), minus, slope);
    }

    @Override
    public void stampCurrentSlope(int source, double slope) {
        simulator().stampMatrix(getSourceRow(simulator()), simulator().nodeList.size() + source, -slope);
    }

    @Override
    public void stepFinished() {
        function.stepFinished(getVoltageDiff());
    }

    // halfway to each tip the diamond is wide enough for the sign
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        Point minus = interpPoint(geom().getLead1(), geom().getLead2(), .3);
        Point plus = interpPoint(geom().getLead1(), geom().getLead2(), .7);
        layoutCentered(out, "\u2212", minus.x, minus.y, true, unitsFont(), 0);
        layoutCentered(out, "+", plus.x, plus.y, true, unitsFont(), 0);
    }

    @Override
    void drawSign(Graphics g) {
        paintTexts(g).paint(0);
    }

    @Override
    public void getInfo(String[] arr) {
        arr[0] = "controlled voltage source";
        super.getInfo(arr);
    }

    @Override
    public String getJsonTypeName() {
        return "ControlledVoltageSource";
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "minus", "plus" };
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        String function = this.function.toSpice(sheet, new String[0]);
        if (function == null) {
            return false;
        }
        sheet.line(sheet.name("B"), sheet.net(1), sheet.net(0), "V=" + function);
        return true;
    }
}
