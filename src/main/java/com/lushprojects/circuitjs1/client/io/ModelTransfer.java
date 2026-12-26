package com.lushprojects.circuitjs1.client.io;

import com.lushprojects.circuitjs1.client.CatalogueModel;
import com.lushprojects.circuitjs1.client.CircuitModels;
import com.lushprojects.circuitjs1.client.CustomCompositeModel;
import com.lushprojects.circuitjs1.client.ModelCatalogue;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.CompositeModelScan;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [SP_SHM_02_07] Moves subcircuit models between the session's models and a circuit's own. A
 * subcircuit names the models its inner elements use, and a name can mean another model at the
 * target, so those models move along, under a free name where theirs is taken.
 */
public final class ModelTransfer {

    /** What the model names inside the subcircuit mean where it comes from. */
    public interface Source {
        /** @return the model of that kind and name, or null */
        CatalogueModel entry(String kind, String name);
    }

    /** Where the subcircuit goes. */
    public interface Target extends Source {
        void add(String kind, String name, CatalogueModel model);
    }

    /** The session's models. */
    public static final Target SESSION = new Target() {
        @Override
        public CatalogueModel entry(String kind, String name) {
            return ModelSpecCodec.sessionEntry(kind, name);
        }

        @Override
        public void add(String kind, String name, CatalogueModel model) {
            ModelSpecCodec.putSession(kind, name, model);
        }
    };

    /** The models visible in the bound circuit. */
    public static final Source VISIBLE = new Source() {
        @Override
        public CatalogueModel entry(String kind, String name) {
            return (CatalogueModel) ModelSpecCodec.entry(kind, name);
        }
    };

    private ModelTransfer() {
    }

    /**
     * Makes the inner references of {@code model} mean at {@code to} what they mean at
     * {@code from}: adds the missing models there and rewrites the names that are taken.
     *
     * @param reserved a subcircuit name no moved model may use or stand for (the name
     *                 {@code model} is about to get), or null
     */
    public static void inner(CustomCompositeModel model, String reserved, Source from, Target to) {
        inner(model, reserved, from, to, new HashMap<>());
    }

    private static void inner(CustomCompositeModel model, final String reserved, final Source from, final Target to,
            final Map<String, String> done) {
        model.elmDump = CompositeModelScan.rename(model.nodeList, model.elmDump, new CompositeModelScan.Renamer() {
            @Override
            public String rename(String catalogue, String name) {
                String kind = ModelSpecCodec.kindOfCatalogue(catalogue);
                return kind == null ? name : move(kind, name, reserved, from, to, done);
            }

            @Override
            public String nodeList(String name) {
                return nodeListOf(from.entry(ModelSpecCodec.SUBCIRCUIT, name));
            }
        });
    }

    /** [SP_SHM_02_08] Rewrites the references to the model {@code name} inside {@code subcircuits}. */
    public static void renameInner(Collection<? extends CatalogueModel> subcircuits, final String kind, final String name,
            final String newName) {
        CompositeModelScan.Renamer renamer = new CompositeModelScan.Renamer() {
            @Override
            public String rename(String catalogue, String n) {
                return kind.equals(ModelSpecCodec.kindOfCatalogue(catalogue)) && n.equals(name) ? newName : n;
            }

            @Override
            public String nodeList(String n) {
                return nodeListOf(VISIBLE.entry(ModelSpecCodec.SUBCIRCUIT, n));
            }
        };
        for (CatalogueModel m : subcircuits) {
            CustomCompositeModel c = (CustomCompositeModel) m;
            if (!c.isInternal()) {
                c.elmDump = CompositeModelScan.rename(c.nodeList, c.elmDump, renamer);
            }
        }
    }

    private static String nodeListOf(CatalogueModel m) {
        return m instanceof CustomCompositeModel ? ((CustomCompositeModel) m).nodeList : null;
    }

