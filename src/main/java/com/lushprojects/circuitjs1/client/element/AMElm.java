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

// contributed by Edward Calver

import com.lushprojects.circuitjs1.client.Font;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.element.waveform.Waveform;

public class AMElm extends CircuitElm {
    static final int FLAG_COS = 2;
    double carrierfreq, signalfreq, maxVoltage, carrierTimeZero, signalTimeZero;
    private final Point lead1 = new Point();

    public AMElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        maxVoltage = 5;
        carrierfreq = 1000;
        signalfreq = 40;
        reset();
    }

    public AMElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                 StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        carrierfreq = parseDouble(st.nextToken());
        signalfreq = parseDouble(st.nextToken());
        maxVoltage = parseDouble(st.nextToken());
        if ((flags & FLAG_COS) != 0) {
            flags &= ~FLAG_COS;
        }
        reset();
    }

    int getDumpType() {
        return 200;
    }

    public String dump() {
        return dumpValues(super.dump(), carrierfreq, signalfreq, maxVoltage);
    }

    @Override
    public double getHighestFrequency() {
        return Math.abs(carrierfreq);
    }
    /*void setCurrent(double c) {
      current = c;
      System.out.print("v current set to " + c + "\n");
      }*/

    public void reset() {
        carrierTimeZero = signalTimeZero = 0;
        curcount = 0;
    }

    @Override
    public double[] getUnsavedState() {
        return new double[] { carrierTimeZero, signalTimeZero };
    }

    @Override
    public void setUnsavedState(double[] values) {
        carrierTimeZero = values[0];
        signalTimeZero = values[1];
    }

    public int getPostCount() {
        return 1;
    }

    public void stamp() {
        simulator().stampVoltageSource(0, getNode(0), voltSource);
    }

    public void doStep() {
        simulator().updateVoltageSource(0, getNode(0), voltSource, getVoltage());
    }

    double getVoltage() {
        double signal = 2 * PI * (simulator().t - signalTimeZero) * signalfreq;
        double carrier = 2 * PI * (simulator().t - carrierTimeZero) * carrierfreq;
        return ((Math.sin(signal) + 1) / 2) * Math.sin(carrier) * maxVoltage;
    }

    final int circleSize = 17;

    /** [SP_AGA_03_13] the source's name, centred on its circle */
    @Override
    public void layoutTexts(TextLayout out, boolean highlighted) {
        layoutCentered(out, "AM", getX2(), getY2(), true, new Font("SansSerif", 0, 12), 0);
    }

    public void draw(Graphics g) {
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        setBbox(point1, point2, circleSize);
        setVoltageColor(g, getNodeVoltage(0));
        drawThickLine(g, point1, lead1);

        g.setColor(needsHighlight() ? selectColor() : foregroundColor());
        setPowerColor(g, false);
        paintTexts(g).paint(0);
        drawWaveform(g, point2);
        drawPosts(g);
        curcount = updateDotCount(-current, curcount);
        if (circuitEditor().dragElm != this)
            drawDots(g, point1, lead1, curcount);
    }

    void drawWaveform(Graphics g, Point center) {
        g.setColor(needsHighlight() ? selectColor() : neutralColor());
        setPowerColor(g, false);
        int xc = center.x;
        int yc = center.y;
        drawThickCircle(g, xc, yc, circleSize);
        adjustBbox(xc - circleSize, yc - circleSize,
                xc + circleSize, yc + circleSize);
    }


    public void setPoints() {
        super.setPoints();
        ElmGeometry geom = geom();
        Point point1 = geom.getPoint1();
        Point point2 = geom.getPoint2();
        double dn = getDn();
        interpPoint(point1, point2, lead1, leadFraction(circleSize, dn));
    }

    double getVoltageDiff() {
        return getNodeVoltage(0);
    }

    @Override
    public boolean isIdealOutput(int n) {
        return true;
    }

    public boolean hasGroundConnection(int n1) {
        return true;
    }

    public int getVoltageSourceCount() {
        return 1;
    }

    public double getPower() {
        return -getVoltageDiff() * current;
    }

    public void getInfo(String arr[]) {

        arr[0] = "AM Source";
        arr[1] = "I = " + getCurrentText(getCurrent());
        arr[2] = "V = " +
                getVoltageText(getVoltageDiff());
        arr[3] = "cf = " + getUnitText(carrierfreq, "Hz");
        arr[4] = "sf = " + getUnitText(signalfreq, "Hz");
        arr[5] = "Vmax = " + getVoltageText(maxVoltage);
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Max Voltage", maxVoltage, -20, 20);
        if (n == 1)
            return new EditInfo("Carrier Frequency (Hz)", carrierfreq, 4, 500);
        if (n == 2)
            return new EditInfo("Signal Frequency (Hz)", signalfreq, 4, 500);

        return null;
    }

    /** Both waves go on from their phase ([SP_WFM_03_04]). */
    private void setCarrierFrequency(double f) {
        carrierTimeZero = Waveform.continuedTimeZero(this, carrierTimeZero, carrierfreq, f);
        carrierfreq = f;
    }

    private void setSignalFrequency(double f) {
        signalTimeZero = Waveform.continuedTimeZero(this, signalTimeZero, signalfreq, f);
        signalfreq = f;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 0)
            maxVoltage = ei.value;
        if (n == 1)
            setCarrierFrequency(ei.value);
        if (n == 2)
            setSignalFrequency(ei.value);
    }

    @Override
    public String getJsonTypeName() {
        return "AMSource";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("carrier_frequency", getJsonUnitText(carrierfreq, "Hz"));
        props.put("signal_frequency", getJsonUnitText(signalfreq, "Hz"));
        props.put("max_voltage", getJsonUnitText(maxVoltage, "V"));
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        setCarrierFrequency(getJsonDouble(properties, "carrier_frequency", carrierfreq));
        setSignalFrequency(getJsonDouble(properties, "signal_frequency", signalfreq));
        maxVoltage = getJsonDouble(properties, "max_voltage", maxVoltage);
    }

    @Override
    public String[] getJsonPinNames() {
        return new String[] { "output" };
    }
}
