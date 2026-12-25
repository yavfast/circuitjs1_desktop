package com.lushprojects.circuitjs1.client;

import com.lushprojects.circuitjs1.client.element.*;

public class CircuitElmCreator {

    public static CircuitElm createCe(CircuitDocument doc, int tint, int x1, int y1, int x2, int y2, int f,
            StringTokenizer st) {
        switch (tint) {
            case 'A':
                return new AntennaElm(doc, x1, y1, x2, y2, f, st);
            case 'I':
                return new InverterElm(doc, x1, y1, x2, y2, f, st);
            case 'L':
                return new LogicInputElm(doc, x1, y1, x2, y2, f, st);
            case 'M':
                return new LogicOutputElm(doc, x1, y1, x2, y2, f, st);
            case 'O':
                return new OutputElm(doc, x1, y1, x2, y2, f, st);
            case 'R':
                return new RailElm(doc, x1, y1, x2, y2, f, st);
            case 'S':
                return new Switch2Elm(doc, x1, y1, x2, y2, f, st);
            case 'T':
                return new TransformerElm(doc, x1, y1, x2, y2, f, st);
            case 'a':
                return new OpAmpElm(doc, x1, y1, x2, y2, f, st);
            case 'b':
                return new BoxElm(doc, x1, y1, x2, y2, f, st);
            case 'c':
                return new CapacitorElm(doc, x1, y1, x2, y2, f, st);
            case 'd':
                return new DiodeElm(doc, x1, y1, x2, y2, f, st);
            case 'f':
                return new MosfetElm(doc, x1, y1, x2, y2, f, st);
            case 'g':
                return new GroundElm(doc, x1, y1, x2, y2, f, st);
            case 'i':
                return new CurrentElm(doc, x1, y1, x2, y2, f, st);
            case 'j':
                return new JfetElm(doc, x1, y1, x2, y2, f, st);
            case 'l':
                return new InductorElm(doc, x1, y1, x2, y2, f, st);
            case 'm':
                return new MemristorElm(doc, x1, y1, x2, y2, f, st);
            case 'n':
                return new NoiseElm(doc, x1, y1, x2, y2, f, st);
            case 'p':
                return new ProbeElm(doc, x1, y1, x2, y2, f, st);
            case 'r':
                return new ResistorElm(doc, x1, y1, x2, y2, f, st);
            case 's':
                return new SwitchElm(doc, x1, y1, x2, y2, f, st);
            case 't':
                return new TransistorElm(doc, x1, y1, x2, y2, f, st);
            case 'v':
                return new VoltageElm(doc, x1, y1, x2, y2, f, st);
            case 'w':
                return new WireElm(doc, x1, y1, x2, y2, f, st);
            case 'x':
                return new TextElm(doc, x1, y1, x2, y2, f, st);
            case 'z':
                return new ZenerElm(doc, x1, y1, x2, y2, f, st);
            case 150:
                return new AndGateElm(doc, x1, y1, x2, y2, f, st);
            case 151:
                return new NandGateElm(doc, x1, y1, x2, y2, f, st);
            case 152:
                return new OrGateElm(doc, x1, y1, x2, y2, f, st);
            case 153:
                return new NorGateElm(doc, x1, y1, x2, y2, f, st);
            case 154:
                return new XorGateElm(doc, x1, y1, x2, y2, f, st);
            case 155:
                return new DFlipFlopElm(doc, x1, y1, x2, y2, f, st);
            case 156:
                return new JKFlipFlopElm(doc, x1, y1, x2, y2, f, st);
            case 157:
                return new SevenSegElm(doc, x1, y1, x2, y2, f, st);
            case 158:
                return new VCOElm(doc, x1, y1, x2, y2, f, st);
            case 159:
                return new AnalogSwitchElm(doc, x1, y1, x2, y2, f, st);
            case 160:
                return new AnalogSwitch2Elm(doc, x1, y1, x2, y2, f, st);
            case 161:
                return new PhaseCompElm(doc, x1, y1, x2, y2, f, st);
            case 162:
                return new LEDElm(doc, x1, y1, x2, y2, f, st);
            case 163:
                return new RingCounterElm(doc, x1, y1, x2, y2, f, st);
            case 164:
                return new CounterElm(doc, x1, y1, x2, y2, f, st);
            case 165:
                return new TimerElm(doc, x1, y1, x2, y2, f, st);
            case 166:
                return new DACElm(doc, x1, y1, x2, y2, f, st);
            case 167:
                return new ADCElm(doc, x1, y1, x2, y2, f, st);
            case 168:
                return new LatchElm(doc, x1, y1, x2, y2, f, st);
            case 169:
                return new TappedTransformerElm(doc, x1, y1, x2, y2, f, st);
            case 170:
                return new SweepElm(doc, x1, y1, x2, y2, f, st);
            case 171:
                return new TransLineElm(doc, x1, y1, x2, y2, f, st);
            case 172:
                return new VarRailElm(doc, x1, y1, x2, y2, f, st);
            case 173:
                return new TriodeElm(doc, x1, y1, x2, y2, f, st);
            case 174:
                return new PotElm(doc, x1, y1, x2, y2, f, st);
            case 175:
                return new TunnelDiodeElm(doc, x1, y1, x2, y2, f, st);
            case 176:
                return new VaractorElm(doc, x1, y1, x2, y2, f, st);
            case 177:
                return new SCRElm(doc, x1, y1, x2, y2, f, st);
            case 178:
                return new RelayElm(doc, x1, y1, x2, y2, f, st);
            case 179:
                return new CC2Elm(doc, x1, y1, x2, y2, f, st);
            case 180:
                return new TriStateElm(doc, x1, y1, x2, y2, f, st);
            case 181:
                return new LampElm(doc, x1, y1, x2, y2, f, st);
            case 182:
                return new SchmittElm(doc, x1, y1, x2, y2, f, st);
            case 183:
                return new InvertingSchmittElm(doc, x1, y1, x2, y2, f, st);
            case 184:
                return new MultiplexerElm(doc, x1, y1, x2, y2, f, st);
            case 185:
                return new DeMultiplexerElm(doc, x1, y1, x2, y2, f, st);
            case 186:
                return new PisoShiftElm(doc, x1, y1, x2, y2, f, st);
            case 187:
                return new SparkGapElm(doc, x1, y1, x2, y2, f, st);
            case 188:
                return new SeqGenElm(doc, x1, y1, x2, y2, f, st);
            case 189:
                return new SipoShiftElm(doc, x1, y1, x2, y2, f, st);
            case 193:
                return new TFlipFlopElm(doc, x1, y1, x2, y2, f, st);
            case 194:
                return new MonostableElm(doc, x1, y1, x2, y2, f, st);
            case 195:
                return new HalfAdderElm(doc, x1, y1, x2, y2, f, st);
            case 196:
                return new FullAdderElm(doc, x1, y1, x2, y2, f, st);
            case 197:
                return new SevenSegDecoderElm(doc, x1, y1, x2, y2, f, st);
            case 200:
                return new AMElm(doc, x1, y1, x2, y2, f, st);
            case 201:
                return new FMElm(doc, x1, y1, x2, y2, f, st);
            case 203:
                return new DiacElm(doc, x1, y1, x2, y2, f, st);
            case 206:
                return new TriacElm(doc, x1, y1, x2, y2, f, st);
            case 207:
                return new LabeledNodeElm(doc, x1, y1, x2, y2, f, st);
            case 208:
                return new CustomLogicElm(doc, x1, y1, x2, y2, f, st);
            case 209:
                return new PolarCapacitorElm(doc, x1, y1, x2, y2, f, st);
            case 210:
                return new DataRecorderElm(doc, x1, y1, x2, y2, f, st);
            case 211:
                return new AudioOutputElm(doc, x1, y1, x2, y2, f, st);
            case 212:
                return new VCVSElm(doc, x1, y1, x2, y2, f, st);
            case 213:
                return new VCCSElm(doc, x1, y1, x2, y2, f, st);
            case 214:
                return new CCVSElm(doc, x1, y1, x2, y2, f, st);
            case 215:
                return new CCCSElm(doc, x1, y1, x2, y2, f, st);
            case 216:
                return new OhmMeterElm(doc, x1, y1, x2, y2, f, st);
            case 350:
                return new ThermistorNTCElm(doc, x1, y1, x2, y2, f, st);
            case 368:
                return new TestPointElm(doc, x1, y1, x2, y2, f, st);
            case 370:
                return new AmmeterElm(doc, x1, y1, x2, y2, f, st);
            case 374:
                return new LDRElm(doc, x1, y1, x2, y2, f, st);
            case 400:
                return new DarlingtonElm(doc, x1, y1, x2, y2, f, st);
            case 401:
                return new ComparatorElm(doc, x1, y1, x2, y2, f, st);
            case 402:
                return new OTAElm(doc, x1, y1, x2, y2, f, st);
            case 403:
                return new ScopeElm(doc, x1, y1, x2, y2, f, st);
            case 404:
                return new FuseElm(doc, x1, y1, x2, y2, f, st);
            case 405:
                return new LEDArrayElm(doc, x1, y1, x2, y2, f, st);
            case 406:
                return new CustomTransformerElm(doc, x1, y1, x2, y2, f, st);
            case 407:
                return new OptocouplerElm(doc, x1, y1, x2, y2, f, st);
            case 408:
                return new StopTriggerElm(doc, x1, y1, x2, y2, f, st);
            case 409:
                return new OpAmpRealElm(doc, x1, y1, x2, y2, f, st);
            case 410:
                return new CustomCompositeElm(doc, x1, y1, x2, y2, f, st);
            case 411:
                return new AudioInputElm(doc, x1, y1, x2, y2, f, st);
            case 412:
                return new CrystalElm(doc, x1, y1, x2, y2, f, st);
            case 413:
                return new SRAMElm(doc, x1, y1, x2, y2, f, st);
            case 414:
                return new TimeDelayRelayElm(doc, x1, y1, x2, y2, f, st);
            case 415:
                return new DCMotorElm(doc, x1, y1, x2, y2, f, st);
            case 416:
                return new MBBSwitchElm(doc, x1, y1, x2, y2, f, st);
            case 417:
                return new UnijunctionElm(doc, x1, y1, x2, y2, f, st);
            case 418:
                return new ExtVoltageElm(doc, x1, y1, x2, y2, f, st);
            case 419:
                return new DecimalDisplayElm(doc, x1, y1, x2, y2, f, st);
            case 420:
                return new WattmeterElm(doc, x1, y1, x2, y2, f, st);
            case 437:
                return new PowerMeterElm(doc, x1, y1, x2, y2, f, st);
            case 438:
                return new BatteryElm(doc, x1, y1, x2, y2, f, st);
            case 439:
                return new XnorGateElm(doc, x1, y1, x2, y2, f, st);
            case 440:
                return new AnalogMuxElm(doc, x1, y1, x2, y2, f, st);
            case 441:
                return new GyratorElm(doc, x1, y1, x2, y2, f, st);
            case 443:
                return new ROMElm(doc, x1, y1, x2, y2, f, st);
            case 444:
                return new Counter74177Elm(doc, x1, y1, x2, y2, f, st);
            case 445:
                return new Counter74193Elm(doc, x1, y1, x2, y2, f, st);
            case 446:
                return new GangedMultiplexerElm(doc, x1, y1, x2, y2, f, st);
            case 442:
                return new NortonAmpElm(doc, x1, y1, x2, y2, f, st);
            case 421:
                return new Counter2Elm(doc, x1, y1, x2, y2, f, st);
            case 422:
                return new DelayBufferElm(doc, x1, y1, x2, y2, f, st);
            case 423:
                return new LineElm(doc, x1, y1, x2, y2, f, st);
            case 424:
                return new DataInputElm(doc, x1, y1, x2, y2, f, st);
            case 425:
                return new RelayCoilElm(doc, x1, y1, x2, y2, f, st);
            case 426:
                return new RelayContactElm(doc, x1, y1, x2, y2, f, st);
            case 427:
                return new ThreePhaseMotorElm(doc, x1, y1, x2, y2, f, st);
            case 428:
                return new MotorProtectionSwitchElm(doc, x1, y1, x2, y2, f, st);
            case 429:
                return new DPDTSwitchElm(doc, x1, y1, x2, y2, f, st);
            case 430:
                return new CrossSwitchElm(doc, x1, y1, x2, y2, f, st);
            case 431:
                return new ControlledVoltageElm(doc, x1, y1, x2, y2, f, st);
            case 432:
                return new ControlledCurrentElm(doc, x1, y1, x2, y2, f, st);
        }
        return null;
    }

