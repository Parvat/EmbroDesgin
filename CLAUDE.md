# Embroidery engine and app

Private app that turns saree designs into error-free DST files for Surat multi-head machines.

## Source of truth

- Phase 1 spec (DST inspector): https://claude.ai/artifact/HFhVX8YRgAD5GANTRxdNW4
- Engine rules (stitch limits, density, underlay, sequins, multi-head): https://claude.ai/artifact/LFSDUSkVnTVw8HRG5biT87
- UI mock (Pro CAD style, dark and light): https://claude.ai/artifact/FMzFDTe5AhcPNJUWHfMEGh

Build what the spec says. If the spec is unclear or seems wrong, stop and ask; don't guess.

## Layout

- `engine/` — plain Java 21 library, no Spring. Packages: `dst` (read/write), `model`, `analysis`, `sheet` (production sheet PDF, PDFBox).
- `tools/` — helper scripts (Python only for test fixtures).
- `server/` — Spring Boot 3: login, `/api/files`, `/api/profiles`. PostgreSQL with Flyway migrations.
- `web/` — TypeScript + React (Vite). `npm test` must pass too. Builds into the server's static folder.

## Rules

- Nobody reviews the code by hand. Correctness comes from tests: every behaviour in the spec needs a test
  that names the spec item (check C1–C12, edge case, acceptance test T1–T10).
- `mvn verify` must pass before any push: all tests, and at least 90% line coverage of `engine`.
- Never change expected results in `engine/src/test/resources/fixtures` by hand. Regenerate with
  `python3 tools/gen_fixtures.py` and explain the difference in the commit.
- Don't change behaviour that already works and is tested, unless the spec changed.
- Coordinates in the engine are 0.1 mm units, x right, y down (screen direction).
- Messages shown to users are plain English, no jargon, and say what to do.
