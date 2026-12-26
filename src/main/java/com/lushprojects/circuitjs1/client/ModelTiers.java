package com.lushprojects.circuitjs1.client;

import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.io.ModelDependencies;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * [SP_SHM_02_09] What the model manager does: lists the user's models a circuit sees, tells who
 * uses them, moves them between the circuit, the session and the browser storage, deletes them.
 */
public final class ModelTiers {

    /** Who sees a model, and how long it lives. */
    public enum Place {
        /** the circuit's own */
        CIRCUIT,
        /** every open circuit, until the program is closed */
        SESSION,
        /** every circuit, also after the program is started again */
        KEPT
    }

    private final CircuitDocument document;
    // who uses what, as refresh() found it
    private final Map<CatalogueModel, Integer> users = new HashMap<>();
    private final Map<CatalogueModel, String> subcircuits = new HashMap<>();
    // those of the session, with the names the session has: the circuit may hide them
    private final Map<CatalogueModel, String> sharedSubcircuits = new HashMap<>();

    /** @param document the circuit whose names the models have */
    public ModelTiers(CircuitDocument document) {
        this.document = document;
    }

    /** Finds the users of all models anew: after a change of the circuit or of a model. */
    public void refresh() {
        users.clear();
        subcircuits.clear();
        sharedSubcircuits.clear();
        Map<String, List<ModelDependencies.Ref>> cache = new HashMap<>();
        for (CircuitElm elm : document.simulator.elmList) {
            Set<CatalogueModel> used = new HashSet<>();
            for (ModelDependencies.Ref r : ModelDependencies.usedModels(elm, cache)) {
                used.add((CatalogueModel) ModelSpecCodec.entry(r.kind, r.name));
            }
            for (CatalogueModel m : used) {
                users.merge(m, 1, Integer::sum);
            }
        }
        addSubcircuits(subcircuits, cache);
        CircuitModels before = CircuitModels.bind(null);
        try {
            addSubcircuits(sharedSubcircuits, new HashMap<>());
        } finally {
            CircuitModels.bind(before);
        }
    }

