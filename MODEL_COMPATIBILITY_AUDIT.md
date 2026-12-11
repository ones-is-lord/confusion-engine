# Model Compatibility Audit

Audit of the Confusion Engine Android app against real ONNX bundles, written
after inspecting the source and executing a bundle end to end.

Legend: **verified** means I ran it or read it in this repository / from the
actual files. **untested** means reasoned from the graph or the docs but not
executed on an Android device.

## 1. What the app actually contains

| Area | File | State |
| --- | --- | --- |
| Package / app id | `app/build.gradle.kts` | `dev.confusionengine.app`, minSdk 26, compile/target 34, arm64-v8a only, Java/Kotlin 17 |
| ONNX runtime | `app/build.gradle.kts` | `com.microsoft.onnxruntime:onnxruntime-android:1.18.0` |
| On-device engine | `engine/OnnxDiffusionEngine.kt` | works for SD1.x graphs; fp16 + fp32, int32 + int64 ids (after this branch) |
| Sampler | `engine/EulerAncestralScheduler.kt` | diffusers-compatible Euler ancestral, linspace timesteps, float sigmas |
| Tokenizer | `engine/ClipTokenizer.kt` | CLIP BPE from `vocab.json` + `merges.txt`; bundle first, then assets |
| Mock engine | `engine/MockDiffusionEngine.kt` | complete, no model needed |
| Remote engine | `engine/RemoteDiffusionEngine.kt` | A1111/Forge `/sdapi/v1/txt2img`, img2img via base64 init image |
| Cloud engine | `engine/CloudImageEngine.kt` | OpenAI-compatible `/images/generations`, `b64_json` or URL |
| Model store | `model/ModelStore.kt` | zip import, SAF folder import, `confusionengine.json` metadata |
| Catalog | `catalog/CatalogRepository.kt` | JSON catalog, single zip **or** multi-file download, SHA-256 |
| Device probe | `device/DeviceProfile.kt`, `DevicePlanner.kt` | RAM, cores, ABI, SoC, free storage, static time estimate |
| Prompt guard | `safety/PromptGuard.kt` | minors and named real people blocked |
| Output safety | — | **missing**: nothing inspects the generated image |
| Civitai | `civitai/CivitaiClient.kt` | present but unreferenced by any UI |
| LoRA / ControlNet / upscale | — | **not implemented** |

The earlier claim that the ONNX path "works" was optimistic. It had never been
run against a real bundle, and the first real bundle exposed a hard bug:

## 2. The bug that blocked every public model

`OnnxDiffusionEngine` built every input as float32 and every `input_ids` as
int64. Real public SD bundles are almost all float16, and the text encoder here
takes int32 ids. The first `session.run` would have failed with a dtype error.

Verified signatures of `RanaLLC/tiny-sd-onnx-fp16` (read with `onnx.load`):

| Graph | Inputs | Outputs |
| --- | --- | --- |
| `text_encoder/model.onnx` | `input_ids` INT32 [b,s] | `last_hidden_state` FP16 [b,s,768], `pooler_output` FP16 [b,768] |
| `unet/model.onnx` | `sample` FP16 [b,4,h,w], `timestep` FP16 [b], `encoder_hidden_states` FP16 [b,s,768] | `out_sample` FP16 [b,4,h,w] |
| `vae_decoder/model.onnx` | `latent_sample` FP16 [b,4,h,w] | `sample` FP16 [b,3,H,W] |
| `vae_encoder/model.onnx` | `sample` FP16 [b,3,H,W] | `latent_sample` FP16 [b,4,h,w] |

All four graphs: IR version 7, opset 14, no external tensor data.

Fix in this branch: every tensor is now built from the dtype the session
declares (`inputInfo[name].info.type`), fp16 outputs are widened on read, and
the timestep is built as int or float depending on the graph. The half-float
conversion is implemented in Kotlin because Android has no stdlib helper below
API 33.

## 3. End-to-end proof

Replica of the app's pipeline in Python (`onnxruntime` 1.32, CPU, x86), same
tokenizer rules, same CFG, same Euler ancestral update, same `0.18215` VAE
scale:

