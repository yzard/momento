# Momento rollback cleanup

Authorization: Zhuo Yin, request t53u / AL-13. Scope: local Arch Docker and NAS Docker over SSH.

## Before cleanup

All tags below belong to `zhuoyin/momento`. Docker reports sizes in decimal units. Creation times include the host time zone.

### Arch

| Tag | Full image ID | Size | Created |
|---|---|---:|---|
| 20261201-adef50c | sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 | 302MB | 2026-12-01 05:48:16 -0500 EST |
| latest | sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 | 302MB | 2026-12-01 05:48:16 -0500 EST |
| 20261201-1063878 | sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586 | 302MB | 2026-12-01 04:23:24 -0500 EST |
| rollback-20261201-1063878 | sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586 | 302MB | 2026-12-01 04:23:24 -0500 EST |
| 20261201-270275f | sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc | 302MB | 2026-12-01 02:46:15 -0500 EST |
| rollback-20261201-270275f | sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc | 302MB | 2026-12-01 02:46:15 -0500 EST |
| 20261201-7f3cc9c | sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b | 302MB | 2026-12-01 02:03:40 -0500 EST |
| rollback-20261201-7f3cc9c | sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b | 302MB | 2026-12-01 02:03:40 -0500 EST |
| 20261201-12cb122 | sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc | 302MB | 2026-12-01 01:16:23 -0500 EST |
| rollback-20261201-12cb122 | sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc | 302MB | 2026-12-01 01:16:23 -0500 EST |
| 20261130-c674c05 | sha256:64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511 | 302MB | 2026-12-01 00:02:48 -0500 EST |
| rollback-20261201-c674c05 | sha256:64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511 | 302MB | 2026-12-01 00:02:48 -0500 EST |
| 20261130-c7b795d | sha256:c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98 | 302MB | 2026-11-30 23:57:55 -0500 EST |
| rollback-20261130-c7b795d | sha256:c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98 | 302MB | 2026-11-30 23:57:55 -0500 EST |
| 20261130-30ca3d8 | sha256:48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d | 302MB | 2026-11-30 20:17:34 -0500 EST |
| rollback-20261130-30ca3d8 | sha256:48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d | 302MB | 2026-11-30 20:17:34 -0500 EST |
| 20261130-b263008 | sha256:c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea | 302MB | 2026-11-30 18:27:39 -0500 EST |
| rollback-20261130-3b1c458 | sha256:c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea | 302MB | 2026-11-30 18:27:39 -0500 EST |
| 20261130-e215ae1 | sha256:f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558 | 302MB | 2026-11-30 14:00:42 -0500 EST |
| rollback-20261130-e215ae1 | sha256:f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558 | 302MB | 2026-11-30 14:00:42 -0500 EST |
| 20261130-612fde0 | sha256:69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b | 302MB | 2026-11-30 06:57:07 -0500 EST |
| rollback-20261130-612fde0 | sha256:69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b | 302MB | 2026-11-30 06:57:07 -0500 EST |
| 20261130-4721a45 | sha256:2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c | 302MB | 2026-11-30 05:53:16 -0500 EST |
| rollback-20261130-4721a45 | sha256:2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c | 302MB | 2026-11-30 05:53:16 -0500 EST |
| 20261130-5ad39f5 | sha256:afee27b4228ea9fa82dff954575acb4b123f540a88f3621600b3564dcd716a47 | 302MB | 2026-11-30 04:23:53 -0500 EST |

Docker image usage (type, count, size, reclaimable): `Images|102|108.1GB|36.06GB (33%)`.

Container inspection: `Error response from daemon: No such container: momento-api`.

### NAS

