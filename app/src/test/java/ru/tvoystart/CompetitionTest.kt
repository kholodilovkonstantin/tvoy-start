package ru.tvoystart

import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.tvoystart.data.Store
import ru.tvoystart.model.AgeGroup
import ru.tvoystart.model.AppData
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Coach
import ru.tvoystart.model.Competition
import ru.tvoystart.model.Entry
import ru.tvoystart.model.Level
import ru.tvoystart.model.Mark
import ru.tvoystart.model.Result
import ru.tvoystart.model.Round
import ru.tvoystart.model.Run
import ru.tvoystart.model.Sex
import ru.tvoystart.model.Status
import ru.tvoystart.work.ReminderWorker
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class CompetitionTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private lateinit var st: AppState
    private val past = LocalDate.of(2026, 11, 7)

    @Before fun setUp() {
        AppState.resetForTests()
        val g = mutableListOf(
            Athlete(id = "a1", name = "Иванов", sex = Sex.M, birthYear = 2005, disciplines = mutableListOf("100")),
            Athlete(id = "a2", name = "Петрова", sex = Sex.F, birthYear = 2011, disciplines = mutableListOf("100")),
            Athlete(id = "m3", name = "Сидоров", sex = Sex.M, birthYear = 2006),
            Athlete(id = "m4", name = "Кузнецов", sex = Sex.M, birthYear = 2006),
            Athlete(id = "m5", name = "Орлов", sex = Sex.M, birthYear = 2007),
        )
        Store(ctx).save(AppData(role = AppRole.COACH, coach = Coach("Тренер"), group = g))
        st = AppState.get(ctx)
    }

    private fun entry(cid: String, aid: String) = st.competition(cid)!!.entries.first { it.athleteId == aid }

    @Test fun ageGroups() {
        assertEquals(AgeGroup.U18, AgeGroup.of(2026 - 2010))
        assertEquals("2011–2012 г. р.", AgeGroup.U16.years(2026))
        assertEquals("2013 г. р. и моложе", AgeGroup.U14.years(2026))
    }

    @Test fun heatsAndFinal() {
        st.saveCompetition(Competition(id = "c1", name = "Кубок", level = Level.OBLAST, date = past, disciplines = mutableListOf("100")))
        st.addEntries("c1", "100", listOf("a1", "a2"))
        st.setRuns("c1", entry("c1", "a1").id, listOf(
            Run(round = Round.HEAT, seconds = 11.40, place = 2),
            Run(round = Round.FINAL, seconds = 11.20, place = 1),
        ))
        val e = entry("c1", "a1")
        assertEquals(11.20, e.best!!.seconds!!, 1e-9); assertEquals(1, e.place)
        val rs = st.athlete("a1")!!.results
        assertEquals(2, rs.size)                                      // оба забега в карточке
        assertEquals(setOf("Забег", "Финал"), rs.map { it.round }.toSet())
        assertEquals("I", st.q.forDiscipline(st.athlete("a1")!!, "100").rank)
        assertFalse(st.competition("c1")!!.finished(past))            // у Петровой нет данных
        st.setRuns("c1", entry("c1", "a2").id, listOf(Run(mark = Mark.DNS)))
        assertTrue(st.competition("c1")!!.finished(past))
        // удалили забег — пропал и результат
        st.setRuns("c1", entry("c1", "a1").id, listOf(st.competition("c1")!!.entries.first { it.athleteId == "a1" }.runs.last()))
        assertEquals(1, st.athlete("a1")!!.results.size)
    }

    @Test fun relayTeam() {
        st.saveCompetition(Competition(id = "c2", name = "Эстафеты", date = past, disciplines = mutableListOf("4x100")))
        st.saveTeam("c2", Entry(discipline = "4x100", team = mutableListOf("a1", "m3", "m4", "m5"), teamName = "СШОР-1"))
        val e = st.competition("c2")!!.entries.single()
        st.setRuns("c2", e.id, listOf(Run(seconds = 44.10)))
        listOf("a1", "m3", "m4", "m5").forEach { id ->
            val r = st.athlete(id)!!.results.single()
            assertEquals("4x100", r.discipline); assertEquals(44.10, r.seconds, 1e-9)
        }
        assertEquals("I", st.q.forDiscipline(st.athlete("m3")!!, "4x100").rank)
        // замена участника: результат переходит к новому
        st.saveTeam("c2", e.copy(team = mutableListOf("a1", "m3", "m4", "a2")))
        assertTrue(st.athlete("m5")!!.results.isEmpty())
        assertEquals(1, st.athlete("a2")!!.results.size)
    }

    @Test fun multiDay() {
        val d1 = LocalDate.of(2026, 12, 5)
        val c = Competition(id = "c3", name = "Первенство", date = d1, dateTo = d1.plusDays(2), disciplines = mutableListOf("100", "200"),
            discDays = mutableMapOf("200" to d1.plusDays(1)))
        st.saveCompetition(c)
        val comp = st.competition("c3")!!
        assertTrue(comp.multiDay); assertEquals(3, comp.days.size)
        assertEquals(d1.plusDays(1), comp.dayOf("200")); assertEquals(d1, comp.dayOf("100"))
        st.addEntries("c3", "200", listOf("a1"))
        st.setRuns("c3", entry("c3", "a1").id, listOf(Run(seconds = 23.0)))
        assertEquals(d1.plusDays(1), st.athlete("a1")!!.results.single().date)  // дата результата — день дистанции
        assertTrue(st.competition("c3")!!.allFilled)
        assertFalse(st.competition("c3")!!.finished(d1.plusDays(1)))           // последний день не наступил
        assertTrue(st.competition("c3")!!.finished(d1.plusDays(2)))
    }

    @Test fun reminders() {
        st.saveCompetition(Competition(id = "r1", name = "Прошло", date = LocalDate.of(2026, 11, 20)))
        st.addEntries("r1", "100", listOf("a1"))
        st.saveCompetition(Competition(id = "r2", name = "Сегодня", date = LocalDate.of(2026, 11, 21)))
        val today = LocalDate.of(2026, 11, 21)
        assertEquals(listOf("r1"), ReminderWorker.dueReminders(st.data, today, emptySet()).map { it.id })
        assertTrue(ReminderWorker.dueReminders(st.data, today, setOf("r1")).isEmpty())   // один раз
        st.setRuns("r1", entry("r1", "a1").id, listOf(Run(seconds = 11.5)))
        assertTrue(ReminderWorker.dueReminders(st.data, today, emptySet()).isEmpty())    // данные внесены
    }

    @Test fun pbAndSeason() {
        val a = Athlete(name = "T", sex = Sex.M, birthYear = 2005, disciplines = mutableListOf("100"))
        val r1 = Result(discipline = "100", seconds = 11.9, level = Level.OBLAST, date = LocalDate.of(2026, 5, 1), status = Status.CONFIRMED)
        val r2 = Result(discipline = "100", seconds = 11.40, level = Level.OBLAST, date = LocalDate.of(2026, 10, 15), status = Status.CONFIRMED)
        val r3 = Result(discipline = "100", seconds = 11.7, level = Level.OBLAST, date = LocalDate.of(2026, 11, 1), status = Status.CONFIRMED)
        a.results += listOf(r1, r2, r3)
        assertTrue(st.q.isPb(a, r1)); assertTrue(st.q.isPb(a, r2)); assertFalse(st.q.isPb(a, r3))
        val s = st.q.seasonSummary(listOf(a), listOf(LocalDate.of(2026, 10, 15)), LocalDate.of(2026, 11, 23))
        assertEquals(1, s.pbs); assertEquals(2, s.starts); assertEquals(1, s.competitions)
        assertEquals(listOf("T — 100 м: II → I"), s.newRanks)
    }

    @Test fun migratesVersion12Data() {
        val old = """{"id":"o1","name":"Старое","lvl":"CITY","date":"2026-11-01","place":"","tr":400,"disc":["100"],"ages":[],
            "e":[{"a":"a1","d":"100","s":11.5,"t":"AUTO","pl":3,"w":null,"m":"NONE","r":"res1"}]}"""
        val c = Competition.fromJson(JSONObject(old))
        val e = c.entries.single()
        assertEquals("a1", e.athleteId); assertEquals(11.5, e.best!!.seconds!!, 1e-9); assertEquals(3, e.place)
        assertEquals("res1", e.runs.single().results["a1"])
        assertTrue(c.finished(LocalDate.of(2026, 11, 2)))
    }

    @Test fun removingAthleteRemovesEntries() {
        st.saveCompetition(Competition(id = "c4", name = "Старт", date = past, disciplines = mutableListOf("100")))
        st.addEntries("c4", "100", listOf("a1"))
        st.removeAthlete("a1")
        assertTrue(st.competition("c4")!!.entries.isEmpty())
    }
}
