# Confusion Engine

A native Android (Kotlin + Jetpack Compose) front-end for illustration-focused
latent diffusion. No WebView. It can render on the phone with ONNX Runtime, talk
to an Automatic1111/Forge server you run yourself, or call an
OpenAI-compatible image API with your own key.

Confusion Engine is **FOSS, sideload-only, and explicit-content capable**. It is not
written for Google Play.

Design goals, in order:

1. **Runs on a phone.** One small model, one sampler, fixed resolutions.
2. **Locked look.** Illustration / anime / manga / American comic only.
3. **Policy guardrails.** Prompt-side checks reject known minor/child-coded and
   blacklisted real-person references. The selected model's license sets
   separate use restrictions; generated images are not scanned by the app.
4. **No surprises before Generate.** The hardware scan shows time, size, RAM,
   storage and quality up front.

---

## Status

| Part | State |
| --- | --- |
| Three-pane Compose UI, dark theme, tile/slider/toggle controls | working |
| Hardware scan + plan (time, quality, batch, storage) | working |
| Engine router: on-device / A1111 / cloud / auto | working |
| Three-tier prompts + 77-token budgeting + example | working |
| Prompt guard + blocklists + unit tests | working |
| Local img2img (VAE encoder path) | written, needs a real export |
| ONNX pipeline (text → UNet loop → VAE) | written, **unverified against a real export** |
| CLIP BPE tokenizer | written, needs real `vocab.json` / `merges.txt` |
| Model store + SAF file/folder import + catalog zips | working |
| Civitai-compatible catalog client | written; Civitai is not a download source by design |
| Output to `Pictures/InkForge` | working |
| Gallery (grid, viewer, share, delete, regenerate) | working; regenerate needs API 29+ sidecar match |
| Explore (styles, prompt starters, categories) | working |
| Bottom navigation + first-run onboarding | working |
| Brand pass: Onix mascot, adaptive launcher icon, Compose swirl, vector nav glyphs | working |
| Mock renderer | working; lets you exercise the whole app with no weights |

`MockDiffusionEngine` is used when no runnable ONNX bundle is installed and no
remote is configured, or when you explicitly choose On-device without a model.
It draws a labelled placeholder so the safety and UI flow can be tested without
a 1 GB download.

---

## What the app does

### Three engines, one switch

| Engine | Use it for | Needs |
| --- | --- | --- |
| **On-device ONNX** | Offline generation on the phone | An ONNX bundle in the app's model folder |
| **A1111 / Forge / SD.Next** | Civitai checkpoints, LoRAs, img2img, weak phones | `--api` on a PC reachable over LAN |
| **Cloud BYOK** | No PC, simplest setup | An OpenAI-compatible key and model name |

`Auto` picks the best available: on a phone rated LIMITED it prefers a
configured remote; otherwise it prefers a local bundle; otherwise it falls back
to the mock renderer. You can override it in Settings.

The remote path is intentional about formats: Civitai ships `.safetensors`, and
the on-device ONNX engine cannot load those directly. The app says so on every
catalog entry instead of letting a multi-gigabyte download fail silently.

### Privacy

There is no telemetry and no account. Prompts, reference images, and LoRAs are
sent only to the endpoint you selected: nowhere for on-device generation, your
A1111 URL, or your cloud base URL. The optional LLM compiler sends the three
tiers to the LLM endpoint you configured. API keys and the adult-mode flag live
in the app's private `SharedPreferences`; they are not encrypted at rest, so
protect the device with a lock screen. Generated images leave the app only when
you explicitly save or open one.

### Three-tier prompts

- **System** — who the artist is: "a 1960s American comic book artist, bold ink,
  cel shading".
- **Session** — story, cast, continuity: "Big Pickle defends Open City from the
  Evil Delicatessen".
- **This image** — the current panel or illustration.