| Tag | Full image ID | Size | Created |
|---|---|---:|---|
| 20261201-adef50c | sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 | 302MB | 2026-12-01 05:48:16 -0500 EST |
| latest | sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 | 302MB | 2026-12-01 05:48:16 -0500 EST |
| 20261201-1063878 | sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586 | 302MB | 2026-12-01 04:23:24 -0500 EST |
| rollback-20261201-1063878 | sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586 | 302MB | 2026-12-01 04:23:24 -0500 EST |
| 20261201-270275f | sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc | 302MB | 2026-12-01 02:46:15 -0500 EST |
| rollback-20261201-270275f | sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc | 302MB | 2026-12-01 02:46:15 -0500 EST |
| 20261201-7f3cc9c | sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b | 302MB | 2026-12-01 02:03:40 -0500 EST |
| rollback-20261201-7f3cc9c | sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b | 302MB | 2026-12-01 02:03:40 -0500 EST |
| 20261201-12cb122 | sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc | 302MB | 2026-12-01 01:16:23 -0500 EST |
| rollback-20261201-12cb122 | sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc | 302MB | 2026-12-01 01:16:23 -0500 EST |
| 20261130-c674c05 | sha256:64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511 | 302MB | 2026-12-01 00:02:48 -0500 EST |
| rollback-20261201-c674c05 | sha256:64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511 | 302MB | 2026-12-01 00:02:48 -0500 EST |
| 20261130-c7b795d | sha256:c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98 | 302MB | 2026-11-30 23:57:55 -0500 EST |
| rollback-20261130-c7b795d | sha256:c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98 | 302MB | 2026-11-30 23:57:55 -0500 EST |
| 20261130-30ca3d8 | sha256:48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d | 302MB | 2026-11-30 20:17:34 -0500 EST |
| rollback-20261130-30ca3d8 | sha256:48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d | 302MB | 2026-11-30 20:17:34 -0500 EST |
| 20261130-b263008 | sha256:c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea | 302MB | 2026-11-30 18:27:39 -0500 EST |
| rollback-20261130-3b1c458 | sha256:c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea | 302MB | 2026-11-30 18:27:39 -0500 EST |
| 20261130-e215ae1 | sha256:f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558 | 302MB | 2026-11-30 14:00:42 -0500 EST |
| rollback-20261130-e215ae1 | sha256:f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558 | 302MB | 2026-11-30 14:00:42 -0500 EST |
| 20261130-612fde0 | sha256:69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b | 302MB | 2026-11-30 06:57:07 -0500 EST |
| rollback-20261130-612fde0 | sha256:69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b | 302MB | 2026-11-30 06:57:07 -0500 EST |
| 20261130-4721a45 | sha256:2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c | 302MB | 2026-11-30 05:53:16 -0500 EST |
| rollback-20261130-4721a45 | sha256:2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c | 302MB | 2026-11-30 05:53:16 -0500 EST |
| 20261130-5ad39f5 | sha256:afee27b4228ea9fa82dff954575acb4b123f540a88f3621600b3564dcd716a47 | 302MB | 2026-11-30 04:23:53 -0500 EST |
| rollback-20261130-afee27b | sha256:afee27b4228ea9fa82dff954575acb4b123f540a88f3621600b3564dcd716a47 | 302MB | 2026-11-30 04:23:53 -0500 EST |
| rollback-20261130 | sha256:ddc152dea7c66d8e4f6e912e4f2398a721d45ecbf306c18440c75d843dd6fe26 | 302MB | 2026-11-10 15:15:22 -0500 EST |

Docker image usage (type, count, size, reclaimable): `Images|59|10.35GB|4.021GB (38%)`.

Container inspection: `Status=running Running=true Image=zhuoyin/momento:latest ImageID=sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 Started=2026-12-01T10:49:03.606228174Z Exit=0`.

Docker Engine reported 108,079,113,535 bytes of image layers on Arch and 10,350,519,620 bytes on NAS before cleanup.

## Arch removals

