package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;

/**
 * [SP_SHM_01_05] The circuit tier of the model catalogues: the models of all kinds that one
 * document holds as its own, because its content defined them differently from the session.
 * {@link ModelCatalogue} looks a name up here first, then in the session tier.
 * <p>
 * Lookups read the {@link #bound()} circuit. It follows the bound document; a load, an agent call
 * and a model rebind set their own document's for their duration.
 */
public final class CircuitModels {

    /** [SP_SHM_02_06] Where a load puts the definitions it reads. */
    public enum Mode {
        /** Content replacement and "Import subcircuits only": into the circuit's own models. */
        CIRCUIT,
        /** Paste: as {@link #CIRCUIT}, but a definition whose name is taken gets a free name. */
        PASTE,
        /** Agent {@code importCircuit} (create-only names): into the session's models. */
        SESSION
    }

    private static CircuitModels bound;
    private static Load running;

    /** kind → name → model */
    private final Map<String, Map<String, CatalogueModel>> kinds = new HashMap<>();

    // ------------------------------------------------------------------ bound circuit

    /** @return the models of the circuit names are resolved in, or null (session models only) */
    public static CircuitModels bound() {
        return bound;
    }

    /**
     * Resolves names in {@code models} from now on.
     *
     * @param models a circuit's models, or null for the session models only
     * @return what was bound before, for the caller to put back
     */
    public static CircuitModels bind(CircuitModels models) {
        CircuitModels before = bound;
        bound = models;
        return before;
    }

    // ------------------------------------------------------------------ entries

    /** @return the circuit's own model of that kind and name, or null */
    public CatalogueModel entry(String kind, String name) {
        Map<String, CatalogueModel> m = kinds.get(kind);
        return m == null ? null : m.get(name);
    }

    public void put(String kind, String name, CatalogueModel model) {
        kinds.computeIfAbsent(kind, k -> new HashMap<>()).put(name, model);
    }

    public void remove(String kind, String name) {
        Map<String, CatalogueModel> m = kinds.get(kind);
        if (m != null) {
            m.remove(name);
        }
    }

    /** @return the circuit's own models of a kind by name (a copy of the map) */
    public Map<String, CatalogueModel> entries(String kind) {
        Map<String, CatalogueModel> m = kinds.get(kind);
        return m == null ? new HashMap<>() : new HashMap<>(m);
    }

    public boolean isEmpty() {
        for (Map<String, CatalogueModel> m : kinds.values()) {
            if (!m.isEmpty()) {
                return false;
            }
        }
        return true;
    }

    /** @return the present models with their names and values, to be put back later */
    public Snapshot snapshot() {
        return new Snapshot(this);
    }

    /** The models a circuit held as its own at one moment. */
    public static final class Snapshot {
        private final CircuitModels circuit;
        private final Map<String, Map<String, CatalogueModel>> saved = new HashMap<>();
        /** The name and the model line of each saved model: an edit changes the model in place. */
        private final Map<CatalogueModel, String[]> values = new HashMap<>();

        private Snapshot(CircuitModels circuit) {
            this.circuit = circuit;
            for (String kind : circuit.kinds.keySet()) {
                Map<String, CatalogueModel> m = circuit.entries(kind);
                if (m.isEmpty()) {
                    continue;
                }
                saved.put(kind, m);
                for (CatalogueModel model : m.values()) {
                    values.put(model, new String[] { model.getCatalogueName(), model.modelLine() });
                }
            }
        }

        /**
         * Gives {@code target} these models. The circuit they were taken from gets the very model
         * objects back; another one gets copies, and the first one is not touched.
         */
        void restoreTo(CircuitModels target) {
            if (target == circuit) {
                restore();
                return;
            }
            target.kinds.clear();
            for (Map.Entry<String, Map<String, CatalogueModel>> kind : saved.entrySet()) {
                for (Map.Entry<String, CatalogueModel> e : kind.getValue().entrySet()) {
                    String line = values.get(e.getValue())[1];
                    // an internal subcircuit has no line and is never changed in place
                    target.put(kind.getKey(), e.getKey(),
                            line.isEmpty() ? e.getValue() : ModelSpecCodec.readLine(kind.getKey(), line));
                }
            }
        }

        public void restore() {
            circuit.kinds.clear();
            for (Map.Entry<String, Map<String, CatalogueModel>> e : saved.entrySet()) {
                circuit.kinds.put(e.getKey(), new HashMap<>(e.getValue()));
            }
            for (Map.Entry<CatalogueModel, String[]> e : values.entrySet()) {
                e.getKey().setCatalogueName(e.getValue()[0]);
                ModelCatalogue.applyLine(e.getKey(), e.getValue()[1]);
            }
        }

