# Momento production deployment

Momento deployed commit `5d25238ce1e83d606b14126b2941dc3edfbb3ae5` on December 6, 2026. The production health checks and Docker Hub digest comparison passed.

## Source and build

The clean local `main` branch contained three commits above `179b7de`. The normal push advanced `origin/main` to the same commit. GitHub ran both audits on that commit. Both passed. [Dependency security run 47617702926](https://github.com/yzard/momento/actions/runs/47617702926)

| Commit | Change |
| --- | --- |
| `f8640fd` | Added Sign out with confirmation in Settings |
| `b410b8d` | Removed Sign out from the sidebar footer |
| `5d25238` | Aligned the User Management columns |

The requested API-only wrapper called the repository release script for Android and built the API image. The Android script reused the signed release artifacts. The pre-build scan found no debug APK to archive. The Arch LLM image kept its original ID. The final repository check found a clean tree at the same commit as `origin/main`.

## Production and rollback

| Item | Result |
| --- | --- |
| API image ID on Arch and NAS | `sha256:7d0fa93a6813ccad339ad13ed8c9544483b833f633f82af3e812f748d3e10fed` |
| Docker Hub tags | `zhuoyin/momento:20261206-5d25238` and `zhuoyin/momento:latest` |
| Docker Hub manifest digest for both tags | `sha256:6c25b8fa3b41e9115147280f74cb3f90a9f0a02571dde1a647fec547ce90a3ad` |
| Previous production image ID | `sha256:76dc99525f586ad7d83ccbf43573cb998a136981fb1215631dab338d117ef204` |
| Rollback retained on Arch | `zhuoyin/momento:rollback-20261206-179b7de` |
| Final NAS tag for this repository | `zhuoyin/momento:latest` |

Before the build, the running NAS container and both hosts’ latest tags matched the previous production image ID. Both new rollback tags matched that ID. Arch retained every prior dated and rollback tag, including `rollback-20261206-70a748c`.

Docker transferred the dated and latest tags to NAS. Compose recreated only `momento-api` with `--pull never --force-recreate --no-deps`. The container logged `Starting Momento API on 0.0.0.0:8000`. It started at 06:30:37 UTC and still reported running, exit code 0, and zero restarts after cleanup at 06:31:33 UTC.

After the health checks, Docker pushed the dated tag, then latest. The registry manifest referenced the deployed image ID. NAS cleanup removed the local dated and rollback tags. Both protected SQLite snapshot files remained present. The deployment made no Caddy changes.

## Public health checks

| Request or asset | Observed result |
| --- | --- |
| GET `/`, `/login`, `/settings` | Each returned HTTP 200 with HTML |
| Unauthenticated POST `/api/v1/user/get` and `/api/v1/user/list` | Each returned HTTP 401 with a JSON error |
| Main bundle `index-NTGzgDtj.js` | Contains the account settings link. The former sidebar Logout button label was present in the previous bundle and absent in this release. |
| Settings bundle `Settings-DFg_6lBd.js` | Contains the “Sign out?” dialog title, confirmation question, and “Sign out” action |
| Admin bundle `AdminLayout-BjxSIMx2.js` | Contains the revised Managed users table class, column header scope, and Concurrency action |
| GET `/momento-android.apk` | Returned HTTP 200. Downloaded bytes matched the signed release APK. |

The web checks used JavaScript that the public site served. They did not exercise an authenticated sign-out or visually measure table columns.

## Android release

| Item | Result |
| --- | --- |
| APK | `/home/zyin/dev/momento/dist/android/momento-client-android-1.0.29.apk` |
| Size | 16,923,276 bytes |
| Public APK comparison | UNCHANGED |
| SHA-256 before deployment, after deployment, and on disk | `4b49eb9d6982717f668f84504f0a148c17529c918610ae83252c6685559c06d2` |
| Package from aapt | `io.github.yzard.momento` |
| Version name and code from aapt | `1.0.29` and `1000029` |
| Signing | `apksigner verify` passed. aapt reported no debuggable flag. |

The Android metadata and signature checks ran inside Docker through `./build_android_client.sh shell`. [APK metadata](apk.txt)

## Skill files opened

- `/home/zyin/.codex/skills/docker-build/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/SKILL.md`
- `/home/zyin/.codex/skills/project-structure/SKILL.md`
- `/home/zyin/.codex/skills/general-coding/SKILL.md`
- `/home/zyin/.codex/skills/add-modify-codebase/references/client-navigation.md`

The four skill entrypoints resolve to the matching files under `/home/zyin/dev/skills/`.
