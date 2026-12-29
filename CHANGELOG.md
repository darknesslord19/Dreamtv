# Changelog

All notable changes to **Kestrel** are listed here. Newest version on top.

## [0.9.0] - 2026-12-29

### Added
- **Mornye-Style Music Experience** — New mint music shell with Home, Library, Search, Radio and Mini Player tabs, a Mornye-style Settings hub with live search, and an illustrated Equalizer page.
- **Real Music Sources & Audio FX** — Zero-key JioSaavn 320kbps search, featured mixes and artist playback; live Radio Browser stations with mirror failover; preconfigured Mornye extension registry with SHA-256 verified `.sflx` packages; and real Android AudioFX (`DynamicsProcessing` 10-band EQ, bass boost, loudness, reverb, 8D orbit, stereo widener) attached to the player audio session.
- **Sage/Mint Settings & Design System** — New theme-aware mint/sage palette, illustrated hero banners, scalloped seal shapes, `KizakuNativeSettingsDashboard`, shared `KizakuSettingsSubPageKit` components, `KizakuModernSettingsUi`/compat layer, redesigned KizaKu Studio & Cloud page, Integrations & Auth page (including MangaBaka), and live searchable settings.
- **New Home & Player Styles** — Added 3 new Home UI styles (Editorial Sage, Cinema Banner, Compact Split) via `KizakuSageHomeStyles`; expanded App UI Style folder with additional landscape player styles, detail/download styles, subtitle 24-color studio, subtitle effects and bilingual subtitle/audio-subtitle delay defaults; added `KizakuNewPlayerStyles` with Cinema Glass HUD, Classic Stream HUD, source/Audio/Subtitle tabs, upscaling/Anime4K controls and bilingual subtitle overlay.
- **Live Provider Hotfix Engine** — Added JSON-based live provider rules (`KizakuLiveProviderPatcher`) and Settings hotfix dialog so host/header/MIME/rewrite fixes can be applied without reinstalling the APK; preserves plugin Referer/Origin/User-Agent by default and supports user-defined and remotely fetched rules.
- **WWE Wrestling Studio & Built-in WWE Catalogue** — New WWE-only YouTube catalogue backed by live InnerTube data (filters out unrelated recommendations, non-WWE promotions and WWE 2K clips), with HLS/muxed/adaptive stream selection and Piped fallback.
- **MiruTime v2 Lua Runtime** — Added sandboxed LuaJ 5.2 runtime for MiruTime `.lua` extensions with real `http`, `html`, `json`, `regex` and `url` APIs; `.lua` sources are now stored locally instead of being sent through the APK installer.
- **Telegram Public Channel & Bot Search** — Reworked Telegram search dialog with public channel browsing and Bot API tabs, token validation, real channel/post parsing, quality filters, optional self-hosted Bot API base URL and Range stream proxy for files larger than Telegram's 20 MB limit.
- **Debrid & Torrent Streaming Improvements** — Multi-provider Debrid support (Real-Debrid, AllDebrid, Premiumize, TorBox) with token redaction; Catalog stream resolution now prefers Debrid, then Seanime direct, then built-in libtorrent4j localhost HTTP 206 streaming, avoiding raw magnet URLs being passed to ExoPlayer; Stremio/Torrentio streams resolve through the local streaming engine.
- **Diagnostics & Secret Redaction** — Added `KestrelHeaderSanitizer.redactSecrets` and `KestrelCrashAndLogcatManager.logDiagnostic`; Telegram tokens, bearer/authorization values, API keys and sensitive query parameters are redacted from logs and crash reports.
- **Plugin Ecosystem Expansion** — Improved Aniyomi anime source adapter, Nuvio adapter (URL/query format sniffing and dedupe), SkyStream adapter/proxy, Hikari adapter (batched catalog loading, incremental rows, header sanitization), CloudStream mapper/extractor handling, and Stremio adapter.

