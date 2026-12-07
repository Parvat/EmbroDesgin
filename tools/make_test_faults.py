"""Builds engine/src/test/resources/samples/test_faults.dst: a DST with deliberate, labelled design faults + an answer key PDF.
Run: python3 tools/make_test_faults.py engine/src/test/resources/samples/test_faults
All geometry in mm, y down. Record numbers are 1-based over every DST record
(stitches, jumps, colour changes), the way most viewers number them."""
import math, sys, json
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from matplotlib.backends.backend_pdf import PdfPages

OUT = sys.argv[1]
recs = []          # (type, x_mm, y_mm)  type: S stitch, J jump, C colour change
sections = []      # (code, title, what, first_rec, last_rec, (x, y), expected)
cur = [0.0, 0.0]

def rec(t, x, y):
    # moves longer than 12.1 mm are split here exactly as a DST writer must
    dx, dy = x - cur[0], y - cur[1]
    n = max(1, math.ceil(max(abs(dx), abs(dy)) / 12.1 - 1e-9)) if t != "C" else 1
    for i in range(1, n + 1):
        recs.append((t, cur[0] + dx * i / n, cur[1] + dy * i / n))
    cur[0], cur[1] = x, y

def S(x, y): rec("S", x, y)
def J(x, y): rec("J", x, y)
def C(): recs.append(("C", cur[0], cur[1]))
def trim_to(x, y):           # tie-off, 3 jumps (= trim on most machines), tie-in
    tie_off(); n = 3
    sx, sy = cur
    for i in range(1, n + 1): rec("J", sx + (x - sx) * i / n, sy + (y - sy) * i / n)
def tie_in(dx=1.0):
    x, y = cur; S(x + dx * 0.9, y); S(x, y)
def tie_off():
    x, y = cur; S(x - 0.9, y); S(x, y)
def start(): return len(recs) + 1
def section(code, title, what, expected, first, at):
    sections.append((code, title, what, first, len(recs), at, expected))

def satin_bar(x0, y0, length, width, spacing, tie=True):
    """vertical-across zigzag satin running in +x"""
    if tie: tie_in()
    side = 1; x = x0
    while x <= x0 + length + 1e-9:
        S(x, y0 + side * width / 2); side = -side; x += spacing
    if tie: tie_off()

# ---------------- colour 1 ----------------
J(10, 10)
f = start(); tie_in(); satin_bar(10, 10, 20, 3.0, 0.4, tie=False); tie_off()
section("A", "Reference (good)", "3 mm satin, 0.4 mm spacing, ties at both ends", "No alert", f, (20, 10))

trim_to(40, 10); f = start(); tie_in()
x = 40
for k in range(20): x += 0.15; S(x, 10)                      # 0.15 mm stitches
for k in range(10): x += 0.25; S(x, 10)                      # 0.25 mm stitches
tie_off(); section("B", "Short stitches < 0.3 mm", "30 running stitches of 0.15 and 0.25 mm", "Short-stitch alert (thread breaks, holes)", f, (44, 10))

trim_to(55, 10); f = start(); tie_in()
x = 55
for k in range(15): x += 0.4; S(x, 10)
tie_off(); section("C", "Near-short 0.4 mm", "15 running stitches of 0.4 mm", "Warning (risky on fine thread / some machines)", f, (58, 10))

trim_to(70, 10); f = start(); tie_in()
S(79, 10); S(91, 10); S(93, 10); S(105, 10)                 # 9 mm, 12 mm, 2 mm, 12 mm
tie_off(); section("D", "Long stitches 9–12 mm", "Running stitches of 9 and 12 mm", "Long-stitch / snag alert", f, (88, 10))

# ---------------- colour 2 ----------------
C()
trim_to(10, 35); f = start(); tie_in()
satin_bar(10, 35, 15, 12.0, 0.4, tie=False); tie_off()
section("E", "Satin too wide (12 mm)", "Unsplit satin, every stitch 12 mm", "Long-stitch alert; satin > 8–10 mm snags", f, (17, 35))

trim_to(35, 35); f = start(); tie_in()
satin_bar(35, 35, 10, 4.0, 0.06, tie=False); tie_off()
section("F", "Over-dense satin", "4 mm satin at 0.06 mm spacing (≈7× normal)", "Density / heatmap hot spot (puckering, needle breaks)", f, (40, 35))

trim_to(55, 35); f = start(); tie_in()
for k in range(30): S(55 + (0.5 if k % 2 == 0 else 0), 35)   # 30 hits in one 0.5 mm spot
tie_off(); section("G", "Needle hammering", "30 stitches back and forth inside 0.5 mm", "Density alert (makes a hole); each stitch is 0.5 mm, at the short-stitch limit", f, (55.3, 35))

