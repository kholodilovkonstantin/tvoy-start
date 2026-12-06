package ru.tvoystart.model

import org.json.JSONObject

class NormEvent(j: JSONObject) {
    val id: String = j.getString("id")
    val sex: Sex = Sex.of(j.getString("sex"))
    val discipline: String = j.getString("discipline")
    val name: String = j.getString("name")
    val group: String = j.getString("group")
    val age: String = j.getString("age")
    val condition: String = j.optString("condition", "")
    val timing: Timing = if (j.getString("timing") == "hand") Timing.HAND else Timing.AUTO
    val track: Int? = j.optIntOrNull("track")
    val water: Boolean? = if (j.isNull("water")) null else j.getBoolean("water")
    val windRule: Boolean = j.optBoolean("windRule", false)
    val norms: List<Double?> = j.getJSONArray("norms").let { a ->
        (0 until a.length()).map { if (a.isNull(it)) null else a.getDouble(it) }
    }
}

data class DisciplineInfo(val id: String, val name: String, val group: String)

val groupTitles = mapOf(
    "sprint" to "Спринт", "middle" to "Средние дистанции", "long" to "Длинные дистанции",
    "hurdles" to "Барьерный бег", "steeple" to "Бег с препятствиями", "relay" to "Эстафеты",
)

val ageTitles = mapOf(
    "adult" to "Взрослые / юниоры до 23", "u20" to "Юниоры до 20 лет", "u18" to "До 18 лет",
    "u16" to "До 16 лет", "u14" to "До 14 лет",
)

class NormsTable(val json: String) {
    private val j = JSONObject(json)
    val version: String = j.getString("version")
    val source: String = j.optString("source")
    val verified: Boolean = j.optBoolean("verified", false)
    val ranks: List<String> = j.getJSONArray("ranks").strings()
    val conditions: Map<String, String> = j.optJSONObject("conditions")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } } ?: emptyMap()
    val rankMinLevel: Map<String, Level> = j.optJSONObject("rankMinLevel")?.let { o -> o.keys().asSequence().associateWith { Level.of(o.getString(it)) } } ?: emptyMap()
    val rankMinAge: Map<String, Int> = j.optJSONObject("rankMinAge")?.let { o -> o.keys().asSequence().associateWith { o.getInt(it) } } ?: emptyMap()
    val windRanks: Set<String> = j.optJSONArray("windRanks")?.strings()?.toSet() ?: setOf("МСМК", "МС")
    val events: List<NormEvent> = j.getJSONArray("events").let { a -> (0 until a.length()).map { NormEvent(a.getJSONObject(it)) } }

    fun disciplinesFor(sex: Sex): List<DisciplineInfo> =
        events.filter { it.sex == sex }.distinctBy { it.discipline }.map { DisciplineInfo(it.discipline, it.name, it.group) }

    fun disciplineName(id: String): String = events.firstOrNull { it.discipline == id }?.name ?: id

    fun variants(sex: Sex, d: String) = events.filter { it.sex == sex && it.discipline == d }
    fun tracksFor(sex: Sex, d: String) = variants(sex, d).mapNotNull { it.track }.distinct().sortedDescending()
    fun agesFor(sex: Sex, d: String) = variants(sex, d).map { it.age }.distinct()
    fun hasHand(sex: Sex, d: String) = variants(sex, d).any { it.timing == Timing.HAND }
    fun hasAuto(sex: Sex, d: String) = variants(sex, d).any { it.timing == Timing.AUTO }
    fun hasWater(sex: Sex, d: String) = variants(sex, d).any { it.water != null }
    fun hasWind(sex: Sex, d: String) = variants(sex, d).any { it.windRule }
    fun ageCondition(sex: Sex, d: String, age: String) =
        variants(sex, d).firstOrNull { it.age == age }?.condition?.takeIf { it.isNotEmpty() } ?: ageTitles[age] ?: age

    /** Строка норматива для результата. */
    fun eventFor(sex: Sex, r: Result): NormEvent? {
        var c = variants(sex, r.discipline).filter { it.timing == r.timing }
        if (c.isEmpty()) return null
        if (c.map { it.age }.distinct().size > 1) {
            c = c.filter { it.age == r.age }.ifEmpty { c.filter { it.age == "adult" } }
        }
        if (c.any { it.track != null }) c = c.filter { it.track == (r.track ?: 400) }.ifEmpty { c }
        if (c.any { it.water != null }) c = c.filter { it.water == (r.water ?: true) }.ifEmpty { c }
        return c.firstOrNull()
    }
}