### Fixed
- **Container Not Supported / Player Media Fixes** — `DisguisedHlsMediaInterceptor` now stays transparent for non-player requests, detects disguised HLS playlists/MP4 (ISO BMFF)/MKV-WebM (EBML)/MPEG-TS payloads, converts HTTP 200 HTML block/challenge pages into explicit HTTP 502 errors instead of `ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED`, handles 416 and 429 retries safely, avoids poisoning header strategy cache, and preserves range/streaming behavior.
- **Cloudflare Bypass Stability** — Auto-bypass now runs off the main thread, serializes solves per host with a mutex, skips media/CDN/static/signed URLs and 429s, preserves multi-value headers, matches Cloudflare/DDoS-Guard challenge signals, and keeps WebView User-Agent/cookies consistent.
- **Header & Redirect Handling** — Sanitized cross-origin redirect headers (drops stale Referer/Origin on R2/S3/GoogleVideo, aligns YouTube client User-Agents), forces `Accept-Encoding: identity` on media requests, normalizes MKV/WebM/extension-less links to container auto-sniffing, and added secret redaction.
- **Playback Buffering & Adaptive Audio** — Reduced hardcoded rebuffer stall to 1.2s/2s with tuned forward/back buffers, enabled resilient plugin-aware client for audio, applied live hotfix rules immediately, fixed constant-bitrate seek issues on fragmented/adaptive tracks, disabled duration clipping so adaptive tracks do not mute/truncate, and paired SmartTube/YouTube video-only streams with companion audio before emitting.
- **CloudStream Plugin Compatibility** — Sandboxed plugin calls with `ProviderCompatGuard`, catches `NotImplementedError` safely, preserves CloudStream plugin lifecycle registration, keeps `CommonActivity` available for challenge WebViews, guards promo dialogs, fixes missing JS helper polyfills (`Array.prototype.flatMap`, metadata helpers), and dedupes streams by `url|extractorName` while keeping headers sanitized.
- **CloudStream Loader / Mappers / Shims** — Improved `.cs3` plugin loading, CloudStream shim compatibility, mapper container detection (MKV/WebM/extension-less), Nuvio/Tachiyomi network helper support, and CloudflareKiller compatibility with legacy plugins.
- **Settings Theme Contrast** — Unified light/dark surface polarity across nested Settings cards, rows, dividers, banners and top bar buttons, fixing light text on pale cards in System Dark, AMOLED/Black, Purple and Light Mint themes; synced status bar icon polarity.
- **Telegram, WWE & Search Fixes** — Fixed Telegram bot/public channel search edge cases and token storage; improved WWE search/section loading and playback readiness; fixed search screen UI and behavior.
- **Wrestling / Trailer / Plugin Build Fixes** — Improved TV trailer stream resolution (VISIONOS/IOS_PRODUCER/ANDROID_VR client profiles), WWE catalogue parsing, plugin host Gradle configuration, ProGuard rules, and crash/log diagnostics.

## [0.8.0] - 2026-12-26