The literal path concatenates the tiers with per-tier token budgets and shows
`~N / 75 CLIP tokens` plus a truncation warning before you generate. An optional
BYOK LLM can compress the tiers into one tight diffusion prompt; the literal
composition is always the fallback, so generation never depends on the LLM.

### Hardware scan as a guide

Before Generate, the Create tab shows:

- total RAM, cores, SoC, ABI, free storage;
- the recommended model, resolution, steps, CFG and batch;
- estimated seconds per image and a 1–5 quality rating;
- a note when RAM or storage is too tight.

Sliders for steps, CFG, batch and reference strength are all constrained by the
same plan. Batch is sequential and device-capped, never parallel, to avoid OOM.

### Models and catalog

- Import an ONNX bundle **folder** with the system picker:
  `text_encoder/`, `unet/`, `vae_decoder/`, optional `vae_encoder/`.
- Import a single `.onnx` / `.safetensors` file; the app stores it and explains
  why it is not runnable until it becomes a full bundle.
- Install a zipped ONNX bundle from a catalog JSON (bundled template, or point
  Settings → Catalog URL at your own). Entries carry size, minimum RAM, NSFW
  flag and license; incompatible models are labelled before download.
- Delete or switch the active model at any time.
- LoRA tags are a remote-only feature. Enter them under **Advanced** as
  `name` or `name:0.7`; the A1111 engine forwards them as `<lora:…>`. Local ONNX
  has no runtime LoRA application, and the app says so instead of ignoring them
  silently.

### Reference images

Local img2img is implemented behind `vae_encoder/model.onnx`. Choose a photo,
set strength (0.05–0.95), and the app encodes it, adds noise at the matching
sigma, and denoises from there. Camera EXIF rotation is applied, and the image
is center-cropped to the target aspect ratio rather than stretched. The A1111
engine passes the reference through the normal img2img API. The cloud engine is
text-only and says so. If a local bundle has no encoder graph, generation stops
with an explanation rather than producing a misleading result.

A reference image is not inspected. Use only your own adult photo or a
fictional character; never a minor or another real person. The UI repeats this
when an image is loaded, but the app does not technically inspect or enforce
that policy for reference or generated images.

### Output

Images go to the public **`Pictures/InkForge`** folder through MediaStore on
Android 10+, with a MediaScanner fallback below that. They appear in the gallery
and any file manager. Auto-save can be turned off per session.

---

## UI (current pass)

The Create screen uses a left-side toolbar (toggleable with the « control) that
holds all style, size and tuning controls (steps, guidance, batch). Swiping
down on the main content opens a quick-actions popup (Rescan device, Load
example, Refresh catalog). The Models tab's "Add files" button opens a pop-up
with Import file and Import folder. While a generation runs, the prompt
editor, reference and advanced settings hide and the screen shows the
rainbow spiral loading indicator plus the status line; after it finishes,
the prompt/settings return and the results are shown. The app is named
Confusion Engine; the tagline "GENERATE. EXPLORE. GET LOST." appears in the
header.

Navigation is a bottom bar with Create, Gallery, Explore and Settings. Models
moved behind Settings → Manage models and opens with a back arrow. Gallery
lists the images in `Pictures/InkForge` and offers full-screen view, share,
delete and regenerate; regenerate restores the saved prompts, style, size,
steps and CFG from a sidecar index written at save time. Explore has style
cards, prompt starters and a category list. A skippable onboarding dialog
shows once on first launch.

### Brand and visual identity

**Onix**, the black cat with rainbow spiral eyes and a pixel-question-mark collar
charm, is the app's guide. Onix appears only where the app has something to say:
idle before the first run, thinking during generation, briefly excited when a
run finishes, concerned on errors, curious when the gallery is empty, and on the
first-run dialog. Mascot art is never placed over the artist's own results.

- The launcher icon is a proper adaptive icon: a feathered circular crop of the
  Onix art inside the 66% safe zone over a radial-gradient background, plus a
  round-icon variant and a legacy raster fallback.