trim_to(65, 35); f = start(); tie_in()
for k in range(5): S(65 + k * 2, 35); S(65 + k * 2, 35)      # each point stitched twice
tie_off(); section("H", "Zero-length stitches", "5 duplicate stitches on the same point", "Zero-length / duplicate alert", f, (69, 35))

# ---------------- colour 3 ----------------
C()
trim_to(10, 60); f = start(); tie_in()
for k in range(6): S(10 + 2 * (k + 1), 60)
J(32, 60)                                                     # single 10 mm jump: NOT a trim
for k in range(6): S(32 + 2 * (k + 1), 60)
tie_off(); section("I", "Jump without trim", "One 10 mm jump between two runs (1 jump record = no trim)", "Untrimmed jump alert (loose thread on fabric)", f, (27, 60))

trim_to(55, 60); f = start(); tie_in()
for k in range(4): S(55 + 2 * (k + 1), 60)
S(74, 60)                                                     # 11 mm travel STITCH across a gap
for k in range(4): S(74 + 2 * (k + 1), 60)
tie_off(); section("J", "Travel stitch across gap", "11 mm stitch used to cross between two shapes", "Long-stitch alert (visible thread)", f, (68, 60))

# missing ties: arrive by trim, stitch, leave by trim, no locks
sx, sy = cur
for i in range(1, 4): rec("J", sx + (90 - sx) * i / 3, sy + (60 - sy) * i / 3)
f = start()
for k in range(8): S(90 + 2 * (k + 1), 60)
section("K", "No tie-in / tie-off", "Run starts and ends at trims with no lock stitches", "Missing tie alert (stitches pull out)", f, (98, 60))
for i in range(1, 4): rec("J", cur[0] + (10 - cur[0]) * i / 3, cur[1] + (85 - cur[1]) * i / 3)

# ---------------- colour changes ----------------
f = start(); C(); C()
section("L", "Empty colour", "Two colour changes in a row (a colour with no stitches)", "Empty-colour / redundant stop alert", f, (10, 85))
tie_in(); satin_bar(10, 85, 20, 3.0, 0.4, tie=False); tie_off()

# long jump with no trim at all, far across the design (split into records automatically)
# each jump stays under 12.1 mm so it is exactly one record: 2 records total, below the 3-jump trim count
# (a longer move would be split into 3+ records, which a 3-jump machine reads as a trim)
mx = cur[0]
f = start(); J(mx + 11.5, 85); J(mx + 23, 85)
tie_in(); satin_bar(mx + 23, 85, 15, 3.0, 0.4, tie=False); tie_off()
section("M", "Long jump, no trim", "Two jump records (about 23 mm) — below the 3-jump trim count", "Untrimmed jump alert", f, (mx + 11.5, 85))

# ---------------- encode DST ----------------
def enc(dx, dy, t):
    b0 = b1 = b2 = 0; x, y = dx, dy
    for v, bits in ((x, None),):
        pass
    if x > 40: b2 |= 0x04; x -= 81
    if x < -40: b2 |= 0x08; x += 81
    if x > 13: b1 |= 0x04; x -= 27
    if x < -13: b1 |= 0x08; x += 27
    if x > 4: b0 |= 0x04; x -= 9
    if x < -4: b0 |= 0x08; x += 9
    if x > 1: b1 |= 0x01; x -= 3
    if x < -1: b1 |= 0x02; x += 3
    if x > 0: b0 |= 0x01; x -= 1
    if x < 0: b0 |= 0x02; x += 1
    if y > 40: b2 |= 0x20; y -= 81
    if y < -40: b2 |= 0x10; y += 81
    if y > 13: b1 |= 0x20; y -= 27
    if y < -13: b1 |= 0x10; y += 27
    if y > 4: b0 |= 0x20; y -= 9
    if y < -4: b0 |= 0x10; y += 9
    if y > 1: b1 |= 0x80; y -= 3
    if y < -1: b1 |= 0x40; y += 3
    if y > 0: b0 |= 0x80; y -= 1
    if y < 0: b0 |= 0x40; y += 1
    assert x == 0 and y == 0
    b2 |= 0x03
    if t == "J": b2 |= 0x80
    if t == "C": b2 |= 0xC0
    return bytes([b0, b1, b2])

