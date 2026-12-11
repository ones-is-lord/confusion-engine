# Safety design

Two independent concerns, both required. The app's policy allows adult NSFW
content and fictional violence; minors and real people are hard-blocked at the
prompt layer.

## 1. Prompt-side guard

`safety/PromptGuard.kt` with the lists in `app/src/main/assets/safety/*.json`
checks **all three prompt tiers**, then re-checks their concatenation so a
violation split across tiers cannot slip through. It rejects:

- minor references: direct terms, leetspeak, numeric ages under 18, spelled-out
  ages;
- named real people: `photo of a person` phrasing plus a celebrity blocklist.

In adult mode it appends child-exclusion negatives to every generation. The
optional LLM compiler's output is re-checked by the same guard.

## 2. Generated images are not scanned

The product permits adult NSFW content and fictional violence. The intended
guardrails are prompt-side checks plus the selected model's licence and use
restrictions. Those terms are obligations on the user, not runtime enforcement.

A generic NSFW or violence classifier must not be used as a blocking gate here:
it would reject the content the app exists to make. The initial classifier
review is in [`OUTPUT_SAFETY_RESEARCH.md`](OUTPUT_SAFETY_RESEARCH.md).

## Known limits, stated plainly

- The blocklist is **English-only**. Add your locales or it is a speed bump for
  non-English prompts.
- The locked illustration style makes age inferred rather than photographic, but
  a prompt can still drift in age presentation. Adult-mode negatives are a
  prompt-side measure only; they do not verify the generated image.
- Celebrity lists are incomplete. Extend `real_people.json`.
- `PromptGuard` is unit-tested for obvious cases only.
- A remote A1111 server or cloud provider may apply its own policy and reject or
  alter prompts.
- Reference images are not inspected. Use your own adult photo or a fictional
  character, never a minor or another real person.

## Licensing and distribution

- **App code: GPL-3.0-or-later** (see [`../LICENSE`](../LICENSE)). The licence
  does not restrict what users generate.
- **Weights are separate.** SD1.5 and most SD1.5 fine-tunes are CreativeML
  OpenRAIL-M: adult content is permitted, with use restrictions (no minors, no
  non-consensual imagery, no real-person PII). SD3 and FLUX.1 dev do not fit an
  NSFW-capable app. Read [`../MODEL-LICENSES.md`](../MODEL-LICENSES.md).
- Google Play will not accept this app. F-Droid's main repository may also
  decline adult apps; self-host an F-Droid repo or ship APKs directly.
- Never bundle weights, LoRAs, or explicit images in the APK.
