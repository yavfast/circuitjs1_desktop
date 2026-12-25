package com.lushprojects.circuitjs1.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.GroundElm;
import com.lushprojects.circuitjs1.client.element.LabeledNodeElm;
import com.lushprojects.circuitjs1.client.element.WireElm;

/**
 * [SP_EDI_02_09] The net under the cursor. It is found from the drawing, not from the node numbers
 * of the simulator: those are out of date in a stopped circuit after an edit, until the next step.
 */
final class NetHighlight {

    private static final int LINE_WIDTH = 4;
    private static final int POST_RADIUS = 5;

    private NetHighlight() {
    }

    /** @return the places of all posts on the net of the post at {@code start} */
    static Set<Point> findPosts(List<CircuitElm> elms, Point start) {
        // what joins posts without a resistance, by place; labels of one text and all grounds are joined, too
        Map<Point, List<CircuitElm>> joints = new HashMap<>();
        Map<String, List<Point>> labels = new HashMap<>();
        List<Point> grounds = new ArrayList<>();
        for (CircuitElm elm : elms) {
            if (!elm.isRemovableWire()) {
                continue;
            }
            for (int i = 0; i < elm.getPostCount(); i++) {
                joints.computeIfAbsent(elm.getPost(i), p -> new ArrayList<>()).add(elm);
            }
            if (elm instanceof LabeledNodeElm) {
                labels.computeIfAbsent(((LabeledNodeElm) elm).text, t -> new ArrayList<>()).add(elm.getPost(0));
            } else if (elm instanceof GroundElm) {
                grounds.add(elm.getPost(0));
            }
        }
        Set<Point> net = new HashSet<>();
        ArrayDeque<Point> open = new ArrayDeque<>();
        net.add(start);
        open.add(start);
        while (!open.isEmpty()) {
            List<CircuitElm> here = joints.remove(open.remove());
            if (here == null) {
                continue;
            }
            for (CircuitElm elm : here) {
                List<Point> joined;
                if (elm instanceof LabeledNodeElm) {
                    joined = labels.remove(((LabeledNodeElm) elm).text);
                } else if (elm instanceof GroundElm) {
                    joined = new ArrayList<>(grounds);
                    grounds.clear();
                } else {
                    joined = new ArrayList<>();
                    for (int i = 0; i < elm.getPostCount(); i++) {
                        joined.add(elm.getPost(i));
                    }
                }
                if (joined == null) {
                    continue; // the label was taken before
                }
                for (Point post : joined) {
                    if (net.add(post)) {
                        open.add(post);
                    }
                }
            }
        }
        return net;
    }

    /** Draws the wires of the net and the pins on it over the circuit. */
    static void draw(Graphics graphics, List<CircuitElm> elms, Point start) {
        Set<Point> net = findPosts(elms, start);
        graphics.setColor(ColorSettings.get().getSelectColor());
        graphics.setLineWidth(LINE_WIDTH);
        for (CircuitElm elm : elms) {
            if (elm instanceof WireElm && net.contains(elm.getPost(0))) {
                Point from = elm.getPost(0);
                Point to = elm.getPost(1);
                graphics.drawLine(from.x, from.y, to.x, to.y);
            }
        }
        graphics.setLineWidth(1);
        Set<Point> drawn = new HashSet<>();
        for (CircuitElm elm : elms) {
            if (elm instanceof WireElm) {
                continue;
            }
            for (int i = 0; i < elm.getPostCount(); i++) {
                Point post = elm.getPost(i);
                if (net.contains(post) && drawn.add(post)) {
                    graphics.fillOval(post.x - POST_RADIUS, post.y - POST_RADIUS, 2 * POST_RADIUS + 1, 2 * POST_RADIUS + 1);
                }
            }
        }
    }
}
