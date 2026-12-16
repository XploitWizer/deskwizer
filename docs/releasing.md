# Releasing

## Build

1. Raise `versionCode` and `versionName` in `android/app/build.gradle.kts` and `android/tv/build.gradle.kts`, and
   `version` in `engine/Cargo.toml`.
2. Give the new version its own section in [CHANGELOG](../CHANGELOG.md).
3. Run `scripts/release.sh`. It puts both signed apps and their checksums into `release/`.
4. Test these files as described in [Testing](testing.md), "Before a release".

## The key

Android accepts an update only if it is signed with the same key as the version before. Whoever has the
key can publish updates that phones accept as ours. **If it is lost, nobody can update any more and everyone has to
uninstall first.** So it is never in this project, and a copy belongs in a second, safe place.

`scripts/release.sh` reads `~/.config/deskwizer/signing.properties`, or the file named in `DESKWIZER_SIGNING`:

```
storeFile=/path/to/release.p12
storePassword=…
keyAlias=deskwizer
keyPassword=…
```

Fingerprint of the certificate (SHA-256), to check a download with `apksigner verify --print-certs`:

```
52d1d37041d2d53ee856f948168b02052312a5c032fb0432abf3412bda9e5be2
```

Debug builds have another key. Android does not install a release over one; uninstall it first.

## Publish

1. Commit, then mark the version: `git tag v<version>` and push the tag.
2. On GitHub, make a release from the tag. Add the two apps and `SHA256SUMS.txt`, and say what has not been tested.
3. Tick **Set as a pre-release** until "Before a release" in [Testing](testing.md) is fully done.
