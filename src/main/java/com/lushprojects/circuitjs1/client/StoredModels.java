package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.io.ModelDependencies;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * [SP_SHM_04_02] The diode, transistor and logic models that stay after the program is closed: the
 * model line of each in the browser storage. Subcircuits have a storage of their own
 * ({@link CustomCompositeModel#setSaved}), because they bring their inner models along.
 */
public final class StoredModels {

    private static final String PREFIX = "model:";
    private static final String[] KINDS = { ModelSpecCodec.DIODE, ModelSpecCodec.TRANSISTOR, ModelSpecCodec.LOGIC };

    private StoredModels() {
    }

    private static String key(String kind, String name) {
        return PREFIX + kind + ":" + name;
    }

    /** Puts the stored models into the session's; called once, before the first circuit is read. */
    static void load() {
        if (!OptionsManager.hasLocalStorage()) {
            return;
        }
        for (int i = 0; i != OptionsManager.getStorageLength(); i++) {
            String key = OptionsManager.getStorageKey(i);
            for (String kind : KINDS) {
                if (!key.startsWith(PREFIX + kind + ":")) {
                    continue;
                }
                try {
                    CatalogueModel model = ModelSpecCodec.readLine(kind, OptionsManager.getOptionFromStorage(key, ""));
                    String name = model.getCatalogueName();
                    CatalogueModel there = ModelSpecCodec.sessionEntry(kind, name);
                    if (there == null || !ModelNaming.isReserved(there)) {
                        ModelSpecCodec.putSession(kind, name, model);
                    }
                } catch (RuntimeException e) {
                    // one damaged entry does not stop the others
                    CirSim.console("stored model '" + key + "' skipped (" + e + ")");
                }
            }
        }
    }

    /** @return true when a model of that name is stored */
    static boolean has(String kind, String name) {
        return OptionsManager.hasOption(key(kind, name));
    }

    static void put(String kind, CatalogueModel model) {
        OptionsManager.setOptionInStorage(key(kind, model.getCatalogueName()), model.modelLine());
    }

    static void remove(String kind, String name) {
        OptionsManager.removeOptionFromStorage(key(kind, name));
    }

    /**
     * The values or the name of a model changed in a dialog: its stored copy follows, and so do the
     * stored subcircuits that use it inside.
     */
    static <T extends CatalogueModel> void changed(ModelCatalogue<T> catalogue, T model) {
        if (!OptionsManager.hasLocalStorage() || !catalogue.isSessionEntry(model) || model.getCatalogueName().isEmpty()) {
            return;
        }
        String kind = catalogue.getKind();
        boolean stored = false;
        for (String name : catalogue.sessionNames(model)) {
            if (has(kind, name)) {
                stored = true;
                if (!name.equals(model.getCatalogueName())) {
                    remove(kind, name);
                }
            }
        }
        if (stored) {
            put(kind, model);
        }
        CircuitModels before = CircuitModels.bind(null);
        try {
            for (CustomCompositeModel sub : CustomCompositeModel.sharedEntries()) {
                if (!sub.isInternal() && sub.isSaved() && uses(sub, kind, model)) {
                    sub.setSaved(true);
                }
            }
        } finally {
            CircuitModels.bind(before);
        }
    }

    /** @return the models {@code sub} uses inside, at any depth, and itself; names as in the bound circuit */
    static List<ModelDependencies.Ref> innerModels(CustomCompositeModel sub, Map<String, List<ModelDependencies.Ref>> cache) {
        List<ModelDependencies.Ref> refs = new ArrayList<>();
        ModelDependencies.closure(new ModelDependencies.Ref(ModelSpecCodec.SUBCIRCUIT, sub.name), new ArrayList<>(), refs, cache);
        return refs;
    }

    /** @return true when {@code sub}, or a subcircuit inside it, uses {@code model}; names as in the bound circuit */
    private static boolean uses(CustomCompositeModel sub, String kind, CatalogueModel model) {
        for (ModelDependencies.Ref r : innerModels(sub, new HashMap<>())) {
            if (r.kind.equals(kind) && ModelSpecCodec.entry(kind, r.name) == model) {
                return true;
            }
        }
        return false;
    }
}