- The rainbow vortex is drawn with Compose Canvas segments, not a bitmap. It
  rotates slowly at low alpha behind the Create screen and speeds up slightly
  while a run is in progress. With Android's "Remove animations" setting on it
  renders a single static frame.
- The pixel question mark is Explore's mark and nothing else; the heading text
  carries the meaning for screen readers.
- Bottom-bar glyphs are vector drawables redrawn from the packet's glyph atlas
  and tinted per destination (pencil magenta, image cyan, search yellow, gear
  violet).

Design tokens live in `ui/Theme.kt`; the asset audit, cropping rules, and
state-to-expression mapping are in
[`docs/ASSET_INTEGRATION.md`](docs/ASSET_INTEGRATION.md).

---

## Why these choices

- **Kotlin + Compose, native.** No web wrapper. ORT ships arm64 `.so` files as a
  Gradle dependency, so there is no NDK build to maintain.
- **ONNX Runtime first, ncnn/MNN later.** ORT is the fastest route to a working
  pipeline. If you later need speed, swap in ncnn+Vulkan or MNN behind the
  `DiffusionEngine` interface.
- **512-px base, three aspect ratios.** SD1.5 is trained at 512²; 512×768 and
  768×512 cover portrait/landscape. Do not offer 1024² on a phone.
- **Style is a preset + checkpoint.** Users get tiles, not an empty prompt. This
  keeps output coherent at low step counts. Picking a style tile also applies
  that style's tuned step count and CFG; the sliders still override them.
- **Euler ancestral.** Matches diffusers' `EulerAncestralDiscreteScheduler` with
  the SD1.5 scaled-linear beta schedule, including float linspace timesteps and
  sigma interpolation. 20–30 steps, CFG ~7.

### Realistic performance (SD1.5, int8 or fp16)

| Device class | 512², 20 steps | 512×768, 20 steps |
| --- | --- | --- |
| Flagship (SD 8 Gen 2+) | 15–30 s | 25–45 s |
| Mid-range (SD 7xx) | 40–90 s | 60–140 s |
| 4 GB RAM Android | may OOM — use int8 + 512² only | not recommended |

SDXL (~6.9 GB fp16) is not viable on most phones. Stick to SD1.5-class models,
or SD-Turbo (1–4 steps) if you accept its look. The schema has no place for
"1024² on a phone" for the same reason.

---

## Model preparation (desktop, once)

```bash
pip install "optimum[onnxruntime]" diffusers transformers onnxruntime

# 1. Export a diffusers checkpoint to ONNX
optimum-cli export onnx \
  --model <hf-repo-or-local-diffusers-dir> \
  --task stable-diffusion \
  sd15_onnx/

# 2. Quantise the big graphs so they fit in phone RAM
python -m onnxruntime.quantization.preprocess \
  --input sd15_onnx/unet/model.onnx --output sd15_onnx/unet/model_pre.onnx
python - <<'PY'
from onnxruntime.quantization import quantize_dynamic, QuantType
for p in ["unet/model", "vae_decoder/model"]:
    quantize_dynamic(f"sd15_onnx/{p}.onnx", f"sd15_onnx/{p}.int8.onnx", weight_type=QuantType.QInt8)
PY
mv sd15_onnx/unet/model.int8.onnx sd15_onnx/unet/model.onnx
mv sd15_onnx/vae_decoder/model.int8.onnx sd15_onnx/vae_decoder/model.onnx

# 3. CLIP tokenizer. Either bake it into the APK...
mkdir -p app/src/main/assets/tokenizer
cp sd15_onnx/tokenizer/vocab.json sd15_onnx/tokenizer/merges.txt app/src/main/assets/tokenizer/
#    ...or drop the same two files into models/<model-id>/tokenizer/.
#    The engine prefers the bundle's tokenizer and falls back to assets.

# 4. VAE encoder (reference images). Recent optimum exports include
#    vae_encoder/ automatically. If yours did not, export it with the
#    diffusers ONNX config (OnnxConfig with the vae_encoder component) or
#    copy a vae_encoder/ graph from a diffusers ONNX pipeline.
```

