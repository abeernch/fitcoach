package com.abeernch.fitcoach.data

/**
 * Foods shipped with the app, so common Pakistani and everyday meals work offline.
 *
 * Values are per 100 g for a typical home or restaurant recipe, from published composition tables and
 * standard recipes. Home cooking varies a lot (mostly in oil and ghee), so every item is marked as an
 * estimate when logged, and the portion can be changed before saving.
 *
 * Columns: slug, name, search aliases, serving name, serving grams, kcal, protein, carbs, fat, fibre (per 100 g).
 */
private val ROWS: List<Array<Any>> = listOf(
    // Breads
    arrayOf("roti", "Roti / chapati (whole wheat)", "chapati phulka chapatti", "1 medium roti", 40.0, 297.0, 9.6, 55.0, 4.0, 7.0),
    arrayOf("tandoori_roti", "Tandoori roti", "tandoor roti khamiri", "1 roti", 90.0, 265.0, 8.5, 52.0, 1.5, 4.0),
    arrayOf("naan", "Naan (plain)", "nan tandoori naan", "1 naan", 90.0, 290.0, 9.5, 50.0, 5.5, 2.2),
    arrayOf("roghni_naan", "Roghni naan", "roghni nan sesame", "1 naan", 110.0, 330.0, 9.0, 48.0, 11.0, 2.0),
    arrayOf("paratha", "Paratha (plain, with ghee)", "parontha prantha", "1 paratha", 90.0, 326.0, 6.4, 45.0, 13.0, 4.0),
    arrayOf("aloo_paratha", "Aloo paratha", "potato paratha", "1 paratha", 150.0, 250.0, 5.5, 35.0, 10.0, 3.0),
    arrayOf("puri", "Puri", "poori halwa puri", "1 puri", 35.0, 360.0, 7.0, 45.0, 17.0, 2.0),
    arrayOf("bread_white", "Bread, white", "double roti slice toast", "1 slice", 30.0, 265.0, 9.0, 49.0, 3.2, 2.7),
    arrayOf("bread_brown", "Bread, brown / whole wheat", "brown bread slice toast", "1 slice", 30.0, 250.0, 12.0, 43.0, 3.5, 6.0),
    // Rice dishes
    arrayOf("rice_boiled", "Rice, boiled (white basmati)", "chawal plain rice", "1 cup cooked", 160.0, 121.0, 3.5, 25.0, 0.4, 0.4),
    arrayOf("chicken_biryani", "Chicken biryani", "biryani biriyani", "1 plate", 300.0, 175.0, 9.0, 20.0, 6.5, 1.0),
    arrayOf("beef_biryani", "Beef biryani", "biryani gosht", "1 plate", 300.0, 185.0, 9.5, 20.0, 7.5, 1.0),
    arrayOf("chicken_pulao", "Chicken pulao (yakhni)", "pulao pilau yakhni", "1 plate", 300.0, 160.0, 8.5, 21.0, 4.5, 0.7),
    arrayOf("beef_pulao", "Beef / mutton pulao", "pulao gosht mutton", "1 plate", 300.0, 170.0, 8.0, 21.0, 6.0, 0.8),
    arrayOf("daal_chawal", "Daal chawal", "dal rice", "1 plate", 350.0, 135.0, 5.0, 22.0, 3.0, 2.5),
    arrayOf("kheer", "Kheer", "rice pudding", "1 bowl", 150.0, 140.0, 4.0, 20.0, 5.0, 0.2),
    // Daal and vegetables
    arrayOf("daal_chana", "Daal chana", "dal chana lentils", "1 bowl", 200.0, 140.0, 7.0, 17.0, 5.0, 5.0),
    arrayOf("daal_masoor", "Daal masoor", "dal masoor red lentils", "1 bowl", 200.0, 120.0, 7.0, 15.0, 3.5, 4.0),
    arrayOf("daal_mash", "Daal mash", "dal maash urad", "1 bowl", 200.0, 150.0, 7.5, 14.0, 7.0, 4.0),
    arrayOf("daal_moong", "Daal moong", "dal mung", "1 bowl", 200.0, 115.0, 7.0, 15.0, 3.0, 4.0),
    arrayOf("cholay", "Cholay (chickpea curry)", "chole chana masala", "1 bowl", 200.0, 150.0, 7.0, 18.0, 6.0, 5.5),
    arrayOf("chana_chaat", "Chana chaat", "chaat chickpea", "1 bowl", 200.0, 130.0, 6.0, 20.0, 3.0, 5.0),
    arrayOf("mixed_sabzi", "Mixed sabzi", "sabzi vegetables curry", "1 bowl", 150.0, 95.0, 2.5, 8.0, 6.0, 3.0),
    arrayOf("aloo_gobi", "Aloo gobi", "potato cauliflower", "1 bowl", 150.0, 105.0, 2.5, 11.0, 6.0, 3.0),
    arrayOf("bhindi", "Bhindi masala", "okra bhindi", "1 bowl", 150.0, 110.0, 2.2, 9.0, 7.5, 3.5),
    arrayOf("saag", "Saag / palak", "sarson saag spinach palak", "1 bowl", 150.0, 100.0, 3.0, 6.0, 7.0, 3.0),
    arrayOf("aloo_curry", "Aloo curry", "aloo bhujia potato", "1 bowl", 150.0, 120.0, 2.0, 15.0, 6.0, 2.0),
    arrayOf("salad", "Salad (cucumber, tomato, onion)", "kachumber salad", "1 plate", 150.0, 20.0, 0.9, 4.0, 0.2, 1.2),
    arrayOf("raita", "Raita", "yogurt raita", "1 bowl", 100.0, 65.0, 3.0, 5.0, 3.5, 0.3),
    // Meat and chicken dishes
    arrayOf("chicken_karahi", "Chicken karahi", "karahi chicken kadai", "1 serving", 250.0, 180.0, 16.0, 4.0, 11.0, 1.0),
    arrayOf("mutton_karahi", "Mutton / beef karahi", "karahi gosht", "1 serving", 250.0, 220.0, 17.0, 4.0, 15.0, 1.0),
    arrayOf("chicken_handi", "Chicken handi", "handi creamy", "1 serving", 250.0, 200.0, 14.0, 4.0, 14.0, 0.8),
    arrayOf("chicken_qorma", "Chicken qorma", "korma qorma", "1 serving", 250.0, 190.0, 14.0, 5.0, 13.0, 0.8),
    arrayOf("chicken_curry", "Chicken salan (home style)", "chicken curry salan shorba", "1 bowl", 250.0, 140.0, 13.0, 4.0, 8.0, 1.0),
    arrayOf("aloo_gosht", "Aloo gosht", "potato meat curry", "1 bowl", 250.0, 140.0, 9.0, 8.0, 8.0, 1.5),
    arrayOf("qeema", "Qeema", "keema mince", "1 bowl", 200.0, 210.0, 15.0, 5.0, 14.5, 1.0),
    arrayOf("nihari", "Nihari", "nihari beef", "1 bowl", 250.0, 175.0, 12.0, 5.0, 12.0, 0.8),
    arrayOf("haleem", "Haleem", "daleem haleem", "1 bowl", 250.0, 130.0, 9.0, 12.0, 5.0, 3.0),
    arrayOf("paya", "Paya", "paye trotters", "1 bowl", 250.0, 120.0, 12.0, 2.0, 7.0, 0.3),
    arrayOf("chicken_tikka", "Chicken tikka (leg piece)", "tikka bbq chicken leg", "1 piece, edible part", 150.0, 165.0, 25.0, 3.0, 6.0, 0.3),
    arrayOf("tikka_boti", "Chicken tikka boti", "boti bbq chicken", "6 pieces", 150.0, 170.0, 26.0, 3.0, 6.0, 0.3),
    arrayOf("malai_boti", "Malai boti", "malai boti bbq", "6 pieces", 150.0, 220.0, 22.0, 3.0, 13.0, 0.2),
    arrayOf("seekh_kebab", "Seekh kebab (beef)", "seekh kabab bbq", "1 kebab", 60.0, 250.0, 17.0, 4.0, 18.5, 0.5),
    arrayOf("chicken_seekh", "Seekh kebab (chicken)", "chicken seekh kabab bbq", "1 kebab", 60.0, 190.0, 18.0, 4.0, 11.0, 0.5),
    arrayOf("chapli_kebab", "Chapli kebab", "chapli kabab", "1 kebab", 100.0, 290.0, 15.0, 8.0, 22.0, 1.0),
    arrayOf("shami_kebab", "Shami kebab", "shami kabab", "1 kebab", 50.0, 230.0, 13.0, 12.0, 14.0, 2.0),
    arrayOf("fish_fried", "Fried fish (masala)", "machli fish fry", "1 serving", 150.0, 230.0, 18.0, 8.0, 14.0, 0.5),
    arrayOf("chicken_breast", "Chicken breast, grilled", "chicken breast boiled grilled", "1 breast", 150.0, 165.0, 31.0, 0.0, 3.6, 0.0),
    arrayOf("chicken_roll", "Chicken paratha roll", "roll chicken paratha", "1 roll", 200.0, 250.0, 11.0, 25.0, 12.0, 1.5),
    arrayOf("shawarma", "Chicken shawarma", "shwarma", "1 shawarma", 250.0, 220.0, 13.0, 20.0, 10.0, 1.5),
    // Eggs and dairy
    arrayOf("egg_boiled", "Egg, boiled", "anda boiled egg", "1 large egg", 50.0, 155.0, 12.6, 1.1, 10.6, 0.0),
    arrayOf("egg_fried", "Egg, fried", "anda fried egg", "1 egg", 60.0, 196.0, 13.6, 0.8, 15.0, 0.0),
    arrayOf("omelette", "Omelette, desi (2 eggs)", "anda omelet omelette", "2-egg omelette", 120.0, 175.0, 11.0, 2.5, 13.5, 0.5),
    arrayOf("yogurt", "Yogurt (dahi), whole milk", "dahi curd yoghurt", "1 cup", 245.0, 61.0, 3.5, 4.7, 3.3, 0.0),
    arrayOf("milk", "Milk, whole", "doodh milk", "1 glass (250 ml)", 250.0, 61.0, 3.2, 4.8, 3.3, 0.0),
    arrayOf("chai", "Doodh patti chai with sugar", "tea chai", "1 cup (200 ml)", 200.0, 55.0, 2.0, 7.0, 2.0, 0.0),
    arrayOf("lassi_sweet", "Lassi, sweet", "lassi meethi", "1 glass (300 ml)", 300.0, 90.0, 3.0, 13.0, 3.0, 0.0),
    arrayOf("lassi_salty", "Lassi, salted", "lassi namkeen", "1 glass (300 ml)", 300.0, 50.0, 3.0, 4.5, 2.2, 0.0),
    arrayOf("cheese_slice", "Cheese slice", "cheese", "1 slice", 20.0, 330.0, 18.0, 6.0, 26.0, 0.0),
    // Snacks and sweets
    arrayOf("samosa", "Samosa (aloo)", "samosa potato", "1 samosa", 70.0, 290.0, 5.0, 32.0, 16.0, 3.0),
    arrayOf("pakora", "Pakora", "pakoray pakoda", "4 pieces", 50.0, 300.0, 8.0, 28.0, 17.0, 4.0),
    arrayOf("suji_halwa", "Suji halwa", "halwa semolina", "1 serving", 100.0, 330.0, 4.0, 45.0, 15.0, 1.0),
    arrayOf("gulab_jamun", "Gulab jamun", "gulab jamun sweet mithai", "1 piece", 50.0, 325.0, 4.0, 50.0, 12.0, 0.5),
    arrayOf("dates", "Dates (khajoor)", "khajoor khajur dates", "3 dates", 24.0, 282.0, 2.5, 75.0, 0.4, 8.0),
    arrayOf("almonds", "Almonds", "badam almonds nuts", "a small handful (28 g)", 28.0, 579.0, 21.0, 22.0, 50.0, 12.5),
    arrayOf("peanut_butter", "Peanut butter", "peanut butter", "1 tbsp", 16.0, 588.0, 25.0, 20.0, 50.0, 6.0),
    arrayOf("oats", "Oats (dry)", "oatmeal porridge daliya", "1/2 cup dry", 40.0, 389.0, 16.9, 66.0, 6.9, 10.6),
    arrayOf("whey", "Whey protein powder", "protein shake whey", "1 scoop", 30.0, 400.0, 80.0, 8.0, 6.0, 0.0),
    // Fruit
    arrayOf("banana", "Banana", "kela banana", "1 medium", 118.0, 89.0, 1.1, 23.0, 0.3, 2.6),
    arrayOf("apple", "Apple", "saib apple", "1 medium", 180.0, 52.0, 0.3, 14.0, 0.2, 2.4),
    arrayOf("mango", "Mango", "aam mango", "1 cup pieces", 165.0, 60.0, 0.8, 15.0, 0.4, 1.6),
    arrayOf("kinnow", "Kinnow / orange", "kinno malta orange", "1 medium", 130.0, 47.0, 0.9, 12.0, 0.1, 2.4),
    arrayOf("guava", "Guava", "amrood guava", "1 medium", 100.0, 68.0, 2.6, 14.0, 1.0, 5.4),
    arrayOf("watermelon", "Watermelon", "tarbooz", "1 cup pieces", 150.0, 30.0, 0.6, 7.6, 0.2, 0.4),
    // Western and fast food
    arrayOf("zinger", "Zinger burger", "burger zinger chicken", "1 burger", 220.0, 260.0, 12.0, 24.0, 13.0, 1.5),
    arrayOf("beef_burger", "Beef burger", "burger beef", "1 burger", 200.0, 255.0, 13.0, 23.0, 12.0, 1.5),
    arrayOf("pizza", "Pizza slice", "pizza", "1 medium slice", 110.0, 266.0, 11.0, 33.0, 10.0, 2.3),
    arrayOf("fries", "French fries", "chips fries", "1 medium", 117.0, 312.0, 3.4, 41.0, 15.0, 3.8),
    arrayOf("pasta", "Pasta in tomato sauce", "pasta spaghetti macaroni", "1 plate", 300.0, 130.0, 4.5, 22.0, 2.5, 1.8),
    arrayOf("club_sandwich", "Club sandwich", "sandwich", "1 sandwich", 250.0, 230.0, 12.0, 20.0, 11.0, 1.5),
    arrayOf("corn_soup", "Chicken corn soup", "soup chicken corn", "1 bowl", 250.0, 60.0, 4.0, 7.0, 1.5, 0.5),
    arrayOf("cola", "Cola / soft drink", "coke pepsi soda soft drink", "1 can (330 ml)", 330.0, 42.0, 0.0, 10.6, 0.0, 0.0),
    // Cooking fats and sugar
    arrayOf("ghee", "Ghee", "desi ghee", "1 tbsp", 13.0, 900.0, 0.0, 0.0, 100.0, 0.0),
    arrayOf("oil", "Cooking oil", "oil", "1 tbsp", 14.0, 884.0, 0.0, 0.0, 100.0, 0.0),
    arrayOf("sugar", "Sugar", "cheeni sugar", "1 tsp", 4.0, 387.0, 0.0, 100.0, 0.0, 0.0),
)

/** Bump when [ROWS] changes, so new foods are added on the next start. */
const val BUILTIN_FOODS_VERSION = 1

fun builtinFoods(): List<Food> = ROWS.map { r ->
    Food(
        name = r[1] as String,
        aliases = r[2] as String,
        servingName = r[3] as String,
        servingGrams = r[4] as Double,
        kcal100 = r[5] as Double,
        protein100 = r[6] as Double,
        carbs100 = r[7] as Double,
        fat100 = r[8] as Double,
        fibre100 = r[9] as Double,
        source = "builtin",
        externalId = r[0] as String,
        note = "Typical recipe, estimated",
    )
}
