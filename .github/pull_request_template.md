## Related issue

Fixes #<!-- issue number, or explain why this does not need an issue -->

## Summary

<!-- What problem does this solve? What changed? -->

## Validation

- [ ] `cd wearos-app && ./gradlew testDebugUnitTest assembleDebug`
- [ ] iOS simulator tests and unsigned build (if iOS code changed)
- [ ] Manual checks below, or explain why they do not apply

## Device checks

- Watch model / Wear OS:
- iPhone model / iOS:
- Pairing mode:
- Result:
- Not tested (if applicable):

## Risks and compatibility

- Bluetooth permission or pairing changes:
- Notification/call behavior changes:
- Battery, privacy, or user-data impact:
- Known limitations or rollback notes:

## Checklist

- [ ] The change is focused on one issue.
- [ ] Tests cover behavior changes, or I explained why no test is practical.
- [ ] I listed the exact checks and devices tested.
- [ ] I removed personal notification content, Bluetooth addresses, and secrets from logs.
- [ ] I updated relevant docs.