### Added
- **Download Episode Grouping (Phone, TV & Queue)** — Downloaded series and anime episodes are now grouped under a single show poster card with episode count, offline status, total size, and aggregate progress; tap a show to view and manage its sorted episodes (single-file movies stay standalone). Live Transfer Queue also supports collapsible show groups.
- **Backup Internal Player Engine (`FFmpeg+ Multi-Audio`)** — Added a second built-in internal playback engine using the bundled Jellyfin FFmpeg decoder (`EXTENSION_RENDERER_MODE_PREFER`), AudioTrack PCM/playback-params output, disabled MediaCodec async queueing, forced SurfaceView rendering, and tolerant TS/HLS extractors. Switch live between `ExoPlayer HW+` and `FFmpeg+ Multi-Audio` from Settings → Playback, the in-player Audio sheet, or the error overlay to fix silent or unsupported Tamil/regional/AC3/EAC3/DTS/Opus audio tracks without an external player.
- **Redesigned Settings UI with Search** — Updated Settings to grouped matte charcoal cards with colored outline icons, a Theme banner card, top-right search icon, and pill search with persisted Recently opened items.
- **Modern Provider Picker (`Watch from`)** — Replaced the old grid selector with a bottom-anchored sheet featuring search, ecosystem filter chips, source type & language metadata, active highlight ring, and a direct settings button for configurable providers.
- **Global Automatic Cloudflare Bypass & Gotaku Interceptor Support** — Enabled automatic Cloudflare challenge handling across providers and wired `MainAPI.getVideoInterceptor` / extractor interceptors directly into playback.
- **Audio Codec Tags & Infinite Pagination** — Added readable audio codec/channel labels (e.g. `Stereo EAC3`, `5.1 AC3`, `DTS`, `OPUS`) in the Audio Tracks picker and infinite pagination for "See All" catalog grids.

### Fixed
- **Playback Stalls, 3–5s Auto-Switch & Endless Buffering** — Stopped background link updates from hijacking active streams mid-playback, reset state and stopped the previous player cleanly on server switches, stripped conflicting HTTP headers (`host`, `content-length`, `transfer-encoding`, `range`, `accept-encoding`), removed stale `Content-Range` on disguised HLS preamble skipping, improved HTTP/1.1 reset and transient HTTP `429/500/502/503/504` reconnect handling, and guarded the phone buffering stall watchdog.
- **Details Crash & Stuck Loading from Search** — Converted all duplicate-key-prone `items(...)` calls in the streaming Details screen and Details sheets to `itemsIndexed(...)` with unique keys, fixed potential negative index crashes from `abs(hashCode())`, and added a 26s timeout guard so slow scrapers (such as XD Movies) show Retry instead of hanging forever on placeholders.
- **YouTube Add-on Catalog & Playback** — Replaced dead `FEwhat_to_watch` and HTTP 400 `FEtrending` Innertube browse calls with working search/channel feeds, added required `Origin` / `X-YouTube-Client-*` headers, prioritized `IOS` and `VISIONOS` clients for adaptive HLS playback (with `ANDROID_VR` / `ANDROID` muxed and adaptive fallbacks), and registered Universal Scraper sites immediately at the start of plugin sync.
- **Search on All Servers Toggle** — Turning off "Search on all servers" now disables all per-family flags, clears saved multi-server selections, and scopes search strictly to the active origin provider.
- **In-Player Subtitle Search Scrolling** — Removed the fixed drawer height constraint and added `weight(1f)` + `imePadding()` + `navigationBarsPadding()` so you can scroll down to translate subtitles cleanly.
- **Download Audio Language Selection** — Added a persisted Audio Language selector (`Auto`, `English (Dub)`, `Subbed`, plus detected tracks) in the Download flow sheet and fixed passing the selected audio label instead of the subtitle language.
- **Yūzōnō `repo.json` Manifest Support** — Added `index_v2` descriptor resolution (following sibling `index.min.json`, `index.json`, `index.pb`) in both Manga and Extension repository parsers so Yūzōnō repos import cleanly.
- **Lighter Ash-Gray Player HUD & Overlap Fixes** — Softened overly dark player overlays/scrims/sheets to a lighter ash/slate gray and resolved HUD overlaps and buffering spinner issues.
- **Ecosystem Compatibility & Stability** — Fixed Hikari crashes, AnimeCube `bytesToHex`, Nuvio relative URLs & `:contains` selectors, Vega repo detection/bundles, 300-provider server search starvation & filtering, movie-vs-episode matching, title year pollution, catalog genre truncation, Cloudflare queue contention, Built-in URI handling, and 1000+ provider/server stability edge cases.
- **CI Build Fix** — Added missing `statusBarsPadding` import in `AnisuSettingsHubScreen.kt` (commit `1b4de35`) and removed a nonexistent TS extractor flag (`f957abd`).

