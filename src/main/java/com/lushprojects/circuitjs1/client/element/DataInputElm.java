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

package com.lushprojects.circuitjs1.client.element;

import com.lushprojects.circuitjs1.client.CircuitDocument;

import com.google.gwt.dom.client.Element;
import com.google.gwt.event.dom.client.ChangeEvent;
import com.google.gwt.event.dom.client.ChangeHandler;
import com.google.gwt.user.client.Window;
import com.google.gwt.user.client.ui.FileUpload;
import com.lushprojects.circuitjs1.client.StringTokenizer;
import com.lushprojects.circuitjs1.client.dialog.EditInfo;
import com.lushprojects.circuitjs1.client.element.waveform.Waveform;
import com.lushprojects.circuitjs1.client.util.Locale;

import java.util.ArrayList;
import java.util.HashMap;

public class DataInputElm extends RailElm {

    static class DataFileEntry {
        String fileName;
        ArrayList<Double> data;
    }

    ArrayList<Double> data;
    double sampleLength;
    double scaleFactor;
    double timeOffset;
    int fileNum;
    String fileName;
    final int FLAG_REPEAT = 1 << 8;

    // cache to preserve data when doing cut/paste, or undo/redo
    static int fileNumCounter = 1;
    static HashMap<Integer, DataFileEntry> dataFileMap = new HashMap<Integer, DataFileEntry>();

    public DataInputElm(CircuitDocument circuitDocument, int xx, int yy) {
        super(circuitDocument, xx, yy, Waveform.WF_AC);
        scaleFactor = 1;
        sampleLength = 1e-3;
    }

    public DataInputElm(CircuitDocument circuitDocument, int xa, int ya, int xb, int yb, int f,
                        StringTokenizer st) {
        super(circuitDocument, xa, ya, xb, yb, f, st);
        setOnlyWaveform(Waveform.WF_AC);
        sampleLength = Double.parseDouble(st.nextToken());
        scaleFactor = Double.parseDouble(st.nextToken());
        fileNum = Integer.parseInt(st.nextToken());

        DataFileEntry ent = dataFileMap.get(fileNum);
        if (ent != null) {
            fileName = ent.fileName;
            data = ent.data;
        }
    }

    double fmphase;

    @Override
    boolean hasSourceParams() {
        return false;
    }

    public String dump() {
        // add a file number to the dump so we can preserve the data when doing cut and paste, or undo/redo.
        // we don't save the entire file in the dump because it would be huge.
        if (data != null) {
            if (fileNum == 0)
                fileNum = fileNumCounter++;
            DataFileEntry ent = new DataFileEntry();
            ent.fileName = fileName;
            ent.data = data;
            dataFileMap.put(fileNum, ent);
        }
        return dumpValues(super.dump(), sampleLength, scaleFactor, fileNum);
    }

    public void reset() {
        timeOffset = 0;
    }

    /** [SP_AGA_03_13] labelled with its file name instead of a waveform circle */
    @Override
    String railLabel() {
        return fileName == null ? Locale.LS("No file") : fileName;
    }

    String getRailText() {
        return fileName == null ? Locale.LS("No file") : fileName;
    }

    boolean doesRepeat() {
        return (flags & FLAG_REPEAT) != 0;
    }

    public double getVoltage() {
        if (data == null || data.isEmpty())
            return 0;
        int ptr = max(0, (int) (timeOffset / sampleLength));
        if (ptr >= data.size()) {
            if (doesRepeat()) {
                ptr = 0;
                timeOffset = 0;
            } else
                ptr = data.size() - 1;
        }
        return data.get(ptr) * scaleFactor;
    }

    public void stepFinished() {
        if (!isDcAnalysis())
            timeOffset += simulator().timeStep;
    }

    @Override
    public double[] getUnsavedState() {
        return new double[] { timeOffset };
    }

    @Override
    public void setUnsavedState(double[] values) {
        timeOffset = values[0];
    }

    int getDumpType() {
        return 424;
    }

    public int getShortcut() {
        return 0;
    }

    public EditInfo getEditInfo(int n) {
        if (n == 0) {
            EditInfo ei = new EditInfo("", 0, -1, -1);
            final DataInputElm thisElm = this;
            final FileUpload file = new FileUpload();
            ei.widget = file;
            file.addChangeHandler(new ChangeHandler() {
                public void onChange(ChangeEvent event) {
                    // the file is read later, outside the dialog's own history step
                    getCircuitDocument().circuitEditor.pushLateEdit();
                    fileName = file.getFilename().replaceAll("^.*\\\\", "").replaceAll("\\.[^.]*$", "");
                    DataInputElm.fetchLoadFileData(thisElm, file.getElement());
                }
            });
            return ei;
        }
        if (n == 1)
            return new EditInfo("Scale Factor", scaleFactor);
        if (n == 2)
            return new EditInfo("Sample Length (s)", sampleLength);
        if (n == 3)
            return EditInfo.createCheckbox("Repeat", doesRepeat());
        return null;
    }

