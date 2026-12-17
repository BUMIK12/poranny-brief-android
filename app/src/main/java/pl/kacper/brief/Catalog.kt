package pl.kacper.brief

/* Wygenerowane z catalog.py — katalog ćwiczeń */
object Catalog {
    val all = listOf(
        Ex("bench", "Wyciskanie sztangi na ławce płaskiej", "Klatka", "w", 1.5),
        Ex("db_bench", "Wyciskanie hantli na ławce płaskiej", "Klatka", "w", 0.55),
        Ex("incline_db", "Wyciskanie hantli na ławce skośnej", "Klatka", "w", 0.45),
        Ex("incline_bench", "Wyciskanie sztangi na ławce skośnej", "Klatka", "w", 1.25),
        Ex("fly_machine", "Rozpiętki na maszynie", "Klatka", "w", 0.8),
        Ex("cable_fly", "Krzyżowanie linek wyciągu", "Klatka", "w", 0.4),
        Ex("pushup", "Pompki", "Klatka", "bw", 40.0),
        Ex("dips", "Pompki na poręczach", "Klatka", "bw", 20.0),
        Ex("deadlift", "Martwy ciąg klasyczny", "Plecy", "w", 2.5),
        Ex("row", "Wiosłowanie sztangą w opadzie", "Plecy", "w", 1.2),
        Ex("lat_pulldown", "Ściąganie drążka do klatki", "Plecy", "w", 1.1),
        Ex("db_row", "Wiosłowanie hantlą jednorącz", "Plecy", "w", 0.6),
        Ex("seated_row", "Wiosłowanie na wyciągu siedząc", "Plecy", "w", 1.1),
        Ex("pullup", "Podciąganie na drążku", "Plecy", "bw", 15.0),
        Ex("squat", "Przysiad ze sztangą", "Nogi", "w", 2.0),
        Ex("rdl", "Martwy ciąg rumuński", "Nogi", "w", 1.75),
        Ex("leg_press", "Wypychanie na suwnicy", "Nogi", "w", 3.5),
        Ex("leg_curl", "Uginanie nóg leżąc", "Nogi", "w", 0.8),
        Ex("leg_curl_seated", "Uginanie nóg siedząc", "Nogi", "w", 0.9),
        Ex("leg_ext", "Prostowanie nóg na maszynie", "Nogi", "w", 1.0),
        Ex("bulgarian", "Przysiad bułgarski z hantlami", "Nogi", "w", 0.5),
        Ex("lunges", "Wykroki z hantlami", "Nogi", "w", 0.5),
        Ex("hip_thrust", "Hip thrust ze sztangą", "Nogi", "w", 2.0),
        Ex("calf", "Wspięcia na palce stojąc", "Nogi", "w", 1.5),
        Ex("ohp", "Wyciskanie żołnierskie sztangi", "Barki", "w", 0.9),
        Ex("db_ohp", "Wyciskanie hantli nad głowę siedząc", "Barki", "w", 0.4),
        Ex("lateral", "Wznosy hantli bokiem", "Barki", "w", 0.2),
        Ex("face_pull", "Face pull na wyciągu", "Barki", "w", 0.5),
        Ex("rear_delt", "Odwrotne rozpiętki", "Barki", "w", 0.2),
        Ex("bb_curl", "Uginanie ramion ze sztangą", "Biceps", "w", 0.6),
        Ex("db_curl", "Uginanie ramion z hantlami", "Biceps", "w", 0.3),
        Ex("hammer", "Uginanie młotkowe z hantlami", "Biceps", "w", 0.3),
        Ex("preacher", "Uginanie na modlitewniku", "Biceps", "w", 0.5),
        Ex("pushdown", "Prostowanie ramion na wyciągu", "Triceps", "w", 0.6),
        Ex("french_cable", "Francuskie wyciskanie na wyciągu", "Triceps", "w", 0.5),
        Ex("skull", "Francuskie wyciskanie leżąc", "Triceps", "w", 0.5),
        Ex("close_bench", "Wyciskanie sztangi wąsko", "Triceps", "w", 1.2),
        Ex("plank", "Plank", "Brzuch", "t", 120.0),
        Ex("side_plank", "Plank boczny", "Brzuch", "t", 60.0),
        Ex("hanging_leg", "Unoszenie nóg w zwisie", "Brzuch", "bw", 20.0),
        Ex("crunch", "Spięcia brzucha", "Brzuch", "bw", 30.0),
        Ex("ab_wheel", "Kółko do brzucha", "Brzuch", "bw", 15.0),
        Ex("bike", "Rowerek", "Cardio", "t", 1800.0),
        Ex("treadmill", "Bieżnia", "Cardio", "t", 1800.0)
    )
    val byId = all.associateBy { it.id }
    private val byName = all.associateBy { it.name.lowercase() }
    val cats = listOf("Klatka", "Plecy", "Nogi", "Barki", "Biceps", "Triceps", "Brzuch", "Cardio")
    fun get(id: String): Ex? = byId[id] ?: byName[id.lowercase()]
    fun name(id: String): String = get(id)?.name ?: id
}

/** kind: w = ciężar, bw = masa ciała (+ obciążenie), t = czas w sekundach; std = poziom „zaawansowany”. */
class Ex(val id: String, val name: String, val cat: String, val kind: String, val std: Double)
