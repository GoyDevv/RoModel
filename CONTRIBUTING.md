# Contributing to RoModel
# FrostLiteRblx And Bludos - Head Devs

Thank you for your interest in improving **RoModel**!  
Before opening an issue or submitting a Pull Request (PR), read these rules carefully. **Low-effort, off-topic, unverified, or rule-breaking PRs will be closed immediately.**

---

## 1. License & Contributor Agreement

RoModel is governed by the **[RoModel Source-Available, Contribution-Only License](LICENSE)** (`All Rights Reserved`).

- **Forks are for upstream PRs only.** You may not redistribute, rebrand, sell, or publish closed-source or standalone builds of RoModel.
- **No ads or monetized links.** You may not add any ad SDKs, trackers, or paywalls, and you may not gate RoModel links/APKs behind ad-supported redirect/locker links (e.g., Linkvertise, LootLabs, AdFly, etc.).
- **Contribution Grant:** By submitting a Pull Request, you confirm the code is your original work and grant **LogosForge Studios (GoyDevv)** a perpetual, irrevocable, royalty-free license to include and distribute your contribution as part of RoModel.

---

## 2. Strict Rules (Zero-Tolerance for Junk PRs)

Pull Requests will be **rejected automatically** if they:

1. **Break the build** — Every PR must compile cleanly with `./gradlew assembleRelease` (including R8 minification & resource shrinking).
2. **Include unverified AI-generated slop or placeholder code** — Do not submit broken stubs, `TODO` placeholders, unused imports, or untested refactors.
3. **Modify unrelated files or reformat the whole repo** — Keep diffs tightly scoped to the feature or bug fix.
4. **Hardcode secrets or keystores** — Never commit API keys, tokens, passwords, or `.keystore`/`.jks` files.
5. **Violate RoModel's architecture & UI standards:**
   - **Pure Google Filament `1.69.5`** rendering (do not reintroduce legacy `GLSurfaceView` pipelines or break Vulkan/GLES parity).
   - **Landscape-locked (`sensorLandscape`)** Material You (Material 3) Jetpack Compose UI with compact Studio panels and `RoModelIcons` vector icons.
   - **No third-party ad SDKs, analytics, or telemetry.**

---

## 3. How to Submit a Quality Contribution

1. **Fork** `GoyDevv/RoModel` and create a descriptive branch from `main`:
   ```bash
   git checkout -b fix/shadow-cascade-bias
   ```
2. **Build & Test Locally** before pushing:
   ```bash
   ./gradlew assembleRelease
   ```
3. **Keep commits clean and descriptive** (e.g., `Fix vertex normal recompute on KnifeTool split`).
4. **Open a Pull Request** against `main` using the checklist below and attach screenshots or screen recordings for any UI/rendering change.

---

## 4. Pull Request Template

Every PR must include the following completed sections:

```markdown
## Summary
<!-- Clearly explain what this PR fixes or adds and why it is needed. -->

## Type of Change
- [ ] Bug fix (non-breaking fix for a verified issue)
- [ ] New feature / tool (scoped, complete, and tested)
- [ ] Performance / Filament rendering optimization
- [ ] Documentation update

## Changes Made
- <!-- File/component 1: what changed -->
- <!-- File/component 2: what changed -->

## Verification
- [ ] `./gradlew assembleRelease` passes locally without errors
- [ ] Tested on a real Android device or emulator (specify device & Android version)
- [ ] Verified in both PBR / Solid / MatCap / Wireframe modes (if rendering-related)
- [ ] No ads, trackers, secrets, or unrelated file changes included

## Screenshots / Screen Recording (Required for UI or Rendering PRs)
<!-- Attach before/after screenshots or a short clip. -->
