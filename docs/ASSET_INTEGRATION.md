# Visual asset integration

This document records how the Android visual-identity packet
(`Confusion_Engine_Android_Compact_Packet.zip`) was audited and where each
element landed in the app. It is the "report before changing" record that the
packet asks for, kept next to the code so later changes stay consistent with it.

## What the packet contains

| Packet file | Role | Verdict |
| --- | --- | --- |
| `confusion_engine_wordmark.webp` | Brand wordmark, transparent background | Use as-is, downscaled |
| `onix_character_reference.webp` | Onix character sheet (labelled "MISO" in the corner) | Reference only; approved name is **Onix** |
| `onix_expressions_top.webp` | Four expression panels: idle, curious, thinking, excited | Crop per panel |
| `onix_expressions_bottom.webp` | Four expression panels: cheer, confused, error, sleeping | Crop per panel |
| `onix_launcher_icon.webp` | Square icon concept with a baked rounded-square frame | Source for the adaptive foreground only |
| `rainbow_swirl.webp` | Painted vortex reference | Reference only; swirl is drawn in Compose |
| `swirl_pattern_background.webp` | Dark decorative tiling reference | Not shipped (see below) |
| `android_ui_glyphs.webp` | Glyph atlas: pencil, image, search, cube, gear, help, back, close, download, play | Reference for vector redraws |
| `pixel_question_mark.webp` | Pixel rainbow question mark | Shipped as a keyed WebP |

The packet contains **no** Confusion Studio character art, and none was added.

## Decisions

- **Reference boards are not runtime assets.** Only cropped, feathered,
  downscaled derivatives ship; the boards themselves stay out of `res/`.
- **Small functional glyphs are vectors, not crops.** The four bottom-bar icons
  are `res/drawable/ic_nav_*.xml` vector drawables redrawn from the glyph atlas.
  They are tinted per destination in Compose and always sit inside a
  `NavigationBarItem` (48dp touch target, label carries the accessible name).
- **The swirl is code.** `ui/RainbowSpiral.kt` draws the vortex with Canvas
  segments; no raster swirl ships. It stops at a single static frame when the
  system "Remove animations" setting is on (`ANIMATOR_DURATION_SCALE == 0`).
- **The launcher icon is adaptive.** The baked rounded-square frame from the
  concept PNG is discarded: the foreground is a feathered circular crop of the
  Onix art inside the 66% safe zone, over a radial-gradient background.
- **The pixel question mark means Explore, not help.** It appears once, as the
  Explore header mark, with the heading text carrying the meaning. It is
  decorative (`contentDescription = null`) so screen readers do not hear a
  second, redundant label.

## Where each asset lands

| Element | Location |
| --- | --- |
| Launcher foreground | `res/drawable-xxxhdpi/ic_launcher_foreground.webp` (432px = 108dp) |
| Launcher background | `res/drawable/ic_launcher_background.xml` (radial gradient) + `values/colors.xml` |
| Adaptive icon XML | `res/mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` |
| Legacy raster fallback | `res/mipmap-xxxhdpi/ic_launcher.png` |
| Onix expressions | `res/drawable-nodpi/onix_{idle,curious,thinking,excited,cheer,confused,error,sleeping}.webp` |
| Wordmark | `res/drawable-nodpi/wordmark.webp` |
| Pixel question mark | `res/drawable-nodpi/pixel_question_mark.webp` |
| Navigation glyphs | `res/drawable/ic_nav_{create,gallery,explore,settings}.xml` |
| Swirl | `ui/RainbowSpiral.kt` (`RainbowSwirl`) |
| Mascot API | `ui/Onix.kt` (`OnixMood`, `OnixMascot`, `rememberReducedMotion`) |

## State mapping

| App state | Onix mood | Where |
| --- | --- | --- |
| Create screen, nothing generated yet | `IDLE` | Result panel placeholder |
| Generation running | `THINKING` + swirl inside the result panel | Result panel |
| Generation finished | `EXCITED` for 2.5s next to the seed line | Result row (`UiState.celebrate`) |
| Generation failed | `ERROR` beside the error panel, copy blames the engine, not the user | Create screen |
| Empty gallery | `CURIOUS` beside the "Nothing here yet" copy | Gallery |
| First run | `IDLE` under the wordmark | Setup wizard, page one |

`SLEEPING` and `CHEER` are available in `OnixMood` but deliberately unused: the
app has no state that means "asleep" or "cheering" without inventing one.

## Sizing and weight

- Mascot art is never the hero of a working screen. It is 36-132dp, always
  beside copy or in an empty state, never behind a result image.
- The Create backdrop swirl runs at `alpha = 0.07` with a 90s period, so it
  reads as texture rather than decoration competing with the artwork.
- The in-progress swirl is the only fast motion (9s period, `alpha = 0.55`).

## Verification performed

- `:app:assembleDebug`, `:app:assembleRelease`, and `:app:testDebugUnitTest`
  (17 tests) pass.
- `aapt dump badging` reports
  `application-icon-*: res/mipmap-anydpi-v26/ic_launcher.xml`, so the adaptive
  icon is what launchers receive.
- The adaptive icon was composited off-device with circle and squircle masks at
  140/72/48/32px to confirm the face stays inside the safe zone and reads at
  launcher size.

## Not done here

- No on-device screenshots: this environment has no `/dev/kvm`, so no emulator
  can run. Capture before/after screenshots on the tablet build
  (`docs/DEVICE_SMOKE_TEST.md`).
- `swirl_pattern_background.webp` is not shipped: the Canvas swirl covers the
  same need without a 47KB tiling bitmap, and the packet warns against shipping
  source boards.
- No custom display font. The wordmark is an image; the UI still uses the
  platform type scale.
