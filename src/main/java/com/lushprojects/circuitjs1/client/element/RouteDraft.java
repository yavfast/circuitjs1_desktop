package com.lushprojects.circuitjs1.client.element;

import jsinterop.annotations.JsMethod;
import java.util.List;

import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.Graphics;
import com.lushprojects.circuitjs1.client.Point;

/**
 * [SP_EDI_02_15] The wire being drawn with "Add Routed Wire": shows the way found so far. The editor
 * puts plain wires in its place, so it never gets into a circuit.
 */
public class RouteDraft extends WireElm {

    private List<Point> route;

    public RouteDraft(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy);
    }

    /** @param route the ends and corners, or null for a straight line */
    public void setRoute(List<Point> route) {
        this.route = route;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public List<Point> getRoute() {
        return route;
    }

    @Override
    public void draw(Graphics g) {
        if (route == null) {
            super.draw(g);
            return;
        }
        setVoltageColor(g, getNodeVoltage(0));
        for (int i = 1; i < route.size(); i++) {
            drawThickLine(g, route.get(i - 1), route.get(i));
        }
        setBbox(geom().getPoint1(), geom().getPoint2(), 3);
        drawPosts(g);
    }
}
