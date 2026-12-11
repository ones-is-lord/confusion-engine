# Confusion Engine roadmap

This list is ordered by dependency and release risk. Check an item off only
after its acceptance criteria are met; update this file when work is completed
or a decision changes. See `AGENTS.md` for the project map and working
conventions.

## P0 — Establish a trustworthy baseline

- [x] Add the Gradle 8.7 wrapper and pin its distribution checksum.
- [x] Add GitHub Actions for wrapper validation, JVM unit tests, and debug APK
  assembly.
- [x] Get the first successful CI run. Fix build/test failures and record any
  environment-specific requirements in `README.md`.
  - **Done when:** `:app:testDebugUnitTest` and `:app:assembleDebug` both pass
    in CI.
  - CI run 48739477235 (push) and 48739482369 (pull request) both pass at
    `ffd6c1f`: every step green, 17 unit tests, debug APK built.
  - Compile errors fixed in `PromptGuard.kt`, `RainbowSpiral.kt`,
    `SideToolbar.kt`, and `ConfusionEngineScreen.kt`. The earlier `action_required`
    runs came from an actor without repository access; pushing from an
    account with access starts the workflow normally.
- [ ] Smoke-test the app on an emulator or device using the mock engine.
  Follow [`docs/DEVICE_SMOKE_TEST.md`](docs/DEVICE_SMOKE_TEST.md).
  - **Done when:** app opens, prompt guard rejects covered prohibited prompts,
    a mock image is generated, and save/settings/model import flows do not
    crash.
  - Not possible in a container without `/dev/kvm`; needs real hardware or a
    KVM-capable host.

## P1 — Keep policy and model terms aligned

- [x] Verify the exact license and use restrictions for each model users can
  install or configure. Record the source text; do not assume one model's
  terms apply to another.
  - Documented for SD 1.5 (OpenRAIL-M), SDXL (OpenRAIL++-M), SD 3.5 (Community
    License + AUP), and FLUX.1 dev/schnell, with source links in
    `MODEL-LICENSES.md`. Catalog entries are still placeholders; verify each
    real entry's model card when its download URL is filled in.
- [x] Confirm whether the selected model's license actually contains the
  remembered restriction on excessive/gratuitous violence. The current
  `MODEL-LICENSES.md` does not establish that as a general term.
  - Confirmed absent from OpenRAIL-M Attachment A. The SD 1.5 model card lists
    "egregious violence and gore" under misuse, but that is not a licence term.
- [ ] Keep prompt-side checks aligned with the documented blacklist. Adult
  NSFW content and fictional violence are allowed by the app policy, subject
  to the selected model's own terms.
- [ ] Keep disclosures accurate: licenses create use obligations but do not
  inspect or technically block generated output. The prompt guard is
  best-effort and reference images are not inspected.

## P2 — Optional output-classifier research

- [ ] Revisit targeted output checks only if product requirements or available
  models change. Do not treat this as a distribution blocker under the current
  policy.
- [ ] If revisited, assess blacklisted-subject coverage on stylized art,
  licensing, runtime cost, and false positives on permitted adult content and
  fictional violence. Generic NSFW/violence scores are not suitable hard
  blocks.
  See [`docs/OUTPUT_SAFETY_RESEARCH.md`](docs/OUTPUT_SAFETY_RESEARCH.md) for
  the initial candidate review.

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

## P0 — Publish installable builds

- [x] Add a release workflow that builds an installable APK and publishes it as
  a GitHub pre-release on a `v*` tag or manual dispatch.
  - **Done when:** the release page has an APK that installs on a device.
  - Workflow: `.github/workflows/release.yml`. Signed with the debug key until
    signing secrets are added, so installs work but a later key change forces
    an uninstall.
- [ ] Add a stable release keystore and the four signing secrets.
- [ ] Set `versionCode`/`versionName` from the tag so updates install cleanly.

## P1 — Complete the core product experience

- [x] Add the Create / Gallery / Explore / Settings navigation called for by
  the design direction.
  - Bottom navigation has the four destinations; Models moved behind
    Settings → Manage models, with a back arrow.
- [ ] Build Gallery: grid, full-screen view, favorites/collections, and
  save/share/delete/regenerate actions with generation settings visible.
  - Done: 3-column grid from MediaStore `Pictures/ConfusionEngine`, full-screen
    viewer, share, delete, and regenerate. Prompts/seed/steps/CFG/style/size
    are read from the sidecar index (`filesDir/generation_index.tsv`) and shown
    in the viewer.
  - Not done: favorites/collections.
  - Limitation: on API 26–28 the saved URI is a FileProvider URI, so the
    sidecar lookup misses and those images show no settings and cannot
    regenerate. API 29+ matches MediaStore URIs.
- [ ] Build Explore: featured styles, example prompts, templates, and art
  categories.
  - Done: style cards with "Use", six prompt starters, and a category list
    (categories are labelled as prompt hints, not filters).
- [x] Add skippable setup for the app workflow.
  - Three-page wizard on first launch (welcome, hardware scan, engine choice),
    stored in `AppSettings.onboardingDone`, replayable from Settings.
- [x] Add the supplied brand assets (Onix mascot, wordmark, pixel question
  mark, swirl) and wire them into the launcher, onboarding, loading, empty, and
  error states. Anime girl art is Confusion Studio property and is excluded.
  - Adaptive launcher icon, eight expression crops, wordmark, question mark,
    and four vector nav glyphs; mapping in `docs/ASSET_INTEGRATION.md`.
- [x] Add mascot states and generation/completion/error micro-interactions.
  Keep motion optional/respectful of reduced-motion settings.
  - Onix moods are state-driven and static; the swirl is Compose Canvas with a
    static fallback when `ANIMATOR_DURATION_SCALE` is 0.
  - **Done when:** navigation and core Gallery/Explore flows work, onboarding
    can be skipped, and empty/loading/error states and supplied assets match
    the documented visual system.
  - Verified by build, unit tests, and resource inspection. On-device visual
    check still belongs to the P0 smoke test below.

## P1 — Distribution

- [x] Publish a sideloadable pre-release APK from CI.
  - `Release` workflow builds `assembleRelease` on a `v*` tag and attaches
    `confusion-engine-<version>-arm64.apk`. `v0.1.0-test.2` is the current
    build; bump `versionCode` for every release or Android refuses the update.
- [x] Split the documentation into a short README hub plus task pages
  (`docs/INSTALL.md`, `MODELS.md`, `BUILD.md`, `SAFETY.md`).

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
- Generated images are not scanned by the app. Its prompt guard is best-effort;
  selected model terms remain separate use obligations.
- Brand artwork is integrated from the supplied packet; no custom display font
  has been supplied, so the wordmark is an image and the UI uses the platform
  type scale.
- The application package retains the historical ConfusionEngine name.
- Never commit model weights, secrets, or generated images. Check
  `MODEL-LICENSES.md` for model-specific requirements.

## Model availability

- [x] Multi-file catalog downloads with per-file SHA-256.
- [x] fp16 / int32 graph support in the ONNX engine.
- [x] Per-model sampler defaults (steps, CFG) applied on selection.
- [x] Tiny-SD 0.5B fp16 wired as the first real download.
- [ ] Pre-flight graph validation (opset, dtypes, embedding width) before "ready".
- [ ] Resumable downloads, cancel button, free-space check.
- [ ] Memory guard around session creation.
- [ ] Device test: time, peak RSS, thermals on a real phone.
- [ ] Second bundle: SD-Turbo for 8 GB devices.
