package pl.kacper.brief

/* Wygenerowane z catalog2.py — katalog ćwiczeń z normami siłowymi i pracą mięśni */
object Catalog {
    val muscles = listOf(
        "chest" to "Klatka",
        "fdelt" to "Przód barków",
        "sdelt" to "Boki barków",
        "rdelt" to "Tył barków",
        "tri" to "Triceps",
        "bi" to "Biceps",
        "fore" to "Przedramiona",
        "lats" to "Najszerszy grzbietu",
        "traps" to "Środek pleców i kaptury",
        "lowback" to "Dolny grzbiet",
        "abs" to "Brzuch",
        "obl" to "Skośne brzucha",
        "glutes" to "Pośladki",
        "quads" to "Przód uda",
        "hams" to "Tył uda",
        "calves" to "Łydki"
    )
    val muscleName = muscles.toMap()
    val all = listOf(
        Ex("bench", "Wyciskanie sztangi na ławce płaskiej", "Klatka", "w", doubleArrayOf(0.5, 0.75, 1.25, 1.75, 2.0), mapOf("chest" to 0.6, "tri" to 0.25, "fdelt" to 0.15), 2.5),
        Ex("db_bench", "Wyciskanie hantli na ławce płaskiej", "Klatka", "w", doubleArrayOf(0.2, 0.35, 0.55, 0.8, 1.05), mapOf("chest" to 0.6, "tri" to 0.2, "fdelt" to 0.2), 1.0),
        Ex("incline_bench", "Wyciskanie sztangi na ławce skośnej", "Klatka", "w", doubleArrayOf(0.4, 0.65, 1.0, 1.4, 1.8), mapOf("chest" to 0.55, "fdelt" to 0.3, "tri" to 0.15), 2.5),
        Ex("incline_db", "Wyciskanie hantli na ławce skośnej", "Klatka", "w", doubleArrayOf(0.17, 0.3, 0.5, 0.72, 0.95), mapOf("chest" to 0.55, "fdelt" to 0.3, "tri" to 0.15), 1.0),
        Ex("chest_press", "Wyciskanie na maszynie", "Klatka", "w", doubleArrayOf(0.4, 0.75, 1.1, 1.6, 2.1), mapOf("chest" to 0.65, "tri" to 0.2, "fdelt" to 0.15), 2.5),
        Ex("fly_machine", "Rozpiętki na maszynie", "Klatka", "w", doubleArrayOf(0.3, 0.6, 1.0, 1.4, 1.9), mapOf("chest" to 0.85, "fdelt" to 0.15), 2.5),
        Ex("cable_fly", "Krzyżowanie linek wyciągu", "Klatka", "w", doubleArrayOf(0.08, 0.15, 0.3, 0.45, 0.65), mapOf("chest" to 0.85, "fdelt" to 0.15), 2.5),
        Ex("pushup", "Pompki", "Klatka", "bw", doubleArrayOf(5.0, 15.0, 30.0, 45.0, 65.0), mapOf("chest" to 0.55, "tri" to 0.25, "fdelt" to 0.15, "abs" to 0.05), 2.5),
        Ex("dips", "Pompki na poręczach", "Klatka", "bw", doubleArrayOf(2.0, 8.0, 15.0, 25.0, 35.0), mapOf("chest" to 0.45, "tri" to 0.4, "fdelt" to 0.15), 2.5),
        Ex("deadlift", "Martwy ciąg klasyczny", "Plecy", "w", doubleArrayOf(1.0, 1.5, 2.0, 2.5, 3.0), mapOf("glutes" to 0.25, "lowback" to 0.25, "hams" to 0.2, "traps" to 0.1, "quads" to 0.1, "fore" to 0.1), 2.5),
        Ex("row", "Wiosłowanie sztangą w opadzie", "Plecy", "w", doubleArrayOf(0.5, 0.75, 1.0, 1.5, 1.75), mapOf("lats" to 0.4, "traps" to 0.3, "bi" to 0.15, "rdelt" to 0.1, "lowback" to 0.05), 2.5),
        Ex("tbar_row", "Wiosłowanie T-sztangą", "Plecy", "w", doubleArrayOf(0.5, 0.75, 1.1, 1.5, 1.9), mapOf("traps" to 0.35, "lats" to 0.35, "bi" to 0.15, "rdelt" to 0.1, "lowback" to 0.05), 2.5),
        Ex("lat_pulldown", "Ściąganie drążka do klatki", "Plecy", "w", doubleArrayOf(0.5, 0.75, 1.0, 1.35, 1.75), mapOf("lats" to 0.65, "bi" to 0.2, "traps" to 0.1, "rdelt" to 0.05), 2.5),
        Ex("db_row", "Wiosłowanie hantlą jednorącz", "Plecy", "w", doubleArrayOf(0.2, 0.35, 0.6, 0.85, 1.1), mapOf("lats" to 0.5, "traps" to 0.25, "bi" to 0.15, "rdelt" to 0.1), 1.0),
        Ex("seated_row", "Wiosłowanie na wyciągu siedząc", "Plecy", "w", doubleArrayOf(0.5, 0.75, 1.0, 1.4, 1.85), mapOf("traps" to 0.4, "lats" to 0.35, "bi" to 0.15, "rdelt" to 0.1), 2.5),
        Ex("pullup", "Podciąganie na drążku", "Plecy", "bw", doubleArrayOf(1.0, 5.0, 12.0, 20.0, 30.0), mapOf("lats" to 0.6, "bi" to 0.25, "traps" to 0.1, "fore" to 0.05), 2.5),
        Ex("chinup", "Podciąganie podchwytem", "Plecy", "bw", doubleArrayOf(1.0, 6.0, 13.0, 21.0, 30.0), mapOf("lats" to 0.5, "bi" to 0.4, "traps" to 0.1), 2.5),
        Ex("muscle_up", "Muscle-up", "Plecy", "bw", doubleArrayOf(0.2, 0.5, 1.0, 5.0, 12.0), mapOf("lats" to 0.4, "tri" to 0.2, "chest" to 0.15, "bi" to 0.15, "traps" to 0.1), 2.5),
        Ex("shrug", "Szrugsy ze sztangą", "Plecy", "w", doubleArrayOf(0.6, 1.0, 1.5, 2.0, 2.6), mapOf("traps" to 0.9, "fore" to 0.1), 2.5),
        Ex("hyperext", "Wyprosty na ławce rzymskiej", "Plecy", "bw", doubleArrayOf(5.0, 12.0, 20.0, 30.0, 40.0), mapOf("lowback" to 0.5, "glutes" to 0.3, "hams" to 0.2), 2.5),
        Ex("squat", "Przysiad ze sztangą", "Nogi", "w", doubleArrayOf(0.75, 1.25, 1.5, 2.25, 2.75), mapOf("quads" to 0.5, "glutes" to 0.3, "hams" to 0.1, "lowback" to 0.1), 2.5),
        Ex("front_squat", "Przysiad przedni", "Nogi", "w", doubleArrayOf(0.5, 0.9, 1.25, 1.6, 2.0), mapOf("quads" to 0.65, "glutes" to 0.2, "abs" to 0.1, "lowback" to 0.05), 2.5),
        Ex("goblet", "Przysiad goblet z hantlą", "Nogi", "w", doubleArrayOf(0.15, 0.3, 0.5, 0.7, 0.9), mapOf("quads" to 0.6, "glutes" to 0.3, "abs" to 0.1), 1.0),
        Ex("hack_squat", "Hack przysiad na maszynie", "Nogi", "w", doubleArrayOf(0.75, 1.25, 2.0, 2.75, 3.5), mapOf("quads" to 0.75, "glutes" to 0.25), 2.5),
        Ex("leg_press", "Wypychanie na suwnicy", "Nogi", "w", doubleArrayOf(1.0, 1.75, 2.75, 4.0, 5.25), mapOf("quads" to 0.65, "glutes" to 0.25, "hams" to 0.1), 2.5),
        Ex("rdl", "Martwy ciąg rumuński", "Nogi", "w", doubleArrayOf(0.6, 1.0, 1.5, 2.0, 2.5), mapOf("hams" to 0.5, "glutes" to 0.3, "lowback" to 0.2), 2.5),
        Ex("hip_thrust", "Hip thrust ze sztangą", "Nogi", "w", doubleArrayOf(0.5, 1.0, 1.75, 2.5, 3.5), mapOf("glutes" to 0.75, "hams" to 0.2, "quads" to 0.05), 2.5),
        Ex("bulgarian", "Przysiad bułgarski z hantlami", "Nogi", "w", doubleArrayOf(0.1, 0.2, 0.35, 0.55, 0.75), mapOf("quads" to 0.5, "glutes" to 0.4, "hams" to 0.1), 1.0),
        Ex("lunges", "Wykroki z hantlami", "Nogi", "w", doubleArrayOf(0.1, 0.2, 0.35, 0.5, 0.7), mapOf("quads" to 0.5, "glutes" to 0.4, "hams" to 0.1), 1.0),
        Ex("leg_curl", "Uginanie nóg leżąc", "Nogi", "w", doubleArrayOf(0.4, 0.6, 0.9, 1.25, 1.6), mapOf("hams" to 1.0), 2.5),
        Ex("leg_curl_seated", "Uginanie nóg siedząc", "Nogi", "w", doubleArrayOf(0.45, 0.7, 1.0, 1.35, 1.75), mapOf("hams" to 1.0), 2.5),
        Ex("leg_ext", "Prostowanie nóg na maszynie", "Nogi", "w", doubleArrayOf(0.5, 0.75, 1.25, 1.75, 2.25), mapOf("quads" to 1.0), 2.5),
        Ex("calf", "Wspięcia na palce stojąc", "Nogi", "w", doubleArrayOf(0.5, 1.0, 1.75, 2.5, 3.5), mapOf("calves" to 1.0), 2.5),
        Ex("calf_seated", "Wspięcia na palce siedząc", "Nogi", "w", doubleArrayOf(0.3, 0.6, 1.0, 1.5, 2.0), mapOf("calves" to 1.0), 2.5),
        Ex("pistol", "Przysiad pistoletowy (na nogę)", "Nogi", "bw", doubleArrayOf(0.5, 1.0, 3.0, 8.0, 15.0), mapOf("quads" to 0.6, "glutes" to 0.3, "abs" to 0.1), 2.5),
        Ex("nordic", "Nordic curl", "Nogi", "bw", doubleArrayOf(0.5, 1.0, 3.0, 6.0, 10.0), mapOf("hams" to 0.9, "glutes" to 0.1), 2.5),
        Ex("ohp", "Wyciskanie żołnierskie sztangi", "Barki", "w", doubleArrayOf(0.35, 0.55, 0.8, 1.05, 1.35), mapOf("fdelt" to 0.55, "tri" to 0.25, "sdelt" to 0.15, "traps" to 0.05), 2.5),
        Ex("db_ohp", "Wyciskanie hantli nad głowę siedząc", "Barki", "w", doubleArrayOf(0.1, 0.2, 0.35, 0.5, 0.7), mapOf("fdelt" to 0.55, "tri" to 0.25, "sdelt" to 0.2), 1.0),
        Ex("arnold", "Wyciskanie Arnolda", "Barki", "w", doubleArrayOf(0.08, 0.17, 0.3, 0.45, 0.6), mapOf("fdelt" to 0.5, "sdelt" to 0.3, "tri" to 0.2), 1.0),
        Ex("lateral", "Wznosy hantli bokiem", "Barki", "w", doubleArrayOf(0.05, 0.1, 0.2, 0.3, 0.45), mapOf("sdelt" to 0.9, "traps" to 0.1), 1.0),
        Ex("cable_lateral", "Wznosy bokiem na wyciągu", "Barki", "w", doubleArrayOf(0.04, 0.08, 0.15, 0.23, 0.33), mapOf("sdelt" to 1.0), 2.5),
        Ex("face_pull", "Face pull na wyciągu", "Barki", "w", doubleArrayOf(0.25, 0.4, 0.6, 0.85, 1.1), mapOf("rdelt" to 0.55, "traps" to 0.35, "sdelt" to 0.1), 2.5),
        Ex("rear_delt", "Odwrotne rozpiętki", "Barki", "w", doubleArrayOf(0.05, 0.1, 0.17, 0.25, 0.35), mapOf("rdelt" to 0.8, "traps" to 0.2), 1.0),
        Ex("hspu", "Pompki w staniu na rękach", "Barki", "bw", doubleArrayOf(0.5, 1.0, 3.0, 8.0, 15.0), mapOf("fdelt" to 0.55, "tri" to 0.35, "traps" to 0.1), 2.5),
        Ex("bb_curl", "Uginanie ramion ze sztangą", "Biceps", "w", doubleArrayOf(0.2, 0.4, 0.6, 0.85, 1.15), mapOf("bi" to 0.85, "fore" to 0.15), 2.5),
        Ex("db_curl", "Uginanie ramion z hantlami", "Biceps", "w", doubleArrayOf(0.1, 0.15, 0.3, 0.45, 0.6), mapOf("bi" to 0.85, "fore" to 0.15), 1.0),
        Ex("hammer", "Uginanie młotkowe z hantlami", "Biceps", "w", doubleArrayOf(0.1, 0.17, 0.3, 0.45, 0.6), mapOf("bi" to 0.55, "fore" to 0.45), 1.0),
        Ex("preacher", "Uginanie na modlitewniku", "Biceps", "w", doubleArrayOf(0.2, 0.35, 0.55, 0.8, 1.05), mapOf("bi" to 0.9, "fore" to 0.1), 2.5),
        Ex("cable_curl", "Uginanie ramion na wyciągu", "Biceps", "w", doubleArrayOf(0.2, 0.35, 0.55, 0.8, 1.05), mapOf("bi" to 0.9, "fore" to 0.1), 2.5),
        Ex("pushdown", "Prostowanie ramion na wyciągu", "Triceps", "w", doubleArrayOf(0.25, 0.4, 0.6, 0.85, 1.15), mapOf("tri" to 1.0), 2.5),
        Ex("french_cable", "Francuskie wyciskanie na wyciągu", "Triceps", "w", doubleArrayOf(0.2, 0.35, 0.55, 0.8, 1.05), mapOf("tri" to 1.0), 2.5),
        Ex("skull", "Francuskie wyciskanie leżąc", "Triceps", "w", doubleArrayOf(0.15, 0.3, 0.5, 0.75, 1.0), mapOf("tri" to 1.0), 2.5),
        Ex("close_bench", "Wyciskanie sztangi wąsko", "Triceps", "w", doubleArrayOf(0.4, 0.65, 1.0, 1.4, 1.75), mapOf("tri" to 0.5, "chest" to 0.35, "fdelt" to 0.15), 2.5),
        Ex("diamond", "Pompki diamentowe", "Triceps", "bw", doubleArrayOf(3.0, 10.0, 20.0, 30.0, 45.0), mapOf("tri" to 0.55, "chest" to 0.35, "fdelt" to 0.1), 2.5),
        Ex("plank", "Plank", "Brzuch", "t", doubleArrayOf(20.0, 45.0, 90.0, 150.0, 240.0), mapOf("abs" to 0.75, "obl" to 0.15, "fdelt" to 0.1), 2.5),
        Ex("side_plank", "Plank boczny", "Brzuch", "t", doubleArrayOf(15.0, 30.0, 60.0, 90.0, 150.0), mapOf("obl" to 0.7, "abs" to 0.3), 2.5),
        Ex("hanging_leg", "Unoszenie nóg w zwisie", "Brzuch", "bw", doubleArrayOf(3.0, 8.0, 15.0, 22.0, 30.0), mapOf("abs" to 0.7, "obl" to 0.15, "fore" to 0.15), 2.5),
        Ex("crunch", "Spięcia brzucha", "Brzuch", "bw", doubleArrayOf(10.0, 25.0, 45.0, 70.0, 100.0), mapOf("abs" to 1.0), 2.5),
        Ex("cable_crunch", "Spięcia na wyciągu (allahy)", "Brzuch", "w", doubleArrayOf(0.3, 0.5, 0.8, 1.1, 1.5), mapOf("abs" to 1.0), 2.5),
        Ex("ab_wheel", "Kółko do brzucha", "Brzuch", "bw", doubleArrayOf(2.0, 6.0, 12.0, 20.0, 30.0), mapOf("abs" to 0.75, "obl" to 0.1, "lats" to 0.15), 2.5),
        Ex("lsit", "L-sit", "Brzuch", "t", doubleArrayOf(3.0, 8.0, 15.0, 25.0, 40.0), mapOf("abs" to 0.8, "tri" to 0.2), 2.5),
        Ex("woodchop", "Drwal na wyciągu (rotacja tułowia)", "Brzuch", "w", doubleArrayOf(0.1, 0.2, 0.35, 0.5, 0.7), mapOf("obl" to 0.75, "abs" to 0.15, "fdelt" to 0.1), 2.5),
        Ex("dragon_flag", "Dragon flag", "Brzuch", "bw", doubleArrayOf(0.5, 1.0, 3.0, 6.0, 10.0), mapOf("abs" to 0.9, "lowback" to 0.1), 2.5),
        Ex("bike", "Rowerek", "Cardio", "t", null, mapOf("quads" to 0.6, "calves" to 0.2, "glutes" to 0.2), 2.5),
        Ex("treadmill", "Bieżnia", "Cardio", "t", null, mapOf("quads" to 0.4, "calves" to 0.3, "glutes" to 0.2, "hams" to 0.1), 2.5),
        Ex("rowing", "Ergometr wioślarski", "Cardio", "t", null, mapOf("lats" to 0.3, "quads" to 0.3, "traps" to 0.2, "glutes" to 0.2), 2.5),
        Ex("jump_rope", "Skakanka", "Cardio", "t", null, mapOf("calves" to 0.7, "quads" to 0.3), 2.5)
    )
    val byId = all.associateBy { it.id }
    private val byName = all.associateBy { it.name.lowercase() }
    val cats = listOf("Klatka", "Plecy", "Nogi", "Barki", "Biceps", "Triceps", "Brzuch", "Cardio")
    fun get(id: String): Ex? = byId[id] ?: byName[id.lowercase()]
    fun name(id: String): String = get(id)?.name ?: id
}

/**
 * kind: w = ciężar, bw = masa ciała (+ obciążenie), t = czas w sekundach.
 * a: progi dla leveli 2, 4, 6, 8 i 10 (w: szacowany 1RM / masa ciała; bw: powtórzenia; t: sekundy); null = bez leveli (cardio).
 * mus: udział mięśni (suma 1). step: krok ciężaru w kg.
 */
class Ex(val id: String, val name: String, val cat: String, val kind: String, val a: DoubleArray?, val mus: Map<String, Double>, val step: Double)
