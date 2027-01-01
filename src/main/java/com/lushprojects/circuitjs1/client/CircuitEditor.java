package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;
import com.google.gwt.canvas.client.Canvas;
import com.google.gwt.dom.client.NativeEvent;
import com.google.gwt.dom.client.Node;
import com.google.gwt.event.dom.client.ClickEvent;
import com.google.gwt.event.dom.client.ClickHandler;
import com.google.gwt.event.dom.client.ContextMenuEvent;
import com.google.gwt.event.dom.client.ContextMenuHandler;
import com.google.gwt.event.dom.client.DoubleClickEvent;
import com.google.gwt.event.dom.client.DoubleClickHandler;
import com.google.gwt.event.dom.client.KeyCodes;
import com.google.gwt.event.dom.client.MouseDownEvent;
import com.google.gwt.event.dom.client.MouseDownHandler;
import com.google.gwt.event.dom.client.MouseEvent;
import com.google.gwt.event.dom.client.MouseMoveEvent;
import com.google.gwt.event.dom.client.MouseMoveHandler;
import com.google.gwt.event.dom.client.MouseOutEvent;
import com.google.gwt.event.dom.client.MouseOutHandler;
import com.google.gwt.event.dom.client.MouseUpEvent;
import com.google.gwt.event.dom.client.MouseUpHandler;
import com.google.gwt.event.dom.client.MouseWheelEvent;
import com.google.gwt.event.dom.client.MouseWheelHandler;
import com.google.gwt.user.client.Event;
import com.google.gwt.user.client.Event.NativePreviewEvent;
import com.lushprojects.circuitjs1.client.dialog.ScrollValuePopup;
import com.lushprojects.circuitjs1.client.element.CapacitorElm;
import com.lushprojects.circuitjs1.client.element.ChipElm;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.LabeledNodeElm;
import com.lushprojects.circuitjs1.client.element.CustomCompositeElm;
import com.lushprojects.circuitjs1.client.element.GraphicElm;
import com.lushprojects.circuitjs1.client.element.HasBuiltInSlider;
import com.lushprojects.circuitjs1.client.element.HasControlWidget;
import com.lushprojects.circuitjs1.client.element.InductorElm;
import com.lushprojects.circuitjs1.client.element.LogicInputElm;
import com.lushprojects.circuitjs1.client.element.ResistorElm;
import com.lushprojects.circuitjs1.client.element.RouteDraft;
import com.lushprojects.circuitjs1.client.element.ScopeElm;
import com.lushprojects.circuitjs1.client.element.SwitchElm;
import com.lushprojects.circuitjs1.client.element.TextElm;
import com.lushprojects.circuitjs1.client.element.WireElm;

import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Vector;
import java.util.function.Predicate;

