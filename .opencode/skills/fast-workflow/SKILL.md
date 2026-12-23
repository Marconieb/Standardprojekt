---
name: Fast Workflow
description: Use for any task in this workspace to reduce latency - batch independent calls, use the tools/ check scripts, avoid repeated research and avoid impossible build attempts.
---

# Fast Workflow

1. **Batch, don't serialize:** Put independent `read`/`grep`/`shell`/`webfetch` calls in one response block. In Code Mode use `Promise.allSettled` for independent `tools.*` calls.
2. **One script over many requests:** To verify Maven coordinates, AAR metadata, Spotify endpoints or FFmpeg codecs, run the single parallelized Python script in `tools/` instead of individual web calls:
   - `python tools/check_deps.py` (all Gradle coordinates + AAR `minCompileSdk`/`minAGP`)
   - `python tools/test_playlist.py` (embed + spclient + lazy track metadata)
   - `python tools/verify_ffmpeg.py` (codecs & 16-KB alignment in FFmpegKit AAR)
3. **Read local memory first:** `AGENTS.md`, `docs/decisions.md`, `docs/app-spec.md`, `PlaylistSync/README.md` before searching the web.
4. **Cache decisions:** When a fact is verified (version compatibility, endpoint schema), append it to `docs/decisions.md` and never re-verify it in the same session.
5. **No speculative builds:** This machine has no JDK, Gradle, or Android SDK. Verify statically + via live HTTP tests; leave the real build to Android Studio.
6. **Keep tool output small:** Filter large outputs in the script (e.g. print only OK/FAIL and deltas), so fewer round-trips are needed.
