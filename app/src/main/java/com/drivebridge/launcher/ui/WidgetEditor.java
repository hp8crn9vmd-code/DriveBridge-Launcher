package com.drivebridge.launcher.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.core.WidgetLayout;
import java.util.function.Consumer;

/** Explicit edit transaction. Cancel discards draft; Save writes once. */
public final class WidgetEditor {
    private WidgetLayout draft;
    private final Context context;
    private final LinearLayout rows;
    private WidgetEditor(Context context,WidgetLayout current){
        this.context=context;draft=current;
        rows=new LinearLayout(context);rows.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(context,16);rows.setPadding(pad,pad,pad,pad);
        render();
    }
    public static void open(Context context,WidgetLayout current,Consumer<WidgetLayout> save){
        var editor=new WidgetEditor(context,current);
        ScrollView scroll=new ScrollView(context);scroll.addView(editor.rows);
        AlertDialog dialog=new AlertDialog.Builder(context).setTitle(R.string.widget_edit)
            .setView(scroll).setNegativeButton(android.R.string.cancel,null)
            .setNeutralButton(R.string.widget_reset,null)
            .setPositiveButton(R.string.widget_save,(d,which)->save.accept(editor.draft)).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v->{
            editor.draft=WidgetLayout.defaults();editor.render();
        }));
        dialog.show();
    }
    private void render(){
        rows.removeAllViews();
        int index=0;
        for(var widget:draft.widgets()){
            LinearLayout card=new LinearLayout(context);card.setOrientation(LinearLayout.VERTICAL);
            int pad=Ui.dp(context,8);card.setPadding(pad,pad,pad,pad);
            card.setBackground(Ui.glass(context,12));
            CheckBox visible=new CheckBox(context);visible.setText(label(widget.kind()));visible.setChecked(widget.visible());
            visible.setEnabled(!widget.visible()||draft.widgets().stream().filter(WidgetLayout.Widget::visible).count()>1);
            visible.setOnCheckedChangeListener((button,on)->{draft=draft.change(widget.kind(),on,widget.wide());render();});
            card.addView(visible);
            LinearLayout tools=new LinearLayout(context);
            Button up=new Button(context);up.setText(R.string.widget_up);up.setEnabled(index>0);
            up.setOnClickListener(v->{draft=draft.move(widget.kind(),-1);render();});
            Button down=new Button(context);down.setText(R.string.widget_down);down.setEnabled(index<draft.widgets().size()-1);
            down.setOnClickListener(v->{draft=draft.move(widget.kind(),1);render();});
            Button size=new Button(context);size.setText(widget.wide()?R.string.widget_wide:R.string.widget_compact);
            size.setOnClickListener(v->{draft=draft.change(widget.kind(),widget.visible(),!widget.wide());render();});
            for(Button b:new Button[]{up,down,size})tools.addView(b,new LinearLayout.LayoutParams(0,-2,1));
            card.addView(tools);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.bottomMargin=pad;rows.addView(card,p);
            index++;
        }
    }
    public static int label(WidgetLayout.Kind kind){
        return switch(kind){case CLOCK->R.string.widget_clock;case NAVIGATION->R.string.home_navigation;
            case FAVORITES->R.string.home_favorites;case WEATHER->R.string.widget_weather;};
    }
}
