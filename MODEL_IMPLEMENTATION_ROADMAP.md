# Model Implementation Roadmap

Staged, evidence-first. Stage A–C are done in this branch; D is partly done;
E needs a phone.

## Stage A — Audit (done)

- Read every engine, the model store, the catalog, the tokenizer, the scheduler
  and the device probe.
- Inspected four candidate repositories and five phone-sized bundles.
- Recorded exact sizes, formats, precisions, opsets and external-data sidecars.

Output: `MODEL_COMPATIBILITY_AUDIT.md`, `MODEL_SOURCE_CATALOG.md`.

## Stage B — Prove one model (done)

Candidate: `RanaLLC/tiny-sd-onnx-fp16` (SD 1.5 architecture, 1.0 GB, fp16).

- Read the real graph signatures with `onnx.load`: int32 ids, fp16 everything
  else, opset 14, no external data.
- Found and fixed the blocker: the engine built float32 tensors only.
- Ran the full pipeline (tokenizer → encoder → CFG → Euler ancestral → VAE) in
  Python against the downloaded files. 512x512, 12 steps, CFG 7, 99 s, coherent
  image of the prompted subject.

Why not `onnx-community/stable-diffusion-v1-5-ONNX`: 3.4 GB UNet with external
weights, ~4.2 GB total. It would not load on any phone this app targets. That
is a size incompatibility, not an architecture one, so the same engine still
runs it on a workstation.

## Stage C — Reproducible packaging (done)

- Multi-file catalog entries (`files[]`) with per-file size and SHA-256, so no
  one has to host a gigabyte zip.
- Installer stages outside `models/`, verifies each file, then renames.
- Path traversal guard, RAM gate, "not published" state for entries with no URL.
- `recommendedSteps` / `recommendedGuidance` so Turbo/LCM models are not run at
  28 steps and CFG 7.

Output: `MODEL_PACKAGE_SPECIFICATION.md`.

## Stage D — Model management hardening (partly done)

Done: dtype-aware engine, multi-file install, checksums, per-model defaults,
versioned setup wizard, cloud test render.

Next, in this order:

1. **Pre-flight validation before "ready"** — read opset, dtypes and embedding
   width from the graphs; refuse to select a model that fails. Catches the class
   of bug that just cost a day.
2. **Free-space check and resumable downloads** — `Range` requests against the
   `.part` file, cancel button, storage gate before the first byte.
3. **Memory guard** — compare estimated peak against `availMem`, and catch
   `OutOfMemoryError` around session creation with a readable message.
4. **XNNPACK toggle** — behind a setting, measured against CPU before being
   recommended.
5. **Second model** — `jdp8/sd-turbo-onnx` for 8 GB devices, with
   `recommendedSteps: 4`, `recommendedGuidance: 1.0`.
6. **Output safety check** — the input guard exists; nothing inspects the image.

## Stage E — Device testing (not started)

Needs a real phone. Checklist per model:

| Record | How |
| --- | --- |
| Generation resolution | 512x512, 512x768 |
| Generation time | per step and total, 12 and 20 steps |
| Peak memory | `dumpsys meminfo <pkg>` after a run |
| Runtime and EP | CPU, then XNNPACK |
| Model size on disk | Settings → Manage models |
| Thermal behaviour | 3 consecutive runs, log step times |
| Failure conditions | 4 GB device, 512x768 with batch 2 |

Acceptance for "local generation works": one image produced on device from the
downloaded bundle, matching the Python proof in composition, within the
estimated time and without the OS killing the process.

## Non-goals

- Bundling weights in the APK.
- Runtime LoRA merging (needs pre-merged ONNX exports).
- SDXL, Flux or PixArt support without a separate engine.
- Downloading a model without an explicit user tap.