| Removed tag | Full image ID | Image outcome |
|---|---|---|
| rollback-20261201-1063878 | sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586 | Kept under `20261201-1063878`. |
| rollback-20261201-270275f | sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc | Kept under `20261201-270275f`. |
| rollback-20261201-7f3cc9c | sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b | Kept under `20261201-7f3cc9c`. |
| rollback-20261201-12cb122 | sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc | Kept under `20261201-12cb122`. |
| rollback-20261201-c674c05 | sha256:64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511 | Kept under `20261130-c674c05`. |
| rollback-20261130-c7b795d | sha256:c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98 | Kept under `20261130-c7b795d`. |
| rollback-20261130-30ca3d8 | sha256:48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d | Kept under `20261130-30ca3d8`. |
| rollback-20261130-3b1c458 | sha256:c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea | Kept under `20261130-b263008`. |
| rollback-20261130-e215ae1 | sha256:f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558 | Kept under `20261130-e215ae1`. |
| rollback-20261130-612fde0 | sha256:69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b | Kept under `20261130-612fde0`. |
| rollback-20261130-4721a45 | sha256:2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c | Kept under `20261130-4721a45`. |

## NAS removals

| Removed tag | Full image ID | Image outcome |
|---|---|---|
| rollback-20261201-1063878 | sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586 | Kept under `20261201-1063878`. |
| rollback-20261201-270275f | sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc | Kept under `20261201-270275f`. |
| rollback-20261201-7f3cc9c | sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b | Kept under `20261201-7f3cc9c`. |
| rollback-20261201-12cb122 | sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc | Kept under `20261201-12cb122`. |
| rollback-20261201-c674c05 | sha256:64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511 | Kept under `20261130-c674c05`. |
| rollback-20261130-c7b795d | sha256:c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98 | Kept under `20261130-c7b795d`. |
| rollback-20261130-30ca3d8 | sha256:48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d | Kept under `20261130-30ca3d8`. |
| rollback-20261130-3b1c458 | sha256:c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea | Kept under `20261130-b263008`. |
| rollback-20261130-e215ae1 | sha256:f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558 | Kept under `20261130-e215ae1`. |
| rollback-20261130-612fde0 | sha256:69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b | Kept under `20261130-612fde0`. |
| rollback-20261130-4721a45 | sha256:2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c | Kept under `20261130-4721a45`. |
| rollback-20261130-afee27b | sha256:afee27b4228ea9fa82dff954575acb4b123f540a88f3621600b3564dcd716a47 | Kept under `20261130-5ad39f5`. |
| rollback-20261130 | sha256:ddc152dea7c66d8e4f6e912e4f2398a721d45ecbf306c18440c75d843dd6fe26 | Docker deleted the unused image with its last tag. |

## Final inventory and disk usage

| Host | Docker images before → after | Image layer bytes before | Image layer bytes after | Bytes freed |
|---|---:|---:|---:|---:|
| Arch | 102 → 102 | 108,079,113,535 | 108,079,113,535 | 0 |
| NAS | 59 → 58 | 10,350,519,620 | 10,057,419,915 | 293,099,705 |

Docker Engine’s `/system/df` endpoint supplied the image layer byte counts. These measure Docker image storage across each host. Shared layers count once.

Arch freed 0 B. All 11 rollback tags shared images with dated release tags. On NAS, 12 of 13 rollback tags shared images with dated release tags. Docker freed 293,099,705 bytes when it removed the last tag from image `ddc152dea7c66`.

Before that removal, inspection of all 24 NAS containers found zero references to that image. Docker also released its repository digest with the final tag. A subsequent inspection by full ID returned `No such image`. No rollback image remained untagged for a separate deletion. Docker refused no removals.

Both hosts have zero rollback tags. Each retains `latest` and `20261201-adef50c` on `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13`. Every dated release tag still resolves to its original image ID.

### Older dated release tags kept on both hosts

| Tag | Image ID (short) | Arch size | NAS size |
|---|---|---:|---:|
| 20261130-30ca3d8 | 48627c7e326a | 302MB | 302MB |
| 20261130-4721a45 | 2550f703eebb | 302MB | 302MB |
| 20261130-5ad39f5 | afee27b4228e | 302MB | 302MB |
| 20261130-612fde0 | 69913fd382e8 | 302MB | 302MB |
| 20261130-b263008 | c1b012df34d3 | 302MB | 302MB |
| 20261130-c674c05 | 64566796538d | 302MB | 302MB |
| 20261130-c7b795d | c6c244c2119f | 302MB | 302MB |
| 20261130-e215ae1 | f0cef0fedc94 | 302MB | 302MB |
| 20261201-1063878 | f5eeea83bbdf | 302MB | 302MB |
| 20261201-12cb122 | 9d80fd71d153 | 302MB | 302MB |
| 20261201-270275f | 67111b280729 | 302MB | 302MB |
| 20261201-7f3cc9c | 14a94d09694d | 302MB | 302MB |