The app expects unet/model.onnx by default and also accepts `model_fp16.onnx`
or `model_int8.onnx`, so a quantised export does not need renaming. The tree is:

```
models/<model-id>/text_encoder/model.onnx
models/<model-id>/unet/model.onnx
models/<model-id>/vae_decoder/model.onnx
models/<model-id>/vae_encoder/model.onnx   # optional, enables img2img
```

Install with the in-app **Models → Import folder** picker, or push directly:

```bash
adb push sd15_onnx/text_encoder sd15_onnx/unet sd15_onnx/vae_decoder \
  /sdcard/Android/data/dev.inkforge.app/files/models/sd15/
```

Zips for the catalog use the same layout, optionally wrapped in one top-level
folder; the installer flattens it.

### Verify the export before blaming the app

Tensor names and the `timestep` dtype vary by exporter. Check with:

```bash
python - <<'PY'
import onnx
for p in ["text_encoder","unet","vae_decoder","vae_encoder"]:
    try:
        m = onnx.load(f"sd15_onnx/{p}/model.onnx")
    except FileNotFoundError:
        continue
    print(p, [(i.name, i.type.tensor_type.elem_type,
              [d.dim_value for d in i.type.tensor_type.shape.dim]) for i in m.graph.input])
PY
```

If `timestep` is `float32`, the app detects it at load time and switches the
tensor type automatically. If the graph names the input something other than
`timestep`, rename it (`OnnxDiffusionEngine.runUnet`). A mismatched dtype is the
most common reason a pipeline "runs" but outputs noise. The VAE encoder is
assumed to use input `sample` and output `latent_sample`; rename in
`runVaeEncode` if yours differs.

---

## Build

Requires JDK 17 + Android SDK 34. The checked-in Gradle wrapper downloads and
uses Gradle 8.7.

Verified on Debian 13 with Temurin JDK 17.0.21 and Android SDK
platforms;android-34 + build-tools;34.0.0: `:app:testDebugUnitTest` (17 tests)
and `:app:assembleDebug` both pass. The debug APK is about 26 MB. GitHub
Actions runs the same command and passes on push and pull request.

```bash
./gradlew :app:testDebugUnitTest   # prompt guard, no model needed
./gradlew :app:assembleDebug
```

### Releases and sideloading

Pushing a `v*` tag, or running the **Release** workflow from the Actions tab,
builds `:app:assembleRelease` and publishes the APK as a GitHub pre-release.
The file is named `confusion-engine-<version>-arm64.apk`; it targets arm64
devices with Android 8.0 (API 26) or newer, which covers current tablets.

The release build is signed with the Android debug key unless repository
signing secrets exist. A debug-signed APK installs normally, but Android will
refuse to update an install signed with a different key, so uninstall before
switching. To sign with a stable key, create a keystore, base64-encode it, and
add these repository secrets:

```bash
keytool -genkeypair -v -keystore release.jks -alias confusion -keyalg RSA \
  -keysize 4096 -validity 10000
base64 -w0 release.jks   # paste into SIGNING_KEYSTORE_BASE64
```

`SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, and
`SIGNING_KEY_PASSWORD`. Keep the keystore file; losing it means you can never
update an existing install.

To install on a tablet: open the release page on the device, download the APK,
and allow installation from that source when prompted.

Run these commands from the repository root.
`minSdk 26`, `targetSdk 34`, `arm64-v8a` only. The app allows cleartext HTTP
because an A1111 server on your LAN is usually `http://192.168.x.x:7860`.

---

## Safety design (read this)

Two independent concerns, both required:

