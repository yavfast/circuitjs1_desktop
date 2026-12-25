package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.WireElm;

/**
 * [SP_EDI_02_11] The pins chosen in the mode "Select/Drag Pins" and what a drag of them does to each
 * element: one with all its pins chosen moves, one with the pins of one end chosen stretches, one that
 * cannot stretch moves as a whole and takes the pins it is joined to along. So no wire comes off.
 */
final class PostSelection {

    /** The whole element moves; 0 and 1 mean that its start or its end does. */
    private static final int WHOLE = -1;
    private static final int GRAB_SQ = 25;
    /** How far an end is moved to see which pins follow it: a cell of the large grid. */
    private static final int NUDGE = 16;

    /** What the user chose: pins by place, and elements without pins (texts, boxes). */
    private Set<Point> chosenPosts = new HashSet<>();
    private Set<CircuitElm> chosenElms = new HashSet<>();
    /** The choice before the area that is being drawn, which adds to it. */
    private Set<Point> basePosts = new HashSet<>();
    private Set<CircuitElm> baseElms = new HashSet<>();

    /** What moves: every pin, and each element with the part of it. */
    private Set<Point> posts = new HashSet<>();
    private Map<CircuitElm, Integer> parts = new LinkedHashMap<>();
    /** The end each pin of an element goes along with, see {@link #findEnds}. */
    private Map<CircuitElm, int[]> ends = new HashMap<>();

    void clear() {
        chosenPosts.clear();
        chosenElms.clear();
        find(new ArrayList<>());
    }

    /** Starts an area; {@code add} keeps what is chosen already. */
    void startArea(boolean add) {
        basePosts = add ? new HashSet<>(chosenPosts) : new HashSet<>();
        baseElms = add ? new HashSet<>(chosenElms) : new HashSet<>();
    }

    void selectArea(List<CircuitElm> elms, Rectangle area) {
        chosenPosts = new HashSet<>(basePosts);
        chosenElms = new HashSet<>(baseElms);
        for (CircuitElm elm : elms) {
            Rectangle box = elm.getBoundingBox();
            if (elm.getPostCount() == 0 && inside(area, box.x + box.width / 2, box.y + box.height / 2)) {
                chosenElms.add(elm);
            }
            for (int i = 0; i < elm.getPostCount(); i++) {
                Point post = elm.getPost(i);
                if (inside(area, post.x, post.y)) {
                    chosenPosts.add(new Point(post));
                }
            }
        }
        find(elms);
    }

    /** With its border: an area may be a line along a row of pins. */
    private static boolean inside(Rectangle area, int x, int y) {
        return x >= area.x && x <= area.x + area.width && y >= area.y && y <= area.y + area.height;
    }

    /** Leaves out what is no longer there: an undo or a delete may have come since the choice was made. */
    void refresh(List<CircuitElm> elms) {
        Set<Point> present = new HashSet<>();
        for (CircuitElm elm : elms) {
            present.addAll(postsOf(elm));
        }
        chosenPosts.retainAll(present);
        chosenElms.retainAll(elms);
        find(elms);
    }

    /** @return true when a press at this place takes hold of what is chosen */
    boolean isHit(int x, int y) {
        for (Point post : posts) {
            if (Graphics.distanceSq(post.x, post.y, x, y) <= GRAB_SQ) {
                return true;
            }
        }
        for (Map.Entry<CircuitElm, Integer> part : parts.entrySet()) {
            CircuitElm elm = part.getKey();
            if (part.getValue() == WHOLE && !(elm instanceof WireElm) && elm.getBoundingBox().contains(x, y)) {
                return true;
            }
        }
        return false;
    }

    private static List<Point> postsOf(CircuitElm elm) {
        List<Point> result = new ArrayList<>();
        for (int i = 0; i < elm.getPostCount(); i++) {
            result.add(new Point(elm.getPost(i)));
        }
        return result;
    }

