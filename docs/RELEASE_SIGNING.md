# Release signing notes

## Keystore is NOT committed

No keystore (`.jks`, `.keystore`, `.p12`, …) lives in this repository, and none
should ever be added. `.gitignore` ignores `*.jks`, `*.keystore`, `*.p12`,
`*.pem`, `*.key`, `keystore.properties`, etc. Release signing material is
supplied at build time through environment variables (CI secrets or local env).

### Environment variables (`app/build.gradle.kts`, `signingConfigs.create("release")`)

| Variable | Required | Notes |
| --- | --- | --- |
| `KEYSTORE_PATH` | for a signed release | Path to the keystore file, **outside** the repo. No in-repo default. `storeFile` is only set when this is provided **and** the file exists. |
| `STORE_PASSWORD` | yes (for signing) | Keystore password. **No default** — the old `?: "android"` fallback is removed. |
| `KEY_ALIAS` | no | Key alias; defaults to `"upload"`. |
| `KEY_PASSWORD` | yes (for signing) | Key password. **No default**. |

### Behavior

- If `STORE_PASSWORD`, `KEY_PASSWORD`, etc. are unset, or
  `KEYSTORE_PATH` is unset/missing, the release build is **not silently signed
  with a committed key**: `signingConfig` is only assigned when a keystore file
  is explicitly provided, otherwise the release output is **unsigned**.
- There is **no `android` default password** anywhere. The previously committed
  keystores `my-upload-key.jks` and `debug.keystore` (with password `android`)
  were removed.
- Debug builds use Android's **default debug keystore**
  (`~/.android/debug.keystore`, alias `androiddebugkey`); no custom `debugConfig`
  is created and no key material is generated into or read from the repo.

## Generating a keystore

Generate a **new** keystore outside the repo (never commit it); store it and its
passwords in your CI secret store, not in files:

```sh
keytool -genkeypair -v \
  -keystore /secure/path/upload-keystore.jks \
  -alias upload -keyalg RSA -keysize 2048 -validity 10000
# then export KEYSTORE_PATH / STORE_PASSWORD / KEY_ALIAS / KEY_PASSWORD
```

## Rotation

Any keystore that was ever committed (notably `my-upload-key.jks` and
`debug.keystore`, and anything exposed in CI logs) must be considered
**compromised** and **rotated**:

1. Remove it from version control and purge it from git history if it contains
   real key material.
2. Generate a brand-new release keystore (above); never reuse the exposed one.
3. For Google Play, use **Play App Signing**; if the upload key was exposed,
   request an **upload key reset** through Play Console. Play-held app signing
   keys are unaffected by an exposed upload key.
4. Debug keys are throwaway; let Android regenerate `~/.android/debug.keystore`.
5. Rotate CI secrets (`STORE_PASSWORD`, `KEY_PASSWORD`, keystore blobs) and
   scan CI output to ensure they are masked, never echoed.

## Release hardening

- `isMinifyEnabled = true` for release (K-11); shrink + obfuscate with
  `proguard-android-optimize.txt` + `app/proguard-rules.pro`. **Room and
  Compose need keep rules** — the existing `app/proguard-rules.pro` ships and is
  applied; extend it there rather than disabling minification.
- Room schemas export to `app/schemas` (`ksp` `room.schemaLocation`) and are
  intentionally **committed**, not gitignored.
- **No Google services** (K-9): the `com.google.gms.google-services` plugin,
  `google-services.json` scaffolding, and `googleServices { … }` config are
  removed; nothing Google is required to build or sign.

This document intentionally contains no passwords, key material, or secret
values; only environment variable names are referenced.
