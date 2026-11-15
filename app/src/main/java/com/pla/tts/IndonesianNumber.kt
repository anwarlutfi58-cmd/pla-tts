package com.pla.tts

object IndonesianNumber {
    private val satuan = arrayOf(
        "nol", "satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan",
        "sepuluh", "sebelas", "dua belas", "tiga belas", "empat belas", "lima belas", "enam belas", 
        "tujuh belas", "delapan belas", "sembilan belas"
    )

    fun toWords(n: Long): String = when {
        n < 0L -> "minus " + toWords(-n)
        n < 20L -> satuan[n.toInt()]
        n < 100L -> {
            val puluh = n / 10
            val sisa = n % 10
            val prefix = if (puluh == 1) "sepuluh" else "${satuan[puluh.toInt()]} puluh"
            if (sisa == 0L) prefix else "$prefix ${satuan[sisa.toInt()]}"
        }
        n < 200L -> if (n == 100L) "seratus" else "seratus ${toWords(n - 100)}"
        n < 1000L -> {
            val ratus = n / 100
            val sisa = n % 100
            val prefix = "${satuan[ratus.toInt()]} ratus"
            if (sisa == 0L) prefix else "$prefix ${toWords(sisa)}"
        }
        n < 2000L -> if (n == 1000L) "seribu" else "seribu ${toWords(n - 1000)}"
        n < 1_000_000L -> {
            val ribu = n / 1000
            val sisa = n % 1000
            val prefix = "${toWords(ribu)} ribu"
            if (sisa == 0L) prefix else "$prefix ${toWords(sisa)}"
        }
        n < 1_000_000_000L -> {
            val juta = n / 1_000_000
            val sisa = n % 1_000_000
            val prefix = "${toWords(juta)} juta"
            if (sisa == 0L) prefix else "$prefix ${toWords(sisa)}"
        }
        n < 1_000_000_000_000L -> {
            val miliar = n / 1_000_000_000
            val sisa = n % 1_000_000_000
            val prefix = "${toWords(miliar)} miliar"
            if (sisa == 0L) prefix else "$prefix ${toWords(sisa)}"
        }
        else -> n.toString()
    }

    fun toWords(n: Double): String {
        val bulat = n.toLong()
        val desimal = ((n - bulat) * 100).toInt().coerceAtLeast(0)
        return if (desimal == 0) toWords(bulat)
        else "${toWords(bulat)} koma ${toWords(desimal.toLong())}"
    }
}