    public void setEditValue(int n, EditInfo ei) {
        if (n == 1)
            scaleFactor = ei.value;
        if (n == 2 && ei.value > 0)
            sampleLength = ei.value;
        if (n == 3)
            flags = ei.changeFlag(flags, FLAG_REPEAT);
    }

    // fetch data for a selected file
    static native String fetchLoadFileData(DataInputElm elm, Element uploadElement) /*-{
            var oFiles = uploadElement.files;
            if (oFiles.length >= 1) {
                        var reader = new FileReader();
                        reader.onload = function(e) {
                                var text = reader.result;
                                elm.@com.lushprojects.circuitjs1.client.element.DataInputElm::doLoadCallback(Ljava/lang/String;Ljava/lang/String;)(text, oFiles[0].name);
                        };

                        reader.readAsText(oFiles[0]);
            }
        }-*/;

    void doLoadCallback(String s, String t) {
        // parse data file.  each line contains a single voltage value
        String arr[] = s.split("\r*\n");
        ArrayList<Double> read = new ArrayList<Double>();
        String unreadable = null;
        for (String line : arr) {
            line = line.trim();
            // skip blank lines and comments
            if (line.isEmpty() || line.charAt(0) == '#')
                continue;
            try {
                read.add(Double.parseDouble(line));
            } catch (NumberFormatException e) {
                if (unreadable == null)
                    unreadable = line;
            }
        }
        data = read;
        if (unreadable != null || read.isEmpty())
            Window.alert((unreadable == null ? Locale.LS("The file has no numbers.")
                    : "\u201c" + unreadable.substring(0, min(unreadable.length(), 40)) + "\u201d " + Locale.LS("is not a number"))
                    + "\n\n" + Locale.LS("A data file has one number per line, the voltage of a sample. Lines that start with # are comments."));
    }

    public void getInfo(String arr[]) {
        arr[0] = "data input";
        if (data == null) {
            arr[1] = "no file loaded";
            return;
        }
        arr[1] = "V = " + getVoltageText(getNodeVoltage(0));
        arr[2] = "pos = " + getUnitText(timeOffset, "s");
        double dur = data.size() * sampleLength;
        arr[3] = "dur = " + getUnitText(dur, "s");
    }

    public static void clearCache() {
        dataFileMap.clear();
    }

    @Override
    public double getHighestFrequency() {
        return 0; // the content of the file is not known
    }

    @Override
    public String getJsonTypeName() {
        return "DataInput";
    }

    @Override
    public java.util.Map<String, Object> getJsonProperties() {
        java.util.Map<String, Object> props = super.getJsonProperties();
        props.put("sample_length", getJsonUnitText(sampleLength, "s"));
        props.put("scale_factor", scaleFactor);
        props.put("repeat", doesRepeat());
        if (fileName != null)
            props.put("file_name", fileName);
        return props;
    }

    // [SP_AGA_01_05] exported but not applied: file_name is informational
    @Override
    public java.util.Set<String> getJsonReadOnlyProperties() {
        java.util.Set<String> keys = super.getJsonReadOnlyProperties();
        keys.add("file_name");
        return keys;
    }

    // [SP_AGA_03_03] keys getJsonProperties() writes only when they differ from these defaults
    @Override
    public java.util.Map<String, Object> getJsonConditionalProperties() {
        java.util.Map<String, Object> props = super.getJsonConditionalProperties();
        props.put("file_name", "");
        return props;
    }

    @Override
    public void applyJsonProperties(java.util.Map<String, Object> properties) {
        super.applyJsonProperties(properties);
        sampleLength = getJsonDouble(properties, "sample_length", sampleLength);
        scaleFactor = getJsonDouble(properties, "scale_factor", scaleFactor);
        // repeat is FLAG_REPEAT (also in _flags); the key wins when given
        if (getJsonBoolean(properties, "repeat", doesRepeat()))
            flags |= FLAG_REPEAT;
        else
            flags &= ~FLAG_REPEAT;
        // file_name is informational (data lives in the file map)
    }

    @Override
    boolean writeSpice(SpiceSheet sheet) {
        return false; // the signal comes from outside the circuit
    }
}
