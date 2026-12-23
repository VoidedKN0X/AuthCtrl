package com.vknxworks.authctrl.ui.common

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnScreenTest {
    private class Page : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    private fun passes(state: Lifecycle.State): Boolean = runBlocking {
        val page = Page().also { it.registry.currentState = state }
        var done = false
        val job = launch(Dispatchers.Unconfined) { page.lifecycle.awaitOnScreen(); done = true }
        val now = done
        job.cancel()
        now
    }

    @Test
    fun goesOnWhileOnScreen() {
        assertTrue(passes(Lifecycle.State.STARTED))
        assertTrue(passes(Lifecycle.State.RESUMED))
    }

    @Test
    fun waitsInTheBackgroundUntilYouAreBack() = runBlocking {
        val page = Page().also { it.registry.currentState = Lifecycle.State.RESUMED }
        page.registry.currentState = Lifecycle.State.CREATED
        var done = false
        val job = launch(Dispatchers.Unconfined) { page.lifecycle.awaitOnScreen(); done = true }
        assertFalse(done)
        page.registry.currentState = Lifecycle.State.STARTED
        assertTrue(done)
        job.join()
    }
}