    /**
     * [SP_AGA_03_09] The line type code of a text-format line's first token, normalised exactly as
     * the text importer does it ({@code TextCircuitImporter.processCircuitLine}): a token starting
     * with a digit is read as a decimal number ({@link CircuitElm#parseInt}, 0 when it is not one),
     * any other token gives the code of its first character. So {@code "34"} and {@code "\""},
     * {@code "38"} and {@code "&"} give the same code.
     */
    public static int dumpTypeId(String token) {
        int typeId = token.charAt(0);
        if (typeId >= '0' && typeId <= '9') {
            typeId = CircuitElm.parseInt(token);
        }
        return typeId;
    }

    /**
     * [SP_AGA_03_09] Whether {@link #createCe} creates an element for this first token of a text
     * line, without creating one (side-effect free; for the circuit-content test). Only element
     * dump types count: options, scope, hint, adjustable, model and ignored lines are told apart
     * by the text importer before it reaches {@code createCe}.
     */
    public static boolean isKnownDumpType(String token) {
        if (token == null || token.isEmpty()) {
            return false;
        }
        return isKnownDumpTypeId(dumpTypeId(token));
    }

    /**
     * The case labels of {@link #createCe}, which must be kept equal to them (the live harness
     * scenario {@code agent_files} sweeps every code through a real import to check it).
     */
    static boolean isKnownDumpTypeId(int tint) {
        switch (tint) {
            case 'A': case 'I': case 'L': case 'M': case 'O': case 'R': case 'S': case 'T': case 'a': case 'b':
            case 'c': case 'd': case 'f': case 'g': case 'i': case 'j': case 'l': case 'm': case 'n': case 'p':
            case 'r': case 's': case 't': case 'v': case 'w': case 'x': case 'z': case 150: case 151: case 152:
            case 153: case 154: case 155: case 156: case 157: case 158: case 159: case 160: case 161: case 162:
            case 163: case 164: case 165: case 166: case 167: case 168: case 169: case 170: case 171: case 172:
            case 173: case 174: case 175: case 176: case 177: case 178: case 179: case 180: case 181: case 182:
            case 183: case 184: case 185: case 186: case 187: case 188: case 189: case 193: case 194: case 195:
            case 196: case 197: case 200: case 201: case 203: case 206: case 207: case 208: case 209: case 210:
            case 211: case 212: case 213: case 214: case 215: case 216: case 350: case 368: case 370: case 374:
            case 400: case 401: case 402: case 403: case 404: case 405: case 406: case 407: case 408: case 409:
            case 410: case 411: case 412: case 413: case 414: case 415: case 416: case 417: case 418: case 419:
            case 420: case 421: case 422: case 423: case 424: case 425: case 426: case 427: case 428: case 429:
            case 430: case 431: case 432: case 437: case 438: case 439: case 440:
            case 441: case 442: case 443: case 444: case 445: case 446:
                return true;
            default:
                return false;
        }
    }

