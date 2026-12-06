package com.aistudio.khmercalendar

import com.aistudio.khmercalendar.widget.RefreshingData
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

/**
 * Glance draws a widget once per size, and each size asks for a reload when
 * the widget is refreshed: the data must still be loaded only once.
 */
class WidgetRefreshTest {

    @Test
    fun oneLoadPerRefresh_howeverManySizesAsk() = runBlocking {
        val loads = AtomicInteger()
        val data = RefreshingData("initial", loadedFor = 1L) { "load #${loads.incrementAndGet()}" }

        // Same marker as the session started with: nothing to reload.
        data.reloadFor(1L)
        assertEquals(0, loads.get())
        assertEquals("initial", data.value)

        // A refresh, seen by all five sizes at once.
        (1..5).map { async { data.reloadFor(2L) } }.awaitAll()
        assertEquals(1, loads.get())
        assertEquals("load #1", data.value)

        data.reloadFor(3L)
        assertEquals(2, loads.get())
        assertEquals("load #2", data.value)
    }

    @Test
    fun failedReload_keepsWhatTheWidgetShowed_andRetriesOnTheNextRefresh() = runBlocking {
        var fail = true
        val data = RefreshingData("old", loadedFor = 1L) { if (fail) error("disk") else "new" }

        data.reloadFor(2L)
        assertEquals("old", data.value)

        fail = false
        data.reloadFor(3L)
        assertEquals("new", data.value)
    }
}