    /** From the chosen pins to all that move with them: a pin of an element that moves is chosen, too. */
    private void find(List<CircuitElm> elms) {
        posts = new HashSet<>(chosenPosts);
        parts = new LinkedHashMap<>();
        for (CircuitElm elm : chosenElms) {
            parts.put(elm, WHOLE);
        }
        ends = new HashMap<>();
        boolean changed = !posts.isEmpty();
        while (changed) {
            changed = false;
            for (CircuitElm elm : elms) {
                Integer known = parts.get(elm);
                if (known != null && known == WHOLE) {
                    continue;
                }
                List<Point> own = postsOf(elm);
                boolean any = false;
                for (Point post : own) {
                    any |= posts.contains(post);
                }
                if (!any) {
                    continue;
                }
                int[] endOf = ends.get(elm);
                if (endOf == null) {
                    endOf = findEnds(elm, own);
                    ends.put(elm, endOf);
                }
                int part = WHOLE;
                boolean first = true;
                for (int i = 0; i < own.size(); i++) {
                    if (posts.contains(own.get(i))) {
                        part = first || part == endOf[i] ? endOf[i] : WHOLE;
                        first = false;
                        if (part == WHOLE) {
                            break;
                        }
                    }
                }
                parts.put(elm, part);
                for (int i = 0; i < own.size(); i++) {
                    if (part == WHOLE || endOf[i] == part) {
                        changed |= posts.add(own.get(i));
                    }
                }
            }
        }
    }

    /**
     * @return for each pin the end of the element (0 or 1) it goes along with, or {@link #WHOLE} for all of
     *         them when the element cannot be stretched without moving a pin another way
     */
    private static int[] findEnds(CircuitElm elm, List<Point> own) {
        int[] result = new int[own.size()];
        int x = elm.getX();
        int y = elm.getY();
        int x2 = elm.getX2();
        int y2 = elm.getY2();
        if (isFree(elm, own)) {
            result[1] = 1;
            return result;
        }
        Arrays.fill(result, WHOLE);
        int stepX = Integer.signum(x2 - x) * NUDGE;
        int stepY = Integer.signum(y2 - y) * NUDGE;
        if (own.size() < 2 || elm.getNumHandles() != 2 || stepX != 0 && stepY != 0) {
            return result;
        }
        // each end is moved outwards for a moment to see which pins follow
        int[] found = new int[own.size()];
        Arrays.fill(found, WHOLE);
        boolean clean = true;
        boolean[] used = new boolean[2];
        for (int end = 0; end < 2 && clean; end++) {
            int dx = end == 0 ? -stepX : stepX;
            int dy = end == 0 ? -stepY : stepY;
            place(elm, end == 0 ? x + dx : x, end == 0 ? y + dy : y, end == 1 ? x2 + dx : x2, end == 1 ? y2 + dy : y2);
            List<Point> now = postsOf(elm);
            place(elm, x, y, x2, y2);
            for (int i = 0; i < found.length; i++) {
                Point before = own.get(i);
                if (now.get(i).equals(before)) {
                    continue;
                }
                clean &= found[i] == WHOLE && now.get(i).equals(new Point(before.x + dx, before.y + dy));
                found[i] = end;
                used[end] = true;
            }
        }
        for (int end : found) {
            clean &= end != WHOLE;
        }
        return clean && used[0] && used[1] ? found : result;
    }

    /** @return true for an element that is a line between its two pins and may lie at any angle */
    private static boolean isFree(CircuitElm elm, List<Point> own) {
        return own.size() == 2 && !elm.noDiagonal && elm.getNumHandles() == 2
                && own.get(0).equals(new Point(elm.getX(), elm.getY()))
                && own.get(1).equals(new Point(elm.getX2(), elm.getY2()));
    }

    private static void place(CircuitElm elm, int x, int y, int x2, int y2) {
        elm.setEndpoints(x, y, x2, y2);
        elm.setPoints();
    }

