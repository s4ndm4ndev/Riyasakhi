# Riyasakhi — Google Play "Data safety" answers (DRAFT)

> **Draft to copy into Play Console → App content → Data safety.** Verify each answer against the final build
> before submitting; the form is your legal declaration. Re-check after adding any SDK or permission.

Basis for these answers (checked on the release build): no `INTERNET` permission, no location, no camera or
storage permission, no analytics, ads or crash-reporting SDKs, no server, no accounts. Only the Google Play
Billing library talks to Google, through the Play Store app.

## Data collection and sharing

| Question | Answer | Why |
|---|---|---|
| Does your app collect or share any of the required user data types? | **No** | Everything stays on the device. The developer never receives it. |
| Is all of the user data collected by your app encrypted in transit? | Not applicable | No data is transmitted by the app. |
| Do you provide a way for users to request that their data be deleted? | Not applicable (no data collected) | Users delete data in the app or by uninstalling. |

Because the answer to the first question is **No**, the remaining data-type tables stay empty.

## Notes to keep in mind (why "No" is still accurate)

| Topic | Position |
|---|---|
| Android Auto Backup | Saves app data to the user's own Google account under the user's backup settings. Google's own backup, not collection by the developer. Include this in the privacy policy (it is). |
| Manual backup file | Written by the user to a place they choose. Never sent to the developer. |
| In-app purchase | Handled entirely by Google Play. The app only reads "owned or not" from Play. |
| Photos of documents | Picked with the system photo picker or captured with the system camera app, stored in private app storage, never uploaded. |
| Notifications | Created locally from on-device data. |

## Other App content declarations (expected answers)

| Declaration | Expected answer |
|---|---|
| Privacy policy URL | [TODO: address of the published `docs/privacy-policy.md`] |
| App access | All functionality available without sign-in |
| Ads | No ads |
| Content rating | Utilities / no user-generated content, no social features |
| Target audience | General audience (not designed for children) |
| News / government / financial / health apps | No |
| Financial features | None (a one-time in-app purchase only; no payments of its own) |
| Permissions that need a declaration | None sensitive. `POST_NOTIFICATIONS` and `RECEIVE_BOOT_COMPLETED` are normal permissions. No exact alarms, no location, no SMS/call log |

## Release permissions (from the merged manifest)

`POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, `com.android.vending.BILLING`, and (added by WorkManager)
`WAKE_LOCK`, `ACCESS_NETWORK_STATE`, `FOREGROUND_SERVICE`. `INTERNET` is deliberately removed in the manifest
(Play Billing would otherwise add it for Google's own telemetry).

## Re-check before every release

1. `aapt2 dump permissions <release apk>` — no new permission.
2. No new dependency that talks to the network or collects data.
3. The privacy policy still matches what the app does.
