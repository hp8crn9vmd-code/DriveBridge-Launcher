package com.drivebridge.launcher.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.core.DriveLayout;
import com.drivebridge.launcher.apps.AppEntry;

/** A compact control rail and two responsive panels, sharing the real widget views. */
final class DriveBoard extends LinearLayout {
    private final LinearLayout rail, panels, lower;
    private final FrameLayout voice, map;
    private final TextView time, date, voiceLabel, mapLabel;
    private final View musicKey;
    private DriveLayout shape;
    private int px(int dp) { return Ui.dp(getContext(),dp); }

    DriveBoard(Context c, Runnable speak, Runnable navigate, Runnable call,
               Runnable apps, Runnable player, Runnable changePlayer) {
        super(c);
        rail = new LinearLayout(c);
        rail.setBackground(Ui.glass(c,22));
        rail.setGravity(Gravity.CENTER);
        addKey(R.drawable.ic_drive_mic,R.string.drive_voice,speak);
        addKey(R.drawable.ic_map,R.string.drive_map,navigate);
        musicKey=addKey(R.drawable.ic_music,R.string.widget_music,player);
        musicKey.setOnLongClickListener(v->{changePlayer.run();return true;});
        musicKey.setTooltipText(c.getString(R.string.drive_change_music));
        addKey(R.drawable.ic_drive_phone,R.string.drive_phone,call);
        addKey(R.drawable.ic_apps,R.string.dock_apps,apps);
        panels=new LinearLayout(c);
        lower=new LinearLayout(c);
        voice=panel(true,speak);
        map=panel(false,navigate);
        LinearLayout clock=overlay(voice);
        time=Ui.text(c,"",40,true,R.color.text);
        Ui.styleClock(time,46);
        clock.addView(time,new LayoutParams(-1,px(58)));
        date=Ui.text(c,"",16,false,R.color.text);
        clock.addView(date);
        voiceLabel=caption(voice,R.drawable.ic_drive_mic);
        LinearLayout nav=overlay(map);
        TextView title=Ui.text(c,c.getString(R.string.home_navigation),22,true,R.color.text);
        nav.addView(title);
        mapLabel=caption(map,R.drawable.ic_map);
        panels.addView(voice);
        panels.addView(map);
        LinearLayout stack=new LinearLayout(c);
        stack.setOrientation(VERTICAL);
        stack.addView(panels,new LayoutParams(-1,-2));
        stack.addView(lower,new LayoutParams(-1,-2));
        addView(rail);
        addView(stack);
    }

    private View addKey(int icon,int text,Runnable action) {
        Context c=getContext();
        LinearLayout cell=new LinearLayout(c);
        cell.setOrientation(VERTICAL);
        cell.setGravity(Gravity.CENTER);
        cell.setFocusable(true);
        cell.setBackground(Ui.dockControl(c));
        cell.setOnClickListener(v->action.run());
        cell.setContentDescription(c.getString(text));
        Ui.asButton(cell,c.getString(text));
        ImageView glyph=new ImageView(c);
        glyph.setImageResource(icon);
        glyph.setImageTintList(ColorStateList.valueOf(Ui.color(c,R.color.text)));
        cell.addView(glyph,new LayoutParams(px(25),px(25)));
        TextView label=Ui.text(c,c.getString(text),12,true,R.color.text);
        label.setGravity(Gravity.CENTER);
        label.setMaxLines(1);
        label.setPadding(0,px(3),0,0);
        cell.addView(label);
        rail.addView(cell);
        return cell;
    }

    private FrameLayout panel(boolean isVoice,Runnable action) {
        FrameLayout panel=new FrameLayout(getContext());
        panel.addView(new DriveArt(getContext(),isVoice),new FrameLayout.LayoutParams(-1,-1));
        android.graphics.drawable.StateListDrawable focus=new android.graphics.drawable.StateListDrawable();
        var edge=Ui.rounded(0,px(22));
        edge.setStroke(px(2),Ui.palette().text());
        focus.addState(new int[]{android.R.attr.state_focused},edge);
        focus.addState(new int[]{},Ui.rounded(0,px(22)));
        panel.setForeground(new android.graphics.drawable.RippleDrawable(
                ColorStateList.valueOf(Ui.palette().accentDim()),focus,Ui.rounded(0xffffffff,px(22))));
        panel.setFocusable(true);
        Ui.asButton(panel,null);
        panel.setOnClickListener(v->action.run());
        return panel;
    }