## Health after cleanup

NAS `momento-api` inspection returned the same image ID and start time before and after cleanup.

```text
Status=running Running=true Image=zhuoyin/momento:latest ImageID=sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 Started=2026-12-01T10:49:03.606228174Z Exit=0
```

Arch inspection returned `No such container: momento-api` before and after cleanup. Docker listed zero Arch containers using the current image.

| GET request | From Arch | From NAS |
|---|---:|---:|
| `https://photos.zhuoyin.info/` | 200 | 200 |
| `https://photos.zhuoyin.info/login` | 200 | 200 |

Both requests used HTTPS without credentials or redirect following.

## AL-13 phase 2 | Older dated Momento releases

### Before cleanup

Docker Engine reports `LayersSize` in bytes for all local images. Shared layers count once per host. Size in the inventory is the cumulative size of each image.

#### Arch

Inventory at `2026-12-02T11:02:31.865091+00:00`. Docker reported 108,079,113,535 image layer bytes across 102 images.

| Tag | Image ID | Size (bytes) | Created (UTC) |
|---|---|---:|---|
| `zhuoyin/momento:latest` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` | 302176950 | 2026-12-01T10:48:16.113669878Z |
| `zhuoyin/momento:20261201-adef50c` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` | 302176950 | 2026-12-01T10:48:16.113669878Z |
| `zhuoyin/momento:20261201-7f3cc9c` | `sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b` | 302133142 | 2026-12-01T07:03:40.616710242Z |
| `zhuoyin/momento:20261201-270275f` | `sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc` | 302133394 | 2026-12-01T07:46:15.396216258Z |
| `zhuoyin/momento:20261201-12cb122` | `sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc` | 302132599 | 2026-12-01T06:16:23.534720005Z |
| `zhuoyin/momento:20261201-1063878` | `sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586` | 302141683 | 2026-12-01T09:23:24.536637173Z |
| `zhuoyin/momento:20261130-e215ae1` | `sha256:f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558` | 301540951 | 2026-11-30T19:00:42.509159789Z |
| `zhuoyin/momento:20261130-c7b795d` | `sha256:c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98` | 302164819 | 2026-12-01T04:57:55.689931504Z |
| `zhuoyin/momento:20261130-c674c05` | `sha256:64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511` | 302166233 | 2026-12-01T05:02:48.286864219Z |
| `zhuoyin/momento:20261130-b263008` | `sha256:c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea` | 302096148 | 2026-11-30T23:27:39.384239578Z |
| `zhuoyin/momento:20261130-612fde0` | `sha256:69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b` | 301538884 | 2026-11-30T11:57:07.564021317Z |
| `zhuoyin/momento:20261130-5ad39f5` | `sha256:afee27b4228ea9fa82dff954575acb4b123f540a88f3621600b3564dcd716a47` | 301549452 | 2026-11-30T09:23:53.260948439Z |
| `zhuoyin/momento:20261130-4721a45` | `sha256:2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c` | 301538884 | 2026-11-30T10:53:16.105709519Z |
| `zhuoyin/momento:20261130-30ca3d8` | `sha256:48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d` | 302245990 | 2026-12-01T01:17:34.829119817Z |

Inspected 7 running and stopped containers. None used an older dated image.

`momento-api` before cleanup: `No such container: momento-api`.

#### NAS

Inventory at `2026-12-02T11:02:41.579811+00:00`. Docker reported 10,057,419,915 image layer bytes across 58 images.

