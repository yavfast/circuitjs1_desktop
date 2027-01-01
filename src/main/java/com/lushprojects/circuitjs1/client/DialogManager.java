package com.lushprojects.circuitjs1.client;

import jsinterop.annotations.JsMethod;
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
import com.lushprojects.circuitjs1.client.dialog.PromptDialog;
import com.lushprojects.circuitjs1.client.element.CircuitElm;
import com.lushprojects.circuitjs1.client.element.DiodeElm;
import com.lushprojects.circuitjs1.client.element.TransistorElm;
import com.lushprojects.circuitjs1.client.util.Locale;

public class DialogManager extends BaseCirSimDelegate {

    DialogBox activeDialog;

    protected DialogManager(BaseCirSim cirSim) {
        super(cirSim);
    }

    /**
     * [SP_DSH_02_04] The prompt of a close request of the window. It is kept apart from the open
     * dialog: the request comes from outside the page, over whatever is open, and must not take
     * that dialog's place.
     */
    private PromptDialog closePrompt;

    boolean dialogIsShowing() {
        return (activeDialog != null && activeDialog.isShowing()) || isClosePromptShowing();
    }

    boolean isClosePromptShowing() {
        return closePrompt != null && closePrompt.isShowing();
    }

    /**
     * [SP_DSH_02_04] "The page's prompt": Cancel keeps the window, Discard closes it. While it is
     * shown another request opens no second prompt.
     */
    void showClosePrompt(Runnable onDiscard, Runnable onCancel) {
        if (isClosePromptShowing()) {
            return;
        }
        closePrompt = new PromptDialog(Locale.LS("Close the Window"),
                Locale.LS("There are unsaved changes. Close the window and lose them?"),
                Locale.LS("Discard Changes"), onDiscard, Locale.LS("Cancel"), onCancel);
        closePrompt.show();
    }

    /** A message of the page with an OK button; it takes the place of the open dialog. */
    void showNotice(String title, String message) {
        showNotice(title, message, null);
    }

    /** {@link #showNotice(String, String)}; {@code after} runs once the message is closed, however it is. */
    void showNotice(String title, String message, Runnable after) {
        closeDialog();
        PromptDialog notice = new PromptDialog(title, message, Locale.LS("OK"), after, null, null);
        activeDialog = notice;
        notice.show();
    }

    /** The dialog in front, the one the Escape and Enter keys go to. */
    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    Dialog getShowingDialog() {
        if (isClosePromptShowing()) {
            return closePrompt;
        }
        if (activeDialog instanceof Dialog) {
            return (Dialog) activeDialog;
        }
        return null;
    }

    /** The open dialog of the slot; the close prompt, which shows over it, is not it. */
    private Dialog openDialog() {
        return activeDialog instanceof Dialog ? (Dialog) activeDialog : null;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void closeDialog() {
        Dialog dialog = openDialog();
        if (dialog != null && dialog.isShowing()) {
            dialog.closeDialog();
        }
        activeDialog = null;
    }

    void resetEditDialog() {
        DialogBox dialog = openDialog();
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

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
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
        final Dialog manager = openDialog();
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
            editor = openDialog();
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

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    public void showEditElementDialog(Editable editable) {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new EditDialog(editable, cirSim);
        activeDialog.show();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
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

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    void showExportAsTextDialog(String dump) {
        CirSim cirSim = (CirSim) this.cirSim;
        activeDialog = new ExportAsTextDialog(cirSim, dump);
        activeDialog.show();
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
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

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
    ScopePropertiesDialog showScopePropertiesDialog(Scope scope) {
        CirSim cirSim = (CirSim) this.cirSim;
        ScopePropertiesDialog properties = new ScopePropertiesDialog(cirSim, scope);
        activeDialog = properties;
        return properties;
    }

    @JsMethod // kept on the object for the live tests [SP_PLT_02_07]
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
