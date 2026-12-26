package com.lushprojects.circuitjs1.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * [SP_SHM_01_05] The catalogue of one kind of model (diode, transistor, custom logic,
 * subcircuit). It has two tiers: the session's models, held here, and the models the bound
 * circuit holds as its own ({@link CircuitModels}), which hide session models of the same name.
 */
public final class ModelCatalogue<T extends CatalogueModel> {

    private static final String DELIMITERS = " +\t\n\r\f";

    private final String kind;
    private final HashMap<String, T> session = new HashMap<>();
    /** Number of the running export ([SP_SHM_01_05] "Exported already"). */
    private int exportPass = 1;

    /** @param kind one of {@code ModelSpecCodec.KINDS} */
    public ModelCatalogue(String kind) {
        this.kind = kind;
    }

    public String getKind() {
        return kind;
    }

    // ------------------------------------------------------------------ lookup

    /** @return the visible model of that name: the bound circuit's own, else the session's, or null */
    public T get(String name) {
        T own = circuitEntry(name);
        return own != null ? own : session.get(name);
    }

    public boolean has(String name) {
        return get(name) != null;
    }

    /** @return the session's model of that name, also when the bound circuit hides it, or null */
    public T sessionEntry(String name) {
        return session.get(name);
    }

    /** @return the bound circuit's own model of that name, or null */
    @SuppressWarnings("unchecked")
    public T circuitEntry(String name) {
        CircuitModels c = CircuitModels.bound();
        return c == null ? null : (T) c.entry(kind, name);
    }

    /** @return true when the session tier holds this very model */
    public boolean isSessionEntry(T model) {
        return session.containsValue(model);
    }

    /** @return true when the bound circuit holds this very model as its own */
    public boolean isCircuitEntry(T model) {
        CircuitModels c = CircuitModels.bound();
        return c != null && c.entries(kind).containsValue(model);
    }

    /** @return the names under which the session holds this very model */
    public List<String> sessionNames(T model) {
        return namesOf(session, model);
    }

    /** @return the names under which the bound circuit holds this very model as its own */
    public List<String> circuitNames(T model) {
        CircuitModels c = CircuitModels.bound();
        return c == null ? new ArrayList<>() : namesOf(c.entries(kind), model);
    }

