# Momento UI R1 production deployment

The NAS served the UI release and signed Android 1.0.27 APK at `photos.zhuoyin.info`. All required production checks passed. Final checks completed on December 6, 2026 at 00:01 EST. The release uses the December 5 tag specified in the brief.

## Source and build

| Item | Result |
| --- | --- |
| Final commit | `7553fca570d9e2bef96812b04fc1f91ceb5da06d` |
| Git push | Normal fast-forward of `origin/main` from `ec9cd8f` through UI fix `8258a07` to version bump `7553fca`. Local and remote main match. The working tree is clean. |
| Dependency security | Both `rust-audit` and `frontend-audit` passed before the build. [GitHub Actions run](https://github.com/yzard/momento/actions/runs/47610312890) |
| Release tag | `zhuoyin/momento:20261205-7553fca` |
| Previous production image | `sha256:df7f319018961087344dacb3f6d590cc495f9d5fe023e72214d4f32444a5facf` |
| Rollback tag | `zhuoyin/momento:rollback-20261203-ec9cd8f` matched the previous production image on Arch and NAS before the build. |
| New API image | `sha256:b711d0449ec46887336939f8288650ba042fc2e22b116e04784336e405031cda` |
| Build scope | The API-only wrapper called the Docker Android release entrypoint and embedded the signed APK. |

## Android release

| Item | Result |
| --- | --- |
| Local APK | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.27.apk` |
| Public APK | [Download Android 1.0.27](https://photos.zhuoyin.info/momento-android.apk) |
| Size | 16,923,280 bytes |
| SHA-256 | `cf14a3c4e86030ea7745db54994a978f8f556767bed99d607e32aed820257ae2` |
| Package | `io.github.yzard.momento` |
| Version name and code | `1.0.27` and `1000027`, read by containerized `aapt` |
| Previous release | Archived the 1.0.26 APK and AAB in `/home/zyin/momento_refactor/dist-android-1.0.26/`. |

## Production checks

Compose recreated only `momento-api` with `--pull never --force-recreate --no-deps`. Its log contained `Starting Momento API on 0.0.0.0:8000`.

| Check | Observed result |
| --- | --- |
| Public GET requests to `/` and `/login` | Both returned HTTP 200 and HTML. |
| Unauthenticated POST requests to `/api/v1/album/list` and `/api/v1/trash/list` | Both returned HTTP 401 and JSON with a nonempty `detail` field. |
| Public APK | HTTP 200. The complete download matched the local APK byte for byte, including its package and version metadata. |
| Public JavaScript | `/assets/index-7uxFyMGD.js` contained `momento.sidebarCollapsed`. |
| Container | The running container used the new image. Three inspections showed the same container ID, zero restarts, and exit code 0. |

The initial Python HTTPS probe encountered a connection reset before it received a response. All public checks passed with curl using normal TLS verification.

## Publication and cleanup

Docker Hub accepted both pushes after the public checks passed. Registry inspection returned the same manifest digest for both tags.

| Docker Hub tag | Manifest digest |
| --- | --- |
| `zhuoyin/momento:20261205-7553fca` | `sha256:d69a318bd5da1e8440634ae54c02d3a0eb21516022747db49fb06766a04767dd` |
| `zhuoyin/momento:latest` | `sha256:d69a318bd5da1e8440634ae54c02d3a0eb21516022747db49fb06766a04767dd` |

NAS cleanup removed the local dated and rollback tags. The sole NAS tag for this repository is `zhuoyin/momento:latest`, which points to the running image. Arch retains the previous dated and rollback tags along with the new dated tag and `latest`.

The deployment did not modify Caddy, the LLM service, registry tag history, or the two protected database snapshots. It did not create a database backup. Deployment output contained no credentials or keystore passwords. The final process check found only this active Codex session and its helper, with no leftover reviewer, Codex, or agy workers.

## Remaining validation

The physical Fold retest is pending. This release did not include an iOS build or an authenticated browser interaction test.
