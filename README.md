# PLUM Media Extractor

Native Android app (Kotlin + Jetpack Compose), black-and-white PLUM identity.

## Features
- Detects the MovieBox package `com.community.oneroom` if installed.
- Accepts videos through Android Share (`ACTION_SEND`) and Open (`ACTION_VIEW`) intents.
- Lets the user select accessible video files through Android's Storage Access Framework.
- Lets the user choose a destination folder and copy selected accessible videos there.

## Important limitation
Android prevents ordinary apps from reading another app's private storage. MovieBox downloads must be exposed through Share/Export/transfer or selected through Android's document picker. This app does not bypass DRM, encryption, or access controls.

## Build
GitHub Actions builds the debug APK on every push. Download the `plum-media-extractor-debug` artifact from the workflow run.
