# Model preparation

The on-device engine runs ONNX graphs, not `.safetensors` or `.ckpt` files. This
page exports a Stable Diffusion 1.5-class checkpoint to a bundle the app can
load, and explains how to check that the export is sane before blaming the app.

You need a desktop with Python 3.10+ and roughly 8 GB of free disk. Do this once
per model.

## 1. Export to ONNX

```bash
pip install "optimum[onnxruntime]" diffusers transformers onnxruntime

optimum-cli export onnx \
  --model <hf-repo-or-local-diffusers-dir> \
  --task stable-diffusion \
  sd15_onnx/
```

Recent exports include `vae_encoder/`, which enables reference images
(img2img). If yours does not, export it with the diffusers ONNX config
(`OnnxConfig` with the `vae_encoder` component) or copy the graph from another
diffusers ONNX pipeline.

## 2. Quantise so the model fits in phone RAM

```bash
python -m onnxruntime.quantization.preprocess \
  --input sd15_onnx/unet/model.onnx --output sd15_onnx/unet/model_pre.onnx

python - <<'PY'
from onnxruntime.quantization import quantize_dynamic, QuantType
for p in ["unet/model", "vae_decoder/model"]:
    quantize_dynamic(f"sd15_onnx/{p}.onnx", f"sd15_onnx/{p}.int8.onnx", weight_type=QuantType.QInt8)
PY

mv sd15_onnx/unet/model.int8.onnx sd15_onnx/unet/model.onnx
mv sd15_onnx/vae_decoder/model.int8.onnx sd15_onnx/vae_decoder/model.onnx
```

int8 is the difference between "runs" and "killed by the OOM reaper" on a 4 GB
device. fp16 is an option on stronger hardware.

## 3. Tokenizer

The engine reads `vocab.json` and `merges.txt` from the bundle first, then from
the APK's assets. Copy them into the bundle:

```bash
cp sd15_onnx/tokenizer/vocab.json sd15_onnx/tokenizer/merges.txt sd15_onnx/tokenizer/
```

To bake them into the app instead:

```bash
mkdir -p app/src/main/assets/tokenizer
cp sd15_onnx/tokenizer/vocab.json sd15_onnx/tokenizer/merges.txt app/src/main/assets/tokenizer/
```

## 4. Bundle layout

```
models/<model-id>/
  text_encoder/model.onnx
  unet/model.onnx
  vae_decoder/model.onnx
  vae_encoder/model.onnx     # optional, enables img2img
  tokenizer/vocab.json       # optional if baked into the APK
  tokenizer/merges.txt
```

The loader looks for `model.onnx` first and also accepts `model_fp16.onnx` or
`model_int8.onnx`, so a quantised export does not need renaming.

Install the folder with Settings → Manage models → **Add files → Import folder**,
or push it directly:

```bash
adb push sd15_onnx/text_encoder sd15_onnx/unet sd15_onnx/vae_decoder \
  /sdcard/Android/data/dev.confusionengine.app/files/models/sd15/
```

Catalog zips use the same layout, optionally wrapped in one top-level folder;
the installer flattens that.

## 5. Verify the export

Tensor names and the `timestep` dtype vary by exporter. Print the graph inputs
before installing:

```bash
python - <<'PY'
import onnx
for p in ["text_encoder", "unet", "vae_decoder", "vae_encoder"]:
    try:
        m = onnx.load(f"sd15_onnx/{p}/model.onnx")
    except FileNotFoundError:
        continue
    print(p, [(i.name, i.type.tensor_type.elem_type,
               [d.dim_value for d in i.type.tensor_type.shape.dim]) for i in m.graph.input])
PY
```

- If `timestep` is `float32`, the app detects it at load time and switches the
  tensor type itself.
- If the UNet's timestep input has a different name, rename it in
  `OnnxDiffusionEngine.runUnet`.
- The VAE encoder is assumed to take `sample` and return `latent_sample`;
  rename in `runVaeEncode` if yours differs.
- A dtype mismatch is the most common reason a pipeline "runs" but outputs
  noise.

## What not to expect

- **SDXL and FLUX do not fit.** SDXL is ~6.9 GB in fp16 and will not run on a
  phone. Use SD1.5-class models, or SD-Turbo (1–4 steps) if you accept its look.
- **`.safetensors` checkpoints from Civitai are not runnable locally.** They must
  be converted to a diffusers directory and exported first. The app labels
  catalog entries accordingly rather than letting a multi-gigabyte download fail
  later.
- **LoRAs are remote-only.** Local ONNX has no runtime LoRA application; the app
  says so instead of ignoring the tag.

## Licences travel with the weights

Model weights keep their own licence. Most SD1.5 fine-tunes are CreativeML
OpenRAIL-M, which permits adult content but forbids minors, non-consensual
imagery and real-person PII. SD3 and FLUX.1 dev do not fit an NSFW-capable app.
See [`../MODEL-LICENSES.md`](../MODEL-LICENSES.md) before you publish a model
list.
