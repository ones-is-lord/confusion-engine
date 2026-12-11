# Android Inference Requirements

What a bundle needs from the phone, and what the phone needs from the bundle.
Numbers marked **measured** come from the CPU proof run; the rest are estimates
and are labelled as such.

## 1. Runtime

| Requirement | Value | Status |
| --- | --- | --- |
| Android API | 26+ (app `minSdk`) | verified in `build.gradle.kts` |
| ABI | `arm64-v8a` only | verified; `onnxruntime-android` ships arm64, armv7, x86, x86_64, but the APK filters to arm64 |
| Runtime | `onnxruntime-android` 1.18.0 | verified |
| ONNX IR / opset | IR 7, opset 14 (all four Tiny-SD graphs) | verified with `onnx.load` |
| Java/Kotlin | 17 | verified |
| Execution provider | CPU only | verified; NNAPI and XNNPACK exist in the runtime but are not enabled |

Opset 14 is comfortably inside 1.18's supported range (it handles up to ~21),
so the graphs do not need downgrading.

## 2. Memory

Peak resident memory is roughly:

```
weights (all sessions)  +  UNet activation buffers  +  VAE decode buffers
```

The app runs CFG as two sequential UNet passes, not a batch of two, so
activations are not doubled — but both text-encoder embeddings are held.

| Bundle | Weights | Estimated peak | Minimum phone |
| --- | --- | --- | --- |
| Tiny-SD fp16 (0.5B) | ~0.95 GB | ~1.5 GB | 4 GB (catalog says `minRamMb: 3000`) |
| SD-Turbo fp16 (0.86B) | ~2.6 GB | ~3.5 GB | 8 GB |
| SD 1.5 fp32 with external data | ~4.2 GB | >5 GB | not viable |

**Untested:** the app does not measure RSS, does not check free RAM before
`load()`, and does not catch `OutOfMemoryError` around session creation. A
4 GB phone may die during session load rather than fail cleanly.

## 3. Storage

- Bundle size on disk equals the sum of the graph files (no zip retained).
- Multi-file downloads stage into `<external files>/.staging-<id>`, then
  rename into `models/<id>` on the same volume, so the peak is 1x the bundle.
- The app does not check free space before starting. A 1 GB download on a phone
  with 900 MB free fails at the last file, after the wait.

## 4. Speed

Measured: 12 steps at 512x512, CFG 7, on an x86 CPU with `onnxruntime` 1.32 —
**99 s total, ~8 s per step including both CFG passes**.

Estimated for arm64 phones, scaling by the usual 3–6x gap between a desktop
core and a phone big core at the same thread count:

| Device class | Per step | 20 steps |
| --- | --- | --- |
| Flagship (8 Gen 2/3, 4 threads) | 2–4 s | 1–1.5 min |
| Mid-range (7 series, 4 threads) | 5–10 s | 2–3.5 min |
| Budget (4 GB, 4 threads) | 10–20 s | 3.5–7 min |

The app's `DevicePlanner` advertises 28–80 s per image. That table predates any
real run and should be treated as optimistic until measured on device.

## 5. Thermal

Sustained UNet inference saturates every core. Expect throttle after 2–3
minutes on a phone: step time can double mid-run. Nothing in the app watches
temperature or pauses between batch images.

## 6. Acceleration options, in order of evidence

| Option | Availability | Evidence |
| --- | --- | --- |
| CPU, 4 threads | in the APK today | works, measured on x86 |
| XNNPACK EP | in `onnxruntime-android` | not enabled; fp16 diffusion graphs usually gain 20–40%; unverified here |
| NNAPI EP | in `onnxruntime-android` | not enabled; SD UNets split across hundreds of ops and often fall back to CPU, sometimes slower |
| GPU (OpenCL/Vulkan EP) | not in the official Android artifact | would need a custom build |

Recommendation: keep CPU as the baseline, add an XNNPACK toggle behind a
setting, and measure before promising anything.

## 7. Capability detection the app should do

Before showing a model as runnable:

1. **Graph presence** — `text_encoder/`, `unet/`, `vae_decoder/` each contain
   an `.onnx`. `vae_encoder/` optional (enables reference images).
2. **Dtype agreement** — every graph's declared input dtypes are supported by
   the tensor builder (FLOAT, FLOAT16, INT32, INT64).
3. **Opset** — `opset <= 21`; read from the graph, not from the filename.
4. **External data** — if the graph references `.pb`/`.onnx_data`, the sidecar
   must be present and its size accounted for.
5. **Embedding width** — text encoder output last dim must equal the UNet's
   `encoder_hidden_states` last dim (768 for SD1.x). The engine hardcodes 77x768.
6. **Memory** — estimated peak vs `ActivityManager.MemoryInfo.availMem`.
7. **Storage** — bundle size vs free space on the models volume.

Steps 1, 2 and 5 are cheap and would have caught the float32 bug that made
every public bundle fail. They are not implemented yet; the engine discovers
problems only when `session.run` throws.

## 8. Failure conditions seen or expected

| Symptom | Cause |
| --- | --- |
| `Unexpected input data type. Actual: (tensor(float)) != expected (tensor(float16))` | the pre-fix engine; now handled |
| `Missing Input: attention_mask` | export expects a mask; engine supplies one when declared |
| `Load model ... failed` with a huge UNet | external data sidecar missing next to the graph |
| Black or grey image | wrong VAE scale (must be `0.18215`) or uncond prompt used as cond |
| Noise | timestep passed as the wrong type, or sigmas interpolated at t=0 instead of max |
| Killed by the OS | peak memory above `availMem` |
