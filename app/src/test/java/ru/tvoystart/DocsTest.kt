package ru.tvoystart

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import ru.tvoystart.data.DocsWatcher
import ru.tvoystart.data.NormsRepo
import ru.tvoystart.data.Store
import ru.tvoystart.model.AppData
import ru.tvoystart.model.AppRole
import ru.tvoystart.model.LawDoc
import ru.tvoystart.model.NormsTable
import java.io.File
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
class DocsTest {
    private val norms = NormsTable(File("src/main/assets/norms.json").readText())
    private val store get() = Store(ApplicationProvider.getApplicationContext())
    /** Таблица нормативов в тестах не скачивается: проверяем только документы Минспорта. */
    private val noTable: () -> ru.tvoystart.data.NormsUpdate? = { null }

    @Test fun relevanceOnRealTitles() {
        assertEquals(2, DocsWatcher.relevance("Об утверждении Единой всероссийской спортивной классификации (виды спорта, включенные в программу Игр Олимпиады)"))
        assertEquals(0, DocsWatcher.relevance("Об утверждении Единой всероссийской спортивной классификации (виды спорта, не включенные в программы Игр Олимпиады, Олимпийских зимних игр, а также не являющиеся военно-прикладными)"))
        assertEquals(0, DocsWatcher.relevance("Об утверждении Единой всероссийской спортивной классификации (военно-прикладные и служебно-прикладные виды спорта)"))
        assertEquals(1, DocsWatcher.relevance("О внесении изменений в положение о Единой всероссийской спортивной классификации, утвержденное приказом Министерства спорта Российской Федерации от 3 марта 2025 г. № 173"))
        assertEquals(2, DocsWatcher.relevance("О внесении изменений в приказ Минспорта России от 10 марта 2026 г. № 201 «Об утверждении Единой всероссийской спортивной классификации (виды спорта, включенные в программу Игр Олимпиады)»"))
        assertEquals(0, DocsWatcher.relevance("О внесении изменений в Единую всероссийскую спортивную классификацию (виды спорта, включенные в программу Олимпийских зимних игр)"))
    }

    @Test fun parsesPortalResponse() {
        val json = """{"items":[{"eoNumber":"0001202604230004","publishDateShort":"2026-04-23T00:00:00","complexName":"Приказ Министерства спорта Российской Федерации от 10.03.2026 № 201","name":"Об утверждении Единой всероссийской спортивной классификации (виды спорта, включенные в программу Игр Олимпиады)","number":"201","documentDate":"2026-03-10T00:00:00"}],"itemsTotalCount":39,"itemsPerPage":30,"currentPage":1,"pagesTotalCount":2}"""
        val d = DocsWatcher.parse(json).single()
        assertEquals("0001202604230004", d.eo); assertEquals(LocalDate.of(2026, 4, 23), d.date); assertEquals(2, d.relevance)
        assertEquals("http://publication.pravo.gov.ru/document/0001202604230004", d.url)
    }

    private fun doc(eo: String, name: String) = LawDoc(eo, LocalDate.of(2027, 2, 1), "77", name, DocsWatcher.relevance(name))

    @Test fun onlyNewRelevantDocsRaiseAlert() {
        val data = AppData(role = AppRole.ATHLETE)
        // Первая проверка: только уже известные документы — тишина
        val first = NormsRepo.monthlyCheck(store, data, norms, noTable) { DocsWatcher.baseline.map { doc(it, "Об утверждении положения о ЕВСК") } }
        assertNull(first.notification); assertTrue(data.docAlerts.isEmpty()); assertEquals(LocalDate.now(), data.lastNormsCheck)
        // Вышел документ по другим видам спорта — тишина
        val other = NormsRepo.monthlyCheck(store, data, norms, noTable) { listOf(doc("0001202702010001", "Об утверждении ЕВСК (военно-прикладные и служебно-прикладные виды спорта)")) }
        assertNull(other.notification)
        // Вышли изменения приказа № 201 — уведомление и баннер
        val ours = NormsRepo.monthlyCheck(store, data, norms, noTable) { listOf(doc("0001202702010002", "О внесении изменений в приказ Минспорта России от 10 марта 2026 г. № 201")) }
        assertTrue(ours.notification!!, ours.notification!!.contains("может изменить нормативы по лёгкой атлетике"))
        assertEquals(1, data.docAlerts.size); assertTrue(data.normsBanner!!.contains("№ 77"))
        // Повторно о том же не сообщаем
        assertNull(NormsRepo.monthlyCheck(store, data, norms, noTable) { listOf(doc("0001202702010002", "О внесении изменений в приказ … № 201")) }.notification)
    }

    @Test(expected = IllegalStateException::class) fun noNetwork() {
        NormsRepo.monthlyCheck(store, AppData(role = AppRole.ATHLETE), norms, { throw java.io.IOException("offline") }) { throw java.io.IOException("offline") }
    }
}
