package com.drivebridge.launcher.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.drivebridge.launcher.R;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.apps.IconCache;

/** Icon with a two-line label, sized for a fingertip on a car screen. */
public final class AppTile extends LinearLayout {
    public final ImageView icon;
    public final TextView label;
    private final TextView qualifier;
    public AppEntry entry;
    private final IconCache icons;

    public AppTile(Context context, IconCache icons, AppEntry entry, int iconDp) {
        super(context);
        this.icons = icons;
        setOrientation(VERTICAL);
        setGravity(Gravity.CENTER_HORIZONTAL);
        int pad = Ui.dp(context, 10);
        setPadding(pad, pad, pad, pad);
        setBackground(Ui.glassPressable(context,16));
        setFocusable(true);
        setMinimumHeight(Ui.dp(context,48));
        icon = new ImageView(context);
        int size = Ui.dp(context, iconDp);
        addView(icon, new LayoutParams(size, size));
        Ui.iconFeedback(icon);
        label = Ui.text(context, "", 14, false, R.color.text);
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        label.setMaxLines(2);
        label.setMinLines(2);
        label.setPadding(0, Ui.dp(context, 8), 0, 0);
        addView(label, new LayoutParams(-1, -2));
        qualifier = Ui.text(context, "", 12, false, R.color.text_muted);
        qualifier.setGravity(Gravity.CENTER_HORIZONTAL);
        qualifier.setMaxLines(1);
        qualifier.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);
        addView(qualifier, new LayoutParams(-1, -2));
        bind(entry);
    }

    @Override protected void onDetachedFromWindow() {
        icon.jumpDrawablesToCurrentState();
        if (icon.getStateListAnimator()!=null) icon.getStateListAnimator().jumpToCurrentState();
        super.onDetachedFromWindow();
    }

    public void setFavorite(boolean favorite) {
        label.setTextColor(Ui.color(getContext(), favorite ? R.color.accent : R.color.text));
        setStateDescription(favorite ? getContext().getString(R.string.app_favorite_state) : null);
        if (favorite) {
            android.graphics.drawable.Drawable star = getContext().getDrawable(R.drawable.ic_favorite_filter).mutate();
            star.setTint(Ui.color(getContext(), R.color.accent));
            int size = Ui.dp(getContext(), 14);
            star.setBounds(0, 0, size, size);
            label.setCompoundDrawablePadding(Ui.dp(getContext(), 3));
            label.setCompoundDrawablesRelative(star, null, null, null);
        } else label.setCompoundDrawablesRelative(null, null, null, null);
    }

    public void bind(AppEntry app) {
        entry = app;
        label.setText(app.label);
        int lines = app.qualifier == null ? 2 : 1;
        label.setMinLines(lines);
        label.setMaxLines(lines);
        qualifier.setText(app.qualifier);
        Ui.visible(qualifier, app.qualifier != null);
        setContentDescription(app.toString());
        icons.into(icon, app.component);
    }
}
