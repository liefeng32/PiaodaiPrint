package com.piaodai.print.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

object Formats {
    fun oneDecimal(value: Float): String = String.format(Locale.US, "%.1f", value)

    fun timestamp(millis: Long): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        return fmt.format(Date(millis))
    }

    fun shortTime(millis: Long): String {
        val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
        return fmt.format(Date(millis))
    }

    fun mmPx(value: Float): Int = (value * 8f).roundToInt()
}
