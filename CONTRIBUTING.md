# Contributing to WearBridge

WearBridge is an iPhone-to-Wear OS notification bridge. Contributions are welcome, including device compatibility reports and focused fixes.

## Before you start

- Search open and closed issues to avoid duplicate work.
- For a bug, open an issue with the device details and steps to reproduce it.
- For a non-trivial feature or compatibility change, open or comment on an issue first. Wait for maintainer alignment before doing substantial work.
- Small fixes and documentation changes can go straight to a pull request.

## Make a change

1. Fork the repository and create a descriptive branch from the latest `main`, such as `fix/ancs-reconnect` or `docs/pairing-guide`.
2. Keep the change focused. Split unrelated fixes into separate pull requests.
3. Add or update tests for behavior changes. For device-dependent changes, state what hardware you tested and what remains untested.
4. Do not include real notification contents, Bluetooth addresses, personal data, signing credentials, or other secrets in logs or pull requests.

## Run checks

### Wear OS

Use JDK 17 and Android SDK platform 35:

```bash
cd wearos-app
./gradlew testDebugUnitTest assembleDebug
```

### iOS companion

The companion is optional for ANCS, but its source and CI build are part of this repository:

```bash
cd ios-app
xcodegen generate
xcodebuild test -project AncsBridge.xcodeproj -scheme AncsBridge \
  -destination 'platform=iOS Simulator,name=iPhone 17 Pro' \
  CODE_SIGNING_ALLOWED=NO
xcodebuild build -project AncsBridge.xcodeproj -scheme AncsBridge \
  -configuration Release -sdk iphoneos -destination 'generic/platform=iOS' \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY= DEVELOPMENT_TEAM=
```

Use an installed iPhone simulator name if `iPhone 17 Pro` is unavailable. CI selects an available simulator automatically.

## Open a pull request

- Open against `main` and use the pull request template.
- Link the issue when one exists. Explain the problem, the change, and any trade-offs.
- Include exact checks run. For device tests, list the watch model, Wear OS version, iPhone model, iOS version, pairing mode, and observed result.
- Mark device checks as **not tested** when you did not run them. Do not infer hardware compatibility from a successful build.
- Explain changes to Bluetooth permissions, connection behavior, privacy, battery use, and notification handling.

## Review and merge

- A maintainer reviews the change and its tests. CI must pass before merge.
- Respond to review comments on the pull request and resolve addressed conversations.
- While there is one maintainer, GitHub does not require a separate approval; the maintainer still performs a review before merging.
- Do not merge your own external contribution. Maintainers choose the merge method and may ask for changes or device verification.

CI runs the Wear OS unit tests/debug build and iOS simulator tests/unsigned device build on every pull request. CI artifacts are available for 14 days.
