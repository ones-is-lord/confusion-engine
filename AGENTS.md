# Agent guide

Read this guide first, then use `README.md` for product and build details,
`TODO.md` for the prioritized work queue, and `MODEL-LICENSES.md` before
changing model or distribution guidance. Keep those documents consistent when
project status or decisions change. See
`docs/OUTPUT_SAFETY_RESEARCH.md` for the initial classifier review and
`docs/DEVICE_SMOKE_TEST.md` for manual Android verification. Installation and
engine setup live in `docs/INSTALL.md`, bundle export in `docs/MODELS.md`,
build/signing/release in `docs/BUILD.md`, the content policy in
`docs/SAFETY.md`, and the brand mapping in `docs/ASSET_INTEGRATION.md`. Keep
`README.md` a short hub that links to those pages instead of growing it.

## Project snapshot

Confusion Engine is a native Android app built with Kotlin and Jetpack Compose.
The brand, the package (`dev.confusionengine.app`), the class names, the output
folder and the UI strings all read Confusion Engine. Earlier working titles are
gone from the tree: do not reintroduce them anywhere in code, assets or docs,
and do not rename the package again as part of unrelated work.

The current UI pass includes the dark neon theme; a toggleable style, size, and
tuning toolbar; swipe-down quick actions; file/folder model import choices; and
the rainbow generation indicator. Prompt/settings controls hide while
generation runs. The remote engine surfaces API error bodies, and the UI warns
when a reference image is incompatible with the selected engine. The visual
direction is underground manga with restrained neon accents; keep generated
art prominent. Design tokens live in
`app/src/main/java/dev/confusionengine/app/ui/Theme.kt`.

Navigation is a bottom bar: Create, Gallery, Explore, Settings. Models lives
behind Settings → Manage models. Gallery reads `Pictures/ConfusionEngine` through
MediaStore and pairs each image with a sidecar record in
`filesDir/generation_index.tsv` so the viewer can show the prompt, seed, steps,
CFG, style, and size, and regenerate from them. Keep that index write in the
same path as every save; without it the gallery falls back to "no saved
settings". On API 26–28 the saved URI is a FileProvider URI and does not match
the MediaStore URI, so metadata lookup misses there.

The mock engine allows basic app-flow testing without model weights. The local
ONNX and img2img paths are implemented but have not yet been verified against a
known-good real model export. The build passes locally with JDK 17 and Android
SDK 34, and GitHub Actions passes the same command on push and pull request.
Runs pushed by an unauthenticated actor are held at `action_required` until a
maintainer approves them; push from an account with repository access instead.

## Brand and assets

Onix, a black cat with rainbow spiral eyes and a pixel-question-mark collar
charm, is the app mascot. The approved name is Onix; one source sheet is
labelled "MISO" and that label is not used anywhere. Confusion Studio's anime
girl character is deliberately absent from this app: do not import Studio art.

Rules that keep the visual system coherent:

- The packet boards in `Confusion_Engine_Android_Compact_Packet.zip` are
  reference art, never runtime assets. Only cropped, feathered, downscaled
  derivatives live in `res/`. See `docs/ASSET_INTEGRATION.md` for the mapping.
- Small functional glyphs are vectors (`res/drawable/ic_nav_*.xml`), not raster
  crops. Keep 48dp touch targets and let the label or `contentDescription`
  carry the name.
- The swirl is Compose Canvas code in `ui/RainbowSpiral.kt`. Keep it at low
  alpha behind content, keep the static fallback for reduced motion
  (`rememberReducedMotion`), and never put it over the user's result image.
- Mascot states are state-driven and static: `OnixMood` in `ui/Onix.kt` maps to
  idle, thinking, excited (brief), confused, error. No idle animation loops.
- The launcher icon is adaptive (`mipmap-anydpi-v26` + a 108dp foreground with
  the face inside the safe zone). Do not bake a rounded-square frame back in.
- The pixel question mark means Explore only. Help and other actions get text
  labels instead of another question mark.

## Code map

- `app/src/main/java/dev/confusionengine/app/ui/`: Compose screens and
  `ConfusionEngineViewModel`.
- `app/src/main/java/dev/confusionengine/app/engine/`: `DiffusionEngine` contract
  plus mock, ONNX, A1111/Forge, and OpenAI-compatible engines.
- `app/src/main/java/dev/confusionengine/app/prompt/` and `safety/`: three-tier prompt
  assembly and prompt-side checks.
- `app/src/main/java/dev/confusionengine/app/model/`, `catalog/`, `settings/`, and
  `output/`: model import/storage, catalog access, preferences, saved images,
  and the gallery/sidecar index.
- `app/src/main/java/dev/confusionengine/app/device/`, `style/`, and `civitai/`:
  device guidance, style presets, and model discovery.
- `app/src/main/assets/safety/`: prompt blocklists.
- `app/src/main/assets/catalog/`: catalog template.
- `app/src/test/`: JVM unit tests.

## Build and verification

Use JDK 17, Android SDK 34, and the checked-in Gradle 8.7 wrapper. From the
repository root:

```bash
./gradlew --no-daemon :app:testDebugUnitTest :app:assembleDebug
```

GitHub Actions runs this on pushes, pull requests, and manual dispatch.
Dependency resolution prefers Google's Maven Central mirror
(`maven-central.storage-download.googleapis.com`) because Maven Central returns
HTTP 429 to shared runner IPs; `mavenCentral()` stays as a fallback and
`org.gradle.internal.repository.max.retries` is raised in `gradle.properties`.
A run that fails during configuration with `429 Too Many Requests` is
infrastructure, not code: re-run it before changing anything. For a
focused change, run the relevant unit test task; still run the combined CI
command before handing off when the environment permits. Report unavailable
tooling or failures plainly rather than treating an unrun build as passing.
After a build passes, use [`docs/DEVICE_SMOKE_TEST.md`](docs/DEVICE_SMOKE_TEST.md)
for manual device coverage.

## Implementation guidance

- Follow the existing `DiffusionEngine` boundary when changing generation
  behavior; do not couple UI screens directly to a specific engine.
- Preserve visible error reporting. In particular, do not turn unsupported
  model formats, missing ONNX components, or remote API errors into silent
  success or mock output.
- Keep prompt-side checks applied to all prompt tiers and the final composed
  prompt. The current product policy relies on these checks and the selected
  model's use restrictions; output classifiers are optional research, not a
  release blocker.
- The product permits adult NSFW content and fictional violence. Do not add a
  generic NSFW or violence classifier as a hard rejection gate; focus safety
  work on the prohibited subjects defined by the prompt guard and model
  licenses. License terms are not runtime enforcement, and each model's terms
  must be checked separately.
- Reference images are not currently inspected. Do not describe prompt checks
  or user warnings as an output guarantee.
- Model and LoRA weights, API keys, and generated/user images do not belong in
  the repository or APK. Read `MODEL-LICENSES.md` before adding model catalog
  entries or distribution instructions.
- Keep changes focused, add tests for behavior changed, and update
  `README.md`/`TODO.md` when status or project direction changes.
