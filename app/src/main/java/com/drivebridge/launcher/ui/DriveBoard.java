package com.drivebridge.launcher.ui;

import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.content.res.ColorStateList;
import android.os.BatteryManager;
import android.view.*;
import android.widget.*;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.core.BoardGeometry;
import com.drivebridge.launcher.core.HostObservation;
import com.drivebridge.launcher.core.BoardViewport;
import java.util.function.IntConsumer;

/** The rail and status stay fixed while the content pages change. */
final class DriveBoard extends FrameLayout {
    private final LinearLayout rail, body, cards, right, settings, status, shortcuts, words;
    private final FrameLayout map, voice, fallback;
    private final ScrollView favorites, options;
    private final TextView time, heading, sample, mapLabel;
    private final ImageButton[] railKeys=new ImageButton[5];
    private int keyCount;
    private final ImageView connection,battery;
    private final ImageButton refresh,homeKey,phoneKey;
    private final TextView splitKey;
    void allowSplit(boolean supported){ Ui.visible(splitKey,supported); }
    private final LinearLayout dots;
    private final View[] marks=new View[3];
    final BoardPlayer player;
    private int page, suggestion;
    private Runnable playerVisibilityChanged = () -> {};
    void onPlayerVisibilityChanged(Runnable callback) { playerVisibilityChanged = callback; }
    boolean playerPage() { return page == 0; }
    private final BoardPager pages;
    private AppWidgetHostView embedded;
    private BoardViewport.Size viewport;
    private float lastScale;
    private boolean railVisible=true;
    private int railMargin,bodyMargin;
    private int px(int dp) { return Ui.dp(getContext(),dp); }