## [0.7.0] - 2026-12-16

### Added
- Added **Kizaku Craft & Engine** (Settings → Kizaku Craft & Engine): one hub for Chroma & Sky Studio, Dock & Interface Forge, Poster Frame Tuner, Detail Stage Designer, Playback HUD Studio, NetTunnel & Privacy, Parallel Vault Engine, Kizaku Circle & Badges and Vault Snapshot Sync.
- Added Chroma & Sky Studio: the bundled sky wallpaper (or a gallery wallpaper) as a global backdrop, Midnight / Daylight / System polarity, OLED black, accent bloom, film grain and launch emblem motion.
- Added Dock & Interface Forge: optional Extensions, IPTV and Music tabs for the navigation dock (hidden by default), tab reordering, 14 icon shapes, nav bar presets, bottom margin and fullscreen immersive mode.
- Added Poster Frame Tuner: live preview of the active provider's first 3 posters, 5 card presets, aspect ratio, 16:9 landscape cards and title line count; Home now follows these settings.
- Added Detail Stage Designer: drag-and-drop layout editor for the Details page buttons and blocks, plus backdrop blur style, scope, source and tint; the Details page renders your saved layout live.
- Added Playback HUD Studio: HUD themes, custom JSON skins, 3-zone touch gestures (brightness / overlay tap / volume), swipe indicators, seek track styles, hold-to-speed-up, MegaSkip, auto-skip rules and per-button HUD placement.
- Added NetTunnel & Privacy: request User-Agent identity, strict TLS verification, encrypted DNS (DoH) with upstream picker, HTTP / SOCKS5 proxy with live latency probe, and Clear Cookies.
- Added Parallel Vault Engine: custom download folder, preferred quality, Wi-Fi only downloads, parallel queue cap, HLS lanes, file split streams, auto-retry of interrupted chunks and a live queue with Pause / Resume / Cancel / Clear Finished.
- Added Kizaku Circle & Badges: equippable user sigil badges, linked tracker chips (AniList, MAL, Simkl, Trakt), Circle Picks with voting and curator notes on Home, and comment voting with spoiler blocks on Details.
- Added Live Signal: edit `live_broadcast.json` on GitHub to show a live message card (with Telegram / Discord buttons) on Home without shipping an update.
- Added Vault Snapshot Sync: selective `.kestrel` backup and full restore of library, repositories, extensions, plugins and settings, multi-format import (`.kestrel`, `.anymex`, `.tachibk`, `.proto.gz`, `.zip`) and private GitHub Gist sync.

### Fixed
- Fixed the CI build failure of the previous Kizaku Craft drop: wrong Coil package imports, missing Details / Download / NetShield members, mismatched Hub and primitive parameters.

## [0.6.1] - 2026-12-14

### Added
- Added Dynamic Poster Background: the Home hero and the Details page now take their colors from the active poster (Settings → Appearance → Layout & UI Style → Details & Hero Customization, also under Theme).
- Added Poster Size (75%–140%) and Header / Hero Size (75%–135%) sliders to resize poster cards and the Home hero banner.
- Added Navigation Bar Size (75%–135%) and a "Big Box sliding effect" for the glass nav bar (Settings → Appearance → Navigation bar).
- Added pull-to-refresh on Home with a smooth Material 3 indicator tinted to the active poster color.
- Added clickable Cast & Staff portraits on Details: open their TMDB profile with every movie, series and anime they worked on, then tap a title to open it.
- Added live Elapsed Time and Estimated Remaining Time (ETA) for Hindi AI Dubbing, in the dub sheet and on the player bar.
- Added the Glass phone shell: full-bleed hero Home, floating glass nav bar (Home / Search / Schedule / Profile), Schedule tab (TMDB weekly airing) and Profile hub with My List.
- Added the streaming-style Details page (cast, staff, tags, ratings, studios, franchise) when Glass is active and Details layout is "Streaming".

