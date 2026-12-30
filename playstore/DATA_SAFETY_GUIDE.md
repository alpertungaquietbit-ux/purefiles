# Google Play Console — Data Safety Form Guide (`DATA_SAFETY_GUIDE.md`)

PureFiles (`com.quietbit.purefiles`) includes **zero analytics SDKs**, **zero ad SDKs**, and **zero cloud backends**. All file operations occur on-device or across the user's own local area network (LAN).

Use the exact answers below when completing **App content → Data safety** in Google Play Console.

---

## Step 1: Data Collection and Security

| Play Console Question | Answer to Select | Explanation |
| :--- | :--- | :--- |
| **Does your app collect or share any of the required user data types?** | **No** | PureFiles does not transmit any user data off the user's device to the developer or third parties. (Note: Per Google Play policy, user-initiated local peer-to-peer / LAN transfers configured directly by the user to their own devices are on-device/user-directed functionality, and Google Play Billing is handled by Google Play Services.) |
| **Is all of the user data collected by your app encrypted in transit?** | *N/A (Not asked when "No" is selected above)* | — |
| **Do you provide a way for users to request that their data is deleted?** | *N/A (Not asked when "No" is selected above)* | All settings and saved LAN profiles reside strictly in local app storage and are deleted upon uninstall/clear storage. |

---

## Step 2: Advertising ID Declaration (`AD_ID`)

| Play Console Question | Answer to Select |
| :--- | :--- |
| **Does your app use advertising ID?** | **No** |

*(Verification: Neither `com.google.android.gms.permission.AD_ID` nor any AdMob / Play Services Ads dependency is present in `build.gradle.kts` or the merged `AndroidManifest.xml`.)*

---

## Step 3: App Access & Financial Features

- **App Access:** *All functionality is available without special access* (no login wall or account exists).
- **Ads Declaration:** *No, my app does not contain ads.*
- **Government / Health / Financial / Children:** Select *No* for restricted categories; target audience is **13+ / General Audience** (not Primarily Child-Directed).