    /** @return the name under which the target holds the model that {@code name} means at the source */
    private static String move(String kind, String name, String reserved, Source from, Target to,
            Map<String, String> done) {
        String key = kind + '\u0000' + name;
        String known = done.get(key);
        if (known != null) {
            return known;
        }
        done.put(key, name); // a subcircuit that contains itself keeps the name
        CatalogueModel entry = from.entry(kind, name);
        if (entry == null || ModelSpecCodec.isInternal(entry)) {
            return name;
        }
        CatalogueModel copy = ModelSpecCodec.detachedCopy(kind, entry);
        if (copy instanceof CustomCompositeModel) {
            inner((CustomCompositeModel) copy, reserved, from, to, done);
        }
        for (int n = 1;; n++) {
            String candidate = ModelCatalogue.numbered(name, n);
            if (ModelSpecCodec.SUBCIRCUIT.equals(kind) && candidate.equals(reserved)) {
                continue;
            }
            copy.setCatalogueName(candidate);
            CatalogueModel there = to.entry(kind, candidate);
            if (there == null) {
                to.add(kind, candidate, copy);
            } else if (!there.isSameAs(copy)) {
                continue;
            }
            done.put(key, candidate);
            return candidate;
        }
    }

    /**
     * The model a Subcircuit element of the bound circuit uses for {@code model}: the model
     * itself, or, when it is the session's and the circuit's own models hide some of its inner
     * models, a copy that the circuit holds as its own and that keeps the session's inner models.
     */
    public static CustomCompositeModel forBoundCircuit(CustomCompositeModel model) {
        final CircuitModels circuit = CircuitModels.bound();
        if (circuit == null || circuit.isEmpty() || model.isInternal()
                || circuit.entry(ModelSpecCodec.SUBCIRCUIT, model.name) == model || !hidesInner(circuit, model, SESSION)) {
            return model;
        }
        CustomCompositeModel copy = (CustomCompositeModel) ModelSpecCodec.detachedCopy(ModelSpecCodec.SUBCIRCUIT, model);
        inner(copy, model.name, SESSION, new Target() {
            @Override
            public CatalogueModel entry(String kind, String name) {
                return VISIBLE.entry(kind, name);
            }

            @Override
            public void add(String kind, String name, CatalogueModel m) {
                circuit.put(kind, name, m);
            }
        });
        if (copy.modelLine().equals(model.modelLine())) {
            return model;
        }
        circuit.put(ModelSpecCodec.SUBCIRCUIT, model.name, copy);
        CustomCompositeModel.modelsChanged();
        return copy;
    }

    /**
     * @return true when {@code circuit} has an own model of a name that the inner elements of
     *         {@code model} use, directly or through nested subcircuits as {@code names} knows them
     */
    public static boolean hidesInner(CircuitModels circuit, CustomCompositeModel model, Source names) {
        return circuit != null && !circuit.isEmpty() && hidesInner(circuit, model, names, new HashSet<>());
    }

