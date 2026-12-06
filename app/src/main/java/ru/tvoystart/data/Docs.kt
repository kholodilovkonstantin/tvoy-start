package ru.tvoystart.data

import org.json.JSONObject
import ru.tvoystart.model.LawDoc
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

/**
 * Самостоятельное отслеживание нормативных документов: приложение раз в месяц спрашивает
 * портал официального опубликования правовых актов (publication.pravo.gov.ru),
 * какие приказы Минспорта о ЕВСК вышли, и отмечает те, что касаются лёгкой атлетики.
 * Сервер и аккаунты не нужны.
 */
object DocsWatcher {
    private const val API = "http://publication.pravo.gov.ru/api/Documents"
    /** Министерство спорта Российской Федерации в справочнике портала. */
    private const val MINSPORT = "d12c90ee-64ed-4d07-a360-438c1c40b0e2"

    /** Документы, на которых основана встроенная таблица (показываются в настройках). */
    val baseDocs = listOf(
        LawDoc("0001202604230004", LocalDate.of(2026, 3, 10), "201",
            "Об утверждении ЕВСК (виды спорта, включённые в программу Игр Олимпиады) — нормы по лёгкой атлетике, приложение № 16", 2),
        LawDoc("0001202504110008", LocalDate.of(2025, 3, 3), "173", "Об утверждении положения о ЕВСК", 1),
        LawDoc("0001202507220002", LocalDate.of(2025, 7, 9), "510", "О внесении изменений в положение о ЕВСК", 1),
        LawDoc("0001202607280027", LocalDate.of(2026, 7, 28), "562", "О внесении изменений в положение о ЕВСК", 1),
    )

    /** Документы о ЕВСК, опубликованные до выпуска приложения: о них уведомлять не нужно. */
    val baseline = setOf(
        "0001202610060030", "0001202607280027", "0001202606080012", "0001202604230004", "0001202507220002",
        "0001202504110008", "0001202501270022", "0001202409020004", "0001202405290053", "0001202404120013",
    )

    /**
     * 2 — меняет нормы по лёгкой атлетике (новая ЕВСК по олимпийским видам, изменения приказа № 201);
     * 1 — меняет общие правила (положение о ЕВСК); 0 — другие виды спорта.
     */
    fun relevance(name: String): Int {
        val n = name.lowercase().replace('ё', 'е').replace(Regex("\\s+"), " ")
        val olympicSummer = "включенные в программу игр олимпиады" in n && "не включенные" !in n
        return when {
            "атлетик" in n -> 2
            Regex("№\\s*201\\b").containsMatchIn(n) || "10 марта 2026" in n -> 2
            olympicSummer -> 2
            "зимних" in n || "военно-прикладные" in n || "не включенные" in n -> 0
            "положени" in n && "классификац" in n -> 1
            else -> 0
        }
    }

    fun parse(json: String): List<LawDoc> {
        val items = JSONObject(json).optJSONArray("items") ?: return emptyList()
        return (0 until items.length()).map { i ->
            val o = items.getJSONObject(i)
            val name = o.optString("name").ifEmpty { o.optString("complexName") }.replace(Regex("\\s+"), " ").trim()
            LawDoc(
                eo = o.getString("eoNumber"),
                date = LocalDate.parse(o.getString("publishDateShort").take(10)),
                number = o.optString("number"),
                name = name,
                relevance = relevance(name),
            )
        }
    }

    /** Последние документы Минспорта со словом «классификации». Вызывать не в главном потоке. */
    fun fetch(): List<LawDoc> {
        val q = "?SignatoryAuthorityId=$MINSPORT&Name=${URLEncoder.encode("классификации", "UTF-8")}" +
            "&PageSize=10&Index=1&SortedBy=4&SortDestination=1" // на 30 записях портал иногда зависает
        val c = URL(API + q).openConnection() as HttpURLConnection
        c.connectTimeout = 30_000
        c.readTimeout = 60_000 // портал иногда отвечает медленно
        c.setRequestProperty("Accept", "application/json")
        try {
            if (c.responseCode != 200) throw IllegalStateException("Портал ответил ${c.responseCode}")
            return parse(c.inputStream.bufferedReader().readText())
        } finally {
            c.disconnect()
        }
    }
}
