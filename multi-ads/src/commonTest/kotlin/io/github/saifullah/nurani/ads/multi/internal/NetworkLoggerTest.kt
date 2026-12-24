package io.github.saifullah.nurani.ads.multi.internal

import io.github.saifullah.nurani.ads.core.AdLogger
import kotlin.test.Test
import kotlin.test.assertEquals

class NetworkLoggerTest {

    @Test
    fun aNetworkWithoutAnAdIsNoErrorOfTheWaterfall() {
        val lines = mutableListOf<String>()
        val own = object : AdLogger {
            override fun d(message: String?) { lines += "d $message" }
            override fun e(message: String?) { lines += "e $message" }
        }
        networkLogger("Home banner", own).run {
            d("ADMOB: loading")
            e("ADMOB: failed to load: No fill (code 3)")
        }
        assertEquals(
            listOf("d Home banner: ADMOB: loading", "d Home banner: ADMOB: failed to load: No fill (code 3)"),
            lines,
        )
    }
}
