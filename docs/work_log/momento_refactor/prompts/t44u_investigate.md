You are investigating a bug only. Do not implement a fix, do not edit the repo, do not commit, and do not start a second investigation process.

Repo: /home/zyin/dev/momento
Branch: main
HEAD (must stay here): 12cb1221f859b62d22b55d033babe96b01200441
Android currently shipping: 1.0.19
Do not touch /home/zyin/dev/momento-security-ci
Keep stash@{0} untouched.

Bug t44u (user, verbatim, likely Android but you must check web and iOS too):
"那个大图似乎没有缓存, 我打开后再切回去,还是显示模糊的缩略图然后再load 大图, 大图应该缓存住, 然后查看器先找如果有缓存下来的大图就应该直接显示大图."

Meaning: after opening a large/preview image in the media viewer, leaving, and coming back to the same item, the viewer still shows the blurry thumbnail and then loads the large image again. The preview should have been cached. On reopen/swipe-back, the viewer must look for a cached preview FIRST and, on a hit, display that preview immediately.

Required investigation:
1. Root-cause from code on Android, web, and iOS. Write a reproduction test idea if feasible.
2. Consider these candidates (confirm or rule out from code, do not guess):
   - Preview/large bytes not persisted into the LRU media unit, e.g. a size cap of budget/8, a missing assetVersion, the viewer using a different URL/key than the cache writer, a cancelled write on navigation, or Coil memory/disk cache disabled.
   - The viewer always rendering the thumbnail placeholder first and only then asynchronously resolving the preview from cache. This now includes the new 150 ms crossfade from the 1.0.19 (t43u) placeholder fix.
   - The cache lookup going through the async load queue instead of a synchronous memory check plus a fast disk/IDB lookup.
3. Say clearly, per client: is the preview actually written and retained? On a disk/IDB hit, does the UI still show the thumbnail + crossfade? Do neighbor prefetches persist preview bytes? What happens if the write is cancelled after the bytes were fully received?

Write your findings to the output path named in the wrapper that launched you. The report must include:
- Root cause per client (Android, web, iOS), with file paths and the evidence you read
- Whether preview bytes survive navigation once fully received
- Whether the viewer checks the cache before showing a thumbnail placeholder
- Recommended fix, aligned with the intended behavior below (do not apply it)
- Tests you would add
- Anything you are unsure about

Intended fix (for your recommendation only; do not implement):
- The preview is written into the media unit on first load and survives navigation/cancel once its bytes have been fully received.
- When the viewer opens or swipes to an item, it checks the cache for the preview FIRST. On a hit it displays the preview immediately with no thumbnail placeholder, no crossfade, and zero network. Use a synchronous memory-cache check plus a fast disk/IDB lookup before deciding to show the placeholder, e.g. hold the placeholder for a few frames or show nothing until the cache answers.
- Neighbor prefetch should also persist previews.
- Tests: an open-close-reopen viewer item shows the preview directly with no placeholder and no request, on web and Android JVM-testable layers.

Be concrete. Cite the code you actually read.