    private static List<String> namesOf(Map<String, ? extends CatalogueModel> models, CatalogueModel model) {
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, ? extends CatalogueModel> e : models.entrySet()) {
            if (e.getValue() == model) {
                names.add(e.getKey());
            }
        }
        return names;
    }

    /** @return the visible models, unordered; a model known under two names is listed twice */
    @SuppressWarnings("unchecked")
    public List<T> visible() {
        CircuitModels c = CircuitModels.bound();
        Map<String, CatalogueModel> own = c == null ? new HashMap<>() : c.entries(kind);
        List<T> out = new ArrayList<>();
        for (CatalogueModel m : own.values()) {
            out.add((T) m);
        }
        for (Map.Entry<String, T> e : session.entrySet()) {
            if (!own.containsKey(e.getKey())) {
                out.add(e.getValue());
            }
        }
        return out;
    }

    /** @return the session's models, also those the bound circuit hides (a copy, unordered) */
    public List<T> sessionEntries() {
        return new ArrayList<>(session.values());
    }

    // ------------------------------------------------------------------ changes

    public void putSession(String name, T model) {
        session.put(name, model);
    }

    public void removeSession(String name) {
        session.remove(name);
    }

    public void removeCircuitEntry(String name) {
        CircuitModels c = CircuitModels.bound();
        if (c != null) {
            c.remove(kind, name);
        }
    }

    /** Removes the entry {@code name} from the tier in which it is {@code model}. */
    public void remove(String name, T model) {
        if (circuitEntry(name) == model) {
            removeCircuitEntry(name);
        } else if (session.get(name) == model) {
            session.remove(name);
        }
    }

    /**
     * Adds a model under a (further) name: to the bound circuit when the model is its own,
     * otherwise to the session, where it becomes visible in the bound circuit too.
     */
    public void register(String name, T model) {
        if (isCircuitEntry(model)) {
            CircuitModels.bound().put(kind, name, model);
            return;
        }
        removeCircuitEntry(name);
        session.put(name, model);
    }

    /** Adds an entry made on demand (an element names a model nobody defined): to the tier of the running load. */
    public void create(String name, T model) {
        CircuitModels.Load load = CircuitModels.load();
        if (load != null) {
            load.noteFallback(kind, name);
        }
        add(load, name, model);
    }

    private void add(CircuitModels.Load load, String name, T model) {
        if (writesCircuit(load)) {
            load.circuit.put(kind, name, model);
        } else {
            session.put(name, model);
        }
    }

    private static boolean writesCircuit(CircuitModels.Load load) {
        return load != null && load.mode != CircuitModels.Mode.SESSION;
    }

    /**
     * [SP_SHM_02_06] Takes a definition of the running load into the catalogue. The session's
     * models change only outside a load and in an agent's create-only import.
     *
     * @param loaded   the definition, in no catalogue yet; it may get a new name
     * @param linkable false when an equal model of the session would still mean something else in
     *                 the bound circuit (a subcircuit whose inner models the circuit hides)
     * @return the model that stands for the definition: an equal visible one, the updated entry
     *         of that name, or {@code loaded}
     */
    public T load(String name, T loaded, boolean linkable) {
        CircuitModels.Load load = CircuitModels.load();
        T visible = get(name);
        if (load != null) {
            load.noteRestorer(kind, name, restorer(name));
        }
        // an element's fallback only stands in for this definition
        if (visible != null && !(load != null && load.isFallback(kind, name))) {
            if (stands(visible, name, loaded, linkable)) {
                visible.completeFrom(loaded);
                return visible;
            }
            if (load != null && load.mode == CircuitModels.Mode.PASTE) {
                return loadRenamed(load, name, loaded, linkable);
            }
        }
        T held = writesCircuit(load) ? circuitEntry(name) : session.get(name);
        if (load != null) {
            load.noteDefined(kind, name, held == null && visible != null);
        }
        if (held != null) {
            held.undump(fields(loaded.modelLine()));
            return held;
        }
        add(load, name, loaded);
        return loaded;
    }

    /** @return true when {@code entry} can stand for the definition {@code loaded} */
    private boolean stands(T entry, String name, T loaded, boolean linkable) {
        return entry.isSameAs(loaded) && (linkable || circuitEntry(name) == entry);
    }

    private T loadRenamed(CircuitModels.Load load, String name, T loaded, boolean linkable) {
        for (int n = 2;; n++) {
            String candidate = numbered(name, n);
            loaded.setCatalogueName(candidate);
            T there = get(candidate);
            if (there == null || stands(there, candidate, loaded, linkable)) {
                load.rename(kind, name, candidate);
                if (there != null) {
                    there.completeFrom(loaded);
                    return there;
                }
                add(load, candidate, loaded);
                return loaded;
            }
        }
    }

    /** @return the first of {@code name}, {@code name-2}, {@code name-3}, … that no visible model has */
    public String freeName(String name) {
        String candidate = name;
        for (int n = 2; has(candidate); n++) {
            candidate = numbered(name, n);
        }
        return candidate;
    }

    /** @return the n-th name tried for a model whose name is taken */
    public static String numbered(String name, int n) {
        return n == 1 ? name : name + "-" + n;
    }

    // ------------------------------------------------------------------ rejected imports

    /**
     * [SP_AGA_03_04] "Model catalogues": captures the entries of that name in both tiers and
     * returns the action that puts them back: values re-applied in place, so elements keep their
     * model object; entries that did not exist removed again.
     */
    public Runnable restorer(final String name) {
        final CircuitModels circuit = CircuitModels.bound();
        final T own = circuitEntry(name);
        final T shared = session.get(name);
        final String ownLine = own == null ? null : own.modelLine();
        final String sharedLine = shared == null ? null : shared.modelLine();
        return () -> {
            if (circuit != null) {
                if (own == null) {
                    circuit.remove(kind, name);
                } else {
                    applyLine(own, ownLine);
                    circuit.put(kind, name, own);
                }
            }
            if (shared == null) {
                session.remove(name);
            } else {
                applyLine(shared, sharedLine);
                session.put(name, shared);
            }
        };
    }

    /** Gives a model the values of its model line {@code line} in place. */
    static void applyLine(CatalogueModel model, String line) {
        // an internal subcircuit has no line and is never changed in place
        if (!line.isEmpty()) {
            model.undump(fields(line));
        }
    }

    /** @return the fields of a model line after its type and name */
    private static StringTokenizer fields(String line) {
        StringTokenizer st = new StringTokenizer(line, DELIMITERS);
        st.nextToken();
        st.nextToken();
        return st;
    }

    // ------------------------------------------------------------------ export passes

    /** Starts an export: no model counts as written yet. */
    public void beginExport() {
        exportPass++;
    }

    /** @return the number of the running export (never 0) */
    public int exportPass() {
        return exportPass;
    }
}
