package com.drivebridge.launcher.ui;

import android.graphics.Bitmap;
import android.widget.ImageButton;
import android.widget.ImageView;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.core.MediaPlayback;
import com.headswap.desk.component.api.ProfileContract;
import java.util.function.IntConsumer;

/** Same transport state on every surface. The compact card shares its skip button. */
final class PlaybackButtons {
    private final ImageButton previous, toggle, next;
    private boolean showPrevious, holdPrevious;

    PlaybackButtons(ImageButton previous, ImageButton toggle, ImageButton next, IntConsumer command) {
        this.previous = previous;
        this.toggle = toggle;
        this.next = next;
        if (previous != null) previous.setOnClickListener(v -> command.accept(ProfileContract.MEDIA_PREVIOUS));
        toggle.setOnClickListener(v -> command.accept(ProfileContract.MEDIA_PLAY_PAUSE));
        next.setOnClickListener(v -> command.accept(showPrevious
                ? ProfileContract.MEDIA_PREVIOUS : ProfileContract.MEDIA_NEXT));
        if (previous == null) next.setOnLongClickListener(v -> {
            if (!holdPrevious) return false;
            command.accept(ProfileContract.MEDIA_PREVIOUS);
            return true;
        });
    }

    void show(MediaPlayback.Frame<Bitmap> frame) {
        boolean playing = frame.track() != null && frame.track().playing();
        boolean compact = previous == null;
        showPrevious = compact && !frame.next() && frame.previous();
        holdPrevious = compact && frame.next() && frame.previous();
        if (!compact) button(previous, frame.previous(), frame.busy(), R.drawable.ic_previous, R.string.music_previous);
        button(toggle, frame.toggle(), frame.busy(), playing ? R.drawable.ic_pause : R.drawable.ic_play,
                playing ? R.string.media_pause_action : R.string.media_play_action);
        if (compact) next.setLongClickable(holdPrevious);
        button(next, frame.next() || showPrevious, frame.busy(),
                showPrevious ? R.drawable.ic_previous : compact ? R.drawable.ic_board_next : R.drawable.ic_next,
                showPrevious ? R.string.music_previous : holdPrevious ? R.string.media_next_previous : R.string.music_next);
    }

    private static void button(ImageButton button, boolean visible, boolean busy, int icon, int label) {
        Ui.visible(button, visible);
        button.setEnabled(visible && !busy);
        button.setAlpha(busy ? .48f : 1f);
        String description = button.getContext().getString(label);
        if (!android.text.TextUtils.equals(description, button.getContentDescription())) {
            button.setImageResource(icon);
            button.setContentDescription(description);
            button.setTooltipText(description);
        }
    }

    static void cover(ImageView view, Bitmap art, int fallback) {
        view.setImageTintList(null);
        if (art != null && !art.isRecycled()) {
            view.setScaleType(ImageView.ScaleType.CENTER_CROP);
            view.setImageBitmap(art);
        } else {
            view.setScaleType(fallback == R.drawable.ic_board_cover
                    ? ImageView.ScaleType.FIT_XY : ImageView.ScaleType.CENTER_INSIDE);
            view.setImageResource(fallback);
        }
    }

    static int status(MediaPlayback.Surface surface) {
        return switch (surface) {
            case NO_ACCESS -> R.string.music_no_access;
            case SHORTCUT -> R.string.media_edge;
            case PLAYER -> R.string.music_nothing;
            case HIDDEN -> R.string.widget_music_disconnected;
        };
    }
}