    public static void readDescription(CircuitElm ce, StringTokenizer st) {
        // After all element parameters are processed, check if there are remaining
        // tokens
        // that could contain a description starting with '#'

        while (st.hasMoreTokens()) {
            String token = st.nextToken();
            // If we encounter a token starting with '#', treat it and everything after as
            // description
            if (token.startsWith("#")) {
                // Use getStartTokenIdx to get position in original string
                int hashIndex = st.getStartTokenIdx();

                if (hashIndex != -1) {
                    String originalStr = st.getOriginalString();
                    // Extract description from '#' to end of string
                    String description = originalStr.substring(hashIndex + 1).trim();
                    ce.setDescription(description);
                }
                return;
            }
        }
    }

    /**
     * The class names {@link #constructElement} creates, which must be kept equal to its case
     * labels (the live harness scenario {@code agent_models_sub} compares the two lists in this
     * source file).
     */
    private static final String[] CLASS_NAMES = {
            "GroundElm", "ResistorElm", "RailElm", "SwitchElm", "Switch2Elm", "MBBSwitchElm", "NTransistorElm",
            "TransistorElm", "PTransistorElm", "WireElm", "CapacitorElm", "PolarCapacitorElm", "InductorElm",
            "DCVoltageElm", "VoltageElm", "VarRailElm", "PotElm", "OutputElm", "CurrentElm", "ProbeElm",
            "DiodeElm", "ZenerElm", "ACVoltageElm", "ACRailElm", "SquareRailElm", "SweepElm", "LEDElm",
            "AntennaElm", "LogicInputElm", "LogicOutputElm", "TransformerElm", "TappedTransformerElm",
            "TransLineElm", "RelayElm", "RelayCoilElm", "RelayContactElm", "ThreePhaseMotorElm",
            "MemristorElm", "SparkGapElm", "ClockElm", "AMElm", "FMElm", "LampElm", "PushSwitchElm",
            "OpAmpElm", "OpAmpSwapElm", "NMosfetElm", "MosfetElm", "PMosfetElm", "NJfetElm", "JfetElm",
            "PJfetElm", "AnalogSwitchElm", "AnalogSwitch2Elm", "SchmittElm", "InvertingSchmittElm",
            "TriStateElm", "SCRElm", "DiacElm", "TriacElm", "TriodeElm", "VaractorElm", "TunnelDiodeElm",
            "CC2Elm", "CC2NegElm", "InverterElm", "NandGateElm", "NorGateElm", "AndGateElm", "OrGateElm",
            "XorGateElm", "DFlipFlopElm", "JKFlipFlopElm", "SevenSegElm", "MultiplexerElm", "DeMultiplexerElm",
            "SipoShiftElm", "PisoShiftElm", "PhaseCompElm", "CounterElm", "DecadeElm", "RingCounterElm",
            "TimerElm", "DACElm", "ADCElm", "LatchElm", "SeqGenElm", "VCOElm", "BoxElm", "LineElm", "TextElm",
            "TFlipFlopElm", "SevenSegDecoderElm", "FullAdderElm", "HalfAdderElm", "MonostableElm",
            "LabeledNodeElm", "UserDefinedLogicElm", "CustomLogicElm", "TestPointElm", "AmmeterElm",
            "DataRecorderElm", "AudioOutputElm", "NDarlingtonElm", "DarlingtonElm", "PDarlingtonElm",
            "ComparatorElm", "OTAElm", "NoiseElm", "VCVSElm", "VCCSElm", "CCVSElm", "CCCSElm", "OhmMeterElm",
            "ScopeElm", "FuseElm", "LEDArrayElm", "CustomTransformerElm", "OptocouplerElm", "StopTriggerElm",
            "OpAmpRealElm", "CustomCompositeElm", "AudioInputElm", "CrystalElm", "SRAMElm",
            "TimeDelayRelayElm", "DCMotorElm", "LDRElm", "ThermistorNTCElm", "UnijunctionElm", "ExtVoltageElm",
            "DecimalDisplayElm", "WattmeterElm", "PowerMeterElm", "Counter2Elm", "DelayBufferElm", "DataInputElm",
            "MotorProtectionSwitchElm", "DPDTSwitchElm", "CrossSwitchElm", "ControlledVoltageElm",
            "ControlledCurrentElm", "BatteryElm", "XnorGateElm", "AnalogMuxElm", "GyratorElm", "NortonAmpElm",
            "ROMElm", "Counter74177Elm", "Counter74193Elm", "GangedMultiplexerElm"
    };

