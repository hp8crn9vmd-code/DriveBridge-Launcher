package com.drivebridge.launcher.ui;

import android.content.Context;
import android.view.Gravity;
import android.widget.*;
import com.drivebridge.launcher.R;
import android.graphics.Bitmap;
import com.drivebridge.launcher.core.MediaPlayback;
import java.util.function.IntConsumer;

final class BoardPlayer extends LinearLayout {
    private final TextView track;
    private final LinearLayout info;
    private final android.graphics.drawable.GradientDrawable base;
    private final ImageButton play,next;
    private final ImageView cover;
    private final PlaybackButtons buttons;
    private final LinearLayout row;
    private String shortcut;
    private boolean ready;

    BoardPlayer(Context c,Runnable choose,Runnable change,IntConsumer command) {
        super(c);
        setGravity(Gravity.CENTER_VERTICAL);
        base=new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{0xff232b3d,0xff202c42,0xff232d42});
        base.setCornerRadius(Ui.dp(c,17));
        setBackground(base);
        int pad=Ui.dp(c,12);
        setPadding(pad,0,Ui.dp(c,11),0);
        info=new LinearLayout(c);
        info.setOrientation(VERTICAL);
        track=Ui.text(c,"",14,true,R.color.text);
        track.setSingleLine();
        track.setEllipsize(android.text.TextUtils.TruncateAt.END);
        track.setTextDirection(TEXT_DIRECTION_FIRST_STRONG);
        track.setPadding(Ui.dp(c,3),0,0,0);
        info.setPadding(0,Ui.dp(c,5),0,0);
        track.setGravity(Gravity.CENTER_VERTICAL);
        info.addView(track,new LayoutParams(-1,0,1));
        row=new LinearLayout(c);
        play=Ui.iconButton(c,R.drawable.ic_play,R.string.music_play_pause);
        next=Ui.iconButton(c,R.drawable.ic_board_next,R.string.music_next);
        row.setPadding(0,Ui.dp(c,6),0,0);
        row.addView(play,new LayoutParams(Ui.dp(c,48),Ui.dp(c,48)));
        LayoutParams np=new LayoutParams(Ui.dp(c,48),Ui.dp(c,48));
        np.leftMargin=Ui.dp(c,18);
        row.addView(next,np);
        info.addView(row);
        addView(info,new LayoutParams(0,-1,1));
        cover=new ImageView(c);
        cover.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        cover.setClipToOutline(true);
        cover.setBackground(Ui.rounded(0xff324560,Ui.dp(c,4)));
        addView(cover,new LayoutParams(Ui.dp(c,55),Ui.dp(c,55)));
        setOnClickListener(v->choose.run());
        setOnLongClickListener(v->{change.run();return true;});
        setFocusable(true);
        setTooltipText(c.getString(R.string.drive_change_music));
        for(ImageButton key:new ImageButton[]{play,next}) {
            key.setScaleType(ImageView.ScaleType.FIT_CENTER);
            int p=Ui.dp(c,6);
            key.setPadding(p,p,p,p);
        }
        buttons=new PlaybackButtons(null,play,next,command);
        update(MediaPlayback.Frame.empty(MediaPlayback.Surface.HIDDEN));
    }

    /** Keep media actions reachable independently of cover aspect ratio or long titles. */
    void fit(int width,int height,int radius) {
        Context c=getContext();
        int inset=Math.max(6,Math.min(14,Math.round(height*.075f)));
        int outer=Math.max(10,Math.min(20,Math.round(height*.13f)));
        int room=width-inset-outer;
        boolean showCover=room>=168;
        Ui.visible(cover,showCover);
        if(room<100) {
            inset=outer=0;
            room=width;
        }
        LayoutParams nextParams=(LayoutParams)next.getLayoutParams();
        nextParams.leftMargin=Ui.dp(c,Math.max(0,Math.min(18,room-100)));
        next.setLayoutParams(nextParams);
        int art=Math.min(Math.min(height-(radius<8?21:29),room-120),108);
        int size=Ui.dp(c,Math.max(48,art));
        base.setCornerRadius(Ui.dp(c,radius));
        setPadding(Ui.dp(c,inset),0,Ui.dp(c,outer),0);
        info.setPadding(0,Ui.dp(c,10),0,0);
        track.setPadding(Ui.dp(c,room<120?2:9),0,0,0);
        track.setHorizontallyScrolling(false);
        track.setAutoSizeTextTypeUniformWithConfiguration(12,Math.min(22,height/6),1,
                android.util.TypedValue.COMPLEX_UNIT_SP);
        cover.setLayoutParams(new LayoutParams(size,size));
    }

    void shortcut(String name) {
        shortcut = name;
        String open = name == null ? getContext().getString(R.string.board_music)
                : getContext().getString(R.string.media_open_app, name);
        // The saved shortcut names the app this card opens, never the identity of the current player.
        Ui.asButton(this, open);
        if (!ready) track.setText(open);
    }

    void update(MediaPlayback.Frame<Bitmap> frame) {
        var value = frame.track();
        ready = value != null;
        if (ready) {
            track.setText(value.title() + (value.artist().isEmpty() ? "" : " · " + value.artist()));
        } else shortcut(shortcut);
        buttons.show(frame);
        Ui.visible(row, frame.anyControl());
        PlaybackButtons.cover(cover, ready ? value.artwork() : null, R.drawable.ic_board_cover);
    }
}
