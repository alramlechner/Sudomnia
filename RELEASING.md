# Releasing

Sudomnia is distributed through **Google Play only** (internal test track and public
production track). There is no other path: the former `selfhosted` flavour with its own
self-update was removed on 2026-11-30. The build has a single variant and holds not a
single permission.

---

## Prerequisites

| | |
|---|---|
| JDK | **25** (Zulu) with Gradle 9.5.0 from the wrapper; JDK 17 also works. Gradle 8.x cannot start on 25, Gradle 9.6+ breaks AGP 8.x. |
| Android SDK | `ANDROID_HOME` set, build-tools 35 present |
| Signing | `android-app/keystore.properties`, not in the repo — template: `keystore.properties.example` |
| Play upload | `android-app/play-service-account.json`, not in the repo — template: `play-service-account.json.example`. Only needed for automated upload. |

The upload key does **not** belong in the repository. Losing it doesn't cost the app
itself (Play App Signing holds the actual signing key), but Google then has to reset
the upload key before the next release.

---

## 1. Version

`version.properties` in the root directory is the single source. Both numbers move
together:

```properties
VERSION_CODE=10
VERSION_NAME=0.5.0
```

`VERSION_CODE` must be **strictly greater** than anything Play has ever seen. Gaps
don't matter, going backwards does, and it can't be undone — Play remembers a
version code even for a discarded release.

Every build that leaves this machine gets its own version, including test builds.
Two artifacts with the same version are the way to go chasing a bug that was never
installed.

## 2. Regenerating generated files

Only when the source has changed:

```bash
python3 tools/generate_app_icon.py       # app icon
python3 tools/render_store_assets.py     # Play icon 512 and feature graphics
```

## 3. Check and build

```bash
cd android-app
export JAVA_HOME=/usr/lib/jvm/zulu-fx-25-arm64
./gradlew test                  # the full test suite
./gradlew test -DsudokuDeep=1   # ~2,500 puzzles, each generated and graded
./gradlew lintRelease
./gradlew bundleRelease
```

The artifact is `app/build/outputs/bundle/release/app-release.aab`.

⚠️ Play wants the **bundle**, not an APK. `assembleRelease` produces an APK for
sideloading onto a test device; that's not what gets uploaded.

## 4. Verify the artifact

What's checked is what ships — not what compiled. "BUILD SUCCESSFUL" is not proof.

```bash
AAB=app/build/outputs/bundle/release/app-release.aab

# Signed with the upload key, not a debug key
jarsigner -verify -verbose:summary -certs "$AAB" | grep "Signed by"

# All three languages are really in there (one string each that only occurs there)
unzip -p "$AAB" base/resources.pb | grep -ac "Verstecktes Single"   # de
unzip -p "$AAB" base/resources.pb | grep -ac "Hidden single"        # en
unzip -p "$AAB" base/resources.pb | grep -ac "Único oculto"         # es

# No update code is in there
unzip -p "$AAB" base/dex/classes.dex | grep -ac "sudomnia/update/"   # must be 0
```

And in the merged manifest, where a dependency can quietly bring back a permission:

```bash
grep -oE '<uses-permission[^>]*>' \
  app/build/intermediates/merged_manifest/release/*/AndroidManifest.xml
```

The only line allowed is `…DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`, which AndroidX
declares about the app itself. In particular, no `INTERNET`. This is exactly what
the CI workflow also checks on every push.

## 5. Commit and tag

```bash
git commit -am "Version 0.5.0 (10)"
git tag -a v0.5.0 -m "Version 0.5.0"
git push && git push --tags
```

## 6. Upload

### Automated

Once `android-app/play-service-account.json` exists:

```bash
cd android-app
./gradlew publishBundle                     # internal track
./gradlew publishBundle --track production  # explicit; never the default
```

The defaults are deliberately harmless: a bare `publishBundle` goes to the
**internal** channel — a named list of at most 100 testers, not the store. Without
the key file, all other tasks keep working, and only the `publish*` tasks fail,
with a message that says so.

⚠️ The Developer API **cannot create the first release of an app.** Google requires
that a bundle be uploaded once by hand through the Console for this package name.
Until then, the manual path applies.

### By hand

Play Console: **Test and release → Production** (or a test channel) → *Create new
release* → upload the `.aab` → release notes → roll out.

Release notes come from `CHANGELOG.md`, shortened. Play allows 500 characters per
language, and `en-US`, `de-DE` and `es-ES` each need their own text.

The store listing itself lives in `store/listing-en.md`, `store/listing-de.md` and
`store/listing-es.md` — including the data-safety answers and the categorisation
(which applies once, not per language). Keep these files in sync with what's
actually entered in the Console, or the next release gets edited from a stale
source.

---

## First release only

Happens once and isn't part of the routine:

1. **Identity verification** of the developer account.
2. **Create the app in the Console**: name, default language, "app" vs. "game", free.
3. **Closed testing with 12 testers over 14 consecutive days** — a requirement for
   new personal developer accounts before production is unlocked. By far the
   slowest step, and it depends on people, not code. Start early.
4. **Play App Signing**: accept the default (Google generates the signing key; the local key is the upload key).
5. **Screenshots**: phone, 7" and 10" tablet. They must show the real app, so they
   have to be taken on a device — see `store/screenshots/README.md`.

---

## Pitfalls

- **Change the version only in `version.properties`.** `build.gradle.kts` reads it
  from there; a second place would be immediately inconsistent.
- **Test builds on a device** go through Internal App Sharing (signed with the real Play
  App Signing key), not through locally signed APKs — those carry the upload key and refuse
  to update a store install (`INSTALL_FAILED_UPDATE_INCOMPATIBLE`).
