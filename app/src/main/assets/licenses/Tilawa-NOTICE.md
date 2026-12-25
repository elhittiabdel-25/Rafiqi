# Notices for the listening engine

From Tilawa's NOTICE.md (https://github.com/yazinsai/tilawa, 24 December 2026): the parts about version 2.x, which Rafiqi uses
(engine 2.5.1, model `tilawa-v3-full-c16-l256-int8@1`, reference `ref-v3.json`). Rafiqi's own changes to the engine's script are
listed at the top of `assets/tilawa/tilawa-embedded.js`.

## `@tilawa/core` 1.x and 2.x (historical / retired)

The notices below are retained verbatim for historical releases (`1.x` and `2.x`), which are no longer shipped in `@tilawa/core` 3.0+.

The engine (`packages/tilawa-core/src/engine/`, `packages/tilawa-core/src/runtime/`) is copied from the research engine in this repository (`packages/core/`, `packages/sdk/`) at a pinned commit, unmodified apart from import paths, and released here under this repository's MIT licence. `packages/tilawa-core/src/engine/SOURCE.json` records the source commit and file hashes.

### Design credit: Quran Lab (applicable to 2.x only)

In `@tilawa/core` 2.x, the 38-symbol phoneme alphabet (`tilawa-atomic-v3`), the output-head layout of the v2 and v3 models, and the two-score confirmation rule in `packages/core/src/gating.ts` were informed by the public description in Quran Lab's TajweedFormer V4 model card. No Quran Lab code, weights, audio, labels or model outputs were used to train the v2, v3 or v5 models; their training data is listed below and in the [model card](docs/model-card.md). All three items were removed in `@tilawa/core` 3.0.0.

### Tilawa v5 (2.5.x)

The [MIT licence](LICENSE) covers Tilawa’s weights for the v5 word verifier (`tilawa-v5-word-microscope-int8@1`) and both v3 trackers (`tilawa-v3-full-c16-l256-int8@1` and `tilawa-v3-lite-c16-l256-int8@1`). Include the copyright and permission notice when redistributing these weights. Third-party data and reference assets retain their own terms. See the [model card](docs/model-card.md) for source credits.

### The v2 models (retired)

The v2 models were retired on 20 December 2026 and are no longer distributed.

The v2 listener models (`tilawa-v2-full-c16-l128-int8`, `tilawa-v2-lite-c16-l128-int8`) are trained on the sources below. Their attribution terms apply to redistributions of the models. The weights are released under **CC BY 4.0** (see `docs/model-card.md`). Their reference, `assets/ref-v3.json`, is phonemized from the Tanzil text with quran-transcript (both credited below).

- **tlog** (`tarteel-ai/tlog`), by Tarteel, licensed **CC-BY-4.0**.
- `Salama1429/tarteel-ai-everyayah-Quran`, `azizbekphd/ikhlas_recitations`, `obadx/muaalem-annotated-v3`, `obadx/qdat` and `sobolev210/quran-recitation-errors`, licensed **MIT**.
- `fawazahmed0/quran-audio`, licensed **CC0-1.0**.
- `rabah2026/Quran-Ayah-Corpus` and `zaibihassan/Quranic-Recitation-Data`, licensed **Apache-2.0**.
- Consented contributor recordings from tilawa.dev (`help/v1`, `field-dev-v2`), not redistributed.

### The 1.0 models (`models: "v1"` in 2.x)

The 1.0 listener models (`spliced-clean`, `spliced-clean-lite`) and their reference data are built from the works below. Their attribution terms apply to redistributions of the models and assets. The `spliced-clean` and `spliced-clean-lite` weights themselves are released under **CC BY 4.0** (see `docs/model-card.md`).

- **tlog** (`tarteel-ai/tlog`), by Tarteel, licensed **CC-BY**: training and evaluation audio. The test clip `packages/tilawa-core/test/fixtures/tlog-clean-00010-630.wav` (not shipped in the package) comes from tlog.
- **Quranic Universal Ayahs** and the **QUD alignment benchmark** (`QUD-Technologies/quranic-universal-ayahs`), by QUD Technologies, licensed **CC-BY**: training and evaluation audio and alignments.
- **muaalem** (`obadx/muaalem-model-v3_2` at revision `01a1ef9f`, run with the `quran-muaalem` 0.2.2 package), both licensed **MIT**: the teacher the listener is distilled from, and its phoneme inventory (`muaalem-v3_2-phonemes`). Later releases of the `quran-muaalem` package (0.3.0 on) are under the Quran Muaalem License (QML) 1.0; the 1.0 models were built before that change, from the MIT versions named here.
- **quran-transcript** (`obadx/quran-transcript`, 0.6.4), licensed **MIT**: the phonemization behind `assets/ref-v3.json`, `assets/ref-v2.json` and `assets/phrases-v1.json`.
- **k2-fsa icefall** (`k2-fsa/icefall`), licensed **Apache-2.0**: the streaming Zipformer architecture, training recipe and ONNX export. The full tier is initialised from icefall's LibriSpeech streaming Zipformer.
- **Tanzil** (tanzil.net): the Uthmani Quran text the reference is derived from. Tanzil's terms ask that the text be reproduced verbatim, with Tanzil credited as its source and a link to tanzil.net.
- **ONNX Runtime** (`microsoft/onnxruntime`, MIT): inference. It is a peer dependency, installed by the app.
