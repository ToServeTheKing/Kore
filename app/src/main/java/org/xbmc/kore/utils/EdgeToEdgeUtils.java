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
package org.xbmc.kore.utils;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.widget.AbsListView;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;

import androidx.annotation.NonNull;
import androidx.coordinatorlayout.widget.CoordinatorLayout;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.NestedScrollView;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.fragment.app.FragmentManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.color.MaterialColors;
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton;
import com.google.android.material.floatingactionbutton.FloatingActionButton;

import org.xbmc.kore.R;

/**
 * Edge-to-edge support: the app draws behind transparent status and navigation (gesture) bars, and views are
 * padded by the system bar insets so that nothing important ends up under them.
 * <p>
 * Scrolling content (lists, grids, scroll views) is padded at the bottom with clipToPadding off, so it scrolls
 * behind the navigation bar but its last item can still be scrolled clear of it. Floating action buttons are moved
 * up by the navigation bar height.
 */
public class EdgeToEdgeUtils {
    public static final int LEFT = 1, TOP = 1 << 1, RIGHT = 1 << 2, BOTTOM = 1 << 3;
    public static final int ALL = LEFT | TOP | RIGHT | BOTTOM;
    /** Bottom padding added automatically to scrolling content, skipped in excluded parts of the screen */
    private static final int AUTO_BOTTOM = 1 << 4;

    private static final int INSET_TYPES = WindowInsetsCompat.Type.systemBars() |
                                           WindowInsetsCompat.Type.displayCutout();

    /**
     * Makes the activity window draw behind transparent system bars, with system bar icons that contrast with the
     * app theme (which may differ from the system's dark mode setting)
     */
    public static void enable(@NonNull Activity activity) {
        Window window = activity.getWindow();
        WindowCompat.setDecorFitsSystemWindows(window, false);
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // Don't add a translucent scrim behind the 3-button navigation bar
            window.setNavigationBarContrastEnforced(false);
            window.setStatusBarContrastEnforced(false);
        }

