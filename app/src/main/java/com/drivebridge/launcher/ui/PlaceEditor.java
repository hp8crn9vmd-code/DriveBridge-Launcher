package com.drivebridge.launcher.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.core.NavigationPlan;
import com.drivebridge.launcher.settings.Prefs;

/** Address input is confined to phone settings. No draft is saved on rotation. */
final class PlaceEditor {
    private PlaceEditor() {}

    static void addTo(LinearLayout parent,Prefs prefs,Runnable refresh) {
        Context c=parent.getContext();
        parent.addView(Ui.text(c,c.getString(R.string.places_private),14,false,R.color.text_muted));
        for(var place:NavigationPlan.Place.values()) {
            int title=prefs.place(place)==null?R.string.places_add:R.string.places_edit;
            TextView row=Ui.pill(c,c.getString(title,place.title));
            row.setOnClickListener(v->edit(c,prefs,place,refresh));
            var params=new LinearLayout.LayoutParams(-1,-2);
            params.topMargin=Ui.dp(c,8);
            parent.addView(row,params);
        }
    }

    private static void edit(Context c,Prefs prefs,NavigationPlan.Place place,Runnable refresh) {
        var builder=new AlertDialog.Builder(c);
        var input=new EditText(builder.getContext());
        input.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        input.setHint(R.string.places_address);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                |android.text.InputType.TYPE_TEXT_VARIATION_POSTAL_ADDRESS
                |android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSingleLine();
        input.setSaveEnabled(false);
        input.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        input.setImeOptions(EditorInfo.IME_ACTION_DONE|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        String before=prefs.place(place);
        if(before!=null) {
            input.setText(before);
            input.setSelection(input.length());
            builder.setNeutralButton(R.string.places_clear,(d,w)->{
                prefs.setPlace(place,null);
                refresh.run();
            });
        }
        var wrap=new LinearLayout(builder.getContext());
        int pad=Ui.dp(c,20);
        wrap.setPadding(pad,0,pad,0);
        wrap.addView(input,new LinearLayout.LayoutParams(-1,-2));
        AlertDialog dialog=builder.setTitle(c.getString(before==null?R.string.places_add:R.string.places_edit,place.title))
                .setView(wrap).setNegativeButton(R.string.action_cancel,null)
                .setPositiveButton(R.string.places_save,null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            String address=input.getText().toString();
            if(!NavigationPlan.valid(address)) {
                input.setError(c.getString(R.string.places_invalid));
                return;
            }
            prefs.setPlace(place,address);
            dialog.dismiss();
            refresh.run();
        }));
        dialog.show();
    }
}
