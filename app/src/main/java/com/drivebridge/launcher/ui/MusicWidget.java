package com.drivebridge.launcher.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.drivebridge.launcher.R;
import android.graphics.Bitmap;
import com.drivebridge.launcher.core.MediaPlayback;
import java.util.function.IntConsumer;

/** Compact home widget using only the host's observed media snapshot. */
public final class MusicWidget extends LinearLayout {
    private final TextView title, artist, status;
    private final ImageButton previous, playPause, next;
    private final LinearLayout controls;
    private final PlaybackButtons buttons;

    public MusicWidget(Context context, IntConsumer command) {
        super(context);
        setOrientation(VERTICAL);
        setBackground(Ui.glass(context,18));
        int pad=Ui.dp(context,16);
        setPadding(pad,pad,pad,pad);
        addView(Ui.text(context,context.getString(R.string.widget_music),14,true,R.color.accent));
        title=Ui.text(context,"",17,true,R.color.text);
        title.setMaxLines(2);
        addView(title);
        artist=Ui.text(context,"",14,false,R.color.text_muted);
        artist.setMaxLines(2);
        addView(artist);
        status=Ui.text(context,"",14,false,R.color.text_muted);
        addView(status);
        controls=new LinearLayout(context);
        controls.setGravity(Gravity.CENTER);
        previous=Ui.iconButton(context,R.drawable.ic_previous,R.string.music_previous);
        playPause=Ui.iconButton(context,R.drawable.ic_play,R.string.music_play_pause);
        next=Ui.iconButton(context,R.drawable.ic_next,R.string.music_next);
        playPause.setBackground(Ui.pressable(context, Ui.color(context, R.color.accent_dim), Ui.dp(context, 24)));
        controls.setPadding(0,Ui.dp(context,8),0,0);
        int size=Ui.dp(context,48);
        for(ImageButton button:new ImageButton[]{previous,playPause,next})
            controls.addView(button,new LayoutParams(0,size,1));
        addView(controls,new LayoutParams(-1,-2));
        buttons = new PlaybackButtons(previous, playPause, next, command);
        show(MediaPlayback.Frame.empty(MediaPlayback.Surface.HIDDEN));
    }

    /** Editor preview: the track shown now, or the current status. */
    public String previewText() {
        String track = com.drivebridge.launcher.core.WidgetPreviewText.join(title.getText(), artist.getText());
        return track != null ? track : com.drivebridge.launcher.core.WidgetPreviewText.clip(status.getText());
    }

    public void show(MediaPlayback.Frame<Bitmap> frame) {
        var track = frame.track();
        title.setText(track == null ? "" : track.title());
        artist.setText(track == null ? "" : track.artist());
        Ui.visible(title, track != null);
        Ui.visible(artist, track != null && !track.artist().isEmpty());
        Ui.visible(status, track == null);
        if (track == null) status.setText(PlaybackButtons.status(frame.surface()));
        Ui.visible(controls, frame.anyControl());
        buttons.show(frame);
    }
}
