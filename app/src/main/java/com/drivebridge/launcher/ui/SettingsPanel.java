package com.drivebridge.launcher.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import com.drivebridge.launcher.BuildConfig;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.apps.AppCatalog;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.apps.IconCache;
import com.drivebridge.launcher.core.Favorites;
import com.drivebridge.launcher.settings.Prefs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Settings shared by the car screen and the phone. Every change is written to {@link Prefs} at once. */
public final class SettingsPanel extends ScrollView {
    public interface Hooks {
        /** Null on the phone: only the car screen can ask the host to switch the phone display. */
        Runnable phoneScreen();
        /** Called when weather is switched on; the phone screen asks for location there. */
        void weatherEnabled(Consumer<Boolean> granted);
    }

    private final Prefs prefs;
    private final IconCache icons;
    private final Supplier<List<AppEntry>> apps;
    private final Hooks hooks;
    private final LinearLayout content;

    public SettingsPanel(Context context, Prefs prefs, IconCache icons, Supplier<List<AppEntry>> apps, Hooks hooks) {
        super(context);
        this.prefs = prefs;
        this.icons = icons;
        this.apps = apps;
        this.hooks = hooks;
        setBackgroundColor(Ui.color(context, R.color.bg));
        setFillViewport(true);
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(context, 20);
        content.setPadding(pad, pad, pad, pad);
        addView(content, new LayoutParams(-1, -2));
        rebuild();
    }

    /** Redraws from the stored values, e.g. after the app list loaded or another screen changed them. */
    public void rebuild() {
        Context context = getContext();
        content.removeAllViews();
        TextView title = Ui.text(context, context.getString(R.string.settings_title), 26, true, R.color.text);
        title.setPadding(0, 0, 0, Ui.dp(context, 12));
        content.addView(title);

        toggle(R.string.settings_music_panel, prefs.musicVisible(), prefs::setMusicVisible);
        toggle(R.string.settings_music_right, prefs.musicOnRight(), prefs::setMusicOnRight);
        toggle(R.string.settings_clock_24h, prefs.clock24h(), prefs::setClock24h);
        toggle(R.string.settings_auto_map, prefs.autoMap(), prefs::setAutoMap);
        toggle(R.string.settings_weather, prefs.weather(), on -> {
            if (!on) { prefs.setWeather(false); return; }
            hooks.weatherEnabled(granted -> { prefs.setWeather(granted); if (!granted) rebuild(); });
        });

        section(R.string.settings_navigation_app);
        AppEntry nav = AppCatalog.find(apps.get(), prefs.navigationApp() == null ? null : prefs.navigationApp().flattenToString());
        LinearLayout navRow = row(nav, nav == null ? context.getString(R.string.settings_none) : nav.label);
        navRow.setOnClickListener(v -> pick(R.string.settings_pick_navigation, true, choice -> {
            prefs.setNavigationApp(choice == null ? null : choice.component);
            rebuild();
        }));
        content.addView(navRow);

        section(R.string.settings_favorites);
        TextView hint = Ui.text(context, context.getString(R.string.settings_favorites_hint, Favorites.MAX), 14, false, R.color.text_muted);
        hint.setMaxLines(3);
        hint.setPadding(0, 0, 0, Ui.dp(context, 8));
        content.addView(hint);
        Favorites favorites = prefs.favorites();
        for (String key : favorites.items()) {
            AppEntry app = AppCatalog.find(apps.get(), key);
            if (app != null) content.addView(favoriteRow(app));
        }
        if (!favorites.isFull()) {
            TextView add = Ui.pill(context, context.getString(R.string.settings_add_favorite));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            params.topMargin = Ui.dp(context, 8);
            add.setOnClickListener(v -> pick(R.string.settings_add_favorite, false, choice -> {
                Favorites current = prefs.favorites();
                if (choice != null && current.add(choice.key)) prefs.setFavorites(current);
                rebuild();
            }));
            content.addView(add, params);
        }

        Runnable phone = hooks.phoneScreen();
        if (phone != null) {
            section(R.string.settings_phone_screen);
            TextView toggle = Ui.pill(context, context.getString(R.string.settings_phone_toggle));
            toggle.setOnClickListener(v -> phone.run());
            content.addView(toggle, new LinearLayout.LayoutParams(-2, -2));
        }

        section(R.string.settings_about);
        TextView about = Ui.text(context, context.getString(R.string.settings_about_text, BuildConfig.VERSION_NAME), 14, false, R.color.text_muted);
        about.setMaxLines(6);
        content.addView(about);
    }

