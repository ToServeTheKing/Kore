/*
 * Copyright 2026 XBMC Foundation. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *    http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.xbmc.kore.ui.compose

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import coil3.compose.setSingletonImageLoaderFactory
import org.xbmc.kore.data.PlayerViewModel
import org.xbmc.kore.data.koreImageLoader
import org.xbmc.kore.widget.NowPlayingWidgets
import org.xbmc.kore.host.HostManager
import org.xbmc.kore.ui.BaseActivity
import org.xbmc.kore.ui.generic.VolumeControllerDialogFragmentListener
import org.xbmc.kore.ui.compose.theme.KoreTheme
import org.xbmc.kore.ui.sections.hosts.AddHostActivity

/**
 * Kore's main screen, in Compose: the navigation shell with the remote, the library sections and the mini player.
 * Sections that haven't been moved to Compose yet open their existing activities.
 */
class MainActivity : BaseActivity() {
    private val playerViewModel: PlayerViewModel by viewModels()

    companion object {
        /** Boolean extra: show the full player once the app is open, as when tapping the home screen widget */
        const val EXTRA_OPEN_PLAYER = "org.xbmc.kore.extra.OPEN_PLAYER"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Without a media center there's nothing to control: start with the setup wizard
        if (HostManager.getInstance(this).hostInfo == null) {
            startActivity(Intent(this, AddHostActivity::class.java)
                              .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK))
            finish()
            return
        }

        handleIntent(intent)
        NowPlayingWidgets.updatePickerPreview(this)

        setContent {
            setSingletonImageLoaderFactory { context -> koreImageLoader(context) }
            KoreTheme {
                KoreApp(playerViewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_PLAYER, false) == true) {
            intent.removeExtra(EXTRA_OPEN_PLAYER)
            playerViewModel.requestOpenPlayer()
        }
    }

    override fun onStart() {
        super.onStart()
        playerViewModel.startObserving()
    }

    override fun onStop() {
        playerViewModel.stopObserving()
        super.onStop()
    }

    /** The phone's volume keys change the media center's volume, if enabled in Settings */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (VolumeControllerDialogFragmentListener.handleVolumeKeyEvent(this, event)) {
            if (event.action == KeyEvent.ACTION_DOWN) playerViewModel.flashVolume()
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    /** Compose handles the window insets itself */
    override fun applyEdgeToEdgeInsets() {}
}
