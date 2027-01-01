package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.CustomCompositeElm;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;

/**
 * [SP_EDI_02_14] The inside of a subcircuit in place of its circuit: the parts of one instance at
 * work, where the sheet of the definition has them. The circuit goes on; nothing is edited here.
 */
public class SubcircuitView extends BaseCirSimDelegate {

    private static final class Level {
        final CustomCompositeElm subcircuit;
        /** The parts it was opened with; others came when these are not its parts any more. */
        final List<CircuitElm> parts;
        final List<CircuitElm> sheet;
        final SheetWiring wiring;
        final List<Point> joints;
        /** The view of the circuit around it, to go back to. */
        final double[] outerCamera;

        Level(CustomCompositeElm subcircuit, List<CircuitElm> sheet, double[] outerCamera) {
            this.subcircuit = subcircuit;
            this.sheet = sheet;
            this.outerCamera = outerCamera;
            parts = new ArrayList<>(subcircuit.getParts());
            wiring = new SheetWiring(sheet, new HashSet<>(parts));
            joints = wiring.getJoints();
        }
    }

    /** [SP_SCP_02_12] What a scope plots: an element and a value, or -1 for the default plots of the element. */
    static final class Source {
        final CircuitElm elm;
        final int value;

        Source(CircuitElm elm, int value) {
            this.elm = elm;
            this.value = value;
        }
    }

    private final List<Level> levels = new ArrayList<>();

    SubcircuitView(BaseCirSim cirSim, CircuitDocument circuitDocument) {
        super(cirSim, circuitDocument);
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public boolean isOpen() {
        return !levels.isEmpty();
    }

    private Level inner() {
        return levels.get(levels.size() - 1);
    }

    /** @return the elements on the sheet that is shown, or those of the circuit */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    List<CircuitElm> getShownElements() {
        return isOpen() ? inner().sheet : simulator().elmList;
    }

    /** @return what a scope plots of an element of the circuit, or of the sheet that is shown; null when it has nothing */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    Source getScopeSource(CircuitElm elm) {
        if (!isOpen() || inner().parts.contains(elm)) {
            return elm.canViewInScope() ? new Source(elm, -1) : null;
        }
        return inner().wiring.getSource(elm);
    }

    List<Point> getJoints() {
        return inner().joints;
    }

    /** @return the names from the subcircuit of the circuit to the one that is shown, or null */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    String getPath() {
        if (!isOpen()) {
            return null;
        }
        StringBuilder path = new StringBuilder();
        for (Level level : levels) {
            path.append(path.length() == 0 ? "" : " \u203a ").append(level.subcircuit.getTitle());
        }
        return path.toString();
    }

    /** Shows the inside of a subcircuit of the circuit, or of the one that is shown. */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void open(CustomCompositeElm subcircuit) {
        if (!getShownElements().contains(subcircuit)) {
            return;
        }
        List<CircuitElm> sheet = subcircuit.placeParts();
        if (sheet == null) {
            return;
        }
        if (!isOpen()) {
            circuitEditor().clearSelection();
        }
        circuitEditor().clearMouseElm();
        levels.add(new Level(subcircuit, sheet, Arrays.copyOf(renderer().transform, 6)));
        renderer().centreCircuit();
        renderer().repaint();
    }

    /** Goes back to the circuit around the subcircuit that is shown. */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void back() {
        if (isOpen()) {
            leaveTo(levels.size() - 1);
        }
    }

    /** Goes back to the circuit: its elements are taken away or replaced. */
    void close() {
        if (isOpen()) {
            leaveTo(0);
        }
    }

    private void leaveTo(int count) {
        circuitEditor().clearMouseElm();
        setCamera(levels.get(count).outerCamera);
        while (levels.size() > count) {
            levels.remove(levels.size() - 1);
        }
        renderer().repaint();
    }

    /** @return the view of the circuit itself, which the history keeps ([SP_UND_02_05]) */
    double[] getCircuitCamera() {
        return isOpen() ? levels.get(0).outerCamera : camera();
    }

    // the renderer holds the camera while the document is bound
    private double[] camera() {
        return cirSim.getActiveDocument() == getActiveDocument() ? renderer().transform : getActiveDocument().transform;
    }

    private void setCamera(double[] from) {
        double[] to = camera();
        System.arraycopy(from, 0, to, 0, to.length);
    }

    /**
     * Before each frame: takes the values of the parts as they are now. A subcircuit that was
     * removed or rebuilt meanwhile (an agent, a dialog, another definition) is left or shown anew.
     */
    void refresh() {
        List<CircuitElm> around = simulator().elmList;
        for (int i = 0; i < levels.size(); i++) {
            Level level = levels.get(i);
            if (!around.contains(level.subcircuit)) {
                leaveTo(i);
                return;
            }
            if (!level.parts.equals(level.subcircuit.getParts())) {
                List<CircuitElm> sheet = level.subcircuit.placeParts();
                if (sheet == null) {
                    leaveTo(i);
                    return;
                }
                circuitEditor().clearMouseElm();
                levels.set(i, new Level(level.subcircuit, sheet, level.outerCamera));
            }
            around = levels.get(i).parts;
        }
        if (isOpen()) {
            inner().wiring.update();
        }
    }
}