| Tag | Image ID | Size (bytes) | Created (UTC) |
|---|---|---:|---|
| `zhuoyin/momento:latest` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` | 302176950 | 2026-12-01T10:48:16.113669878Z |
| `zhuoyin/momento:20261201-adef50c` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` | 302176950 | 2026-12-01T10:48:16.113669878Z |
| `zhuoyin/momento:20261201-7f3cc9c` | `sha256:14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b` | 302133142 | 2026-12-01T07:03:40.616710242Z |
| `zhuoyin/momento:20261201-270275f` | `sha256:67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc` | 302133394 | 2026-12-01T07:46:15.396216258Z |
| `zhuoyin/momento:20261201-12cb122` | `sha256:9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc` | 302132599 | 2026-12-01T06:16:23.534720005Z |
| `zhuoyin/momento:20261201-1063878` | `sha256:f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586` | 302141683 | 2026-12-01T09:23:24.536637173Z |
| `zhuoyin/momento:20261130-e215ae1` | `sha256:f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558` | 301540951 | 2026-11-30T19:00:42.509159789Z |
| `zhuoyin/momento:20261130-c7b795d` | `sha256:c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98` | 302164819 | 2026-12-01T04:57:55.689931504Z |
| `zhuoyin/momento:20261130-c674c05` | `sha256:64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511` | 302166233 | 2026-12-01T05:02:48.286864219Z |
| `zhuoyin/momento:20261130-b263008` | `sha256:c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea` | 302096148 | 2026-11-30T23:27:39.384239578Z |
| `zhuoyin/momento:20261130-612fde0` | `sha256:69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b` | 301538884 | 2026-11-30T11:57:07.564021317Z |
| `zhuoyin/momento:20261130-5ad39f5` | `sha256:afee27b4228ea9fa82dff954575acb4b123f540a88f3621600b3564dcd716a47` | 301549452 | 2026-11-30T09:23:53.260948439Z |
| `zhuoyin/momento:20261130-4721a45` | `sha256:2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c` | 301538884 | 2026-11-30T10:53:16.105709519Z |
| `zhuoyin/momento:20261130-30ca3d8` | `sha256:48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d` | 302245990 | 2026-12-01T01:17:34.829119817Z |

Inspected 24 running and stopped containers. None used an older dated image.

`momento-api` before cleanup: `Status=running Running=true Image=zhuoyin/momento:latest ImageID=sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13 Started=2026-12-01T10:49:03.606228174Z Exit=0`.


## AL-13 follow-up after t54u and t55u | 2026-12-02

The 06:01 EST phase-2 run deleted 12 dated release images from local Docker on both hosts. All 12 tags are missing from Docker Hub. This follow-up found no complete copy to restore. The current release survives on both hosts.

### Changes and health

| Host | Follow-up action | Final `zhuoyin/momento` tags | Local image ID |
|---|---|---|---|
| Arch | No image or tag changes | `latest`, `20261201-adef50c` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` |
| NAS | Removed the local tag `20261201-adef50c` | `latest` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` |

Before removing the NAS tag, both tags and the running container resolved to the recorded image ID. Docker reported only `Untagged: zhuoyin/momento:20261201-adef50c`. The explicit t55u instruction covered this alias. Arch retains the dated tag. All registry operations were read-only.

The NAS container `momento-api` was running before and after the untag. Its container ID was `e2960eb2badf068c9e4c23b4b13024b8de08689df044a0a3aaaa96ad966df000`. Its image ID matched the NAS row above. Its start time stayed at `2026-12-01T10:49:03.606228174Z`. Docker reported zero restarts. Direct HTTPS GET requests to `https://photos.zhuoyin.info/` and `https://photos.zhuoyin.info/login` each returned HTTP 200 before and after the untag.

### Requested release tags missing from Docker Hub

Each row identifies the original image by its full configuration hash. Docker Hub returned “not found” for each named tag. Its repository also returned HTTP 404 for each configuration blob. A missing tag has no registry digest to compare. Both GHCR namespaces returned HTTP 403 for every row, so their tag status and digests remain unknown.

