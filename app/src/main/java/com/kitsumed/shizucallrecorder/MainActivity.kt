/*
 * ShizuCallRecorder: FOSS Call recording powered through ADB/Shizuku!
 *  Copyright (C) 2026-present kitsumed (Med)
 *  This software is licensed under the GNU General Public License v3 or later, with additional terms as permitted under Section 7.
 *  The full license text is available in the LICENSE file at the root of this project.
 *  This software is distributed WITHOUT ANY WARRANTY; without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 */

package com.kitsumed.shizucallrecorder

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * MainActivity is the single Android Activity entry point for CallReel.
 */
class MainActivity : AppCompatActivity() {

    companion object {
        /** Intent extra set by notifications to open the CallReel Pro upgrade dialog directly. */
        const val EXTRA_OPEN_PRO_UPGRADE = "io.github.fluxism.callreel.EXTRA_OPEN_PRO_UPGRADE"
    }

    private val openProUpgradeFlow = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleProIntent(intent)
        enableEdgeToEdge()
        setContent {
            val openProUpgrade by openProUpgradeFlow.collectAsState()
            AppNavigationScreen(
                openProUpgradeRequested = openProUpgrade,
                onProUpgradeRequestConsumed = { openProUpgradeFlow.value = false }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleProIntent(intent)
    }

    private fun handleProIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PRO_UPGRADE, false) == true) {
            openProUpgradeFlow.value = true
            intent.removeExtra(EXTRA_OPEN_PRO_UPGRADE)
        }
    }
}
