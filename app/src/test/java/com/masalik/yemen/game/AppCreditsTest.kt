package com.masalik.yemen.game

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class AppCreditsTest {
    private fun files(dir: String): List<String> {
        val root = File(dir)
        assertTrue("missing $dir (tests run from app/)", root.isDirectory)
        return root.walkTopDown().filter { it.isFile }.map { it.relativeTo(root).path.replace('\\', '/') }.toList()
    }

    @Test fun everyBundledAssetIsAccountedFor() {
        val missing = files("src/main/assets").filterNot { AppCredits.accountedFor(it) }
        assertTrue("assets without a credit entry: $missing", missing.isEmpty())
    }

    @Test fun everyBundledFontAndIconIsAccountedFor() {
        val res = files("src/main/res").filter { it.startsWith("font/") || it.startsWith("mipmap-") || it.startsWith("drawable/masalik_app_icon") || it.startsWith("drawable/ic_launcher_") }
        val missing = res.filterNot { AppCredits.accountedFor(it) }
        assertTrue("res without a credit entry: $missing", missing.isEmpty())
    }

    @Test fun entriesAreCompleteAndLinksAreHttps() {
        for (e in AppCredits.entries) {
            assertTrue(e.nameAr, e.nameAr.isNotBlank() && e.originAr.isNotBlank() && e.licenseAr.isNotBlank())
            e.url?.let { assertTrue(it, it.startsWith("https://")) }
            if (e.status == CreditStatus.OPEN_LICENSE && e.covers.isNotEmpty()) assertNotNull("open-licence asset needs a source link: ${e.nameAr}", e.url)
        }
        assertTrue(AppCredits.entries.any { it.status == CreditStatus.NEEDS_OWNER_REVIEW })
        assertTrue(AppCredits.entries.any { it.status == CreditStatus.AI_GENERATED })
    }
}
