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
import com.drivebridge.launcher.core.BoardViewport;
import com.drivebridge.launcher.core.FavoriteGridPlan;
import com.drivebridge.launcher.core.WidgetLayout;
import android.view.View;
import android.view.ViewGroup;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/** The launcher's own page under the app window: navigation shortcut and favorite apps. */
public final class HomePage extends ScrollView {
    private final LinearLayout content, navigation, widgets, favoritesCard, clockCard, weatherCard;
    private final TextView clock, date, weather;
    private final MusicWidget music;
    private final AppShortcutWidget voiceCard, phoneCard;
    private final LinearLayout connectionCard;
    private final TextView connectionStatus;
    private TextView phoneNetwork;
    private final com.drivebridge.launcher.settings.Prefs prefs;
    private WidgetLayout layout;
    private final DriveBoard board;
    private final TextView switchMode;
    private boolean driveMode;
    private BoardViewport windowInsets=BoardViewport.NONE;
    private final int[] origin=new int[2];
    private final android.widget.HorizontalScrollView footer;
    private Runnable chromeChanged = () -> {};
    private String navigationPackage;

    public void showDashboardRail(boolean show) { board.showRail(show); }
    public boolean dashboardVisible() { return driveMode; }
    public void onChromeChanged(Runnable callback) { chromeChanged=callback; }
    public void voicePage(int page) { board.select(page); scrollTo(0,0); }
    public void resetBoard() { board.select(0); scrollTo(0,0); }
    public void allowSplit(boolean supported) { board.allowSplit(supported); }
    private final ImageView navigationIcon;
    private final TextView navigationLabel, favoritesEmpty;
    private TextView presetPill;
    private final TextView recentPair;
    private LinearLayout nativeWidgets;
    private List<android.appwidget.AppWidgetHostView> nativeViews=List.of();
    private List<Integer> nativeHeights=List.of();
    private final GridLayout grid;
    private final IconCache icons;
    private final Consumer<AppEntry> open;
    private List<AppEntry> shown = List.of();
    private FavoriteGridPlan renderedGrid;
    private WidgetLayout.RenderPlan renderedWidgets;

    public record Places(Runnable home,Runnable work,Runnable menu) {}

    public HomePage(Context context, IconCache icons, Runnable onNavigation, Consumer<AppEntry> open, java.util.function.IntConsumer mediaCommand, Runnable onVoice, Runnable externalVoice, Runnable onPhone, Runnable browse, Runnable player, Runnable changePlayer, Runnable openSettings, Runnable workspaces, Runnable split, Places places) {
        super(context);
        this.icons = icons;
        this.open = open;
        prefs=new com.drivebridge.launcher.settings.Prefs(context);
        layout=prefs.widgetLayout();
        setFillViewport(true);
        setOnApplyWindowInsetsListener((v,insets)->{
            var bars=insets.getInsets(android.view.WindowInsets.Type.systemBars()
                    | android.view.WindowInsets.Type.displayCutout());
            windowInsets=new BoardViewport(bars.left,bars.top,bars.right,bars.bottom);
            if(driveMode)resizeBoard();
            return insets;
        });
        addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{
            if(driveMode)resizeBoard();
        });
        setBackground(Ui.workspaceBackdrop(context));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(context, 12);
        content.setPadding(pad, pad, pad, pad);
        addView(content, new LayoutParams(-1, -2));