| Dated tag | Last known local image ID (SHA-256) | Docker Hub tag | Local result |
|---|---|---|---|
| `20261201-adef50c` | `d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` | Missing | Arch keeps this tag. NAS keeps the image under `latest`. |
| `20261201-1063878` | `f5eeea83bbdf26481251f3c00d65e3376d68ee3bf09589ddf38af7e5a10a9586` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261201-270275f` | `67111b280729e68693c8bcd0059848563040be08348ee1f4106e487cff7d57fc` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261201-7f3cc9c` | `14a94d09694ddfae6b307cea45461b577832bde5f1003de7dded596de448c25b` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261201-12cb122` | `9d80fd71d153b6615a64c43ebe47a1411deb6a189322d72561ab80d41a8544fc` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261130-c674c05` | `64566796538da464e726bdfdcfa32f81d5be70fe2e3b25c5f794ab7c81612511` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261130-c7b795d` | `c6c244c2119f064aa28f1f6fb9eabf62a042485c139d93f9cfa30aa79552bc98` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261130-30ca3d8` | `48627c7e326aa3bcf0de6a292cef181cc1710eb76a1eb894812b75e68d666f9d` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261130-b263008` | `c1b012df34d357cea6f0ecf3d1efcf03cb3b6dc53e6db7e88f19bfa57dad2bea` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261130-e215ae1` | `f0cef0fedc94178efc54ad556290fcb5075b3b67b523749070825f0cb88d9558` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261130-612fde0` | `69913fd382e8fc7444a194841b3498042d56b215cc55edf331c9d2fe1c82622b` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261130-4721a45` | `2550f703eebbc131b8826d611df6b75824001826fe1f227b239a1255dc2ea11c` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |
| `20261130-5ad39f5` | `afee27b4228ea9fa82dff954575acb4b123f540a88f3621600b3564dcd716a47` | Missing | First phase-2 run deleted it on both hosts. No complete copy found. |

### Tags present on Docker Hub

Docker Hub listed 17 tags in one page. These include `latest`, its version alias, and all 15 additional tags with dates in their names. The table gives the digest of each tag and the configuration digest of its Linux amd64 image. Both columns use SHA-256. Docker compares a local image ID with the configuration digest. The tag digest identifies the registry manifest or index.