    /** Notes for each model a subcircuit whose inner elements use it, as the bound circuit sees them. */
    private static void addSubcircuits(Map<CatalogueModel, String> found, Map<String, List<ModelDependencies.Ref>> cache) {
        for (CatalogueModel sub : catalogue(ModelSpecCodec.SUBCIRCUIT).visible()) {
            if (ModelNaming.isReserved(sub)) {
                continue;
            }
            for (ModelDependencies.Ref r : StoredModels.innerModels((CustomCompositeModel) sub, cache)) {
                CatalogueModel m = (CatalogueModel) ModelSpecCodec.entry(r.kind, r.name);
                if (m != sub) {
                    found.putIfAbsent(m, sub.getCatalogueName());
                }
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static ModelCatalogue<CatalogueModel> catalogue(String kind) {
        // the first question makes the catalogue with its built-in models
        ModelSpecCodec.sessionEntry(kind, "default");
        ModelCatalogue<? extends CatalogueModel> c;
        switch (kind) {
            case ModelSpecCodec.DIODE:
                c = DiodeModel.modelMap;
                break;
            case ModelSpecCodec.TRANSISTOR:
                c = TransistorModel.modelMap;
                break;
            case ModelSpecCodec.LOGIC:
                c = CustomLogicModel.modelMap;
                break;
            default:
                c = CustomCompositeModel.modelMap;
                break;
        }
        return (ModelCatalogue<CatalogueModel>) c;
    }

    /** @return the models of a kind that the circuit sees, without the built-in ones, by name */
    public List<CatalogueModel> list(String kind) {
        List<CatalogueModel> out = new ArrayList<>();
        for (CatalogueModel m : catalogue(kind).visible()) {
            // a renamed model has an entry for each name; one whose present name another took has only former names
            if (!ModelNaming.isReserved(m) && !out.contains(m) && catalogue(kind).get(m.getCatalogueName()) == m && !isStub(kind, m)) {
                out.add(m);
            }
        }
        Collections.sort(out, (a, b) -> a.getCatalogueName().compareToIgnoreCase(b.getCatalogueName()));
        return out;
    }

    /** The logic model {@code default}, with which each new element starts, counts only once it is used. */
    private boolean isStub(String kind, CatalogueModel model) {
        return ModelSpecCodec.LOGIC.equals(kind) && "default".equals(model.getCatalogueName()) && countUsers(model) == 0;
    }

    public Place placeOf(String kind, CatalogueModel model) {
        if (catalogue(kind).isCircuitEntry(model)) {
            return Place.CIRCUIT;
        }
        return isKept(kind, model) ? Place.KEPT : Place.SESSION;
    }

    private static boolean isKept(String kind, CatalogueModel model) {
        return model instanceof CustomCompositeModel ? ((CustomCompositeModel) model).isSaved()
                : StoredModels.has(kind, model.getCatalogueName());
    }

    private static void setKept(String kind, CatalogueModel model, boolean kept) {
        if (model instanceof CustomCompositeModel) {
            ((CustomCompositeModel) model).setSaved(kept);
        } else if (kept) {
            StoredModels.put(kind, model);
        } else {
            StoredModels.remove(kind, model.getCatalogueName());
        }
    }

    /** @return how many elements of the circuit use the model, directly or inside a subcircuit */
    public int countUsers(CatalogueModel model) {
        return users.getOrDefault(model, 0);
    }

    /** @return the name of a subcircuit of the circuit or of the session whose inner elements use the model, or null */
    public String subcircuitWith(CatalogueModel model) {
        return subcircuits.getOrDefault(model, sharedSubcircuits.get(model));
    }

    /**
     * Moves a model.
     *
     * @return false when it stays where it was: the user keeps another model of the name, or was
     *         told why it cannot move
     */
    public boolean move(String kind, CatalogueModel model, Place place) {
        Place now = placeOf(kind, model);
        if (now == place) {
            return true;
        }
        refresh();
        if (place == Place.CIRCUIT) {
            String subcircuit = sharedSubcircuits.get(model);
            if (subcircuit != null) {
                Window.alert(Locale.LS("This model is used in the subcircuit") + " " + subcircuit + ".");
                return false;
            }
            leaveSession(kind, model, true);
        } else {
            // the session's model of the name is the same and kept: it stays so
            boolean keptAlready = now == Place.CIRCUIT && hasKeptTwin(kind, model);
            if (now == Place.CIRCUIT && !share(kind, model)) {
                return false;
            }
            setKept(kind, model, place == Place.KEPT || keptAlready);
            StoredModels.changed(catalogue(kind), model);
        }
        CustomCompositeModel.modelsChanged();
        return true;
    }

    /** @return true when the session's model of that name is stored and has the same values */
    private static boolean hasKeptTwin(String kind, CatalogueModel model) {
        CatalogueModel other = catalogue(kind).sessionEntry(model.getCatalogueName());
        return other != null && isKept(kind, other) && isSame(model, other);
    }

    /** @return true when the circuit's model and the session's have equal values, also those of the models inside */
    private static boolean isSame(CatalogueModel model, CatalogueModel shared) {
        CircuitModels before = CircuitModels.bind(null);
        List<String> lines;
        try {
            lines = definitionOf(shared);
        } finally {
            CircuitModels.bind(before);
        }
        List<String> own = definitionOf(model);
        boolean same = own.size() == lines.size();
        for (int i = 0; same && i < own.size(); i++) {
            same = CustomCompositeModel.isSameLine(own.get(i), lines.get(i));
        }
        return same;
    }

    /** The model's line and those of the models inside, as the bound circuit sees them. */
    private static List<String> definitionOf(CatalogueModel model) {
        List<String> lines = new ArrayList<>();
        lines.add(model.modelLine());
        if (model instanceof CustomCompositeModel) {
            for (ModelDependencies.Ref r : StoredModels.innerModels((CustomCompositeModel) model, new HashMap<>())) {
                CatalogueModel inner = (CatalogueModel) ModelSpecCodec.entry(r.kind, r.name);
                lines.add(inner == null ? r.name : inner.modelLine());
            }
        }
        return lines;
    }

    /**
     * Deletes a model that neither an element of the circuit nor a subcircuit uses; another open
     * circuit that uses it keeps a copy.
     */
    public void delete(String kind, CatalogueModel model) {
        refresh();
        if (countUsers(model) != 0 || subcircuitWith(model) != null) {
            return;
        }
        ModelCatalogue<CatalogueModel> catalogue = catalogue(kind);
        if (catalogue.isCircuitEntry(model)) {
            for (String name : catalogue.circuitNames(model)) {
                catalogue.removeCircuitEntry(name);
            }
        } else {
            leaveSession(kind, model, false);
        }
        CustomCompositeModel.modelsChanged();
    }

    /** Makes the circuit's own model the session's. */
    private boolean share(String kind, CatalogueModel model) {
        ModelCatalogue<CatalogueModel> catalogue = catalogue(kind);
        String name = model.getCatalogueName();
        CatalogueModel other = catalogue.sessionEntry(name);
        if (other != null && other != model) {
            if (ModelNaming.isReserved(other)) {
                ModelNaming.refuseBuiltIn(name);
                return false;
            }
            // under a former name of the other model only this name goes over; its stored copy has the new one
            boolean storedCopyGoes = other.getCatalogueName().equals(name) && isKept(kind, other);
            if (isSame(model, other)) {
                model.completeFrom(other);
            } else if (!ModelNaming.confirmReplace(name, storedCopyGoes)) {
                return false;
            }
            if (storedCopyGoes) {
                setKept(kind, other, false);
            }
        }
        List<String> names = catalogue.circuitNames(model);
        document.keepModelInOtherCircuits(kind, name);
        if (model instanceof CustomCompositeModel) {
            ((CustomCompositeModel) model).share(name);
        } else {
            catalogue.removeCircuitEntry(name);
            catalogue.putSession(name, model);
        }
        for (String alias : names) {
            // a former name another model has in the session stays this circuit's
            if (!alias.equals(name) && catalogue.sessionEntry(alias) == null) {
                catalogue.removeCircuitEntry(alias);
                catalogue.putSession(alias, model);
            }
        }
        document.simulator.updateModels();
        return true;
    }

    /** Takes a model out of the session; the other circuits that use it get copies of their own. */
    private void leaveSession(String kind, CatalogueModel model, boolean intoCircuit) {
        ModelCatalogue<CatalogueModel> catalogue = catalogue(kind);
        setKept(kind, model, false);
        List<CircuitDocument> apart = new ArrayList<>();
        for (String name : catalogue.sessionNames(model)) {
            for (CircuitDocument doc : document.copyModelToOtherCircuits(kind, name)) {
                if (!apart.contains(doc)) {
                    apart.add(doc);
                }
            }
            catalogue.removeSession(name);
            if (intoCircuit && catalogue.circuitEntry(name) == null) {
                document.getModels().put(kind, name, model);
            }
        }
        for (CircuitDocument doc : apart) {
            doc.simulator.updateModels();
        }
    }
}
