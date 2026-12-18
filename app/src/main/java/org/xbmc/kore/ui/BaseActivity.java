/*
 * Copyright 2015 Synced Synapse. All rights reserved.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.xbmc.kore.ui;

import android.content.SharedPreferences;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewParent;

import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.color.DynamicColors;

import org.xbmc.kore.R;
import org.xbmc.kore.Settings;
import org.xbmc.kore.utils.EdgeToEdgeUtils;
import org.xbmc.kore.utils.Utils;

/**
 * Base activity, where common behaviour is implemented
 */
public abstract class BaseActivity extends AppCompatActivity {
    private static int openActivities = 0;
    private static int pendingRecreations = 0;

    /**
     * @return true if Kore has at least one screen open (created and not destroyed), even if
     * it is currently in the background
     */
    public static boolean isAppOpen() {
        return openActivities > 0;
    }

    @Override
    protected void onDestroy() {
        // Keep counting an activity that is being recreated due to a configuration change
        if (isChangingConfigurations()) {
            pendingRecreations++;
        } else {
            openActivities--;
        }
        super.onDestroy();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
//        StrictMode.setThreadPolicy(new StrictMode.ThreadPolicy.Builder()
//                                           .detectDiskReads()
//                                           .detectDiskWrites()
//                                           .detectNetwork()   // or .detectAll() for all detectable problems
//                                           .penaltyLog()
//                                           .build());
//        StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder()
//                                       .detectLeakedSqlLiteObjects()
//                                       .detectLeakedClosableObjects()
//                                       .penaltyLog()
//                                       .penaltyDeath()
//                                       .build());

        if (pendingRecreations > 0) {
            pendingRecreations--;
        } else {
            openActivities++;
        }
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(this);

        String themeColor = prefs.getString(Settings.KEY_PREF_THEME_COLOR, Settings.DEFAULT_PREF_THEME_COLOR),
                themeVariant = prefs.getString(Settings.KEY_PREF_THEME_VARIANT, Settings.DEFAULT_PREF_THEME_VARIANT);
        setTheme(Settings.getThemeResourceId(themeColor, themeVariant));
        if (Utils.isSOrLater() && themeColor.equals(Settings.THEME_COLOR_SYSTEM)) {
            DynamicColors.applyToActivityIfAvailable(this);
        }

        String preferredLocale = prefs.getString(Settings.KEY_PREF_SELECTED_LANGUAGE, null);
        if (!TextUtils.isEmpty(preferredLocale))
            Utils.setLocale(this, preferredLocale);

        // Registered before super.onCreate, so that fragments restored there are also padded
        EdgeToEdgeUtils.padFragmentsScrollingContent(this);
        super.onCreate(savedInstanceState);
        EdgeToEdgeUtils.enable(this);
    }

    @Override
    public void onContentChanged() {
        super.onContentChanged();
        applyEdgeToEdgeInsets();
    }

    /**
     * Called after the content view is set, to keep the screen's content clear of the system bars, given that
     * the window is drawn edge-to-edge. By default, the area with the toolbar is padded below the status bar
     * and the scrolling content of the activity layout is padded above the navigation bar (fragments' scrolling
     * content is padded as their views are created). Override for screens that handle the insets differently.
     */
    protected void applyEdgeToEdgeInsets() {
        View toolbar = findViewById(R.id.default_toolbar);
        if (toolbar == null) {
            // Without a toolbar (e.g. the host wizard), keep the whole content clear of the system bars
            View content = findViewById(android.R.id.content);
            EdgeToEdgeUtils.applyPadding(content, EdgeToEdgeUtils.ALL);
            EdgeToEdgeUtils.excludeFromAutoPadding(content);
            return;
        } else {
            ViewParent parent = toolbar.getParent();
            // In a collapsing app bar, pad its parent, so that the app bar doesn't scroll under the status bar
            if (parent instanceof AppBarLayout) parent = parent.getParent();
            if (parent instanceof View) {
                EdgeToEdgeUtils.applyPadding((View) parent,
                                             EdgeToEdgeUtils.LEFT | EdgeToEdgeUtils.TOP | EdgeToEdgeUtils.RIGHT);
            }
        }
        EdgeToEdgeUtils.padScrollingContent(findViewById(android.R.id.content));
    }
}
