package ru.tvoystart

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.tvoystart.data.Store
import ru.tvoystart.model.AppData
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Coach
import ru.tvoystart.model.Competition
import ru.tvoystart.model.Sex
import ru.tvoystart.ui.AppRoot
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h2400dp")
class CompetitionUiTest {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Before fun setUp() {
        AppState.resetForTests()
        val g = (1..4).map { Athlete(id = "m$it", name = "Бегун $it", sex = Sex.M, birthYear = 2006 + it % 2, disciplines = mutableListOf("100")) }
        val d = LocalDate.now().plusDays(3)
        Store(ctx).save(AppData(role = AppRole.COACH, coach = Coach("Тренер"), group = g.toMutableList(), competitions = mutableListOf(
            Competition(id = "c", name = "Летний кубок", date = d, dateTo = d.plusDays(1), place = "Тула",
                disciplines = mutableListOf("100", "4x100"), discDays = mutableMapOf("4x100" to d.plusDays(1))),
        )))
    }

    @Test fun relayHeatsAndMultiDay() {
        rule.setContent { AppRoot() }
        rule.onNodeWithText("Предстоящие").performClick()
        rule.onNodeWithText("Летний кубок").performClick()
        rule.onNodeWithText("День 2", substring = true).assertExists()
        // эстафетная команда
        rule.onNodeWithText("＋ Команда").performClick()
        rule.onNodeWithText("Этапы".uppercase()).assertExists()
        rule.onNodeWithText("Сохранить").performClick()            // без участников — подсказка, экран тот же
        rule.onNodeWithText("1-й этап").assertExists()
        rule.onNodeWithText("←").performClick()
        // несколько забегов у спортсмена
        val st = AppState.get(ctx)
        st.addEntries("c", "100", listOf("m1"))
        rule.waitForIdle()
        rule.onNodeWithText("внести").performClick()
        rule.onNodeWithText("Время").performTextInput("11,40")
        rule.onNodeWithText("＋ Ещё забег (полуфинал, финал)").performScrollTo().performClick()
        rule.onNodeWithText("Забег 2").assertExists()
        rule.onNodeWithText("Сохранить").performScrollTo().performClick()
        rule.waitForIdle()
        assert(st.competition("c")!!.entries.single().runs.size == 1) // пустой второй забег не сохраняется
        assert(st.athlete("m1")!!.results.single().round == "Забег")
        // форма многодневного соревнования
        rule.onNodeWithText("✎").performClick()
        rule.onNodeWithText("Дни дистанций".uppercase()).performScrollTo()
        rule.onNodeWithText("Сохранить").performScrollTo().performClick()
        rule.onNodeWithText("Летний кубок").assertExists()
    }
}
