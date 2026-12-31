# LSPrivilege+ release workflow

Pushing a tag matching `v*` runs `.github/workflows/release.yml`, builds
`:poc-hub:assembleRelease` with the project's unified Android signing keystore,
verifies the APK signature, uploads the APK as a workflow artifact and
publishes a GitHub Release with the APK attached. `workflow_dispatch` builds
and uploads an artifact without creating a release.

Required repository secrets (GitHub Actions secrets; never public):

- `ANDROID_KEYSTORE_BASE64` — base64 of the unified PKCS12 keystore.
- `ANDROID_KEY_ALIAS` — key alias (`night5449791`).
- `ANDROID_KEYSTORE_PASSWORD` — store password.
- `ANDROID_KEY_PASSWORD` — key password.

The keystore and passwords are kept only in GitHub Actions secrets and outside
the repository; they are never committed to source or uploaded as artifacts.
Workflows decode the keystore to `$RUNNER_TEMP`, restrict signing to trusted
events, and remove the decoded file after the build.
