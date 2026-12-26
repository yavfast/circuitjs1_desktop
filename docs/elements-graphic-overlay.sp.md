# Graphic Overlay Elements — Specification  {#SP_EGR}

> **Code:** SP_EGR
> **Status:** draft
> **Created:** 2026-04-19
> **Updated:** 2026-12-26
>
> **Concept:** [C_EGR](./elements-graphic-overlay.concept.md)
> **Depends on specs:** [SP_ELB](./element-base.sp.md), [SP_UTL](./util-locale-log.sp.md), [SP_GEO](./geometry.sp.md), [SP_RND](./rendering-primitives.sp.md)
> **Used by specs:** renderer, editor, file I/O glue
> **Plan:** [elements-graphic-overlay.plan.md](./elements-graphic-overlay.plan.md)
>
> **Backing analysis:** [.dev_flow/onboard/analysis/domain-core__cat-graphic-and-magnetics.md](../.dev_flow/onboard/analysis/domain-core__cat-graphic-and-magnetics.md)
> (graphic cluster only)
>
> Dense catalog of three canvas-decoration elements with zero netlist
> participation.

## 01. Element Catalog  {#SP_EGR_01}

> Implements: [C_EGR_02](./elements-graphic-overlay.concept.md#C_EGR_02)

### 01_01. Element Table  {#SP_EGR_01_01}

| Element | Extends | Posts | V-src | Int.nodes | Dump | Params |
|---|---|---|---|---|---|---|
| `BoxElm` | `ShapeElm` | 0 | 0 | 0 | `'b'` 98 | geometry (x, y, x2, y2); look (§01_04), fill opacity 0-100 %, corner radius |
| `TextElm` | `GraphicElm` | 0 | 0 | 0 | `'x'` 120 | `text` (String, \n-split), `size` (pt), `FLAG_BAR=2`, `FLAG_ESCAPE=4`, own colour (§01_05) |
| `LineElm` | `ShapeElm` | 0 | 0 | 0 | 423 | geometry; look (§01_04), arrowheads (none, end, start, both) |

Invariants:
- `getPostCount() == 0` inherited from GraphicElm.
- `stamp()`, `doStep()`, `startIteration()`, `stepFinished()` are never
  invoked meaningfully (simulator only iterates elements with posts).
- Persistence uses standard `super.dump()` for geometry; TextElm adds
  `size text`.

### 01_02. TextElm Dynamic Content Semantics  {#SP_EGR_01_02}

- Text is **static** — no runtime interpolation of node voltages,
  currents or time.
- The kept text has the two characters `\n` for a line break and a backslash before a character that is meant as it is; the dialog shows real line breaks in a field of several lines. A line break of a JSON file is taken as one too. Each line goes through `Locale.LS()`.
- `FLAG_BAR` draws a horizontal overline above each line (used for
  negated signal names).
- `FLAG_ESCAPE` is a dump-format marker; `dump()` force-sets it.
- If live-value labels are needed use `ProbeElm`, `OutputElm`,
  `TestPointElm`, `AmmeterElm` etc.

### 01_03. BoxElm Rendering  {#SP_EGR_01_03}

- The outline is dashed (16, 6) unless another style is chosen.
- Round corners are made of arcs, so that a picture in SVG has them; a radius larger than half a side is drawn as half a side.
- Hit-test only tests the four edges (`getMouseDistance`) —
  interior clicks fall through.

### 01_04. The look of a shape  {#SP_EGR_01_04}

`ShapeElm` is the base of the box and the line: colour, thickness 1-10, style (solid, dashed, dotted, long dash, dash-dot, dash-dot-dot; numbers 0-5 as in Falstad's program).

- Dashes grow with every second pixel of the thickness; a dot is a dash of almost no length with a round end.
- An arrowhead grows with the thickness and is never longer than half the line; a thick line ends inside its arrowhead.
- A shape that looks as it always did keeps its old line in a file. Else the line goes on with `color thickness style`, then `opacity radius` (box) or `arrows` (line). A field that cannot be read is the default, a number out of range the nearest one allowed. Programs that do not know the fields skip them.
- JSON: `color`, `thickness`, `line_style`, `fill_opacity`, `corner_radius`, `arrows`.
- A new shape has the default look; the last one is not copied. Falstad's snapping of shapes off the grid is not taken over.

### 01_05. Own colour  {#SP_EGR_01_05}

A text, a box or a line has no colour of its own at first: it follows the colours of the program, so it is dark on a white background. The check box "Own Color" gives it one, `#rrggbb`; it stays the same on every background. In a file it is an escaped text (`\hff8000`), `-` for none; in JSON `color` is `"default"` for none. The rows of the colour stand last in the dialog, so that no other row changes its number.

## 02. Contracts  {#SP_EGR_02}

### 02_01. Creation validation  {#SP_EGR_02_01}

| Element | Minimum size | Failure mode |
|---|---|---|
| BoxElm | 32 px in either axis | `creationFailed() == true` → element dropped |
| LineElm | 16 px Euclidean | `creationFailed() == true` → element dropped |
| TextElm | — (no minimum) | never rejected |

### 02_02. Draw contract  {#SP_EGR_02_02}

Input:
| Parameter | Type | Required | Constraints |
|-----------|------|----------|-------------|
| Graphics g | reference | yes | active canvas |

Output: canvas side effect only.

Processing logic (TextElm):

    lines = split(text, "\n")
    max_w = 0
    FOR i, line in lines:
        s = Locale.LS(line)
        g.drawString(s, x, y + i*spacing)
        IF FLAG_BAR: draw overline above line
        max_w = max(max_w, width(s))
    geom().setX2(x + max_w); geom().setY2(y + lines·spacing)   # mutates geometry

### 02_03. Values beside the elements  {#SP_EGR_02_03}

Settings of the program, not of a circuit:

- "Font Size of Values" in the other options (storage key `valueFontSize`, 6-48, at first 12): the values that `layoutValue` places, both parts of a potentiometer, the names of labelled nodes and rails. `DisplaySettings.getValueFont`; letters that belong to a symbol stay at 12.
- "Show Ω Unit" in the menu Options (storage key `showOhm`, off at first): the resistance beside a resistor and a potentiometer ends with Ω.

### 02_04. Order of drawing  {#SP_EGR_02_04}

A filled box is drawn before all other elements, the largest first, on the screen and in every picture (`CircuitRenderer.inDrawingOrder`, `CircuitElm.getBackdropArea`). The list of the elements keeps its order, so a file and the numbers of the elements stay the same.

## 03. Validation Rules  {#SP_EGR_03}

### 03_01. Input Validation  {#SP_EGR_03_01}

- BoxElm/LineElm reject sub-minimum drag silently (Issue #9).
- TextElm: no numeric validation on `size` — any dialog value accepted.
- Numbers of a shape are brought into their range; the dialog tells the value in force.
- FLAG_ESCAPE force-set on dump so round-trip is stable.

## 04. State Transitions  {#SP_EGR_04}

### 04_01. Lifecycle  {#SP_EGR_04_01}

    [placing]  --creationFailed--> [dropped]
    [placing]  --ok-->             [placed]
    [placed]   --draw-->           [placed (geometry maybe mutated — TextElm)]
    [placed]   --setEditValue-->   [placed]

## 05. Verification Criteria  {#SP_EGR_05}

### 05_01. Functional Expectations  {#SP_EGR_05_01}

| Contract | Scenario | Input | Expected |
|---|---|---|---|
| BoxElm | drag 40×40 | — | created, dashed outline drawn |
| BoxElm | drag 20×40 | — | creationFailed → dropped |
| TextElm | "hello\nworld" | — | two lines rendered |
| TextElm | FLAG_BAR on "Q" | — | overline above "Q" |
| LineElm | drag 8 px | — | creationFailed → dropped |
| ShapeElm | a line of an old file | `b 100 100 200 200 0` | the same line after an export |
| BoxElm | filled, last in the list, over a resistor | — | the resistor and its value are drawn over it |
| TextElm | a colour, two lines, a backslash at the end of a line | — | the same after a file and in the dialog |

### 05_02. Invariant Checks  {#SP_EGR_05_02}

| Invariant | Verification |
|---|---|
| postCount==0 | assertion |
| never called: stamp, doStep | spy in test harness |
| round-trip dump | snapshot + reload match |

### 05_03. Integration Scenarios  {#SP_EGR_05_03}

| Scenario | Preconditions | Steps | Expected |
|---|---|---|---|
| Overlay in JSON | save + reload | — | text, size, flags preserved |
| BoxElm over element | box drawn over resistor | click interior | resistor receives click (hit-test edge-only) |

### 05_04. Edge Cases and Boundaries  {#SP_EGR_05_04}

| Case | Input | Expected |
|---|---|---|
| TextElm empty text | "" | no text drawn; bbox min |
| TextElm `${V0}` literal | — | renders literally, no substitution |
| LineElm collinear with element | — | drawn on top (z-order) |

## Changelog

| Date | Change |
|------|--------|
| 2026-04-19 | Initial version |
| 2026-12-26 | §01_04 look of shapes, §01_05 own colour, §02_03 size of values and the sign of the ohm, §02_04 order of drawing (task_20261226_021614_text-and-shapes). |
