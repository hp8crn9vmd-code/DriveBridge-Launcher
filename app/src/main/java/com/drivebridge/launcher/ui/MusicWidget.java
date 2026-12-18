package com.drivebridge.launcher.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.drivebridge.launcher.R;
import com.headswap.desk.component.api.ProfileContract;
import com.headswap.desk.component.api.ProfileNowPlaying;
import java.util.function.IntConsumer;

/** Compact home widget using only the host's observed media snapshot. */
public final class MusicWidget extends LinearLayout {
    private final TextView title, artist, status;
    private final ImageButton previous, playPause, next;
    private final LinearLayout controls;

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
        previous.setOnClickListener(v->command.accept(ProfileContract.MEDIA_PREVIOUS));
        playPause.setOnClickListener(v->command.accept(ProfileContract.MEDIA_PLAY_PAUSE));
        next.setOnClickListener(v->command.accept(ProfileContract.MEDIA_NEXT));
        clear(false);
    }

    /** Editor preview: the track shown now, or the current status. */
    public String previewText() {
        String track = com.drivebridge.launcher.core.WidgetPreviewText.join(title.getText(), artist.getText());
        return track != null ? track : com.drivebridge.launcher.core.WidgetPreviewText.clip(status.getText());
    }

    public void clear(boolean allowed) {
        title.setText("");
        artist.setText("");
        Ui.visible(title,false);
        Ui.visible(artist,false);
        Ui.visible(controls,false);
        playPause.setImageResource(R.drawable.ic_play);
        playPause.setContentDescription(getContext().getString(R.string.music_play_pause));
        playPause.setTooltipText(playPause.getContentDescription());
        status.setText(allowed?R.string.widget_music_waiting:R.string.widget_music_disconnected);
        Ui.visible(status,true);
    }

    public void showTrack(ProfileNowPlaying track) {
        if(track==null){
            clear(true);
            status.setText(R.string.music_nothing);
            return;
        }
        title.setText(track.getTitle());
        artist.setText(track.getArtist());
        Ui.visible(title,true);
        Ui.visible(artist,!track.getArtist().isEmpty());
        Ui.visible(status,false);
        Ui.visible(controls,true);
        playPause.setImageResource(track.isPlaying()?R.drawable.ic_pause:R.drawable.ic_play);
        playPause.setContentDescription(getContext().getString(track.isPlaying()?R.string.media_pause_action:R.string.media_play_action));
        playPause.setTooltipText(playPause.getContentDescription());
    }
}