### Fixed
- Fixed Hindi AI Dubbing crashes: native crash when stopping or switching dubs, and out-of-memory crashes on low-RAM devices.
- Fixed silent Hindi dub audio on HLS streams.
- Fixed white blobs spilling over characters and faces in Manga translation; text now stays inside the bubble.
- Fixed Manga pages collapsing or jumping while scrolling in the reader.
- Fixed the Manga Translate button being hard to see over white pages.
- Fixed the app freezing for a moment after adding a large repository.

### Improved
- Smoother Manga reading: pages load at screen width with a 5-page look-ahead, for scrolling above 60 FPS.
- Faster Hindi dubbing: voice pack extraction is 5–8x quicker and 5-minute blocks dub in under a minute.
- Cleaner Manga provider browse: one inline search bar next to Back, so the manga grid starts higher.
- Smoother startup and scrolling: repository sync is written to the database in one go, translation setup is deferred, and ambient background animations run on the GPU.

## [0.6.0] - 2026-12-07

- Added Music: a new Music tab for phone and Android TV with search, a full player (queue, shuffle, repeat, sleep timer, lyrics) and a mini player sheet.
- Added offline music: download songs and play them from the Library tab.
- Improved video decoding on devices with weak decoders: the player now retries automatically with a software HEVC fallback and relaxed decoder capabilities.
- Fixed opening CloudStream provider settings while the screen is resuming, and added a text fallback when the web configurator (WebView) is unavailable.
- Improved Android TV: the high refresh rate is re-applied whenever the window regains focus, and Music has its own entry in the TV menu.

## [0.5.0] - 2026-12-06

- Added App UI Editor Studio (Settings → Appearance & Layout): live-edit the Home header, poster cards, top bar and dock with ready-made presets.
- Added a 200% volume booster, "Subtitles on by default", and default Quality / Audio / fallback-language pickers that auto-pick the best matching stream.
- Updated Home and the Glass Dock to follow your Studio layout live (dock height, corner radius, compact mode, custom header).
- Added Studio entries to Settings search and removed the duplicate top bar when the custom Studio header is on.

## [0.4.0] - 2026-12-06

- Added Player UI customization with an on-device Icon Creator Studio: restyle or draw your own icon for every player button.
- Added real-time Watch Party (room code, synced playback, chat, optional self-hosted relay) with a live side panel in the player.
- Redesigned Library, Settings and the dock with the new Liquid Crystal Glass look that follows your active theme.
- Added Watch Party settings page and new player widgets: custom progress bar, brightness/volume sliders, content advisory overlay.

## [Unreleased]

