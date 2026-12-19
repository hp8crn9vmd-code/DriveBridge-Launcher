package com.drivebridge.launcher.host;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.drivebridge.launcher.core.MediaPlayback;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Uses the existing authorized profile session. No listener, player token or additional permission. */
public final class PlaybackLink implements MediaPlayback.Port<Bitmap>, MediaPlayback.Alarm {
    private final Handler timer = new Handler(Looper.getMainLooper());
    private final HostLink host;

    private PlaybackLink(HostLink host) { this.host = host; }

    public static MediaPlayback<Bitmap> create(HostLink host, Consumer<MediaPlayback.Frame<Bitmap>> render,
                                                Consumer<MediaPlayback.Notice> notice) {
        PlaybackLink link = new PlaybackLink(host);
        return new MediaPlayback<>(link, link, render, notice);
    }

    @Override public void read(BooleanSupplier current, Consumer<MediaPlayback.Track<Bitmap>> reply) {
        host.nowPlaying(current, item -> reply.accept(item == null ? null : new MediaPlayback.Track<>(
                item.getTitle(), item.getArtist(), item.isPlaying(), item.getArtwork())));
    }

    @Override public void command(int code, BooleanSupplier current, Consumer<Boolean> reply) {
        host.media(code, current, reply);
    }

    @Override public long now() { return SystemClock.elapsedRealtime(); }
    @Override public void replace(long delayMs, Runnable action) {
        cancel();
        timer.postDelayed(action, delayMs);
    }
    @Override public void cancel() { timer.removeCallbacksAndMessages(null); }
}
