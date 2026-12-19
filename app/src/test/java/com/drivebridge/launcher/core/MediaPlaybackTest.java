package com.drivebridge.launcher.core;

import com.drivebridge.launcher.core.MediaPlayback.*;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import static com.drivebridge.launcher.core.MediaPlayback.Surface.*;
import static com.headswap.desk.component.api.ProfileContract.*;
import static org.junit.Assert.*;

public class MediaPlaybackTest {
    private static final Track<String> SONG = new Track<>("Track", "Artist", true, "cover");
    private static final Track<String> PAUSED = new Track<>("Track", "Artist", false, "cover");
    private static final Track<String> OTHER = new Track<>("Other", "", true, null);

    private static final class Rig implements MediaPlayback.Alarm, MediaPlayback.Port<String> {
        final List<Long> reads = new ArrayList<>();
        final List<Integer> commands = new ArrayList<>();
        final List<Notice> notices = new ArrayList<>();
        int renders;
        final MediaPlayback<String> player = new MediaPlayback<>(this, this, frame -> {
            view = frame;
            renders++;
        }, notices::add);
        Frame<String> view;
        BooleanSupplier canRead, canSend;
        Consumer<Track<String>> snapshot;
        Consumer<Boolean> result;
        long time, due;
        Runnable event;

        @Override public long now() { return time; }
        @Override public void replace(long delay, Runnable next) {
            assertTrue(delay >= 0);
            due = time + delay;
            event = next;
        }
        @Override public void cancel() { event = null; }
        @Override public void read(BooleanSupplier current, Consumer<Track<String>> reply) {
            assertTrue(current.getAsBoolean());
            if (!reads.isEmpty()) assertTrue(time - reads.get(reads.size() - 1) >= 750);
            reads.add(time);
            canRead = current;
            snapshot = reply;
        }
        @Override public void command(int code, BooleanSupplier current, Consumer<Boolean> reply) {
            assertTrue(current.getAsBoolean());
            commands.add(code);
            canSend = current;
            result = reply;
        }
        void tick() {
            assertNotNull(event);
            assertTrue(due >= time);
            time = due;
            Runnable next = event;
            event = null;
            next.run();
        }
        void start(Track<String> track) {
            player.show(PLAYER);
            snapshot.accept(track);
        }
        void voice(Request action) { player.voice(action, () -> true); }
    }

    @Test public void narrowDashboardReportsItsCardWithoutResizingAnApp() {
        for (int width : new int[]{710, 900, 1280, 1920}) {
            int height = width == 710 ? 319 : width == 900 ? 1400 : 720;
            for (boolean preference : new boolean[]{false, true}) {
                var layout = AdaptiveWorkspace.measure(width, height, 1, preference);
                assertTrue(MediaPlayback.reportMusic(layout.music(), true, false, false));
                assertEquals(layout.music(), MediaPlayback.reportMusic(layout.music(), true, true, false));
                assertEquals(layout.music(), MediaPlayback.reportMusic(layout.music(), false, false, false));
                assertFalse(MediaPlayback.reportMusic(layout.music(), true, false, true));
            }
        }
    }

    @Test public void onlyVisibleAuthorizedLegacySurfacesCanReadOrCommand() {
        for (int bits = 0; bits < 64; bits++) {
            boolean foreground = (bits & 1) != 0, allowed = (bits & 2) != 0, edge = (bits & 4) != 0;
            boolean split = (bits & 8) != 0, side = (bits & 16) != 0, home = (bits & 32) != 0;
            Surface surface = MediaPlayback.surface(foreground, allowed, edge, split, side, home);
            var r = new Rig();
            r.player.show(surface);
            boolean accessible = foreground && allowed && !edge && !split && (side || home);
            assertEquals(accessible, surface == PLAYER);
            assertEquals(accessible ? 1 : 0, r.reads.size());
            if (!accessible) {
                r.voice(Request.NEXT);
                assertTrue(r.commands.isEmpty());
                assertNull(r.event);
                assertEquals(List.of(Notice.UNAVAILABLE), r.notices);
            }
        }
    }

    @Test public void acceptedToggleWaitsForObservedStateAndRespectsHostReadGap() {
        var r = new Rig();
        r.start(SONG);
        r.player.tap(MEDIA_PLAY_PAUSE);
        assertTrue(r.view.busy());
        r.result.accept(true);
        assertTrue(r.view.track().playing());
        assertTrue(r.view.busy());
        r.tick();
        assertEquals(List.of(0L, 800L), r.reads);
        r.snapshot.accept(PAUSED);
        assertFalse(r.view.track().playing());
        assertFalse(r.view.busy());
        assertEquals(List.of(MEDIA_PLAY_PAUSE), r.commands);
    }

