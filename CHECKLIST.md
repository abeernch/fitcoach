# Development checklist

## Done (Phase 1: foundation)
- Project, build pipeline, emulator walkthrough
- Room database: profile, weigh-ins, measurements, target history (schema exported for safe upgrades)
- Onboarding A to G: personal, measurements, training and running, health, equipment, food, goals; plan summary
- kg/lb and cm/in, switchable at any time
- Energy, deficit, macro, trend and Navy body-fat calculations, with unit tests
- Home dashboard: weight progress, today's targets, today's training, weight chart
- Progress: weight chart (trend + weigh-ins + target), weekly rate, projected date, measurements, history with delete
- Settings: edit everything, recalculate targets, units, delete all data

## Done (Phase 2: food)
- 85 built-in foods (Pakistani dishes, breads, daal, sabzi, BBQ, fruit, Western and fast food), marked as typical-recipe estimates
- Search on the phone, USDA FoodData Central search (demo key or your own), Open Food Facts barcode lookup (camera scanner or typed)
- Portions in servings or grams, favourites, recent foods, your own foods, saved meals
- Meal photos estimated by Claude (your key, encrypted on the phone), every item editable before saving, always labelled as estimates
- Food tab: day by day, budget ring, macros, fibre, water, meals, edit/move/delete items, 7 and 30 day reports with implied expenditure
- Reminders: four meals (only if not logged, one follow-up), water (only when behind), weigh-in, evening review; snooze; +250 ml from the notification; survive restarts
- Encrypted backup file (PBKDF2 + AES-GCM) and restore
- Database upgrade from version 1 to 2 tested on the emulator with real data in place

## Next
- Phase 3: Health Connect import (steps, calories, heart rate, workouts, sleep, SpO2, weight), background sync,
  sync status and errors, recovery recommendation
- Phase 4: exercise library with alternatives, gym programme, running plan and paces, workout logging, progressive overload
- Phase 5: body photos with comparisons, weekly and monthly reports
- Phase 6: AI coach (Claude), morning briefing, evening review, adaptive targets
- Phase 7: end-to-end testing on the phone

## Needs setup outside the app
- Zepp app: Profile > Add accounts (3rd party) > Health Connect, allow all categories (Phase 3)
- Claude API key from console.anthropic.com, entered in Settings > Food and AI (meal photos now, the coach in Phase 6)
- USDA FoodData Central key, free from fdc.nal.usda.gov/api-key-signup: needed for USDA search (USDA rejects the shared demo key, checked Dec 2026)

## Known limitations
- Zepp's stress score is not a Health Connect type and cannot be imported
- Zepp writes to Health Connect only after the watch syncs with the Zepp app

- MyFitnessPal has no public API, so it is not integrated
- Reminder times can be a few minutes late (inexact alarms, no special permission needed)
- Photo estimates are visual guesses; correct the grams before saving

## Outstanding bugs
- None known yet
