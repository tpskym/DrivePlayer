#!/bin/bash
set -eu
cd "$(dirname "$0")"
sdk=${ANDROID_HOME:-$HOME/Library/Android/sdk}
b=$sdk/build-tools/35.0.0
jar=$sdk/platforms/android-35/android.jar
mkdir -p out/classes
"$b/aapt2" compile --dir res -o out/res.zip
"$b/aapt2" link -A assets -I "$jar" --manifest AndroidManifest.xml -o out/base.apk out/res.zip
javac -encoding UTF-8 --release 8 -cp "$jar" -d out/classes Player.java ControlSize.java WakePolicy.java HomeReturn.java FolderOrder.java Gestures.java Library.java FolderTree.java Playback.java InstallPrompt.java Update.java
"$b/d8" --min-api 28 --lib "$jar" --output out out/classes/local/drive/player/*.class
(cd out && zip -q base.apk classes.dex)
"$b/zipalign" -f 4 out/base.apk out/aligned.apk
"$b/apksigner" sign --min-sdk-version 23 --v1-signing-enabled true --v2-signing-enabled true --v3-signing-enabled true --ks ~/.android/debug.keystore --ks-key-alias androiddebugkey --ks-pass pass:android --out DrivePlayer.apk out/aligned.apk
"$b/apksigner" verify --verbose DrivePlayer.apk
ls -lh DrivePlayer.apk
