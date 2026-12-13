package com.kiloxgo.kuri

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** 以游客身份访问真实论坛，只在传入 -Pkuri.live 时运行。 */
@RunWith(RobolectricTestRunner::class)
class LiveTest {
    @Test fun guestBrowsing() {
        assumeTrue(System.getProperty("kuri.live") != null)
        Http.start(ApplicationProvider.getApplicationContext<Context>())
        runBlocking {
            assertFalse(Session.signedIn())
            assertTrue(Forum.home().groups.isNotEmpty())
            val second = Forum.board(Forum.boardUrl("5"), 2)
            assertEquals(2, second.page)
            val item = second.threads.first { !it.pinned }
            val thread = Forum.thread(item.id, 1, null)
            assertEquals(item.title, thread.title)
            val quote = Forum.locate("${ForumHost}forum.php?mod=redirect&goto=findpost&pid=41230761&ptid=556336")
            println("LIVE locate=$quote")
            assertEquals("556336", quote?.thread)
        }
        assertThrows(LoginRequired::class.java) { runBlocking { Forum.board(Forum.boardUrl("30"), 1) } }
    }
}
