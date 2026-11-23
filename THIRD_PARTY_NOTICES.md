# Third-party notices

Honey (AiChat V2) is licensed under the Apache License 2.0 (see `LICENSE`).
It builds on the following open-source projects. Full license texts ship with
the corresponding artifacts and are available from each upstream project.

## Android runtime dependencies

| Component | License |
| --- | --- |
| AndroidX Core, Activity, Lifecycle, Navigation, Room, Browser, Biometric, Security Crypto | Apache-2.0 |
| Jetpack Compose (UI, Material 3, Material Icons) | Apache-2.0 |
| Kotlin standard library and kotlinx.coroutines / serialization | Apache-2.0 |
| OkHttp and okhttp-logging-interceptor | Apache-2.0 |
| Stripe Android SDK | Apache-2.0 |
| SQLCipher for Android (`net.zetetic:sqlcipher-android`) | BSD-style (Zetetic LLC) |
| Apache PDFBox / pdfbox-android (Tom Roush) | Apache-2.0 |
| web3j crypto | Apache-2.0 |
| Bouncy Castle (transitive, via web3j) | Bouncy Castle Licence (MIT-style) |
| Coil | Apache-2.0 |
| Lottie for Android | Apache-2.0 |

## Tools and assets

| Component | License / source |
| --- | --- |
| Hermes Gadget SDK (external project, not vendored) | MIT  -  Copyright (c) 2026 Hermes Gadget SDK contributors, <https://github.com/Adolanium/hermes-gadget-sdk> |
| Inter typeface (`app/src/main/res/font`) | SIL Open Font License 1.1  -  <https://github.com/rsms/inter> |
| Material Symbols / provider logo marks | Apache-2.0 (Material Icons); provider logos come from Lobe Icons (MIT, `app/src/main/assets/licenses/Lobe-Icons-MIT.txt`) and are trademarks of their owners, used only to identify the integration |
| Lottie animation files (`app/src/main/assets/*.lottie`) | Apache-2.0-compatible sample animations; see the file metadata/source before redistribution |
| Bee mascot artwork, app icons and `video.mp4` | Original project artwork |
| `bee_chat_sound.mp3` | Project asset; verify provenance before redistribution |

## Development-only dependencies

| Component | License |
| --- | --- |
| JUnit 4 | Eclipse Public License 1.0 |
| OkHttp MockWebServer | Apache-2.0 |
| kotlinx-coroutines-test | Apache-2.0 |
| Stripe Node.js SDK (`tools/stripe-test-server`) | MIT |
| Express (`tools/stripe-test-server`) | MIT |

If you redistribute the app, keep this file and the upstream license texts
available. Provider names and logos are trademarks of their respective owners;
this project is not affiliated with or endorsed by them.