        boolean lightBackground = MaterialColors.isColorLight(
                MaterialColors.getColor(activity, android.R.attr.colorBackground, Color.BLACK));
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(lightBackground);
        controller.setAppearanceLightNavigationBars(lightBackground);
    }

    /**
     * Pads the view by the system bar insets on the given sides (a combination of {@link #LEFT}, {@link #TOP},
     * {@link #RIGHT}, {@link #BOTTOM}), on top of the padding it already has. The bottom inset includes the
     * keyboard, when it is showing. Calling this again on the same view adds sides, it doesn't add more padding.
     */
    public static void applyPadding(@NonNull View view, int sides) {
        Object tag = view.getTag(R.id.tag_edge_to_edge_padding);
        InitialPadding state;
        if (tag instanceof InitialPadding) {
            state = (InitialPadding) tag;
            state.sides |= sides;
        } else {
            state = new InitialPadding(view, sides);
            view.setTag(R.id.tag_edge_to_edge_padding, state);
            ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
                InitialPadding p = (InitialPadding) v.getTag(R.id.tag_edge_to_edge_padding);
                Insets bars = windowInsets.getInsets(INSET_TYPES);
                int bottom = Math.max(bars.bottom, windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
                boolean padBottom = (p.sides & BOTTOM) != 0 ||
                                    ((p.sides & AUTO_BOTTOM) != 0 && isAutoPaddingAllowed(v));
                v.setPadding(p.left + ((p.sides & LEFT) != 0 ? bars.left : 0),
                             p.top + ((p.sides & TOP) != 0 ? bars.top : 0),
                             p.right + ((p.sides & RIGHT) != 0 ? bars.right : 0),
                             p.bottom + (padBottom ? bottom : 0));
                return windowInsets;
            });
        }
        requestApplyInsetsWhenAttached(view);
    }

    /**
     * Moves the view up by the bottom system bar inset, on top of the bottom margin it already has
     */
    public static void applyBottomMargin(@NonNull View view) {
        if (!(view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) ||
            view.getTag(R.id.tag_edge_to_edge_margin) != null) return;

        final int initialMargin = ((ViewGroup.MarginLayoutParams) view.getLayoutParams()).bottomMargin;
        view.setTag(R.id.tag_edge_to_edge_margin, initialMargin);
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            int inset = isAutoPaddingAllowed(v) ? windowInsets.getInsets(INSET_TYPES).bottom : 0;
            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
            if (lp.bottomMargin != initialMargin + inset) {
                lp.bottomMargin = initialMargin + inset;
                v.setLayoutParams(lp);
            }
            return windowInsets;
        });
        requestApplyInsetsWhenAttached(view);
    }

    /**
     * Excludes the view and everything in it from the automatic padding of scrolling content and floating buttons
     * done by {@link #padScrollingContent(View)}, for screens that handle the insets themselves
     */
    public static void excludeFromAutoPadding(@NonNull View view) {
        view.setTag(R.id.tag_edge_to_edge_exclude, Boolean.TRUE);
    }

    /**
     * Finds the vertically scrolling views and floating action buttons in the view hierarchy and pads them so
     * that they can be used above the navigation bar
     */
    public static void padScrollingContent(View view) {
        if (view == null || view instanceof ViewPager2 || view instanceof HorizontalScrollView) return;

        if (view instanceof FloatingActionButton || view instanceof ExtendedFloatingActionButton) {
            applyBottomMargin(view);
        } else if (view instanceof RecyclerView || view instanceof AbsListView ||
                   view instanceof ScrollView || view instanceof NestedScrollView) {
            ((ViewGroup) view).setClipToPadding(false);
            applyPadding(view, AUTO_BOTTOM);
        } else if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                padScrollingContent(group.getChildAt(i));
            }
        }
    }

    /**
     * Pads the scrolling content of every fragment the activity shows, as its view is created
     */
    public static void padFragmentsScrollingContent(@NonNull FragmentActivity activity) {
        activity.getSupportFragmentManager().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentViewCreated(@NonNull FragmentManager fm, @NonNull Fragment f,
                                                      @NonNull View v, android.os.Bundle savedInstanceState) {
                        padScrollingContent(v);
                    }
                }, true);
    }

    /**
     * Automatic padding is skipped in excluded parts of the screen, in bottom sheets (they pad themselves), and
     * outside the activity's own window (dialogs)
     */
    private static boolean isAutoPaddingAllowed(View view) {
        if (view.getContext() instanceof Activity) {
            Window window = ((Activity) view.getContext()).getWindow();
            if (window != null && view.getRootView() != window.getDecorView()) return false;
        }
        View current = view;
        while (current != null) {
            if (current.getTag(R.id.tag_edge_to_edge_exclude) != null) return false;
            ViewGroup.LayoutParams lp = current.getLayoutParams();
            if (lp instanceof CoordinatorLayout.LayoutParams &&
                ((CoordinatorLayout.LayoutParams) lp).getBehavior() instanceof BottomSheetBehavior) return false;
            ViewParent parent = current.getParent();
            current = (parent instanceof View) ? (View) parent : null;
        }
        return true;
    }

    private static void requestApplyInsetsWhenAttached(View view) {
        if (view.isAttachedToWindow()) {
            ViewCompat.requestApplyInsets(view);
        } else {
            view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(@NonNull View v) {
                    v.removeOnAttachStateChangeListener(this);
                    ViewCompat.requestApplyInsets(v);
                }

                @Override
                public void onViewDetachedFromWindow(@NonNull View v) { }
            });
        }
    }

    private static class InitialPadding {
        final int left, top, right, bottom;
        int sides;

        InitialPadding(View view, int sides) {
            left = view.getPaddingLeft();
            top = view.getPaddingTop();
            right = view.getPaddingRight();
            bottom = view.getPaddingBottom();
            this.sides = sides;
        }
    }
}
