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

## Next
- Phase 2: food database (Pakistani foods built in, USDA FoodData Central, Open Food Facts barcodes), search,
  meal logging, saved meals, AI meal photos, meal and water reminders, encrypted backup export
- Phase 3: Health Connect import (steps, calories, heart rate, workouts, sleep, SpO2, weight), background sync,
  sync status and errors, recovery recommendation
- Phase 4: exercise library with alternatives, gym programme, running plan and paces, workout logging, progressive overload
- Phase 5: body photos with comparisons, weekly and monthly reports
- Phase 6: AI coach (Claude), morning briefing, evening review, adaptive targets
- Phase 7: end-to-end testing on the phone

## Needs setup outside the app
- Zepp app: Profile > Add accounts (3rd party) > Health Connect, allow all categories (Phase 3)
- Claude API key from console.anthropic.com, entered in Settings (Phase 6)
- USDA FoodData Central key, free from api.data.gov (Phase 2)

## Known limitations
- Zepp's stress score is not a Health Connect type and cannot be imported
- Zepp writes to Health Connect only after the watch syncs with the Zepp app

## Outstanding bugs
- None known yet
