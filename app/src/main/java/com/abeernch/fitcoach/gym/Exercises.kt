package com.abeernch.fitcoach.gym

/** Muscle groups for browsing the library. */
enum class Group(val label: String) {
    CHEST("Chest"), BACK("Back"), SHOULDERS("Shoulders"), BICEPS("Biceps"), TRICEPS("Triceps"),
    LEGS("Legs"), GLUTES("Glutes"), CORE("Core"), FULL_BODY("Full body"), CARDIO("Cardio"),
}

/** The movement an exercise trains. A programme is built from patterns; any exercise of the pattern fits the slot. */
enum class Pattern(val label: String) {
    SQUAT("Squat"), HINGE("Hip hinge"), LUNGE("Single-leg"), H_PUSH("Horizontal push"), V_PUSH("Overhead push"),
    H_PULL("Row"), V_PULL("Vertical pull"), CHEST_ISO("Chest fly"), SIDE_DELT("Side delts"), REAR_DELT("Rear delts"),
    BICEPS("Biceps"), TRICEPS("Triceps"), QUAD_ISO("Quads"), HAM_ISO("Hamstrings"), GLUTE("Glutes"), CALVES("Calves"),
    CORE_STABLE("Core stability"), CORE_FLEX("Core flexion"), CARRY("Carry"), CARDIO("Cardio"),
}

enum class Kind { COMPOUND, ISOLATION, BODYWEIGHT, CARDIO }

/** Joints an exercise loads heavily. Matched against the injuries typed in onboarding. */
enum class Stress(val words: List<String>) {
    KNEE(listOf("knee", "acl", "mcl", "menisc", "patell")),
    BACK(listOf("back", "lumbar", "spine", "disc", "sciatica")),
    SHOULDER(listOf("shoulder", "rotator", "cuff", "impingement")),
    ELBOW(listOf("elbow", "tennis", "golfer")),
    WRIST(listOf("wrist", "carpal")),
}

data class Exercise(
    val id: String,
    val name: String,
    val group: Group,
    val pattern: Pattern,
    val kind: Kind,
    /** Equipment needed: any one of these sets, all of it present. Empty list = no equipment. */
    val needs: List<Set<String>>,
    val primary: String,
    val stress: Set<Stress> = emptySet(),
    val steps: String,
    val cues: List<String>,
    val mistakes: List<String>,
    /** Load step for progression, kg. 0 = bodyweight (progress by reps). Dumbbells are per hand. */
    val increment: Double = 2.5,
    val unilateral: Boolean = false,
)

fun Exercise.available(equipment: Set<String>): Boolean = needs.isEmpty() || needs.any { equipment.containsAll(it) }

private const val DB = "dumbbells"
private const val BB = "barbell"
private const val RACK = "rack"
private const val BENCH = "bench"
private const val CABLE = "cable"
private const val LAT = "latpulldown"
private const val LEGPRESS = "legpress"
private const val SMITH = "smith"
private const val MACH = "machines"
private const val PULLUP = "pullupbar"
private const val DIP = "dipstation"
private const val KB = "kettlebells"
private const val BANDS = "bands"

private fun ex(
    id: String, name: String, group: Group, pattern: Pattern, kind: Kind, needs: List<Set<String>>, primary: String,
    stress: Set<Stress> = emptySet(), steps: String, cues: List<String>, mistakes: List<String>, inc: Double = 2.5, uni: Boolean = false,
) = Exercise(id, name, group, pattern, kind, needs, primary, stress, steps, cues, mistakes, inc, uni)

