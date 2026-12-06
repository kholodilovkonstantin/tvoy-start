package ru.tvoystart

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.tvoystart.data.Store
import ru.tvoystart.model.AppData
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Coach
import ru.tvoystart.model.Level
import ru.tvoystart.model.Result
import ru.tvoystart.model.Sex
import ru.tvoystart.model.Status
import ru.tvoystart.widget.loadAthlete
import ru.tvoystart.widget.loadCoach
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class WidgetDataTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    private fun a() = Athlete(name = "Иванов", sex = Sex.M, birthYear = 2005, disciplines = mutableListOf("100", "200"), mainDiscipline = "100").apply {
        results += Result(discipline = "100", seconds = 11.30, level = Level.OBLAST, date = LocalDate.now().minusDays(3))
        results += Result(discipline = "200", seconds = 23.80, level = Level.OBLAST, date = LocalDate.now().minusDays(3))
    }

    @Test fun athlete() {
        Store(ctx).save(AppData(role = AppRole.ATHLETE, me = a()))
        val d = loadAthlete(ctx)
        assertEquals("I", d.rank)
        assertEquals("Квалификация: I", d.rankFull)
        assertEquals("Ориентир КМС: 10,94", d.next)
        assertEquals("−0,36 с", d.gap)
        assertTrue(d.pbsb.contains("PB 11,30"))
        assertEquals(1, d.others.size)
        assertTrue(d.others[0], d.others[0].startsWith("200 м · II"))
    }

    @Test fun coach() {
        val x = a().apply { results += Result(discipline = "100", seconds = 11.2, status = Status.PENDING) }
        Store(ctx).save(AppData(role = AppRole.COACH, coach = Coach("Тренер"), group = mutableListOf(x)))
        val d = loadCoach(ctx)
        assertEquals("Моя группа · 1", d.title)
        assertEquals("⏳ Ждут подтверждения: 1", d.pending)
        assertTrue(d.lines[0], d.lines[0].startsWith("Иванов · 100 м · I → КМС −0,36"))
    }
}
