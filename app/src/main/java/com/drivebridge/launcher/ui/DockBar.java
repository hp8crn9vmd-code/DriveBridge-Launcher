package com.drivebridge.launcher.ui;

import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.drivebridge.launcher.R;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.apps.IconCache;

import java.util.List;
import java.util.function.Consumer;

/** Bottom bar: navigation keys, favorite apps, panel toggles and the clock. */
public final class DockBar extends LinearLayout {
    public interface Actions {
        void home();
        void back();
        void apps();
        void map();
        void toggleMusic();
        void toggleSplit();
        void configureSplit();
        void notifications();
        void settings();
        void open(AppEntry app);
    }

    public final ImageButton home, back, apps, map, music, bell, settings, split;
    private final LinearLayout favorites;
    private final TextView clock, badge;
    private final FrameLayout bellFrame;
    private final IconCache icons;

    public DockBar(Context context, IconCache icons, Actions actions) {
        super(context);
        this.icons = icons;
        setOrientation(HORIZONTAL);
        setGravity(Gravity.CENTER_VERTICAL);
        setBackgroundColor(Ui.color(context, R.color.bg));
        int pad = Ui.dp(context, 8);
        setPadding(pad, 0, pad, 0);

        home = add(R.drawable.ic_home, R.string.dock_home, v -> actions.home());
        back = add(R.drawable.ic_back, R.string.dock_back, v -> actions.back());
        apps = add(R.drawable.ic_apps, R.string.dock_apps, v -> actions.apps());
        map = add(R.drawable.ic_map, R.string.dock_map, v -> actions.map());

        View divider = new View(context);
        divider.setBackgroundColor(Ui.color(context, R.color.outline));
        LayoutParams line = new LayoutParams(Ui.dp(context, 1), 0);
        line.height = LayoutParams.MATCH_PARENT;
        line.topMargin = line.bottomMargin = Ui.dp(context, 12);
        line.leftMargin = line.rightMargin = Ui.dp(context, 6);
        addView(divider, line);

        HorizontalScrollView scroller = new HorizontalScrollView(context);
        scroller.setHorizontalScrollBarEnabled(false);
        favorites = new LinearLayout(context);
        favorites.setGravity(Gravity.CENTER_VERTICAL);
        scroller.addView(favorites, new FrameLayout.LayoutParams(-2, -1));
        addView(scroller, new LayoutParams(0, -1, 1));
        favoriteOpen = actions::open;

        split = add(R.drawable.ic_split, R.string.dock_split, v -> actions.toggleSplit());
        split.setOnLongClickListener(v -> { actions.configureSplit(); return true; });
        Ui.visible(split, false);
        music = add(R.drawable.ic_music, R.string.dock_music, v -> actions.toggleMusic());

        bellFrame = new FrameLayout(context);
        bell = Ui.iconButton(context, R.drawable.ic_bell, R.string.dock_notifications);
        bell.setOnClickListener(v -> actions.notifications());
        bellFrame.addView(bell, new FrameLayout.LayoutParams(-1, -1));
        badge = Ui.text(context, "", 11, true, R.color.bg);
        badge.setGravity(Gravity.CENTER);
        badge.setBackground(Ui.rounded(Ui.color(context, R.color.accent), Ui.dp(context, 9)));
        int b = Ui.dp(context, 18);
        badge.setMinWidth(b);
        badge.setPadding(Ui.dp(context, 4), 0, Ui.dp(context, 4), 0);
        FrameLayout.LayoutParams badgeParams = new FrameLayout.LayoutParams(-2, b, Gravity.TOP | Gravity.END);
        badgeParams.topMargin = Ui.dp(context, 4);
        bellFrame.addView(badge, badgeParams);
        Ui.visible(badge, false);
        addView(bellFrame, square());
        Ui.visible(bellFrame, false);

        settings = add(R.drawable.ic_settings, R.string.dock_settings, v -> actions.settings());

        clock = Ui.text(context, "", 20, true, R.color.text);
        clock.setSingleLine();
        clock.setPadding(Ui.dp(context, 10), 0, Ui.dp(context, 6), 0);
        addView(clock, new LayoutParams(-2, -2));
    }

    private Consumer<AppEntry> favoriteOpen;

    private ImageButton add(int icon, int label, OnClickListener click) {
        ImageButton button = Ui.iconButton(getContext(), icon, label);
        button.setOnClickListener(click);
        addView(button, square());
        return button;
    }

    private LayoutParams square() {
        int size = Ui.dp(getContext(), 56);
        LayoutParams params = new LayoutParams(size, -1);
        params.topMargin = params.bottomMargin = Ui.dp(getContext(), 4);
        return params;
    }

    public void setFavorites(List<AppEntry> entries) {
        favorites.removeAllViews();
        for (AppEntry entry : entries) {
            ImageView button = new ImageView(getContext());
            int pad = Ui.dp(getContext(), 9);
            button.setPadding(pad, pad, pad, pad);
            button.setScaleType(ImageView.ScaleType.FIT_CENTER);
            button.setBackground(Ui.pressable(getContext(), 0, Ui.dp(getContext(), 14)));
            button.setContentDescription(entry.label);
            button.setTooltipText(entry.label);
            button.setOnClickListener(v -> favoriteOpen.accept(entry));
            icons.into(button, entry.component);
            favorites.addView(button, square());
        }
    }

    public void setSplitState(boolean available, boolean requested, boolean pending) {
        Ui.visible(split, available);
        split.setEnabled(!pending);
        Ui.setActive(split, requested);
    }

    public void setClock(CharSequence time) { clock.setText(time); }

    /** Shows the bell only when the host offers notifications; count 0 hides the badge. */
    public void setNotifications(boolean available, int count) {
        Ui.visible(bellFrame, available);
        Ui.visible(badge, available && count > 0);
        badge.setText(count > 99 ? "99+" : String.valueOf(count));
    }

    /** Hides the clock when the side panel already shows it. */
    public void showClock(boolean show) { Ui.visible(clock, show); }
}
