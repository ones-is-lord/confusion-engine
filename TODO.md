# Confusion Engine roadmap

This list is ordered by dependency and release risk. Check an item off only
after its acceptance criteria are met; update this file when work is completed
or a decision changes. See `AGENTS.md` for the project map and working
conventions.

## P0 — Establish a trustworthy baseline

- [x] Add the Gradle 8.7 wrapper and pin its distribution checksum.
- [x] Add GitHub Actions for wrapper validation, JVM unit tests, and debug APK
  assembly.
- [ ] Get the first successful CI run. Fix build/test failures and record any
  environment-specific requirements in `README.md`.
  - **Done when:** `:app:testDebugUnitTest` and `:app:assembleDebug` both pass
    in CI.
- [ ] Smoke-test the app on an emulator or device using the mock engine.
  Follow [`docs/DEVICE_SMOKE_TEST.md`](docs/DEVICE_SMOKE_TEST.md).
  - **Done when:** app opens, prompt guard rejects covered prohibited prompts,
    a mock image is generated, and save/settings/model import flows do not
    crash.

## P0 — Release blocker: blacklisted-subject output checks

- [ ] Document the exact output policy before selecting a classifier. Adult
  NSFW content and fictional violence are allowed; current prompt-side
  restrictions cover minors/child-coded subjects and blacklisted real-person
  references. Clarify how the allowed "own adult photo" reference-image case
  interacts with any output checks.
- [ ] Research targeted output checks for the prohibited subjects, including
  their accuracy on anime/manga art, Android runtime cost, and separate code
  and model-weight licenses. A generic NSFW or violence score is not a suitable
  hard-block signal because those content types are intentionally allowed.
  See [`docs/OUTPUT_SAFETY_RESEARCH.md`](docs/OUTPUT_SAFETY_RESEARCH.md) for the
  initial candidate review.
- [ ] Choose the enforcement boundary and error behavior for local and remote
  engines. Do not silently skip a required check or claim a category is
  reliably blocked without validation.
- [ ] Add tests showing that allowed adult/fictional-violence categories are
  not blanket-blocked, prohibited categories follow the chosen policy, and
  classifier errors are explicit.
- [ ] Document selected model versions, evaluation limits, and user-facing
  behavior in `README.md`.
  - **Done when:** checks target only the agreed blacklisted subject matter,
    allowed content remains supported, and behavior is tested before
    distribution. If reliable output checks are unavailable, keep the release
    blocker visible rather than overstating protection.

## P1 — Verify on-device generation

- [ ] Obtain a known-good SD 1.5 ONNX export and CLIP tokenizer whose licenses
  permit the intended testing; keep model weights out of the repository.
- [ ] Verify tokenizer inputs, ONNX graph names/shapes/dtypes, and a complete
  text-to-image run on a supported arm64 Android device.
- [ ] Resolve fp16 tensor input handling if the selected export requires it, or
  document the supported dtype constraints and report an actionable error for
  unsupported graphs.
- [ ] Verify img2img with an export containing `vae_encoder`; test missing
  encoder and unsupported-engine cases for clear errors.
  - **Done when:** a documented model bundle can generate and save a result on
    device, with repeatable setup steps and tests or recorded device checks.

## P1 — Complete the core product experience

- [ ] Add the Create / Gallery / Explore / Settings navigation called for by
  the design direction.
- [ ] Build Gallery: grid, full-screen view, favorites/collections, and
  save/share/delete/regenerate actions with generation settings visible.
- [ ] Build Explore: featured styles, example prompts, templates, and art
  categories.
- [ ] Add skippable onboarding for the app workflow.
- [ ] Add licensed brand assets (rainbow question mark, black cat, anime girl,
  display/body fonts) and wire them into launcher, header, loading, onboarding,
  empty, and error states.
- [ ] Add mascot states and generation/completion/error micro-interactions.
  Keep motion optional/respectful of reduced-motion settings.
  - **Done when:** navigation and core Gallery/Explore flows work, onboarding
    can be skipped, and empty/loading/error states and supplied assets match
    the documented visual system.

## P2 — Follow-on generation capabilities

- [ ] Decide the local LoRA format and workflow (desktop merge or a supported
  fused format) before implementing runtime support.
- [ ] Add inpainting for panel edits with tests for mask/image handling.
- [ ] Benchmark ONNX Runtime against an ncnn or MNN Vulkan backend on the same
  supported devices before choosing a replacement or adding a second backend.

## P2 — Safety and maintainability

- [ ] Localize the prompt blocklists and add tests for each supported locale.
- [ ] Expand prompt-guard tests beyond obvious cases, including cross-tier
  combinations and LLM-compiled prompts.
- [ ] Revisit `real_people.json` coverage and document that it is incomplete;
  do not present the list as exhaustive.

## Current constraints

- The ONNX pipeline, CLIP tokenizer, and local img2img path need verification
  against real model assets.
- Output-side checks for blacklisted subjects are missing and block
  distribution; adult NSFW and fictional violence remain allowed.
- Brand artwork and custom font files have not been supplied.
- The application package retains the historical InkForge name.
- Never commit model weights, secrets, or generated images. Check
  `MODEL-LICENSES.md` for model-specific requirements.