| Docker Hub tag | Registry tag digest | Linux amd64 configuration digest |
|---|---|---|
| `latest` | `sha256:9cfbb9f8acde58e4f2e28f62f0927ef755d4df4a9570f91beddf8b0d7dec1900` | `sha256:ddc152dea7c66d8e4f6e912e4f2398a721d45ecbf306c18440c75d843dd6fe26` |
| `1.0.0` | `sha256:9cfbb9f8acde58e4f2e28f62f0927ef755d4df4a9570f91beddf8b0d7dec1900` | `sha256:ddc152dea7c66d8e4f6e912e4f2398a721d45ecbf306c18440c75d843dd6fe26` |
| `web-ui-20261108` | `sha256:01d83f0c8b20005da1d227be036c28715ef3c7b0a6a119e9dd3904a80d5f20bb` | `sha256:85b270346588a3aa05f564ca33d73bc0cfbeaca322866ec80b2da9cd42e53145` |
| `backup-priority-20261107` | `sha256:810ebbced96a27045b01a3c3f7d55b6058d0e316e517cdac2a3485f60193e219` | `sha256:490fda7b56758eefb2a0e7aa8690786e0a4d80edb8126da29752cae07c9049e3` |
| `bulk-backup-20261107` | `sha256:0dce6f5220190270b9180af773cb45405320108316fdf39bd7e0241dc8b6d146` | `sha256:e0e5e957527aafb099b7bc0af67050be837267193d7cb41d02176623853fc376` |
| `backup-progress-20261107` | `sha256:f7d56d5b88223651e806017afe20e3ef45274e94c1daa62355ee7a25786c7565` | `sha256:60c7599cd6ce12d8d15c588c1367be7c70c843f001e39432a792f32020c9b9d6` |
| `backup-edge-20261107` | `sha256:d58937769ac0e40aa23df05f340086a3f3bea14f352585205bf740d31df95854` | `sha256:c603a4171dac965dfb317d760b0f166fffcc8dc207b304468e8facc57331721b` |
| `backup-presentation-20261107` | `sha256:f9ec23b48fa21953f1682a6eb8c64c9a1a8b8b8299ca5de63f4052f32e6733da` | `sha256:2586bbd6e0718b01171f26bbac53f2edc4d2257718f120e1380c8683253d810a` |
| `cache-clear-playback-20261107` | `sha256:515aa6fb830a0a47ab0217b61bf657088427ef40ff17b53c92585229cb4a7b07` | `sha256:e86352091920ed04cd2a1bfaf9bc3ec73fc4155814d76ef71ea0e160775acfbf` |
| `native-playback-20261107` | `sha256:84d6be0c86d362a212d11a3f982aaabdea6f88abf91226778c1faa378380d80b` | `sha256:53a45537d54cab24c0c11046772d6c29a4b2da8481c686bbb90bf18698fea2fa` |
| `settings-account-20261107` | `sha256:9110f4ebbd4561cc7343125aaf5e4cb74a3866206e2f5407876bcdbe60f9c61a` | `sha256:af4558a242b810f968574d670216c5efa06b4844a0c4241bcf44ffb9855ae170` |
| `settings-20261107-r2` | `sha256:21c430d146c552097461135a4b8f76fb758dc99f622b9d3fc57569202d891d63` | `sha256:4e81b3efe44e2b772a16314fc33e9206344bdd57307355276894f4c062650860` |
| `settings-20261107` | `sha256:9a3e6f634fede81c5b2518e1877f0680e11464e52a06b7ee5187bf3bb4c80469` | `sha256:c18046b45b5681bbb032f644c5adb6bbab3d15bee87afaa63006ccc3cd65aa4f` |
| `web-places-20261107` | `sha256:816f558f73a5dde19f540c9982ce82cb4a39a98d9681b88b986dda6e400d943d` | `sha256:add9256c5cc0a4c3fff1332622909990c8ac074e565791055a2ae4b774448e94` |
| `brand-20261107` | `sha256:c1375575cf88b6a9a6c168b995fa8775e297a2c4b828b51e2cffed8f98bb398d` | `sha256:f9b7948271af7be4208db83da32e15791dc3366de8c8c70e645251167fc4109f` |
| `20260404` | `sha256:955ef0dde371c3ca9c7af902affb4ddbbd2753252edae1735c6e2d7ec4c1dcae` | `sha256:6e423ce4a524143d8c385d117dce790e87af02bffe0f23aa64831e2b680ce1c4` |
| `20260120` | `sha256:dd44cd8d37c6ee074ec587e276219af9f0d71325360dea6340663c85d36f4da9` | `sha256:137e69235d645bb7c47375ac6e15266500b8056a3dd6f9fd777c75cbe1243715` |

Docker Hub’s `latest` and `1.0.0` select the amd64 manifest `sha256:428fc5d256b6b3c5d15c480e4fcef1bb2e17f1a138797ab40a765226a4c757af`. Its configuration matches the earlier NAS `rollback-20261130` inventory entry. The current Arch and NAS `latest` have empty `RepoDigests` and a different configuration ID, `d2253864c033…`.

None of these 17 remote amd64 configurations matched any of the 12 deleted release IDs or any image currently in either Docker daemon. No same-tag local baseline was available for the 15 additional dated tags.

Read-only `docker buildx imagetools inspect` requests covered all 30 distinct tags at both `ghcr.io/zhuoyin/momento` and `ghcr.io/yzard/momento`. Both namespaces refused the registry token request with HTTP 403 for all 30. NAS independently received HTTP 403 for each GHCR `latest`. These responses leave the existence of a private copy unresolved.

### Recovery search

