package com.drivebridge.launcher.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.GridLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.drivebridge.launcher.R;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.apps.IconCache;
import com.drivebridge.launcher.core.DashboardGeometry;

import java.util.List;
import java.util.function.Consumer;

/** The launcher's own page under the app window: navigation shortcut and favorite apps. */
public final class HomePage extends ScrollView {
    private final LinearLayout content, navigation;
    private final ImageView navigationIcon;
    private final TextView navigationLabel, favoritesEmpty;
    private final GridLayout grid;
    private final android.widget.FrameLayout geminiSlot, geminiAppSlot;
    private final IconCache icons;
    private final Consumer<AppEntry> open;
    private List<AppEntry> shown = List.of();

    public HomePage(Context context, IconCache icons, Runnable onNavigation, Consumer<AppEntry> open) {
        super(context);
        this.icons = icons;
        this.open = open;
        setFillViewport(true);
        setBackgroundColor(Ui.color(context, R.color.bg));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(context, 20);
        content.setPadding(pad, pad, pad, pad);
        addView(content, new LayoutParams(-1, -2));

        navigation = new LinearLayout(context);
        navigation.setGravity(Gravity.CENTER_VERTICAL);
        navigation.setBackground(Ui.pressable(context, Ui.color(context, R.color.surface_high), Ui.dp(context, 20)));
        int np = Ui.dp(context, 18);
        navigation.setPadding(np, np, np, np);
        navigation.setOnClickListener(v -> onNavigation.run());
        navigationIcon = new ImageView(context);
        int iconSize = Ui.dp(context, 48);
        navigation.addView(navigationIcon, new LinearLayout.LayoutParams(iconSize, iconSize));
        LinearLayout texts = new LinearLayout(context);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Ui.dp(context, 16), 0, 0, 0);
        TextView heading = Ui.text(context, context.getString(R.string.home_navigation), 12, true, R.color.accent);
        heading.setLetterSpacing(0.08f);
        texts.addView(heading);
        navigationLabel = Ui.text(context, "", 20, true, R.color.text);
        navigationLabel.setPadding(0, Ui.dp(context, 4), 0, 0);
        navigationLabel.setMaxLines(2);
        texts.addView(navigationLabel);
        navigation.addView(texts, new LinearLayout.LayoutParams(0, -2, 1));
        content.addView(navigation, new LinearLayout.LayoutParams(-1, -2));

        geminiAppSlot = new android.widget.FrameLayout(context);
        geminiAppSlot.setVisibility(GONE);
        LinearLayout.LayoutParams appParams = new LinearLayout.LayoutParams(-1, -2);
        appParams.topMargin = Ui.dp(context, 12);
        content.addView(geminiAppSlot, appParams);

        geminiSlot = new android.widget.FrameLayout(context);
        geminiSlot.setVisibility(GONE);
        LinearLayout.LayoutParams widgetParams = new LinearLayout.LayoutParams(-1, Ui.dp(context, 112));
        widgetParams.topMargin = Ui.dp(context, 12);
        content.addView(geminiSlot, widgetParams);

        TextView favoritesTitle = Ui.text(context, context.getString(R.string.home_favorites), 12, true, R.color.text_muted);
        favoritesTitle.setLetterSpacing(0.08f);
        favoritesTitle.setPadding(Ui.dp(context, 4), Ui.dp(context, 24), 0, Ui.dp(context, 10));
        content.addView(favoritesTitle);
        favoritesEmpty = Ui.text(context, context.getString(R.string.home_favorites_empty), 15, false, R.color.text_muted);
        favoritesEmpty.setPadding(Ui.dp(context, 4), 0, 0, 0);
        content.addView(favoritesEmpty);
        grid = new GridLayout(context);
        content.addView(grid, new LinearLayout.LayoutParams(-1, -2));
    }

    public android.widget.FrameLayout geminiSlot() { return geminiSlot; }

    /** Separate real app entry; this is not a replacement for the provider's native widget. */
    public void setGeminiApp(AppEntry app) {
        geminiAppSlot.removeAllViews();
        geminiAppSlot.setVisibility(app == null ? GONE : VISIBLE);
        if (app == null) return;
        AppTile tile = new AppTile(getContext(), icons, app, 48);
        tile.setOnClickListener(v -> open.accept(app));
        geminiAppSlot.addView(tile, new android.widget.FrameLayout.LayoutParams(-2, -2));
    }

    public void setNavigation(AppEntry app) {
        if (app == null) {
            navigationIcon.setImageResource(R.drawable.ic_map);
            navigationIcon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(getContext(), R.color.text_muted)));
            navigationLabel.setText(R.string.home_navigation_unset);
        } else {
            navigationIcon.setImageTintList(null);
            icons.into(navigationIcon, app.component);
            navigationLabel.setText(getContext().getString(R.string.home_open_map, app.label));
        }
    }

    public void setFavorites(List<AppEntry> apps) {
        shown = apps;
        Ui.visible(favoritesEmpty, apps.isEmpty());
        rebuildGrid(getWidth());
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw) post(() -> rebuildGrid(w));
    }

    private void rebuildGrid(int width) {
        grid.removeAllViews();
        if (shown.isEmpty() || width <= 0) return;
        int inner = width - content.getPaddingLeft() - content.getPaddingRight();
        int columns = DashboardGeometry.columns(inner, Ui.dp(getContext(), 112), 6);
        grid.setColumnCount(columns);
        int cell = inner / columns;
        for (AppEntry app : shown) {
            AppTile tile = new AppTile(getContext(), icons, app, 56);
            tile.setOnClickListener(v -> open.accept(app));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = cell;
            params.height = LayoutParams.WRAP_CONTENT;
            grid.addView(tile, params);
        }
    }
}
