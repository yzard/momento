You are investigating, read-only, the Momento viewer "large image" source after commit 9f1c907. Do the work yourself. Do not start a second reviewer or any Codex process. Do not implement, do not edit source, do not commit, bump versions, build, or deploy. Do not print secrets. You may write only this report file:

  /home/zyin/momento_refactor/INVESTIGATION_T63U_VIEWER_RENDITION.md

Repo: /home/zyin/dev/momento, branch main, HEAD 9f1c90773ae8e92ebed6ab07016aa1c678d34d3a (Android 1.0.25, API image 20261203-9f1c907). Do not move HEAD. Also read docs/viewer_fullres_loading_design.md and docs/architecture/media-pipeline.md (and any related API docs).

User clarification (verbatim): "我们刚才所谓的大图应该是转换过的原比例的 pixel by pixel 的大图，不是那个 original media。"

English intent: The viewer's "large image" must be the server-converted rendition at original aspect ratio and full pixel resolution (the converted/display JPEG/WebP, pixel-for-pixel). It must NOT be the original media file (e.g. HEIC, RAW, or an original-download endpoint).

Answer these questions with exact files, functions, URL templates, and response headers/size behavior where you can find them in the code. Be specific enough that a later implementer (or a "no change" report) can rely on the facts.

1. After 9f1c907, for Android, iOS, and web, which endpoint/URL does the main full-screen viewer load and cache as the "full image"? Distinguish thumbnail, preview, original/download, and any other rendition. Cite the client code.

2. Does the server have a converted full-resolution rendition endpoint (the display/preview JPEG or WebP)? What are the exact routes? When serving that rendition, does it preserve the original pixel dimensions (width × height, original aspect ratio) with no downscale, or does it resize? Cite the backend encode/transcode path and any max-edge or quality caps. Confirm it is not the original bytes (HEIC/RAW/etc.).

3. The Android/iOS viewer decode cap after 9f1c907 is VIEWER_PREVIEW_MAX_EDGE = 4096. Does this cap break the "pixel-by-pixel full resolution" intent for photos larger than 4096 px on the long edge? What are the memory implications of decoding at native size on Android (heap, 100 MB RecordingCanvas limit, GPU textures)? Be pragmatic: recommend keep the cap, raise it, or use tiled/subsampled decode only if actually needed. Do not invent a new architecture unless the facts require it.

4. Conclusion, one of:
   - NO CHANGE: every client already loads the converted full-res display rendition (not the original file), the server does not downscale that rendition, and the 4096 decode cap is a reasonable client-side safety limit that does not require a release now; or
   - FIX NEEDED: state exactly what is wrong on which client or on the server, and the minimal change. Do not implement.

Also note videos, zoom/pan (does pinch-zoom show 1:1 pixels of the converted rendition, or a downscaled bitmap?), and anything unverified.