- Compared the 12 full IDs with every local image ID on Arch and NAS. The inventories included 29 dangling image IDs on Arch and one on NAS. None matched. No running or stopped container referenced any of the 12 IDs.
- Searched the Arch refactor directory, Momento build outputs and state, backups, downloads, temporary directories, and trash for saved images and archives. The refactor screenshot archive contained no Docker image manifest or layers. Deployment scripts streamed `docker save` directly into NAS `docker load`.
- Searched the NAS Momento backup locations, home, downloads, temporary directories, and archive locations. The Momento service backup directory under `/data/docker/backups/momento` was empty. The October upgrade backup held application data. The `/data` ZFS snapshot directory was empty. Docker stores its layers on the root ext4 filesystem.
- Inspected four retained Momento build caches on Arch. One cache held the original configuration and manifest for `20261130-5ad39f5`. Five required layers, positions 9 through 13, were missing from the image inventories and the four caches by content digest. Docker Hub also returned HTTP 404 for all five layer blobs. The cached manifest alone cannot restore that image.
- Queried Docker Hub by digest for the 12 release manifest candidates available from build logs, including the current release. Each returned HTTP 404. A registry digest for `20261201-270275f` was unavailable from those logs. Its named tag and configuration blob were both missing.

No complete image was available for local retagging on either host. Restoring one of these exact 12 releases requires another complete copy, such as a saved image, a backup, or an accessible registry copy.

### Disk usage for this follow-up

Docker Engine’s `LayersSize` counts shared image layers once per host. The root filesystem totals come from `df -B1` and include concurrent writes from the whole host.

| Host | Images before → after | Image layer bytes before → after | Root filesystem used bytes before → after | Image bytes freed |
|---|---:|---:|---:|---:|
| Arch | 90 → 90 | 107,342,105,420 → 107,342,105,420 | 800,885,829,632 → 800,890,363,904 | 0 |
| NAS | 46 → 46 | 9,320,411,800 → 9,320,411,800 | 104,011,886,592 → 104,011,915,264 | 0 |

The NAS retained every layer of its running image through `latest`. The earlier phase-2 deletions occurred before these measurements.


## AL-13 phase 3 | Docker Hub release | 2026-12-02

The Arch host `archlinux` pushed `20261201-adef50c` first and `latest` second to `docker.io/zhuoyin/momento`. Both pushes succeeded through the local Docker socket.

Before either push, `docker image inspect` returned the approved image ID for each local tag. After both pushes, `docker buildx imagetools inspect` returned the registry digest for each tag. Its raw manifest supplied the image config digest.

| Tag | Local image ID before push | Registry digest after push | Image config digest after push |
| --- | --- | --- | --- |
| `20261201-adef50c` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` | `sha256:da2700188b5c4030db3cc1d0640ffb6c41d3c77e70b79eb90263edc4d38c7116` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` |
| `latest` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` | `sha256:da2700188b5c4030db3cc1d0640ffb6c41d3c77e70b79eb90263edc4d38c7116` | `sha256:d2253864c0332ffab30cda9d97a15805a2304a4106356338242771194e94aa13` |

After the push, `docker image inspect` returned these local `RepoDigests` values.

| Local tag | RepoDigests |
| --- | --- |
| `zhuoyin/momento:20261201-adef50c` | `["zhuoyin/momento@sha256:da2700188b5c4030db3cc1d0640ffb6c41d3c77e70b79eb90263edc4d38c7116"]` |
| `zhuoyin/momento:latest` | `["zhuoyin/momento@sha256:da2700188b5c4030db3cc1d0640ffb6c41d3c77e70b79eb90263edc4d38c7116"]` |

Before and after the pushes, `1.0.0` resolved to registry index `sha256:9cfbb9f8acde58e4f2e28f62f0927ef755d4df4a9570f91beddf8b0d7dec1900`. Its `linux/amd64` manifest was `sha256:428fc5d256b6b3c5d15c480e4fcef1bb2e17f1a138797ab40a765226a4c757af`. That manifest referenced image config `sha256:ddc152dea7c66d8e4f6e912e4f2398a721d45ecbf306c18440c75d843dd6fe26`.

Docker Hub retained all 17 original tag names. Only `latest` moved, from the same registry index as `1.0.0`. The other 16 tags kept their original digests. The only new tag was `20261201-adef50c`. The Hub API returned 18 tag records but reported a count of 17. The comparison used the individual tag names and digests.
