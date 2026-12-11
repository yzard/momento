You are continuing the viewer-rendition investigation in /home/zyin/dev/momento (HEAD 9f1c907, read-only). Do not implement, commit, bump versions, build, or deploy. Do not start another reviewer or any Codex. Do not print secrets. Do not move HEAD.

Read /home/zyin/momento_refactor/INVESTIGATION_T63U_VIEWER_RENDITION.md if it exists, then overwrite that same path with one corrected report. Keep still-accurate endpoint citations.

Authoritative user intent, reconciled:

t64u/t65u: the viewer's 大图 is the server-converted preview, always a unified JPG, "几兆就可以了，不需要46MB", never the original media (HEIC/RAW/original download). Android and iOS must show the same converted preview JPG as the web viewer. Info-panel Download fetches the ORIGINAL media, same as web.

t66u (clarifies the above): "几兆" is the compressed FILE size on disk/network, not decoded bitmap RAM. The converted JPG must keep the ORIGINAL pixel dimensions: if the original is W×H pixels, the JPG must also be W×H — dimensions must not change. Only the format is unified to JPG, so a 12 MP photo is a few MB compressed but still ~46 MB once decoded in memory. The conversion must not downscale. The 4096 px client decode cap would silently downscale on screen and would violate "same pixels."

Answer with exact files, functions, URL templates:

1. Conversion pipeline: does the server-converted preview JPG preserve exact original pixel dimensions (W×H unchanged)? Cite the encode/transcode path.
2. Is there any max-edge, quality, or resize step (server or during generation) that shrinks the preview?
3. After 9f1c907, do Android, iOS, and web main viewers load that same-dimension converted preview JPG (not original media)? Does the 4096 px client decode cap silently downscale it on screen? Cite client code. Also: does info-panel Download on each client fetch the original media?
4. Memory: a same-pixel 12 MP decode is still ~46 MB RAM. What cache/decode settings are appropriate (keep focused pin so rotation does not reflash; do not add tiled decode unless required to stay under Android's 100 MB canvas limit)?

Conclusion, one of:
- NO CHANGE: conversion already preserves W×H, viewers already load that JPG (not original), Download already uses original, and no client cap downscales the image on screen; or
- FIX NEEDED: exact minimal changes. Do not implement.

Note videos, zoom/pan (1:1 pixels of the converted JPG?), and anything unverified.
