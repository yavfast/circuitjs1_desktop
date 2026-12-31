package com.lushprojects.circuitjs1.client.dialog;

import com.google.gwt.core.client.Scheduler;
import com.google.gwt.dom.client.Document;
import com.google.gwt.dom.client.Element;
import com.google.gwt.event.dom.client.MouseDownEvent;
import com.google.gwt.event.dom.client.MouseUpEvent;
import com.google.gwt.event.logical.shared.ResizeEvent;
import com.google.gwt.event.logical.shared.ResizeHandler;
import com.google.gwt.user.client.Event;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.DialogBox;
import com.google.gwt.user.client.ui.Label;
import com.google.gwt.user.client.ui.Widget;
import com.lushprojects.circuitjs1.client.CirSim;
import com.lushprojects.circuitjs1.client.CircuitDocument;
import com.lushprojects.circuitjs1.client.DocumentScope;
import com.lushprojects.circuitjs1.client.OptionsManager;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class Dialog extends DialogBox {

    private enum HorizontalAnchor {
        LEFT,
        RIGHT
    }

    private enum VerticalAnchor {
        TOP,
        BOTTOM
    }

    private static boolean resizeHandlerInstalled;
    private static final Set<Dialog> showingDialogs = new HashSet<>();

    boolean closeOnEnter;
    /** What the dialog could not take over; a dialog with number fields adds it above its buttons. */
    final Label problemLabel = new Label();
    boolean positionRestored = false;

    private boolean positionExplicitlySet = false;
    private HorizontalAnchor horizontalAnchor = HorizontalAnchor.LEFT;
    private VerticalAnchor verticalAnchor = VerticalAnchor.TOP;
    private int horizontalAnchorOffsetPx = 0;
    private int verticalAnchorOffsetPx = 0;

    // Position at the start of a drag: a click on the caption also ends in endDragging
    private int dragStartLeft;
    private int dragStartTop;

    private boolean collapsed = false;
    private Element collapseToggleElement;

    public Dialog() {
        this(false, true);
    }

    public Dialog(boolean autoHide, boolean modal) {
        super(autoHide, modal);
        closeOnEnter = true;
        problemLabel.setStyleName("dialogProblem");
        problemLabel.setVisible(false);
        loadPosition();
        loadCollapsedState();
    }

    @Override
    public void setPopupPosition(int left, int top) {
        positionExplicitlySet = true;
        super.setPopupPosition(left, top);
    }

    @Override
    public void show() {
        // PopupPanel.show() re-applies its current position (0,0 at first) through setPopupPosition;
        // that is not a position set by the owner
        boolean explicit = positionExplicitlySet;
        super.show();
        positionExplicitlySet = explicit;
        registerShowingDialog(this);

        // Wait until it is attached and has measured size.
        Scheduler.get().scheduleDeferred(() -> {
            ensureInitialPosition();
            clampIntoViewport();
            updateAnchorsFromCurrentPosition();
            ensureCollapseToggle();
            applyCollapsedState();
        });
    }

    @Override
    protected void beginDragging(MouseDownEvent event) {
        dragStartLeft = getPopupLeft();
        dragStartTop = getPopupTop();
        super.beginDragging(event);
    }

    @Override
    protected void endDragging(MouseUpEvent event) {
        super.endDragging(event);
        if (getPopupLeft() == dragStartLeft && getPopupTop() == dragStartTop) {
            return;
        }
        clampIntoViewport();
        updateAnchorsFromCurrentPosition();
        savePosition();
        positionRestored = true;
    }

    public void closeDialog() {
        hide();
    }

    @Override
    public void hide(boolean autoClosed) {
        saveCollapsedState();
        unregisterShowingDialog(this);
        super.hide(autoClosed);
    }

    public void enterPressed() {
        if (closeOnEnter && apply()) {
            closeDialog();
        }
    }

    /**
     * [SP_EIC_02_08] Runs an edit in the document the dialog was opened in, also when another tab is
     * visible: the modified flag, the analysis, sliders and model names are that document's. When it
     * was closed there is nothing to edit, and the dialog closes.
     */
    void inDocument(CirSim sim, CircuitDocument document, Runnable edit) {
        if (sim.documentManager.getDocuments().contains(document)) {
            DocumentScope.run(sim, document, edit);
        } else {
            closeDialog();
        }
    }

    /**
     * Takes over what was typed.
     *
     * @return false when something was not taken over: the dialog tells it and stays open
     */
    boolean apply() {
        return true;
    }

    /** [SP_EIC_02_07] Shows a line for each problem, or nothing for an empty list, which gives true. */
    boolean showProblems(List<String> problems) {
        problemLabel.setText(String.join("\n", problems));
        problemLabel.setVisible(!problems.isEmpty());
        if (!problems.isEmpty()) {
            Scheduler.get().scheduleDeferred(this::clampIntoViewport);
        }
        return problems.isEmpty();
    }

    static String unreadable(EditInfo ei, String text) {
        return ei.getPlainName() + ": \u201c" + text + "\u201d " + Locale.LS("is not a number");
    }

    protected String getOptionPrefix() {
        return null;
    }

    /** @return true when the user chose the position, in this session or an earlier one */
    public boolean isPositionRestored() {
        return positionRestored;
    }

    // Called only for a position the user chose; a default place is not stored
    private void savePosition() {
        String optionPrefix = getOptionPrefix();
        if (optionPrefix != null) {
            int left = getPopupLeft();
            int top = getPopupTop();
            String posKey = OptionsManager.getPrefixedKey(optionPrefix, "pos");
            OptionsManager.setOptionInStorage(posKey, left + "," + top);
        }
    }

    private void loadPosition() {
        positionRestored = false;
        String optionPrefix = getOptionPrefix();
        if (optionPrefix != null) {
            String posKey = OptionsManager.getPrefixedKey(optionPrefix, "pos");
            String posStr = OptionsManager.getOptionFromStorage(posKey, null);
            if (posStr != null) {
                try {
                    String[] parts = posStr.split(",");
                    if (parts.length == 2) {
                        int left = Integer.parseInt(parts[0]);
                        int top = Integer.parseInt(parts[1]);
                        if (left == 0 && top == 0) {
                            return; // written by earlier versions for dialogs never placed
                        }
                        // Don't treat restored position as an explicit caller-set position.
                        super.setPopupPosition(left, top);
                        positionRestored = true;
//                        Log.log("Restore position: ", posStr);
                    }
                } catch (NumberFormatException e) {
                    // Ignore if the position is not in the correct format
                }
            }
        }
    }

    private void ensureInitialPosition() {
        // If we don't have a persisted position and nobody positioned us explicitly,
        // default to centered instead of top-left.
        if (positionRestored || positionExplicitlySet) {
            return;
        }

        int dialogWidth = getOffsetWidth();
        int dialogHeight = getOffsetHeight();
        int clientWidth = Window.getClientWidth();
        int clientHeight = Window.getClientHeight();

        int left = Math.max(0, (clientWidth - dialogWidth) / 2);
        int top = Math.max(0, (clientHeight - dialogHeight) / 2);
        super.setPopupPosition(left, top);
    }

    /** A dialog calls it after its content changed height, so that its buttons stay inside the window. */
    protected void contentResized() {
        clampIntoViewport();
    }

    private void clampIntoViewport() {
        int dialogWidth = getOffsetWidth();
        int dialogHeight = getOffsetHeight();
        int clientWidth = Window.getClientWidth();
        int clientHeight = Window.getClientHeight();

        if (dialogWidth <= 0 || dialogHeight <= 0 || clientWidth <= 0 || clientHeight <= 0) {
            return;
        }

        int maxLeft = Math.max(0, clientWidth - dialogWidth);
        int maxTop = Math.max(0, clientHeight - dialogHeight);

        int clampedLeft = Math.max(0, Math.min(getPopupLeft(), maxLeft));
        int clampedTop = Math.max(0, Math.min(getPopupTop(), maxTop));

        if (clampedLeft != getPopupLeft() || clampedTop != getPopupTop()) {
            super.setPopupPosition(clampedLeft, clampedTop);
        }
    }

    private void updateAnchorsFromCurrentPosition() {
        int dialogWidth = getOffsetWidth();
        int dialogHeight = getOffsetHeight();
        int clientWidth = Window.getClientWidth();
        int clientHeight = Window.getClientHeight();

        if (dialogWidth <= 0 || dialogHeight <= 0 || clientWidth <= 0 || clientHeight <= 0) {
            return;
        }

        int left = getPopupLeft();
        int top = getPopupTop();

        int right = Math.max(0, clientWidth - (left + dialogWidth));
        int bottom = Math.max(0, clientHeight - (top + dialogHeight));

        if (left <= right) {
            horizontalAnchor = HorizontalAnchor.LEFT;
            horizontalAnchorOffsetPx = Math.max(0, left);
        } else {
            horizontalAnchor = HorizontalAnchor.RIGHT;
            horizontalAnchorOffsetPx = right;
        }

        if (top <= bottom) {
            verticalAnchor = VerticalAnchor.TOP;
            verticalAnchorOffsetPx = Math.max(0, top);
        } else {
            verticalAnchor = VerticalAnchor.BOTTOM;
            verticalAnchorOffsetPx = bottom;
        }
    }

    private void applyAnchorsAfterResize() {
        int dialogWidth = getOffsetWidth();
        int dialogHeight = getOffsetHeight();
        int clientWidth = Window.getClientWidth();
        int clientHeight = Window.getClientHeight();

        if (dialogWidth <= 0 || dialogHeight <= 0 || clientWidth <= 0 || clientHeight <= 0) {
            return;
        }

        int left;
        if (horizontalAnchor == HorizontalAnchor.LEFT) {
            left = horizontalAnchorOffsetPx;
        } else {
            left = clientWidth - dialogWidth - horizontalAnchorOffsetPx;
        }

        int top;
        if (verticalAnchor == VerticalAnchor.TOP) {
            top = verticalAnchorOffsetPx;
        } else {
            top = clientHeight - dialogHeight - verticalAnchorOffsetPx;
        }

        super.setPopupPosition(left, top);
        clampIntoViewport();
    }

    private static void registerShowingDialog(Dialog dialog) {
        showingDialogs.add(dialog);
        ensureResizeHandler();
    }

    private static void unregisterShowingDialog(Dialog dialog) {
        showingDialogs.remove(dialog);
    }

    private static void ensureResizeHandler() {
        if (resizeHandlerInstalled) {
            return;
        }
        resizeHandlerInstalled = true;
        Window.addResizeHandler(new ResizeHandler() {
            @Override
            public void onResize(ResizeEvent event) {
                // Defer to let layout settle and dialog sizes update.
                Scheduler.get().scheduleDeferred(() -> {
                    for (Dialog dlg : showingDialogs) {
                        if (dlg != null && dlg.isShowing()) {
                            dlg.applyAnchorsAfterResize();
                        }
                    }
                });
            }
        });
    }

    private void ensureCollapseToggle() {
        if (collapseToggleElement != null) {
            updateCollapseToggleText();
            return;
        }

        // DialogBox caption is usually the first child with class containing "Caption".
        Element caption = findCaptionElement();
        if (caption == null) {
            return;
        }

        Element toggle = Document.get().createSpanElement();
        toggle.setInnerText("-");
        toggle.getStyle().setProperty("cursor", "pointer");
        toggle.getStyle().setProperty("float", "right");
        toggle.getStyle().setProperty("paddingLeft", "8px");

        caption.appendChild(toggle);
        collapseToggleElement = toggle;

        Event.sinkEvents(toggle, Event.ONCLICK);
        Event.setEventListener(toggle, evt -> {
            if (evt.getTypeInt() == Event.ONCLICK) {
                setCollapsed(!collapsed);
            }
        });

        updateCollapseToggleText();
    }

    private Element findCaptionElement() {
        Element root = getElement();
        for (int i = 0; i < root.getChildCount(); i++) {
            com.google.gwt.dom.client.Node node = root.getChild(i);
            if (node instanceof Element) {
                Element el = (Element) node;
                String className = el.getClassName();
                if (className != null && className.contains("Caption")) {
                    return el;
                }
            }
        }
        return null;
    }

    private void setCollapsed(boolean collapsed) {
        this.collapsed = collapsed;
        applyCollapsedState();
        updateCollapseToggleText();
        saveCollapsedState();

        Scheduler.get().scheduleDeferred(() -> {
            clampIntoViewport();
            updateAnchorsFromCurrentPosition();
        });
    }

    private void applyCollapsedState() {
        Widget content = getWidget();
        if (content != null) {
            content.setVisible(!collapsed);
        }
    }

    private void updateCollapseToggleText() {
        if (collapseToggleElement == null) {
            return;
        }
        collapseToggleElement.setInnerText(collapsed ? "+" : "-");
    }

    private void loadCollapsedState() {
        collapsed = false;
        String optionPrefix = getOptionPrefix();
        if (optionPrefix == null) {
            return;
        }
        String key = OptionsManager.getPrefixedKey(optionPrefix, "collapsed");
        String val = OptionsManager.getOptionFromStorage(key, null);
        if (val == null) {
            return;
        }
        collapsed = "1".equals(val) || "true".equalsIgnoreCase(val);
    }

    private void saveCollapsedState() {
        String optionPrefix = getOptionPrefix();
        if (optionPrefix == null) {
            return;
        }
        String key = OptionsManager.getPrefixedKey(optionPrefix, "collapsed");
        OptionsManager.setOptionInStorage(key, collapsed ? "1" : "0");
    }
}

