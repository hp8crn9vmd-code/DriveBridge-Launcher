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
    private final LinearLayout voiceCard;
    private final TextView voiceLabel;
    private final ImageView voiceIcon;
    private final LinearLayout connectionCard;
    private final TextView connectionStatus;
    private final com.drivebridge.launcher.settings.Prefs prefs;
    private WidgetLayout layout;
    private final ImageView navigationIcon;
    private final TextView navigationLabel, favoritesEmpty;
    private final GridLayout grid;
    private final IconCache icons;
    private final Consumer<AppEntry> open;
    private List<AppEntry> shown = List.of();
    private FavoriteGridPlan renderedGrid;
    private WidgetLayout.RenderPlan renderedWidgets;

    public HomePage(Context context, IconCache icons, Runnable onNavigation, Consumer<AppEntry> open, java.util.function.IntConsumer mediaCommand, Runnable onVoice) {
        super(context);
        this.icons = icons;
        this.open = open;
        prefs=new com.drivebridge.launcher.settings.Prefs(context);
        layout=prefs.widgetLayout();
        setFillViewport(true);
        setBackgroundColor(Ui.color(context, R.color.bg));
        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(context, 20);
        content.setPadding(pad, pad, pad, pad);
        addView(content, new LayoutParams(-1, -2));

        TextView edit=Ui.pill(context,context.getString(R.string.widget_edit));
        edit.setOnClickListener(v->{
            int inner=Math.max(0,getWidth()-content.getPaddingLeft()-content.getPaddingRight());
            int dp=(int)(inner/getResources().getDisplayMetrics().density);
            WidgetEditor.open(context,layout,dp,prefs::setWidgetLayout);
        });
        content.addView(edit,new LinearLayout.LayoutParams(-2,-2));
        widgets=new LinearLayout(context);widgets.setOrientation(LinearLayout.VERTICAL);
        content.addView(widgets,new LinearLayout.LayoutParams(-1,-2));

        navigation = new LinearLayout(context);
        navigation.setGravity(Gravity.CENTER_VERTICAL);
        navigation.setBackground(Ui.pressable(context, Ui.color(context, R.color.surface_high), Ui.dp(context, 20)));
        int np = Ui.dp(context, 18);
        navigation.setPadding(np, np, np, np);
        navigation.setOnClickListener(v -> onNavigation.run());
        navigationIcon = new ImageView(context);
        int iconSize = Ui.dp(context, 48);
        navigation.addView(navigationIcon, new LinearLayout.LayoutParams(iconSize, iconSize));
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
        clock=Ui.text(context,"",36,false,R.color.text);clock.setSingleLine();clockCard.addView(clock);
        date=Ui.text(context,"",14,false,R.color.text_muted);clockCard.addView(date);
        weatherCard=card(context);
        weatherCard.addView(Ui.text(context,context.getString(R.string.widget_weather),14,true,R.color.text));
        weather=Ui.text(context,context.getString(R.string.widget_weather_unavailable),16,false,R.color.text_muted);weatherCard.addView(weather);
        music = new MusicWidget(context, mediaCommand);
        voiceCard=card(context);
        voiceCard.setBackground(Ui.glassPressable(context,18));
        voiceCard.setOnClickListener(v -> onVoice.run());
        voiceCard.setFocusable(true);
        voiceCard.addView(Ui.text(context,context.getString(R.string.widget_voice),14,true,R.color.accent));
        LinearLayout voiceRow=new LinearLayout(context);
        voiceRow.setGravity(Gravity.CENTER_VERTICAL);
        voiceIcon=new ImageView(context);
        int voiceSize=Ui.dp(context,40);
        voiceRow.addView(voiceIcon,new LinearLayout.LayoutParams(voiceSize,voiceSize));
        voiceLabel=Ui.text(context,context.getString(R.string.widget_voice_unset),16,false,R.color.text);
        voiceLabel.setMaxLines(3);
        voiceLabel.setPadding(Ui.dp(context,12),0,0,0);
        voiceRow.addView(voiceLabel,new LinearLayout.LayoutParams(0,-2,1));
        voiceCard.addView(voiceRow,new LinearLayout.LayoutParams(-1,-2));
        setVoiceApp(null);
        connectionCard=card(context);
        connectionCard.addView(Ui.text(context,context.getString(R.string.widget_connection),14,true,R.color.accent));
        connectionStatus=Ui.text(context,context.getString(R.string.connection_inactive),16,false,R.color.text);
        connectionStatus.setMaxLines(4);
        connectionCard.addView(connectionStatus);
        TextView scope=Ui.text(context,context.getString(R.string.connection_scope),12,false,R.color.text_muted);
        connectionCard.addView(scope);
        favoritesCard=card(context);

        TextView favoritesTitle = Ui.text(context, context.getString(R.string.home_favorites), 12, true, R.color.text_muted);
        favoritesTitle.setLetterSpacing(0.08f);
        favoritesTitle.setPadding(Ui.dp(context, 4), Ui.dp(context, 24), 0, Ui.dp(context, 10));
        favoritesCard.addView(favoritesTitle);
        favoritesEmpty = Ui.text(context, context.getString(R.string.home_favorites_empty), 15, false, R.color.text_muted);
        favoritesEmpty.setPadding(Ui.dp(context, 4), 0, 0, 0);
        favoritesCard.addView(favoritesEmpty);
        grid = new GridLayout(context);
        favoritesCard.addView(grid,new LinearLayout.LayoutParams(-1,-2));
        favoritesCard.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->{if(r-l!=or-ol)post(()->rebuildGrid(favoritesCard.getWidth()));});
        renderWidgets();
    }

    public void setNavigation(AppEntry app) {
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
        if(!connectionStatus.getText().toString().equals(getContext().getString(label)))connectionStatus.setText(label);
    }

    public void setVoiceApp(AppEntry app) {
        if (app == null) {
            voiceIcon.setTag(null);
            voiceIcon.setImageResource(R.drawable.ic_apps);
            voiceIcon.setImageTintList(android.content.res.ColorStateList.valueOf(Ui.color(getContext(), R.color.text_muted)));
            voiceLabel.setText(R.string.widget_voice_unset);
        } else {
            voiceIcon.setImageTintList(null);
            icons.into(voiceIcon,app.component);
            voiceLabel.setText(getContext().getString(R.string.widget_voice_open,app.label));
        }
    }

    public void setFavorites(List<AppEntry> apps) {
        shown = List.copyOf(apps);
        Ui.visible(favoritesEmpty, apps.isEmpty());
        rebuildGrid(favoritesCard.getWidth());
    }

    @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w != oldw) post(this::renderWidgets);
    }

    private LinearLayout card(Context context){
        LinearLayout view=new LinearLayout(context);view.setOrientation(LinearLayout.VERTICAL);
        view.setBackground(Ui.glass(context,18));int pad=Ui.dp(context,16);view.setPadding(pad,pad,pad,pad);
        return view;
    }
    public boolean musicEnabled() { return layout.widgets().stream().anyMatch(w -> w.kind()==WidgetLayout.Kind.MUSIC && w.visible()); }
    public void clearMusic(boolean allowed) { music.clear(allowed); }
    public void setMusic(com.headswap.desk.component.api.ProfileNowPlaying track) { music.showTrack(track); }
    public void reloadLayout(){layout=prefs.widgetLayout();renderWidgets();}
    public void setTime(CharSequence time,CharSequence day){clock.setText(time);date.setText(day);}
    public void setWeather(String value){weather.setText(value==null||value.isEmpty()?getContext().getString(R.string.widget_weather_unavailable):value);}
    private void renderWidgets(){
        int inner=Math.max(0,getWidth()-content.getPaddingLeft()-content.getPaddingRight());
        int dp=(int)(inner/getResources().getDisplayMetrics().density);
        WidgetLayout.RenderPlan plan=layout.renderPlan(dp);
        if(plan.equals(renderedWidgets))return;
        for(View view:new View[]{clockCard,navigation,favoritesCard,weatherCard,music,voiceCard,connectionCard}){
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
            View view=switch(cell.kind()){case CLOCK->clockCard;case NAVIGATION->navigation;case FAVORITES->favoritesCard;case WEATHER->weatherCard;case MUSIC->music;case VOICE->voiceCard;case CONNECTION->connectionCard;};
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,cell.span());p.setMargins(Ui.dp(getContext(),4),0,Ui.dp(getContext(),4),0);
            row.addView(view,p);used+=cell.span();
        }
        if(row!=null&&used<columns)row.addView(new View(getContext()),new LinearLayout.LayoutParams(0,1,columns-used));
    }

    private void rebuildGrid(int width) {
        int inner = width - favoritesCard.getPaddingLeft() - favoritesCard.getPaddingRight();
        List<FavoriteGridPlan.Entry> entries = new ArrayList<>(shown.size());
        for (AppEntry app : shown) entries.add(new FavoriteGridPlan.Entry(app.key, app.label));
        FavoriteGridPlan next = FavoriteGridPlan.measure(inner, Ui.dp(getContext(), 112), entries);
        if (next.equals(renderedGrid)) return;
        grid.removeAllViews();
        renderedGrid = next;
        if (next.entries().isEmpty()) return;
        grid.setColumnCount(next.columns());
        int cell = next.cellWidth();
        for (AppEntry app : shown) {
            AppTile tile = new AppTile(getContext(), icons, app, 56);
            tile.setOnClickListener(v -> open.accept(app));
            GridLayout.LayoutParams params = new GridLayout.LayoutParams();
            params.width = cell;
            params.height = LayoutParams.WRAP_CONTENT;
            grid.addView(tile, params);
        }
    }
}
