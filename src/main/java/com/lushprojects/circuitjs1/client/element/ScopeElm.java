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
import com.lushprojects.circuitjs1.client.Rectangle;
import com.lushprojects.circuitjs1.client.Scope;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.io.json.JsonScopeCodec;

public class ScopeElm extends CircuitElm {

    public Scope elmScope;
    /**
     * The stack-position field of the 403 line. An embedded scope is not stacked: its position is
     * -1 while it lives in the circuit (the docked scopes compare positions with it, and draw()
     * forces -1), so the field read from the file is kept here and written back unchanged —
     * otherwise the line's export depended on whether the scope had been drawn yet.
     */
    private int dumpPosition = -1;
    /** The settings of a 403 line until {@link #readScope}. */
    private String scopeText;

    public ScopeElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
        noDiagonal = false;
        // use ElmGeometry to set default size so derived geometry stays consistent
        geom().setEndpoints(xx, yy, xx + 128, yy + 64);
        elmScope = newElmScope();
        elmScope.position = -1;
        setPoints();
    }

    @Override
    public void setCircuitDocument(com.lushprojects.circuitjs1.client.CircuitDocument doc) {
        super.setCircuitDocument(doc);
        if (elmScope != null) {
            elmScope.setCircuitDocument(doc);
            elmScope.resetGraph();
        }
    }

    public void setScopeElm(CircuitElm e) {
        elmScope.setElm(e);
        elmScope.resetGraph();
    }

    public ScopeElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                    StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f);
        noDiagonal = false;
        scopeText = st.nextToken();
        elmScope = newElmScope();
        elmScope.position = -1;
        setPoints();
    }

    /**
     * Reads the settings of the 403 line. They name elements by number, and an element can stand after
     * the scope, so the importer calls this when it has made all of them. Settings that cannot be read
     * leave the scope without a target: the element stays, as the numbers of the ones after it count on
     * it, and saves no line.
     */
    public void readScope() {
        StringTokenizer st = new StringTokenizer(scopeText, "_");
        scopeText = null;
        try {
            elmScope.undump(st);
        } catch (RuntimeException e) {
            elmScope = newElmScope();
            throw e;
        } finally {
            dumpPosition = elmScope.position;
            elmScope.position = -1;
            setPoints();
            elmScope.resetGraph();
        }
    }

    /**
     * The embedded scope belongs to this element's document: its plots read that document's
     * simulator (a plot's first reset takes the simulation time from it) and the undump resolves
     * the plotted element indices in it. A scope without a document fell back to the active tab
     * for the indices and threw on its first plot, so every 403 line failed to load.
     */
    private Scope newElmScope() {
        return new Scope(cirSim(), circuitDocument);
    }

    public void setScopeRect() {
        int i1 = cirSim().renderer.transformX(Math.min(getX(), getX2()));
        int i2 = cirSim().renderer.transformX(Math.max(getX(), getX2()));
        int j1 = cirSim().renderer.transformY(Math.min(getY(), getY2()));
        int j2 = cirSim().renderer.transformY(Math.max(getY(), getY2()));
        Rectangle r = new Rectangle(i1, j1, i2 - i1, j2 - j1);
        if (!r.equals(elmScope.rect))
            elmScope.setRect(r);
    }

    public void setPoints() {
        super.setPoints();
        setScopeRect();
    }

    public void setElmScope(Scope s) {
        elmScope = s;
        // an undocked scope leaves the stack
        elmScope.position = -1;
        dumpPosition = -1;
    }


    public void stepScope() {
        elmScope.timeStep();
    }

    public void reset() {
        super.reset();
        elmScope.resetGraph(true);
    }

    public void clearElmScope() {
        elmScope = null;
    }

    public boolean canViewInScope() {
        return false;
    }

    int getDumpType() {
        return 403;
    }

    @Override
    public boolean hasDumpLine() {
        // elmScope is null once the scope has been docked (the element is deleted right after)
        return elmScope != null && elmScope.hasDumpTarget();
    }

    public String dump() {
        String dumpStr = super.dump();
        int position = elmScope.position;
        elmScope.position = dumpPosition;
        String elmDump;
        try {
            elmDump = elmScope.dump();
        } finally {
            elmScope.position = position;
        }
        if (elmDump == null)
            return null;
        String sStr = elmDump.replace(' ', '_');
        sStr = sStr.replaceFirst("o_", ""); // remove unused prefix for embedded Scope
        return dumpStr + " " + sStr;
    }

    public void draw(Graphics g) {
        g.setColor(needsHighlight() ? selectColor() : foregroundColor());
        g.save();
        // setTransform() doesn't work in version of canvas2svg we are using
        g.scale(1 / cirSim().renderer.transform[0], 1 / cirSim().renderer.transform[3]);
        g.translate(-cirSim().renderer.transform[4], -cirSim().renderer.transform[5]);
        //g.scale(CirSim.devicePixelRatio(), CirSim.devicePixelRatio());

        setScopeRect();
        elmScope.position = -1;
        elmScope.draw(g);
        g.restore();
        ElmGeometry geom = geom();
        setBbox(geom.getPoint1(), geom.getPoint2(), 0);
        drawPosts(g);

    }

    public int getPostCount() {
        return 0;
    }

    public int getNumHandles() {
        return 2;
    }

    public void selectScope(int mx, int my) {
        elmScope.selectScope(mx, my);
    }

    @Override
    public String getJsonTypeName() { return "Scope"; }

    /**
     * [SP_AGA_03_12] JSON 2.2: the embedded scope's settings, in the form of a {@code scopes}
     * section entry ({@link JsonScopeCodec}; element references are element IDs, {@code position}
     * is the stack-position field of the 403 line). Written only while the scope has a target
     * (as the 403 line is).
     */
    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        java.util.Map<String, Object> scope = jsonScope(CircuitElm::getElementId);
        if (scope != null) {
            props.put("scope", scope);
        }
        return props;
    }

    /**
     * The {@code scope} property with element references written by {@code idOf} (the JSON
     * exporter passes its own key lookup, which keeps repeated IDs apart).
     *
     * @return the settings, or null while the scope has no target
     */
    public java.util.Map<String, Object> jsonScope(java.util.function.Function<CircuitElm, String> idOf) {
        if (elmScope == null || !elmScope.hasDumpTarget()) {
            return null;
        }
        return JsonScopeCodec.toMap(elmScope, dumpPosition, idOf);
    }

    /**
     * Applies a {@code scope} property. Its element references can only be resolved once every
     * element of the content exists, so the JSON importer calls this after creating them all; the
     * key is not read by {@link #applyJsonProperties} (an agent {@code set} re-applies the current
     * properties and must not touch the scope). A scope whose {@code element} names no element of
     * the content, or whose parts of a subcircuit are not there, keeps no target (its element saves no line).
     *
     * @param resolve the element of a JSON key of the content, or null
     */
    public void applyJsonScope(java.util.Map<String, Object> json, java.util.function.Function<String, CircuitElm> resolve) {
        if (json == null || elmScope == null) {
            return;
        }
        Object key = json.get("element");
        CircuitElm target = key instanceof String ? resolve.apply((String) key) : null;
        if (target == null) {
            return;
        }
        if (!JsonScopeCodec.apply(elmScope, target, json, resolve, circuitDocument)) {
            elmScope = newElmScope();
        }
        Object pos = json.get("position");
        dumpPosition = pos instanceof Number ? ((Number) pos).intValue() : -1;
        elmScope.position = -1;
        setPoints();
        elmScope.resetGraph();
    }
}
