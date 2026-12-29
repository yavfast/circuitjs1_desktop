package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.dialog.ExportAsSpiceDialog;
import com.lushprojects.circuitjs1.client.element.SpiceNetlist;
import com.google.gwt.user.client.ui.DialogBox;
import com.lushprojects.circuitjs1.client.dialog.AboutBox;
import com.lushprojects.circuitjs1.client.dialog.Dialog;
import com.lushprojects.circuitjs1.client.dialog.EditCompositeModelDialog;
import com.lushprojects.circuitjs1.client.dialog.EditDialog;
import com.lushprojects.circuitjs1.client.dialog.EditDiodeModelDialog;
import com.lushprojects.circuitjs1.client.dialog.EditOptions;
import com.lushprojects.circuitjs1.client.dialog.EditTransistorModelDialog;
import com.lushprojects.circuitjs1.client.dialog.Editable;
import com.lushprojects.circuitjs1.client.dialog.ExportAsImageDialog;
import com.lushprojects.circuitjs1.client.dialog.ExportAsJsonDialog;
import com.lushprojects.circuitjs1.client.dialog.ExportAsTextDialog;
import com.lushprojects.circuitjs1.client.dialog.ExportAsUrlDialog;
import com.lushprojects.circuitjs1.client.dialog.HelpDialog;
import com.lushprojects.circuitjs1.client.dialog.ImportFromTextDialog;
import com.lushprojects.circuitjs1.client.dialog.ModelManagerDialog;
import com.lushprojects.circuitjs1.client.dialog.LicenseDialog;
import com.lushprojects.circuitjs1.client.dialog.McpServerDialog;
import com.lushprojects.circuitjs1.client.dialog.ModDialog;
import com.lushprojects.circuitjs1.client.dialog.ScopePropertiesDialog;
import com.lushprojects.circuitjs1.client.dialog.DuplicateDialog;
import com.lushprojects.circuitjs1.client.dialog.RunForDialog;
import com.lushprojects.circuitjs1.client.dialog.SearchDialog;
import com.lushprojects.circuitjs1.client.dialog.ShortcutsDialog;
import com.lushprojects.circuitjs1.client.dialog.SliderDialog;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.DiodeElm;
import com.lushprojects.circuitjs1.client.element.TransistorElm;

public class DialogManager extends BaseCirSimDelegate {

    DialogBox activeDialog;

    protected DialogManager(BaseCirSim cirSim) {
        super(cirSim);
    }

    boolean dialogIsShowing() {
        return activeDialog != null && activeDialog.isShowing();
    }

    Dialog getShowingDialog() {
        if (activeDialog instanceof Dialog) {
            return (Dialog) activeDialog;
        }
        return null;
    }

    public void closeDialog() {
        Dialog dialog = getShowingDialog();
        if (dialog != null && dialog.isShowing()) {
            dialog.closeDialog();
        }
        activeDialog = null;
    }

    void resetEditDialog() {
        DialogBox dialog = getShowingDialog();
        if (dialog instanceof EditDialog) {
            ((EditDialog)dialog).resetDialog();
        }
    }

    void showHelpDialog() {
        activeDialog = new HelpDialog();
    }

    void showLicenseDialog() {
        activeDialog = new LicenseDialog();
    }

    void showAboutBox() {
        new AboutBox(circuitjs1.versionString);
    }

    void showModDialog() {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new ModDialog(cirSim);
    }

    void showImportFromTextDialog() {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new ImportFromTextDialog(cirSim);
    }

    void showShortcutsDialog() {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new ShortcutsDialog(cirSim);
        activeDialog.show();
    }

    void showModelManagerDialog() {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new ModelManagerDialog(cirSim);
        activeDialog.show();
    }

    public void showExportAsSpiceDialog(SpiceNetlist netlist) {
        activeDialog = new ExportAsSpiceDialog(netlist);
        activeDialog.show();
    }

