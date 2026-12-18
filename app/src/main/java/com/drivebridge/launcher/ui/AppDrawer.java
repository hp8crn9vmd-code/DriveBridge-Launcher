package com.drivebridge.launcher.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.drivebridge.launcher.R;
import com.drivebridge.launcher.apps.AppEntry;
import com.drivebridge.launcher.apps.IconCache;
import com.drivebridge.launcher.core.AppSearch;
import com.drivebridge.launcher.core.CatalogResizeGate;
import com.drivebridge.launcher.core.DashboardGeometry;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

/** Searchable grid of every app the host can open. Long-press adds or removes a favorite. */
public final class AppDrawer extends LinearLayout {
    private final EditText search;
    private final android.widget.ImageButton favoritesButton, clear;
    private boolean favoritesOnly;
    private final LinearLayout resizeControls;
    private final android.widget.SeekBar ratioSlider;
    public static final int PADDING_DP = 16;
    static final int DISCRETE_STEP = 50;
    static final long DISCRETE_SETTLE_MS = 600L;
    private final Runnable discreteCommit = this::commitDiscreteRatio;
    private final TextView ratioLabel;
    private final CatalogResizeGate resizeGate = new CatalogResizeGate();
    private java.util.function.IntConsumer resizeCommit = ignored -> {};
    private final GridView grid;
    private final TextView empty;
    private final IconCache icons;
    private final Adapter adapter = new Adapter();
    private List<AppEntry> all = List.of();
    private AppSearch.Catalog<AppEntry> searchIndex;
    private Predicate<AppEntry> isFavorite = app -> false;

