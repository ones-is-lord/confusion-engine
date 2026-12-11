# Model Package Specification

How a model package is laid out, described, downloaded, validated and
installed. This is what the app implements today, written down so a package
can be produced without reading Kotlin.

## 1. On-disk layout

```
models/<id>/
  confusionengine.json        metadata written by the app, never shipped
  text_encoder/*.onnx         required, 1 file
  unet/*.onnx                 required, 1 file
  vae_decoder/*.onnx          required, 1 file
  vae_encoder/*.onnx          optional, enables reference images
  tokenizer/vocab.json        required unless the APK ships assets/tokenizer
  tokenizer/merges.txt        required unless the APK ships assets/tokenizer
```

Graph filenames are flexible: the loader tries `model.onnx`, `model_fp16.onnx`,
`model_int8.onnx`, `model_fp32.onnx`, then any single `.onnx` in the folder.
Input names are matched against common spellings (`sample` /
`latent_model_input` / `latents`, `timestep` / `timesteps` / `t`, …), so
standard `optimum-cli` exports need no renaming.

A zip whose entries all sit under one top-level folder is unwrapped
automatically, so `tiny-sd/text_encoder/…` installs the same as
`text_encoder/…`.

## 2. Catalog manifest

`assets/catalog/models.json` is a JSON array. Settings → Catalog URL can point
at a hosted copy of the same format.

```json
{
  "id": "tiny-sd-fp16",
  "name": "Tiny-SD 0.5B · fp16 (ONNX)",
  "baseModel": "SD 1.5",
  "sizeMb": 1015,
  "minRamMb": 3000,
  "nsfw": false,
  "description": "…",
  "license": "CreativeML OpenRAIL-M",
  "triggerWords": [],
  "recommendedSteps": 16,
  "recommendedGuidance": 7.0,
  "zipUrl": "",
  "zipSha256": "",
  "files": [
    {
      "url": "https://…/unet/model.onnx",
      "path": "unet/model.onnx",
      "sizeMb": 618,
      "sha256": "1a6b80f6…"
    }
  ]
}
```

| Field | Required | Meaning |
| --- | --- | --- |
| `id` | yes | stable slug; sanitised to `[A-Za-z0-9._-]`, max 48 chars, made unique on disk |
| `name` | yes | shown in UI |
| `baseModel` | yes | `SD 1.5`, `SDXL`, … — informational, the engine assumes SD1.x |
| `sizeMb` | for zips | download size |
| `minRamMb` | yes | refuses the install on smaller devices |
| `nsfw` | yes | drives the adult-mode gate |
| `license` | recommended | shown in the model list |
| `triggerWords` | optional | appended to prompts |
| `recommendedSteps` / `recommendedGuidance` | optional | applied once when the model is selected; needed for Turbo/LCM |
| `zipUrl` + `zipSha256` | one of | single-file bundle |
| `files[]` | one of | multi-file bundle; `zipUrl` wins if both are set |
| `files[].path` | yes | relative path inside the bundle; rejected if it escapes the staging dir |
| `files[].sha256` | recommended | verified after download, install aborts on mismatch |

An entry with neither `zipUrl` nor `files` is valid but shown as
"not published" — the UI never offers a download it cannot complete.

## 3. Download and install lifecycle

```
1. RAM gate           minRamMb vs DeviceProfile.totalRamMb
2. staging            <external files>/.staging-<id>   (outside models/, so it
                      never appears in the model list)
3. per file           download to .part, rename, SHA-256 verify
                      progress = bytes copied / declared total
4. bundle root        unwrap a single top-level folder if present
5. move               rename into models/<id> (same volume, no copy)
6. metadata           write confusionengine.json
7. readiness          require text_encoder/, unet/, vae_decoder/ graphs
8. select             apply recommendedSteps / recommendedGuidance
```

On any failure the staging directory is deleted and no partial model appears.

## 4. Validation

Currently enforced:

- presence of the three required graphs after install
- per-file SHA-256 when supplied
- path traversal guard on `files[].path`
- RAM gate

Not yet enforced, and worth adding (see roadmap):

- free-space check before the first byte
- opset and IR version read from the graph
- dtype support check on every declared input
- embedding width match between text encoder output and UNet input
- external-data sidecar presence
- resume and cancel for interrupted transfers
- a smoke run (one 256px step) before marking the model "ready"

## 5. Licensing and redistribution

The app never bundles weights. Each catalog entry carries the source licence
string, and the release notes state that SD 1.5 derivatives are
CreativeML OpenRAIL-M with its use restrictions. Downloads are user-initiated,
with size shown before the button.

## 6. Reference package: Tiny-SD

```
tiny-sd-fp16/
  text_encoder/model.onnx   235 MB  10ee490937f4971fb2f34a9c3773153756afe456d5b8e5132918371e60e5b861
  unet/model.onnx           618 MB  1a6b80f6bc772314ae62dce60f610b2d0ec2abb3f42b8074600228698e46ae44
  vae_decoder/model.onnx     95 MB  8c041386f53d56f4b8b58e8c116d2b77687e1b533419e754c4c7e44d39fae273
  vae_encoder/model.onnx     65 MB  1aa67309d6492f40628d8d27a0954c225c322da0050a0449ecfbfcc97d0a06a7
  tokenizer/vocab.json        1 MB  e089ad92ba36837a0d31433e555c8f45fe601ab5c221d4f607ded32d9f7a4349
  tokenizer/merges.txt        1 MB  9fd691f7c8039210e0fced15865466c65820d09b63988b0174bfe25de299051a
```

fp16, opset 14, IR 7, no external data, 1015 MB total. Hashes were computed
from the downloaded bytes, not copied from the repo.