/** The library. Ids never change, because logged sets point at them. */
val EXERCISES: List<Exercise> = listOf(
    // Chest
    ex("bb_bench", "Barbell bench press", Group.CHEST, Pattern.H_PUSH, Kind.COMPOUND, listOf(setOf(BB, BENCH)), "Chest, front delts, triceps", setOf(Stress.SHOULDER),
        "Lie with eyes under the bar, feet flat. Grip a little wider than shoulders, lower the bar to mid-chest, press back up over the shoulders.",
        listOf("Shoulder blades pulled back and down", "Forearms vertical at the bottom"), listOf("Bouncing the bar off the chest", "Elbows flared straight out to 90°")),
    ex("db_bench", "Dumbbell bench press", Group.CHEST, Pattern.H_PUSH, Kind.COMPOUND, listOf(setOf(DB, BENCH)), "Chest, front delts, triceps",
        steps = "Lie on a flat bench with a dumbbell in each hand over the chest. Lower to the sides of the chest, then press up and slightly together.",
        cues = listOf("Elbows about 45° from the body", "Control the last third of the descent"), mistakes = listOf("Dropping the dumbbells too low and losing tension", "Clanking the dumbbells at the top"), inc = 2.0),
    ex("incline_db", "Incline dumbbell press", Group.CHEST, Pattern.H_PUSH, Kind.COMPOUND, listOf(setOf(DB, BENCH)), "Upper chest, front delts",
        steps = "Set the bench to 30°. Press the dumbbells from the upper chest to straight arms above the shoulders.",
        cues = listOf("Keep the shoulder blades on the bench", "Wrists stacked over elbows"), mistakes = listOf("Bench set too steep (turns into a shoulder press)", "Arching the lower back off the bench"), inc = 2.0),
    ex("machine_chest", "Machine chest press", Group.CHEST, Pattern.H_PUSH, Kind.COMPOUND, listOf(setOf(MACH)), "Chest, triceps",
        steps = "Set the seat so the handles line up with mid-chest. Press forward to almost straight arms, return slowly.",
        cues = listOf("Back flat against the pad", "Slow return, 2 to 3 seconds"), mistakes = listOf("Seat too low or high", "Locking the elbows hard")),
    ex("smith_bench", "Smith machine bench press", Group.CHEST, Pattern.H_PUSH, Kind.COMPOUND, listOf(setOf(SMITH, BENCH)), "Chest, triceps", setOf(Stress.SHOULDER),
        "Place the bench so the bar lands on mid-chest. Unhook, lower under control, press up.",
        listOf("Bench position checked before loading", "Shoulder blades squeezed together"), listOf("Bar touching the neck or belly", "Bouncing at the bottom")),
    ex("pushup", "Push-up", Group.CHEST, Pattern.H_PUSH, Kind.BODYWEIGHT, emptyList(), "Chest, triceps, core", setOf(Stress.WRIST),
        "Hands under the shoulders, body in a straight line. Lower the chest to just above the floor and push back up.",
        listOf("Squeeze glutes and brace the belly", "Elbows about 45° from the body"), listOf("Hips sagging", "Half reps"), inc = 0.0),
    ex("cable_fly", "Cable fly", Group.CHEST, Pattern.CHEST_ISO, Kind.ISOLATION, listOf(setOf(CABLE)), "Chest",
        steps = "Set the pulleys at shoulder height. Step forward, slight bend in the elbows, bring the handles together in front of the chest.",
        cues = listOf("Elbow angle stays fixed", "Squeeze for a second at the front"), mistakes = listOf("Turning it into a press", "Going too heavy and losing the stretch")),
    ex("db_fly", "Dumbbell fly", Group.CHEST, Pattern.CHEST_ISO, Kind.ISOLATION, listOf(setOf(DB, BENCH)), "Chest", setOf(Stress.SHOULDER),
        "Lie on a bench with dumbbells over the chest, palms facing. Open the arms wide with soft elbows, then bring them back up.",
        listOf("Stop when you feel a stretch, not pain", "Arc like hugging a tree"), listOf("Straight, locked arms", "Lowering far below the bench"), inc = 1.0),
    ex("pec_deck", "Pec deck", Group.CHEST, Pattern.CHEST_ISO, Kind.ISOLATION, listOf(setOf(MACH)), "Chest",
        steps = "Sit with the handles at chest height. Bring the arms together in front, then open slowly.",
        cues = listOf("Chest up, shoulders down", "Slow on the way back"), mistakes = listOf("Shrugging", "Letting the weight stack slam")),
    ex("dips", "Dips", Group.CHEST, Pattern.H_PUSH, Kind.BODYWEIGHT, listOf(setOf(DIP)), "Lower chest, triceps", setOf(Stress.SHOULDER, Stress.ELBOW),
        "Support yourself on the bars, lean slightly forward and lower until the upper arms are about parallel, then press up.",
        listOf("Shoulders away from the ears", "Controlled depth"), listOf("Going too deep with pain at the front of the shoulder", "Swinging"), inc = 0.0),

    // Back
    ex("lat_pulldown", "Lat pulldown", Group.BACK, Pattern.V_PULL, Kind.COMPOUND, listOf(setOf(LAT), setOf(CABLE)), "Lats, biceps",
        steps = "Grip a little wider than shoulders, thighs under the pads. Pull the bar to the upper chest, return with straight arms.",
        cues = listOf("Lead with the elbows down to the ribs", "Chest up, slight lean back"), mistakes = listOf("Pulling behind the neck", "Leaning far back and swinging")),
    ex("pullup", "Pull-up", Group.BACK, Pattern.V_PULL, Kind.BODYWEIGHT, listOf(setOf(PULLUP)), "Lats, biceps",
        steps = "Hang from the bar, hands just outside the shoulders. Pull until the chin clears the bar, lower all the way.",
        cues = listOf("Start by pulling the shoulders down", "Full hang at the bottom"), mistakes = listOf("Kipping", "Half reps"), inc = 0.0),
    ex("assisted_pullup", "Assisted pull-up machine", Group.BACK, Pattern.V_PULL, Kind.COMPOUND, listOf(setOf(MACH)), "Lats, biceps",
        steps = "Kneel on the pad, grip the handles. Pull the chin above the handles and lower slowly. Less assistance weight = harder.",
        cues = listOf("Shoulders down first", "Elbows to the ribs"), mistakes = listOf("Too much assistance for years", "Rushing the descent")),
    ex("band_pulldown", "Band lat pulldown", Group.BACK, Pattern.V_PULL, Kind.ISOLATION, listOf(setOf(BANDS)), "Lats",
        steps = "Anchor a band high. Kneel, grip it with straight arms overhead, pull the elbows down to the sides.",
        cues = listOf("Squeeze the lats at the bottom", "Slow return"), mistakes = listOf("Using the arms only", "Band too light to challenge"), inc = 0.0),
    ex("straight_arm_pulldown", "Straight-arm pulldown", Group.BACK, Pattern.V_PULL, Kind.ISOLATION, listOf(setOf(CABLE)), "Lats",
        steps = "Face a high pulley with a bar or rope, arms nearly straight. Sweep the hands down to the thighs.",
        cues = listOf("Hinge slightly at the hips", "Arms stay long"), mistakes = listOf("Bending the elbows into a pushdown", "Rounding the back")),
    ex("cable_row", "Seated cable row", Group.BACK, Pattern.H_PULL, Kind.COMPOUND, listOf(setOf(CABLE)), "Mid back, lats, biceps",
        steps = "Sit tall with knees slightly bent. Pull the handle to the lower ribs, squeeze the shoulder blades, return with control.",
        cues = listOf("Chest proud, torso still", "Elbows close to the body"), mistakes = listOf("Rocking the torso back and forth", "Shrugging")),
    ex("chest_supported_row", "Chest-supported dumbbell row", Group.BACK, Pattern.H_PULL, Kind.COMPOUND, listOf(setOf(DB, BENCH)), "Mid back, lats",
        steps = "Lie face down on a 30° incline bench. Row the dumbbells up beside the ribs, lower fully.",
        cues = listOf("Chest stays on the pad", "Squeeze the shoulder blades"), mistakes = listOf("Lifting the chest off the bench", "Short range"), inc = 2.0),
    ex("one_arm_row", "One-arm dumbbell row", Group.BACK, Pattern.H_PULL, Kind.COMPOUND, listOf(setOf(DB, BENCH)), "Lats, mid back", setOf(Stress.BACK),
        "One hand and knee on the bench, back flat. Row the dumbbell to the hip, lower with a stretch.",
        listOf("Pull towards the hip, not the chest", "Back flat as a table"), listOf("Twisting the torso to lift", "Rounded back"), inc = 2.0, uni = true),
    ex("bb_row", "Barbell row", Group.BACK, Pattern.H_PULL, Kind.COMPOUND, listOf(setOf(BB)), "Mid back, lats, lower back", setOf(Stress.BACK),
        "Hinge to about 45° with a flat back. Row the bar to the lower ribs, lower under control.",
        listOf("Brace hard before each rep", "Hips stay still"), listOf("Standing up as you row", "Rounding the lower back")),
    ex("machine_row", "Machine row", Group.BACK, Pattern.H_PULL, Kind.COMPOUND, listOf(setOf(MACH)), "Mid back, lats",
        steps = "Chest against the pad, grip the handles. Pull back until the elbows pass the body, return slowly.",
        cues = listOf("Lead with the elbows", "Pause at the back"), mistakes = listOf("Seat too high", "Jerking the weight")),
    ex("inverted_row", "Inverted row", Group.BACK, Pattern.H_PULL, Kind.BODYWEIGHT, listOf(setOf(SMITH), setOf(BB, RACK)), "Mid back, biceps",
        steps = "Set a bar at hip height. Hang underneath with a straight body, pull the chest to the bar.",
        cues = listOf("Body rigid like a plank", "Squeeze the shoulder blades"), mistakes = listOf("Hips sagging", "Chin poking forward"), inc = 0.0),
    ex("band_row", "Band row", Group.BACK, Pattern.H_PULL, Kind.ISOLATION, listOf(setOf(BANDS)), "Mid back",
        steps = "Anchor the band at chest height. Row the handles to the ribs and return slowly.",
        cues = listOf("Shoulders down", "Pause at the back"), mistakes = listOf("Leaning back", "Too little tension"), inc = 0.0),

    // Shoulders
    ex("db_shoulder_press", "Seated dumbbell shoulder press", Group.SHOULDERS, Pattern.V_PUSH, Kind.COMPOUND, listOf(setOf(DB, BENCH)), "Front and side delts, triceps", setOf(Stress.SHOULDER),
        "Sit upright with dumbbells at shoulder height. Press overhead until the arms are straight, lower to ear level.",
        listOf("Ribs down, no big arch", "Forearms vertical"), listOf("Arching the lower back", "Lowering too far behind the head"), inc = 2.0),
    ex("ohp", "Standing barbell overhead press", Group.SHOULDERS, Pattern.V_PUSH, Kind.COMPOUND, listOf(setOf(BB, RACK)), "Delts, triceps, core", setOf(Stress.SHOULDER, Stress.BACK),
        "Unrack at the collarbones. Squeeze glutes, press the bar straight up, moving the head back then through.",
        listOf("Glutes and belly tight", "Bar travels in a straight line"), listOf("Leaning back into a standing bench press", "Pressing in front of the face")),
    ex("machine_shoulder_press", "Machine shoulder press", Group.SHOULDERS, Pattern.V_PUSH, Kind.COMPOUND, listOf(setOf(MACH)), "Delts, triceps",
        steps = "Set the seat so the handles start at shoulder height. Press up, lower under control.",
        cues = listOf("Back against the pad", "Don't lock out hard"), mistakes = listOf("Seat too low", "Shrugging the shoulders up")),
    ex("pike_pushup", "Pike push-up", Group.SHOULDERS, Pattern.V_PUSH, Kind.BODYWEIGHT, emptyList(), "Delts, triceps", setOf(Stress.WRIST, Stress.SHOULDER),
        "Hips high in an upside-down V. Bend the elbows to lower the head towards the floor between the hands, press back.",
        listOf("Head goes forward of the hands", "Hips stay high"), listOf("Turning it into a normal push-up", "Flared elbows"), inc = 0.0),
    ex("lateral_raise", "Dumbbell lateral raise", Group.SHOULDERS, Pattern.SIDE_DELT, Kind.ISOLATION, listOf(setOf(DB)), "Side delts",
        steps = "Stand tall with light dumbbells. Raise the arms out to the sides to shoulder height, lower slowly.",
        cues = listOf("Lead with the elbows", "Slight forward lean"), mistakes = listOf("Swinging the body", "Going too heavy"), inc = 1.0),
    ex("cable_lateral", "Cable lateral raise", Group.SHOULDERS, Pattern.SIDE_DELT, Kind.ISOLATION, listOf(setOf(CABLE)), "Side delts",
        steps = "Low pulley, handle in the far hand. Raise the arm out to the side to shoulder height.",
        cues = listOf("Constant tension", "Slow down"), mistakes = listOf("Shrugging", "Turning it into an upright row"), inc = 1.25, uni = true),
    ex("band_lateral", "Band lateral raise", Group.SHOULDERS, Pattern.SIDE_DELT, Kind.ISOLATION, listOf(setOf(BANDS)), "Side delts",
        steps = "Stand on the band, raise the handles out to the sides to shoulder height.",
        cues = listOf("Soft elbows", "Control the way down"), mistakes = listOf("Swinging", "Band too heavy for full range"), inc = 0.0),
    ex("face_pull", "Face pull", Group.SHOULDERS, Pattern.REAR_DELT, Kind.ISOLATION, listOf(setOf(CABLE)), "Rear delts, upper back",
        steps = "Rope at face height. Pull towards the face, hands ending beside the ears, elbows high.",
        cues = listOf("Thumbs point back at the end", "Squeeze the upper back"), mistakes = listOf("Too heavy, leaning back", "Elbows dropping")),
    ex("reverse_fly", "Reverse dumbbell fly", Group.SHOULDERS, Pattern.REAR_DELT, Kind.ISOLATION, listOf(setOf(DB)), "Rear delts",
        steps = "Hinge forward with a flat back. Raise light dumbbells out to the sides, lower slowly.",
        cues = listOf("Soft elbows", "Think 'wide', not 'up'"), mistakes = listOf("Squeezing the shoulder blades too much (turns into a row)", "Heavy swinging"), inc = 1.0),
    ex("reverse_pec_deck", "Reverse pec deck", Group.SHOULDERS, Pattern.REAR_DELT, Kind.ISOLATION, listOf(setOf(MACH)), "Rear delts",
        steps = "Face the machine, handles at shoulder height. Sweep the arms back, return slowly.",
        cues = listOf("Arms long", "Pause at the back"), mistakes = listOf("Shrugging", "Short range")),
    ex("band_pull_apart", "Band pull-apart", Group.SHOULDERS, Pattern.REAR_DELT, Kind.ISOLATION, listOf(setOf(BANDS)), "Rear delts, upper back",
        steps = "Hold a band in front at shoulder height. Pull it apart until it touches the chest.",
        cues = listOf("Straight arms", "Slow return"), mistakes = listOf("Bending the elbows", "Arching the back"), inc = 0.0),

    // Biceps
    ex("db_curl", "Dumbbell curl", Group.BICEPS, Pattern.BICEPS, Kind.ISOLATION, listOf(setOf(DB)), "Biceps",
        steps = "Stand with dumbbells at the sides, palms forward. Curl up without moving the elbows, lower slowly.",
        cues = listOf("Elbows pinned to the sides", "Full straightening at the bottom"), mistakes = listOf("Swinging the body", "Half reps"), inc = 1.0),
    ex("hammer_curl", "Hammer curl", Group.BICEPS, Pattern.BICEPS, Kind.ISOLATION, listOf(setOf(DB)), "Biceps, forearms",
        steps = "Palms facing each other, curl the dumbbells up, lower slowly.",
        cues = listOf("Thumbs up throughout", "Elbows still"), mistakes = listOf("Swinging", "Elbows drifting forward"), inc = 1.0),
    ex("bb_curl", "Barbell curl", Group.BICEPS, Pattern.BICEPS, Kind.ISOLATION, listOf(setOf(BB)), "Biceps", setOf(Stress.WRIST, Stress.ELBOW),
        "Shoulder-width grip, curl the bar to the chest, lower under control.",
        listOf("Upper arms still", "Squeeze at the top"), listOf("Leaning back", "Too heavy, short range")),
    ex("cable_curl", "Cable curl", Group.BICEPS, Pattern.BICEPS, Kind.ISOLATION, listOf(setOf(CABLE)), "Biceps",
        steps = "Low pulley with a bar or rope. Curl up, lower slowly with constant tension.",
        cues = listOf("Elbows by the sides", "Slow negative"), mistakes = listOf("Leaning back", "Elbows coming forward")),
    ex("band_curl", "Band curl", Group.BICEPS, Pattern.BICEPS, Kind.ISOLATION, listOf(setOf(BANDS)), "Biceps",
        steps = "Stand on the band, curl the handles up, lower slowly.", cues = listOf("Elbows still", "Squeeze at the top"), mistakes = listOf("Swinging", "Band too light"), inc = 0.0),

    // Triceps
    ex("pushdown", "Cable triceps pushdown", Group.TRICEPS, Pattern.TRICEPS, Kind.ISOLATION, listOf(setOf(CABLE)), "Triceps",
        steps = "High pulley with a rope or bar. Elbows at the sides, push down to straight arms, return to 90°.",
        cues = listOf("Elbows pinned", "Spread the rope at the bottom"), mistakes = listOf("Leaning over the weight", "Elbows flaring")),
    ex("overhead_ext", "Overhead dumbbell extension", Group.TRICEPS, Pattern.TRICEPS, Kind.ISOLATION, listOf(setOf(DB)), "Triceps (long head)", setOf(Stress.ELBOW, Stress.SHOULDER),
        "Hold one dumbbell overhead with both hands. Lower behind the head by bending the elbows, extend back up.",
        listOf("Elbows point forward", "Ribs down"), listOf("Elbows flaring wide", "Arching the back"), inc = 2.0),
    ex("skull_crusher", "Dumbbell skull crusher", Group.TRICEPS, Pattern.TRICEPS, Kind.ISOLATION, listOf(setOf(DB, BENCH)), "Triceps", setOf(Stress.ELBOW),
        "Lie on a bench, dumbbells above the shoulders. Bend the elbows to lower beside the head, extend back.",
        listOf("Upper arms still", "Slow lowering"), listOf("Elbows drifting", "Too heavy"), inc = 1.0),
    ex("close_pushup", "Close-grip push-up", Group.TRICEPS, Pattern.TRICEPS, Kind.BODYWEIGHT, emptyList(), "Triceps, chest", setOf(Stress.WRIST),
        "Push-up with hands under the shoulders and elbows brushing the sides.",
        listOf("Elbows back, not out", "Straight body"), listOf("Hips sagging", "Hands too close together"), inc = 0.0),
    ex("bench_dip", "Bench dip", Group.TRICEPS, Pattern.TRICEPS, Kind.BODYWEIGHT, listOf(setOf(BENCH)), "Triceps", setOf(Stress.SHOULDER),
        "Hands on a bench behind you, feet forward. Bend the elbows to lower, press back up.",
        listOf("Stay close to the bench", "Shoulders down"), listOf("Going too deep", "Shrugging"), inc = 0.0),

    // Legs
    ex("back_squat", "Barbell back squat", Group.LEGS, Pattern.SQUAT, Kind.COMPOUND, listOf(setOf(BB, RACK)), "Quads, glutes, adductors", setOf(Stress.KNEE, Stress.BACK),
        "Bar on the upper back, feet shoulder-width. Sit down between the hips to at least parallel, drive up.",
        listOf("Brace before each rep", "Knees track over the toes"), listOf("Knees caving in", "Heels lifting"), inc = 5.0),
    ex("goblet_squat", "Goblet squat", Group.LEGS, Pattern.SQUAT, Kind.COMPOUND, listOf(setOf(DB), setOf(KB)), "Quads, glutes", setOf(Stress.KNEE),
        "Hold a dumbbell at the chest. Squat down with the elbows inside the knees, stand up.",
        listOf("Chest up", "Push the knees out"), listOf("Rounding the back at the bottom", "Rising onto the toes"), inc = 2.0),
    ex("leg_press", "Leg press", Group.LEGS, Pattern.SQUAT, Kind.COMPOUND, listOf(setOf(LEGPRESS)), "Quads, glutes",
        steps = "Feet shoulder-width in the middle of the platform. Lower until the knees reach about 90°, press back up.",
        cues = listOf("Lower back stays on the pad", "Push through the whole foot"), mistakes = listOf("Locking the knees hard", "Going so deep the hips roll up"), inc = 5.0),
    ex("smith_squat", "Smith machine squat", Group.LEGS, Pattern.SQUAT, Kind.COMPOUND, listOf(setOf(SMITH)), "Quads, glutes", setOf(Stress.KNEE),
        "Bar on the upper back, feet slightly in front. Squat to parallel, stand up.",
        listOf("Feet a little forward", "Control the descent"), listOf("Feet directly under the bar", "Half reps"), inc = 5.0),
    ex("bw_squat", "Bodyweight squat", Group.LEGS, Pattern.SQUAT, Kind.BODYWEIGHT, emptyList(), "Quads, glutes", setOf(Stress.KNEE),
        "Arms forward, squat down as low as comfortable, stand up.", listOf("Heels down", "Knees over toes"), listOf("Rushing", "Knees caving"), inc = 0.0),
    ex("rdl", "Romanian deadlift", Group.LEGS, Pattern.HINGE, Kind.COMPOUND, listOf(setOf(BB)), "Hamstrings, glutes", setOf(Stress.BACK),
        "Hold the bar at the hips. Push the hips back with soft knees, lower the bar along the legs to mid-shin, stand up.",
        listOf("Bar stays touching the legs", "Flat back throughout"), listOf("Rounding the back", "Squatting it down"), inc = 5.0),
    ex("db_rdl", "Dumbbell Romanian deadlift", Group.LEGS, Pattern.HINGE, Kind.COMPOUND, listOf(setOf(DB)), "Hamstrings, glutes", setOf(Stress.BACK),
        "Dumbbells at the thighs. Hips back, lower along the legs until you feel the hamstrings stretch, stand up.",
        listOf("Hips back, not down", "Neutral neck"), listOf("Rounded back", "Dumbbells drifting away from the legs"), inc = 2.0),
    ex("deadlift", "Deadlift", Group.LEGS, Pattern.HINGE, Kind.COMPOUND, listOf(setOf(BB)), "Glutes, hamstrings, back", setOf(Stress.BACK),
        "Bar over mid-foot. Hinge to grip, flat back, push the floor away and stand tall, lower under control.",
        listOf("Bar close to the body", "Brace before lifting"), listOf("Jerking the bar off the floor", "Rounding the lower back"), inc = 5.0),
    ex("kb_swing", "Kettlebell swing", Group.FULL_BODY, Pattern.HINGE, Kind.COMPOUND, listOf(setOf(KB)), "Glutes, hamstrings, conditioning", setOf(Stress.BACK),
        "Hike the bell between the legs, snap the hips forward to float it to chest height, let it fall back into the hinge.",
        listOf("Power from the hips, not the arms", "Plank at the top"), listOf("Squatting the swing", "Lifting with the arms"), inc = 4.0),
    ex("pull_through", "Cable pull-through", Group.GLUTES, Pattern.HINGE, Kind.COMPOUND, listOf(setOf(CABLE)), "Glutes, hamstrings",
        steps = "Face away from a low pulley, rope between the legs. Hinge back, then drive the hips forward to stand tall.",
        cues = listOf("Arms just hold the rope", "Squeeze the glutes at the top"), mistakes = listOf("Squatting instead of hinging", "Leaning back at the top")),
    ex("walking_lunge", "Dumbbell walking lunge", Group.LEGS, Pattern.LUNGE, Kind.COMPOUND, listOf(setOf(DB)), "Quads, glutes", setOf(Stress.KNEE),
        "Step forward, lower the back knee towards the floor, push through the front foot into the next step.",
        listOf("Tall torso", "Front knee over the foot"), listOf("Short steps that load the knee", "Wobbling hips"), inc = 2.0, uni = true),
    ex("split_squat", "Bulgarian split squat", Group.LEGS, Pattern.LUNGE, Kind.COMPOUND, listOf(setOf(DB, BENCH)), "Quads, glutes", setOf(Stress.KNEE),
        "Back foot on a bench, front foot forward. Lower straight down until the back knee is near the floor, drive up.",
        listOf("Most weight on the front foot", "Torso slightly forward for glutes"), listOf("Front foot too close", "Bouncing"), inc = 2.0, uni = true),
    ex("reverse_lunge", "Reverse lunge", Group.LEGS, Pattern.LUNGE, Kind.COMPOUND, listOf(setOf(DB)), "Quads, glutes",
        steps = "Step back, lower the back knee towards the floor, push through the front heel to return.",
        cues = listOf("Gentler on the knees than forward lunges", "Control each rep"), mistakes = listOf("Leaning forward", "Rushing"), inc = 2.0, uni = true),
    ex("step_up", "Dumbbell step-up", Group.LEGS, Pattern.LUNGE, Kind.COMPOUND, listOf(setOf(DB, BENCH)), "Quads, glutes", setOf(Stress.KNEE),
        "Foot on a knee-height box or bench. Drive through it to stand on top, lower slowly.",
        listOf("Push with the top leg, not the bottom", "Slow down"), listOf("Pushing off the back foot", "Box too high"), inc = 2.0, uni = true),
    ex("leg_extension", "Leg extension", Group.LEGS, Pattern.QUAD_ISO, Kind.ISOLATION, listOf(setOf(MACH)), "Quads", setOf(Stress.KNEE),
        "Pad on the lower shins. Straighten the knees, squeeze, lower slowly.", listOf("Hold the handles, hips down", "Pause at the top"), listOf("Kicking the weight", "Too heavy")),
    ex("sissy_squat", "Assisted sissy squat", Group.LEGS, Pattern.QUAD_ISO, Kind.BODYWEIGHT, emptyList(), "Quads", setOf(Stress.KNEE),
        "Hold a post for balance. Rise onto the toes and lean back as the knees travel forward and down, then return.",
        listOf("Hips stay extended, body in one line", "Small range first"), listOf("Sitting back like a squat", "Going deeper than the knees allow"), inc = 0.0),
    ex("sliding_leg_curl", "Sliding leg curl", Group.LEGS, Pattern.HAM_ISO, Kind.BODYWEIGHT, emptyList(), "Hamstrings",
        steps = "Lie on the back, heels on towels on a smooth floor, hips raised. Slide the heels out until the legs are nearly straight, curl them back in.",
        cues = listOf("Hips stay up", "Slow on the way out"), mistakes = listOf("Hips dropping", "Rushing"), inc = 0.0),
    ex("leg_curl", "Leg curl", Group.LEGS, Pattern.HAM_ISO, Kind.ISOLATION, listOf(setOf(MACH)), "Hamstrings",
        steps = "Pad above the heels. Curl the heels towards the glutes, lower slowly.", cues = listOf("Hips stay on the pad", "Slow negative"), mistakes = listOf("Hips lifting", "Half reps")),
    ex("hip_thrust", "Barbell hip thrust", Group.GLUTES, Pattern.GLUTE, Kind.COMPOUND, listOf(setOf(BB, BENCH)), "Glutes",
        steps = "Upper back on a bench, bar over the hips (with a pad). Drive the hips up until the body is flat, lower.",
        cues = listOf("Chin tucked, ribs down", "Shins vertical at the top"), mistakes = listOf("Arching the lower back", "Feet too far away"), inc = 5.0),
    ex("db_hip_thrust", "Dumbbell hip thrust", Group.GLUTES, Pattern.GLUTE, Kind.COMPOUND, listOf(setOf(DB, BENCH)), "Glutes",
        steps = "Upper back on a bench, dumbbell on the hips. Drive the hips up, squeeze, lower.",
        cues = listOf("Pause at the top", "Push through the heels"), mistakes = listOf("Overarching", "Rushing"), inc = 2.0),
    ex("glute_bridge", "Glute bridge", Group.GLUTES, Pattern.GLUTE, Kind.BODYWEIGHT, emptyList(), "Glutes",
        steps = "Lie on the back, knees bent. Drive the hips up, squeeze, lower.", cues = listOf("Squeeze for 2 seconds", "Ribs down"), mistakes = listOf("Arching the back", "Pushing through the toes"), inc = 0.0),
    ex("standing_calf", "Standing dumbbell calf raise", Group.LEGS, Pattern.CALVES, Kind.ISOLATION, listOf(setOf(DB)), "Calves",
        steps = "Balls of the feet on a step, dumbbell in one hand. Rise as high as possible, lower to a full stretch.",
        cues = listOf("Pause at the top and bottom", "Straight knees"), mistakes = listOf("Bouncing", "Short range"), inc = 2.0),
    ex("legpress_calf", "Leg press calf raise", Group.LEGS, Pattern.CALVES, Kind.ISOLATION, listOf(setOf(LEGPRESS)), "Calves",
        steps = "Balls of the feet on the bottom edge of the platform. Push through the toes, return to a stretch.",
        cues = listOf("Slow and full range", "Knees soft but still"), mistakes = listOf("Bouncing", "Bending the knees"), inc = 5.0),
    ex("bw_calf", "Bodyweight calf raise", Group.LEGS, Pattern.CALVES, Kind.BODYWEIGHT, emptyList(), "Calves",
        steps = "On a step, rise onto the toes, lower below the step.", cues = listOf("Full range", "One leg to make it harder"), mistakes = listOf("Bouncing", "Rushing"), inc = 0.0),

    // Core
    ex("plank", "Plank", Group.CORE, Pattern.CORE_STABLE, Kind.BODYWEIGHT, emptyList(), "Abs, deep core",
        steps = "Forearms under the shoulders, body straight from head to heels. Hold. Log seconds as reps.",
        cues = listOf("Squeeze glutes, ribs down", "Breathe steadily"), mistakes = listOf("Hips high or sagging", "Holding the breath"), inc = 0.0),
    ex("dead_bug", "Dead bug", Group.CORE, Pattern.CORE_STABLE, Kind.BODYWEIGHT, emptyList(), "Deep core",
        steps = "On the back, arms up, knees at 90°. Lower the opposite arm and leg slowly, keep the lower back down, switch.",
        cues = listOf("Lower back pressed to the floor", "Slow"), mistakes = listOf("Back arching", "Rushing"), inc = 0.0),
    ex("side_plank", "Side plank", Group.CORE, Pattern.CORE_STABLE, Kind.BODYWEIGHT, emptyList(), "Obliques",
        steps = "On one forearm, body straight sideways. Hold, then switch sides. Log seconds as reps.",
        cues = listOf("Hips high", "Stack the shoulders"), mistakes = listOf("Hips dropping", "Rolling forward"), inc = 0.0, uni = true),
    ex("pallof", "Pallof press", Group.CORE, Pattern.CORE_STABLE, Kind.ISOLATION, listOf(setOf(CABLE), setOf(BANDS)), "Obliques, deep core",
        steps = "Stand side-on to a cable at chest height. Press the handle straight out and resist the twist, bring it back.",
        cues = listOf("Hips and shoulders square", "Slow press"), mistakes = listOf("Rotating towards the cable", "Leaning away"), uni = true),
    ex("cable_crunch", "Cable crunch", Group.CORE, Pattern.CORE_FLEX, Kind.ISOLATION, listOf(setOf(CABLE)), "Abs",
        steps = "Kneel facing a high pulley, rope beside the head. Curl the ribs towards the hips, return.",
        cues = listOf("Round the spine, hips still", "Exhale as you crunch"), mistakes = listOf("Sitting back with the hips", "Pulling with the arms")),
    ex("hanging_knee_raise", "Hanging knee raise", Group.CORE, Pattern.CORE_FLEX, Kind.BODYWEIGHT, listOf(setOf(PULLUP)), "Abs, hip flexors",
        steps = "Hang from a bar. Raise the knees towards the chest, curling the pelvis up, lower slowly.",
        cues = listOf("No swinging", "Curl the pelvis"), mistakes = listOf("Swinging", "Only lifting the knees to hip height"), inc = 0.0),
    ex("crunch", "Crunch", Group.CORE, Pattern.CORE_FLEX, Kind.BODYWEIGHT, emptyList(), "Abs",
        steps = "On the back, knees bent. Curl the shoulders off the floor, lower slowly.", cues = listOf("Ribs towards hips", "Hands lightly at the head"), mistakes = listOf("Pulling the neck", "Momentum"), inc = 0.0),
    ex("farmer_carry", "Farmer's carry", Group.FULL_BODY, Pattern.CARRY, Kind.COMPOUND, listOf(setOf(DB), setOf(KB)), "Grip, core, traps",
        steps = "Hold heavy dumbbells at the sides, walk tall for 30 to 40 m. Log metres as reps.",
        cues = listOf("Shoulders back and down", "Short quick steps"), mistakes = listOf("Leaning", "Shrugging"), inc = 2.0),

    // Cardio
    ex("incline_walk", "Incline treadmill walk", Group.CARDIO, Pattern.CARDIO, Kind.CARDIO, listOf(setOf("treadmill")), "Conditioning, calories",
        steps = "Walk at 4.5 to 5.5 km/h on an 8 to 12% incline. Log minutes as reps.",
        cues = listOf("Don't hold the rails", "Breathing hard but able to talk"), mistakes = listOf("Leaning on the handles", "Incline so steep you shuffle"), inc = 0.0),
    ex("bike_steady", "Stationary bike, steady", Group.CARDIO, Pattern.CARDIO, Kind.CARDIO, listOf(setOf("bike")), "Conditioning",
        steps = "Ride at a pace you can talk at. Log minutes as reps.", cues = listOf("Seat at hip height", "Light grip"), mistakes = listOf("Seat too low", "Bouncing on the saddle"), inc = 0.0),
    ex("rower", "Rowing machine", Group.CARDIO, Pattern.CARDIO, Kind.CARDIO, listOf(setOf("rower")), "Conditioning, back, legs",
        steps = "Legs, then hips, then arms on the drive; reverse on the return. Log minutes as reps.", cues = listOf("Drive with the legs", "Smooth rhythm"), mistakes = listOf("Pulling with the arms first", "Rounded back"), inc = 0.0),
    ex("elliptical", "Elliptical", Group.CARDIO, Pattern.CARDIO, Kind.CARDIO, listOf(setOf("elliptical")), "Conditioning",
        steps = "Steady pace, upright posture. Log minutes as reps.", cues = listOf("Stand tall", "Push and pull the handles"), mistakes = listOf("Leaning on the handles", "Resistance too low"), inc = 0.0),
)

val EXERCISE_BY_ID: Map<String, Exercise> = EXERCISES.associateBy { it.id }

fun exercise(id: String): Exercise? = EXERCISE_BY_ID[id]

/** Joints to protect, from the free-text injuries and limitations. */
fun stressesFrom(text: String): Set<Stress> {
    val t = text.lowercase()
    if (t.isBlank() || t.trim() in setOf("none", "no", "nil", "-", "n/a")) return emptySet()
    return Stress.entries.filter { s -> s.words.any { it in t } }.toSet()
}

/** Other exercises for the same pattern: available ones first, then those that need other equipment. */
fun alternatives(e: Exercise, equipment: Set<String>, avoid: Set<Stress>): List<Exercise> =
    EXERCISES.filter { it.pattern == e.pattern && it.id != e.id }
        .sortedWith(compareBy({ !it.available(equipment) }, { (it.stress intersect avoid).isNotEmpty() }, { it.kind == Kind.BODYWEIGHT }))
