package com.yusencx.mangashelf.data

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

fun clamp(value: Float, min: Float, max: Float): Float = value.coerceIn(min, max)

fun progressPercent(page: Int, total: Int): Int {
    if (total <= 0) return 0
    return (((page + 1).toFloat() / total.toFloat()) * 100f)
        .toInt().coerceIn(0, 100)
}

fun formatCount(count: Int): String =
    NumberFormat.getIntegerInstance(Locale.SIMPLIFIED_CHINESE).format(count.toLong())

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1024 && unitIndex < units.size - 1) {
        value /= 1024
        unitIndex += 1
    }
    val digits = when {
        unitIndex == 0 || value >= 100 -> 0
        value >= 10 -> 1
        else -> 2
    }
    return String.format(Locale.US, "%.${digits}f %s", value, units[unitIndex])
}

fun formatDate(timestamp: Long): String {
    if (timestamp <= 0L) return "—"
    return SimpleDateFormat("yyyy/MM/dd", Locale.SIMPLIFIED_CHINESE).format(Date(timestamp))
}

fun zoomToSlider(percent: Int): Int {
    val clamped = percent.coerceIn(25, 200)
    return if (clamped <= 100) {
        ((clamped - 100) / 75f * 100f).toInt()
    } else {
        ((clamped - 100) / 100f * 100f).toInt()
    }
}

fun sliderToZoom(value: Int): Float {
    val percent = if (value <= 0) {
        100f + (value / 100f) * 75f
    } else {
        100f + (value / 100f) * 100f
    }
    return (percent.coerceIn(25f, 200f) / 100f)
}

/**
 * 与 Intl.Collator(..., { numeric: true }) 接近的自然排序：
 * 数字段按数值比较，其他字符忽略大小写。
 */
fun naturalCompare(a: String, b: String): Int {
    val left = a.lowercase(Locale.ROOT)
    val right = b.lowercase(Locale.ROOT)
    var i = 0
    var j = 0
    while (i < left.length && j < right.length) {
        val leftDigit = left[i].isDigit()
        val rightDigit = right[j].isDigit()
        if (leftDigit && rightDigit) {
            val startI = i
            val startJ = j
            while (i < left.length && left[i].isDigit()) i += 1
            while (j < right.length && right[j].isDigit()) j += 1
            val numberA = left.substring(startI, i).trimStart('0')
            val numberB = right.substring(startJ, j).trimStart('0')
            val lengthCompare = numberA.length.compareTo(numberB.length)
            if (lengthCompare != 0) return lengthCompare
            val valueCompare = numberA.compareTo(numberB)
            if (valueCompare != 0) return valueCompare
        } else {
            if (left[i] != right[j]) return left[i].compareTo(right[j])
            i += 1
            j += 1
        }
    }
    return (left.length - i).compareTo(right.length - j)
}
