#!/usr/bin/env bash
# Drives FitCoach on an Android emulator like a person would and saves what the screen shows.
# Runs inside reactivecircus/android-emulator-runner. Output goes to ./ui-test/.
# Exits non-zero if the app crashed or an expected element was missing.
set -u
PKG=com.abeernch.fitcoach
OUT=ui-test
mkdir -p "$OUT"
FAILS=0
fail() { echo "CHECK FAILED: $1"; FAILS=$((FAILS + 1)); }

shot() { adb exec-out screencap > "$OUT/.raw" && python3 .github/raw2png.py "$OUT/.raw" "$OUT/$1.png"; rm -f "$OUT/.raw"; echo "shot $1"; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml "$OUT/ui.xml" >/dev/null 2>&1; }
pos_id() { dump; python3 .github/find_id.py "$OUT/ui.xml" "$1" "${2:-0}"; }
pos_text() { dump; python3 .github/find_text.py "$OUT/ui.xml" "$1" 0; }

# Finds an element by test id, scrolling down (then up) until it is on screen. Prints its centre.
find_id() {
  for n in $(seq 1 10); do
    xy=$(pos_id "$1"); if [ -n "$xy" ]; then echo "$xy"; return 0; fi
    adb shell input swipe 540 1700 540 1000 300; sleep 0.7
  done
  for n in $(seq 1 10); do
    xy=$(pos_id "$1"); if [ -n "$xy" ]; then echo "$xy"; return 0; fi
    adb shell input swipe 540 900 540 1600 300; sleep 0.7
  done
  return 1
}

