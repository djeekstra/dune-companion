# Releasing

Releases are signed APKs on this repository's GitHub Releases page. Pushing a version tag starts
`.github/workflows/build.yml`, which tests, builds, signs and publishes it after the owner approves.

The newest APK is always at
`https://github.com/djeekstra/dune-companion/releases/latest/download/dune-companion.apk`.

## For each release

1. Raise `versionCode` and set `versionName` in `build.gradle.kts`. Phones refuse an update whose
   code is lower.
2. Rewrite `distribution/release-notes.txt`. It becomes the text of the release.
3. Merge to `main`, then tag that commit with the version and push the tag:

   ```sh
   git tag v0.3 && git push origin v0.3
   ```

4. Approve the run under **Actions**. It stops without publishing if the tests fail, the tag does
   not match `versionName`, the tag is not on `main`, or the APK is not signed with the release key.

Do not mark a release as a pre-release: GitHub's "latest" link skips those.

## Signing key

Android only updates an app with a build signed by the same key. **If the key is lost, everyone
must uninstall to update, which deletes their game history.** Keep a copy offline, with its password.

To build signed APKs locally, create `keystore.properties` next to `build.gradle.kts` (gitignored):

```properties
storeFile=/home/you/keys/dune-companion.jks
storePassword=...
keyAlias=dune-companion
keyPassword=...
```

Without it, release builds are signed with the debug key. Those are for local testing only.
`-PrequireReleaseKey` makes the build fail instead, as published builds do.

GitHub holds its own copy as two secrets in the `release` environment, which only version tags can
use and only after approval: `KEYSTORE_BASE64` (the key file) and `KEYSTORE_PROPERTIES` (the file
above without its `storeFile` line).