    @Test public void repeatedTouchAndVoiceDuringTransportDoNotQueueOrReplay() {
        var r = new Rig();
        r.start(SONG);
        r.player.tap(MEDIA_NEXT);
        for (int i = 0; i < 100; i++) {
            r.player.tap(MEDIA_NEXT);
            r.voice(Request.PREVIOUS);
        }
        r.result.accept(true);
        r.player.tap(MEDIA_PLAY_PAUSE);
        r.tick();
        r.snapshot.accept(OTHER);
        assertEquals(List.of(MEDIA_NEXT), r.commands);
        assertNull(r.view.track().artwork());
        assertEquals("", r.view.track().artist());
        assertFalse(r.player.busy());
    }

    @Test public void explicitPlayAndPauseNeverInvertTheMatchingState() {
        for (Track<String> initial : List.of(SONG, PAUSED)) {
            var r = new Rig();
            r.start(initial);
            r.voice(initial.playing() ? Request.PLAY : Request.PAUSE);
            assertTrue(r.commands.isEmpty());
            r.tick();
            r.snapshot.accept(initial);
            assertTrue(r.commands.isEmpty());
            assertFalse(r.player.busy());
            r.voice(initial.playing() ? Request.PAUSE : Request.PLAY);
            r.tick();
            r.snapshot.accept(initial);
            assertEquals(List.of(MEDIA_PLAY_PAUSE), r.commands);
        }
    }

    @Test public void voiceJoinsAnOutstandingPollWithoutStartingAnotherRead() {
        var r = new Rig();
        r.player.show(PLAYER);
        r.voice(Request.PREVIOUS);
        assertEquals(1, r.reads.size());
        r.snapshot.accept(SONG);
        assertEquals(List.of(MEDIA_PREVIOUS), r.commands);
        r.snapshot.accept(SONG);
        assertEquals(1, r.commands.size());
    }

    @Test public void changedTitleArtistOrStateCancelsAnOldChoice() {
        for (var replacement : List.of(OTHER, PAUSED, new Track<>("Track", "Someone else", true, "cover"))) {
            var r = new Rig();
            r.start(SONG);
            r.time = 501;
            r.player.tap(MEDIA_NEXT);
            r.tick();
            r.snapshot.accept(replacement);
            assertTrue(r.commands.isEmpty());
            assertEquals(replacement, r.view.track());
            assertEquals(List.of(Notice.CHANGED), r.notices);
            assertFalse(r.view.busy());
        }
    }

    @Test public void artworkRefreshAloneDoesNotInvalidateTheSong() {
        var r = new Rig();
        r.start(SONG);
        r.voice(Request.NEXT);
        r.tick();
        r.snapshot.accept(new Track<>("Track", "Artist", true, "new cover"));
        assertEquals(List.of(MEDIA_NEXT), r.commands);
        r.result.accept(true);
        assertEquals("new cover", r.view.track().artwork());
    }

    @Test public void delayedVoiceReadCannotRunAfterAnotherChoice() {
        var r = new Rig();
        r.start(SONG);
        boolean[] current = {true};
        r.player.voice(Request.PAUSE, () -> current[0]);
        current[0] = false;
        r.tick();
        r.snapshot.accept(SONG);
        assertTrue(r.commands.isEmpty());
        assertFalse(r.view.busy());
        assertTrue(r.notices.isEmpty());
    }

    @Test public void noSnapshotClearsLabelsArtworkAndAllTransportActions() {
        var r = new Rig();
        r.start(SONG);
        r.voice(Request.PLAY);
        r.tick();
        r.snapshot.accept(null);
        assertNull(r.view.track());
        assertFalse(r.view.anyControl());
        assertFalse(r.view.busy());
        r.player.tap(MEDIA_NEXT);
        assertTrue(r.commands.isEmpty());
        assertEquals(List.of(Notice.NO_TRACK), r.notices);
    }

    @Test public void refusalSuppressesOnlyThatActionUntilNewMetadata() {
        int[] codes = {MEDIA_PREVIOUS, MEDIA_PLAY_PAUSE, MEDIA_NEXT};
        for (int code : codes) {
            var r = new Rig();
            r.start(SONG);
            r.player.tap(code);
            r.result.accept(false);
            r.tick();
            r.snapshot.accept(SONG);
            assertEquals(code != MEDIA_NEXT, r.view.next());
            assertEquals(code != MEDIA_PREVIOUS, r.view.previous());
            assertEquals(code != MEDIA_PLAY_PAUSE, r.view.toggle());
            r.player.tap(code);
            assertEquals(List.of(code), r.commands);
            assertEquals(List.of(Notice.DECLINED, Notice.DECLINED), r.notices);
            r.tick();
            r.snapshot.accept(OTHER);
            assertTrue(r.view.next() && r.view.previous() && r.view.toggle());
        }
    }

