package app.gallerycleanup.core

import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class TextsTest {
    private val mb48 = 48_000_000L

    @Test
    fun fileCounts() {
        val expected = mapOf(
            1 to "1 файл", 2 to "2 файли", 5 to "5 файлів", 11 to "11 файлів",
            21 to "21 файл", 23 to "23 файли", 112 to "112 файлів",
        )
        assertEquals(expected, expected.mapValues { Texts.files(it.key) })
    }

    @Test
    fun sizes() {
        val expected = mapOf(
            0L to "0 КБ", 1L to "1 КБ", 350_000L to "350 КБ", 999_999L to "1 МБ", mb48 to "48 МБ",
            999_999_999L to "1 ГБ", 1_250_000_000L to "1,3 ГБ", 2_000_000_000L to "2 ГБ",
        )
        assertEquals(expected, expected.mapValues { Texts.size(it.key) })
    }

    @Test
    fun durations() {
        assertEquals("0:42", Texts.duration(42_000))
        assertEquals("1:02:05", Texts.duration(3_725_000))
        assertEquals("", Texts.duration(null))
        assertEquals("", Texts.duration(0))
    }

    @Test
    fun dayHeaders() {
        val today = LocalDate.of(2026, 12, 19)
        assertEquals("Сьогодні", Texts.dayHeader(today, today))
        assertEquals("Вчора", Texts.dayHeader(today.minusDays(1), today))
        assertEquals("16 грудня", Texts.dayHeader(LocalDate.of(2026, 12, 16), today))
    }

    @Test
    fun finishButton() {
        assertEquals("Лишити все", Texts.finishButton(0, 5, 0))
        assertEquals("У кошик 2 · 48 МБ, решту лишити", Texts.finishButton(2, 5, mb48))
        assertEquals("У кошик 5 · 48 МБ", Texts.finishButton(5, 5, mb48))
    }

    @Test
    fun reminders() {
        val now = ZonedDateTime.of(2026, 12, 19, 21, 0, 0, 0, ZoneId.of("Europe/Kyiv"))
        val midnight = now.toLocalDate().atStartOfDay(now.zone).toEpochSecond()
        fun items(n: Int, addedSec: Long) = List(n) { MediaItem("u$it", addedSec, 1, false, null) }
        assertEquals("Сьогодні нових: 23", Texts.reminder(items(23, midnight), now))
        assertEquals("Нових файлів: 41", Texts.reminder(items(40, midnight) + items(1, midnight - 1), now))
    }

    @Test
    fun doneSummary() {
        assertEquals("У кошику 2 файли, 48 МБ", Texts.done(2, mb48))
        assertEquals("", Texts.done(0, 0))
    }
}