    DriveBoard(Context c,Runnable speak,Runnable externalVoice,Runnable navigate,Runnable call,Runnable apps,
               Runnable openPlayer,Runnable changePlayer,IntConsumer command,
               Runnable switchWidgets,Runnable openSettings,Runnable workspaces,Runnable split,HomePage.Places places) {
        super(c);
        setBackground(DriveArt.backdrop(c));
        rail=column();
        rail.setBackgroundColor(0xff030407);
        time=Ui.text(c,"",17,true,R.color.text);
        time.setGravity(Gravity.CENTER);
        time.setSingleLine();
        time.setHorizontallyScrolling(false);
        time.setFontFeatureSettings("tnum");
        time.setAutoSizeTextTypeUniformWithConfiguration(10,18,1,android.util.TypedValue.COMPLEX_UNIT_SP);
        rail.addView(time,new LinearLayout.LayoutParams(-1,px(31)));
        key(R.id.db_rail_voice,R.drawable.ic_rail_assistant,R.string.drive_voice,speak).setOnLongClickListener(v->{externalVoice.run();return true;});
        ImageButton nav=key(R.id.db_rail_navigation,R.drawable.ic_rail_navigation,R.string.drive_map,navigate);
        nav.setOnLongClickListener(v->{places.menu().run();return true;});
        nav.setTooltipText(c.getString(R.string.places_map_hint));
        ImageButton music=key(R.id.db_rail_music,R.drawable.ic_rail_music,R.string.widget_music,openPlayer);
        music.setOnLongClickListener(v->{changePlayer.run();return true;});
        music.setTooltipText(c.getString(R.string.drive_change_music));
        phoneKey=key(R.id.db_rail_phone,R.drawable.ic_rail_phone,R.string.drive_phone,call);
        ImageButton grid=key(R.id.db_rail_apps,R.drawable.ic_rail_apps,R.string.dock_apps,apps);
        grid.setOnLongClickListener(v->{select(2);return true;});
        addView(rail);
        body=column();
        addView(body);
        status=new LinearLayout(c);
        status.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        connection=indicator();
        battery=indicator();
        battery.setImageResource(R.drawable.ic_board_battery);
        body.addView(status);
        pages=new BoardPager(c,this::markPage);
        body.addView(pages,new LinearLayout.LayoutParams(-1,0,1));
        cards=new LinearLayout(c);
        pages.addView(cards);
        voice=panel(c);
        voice.addView(new DriveArt(c,true));
        words=new LinearLayout(c) {
            @Override protected void onMeasure(int widthSpec,int heightSpec) {
                // Prioritize the runnable example. Never put text behind the refresh button.
                int width=Math.max(0,MeasureSpec.getSize(widthSpec)-getPaddingLeft()-getPaddingRight());
                sample.measure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.AT_MOST),
                        MeasureSpec.makeMeasureSpec(0,MeasureSpec.UNSPECIFIED));
                int room=MeasureSpec.getSize(heightSpec)-getPaddingTop()-sample.getMeasuredHeight();
                int gap=px(16);
                int lines=BoardGeometry.headingLines(room,gap,heading.getLineHeight());
                Ui.visible(heading,lines>0);
                if(lines>0 && heading.getMaxLines()!=lines)heading.setMaxLines(lines);
                ((LinearLayout.LayoutParams)sample.getLayoutParams()).topMargin=lines>0?gap:0;
                super.onMeasure(widthSpec,heightSpec);
            }
        };
        words.setOrientation(LinearLayout.VERTICAL);
        heading=Ui.text(c,"",22,true,R.color.text);
        heading.setMaxLines(3);
        heading.setTextColor(0xffffffff);
        heading.setShadowLayer(px(2),0,px(1),0x70001634);
        heading.setLineSpacing(px(5),1);
        words.addView(heading);
        sample=Ui.text(c,"",15,false,R.color.text);
        sample.setTextColor(0xffffffff);
        var bubble=Ui.rounded(com.drivebridge.launcher.core.BoardColors.PROMPT_TINT,px(20));
        float chipRadius=px(20);
        bubble.setCornerRadii(new float[]{chipRadius,chipRadius,chipRadius,chipRadius,chipRadius,chipRadius,0,0});
        sample.setBackground(bubble);
        sample.setMaxLines(4);
        sample.setPadding(px(16),px(8),px(16),px(8));
        LinearLayout.LayoutParams chip=new LinearLayout.LayoutParams(-2,-2);
        chip.topMargin=px(16);
        words.addView(sample,chip);
        LayoutParams textArea=new LayoutParams(-1,-1);
        textArea.bottomMargin=px(60);
        voice.addView(words,textArea);
        voice.setOnClickListener(v->speak.run());
        voice.setOnLongClickListener(v->{externalVoice.run();return true;});
        voice.setFocusable(true);
        Ui.asButton(voice,c.getString(R.string.drive_voice));
        refresh=Ui.iconButton(c,R.drawable.ic_board_refresh,R.string.board_refresh);
        LayoutParams action=new LayoutParams(px(48),px(48),Gravity.END|Gravity.BOTTOM);
        action.setMargins(0,0,px(12),px(12));
        refresh.setScaleType(ImageView.ScaleType.FIT_CENTER);
        refresh.setPadding(px(9),px(9),px(9),px(9));
        voice.addView(refresh,action);
        refresh.setOnClickListener(v->{suggestion=(suggestion+1)%3;prompt();});
        prompt();
        cards.addView(voice);
        right=column();
        cards.addView(right);
        map=panel(c);
        map.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(embedded!=null && (r-l!=or-ol || b-t!=ob-ot))map.post(this::updateMapSize);
        });
        fallback=new FrameLayout(c);
        fallback.addView(new DriveArt(c,false));
        mapLabel=Ui.text(c,"",12,true,R.color.text);
        mapLabel.setMaxLines(1);
        mapLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);
        mapLabel.setGravity(Gravity.CENTER);
        mapLabel.setBackground(Ui.rounded(0xe6ffffff,px(18)));
        mapLabel.setTextColor(0xff445267);
        mapLabel.setPadding(px(9),px(4),px(9),px(4));
        LayoutParams caption=new LayoutParams(-2,-2,Gravity.CENTER_HORIZONTAL|Gravity.CENTER_VERTICAL);
        caption.setMargins(px(10),0,px(10),px(60));
        fallback.addView(mapLabel,caption);
        fallback.setOnClickListener(v->navigate.run());
        fallback.setFocusable(true);
        Ui.asButton(fallback,c.getString(R.string.drive_map));
        map.addView(fallback);
        shortcuts=new LinearLayout(c);
        shortcuts.setGravity(Gravity.CENTER);
        shortcuts.setPadding(px(18),0,px(18),0);
        homeKey=shortcut(shortcuts,R.drawable.ic_board_home,R.string.places_home,0xff397ce6,places.home());
        shortcut(shortcuts,R.drawable.ic_board_work,R.string.places_work,0xff1bb699,places.work());
        shortcut(shortcuts,R.drawable.ic_favorite_filter,R.string.home_favorites,0xffffaf26,()->select(1));
        fallback.addView(shortcuts,new LayoutParams(-1,px(60),Gravity.BOTTOM));
        right.addView(map,new LinearLayout.LayoutParams(-1,0,1));
        player=new BoardPlayer(c,openPlayer,changePlayer,command);
        right.addView(player);
        favorites=new ScrollView(c);
        pages.addView(favorites);
        options=new ScrollView(c);
        settings=column();
        options.addView(settings);
        option(R.string.places_title,places.menu());
        option(R.string.widget_view,switchWidgets);
        option(R.string.dock_settings,openSettings);
        option(R.string.dock_workspaces,workspaces);
        splitKey=option(R.string.board_split,split);
        allowSplit(false);
        option(R.string.drive_choose_music,changePlayer);
        pages.addView(options);
        dots=new LinearLayout(c);
        dots.setGravity(Gravity.CENTER);
        dots.setOnClickListener(v->select((page+1)%3));
        dots.setFocusable(true);
        dots.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)-> {
            if(b-t>=px(48)) {
                body.setTouchDelegate(null);
                return;
            }
            android.graphics.Rect hit=new android.graphics.Rect(l,Math.max(0,b-px(48)),r,b);
            body.setTouchDelegate(new TouchDelegate(hit,dots));
        });
        Ui.asButton(dots,c.getString(R.string.board_more));
        for(int i=0;i<3;i++) {
            marks[i]=new View(c);
            LinearLayout.LayoutParams mark=new LinearLayout.LayoutParams(px(14),px(3));
            mark.setMargins(px(3),0,px(3),0);
            dots.addView(marks[i],mark);
        }
        body.addView(dots);
        select(0);
    }

    private LinearLayout column() {
        LinearLayout col=new LinearLayout(getContext());
        col.setOrientation(LinearLayout.VERTICAL);
        return col;
    }

    private FrameLayout panel(Context c) {
        FrameLayout panel=new FrameLayout(c);
        panel.setBackground(Ui.rounded(0xff182638,px(17)));
        panel.setClipToOutline(true);
        return panel;
    }

    private ImageButton key(int id,int icon,int text,Runnable action) {
        ImageButton button=new RailButton(getContext(),icon,text);
        button.setId(id);
        // Preserve the assistant gradient and the two facets of the navigation arrow.
        button.setImageTintList(null);
        button.setScaleType(ImageView.ScaleType.FIT_CENTER);
        if (Ui.palette()==com.drivebridge.launcher.core.Palette.NIGHT) button.setImageAlpha(205);
        button.setBackground(Ui.dockControl(getContext()));
        button.setOnClickListener(v->action.run());
        railKeys[keyCount++]=button;
        rail.addView(button,new LinearLayout.LayoutParams(-1,0,1));
        return button;
    }

    private ImageView indicator() {
        ImageView icon=new ImageView(getContext());
        icon.setImageTintList(ColorStateList.valueOf(0xffb8bbbf));
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(px(19),px(19));
        p.leftMargin=px(10);
        status.addView(icon,p);
        return icon;
    }

    private ImageButton shortcut(LinearLayout row,int icon,int label,int color,Runnable action) {
        ImageButton button=Ui.iconButton(getContext(),icon,label);
        button.setImageTintList(ColorStateList.valueOf(color));
        button.setBackground(new android.graphics.drawable.InsetDrawable(
                Ui.pressable(getContext(),0xfffafbfc,px(21)),px(4)));
        button.setPadding(px(12),px(12),px(12),px(12));
        button.setElevation(px(3));
        button.setOnClickListener(v->action.run());
        Space space=new Space(getContext());
        row.addView(space,new LinearLayout.LayoutParams(0,1,1));
        row.addView(button,new LinearLayout.LayoutParams(px(48),px(48)));
        row.addView(new Space(getContext()),new LinearLayout.LayoutParams(0,1,1));
        return button;
    }

    private TextView option(int id,Runnable action) {
        TextView button=Ui.pill(getContext(),getContext().getString(id));
        button.setOnClickListener(v->action.run());
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);
        p.bottomMargin=px(12);
        settings.addView(button,p);
        return button;
    }

    void attach(View card) {
        if(card.getParent() instanceof ViewGroup parent)parent.removeView(card);
        favorites.addView(card,new LayoutParams(-1,-2));
        select(0);
    }

    void setMapWidget(AppWidgetHostView widget) {
        if(embedded==widget && (widget==null || widget.getParent()==map))return;
        if(embedded!=null)map.removeView(embedded);
        embedded=widget;
        pages.setProvider(widget);
        Ui.visible(fallback,widget==null);
        if(widget==null)return;
        if(widget.getParent() instanceof ViewGroup parent)parent.removeView(widget);
        map.addView(widget,new LayoutParams(-1,-1));
        map.post(this::updateMapSize);
    }

    private void updateMapSize(){
        if(embedded==null || map.getWidth()==0 || map.getHeight()==0 || !isAttachedToWindow())return;
        float d=getResources().getDisplayMetrics().density;
        try {
            embedded.updateAppWidgetSize(new android.os.Bundle(),java.util.List.of(
                    new android.util.SizeF(map.getWidth()/d,map.getHeight()/d)));
        } catch (IllegalArgumentException | SecurityException unavailable) {
            setMapWidget(null);
        }
    }

    void showTime(CharSequence value,CharSequence day) {
        if(!android.text.TextUtils.equals(time.getText(),value))time.setText(value);
        BatteryManager bm=getContext().getSystemService(BatteryManager.class);
        int level=bm==null?-1:bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY);
        Ui.visible(battery,level>=0 && level<=100);
        if(level>=0)battery.setContentDescription(getContext().getString(R.string.board_battery,level));
    }

    void showConnection(HostObservation state,int description) {
        connection.setImageResource(state==HostObservation.ACCEPTED?R.drawable.ic_board_online:R.drawable.ic_board_offline);
        connection.setContentDescription(getContext().getString(description));
    }

    void bindVoice(AppEntry app) {
        voice.setTooltipText("Voice commands • Hold for external assistant");
    }

    void bindMap(AppEntry app) {
        mapLabel.setText(app==null?getContext().getString(R.string.drive_choose_map)
                :getContext().getString(R.string.home_open_map,app.label));
    }

    private void prompt() {
        heading.setText(new int[]{R.string.board_explore,R.string.board_route,R.string.board_songs}[suggestion]);
        sample.setText(new int[]{R.string.board_nearby,R.string.board_route_sample,R.string.board_song_sample}[suggestion]);
        voice.setContentDescription(getContext().getString(R.string.drive_voice)+" · "+heading.getText()+" "+sample.getText());
    }

    void onChangePhone(Runnable change) {
        phoneKey.setOnLongClickListener(v -> { change.run(); return true; });
        phoneKey.setTooltipText(getContext().getString(R.string.phone_change));
    }

    void bindPhone(AppEntry app) {
        phoneKey.setContentDescription(app == null ? getContext().getString(R.string.settings_pick_phone)
                : getContext().getString(R.string.phone_open, app.label));
    }

    void select(int index){ pages.select(index); }

    private void markPage(int index) {
        boolean wasVisible = playerPage();
        page=index;
        if (wasVisible != playerPage()) playerVisibilityChanged.run();
        for(int i=0;i<3;i++)marks[i].setBackgroundColor(i==page?0xffffffff:0xff28292c);
        dots.setContentDescription(getContext().getString(R.string.board_pages,index+1));
    }

    void showRail(boolean show) {
        if(railVisible==show)return;
        railVisible=show;
        Ui.visible(rail,show);
        Ui.visible(time,show);
        if(viewport!=null) {
            LayoutParams params=(LayoutParams)body.getLayoutParams();
            params.leftMargin=show?railMargin:bodyMargin;
            body.setLayoutParams(params);
        }
    }

    void pinRail(int scrollY) {
        if(viewport!=null)rail.setTranslationY(viewport.railOffset(scrollY));
    }

    void resize(BoardViewport.Size sizePx,float fontScale) {
        if(sizePx.equals(viewport) && lastScale==fontScale)return;
        viewport=sizePx;
        lastScale=fontScale;
        int w=viewport.widthDp(),h=viewport.heightDp();
        BoardGeometry g=BoardGeometry.at(w,h,fontScale);
        rail.setLayoutParams(new LayoutParams(px(g.rail()),viewport.railPx()));
        // Move one clock between parents. The five action cells keep their order and full hit area.
        if(g.headerClock()!=(time.getParent()==status)) {
            ((ViewGroup)time.getParent()).removeView(time);
            if(g.headerClock())status.addView(time,1);
            else rail.addView(time,0);
        }
        if(g.headerClock()) {
            time.setLayoutParams(new LinearLayout.LayoutParams(px(Math.max(72,g.rail()-8)),-1));
            time.setPadding(px(6),0,0,0);
        } else {
            time.setLayoutParams(new LinearLayout.LayoutParams(-1,px(g.clockHeight())));
            time.setPadding(px(4),px(10),0,0);
        }
        int cell=(viewport.railPx()-px(g.clockHeight()))/5;
        int size=Math.min(px(g.glyph()),Math.max(0,cell-px(8)));
        int free=Math.max(0,px(g.rail())-size);
        int inset=free/2-(g.headerClock()?0:px(2));
        int y=Math.max(0,(cell-size)/2);
        for(ImageButton key:railKeys)key.setPadding(free-inset,y,inset,y);
        if(g.headerClock())setBackgroundColor(0xff0c0d17);
        else setBackground(DriveArt.backdrop(getContext()));
        status.setPadding(0,0,px(g.headerClock()?10:6),0);
        voice.setBackground(Ui.rounded(0xff182638,px(g.corner())));
        map.setBackground(Ui.rounded(0xff182638,px(g.corner())));
        int rightWidth=w-g.rail()-g.left()-g.right()-(g.portrait()?0:g.gap()+g.voiceWidth());
        // Home remains available in Places when only two shortcut cells fit.
        boolean showHomeKey=rightWidth>=148;
        Ui.visible(homeKey,showHomeKey);
        int side=px(Math.max(0,Math.min(18,(rightWidth-(showHomeKey?148:100))/2)));
        shortcuts.setPadding(side,0,side,0);
        player.fit(rightWidth,g.musicHeight(),g.corner());
        LayoutParams bp=new LayoutParams(-1,-1);
        railMargin=px(g.rail()+g.left());
        bodyMargin=px(g.left());
        bp.leftMargin=railVisible?railMargin:bodyMargin;
        bp.rightMargin=px(g.right());
        body.setLayoutParams(bp);
        status.setLayoutParams(new LinearLayout.LayoutParams(-1,px(g.top())));
        LinearLayout.LayoutParams dp=new LinearLayout.LayoutParams(px(63),px(g.bottom()));
        dp.gravity=Gravity.END;
        dp.rightMargin=-px(6);
        dots.setLayoutParams(dp);
        cards.setOrientation(g.portrait()?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
        voice.setLayoutParams(g.portrait()?new LinearLayout.LayoutParams(-1,0,.40f)
                :new LinearLayout.LayoutParams(px(g.voiceWidth()),-1));
        LinearLayout.LayoutParams rp=g.portrait()?new LinearLayout.LayoutParams(-1,0,.60f)
                :new LinearLayout.LayoutParams(0,-1,1);
        if(g.portrait())rp.topMargin=px(g.gap());else rp.leftMargin=px(g.gap());
        right.setLayoutParams(rp);
        LinearLayout.LayoutParams mp=new LinearLayout.LayoutParams(-1,px(g.musicHeight()));
        mp.topMargin=px(g.gap());
        player.setLayoutParams(mp);
        int width=g.portrait()?w-g.rail()-g.left()-g.right():g.voiceWidth();
        int pad=px(Math.min(44,Math.max(14,width/(g.headerClock()?13:15))));
        int availableHeight=g.portrait()?Math.round(.4f*(h-g.top()-g.bottom()-g.gap())):h-g.top()-g.bottom();
        int topInset=Math.min(50,Math.min(h/10,availableHeight/8));
        int chipPad=px(width<206?6:16);
        sample.setPadding(chipPad,px(8),chipPad,px(8));
        words.setPadding(pad,px(topInset),Math.max(px(12),pad/2),0);
        heading.setTextSize(Math.max(16,Math.min(Math.min(30,width/(g.headerClock()?13f:15f)),availableHeight/11.8f)));
        sample.setTextSize(Math.max(12,Math.min(18,width/22f)));
        map.post(this::updateMapSize);
    }
}
