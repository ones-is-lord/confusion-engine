# Conversation summary — Confusion Engine

## Objective
Build a native (Kotlin + Compose), FOSS Android app for on-device AI illustration
generation (img2img reference support, BYOK remote engines, model/LoRA management,
three-tier prompts, prompt-side safety). Explicit/graphic adult output is allowed;
only minors and real people are hard-blocked.

## What happened in this session
The user asked for a UI pass "using the visuals as assets" and pasted the full
Confusion Engine design directive (underground manga + neon rainbow cyberpunk;
official palette; question-mark logo; black cat mascot; anime girl; tagline
"GENERATE. EXPLORE. GET LOST.").

No image files were accessible, so the rainbow palette from the spec was used as
the visual language. Implemented:

- Renamed app to "Confusion Engine" (strings.xml, TopAppBar, README, MODEL-LICENSES.md).
- Design tokens in `ui/Theme.kt` (Void Black #080808, Ink Black #111111, Graphite #1B1B1F, Charcoal #29292F, text #F5F1EB/#A5A0A0, neon accents magenta #FF00A8, orange #FF6500, yellow #F5FF00, green #39FF14, cyan #00E5FF, violet #9D00FF).
- New `ui/RainbowSpiral.kt` (spinning rainbow spiral, used during generation).
- New `ui/SideToolbar.kt`: left toolbar with style tiles, size tiles, Steps / Guidance / batch sliders; « toggle hides it.
- `InkForgeScreen.kt`: Row(sidebar, main Column); swipe-down popup (Rescan device / Load example / Refresh catalog); prompt/settings hidden while generating (`if (!state.isGenerating)`); generation-state copy ("WHAT'S BREWING IN THAT BRAIN?" / "THE ENGINE IS THINKING…"); generate button label "GENERATE!".
- `ModelsPane.kt`: "Add files" opens a dialog with Import file / Import folder.
- `Components.kt`: selected Tile uses ACCENT_GREEN fill + ACCENT_MAGENTA border.
- `RemoteSdEngine.kt`: HTTP-200 `{"error": …}` bodies surfaced (e.g. 'Cannot read "22821.png" (this model does not support image input)').
- Reference/engine mismatch notice added in GeneratePane.
- README: new "UI (current pass)" section; brand copy documented.

## Files created/modified
- `/root/projects/InkForge/TODO.md` — todo list + full write-up (scope, done, direction, plan, needs).
- `/root/projects/ConversationSummary.md` — this file.
- Modified: `app/src/main/res/values/strings.xml`, `ui/Theme.kt`, `ui/Components.kt`, `ui/InkForgeScreen.kt`, `ui/ModelsPane.kt`, `engine/RemoteSdEngine.kt`, `README.md`, `MODEL-LICENSES.md`.
- New: `ui/SideToolbar.kt`, `ui/RainbowSpiral.kt`.

## Remaining (see TODO.md)
First build (JDK 17 + SDK 34), brand image assets (question mark, black cat, anime girl), fonts, bottom nav (Create/Gallery/Explore/Settings), Gallery, Explore, onboarding, mascot states/micro-interactions, output-side NSFW/minor classifier (mandatory), real SD1.5 ONNX export + CLIP tokenizer, fp16-IO fix or documentation, blocklist localization, local LoRA, inpainting, ncnn/MNN backend.

## Static validation status
Brace/paren/bracket balance OK on all Kotlin files; JSON assets valid; no TODO/FIXME in source.
