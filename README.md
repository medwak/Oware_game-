# Oware

Android version of Oware, the African two-row, 12-hole stone game (Abapa rules).

- Two players on one phone, or against the computer (Easy, Medium, Hard)
- Animated sowing with sound, undo, saved game, in-app rules
- Android 5.0+, works offline

## Build

On Ubuntu:

    sudo apt install default-jdk zip aapt apksigner zipalign dalvik-exchange android-sdk-platform-23
    ./build.sh

The APK is written to `build/Oware.apk`.

`build.sh` signs with `oware.keystore` and creates one if it is missing. The keystore is not
committed. Keep a private copy: Android only installs an update signed with the same key.

## Test

    mkdir -p build/test
    javac -d build/test src/com/isaac/oware/Engine.java src/com/isaac/oware/Ai.java test/EngineTest.java
    java -cp build/test EngineTest
