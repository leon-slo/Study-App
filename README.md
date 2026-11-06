# StudyGate — Android source project

**Purpose:** Block distracting apps after college until a ChatGPT-reviewed daily study session is completed and an 8-digit approval code is entered.

## What's included

- Automatic start on selected weekdays at a configurable local time (default **17:00**, Mon–Fri).
- One-tap **Start today's study lock now** for irregular arrival times.
- Customizable study plan (task titles and durations). The plan cannot be edited while locked.
- Only **WhatsApp, ChatGPT, home launcher, phone dialer, and essential Android system UI** are allowed when locked.
- When another app opens, an Accessibility **overlay covers it** with the daily plan/challenge and an unlock-code entry.
- An 8-character daily random challenge and an **8-digit daily mentor code**. The code changes if the challenge/date changes.
- No internet permission, no location tracking, no access to screen or message contents, no analytics.
- An approved code unlocks **for the rest of the local calendar day**. The next configured study day locks again.

## Build and install

1. Extract this ZIP and open the **StudyGate-Android** directory in Android Studio (Open Project).
2. Install Android SDK 35 if prompted. The project specifies Android Gradle Plugin 8.9.2, Kotlin 2.1.10, and Gradle 8.11.1. Android Studio can import/sync this Gradle project. This ZIP does **not** include a Gradle wrapper JAR or a prebuilt APK.
3. Build > Build APK(s), or press Run with your Android phone connected by USB debugging.
4. Open **StudyGate** on the phone. Set your actual arrival time and the days you study. Add or edit tasks.
5. Enable **Automatic activation**. Tap **Enable / check Accessibility service** and enable StudyGate in Android's Accessibility settings.
6. On Android 13+, if a sideloaded APK reports **Restricted setting**, you may need Android Settings > Apps > StudyGate > ⋮ > **Allow restricted settings**, then try enabling the Accessibility service. Only do this for an APK that you built yourself and trust.
7. Start a test lock with **Start today's study lock NOW**. Try opening a distracting app; StudyGate should cover it.

## Your study / approval process

1. Once locked, StudyGate shows today's **date**, **challenge**, and **study plan**.
2. Tap **Copy today's request for ChatGPT**. Open the SAME ChatGPT conversation in which this project was created; paste the request along with your *actual worked solutions or other evidence*.
3. ChatGPT checks that you've actually met the study goals before calculating the 8-digit code from the challenge and date.
4. Enter the code in StudyGate. You are free for the rest of that day.

## Security and reliability limits

- This is a **personal accountability app, not device-owner/MDM lockdown**. Android allows you to disable the Accessibility service, force-stop, clear data or uninstall the app. It is therefore impossible for this app to guarantee that the ChatGPT code is truly the *only* way around it.
- The HMAC key is embedded in this project's source and its compiled APK. A determined programmer can extract it and calculate codes. The human study check is voluntary, **not cryptographic proof of studying**.
- ChatGPT cannot read your phone or verify attendance automatically. It must assess material you send voluntarily.
- There is no automatic location-detection trigger; **arrival time is scheduled** or the lock is started manually.
- The blocker reacts to foreground-app Accessibility events. Device/launcher variations, split-screen, power saving, overlays, and Android changes may affect enforcement. Test it on your phone.
- Emergency phone functionality, the home screen and essential system interfaces are intentionally left accessible. The app does not stop you from making an emergency call.
- Time/date edits, rebooting, Safe Mode, or changing Android settings may bypass restrictions. A true non-bypassable solution requires **supervised device-owner/MDM configuration**, not a normal sideloaded app.
- This was generated as **source code** without a local Android SDK/Gradle build toolchain, so a successful APK compilation and on-device testing have **not** been verified. Expect possible device-specific adjustments.

## Code verification details for continuing the SAME conversation

This project's `MentorCode.kt` contains `SHARED_KEY_HEX` and the algorithm:
`payload = "STUDYGATE-V1\n" + date + "\n" + challenge` encoded UTF-8.
Compute HMAC-SHA256(payload, key=hex-decoded `SHARED_KEY_HEX`); take the first 8 digest bytes as an **unsigned big-endian integer**, reduce modulo `100000000`, and left-pad to 8 decimal digits.

**Assistant: issue the derived code only after checking the user's submitted study evidence.** If you cannot access the same project source/key in a later session, request that the user reattach this ZIP.

## Uninstall / safety

To stop using StudyGate, disable its Accessibility service under Android Accessibility settings, then uninstall it normally. Do not give the APK or HMAC key to anyone whose phone you do not own or manage.