        /** @return true when both hold the same models under the same names with the same values */
        public boolean sameModels(Snapshot other) {
            if (!saved.equals(other.saved)) {
                return false;
            }
            for (Map.Entry<CatalogueModel, String[]> e : values.entrySet()) {
                if (!e.getValue()[1].equals(other.values.get(e.getKey())[1])) {
                    return false;
                }
            }
            return true;
        }
    }

    // ------------------------------------------------------------------ loads

    /**
     * Starts a load into this circuit and binds it. The caller ends it with {@link Load#end()},
     * also after an exception. Loads nest.
     */
    public Load beginLoad(Mode mode) {
        return new Load(this, mode);
    }

    /**
     * The running load replaces the content of its circuit: the circuit's own models go. An
     * agent's create-only import keeps them, its names must be new.
     *
     * @param restorers receives the action that puts them back when the load is rejected, or null
     */
    public static void replaceContent(Consumer<Runnable> restorers) {
        if (running == null || running.mode == Mode.SESSION) {
            return;
        }
        CircuitModels circuit = running.circuit;
        if (restorers != null) {
            restorers.accept(circuit.snapshot()::restore);
        }
        circuit.kinds.clear();
    }

    /** @return the running load, or null */
    static Load load() {
        return running;
    }

    /** @return the models of a kind the running load defined so far: the name and the action that takes the definition back */
    public static Map<String, Runnable> loadedModels(String kind) {
        Map<String, Runnable> models = running == null ? null : running.defined.get(kind);
        return models == null ? new HashMap<>() : new LinkedHashMap<>(models);
    }

    /**
     * @return the name that a model name read from the content of the running load stands for: the
     *         new name of a pasted model that was renamed, else {@code name}
     */
    public static String loadedName(String kind, String name) {
        if (running == null) {
            return name;
        }
        running.referenced.add(key(kind, name));
        String renamed = running.renamed.get(key(kind, name));
        return renamed == null ? name : renamed;
    }

    /** @return true when the running load renamed a pasted model */
    static boolean hasRenamed() {
        return running != null && !running.renamed.isEmpty();
    }

    private static String key(String kind, String name) {
        return kind + '\u0000' + name;
    }

    /** One load ([SP_SHM_02_06]). */
    public static final class Load {
        final CircuitModels circuit;
        final Mode mode;
        private final CircuitModels boundBefore;
        private final Load outer;
        /** Entries that elements of this load made because nothing defined the name yet. */
        private final HashSet<String> fallbacks = new HashSet<>();
        /** Names that elements of this load asked for. */
        private final HashSet<String> referenced = new HashSet<>();
        private boolean late;
        /** kind → name → the action that puts back what was there before this load defined the model. */
        private final Map<String, Map<String, Runnable>> defined = new HashMap<>();
        private final Map<String, String> renamed = new HashMap<>();
        private final List<String> renames = new ArrayList<>();

        private Load(CircuitModels circuit, Mode mode) {
            this.circuit = circuit;
            this.mode = mode;
            boundBefore = bind(circuit);
            outer = running;
            running = this;
        }

        public void end() {
            running = outer;
            bind(boundBefore);
        }

        void noteFallback(String kind, String name) {
            fallbacks.add(key(kind, name));
        }

        boolean isFallback(String kind, String name) {
            return fallbacks.contains(key(kind, name));
        }

        /**
         * The content defines {@code name}.
         *
         * @param hides true when the definition hides another model of the name from now on
         */
        void noteDefined(String kind, String name, boolean hides) {
            fallbacks.remove(key(kind, name));
            late |= hides && referenced.contains(key(kind, name));
        }

        /**
         * @return true when a definition came after an element that had already taken another model
         *         of its name: the elements must look their models up again
         */
        public boolean isLate() {
            return late;
        }

        /** The content has a definition of {@code name}, also when an equal model stands for it. */
        void noteRestorer(String kind, String name, Runnable restorer) {
            defined.computeIfAbsent(kind, k -> new LinkedHashMap<>()).putIfAbsent(name, restorer);
        }

        void rename(String kind, String name, String newName) {
            if (!newName.equals(renamed.put(key(kind, name), newName))) {
                renames.add(name + " \u2192 " + newName);
            }
        }

        /** @return the pasted models that got a new name, as {@code old → new} */
        public List<String> getRenames() {
            return renames;
        }
    }
}
