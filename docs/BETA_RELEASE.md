# Android beta release

The beta uses the native Android `:app` module, Java 11 source compatibility,
JDK 17, and the Gradle wrapper. It runs offline. The current beta version is
`0.1.0-beta.12`, version code `15`.

## Build and verify

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
.\gradlew.bat :app:bundleRelease :app:testReleaseUnitTest :app:lintRelease
```

The release bundle is `app/build/outputs/bundle/release/app-release.aab`.
Without upload credentials it is **unsigned**, for validation only. CI never
uses the debug key to sign a store bundle and does not publish to Play.

CI separately validates release compilation/tests/lint, bundletool structure,
offline audio/UI contents, 16 KB native-library compatibility, and Android GLES
mask rendering, confirm/AI playback, source action-menu touch routing, and Resources/Production/Technology budgeting and cancellation on an emulator. The regular debug and deterministic gameplay
checks also remain enabled.

## Generate the signed Play bundle in Android Studio

The release variant uses the registered Play application ID
`com.rashid.worlddomination2`. Debug builds use `com.example.worlddomination`
by default. Use `wd2ApplicationId` to change the debug app ID for QA.
Check the latest uploaded version code for this package in Play Console before
generating a bundle. Use a new code higher than the previous upload.

1. Place the full-epoch 200,000-decision Qwen3-0.6B Q8_0 export at
   `local-models/opponent.gguf` in the project root. Git ignores this directory.
   The build checks the file against `qwen_model_pack/model.properties` and
   adds it to the install-time asset pack. Once installed, inference works offline.
2. Choose **File > Sync Project with Gradle Files**. In the Gradle tool window,
   confirm that `qwen_model_pack` appears alongside `app`.
3. Choose **Build > Generate Signed App Bundle or APK**, select **Android App
   Bundle**, and choose `app`. Enter the existing Google Play upload keystore
   and key details in the signing dialog.
4. Choose the `release` build type and a destination folder, then select
   **Create**. Use the resulting `.aab` from the destination selected in the wizard.

`wd2QwenPlayModel` in the active Gradle User Home's `gradle.properties`, or a
command-line `-Pwd2QwenPlayModel=<absolute path>`, takes precedence over the
local file. Ordinary validation builds can omit the local file or pass
`-Pwd2UseLocalPlayModel=false`. The explicit debug and sideload model options
also take precedence over the local file. A signed release bundle requires
the install-time Play asset pack.

## Build a Play upload from the command line

Keep the following settings in user-level Gradle properties outside the
repository, or use the corresponding environment variables. Do not put
keystores, passwords, or signing configuration in project files or commits.

| Gradle property | Environment variable |
| --- | --- |
| `wd2UploadStoreFile` | `WD2_UPLOAD_STORE_FILE` |
| `wd2UploadStorePassword` | `WD2_UPLOAD_STORE_PASSWORD` |
| `wd2UploadKeyAlias` | `WD2_UPLOAD_KEY_ALIAS` |
| `wd2UploadKeyPassword` | `WD2_UPLOAD_KEY_PASSWORD` |

With all four settings configured and the verified local model in place, run:

```powershell
.\gradlew.bat --no-configuration-cache :app:preparePlayBeta
```

## Verify the signed Play bundle

Before uploading, use the official bundletool to validate the bundle and dump
the base and `qwen_model_pack` manifests. Use the path to the newly signed
bundle as the verifier's first argument:

```text
python scripts/verify_android_bundle.py app/build/outputs/bundle/release/app-release.aab --manifest manifest.xml --model-pack-manifest model-pack.xml --require-upload
```

This gate rejects an unsigned bundle, an incorrect Play application ID, a
debuggable manifest, missing current UI/audio, incorrect model delivery or
weights, and incompatible 64-bit native
libraries. Signature authenticity should also be checked with JDK `jarsigner`.
Increase the version code for each subsequent Play upload.

## Beta scope

The beta includes source flag colors, faith poles and 24 Hz cloth animation,
conquest ownership updates, empty flags for unused islands, and a clean original
terrain layer with native cities instead of fixed buildings underneath them.
Terrain uses each original nation's selected faith, retains that style after
conquest, and shows the default island ground for unused slots. Only selected terrain tiles
are cached on the GPU. Existing enhanced map and font assets remain preserved.
This candidate adds original enemy-removal artwork, equipment eligibility switch
states, source action instructions, queued city action markers, and building-frame touch
bounds so city roofs select alongside their bases. Its JUnit
checks share the executed full-suite reports while validating each named filter
and the complete report inventory.
It also includes the sharper Resources, Technology and bounded Mass Media screens, source Technology color transforms and clipped HUD compositing, original Production/Technology warning dialogs that retain selected budgets, larger
information rows with the INFO PANEL heading removed, original action-slot
animation, fixed first/second action slots and the original empty-slot Skip dialog, animated confirm closure and original AI action announcements, source diplomacy/propaganda/defense/prepared/direct-attack menus, corrected enemy portraits, custom launcher icon, and recovered
gameplay rules. It is a work-in-progress port, not a claim of complete Flash
parity. AI scoring and resolved-turn tests compare seeded Python reference sessions of up to 40 turns, including a terminal defeat. This verifies those scenarios; it does not establish exhaustive AI parity.

Broader visual/animation/audio comparisons, long play sessions,
additional physical devices, and lifecycle recovery remain part of testing.

For an internal or closed Play test, complete the Play Console listing,
content-rating, audience, data-safety, app-access, and any account-specific
testing requirements. Confirm distribution rights to the original game content
before store publication. This project is an unofficial port; see the main
README's attribution and status.
