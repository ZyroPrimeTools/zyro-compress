# Release signing setup

The v1.7.0 release workflow intentionally fails closed unless it can sign with the same private key as the currently installed Zyro Compress release.

Create these GitHub Actions repository secrets under Settings → Secrets and variables → Actions:

- `RELEASE_KEYSTORE_BASE64`: Base64-encoded original release keystore file.
- `RELEASE_KEYSTORE_PASSWORD`: Original keystore password.
- `RELEASE_KEY_ALIAS`: Original release key alias.
- `RELEASE_KEY_PASSWORD`: Original key password.
- `EXPECTED_CERT_SHA256`: SHA-256 certificate fingerprint for the original app signing certificate (hex, with or without colons).

Generate the base64 value locally (Linux/macOS):

```sh
base64 -w 0 original-release.jks
```

On macOS, if `-w` is unavailable:

```sh
base64 original-release.jks | tr -d '\n'
```

Read the certificate fingerprint locally:

```sh
keytool -list -v -keystore original-release.jks -alias ORIGINAL_ALIAS
```

For the local `build-apk.sh` flow, the external credentials file can contain:

```text
KEYSTORE_PASSWORD=...
KEY_PASSWORD=...
KEY_ALIAS=ORIGINAL_ALIAS
EXPECTED_CERT_SHA256=...
```

Environment variables take precedence over entries in that file.

Use the SHA256 fingerprint shown for the original signing certificate. Verify it against the certificate of the APK currently installed on devices before publishing.

Never commit the keystore, base64 content, passwords, or private key to the repository. Do not paste passwords into issues, pull requests, source files, or chat. If Play App Signing is involved, use the app-signing certificate only if it is also the certificate that signs the sideload APKs distributed by this updater; otherwise verify the actual installed APK certificate first.

The release workflow signs the APK and compares its certificate fingerprint with `EXPECTED_CERT_SHA256`. A mismatch or missing secret blocks publication.
