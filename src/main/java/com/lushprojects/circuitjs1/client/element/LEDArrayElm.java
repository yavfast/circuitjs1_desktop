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

import com.lushprojects.circuitjs1.client.Color;
import com.lushprojects.circuitjs1.client.Diode;
import com.lushprojects.circuitjs1.client.DiodeModel;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;

public class LEDArrayElm extends ChipElm {
    public LEDArrayElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    public LEDArrayElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                       StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        try {
            sizeX = Integer.parseInt(st.nextToken());
            sizeY = Integer.parseInt(st.nextToken());
        } catch (Exception e) {
        }
        allocNodes();
        setupPins();
        setPoints();
    }

    public String dump() {
        return dumpValues(super.dump(), sizeX, sizeY);
    }

    String getChipName() {
        return "LED array";
    }

    void setupPins() {
        if (sizeX == 0 || sizeY == 0) {
            sizeX = sizeY = 8;
            allocNodes();
        }
        pins = new Pin[sizeX + sizeY];
        int i;
        for (i = 0; i != sizeX; i++)
            pins[i] = new Pin(i, SIDE_S, "");
        for (i = 0; i != sizeY; i++)
            pins[i + sizeX] = new Pin(i, SIDE_W, "");
        brightness = new double[sizeX * sizeY];
        // of another grid until the next stamp()
        diodes = null;
        currents = peakCurrents = null;
    }

    Diode diodes[];
    double currents[];
    /** The largest current of each LED since the last frame: a scanned array lights its rows in turn. */
    private double peakCurrents[];
    /** What each LED shows, 0 to 255; fades with the simulated time. */
    double brightness[];
    private double lastDrawTime;
    /** Persistence of vision, seconds of simulated time. */
    private static final double FADE_TIME = .03;

    public void stamp() {
        super.stamp();

        // create grid of diodes
        diodes = new Diode[sizeX * sizeY];
        int i;
        DiodeModel model = DiodeModel.getModelWithName("default-led");
        for (i = 0; i != diodes.length; i++) {
            diodes[i] = new Diode(simulator());
            diodes[i].setup(model);
            diodes[i].stamp(getNode(sizeX + (i / sizeX)), getNode(i % sizeX));
        }
        currents = new double[diodes.length];
        if (peakCurrents == null || peakCurrents.length != diodes.length)
            peakCurrents = new double[diodes.length];
    }

    public void reset() {
        super.reset();
        brightness = new double[sizeX * sizeY];
        if (currents != null)
            currents = new double[currents.length];
        if (peakCurrents != null)
            peakCurrents = new double[peakCurrents.length];
        lastDrawTime = 0;
    }

    public void doStep() {
        super.doStep();

        int ix, iy, i = 0;
        for (iy = 0; iy != sizeY; iy++)
            for (ix = 0; ix != sizeX; ix++, i++)
                diodes[i].doStep(getNodeVoltage(sizeX + iy) - getNodeVoltage(ix));
    }

    public boolean nonLinear() {
        return true;
    }

    @Override
    boolean isDigitalChip() {
        return false;
    }

    public void draw(Graphics g) {
        drawChip(g);
        double elapsed = simulator().t - lastDrawTime;
        lastDrawTime = simulator().t;
        double fade = elapsed > 0 ? Math.exp(-elapsed / FADE_TIME) : 1;
        int ix, iy;
        for (ix = 0; ix != sizeX; ix++)
            for (iy = 0; iy != sizeY; iy++) {
                int i = ix + iy * sizeX;
                setColor(g, i, fade);
                if (isFlippedXY())
                    g.fillOval(pins[iy + sizeX].post.x - cspc / 2, pins[ix].post.y - cspc / 2, cspc, cspc);
                else
                    g.fillOval(pins[ix].post.x - cspc / 2, pins[iy + sizeX].post.y - cspc / 2, cspc, cspc);
            }
    }

    void calculateCurrent() {
        // calculate diode currents
        int ix, iy, i = 0;
        for (ix = 0; ix != sizeX; ix++)
            pins[ix].current = 0;

        // avoid exception if this is called before stamp()
        if (diodes == null)
            return;

        for (iy = 0; iy != sizeY; iy++) {
            double cur = 0;
            for (ix = 0; ix != sizeX; ix++, i++) {
                currents[i] = diodes[i].calculateCurrent(getNodeVoltage(sizeX + iy) - getNodeVoltage(ix));
                cur += currents[i];
                pins[ix].current += currents[i];
            }
            pins[iy + sizeX].current = -cur;
        }
    }

    public void stepFinished() {
        if (currents == null)
            return;
        // stop for huge currents that make simulator act weird
        for (int i = 0; i != currents.length; i++) {
            double c = currents[i];
            if (!Double.isFinite(c) || Math.abs(c) > 1e12) {
                simulator().converged = false;
                if (!Double.isFinite(c))
                    currents[i] = 0;
                else
                    currents[i] = (c < 0) ? -1e12 : 1e12;
            }
            peakCurrents[i] = Math.max(peakCurrents[i], currents[i]);
        }
    }

    private void setColor(Graphics g, int p, double fade) {
        // 10mA current = max brightness
        if (currents == null || peakCurrents == null) {
            g.setColor(new Color(20, 0, 0));
            return;
        }
        double w = peakCurrents[p] / .01;
        peakCurrents[p] = Math.max(0, currents[p]);
        if (w > 0)
            w = 255 * (1 + .2 * Math.log(w));
        if (w > 255)
            w = 255;
        if (w < 20)
            w = 20;

        // when diode turns off, made it fade gradually to simulate persistence of vision
        w = Math.max(w, brightness[p] * fade);
        brightness[p] = w;

        Color cc = new Color((int) w, 0, 0);
        g.setColor(cc);
    }

    public int getPostCount() {
        return sizeX + sizeY;
    }

    public int getVoltageSourceCount() {
        return 0;
    }

    int getDumpType() {
        return 405;
    }

    // this is true but it causes strange behavior with unconnected pins so we don't do it
//	boolean getConnection(int n1, int n2) { return true; }

    public EditInfo getChipEditInfo(int n) {
        if (n == 0)
            return new EditInfo("Grid Width", sizeX).setDimensionless();
        if (n == 1)
            return new EditInfo("Grid Height", sizeY).setDimensionless();
        return null;
    }

    public void setChipEditValue(int n, EditInfo ei) {
        if (n == 0 && ei.value >= 2 && ei.value <= 16) {
            sizeX = (int) ei.value;
            allocNodes();
            setupPins();
            setPoints();
            return;
        }
        if (n == 1 && ei.value >= 2 && ei.value <= 16) {
            sizeY = (int) ei.value;
            allocNodes();
            setupPins();
            setPoints();
            return;
        }
    }

    // default getInfo doesn't work because the pins are unlabeled
    public void getInfo(String arr[]) {
        arr[0] = getChipName();
        return;
    }

    @Override
    public String getJsonTypeName() {
        return "LEDArray";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("grid_width", sizeX);
        props.put("grid_height", sizeY);
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        // same range as setChipEditValue
        int w = getJsonInt(properties, "grid_width", sizeX);
        if (w >= 2 && w <= 16)
            sizeX = w;
        int h = getJsonInt(properties, "grid_height", sizeY);
        if (h >= 2 && h <= 16)
            sizeY = h;
        allocNodes();
        setupPins();
    }

    /** The diodes between the rows and the columns. */
    @Override
    public boolean passesDirectCurrent(int a, int b) {
        return true;
    }
}
