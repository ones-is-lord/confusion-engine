# Output safety: initial classifier review

## Product requirement

Confusion Engine intentionally supports adult NSFW content and fictional
violence. Do not use a generic NSFW or violence score to reject images: those
labels do not match the app's blacklist and would block allowed use. Current
prompt-side checks focus on minors/child-coded subjects and real-person
references; reference images are not inspected. See `README.md` and the
blocklists under `app/src/main/assets/safety/` for the current behavior.

The review below is optional research, not a classifier selection, release
blocker, or claim that outputs are scanned or guaranteed safe. Model terms can
impose additional restrictions; check the specific model license as described
in `MODEL-LICENSES.md`.

## Candidates checked

| Candidate | What the source documents | Fit for this app |
| --- | --- | --- |
| [Yahoo OpenNSFW](https://github.com/yahoo/open_nsfw) | Archived Caffe classifier that scores pornographic images. Its README explicitly says it does not address sketches/cartoons or graphic violence, and warns that results are use-case-dependent with no accuracy guarantee. Repository code is BSD-2-Clause; confirm separate terms for model weights before use. | Not a blocking candidate: it scores adult content that the app permits and is explicitly not aimed at stylized artwork. It does not identify age or real-person identity. |
| [NudeNet](https://github.com/notAI-tech/NudeNet) | Object detector with ONNX model artifacts (320n, about 12 MB; 640m, about 104 MB) and classes for exposed/covered body regions and faces. The repository license is AGPL-3.0; the downloaded weight artifacts do not have a clearly separate license in the release metadata. | ONNX makes Android inference technically plausible, but its classes detect nudity/body parts, not age or real-person identity. It would conflict with allowed adult nudity, so do not use its score as a rejection gate. Resolve code/weight licensing before any integration. |

Sources: [OpenNSFW README and license](https://github.com/yahoo/open_nsfw),
[NudeNet README](https://github.com/notAI-tech/NudeNet),
[NudeNet weight release](https://github.com/notAI-tech/NudeNet/releases/tag/v3.4-weights),
and [NudeNet repository license](https://github.com/notAI-tech/NudeNet/blob/v3/LICENSE).

## Recommendation and open questions

- Do not integrate either candidate as a generic "unsafe image" gate.
- No suitable, validated on-device detector for the app's blacklisted subjects
  was established in this initial review. In particular, do not claim reliable
  age/childlike or real-person detection based on a nudity classifier.
- Before implementation, define the output policy precisely, including the
  allowed own-adult-reference-image case, and review how it relates to
  real-person restrictions.
- Evaluate any proposed classifier on appropriately licensed, representative
  stylized and non-stylized data. Measure false positives on allowed adult
  content and fictional violence as well as misses on the prohibited classes.
- No output classifier is required under the current product decision. Do not
  claim that the app technically enforces license terms on generated images.
- If requirements change, evaluate targeted approaches against the current
  blacklist and permitted adult/fictional-violence use before considering
  integration. Respect each selected image model's separate license and use
  policy.
