# Confusion Engine

[![Android CI](https://github.com/ones-is-lord/confusion-engine/actions/workflows/android.yml/badge.svg)](https://github.com/ones-is-lord/confusion-engine/actions/workflows/android.yml)

A native Android app for illustration-focused latent diffusion. Kotlin and
Jetpack Compose, no WebView. It renders on the phone with ONNX Runtime, talks to
an Automatic1111/Forge server you run yourself, or calls an OpenAI-compatible
image API with your own key.

Confusion Engine is **FOSS, sideload-only, and explicit-content capable**. Adult
NSFW content and fictional violence are allowed; minors and real people are
blocked at the prompt layer. It is not written for Google Play.

Design goals, in order:

1. **Runs on a phone.** One small model, one sampler, fixed resolutions.
2. **Locked look.** Illustration, anime, manga, American comic.
3. **Policy guardrails.** Prompt-side checks reject minor-coded and blacklisted
   real-person references. The model's licence sets further restrictions.
4. **No surprises before Generate.** The hardware scan shows time, size, RAM,
   storage and quality up front.

## Install

Requires Android 8.0 (API 26) or newer on an `arm64-v8a` device, 4 GB RAM
minimum.

1. Open the [Releases page](https://github.com/ones-is-lord/confusion-engine/releases)
   on the device and download `confusion-engine-<version>-arm64.apk`.
2. Allow installs from your browser or file manager when Android asks, then open
   the app.
3. Pick an engine in Settings: on-device (install a model bundle first), A1111 on
   your LAN, or a cloud API key.

Or install over USB:

```bash
adb install -r confusion-engine-0.1.0-test.2-arm64.apk
```

Full walkthrough, engine setup and troubleshooting:
[`docs/INSTALL.md`](docs/INSTALL.md).

## Three engines, one switch

| Engine | Use it for | Needs |
| --- | --- | --- |
| **On-device ONNX** | Offline generation on the phone | One tap in setup: Tiny-SD, 1.0 GB |
| **A1111 / Forge / SD.Next** | Civitai checkpoints, LoRAs, img2img, weak phones | `--api` on a PC reachable over LAN |
| **Cloud BYOK** | No PC, simplest setup | An OpenAI-compatible key and model name |

**Auto** prefers a configured remote on a phone rated LIMITED, otherwise a local
bundle, otherwise the mock renderer. The mock renderer draws a labelled
placeholder, so the whole interface and the prompt guard can be exercised
without a 1 GB download.

The remote path is honest about formats: Civitai ships `.safetensors`, which the
on-device engine cannot load. Every catalog entry says so instead of letting a
multi-gigabyte download fail later.

The on-device path has a real model now. Setup offers **Tiny-SD 0.5B (fp16,
1.0 GB)**: an SD 1.5 distillation, downloaded file by file from Hugging Face,
each file SHA-256 checked, installed into the app's model folder and selected
automatically with its own sampler defaults (16 steps, CFG 7). On a 4 GB tablet the
long edge is clamped to 384px, because 512px plus CFG is more memory than a
4 GB Android device leaves for an app. It produces
coherent 512px images; it is softer than full SD 1.5 and slower than you would
like on a budget phone. `MODEL_SOURCE_CATALOG.md` lists what else fits and what
does not, `MODEL_COMPATIBILITY_AUDIT.md` records what was verified and how.

## Status

| Part | State |
| --- | --- |
| Three-pane Compose UI, dark theme, tile/slider/toggle controls | working |
| Hardware scan + plan (time, quality, batch, storage) | working |
| Engine router: on-device / A1111 / cloud / auto | working |
| Three-tier prompts, 75-token budgeting, truncation warning | working |
| Prompt guard, blocklists, unit tests | working |
| Model store: folder import, zip install, multi-file catalog install, SHA-256 | working |
| On-device generation with a real fp16 bundle | verified on desktop CPU, untested on phone |
| Output to `Pictures/ConfusionEngine`, gallery, viewer, share, delete | working |
| Gallery regenerate from the sidecar index | working on API 29+ |
| Explore (styles, starters, categories) and the first-run setup wizard | working |
| Brand pass: Onix mascot, adaptive icon, Compose swirl, vector glyphs | working |
| Local img2img (VAE encoder path) | written, needs a real export |
| ONNX pipeline (text → UNet loop → VAE) | written, **unverified against a real export** |
| CLIP BPE tokenizer | written, needs real `vocab.json` / `merges.txt` |

## What it does

**Prompts in three tiers.** System (the artist), session (story and cast), this
image (the panel). The literal path concatenates them with per-tier budgets and
warns before truncation; an optional BYOK LLM can compress them, with the literal
path as the fallback so generation never depends on it.

**Hardware scan as a guide.** RAM, cores, SoC, ABI and free storage, plus the
recommended model, resolution, steps, CFG, batch, estimated seconds and a 1–5
quality rating. Sliders are constrained by the same plan; batch runs
sequentially, never in parallel, to avoid OOM.

**Models you control.** Import an ONNX bundle folder, a loose `.onnx` file (with
an explanation of why it is not runnable yet), or a zipped bundle from a catalog
JSON you can point anywhere. Delete or switch at any time. LoRA tags are
remote-only and the app says so.

**Reference images.** Local img2img runs through `vae_encoder/model.onnx`, with
EXIF rotation applied and a centre crop rather than a stretch. A1111 passes the
reference through its own API. Cloud is text-only and states that.

**Output.** Images go to the public `Pictures/ConfusionEngine` through MediaStore, with
a sidecar index that lets Gallery restore the prompt, seed, steps, CFG, style and
size for regenerate.

**Privacy.** No telemetry, no account. Prompts, references and LoRAs go only to
the endpoint you configured: nowhere for on-device, your A1111 URL, or your cloud
base URL. Keys live in private `SharedPreferences`, unencrypted at rest, so use a
lock screen. Images leave the app only when you save or share one.

## Interface

Bottom navigation: **Create**, **Gallery**, **Explore**, **Settings** (models
live behind Settings → Manage models). Create keeps a column of square buttons
on the left: four styles (Anime, Manga, Comic, Illust), three aspect ratios
(1:1, 2:3, 3:2) and **Tune** for steps, guidance and batch. Collapse the column
with ‹ and bring it back with ›. Swipe down for quick actions (rescan, load
example, refresh catalog). Controls hide while a run is in progress.

First launch runs a three-page setup: what the app does, a hardware scan with a
pre-flight estimate, then a choice of on-device download, A1111 over Wi-Fi, or a
cloud key. Settings → **Run setup again** replays it.

**Onix**, the black cat with rainbow spiral eyes and a pixel-question-mark collar
charm, is the guide. Onix appears only where the app has something to say: idle
before the first run, thinking during generation, briefly excited when a run
finishes, concerned on errors, curious in an empty gallery. Mascot art is never
placed over your own results.

- Adaptive launcher icon: the Onix face inside the 66% safe zone over a radial
  gradient, plus a round variant and a legacy raster fallback.
- The rainbow vortex is Compose Canvas code, not a bitmap. It rotates slowly at
  low alpha behind Create and renders a single static frame when Android's
  "Remove animations" setting is on.
- Bottom-bar glyphs are vector drawables tinted per destination; the pixel
  question mark marks Explore only.

Details and the asset audit: [`docs/ASSET_INTEGRATION.md`](docs/ASSET_INTEGRATION.md).

## Performance

SD1.5-class model, int8 or fp16, measured expectations rather than promises:

| Device class | 512², 20 steps | 512×768, 20 steps |
| --- | --- | --- |
| Flagship (SD 8 Gen 2+) | 15–30 s | 25–45 s |
| Mid-range (SD 7xx) | 40–90 s | 60–140 s |
| 4 GB RAM | may OOM; int8 and 512² only | not recommended |

SDXL is ~6.9 GB in fp16 and does not fit on a phone. Stick to SD1.5-class models,
or SD-Turbo at 1–4 steps if you accept its look.

## Safety

Two independent concerns, both required:

1. **Prompt guard** checks all three tiers and their concatenation, rejecting
   minor references and named real people. In adult mode it appends
   child-exclusion negatives.
2. **Generated images are not scanned by the app.** The policy permits adult
   content; the guardrails are prompt-side checks plus the model's licence. A
   generic NSFW classifier must not be a blocking gate here.

Known limits: the blocklist is English-only, celebrity lists are incomplete, and
prompt filtering is best-effort. Full detail:
[`docs/SAFETY.md`](docs/SAFETY.md).

## Build

JDK 17 and Android SDK 34. The wrapper fetches Gradle 8.7.

```bash
./gradlew :app:testDebugUnitTest    # 17 JVM tests, no model or device needed
./gradlew :app:assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
```

CI runs the same command on every push and pull request. Pushing a `v*` tag
publishes a pre-release APK. Build, signing and release notes:
[`docs/BUILD.md`](docs/BUILD.md).

## Documentation

| Document | Contents |
| --- | --- |
| [`docs/INSTALL.md`](docs/INSTALL.md) | Sideloading, first run, engine setup, troubleshooting |
| [`docs/MODELS.md`](docs/MODELS.md) | Export, quantise and verify an ONNX bundle |
| [`docs/BUILD.md`](docs/BUILD.md) | Build, CI, signing, releases |
| [`docs/SAFETY.md`](docs/SAFETY.md) | Prompt guard, output policy, licensing |
| [`docs/ASSET_INTEGRATION.md`](docs/ASSET_INTEGRATION.md) | Brand assets and where they land |
| [`docs/DEVICE_SMOKE_TEST.md`](docs/DEVICE_SMOKE_TEST.md) | Manual checklist for real hardware |
| [`docs/OUTPUT_SAFETY_RESEARCH.md`](docs/OUTPUT_SAFETY_RESEARCH.md) | Classifier review |
| [`MODEL-LICENSES.md`](MODEL-LICENSES.md) | Licence terms per model family |
| [`TODO.md`](TODO.md) | Prioritised roadmap with acceptance criteria |
| [`AGENTS.md`](AGENTS.md) | Repository map and working conventions |

## Layout

```
app/src/main/java/dev/confusionengine/app/
  MainActivity.kt              Compose host + legacy storage permission
  engine/                      DiffusionEngine contract, ONNX, A1111, cloud, mock
  prompt/                      three tiers + optional LLM compiler
  device/                      RAM/CPU scan and generation plan
  model/  catalog/  civitai/   imports, zips, catalog client
  output/                      MediaStore output, gallery, sidecar index
  settings/  safety/  style/   preferences, prompt guard, locked presets
  ui/                          screens, panes, view model, theme, Onix mascot
app/src/main/assets/safety/    blocklists (edit these)
app/src/main/assets/catalog/   ONNX catalog template
app/src/test/                  PromptGuard, scheduler and index tests
```

## Licence

App code is **GPL-3.0-or-later** ([`LICENSE`](LICENSE)). Model weights are
separate and keep their own terms; the app never bundles weights. Google Play
will not accept this app, and F-Droid's main repository may decline it.
