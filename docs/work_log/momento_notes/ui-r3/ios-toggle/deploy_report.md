# Momento deployment

Commit `afd6fcbc58836cf6e8c95c68876c00bc0b940def` reached `origin/main` through a fast-forward push. Both GitHub audits passed for that commit. [GitHub audit run](https://github.com/yzard/momento/actions/runs/47618846969)

The NAS runs the API image tagged for this commit. Only iOS source and its UI test changed. The API-only release build reused the existing API image and signed Android artifacts. This deployment did not build or distribute an iOS app.

## Release and rollback

| Item | Verified result |
| --- | --- |
| Docker Hub tags | `zhuoyin/momento:20261206-afd6fcb` and `zhuoyin/momento:latest` |
| Registry digest for both tags | `sha256:6c25b8fa3b41e9115147280f74cb3f90a9f0a02571dde1a647fec547ce90a3ad` |
| Running NAS image ID | `sha256:7d0fa93a6813ccad339ad13ed8c9544483b833f633f82af3e812f748d3e10fed` |
| Rollback | Arch and NAS tagged the running image as `rollback-20261206-5d25238` before the build. Arch retains this tag and the two older protected rollback tags. |
| NAS rollout | Docker loaded the dated and latest tags. Compose recreated only `momento-api` at 06:40:30 UTC on December 6, 2026. |
| Final container state | Running with zero restarts. No Docker health check is configured. Public requests below verified service readiness. |
| Cleanup | NAS retains only `zhuoyin/momento:latest` for this repository. Both protected database snapshots remain present. |

## Public verification

| Request | Result |
| --- | --- |
| GET `/`, `/login`, `/settings` with HTML requested | 200 and HTML for all three |
| Unauthenticated POST `/api/v1/user/get` and `/api/v1/user/list` | 401 and a JSON error for both |
| Served Settings JavaScript | `Settings-DFg_6lBd.js` contains the Sign out confirmation dialog and action |
| GET `/momento-android.apk` | 200 and 16,923,276 bytes. SHA-256 matched the previous public APK and the signed local release. |

The first request during startup returned 502. After startup, a probe without an HTML Accept header received 404 on `/login`. All three browser routes passed with `Accept: text/html`.

The public APK was UNCHANGED. Its SHA-256 is `4b49eb9d6982717f668f84504f0a148c17529c918610ae83252c6685559c06d2`. Docker-based Android tools confirmed version 1.0.29 (1000029), a valid signature, and no debuggable flag. No debug APK needed archiving.

The API-only wrapper matched the repository build script with the documented root path and LLM build flag substitutions. The local worktree was clean after deployment. The implementation report lists the six skill files opened. [Verification logs](deploy/)
