package ru.tvoystart

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.tvoystart.data.Exchange
import ru.tvoystart.data.Store
import ru.tvoystart.model.AppData
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.Athlete
import ru.tvoystart.model.Coach
import ru.tvoystart.model.Level
import ru.tvoystart.model.Result
import ru.tvoystart.model.Sex
import ru.tvoystart.model.Status
import ru.tvoystart.ui.AppRoot
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(qualifiers = "w411dp-h2400dp")
class UiSmokeTest {
    @get:Rule val rule = createComposeRule()
    private val ctx get() = ApplicationProvider.getApplicationContext<android.content.Context>()

    private fun athlete() = Athlete(name = "Иванов Иван", sex = Sex.M, birthYear = 2008, disciplines = mutableListOf("100", "110h"), mainDiscipline = "100").apply {
        results += Result(discipline = "100", seconds = 11.30, level = Level.OBLAST, competition = "Первенство области", date = LocalDate.now().minusDays(20))
        results += Result(discipline = "100", seconds = 11.60, level = Level.CITY, competition = "Кубок города", date = LocalDate.now().minusDays(60))
        results += Result(discipline = "110h", seconds = 16.10, age = "u18", level = Level.CITY, competition = "Кубок города", date = LocalDate.now().minusDays(60))
    }

    @Before fun reset() { AppState.resetForTests() }

    @Test fun onboarding() {
        Store(ctx).save(AppData())
        rule.setContent { AppRoot() }
        rule.onNodeWithText("Кто вы?").assertIsDisplayed()
        rule.onNodeWithText("Спортсмен").performClick()
        rule.onNodeWithText("Анкета спортсмена").assertIsDisplayed()
        rule.onNodeWithText("Фамилия и имя").performTextInput("Петров Пётр")
        rule.onNodeWithText("Год рождения").performTextInput("2012")
        rule.onNodeWithText("100 м").performClick()
        rule.onNodeWithText("Готово").performScrollTo().performClick() // без галочки — подсказка, экран тот же
        rule.onNodeWithText("Анкета спортсмена").assertIsDisplayed()
    }

    @Test fun athleteFlow() {
        Store(ctx).save(AppData(role = AppRole.ATHLETE, me = athlete()))
        rule.setContent { AppRoot() }
        rule.onNodeWithText("Квалификация: I").assertIsDisplayed()
        rule.onNodeWithText("PB 11,30").performClick()
        rule.onNodeWithText("График прогресса".uppercase()).assertExists()
        rule.onNodeWithText("←").performClick()
        rule.onNodeWithText("Результаты").performClick()
        rule.onNodeWithText("Мои результаты").assertIsDisplayed()
        rule.onNodeWithText("＋  Новый старт").performClick()
        rule.onNodeWithText("Новый результат").assertIsDisplayed()
        rule.onNodeWithText("Время").performTextInput("10,90")
        rule.onNodeWithText("Соответствует", substring = true).assertExists()
        rule.onNodeWithText("←").performClick()
        rule.onNodeWithText("Профиль").performClick()
        rule.onNodeWithText("Анкета спортсмена").performClick()
        rule.onNodeWithText("Профиль спортсмена").assertIsDisplayed()
    }

    @Test fun coachFlow() {
        val a = athlete().apply { coachConfirms = true; results[0].status = Status.PENDING }
        Store(ctx).save(AppData(role = AppRole.COACH, coach = Coach("Сидоров С. С.", "СШОР", "Тула"), group = mutableListOf(a)))
        rule.setContent { AppRoot() }
        rule.onNodeWithText("Ближе всех к разряду".uppercase()).assertIsDisplayed()
        rule.onNodeWithText("Иванов Иван").performClick()
        rule.onNodeWithText("Дисциплины".uppercase()).assertIsDisplayed()
        rule.onNodeWithText("←").performClick()
        rule.onNodeWithText("Проверка").performClick()
        rule.onNodeWithText("Подтвердить").performClick()
        rule.waitForIdle()
        assert(AppState.get(ctx).data.group[0].results.none { it.status == Status.PENDING })
        // код от спортсмена
        val code = Exchange.resultCode(a, a.results[1].copy(status = Status.PENDING))
        val msg = AppState.get(ctx).importCode(code)
        assert(msg.contains("ждёт подтверждения")) { msg }
        rule.onNodeWithText("Профиль").performClick()
        rule.onNodeWithText("Профиль тренера").assertIsDisplayed()
        // Соревнования: создать, заявить, внести результат — уходит в «Прошедшие»
        rule.onNodeWithText("Предстоящие").performClick()
        rule.onNodeWithText("＋  Соревнование").performClick()
        rule.onNodeWithText("Название").performTextInput("Первенство области")
        rule.onNodeWithText("Место проведения").performTextInput("Тула, стадион «Арсенал»")
        rule.onNodeWithText("100 м").performScrollTo().performClick()
        rule.onNodeWithText("Сохранить").performScrollTo().performClick()
        rule.onNodeWithText("100 м · 0".uppercase()).assertExists()
        rule.onNodeWithText("＋ Спортсмен").performClick()
        rule.onNodeWithText("Иванов Иван").performClick()
        rule.onNodeWithText("Добавить (1)").performClick()
        rule.onNodeWithText("внести").performClick()
        rule.onNodeWithText("Время").performTextInput("11,05")
        rule.onNodeWithText("Место").performTextInput("2")
        rule.onNodeWithText("Сохранить").performClick()
        rule.waitForIdle()
        val st = AppState.get(ctx)
        val c = st.data.competitions.single()
        assert(c.allFilled && !c.finished()) // дата в будущем — ещё в «Предстоящих»
        assert(st.data.group[0].results.any { it.competition == "Первенство области" && it.seconds == 11.05 && it.status == Status.CONFIRMED })
        rule.onNodeWithText("Результаты внесены", substring = true).assertExists()
        rule.onNodeWithText("←").performClick()
        rule.onNodeWithText("Прошедшие").performClick()
        rule.onNodeWithText("Итоги сезона", substring = true).assertExists()
        rule.onNodeWithText("Группа").performClick()
        rule.onNodeWithText("До 20 лет").assertExists()
    }
}
