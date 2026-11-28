package com.pla.tts

object IndonesianNumber {
    private val satuan = arrayOf("nol","satu","dua","tiga","empat","lima","enam","tujuh","delapan","sembilan","sepuluh","sebelas","dua belas","tiga belas","empat belas","lima belas","enam belas","tujuh belas","delapan belas","sembilan belas")
    fun toWords(n: Long): String = when {
        n < 0 -> "minus ${toWords(-n)}"; n < 20 -> satuan[n.toInt()]
        n < 100 -> { val p = n/10; val s = n%10; val pre = if (p==1L) "sepuluh" else "${satuan[p.toInt()]} puluh"; if (s==0L) pre else "$pre ${satuan[s.toInt()]}" }
        n < 200 -> if (n==100L) "seratus" else "seratus ${toWords(n-100)}"
        n < 1000 -> { val r=n/100; val s=n%100; val pre="${satuan[r.toInt()]} ratus"; if(s==0L) pre else "$pre ${toWords(s)}" }
        n < 2000 -> if (n==1000L) "seribu" else "seribu ${toWords(n-1000)}"
        n < 1_000_000 -> { val r=n/1000; val s=n%1000; val pre="${toWords(r)} ribu"; if(s==0L) pre else "$pre ${toWords(s)}" }
        n < 1_000_000_000 -> { val r=n/1_000_000; val s=n%1_000_000; val pre="${toWords(r)} juta"; if(s==0L) pre else "$pre ${toWords(s)}" }
        n < 1_000_000_000_000 -> { val r=n/1_000_000_000; val s=n%1_000_000_000; val pre="${toWords(r)} miliar"; if(s==0L) pre else "$pre ${toWords(s)}" }
        else -> n.toString()
    }
    fun toWords(n: Double): String { val b=n.toLong(); val d=String.format("%.2f",n-b).substringAfter(".").trimEnd('0').toIntOrNull()?:0; return if(d==0) toWords(b) else "${toWords(b)} koma ${toWords(d.toLong())}" }
}