# TEE fallback for device unlocking

## Problem

`DeviceUnlockManager.getSecretKey()` automatically creates device-unlock AES-GCM
keys with `setIsStrongBoxBacked(true)` on API 28+ whenever the device reports
`PackageManager.FEATURE_STRONGBOX_KEYSTORE`. On some StrongBox devices, this
AES-GCM path fails during unlock, and there is currently no way to force the
legacy TEE-backed AES-GCM path instead.

## Summary

Add an explicit, disabled-by-default **TEE fallback** setting that forces
newly created device-unlock keys to use the TEE-backed Keystore instead of
StrongBox. No automatic runtime fallback is performed.

## User-facing setting

**Settings → Device unlocking → TEE fallback**

- Disabled by default, preserving the current behavior: StrongBox when
  available, TEE otherwise.
- Visible and enabled only on devices reporting
  `PackageManager.FEATURE_STRONGBOX_KEYSTORE` and running API 28+.
- Enabled: new device-unlock keys omit `setIsStrongBoxBacked(true)` and stay
  in the TEE.
- Toggling the setting shows the existing key-deletion warning dialog
  (`deleteKeys = true`). Confirming deletes all device-unlock Keystore aliases
  and all stored device-unlock credentials, so the next enrollment uses the
  selected tier. Cancelling leaves the toggle unchanged.
- The preference is excluded from app-properties export/import, so importing
  app settings can never silently change the security tier or delete device-unlock
  keys.

## How it works

- `DeviceUnlockManager.getSecretKey()` sets `setIsStrongBoxBacked(true)` only
  when:
  - API 28+,
  - the device reports StrongBox, and
  - `PreferencesUtil.isTeeFallbackEnable(context)` is `false`.
- The existing key aliases in `DeviceUnlockCipherAlgorithm` remain unchanged.
  Switching the setting deletes all existing device-unlock keys and stored
  credentials, so no mixed-tier entries remain.
- `deleteKeystoreKey()` can delete aliases even when biometric/device-credential
  unlocking is currently disabled, so key cleanup always works before or after
  toggling the setting.
- No envelope format change and no Room schema change.

## App-properties import/export

The TEE fallback preference is excluded from both export and import. This
prevents importing app settings from silently changing the security tier or
deleting device-unlock keys and stored credentials. Only the explicit Settings
toggle can change this setting.

## Compatibility / migration

- Existing installations keep the default `false` value and retain StrongBox
  behavior on StrongBox devices.
- Users on affected devices can enable **TEE fallback** (accepting key
  deletion), unlock with the master credential, and re-enroll device unlocking.
- Devices without StrongBox already use the TEE-backed path and do not show the
  setting.

## Files

- `app/src/main/java/com/kunzisoft/keepass/biometric/DeviceUnlockManager.kt`
- `app/src/main/java/com/kunzisoft/keepass/settings/PreferencesUtil.kt`
- `app/src/main/java/com/kunzisoft/keepass/settings/NestedAppSettingsFragment.kt`
- `app/src/main/res/xml/preferences_device_unlock.xml`
- `app/src/main/res/values/strings.xml`
- `app/src/main/res/values/donottranslate.xml`
- `tee-fallback.md`

## Testing

- Build:
  - `./gradlew compileLibreDebugKotlin`
  - `./gradlew assembleLibreDebug`
- Verify the setting is hidden on non-StrongBox devices and visible on
  StrongBox-capable devices.
- Verify enabling/disabling shows the deletion prompt; confirm deletes keys and
  credentials; cancel keeps the previous state.
- Verify app-properties export omits the TEE fallback key and that importing
  app settings never changes the setting or deletes device-unlock keys/credentials.
- Verify new keys are TEE-backed when enabled and StrongBox-backed when disabled
  on a StrongBox device.