body = bytearray(); cx = cy = 0; xs = [0]; ys = [0]   # extents include the start point, as DST writers do
for t, x, y in recs:
    if t == "C": body += enc(0, 0, "C"); continue
    tx, ty = round(x * 10), round(-y * 10)
    body += enc(tx - cx, ty - cy, t); cx, cy = tx, ty; xs.append(tx); ys.append(ty)
body += bytes([0, 0, 0xF3])
n = len(recs) + 1
colours = sum(1 for r in recs if r[0] == "C")
hdr = ("LA:%-16s\r" % "TEST FAULTS") + ("ST:%7d\r" % n) + ("CO:%3d\r" % colours) + \
      ("+X:%5d\r" % max(xs)) + ("-X:%5d\r" % -min(xs)) + ("+Y:%5d\r" % max(ys)) + ("-Y:%5d\r" % -min(ys)) + \
      ("AX:+%5d\r" % 0) + ("AY:+%5d\r" % 0) + ("MX:+%5d\r" % 0) + ("MY:+%5d\r" % 0) + ("PD:%6s\r" % "******")
head = bytearray(b" " * 512); hb = hdr.encode("ascii"); head[:len(hb)] = hb; head[len(hb)] = 0x1A
open(OUT + ".dst", "wb").write(bytes(head) + bytes(body))

# ---------------- answer key PDF ----------------
cols = ["#1F4E9E", "#C2410C", "#15803D", "#7C3AED", "#BE185D"]
with PdfPages(OUT + "_answer_key.pdf") as pdf:
    fig = plt.figure(figsize=(11.69, 8.27)); ax = fig.add_axes([0.04, 0.10, 0.92, 0.78])
    ci = 0; prev = None
    for t, x, y in recs:
        if t == "C": ci += 1; continue
        if t == "S" and prev is not None:
            ax.plot([prev[0], x], [prev[1], y], color=cols[ci % len(cols)], lw=0.6)
        if t == "J" and prev is not None:
            ax.plot([prev[0], x], [prev[1], y], color="#94A3B8", lw=0.6, ls=(0, (2, 2)))
        prev = (x, y)
    for code, title, what, a, b, at, exp in sections:
        ax.annotate(code, at, xytext=(0, -16 if code not in "L" else 14), textcoords="offset points", fontsize=12,
                    weight="bold", ha="center", color="#111", bbox=dict(boxstyle="circle,pad=0.25", fc="#FDE68A", ec="#92400E"))
    ax.set_aspect("equal"); ax.invert_yaxis(); ax.set_xlim(0, 112); ax.set_ylim(100, 0)
    ax.set_xlabel("mm"); ax.set_ylabel("mm"); ax.grid(alpha=0.25)
    fig.text(0.04, 0.93, "Test DST — deliberate design faults (answer key)", fontsize=15, weight="bold")
    fig.text(0.04, 0.015, "Solid lines = stitches (colour = thread), dashed grey = jumps. Letters match the table on page 2.", fontsize=10)
    pdf.savefig(fig); plt.close(fig)

    fig = plt.figure(figsize=(11.69, 8.27)); fig.text(0.04, 0.93, "Faults, where to find them, and what the app should flag", fontsize=14, weight="bold")
    ax = fig.add_axes([0.03, 0.05, 0.94, 0.85]); ax.axis("off")
    import textwrap
    wr = lambda txt, n: "\n".join(textwrap.wrap(txt, n))
    rows = [[c, wr(t, 22), wr(w, 46), "%d – %d" % (a, b), "%.0f, %.0f" % at, wr(e, 38)] for c, t, w, a, b, at, e in sections]
    tb = ax.table(cellText=rows, colLabels=["", "Fault", "What's in the file", "Records #", "Near x, y (mm)", "Expected alert"],
                  colWidths=[0.03, 0.17, 0.33, 0.09, 0.10, 0.28], loc="upper left", cellLoc="left")
    tb.auto_set_font_size(False); tb.set_fontsize(9.5); tb.scale(1, 2.75)
    for (r, c), cell in tb.get_celld().items():
        if r == 0: cell.set_text_props(weight="bold"); cell.set_facecolor("#E5E7EB")
    fig.text(0.04, 0.02, "Record numbers count every DST record (stitch, jump, colour change) from 1; viewers that count only stitches will show smaller numbers. Coordinates are from the design's start point, y downward.", fontsize=8.5)
    pdf.savefig(fig); plt.close(fig)

info = {"records": n, "colour_changes": colours, "sections": [(s[0], s[3], s[4]) for s in sections]}
open(OUT + "_sections.json", "w").write(json.dumps(info))
print(json.dumps(info))