1. **Prompt-side guard** (`safety/PromptGuard.kt`, `assets/safety/*.json`)
   checks **all three prompt tiers**, then re-checks their concatenation so a
   violation split across tiers cannot slip through, and rejects minor
   references (direct terms, leetspeak, numeric ages < 18, spelled-out ages)
   and named real people (`photo of a person`, celebrity blocklist). In adult
   mode it appends child-exclusion negatives to every generation.
2. **Generated images are not scanned by the app.** The product permits adult
   NSFW content and fictional violence. The intended guardrails are prompt-side
   checks plus the selected model's license and use restrictions; those terms
   are obligations, not runtime enforcement. The prompt guard is best-effort,
   and does not guarantee what a model will produce. Do not use a generic NSFW
   or violence classifier as a blocking gate. The optional initial classifier
   review is in
   [`docs/OUTPUT_SAFETY_RESEARCH.md`](docs/OUTPUT_SAFETY_RESEARCH.md).

Known limits, stated plainly:

- The blocklist is **English-only**. Add your locales or it is a speed bump for
  non-English prompts.
- Locked illustration style makes age inferred rather than photographic; a
  prompt can still drift in age presentation. Adult-mode negatives are only a
  prompt-side measure and do not verify the generated image.
- Celebrity lists are incomplete. Extend `real_people.json`.
- `PromptGuard` is unit-tested for obvious cases only.
- The LLM compiler output is re-checked by the same guard, but a remote A1111 or
  cloud provider may apply its own policy and reject or alter prompts.

### Licensing and distribution

- **App code: GPL-3.0-or-later** (see `LICENSE`). The GPL does not restrict what
  users generate.
- **Weights are separate.** SD1.5 and most SD1.5 fine-tunes are CreativeML
  OpenRAIL-M, which permits adult content but carries use restrictions (no
  minors, no non-consensual imagery, no real-person PII). SD3 and FLUX.1 dev do
  **not** fit an NSFW-capable app. Read
  [`MODEL-LICENSES.md`](MODEL-LICENSES.md).
- Google Play will not accept this app. F-Droid's main repo may also decline
  adult apps; self-host an F-Droid repo or ship APKs directly.
- Never bundle weights, LoRAs, or explicit images in the APK.

---

## Layout

```
app/src/main/java/dev/inkforge/app/
  MainActivity.kt              Compose host + legacy storage permission
  engine/
    Engine.kt                  DiffusionEngine contract + shared prompts
    MockDiffusionEngine.kt     placeholder renderer
    OnnxDiffusionEngine.kt     ORT pipeline (text → unet loop → vae, img2img)
    RemoteSdEngine.kt          A1111 / Forge / SD.Next web API
    OpenAiImageEngine.kt       OpenAI-compatible images API
    EulerAncestralScheduler.kt sampler
    ClipTokenizer.kt           CLIP byte-level BPE
  prompt/
    PromptStack.kt             three tiers + token budgets
    LlmPromptCompiler.kt       optional BYOK compression pass
  device/DeviceAdvisor.kt      RAM/CPU scan + generation plan
  model/ModelStore.kt          imports, zips, metadata, format detection
  catalog/CatalogRepository.kt ONNX-only catalog + zip install
  civitai/CivitaiClient.kt     API client, kept for discovery experiments
  output/OutputStore.kt        Pictures/InkForge via MediaStore
  output/GalleryStore.kt       reads/deletes/shares saved images
  output/GenerationIndex.kt    sidecar prompt/settings index for the gallery
  settings/AppSettings.kt      engine choice, BYOK keys, adult mode
  safety/PromptGuard.kt        prompt filter + adult negatives
  style/StylePresets.kt        locked styles, sizes, step/CFG defaults
  ui/                          screen, panes, view model, theme
app/src/main/assets/safety/    blocklists (edit these)
app/src/main/assets/catalog/   ONNX model catalog template
app/src/test/                  PromptGuard, scheduler, and index unit tests
```

---

## Roadmap

The prioritized, acceptance-based roadmap lives in [`TODO.md`](TODO.md).
Local ONNX generation remains unverified against a real model export.