public class CircuitEditor extends BaseCirSimDelegate implements MouseDownHandler, MouseMoveHandler, MouseUpHandler,
        ClickHandler, DoubleClickHandler, ContextMenuHandler, MouseOutHandler, MouseWheelHandler {

    private static final int POST_GRAB_SQ = 25;
    private static final int MIN_POST_GRAB_SIZE = 256;
    private static final int DRAG_DELAY = 150;

    public MouseMode mouseMode = MouseMode.SELECT;
    MouseMode tempMouseMode = MouseMode.SELECT;

    String mouseModeStr = "Select";

    int dragGridX;
    int dragGridY;
    int dragScreenX;
    int dragScreenY;
    int initDragGridX;
    int initDragGridY;
    boolean dragging = false;

    long mouseDownTime;
    long zoomTime;
    int mouseCursorX = -1;
    int mouseCursorY = -1;
    private static final int MAX_COPIED_ELEMENTS = 5000;
    /** Every copy is a load of its own: this many take less than a second. */
    private static final int MAX_COPIES = 500;
    /** In cells of the grid. */
    private static final int MAX_COPY_DISTANCE = 100000;

    Rectangle selectedArea;
    /** The pins chosen in the mode {@link MouseMode#SELECT_POSTS}. */
    final PostSelection postSelection = new PostSelection();
    private boolean draggingPosts;
    /** [SP_EDI_02_13] What the gesture lays onto each other; null when there is none. */
    private WireJoiner wireJoiner;
    /** [SP_EDI_02_15] The mode of the tool that draws a wire around the elements. */
    static final String ROUTED_WIRE = "RoutedWire";
    /** Finds the way of the wire being drawn. */
    private RoutePlanner routePlanner;
    /** Lays the wires of the elements being dragged. */
    private WireFollower wireFollower;
    /** Shift went down on an end of the element under the cursor: a click selects it, a drag moves the joint. */
    private boolean shiftOnEnd;

    public CircuitElm dragElm;

    /** How far the mouse has to go from an icon of the toolbar, in pixels of the page, to be a drag. */
    private static final int TOOLBAR_DRAG_START = 6;
    /** The class of the icon the left button is held on since its press, or null. */
    private String toolbarClass;
    /** The last place of the mouse while {@link #toolbarClass} is set, in the page. */
    private int toolbarX, toolbarY;
    /** The mouse is over the circuit itself, not over a panel or a window above it. */
    private boolean toolbarOverCanvas;
    /** An icon was dragged since the last press: the click that follows a release over it chooses no mode. */
    private boolean toolbarDragged;

    public CircuitElm mouseElm = null;
    // Element currently used for hover highlight. Previously stored as a static on CircuitElm,
    // but kept here to avoid global state across multiple CircuitDocuments.
    private CircuitElm mouseElmRef = null;
    public CircuitElm menuElm;

    public CircuitElm getMouseElmRef() {
        return mouseElmRef;
    }

    public void setMouseElmRef(CircuitElm element) {
        mouseElmRef = element;
    }

    /**
     * Drops every editor reference to an element that is being removed outside the editor's own
     * delete (agent delete): the hovered element, the menu element and the hover highlight, as
     * {@code doDelete} does.
     */
    public void forgetElement(CircuitElm element) {
        if (element == mouseElm) {
            setMouseElm(null);
        }
        if (element == menuElm) {
            menuElm = null;
        }
        clearMouseElmRef(element);
    }

    /**
     * [SP_EDI_02_09] While Shift is held, the net under the cursor is shown.
     *
     * @return a post of the net to show, or null: the pin under the cursor, or an end of what
     *         joins its posts without a resistance (a wire, a closed switch, a label, a ground)
     */
    Point getShownNet() {
        if (!cirSim.isNetKey() || mouseDragging || mouseElm == null) {
            return null;
        }
        int post = mousePost == -1 && mouseElm.isRemovableWire() ? 0 : mousePost;
        return post >= 0 && post < mouseElm.getPostCount() ? mouseElm.getPost(post) : null;
    }

    public void clearMouseElmRef(CircuitElm element) {
        if (mouseElmRef == element) {
            mouseElmRef = null;
        }
    }

    boolean didSwitch = false;
    int mousePost = -1;
    public CircuitElm plotXElm, plotYElm;
    int draggingPost;
    // the posts a drag of a whole joint moves, found at its first step; null outside such a drag
    private List<JointPost> draggedJoint;
    // the ends in the row or column of the press, which a drag of a row or column moves
    private List<LinePost> draggedLine;

    public double wheelSensitivity = 1;

    private boolean mouseDragging;
    /** The button whose press started the gesture: only its release ends it. */
    private int pressedButton;
    String lastCursorStyle;
    boolean mouseWasOverSplitter = false;

    public int gridSize;
    public int gridMask;
    public int gridRound;

    SwitchElm heldSwitchElm;
    /** Switches toggled by the keys that are down now, by key code. */
    private final HashMap<Integer, Vector<SwitchElm>> pressedSwitches = new HashMap<>();

    int menuX = 0;
    int menuY = 0;
    int menuClientX = 0;
    int menuClientY = 0;

    Canvas window;

    protected CircuitEditor(BaseCirSim cirSim, CircuitDocument circuitDocument) {
        super(cirSim, circuitDocument);
        window = renderer().getCanvas();
    }

    void setWheelSensitivity() {
        wheelSensitivity = Double.parseDouble(OptionsManager.getOptionFromStorage("wheelSensitivity", "1"));
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void setMouseMode(String modeString) {
        if (!modeString.isEmpty()) {
            mouseModeStr = modeString;
        }
        switch (modeString) {
            case "DragAll":
                setMouseMode(MouseMode.DRAG_ALL);
                break;
            case "DragRow":
                setMouseMode(MouseMode.DRAG_ROW);
                break;
            case "DragColumn":
                setMouseMode(MouseMode.DRAG_COLUMN);
                break;
            case "DragSelected":
                setMouseMode(MouseMode.DRAG_SELECTED);
                break;
            case "DragPost":
                setMouseMode(MouseMode.DRAG_POST);
                break;
            case "SelectPosts":
                setMouseMode(MouseMode.SELECT_POSTS);
                break;
            case "Select":
                setMouseMode(MouseMode.SELECT);
                break;
            default:
                setMouseMode(MouseMode.ADD_ELM);
                break;
        }

        tempMouseMode = mouseMode;
    }

    void setMouseMode(MouseMode mode) {
        mouseMode = mode;
        if (mode != MouseMode.SELECT_POSTS) {
            postSelection.clear();
        }
        if (mode == MouseMode.ADD_ELM) {
            setCursorStyle("cursorCross");
        } else {
            setCursorStyle("cursorPointer");
        }
    }

    void setMenuSelection() {
        if (menuElm != null) {
            if (menuElm.selected) {
                return;
            }
            clearSelection();
            menuElm.setSelected(true);
        }
    }

    void setCursorStyle(String styleName) {
        if (lastCursorStyle != styleName) {
            Canvas canvas = renderer().getCanvas();
            if (lastCursorStyle != null) {
                canvas.removeStyleName(lastCursorStyle);
            }
            canvas.addStyleName(styleName);
            lastCursorStyle = styleName;
        }
    }

    public void mouseDragged(MouseMoveEvent event) {
        if (isRightMouseButton(event)) {
            return;
        }

        if (tempMouseMode == MouseMode.DRAG_SPLITTER) {
            dragSplitter(event.getX(), event.getY());
            return;
        }
        if (scopeManager().scopeSelected != -1) {
            // pressed in a docked scope: mouseElm is its plotted element, not one under the mouse
            if (Scope.isMeasuring()) {
                renderer().repaint();
            }
            return;
        }

        int gridX = renderer().inverseTransformX(event.getX());
        int gridY = renderer().inverseTransformY(event.getY());
        if (!renderer().circuitArea.contains(event.getX(), event.getY())) {
            return;
        }

        undoManager().resumeGesture();
        boolean changed = false;
        if (dragElm != null) {
            if (tempMouseMode == MouseMode.ADD_ELM && dragElm.isFixedSizeOnCreate()) {
                dragElm.dragFixedSize(snapGrid(gridX), snapGrid(gridY));
            } else {
                dragElm.drag(gridX, gridY);
            }
            if (dragElm instanceof RouteDraft) {
                ((RouteDraft) dragElm).setRoute(routePlanner.route(dragElm.getPost(0), dragElm.getPost(1)));
            }
            setMouseElm(null); // the element under the press has no part in the drawing
        }

        boolean success = true;
        switch (tempMouseMode) {
            case DRAG_ALL:
                if (dragAll(event.getX(), event.getY())) {
                    undoManager().noteGestureChange(true);
                }
                break;
            case DRAG_ROW:
                changed = dragLine(snapGrid(gridY));
                break;
            case DRAG_COLUMN:
                changed = dragLine(snapGrid(gridX));
                break;
            case DRAG_POST:
                if (mouseElm != null) {
                    changed = dragPost(snapGrid(gridX), snapGrid(gridY), event.isShiftKeyDown());
                    shiftOnEnd &= !changed;
                }
                break;
            case SELECT:
                if (mouseElm == null) {
                    selectArea(gridX, gridY, event.isShiftKeyDown());
                } else if (!isEditingOff()) {
                    if (System.currentTimeMillis() - mouseDownTime < DRAG_DELAY) {
                        return;
                    }
                    changed = success = dragSelected(gridX, gridY);
                    if (changed || !event.isShiftKeyDown()) {
                        tempMouseMode = MouseMode.DRAG_SELECTED; // else it may still be a click
                    }
                }
                break;
            case SELECT_POSTS:
                if (draggingPosts) {
                    changed = success = postSelection.move(simulator().elmList, snapGrid(gridX) - dragGridX,
                            snapGrid(gridY) - dragGridY);
                    if (changed) {
                        cirSim.needAnalyze();
                    }
                } else {
                    selectedArea = areaFromPress(gridX, gridY);
                    postSelection.selectArea(simulator().elmList, selectedArea);
                }
                break;
            case DRAG_SELECTED:
                changed = success = dragSelected(gridX, gridY);
                break;
            default:
                break;
        }

        dragging = true;
        if (success) {
            updateDragCoordinates(event.getX(), event.getY());
        }
        if (changed) {
            undoManager().noteGestureChange(false);
            cirSim.setUnsavedChanges(true);
        }

        renderer().repaint();
    }

    private boolean isRightMouseButton(MouseMoveEvent event) {
        return event.getNativeButton() == NativeEvent.BUTTON_RIGHT &&
                !(event.isMetaKeyDown() || event.isShiftKeyDown() || event.isControlKeyDown() || event.isAltKeyDown());
    }

    private void updateDragCoordinates(int screenX, int screenY) {
        dragScreenX = screenX;
        dragScreenY = screenY;
        dragGridX = renderer().inverseTransformX(dragScreenX);
        dragGridY = renderer().inverseTransformY(dragScreenY);
        if (!(tempMouseMode == MouseMode.DRAG_SELECTED && onlyGraphicsElmsSelected())) {
            dragGridX = snapGrid(dragGridX);
            dragGridY = snapGrid(dragGridY);
        }
    }

    void dragSplitter(int x, int y) {
        double height = renderer().canvasHeight;
        if (height < 1) {
            height = 1;
        }
        double scopeHeightFraction = 1.0 - (((double) y) / height);
        if (scopeHeightFraction < 0.1) {
            scopeHeightFraction = 0.1;
        }
        if (scopeHeightFraction > 0.9) {
            scopeHeightFraction = 0.9;
        }
        renderer().scopeHeightFraction = scopeHeightFraction;
        renderer().setCircuitArea();
        cirSim.repaint();
    }

    /** @return true when the view moved */
    boolean dragAll(int x, int y) {
        int deltaX = x - dragScreenX;
        int deltaY = y - dragScreenY;
        if (deltaX == 0 && deltaY == 0) {
            return false;
        }
        renderer().transform[4] += deltaX;
        renderer().transform[5] += deltaY;
        dragScreenX = x;
        dragScreenY = y;
        return true;
    }

    /** A handle of an element that a drag of a row or a column moves. */
    private static final class LinePost {
        final CircuitElm element;
        final int index;
        /** How far the handle is from the line: not 0 when the element draws its end elsewhere. */
        final int offset;

        LinePost(CircuitElm element, int index, int offset) {
            this.element = element;
            this.index = index;
            this.offset = offset;
        }

        int position(boolean row) {
            Point handle = element.getHandlePoint(index);
            return row ? handle.y : handle.x;
        }
    }

    /**
     * The handles in a row or a column. They are looked up once, at the press: the line passes other
     * elements on its way and must not take them along.
     */
    private List<LinePost> findLine(int line) {
        boolean row = tempMouseMode == MouseMode.DRAG_ROW;
        List<LinePost> posts = new ArrayList<>();
        for (CircuitElm element : simulator().elmList) {
            // an element with one post or none still has two ends
            int count = Math.max(2, element.getNumHandles());
            for (int i = 0; i < count; i++) {
                Point handle = element.getHandlePoint(i);
                if ((row ? handle.y : handle.x) == line) {
                    posts.add(new LinePost(element, i, 0));
                }
            }
            // an end drawn in the line but stored off it, unless the start already carries it along
            Point end = element.getDrawnEnd();
            int stored = row ? element.getY2() : element.getX2();
            if ((row ? end.y : end.x) == line && stored != line && (row ? element.getY() : element.getX()) != line) {
                posts.add(new LinePost(element, 1, stored - line));
            }
        }
        return posts;
    }

    /**
     * Moves the handles of the grabbed row or column to its new place.
     *
     * @return true when an element moved
     */
    private boolean dragLine(int line) {
        boolean row = tempMouseMode == MouseMode.DRAG_ROW;
        if (draggedLine == null || line == (row ? dragGridY : dragGridX)) {
            return false;
        }
        CircuitSimulator simulator = simulator();
        boolean moved = false;
        for (LinePost post : draggedLine) {
            int before = post.position(row);
            // an element may refuse a step (its ends would meet): the next one catches up
            int delta = line + post.offset - before;
            if (delta != 0 && simulator.elmList.contains(post.element)) {
                post.element.movePoint(post.index, row ? 0 : delta, row ? delta : 0);
                moved |= post.position(row) != before;
            }
        }
        removeZeroLengthElements();
        if (moved) {
            cirSim.needAnalyze();
        }
        return moved;
    }

    /** @return true when elements moved */
    boolean dragSelected(int x, int y) {
        boolean isMouseElmSelected = false;
        if (mouseElm != null && !mouseElm.isSelected()) {
            mouseElm.setSelected(isMouseElmSelected = true);
        }

        if (!onlyGraphicsElmsSelected()) {
            x = snapGrid(x);
            y = snapGrid(y);
        }

        int deltaX = x - dragGridX;
        int deltaY = y - dragGridY;
        if (deltaX == 0 && deltaY == 0) {
            if (isMouseElmSelected) {
                mouseElm.setSelected(false);
            }
            return false;
        }

        CircuitSimulator simulator = simulator();
        if (simulator.countSelected() == 0) {
            return false; // an undo or a delete during the drag took the elements away
        }
        boolean allowed = true;
        for (int i = 0; allowed && i != simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            if (element.isSelected() && !element.allowMove(deltaX, deltaY)) {
                allowed = false;
            }
        }

        if (allowed) {
            Set<CircuitElm> moved = new LinkedHashSet<>();
            for (CircuitElm element : simulator.elmList) {
                if (element.isSelected()) {
                    moved.add(element);
                }
            }
            if (!menuManager().wiresFollowCheckItem.getState()) {
                wireFollower = null;
            } else if (wireFollower == null || !wireFollower.isFor(simulator.elmList, moved)) {
                wireFollower = new WireFollower(simulator.elmList, moved, renderer().getTextMeasurer());
            }
            for (CircuitElm element : moved) {
                element.move(deltaX, deltaY);
            }
            if (wireFollower != null) {
                wireFollower.update(simulator.elmList);
            }
            cirSim.needAnalyze();
        }

        if (isMouseElmSelected) {
            mouseElm.setSelected(false);
        }

        return allowed;
    }

    /** @return true for a wire that the drag has taken out of the circuit and may still put back */
    boolean isTakenOut(CircuitElm elm) {
        return wireFollower != null && wireFollower.isTakenOut(elm);
    }

    /** An end (0 or 1) of an element that a drag of a whole joint moves. */
    private static final class JointPost {
        final CircuitElm element;
        final int index;

        JointPost(CircuitElm element, int index) {
            this.element = element;
            this.index = index;
        }
    }

    /**
     * The ends at a joint. They are looked up once in a gesture: an element may draw its end at a
     * rounded length, off the point the mouse is at, and the mouse may pass other joints.
     */
    private List<JointPost> findJoint(int x, int y) {
        List<JointPost> joint = new ArrayList<>();
        for (CircuitElm element : simulator().elmList) {
            // the joint is at the drawn end; the handle of the grabbed element at the stored one
            Point end = element.getDrawnEnd();
            if (element.getX() == x && element.getY() == y) {
                joint.add(new JointPost(element, 0));
            } else if (end.x == x && end.y == y || element == mouseElm && element.getX2() == x && element.getY2() == y) {
                joint.add(new JointPost(element, 1));
            }
        }
        return joint;
    }

    /** @return true when a post moved */
    boolean dragPost(int x, int y, boolean all) {
        if (draggingPost == -1) {
            // Prefer the handle index we actually grabbed (supports >2 handles).
            draggingPost = mouseElm.getHandleGrabbedClose(dragGridX, dragGridY, POST_GRAB_SQ, MIN_POST_GRAB_SIZE);
            if (draggingPost < 0) {
                // Fallback to legacy endpoint heuristic.
                draggingPost = (Graphics.distanceSq(mouseElm.getX(), mouseElm.getY(), x, y) > Graphics.distanceSq(mouseElm.getX2(),
                        mouseElm.getY2(), x, y)) ? 1 : 0;
            }
        }
        int deltaX = x - dragGridX;
        int deltaY = y - dragGridY;
        if (deltaX == 0 && deltaY == 0) {
            return false;
        }

        if (all) {
            if (draggedJoint == null) {
                draggedJoint = findJoint(dragGridX, dragGridY);
            }
            CircuitSimulator simulator = simulator();
            for (JointPost post : draggedJoint) {
                if (simulator.elmList.contains(post.element)) {
                    post.element.movePoint(post.index, deltaX, deltaY);
                }
            }
        } else {
            draggedJoint = null; // the other ends stay behind
            mouseElm.movePoint(draggingPost, deltaX, deltaY);
        }
        cirSim.needAnalyze();
        return true;
    }

    private Rectangle areaFromPress(int x, int y) {
        int x1 = Math.min(x, initDragGridX);
        int x2 = Math.max(x, initDragGridX);
        int y1 = Math.min(y, initDragGridY);
        int y2 = Math.max(y, initDragGridY);
        return new Rectangle(x1, y1, x2 - x1, y2 - y1);
    }

    void selectArea(int x, int y, boolean add) {
        selectedArea = areaFromPress(x, y);
        for (CircuitElm element : simulator().elmList) {
            element.selectRect(selectedArea, add);
        }
        cirSim.enableDisableMenuItems();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void setMouseElm(CircuitElm element) {
        if (element != mouseElm) {
            if (mouseElm != null) {
                mouseElm.setMouseElm(false);
            }
            if (element != null) {
                element.setMouseElm(true);
            }
            mouseElm = element;
            getActiveDocument().adjustableManager.setMouseElm(element);

            renderer().repaint();
        }
    }

    void removeZeroLengthElements() {
        boolean needAnalyze = false;
        CircuitSimulator simulator = simulator();
        for (int i = simulator.elmList.size() - 1; i >= 0; i--) {
            CircuitElm element = simulator.elmList.get(i);
            if (element.getX() == element.getX2() && element.getY() == element.getY2()) {
                simulator.elmList.remove(i);
                element.delete();
                needAnalyze = true;
            }
        }

        if (needAnalyze) {
            cirSim.needAnalyze();
        }
    }

    boolean mouseIsOverSplitter(int x, int y) {
        if (scopeManager().scopeCount == 0) {
            return false;
        }
        boolean isOverSplitter = (x >= 0) && (x < renderer().circuitArea.width) &&
                (y >= renderer().circuitArea.height - 5) && (y < renderer().circuitArea.height);
        if (isOverSplitter != mouseWasOverSplitter) {
            if (isOverSplitter) {
                setCursorStyle("cursorSplitter");
            } else {
                setMouseMode(mouseMode);
            }
        }
        mouseWasOverSplitter = isOverSplitter;
        return isOverSplitter;
    }

    public void onMouseMove(MouseMoveEvent event) {
        event.preventDefault();
        mouseCursorX = event.getX();
        mouseCursorY = event.getY();
        if (mouseDragging && CirSim.noButtonDown(event.getNativeEvent())) {
            endGesture(); // no button is down: its release never came (another tab, a system window)
        }
        if (mouseDragging) {
            mouseDragged(event);
            return;
        }
        mouseSelect(event);
        cirSim.setNetKey(event.isShiftKeyDown());
        scopeManager().scopeMenuSelected = -1;
        // Ensure scopes (and other UI overlays) are repainted when the mouse moves
        // even if the simulation is stopped, so cursor lines and readouts update.
        renderer().repaint();
    }

    public void mouseSelect(MouseEvent<?> event) {
        int screenX = event.getX();
        int screenY = event.getY();
        updateDragCoordinates(screenX, screenY);
        draggingPost = -1;
        draggedJoint = null;
        draggedLine = null;
        mousePost = -1;
        plotXElm = plotYElm = null;

        if (mouseIsOverSplitter(screenX, screenY)) {
            setMouseElm(null);
            return;
        }

        CircuitElm newMouseElm = findElm(screenX, screenY);
        scopeManager().scopeSelected = -1;

        if (newMouseElm == null) {
            newMouseElm = findElmInScope(screenX, screenY);
        }

        if (newMouseElm == null) {
            newMouseElm = findElmByPost(screenX, screenY);
        } else {
            findPostOnElm(newMouseElm, screenX, screenY);
        }

        setMouseElm(newMouseElm);
    }

    private CircuitElm findElm(int screenX, int screenY) {
        int gridX = renderer().inverseTransformX(screenX);
        int gridY = renderer().inverseTransformY(screenY);

        if (renderer().circuitArea.contains(screenX, screenY)) {
            if (mouseElm != null
                    && (mouseElm.getHandleGrabbedClose(gridX, gridY, POST_GRAB_SQ, MIN_POST_GRAB_SIZE) >= 0)) {
                return mouseElm;
            }

            int bestDist = Integer.MAX_VALUE;
            CircuitElm bestElm = null;
            for (CircuitElm element : subcircuitView().getShownElements()) {
                if (element.getBoundingBox().contains(gridX, gridY)) {
                    int dist = element.getMouseDistance(gridX, gridY);
                    if (dist >= 0) {
                        Rectangle bbox = element.getBoundingBox();
                        int sizePenalty = (bbox.width + bbox.height) / 4;
                        int totalDist = dist + sizePenalty;
                        if (totalDist < bestDist) {
                            bestDist = totalDist;
                            bestElm = element;
                        }
                    }
                }
            }
            return bestElm;
        }
        return null;
    }

    private CircuitElm findElmInScope(int screenX, int screenY) {
        ScopeManager scopeManager = scopeManager();
        for (int i = 0; i != scopeManager.scopeCount; i++) {
            Scope scope = scopeManager.scopes[i];
            if (scope.rect.contains(screenX, screenY)) {
                if (scope.plotXY) {
                    plotXElm = scope.getXElm();
                    plotYElm = scope.getYElm();
                }
                scopeManager.scopeSelected = i;
                CircuitElm elm = scope.getElm();
                // a part that is not shown stands for its subcircuit ([SP_SCP_02_12])
                return subcircuitView().getShownElements().contains(elm) ? elm : scope.getCircuitElm();
            }
        }
        return null;
    }

    private CircuitElm findElmByPost(int screenX, int screenY) {
        int gridX = renderer().inverseTransformX(screenX);
        int gridY = renderer().inverseTransformY(screenY);
        int bestPostDist = 26;
        CircuitElm bestPostElm = null;
        int bestPost = -1;

        for (CircuitElm element : subcircuitView().getShownElements()) {
            if (mouseMode == MouseMode.DRAG_POST) {
                if (element.getHandleGrabbedClose(gridX, gridY, POST_GRAB_SQ, 0) >= 0) {
                    return element;
                }
            }
            int postCount = element.getPostCount();
            for (int j = 0; j != postCount; j++) {
                Point pt = element.getPost(j);
                int dist = Graphics.distanceSq(pt.x, pt.y, gridX, gridY);
                if (dist < bestPostDist) {
                    bestPostDist = dist;
                    bestPostElm = element;
                    bestPost = j;
                }
            }
        }

        if (bestPostElm != null) {
            mousePost = bestPost;
            return bestPostElm;
        }
        return null;
    }

    private void findPostOnElm(CircuitElm elm, int screenX, int screenY) {
        int gridX = renderer().inverseTransformX(screenX);
        int gridY = renderer().inverseTransformY(screenY);
        int bestPostDist = 26;
        int bestPost = -1;

        for (int i = 0; i != elm.getPostCount(); i++) {
            Point pt = elm.getPost(i);
            int dist = Graphics.distanceSq(pt.x, pt.y, gridX, gridY);
            if (dist < bestPostDist) {
                bestPostDist = dist;
                bestPost = i;
            }
        }
        if (bestPost != -1) {
            mousePost = bestPost;
        }
    }

    void twoFingerTouch(int x, int y) {
        tempMouseMode = MouseMode.DRAG_ALL;
        dragScreenX = x;
        dragScreenY = y;
    }

    /** The elements of the circuit are taken away: another content, or an undo that builds them anew. */
    public void forgetElements() {
        subcircuitView().close();
        clearMouseElm();
        postSelection.clear();
    }

    public void clearMouseElm() {
        scopeManager().scopeSelected = -1;
        setMouseElm(null);
        plotXElm = plotYElm = null;
    }

    public void onMouseDown(MouseDownEvent event) {
        event.preventDefault();
        renderer().getCanvas().setFocus(true);
        simulator().stopElm = null;
        draggedJoint = null;
        menuClientX = event.getClientX();
        menuClientY = event.getClientY();
        menuX = event.getX();
        menuY = event.getY();
        mouseDownTime = System.currentTimeMillis();
        cirSim.enablePaste();

        if (event.getNativeButton() != NativeEvent.BUTTON_LEFT
                && event.getNativeButton() != NativeEvent.BUTTON_MIDDLE) {
            return;
        }

        mouseSelect(event);
        mouseDragging = true;
        pressedButton = event.getNativeButton();
        didSwitch = false;

        if (mouseWasOverSplitter) {
            tempMouseMode = MouseMode.DRAG_SPLITTER;
            return;
        }

        setTemporaryMouseMode(event);

        if (subcircuitView().isOpen()) {
            tempMouseMode = MouseMode.DRAG_ALL; // [SP_EDI_02_14] nothing else to do here with a drag
        } else if (isEditingOff()) {
            tempMouseMode = MouseMode.SELECT;
        }

        if (handleScopeSettings()) {
            return;
        }
        if (scopeManager().scopeSelected != -1 && pressedButton == NativeEvent.BUTTON_LEFT) {
            scopeManager().scopes[scopeManager().scopeSelected].startMeasuring(event.getX(), event.getY());
        }
        if (subcircuitView().isOpen()) {
            return;
        }

        int gridX = renderer().inverseTransformX(event.getX());
        int gridY = renderer().inverseTransformY(event.getY());
        boolean editable = !isEditingOff();
        boolean shift = event.isShiftKeyDown() && editable;
        if (tempMouseMode == MouseMode.SELECT_POSTS) {
            postSelection.refresh(simulator().elmList);
            draggingPosts = postSelection.isHit(gridX, gridY);
        }
        // Shift chooses a switch, and a chosen one is held by its body: neither press toggles it
        if (!draggingPosts && !(shift && tempMouseMode == MouseMode.SELECT) && doSwitch(gridX, gridY)) {
            didSwitch = true;
            return;
        }

        shiftOnEnd = false;
        if (tempMouseMode == MouseMode.SELECT && mouseElm != null && editable &&
                mouseElm.getHandleGrabbedClose(gridX, gridY, POST_GRAB_SQ, MIN_POST_GRAB_SIZE) >= 0 &&
                !anySelectedButMouse()) {
            tempMouseMode = MouseMode.DRAG_POST;
            shiftOnEnd = shift && scopeManager().scopeSelected == -1;
        }

        if (tempMouseMode != MouseMode.SELECT && tempMouseMode != MouseMode.DRAG_SELECTED && !shiftOnEnd) {
            clearSelection();
        }

        // a press that changes nothing adds no history step and seals no agent transaction
        undoManager().pushUndoForGesture();
        wireJoiner = new WireJoiner(simulator().elmList);
        wireFollower = null;
        cirSim.enableUndoRedo();
        initDragGridX = gridX;
        initDragGridY = gridY;
        dragging = true;
        if (tempMouseMode == MouseMode.SELECT_POSTS && !draggingPosts) {
            postSelection.startArea(shift);
        }

        if (tempMouseMode == MouseMode.DRAG_ROW || tempMouseMode == MouseMode.DRAG_COLUMN) {
            draggedLine = findLine(snapGrid(tempMouseMode == MouseMode.DRAG_ROW ? gridY : gridX));
            wireJoiner = null; // it makes room in the drawing and puts nothing onto a wire
        }
        if (tempMouseMode == MouseMode.ADD_ELM) {
            int x0 = snapGrid(gridX);
            int y0 = snapGrid(gridY);
            boolean onCircuit = renderer().circuitArea.contains(event.getX(), event.getY());
            if (onCircuit && mouseModeStr.equals(ROUTED_WIRE)) {
                dragElm = new RouteDraft(getActiveDocument(), x0, y0);
                routePlanner = new RoutePlanner(renderer().getTextMeasurer());
                routePlanner.addFixed(simulator().elmList);
            } else if (onCircuit) {
                try {
                    dragElm = CircuitElmCreator.constructElement(getActiveDocument(), mouseModeStr, x0, y0);
                } catch (Exception ex) {
                    CirSim.debugger();
                }
            }
        }
    }

    /** [SP_EDI_02_10] The left button went down on the icon of an element: a drag of it may follow. */
    void pressToolbarIcon(String className, int clientX, int clientY) {
        if (!isEditingOff() && !cirSim.dialogIsShowing()) {
            toolbarClass = className;
            toolbarX = clientX;
            toolbarY = clientY;
        }
    }

    /**
     * [SP_EDI_02_10] Follows a drag from the toolbar over the whole page. Its release is that of any gesture.
     *
     * @return true when the event belongs to the drag, so nothing else may take it
     */
    boolean dragFromToolbar(NativePreviewEvent preview) {
        NativeEvent event = preview.getNativeEvent();
        if (toolbarClass == null) {
            int type = preview.getTypeInt();
            boolean itsClick = toolbarDragged && type == Event.ONCLICK;
            if (itsClick || type == Event.ONMOUSEDOWN || type == Event.ONKEYDOWN) {
                toolbarDragged = false;
            }
            return itsClick;
        }
        switch (preview.getTypeInt()) {
            case Event.ONMOUSEMOVE:
                if (CirSim.noButtonDown(event)) {
                    toolbarClass = null; // the release never came, nor will its click
                    toolbarDragged = false;
                    if (mouseDragging) {
                        endGesture();
                    }
                    return false;
                }
                if (!mouseDragging) {
                    if (Math.hypot(event.getClientX() - toolbarX, event.getClientY() - toolbarY) < TOOLBAR_DRAG_START) {
                        return false;
                    }
                    startToolbarGesture();
                }
                toolbarX = event.getClientX();
                toolbarY = event.getClientY();
                toolbarOverCanvas = renderer().getCanvas().getElement().isOrHasChild(Node.as(event.getEventTarget()));
                placeToolbarElement(event.getShiftKey());
                return true;
            case Event.ONMOUSEDOWN:
                return mouseDragging; // another button: no gesture of its own
            case Event.ONMOUSEUP:
                if (event.getButton() == NativeEvent.BUTTON_LEFT) {
                    toolbarClass = null;
                    return false;
                }
                return mouseDragging;
            case Event.ONKEYUP:
                if (mouseDragging && event.getKeyCode() == KeyCodes.KEY_SHIFT) {
                    placeToolbarElement(false);
                }
                return false; // a switch held by its key hears of the release
            case Event.ONKEYDOWN:
                if (!mouseDragging) {
                    return false;
                }
                if (event.getKeyCode() == KeyCodes.KEY_SHIFT) {
                    placeToolbarElement(true);
                } else if (event.getKeyCode() == KeyCodes.KEY_ESCAPE) {
                    toolbarClass = null;
                    dropDragElm();
                    endGesture();
                }
                return true;
            default:
                return false;
        }
    }

    private void startToolbarGesture() {
        mouseDragging = true;
        toolbarDragged = true;
        pressedButton = NativeEvent.BUTTON_LEFT;
        tempMouseMode = MouseMode.ADD_ELM;
        clearMouseElm();
        clearSelection();
        undoManager().pushUndoForGesture();
        wireJoiner = new WireJoiner(simulator().elmList);
        cirSim.enableUndoRedo();
        dragging = true;
    }

    /** Puts the element of the icon under the cursor, or takes it away while the cursor is not over the circuit. */
    private void placeToolbarElement(boolean turned) {
        undoManager().resumeGesture();
        Canvas canvas = renderer().getCanvas();
        int screenX = toolbarX - canvas.getAbsoluteLeft();
        int screenY = toolbarY - canvas.getAbsoluteTop();
        if (!toolbarOverCanvas || !renderer().circuitArea.contains(screenX, screenY)) {
            dropDragElm();
        } else {
            int x = snapGrid(renderer().inverseTransformX(screenX));
            int y = snapGrid(renderer().inverseTransformY(screenY));
            if (dragElm == null) {
                dragElm = CircuitElmCreator.constructElement(getActiveDocument(), toolbarClass, x, y);
            }
            if (dragElm != null) {
                Point size = dragElm.getDropSize();
                int dx = turned ? size.y : size.x;
                int dy = turned ? -size.x : size.y;
                // held by its middle; an element with one post by the post
                boolean onePost = dragElm.getPostCount() == 1;
                int x1 = onePost ? x : snapGrid(x - dx / 2);
                int y1 = onePost ? y : snapGrid(y - dy / 2);
                dragElm.setEndpoints(x1, y1, x1 + dx, y1 + dy);
                dragElm.setPoints();
            }
        }
        renderer().repaint();
    }

    private void dropDragElm() {
        if (dragElm != null) {
            dragElm.delete();
            dragElm = null;
        }
    }

    /** Puts plain wires along the way found, or a straight one when there is none, into the circuit. */
    private List<CircuitElm> placeRoute(RouteDraft draft) {
        List<Point> route = draft.getRoute();
        if (route == null) {
            route = new ArrayList<>();
            route.add(draft.getPost(0));
            route.add(draft.getPost(1));
        }
        List<CircuitElm> wires = new ArrayList<>();
        for (int i = 1; i < route.size(); i++) {
            Point a = route.get(i - 1);
            Point b = route.get(i);
            WireElm wire = new WireElm(getActiveDocument(), a.x, a.y);
            wire.setEndpoints(a.x, a.y, b.x, b.y);
            wire.setPoints();
            simulator().elmList.add(wire);
            wire.getElementId(); // [SP_AGA_03_02] generated ID on entry
            wires.add(wire);
        }
        return wires;
    }

    private void setTemporaryMouseMode(MouseDownEvent event) {
        if (event.getNativeButton() == NativeEvent.BUTTON_LEFT) {
            tempMouseMode = mouseMode;
            if (event.isAltKeyDown() && event.isMetaKeyDown()) {
                tempMouseMode = MouseMode.DRAG_COLUMN;
            } else if (event.isAltKeyDown() && event.isShiftKeyDown()) {
                tempMouseMode = MouseMode.DRAG_ROW;
            } else if (event.isShiftKeyDown() && mouseMode != MouseMode.SELECT_POSTS) {
                tempMouseMode = MouseMode.SELECT;
            } else if (event.isAltKeyDown()) {
                tempMouseMode = MouseMode.DRAG_ALL;
            } else if (event.isControlKeyDown() || event.isMetaKeyDown()) {
                tempMouseMode = MouseMode.DRAG_POST;
            }
        } else {
            tempMouseMode = MouseMode.DRAG_ALL;
        }
    }

    private boolean handleScopeSettings() {
        ScopeManager scopeManager = scopeManager();
        if (!(cirSim.dialogIsShowing()) &&
                ((scopeManager.scopeSelected != -1
                        && scopeManager.scopes[scopeManager.scopeSelected].cursorInSettingsWheel()) ||
                        (scopeManager.scopeSelected == -1 && mouseElm instanceof ScopeElm
                                && ((ScopeElm) mouseElm).elmScope.cursorInSettingsWheel()))) {
            if (isEditingDisabled()) {
                return true;
            }
            Scope scope;
            if (scopeManager.scopeSelected != -1) {
                scope = scopeManager.scopes[scopeManager.scopeSelected];
            } else {
                scope = ((ScopeElm) mouseElm).elmScope;
            }
            Scope.stopMeasuring();
            scope.properties();
            clearSelection();
            mouseDragging = false;
            tempMouseMode = mouseMode;
            return true;
        }
        return false;
    }

    public void onMouseUp(MouseUpEvent event) {
        event.preventDefault();
        if (!isGestureRelease(event.getNativeButton())) {
            return; // on Windows the right button is released before its context menu opens
        }
        undoManager().resumeGesture();

        boolean onElement = mouseElm != null && scopeManager().scopeSelected == -1;
        if (shiftOnEnd || tempMouseMode == MouseMode.SELECT && selectedArea == null && event.isShiftKeyDown()
                && onElement && !isEditingOff()) {
            if (mouseElm != null) {
                mouseElm.setSelected(!mouseElm.isSelected());
                cirSim.enableDisableMenuItems();
            }
        } else if (tempMouseMode == MouseMode.SELECT && selectedArea == null) {
            clearSelection();
        } else if (tempMouseMode == MouseMode.SELECT_POSTS && selectedArea == null && !draggingPosts
                && !event.isShiftKeyDown() && scopeManager().scopeSelected == -1) {
            postSelection.clear();
        }

        if (tempMouseMode == MouseMode.DRAG_POST && !shiftOnEnd && draggingPost == -1 && scopeManager().scopeSelected == -1) {
            doSplit(mouseElm);
        }

        endGesture();
    }

    /** A mouse button was released outside the canvas: the gesture ends with what it did so far. */
    void onMouseUpOutside(int button) {
        if (isGestureRelease(button)) {
            endGesture();
            clearMouseElm();
        }
    }

    private boolean isGestureRelease(int button) {
        return mouseDragging && button == pressedButton;
    }

    /** Ends the gesture of a mouse press: commits the new element, lets a held switch go. */
    private void endGesture() {
        mouseDragging = false;
        Scope.stopMeasuring();
        undoManager().resumeGesture();
        draggedJoint = null;
        draggedLine = null;
        draggingPosts = false;
        shiftOnEnd = false;
        tempMouseMode = mouseMode;
        selectedArea = null;
        dragging = false;
        boolean circuitChanged = false;
        List<CircuitElm> added = new ArrayList<>();

        if (heldSwitchElm != null) {
            // the switch is back in the state before the press: no history step
            getActiveDocument().cancelAgentRun();
            heldSwitchElm.mouseUp();
            heldSwitchElm = null;
            circuitChanged = true;
        }

        if (dragElm != null) {
            if (dragElm.creationFailed()) {
                dragElm.delete();
                if (mouseMode == MouseMode.SELECT || mouseMode == MouseMode.DRAG_SELECTED) {
                    clearSelection();
                }
            } else if (dragElm instanceof RouteDraft) {
                added.addAll(placeRoute((RouteDraft) dragElm));
                dragElm.delete();
                undoManager().noteGestureChange(false);
                circuitChanged = true;
            } else {
                simulator().elmList.add(dragElm);
                dragElm.getElementId(); // [SP_AGA_03_02] a placed element gets its generated ID now
                dragElm.draggingDone();

                // Built-in sliders and control buttons live in the Sliders dialog.
                if (dragElm instanceof HasBuiltInSlider || dragElm instanceof HasControlWidget) {
                    getActiveDocument().adjustableManager.updateSliders();
                }
                undoManager().noteGestureChange(false);
                circuitChanged = true;
                added.add(dragElm);
            }
            dragElm = null;
        }

        if (wireFollower != null) {
            WireFollower follower = wireFollower;
            wireFollower = null; // what is taken out now does not come back: scopes on it go, too
            for (CircuitElm wire : follower.getRemoved()) {
                forgetElement(wire);
                wire.delete();
            }
            simulator().deleteUnusedScopeElms();
            getActiveDocument().settleElementIds(); // [SP_AGA_03_02] the new wires get theirs at once
            if (wireJoiner != null) {
                wireJoiner.ignore(follower.getRouted());
            }
        }
        routePlanner = null;

        if (wireJoiner != null && wireJoiner.join(simulator().elmList, added)) {
            simulator().deleteUnusedScopeElms();
            getActiveDocument().settleElementIds(); // [SP_AGA_03_02] the new wires get theirs at once
            undoManager().noteGestureChange(false);
            circuitChanged = true;
        }
        wireJoiner = null;

        if (circuitChanged) {
            cirSim.needAnalyze();
            cirSim.setUnsavedChanges(true);
        }

        if (dragElm != null) {
            dragElm.delete();
        }
        dragElm = null;
        // the gesture is over: its tentative entry stays only if the gesture changed something
        undoManager().endGesture();
        cirSim.enableUndoRedo();
        renderer().repaint();
    }

    public void onMouseWheel(MouseWheelEvent event) {
        event.preventDefault();
        mouseCursorX = event.getX();
        mouseCursorY = event.getY();

        boolean zoomOnly = System.currentTimeMillis() < zoomTime + 1000;
        if (isEditingOff() || !menuManager().mouseWheelEditCheckItem.getState()) {
            zoomOnly = true;
        }

        if (!zoomOnly) {
            scrollValues(event.getNativeEvent().getClientX(), event.getNativeEvent().getClientY(), CirSim.wheelUnits(event.getNativeEvent()));
        }

        // the docked scope first: mouseElm is the plotted element there. Its time per division is no edit.
        if (scopeManager().scopeSelected != -1) {
            scopeManager().scopes[scopeManager().scopeSelected].onMouseWheel(event);
        } else if (mouseElm instanceof MouseWheelHandler && !zoomOnly) {
            ((MouseWheelHandler) mouseElm).onMouseWheel(event);
        } else if (!cirSim.dialogIsShowing()) {
            double zoomDelta = -CirSim.wheelUnits(event.getNativeEvent()) * wheelSensitivity;
            zoomDelta = Math.max(-50, Math.min(50, zoomDelta));
            renderer().zoomCircuit(zoomDelta, false);
            zoomTime = System.currentTimeMillis();
        }
        renderer().repaint();
    }

    public void onMouseOut(MouseOutEvent event) {
        mouseCursorX = -1;
        if (!mouseDragging) { // the gesture goes on when the mouse comes back
            clearMouseElm();
        }
    }

    public void onClick(ClickEvent event) {
        event.preventDefault();
        if ((event.getNativeButton() == NativeEvent.BUTTON_MIDDLE)) {
            scrollValues(event.getNativeEvent().getClientX(), event.getNativeEvent().getClientY(), 0);
        }
    }

    public void onContextMenu(ContextMenuEvent event) {
        event.preventDefault();
        if (toolbarClass != null && mouseDragging) {
            return; // [SP_EDI_02_10] an element is on its way from the toolbar
        }
        menuClientX = event.getNativeEvent().getClientX();
        menuClientY = event.getNativeEvent().getClientY();
        menuX = menuClientX - renderer().getCanvas().getAbsoluteLeft();
        menuY = menuClientY - renderer().getCanvas().getAbsoluteTop();
        cirSim.menuManager.doPopupMenu();
    }

    public void onDoubleClick(DoubleClickEvent event) {
        event.preventDefault();
        if (isEditingOff() && scopeManager().scopeSelected == -1 && mouseElm instanceof CustomCompositeElm) {
            subcircuitView().open((CustomCompositeElm) mouseElm);
            return;
        }
        if (mouseElm != null && !(mouseElm instanceof SwitchElm) && !isEditingOff()) {
            doEditElementOptions(mouseElm);
        }
    }

    ScrollValuePopup scrollValuePopup;

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void scrollValues(int x, int y, double deltay) {
        if (mouseElm != null && !cirSim.dialogIsShowing() && scopeManager().scopeSelected == -1
                && !subcircuitView().isOpen()) {
            if (mouseElm instanceof ResistorElm || mouseElm instanceof CapacitorElm
                    || mouseElm instanceof InductorElm) {
                CirSim cirSim = (CirSim) this.cirSim;
                scrollValuePopup = new ScrollValuePopup(x, y, deltay, mouseElm, cirSim);
            }
        }
    }

    public int snapGrid(int value) {
        return (value + gridRound) & gridMask;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void setGrid() {
        gridSize = (menuManager().smallGridCheckItem.getState()) ? 8 : 16;
        gridMask = -gridSize;
        gridRound = gridSize / 2 - 1;
    }

    /**
     * [SP_EDI_02_08] Takes the grid of the Small Grid item, which has just changed: the elements
     * whose pins depend on it stay as they were placed.
     */
    public void changeGrid() {
        int before = gridSize;
        setGrid();
        if (gridSize != before) {
            keepPinGrid(0, before);
        }
    }

    /** The elements from {@code first} on keep the pins that {@code grid} has given them. */
    private void keepPinGrid(int first, int grid) {
        for (int i = first; i < simulator().elmList.size(); i++) {
            simulator().elmList.get(i).keepPinGrid(grid);
        }
    }

    /**
     * [SP_EDI_02_08] Before the elements of a pasted content that was made on the given grid. The
     * small grid comes with the content; elements of the large grid keep it in a circuit with the small one.
     *
     * @return to be run after the elements
     */
    public Runnable takePastedGrid(boolean small) {
        if (small) {
            menuManager().smallGridCheckItem.setState(true);
            changeGrid();
        }
        int pasted = small ? 8 : 16;
        if (gridSize == pasted) {
            return () -> { };
        }
        int first = simulator().elmList.size();
        gridSize = pasted;
        gridMask = -pasted;
        gridRound = pasted / 2 - 1;
        return () -> {
            keepPinGrid(first, pasted);
            setGrid();
        };
    }

    boolean doSwitch(int x, int y) {
        if (!(mouseElm instanceof SwitchElm) || scopeManager().scopeSelected != -1) {
            return false;
        }
        SwitchElm switchElm = (SwitchElm) mouseElm;
        if (!switchElm.getSwitchRect().contains(x, y)) {
            return false;
        }
        undoManager().armGesture();
        switchElm.toggle();
        if (switchElm.momentary) {
            heldSwitchElm = switchElm;
        }
        if (!(switchElm instanceof LogicInputElm)) {
            cirSim.needAnalyze();
        }
        cirSim.setUnsavedChanges(true);
        return true;
    }

    /**
     * [SP_ESW_02_04] A key was pressed over the circuit: toggles the switches that have it. A key held
     * down repeats without an effect until {@link #releaseSwitchKey}.
     *
     * @param text what the key types
     * @return true when the key belongs to a switch
     */
    boolean pressSwitchKey(String text, int keyCode) {
        if (pressedSwitches.containsKey(keyCode))
            return true;
        if (text.length() != 1)
            return false;
        Vector<SwitchElm> toggled = switchesOfKey(text.toLowerCase());
        if (toggled.isEmpty())
            toggled = switchesOfKey(String.valueOf(KeyNames.latin(text.charAt(0), keyCode)).toLowerCase());
        if (toggled.isEmpty())
            return false;
        pressedSwitches.put(keyCode, toggled);
        boolean analyze = false;
        for (SwitchElm switchElm : toggled) {
            switchElm.toggle();
            analyze |= !(switchElm instanceof LogicInputElm);
        }
        switchesToggled(analyze);
        return true;
    }

    /**
     * The switches to toggle for a key. Of those that move together only one: the one that moves the
     * most of them, and among equals a momentary one, whose release moves them all back.
     */
    private Vector<SwitchElm> switchesOfKey(String key) {
        Vector<SwitchElm> left = new Vector<>();
        for (CircuitElm element : simulator().elmList) {
            if (element instanceof SwitchElm && key.equals(((SwitchElm) element).key))
                left.add((SwitchElm) element);
        }
        Vector<SwitchElm> found = new Vector<>();
        while (!left.isEmpty()) {
            SwitchElm best = null;
            Vector<SwitchElm> bestMoved = null;
            for (SwitchElm candidate : left) {
                Vector<SwitchElm> moved = new Vector<>();
                for (SwitchElm other : left) {
                    if (other == candidate || candidate.isLinkedWith(other))
                        moved.add(other);
                }
                if (best == null || moved.size() > bestMoved.size() ||
                        (moved.size() == bestMoved.size() && candidate.momentary && !best.momentary)) {
                    best = candidate;
                    bestMoved = moved;
                }
            }
            found.add(best);
            left.removeAll(bestMoved);
        }
        return found;
    }

    /**
     * Puts the switches that a key holds back for a snapshot of the circuit, which outlives the press.
     *
     * @return the positions of all switches for {@link #holdSwitches}, or null when no key holds one
     */
    Vector<Integer> restSwitches() {
        if (pressedSwitches.isEmpty())
            return null;
        Vector<Integer> positions = new Vector<>();
        for (CircuitElm element : simulator().elmList) {
            if (element instanceof SwitchElm)
                positions.add(((SwitchElm) element).getPosition());
        }
        for (Vector<SwitchElm> held : pressedSwitches.values()) {
            for (SwitchElm switchElm : held) {
                if (simulator().elmList.contains(switchElm))
                    switchElm.mouseUp();
            }
        }
        return positions;
    }

    /** The snapshot is taken: the switches are held again. */
    void holdSwitches(Vector<Integer> positions) {
        if (positions == null)
            return;
        int i = 0;
        for (CircuitElm element : simulator().elmList) {
            if (element instanceof SwitchElm)
                ((SwitchElm) element).setPosition(positions.get(i++));
        }
    }

    /** The key went up: the momentary switches it holds go back. */
    void releaseSwitchKey(int keyCode) {
        Vector<SwitchElm> held = pressedSwitches.remove(keyCode);
        if (held == null)
            return;
        boolean released = false;
        for (SwitchElm switchElm : held) {
            if (!switchElm.momentary || !simulator().elmList.contains(switchElm))
                continue;
            if (!released)
                getActiveDocument().cancelAgentRun();
            switchElm.mouseUp();
            released = true;
        }
        if (released)
            switchesToggled(true);
    }

    /** The window or the tab is left: no key-up will come. */
    void releaseSwitchKeys() {
        for (Integer keyCode : new Vector<>(pressedSwitches.keySet()))
            releaseSwitchKey(keyCode);
    }

    private void switchesToggled(boolean analyze) {
        if (analyze)
            cirSim.needAnalyze();
        cirSim.setUnsavedChanges(true);
        cirSim.repaint();
    }

    boolean onlyGraphicsElmsSelected() {
        if (mouseElm != null && !(mouseElm instanceof GraphicElm)) {
            return false;
        }
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            if (element.isSelected() && !(element instanceof GraphicElm)) {
                return false;
            }
        }
        return true;
    }

    void doFlip() {
        if (menuElm == null) {
            return;
        }
        pushUndo();
        menuElm.flipPosts();
        cirSim.needAnalyze();
        cirSim.setUnsavedChanges(true);
    }

    void doSplit(CircuitElm element) {
        if (!(element instanceof WireElm)) {
            return;
        }
        int x = snapGrid(renderer().inverseTransformX(menuX));
        int y = snapGrid(renderer().inverseTransformY(menuY));
        if (element.getX() == element.getX2()) {
            x = element.getX();
        } else {
            y = element.getY();
        }

        if (x == element.getX() && y == element.getY() || x == element.getX2() && y == element.getY2()) {
            return;
        }

        if (undoManager().isGestureActive()) {
            undoManager().noteGestureChange(false); // the press holds the state before the split
        } else {
            pushUndo();
        }
        WireElm newWire = new WireElm(getActiveDocument(), x, y);
        newWire.drag(element.getX2(), element.getY2());
        element.drag(x, y);
        simulator().elmList.add(newWire);
        newWire.getElementId(); // [SP_AGA_03_02] generated ID on entry
        cirSim.needAnalyze();
        cirSim.setUnsavedChanges(true);
    }

    static class FlipInfo {
        /** The mirror image of x is centerX2 - x, that of y is centerY2 - y. */
        public int centerX2, centerY2, count;
    }

    FlipInfo prepareFlip() {
        pushUndo();
        circuitEditor().setMenuSelection();
        int minX = 30000, maxX = -30000;
        int minY = 30000, maxY = -30000;
        CircuitSimulator simulator = simulator();
        int count = simulator.countSelected();
        for (int i = 0; i != simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            if (element.isSelected() || count == 0) {
                // the end of a text follows its drawing
                int x2 = element instanceof TextElm ? element.getX() : element.getX2();
                int y2 = element instanceof TextElm ? element.getY() : element.getY2();
                minX = Math.min(element.getX(), Math.min(x2, minX));
                maxX = Math.max(element.getX(), Math.max(x2, maxX));
                minY = Math.min(element.getY(), Math.min(y2, minY));
                maxY = Math.max(element.getY(), Math.max(y2, maxY));
            }
        }
        FlipInfo flipInfo = new FlipInfo();
        flipInfo.centerX2 = flipAxis(minX + maxX, count);
        flipInfo.centerY2 = flipAxis(minY + maxY, count);
        flipInfo.count = count;
        return flipInfo;
    }

    /**
     * The sum of both edges brought to the grid, so the pins stay on it beside a text or a box that is not.
     * A half goes to the even side: then the mirrored elements give the same axis again. An element alone
     * stays at its place.
     */
    private int flipAxis(int sum, int count) {
        return count == 1 ? sum : (int) Math.rint(sum / (double) gridSize) * gridSize;
    }

    /** Whether every element that a flip or a turn would take allows it; the menu items may be out of date after a load. */
    private boolean allToFlip(Predicate<CircuitElm> allows) {
        setMenuSelection();
        CircuitSimulator simulator = simulator();
        boolean all = simulator.countSelected() == 0;
        for (CircuitElm element : simulator.elmList) {
            if ((all || element.isSelected()) && !allows.test(element)) {
                return false;
            }
        }
        return true;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void flipX() {
        if (!allToFlip(CircuitElm::canFlipX)) {
            return;
        }
        FlipInfo flipInfo = prepareFlip();
        int center2 = flipInfo.centerX2;
        CircuitSimulator simulator = simulator();
        for (CircuitElm element : simulator.elmList) {
            if (element.isSelected() || flipInfo.count == 0) {
                element.flipX(center2, flipInfo.count);
            }
        }
        cirSim.needAnalyze();
        cirSim.setUnsavedChanges(true);
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void flipY() {
        if (!allToFlip(CircuitElm::canFlipY)) {
            return;
        }
        FlipInfo flipInfo = prepareFlip();
        int center2 = flipInfo.centerY2;
        CircuitSimulator simulator = simulator();
        for (CircuitElm element : simulator.elmList) {
            if (element.isSelected() || flipInfo.count == 0) {
                element.flipY(center2, flipInfo.count);
            }
        }
        cirSim.needAnalyze();
        cirSim.setUnsavedChanges(true);
    }

    /**
     * [SP_EDI_02_06] Turns the selected elements (all when none is selected) by 90 degrees about the middle of
     * their posts. A turn is two mirrorings, so an element needs no code of its own for it.
     */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void rotate(boolean clockwise) {
        if (!allToFlip(CircuitElm::canRotate)) {
            return;
        }
        edit(new UndoManager.EditStep(), () -> {
            CircuitSimulator simulator = simulator();
            boolean all = simulator.countSelected() == 0;
            Rectangle box = null;
            for (CircuitElm element : simulator.elmList) {
                if (all || element.isSelected()) {
                    box = addPosts(box, element);
                }
            }
            if (box == null) {
                return;
            }
            // The turn goes about a point of the grid or the middle of a cell, the one nearest to the middle of
            // the box, found by its x + y and x - y in cells. Of two equally near ones the point of the grid
            // (an even sum) is taken: then the turned box gives the same point again, and turning back, or
            // four times, brings everything to its place.
            double middleX = (box.x + box.width / 2.) / gridSize;
            double middleY = (box.y + box.height / 2.) / gridSize;
            double sum = Math.rint(middleX + middleY);
            double diff = Math.rint(middleX - middleY);
            if ((sum + diff) % 2 != 0) {
                if (Math.abs(middleX + middleY - sum) == .5) {
                    sum = 2 * (middleX + middleY) - sum;
                } else if (Math.abs(middleX - middleY - diff) == .5) {
                    diff = 2 * (middleX - middleY) - diff;
                }
            }
            int xmy = (int) diff * gridSize;
            int center2 = (int) (sum - diff) * gridSize;
            for (CircuitElm element : simulator.elmList) {
                if (!all && !element.isSelected()) {
                    continue;
                }
                // the count of 2: also an element turned alone moves with its posts
                if (clockwise) {
                    element.flipY(center2, 2);
                    element.flipXY(xmy, 2);
                } else {
                    element.flipXY(xmy, 2);
                    element.flipY(center2, 2);
                }
            }
            cirSim.needAnalyze();
        });
    }

    /** Extends the box by the posts of an element, also by its ends when it has less than two posts. */
    private static Rectangle addPosts(Rectangle box, CircuitElm element) {
        int posts = element.getPostCount();
        // the ends of a chip are not where it is drawn
        boolean chip = element instanceof ChipElm || element instanceof CustomCompositeElm;
        if (posts < 2 && !chip) {
            box = addPoint(box, element.getX(), element.getY());
            // the end of a text follows its drawing
            if (!(element instanceof TextElm)) {
                box = addPoint(box, element.getX2(), element.getY2());
            }
        }
        for (int i = 0; i < posts; i++) {
            Point post = element.getPost(i);
            box = addPoint(box, post.x, post.y);
        }
        return box;
    }

    private static Rectangle addPoint(Rectangle box, int x, int y) {
        Rectangle point = new Rectangle(x, y, 0, 0);
        return box == null ? point : box.union(point);
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void pushUndo() {
        undoManager().pushUndo();
        cirSim.enableUndoRedo();
    }

    /** [SP_UND_02_07] Runs an action that may change the circuit: a history step and the modified mark when it did. */
    public void edit(UndoManager.EditStep step, Runnable action) {
        if (undoManager().edit(step, action)) {
            cirSim.setUnsavedChanges(true);
        }
        cirSim.enableUndoRedo();
    }

    /** The step and the modified mark of an edit whose data come later (a file that is still read). */
    public void pushLateEdit() {
        CirSim session = (CirSim) cirSim;
        if (session.documentManager.getDocuments().contains(getActiveDocument())) {
            DocumentScope.run(session, getActiveDocument(), () -> {
                pushUndo();
                session.setUnsavedChanges(true);
            });
        }
    }

    boolean isNewestStep(UndoManager.EditStep step) {
        return undoManager().isNewest(step);
    }

    public void dropStep(UndoManager.EditStep step) {
        undoManager().dropStep(step);
        cirSim.enableUndoRedo();
    }

    /** The undo step of a command that changes only the view. */
    void pushViewUndo() {
        if (subcircuitView().isOpen()) {
            return; // the history has the view of the circuit, not that of the inside of a subcircuit
        }
        undoManager().pushViewUndo();
        cirSim.enableUndoRedo();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void doUndo() {
        boolean undone = undoManager().doUndo();
        cirSim.enableUndoRedo();
        if (undone) {
            cirSim.setUnsavedChanges(true);
        }
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void doRedo() {
        boolean redone = undoManager().doRedo();
        cirSim.enableUndoRedo();
        if (redone) {
            cirSim.setUnsavedChanges(true);
        }
    }

    void doCut() {
        circuitEditor().setMenuSelection();
        cirSim.clipboardManager.doCut();
        doDelete(true);
        cirSim.enablePaste();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void doDelete(boolean pushUndoFlag) {
        boolean hasDeleted = false;
        CircuitSimulator simulator = simulator();

        // IMPORTANT:
        // - If there is an explicit selection, delete ONLY the selected elements.
        // - If nothing is selected, delete at most one element: menu element if present,
        //   otherwise the current mouse/hover element.
        // This avoids accidentally deleting an unrelated element that happens to be hovered.
        boolean anySelected = simulator.countSelected() > 0;
        CircuitElm singleTarget = null;
        if (!anySelected) {
            if (menuElm != null) {
                singleTarget = menuElm;
            } else if (mouseElm != null) {
                singleTarget = mouseElm;
            }
        }
        if (pushUndoFlag && (anySelected || singleTarget != null)) {
            pushUndo();
        }

        for (int i = simulator.elmList.size() - 1; i >= 0; i--) {
            CircuitElm element = simulator.elmList.get(i);
            boolean deleteThis = element.isSelected() || (!anySelected && element == singleTarget);
            if (!deleteThis) {
                continue;
            }

            if (element == mouseElm) {
                setMouseElm(null);
            }
            if (element == menuElm) {
                menuElm = null;
            }
            element.delete();
            simulator.elmList.remove(i);
            hasDeleted = true;
        }
        if (hasDeleted) {
            simulator.deleteUnusedScopeElms();
            cirSim.needAnalyze();
            cirSim.setUnsavedChanges(true);
        }
    }

    String copyOfSelectedElms() {
        // The options line has no trailing newline; without one the first copied element
        // would be glued onto it and dropped on paste/duplicate.
        String resultString = actionManager().dumpOptions() + "\n";
        CustomLogicModel.clearDumpedFlags();
        CustomCompositeModel.clearDumpedFlags();
        DiodeModel.clearDumpedFlags();
        TransistorModel.clearDumpedFlags();
        resultString += simulator().dumpSelectedItems();
        return resultString;
    }

    void doCopy() {
        boolean clearSelection = (menuElm != null && !menuElm.selected);
        setMenuSelection();
        cirSim.clipboardManager.doCopy();
        if (clearSelection) {
            clearSelection();
        }
        cirSim.enablePaste();
    }

    void doDuplicate() {
        setMenuSelection();
        String dumpString = copyOfSelectedElms();
        doPaste(dumpString);
    }

    /** [SP_EDI_02_12] Asks how many copies of the selection to make. */
    void doDuplicateMultiple() {
        if (simulator().countSelected() == 0) {
            return;
        }
        int top = Integer.MAX_VALUE;
        int bottom = Integer.MIN_VALUE;
        for (CircuitElm element : simulator().elmList) {
            if (element.isSelected()) {
                Rectangle box = element.getBoundingBox();
                top = Math.min(top, box.y);
                bottom = Math.max(bottom, box.y + box.height);
            }
        }
        cirSim.dialogManager.showDuplicateDialog((bottom - top) / gridSize + 1, this::duplicateMultiple);
    }

    /** @return null, or why there are no copies, as a {@code Locale} key */
    private String duplicateMultiple(int count, int dx, int dy, boolean countLabels) {
        CircuitSimulator simulator = simulator();
        if (count < 1) {
            return "Enter at least one copy.";
        }
        if (dx == 0 && dy == 0) {
            return "The copies would lie on the original: enter a step.";
        }
        if (Math.max(Math.abs((long) dx), Math.abs((long) dy)) * count > MAX_COPY_DISTANCE) {
            return "The copies would lie too far away.";
        }
        if (count > MAX_COPIES) {
            return "Too many copies.";
        }
        if ((long) count * simulator.countSelected() > MAX_COPIED_ELEMENTS) {
            return "Too many elements.";
        }
        if (simulator.countSelected() == 0) {
            return null; // an agent edit took the selection away while the dialog was open
        }
        String dump = copyOfSelectedElms();
        pushUndo();
        clearSelection();
        for (int i = 1; i <= count; i++) {
            int oldSize = simulator.elmList.size();
            getActiveDocument().circuitLoader.readCircuit(dump, CircuitConst.RC_RETAIN | CircuitConst.RC_NO_CENTER);
            for (CircuitElm element : simulator.elmList.subList(oldSize, simulator.elmList.size())) {
                if (countLabels && element instanceof LabeledNodeElm) {
                    LabeledNodeElm label = (LabeledNodeElm) element;
                    label.text = addToLastNumber(label.text, i);
                }
                element.setSelected(true);
            }
            moveNewItems(oldSize, i * dx * gridSize, i * dy * gridSize);
        }
        cirSim.enableDisableMenuItems();
        cirSim.needAnalyze();
        cirSim.setUnsavedChanges(true);
        return null;
    }

    /** @return the text with its last number greater by {@code n} and as many digits at least: D09 becomes D10 */
    static String addToLastNumber(String text, int n) {
        int end = text.length();
        while (end > 0 && !isDigit(text.charAt(end - 1))) {
            end--;
        }
        int start = end;
        while (start > 0 && isDigit(text.charAt(start - 1))) {
            start--;
        }
        if (start == end) {
            return text;
        }
        String number = new BigInteger(text.substring(start, end)).add(BigInteger.valueOf(n)).toString();
        StringBuilder result = new StringBuilder(text.substring(0, start));
        for (int i = number.length(); i < end - start; i++) {
            result.append('0');
        }
        return result.append(number).append(text.substring(end)).toString();
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void doPaste(String dump) {
        if (dump == null || dump.isEmpty()) {
            dump = cirSim.clipboardManager.getClipboard();
            if (dump == null || dump.isEmpty()) {
                return;
            }
        }

        int oldSize = simulator().elmList.size();
        if (oldSize > 0) {
            pushUndo();
        } else {
            pushViewUndo(); // the paste into an empty circuit centres it
        }
        clearSelection();
        Rectangle oldBoundingBox = getBoundingBoxOfCircuit();
        int flags = CircuitConst.RC_RETAIN;
        if (oldSize > 0) {
            flags |= CircuitConst.RC_NO_CENTER;
        }
        getActiveDocument().circuitLoader.readCircuit(dump, flags);

        Rectangle newBoundingBox = selectNewItems(oldSize);

        if (oldBoundingBox != null && newBoundingBox != null) {
            int deltaX = 0, deltaY = 0;
            if (!oldBoundingBox.intersects(newBoundingBox)) {
                deltaX = snapGrid(oldBoundingBox.x - newBoundingBox.x);
                deltaY = snapGrid(oldBoundingBox.y - newBoundingBox.y);
            } else {
                int spaceW = renderer().circuitArea.width - oldBoundingBox.width - newBoundingBox.width;
                int spaceH = renderer().circuitArea.height - oldBoundingBox.height - newBoundingBox.height;
                if (spaceW > spaceH) {
                    deltaX = snapGrid(oldBoundingBox.x + oldBoundingBox.width - newBoundingBox.x + gridSize);
                } else {
                    deltaY = snapGrid(oldBoundingBox.y + oldBoundingBox.height - newBoundingBox.y + gridSize);
                }
            }

            if (mouseCursorX > 0 && renderer().circuitArea.contains(mouseCursorX, mouseCursorY)) {
                int gridX = renderer().inverseTransformX(mouseCursorX);
                int gridY = renderer().inverseTransformY(mouseCursorY);
                int mouseDeltaX = snapGrid(gridX - (newBoundingBox.x + newBoundingBox.width / 2));
                int mouseDeltaY = snapGrid(gridY - (newBoundingBox.y + newBoundingBox.height / 2));
                if (canMoveNewItems(oldSize, mouseDeltaX, mouseDeltaY)) {
                    deltaX = mouseDeltaX;
                    deltaY = mouseDeltaY;
                }
            }

            moveNewItems(oldSize, deltaX, deltaY);
        }
        cirSim.needAnalyze();
        cirSim.setUnsavedChanges(true);
    }

    private Rectangle getBoundingBoxOfCircuit() {
        Rectangle boundingBox = null;
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            Rectangle bb = element.getBoundingBox();
            if (boundingBox != null) {
                boundingBox = boundingBox.union(bb);
            } else {
                boundingBox = bb;
            }
        }
        return boundingBox;
    }

    private Rectangle selectNewItems(int oldSize) {
        Rectangle newBoundingBox = null;
        CircuitSimulator simulator = simulator();
        for (int i = oldSize; i != simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            element.setSelected(true);
            Rectangle bb = element.getBoundingBox();
            if (newBoundingBox != null) {
                newBoundingBox = newBoundingBox.union(bb);
            } else {
                newBoundingBox = bb;
            }
        }
        return newBoundingBox;
    }

    private boolean canMoveNewItems(int oldSize, int deltaX, int deltaY) {
        CircuitSimulator simulator = simulator();
        for (int i = oldSize; i != simulator.elmList.size(); i++) {
            if (!simulator.elmList.get(i).allowMove(deltaX, deltaY)) {
                return false;
            }
        }
        return true;
    }

    private void moveNewItems(int oldSize, int deltaX, int deltaY) {
        CircuitSimulator simulator = simulator();
        for (int i = oldSize; i != simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            element.move(deltaX, deltaY);
        }
    }

    void clearSelection() {
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            element.setSelected(false);
        }
        cirSim.enableDisableMenuItems();
    }

    void doSelectAll() {
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != simulator.elmList.size(); i++) {
            CircuitElm element = simulator.elmList.get(i);
            element.setSelected(true);
        }
        cirSim.enableDisableMenuItems();
    }

    boolean anySelectedButMouse() {
        CircuitSimulator simulator = simulator();
        for (int i = 0; i != simulator.elmList.size(); i++) {
            if (simulator.elmList.get(i) != mouseElm && simulator.elmList.get(i).selected) {
                return true;
            }
        }
        return false;
    }

    void doEditOptions() {
        clearSelection();
        cirSim.dialogManager.showEditOptionsDialog();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void doEditElementOptions(CircuitElm elm) {
        clearSelection();
        cirSim.dialogManager.showEditElementDialog(elm);
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void doSliders(CircuitElm ce) {
        clearSelection();
        cirSim.dialogManager.showSliderDialog(ce);
    }
}
