# LSPrivilege+ release workflow

Pushing a tag matching `v*` runs `.github/workflows/release.yml`, builds
`:poc-hub:assembleRelease` with the project's release keystore, verifies the APK
signature, uploads the APK as a workflow artifact and publishes a GitHub
Release with the APK attached. `workflow_dispatch` builds and uploads an
artifact without creating a release.

Required repository secrets:

- `LSPLUS_KEYSTORE_BASE64` — base64 of the PKCS12 release keystore.
- `LSPLUS_KEY_ALIAS` — key alias (`lspplus`).
- `LSPLUS_STORE_PASSWORD` — store password.
- `LSPLUS_KEY_PASSWORD` — key password.

The keystore and passwords are kept only in the private `ZeroTen15378/Private`
LFS repository (`signing/`); they are never committed to source.
