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

import com.lushprojects.circuitjs1.client.DiodeModel;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.Diode;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.Polygon;
import com.lushprojects.circuitjs1.client.StringTokenizer;

/**
 * [SP_EOA_02_10] A Norton amplifier, such as an LM3900: it compares the currents of its inputs. Each input is a diode
 * to ground and the two are alike, so an op-amp that compares their voltages compares their currents.
 */
public class NortonAmpElm extends OpAmpElm {
    private final Diode[] diodes = { new Diode(simulator()), new Diode(simulator()) };
    private final double[] inputCurrents = new double[2];
    private final double[] inputCurcounts = new double[2];
    private Polygon sourceArrow;

    public NortonAmpElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        setupDiodes();
    }

    public NortonAmpElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        setupDiodes();
    }

    @Override
    double getDefaultMaxOut() {
        return 12;
    }

    @Override
    double getDefaultMinOut() {
        return 0;
    }

    private void setupDiodes() {
        for (Diode diode : diodes)
            diode.setupForDefaultModel();
    }

    @Override
    public void setCircuitDocument(CircuitDocument circuitDocument) {
        super.setCircuitDocument(circuitDocument);
        for (Diode diode : diodes)
            diode.setSimulator(circuitDocument.simulator);
    }

    @Override
    int getDumpType() {
        return 442;
    }

    @Override
    public int getShortcut() {
        return 0;
    }

    @Override
    public void reset() {
        super.reset();
        for (int i = 0; i != 2; i++) {
            diodes[i].reset();
            inputCurrents[i] = inputCurcounts[i] = 0;
        }
    }

    @Override
    public void stamp() {
        super.stamp();
        for (int i = 0; i != 2; i++)
            diodes[i].stamp(getNode(i), 0);
    }

    @Override
    public void doStep() {
        for (int i = 0; i != 2; i++)
            diodes[i].doStep(getNodeVoltage(i));
        super.doStep();
    }

    @Override
    void calculateCurrent() {
        for (int i = 0; i != 2; i++)
            inputCurrents[i] = diodes[i].calculateCurrent(getNodeVoltage(i));
    }

    @Override
    public double getCurrentIntoNode(int n) {
        return n < 2 ? -inputCurrents[n] : super.getCurrentIntoNode(n);
    }

    @Override
    public double getPower() {
        return super.getPower() + getNodeVoltage(0) * inputCurrents[0] + getNodeVoltage(1) * inputCurrents[1];
    }

    @Override
    public boolean hasGroundConnection(int n1) {
        return true;
    }

    @Override
    public void setPoints() {
        super.setPoints();
        // the arrow of the current source points at the inverting input
        Point tip = new Point();
        Point[] base = newPointArray(2);
        interpPoint(in1p[1], in2p[1], tip, .4);
        interpPoint2(in1p[1], in2p[1], base[0], base[1], .6, opheight * .3);
        sourceArrow = createPolygon(tip, base[0], base[1]);
    }

    @Override
    public void draw(Graphics g) {
        super.draw(g);
        g.setColor(needsHighlight() ? selectColor() : elementColor());
        Point center = geom().getLead1();
        drawThickCircle(g, center.x, center.y, opheight / 2);
        g.fillPolygon(sourceArrow);
        for (int i = 0; i != 2; i++) {
            Point[] lead = i == 0 ? in1p : in2p;
            inputCurcounts[i] = updateDotCount(inputCurrents[i], inputCurcounts[i]);
            drawDots(g, lead[0], lead[1], inputCurcounts[i]);
        }
    }

    @Override
    public void getInfo(String arr[]) {
        super.getInfo(arr);
        arr[0] = "Norton amplifier";
        arr[1] = "I+ = " + getCurrentText(inputCurrents[1]);
        arr[2] = "I- = " + getCurrentText(inputCurrents[0]);
    }

    @Override
    public String getJsonTypeName() {
        return "NortonAmp";
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        super.writeSpice(sheet);
        for (int i = 0; i != 2; i++) {
            sheet.diode(sheet.net(i), "0", DiodeElm.getSpiceModel(DiodeModel.getDefaultModel(), null));
        }
        return true;
    }
}
