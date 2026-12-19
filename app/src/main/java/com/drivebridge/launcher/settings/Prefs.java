package com.drivebridge.launcher.settings;

import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;

import com.drivebridge.launcher.core.Favorites;
import com.drivebridge.launcher.core.NavigationPlan;

/** All user settings. Shared by the head-unit launcher and the phone settings screen. */
public final class Prefs {
    private static final String FILE = "launcher";
    private static final String MUSIC_VISIBLE = "music_visible", MUSIC_RIGHT = "music_right",
            CLOCK_24H = "clock_24h", AUTO_MAP = "auto_map", NAVIGATION = "navigation_app",
            FAVORITES = "favorites", WEATHER = "weather";

    private final SharedPreferences prefs;
    private final Context context;

    public Prefs(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = this.context.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public SharedPreferences raw() { return prefs; }

    /** -1 preserves the legacy bottom layout; 0–3 are confirmed edge workspace preferences. */
    public int dockEdge() {
        int value = prefs.getInt("dock_edge", -1);
        return value >= 0 && value <= 3 ? value : -1;
    }
    public void setDockEdge(int edge) {
        if (edge >= -1 && edge <= 3) prefs.edit().putInt("dock_edge",edge).apply();
    }

    public boolean musicVisible() { return prefs.getBoolean(MUSIC_VISIBLE, false); }
    public void setMusicVisible(boolean value) { prefs.edit().putBoolean(MUSIC_VISIBLE, value).apply(); }

    public boolean musicOnRight() { return prefs.getBoolean(MUSIC_RIGHT, false); }
    public void setMusicOnRight(boolean value) { prefs.edit().putBoolean(MUSIC_RIGHT, value).apply(); }

    public com.drivebridge.launcher.core.Palette palette() { return com.drivebridge.launcher.core.Palette.of(prefs.getString("theme", null)); }
    public void setPalette(com.drivebridge.launcher.core.Palette value) { prefs.edit().putString("theme", value.id()).apply(); }

    public boolean autoUpdateCheck() { return prefs.getBoolean("auto_update_check", true); }
    public void setAutoUpdateCheck(boolean value) { prefs.edit().putBoolean("auto_update_check", value).apply(); }
    public long lastUpdateCheck() { return prefs.getLong("update_checked_at", 0); }
    public void setLastUpdateCheck(long at) { prefs.edit().putLong("update_checked_at", at).apply(); }
    public String announcedUpdate() { return prefs.getString("update_announced", null); }
    public void setAnnouncedUpdate(String version) { prefs.edit().putString("update_announced", version).apply(); }

    public boolean setupHidden() { return prefs.getBoolean("setup_hidden", false); }
    public void setSetupHidden(boolean value) { prefs.edit().putBoolean("setup_hidden", value).apply(); }

    public boolean reduceMotion() { return prefs.getBoolean("reduce_motion", com.drivebridge.launcher.core.MotionPolicy.DEFAULT_REDUCED); }
    public void setReduceMotion(boolean value) { prefs.edit().putBoolean("reduce_motion", value).apply(); }

    public boolean clock24h() { return prefs.getBoolean(CLOCK_24H, false); }
    public void setClock24h(boolean value) { prefs.edit().putBoolean(CLOCK_24H, value).apply(); }

    public boolean autoMap() { return prefs.getBoolean(AUTO_MAP, true); }
    public void setAutoMap(boolean value) { prefs.edit().putBoolean(AUTO_MAP, value).apply(); }

    public boolean weather() { return prefs.getBoolean(WEATHER, false); }
    public void setWeather(boolean value) { prefs.edit().putBoolean(WEATHER, value).apply(); }

    public ComponentName navigationApp() {
        String value = prefs.getString(NAVIGATION, null);
        return value == null ? null : ComponentName.unflattenFromString(value);
    }

    public void setNavigationApp(ComponentName value) {
        if (value == null) prefs.edit().remove(NAVIGATION).apply();
        else prefs.edit().putString(NAVIGATION, value.flattenToString()).apply();
    }

    public String place(NavigationPlan.Place place) {
        return prefs.getString(place.key,null);
    }

    public void setPlace(NavigationPlan.Place place,String address) {
        if(address==null)prefs.edit().remove(place.key).apply();
        else if(NavigationPlan.valid(address))prefs.edit().putString(place.key,address.strip()).apply();
        else throw new IllegalArgumentException("Invalid saved address");
    }

    public ComponentName voiceApp() {
        String value = prefs.getString("voice_app", null);
        return value == null ? null : ComponentName.unflattenFromString(value);
    }

    public void setVoiceApp(ComponentName value) {
        if (value == null) prefs.edit().remove("voice_app").apply();
        else prefs.edit().putString("voice_app", value.flattenToString()).apply();
    }

    public ComponentName phoneApp() {
        String value = prefs.getString("phone_app", null);
        return value == null ? null : ComponentName.unflattenFromString(value);
    }

    public void setPhoneApp(ComponentName value) {
        if (value == null) prefs.edit().remove("phone_app").apply();
        else prefs.edit().putString("phone_app", value.flattenToString()).apply();
    }

    public int splitRatio() {
        return Math.max(250, Math.min(750, prefs.getInt("split_ratio", 500)));
    }
    public void setSplitRatio(int ratio) { prefs.edit().putInt("split_ratio", Math.max(250, Math.min(750, ratio))).apply(); }

    public void saveObservedSplit(ComponentName first, ComponentName second, int ratio, long observedAt) {
        if (first == null || second == null || !com.drivebridge.launcher.core.SplitResumePolicy.eligible(
                observedAt,observedAt,ratio,first.getPackageName(),second.getPackageName())) return;
        prefs.edit().putString("resume_first", first.flattenToString()).putString("resume_second", second.flattenToString())
                .putInt("resume_ratio", ratio).putLong("resume_observed_at", observedAt).apply();
    }
    public ComponentName resumeFirst() { return resumeComponent("resume_first"); }
    public ComponentName resumeSecond() { return resumeComponent("resume_second"); }
    private ComponentName resumeComponent(String key) {
        String value = prefs.getString(key, null);
        return value == null ? null : ComponentName.unflattenFromString(value);
    }
    public int resumeRatio() { return prefs.getInt("resume_ratio", 500); }
    public long resumeObservedAt() { return prefs.getLong("resume_observed_at", 0L); }
    public void clearSplitResume() {
        prefs.edit().remove("resume_first").remove("resume_second").remove("resume_ratio").remove("resume_observed_at").apply();
    }

    public com.drivebridge.launcher.core.WidgetLayout widgetLayout() {
        return com.drivebridge.launcher.core.WidgetLayout.decode(prefs.getString("home_widget_layout",null));
    }
    public void setWidgetLayout(com.drivebridge.launcher.core.WidgetLayout layout) {
        // The active preset keeps the same layout, written together with it.
        com.drivebridge.launcher.core.WidgetPresets presets = widgetPresets();
        presets.saveActive(layout);
        prefs.edit().putString("home_widget_layout",layout.encode()).putString("home_widget_presets",presets.encode()).apply();
    }

    public com.drivebridge.launcher.core.WidgetPresets widgetPresets() {
        return com.drivebridge.launcher.core.WidgetPresets.decode(prefs.getString("home_widget_presets",null));
    }

    /** Switches the named layout; the current layout is kept for the preset being left. */
    public void switchWidgetPreset(com.drivebridge.launcher.core.WidgetPresets.Preset target) {
        com.drivebridge.launcher.core.WidgetPresets presets = widgetPresets();
        if (presets.active() == target && presets.has(target)) return;
        com.drivebridge.launcher.core.WidgetLayout next = presets.switchTo(target, widgetLayout());
        prefs.edit().putString("home_widget_layout",next.encode()).putString("home_widget_presets",presets.encode()).apply();
    }

    public com.drivebridge.launcher.core.SavedPairs savedPairs() {
        return com.drivebridge.launcher.core.SavedPairs.decode(prefs.getString("saved_split_pairs", null));
    }
    public void setSavedPairs(com.drivebridge.launcher.core.SavedPairs pairs) {
        prefs.edit().putString("saved_split_pairs", pairs.encode()).apply();
    }

    public com.drivebridge.launcher.core.SavedWorkspaces savedWorkspaces() {
        return com.drivebridge.launcher.core.SavedWorkspaces.decode(prefs.getString("saved_workspaces", null));
    }
    public void setSavedWorkspaces(com.drivebridge.launcher.core.SavedWorkspaces workspaces) {
        prefs.edit().putString("saved_workspaces", workspaces.encode()).apply();
    }

    /** Last measured car-screen home width in dp, for the phone editor preview. */
    public int homeWidthDp() { return Math.max(1, Math.min(4096, prefs.getInt("home_width_dp", 720))); }
    public void setHomeWidthDp(int dp) { prefs.edit().putInt("home_width_dp", Math.max(1, Math.min(4096, dp))).apply(); }

    public com.drivebridge.launcher.core.NativeWidgets nativeWidgets() {
        return com.drivebridge.launcher.core.NativeWidgets.decode(prefs.getString("native_widgets", null));
    }
    public void setNativeWidgets(com.drivebridge.launcher.core.NativeWidgets widgets) {
        prefs.edit().putString("native_widgets", widgets.encode()).apply();
    }

    public Favorites favorites() { return Favorites.decode(prefs.getString(FAVORITES, "")); }
    public void setFavorites(Favorites favorites) { prefs.edit().putString(FAVORITES, favorites.encode()).apply(); }
}
