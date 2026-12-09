package ru.tvoystart

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.tvoystart.domain.Qualification
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Level
import ru.tvoystart.model.NormsTable
import ru.tvoystart.model.Result
import ru.tvoystart.model.Sex
import ru.tvoystart.model.Status
import ru.tvoystart.model.Timing
import ru.tvoystart.model.formatTime
import ru.tvoystart.model.parseTime
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class QualificationTest {
    private val norms = NormsTable(File("src/main/assets/norms.json").readText())
    private val q = Qualification(norms)

    private fun rank(sex: Sex, d: String, s: Double, level: Level = Level.OBLAST, wind: Double? = null, by: Int = 2000,
                     age: String = "adult", timing: Timing = Timing.AUTO, track: Int? = 400, water: Boolean? = null): String? {
        val a = Athlete(name = "T", sex = sex, birthYear = by)
        val r = Result(discipline = d, seconds = s, level = level, wind = wind, age = age, timing = timing, track = track,
            water = water, date = LocalDate.of(2026, 6, 1))
        return q.evaluate(a, r).rankIndex?.let { norms.ranks[it] }
    }

    @Test fun ranks() {
        assertEquals("I", rank(Sex.M, "100", 11.30))
        assertEquals("КМС", rank(Sex.M, "100", 10.90))
        assertEquals("I", rank(Sex.M, "100", 10.90, Level.CITY))
        assertEquals("КМС", rank(Sex.M, "100", 10.50, Level.OBLAST))
        assertEquals("МС", rank(Sex.M, "100", 10.50, Level.REGIONAL))
        assertEquals("МСМК", rank(Sex.M, "100", 10.15, Level.INTERNATIONAL))
        assertEquals("КМС", rank(Sex.M, "100", 10.50, Level.REGIONAL, wind = 2.4))
        assertEquals("I", rank(Sex.M, "100", 10.90, by = 2013))
        assertEquals("I", rank(Sex.M, "100", 11.0, timing = Timing.HAND))
        assertEquals("КМС", rank(Sex.F, "100h", 14.70, age = "u18", by = 2010))
        assertEquals("I", rank(Sex.F, "100h", 15.00))
        assertEquals("КМС", rank(Sex.M, "400", 50.40, track = 200))
        assertEquals("I", rank(Sex.M, "400", 50.40, track = 400))
        assertEquals("III", rank(Sex.M, "60", 7.95))
        assertEquals("II", rank(Sex.F, "4x400", 250.0, track = 400))
        assertEquals("I", rank(Sex.M, "2000sc", 379.5, water = false, track = null))
        assertEquals("I", rank(Sex.F, "3000sc", 700.0, track = null))
        assertEquals(null, rank(Sex.M, "60", 20.0))
    }

    /** 1.5.1: место («стадион / манеж») сохраняется у любой дисциплины. */
    @Test fun indoorTrack() {
        // 60 м: норма одна; в манеже ветер не учитывается, на стадионе при +2,4 МС не засчитывается
        assertEquals("МС", rank(Sex.M, "60", 6.80, Level.REGIONAL, wind = 2.4, track = 200))
        assertEquals("КМС", rank(Sex.M, "60", 6.80, Level.REGIONAL, wind = 2.4, track = 400))
        // стипльчез: манежной нормы нет — действует норма стадиона, даже если указан манеж
        assertEquals("I", rank(Sex.M, "2000sc", 379.5, water = false, track = 200))
        // 800 м: манежная норма мягче
        assertEquals("I", rank(Sex.M, "800", 122.0, track = 200))
        assertEquals("II", rank(Sex.M, "800", 122.0, track = 400))
    }

    @Test fun defaultTrackBySeason() {
        assertEquals(200, ru.tvoystart.model.defaultTrack(LocalDate.of(2026, 12, 9)))
        assertEquals(200, ru.tvoystart.model.defaultTrack(LocalDate.of(2027, 3, 31)))
        assertEquals(400, ru.tvoystart.model.defaultTrack(LocalDate.of(2027, 4, 1)))
        assertEquals(400, ru.tvoystart.model.defaultTrack(LocalDate.of(2026, 10, 31)))
    }

    @Test fun target() {
        val a = Athlete(name = "T", sex = Sex.M, birthYear = 2005, disciplines = mutableListOf("100"))
        a.results += Result(discipline = "100", seconds = 11.30, level = Level.OBLAST, date = LocalDate.of(2026, 6, 1))
        val d = q.forDiscipline(a, "100", LocalDate.of(2026, 7, 1))
        assertEquals("I", d.rank); assertEquals("КМС", d.nextRank); assertEquals(10.94, d.nextTarget!!, 1e-9)
        assertEquals(0.36, d.gap!!, 1e-9)
        a.coachConfirms = true
        assertEquals(null, q.forDiscipline(a, "100").rank)
        a.results[0].status = Status.CONFIRMED
        assertEquals("I", q.forDiscipline(a, "100").rank)
    }

    @Test fun time() {
        assertEquals(10.94, parseTime("10,94")!!, 1e-9)
        assertEquals(114.74, parseTime("1:54,74")!!, 1e-9)
        assertEquals(114.74, parseTime("1.54,74")!!, 1e-9)
        assertEquals(114.74, parseTime("1,54,74")!!, 1e-9)   // цифровая клавиатура без двоеточия
        assertEquals(125.40, parseTime("2,05,40")!!, 1e-9)
        assertEquals(10.9, parseTime("10,9")!!, 1e-9)         // ручной хронометраж
        assertEquals("1:54,74", formatTime(114.74))
        assertEquals("1:04,2", formatTime(64.2, hand = true))
        assertEquals("10,94", formatTime(10.94))
    }
}
