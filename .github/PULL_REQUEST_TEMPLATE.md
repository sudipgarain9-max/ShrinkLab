## Summary

<!-- Briefly describe what this pull request changes and why. -->

## Type of Change

- [ ] Bug fix
- [ ] New feature
- [ ] Security or performance hardening
- [ ] Documentation or CI update

## Verification Checklist

- [ ] `./gradlew :app:assembleDebug` succeeds
- [ ] `./gradlew :app:lintDebug` reports 0 errors
- [ ] `./gradlew :app:testDebugUnitTest` passes
- [ ] If native code (`app/src/main/cpp` or `native/oxipng_jni`) changed, all 3 ABIs (`arm64-v8a`, `armeabi-v7a`, `x86_64`) were rebuilt, stripped, and verified for 16 KB ELF alignment
- [ ] No private screenshots, crash logs, keystores, `.env` secrets, or prebuilt APKs/AABs are included
