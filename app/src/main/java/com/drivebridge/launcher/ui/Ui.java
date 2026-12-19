package com.drivebridge.launcher.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageButton;
import android.widget.TextView;

import com.drivebridge.launcher.R;

/** Small view helpers. The UI is built in code so it can follow the head unit's live size. */
public final class Ui {
    private Ui() {}

    /** Minimum touch target for every interactive control (DB-P11 audit). */
    public static final int MIN_TOUCH_DP = 48;

    /** Announce a custom clickable view as a button, optionally naming what a tap does. */
    public static void asButton(View view, CharSequence clickLabel) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName(android.widget.Button.class.getName());
                if (clickLabel != null) info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                        android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, clickLabel));
            }
        });
    }

    public static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value,
                context.getResources().getDisplayMetrics()));
    }

    private static com.drivebridge.launcher.core.Palette palette = com.drivebridge.launcher.core.Palette.DARK;

    /** DB-P11: the active palette for views built from now on. */
    public static void setPalette(com.drivebridge.launcher.core.Palette value) { palette = value; }
    public static com.drivebridge.launcher.core.Palette palette() { return palette; }

    /** Palette colors by resource id; other ids come from resources. */
    public static int color(Context context, int id) {
        if (id == R.color.bg) return palette.bg();
        if (id == R.color.surface) return palette.surface();
        if (id == R.color.surface_high) return palette.surfaceHigh();
        if (id == R.color.outline) return palette.outline();
        if (id == R.color.text) return palette.text();
        if (id == R.color.text_muted) return palette.textMuted();
        if (id == R.color.accent) return palette.accent();
        if (id == R.color.accent_dim) return palette.accentDim();
        return context.getColor(id);
    }

    /** Window background and system bar colors for the active palette. */
    public static void applyWindow(android.view.Window window) {
        window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(palette.bg()));
        window.setStatusBarColor(palette.bg());
        window.setNavigationBarColor(palette.bg());
    }

    public static GradientDrawable rounded(int color, float radiusPx) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(radiusPx);
        return shape;
    }

    /** A quiet opaque canvas that remains readable under every local card, without blur capture. */
    public static Drawable workspaceBackdrop(Context context) {
        return new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                palette.backdrop());
    }

    /** Rebuild only on width changes. No frame timer, blur or background capture. */
    public static void styleClock(TextView clock, int maxSp) {
        clock.setSingleLine();
        clock.setHorizontallyScrolling(false);
        clock.setFontFeatureSettings("tnum");
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        clock.setAutoSizeTextTypeUniformWithConfiguration(16, maxSp, 1, TypedValue.COMPLEX_UNIT_SP);
        int text = palette.text(), accent = palette.accent();
        clock.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            int width = r - l;
            if (width <= 0 || width == or - ol) return;
            clock.getPaint().setShader(new android.graphics.LinearGradient(0, 0,
                    Math.min(width, dp(v.getContext(), 175)), 0, text, accent,
                    android.graphics.Shader.TileMode.CLAMP));
            clock.invalidate();
        });
    }

    private static boolean motionReduced = com.drivebridge.launcher.core.MotionPolicy.DEFAULT_REDUCED;

    /** DB-P11: apply the reduced-motion decision to new views and to marked views under root. */
    public static void setMotionReduced(View root, boolean reduced) {
        motionReduced = reduced;
        if (root != null) applyMotion(root);
    }


    static boolean motionAllowed() {
        return !motionReduced && android.animation.ValueAnimator.areAnimatorsEnabled();
    }

    private static void applyMotion(View view) {
        if (motionReduced && view instanceof RailButton key) key.resetMotion();
        if (motionReduced && view instanceof BoardPager pager) pager.settleImmediately();
        if (Boolean.TRUE.equals(view.getTag(R.id.motion_feedback))) installFeedback(view);
        if (view instanceof android.view.ViewGroup group)
            for (int i = 0; i < group.getChildCount(); i++) applyMotion(group.getChildAt(i));
    }

    /** Finite icon feedback only. The parent's hit rectangle never moves.
     * Framework animators honor the system animation duration scale. Removed under reduced motion. */
    public static void iconFeedback(View icon) {
        icon.setDuplicateParentStateEnabled(true);
        icon.setTag(R.id.motion_feedback, Boolean.TRUE);
        installFeedback(icon);
    }

    private static void installFeedback(View icon) {
        if (motionReduced) {
            icon.setStateListAnimator(null);
            icon.setScaleX(1f);
            icon.setScaleY(1f);
            return;
        }
        android.animation.StateListAnimator states = new android.animation.StateListAnimator();
        states.addState(new int[]{android.R.attr.state_enabled,android.R.attr.state_pressed},
                scaleAnimator(icon,.94f,90));
        states.addState(new int[]{},scaleAnimator(icon,1f,140));
        icon.setStateListAnimator(states);
    }

    private static android.animation.Animator scaleAnimator(View icon,float scale,long millis) {
        var animation=android.animation.ObjectAnimator.ofPropertyValuesHolder(icon,
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_X,scale),
                android.animation.PropertyValuesHolder.ofFloat(View.SCALE_Y,scale));
        animation.setDuration(millis);
        animation.setInterpolator(new android.view.animation.DecelerateInterpolator());
        return animation;
    }

    /** Static glass-like material: bounded gradient and edge highlight, no live blur or frame loop. */
    public static Drawable glass(Context context, float radiusDp) {
        GradientDrawable material = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                palette.glass());
        material.setCornerRadius(dp(context, radiusDp));
        material.setStroke(Math.max(1, dp(context, 1)), palette.glassStroke());
        return material;
    }

    /** Static, low-contrast dock material; no blur capture or continuously running animation. */
    public static Drawable dockGlass(Context context, boolean vertical) {
        GradientDrawable glass = new GradientDrawable(vertical ? GradientDrawable.Orientation.LEFT_RIGHT
                : GradientDrawable.Orientation.TOP_BOTTOM,
                palette.dock());
        glass.setCornerRadius(dp(context,20));
        glass.setStroke(Math.max(1,dp(context,1)),palette.dockStroke());
        return glass;
    }

    public static Drawable dockControl(Context context) {
        float radius=dp(context,12);
        android.graphics.drawable.StateListDrawable fill=new android.graphics.drawable.StateListDrawable();
        GradientDrawable focus = rounded(palette.accentDim(),radius);
        focus.setStroke(dp(context,2),palette.accent());
        fill.addState(new int[]{android.R.attr.state_focused},focus);
        GradientDrawable active = rounded(palette.accentDim(),radius);
        active.setStroke(Math.max(1,dp(context,1)),palette.accent());
        fill.addState(new int[]{android.R.attr.state_selected},active);
        fill.addState(new int[]{},rounded(0x00000000,radius));
        return new RippleDrawable(ColorStateList.valueOf(color(context,R.color.accent_dim)),
                fill,rounded(0xffffffff,radius));
    }

    public static Drawable glassPressable(Context context, float radiusDp) {
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        GradientDrawable focus = (GradientDrawable) glass(context, radiusDp);
        focus.setStroke(dp(context, 2), palette.accent());
        states.addState(new int[]{android.R.attr.state_focused}, focus);
        states.addState(new int[]{}, glass(context, radiusDp));
        return new RippleDrawable(ColorStateList.valueOf(color(context, R.color.accent_dim)),
                states, rounded(0xffffffff, dp(context, radiusDp)));
    }

    /** Background with a touch ripple; mask matches the rounded shape. */
    public static Drawable pressable(Context context, int fillColor, float radiusPx) {
        return new RippleDrawable(ColorStateList.valueOf(color(context, R.color.accent_dim)),
                fillColor == 0 ? null : rounded(fillColor, radiusPx), rounded(0xffffffff, radiusPx));
    }

    public static TextView text(Context context, CharSequence value, float sp, boolean bold, int colorId) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        view.setTextColor(color(context, colorId));
        view.setIncludeFontPadding(false);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        view.setEllipsize(TextUtils.TruncateAt.END);
        return view;
    }

    public static ImageButton iconButton(Context context, int icon, int labelId) {
        ImageButton button = new ImageButton(context);
        button.setImageResource(icon);
        button.setImageTintList(ColorStateList.valueOf(color(context, R.color.text)));
        button.setScaleType(android.widget.ImageView.ScaleType.CENTER_INSIDE);
        button.setBackground(pressable(context, 0, dp(context, 14)));
        button.setContentDescription(context.getString(labelId));
        button.setTooltipText(context.getString(labelId));
        int pad = dp(context, 10);
        button.setPadding(pad, pad, pad, pad);
        button.setMinimumWidth(dp(context, MIN_TOUCH_DP));
        button.setMinimumHeight(dp(context, MIN_TOUCH_DP));
        return button;
    }

    public static void setActive(ImageButton button, boolean active) {
        Context context = button.getContext();
        button.setImageTintList(ColorStateList.valueOf(color(context, active ? R.color.accent : R.color.text)));
        button.setSelected(active);
    }

    public static TextView pill(Context context, CharSequence value) {
        TextView view = text(context, value, 15, true, R.color.text);
        view.setGravity(Gravity.CENTER);
        int h = dp(context, 18), v = dp(context, 12);
        view.setPadding(h, v, h, v);
        view.setBackground(pressable(context, color(context, R.color.surface_high), dp(context, 24)));
        view.setMinHeight(dp(context, MIN_TOUCH_DP));
        view.setMinWidth(dp(context, MIN_TOUCH_DP));
        asButton(view, null);
        return view;
    }

    public static void visible(View view, boolean visible) { view.setVisibility(visible ? View.VISIBLE : View.GONE); }
}
