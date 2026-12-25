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
import com.lushprojects.circuitjs1.client.CustomLogicModel;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.List;

/**
 * [SP_ESRC_02_06] A controlled source with two terminals, drawn as a diamond. It has no input pins:
 * its expression reads the circuit by name.
 */
public abstract class ControlledSourceElm extends CircuitElm implements SourceFunction.Owner {
    static final int DIAMOND_SIZE = 18;

    final SourceFunction function = new SourceFunction(this);
    private Point side1, side2;

    ControlledSourceElm(CircuitDocument circuitDocument, int xx, int yy, String expression) {
        super(circuitDocument, xx, yy);
        function.setExpression(expression, false);
    }

    ControlledSourceElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f, StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        function.setExpression(CustomLogicModel.unescape(st.nextToken()), false);
        function.readState(st);
    }

    /** What the expression gives, in the edit dialog and in the info box. */
    abstract String getOutputName();

    @Override
    public String dump() {
        return function.dumpState(dumpValues(super.dump(), CustomLogicModel.escape(function.getExpression())));
    }

    @Override
    public boolean nonLinear() {
        return true;
    }

    @Override
    public double getPinInput(int n) {
        return 0;
    }

    @Override
    public boolean hasCurrentPins() {
        return false;
    }

    @Override
    public void stampPinSlope(int n, double slope) {
    }

    @Override
    public void setParentList(ArrayList<CircuitElm> elmList) {
        function.resolve(elmList);
    }

    @Override
    public String getUnknownReference(List<CircuitElm> siblings) {
        return function.findUnknown(siblings);
    }

    @Override
    public boolean readsVoltage(String name) {
        return function.readsVoltage(name);
    }

    @Override
    public void reset() {
        super.reset();
        function.reset();
    }

    @Override
    public void setPoints() {
        super.setPoints();
        calcLeads(DIAMOND_SIZE * 2);
        side1 = interpPoint(geom().getPoint1(), geom().getPoint2(), .5, DIAMOND_SIZE);
        side2 = interpPoint(geom().getPoint1(), geom().getPoint2(), .5, -DIAMOND_SIZE);
    }

    @Override
    public void draw(Graphics g) {
        draw2Leads(g);
        g.setColor(needsHighlight() ? selectColor() : elementColor());
        setPowerColor(g, false);
        Point lead1 = geom().getLead1();
        Point lead2 = geom().getLead2();
        drawThickLine(g, lead1, side1);
        drawThickLine(g, side1, lead2);
        drawThickLine(g, lead2, side2);
        drawThickLine(g, side2, lead1);
        drawSign(g);
        setBbox(geom().getPoint1(), geom().getPoint2(), DIAMOND_SIZE);
        // the dots stay out of the diamond: they would hide its sign
        curcount = updateDotCount(current, curcount);
        drawDots(g, geom().getPoint1(), lead1, curcount);
        drawDots(g, geom().getPoint2(), lead2, -curcount);
        drawPosts(g);
    }

    /** Draws what is inside the diamond. */
    abstract void drawSign(Graphics g);

    @Override
    double getVoltageDiff() {
        return getNodeVoltage(1) - getNodeVoltage(0);
    }

    @Override
    public double getPower() {
        return -getVoltageDiff() * current;
    }

    @Override
    public void getInfo(String[] arr) {
        arr[1] = Locale.LS(getOutputName()) + " = " + function.getExpression();
        arr[2] = "V = " + getVoltageText(getVoltageDiff());
        arr[3] = "I = " + getCurrentText(getCurrent());
        arr[4] = "P = " + getUnitText(getPower(), "W");
        function.addUnknownInfo(arr, 5);
    }

    @Override
    public EditInfo getEditInfo(int n) {
        return n == 0 ? function.createEditInfo(getOutputName()) : null;
    }

    @Override
    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            function.setExpression(ei.textf.getText(), true);
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("expression", function.getExpression());
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        function.setExpression(getJsonString(properties, "expression", function.getExpression()), false);
    }

    @Override
    public java.util.Map<String, Object> getJsonState() {
        java.util.Map<String, Object> state = super.getJsonState();
        function.addJsonState(state);
        return state;
    }

    @Override
    public void applyJsonState(java.util.Map<String, Object> state) {
        super.applyJsonState(state);
        function.applyJsonState(state);
    }
}
