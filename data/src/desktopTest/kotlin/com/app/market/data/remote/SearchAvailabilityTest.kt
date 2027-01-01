package com.app.market.data.remote

import com.app.market.data.remote.google.GoogleHtmlCards
import com.app.market.data.remote.kuaibao.parseKuaibaoSearchFragment
import com.app.market.data.remote.kuaibao.withKuaibaoAvailability
import com.app.market.domain.model.market.isHiddenFromSearch
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SearchAvailabilityTest {
    private fun game(name: String = "文明6") = parseKuaibaoSearchFragment(
        """<li><a href="/a/125727.htm"><span class="sp-name">$name</span></a><p class="list-1-4">中文</p></li>""",
    ).single()

    @Test
    fun reservationIsNotInferredFromMissingStatistics() {
        val listing = game()
        val reserved = listing.withKuaibaoAvailability(
            """downInfo = {"kb_id":125727,"apkurl":null};<p>9644</p><p>预约人数</p>""",
        )
        assertTrue(reserved.isHiddenFromSearch(false, true))
        assertFalse(reserved.isHiddenFromSearch(true, false))
        assertFalse(reserved.copy(versionCode = 1).isHiddenFromSearch(true, true))
        val released = listing.withKuaibaoAvailability(
            """downInfo = {"kb_id":125727,"apkurl":"https://example.org/app.apk","package":"org.example.game"}""",
        )
        assertFalse(released.isHiddenFromSearch(true, true))
        assertFalse(released.needsPackageLookup)
    }

    @Test
    fun quickAppsRespectTheirSwitchButNonApkAndPaidDownloadsStayHidden() {
        val quick = game().copy(type = "quickGame")
        assertTrue(quick.isHiddenFromSearch(true, false))
        assertFalse(quick.isHiddenFromSearch(false, true))
        assertTrue(game().copy(type = "miniProgram").isHiddenFromSearch(false, false))
        assertTrue(game().copy(downloadBlockReason = "PC").isHiddenFromSearch(false, false))
        assertTrue(game("游戏-付费下载版").isHiddenFromSearch(false, false))
        assertFalse(game("游戏-付费解锁版").isHiddenFromSearch(true, true))
    }

    @Test
    fun playPricesStayWithinTheirOwnCard() {
        val cards = GoogleHtmlCards.parse(
            """<a href="/store/apps/details?id=app.free"></a><div>内购 ¥10</div>
               <a href="/store/apps/details?id=app.paid"><span class="VfPpfd VixbEe"><span>¥9</span></span></a>""",
        )
        assertTrue(cards.single { it.packageName == "app.free" }.offerType == 1)
        assertTrue(cards.single { it.packageName == "app.paid" }.offerType == 3)
    }
}
