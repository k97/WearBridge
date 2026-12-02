# Main Branch Governance Implementation Plan

> **For agentic workers:** Follow this plan task by task. Do not change live repository settings until the repository owner approves the plan. Use focused commits and verify each stage before continuing.

**Goal:** Protect `main` with a clear PR workflow, required CI, least-privilege automation, and contributor guidance that remains usable for a solo maintainer.

**Architecture:** Keep build and test policy in the existing GitHub Actions workflow. Add lightweight contributor templates and Dependabot configuration in `.github`. Configure GitHub branch protection or a ruleset for `main` only after the workflow check names and policy are verified.

**Tech Stack:** GitHub repository settings, GitHub Actions, Gradle, Xcode, Markdown, YAML, Dependabot.

**Spec:** `docs/superpowers/specs/2026-12-02-main-branch-governance.md`

## Global Constraints

- `main` remains the only protected branch in this rollout.
- Require `Wear OS (unit tests + debug APK)` and `iOS companion (unit tests + unsigned device build)` as status checks.
- Keep the required approval count at zero until a second maintainer is available; maintainers still perform and record human review.
- Require pull requests and resolved review conversations; block force-push and branch deletion.
- Keep the merge-commit strategy; do not enable linear-history enforcement.
- Keep CI fork-safe: `pull_request`, read-only token permissions, no secrets, and no privileged checkout of fork code.
- Do not apply branch settings in this implementation until the owner explicitly approves the proposed settings.

## Review Focus

- Check names and source must stay stable; a renamed or duplicated job can silently make required-check policy unusable. Bind checks to GitHub Actions where the setting allows it, then verify both on a sample PR.
- A solo owner must be able to merge a compliant PR without self-approval. Verify the approval count remains zero until a second maintainer is active.
- Fork PRs execute untrusted code. Keep `pull_request` and read-only permissions; never add secrets to these jobs.
- Full-SHA pinning can make updates less obvious. Pair it with Dependabot and retain the upstream release tag beside each SHA.
- A required strict/up-to-date status rule can cause extra CI runs after `main` advances. Confirm this cost is acceptable for the current contribution volume.

---

### Task 1: Document the contribution and review workflow

**Files:**
- Create: `CONTRIBUTING.md`
- Create: `.github/pull_request_template.md`
- Create: `.github/ISSUE_TEMPLATE/bug_report.yml`
- Create: `.github/ISSUE_TEMPLATE/feature_request.yml`
- Create: `.github/ISSUE_TEMPLATE/config.yml`

**Interfaces:**
- Consumes: Current commands in `.github/workflows/ci.yml` and the existing Wear OS/iOS project structure.
- Produces: One documented path for issue triage, branch creation, testing, PR review, and merge.

- [ ] **Step 1: Write `CONTRIBUTING.md`** with the concise workflow: search/open an issue, get maintainer alignment for non-trivial work, branch from current `main`, keep one concern per PR, run the matching Gradle/Xcode checks, open a PR, answer review feedback, and wait for CI plus maintainer review.
- [ ] **Step 2: Add a PR template** asking for linked issue, intent, change summary, tests and exact output, device/OS tested or explicitly not tested, permission changes, and known risks.
- [ ] **Step 3: Add a bug template** requesting watch model/Wear OS, iPhone/iOS, pairing mode, reproducible steps, expected/actual result, and sanitized logs. Tell reporters not to include addresses, names, notification contents, or credentials.
- [ ] **Step 4: Add a feature template and issue config** that route non-trivial proposals through maintainer discussion while retaining a blank-issue option for accessibility.
- [ ] **Step 5: Validate the YAML templates** with a YAML parser and review the rendered Markdown templates in GitHub preview.

### Task 2: Harden and maintain GitHub Actions dependencies

**Files:**
- Modify: `.github/workflows/ci.yml`
- Create: `.github/dependabot.yml`

**Interfaces:**
- Consumes: Current CI job names and current action inventory in `ci.yml`.
- Produces: Fork-safe CI with pinned, maintainable workflow dependencies.

