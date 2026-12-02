# Main Branch and Contribution Governance

## Intent

Protect `main` from accidental or unverified changes while keeping outside contributions workable for a public, single-maintainer Android/iOS project.

## Goals

- Require changes to enter `main` through reviewed pull requests.
- Require the existing Wear OS and iOS CI jobs to pass.
- Make contributor expectations, testing evidence, and device-specific caveats clear.
- Reduce GitHub Actions and dependency-update risk without adding unnecessary services.
- Keep the initial policy usable while the repository has one maintainer.

## Non-goals

- Applying GitHub settings as part of this document.
- Requiring two reviews, a merge queue, or a release approval process.
- Introducing new build systems, test services, signing credentials, or deployment automation.
- Requiring a GitHub approval from a second person while only one maintainer is available.

## Repository Evidence

Checked on 2026-12-02:

- The repository is public; the current account has admin permission.
- `main` has no branch-protection rule and no repository rulesets.
- GitHub Actions allows all actions. The default workflow token permission is read-only.
- `.github/workflows/ci.yml` runs:
  - `Wear OS (unit tests + debug APK)`
  - `iOS companion (unit tests + unsigned device build)`
- The CI workflow uses `pull_request`, declares `contents: read`, and uses no repository secrets.
- `CONTRIBUTING.md`, issue templates, pull request templates, and Dependabot configuration are absent.
- Merge commits, squash merges, and rebases are all enabled. Recent PRs use merge commits.

## Approaches Considered

1. **Solo-maintainer friendly — selected.** Require PRs, both CI checks, resolved review threads, and no force-push/delete. Keep the GitHub-required approval count at zero until another maintainer can review. Require a human maintainer review by documented process. This avoids blocking the only maintainer on their own changes.
2. **One approval required immediately.** Require one approval for every PR. This gives a stronger technical gate but prevents the sole maintainer from merging their own changes unless a second reviewer is available or an administrator bypass is used.

The repository owner selected the solo-friendly model. Revisit the approval rule when a second trusted maintainer is active.

## Policy Decisions

- Target only `main` with the initial branch rule.
- Require PRs and both named CI checks; do not make the external Repowise review a required check.
- Require review conversations to be resolved before merge.
- Keep force pushes and deletion disabled.
- Keep merge commits as the only allowed merge strategy initially, matching the recent history and preserving contributor commits.
- Require no GitHub approval at first, but document a maintainer review checklist and require a human review before merge.
- Keep workflow token permissions read-only. Restrict allowed actions and pin action references to full commit SHAs, with Dependabot maintaining those references.
- Keep fork-triggered CI on `pull_request`; do not introduce privileged `pull_request_target` workflows that check out untrusted fork code.

## Reference Practices

- Thunderbird for Android documents an issue-to-branch-to-PR workflow, local checks, review rounds, and testing/review guides. Its contributor process asks contributors to start from a tracked issue and provide focused changes and test evidence.
- F-Droid Client documents Gradle checks, unit/instrumentation tests, and formatting expectations for contributors.
- GitHub documents PR requirements, required status checks, conversation resolution, force-push restrictions, and how administrator bypass affects protected branches.
- GitHub recommends least-privilege `GITHUB_TOKEN` permissions and pinning actions to full commit SHAs when a workflow lockfile is not used.

## Sources

- Thunderbird for Android contribution guide: https://github.com/thunderbird/thunderbird-android/blob/main/docs/CONTRIBUTING.md
- Thunderbird contribution workflow: https://github.com/thunderbird/thunderbird-android/blob/main/docs/contributing/contribution-workflow.md
- Thunderbird testing guide: https://github.com/thunderbird/thunderbird-android/blob/main/docs/contributing/testing-guide.md
- Thunderbird code review guide: https://github.com/thunderbird/thunderbird-android/blob/main/docs/contributing/code-review-guide.md
- F-Droid Client contribution guide: https://github.com/f-droid/fdroidclient/blob/master/CONTRIBUTING.md
- GitHub protected branches: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-protected-branches/about-protected-branches
- GitHub rulesets: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/about-rulesets
- GitHub ruleset rules: https://docs.github.com/en/repositories/configuring-branches-and-merges-in-your-repository/managing-rulesets/available-rules-for-rulesets
- GitHub workflow token permissions: https://docs.github.com/en/actions/security-for-github-actions/security-guides/automatic-token-authentication#permissions-for-the-github_token
- GitHub Actions hardening: https://docs.github.com/en/actions/security-for-github-actions/security-guides/security-hardening-for-github-actions#using-third-party-actions
- Dependabot quickstart: https://docs.github.com/en/code-security/getting-started/dependabot-quickstart-guide
