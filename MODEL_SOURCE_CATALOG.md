# Model Source Catalog

Every row was inspected through the Hugging Face API (`/api/models/<id>/tree`)
or downloaded and parsed with `onnx.load`. Sizes are the real byte counts, not
marketing numbers. "External data" means the graph keeps its weights in a
sidecar file (`.pb`, `.onnx_data`) that must travel with it.

## A. Candidates named in the brief

### 1. `onnx-community/stable-diffusion-v1-5-ONNX`

https://huggingface.co/onnx-community/stable-diffusion-v1-5-ONNX

| File | Size |
| --- | --- |
| `unet/model.onnx` (graph only) | 1.1 MB |
| `unet/weights.pb` (external data) | 3438 MB |
| `text_encoder/model.onnx` | 493 MB |
| `vae_decoder/model.onnx` | 198 MB |
| `vae_encoder/model.onnx` | 137 MB |
| `safety_checker/model.onnx` | 1217 MB |
| `tokenizer/vocab.json`, `merges.txt` | 1.1 MB, 0.6 MB |

Total 5.49 GB. fp32. **Verdict: not viable on a phone.** The UNet alone is
3.4 GB of weights; with CFG and activations the process needs well over 5 GB.
The bundled `safety_checker` is 1.2 GB and the app never uses it.

### 2. `modularai/stable-diffusion-1.5-onnx`

https://huggingface.co/modularai/stable-diffusion-1.5-onnx

Same components, same sizes, external data named `unet/model.onnx_data`
(3438 MB). Total 4.27 GB. fp32. **Verdict: not viable**, same reason.

### 3. `Yntec/stable-diffusion-v1-5`

https://huggingface.co/Yntec/stable-diffusion-v1-5

Diffusers layout, 10.36 GB, nine `.safetensors` files
(`unet/diffusion_pytorch_model.safetensors` 3438 MB, `text_encoder` 492 MB,
`vae` 335 MB, `safety_checker` 1216 MB, plus fp16 variants). No ONNX anywhere.
**Verdict: source material only.** It has to be exported on a desktop before
the app can see it.

### 4. Conversion workflow

https://huggingface.co/docs/diffusers/v0.21.0/en/optimization/onnx

`optimum-cli export onnx --model <repo> --task stable-diffusion <out>` produces
exactly the layout the app expects. For phone-sized output, export at fp16 and
prefer a distilled checkpoint, then verify with the checks in
`MODEL_PACKAGE_SPECIFICATION.md`. Conversion belongs on a desktop or CI, never
on the phone.

## B. Bundles that actually fit a phone

These are public, unzipped, and already in the app's directory layout. I
downloaded and ran the first one end to end.

### `RanaLLC/tiny-sd-onnx-fp16` — **wired into the catalog**

https://huggingface.co/RanaLLC/tiny-sd-onnx-fp16

| File | Size | SHA-256 (first 16) |
| --- | --- | --- |
| `unet/model.onnx` | 617 MB | `1a6b80f6bc772314…` |
| `text_encoder/model.onnx` | 235 MB | `10ee490937f4971f…` |
| `vae_decoder/model.onnx` | 95 MB | `8c041386f53d56f4…` |
| `vae_encoder/model.onnx` | 65 MB | `1aa67309d6492f40…` |
| `tokenizer/vocab.json` | 1.0 MB | `e089ad92ba36837a…` |
| `tokenizer/merges.txt` | 0.5 MB | `9fd691f7c8039210…` |

Total 1015 MB. fp16, opset 14, no external data. Tiny-SD is a 0.5B distillation
of SD 1.5 — same architecture, so the existing engine runs it unchanged.
License: CreativeML OpenRAIL-M. **Verified: produced a coherent 512x512 image
at 12 steps, CFG 7 in 99 s on an x86 CPU.**

### `jdp8/sd-turbo-onnx` — next candidate

https://huggingface.co/jdp8/sd-turbo-onnx

