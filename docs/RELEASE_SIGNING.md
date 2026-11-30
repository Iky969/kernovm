# Release signing notes

The repository currently contains `debug.keystore` and `my-upload-key.jks`.
The CI workflow also generates them with the Android default password and
exports `STORE_PASSWORD` / `KEY_PASSWORD` as the literal value `android`.

Treat these keys as **demo-only**. They are public because they are in git, and
they must not be reused for a Google Play upload key or any production signing
identity.

## Recommended follow-up before any real release
1. Remove both keystores from version control and add them to `.gitignore`
   without the negating `!` rules currently present.
2. Generate a new release keystore locally; never commit it.
3. Store the keystore as a private GitHub Actions secret or artifact and pass
   `STORE_PASSWORD` / `KEY_PASSWORD` from repository secrets.
4. Keep the debug build on a generated debug keystore so contributors can build
   without private material.
5. Rotating the existing exposed keys is safer than assuming they are harmless.

This document intentionally contains no passwords, key material, or secret
values beyond naming the CI variables used by the existing public workflow.