    /**
     * [SP_AGA_01_13] "Inner references": whether {@link #constructElement} creates an element for
     * this class name of a subcircuit model's node list, without creating one (side-effect free).
     */
    public static boolean isKnownClassName(String n) {
        if (n == null) {
            return false;
        }
        if (n.startsWith("CustomCompositeElm:")) {
            return true;
        }
        for (String c : CLASS_NAMES) {
            if (c.equals(n)) {
                return true;
            }
        }
        return false;
    }

    public static CircuitElm constructElement(CircuitDocument doc, String n, int x1, int y1) {
        switch (n) {
            case "GroundElm":
                return new GroundElm(doc, x1, y1);
            case "ResistorElm":
                return new ResistorElm(doc, x1, y1);
            case "RailElm":
                return new RailElm(doc, x1, y1);
            case "SwitchElm":
                return new SwitchElm(doc, x1, y1);
            case "Switch2Elm":
                return new Switch2Elm(doc, x1, y1);
            case "MBBSwitchElm":
                return new MBBSwitchElm(doc, x1, y1);
            case "NTransistorElm":
            case "TransistorElm":
                return new NTransistorElm(doc, x1, y1);
            case "PTransistorElm":
                return new PTransistorElm(doc, x1, y1);
            case "WireElm":
                return new WireElm(doc, x1, y1);
            case "CapacitorElm":
                return new CapacitorElm(doc, x1, y1);
            case "PolarCapacitorElm":
                return new PolarCapacitorElm(doc, x1, y1);
            case "InductorElm":
                return new InductorElm(doc, x1, y1);
            case "DCVoltageElm":
            case "VoltageElm":
                return new DCVoltageElm(doc, x1, y1);
            case "VarRailElm":
                return new VarRailElm(doc, x1, y1);
            case "PotElm":
                return new PotElm(doc, x1, y1);
            case "OutputElm":
                return new OutputElm(doc, x1, y1);
            case "CurrentElm":
                return new CurrentElm(doc, x1, y1);
            case "ProbeElm":
                return new ProbeElm(doc, x1, y1);
            case "DiodeElm":
                return new DiodeElm(doc, x1, y1);
            case "ZenerElm":
                return new ZenerElm(doc, x1, y1);
            case "ACVoltageElm":
                return new ACVoltageElm(doc, x1, y1);
            case "ACRailElm":
                return new ACRailElm(doc, x1, y1);
            case "SquareRailElm":
                return new SquareRailElm(doc, x1, y1);
            case "SweepElm":
                return new SweepElm(doc, x1, y1);
            case "LEDElm":
                return new LEDElm(doc, x1, y1);
            case "AntennaElm":
                return new AntennaElm(doc, x1, y1);
            case "LogicInputElm":
                return new LogicInputElm(doc, x1, y1);
            case "LogicOutputElm":
                return new LogicOutputElm(doc, x1, y1);
            case "TransformerElm":
                return new TransformerElm(doc, x1, y1);
            case "TappedTransformerElm":
                return new TappedTransformerElm(doc, x1, y1);
            case "TransLineElm":
                return new TransLineElm(doc, x1, y1);
            case "RelayElm":
                return new RelayElm(doc, x1, y1);
            case "RelayCoilElm":
                return new RelayCoilElm(doc, x1, y1);
            case "RelayContactElm":
                return new RelayContactElm(doc, x1, y1);
            case "ThreePhaseMotorElm":
                return new ThreePhaseMotorElm(doc, x1, y1);
            case "MemristorElm":
                return new MemristorElm(doc, x1, y1);
            case "SparkGapElm":
                return new SparkGapElm(doc, x1, y1);
            case "ClockElm":
                return new ClockElm(doc, x1, y1);
            case "AMElm":
                return new AMElm(doc, x1, y1);
            case "FMElm":
                return new FMElm(doc, x1, y1);
            case "LampElm":
                return new LampElm(doc, x1, y1);
            case "PushSwitchElm":
                return new PushSwitchElm(doc, x1, y1);
            case "OpAmpElm":
                return new OpAmpElm(doc, x1, y1);
            case "OpAmpSwapElm":
                return new OpAmpSwapElm(doc, x1, y1);
            case "NMosfetElm":
            case "MosfetElm":
                return new NMosfetElm(doc, x1, y1);
            case "PMosfetElm":
                return new PMosfetElm(doc, x1, y1);
            case "NJfetElm":
            case "JfetElm":
                return new NJfetElm(doc, x1, y1);
            case "PJfetElm":
                return new PJfetElm(doc, x1, y1);
            case "AnalogSwitchElm":
                return new AnalogSwitchElm(doc, x1, y1);
            case "AnalogSwitch2Elm":
                return new AnalogSwitch2Elm(doc, x1, y1);
            case "SchmittElm":
                return new SchmittElm(doc, x1, y1);
            case "InvertingSchmittElm":
                return new InvertingSchmittElm(doc, x1, y1);
            case "TriStateElm":
                return new TriStateElm(doc, x1, y1);
            case "SCRElm":
                return new SCRElm(doc, x1, y1);
            case "DiacElm":
                return new DiacElm(doc, x1, y1);
            case "TriacElm":
                return new TriacElm(doc, x1, y1);
            case "TriodeElm":
                return new TriodeElm(doc, x1, y1);
            case "VaractorElm":
                return new VaractorElm(doc, x1, y1);
            case "TunnelDiodeElm":
                return new TunnelDiodeElm(doc, x1, y1);
            case "CC2Elm":
                return new CC2Elm(doc, x1, y1);
            case "CC2NegElm":
                return new CC2NegElm(doc, x1, y1);
            case "InverterElm":
                return new InverterElm(doc, x1, y1);
            case "NandGateElm":
                return new NandGateElm(doc, x1, y1);
            case "NorGateElm":
                return new NorGateElm(doc, x1, y1);
            case "AndGateElm":
                return new AndGateElm(doc, x1, y1);
            case "OrGateElm":
                return new OrGateElm(doc, x1, y1);
            case "XorGateElm":
                return new XorGateElm(doc, x1, y1);
            case "XnorGateElm":
                return new XnorGateElm(doc, x1, y1);
            case "ROMElm":
                return new ROMElm(doc, x1, y1);
            case "Counter74177Elm":
                return new Counter74177Elm(doc, x1, y1);
            case "Counter74193Elm":
                return new Counter74193Elm(doc, x1, y1);
            case "GangedMultiplexerElm":
                return new GangedMultiplexerElm(doc, x1, y1);
            case "AnalogMuxElm":
                return new AnalogMuxElm(doc, x1, y1);
            case "GyratorElm":
                return new GyratorElm(doc, x1, y1);
            case "NortonAmpElm":
                return new NortonAmpElm(doc, x1, y1);
            case "DFlipFlopElm":
                return new DFlipFlopElm(doc, x1, y1);
            case "JKFlipFlopElm":
                return new JKFlipFlopElm(doc, x1, y1);
            case "SevenSegElm":
                return new SevenSegElm(doc, x1, y1);
            case "MultiplexerElm":
                return new MultiplexerElm(doc, x1, y1);
            case "DeMultiplexerElm":
                return new DeMultiplexerElm(doc, x1, y1);
            case "SipoShiftElm":
                return new SipoShiftElm(doc, x1, y1);
            case "PisoShiftElm":
                return new PisoShiftElm(doc, x1, y1);
            case "PhaseCompElm":
                return new PhaseCompElm(doc, x1, y1);
            case "CounterElm":
                return new CounterElm(doc, x1, y1);

            // if you take out RingCounterElm, it will break subcircuits
            // if you take out DecadeElm, it will break the menus and people's saved
            // shortcuts
            case "DecadeElm":
            case "RingCounterElm":
                return new RingCounterElm(doc, x1, y1);
            case "TimerElm":
                return new TimerElm(doc, x1, y1);
            case "DACElm":
                return new DACElm(doc, x1, y1);
            case "ADCElm":
                return new ADCElm(doc, x1, y1);
            case "LatchElm":
                return new LatchElm(doc, x1, y1);
            case "SeqGenElm":
                return new SeqGenElm(doc, x1, y1);
            case "VCOElm":
                return new VCOElm(doc, x1, y1);
            case "BoxElm":
                return new BoxElm(doc, x1, y1);
            case "LineElm":
                return new LineElm(doc, x1, y1);
            case "TextElm":
                return new TextElm(doc, x1, y1);
            case "TFlipFlopElm":
                return new TFlipFlopElm(doc, x1, y1);
            case "SevenSegDecoderElm":
                return new SevenSegDecoderElm(doc, x1, y1);
            case "FullAdderElm":
                return new FullAdderElm(doc, x1, y1);
            case "HalfAdderElm":
                return new HalfAdderElm(doc, x1, y1);
            case "MonostableElm":
                return new MonostableElm(doc, x1, y1);
            case "LabeledNodeElm":
                return new LabeledNodeElm(doc, x1, y1);

            // if you take out UserDefinedLogicElm, it will break people's saved shortcuts
            case "UserDefinedLogicElm":
            case "CustomLogicElm":
                return new CustomLogicElm(doc, x1, y1);
            case "TestPointElm":
                return new TestPointElm(doc, x1, y1);
            case "AmmeterElm":
                return new AmmeterElm(doc, x1, y1);
            case "DataRecorderElm":
                return new DataRecorderElm(doc, x1, y1);
            case "AudioOutputElm":
                return new AudioOutputElm(doc, x1, y1);
            case "NDarlingtonElm":
            case "DarlingtonElm":
                return new NDarlingtonElm(doc, x1, y1);
            case "PDarlingtonElm":
                return new PDarlingtonElm(doc, x1, y1);
            case "ComparatorElm":
                return new ComparatorElm(doc, x1, y1);
            case "OTAElm":
                return new OTAElm(doc, x1, y1);
            case "NoiseElm":
                return new NoiseElm(doc, x1, y1);
            case "VCVSElm":
                return new VCVSElm(doc, x1, y1);
            case "VCCSElm":
                return new VCCSElm(doc, x1, y1);
            case "CCVSElm":
                return new CCVSElm(doc, x1, y1);
            case "CCCSElm":
                return new CCCSElm(doc, x1, y1);
            case "ControlledVoltageElm":
                return new ControlledVoltageElm(doc, x1, y1);
            case "ControlledCurrentElm":
                return new ControlledCurrentElm(doc, x1, y1);
            case "OhmMeterElm":
                return new OhmMeterElm(doc, x1, y1);
            case "ScopeElm":
                return new ScopeElm(doc, x1, y1);
            case "FuseElm":
                return new FuseElm(doc, x1, y1);
            case "LEDArrayElm":
                return new LEDArrayElm(doc, x1, y1);
            case "CustomTransformerElm":
                return new CustomTransformerElm(doc, x1, y1);
            case "OptocouplerElm":
                return new OptocouplerElm(doc, x1, y1);
            case "StopTriggerElm":
                return new StopTriggerElm(doc, x1, y1);
            case "OpAmpRealElm":
                return new OpAmpRealElm(doc, x1, y1);
            case "CustomCompositeElm":
                return new CustomCompositeElm(doc, x1, y1);
            case "AudioInputElm":
                return new AudioInputElm(doc, x1, y1);
            case "CrystalElm":
                return new CrystalElm(doc, x1, y1);
            case "SRAMElm":
                return new SRAMElm(doc, x1, y1);
            case "TimeDelayRelayElm":
                return new TimeDelayRelayElm(doc, x1, y1);
            case "DCMotorElm":
                return new DCMotorElm(doc, x1, y1);
            case "LDRElm":
                return new LDRElm(doc, x1, y1);
            case "ThermistorNTCElm":
                return new ThermistorNTCElm(doc, x1, y1);
            case "UnijunctionElm":
                return new UnijunctionElm(doc, x1, y1);
            case "ExtVoltageElm":
                return new ExtVoltageElm(doc, x1, y1);
            case "DecimalDisplayElm":
                return new DecimalDisplayElm(doc, x1, y1);
            case "WattmeterElm":
                return new WattmeterElm(doc, x1, y1);
            case "PowerMeterElm":
                return new PowerMeterElm(doc, x1, y1);
            case "BatteryElm":
                return new BatteryElm(doc, x1, y1);
            case "Counter2Elm":
                return new Counter2Elm(doc, x1, y1);
            case "DelayBufferElm":
                return new DelayBufferElm(doc, x1, y1);
            case "DataInputElm":
                return new DataInputElm(doc, x1, y1);
            case "MotorProtectionSwitchElm":
                return new MotorProtectionSwitchElm(doc, x1, y1);
            case "DPDTSwitchElm":
                return new DPDTSwitchElm(doc, x1, y1);
            case "CrossSwitchElm":
                return new CrossSwitchElm(doc, x1, y1);
        }

        // handle CustomCompositeElm:modelname
        if (n.startsWith("CustomCompositeElm:")) {
            int ix = n.indexOf(':') + 1;
            String name = n.substring(ix);
            return new CustomCompositeElm(doc, x1, y1, name);
        }
        return null;
    }

}
