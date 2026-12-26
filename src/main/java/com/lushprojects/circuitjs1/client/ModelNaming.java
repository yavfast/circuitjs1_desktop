package com.lushprojects.circuitjs1.client;

import com.google.gwt.user.client.Window;
import com.lushprojects.circuitjs1.client.io.ModelSpecCodec;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.List;

/**
 * [SP_SHM_02_08] Names the user gives to models in dialogs: a name that is in use is never taken
 * from the other model without a question.
 */
public final class ModelNaming {

    private ModelNaming() {
    }

    /**
     * Registers a diode or transistor model under the name typed in its dialog.
     *
     * @param wanted the typed name; empty leaves a model its name, and a new one gets one from the dialog later
     * @param doc    the document the dialog was opened in, or null
     * @return the name the model has now: {@code wanted}, or the first free {@code wanted-N} when
     *         it is a built-in model's or the user keeps the other model
     */
    static <T extends CatalogueModel> String claim(ModelCatalogue<T> catalogue, String wanted, T model,
            CircuitDocument doc) {
        if (wanted.isEmpty()) {
            boolean named = catalogue.isCircuitEntry(model) || catalogue.isSessionEntry(model);
            return named ? model.getCatalogueName() : wanted;
        }
        CircuitModels before = CircuitModels.bound();
        if (doc != null) {
            CircuitModels.bind(doc.getModels());
        }
        try {
            T other = catalogue.get(wanted);
            if (other == model) {
                return wanted;
            }
            String name = wanted;
            // the session's model of the name goes, and its stored copy with it
            // (the circuit's own of the name may hide it)
            T shared = catalogue.isCircuitEntry(model) ? null : catalogue.sessionEntry(wanted);
            boolean storedCopyGoes = shared != null && shared != model && wanted.equals(shared.getCatalogueName())
                    && StoredModels.has(catalogue.getKind(), wanted);
            if (other != null) {
                if (isReserved(other)) {
                    refuseBuiltIn(wanted);
                    name = catalogue.freeName(wanted);
                } else if (!confirmReplace(wanted, storedCopyGoes)) {
                    name = catalogue.freeName(wanted);
                } else if (storedCopyGoes) {
                    StoredModels.remove(catalogue.getKind(), wanted);
                }
            }
            if (doc != null && !catalogue.isCircuitEntry(model)) {
                doc.keepModelInOtherCircuits(catalogue.getKind(), name);
            }
            String old = model.getCatalogueName();
            boolean renamed = doc != null && old != null && !old.equals(name) && catalogue.get(old) == model;
            List<CircuitDocument> apart = renamed ? doc.keepNameInOtherCircuits(catalogue.getKind(), old, name)
                    : new ArrayList<>();
            catalogue.register(name, model);
            model.setCatalogueName(name);
            if (renamed) {
                doc.renameModelInSubcircuits(catalogue.getKind(), old, name);
            }
            for (CircuitDocument d : apart) {
                d.simulator.updateModels();
            }
            StoredModels.changed(catalogue, model);
            return name;
        } finally {
            CircuitModels.bind(before);
        }
    }

    /** @return true for a model whose name the user cannot take */
    public static boolean isReserved(CatalogueModel model) {
        return ModelSpecCodec.isBuiltIn(model) || ModelSpecCodec.isInternal(model);
    }

    public static void refuseBuiltIn(String name) {
        Window.alert(Locale.LS("This name belongs to a built-in model:") + " " + name);
    }

    /**
     * Asks whether the model {@code name} may be replaced.
     *
     * @param storedCopyGoes true when the answer yes also deletes its copy saved across sessions
     */
    public static boolean confirmReplace(String name, boolean storedCopyGoes) {
        return Window.confirm(Locale.LS("A model with this name already exists:") + " " + name + ". "
                + (storedCopyGoes ? Locale.LS("Its copy saved across sessions will be deleted.") + " " : "")
                + Locale.LS("Replace it?"));
    }
}
