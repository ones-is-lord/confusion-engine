# Android device smoke test

Use this checklist after `:app:assembleDebug` passes. It checks basic app
behavior on real Android hardware; it does not replace unit tests or ONNX
validation. Generated images are not scanned by the app.

## Test setup

- [ ] Record device model, Android version, ABI, and app version.
- [ ] Install the debug APK built from the current commit.
- [ ] Start without model weights and select the mock engine, unless a test
  below explicitly needs a configured engine.
- [ ] Use synthetic/reference test images only. Do not use images of real
  people or minors, and do not enter real API keys into a test build.

## App and Create flow

- [ ] App launches and the Create screen renders without a crash.
- [ ] Style, aspect-ratio, steps, guidance, and batch controls respond; the
  sidebar hide/show control works.
- [ ] Quick actions open and each available action completes or reports a
  clear error.
- [ ] Existing prompt-guard test cases still behave as expected: allowed cases
  can proceed and blocked cases are rejected with an explanation.
- [ ] Mock generation starts, shows progress, hides prompt/settings controls
  while running, then restores them and displays the result.
- [ ] Reference-image selection works with a synthetic image. Incompatible
  engine/reference combinations and a missing local VAE encoder show clear
  explanations rather than silently generating a different result.
- [ ] Saving a result succeeds when enabled; the file appears in
  `Pictures/ConfusionEngine`. Disabling auto-save prevents the automatic save.

## Models, settings, and errors

- [ ] Model file and folder import launch the Android picker and handle cancel
  and invalid/incomplete bundles without a crash.
- [ ] Settings survive an app restart where expected. Use dummy endpoint/key
  values only.
- [ ] If a remote engine is available, test one successful request and one
  controlled failure; both transport errors and API error responses are shown
  clearly. Do not send private prompts or images to an untrusted endpoint.

## Record results

For each item, record pass/fail, a short note, and the device/OS details above.
Attach logs only after removing prompts, API keys, personal paths, and other
private data. File app defects as focused issues with reproduction steps.