    private LinearLayout overlay(FrameLayout parent) {
        LinearLayout layer=new LinearLayout(getContext());
        layer.setOrientation(VERTICAL);
        layer.setPadding(px(22),px(16),px(16),0);
        parent.addView(layer,new FrameLayout.LayoutParams(-1,-2));
        return layer;
    }

    private TextView caption(FrameLayout parent,int icon) {
        TextView label=Ui.text(getContext(),"",16,true,R.color.text);
        label.setCompoundDrawablesRelativeWithIntrinsicBounds(icon,0,0,0);
        label.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.palette().text()));
        label.setCompoundDrawablePadding(px(10));
        label.setBackground(Ui.rounded(0xe4102038,px(25)));
        label.setPadding(px(16),px(8),px(16),px(8));
        label.setMaxLines(2);
        label.setMinHeight(px(50));
        label.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.START);
        p.setMargins(px(14),0,px(14),px(14));
        parent.addView(label,p);
        return label;
    }

    void showTime(CharSequence value, CharSequence day) {
        if (!android.text.TextUtils.equals(time.getText(),value)) time.setText(value);
        if (!android.text.TextUtils.equals(date.getText(),day)) date.setText(day);
    }

    void bindVoice(AppEntry app) { bind(voiceLabel,app,R.string.drive_choose_voice); }
    void bindMap(AppEntry app) { bind(mapLabel,app,R.string.drive_choose_map); }
    private void bind(TextView label,AppEntry app,int unset) {
        label.setText(app==null ? getContext().getString(unset)
                : getContext().getString(R.string.widget_voice_open,app.label));
    }

    void attach(View music,View favorites) {
        lower.removeAllViews();
        for(View v:new View[]{music,favorites}) {
            if(v.getParent() instanceof ViewGroup group) group.removeView(v);
            lower.addView(v);
        }
        shape=null;
    }

    void resize(int width,int height) {
        DriveLayout next=DriveLayout.measure(width,height);
        if (next.equals(shape)) return;
        shape=next;
        boolean top=next.horizontalRail(), stacked=next.stacked();
        setOrientation(top ? VERTICAL : HORIZONTAL);
        rail.setOrientation(top ? HORIZONTAL : VERTICAL);
        rail.setLayoutParams(top ? new LayoutParams(-1,px(66)) : new LayoutParams(px(78),-1));
        for(int i=0;i<rail.getChildCount();i++)
            rail.getChildAt(i).setLayoutParams(top ? new LayoutParams(0,-1,1) : new LayoutParams(-1,px(62),1));
        LayoutParams stack=top ? new LayoutParams(-1,-2) : new LayoutParams(0,-2,1);
        if(top) stack.topMargin=px(12); else stack.leftMargin=px(12);
        getChildAt(1).setLayoutParams(stack);
        panels.setOrientation(stacked ? VERTICAL : HORIZONTAL);
        lower.setOrientation(stacked ? VERTICAL : HORIZONTAL);
        for(int i=0;i<2;i++) {
            LayoutParams hero=new LayoutParams(stacked ? -1 : 0,px(next.heroDp()),stacked?0:1);
            LayoutParams card=stacked ? new LayoutParams(-1,-2) : new LayoutParams(0,-1,1);
            if(i==1) {
                if(stacked) hero.topMargin=px(12);
                else {hero.leftMargin=px(12);card.leftMargin=px(12);}
            }
            card.topMargin=px(12);
            panels.getChildAt(i).setLayoutParams(hero);
            lower.getChildAt(i).setLayoutParams(card);
        }
    }
}
