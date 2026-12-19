package com.drivebridge.launcher.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.core.NavigationPlan;

/** No stored address is visible until its own shortcut is selected. */
public final class PlacesDialog {
    private AlertDialog active;

    public void close() {
        if(active!=null)active.dismiss();
        active=null;
    }

    private void open(AlertDialog dialog) {
        close();
        active=dialog;
        dialog.setOnDismissListener(d->{if(active==d)active=null;});
        dialog.getWindow().setBackgroundDrawable(Ui.glass(dialog.getContext(),18));
        dialog.show();
    }

    private LinearLayout body(Context context,AlertDialog.Builder builder,String title) {
        ScrollView scroll=new ScrollView(context);
        LinearLayout body=new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad=Ui.dp(context,16);
        body.setPadding(pad,pad,pad,0);
        TextView header=Ui.text(context,title,17,true,R.color.accent);
        header.setAccessibilityHeading(true);
        body.addView(header);
        scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        builder.setView(scroll).setNegativeButton(R.string.action_cancel,null);
        return body;
    }

    public void menu(Context context,Runnable home,Runnable work,Runnable charging) {
        var builder=new AlertDialog.Builder(context);
        var body=body(context,builder,context.getString(R.string.places_title));
        int[] labels={R.string.places_home,R.string.places_work,R.string.places_ev};
        int[] icons={R.drawable.ic_board_home,R.drawable.ic_board_work,R.drawable.ic_board_charging};
        Runnable[] actions={home,work,charging};
        var dialog=builder.create();
        for(int i=0;i<labels.length;i++) {
            var row=Ui.pill(context,context.getString(labels[i]));
            row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
            row.setCompoundDrawablesRelativeWithIntrinsicBounds(icons[i],0,0,0);
            row.setCompoundDrawableTintList(ColorStateList.valueOf(Ui.color(context,R.color.accent)));
            row.setCompoundDrawablePadding(Ui.dp(context,12));
            var params=new LinearLayout.LayoutParams(-1,-2);
            params.topMargin=Ui.dp(context,6);
            Runnable action=actions[i];
            row.setOnClickListener(v->{
                if(active!=dialog)return;
                close();
                action.run();
            });
            body.addView(row,params);
        }
        open(dialog);
    }

    public void review(Context context,NavigationPlan plan,Runnable confirm) {
        var builder=new AlertDialog.Builder(context);
        var body=body(context,builder,plan.prompt());
        TextView address=Ui.text(context,plan.query(),19,true,R.color.text);
        address.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        address.setSaveEnabled(false);
        address.setPadding(0,Ui.dp(context,10),0,Ui.dp(context,8));
        body.addView(address,new LinearLayout.LayoutParams(-1,-2));
        open(builder.setPositiveButton(plan.button(),(d,w)->{if(active==d)confirm.run();}).create());
    }
}
