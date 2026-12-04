---
name: release
description: Prepare and publish a signed GlassCast Android APK on GitHub Releases. Use when asked to run /release or ship a new GlassCast version.
---

# Release GlassCast

## Prepare and get approval

1. Verify the working tree is clean and checked out on `dev`. Fetch `origin` branches and tags. Confirm `dev` matches `origin/dev`, local `main` matches `origin/main`, and `origin/main` is an ancestor of `dev`. Resolve any discrepancies before proceeding.
2. Find tags matching `^v[1-9][0-9]*$`. Use the highest integer plus one, or start with `v1` when none exist.
3. Read the actual diff and log from the highest version tag through `dev`. For `v1`, inspect the app's full feature set. Write short release notes about user-visible outcomes. Use only `## New`, `## Improved`, and `## Fixed`, in that order, omitting empty sections. Omit internal refactors, CI and test changes, and commit hashes.
4. Show the proposed version and complete notes to the user. Wait for explicit approval of both before editing files, changing Git branches or tags, pushing, or making GitHub changes. If the user requests edits, show the revised notes and wait for approval.

## Ship the approved version

1. Verify the branch heads and tags still match the approved release plan. On `dev`, set `versionCode = N` and `versionName = "N"` in `app/build.gradle.kts`. Run `./gradlew testDebugUnitTest assembleDebug`. Commit as `Release vN` and immediately push `dev`.
2. Switch to `main`, merge the approved `dev` head with `git merge --ff-only dev`, and push `main`.
3. Save the approved notes in a temporary file. Create the draft with `gh release create "vN" --draft --target main --title "GlassCast vN" --notes-file "$notes_file"`.
4. On `main`, run `git tag -a "vN" -m "Release vN"` and `git push origin "refs/tags/vN"`. The tag push starts `release.yml`.
5. Find the tag's workflow run with `gh run list --workflow release.yml --branch "vN" --event push`. Watch that run through completion with `gh run watch RUN_ID --exit-status`. Verify with `gh release view "vN" --json isDraft,url,assets` that the release is published and contains `glasscast-vN.apk`.
6. Switch back to `dev`. If a step fails after pushing, inspect the remote commit, tag, draft, and workflow before resuming so retries reuse the existing release state.
7. For `v1` only, if the repository is private, audit tracked files and all reachable Git history for secrets before making it public. After verifying the release is published and the audit is clear, run `gh repo edit --visibility public --accept-visibility-change-consequences`.
8. Report the published release URL and the APK download URL.