        switchMode=Ui.pill(context,"");
        board=new DriveBoard(context,onVoice,externalVoice,onNavigation,onPhone,browse,player,changePlayer,
                mediaCommand,()->switchMode.performClick(),openSettings,workspaces,split,places);
        content.addView(board,new LinearLayout.LayoutParams(-1,-2));
        switchMode.setOnClickListener(v->{
            boolean enable=!driveMode;
            context.getSharedPreferences("dashboard",Context.MODE_PRIVATE).edit().putBoolean("enabled",enable).apply();
            renderWidgets();
            scrollTo(0,0);
        });
        TextView edit=Ui.pill(context,context.getString(R.string.widget_edit));
        edit.setOnClickListener(v->{
            int inner=Math.max(0,getWidth()-content.getPaddingLeft()-content.getPaddingRight());
            int dp=(int)(inner/getResources().getDisplayMetrics().density);
            openEditorSafely(context,dp);
        });
        LinearLayout tools=new LinearLayout(context);tools.setOrientation(LinearLayout.HORIZONTAL);
        tools.addView(switchMode,new LinearLayout.LayoutParams(-2,-2));
        View gap=new View(context);
        tools.addView(gap,new LinearLayout.LayoutParams(Ui.dp(context,8),1));
        tools.addView(edit,new LinearLayout.LayoutParams(-2,-2));
        presetPill=Ui.pill(context,"");
        presetPill.setOnClickListener(v->WidgetEditor.choosePreset(context,prefs));
        LinearLayout.LayoutParams presetParams=new LinearLayout.LayoutParams(-2,-2);
        presetParams.leftMargin=Ui.dp(context,8);
        tools.addView(presetPill,presetParams);
        updatePresetPill();
        recentPair = Ui.pill(context, "");
        recentPair.setMaxLines(2);
        recentPair.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        recentPair.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_split, 0, 0, 0);
        recentPair.setCompoundDrawableTintList(android.content.res.ColorStateList.valueOf(Ui.color(context,R.color.accent)));
        recentPair.setCompoundDrawablePadding(Ui.dp(context,12));
        Ui.visible(recentPair, false);
        widgets=new LinearLayout(context);widgets.setOrientation(LinearLayout.VERTICAL);
        content.addView(widgets,new LinearLayout.LayoutParams(-1,-2));
        nativeWidgets=new LinearLayout(context);nativeWidgets.setOrientation(LinearLayout.VERTICAL);
        content.addView(nativeWidgets,new LinearLayout.LayoutParams(-1,-2));

        footer = new android.widget.HorizontalScrollView(context);
        footer.setHorizontalScrollBarEnabled(false);
        footer.addView(tools);
        LinearLayout.LayoutParams bottom = new LinearLayout.LayoutParams(-1,-2);
        bottom.topMargin = Ui.dp(context,12);
        content.addView(footer, bottom);

        navigation = new LinearLayout(context);
        navigation.setGravity(Gravity.CENTER_VERTICAL);
        navigation.setBackground(Ui.glassPressable(context,20));
        navigation.setFocusable(true);
        int np = Ui.dp(context, 18);
        navigation.setPadding(np, np, np, np);
        navigation.setOnClickListener(v -> onNavigation.run());
        navigation.setOnLongClickListener(v->{places.menu().run();return true;});
        navigation.setTooltipText(context.getString(R.string.places_map_hint));
        navigationIcon = new ImageView(context);
        int iconSize = Ui.dp(context, 48);
        navigation.addView(navigationIcon, new LinearLayout.LayoutParams(iconSize, iconSize));
        Ui.iconFeedback(navigationIcon);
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
        clockCard=card(context);
        clock=Ui.text(context,"",30,false,R.color.text);
        Ui.styleClock(clock,34);
        clockCard.setGravity(Gravity.CENTER_VERTICAL);
        clockCard.addView(clock,new LinearLayout.LayoutParams(-1,Ui.dp(context,46)));
        date=Ui.text(context,"",14,false,R.color.text_muted);clockCard.addView(date);
        weatherCard=card(context);
        weatherCard.addView(Ui.text(context,context.getString(R.string.widget_weather),14,true,R.color.text));
        weather=Ui.text(context,context.getString(R.string.widget_weather_unavailable),16,false,R.color.text_muted);weatherCard.addView(weather);
        music = new MusicWidget(context, mediaCommand);
        music.setOnClickListener(v -> player.run());
        music.setOnLongClickListener(v -> { changePlayer.run(); return true; });
        music.setFocusable(true);
        music.setTooltipText(context.getString(R.string.drive_change_music));
        voiceCard=new AppShortcutWidget(context,icons,R.string.widget_voice,R.string.widget_voice_unset,externalVoice);
        phoneCard=new AppShortcutWidget(context,icons,R.string.widget_phone,R.string.widget_phone_unset,onPhone);
        connectionCard=card(context);
        connectionCard.addView(Ui.text(context,context.getString(R.string.widget_connection),14,true,R.color.accent));
        connectionStatus=Ui.text(context,context.getString(R.string.connection_inactive),16,false,R.color.text);
        connectionStatus.setMaxLines(4);
        connectionCard.addView(connectionStatus);
        phoneNetwork=Ui.text(context,context.getString(R.string.phone_network_unknown),14,false,R.color.text_muted);
        phoneNetwork.setPadding(0,Ui.dp(context,6),0,0);
        connectionCard.addView(phoneNetwork);
        TextView scope=Ui.text(context,context.getString(R.string.connection_scope),12,false,R.color.text_muted);
        connectionCard.addView(scope);
        favoritesCard=card(context);

        TextView favoritesTitle = Ui.text(context, context.getString(R.string.home_favorites), 12, true, R.color.text_muted);
        favoritesTitle.setLetterSpacing(0.08f);
        favoritesTitle.setPadding(Ui.dp(context, 4), Ui.dp(context, 4), 0, Ui.dp(context, 10));
        favoritesCard.addView(favoritesTitle);
        LinearLayout.LayoutParams pairParams = new LinearLayout.LayoutParams(-1,-2);
        pairParams.bottomMargin = Ui.dp(context,8);
        favoritesCard.addView(recentPair,pairParams);
        favoritesEmpty = Ui.text(context, context.getString(R.string.home_favorites_empty), 15, false, R.color.text_muted);
        favoritesEmpty.setPadding(Ui.dp(context, 4), 0, 0, 0);
        favoritesCard.addView(favoritesEmpty);
        grid = new GridLayout(context);
        favoritesCard.addView(grid,new LinearLayout.LayoutParams(-1,-2));
        favoritesCard.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol)post(()->rebuildGrid(favoritesCard.getWidth()));});
        renderWidgets();
    }

    public void setRecentPair(String label, Runnable launch) {
        Ui.visible(recentPair, launch != null);
        recentPair.setOnClickListener(launch == null ? null : v -> launch.run());
        if (launch != null) recentPair.setText(label);
    }

    public void onEmptyFavorites(Runnable browse) {
        favoritesEmpty.setBackground(Ui.glassPressable(getContext(), 14));
        favoritesEmpty.setMinHeight(Ui.dp(getContext(), Ui.MIN_TOUCH_DP));
        favoritesEmpty.setGravity(Gravity.CENTER);
        favoritesEmpty.setOnClickListener(v -> browse.run());
        Ui.asButton(favoritesEmpty, getContext().getString(R.string.dock_apps));
    }

    public void setNavigation(AppEntry app) {
        board.bindMap(app);
        String pkg = app==null?null:app.component.getPackageName();
        if(!java.util.Objects.equals(pkg,navigationPackage)){
            navigationPackage=pkg;
            renderNativeWidgets();
        }
        if (app == null) {
            navigationIcon.setTag(null); // Invalidate any pending icon load.
            navigationIcon.setImageResource(R.drawable.ic_map);
            navigationIcon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(getContext(), R.color.text_muted)));
            navigationLabel.setText(R.string.home_navigation_unset);
        } else {
            navigationIcon.setImageTintList(null);
            icons.into(navigationIcon, app.component);
            navigationLabel.setText(getContext().getString(R.string.home_open_map, app.label));
        }
    }

    public void setConnectionStatus(com.drivebridge.launcher.core.HostObservation state) {
        int label=switch(state){
            case INACTIVE->R.string.connection_inactive;
            case STANDALONE->R.string.connection_standalone;
            case UNSUPPORTED->R.string.connection_unsupported;
            case WAITING->R.string.connection_waiting;
            case ACCEPTED->R.string.connection_accepted;
            case UNCONFIRMED->R.string.connection_unconfirmed;
        };
        board.showConnection(state,label);
        if(!connectionStatus.getText().toString().equals(getContext().getString(label)))connectionStatus.setText(label);
    }

    public void setPhoneNetwork(com.drivebridge.launcher.core.PhoneNetwork.State state) {
        Context context=getContext();
        String text;
        if(state==null)text=context.getString(R.string.phone_network_unknown);
        else if(state.transport()==com.drivebridge.launcher.core.PhoneNetwork.Transport.NONE)text=context.getString(R.string.phone_network_none);
        else{
            int transport=switch(state.transport()){
                case WIFI->R.string.phone_network_wifi;case CELLULAR->R.string.phone_network_cellular;
                case ETHERNET->R.string.phone_network_ethernet;default->R.string.phone_network_other;};
            text=context.getString(state.validated()?R.string.phone_network_validated:R.string.phone_network_unvalidated,context.getString(transport));
        }
        if(!phoneNetwork.getText().toString().equals(text))phoneNetwork.setText(text);
    }

    public void setVoiceApp(AppEntry app) { voiceCard.bind(app); board.bindVoice(app); }
    public void setPhoneApp(AppEntry app) {
        phoneCard.bind(app);
        board.bindPhone(app);
    }
    public void onChangePhone(Runnable change) {
        board.onChangePhone(change);
        phoneCard.setOnLongClickListener(v -> { change.run(); return true; });
        phoneCard.setTooltipText(getContext().getString(R.string.phone_change));
    }

    public void setFavorites(List<AppEntry> apps) {
        shown = List.copyOf(apps);
        Ui.visible(favoritesEmpty, apps.isEmpty());
        rebuildGrid(favoritesCard.getWidth());
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (!driveMode && (w != oldw || h != oldh)) post(this::renderWidgets);
        if (w != oldw) post(this::renderNativeWidgets);
        int inner = Math.max(0, w - content.getPaddingLeft() - content.getPaddingRight());
        int dp = (int) (inner / getResources().getDisplayMetrics().density);
        // Lets the phone editor preview the car-screen grid; a width only, no identity.
        if (dp > 0 && dp != prefs.homeWidthDp()) prefs.setHomeWidthDp(dp);
    }

    @Override protected void onScrollChanged(int x,int y,int oldX,int oldY) {
        super.onScrollChanged(x,y,oldX,oldY);
        if(driveMode)board.pinRail(y);
    }

    private void resizeBoard() {
        if(getWidth()==0 || getHeight()==0)return;
        getLocationInWindow(origin);
        View root=getRootView();
        // Apply only the part still covering this pane. Do not shift the Host's app bounds.
        var safe=windowInsets.local(root.getWidth(),root.getHeight(),origin[0],origin[1],getWidth(),getHeight());
        setPadding(safe.left(),safe.top(),safe.right(),safe.bottom());
        float scale=getResources().getConfiguration().fontScale;
        var size=safe.fit(getWidth(),getHeight(),getResources().getDisplayMetrics().density,scale);
        if(board.getLayoutParams().height!=size.contentPx())
            board.setLayoutParams(new LinearLayout.LayoutParams(-1,size.contentPx()));
        board.resize(size,scale);
        board.pinRail(getScrollY());
    }

    private LinearLayout card(Context context){
        LinearLayout view=new LinearLayout(context);view.setOrientation(LinearLayout.VERTICAL);
        view.setBackground(Ui.glass(context,18));int pad=Ui.dp(context,16);view.setPadding(pad,pad,pad,pad);
        return view;
    }
    public boolean weatherEnabled() { return layout.widgets().stream().anyMatch(w -> w.kind()==WidgetLayout.Kind.WEATHER && w.visible()); }
    public boolean musicEnabled() { return driveMode || layout.widgets().stream().anyMatch(w -> w.kind()==WidgetLayout.Kind.MUSIC && w.visible()); }
    public boolean playerVisible() { return driveMode ? board.playerPage() : musicEnabled(); }
    public void onPlayerVisibilityChanged(Runnable callback) { board.onPlayerVisibilityChanged(callback); }
    public void setMusicShortcut(String label) {
        board.player.shortcut(label);
        Ui.asButton(music, label == null ? getContext().getString(R.string.drive_choose_music)
                : getContext().getString(R.string.media_open_app, label));
    }
    public void setMusic(com.drivebridge.launcher.core.MediaPlayback.Frame<android.graphics.Bitmap> frame) {
        music.show(frame);
        board.player.update(frame);
    }
    /** DB-P10: driving state is unknown, so the car-screen editor needs the driver's statement each time. */
    private void openEditorSafely(Context context,int dp){
        var decision=com.drivebridge.launcher.core.EditingContext.decide(
                com.drivebridge.launcher.core.EditingContext.Surface.CAR_SCREEN,
                com.drivebridge.launcher.core.EditingContext.current());
        switch(decision){
            case ALLOW->WidgetEditor.open(context,layout,dp,prefs::setWidgetLayout,this::previewText);
            case BLOCK->{}
            case CONFIRM_PARKED->new android.app.AlertDialog.Builder(context).setTitle(R.string.widget_edit)
                    .setMessage(R.string.widget_edit_parked_message)
                    .setPositiveButton(R.string.widget_edit_parked_confirm,(d,w)->{
                        if(isAttachedToWindow())WidgetEditor.open(context,prefs.widgetLayout(),dp,prefs::setWidgetLayout,this::previewText);
                    })
                    .setNegativeButton(R.string.action_cancel,null).show();
        }
    }

    /** DB-P10 real preview: what each widget shows now, from the same views. */
    public String previewText(WidgetLayout.Kind kind){
        return switch(kind){
            case CLOCK->com.drivebridge.launcher.core.WidgetPreviewText.join(clock.getText(),date.getText());
            case NAVIGATION->com.drivebridge.launcher.core.WidgetPreviewText.clip(navigationLabel.getText());
            case FAVORITES->com.drivebridge.launcher.core.WidgetPreviewText.favorites(
                    shown.stream().map(app->app.label).toList(),2);
            case WEATHER->com.drivebridge.launcher.core.WidgetPreviewText.clip(weather.getText());
            case MUSIC->music.previewText();
            case VOICE->voiceCard.previewText();
            case PHONE->phoneCard.previewText();
            case CONNECTION->com.drivebridge.launcher.core.WidgetPreviewText.join(connectionStatus.getText(),phoneNetwork.getText());
        };
    }

    /**
     * DB-P10 native widgets, below the built-in grid, one full-width row each at the provider's
     * bounded minimum height. The views come from the system host; nothing is drawn in their place.
     */
    public void setNativeWidgets(List<android.appwidget.AppWidgetHostView> views,List<Integer> heightsDp){
        nativeViews=List.copyOf(views);nativeHeights=List.copyOf(heightsDp);
        renderNativeWidgets();
    }

    private void renderNativeWidgets(){
        nativeWidgets.removeAllViews();
        android.appwidget.AppWidgetHostView provider=null;
        if(driveMode && navigationPackage!=null) {
            for(var candidate:nativeViews) {
                var info=candidate.getAppWidgetInfo();
                if(info!=null && info.provider!=null && navigationPackage.equals(info.provider.getPackageName())){
                    provider=candidate;
                    break;
                }
            }
        }
        board.setMapWidget(provider);
        if(driveMode)return; // Do not resize or reparent hidden providers behind the dashboard.
        int inner=Math.max(0,getWidth()-content.getPaddingLeft()-content.getPaddingRight());
        float density=getResources().getDisplayMetrics().density;
        for(int i=0;i<nativeViews.size();i++){
            var view=nativeViews.get(i);
            if(view==provider)continue;
            if(view.getParent() instanceof ViewGroup parent)parent.removeView(view);
            int height=nativeHeights.get(i);
            if(inner/density>8){
                var size=new android.util.SizeF(inner/density-8,height);
                try {
                    view.updateAppWidgetSize(new android.os.Bundle(),List.of(size));
                } catch(IllegalArgumentException | SecurityException unavailable) {
                    continue;
                }
            }
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,Ui.dp(getContext(),height));
            p.setMargins(Ui.dp(getContext(),4),Ui.dp(getContext(),8),Ui.dp(getContext(),4),0);
            nativeWidgets.addView(view,p);
        }
    }

    public void reloadLayout(){
        WidgetLayout updated=prefs.widgetLayout();
        if (!updated.encode().equals(layout.encode())) {
            getContext().getSharedPreferences("dashboard", Context.MODE_PRIVATE)
                    .edit().putBoolean("enabled",false).apply();
        }
        layout=updated;
        updatePresetPill();
        renderWidgets();
    }

    private void updatePresetPill(){
        String name=getContext().getString(WidgetEditor.presetLabel(prefs.widgetPresets().active()));
        presetPill.setText(getContext().getString(R.string.widget_preset,name));
    }
    public void setTime(CharSequence time,CharSequence day){
        board.showTime(time,day);
        if(!android.text.TextUtils.equals(clock.getText(),time))clock.setText(time);
        if(!android.text.TextUtils.equals(date.getText(),day))date.setText(day);
    }
    public void setWeather(String value){weather.setText(value==null||value.isEmpty()?getContext().getString(R.string.widget_weather_unavailable):value);}
    private void renderWidgets(){
        boolean useBoard=getContext().getSharedPreferences("dashboard",Context.MODE_PRIVATE)
                .getBoolean("enabled",layout.encode().equals(WidgetLayout.defaults().encode()));
        int inset=useBoard?0:Ui.dp(getContext(),12);
        content.setPadding(inset,inset,inset,inset);
        int dp=(int)(Math.max(0,getWidth()-2*inset)/getResources().getDisplayMetrics().density);
        Ui.visible(footer,!useBoard);
        Ui.visible(nativeWidgets,!useBoard);
        Ui.visible(board,useBoard);
        Ui.visible(widgets,!useBoard);
        switchMode.setText(useBoard ? R.string.widget_view : R.string.drive_view);
        boolean changed=useBoard!=driveMode;
        if(changed) {
            driveMode=useBoard;
            chromeChanged.run();
            post(() -> {
                rebuildGrid(favoritesCard.getWidth());
                renderNativeWidgets();
            });
        }
        if(useBoard) {
            if(changed) {
                board.attach(favoritesCard);
                renderedWidgets=null;
            }
            resizeBoard();
            return;
        }
        setPadding(0,0,0,0);
        WidgetLayout.RenderPlan plan=layout.renderPlan(dp);
        if(plan.equals(renderedWidgets))return;
        for(View view:new View[]{clockCard,navigation,favoritesCard,weatherCard,music,voiceCard,connectionCard,phoneCard}){
            if(view.getParent() instanceof ViewGroup parent)parent.removeView(view);
        }
        widgets.removeAllViews();
        renderedWidgets=plan;
        int columns=plan.columns();
        LinearLayout row=null;int lastRow=-1,used=0;
        for(var cell:plan.cells()){
            if(cell.row()!=lastRow){
                if(row!=null&&used<columns)row.addView(new View(getContext()),new LinearLayout.LayoutParams(0,1,columns-used));
                row=new LinearLayout(getContext());
                LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=Ui.dp(getContext(),8);
                widgets.addView(row,rp);lastRow=cell.row();used=0;
            }
            View view=switch(cell.kind()){case CLOCK->clockCard;case NAVIGATION->navigation;case FAVORITES->favoritesCard;case WEATHER->weatherCard;case MUSIC->music;case VOICE->voiceCard;case CONNECTION->connectionCard;case PHONE->phoneCard;};
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-1,cell.span());p.setMargins(Ui.dp(getContext(),4),0,Ui.dp(getContext(),4),0);
            row.addView(view,p);used+=cell.span();
        }
        if(row!=null&&used<columns)row.addView(new View(getContext()),new LinearLayout.LayoutParams(0,1,columns-used));
    }

    private void rebuildGrid(int width) {
        int inner = width - favoritesCard.getPaddingLeft() - favoritesCard.getPaddingRight();
        List<FavoriteGridPlan.Entry> entries = new ArrayList<>(shown.size());
        for (AppEntry app : shown) entries.add(new FavoriteGridPlan.Entry(app.key, app.label));
        FavoriteGridPlan next = FavoriteGridPlan.measure(inner, Ui.dp(getContext(), driveMode ? 90 : 112), entries);
        if (next.equals(renderedGrid)) return;
        grid.removeAllViews();
        renderedGrid = next;
        if (next.entries().isEmpty()) return;
        grid.setColumnCount(next.columns());
        int cell = next.cellWidth();
        for (AppEntry app : shown) {
            AppTile tile = new AppTile(getContext(), icons, app, 44);
            tile.setOnClickListener(v -> open.accept(app));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            int gap = Ui.dp(getContext(), 3);
            params.setMargins(gap, gap, gap, gap);
            params.width = Math.max(1, cell - 2 * gap);
            params.height = LayoutParams.WRAP_CONTENT;
            grid.addView(tile, params);
        }
    }
}
