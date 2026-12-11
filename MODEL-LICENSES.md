# Licensing: app vs. model weights

These are two separate things, and mixing them up causes most of the confusion.

## 1. The app source code

Confusion Engine is **GPL-3.0-or-later**. See [`LICENSE`](LICENSE). That license is about
the source code: you may run, study, share and modify it, and forks must stay
open under the same terms.

**The GPL says nothing about what you may generate.** It has no acceptable-use
policy and does not forbid adult content.

## 2. The model weights

Weights are separate works with their own licenses. Confusion Engine never bundles
weights; the user installs an ONNX export or points the app at their own server.
The model license is between the user and the model author, and it controls
what the weights may be used for.

### Which licenses permit adult NSFW?

| Model family | License | Adult NSFW? |
| --- | --- | --- |
| SD 1.5 and most SD1.5 fine-tunes | CreativeML OpenRAIL-M | Yes, subject to the use restrictions below |
| SDXL and many SDXL fine-tunes | CreativeML OpenRAIL++-M | Yes, subject to the same style of restrictions |
| SD 3 / SD 3.5 | Stability AI Community License + AUP | No — the AUP prohibits sexually explicit output |
| FLUX.1 [dev] | FLUX.1 dev Non-Commercial License + usage policy | No — non-commercial licence, so unsuitable here regardless of content policy |
| FLUX.1 [schnell] | Apache-2.0 + usage policy | Code-friendly, but check the provider's current usage policy before assuming NSFW is allowed |
| Individual Civitai fine-tunes | Author's choice (often OpenRAIL, sometimes stricter) | **Check the model card every time** |

So the practical answer is: **use SD1.5-class OpenRAIL-M models for an
NSFW-capable build.** That is exactly what this app targets. Do not swap in SD3
or FLUX dev and assume the app license covers it.

Checked sources (2026-12-11):

- SD 1.5 model card and license tag: <https://huggingface.co/stable-diffusion-v1-5/stable-diffusion-v1-5>
  (license `creativeml-openrail-m`). The model card's Direct Use section says
  the model "is intended for research purposes only"; the license itself grants
  broader rights. Record that difference rather than treating the card as
  licence text.
- CreativeML OpenRAIL-M text: <https://huggingface.co/spaces/CompVis/stable-diffusion-license>
- SDXL base 1.0 model card: <https://huggingface.co/stabilityai/stable-diffusion-xl-base-1.0>
  (license `creativeml-openrail++-m`).
- SD 3.5 Large model card: <https://huggingface.co/stabilityai/stable-diffusion-3.5-large>
  (Stability AI Community License; free below USD 1M annual revenue).
- Stability AI Acceptable Use Policy: <https://stability.ai/use-policy>
- FLUX.1 [dev]: <https://huggingface.co/black-forest-labs/FLUX.1-dev>
  (Non-Commercial License). FLUX.1 [schnell]:
  <https://huggingface.co/black-forest-labs/FLUX.1-schnell> (Apache-2.0).

### What OpenRAIL-M actually requires

OpenRAIL-M is permissive about use, including commercial use, but it attaches
**use-based restrictions** that must be passed on to downstream users. In plain
terms, you may not use the model to:

- generate or distribute child sexual abuse material, or sexualise minors;
- create non-consensual sexual content or intimate imagery of real people;
- generate personal identifying information, harassment, or discriminatory
  content;
- break the law, or present generated output as verified fact.

Those restrictions line up with the app's own safety rules, so they are not an
obstacle to an adult app — they are the reason the app blocks minors and named
real people in prompts. These license terms are use obligations, not technical
output screening. Check the exact license for each model; do not assume every
checkpoint has the same restrictions. The app also permits fictional violence,
but model-specific terms may impose different limits. This guide does not
establish a universal "no excessive/gratuitous violence" clause.

Verified: Attachment A of the OpenRAIL-M text has no violence restriction. The
SD 1.5 model card lists "Representations of egregious violence and gore" under
misuse, but that is model-card guidance, not a licence term. Stability's
Acceptable Use Policy (which governs the SD3 family, not SD1.5) does prohibit
"extreme gore" and all sexually explicit content, including "content relating
to sexual intercourse, sexual acts, or sexual violence" — another reason SD3
does not fit this app.

If you host model downloads yourself, include the model's license text and the
use restrictions in the download flow. If users install weights themselves, the
model card they downloaded from is the governing notice.

### Fine-tunes can be stricter

A Civitai checkpoint may be built on OpenRAIL-M but add "no commercial use",
"no NSFW", or a custom license. The app's catalog records a `license` string per
entry and shows it before install. When you add a model, read its model card and
put the real terms there; do not copy "OpenRAIL-M" onto every row.

## 3. Distribution

- Google Play will not accept an app whose main purpose is explicit content.
- F-Droid's main repository may also decline adult apps; the reliable options
  are a self-hosted F-Droid repository (reproducible builds, your own metadata)
  or direct APK releases.
- Keep the app's GPL source available and ship the `LICENSE` file.
- Never bundle weights, LoRAs, or generated explicit images in the APK.

## 4. Output copyright

In the US, purely AI-generated images may not be copyrightable; human-authored
selection, arrangement and edits can be. This varies by country. It is a legal
question, not a license one, and it is outside what this file can settle.
