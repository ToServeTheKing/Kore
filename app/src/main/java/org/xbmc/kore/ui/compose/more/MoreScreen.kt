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
package org.xbmc.kore.ui.compose.more

import android.app.Activity
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import org.xbmc.kore.R
import org.xbmc.kore.ui.compose.openLegacy
import org.xbmc.kore.ui.sections.addon.AddonsActivity
import org.xbmc.kore.ui.sections.favourites.FavouritesActivity
import org.xbmc.kore.ui.sections.file.FileActivity
import org.xbmc.kore.ui.sections.hosts.HostManagerActivity
import org.xbmc.kore.ui.sections.localfile.LocalFileActivity
import org.xbmc.kore.ui.sections.settings.SettingsActivity
import org.xbmc.kore.ui.sections.video.PVRActivity

private data class MoreEntry(val icon: ImageVector, @StringRes val label: Int, val activity: Class<out Activity>)

private val groups = listOf(
    listOf(
        MoreEntry(Icons.Rounded.LiveTv, R.string.pvr, PVRActivity::class.java),
        MoreEntry(Icons.Rounded.Star, R.string.favourites, FavouritesActivity::class.java),
        MoreEntry(Icons.Rounded.Extension, R.string.addons, AddonsActivity::class.java),
    ),
    listOf(
        MoreEntry(Icons.Rounded.Folder, R.string.files, FileActivity::class.java),
        MoreEntry(Icons.Rounded.PhoneAndroid, R.string.local_files, LocalFileActivity::class.java),
    ),
    listOf(
        MoreEntry(Icons.Rounded.Dns, R.string.media_centers, HostManagerActivity::class.java),
        MoreEntry(Icons.Rounded.Settings, R.string.settings, SettingsActivity::class.java),
    ),
)

/** The less used sections, grouped */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreScreen() {
    val context = LocalContext.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(title = { Text(stringResource(R.string.nav_more)) }, scrollBehavior = scrollBehavior)
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp,
                                           bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize(),
        ) {
            groups.forEach { group ->
                item {
                    // A rounded container per group, with small gaps between its rows (expressive list style)
                    Column(Modifier.widthIn(max = 640.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        group.forEachIndexed { index, entry ->
                            val shape = groupItemShape(index, group.size)
                            Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
                                ListItem(
                                    headlineContent = { Text(stringResource(entry.label)) },
                                    leadingContent = {
                                        Icon(entry.icon, contentDescription = null,
                                             tint = MaterialTheme.colorScheme.primary)
                                    },
                                    trailingContent = {
                                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                                    },
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                                    modifier = Modifier.clickable { context.openLegacy(entry.activity) }
                                        .padding(vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun groupItemShape(index: Int, size: Int): RoundedCornerShape {
    val outer = 24.dp
    val inner = 6.dp
    return RoundedCornerShape(
        topStart = if (index == 0) outer else inner, topEnd = if (index == 0) outer else inner,
        bottomStart = if (index == size - 1) outer else inner, bottomEnd = if (index == size - 1) outer else inner,
    )
}