    /**
     * [SP_SHM_02_09] Opens the editor of a model above the model manager, which is the dialog in
     * use again when the editor closes.
     *
     * @param closed runs when the editor closes
     */
    public void editModel(CatalogueModel model, CircuitDocument document, Runnable closed) {
        CirSim cirSim = (CirSim) this.cirSim;
        final Dialog manager = getShowingDialog();
        if (model instanceof SimulationContextAware) {
            ((SimulationContextAware) model).setSimulationContext(document);
        }
        Dialog editor;
        if (model instanceof DiodeModel) {
            if (((DiodeModel) model).isSimple()) {
                ((DiodeModel) model).setForwardVoltage();
            }
            editor = new EditDiodeModelDialog((DiodeModel) model, cirSim, null);
            editor.show();
        } else if (model instanceof TransistorModel) {
            editor = new EditTransistorModelDialog((TransistorModel) model, cirSim, null);
            editor.show();
        } else if (model instanceof CustomCompositeModel) {
            showEditCompositeModelDialog((CustomCompositeModel) model);
            editor = getShowingDialog();
        } else {
            editor = new EditDialog((Editable) model, cirSim);
            editor.show();
        }
        activeDialog = editor;
        editor.addCloseHandler(event -> {
            if (manager != null && manager.isShowing()) {
                activeDialog = manager;
            }
            closed.run();
        });
    }

    void showSearchDialog() {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new SearchDialog(cirSim);
        activeDialog.show();
    }

    /** [SP_MCP_02_04] the MCP server info dialog (Options → "MCP Server..."). */
    void showMcpServerDialog() {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new McpServerDialog(cirSim.mcpServerStatus, cirSim.clipboardManager::copyText);
        activeDialog.show();
    }

    /** [SP_APC_02_09] asks for a time span and starts a user run (toolbar "Run for..."). */
    void showRunForDialog() {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new RunForDialog(cirSim.lastRunForSpan, cirSim::runFor);
        activeDialog.show();
    }

    /** [SP_EDI_02_12] asks for the copies of the selection (Edit → "Duplicate Multiple..."). */
    void showDuplicateDialog(int dy, DuplicateDialog.Copier copier) {
        activeDialog = new DuplicateDialog(dy, copier);
        activeDialog.show();
    }

    void showEditOptionsDialog() {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new EditDialog(new EditOptions(cirSim), cirSim);
        activeDialog.show();
    }

    public void showEditElementDialog(Editable editable) {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new EditDialog(editable, cirSim);
        activeDialog.show();
    }

    void showSliderDialog(CircuitElm ce) {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new SliderDialog(ce, cirSim);
        activeDialog.show();
    }

    void showExportAsUrlDialog(String dump) {
        activeDialog = new ExportAsUrlDialog(dump, DesktopOpen.linkAddress(),
                DesktopOpen.isDesktop() ? DesktopOpen.MAX_LINK_LENGTH : 0);
        activeDialog.show();
    }

    void showExportAsTextDialog(String dump) {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new ExportAsTextDialog(cirSim, dump);
        activeDialog.show();
    }

    void showExportAsJsonDialog(String dump) {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new ExportAsJsonDialog(cirSim, dump);
        activeDialog.show();
    }

    void showExportAsImageDialog(int type) {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new ExportAsImageDialog(cirSim, type);
        activeDialog.show();
    }

    public void showEditCompositeModelDialog(CustomCompositeModel model) {
        CirSim cirSim = (CirSim) this.cirSim;
        EditCompositeModelDialog dlg = new EditCompositeModelDialog(cirSim);
        if (model != null) {
            dlg.setModel(model);
        } else if (!dlg.createModel()) {
            return;
        }
        dlg.createDialog();
        activeDialog = dlg;
        activeDialog.show();
    }

    ScopePropertiesDialog showScopePropertiesDialog(Scope scope) {
        CirSim cirSim = (CirSim) this.cirSim;
        ScopePropertiesDialog properties = new ScopePropertiesDialog(cirSim, scope);
        activeDialog = properties;
        return properties;
    }

    public void showEditDiodeModelDialog(DiodeModel dm, DiodeElm de) {
        CirSim cirSim = (CirSim) this.cirSim;
        EditDialog editDialog = new EditDiodeModelDialog(dm, cirSim, de);
        editDialog.show();
    }

    public void showEditTransistorModelDialog(TransistorModel dm, TransistorElm te) {
        CirSim cirSim = (CirSim) this.cirSim;
        EditDialog editDialog = new EditTransistorModelDialog(dm, cirSim, te);
        editDialog.show();
    }
}
