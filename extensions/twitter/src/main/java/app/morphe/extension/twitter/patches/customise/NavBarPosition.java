/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.extension.twitter.patches.customise;

import android.app.Activity;
import android.app.Application;
import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;

import app.morphe.extension.crimera.PikoUtils;
import app.morphe.extension.shared.ResourceType;
import app.morphe.extension.shared.ResourceUtils;
import app.morphe.extension.twitter.Pref;

/**
 * Applies the user selected navigation bar position.
 *
 * <p>X decides the navigation bar position from the current window size. On foldables and
 * tablets that means the bar can move to the left edge when the large screen is unfolded.
 * The view based fallback below keeps the selected position stable even if the app changes
 * its mind after a configuration change.</p>
 */
@SuppressWarnings("unused")
public final class NavBarPosition {
    private static final String[] BOTTOM_BAR_IDS = {
            "bottom_bar",
            "navigation_bar",
            "nav_bar",
    };

    private static final String[] LEFT_BAR_IDS = {
            "navigation_rail",
            "nav_rail",
            "navigation_rail_view",
            "side_nav",
            "side_navigation",
    };

    private static final int RAIL_WIDTH_DP = 80;

    private static boolean installed;
    private static WeakReference<Activity> resumedActivity = new WeakReference<>(null);

    private NavBarPosition() {
    }

    /**
     * Injection point.
     */
    public static void install() {
        if (installed) {
            return;
        }

        try {
            Context context = app.morphe.extension.shared.Utils.getContext();
            if (!(context instanceof Application)) {
                return;
            }

            Application application = (Application) context;
            application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override
                public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
                }

                @Override
                public void onActivityStarted(Activity activity) {
                }

                @Override
                public void onActivityResumed(Activity activity) {
                    resumedActivity = new WeakReference<>(activity);
                    applyWhenAttached(activity);
                }

                @Override
                public void onActivityPaused(Activity activity) {
                }

                @Override
                public void onActivityStopped(Activity activity) {
                }

                @Override
                public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
                }

                @Override
                public void onActivityDestroyed(Activity activity) {
                    if (resumedActivity.get() == activity) {
                        resumedActivity.clear();
                    }
                }
            });

            application.registerComponentCallbacks(new ComponentCallbacks() {
                @Override
                public void onConfigurationChanged(Configuration newConfig) {
                    applyWhenAttached(resumedActivity.get());
                }

                @Override
                public void onLowMemory() {
                }
            });

            installed = true;
        } catch (Throwable throwable) {
            PikoUtils.logger("NavBarPosition install failed: " + throwable);
        }
    }

    private static void applyWhenAttached(Activity activity) {
        if (activity == null) {
            return;
        }

        View decorView = activity.getWindow() == null ? null : activity.getWindow().getDecorView();
        if (decorView == null) {
            return;
        }

        decorView.post(() -> apply(activity));
        // X applies some of its own navigation layout changes after the first layout pass,
        // so apply once more after the activity has settled.
        decorView.postDelayed(() -> apply(activity), 350);
    }

    /**
     * Injection point. Can also be called again after a configuration change.
     */
    public static void apply(Activity activity) {
        if (activity == null) {
            return;
        }

        String position = Pref.navbarPosition();
        if (Pref.NAVBAR_POSITION_DEFAULT.equals(position)) {
            return;
        }

        try {
            View bottomBar = findFirstViewById(activity, BOTTOM_BAR_IDS);
            if (bottomBar == null) {
                return;
            }

            if (Pref.NAVBAR_POSITION_LEFT.equals(position)) {
                View leftBar = findFirstViewById(activity, LEFT_BAR_IDS);
                if (leftBar != null && leftBar != bottomBar) {
                    bottomBar.setVisibility(View.GONE);
                    leftBar.setVisibility(View.VISIBLE);
                    return;
                }

                applyLeftRail(activity, bottomBar);
            } else {
                applyBottomBar(bottomBar);
            }
        } catch (Throwable throwable) {
            PikoUtils.logger("NavBarPosition apply failed: " + throwable);
        }
    }

    private static void applyBottomBar(View bar) {
        ViewGroup.LayoutParams layoutParams = bar.getLayoutParams();
        if (layoutParams != null) {
            layoutParams.width = ViewGroup.LayoutParams.MATCH_PARENT;
            layoutParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            setGravity(layoutParams, Gravity.BOTTOM);
            bar.setLayoutParams(layoutParams);
        }

        bar.setVisibility(View.VISIBLE);
        bar.setPivotX(0.0f);
        bar.setPivotY(0.0f);
        bar.setRotation(0.0f);
        bar.setTranslationX(0.0f);
        bar.setTranslationY(0.0f);
        bar.requestLayout();
    }

    private static void applyLeftRail(Activity activity, View bar) {
        ViewGroup.LayoutParams layoutParams = bar.getLayoutParams();
        if (layoutParams == null) {
            return;
        }

        // Rotating the existing tab bar keeps all of X's click handling and badges intact.
        // Lay it out as a long horizontal strip and rotate it into a column on the left edge.
        int railWidth = dp(activity, RAIL_WIDTH_DP);
        int railHeight = Math.max(
                activity.getResources().getDisplayMetrics().heightPixels,
                dp(activity, 320)
        );

        layoutParams.width = railHeight;
        layoutParams.height = railWidth;
        setGravity(layoutParams, Gravity.START | Gravity.TOP);
        bar.setLayoutParams(layoutParams);

        bar.setVisibility(View.VISIBLE);
        bar.setPivotX(0.0f);
        bar.setPivotY(0.0f);
        bar.setRotation(90.0f);
        bar.setTranslationX(railWidth);
        bar.setTranslationY(0.0f);
        bar.requestLayout();
    }

    private static View findFirstViewById(Activity activity, String[] names) {
        for (String name : names) {
            try {
                int id = ResourceUtils.getIdentifier(ResourceType.ID, name);
                if (id == 0) {
                    continue;
                }

                View view = activity.findViewById(id);
                if (view != null) {
                    return view;
                }
            } catch (Throwable ignored) {
                // The resource does not exist in this X version.
            }
        }
        return null;
    }

    private static void setGravity(ViewGroup.LayoutParams layoutParams, int gravity) {
        Class<?> type = layoutParams.getClass();
        while (type != null) {
            try {
                Field field = type.getDeclaredField("gravity");
                field.setAccessible(true);
                field.setInt(layoutParams, gravity);
                return;
            } catch (NoSuchFieldException ignored) {
                type = type.getSuperclass();
            } catch (Throwable ignored) {
                return;
            }
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
