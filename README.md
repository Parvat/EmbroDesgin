# Embroidery engine and app

Phase 1: a DST inspector. Open any DST, see every stitch, run the checks, print a production sheet.

## Build and test

Needs Java 21, Maven 3.9 and PostgreSQL 16 (server tests use the database `embro_test` on localhost,
user `postgres`, password `postgres`; override with `SPRING_DATASOURCE_URL`).

```
mvn verify
```

This runs every test and fails if engine line coverage drops below 90%.

## Web app

```
cd web
npm ci
npm test          # 48 tests
npm run build     # builds into server/src/main/resources/static, served by the server at /
npm run dev       # live preview on :5173, calls the server on :8080
```

Build the web app before `mvn package` so the server jar includes it.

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
- [x] Summary numbers and run time
- [x] Server: login, upload, files list, re-check, thread colours, machine profiles, stitches as binary
- [x] Inspector screen (web/): files list, upload, canvas with rulers and overlays, player, checks, stitch details, thread colours, machine profiles, dark and light
- [x] Production sheet PDF: trader version (trader ID on every page, refused for failing files) and full version (stitch view, close-ups, all checks, colour stops, run time); every export logged

## Run the server

```
APP_USER_NAME=pp APP_USER_PASSWORD_HASH='<bcrypt hash>' APP_STORAGE_DIR=/data/files \
SPRING_DATASOURCE_URL=jdbc:postgresql://localhost:5432/embro \
java -jar server/target/embro-server-0.1.0-SNAPSHOT.jar
```

Set `APP_SECURE_COOKIE=false` only when trying it locally without HTTPS.
`APP_SHEET_FOOTER` sets the name and contact printed on every production sheet page.
