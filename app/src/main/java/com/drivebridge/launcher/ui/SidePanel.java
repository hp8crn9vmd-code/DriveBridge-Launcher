package com.drivebridge.launcher.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Outline;
import android.view.Gravity;
import android.view.View;
import android.view.ViewOutlineProvider;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.drivebridge.launcher.R;
import com.drivebridge.launcher.core.MediaPlayback;

import java.util.function.IntConsumer;

/**
 * The 30% column beside the live app window: clock, date, weather and the music card.
 * The host reserves exactly this column when the music panel is enabled.
 */
public final class SidePanel extends LinearLayout {
    private final TextView clock, date, weather, title, artist, hint;
    private final ImageView artwork;
    private final ImageButton previous, playPause, next;
    private final LinearLayout controls;
    private final PlaybackButtons buttons;

    public SidePanel(Context context, IntConsumer onCommand) {
        super(context);
        setOrientation(VERTICAL);
        setBackground(Ui.workspaceBackdrop(context));
        int pad = Ui.dp(context, 16);
        setPadding(pad, pad, pad, pad);

        clock = Ui.text(context, "", 44, true, R.color.text);
        Ui.styleClock(clock, 34);
        addView(clock, new LayoutParams(-1, Ui.dp(context, 46)));
        date = Ui.text(context, "", 15, false, R.color.text_muted);
        date.setSingleLine();
        date.setPadding(0, Ui.dp(context, 6), 0, 0);
        addView(date);
        weather = Ui.text(context, "", 15, false, R.color.text_muted);
        weather.setSingleLine();
        weather.setPadding(0, Ui.dp(context, 4), 0, 0);
        Ui.visible(weather, false);
        addView(weather);

        View spacer = new View(context);
        addView(spacer, new LayoutParams(1, 0, 1));

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(VERTICAL);
        card.setBackground(Ui.glass(context, 18));
        int cardPad = Ui.dp(context, 14);
        card.setPadding(cardPad, cardPad, cardPad, cardPad);
        addView(card, new LayoutParams(-1, -2));

        TextView header = Ui.text(context, context.getString(R.string.music_title), 12, true, R.color.accent);
        header.setLetterSpacing(0.08f);
        card.addView(header);

        artwork = new ImageView(context);
        artwork.setScaleType(ImageView.ScaleType.CENTER_CROP);
        artwork.setBackground(Ui.rounded(Ui.color(context, R.color.outline), Ui.dp(context, 12)));
        artwork.setOutlineProvider(new ViewOutlineProvider() {
            @Override public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), Ui.dp(context, 12));
            }
        });
        artwork.setClipToOutline(true);
        LayoutParams art = new LayoutParams(-1, 0);
        art.topMargin = Ui.dp(context, 10);
        card.addView(artwork, art);
        title = Ui.text(context, "", 17, true, R.color.text);
        title.setSingleLine();
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        title.setPadding(0, Ui.dp(context, 10), 0, 0);
        card.addView(title);
        artist = Ui.text(context, "", 14, false, R.color.text_muted);
        artist.setSingleLine();
        artist.setEllipsize(android.text.TextUtils.TruncateAt.END);
        artist.setPadding(0, Ui.dp(context, 4), 0, 0);
        card.addView(artist);
        hint = Ui.text(context, "", 13, false, R.color.text_muted);
        hint.setMaxLines(3);
        card.addView(hint);

        controls = new LinearLayout(context);
        controls.setGravity(Gravity.CENTER);
        controls.setPadding(0, Ui.dp(context, 8), 0, 0);
        previous = Ui.iconButton(context, R.drawable.ic_previous, R.string.music_previous);
        playPause = Ui.iconButton(context, R.drawable.ic_play, R.string.music_play_pause);
        next = Ui.iconButton(context, R.drawable.ic_next, R.string.music_next);
        playPause.setBackground(Ui.pressable(context, Ui.color(context, R.color.accent_dim), Ui.dp(context, 28)));
        int size = Ui.dp(context, 48);
        for (ImageButton button : new ImageButton[]{previous, playPause, next})
            controls.addView(button, new LayoutParams(0, size, 1));
        card.addView(controls, new LayoutParams(-1, -2));
        buttons = new PlaybackButtons(previous, playPause, next, onCommand);
        show(MediaPlayback.Frame.empty(MediaPlayback.Surface.HIDDEN));
    }

    /** Keep the artwork square and bounded so the text and controls always fit on short screens. */
    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        int inner = w - getPaddingLeft() - getPaddingRight() - 2 * Ui.dp(getContext(), 14);
        int side = Math.max(0, Math.min(Math.min(inner, Ui.dp(getContext(), 112)), h - Ui.dp(getContext(), 300)));
        LayoutParams params = (LayoutParams) artwork.getLayoutParams();
        if (params.height != side) {
            params.height = side;
            post(() -> artwork.setLayoutParams(params));
        }
    }

    public void setTime(CharSequence time, CharSequence day) {
        if(!android.text.TextUtils.equals(clock.getText(),time))clock.setText(time);
        if(!android.text.TextUtils.equals(date.getText(),day))date.setText(day);
    }

    public void setWeather(String line) {
        weather.setText(line == null ? "" : line);
        Ui.visible(weather, line != null && !line.isEmpty());
    }

    public void show(MediaPlayback.Frame<Bitmap> frame) {
        var track = frame.track();
        buttons.show(frame);
        Ui.visible(controls, frame.anyControl());
        Ui.visible(hint, track == null);
        Ui.visible(artwork, track != null);
        Ui.visible(title, track != null);
        Ui.visible(artist, track != null && !track.artist().isEmpty());
        title.setText(track == null ? "" : track.title());
        artist.setText(track == null ? "" : track.artist());
        if (track == null) {
            artwork.setImageDrawable(null);
            hint.setText(PlaybackButtons.status(frame.surface()));
        } else {
            PlaybackButtons.cover(artwork, track.artwork(), R.drawable.ic_music);
        }
    }
}
