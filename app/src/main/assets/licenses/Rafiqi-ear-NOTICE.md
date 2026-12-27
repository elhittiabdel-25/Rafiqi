# Notices for Rafiqi's second listening model

`assets/engine/ear.onnx` was trained for Rafiqi on 27 December 2026. It starts from, and learned from, the work of others:

- [`tarteel-ai/whisper-base-ar-quran`](https://huggingface.co/tarteel-ai/whisper-base-ar-quran) by Tarteel, Apache License 2.0, itself made from OpenAI's Whisper: the encoder's starting weights. Changed: the decoder was removed, a new output layer added, all weights trained further, then stored in 8 bits.
- [`uabbas79/quran-phoneme-w2v-bert`](https://huggingface.co/uabbas79/quran-phoneme-w2v-bert), MIT License: the larger model that wrote down the sounds of the training recordings.

Recordings it learned from (none of them is in the app):

- [`RetaSy/quranic_audio_dataset`](https://huggingface.co/datasets/RetaSy/quranic_audio_dataset), CC BY 4.0
- [`fawazahmed0/quran-audio`](https://huggingface.co/datasets/fawazahmed0/quran-audio), CC0 1.0
- [`sobolev210/quran-recitation-errors`](https://huggingface.co/datasets/sobolev210/quran-recitation-errors), MIT License
- [`nurlingo/quran-recitation-detect-split`](https://huggingface.co/datasets/nurlingo/quran-recitation-detect-split), CC BY 4.0
- Mozilla Common Voice, Arabic, CC0 1.0

Apache License 2.0: https://www.apache.org/licenses/LICENSE-2.0
