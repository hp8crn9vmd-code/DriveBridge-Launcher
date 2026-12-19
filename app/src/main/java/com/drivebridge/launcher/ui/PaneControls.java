package com.drivebridge.launcher.ui;

import android.app.Activity;
import android.app.AlertDialog;

import com.drivebridge.launcher.R;
import com.drivebridge.launcher.core.PaneTransition.Action;
import com.drivebridge.launcher.core.SplitSelection;

import java.util.function.Consumer;
import java.util.function.IntConsumer;

/** Shown on the exposed launcher surface. Moving apps between panes can reopen them. */
public final class PaneControls {
    private AlertDialog active;

    public void close() {
        if (active != null) active.dismiss();
        active = null;
    }

    private void show(AlertDialog.Builder builder, Runnable cancel) {
        close();
        AlertDialog dialog = builder.setNegativeButton(R.string.action_cancel, (d, which) -> d.cancel())
                .setOnCancelListener(d -> cancel.run()).create();
        dialog.setOnDismissListener(d -> { if (active == dialog) active = null; });
        active = dialog;
        dialog.show();
    }

    public void open(Activity owner, String first, String second, int ratio, IntConsumer resize,
                     Consumer<Action> change, Runnable cancel) {
        String[] rows = {
            owner.getString(R.string.split_change_size),
            owner.getString(R.string.pane_swap),
            owner.getString(R.string.pane_expand, first),
            owner.getString(R.string.pane_expand, second)
        };
        show(new AlertDialog.Builder(owner)
                .setTitle(owner.getString(R.string.split_pair_label, first, second, SplitSelection.label(ratio)))
                .setItems(rows, (dialog, index) -> {
                    if (index == 0) {
                        sizes(owner, rows[0], ratio, resize, cancel);
                        return;
                    }
                    Action action = switch (index) {
                        case 1 -> Action.SWAP;
                        case 2 -> Action.EXPAND_FIRST;
                        default -> Action.EXPAND_SECOND;
                    };
                    int warning = switch (action) {
                        case SWAP -> R.string.pane_swap_review;
                        case EXPAND_FIRST -> R.string.pane_first_review;
                        case EXPAND_SECOND -> R.string.pane_second_review;
                        default -> throw new IllegalStateException();
                    };
                    show(new AlertDialog.Builder(owner).setTitle(rows[index]).setMessage(warning)
                            .setPositiveButton(index == 1 ? R.string.pane_reopen : R.string.pane_expand_action,
                                    (d, which) -> change.accept(action)), cancel);
                }), cancel);
    }

    public void sizes(Activity owner, String title, int previous, IntConsumer chosen, Runnable cancel) {
        var ratios = SplitSelection.choices(previous);
        String[] labels = ratios.stream().map(SplitSelection::label).toArray(String[]::new);
        int[] choice = {ratios.indexOf(previous)};
        show(new AlertDialog.Builder(owner).setTitle(title)
                .setSingleChoiceItems(labels, choice[0], (dialog, index) -> choice[0] = index)
                .setPositiveButton(R.string.action_ok, (dialog, which) -> chosen.accept(ratios.get(choice[0]))),
                cancel);
    }
}
