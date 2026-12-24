/*    
    Copyright (C) Paul Falstad and Iain Sharp
    
    This file is part of CircuitJS1.

    CircuitJS1 is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 2 of the License, or
    (at your option) any later version.

    CircuitJS1 is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with CircuitJS1.  If not, see <http://www.gnu.org/licenses/>.
*/

package com.lushprojects.circuitjs1.client;

import com.google.gwt.event.dom.client.ChangeEvent;
import com.google.gwt.event.dom.client.ChangeHandler;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.FileUpload;
import com.lushprojects.circuitjs1.client.io.CircuitContentTest;
import com.lushprojects.circuitjs1.client.io.CircuitFormatRegistry;
import com.lushprojects.circuitjs1.client.io.ImportReport;
import com.lushprojects.circuitjs1.client.util.Locale;

public class LoadFile extends FileUpload implements ChangeHandler {

    final BaseCirSim sim;

    static LoadFile sLoadFile;

    static public native boolean isSupported() /*-{
        return !!($wnd.File && $wnd.FileReader);
    }-*/;

    public static void doLoadCallback(String s, String t, String path) {
        sLoadFile.doLoad(s, t, path);
    }

    /**
     * @param s    the file's text
     * @param t    the file's name
     * @param path the file's path, or null when unknown
     */
    public void doLoad(String s, String t, String path) {
        // Check if we should create a new tab
        boolean createNewTab = true;
        if (sim.getActiveDocument().simulator.elmList.isEmpty() && 
            !sim.getActiveDocument().circuitInfo.isModified() &&
            (sim.getActiveDocument().circuitInfo.fileName == null || sim.getActiveDocument().circuitInfo.fileName.isEmpty())) {
            createNewTab = false;
        }

        if (createNewTab) {
            CircuitDocument newDoc = sim.documentManager.createDocument();
            sim.documentManager.setActiveDocument(newDoc);
        }

        ImportReport report = new ImportReport().userLoad();
        sim.getActiveDocument().circuitLoader.readCircuit(s, null, 0, report);
        // [SP_IOF_02_07] the XML of newer Falstad versions is only read: the importer has told what is
        // missing, and Save asks for a name because this program writes another format
        boolean readOnly = CircuitFormatRegistry.detectFormatOrDefault(s).isReadOnly();
        // [SP_FBR_02_05] a file that was not read whole must not be overwritten by Save
        // (U+FFFD: the file is not UTF-8, some characters are lost)
        boolean complete = !report.isIncomplete() && s.indexOf('\uFFFD') < 0
                && (s.trim().isEmpty() || CircuitContentTest.isCircuit(s));

        // After opening a file, undo history should apply to edits within the loaded circuit,
        // not revert back to any pre-load placeholder (often an empty circuit).
        sim.getActiveDocument().undoManager.resetAndSeedFromCurrentCircuit();
        sim.enableUndoRedo();

        // Ensure keyboard shortcuts (element add shortcuts, delete, etc.) work immediately.
        if (sim.renderer.getCanvas() != null) {
            sim.renderer.getCanvas().setFocus(true);
        }

        sim.createNewLoadFile(complete && !readOnly ? path : null, t, s);
        sim.setCircuitTitle(t);
        sim.setLastFileName(t);
        sim.setUnsavedChanges(false);
        if (!complete && !readOnly && PathFileAdapter.isAvailable()) {
            Window.alert(Locale.LS("Part of this file could not be read. To protect it, Save will ask for a file name."));
        }
    }

    LoadFile(BaseCirSim s) {
        super();
        sim = s;
        this.setName("Import");
        this.getElement().setId("LoadFileElement");
        this.addChangeHandler(this);
        this.addStyleName("offScreen");
        sLoadFile = this;
    }


    public void onChange(ChangeEvent e) {
        doLoad();
    }

    public native void click()/*-{
		$doc.getElementById("LoadFileElement").click();
	}-*/;

    static public native void doLoad() /*-{
        var input = $doc.getElementById("LoadFileElement");
        var oFiles = input.files,
        nFiles = oFiles.length;
        if (nFiles>=1) {
            if (oFiles[0].size >= 2000000)
                alert("File too large!");
            else {
            // taken before the asynchronous read: another file may be picked meanwhile.
            // NW.js gives the real path on the File object; a browser has only the faked value
            var name = oFiles[0].name, path = oFiles[0].path || input.value;
            var reader = new FileReader();
            reader.onload = function(e) {
                var text = reader.result;
                @com.lushprojects.circuitjs1.client.LoadFile::doLoadCallback(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)(text, name, path);
            };

            reader.readAsText(oFiles[0]);
            }
        }
    }-*/;

}