    private static boolean hidesInner(CircuitModels circuit, CustomCompositeModel model, Source names, Set<String> seen) {
        for (ModelDependencies.Ref r : ModelDependencies.innerRefsOf(model)) {
            if (circuit.entry(r.kind, r.name) != null) {
                return true;
            }
            if (ModelSpecCodec.SUBCIRCUIT.equals(r.kind) && seen.add(r.name)) {
                CatalogueModel nested = names.entry(r.kind, r.name);
                if (nested != null && hidesInner(circuit, (CustomCompositeModel) nested, names, seen)) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * [SP_SHM_02_08] Before the session's model {@code name} is replaced: a circuit whose elements
     * use it keeps it as its own, with the session's subcircuits it uses that depend on it.
     *
     * @param circuit the circuit's own models
     * @param elms    its elements
     */
    public static void keep(CircuitModels circuit, List<CircuitElm> elms, String kind, String name) {
        if (circuit.entry(kind, name) != null || ModelSpecCodec.sessionEntry(kind, name) == null) {
            return;
        }
        CircuitModels before = CircuitModels.bind(circuit);
        try {
            Map<String, List<ModelDependencies.Ref>> cache = new HashMap<>();
            List<ModelDependencies.Ref> kept = new ArrayList<>();
            for (ModelDependencies.Ref r : ModelDependencies.circuitModels(elms)) {
                if (circuit.entry(r.kind, r.name) == null && dependsOn(r, kind, name, cache)) {
                    kept.add(r);
                }
            }
            for (ModelDependencies.Ref r : kept) {
                circuit.put(r.kind, r.name, (CatalogueModel) ModelSpecCodec.entry(r.kind, r.name));
            }
        } finally {
            CircuitModels.bind(before);
        }
    }

    /**
     * As {@link #keep}, for a model that is about to be renamed: the circuit gets a copy of the
     * session's model as its own, under the present name.
     *
     * @return true when the circuit's elements use the model, so it got the copy
     */
    public static boolean keepCopy(CircuitModels circuit, List<CircuitElm> elms, String kind, String name) {
        CatalogueModel shared = ModelSpecCodec.sessionEntry(kind, name);
        if (circuit.entry(kind, name) != null || shared == null) {
            return false;
        }
        CircuitModels before = CircuitModels.bind(circuit);
        try {
            for (ModelDependencies.Ref r : ModelDependencies.circuitModels(elms)) {
                if (r.kind.equals(kind) && r.name.equals(name)) {
                    circuit.put(kind, name, ModelSpecCodec.detachedCopy(kind, shared));
                    return true;
                }
            }
            return false;
        } finally {
            CircuitModels.bind(before);
        }
    }

    private static boolean dependsOn(ModelDependencies.Ref r, String kind, String name,
            Map<String, List<ModelDependencies.Ref>> cache) {
        List<ModelDependencies.Ref> closure = new ArrayList<>();
        ModelDependencies.closure(r, new ArrayList<>(), closure, cache);
        for (ModelDependencies.Ref c : closure) {
            if (c.kind.equals(kind) && c.name.equals(name)) {
                return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ stored subcircuits

    /**
     * [SP_SHM_04_02] The lines of the session's models that the inner elements of {@code model}
     * use, dependencies first, each with a newline; built-in models are left out.
     */
    public static String innerLines(CustomCompositeModel model) {
        CircuitModels before = CircuitModels.bind(null);
        try {
            return visibleInnerLines(model);
        } finally {
            CircuitModels.bind(before);
        }
    }

    /** The lines of {@link #innerLines} for the models as the bound circuit sees them. */
    public static String visibleInnerLines(CustomCompositeModel model) {
        Map<String, List<ModelDependencies.Ref>> cache = new HashMap<>();
        List<String> seen = new ArrayList<>();
        List<ModelDependencies.Ref> refs = new ArrayList<>();
        for (ModelDependencies.Ref r : ModelDependencies.innerRefsOf(model)) {
            ModelDependencies.closure(r, seen, refs, cache);
        }
        StringBuilder sb = new StringBuilder();
        for (ModelDependencies.Ref r : refs) {
            Object entry = ModelSpecCodec.entry(r.kind, r.name);
            if (entry != null && !ModelSpecCodec.isBuiltIn(entry)) {
                sb.append(ModelSpecCodec.lineOf(entry)).append('\n');
            }
        }
        return sb.toString();
    }

    /**
     * Reads the model lines of {@code text}; other lines, and lines that do not parse, are left
     * out.
     *
     * @return the models as a source of names; a subcircuit the session has is the session's
     */
    public static Source definitions(String text) {
        final Map<String, CatalogueModel> models = new HashMap<>();
        for (String line : text.split("\n")) {
            String kind = ModelSpecCodec.kindOfLine(line);
            if (kind == null) {
                continue;
            }
            try {
                CatalogueModel m = ModelSpecCodec.detached(kind, line);
                models.put(kind + '\u0000' + m.getCatalogueName(), m);
            } catch (RuntimeException e) {
                com.lushprojects.circuitjs1.client.CirSim.console("stored model line skipped (" + e + ")");
            }
        }
        return new Source() {
            @Override
            public CatalogueModel entry(String kind, String name) {
                CatalogueModel shared = SESSION.entry(kind, name);
                if (shared != null && ModelSpecCodec.SUBCIRCUIT.equals(kind)) {
                    return shared;
                }
                CatalogueModel own = models.get(kind + '\u0000' + name);
                return own != null ? own : shared;
            }
        };
    }
}
