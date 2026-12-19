package app.gallerycleanup.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** UI texts that depend on numbers or dates. Sizes are 1000-based, as in Android's own screens. */
object Texts {
    private val dayFormat = DateTimeFormatter.ofPattern("d MMMM", Locale.forLanguageTag("uk"))

    fun files(n: Int): String {
        val word = when {
            n % 100 in 11..14 -> "файлів"
            n % 10 == 1 -> "файл"
            n % 10 in 2..4 -> "файли"
            else -> "файлів"
        }
        return "$n $word"
    }

    fun size(bytes: Long): String {
        val kb = rounded(bytes, 1_000, 0)
        val mb = rounded(bytes, 1_000_000, 0)
        val limit = BigDecimal(1000)
        return when {
            bytes <= 0 -> "0 КБ"
            kb < limit -> "${kb.max(BigDecimal.ONE)} КБ"
            mb < limit -> "$mb МБ"
            else -> {
                val gb = rounded(bytes, 1_000_000_000, 1).stripTrailingZeros().toPlainString()
                "${gb.replace('.', ',')} ГБ"
            }
        }
    }

    private fun rounded(bytes: Long, unit: Long, digits: Int) =
        BigDecimal(bytes).divide(BigDecimal(unit), digits, RoundingMode.HALF_UP)

    /** Empty when the length is unknown. */
    fun duration(ms: Long?): String {
        if (ms == null || ms <= 0) return ""
        val total = ms / 1000
        val hours = total / 3600
        val minutes = total / 60 % 60
        val seconds = (total % 60).toString().padStart(2, '0')
        return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds" else "$minutes:$seconds"
    }

    fun dayHeader(day: LocalDate, today: LocalDate): String = when (day) {
        today -> "Сьогодні"
        today.minusDays(1) -> "Вчора"
        else -> dayFormat.format(day)
    }

    fun finishButton(marked: Int, total: Int, bytes: Long): String = when (marked) {
        0 -> "Лишити все"
        total -> "У кошик $marked · ${size(bytes)}"
        else -> "У кошик $marked · ${size(bytes)}, решту лишити"
    }

    fun reminder(items: List<MediaItem>, now: ZonedDateTime): String {
        val today = now.toLocalDate()
        val allToday = items.all { Instant.ofEpochSecond(it.addedSec).atZone(now.zone).toLocalDate() == today }
        return if (allToday) "Сьогодні нових: ${items.size}" else "Нових файлів: ${items.size}"
    }

    /** Empty when nothing went to the trash. */
    fun done(count: Int, bytes: Long): String =
        if (count == 0) "" else "У кошику ${files(count)}, ${size(bytes)}"
}
