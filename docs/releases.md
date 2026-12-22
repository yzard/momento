# Android releases

- Android build changes on `main` or manual dispatch on `main` run `.github/workflows/release.yml` on a GitHub-hosted Linux runner.
- The workflow calls `build_android_client.sh release`; Android tools run inside Docker.
- A new Android version publishes a signed APK, AAB and `SHA256SUMS` in GitHub Releases.
- The release gate checks the existing certificate SHA-256, V2/V3 signatures, package ID, version and non-debuggable flag.
- Docker image publishing is currently paused. This workflow does not build or upload service images.

## Signing

Repository secrets:

- `ANDROID_KEYSTORE_BASE64`: the existing Android release keystore, Base64 encoded.
- `ANDROID_KEYSTORE_PASSWORD`: its store/key password.

The workflow decodes the key into a private temporary directory and removes it on success
or failure. Only final APK/AAB files and checksums are uploaded. Keep the same signing key
so installed clients can accept future updates.

- Private keystores and password files are ignored by Git.
- Before building, CI rejects tracked keystore/password files or copies of the signing secret.
- Fork pull requests do not trigger this signing workflow.
- APK/AAB verification certificates are public; the signing private key is not included.

`src/android/version.txt` owns Android's version name and code. Bump it when shipping an
Android update; the workflow's unique release tag identifies each push independently.

## Documentation screenshots

Run **Documentation screenshots** manually in GitHub Actions to capture Android's native
Timeline and Places pages in an isolated Docker emulator. Download the resulting
`readme-android-screenshots` artifact and copy its PNG files into `docs/screenshots/`.
The equivalent Linux command is:

```sh
./build_android_client.sh capture-screenshots
```

The capture uses the actual application and public sample photos, with no production server
or user library access. Photo sources and credits are in
[`tests/common/resources/readme/README.md`](../tests/common/resources/readme/README.md).

For WebGUI captures, start the demo API and Vite in separate terminals:

```sh
mkdir -p build/tmp
export TMPDIR="$PWD/build/tmp" TEMP="$PWD/build/tmp" TMP="$PWD/build/tmp"
python3 tests/common/readme_server.py --port 8000
pnpm --dir src/frontend dev --host 127.0.0.1 --port 5175
```

Then use a local Chromium browser with Playwright:

```sh
uv run --with playwright python src/frontend/tooling/capture_readme.py \
  --url http://127.0.0.1:5175 \
  --browser "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" \
  --output docs/screenshots
```
