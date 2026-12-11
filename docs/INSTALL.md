# Install and first run

Confusion Engine ships as a sideloaded APK. There is no Play Store listing and no
account. This page covers installing the build, the first five minutes in the
app, and the settings each engine needs.

## What you need

| Item | Requirement |
| --- | --- |
| Android version | 8.0 (API 26) or newer |
| CPU | `arm64-v8a` (all current phones and tablets) |
| RAM | 4 GB minimum; 6 GB or more for comfortable on-device generation |
| Storage | ~30 MB for the app; 0.7–1.2 GB per local ONNX model |
| Network | Only for the A1111 and cloud engines, and for catalog downloads |

On-device generation also needs a model bundle you supply yourself; see
[`MODELS.md`](MODELS.md). Without one the app still runs and uses the mock
renderer, which is useful for trying the interface.

## Install the APK

### From the releases page

1. Open the [Releases page](https://github.com/ones-is-lord/confusion-engine/releases)
   on the device.
2. Download `confusion-engine-<version>-arm64.apk` from the newest pre-release.
3. Tap the download notification, then allow installs from your browser or file
   manager when Android asks. The exact wording varies by OEM.
4. Open the app.

### With adb from a computer

```bash
adb install -r confusion-engine-0.1.0-test.2-arm64.apk
```

`-r` reinstalls over an existing copy. If Android answers
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`, the installed copy was signed with a
different key; uninstall it first:

```bash
adb uninstall dev.confusionengine.app
adb install confusion-engine-0.1.0-test.2-arm64.apk
```

### Build it yourself

See [`BUILD.md`](BUILD.md). The debug APK lands in
`app/build/outputs/apk/debug/app-debug.apk`.

## First run

The first launch shows a short dialog: generate, explore, get lost. It explains
the three engines and that images are saved to `Pictures/ConfusionEngine`. Dismiss it
with **Start creating** or **Skip**; it does not appear again.

The Create screen opens with the plan panel filled in from a hardware scan: RAM,
cores, SoC, ABI, free storage, plus a recommended model size, resolution, steps,
CFG and an estimated time per image. If the estimate says minutes rather than
seconds, try the A1111 or cloud engine instead.

Nothing generates until you choose an engine and (for local) install a model.

## Choose an engine

Settings → Engine offers four choices.

| Choice | What it does | Setup |
| --- | --- | --- |
| **Auto** | Picks the best available | Nothing |
| **On-device** | Runs the ONNX bundle on the phone, offline | Install a bundle |
| **A1111 / Forge** | Sends the request to a PC on your network | Start the server with `--api` |
| **Cloud BYOK** | Calls an OpenAI-compatible image API | Base URL, key, model name |

Auto prefers a configured remote on a phone rated LIMITED, otherwise a local
bundle, otherwise the mock renderer. The line under the tiles always states
which engine is actually in use.

### On-device ONNX

1. Prepare a bundle on a desktop ([`MODELS.md`](MODELS.md)).
2. Copy it to the device, either with Settings → Manage models → **Add files →
   Import folder**, or by pushing it:

   ```bash
   adb push sd15_onnx /sdcard/Android/data/dev.confusionengine.app/files/models/sd15/
   ```

3. Settings → Manage models → select it as active.
4. Set the engine to **On-device**.

The first generation loads the graphs and is slower than later ones.

### A1111 / Forge / SD.Next

1. On the PC, start the web UI with the API enabled:

   ```bash
   ./webui.sh --api --listen            # Forge and SD.Next accept the same flags
   ```

   Add `--api-auth user:pass` if you want authentication, and enter the same
   value in the app's auth field.

2. Find the PC's LAN address (`ip addr` on Linux, `ipconfig` on Windows) and note
   the port, usually 7860.
3. In the app, open Settings → **A1111 / Forge / SD.Next**, enter
   `http://192.168.1.20:7860`, and press **Test connection**.
4. Set the engine to **A1111 / Forge**.

This path supports Civitai checkpoints, LoRAs (Advanced → LoRA tags), and
reference images. The app permits cleartext HTTP because LAN servers rarely have
certificates; do not expose the server to the internet without auth.

### Cloud BYOK

1. Settings → **Cloud (OpenAI-compatible)**: set the base URL (for example
   `https://api.openai.com/v1`), the API key, and the model name.
2. Press **Check settings**. It validates the shape of the configuration; only a
   real render proves the model name.
3. Set the engine to **Cloud BYOK**.

Cloud is text-to-image only. Most providers ignore negative prompts and LoRAs,
and some reject sizes other than their own presets. The app reports the
provider's error body instead of failing silently.

### Optional: prompt compiler

Settings → **Prompt compiler** points at any OpenAI-compatible chat endpoint. It
is used only when the switch on the Create tab is on, and it compresses the three
prompt tiers into one diffusion prompt. The literal composition is always the
fallback, so generation never depends on it.

## Generate an image

1. Pick a style tile, an aspect ratio, and a step count. Picking a style also
   applies that style's tuned steps and CFG; the sliders still override them.
2. Fill in the three prompt tiers: system (who the artist is), session (story and
   cast), this image (the current panel).
3. Watch the token counter. `~N / 75 CLIP tokens` warns before you generate if
   the prompt will be truncated.
4. Optionally load a reference image under Advanced. Local img2img needs
   `vae_encoder/model.onnx` in the bundle; the app says so if it is missing.
5. Press **Generate**. Controls hide while the run is in progress; Onix thinks,
   the swirl turns, and the result appears with its seed.

Results are saved to `Pictures/ConfusionEngine` when auto-save is on (Settings →
Output). Turn it off to keep a session private; the Save button on a result
still writes the file.

## Where files live

| Path | Contents |
| --- | --- |
| `Pictures/ConfusionEngine/` | Generated images, visible to the gallery and any file manager |
| `Android/data/dev.confusionengine.app/files/models/` | Installed model bundles |
| App-private storage | Settings, API keys, and `generation_index.tsv` |

`generation_index.tsv` is what lets Gallery → Regenerate restore the prompt,
style, size, steps and CFG. On Android 9 and older the saved URI does not match
the MediaStore URI, so the viewer shows no saved settings there.

## Updating and uninstalling

- Install the new APK over the old one, provided both are signed with the same
  key and share the application id. Builds before `0.1.0-test.3` used a
  different application id, so uninstall that app once before installing this
  one. Release builds are signed with the repository's release key; a local
  debug build is not, so switching between them needs an uninstall.
- Uninstalling removes settings, API keys and model bundles. Generated images in
  `Pictures/ConfusionEngine` stay behind; delete them yourself.

## Troubleshooting

| Symptom | Cause | Fix |
| --- | --- | --- |
| `App not installed` / `INSTALL_FAILED_UPDATE_INCOMPATIBLE` | Different signing key | `adb uninstall dev.confusionengine.app`, then install |
| Play Protect warns about the APK | Sideloaded app outside the store | Choose "Install anyway"; the APK is built from this repository by GitHub Actions |
| Generate fails with "no runnable model" | Only a loose `.onnx` file was imported | Install a full bundle: `text_encoder/`, `unet/`, `vae_decoder/` |
| Generation is killed or the device restarts | Model too large for RAM | Use an int8 bundle, 512², batch 1 |
| Reference image is refused | Bundle has no `vae_encoder/` | Add the encoder graph, or use the A1111 engine |
| "Test connection" fails | Server started without `--api`, wrong IP, or a firewall | Check the flags, the address and the port |
| Output is noise | Exporter tensor mismatch | See "Verify the export" in [`MODELS.md`](MODELS.md) |
| Gallery shows no settings for an image | Android 9 or older URI mismatch | Known limit; regenerate from the Create screen instead |

For a build failure rather than an app failure, see [`BUILD.md`](BUILD.md).
