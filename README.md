# FitCoach

A personal Android app for fat loss while keeping muscle: food, gym, running, sleep and progress in one
place, with an AI coach that works from the data actually logged. Single user, data stays on the phone.

## Install

Open the **latest** release on the phone, download `fitcoach.apk` and install it. Every later build installs
over the previous one and keeps the data (all builds are signed with the same key, `app/fitcoach.keystore`).

## How it is built and tested

Every push to `main` runs `.github/workflows/build.yml`:

1. **build**: unit tests (`app/src/test`), then the APK. Published as the `latest` release.
2. **ui-test**: an Android emulator goes through onboarding, logs a weight and measurements, opens every tab
   and settings, edits the profile, loads labelled demo history and checks dark mode. Screenshots and the run
   log are published as the `ui-test` release. The job fails if the app crashes or a screen element is missing.

A failed build publishes its compiler errors as the `buildlog` release.

## Stack

Kotlin, Jetpack Compose (Material 3), Room (SQLite). Health Connect, WorkManager and the Claude API come in
later phases. See `CHECKLIST.md` for what is done and what is next.

## Calculations

| Number | Method |
| --- | --- |
| Resting energy | Mifflin-St Jeor |
| Daily expenditure | Resting energy × lifestyle factor (excluding training) + planned training net of rest, averaged per day. Watch data will replace the training estimate, never add to it. |
| Deficit | From the goal, capped at 1% of body weight per week, a quarter of expenditure (max 1,000 kcal) and a floor of 1,500 kcal (men) / 1,200 kcal (women) |
| Protein | 2.0 g per kg of target weight |
| Fat | 25% of calories, at least 0.6 g per kg of target weight |
| Carbohydrate | The remaining calories |
| Fibre | 14 g per 1,000 kcal |
| Weight trend | Exponential smoothing (α 0.1 per day); weekly rate by least squares over 3 weeks |
| Body fat estimate | US Navy tape method, labelled as an estimate |
