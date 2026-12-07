# Embroidery engine and app

Phase 1: a DST inspector. Open any DST, see every stitch, run the checks, print a production sheet.

## Build and test

Needs Java 21 and Maven 3.9.

```
mvn verify
```

This runs every test and fails if engine line coverage drops below 90%.

## Test fixtures

`engine/src/test/resources/fixtures` holds the stitches that pyembroidery reads from each sample DST.
Our reader must match them exactly (spec acceptance test T4). To rebuild them:

```
pip install pyembroidery
python3 tools/gen_fixtures.py
```

## Status

- [x] DST reader and writer, with tests (codec, header, bad files, pyembroidery cross-check, random round trips)
- [x] Interpretation: trims, sequin codes, colour stops (trim = 3 jumps by default, set per machine)
- [x] Checks C1–C12, stitch-type detection, Pass/Review/Fail result
- [ ] Server
- [ ] Inspector screen
- [ ] Production sheet PDF
