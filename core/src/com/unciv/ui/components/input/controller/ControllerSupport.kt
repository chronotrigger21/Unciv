package com.unciv.ui.components.input.controller

import com.badlogic.gdx.Gdx
import com.unciv.UncivGame
import com.unciv.utils.Log

/**
 *  Platform switch for gamepad support.
 *
 *  The desktop and Android launchers set [starter] to a lambda that creates and registers [GamepadBackend].
 *  The web launcher leaves it null, so nothing the web build reaches ever names the gdx-controllers library.
 */
object ControllerSupport {
    var starter: (() -> Unit)? = null

    val isSupported get() = starter != null

    /**
     *  Called from `UncivGame.create()` once settings are loaded.
     *  [UncivGame.create] can run again (e.g. after the Android activity is recreated), and gdx-controllers keeps one
     *  manager per [com.badlogic.gdx.Application], so this only registers again when [Gdx.app] has changed.
     */
    fun startIfEnabled() {
        val start = starter
        if (start == null) return
        if (!UncivGame.Current.settings.controller.enabled) return
        if (ControllerInput.startedFor === Gdx.app) return
        try {
            start()
            ControllerInput.startedFor = Gdx.app
            Log.debug("Controller support started")
        } catch (ex: Throwable) {
            // e.g. no SDL natives for this desktop platform - the game must still run without a gamepad
            Log.error("Could not start controller support", ex)
        }
    }
}
