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

## Done (Phase 3: watch data)
- Health Connect import of steps, distance, active and total energy, heart rate, resting heart rate, workouts (with heart-rate zones), sleep with stages, blood oxygen and weight (Zepp writes these after each watch sync)
- Daily totals come from Health Connect's own aggregation, so overlaps between apps are removed; rows keyed by day or record id, so no duplicates
- Each run re-reads the last 4 days plus everything since the last success, and once a day the whole window (30 days, 90 with history access), so missed runs and days Zepp fills in late are both picked up
- Hourly background import where the phone allows it, import on opening the Activity tab, Sync now, last sync time, errors shown, a notification when data stops for over a day
- Recovery advice (normal, reduced intensity, active recovery, rest) from sleep, sleep regularity, resting heart rate against your own baseline, training load jumps and a how-I-feel check-in; reasons shown
- Step target from your recent average; planned training energy shown against the watch's measured energy, never added to the food budget
- Watch data included in backups

## Done (Phase 4: gym and running)
- Exercise library of 79 exercises in 10 groups: steps, form cues, common mistakes, equipment needed, joints loaded, alternatives, a YouTube demo search, your history and estimated 1-rep max
- Programme built from patterns: full body for 1 to 3 days, upper/lower for 4, push/pull/legs for 5 to 6; fills your session length; only your equipment; avoids exercises that load an injured joint; varies repeated patterns; rebuilt automatically when gym answers change
- Workout logging: suggested load per exercise, last time's sets, rest timer with a buzz, add or edit or delete sets, swap an exercise for today or for good (remembered as a preference), finish with effort and notes
- Double progression: add the load step when every set hits the top of the range, add reps otherwise, drop about 10% after two short sessions, never increase on a low-recovery day
- Recovery shapes the session: one set fewer when recovery is down
- Running: paces from your 5K (easy, tempo, intervals), race predictions, a weekly plan growing about 10% with every 4th week lighter, quality/easy/long runs on your run days, adjusted (never increased) for recovery and for days you already moved a lot; watch runs tick off the plan
- Strength progress: sessions per week and estimated 1-rep max, last 4 weeks against before
- Gym data included in backups

## Next
- Phase 5: body photos with comparisons, weekly and monthly reports
- Phase 6: AI coach (Claude), morning briefing, evening review, adaptive targets
- Phase 7: end-to-end testing on the phone

## Needs setup outside the app
- Zepp app: Profile > Add accounts (3rd party) > Health Connect, allow all categories (Phase 3)
- Claude API key from console.anthropic.com, entered in Settings > Food and AI (meal photos now, the coach in Phase 6)
- USDA FoodData Central key, free from fdc.nal.usda.gov/api-key-signup: needed for USDA search (USDA rejects the shared demo key, checked Dec 2026)

## Known limitations
- Zepp's stress score and its own sleep score are not Health Connect types and cannot be imported
- Background import needs Health Connect's "access data in the background" permission, which some phones do not offer; then the app imports when opened
- Zepp writes to Health Connect only after the watch syncs with the Zepp app

- MyFitnessPal has no public API, so it is not integrated
- Reminder times can be a few minutes late (inexact alarms, no special permission needed)
- Photo estimates are visual guesses; correct the grams before saving
- No exercise videos are bundled: the demo button opens a YouTube search

## Outstanding bugs
- None known yet