`unet/model.onnx` 1738 MB, `text_encoder/model.onnx` 682 MB,
`vae_decoder` 99 MB, `vae_encoder` 137 MB, tokenizer included. Total 2.65 GB,
fp16, no external data. SD-Turbo needs 1–4 steps at CFG 1.0, so it is fast but
the weights are 2.5x Tiny-SD. Fits an 8 GB phone. **Untested.**

### `tommy1900/waifu-lcm-onnx` — anime candidate

https://huggingface.co/tommy1900/waifu-lcm-onnx

Everything sits under a `sd_v15_lcm_onnx/` subfolder, which the loader already
unwraps. `unet` 2.0 MB graph, `text_encoder` 493 MB, `vae_decoder` 198 MB,
`vae_encoder` 137 MB, plus a multi-GB weight sidecar. Total 4.27 GB. LCM, so
4–8 steps at CFG 1–2. **Untested, and heavy.**

### Rejected on inspection

| Repo | Why |
| --- | --- |
| `aislamov/lcm-dreamshaper-v7-onnx`, `dzfun/lcm-dreamshaper-v7-onnx` | Lists a 94 MB UNet and a 2 MB VAE decoder. A working SD1.5 UNet cannot be 94 MB at fp16; the repo is broken or mislabelled. |
| `akameswa/lcm-tiny-sd-onnx-fp16` | Reports 0 bytes for the UNet and VAE entries; tree is inconsistent. |
| `Aryanne/sd-turbo-onnx`, `Windsander/onnx-sd-turbo`, `cyrildiagne/sdturbo-onnx` | 5.1 GB, or external `.pb` sidecars. |
| `TheyCallMeHex/LCM-Dreamshaper-V7-ONNX` | 4.28 GB with a nested weight sidecar. |

## C. Supplementary candidates

### `RanaLLC/small-sd-v0-onnx-fp16`

https://huggingface.co/RanaLLC/small-sd-v0-onnx-fp16

`unet/model.onnx` 1160 MB, `text_encoder` 246 MB, `vae_decoder` 99 MB,
`vae_encoder` 68 MB, tokenizer included. Total 1575 MB, fp16, no external data.
Same layout as Tiny-SD with a larger UNet, so quality should be better and
memory ~1.4x. Peak is likely ~2 GB, which is where a 4 GB tablet starts to
struggle. **Untested; second in line after Tiny-SD.**

### `RanaLLC/sd-turbo-ort-web`

https://huggingface.co/RanaLLC/sd-turbo-ort-web

`unet` 1733 MB, `text_encoder` 681 MB, `vae_decoder` 99 MB, `vae_encoder` 68 MB,
tokenizer included. Total 2583 MB, fp16, no external data. The graphs match
`jdp8/sd-turbo-onnx`; the "ort-web" packaging adds browser-runtime config that
Android ignores. 1-4 steps at CFG 1.0. **Needs an 8 GB device; untested.**

### `RanaLLC/Ghibli-Diffusion-onnx-fp16`

https://huggingface.co/RanaLLC/Ghibli-Diffusion-onnx-fp16

`unet` 1720 MB, `text_encoder` 246 MB, `vae_decoder` 99 MB, `vae_encoder`
68 MB, plus a 609 MB `safety_checker` the app never loads. Usable total
~2.1 GB, fp16. A style fine-tune, not a general engine: worth offering as a
style package once the pipeline is proven on device. Licence must be checked
per upload before redistribution is offered. **Untested.**

## D. Civitai

Civitai distributes checkpoints, LoRAs and ControlNets almost exclusively as
`.safetensors`. Nothing there is directly loadable by this app. The practical
path is: download on a desktop, export to ONNX with `optimum-cli`, verify, then
host the resulting bundle (or point Settings → Catalog URL at your own JSON).

`civitai/CivitaiClient.kt` exists but no screen calls it, and it has no token
handling. It is dead code today.

## E. What a catalog entry needs

Only entries whose files exist and whose checksums are known belong in
`assets/catalog/models.json`. The app shows every other entry as
"not published" rather than failing at download time. See
`MODEL_PACKAGE_SPECIFICATION.md` for the manifest fields.
