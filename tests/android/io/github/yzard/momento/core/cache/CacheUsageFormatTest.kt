package io.github.yzard.momento.core.cache

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class CacheUsageFormatTest {
    @Test fun usesBinaryUnitsAndGroupedCounts() {
        val locale=Locale.getDefault()
        try {
            Locale.setDefault(Locale.US)
            val mib=1048576L
            assertEquals("0 MiB / 512 MiB\nNo cached items",CacheUsage(0,0,0,0,512*mib).formatted())
            for ((value,label) in listOf(3.2 to "3.2 MiB",10.0 to "10 MiB",213.0 to "213 MiB",1434.0 to "1.4 GiB")) {
                assertEquals("$label / 2 GiB\n1,200 media · 1 map tiles · 2 faces",CacheUsage((value*mib).toLong(),1200,1,2,2048*mib).formatted())
            }
        } finally { Locale.setDefault(locale) }
    }
}