    private void section(int label) {
        TextView view = Ui.text(getContext(), getContext().getString(label), 12, true, R.color.accent);
        view.setLetterSpacing(0.08f);
        view.setPadding(0, Ui.dp(getContext(), 24), 0, Ui.dp(getContext(), 8));
        content.addView(view);
    }

    private void toggle(int label, boolean value, Consumer<Boolean> save) {
        Switch view = new Switch(getContext());
        view.setText(label);
        view.setTextSize(17);
        view.setTextColor(Ui.color(getContext(), R.color.text));
        view.setChecked(value);
        int v = Ui.dp(getContext(), 14);
        view.setPadding(0, v, 0, v);
        view.setOnCheckedChangeListener((button, checked) -> save.accept(checked));
        content.addView(view, new LinearLayout.LayoutParams(-1, -2));
    }

    private LinearLayout row(AppEntry app, String text) {
        Context context = getContext();
        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.CENTER_VERTICAL);
        int pad = Ui.dp(context, 12);
        row.setPadding(pad, pad, pad, pad);
        row.setBackground(Ui.pressable(context, Ui.color(context, R.color.surface_high), Ui.dp(context, 16)));
        ImageView icon = new ImageView(context);
        int size = Ui.dp(context, 36);
        if (app != null) icons.into(icon, app.component);
        else icon.setImageResource(R.drawable.ic_map);
        row.addView(icon, new LinearLayout.LayoutParams(size, size));
        TextView label = Ui.text(context, text, 17, false, R.color.text);
        label.setSingleLine();
        label.setPadding(Ui.dp(context, 14), 0, 0, 0);
        row.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = Ui.dp(context, 6);
        row.setLayoutParams(params);
        return row;
    }

    private View favoriteRow(AppEntry app) {
        LinearLayout row = row(app, app.label);
        row.addView(small(R.drawable.ic_up, R.string.settings_move_up, () -> change(f -> f.move(app.key, -1))));
        row.addView(small(R.drawable.ic_down, R.string.settings_move_down, () -> change(f -> f.move(app.key, 1))));
        row.addView(small(R.drawable.ic_close, R.string.settings_remove, () -> change(f -> f.remove(app.key))));
        return row;
    }

    private interface Edit { boolean apply(Favorites favorites); }

    private void change(Edit edit) {
        Favorites favorites = prefs.favorites();
        if (edit.apply(favorites)) prefs.setFavorites(favorites);
        rebuild();
    }

    private ImageButton small(int icon, int label, Runnable action) {
        ImageButton button = Ui.iconButton(getContext(), icon, label);
        button.setOnClickListener(v -> action.run());
        int size = Ui.dp(getContext(), 44);
        button.setLayoutParams(new LinearLayout.LayoutParams(size, size));
        return button;
    }

    /** Simple app chooser. allowNone adds a "None" entry first. */
    private void pick(int title, boolean allowNone, Consumer<AppEntry> chosen) {
        List<AppEntry> list = new ArrayList<>(apps.get());
        List<String> names = new ArrayList<>();
        if (allowNone) names.add(getContext().getString(R.string.settings_none));
        for (AppEntry app : list) names.add(app.label);
        new AlertDialog.Builder(getContext(), android.R.style.Theme_Material_Dialog_Alert)
                .setTitle(title)
                .setItems(names.toArray(new CharSequence[0]), (dialog, which) -> {
                    int index = allowNone ? which - 1 : which;
                    chosen.accept(index < 0 ? null : list.get(index));
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }
}