    /**
     * Moves what is chosen. A stretched element that is no plain line between its pins goes along its axis only,
     * and so does all the rest. A step after which a pin would not be where its wire is does not happen.
     *
     * @return true when something moved
     */
    boolean move(List<CircuitElm> elms, int dx, int dy) {
        if (parts.isEmpty() || !elms.containsAll(parts.keySet())) {
            return false; // an undo or a delete during the drag may take elements away
        }
        for (Map.Entry<CircuitElm, Integer> part : parts.entrySet()) {
            CircuitElm elm = part.getKey();
            if (part.getValue() != WHOLE && !isFree(elm, postsOf(elm))) {
                if (elm.getX() == elm.getX2()) {
                    dx = 0;
                } else {
                    dy = 0;
                }
            }
        }
        if (dx == 0 && dy == 0) {
            return false;
        }
        Map<CircuitElm, int[]> before = new HashMap<>();
        boolean allowed = true;
        for (Map.Entry<CircuitElm, Integer> part : parts.entrySet()) {
            if (part.getValue() != WHOLE) {
                CircuitElm elm = part.getKey();
                before.put(elm, new int[] { elm.getX(), elm.getY(), elm.getX2(), elm.getY2() });
                allowed = stretch(elm, part.getValue(), dx, dy);
                if (!allowed) {
                    break;
                }
            }
        }
        if (!allowed) {
            for (Map.Entry<CircuitElm, int[]> old : before.entrySet()) {
                int[] ends = old.getValue();
                place(old.getKey(), ends[0], ends[1], ends[2], ends[3]);
            }
            return false;
        }
        for (Map.Entry<CircuitElm, Integer> part : parts.entrySet()) {
            if (part.getValue() == WHOLE) {
                part.getKey().move(dx, dy);
            }
        }
        posts = shifted(posts, dx, dy);
        chosenPosts = shifted(chosenPosts, dx, dy);
        return true;
    }

    /** @return false when a pin is not where it should be now */
    private boolean stretch(CircuitElm elm, int end, int dx, int dy) {
        List<Point> expected = postsOf(elm);
        // by the end, not by the place: a drag may pass over pins that stay
        for (int i = 0; i < expected.size(); i++) {
            if (ends.get(elm)[i] == end) {
                expected.get(i).move(dx, dy);
            }
        }
        int x = elm.getX() + (end == 0 ? dx : 0);
        int y = elm.getY() + (end == 0 ? dy : 0);
        int x2 = elm.getX2() + (end == 1 ? dx : 0);
        int y2 = elm.getY2() + (end == 1 ? dy : 0);
        if (x == x2 && y == y2) {
            return false;
        }
        place(elm, x, y, x2, y2);
        return postsOf(elm).equals(expected);
    }

    private static Set<Point> shifted(Set<Point> places, int dx, int dy) {
        Set<Point> result = new HashSet<>();
        for (Point place : places) {
            result.add(new Point(place.x + dx, place.y + dy));
        }
        return result;
    }

    /** Shows every pin, and those that a drag would move in the colour of the selection. */
    void draw(Graphics graphics, List<CircuitElm> elms) {
        for (int pass = 0; pass < 2; pass++) {
            boolean moving = pass == 1;
            graphics.setColor(moving ? ColorSettings.get().getSelectColor() : Color.gray);
            int radius = moving ? 4 : 3;
            for (CircuitElm elm : elms) {
                for (int i = 0; i < elm.getPostCount(); i++) {
                    Point post = elm.getPost(i);
                    if (posts.contains(post) == moving) {
                        graphics.fillOval(post.x - radius, post.y - radius, 2 * radius + 1, 2 * radius + 1);
                    }
                }
                if (moving && elm.getPostCount() == 0 && parts.containsKey(elm)) {
                    Rectangle box = elm.getBoundingBox();
                    graphics.drawRect(box.x, box.y, box.width, box.height);
                }
            }
        }
    }
}