- [ ] **Step 1: Inventory every `uses:` reference** and verify each action repository and release against its official source.
- [ ] **Step 2: Pin each action to its verified full commit SHA**, retaining a human-readable version tag in a trailing comment.
- [ ] **Step 3: Record the repository action allowlist** for Task 3: `actions/checkout`, `actions/setup-java`, `actions/upload-artifact`, and `gradle/actions`. Enforce it only in the GitHub repository settings after the owner approves the Plannotator decision.
- [ ] **Step 4: Keep `contents: read` as the workflow's permission ceiling** and keep fork tests on `pull_request`. Do not add secrets or `pull_request_target`.
- [ ] **Step 5: Add weekly Dependabot updates** for the `github-actions` ecosystem and Gradle dependencies under `/wearos-app`. Keep unrelated AndroidX/library updates reviewable and do not auto-merge dependency PRs.
- [ ] **Step 6: Validate the workflow and Dependabot YAML**, then run both CI jobs on a PR before changing repository settings.

### Task 3: Protect `main` with PR and CI rules

**Files:**
- GitHub repository setting: ruleset or branch protection rule targeting `main`
- Modify only if required: `.github/workflows/ci.yml` job names (keep the names stable)

**Interfaces:**
- Consumes: The two successful CI check names from Task 2.
- Produces: GitHub rejects unreviewed direct updates and merges with missing checks or unresolved review threads.

- [ ] **Step 1: Prefer a repository ruleset** targeting only `main`; use a branch protection rule if rulesets are unavailable on the account.
- [ ] **Step 2: Require all changes to arrive through a pull request.**
- [ ] **Step 3: Require these exact checks from GitHub Actions:** `Wear OS (unit tests + debug APK)` and `iOS companion (unit tests + unsigned device build)`. Do not require Repowise, which is an optional external review service.
- [ ] **Step 4: Require conversation resolution; block force pushes and deletion; require the PR branch to be up to date before merge.**
- [ ] **Step 5: Set required approvals to zero for the solo-maintainer phase.** Keep the documented human review checklist as the maintainer's merge gate. Do not configure an admin bypass that defeats the PR or CI rules; if GitHub's account-level settings force a bypass, document it as emergency-only.
- [ ] **Step 6: Allow merge commits only** and leave linear-history enforcement off, matching current repository history.
- [ ] **Step 7: Read the resulting settings back through GitHub's API/UI** and confirm the active target is exactly `main`, both checks are listed, and deletion/force-push are blocked.

### Task 4: Verify rollout and define the second-maintainer upgrade

**Files:**
- Modify only if needed: `CONTRIBUTING.md`, `.github/pull_request_template.md`
- GitHub repository settings: verification only

**Interfaces:**
- Consumes: Tasks 1–3.
- Produces: Evidence that a normal PR can pass and merge while direct changes remain gated.

- [ ] **Step 1: Open a small documentation-only test PR** and verify both CI checks run and pass from a fork without secrets.
- [ ] **Step 2: Confirm the merge box stays disabled until both checks pass and conversations are resolved.**
- [ ] **Step 3: Confirm the owner can merge a compliant PR without a second approval.** Do not test protection by pushing a commit directly to `main`.
- [ ] **Step 4: Verify the API/UI reports active protection, required check names, and no force-push/delete allowance.**
- [ ] **Step 5: When a second trusted maintainer is active, update the rule to require one approval, dismiss stale approvals, require approval of the latest reviewable push, and add `CODEOWNERS` for `.github/` and platform-specific source paths. Re-test that ordinary community PRs remain mergeable.**

## Out of Scope

- Applying any of these live GitHub settings in this task.
- Adding a merge queue, release signing, auto-merge, or automatic dependency merging.
- Requiring two approvals or blocking solo-owner PRs.
- Adding a CodeQL gate before reviewing language support and maintenance cost.

## External References

- `docs/superpowers/specs/2026-12-02-main-branch-governance.md` records repository evidence, the selected approach, and comparative sources.
