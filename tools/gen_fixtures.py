"""Builds the pyembroidery cross-check fixtures used by DstReaderCrossCheckTest.

For each .dst in engine/src/test/resources/samples, decodes it with pyembroidery (an
independent, widely used reader) and saves the absolute stitch list as JSON in
engine/src/test/resources/fixtures. The Java reader must produce exactly the same list.

Run from the repository root:  python3 tools/gen_fixtures.py
Needs: pip install pyembroidery
"""
import json
import pathlib

import pyembroidery

ROOT = pathlib.Path(__file__).resolve().parent.parent
SAMPLES = ROOT / "engine/src/test/resources/samples"
FIXTURES = ROOT / "engine/src/test/resources/fixtures"


def main():
    FIXTURES.mkdir(parents=True, exist_ok=True)
    for dst in sorted(SAMPLES.glob("*.dst")):
        # trim_at very high: keep every jump as a jump, no trims merged in.
        pattern = pyembroidery.read_dst(str(dst), {"trim_at": 10**9})
        stitches = [[int(x), int(y), int(cmd) & 0xFF] for x, y, cmd in pattern.stitches]
        out = FIXTURES / (dst.stem + ".json")
        out.write_text(json.dumps({"file": dst.name, "stitches": stitches}))
        print(f"{dst.name}: {len(stitches)} entries -> {out.name}")


if __name__ == "__main__":
    main()
