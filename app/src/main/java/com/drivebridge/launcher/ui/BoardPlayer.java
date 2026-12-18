package com.drivebridge.launcher.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.*;
import com.drivebridge.launcher.R;
import com.headswap.desk.component.api.ProfileContract;
import com.headswap.desk.component.api.ProfileNowPlaying;
import java.util.function.IntConsumer;

final class BoardPlayer extends LinearLayout {
    private final TextView track;
    private final ImageButton play,next;
    private final ImageView cover;
    private final Runnable choose;
    private boolean ready;

    BoardPlayer(Context c,Runnable choose,IntConsumer command) {
        super(c);
        this.choose=choose;
        setGravity(Gravity.CENTER_VERTICAL);
        var base=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff232b3d,0xff202c42,0xff232d42});
        base.setCornerRadius(Ui.dp(c,17));
        setBackground(base);
        int pad=Ui.dp(c,12);
        setPadding(pad,0,Ui.dp(c,11),0);
        LinearLayout info=new LinearLayout(c);
        info.setOrientation(VERTICAL);
        track=Ui.text(c,"",14,true,R.color.text);
        track.setSingleLine();
        track.setPadding(Ui.dp(c,3),0,0,0);
        info.setPadding(0,Ui.dp(c,5),0,0);
        info.addView(track);
        LinearLayout row=new LinearLayout(c);
        play=Ui.iconButton(c,R.drawable.ic_play,R.string.music_play_pause);
        next=Ui.iconButton(c,R.drawable.ic_next,R.string.music_next);
        row.setPadding(0,Ui.dp(c,4),0,0);
        row.addView(play,new LayoutParams(Ui.dp(c,48),Ui.dp(c,48)));
        LayoutParams np=new LayoutParams(Ui.dp(c,48),Ui.dp(c,48));
        np.leftMargin=Ui.dp(c,16);
        row.addView(next,np);
        info.addView(row);
        addView(info,new LayoutParams(0,-2,1));
        cover=new ImageView(c);
        cover.setContentDescription(c.getString(R.string.widget_music));
        cover.setOnClickListener(v->choose.run());
        cover.setFocusable(true);
        cover.setBackground(Ui.rounded(0xff324560,Ui.dp(c,4)));
        addView(cover,new LayoutParams(Ui.dp(c,55),Ui.dp(c,55)));
        setOnClickListener(v->choose.run());
        for(ImageButton key:new ImageButton[]{play,next}) {
            key.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int p=Ui.dp(c,6);
            key.setPadding(p,p,p,p);
        }
        play.setOnClickListener(v->{if(ready)command.accept(ProfileContract.MEDIA_PLAY_PAUSE);else choose.run();});
        next.setOnClickListener(v->{if(ready)command.accept(ProfileContract.MEDIA_NEXT);});
        update(null);
    }

    void update(ProfileNowPlaying value) {
        ready=value!=null;
        boolean playing=ready && value.isPlaying();
        track.setText(ready ? value.getTitle()+(value.getArtist().isEmpty()?"":" · "+value.getArtist())
                : getContext().getString(R.string.board_music));
        play.setImageResource(playing?R.drawable.ic_pause:R.drawable.ic_play);
        play.setContentDescription(getContext().getString(!ready?R.string.drive_choose_music:
                playing?R.string.media_pause_action:R.string.media_play_action));
        play.setTooltipText(play.getContentDescription());
        next.setEnabled(ready);
        play.setAlpha(ready?1f:.48f);
        next.setAlpha(ready?1f:.5f);
        if(ready && value.getArtwork()!=null) {
            cover.setImageTintList(null);
            cover.setScaleType(ImageView.ScaleType.CENTER_CROP);
            cover.setImageBitmap(value.getArtwork());
        } else {
            cover.setImageTintList(null);
            cover.setScaleType(ImageView.ScaleType.FIT_XY);
            cover.setImageResource(R.drawable.ic_board_cover);
        }
    }
}