    @Test public void transientRefusalExpiresWithoutProbingThePlayer() {
        var r = new Rig();
        r.start(SONG);
        r.player.tap(MEDIA_NEXT);
        r.result.accept(false);
        for (int i = 0; i < 11; i++) {
            r.tick();
            r.snapshot.accept(SONG);
            assertEquals(r.time >= 15000L, r.view.next());
        }
        assertTrue(r.view.next());
        assertEquals(List.of(MEDIA_NEXT), r.commands);
    }

    @Test public void hidingCancelsPendingWorkAndReleasesArtworkImmediately() {
        for (Surface stop : List.of(HIDDEN, SHORTCUT, NO_ACCESS)) {
            var r = new Rig();
            r.start(SONG);
            r.player.tap(MEDIA_NEXT);
            var late = r.result;
            r.player.show(stop);
            assertFalse(r.canSend.getAsBoolean());
            late.accept(true);
            assertEquals(stop, r.view.surface());
            assertNull(r.view.track());
            assertFalse(r.view.anyControl());
            assertNull(r.event);
        }
    }

    @Test public void staleReadAfterReconnectCannotReplaceNewerArtwork() {
        var r = new Rig();
        r.player.show(PLAYER);
        var late = r.snapshot;
        var old = r.canRead;
        r.player.show(HIDDEN);
        r.player.show(PLAYER);
        r.tick();
        assertFalse(old.getAsBoolean());
        late.accept(SONG);
        assertNull(r.view.track());
        r.snapshot.accept(OTHER);
        late.accept(SONG);
        assertEquals(OTHER, r.view.track());
        assertFalse(r.canRead.getAsBoolean());
    }

    @Test public void timedOutCommandIsNeverRetriedAndLateReplyCannotChangeThePoll() {
        var r = new Rig();
        r.start(SONG);
        r.player.tap(MEDIA_PREVIOUS);
        var stale = r.result;
        r.tick();
        assertEquals(List.of(Notice.TIMEOUT), r.notices);
        assertNull(r.view.track());
        assertFalse(r.player.busy());
        r.tick();
        r.snapshot.accept(OTHER);
        long due = r.due;
        stale.accept(false);
        assertEquals(due, r.due);
        assertEquals(OTHER, r.view.track());
        assertEquals(List.of(MEDIA_PREVIOUS), r.commands);
        assertEquals(1, r.notices.size());
    }

    @Test public void expiredReadCannotDeliverLateAndUnknownCommandsAreIgnored() {
        var r = new Rig();
        r.player.show(PLAYER);
        r.time = r.due;
        assertFalse(r.canRead.getAsBoolean());
        r.snapshot.accept(SONG);
        assertNull(r.view.track());
        r.tick();
        r.snapshot.accept(OTHER);
        r.player.tap(999);
        assertTrue(r.commands.isEmpty());
        r.player.tap(MEDIA_NEXT);
        assertTrue(r.canSend.getAsBoolean());
        r.time += 1001;
        assertFalse(r.canSend.getAsBoolean());
    }

    @Test public void hiddenReadPreservesThrottleAcrossAnImmediateResume() {
        var r = new Rig();
        r.player.show(PLAYER);
        r.time = 650;
        r.player.show(HIDDEN);
        r.player.show(PLAYER);
        r.tick();
        assertEquals(List.of(0L, 1450L), r.reads);
        r.snapshot.accept(OTHER);
        assertEquals(OTHER, r.view.track());
    }

    @Test public void repeatedEmptyReadsAndIdenticalFramesAvoidRedrawingTheCards() {
        var r = new Rig();
        r.start(null);
        for (int i = 0; i < 30; i++) {
            r.tick();
            r.snapshot.accept(null);
        }
        assertEquals(1, r.renders);
        r.tick();
        r.snapshot.accept(SONG);
        r.tick();
        r.snapshot.accept(SONG);
        assertEquals(2, r.renders);
        r.tick();
        r.snapshot.accept(new Track<>("Track", "Artist", true, "replacement"));
        assertEquals(3, r.renders);
        r.player.show(HIDDEN);
        assertNull(r.view.track());
    }

    @Test public void previousTrackAndPlayCommandsWorkInBothLanguages() {
        for (String input : List.of("previous song","Previous Track","الأغنية السّابقة",
                "لو سمحت الأغنية اللي قبلها","المقطع السابق","الاغنيه السابقه")) {
            assertEquals(VoiceCommand.Action.PREVIOUS, VoiceCommand.parse(input).action());
        }
        assertEquals(VoiceCommand.Action.PLAY, VoiceCommand.parse("Play music").action());
        assertEquals(VoiceCommand.Action.NEXT, VoiceCommand.parse("الأغنية التالية").action());
        assertEquals(VoiceCommand.Action.PAUSE, VoiceCommand.parse("وقف الموسيقى").action());
    }
}