# Scrolls until an element is in the middle band of the screen (clear of the keyboard and nav bar).
center_id() {
  for n in $(seq 1 10); do
    xy=$(pos_id "$1"); y=${xy#* }
    if [ -n "$xy" ] && [ "$y" -gt 350 ] && [ "$y" -lt 1700 ]; then return 0; fi
    if [ -n "$xy" ] && [ "$y" -le 350 ]; then adb shell input swipe 540 900 540 1400 300; else adb shell input swipe 540 1600 540 1000 300; fi
    sleep 0.7
  done
}

tap_id() {
  xy=$(find_id "$1") || { fail "missing element '$1'"; cp "$OUT/ui.xml" "$OUT/missing_$1.xml" 2>/dev/null; return 1; }
  adb shell input tap $xy; echo "tap $1 at $xy"; sleep 0.8
}

hide_keyboard() {
  if adb shell dumpsys input_method | grep -q "mInputShown=true"; then adb shell input keyevent KEYCODE_BACK; sleep 0.8; fi
}

# type_id ID TEXT [clear]: taps a field, optionally empties it, types, then closes the keyboard.
type_id() {
  tap_id "$1" || return 1
  if [ -n "${3:-}" ]; then
    adb shell input keyevent KEYCODE_MOVE_END
    for n in 1 2 3 4 5 6 7 8; do adb shell input keyevent KEYCODE_DEL; done
  fi
  adb shell input text "$2"; echo "typed '$2' into $1"
  hide_keyboard
}

expect_text() {
  if [ -z "$(pos_text "$1")" ]; then fail "text '$1' not on screen ($2)"; else echo "seen '$1'"; fi
}

alive() {
  if [ "$(adb get-state 2>/dev/null | tr -d '\r')" != "device" ]; then echo "EMULATOR GONE at: $1"; exit 1; fi
  if ! adb shell pidof $PKG >/dev/null 2>&1; then fail "app not running at: $1"; fi
}

if [ -f fitcoach-previous.apk ]; then
  echo "Starting on the previous build to test the upgrade"
  adb install -r fitcoach-previous.apk || { echo "previous install failed"; exit 1; }
  UPGRADE=1
else
  adb install -r fitcoach-uitest.apk || { echo "install failed"; exit 1; }
  UPGRADE=0
fi
adb shell pm grant $PKG android.permission.POST_NOTIFICATIONS 2>/dev/null || true
adb logcat -c; adb logcat -v time '*:W' > "$OUT/logcat.txt" 2>&1 &
adb shell cmd uimode night no

# ---- 1. First run: onboarding -------------------------------------------------------------
adb shell am start -W -n $PKG/.MainActivity; sleep 3
alive "launch"; shot 01_welcome
expect_text "FitCoach" "welcome card"
type_id f_name "Abeer"
tap_id next; sleep 1

# About you: try to continue empty first, which must show errors.
tap_id next; sleep 0.6; shot 02a_about_errors
[ -n "$(pos_id error)" ] || fail "no validation error on an empty About step"
tap_id sex_MALE
type_id f_age 30
type_id f_height 180
type_id f_weight 104
type_id f_target 92
type_id f_weeks 16 clear
shot 02b_about_filled
tap_id next; sleep 1

# Body measurements: waist and neck give the tape body-fat estimate.
type_id f_waist 110
type_id f_neck 42
type_id f_chest 112
shot 03_body
expect_text "Estimated body fat" "navy estimate"
tap_id next; sleep 1

# Training and running: 3 gym days, 3 run days.
tap_id exp_INTERMEDIATE
tap_id life_DESK
type_id f_steps 7000 clear
tap_id gym_Mon; tap_id gym_Wed; tap_id gym_Fri
type_id f_gymmin 80 clear
tap_id run_Tue; tap_id run_Thu; tap_id run_Sat
type_id f_runkm 12
type_id f_5k "32:30"
shot 04_training
tap_id next; sleep 1

shot 05_health
tap_id next; sleep 1
tap_id eq_all; shot 06_equipment
tap_id next; sleep 1
shot 07_food
tap_id next; sleep 1
shot 08_goals
tap_id next; sleep 1.5
alive "plan step"
shot 09_plan_top
[ -n "$(pos_id plan_kcal)" ] || fail "plan calories missing"
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 09_plan_middle
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 09_plan_bottom
tap_id finish; sleep 2.5
alive "after onboarding"

# ---- 2. Home and logging -----------------------------------------------------------------------
shot 10_home
expect_text "Log weight" "home weight card"
tap_id log_weight; sleep 0.8
type_id f_logweight 103.6
shot 11_weight_dialog
tap_id save_weight; sleep 1.5
shot 12_home_after_weight

# ---- Upgrade: install this build over the previous one; everything entered must still be there ----
if [ "$UPGRADE" = "1" ]; then
  adb install -r fitcoach-uitest.apk || { fail "upgrade install failed"; exit 1; }
  adb shell am start -W -n $PKG/.MainActivity; sleep 4
  alive "after upgrade"
  shot 12b_after_upgrade
  expect_text "Log weight" "home after upgrade (onboarding kept)"
  tap_id tab_progress; sleep 1
  # The weigh-in list sits below the reports, photos and measurements: scroll to it.
  xy=""; for n in $(seq 1 10); do xy=$(pos_text "103.6 kg"); [ -n "$xy" ] && break; adb shell input swipe 540 1700 540 900 300; sleep 0.7; done
  if [ -n "$xy" ]; then echo "seen '103.6 kg' after upgrade"; shot 12c_weighin_after_upgrade; else fail "weigh-in not kept after upgrade"; fi
  tap_id tab_home; sleep 1
fi
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 13_home_lower

# ---- 2b. Food logging -----------------------------------------------------------------------------
adb shell am start --activity-single-top -n $PKG/.MainActivity --es set_claude_key test-key; sleep 2
tap_id tab_food; sleep 1.2
shot 14_food_empty
tap_id add_BREAKFAST; sleep 1
shot 15_add_food
type_id food_search roti; sleep 1.2
shot 16_search_roti
tap_id food_roti; sleep 1
type_id f_amount 2 clear
shot 17_portion_two_roti
tap_id add_portion; sleep 1.5
expect_text "238" "two rotis = 238 kcal"
shot 18_food_after_roti

tap_id add_LUNCH; sleep 1
type_id food_search biryani; sleep 1.2
tap_id food_chicken_biryani; sleep 1
tap_id add_portion; sleep 1.5
tap_id water_250; sleep 0.5; tap_id water_250; sleep 0.8
shot 19_food_lunch_water

# Save lunch as a meal and add it again at dinner.
tap_id savemeal_LUNCH; sleep 1
shot 20a_save_meal_dialog
tap_id save_meal_confirm; sleep 1
tap_id add_DINNER; sleep 1
tap_id act_saved; sleep 1
shot 20b_saved_meals
xy=$(pos_text "My lunch"); if [ -n "$xy" ]; then adb shell input tap $xy; sleep 1.5; else fail "saved meal not listed"; fi
shot 20c_dinner_from_saved

# Change the amount of a logged item.
# Scroll until the row sits in the middle of the screen, clear of the tab bar, then tap it.
xy=""
for n in $(seq 1 8); do
  xy=$(pos_text "≈ Roti")
  y=${xy#* }
  if [ -n "$xy" ] && [ "$y" -gt 300 ] && [ "$y" -lt 1900 ]; then break; fi
  xy=""; adb shell input swipe 540 1500 540 1000 300; sleep 0.8
done
if [ -n "$xy" ]; then adb shell input tap $xy; sleep 1; shot 21a_edit_item; type_id f_editgrams 120 clear; tap_id save_grams; sleep 1; else fail "logged roti row not found"; fi
expect_text "≈ Roti / chapati (whole wheat)" "edited row still there"
shot 21b_after_edit

# Custom food.
tap_id add_SNACK; sleep 1
tap_id act_custom; sleep 1
type_id c_name "Protein%sbar"
type_id c_grams 60 clear
type_id c_kcal 220
type_id c_protein 20
shot 22a_custom_food
tap_id c_save; sleep 1.5
tap_id add_portion; sleep 1.5
shot 22b_after_custom

# Barcode by typing (Open Food Facts). Online: a failure is logged, not counted.
tap_id add_SNACK; sleep 1
tap_id type_barcode; sleep 1
type_id f_barcode 3017620422003
tap_id lookup_barcode; sleep 6
shot 23_barcode_result
if [ -n "$(pos_id add_portion)" ]; then tap_id add_portion; sleep 1.5; else echo "NOTE: barcode lookup did not open a portion (network?)"; adb shell input keyevent KEYCODE_BACK; sleep 1; fi

# USDA search with the shared demo key. Online and rate-limited: logged, not counted.
tap_id add_SNACK; sleep 1
type_id food_search "apple%sraw"; sleep 1
tap_id search_usda; sleep 8
shot 24_usda_results
if [ -n "$(pos_text "USDA FOODDATA CENTRAL")" ]; then echo "seen USDA results"; else echo "NOTE: no USDA results (network or demo key limit)"; fi
adb shell input keyevent KEYCODE_BACK; sleep 1

# Meal photo with the test picture and the canned test estimate (no real API call in the test build).
tap_id add_DINNER; sleep 1
tap_id act_photo; sleep 1.2
shot 25a_photo_screen
tap_id sample_photo; sleep 1
tap_id estimate; sleep 2
shot 25b_photo_estimate
center_id p_grams_1
type_id p_grams_1 120 clear
shot 25c_photo_corrected
center_id save_photo
tap_id save_photo; sleep 1.5
[ -z "$(pos_id save_photo)" ] || fail "photo items not saved"
shot 26_food_full_day
adb shell input swipe 540 1700 540 500 300; sleep 0.8; shot 27_food_lower
adb shell input swipe 540 1700 540 500 300; sleep 0.8; shot 28_food_report

# ---- 2c. Reminders, keys and backup pages ---------------------------------------------------------------
tap_id tab_home; sleep 1; shot 29_home_with_food
tap_id open_settings; sleep 1
tap_id open_reminders; sleep 1.2
shot 30_reminders
adb shell input swipe 540 1700 540 600 300; sleep 0.8; shot 30b_reminders_lower
adb shell input keyevent KEYCODE_BACK; sleep 1
tap_id open_ai; sleep 1
shot 31_ai_settings
adb shell input keyevent KEYCODE_BACK; sleep 1
tap_id open_backup; sleep 1
type_id f_backup_pass "testpass123"
type_id f_backup_pass2 "testpass123"
shot 32_backup
tap_id make_backup; sleep 3
shot 32b_backup_picker
xy=$(pos_text "SAVE"); [ -z "$xy" ] && xy=$(pos_text "Save")
if [ -n "$xy" ]; then adb shell input tap $xy; sleep 3; shot 32c_backup_done; else echo "NOTE: file picker save button not found"; adb shell input keyevent KEYCODE_BACK; sleep 1; fi
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1

# Fire the evening review and a water reminder now, and check the notifications exist.
adb shell am start --activity-single-top -n $PKG/.MainActivity --es fire_reminder EVENING; sleep 3
adb shell am start --activity-single-top -n $PKG/.MainActivity --es fire_reminder WATER; sleep 3
adb shell dumpsys notification --noredact > "$OUT/notifications.txt" 2>&1
if grep -q "Evening review" "$OUT/notifications.txt"; then echo "seen evening notification"; else fail "evening notification not posted"; fi
adb shell cmd statusbar expand-notifications; sleep 1.5; shot 33_notifications; adb shell cmd statusbar collapse; sleep 1

# ---- 3. Every tab --------------------------------------------------------------------------------
for t in food train activity progress coach; do
  tap_id tab_$t; sleep 1.2; alive "tab $t"; shot "20_tab_$t"
  adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot "20_tab_${t}_lower"
done
tap_id tab_food; sleep 1
[ -n "$(pos_id food_targets)" ] || fail "food targets card missing"

# ---- 3b. Watch data through Health Connect ----------------------------------------------------------
tap_id tab_activity; sleep 2
shot 34_activity_not_connected
expect_text "Watch not connected" "Health Connect status before access"
# Grant read access (and, in this test build only, write access) as the person would in Health Connect.
for p in READ_STEPS READ_DISTANCE READ_ACTIVE_CALORIES_BURNED READ_TOTAL_CALORIES_BURNED READ_HEART_RATE READ_RESTING_HEART_RATE \
         READ_EXERCISE READ_SLEEP READ_OXYGEN_SATURATION READ_WEIGHT WRITE_STEPS WRITE_DISTANCE WRITE_ACTIVE_CALORIES_BURNED \
         WRITE_HEART_RATE WRITE_RESTING_HEART_RATE WRITE_EXERCISE WRITE_SLEEP WRITE_OXYGEN_SATURATION; do
  adb shell pm grant $PKG android.permission.health.$p 2>&1 | head -1
done
adb shell am start --activity-single-top -n $PKG/.MainActivity --ez seed_health true; sleep 15
grep -E "seed_health|sync after seed|FitCoachDiag" "$OUT/logcat.txt" | tail -24
tap_id tab_home; sleep 1; tap_id tab_activity; sleep 4
alive "activity after import"
shot 35_activity_connected
expect_text "Connected to Health Connect" "connected status"
[ -n "$(pos_id readiness)" ] || fail "recovery advice missing"
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 36_activity_today
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 37_activity_sleep
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 38_activity_trends
tap_id trend_30; sleep 1; shot 38b_activity_trends_30; tap_id trend_7; sleep 0.5
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 39_activity_workouts
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 39b_activity_workouts_more
# How-I-feel check-in on the recovery card.
for n in 1 2 3 4 5 6; do adb shell input swipe 540 700 540 1700 200; done; sleep 0.5
if [ -z "$(pos_id ci_energy_2)" ]; then tap_id ci_open; fi
tap_id ci_energy_2; tap_id ci_sore_4; tap_id ci_stress_3
tap_id ci_save; sleep 1.5
shot 40_activity_checkin
tap_id hc_sync; sleep 6
shot 41_activity_resync
tap_id tab_home; sleep 1.5
adb shell input swipe 540 1700 540 900 300; sleep 0.8; shot 42_home_with_watch
[ -n "$(pos_id home_readiness)" ] || fail "home readiness missing"

# ---- 3c. Gym programme and workout logging --------------------------------------------------------
tap_id tab_train; sleep 2
alive "train tab"
shot 43_train_top
[ -n "$(pos_id programme_card)" ] || [ -n "$(find_id programme_card)" ] || fail "programme card missing"
expect_text "Full body A/B/C" "3-day programme split"
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 44_train_week
tap_id prog_day_0; sleep 1; shot 45_train_programme
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 46_train_running
adb shell input swipe 540 1700 540 700 300; sleep 0.8; shot 47_train_strength_empty
# A workout, opened through the test hook so it works on any weekday.
adb shell am start --activity-single-top -n $PKG/.MainActivity --ez start_test_session true; sleep 3
alive "session"
shot 48_session_start
type_id set_0_0_kg 60 clear; type_id set_0_0_reps 10
tap_id set_0_0_ok; sleep 1.5
[ -n "$(pos_id rest_timer)" ] || fail "rest timer did not start"
shot 49_session_rest_timer
tap_id skip_rest; sleep 0.5
type_id set_0_1_kg 60 clear; type_id set_0_1_reps 10
tap_id set_0_1_ok; sleep 1; tap_id skip_rest; sleep 0.5
shot 50_session_two_sets
# Swap the second exercise for today.
tap_id swap_1; sleep 1.2
shot 51_swap_dialog
dump; alt=$(python3 -c "
import re,sys
x=open('$OUT/ui.xml').read()
m=re.search(r'resource-id=\"(alt_[a-z0-9_]+)\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]', x)
print(f'{(int(m[2])+int(m[4]))//2} {(int(m[3])+int(m[5]))//2}' if m else '')")
if [ -n "$alt" ]; then adb shell input tap $alt; sleep 0.6; tap_id swap_confirm; sleep 1.5; else fail "no alternatives listed"; adb shell input keyevent KEYCODE_BACK; fi
shot 52_after_swap
type_id set_1_0_kg 20 clear; type_id set_1_0_reps 12
tap_id set_1_0_ok; sleep 1; tap_id skip_rest; sleep 0.5
tap_id finish_session; sleep 1
shot 53_finish_dialog
tap_id rpe_7; tap_id finish_confirm; sleep 2
alive "after finish"
shot 54_train_after_workout
# Second time: the suggestion must use last time's sets (held at 60 kg because recovery is low in the test data).
adb shell am start --activity-single-top -n $PKG/.MainActivity --ez start_test_session true; sleep 3
shot 55_session_second_time
dump
if grep -q "60 kg" "$OUT/ui.xml"; then echo "seen progression suggestion at 60 kg"; else fail "progression suggestion missing"; fi
tap_id finish_session; sleep 1; tap_id discard_session; sleep 1.5
# Exercise page and library.
tap_id tab_train; sleep 1
tap_id prog_day_0; sleep 1
xy=$(pos_text "Barbell back squat"); [ -n "$xy" ] && { adb shell input tap $xy; sleep 1.5; shot 56_exercise_detail; adb shell input swipe 540 1700 540 600 300; sleep 0.8; shot 57_exercise_history; adb shell input keyevent KEYCODE_BACK; sleep 1; } || fail "programme exercise not listed"
tap_id open_library; sleep 1.2; shot 58_library
tap_id grp_LEGS; sleep 0.8; shot 59_library_legs
adb shell input keyevent KEYCODE_BACK; sleep 1

# ---- 4. Measurements -----------------------------------------------------------------------------
tap_id tab_progress; sleep 1
tap_id add_measurement; sleep 1
shot 30_measurement_form
tap_id save_measurement; sleep 0.6
shot 30b_measurement_empty_error
type_id m_waist 108.5
type_id m_neck 42
tap_id save_measurement; sleep 1.5
alive "after measurement"
shot 31_progress_with_measurement

# ---- 5. Settings ---------------------------------------------------------------------------------
tap_id tab_home; sleep 1
tap_id open_settings; sleep 1
shot 40_settings
tap_id recalculate; sleep 1.5
shot 41_settings_recalculated
tap_id set_units_imperial; sleep 1
shot 42_settings_imperial
tap_id set_units_metric; sleep 1

# Edit profile: walk through and save without changes.
tap_id edit_profile; sleep 1.2
shot 43_edit_about
for i in 1 2 3 4 5 6; do tap_id next; sleep 0.8; done
shot 44_edit_plan
tap_id finish; sleep 1.5
alive "after edit"
shot 45_settings_after_edit
adb shell input keyevent KEYCODE_BACK; sleep 1

# ---- 6. Demo history (test build only) and charts -----------------------------------------------
adb shell am force-stop $PKG
adb shell am start -W -n $PKG/.MainActivity --ez seed_demo true; sleep 4
alive "demo launch"
shot 50_home_demo
adb shell input swipe 540 1700 540 600 300; sleep 0.8; shot 51_home_demo_chart
tap_id tab_progress; sleep 1.2
shot 52_progress_demo
[ -n "$(pos_id weight_chart)" ] || fail "weight chart missing with demo history"

# ---- 6b. Reports, body photos and measurements (Phase 5) ------------------------------------------
# Test build only: two dated photo sets, 3 weeks of food history, two tape measurements, targets 21 days old.
adb shell am start --activity-single-top -n $PKG/.MainActivity --ez seed_photos true --ez seed_history true; sleep 5
tap_id tab_home; sleep 1; tap_id tab_progress; sleep 1.5
shot 62_progress_top
tap_id open_week_report; sleep 3
alive "weekly report"
shot 63_report_week
[ -n "$(pos_id report_summary)" ] || fail "report summary missing"
find_id report_nutrition >/dev/null && shot 64_report_nutrition || fail "report nutrition missing"
find_id report_activity >/dev/null && shot 65_report_activity || fail "report activity missing"
for n in 1 2 3 4 5 6; do adb shell input swipe 540 700 540 1700 200; done; sleep 0.5
tap_id report_prev; sleep 3
shot 66_report_last_week
center_id report_nutrition; sleep 0.5; shot 66b_report_last_week_food
dump; if grep -q 'text="7 of 7"' "$OUT/ui.xml"; then echo "seen 7 of 7 days logged last week"; else fail "last week's seeded food not counted"; fi
for n in 1 2 3 4 5 6; do adb shell input swipe 540 700 540 1700 200; done; sleep 0.5
tap_id rkind_MONTH; sleep 3; shot 67_report_month
find_id report_ask >/dev/null || fail "discuss-with-coach button missing"
adb shell input keyevent KEYCODE_BACK; sleep 1

tap_id open_photos; sleep 1.5
alive "photos"
shot 68_photos
tap_id pose_BACK; tap_id sample_body; sleep 1
shot 69_photo_pending
tap_id save_body_photo; sleep 2.5
[ -z "$(pos_id save_body_photo)" ] || fail "body photo not saved"
shot 70_photos_saved
find_id thumb_BACK_$(( $(date +%s) / 86400 )) >/dev/null || echo "NOTE: back thumbnail id not matched (time zone), checking text"
tap_id open_compare; sleep 2
alive "compare"
shot 71_compare
expect_text "28 days apart" "comparison of the seeded dates"
tap_id cmp_pose_SIDE; sleep 1.5; shot 72_compare_side
xy=$(find_id fade_slider); if [ -n "$xy" ]; then x=${xy% *}; y=${xy#* }; adb shell input tap $((x + 300)) $y; sleep 1; shot 73_compare_fade; else fail "fade slider missing"; fi
adb shell input keyevent KEYCODE_BACK; sleep 1
xy=$(find_id thumb_FRONT_$(( $(date +%s) / 86400 - 28 ))); if [ -n "$xy" ]; then adb shell input tap $xy; sleep 1.5; shot 74_photo_view; tap_id close_photo; sleep 0.8; else echo "NOTE: older front thumbnail not found by id"; fi
adb shell input keyevent KEYCODE_BACK; sleep 1
find_id measure_card >/dev/null; center_id mrow_waist; sleep 0.5
shot 75_measurement_comparison
[ -n "$(pos_id mrow_waist)" ] || fail "waist comparison row missing"
find_id measure_chart >/dev/null && shot 75b_measurement_chart || fail "measurement chart missing"

# ---- 6c. Coach: briefings, target check, chat (Phase 6) ------------------------------------------------
tap_id tab_coach; sleep 3
alive "coach"
shot 76_coach_top
find_id briefing_card >/dev/null || fail "morning briefing missing"
find_id review_card >/dev/null || fail "evening review missing"
shot 76b_coach_cards
# With 21 days at 2,700 kcal and the demo trend falling, the check must suggest a higher target.
if find_id accept_target >/dev/null; then
  center_id target_check; shot 77_target_suggestion
  tap_id accept_target; sleep 3
  shot 78_target_accepted
  find_id target_note >/dev/null && expect_text "Targets were set today" "target check after accepting" || fail "target note missing after accepting"
else
  fail "no target suggestion with three weeks of history"; center_id target_check; shot 77_target_check_none
fi
tap_id tab_home; sleep 1.5; shot 79_home_new_target; tap_id tab_coach; sleep 2
tap_id show_context; sleep 3
alive "context page"
shot 80_context
expect_text "NOW:" "data sent to the coach"
dump; if grep -q "TARGETS" "$OUT/ui.xml" && grep -q "Adapted to your intake" "$OUT/ui.xml"; then echo "seen targets and the accepted change in the coach data"; else fail "coach data incomplete"; fi
adb shell input keyevent KEYCODE_BACK; sleep 1.5
tap_id coach_allow; sleep 1.5
shot 81_coach_allowed
tap_id q_0; sleep 4
alive "chat"
shot 82_chat_first_reply
expect_text "Test reply from the coach" "coach reply (test key)"
type_id chat_input "How%smuch%sprotein%sis%sleft?"
tap_id chat_send; sleep 4
shot 83_chat_second_reply
[ -n "$(pos_id msg_assistant 1)" ] || fail "second coach reply missing"
tap_id clear_chat; sleep 1; tap_id confirm; sleep 1.5
[ -z "$(pos_id msg_assistant)" ] || fail "chat not cleared"
adb shell input keyevent KEYCODE_BACK; sleep 1
tap_id coach_revoke; sleep 1
find_id coach_allow >/dev/null || fail "sharing not switched off"
shot 84_coach_revoked

# Morning briefing and weekly report notifications, and the report opening from its notification.
adb shell am start --activity-single-top -n $PKG/.MainActivity --es fire_reminder MORNING; sleep 4
adb shell am start --activity-single-top -n $PKG/.MainActivity --es fire_reminder WEEKLY; sleep 5
adb shell dumpsys notification --noredact > "$OUT/notifications2.txt" 2>&1
if grep -q "Morning briefing" "$OUT/notifications2.txt"; then echo "seen morning briefing notification"; else fail "morning briefing not posted"; fi
if grep -q "Weekly report" "$OUT/notifications2.txt"; then echo "seen weekly report notification"; else fail "weekly report not posted"; fi
adb shell cmd statusbar expand-notifications; sleep 1.5; shot 85_notifications_coach; adb shell cmd statusbar collapse; sleep 1
adb shell am start --activity-single-top -n $PKG/.MainActivity --es open report --es meal -1; sleep 3
shot 86_report_from_notification
[ -n "$(pos_id report_summary)" ] || fail "report did not open from its notification"
adb shell input keyevent KEYCODE_BACK; sleep 1

# ---- 6d. Backup round trip with photos (test build: export, read and restore in memory) ----------------
adb shell am start --activity-single-top -n $PKG/.MainActivity --ez backup_roundtrip true; sleep 12
if grep -q "backup roundtrip ok" "$OUT/logcat.txt"; then grep "backup roundtrip" "$OUT/logcat.txt" | tail -1; else fail "backup round trip"; grep "backup roundtrip" "$OUT/logcat.txt" | tail -2; fi
tap_id tab_progress; sleep 2; shot 87_progress_after_restore
[ -n "$(find_id photos_card)" ] || fail "photos card missing after restore"

# ---- 7. Dark mode --------------------------------------------------------------------------------
adb shell cmd uimode night yes; sleep 2
tap_id tab_home; sleep 1; shot 60_dark_home
tap_id tab_food; sleep 1; shot 61_dark_food
tap_id tab_coach; sleep 2; shot 62_dark_coach
tap_id tab_progress; sleep 1.5; shot 63_dark_progress
adb shell cmd uimode night no; sleep 1

# ---- 8. Crash check ------------------------------------------------------------------------------
kill %1 2>/dev/null
# Only FitCoach's own crashes count: the emulator's preinstalled apps sometimes crash on their own.
if grep -A1 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -q "Process: $PKG"; then
  fail "app crashed"
  grep -A30 "FATAL EXCEPTION" "$OUT/logcat.txt" | grep -A28 "Process: $PKG" | head -60
fi
rm -f "$OUT/ui.xml"
echo "UI TEST DONE with $FAILS failed checks"
[ "$FAILS" -eq 0 ]
