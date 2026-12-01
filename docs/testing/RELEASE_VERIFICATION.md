# Release verification

Before publishing an APK:

1. Run manager unit tests.
2. Assemble the requested variant.
3. Confirm an APK exists at the expected output path.
4. Verify its signature with the Android SDK `apksigner`.
5. Upload the APK and build log as immutable workflow artifacts.
6. Publish only after all required build steps pass.

Pull-request builds assemble debug only and do not receive release signing secrets. Release builds require all four signing inputs; missing credentials or an invalid keystore fail the release rather than silently producing a debug-signed production artifact. Debug builds use the independent Android debug signing config.

Release workflows verify every APK with `apksigner` and the generated AAB with `jarsigner` before uploading artifacts or publishing. The decoded keystore is stored under the runner temporary directory and removed after the build.