    public AppDrawer(Context context, IconCache icons, Consumer<AppEntry> open, Consumer<AppEntry> toggleFavorite) {
        super(context);
        this.icons = icons;
        setOrientation(VERTICAL);
        // The drawer itself owns initial focus. The editor is entered only by a deliberate tap.
        setFocusableInTouchMode(true);
        setDescendantFocusability(FOCUS_BEFORE_DESCENDANTS);
        setBackground(new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Ui.palette().surfaceHigh(), Ui.palette().bg(), Ui.palette().surface()}));
        int pad = Ui.dp(context, PADDING_DP);
        setPadding(pad, pad, pad, 0);

        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(Ui.glass(context,24));
        bar.setPadding(Ui.dp(context, 16), 0, Ui.dp(context, 8), 0);
        ImageView glass = new ImageView(context);
        glass.setImageResource(R.drawable.ic_search);
        glass.setImageTintList(ColorStateList.valueOf(Ui.color(context, R.color.text_muted)));
        glass.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        bar.addView(glass, new LayoutParams(Ui.dp(context, 22), Ui.dp(context, 22)));
        resizeControls = new LinearLayout(context);
        resizeControls.setOrientation(VERTICAL);
        ratioLabel = Ui.text(context,"",14,false,R.color.text);
        ratioSlider = new android.widget.SeekBar(context);
        ratioSlider.setMax(500);
        // Keyboard and D-pad steps of 5 percentage points instead of 0.1.
        ratioSlider.setKeyProgressIncrement(DISCRETE_STEP);
        ratioSlider.setContentDescription(context.getString(R.string.catalog_ratio));
        resizeControls.addView(ratioLabel,new LayoutParams(-1,-2));
        resizeControls.addView(ratioSlider,new LayoutParams(-1,Ui.dp(context,48)));
        addView(resizeControls,new LayoutParams(-1,-2));
        Ui.visible(resizeControls,false);
        ratioSlider.setOnTouchListener((view,event) -> {
            int action = event.getActionMasked();
            if (action == android.view.MotionEvent.ACTION_CANCEL ||
                    action == android.view.MotionEvent.ACTION_POINTER_DOWN)
                cancelCatalogResize();
            return false;
        });
        ratioSlider.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
            @Override public void onProgressChanged(android.widget.SeekBar b,int progress,boolean user){
                ratioLabel.setText(context.getString(R.string.catalog_ratio_value,(progress+250)/10.0));
                // Accessibility actions and keys change progress without a touch gesture.
                // Commit their final value once input settles, through the same gate.
                if (user && !resizeGate.tracking()) {
                    removeCallbacks(discreteCommit);
                    postDelayed(discreteCommit, DISCRETE_SETTLE_MS);
                }
            }
            @Override public void onStartTrackingTouch(android.widget.SeekBar b){removeCallbacks(discreteCommit);resizeGate.start();}
            @Override public void onStopTrackingTouch(android.widget.SeekBar b){
                int next = resizeGate.finish(b.getProgress() + 250);
                if (next >= 0) resizeCommit.accept(next);
                else b.setProgress(resizeGate.baseline() - 250);
            }
        });
        search = new EditText(context);
        search.setHint(R.string.apps_search_hint);
        search.setHintTextColor(Ui.color(context, R.color.text_muted));
        search.setTextColor(Ui.color(context, R.color.text));
        search.setTextSize(17);
        search.setSingleLine();
        search.setShowSoftInputOnFocus(false);
        search.setOnClickListener(v -> {
            search.requestFocus();
            android.view.inputmethod.InputMethodManager ime = getContext().getSystemService(android.view.inputmethod.InputMethodManager.class);
            if (ime != null) ime.showSoftInput(search, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
        search.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            dismissSearchInput();
            return true;
        });
        search.setBackground(null);
        search.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH | EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        search.setPadding(Ui.dp(context, 12), Ui.dp(context, 12), 0, Ui.dp(context, 12));
        bar.addView(search, new LayoutParams(0, -2, 1));
        clear = Ui.iconButton(context, R.drawable.ic_close, R.string.apps_search_clear);
        clear.setOnClickListener(v -> search.setText(""));
        bar.addView(clear, new LayoutParams(Ui.dp(context, Ui.MIN_TOUCH_DP), Ui.dp(context, Ui.MIN_TOUCH_DP)));
        favoritesButton = Ui.iconButton(context, R.drawable.ic_favorite_filter, R.string.apps_only_favorites);
        favoritesButton.setBackground(Ui.dockControl(context));
        favoritesButton.setOnClickListener(v -> {
            favoritesOnly = !favoritesOnly;
            filter();
            gridToStart();
        });
        bar.addView(favoritesButton, new LayoutParams(Ui.dp(context, Ui.MIN_TOUCH_DP), Ui.dp(context, Ui.MIN_TOUCH_DP)));
        addView(bar, new LayoutParams(-1, -2));

        empty = Ui.text(context, context.getString(R.string.apps_empty), 15, false, R.color.text_muted);
        empty.setPadding(Ui.dp(context, 8), Ui.dp(context, 24), 0, 0);
        Ui.visible(empty, false);
        addView(empty);

        grid = new GridView(context);
        grid.setAdapter(adapter);
        grid.setVerticalSpacing(Ui.dp(context, 8));
        grid.setHorizontalSpacing(Ui.dp(context, 8));
        empty.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        grid.setClipToPadding(false);
        grid.setPadding(0, Ui.dp(context, 12), 0, Ui.dp(context, 12));
        grid.setSelector(new android.graphics.drawable.ColorDrawable(0));
        grid.setOnItemClickListener((parent, view, position, id) -> {
            dismissSearchInput();
            open.accept(adapter.getItem(position));
        });
        grid.setOnItemLongClickListener((parent, view, position, id) -> {
            toggleFavorite.accept(adapter.getItem(position));
            adapter.notifyDataSetChanged();
            return true;
        });
        addView(grid, new LayoutParams(-1, 0, 1));

        filter();
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) { filter(); grid.setSelection(0); }
        });
    }

    public void setCatalogResize(boolean active, boolean enabled, int ratio, java.util.function.IntConsumer commit) {
        removeCallbacks(discreteCommit);
        resizeCommit=commit;
        resizeGate.configure(active && enabled, ratio);
        ratioSlider.setProgress(resizeGate.baseline() - 250);
        ratioSlider.setEnabled(active && enabled);
        Ui.visible(resizeControls,active);
    }

    private void commitDiscreteRatio() {
        int next = resizeGate.discrete(ratioSlider.getProgress() + 250);
        if (next >= 0 && resizeCommit != null) resizeCommit.accept(next);
        else if (!resizeGate.tracking()) ratioSlider.setProgress(resizeGate.baseline() - 250);
    }

    public void cancelCatalogResize() {
        removeCallbacks(discreteCommit);
        resizeGate.cancel();
        ratioSlider.setProgress(resizeGate.baseline() - 250);
    }

    public void setApps(List<AppEntry> apps, Predicate<AppEntry> favorite) {
        if (!all.equals(apps)) {
            all = List.copyOf(apps);
            searchIndex = new AppSearch.Catalog<>(all, app -> app.label, app -> app.component.getPackageName());
        }
        isFavorite = favorite;
        filter();
    }

    /** Only hide the keyboard belonging to this editor, never another app's IME. */
    public void dismissSearchInput() {
        if (!search.hasFocus()) return;
        android.view.inputmethod.InputMethodManager ime = getContext().getSystemService(android.view.inputmethod.InputMethodManager.class);
        if (ime != null && search.getWindowToken() != null) ime.hideSoftInputFromWindow(search.getWindowToken(), 0);
        requestFocus();
        search.clearFocus();
    }

    /** Clears the query when the drawer is opened again without opening the keyboard. */
    private void gridToStart() { grid.setSelection(0); }

    public void reset() {
        favoritesOnly = false;
        dismissSearchInput();
        requestFocus();
        if (search.length() > 0) search.setText(""); else filter();
        grid.setSelection(0);
    }

    private void filter() {
        List<AppEntry> matches = searchIndex == null ? List.of() : searchIndex.search(search.getText().toString());
        if (favoritesOnly) matches = matches.stream().filter(isFavorite).collect(java.util.stream.Collectors.toList());
        boolean typing = search.length() != 0;
        Ui.visible(clear, typing);
        Ui.visible(favoritesButton, !typing);
        Ui.setActive(favoritesButton, favoritesOnly);
        String action = getContext().getString(favoritesOnly ? R.string.apps_everything : R.string.apps_only_favorites);
        favoritesButton.setContentDescription(action);
        favoritesButton.setTooltipText(action);
        search.setHint(favoritesOnly ? R.string.home_favorites : R.string.apps_search_hint);
        empty.setText(favoritesOnly && !typing ? R.string.apps_no_favorites : R.string.apps_empty);
        adapter.items = matches;
        adapter.notifyDataSetChanged();
        Ui.visible(empty, matches.isEmpty() && !all.isEmpty());
    }

    private int measuredColumns;

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        // Establish cell widths before GridView measures and recycles the first row.
        int inner = Math.max(0, MeasureSpec.getSize(widthSpec) - getPaddingLeft() - getPaddingRight());
        int columns = DashboardGeometry.columns(inner, Ui.dp(getContext(), 114), 8);
        if (columns != measuredColumns) {
            measuredColumns = columns;
            grid.setNumColumns(columns);
        }
        super.onMeasure(widthSpec, heightSpec);
    }

    private final class Adapter extends BaseAdapter {
        List<AppEntry> items = List.of();
        @Override public int getCount() { return items.size(); }
        @Override public AppEntry getItem(int position) { return items.get(position); }
        @Override public long getItemId(int position) { return position; }

        @Override public View getView(int position, View convertView, ViewGroup parent) {
            AppEntry app = getItem(position);
            AppTile tile = convertView instanceof AppTile ? (AppTile) convertView : new AppTile(getContext(), icons, app, 50);
            if (tile.entry != app) tile.bind(app);
            tile.setFavorite(isFavorite.test(app));
            tile.setFocusable(false);
            if (convertView != null) tile.forceLayout();
            return tile;
        }
    }
}