### Added — Liquid-glass dock, poster motion, silkier scrolling
- **New  glass dock** (Home, Manga, Novels, Settings, Library ). Wider pill; a glass lens slides between the icons and stretches like liquid while it moves (spring based, so it runs at the display's native 90/120/144/160 Hz).
- **Poster scroll animation:** posters spring in (fade + scale + rise, tiny stagger) as they scroll into view, and posters sliding under the left/right edge of a row softly shrink and fade. Applied to Home, Manga, Novels, Search and the other poster grids.
- **Silkier scrolling:** longer, smoother fling on Home, Manga, Novels, Library, Search and the "Show all" grid, and the top refresh rate is requested again every time the app returns to the foreground.

## [0.2.1] - 2026-12-02

### Improved — Smooth scrolling while a provider is loading (lag fix 2)
- **No more freezing while browsing titles with a provider active:** all provider / plugin background threads (Dispatchers.IO / Default workers, Rx, plain thread pools, QuickJS scrapers, provider HTTP calls) now run at a lower CPU priority than the UI thread, so scrolling always wins.
- **New rows no longer interrupt scrolling:** catalog rows and feed pages that arrive from providers are held back while you swipe the page or a poster row, and appear the moment the scrolling stops.
- **One shared shimmer animation** for every poster placeholder (it only runs while a placeholder is on screen) instead of one animation per loading poster, and the shimmer no longer allocates a new gradient every frame.
- **Hero trailer pauses when scrolled away:** the trailer player is torn down once the hero banner scrolls off the top.
- **Doubled provider throughput without hurting the UI:** providers loading at once 4 → 8, CloudStream sections per provider 4 → 8, QuickJS scraper VMs 3 → 6, provider HTTP limit 64 → 128 calls (5 → 12 per host) on a separate low-priority pool. Posters keep their own normal-priority downloader.

## [0.2.0] - 2026-12-02

- Added New Dynamic Header for TV Home (Play/Add/Info, pagination dots, 7s auto-trailer); switch via Settings → Customize → TV Home Header Style, with Existing Header kept.
- Improved trailer loading with multi-candidate fallback (12s budget) and fixed trailers/seasons getting dropped during hero enrichment.
- 
### Added — TV Settings & customization
- Big new **TV Settings** area (D-pad friendly): Home Layout, Home Content, Detail Page, Streams, Continue Watching, Poster Card Style, and Player sections.
- **Home layouts** for TV: Modern View (sidebar), Classic View (top bar) and Grid View, plus Auto / Phone / TV device mode.
- **Poster card style**: width presets, corner radius, card depth effect, landscape posters, expand-focused-poster-to-backdrop, autoplay trailer on focus.
- **Detail page options**: episode click behavior, blur unwatched episodes (spoiler shield), episode ratings, auto-play trailers with delay, trailer button, full release date, vertical episode list.
- **Stream result options**: quality & format badges, badge position, provider/addon badge.
- **Continue Watching options**: show/hide, episode thumbnails, blur unwatched, sort order, style.
- **Player upgrades**: new TV player HUD and Cinema HUD, loading overlay, pause overlay, OSD clock, decoder priority, auto frame-rate, Dolby Vision mode.
- **Appearance**: theme presets, app font, app language, TV search style, TV settings style.
- **Tools**: built-in TV network speed test, and a "Clear image cache" action.
- **RGB565 image decoding** option (uses about half the RAM for posters on weak TVs).

### Improved — Performance (lag fix)
- **Browse lag fix (phone Home):** posters now load through their own network dispatcher (they no longer queue behind provider / catalog requests), provider scraping runs at a lower thread priority than the UI, rows are separate skipping composables, and the next posters of each row are pre-loaded just before they scroll into view.
- **Poster load animation:** shimmer placeholder while a poster loads, smooth fade-in with a small settle zoom when it arrives (already-cached posters appear instantly), and shimmering skeleton rows instead of a spinner while the first rows load.
- Release build now uses **R8 + resource shrinking + a baseline profile**, so the app feels much smoother than the old debug-like build.
- Home screen: catalog rows load in small batches, stable list keys, no per-card animation overhead, smoother hero parallax.
- Plugin/extension lists are throttled and decoded off the main thread (no more freezes while installing plugins).
- Settings screen: stable plugin keys and fewer recompositions.
- Image cache increased to **250 MB** and Coil can reuse already cached bitmaps.

### Changed — Builds & updates
- Updates now install **over the old app** (no uninstall needed). A private signing key is read from GitHub Secrets, and the version number goes up automatically on every GitHub build.
- Repository layout: all modules (`core`, `domain`, `data`, `plugin-host`, `feature-*`) now live inside the `app/` folder. Gradle files stay in the repo root.
- CI now builds both **Release** (recommended) and Debug APKs for 32-bit (armeabi-v7a) and 64-bit (arm64-v8a).

> **Note for users:** if your current install was signed with the old key, uninstall once, install this version, and every later update will install normally over it.

## [0.1.0] - Initial version
- First Kestrel release (phone + TV, Manga, plugins, providers).
