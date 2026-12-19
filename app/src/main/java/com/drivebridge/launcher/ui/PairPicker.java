package com.drivebridge.launcher.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.inputmethod.EditorInfo;
import android.widget.ArrayAdapter;
import android.widget.EditText;

import com.drivebridge.launcher.R;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.core.AppSearch;

import java.util.List;
import java.util.function.Consumer;

/** A search field above a scrollable list. Typing never launches an app. */
public final class PairPicker {
    private PairPicker() {}

    public static void show(Activity owner, String title, List<AppEntry> choices,
                            Runnable changeFirst, Consumer<AppEntry> select) {
        show(owner, title, choices, changeFirst, select, () -> {});
    }

    public static void show(Activity owner, String title, List<AppEntry> choices,
                            Runnable changeFirst, Consumer<AppEntry> select, Runnable cancel) {
        AppSearch.Catalog<AppEntry> index = new AppSearch.Catalog<>(choices,
                app -> app.label, app -> app.component.getPackageName());
        AlertDialog.Builder builder = new AlertDialog.Builder(owner);
        android.content.Context context = builder.getContext();
        ArrayAdapter<AppEntry> adapter = new ArrayAdapter<>(context,
                android.R.layout.simple_list_item_1, new java.util.ArrayList<>(choices));
        EditText search = new EditText(context);
        search.setHint(R.string.apps_search_hint);
        search.setSingleLine();
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_DONE | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setMinimumHeight(Ui.dp(context, Ui.MIN_TOUCH_DP));
        android.widget.LinearLayout header = new android.widget.LinearLayout(context);
        header.setOrientation(android.widget.LinearLayout.VERTICAL);
        int inset = Ui.dp(context, 16);
        header.setPadding(inset, inset, inset, 0);
        header.setFocusableInTouchMode(true);
        android.widget.TextView heading = new android.widget.TextView(context);
        heading.setText(title);
        heading.setTextSize(18);
        heading.setAccessibilityHeading(true);
        heading.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        header.addView(heading);
        header.addView(search);
        header.requestFocus();
        builder.setCustomTitle(header)
                .setAdapter(adapter, (dialog, position) -> {
                    if (position >= 0 && position < adapter.getCount()) select.accept(adapter.getItem(position));
                }).setNegativeButton(R.string.action_cancel, (d, which) -> d.cancel())
                .setOnCancelListener(d -> cancel.run());
        if (changeFirst != null)
            builder.setNeutralButton(R.string.split_change_first, (dialog, which) -> changeFirst.run());
        AlertDialog dialog = builder.create();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                List<AppEntry> results = index.search(s.toString());
                adapter.setNotifyOnChange(false);
                adapter.clear();
                adapter.addAll(results);
                adapter.notifyDataSetChanged();
                heading.setText(results.isEmpty() ? owner.getString(R.string.apps_empty) : title);
                dialog.getListView().setSelection(0);
            }
        });
        dialog.show();
    }
}
