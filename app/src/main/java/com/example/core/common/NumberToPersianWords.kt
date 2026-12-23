package com.example.core.common

/**
 * Converts integer Rial/Toman amounts into natural Persian words for salary slips.
 */
object NumberToPersianWords {
    private val ones = arrayOf("", "یک", "دو", "سه", "چهار", "پنج", "شش", "هفت", "هشت", "نه")
    private val teens = arrayOf(
        "ده", "یازده", "دوازده", "سیزده", "چهارده",
        "پانزده", "شانزده", "هفده", "هجده", "نوزده"
    )
    private val tens = arrayOf("", "", "بیست", "سی", "چهل", "پنجاه", "شصت", "هفتاد", "هشتاد", "نود")
    private val hundreds = arrayOf(
        "", "صد", "دویست", "سیصد", "چهارصد",
        "پانصد", "ششصد", "هفتصد", "هشتصد", "نهصد"
    )
    private val scales = arrayOf("", "هزار", "میلیون", "میلیارد", "تریلیون")

    fun convert(amount: Long, currencyUnit: String = "ریال"): String {
        if (amount == 0L) return "صفر $currencyUnit"
        val isNegative = amount < 0L
        var n = kotlin.math.abs(amount)
        val parts = mutableListOf<String>()
        var scaleIdx = 0

        while (n > 0L && scaleIdx < scales.size) {
            val chunk = (n % 1000L).toInt()
            if (chunk != 0) {
                val chunkText = convertUnder1000(chunk)
                val scale = scales[scaleIdx]
                val combined = if (scale.isNotEmpty()) "$chunkText $scale" else chunkText
                parts.add(combined)
            }
            n /= 1000L
            scaleIdx++
        }

        val words = parts.reversed().joinToString(" و ")
        val prefix = if (isNegative) "منفی " else ""
        return "$prefix$words $currencyUnit"
    }

    private fun convertUnder1000(num: Int): String {
        val out = mutableListOf<String>()
        val h = num / 100
        val rem = num % 100
        if (h > 0) out.add(hundreds[h])
        when {
            rem in 1..9 -> out.add(ones[rem])
            rem in 10..19 -> out.add(teens[rem - 10])
            rem >= 20 -> {
                val t = rem / 10
                val o = rem % 10
                if (t > 0) out.add(tens[t])
                if (o > 0) out.add(ones[o])
            }
        }
        return out.joinToString(" و ")
    }
}