```
prompt  a black cat sitting on a windowsill, anime illustration
12 steps, CFG 7.0, 512x512, seed 1234
eps std per step  ~1.00 (healthy), latent std 8.66 -> 0.96
output  512x512, mean 130.8, std 93.7, 34,835 unique colours
        edge energy 11.2  (uniform noise scores ~97)
```

The image is a coherent black cat on a windowsill. This proves the bundle,
the tokenizer, the encoder, the UNet, the CFG math, the scheduler and the VAE
decode are mutually consistent.

**What it does not prove:** that the Kotlin port is byte-identical, and that
the same bundle runs inside `onnxruntime-android` on a phone. Both are still
untested. The Kotlin side is now dtype-matched to the verified signatures, so
the remaining risk is runtime/memory, not semantics.

## 4. Incompatible, with reasons

| Thing | Why it cannot run as-is |
| --- | --- |
| `onnx-community/stable-diffusion-v1-5-ONNX` | 5.49 GB; UNet is a 1.1 MB graph plus `unet/weights.pb` 3.44 GB external data; text encoder fp32 492 MB. ~4.2 GB of weights, so it needs a 12 GB+ phone. Loadable in principle (external data sits next to the graph) but not viable. |
| `modularai/stable-diffusion-1.5-onnx` | Same shape: 4.27 GB, `unet/model.onnx_data` 3.44 GB. |
| `Yntec/stable-diffusion-v1-5` | Safetensors only (10.4 GB). A `.safetensors` is not an ONNX model; needs desktop conversion. |
| SDXL / SDXL-Turbo | Two text encoders, different UNet conditioning, 1024px latents. Would need a second engine. |
| Flux, PixArt, Playground | Different architectures entirely. |
| LoRAs | No graph to merge into at runtime; ONNX requires pre-merged export. |
| ControlNet, inpainting | Extra conditioning graphs; engine has no code path. |
| Upscalers (ESRGAN etc.) | Not wired, though they are plain image-to-image graphs and would be easy to add. |

## 5. Capability gaps that matter for model choice

- **No execution-provider selection.** CPU only. `onnxruntime-android` ships
  NNAPI and XNNPACK EPs; NNAPI support for fp16 diffusion graphs is patchy and
  unverified here.
- **No memory ceiling.** The engine loads every session at once; peak RSS is
  roughly weights + 2 UNet activations (CFG runs cond and uncond). Nothing
  checks free RAM before `load()`.
- **No download resume or cancel.** `CatalogRepository.download` writes a
  `.part` file and deletes it on failure. A dropped connection restarts the
  gigabyte.
- **No pre-download storage check.** `minRamMb` gates RAM only.
- **No output safety classifier.** Input guard exists; output side is empty.
- **Batch up to 4** multiplies peak memory and is not gated by model size.

## 6. Assumptions I did not verify

- That `onnxruntime-android` 1.18 loads these fp16 graphs identically to the
  1.32 CPU build used for the proof. Opset 14 is well within 1.18's range, so
  this is likely but untested.
- That a 4 GB phone survives a 512x512 CFG run. Estimated peak is ~2.5 GB;
  measured peak on device is required.
- That the 0.5B Tiny-SD quality is acceptable to you at 16 steps.

## 7. Target hardware

Qualification device: Lenovo Tab TB311FU, MediaTek Helio G85 (2x Cortex-A75 +
6x Cortex-A55, Mali-G52 MC2), 4 GB LPDDR4x, Android 14, arm64.

Consequences for this app:

- 4 GB total leaves roughly 2 GB for the process. A 512px CFG run is too close
  to that ceiling, so the ViewModel now clamps the long edge to 384 when the
  device reports under 6 GB and an on-device engine is in use.
- Two A75 cores carry the workload; the six A55s add throughput but little
  single-thread speed. `setIntraOpNumThreads(4)` is the right ceiling.
- Mali-G52 MC2 is not reachable from the stock `onnxruntime-android` artifact
  (no OpenCL/Vulkan EP), so CPU is the only path on this tablet today.
- Expect step times in the 5-15 s range for Tiny-SD at 384px; a 16-step image
  is therefore roughly 1.5-4 minutes. Treat the `DevicePlanner` table as an
  aspiration until measured.
