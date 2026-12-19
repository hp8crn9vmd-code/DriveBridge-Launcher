package com.drivebridge.launcher.core;

import com.drivebridge.launcher.core.PaneTransition.Action;
import com.drivebridge.launcher.core.PaneTransition.Status;
import com.drivebridge.launcher.core.PaneTransition.Ticket;

import org.junit.Test;

import static com.drivebridge.launcher.core.PaneTransition.Stage.*;
import static org.junit.Assert.*;

public class PaneTransitionTest {
    private static final String A = "org.maps/Map", B = "org.player/Main";
    private static final SplitSelection ORIGINAL = new SplitSelection(A, B, 400, false);
    private static final Status COVERED = new Status(true, false, A, B, 400);
    private static final Status DISABLED = new Status(false, false, null, null, 400);
    private static final Status EMPTY = new Status(true, true, null, null, 400);
    private static final Status RETAINED = new Status(true, true, A, null, 400);
    private static final Status REPLACED = new Status(true, true, B, null, 400);

    private static PaneTransition begin(Action action) {
        return new PaneTransition(action, ORIGINAL, 0);
    }

    private static Ticket see(PaneTransition p, Status status) {
        return p.observed(p.ticket(), status, 1000);
    }

    private static Ticket ack(PaneTransition p, boolean accepted) {
        return p.acknowledged(p.ticket(), accepted, 1000);
    }

    private static PaneTransition released(Action action) {
        var p = begin(action);
        assertEquals(CHECK_SOURCE, p.ticket().stage());
        assertEquals(RELEASE, see(p, COVERED).stage());
        assertEquals(CHECK_RELEASE, ack(p, true).stage());
        assertEquals(CHECK_RELEASE, see(p, COVERED).stage());
        assertEquals(CHECK_RELEASE, see(p, null).stage());
        assertEquals(CHECK_RELEASE, see(p, new Status(false, true, A, B, 400)).stage());
        see(p, DISABLED);
        return p;
    }

    @Test public void swapWaitsForReleaseAndExactFirstBeforeSecond() {
        var p = released(Action.SWAP);
        assertEquals(ORIGINAL, p.source());
        assertEquals(new SplitSelection(B, A, 400, true), p.goal());
        assertEquals(LAYOUT, p.ticket().stage());
        assertEquals(CHECK_LAYOUT, ack(p, true).stage());
        assertEquals(CHECK_LAYOUT, see(p, COVERED).stage());
        assertEquals(CHECK_LAYOUT, see(p, new Status(true, true, null, null, 500)).stage());
        assertEquals(LAUNCH_FIRST, see(p, RETAINED).stage());
        assertEquals(CHECK_FIRST, ack(p, true).stage());
        assertEquals(CHECK_FIRST, see(p, RETAINED).stage());
        assertEquals(CHECK_FIRST, see(p, new Status(true, true, "org.player/Other", null, 400)).stage());
        assertEquals(LAUNCH_SECOND, see(p, REPLACED).stage());
        assertEquals(PAIR_REQUESTED, ack(p, true).stage());
        assertEquals(SplitSelection.Observation.MISMATCH, p.goal().observe(true, true, true, A, B, 400));
        assertEquals(SplitSelection.Observation.VISIBLE, p.goal().observe(true, true, true, B, A, 400));
    }

    @Test public void expandFirstNeedsNoLaunchAndReturnReusesFirst() {
        var p = released(Action.EXPAND_FIRST);
        assertEquals(SINGLE, p.ticket().stage());
        assertEquals(A, p.goal().first());
        var back = new PaneTransition(Action.OPEN, p.source(), 0);
        assertEquals(CHECK_LAYOUT, ack(back, true).stage());
        assertEquals(LAUNCH_SECOND, see(back, RETAINED).stage());
        assertEquals(PAIR_REQUESTED, ack(back, true).stage());
        assertEquals(ORIGINAL, back.goal());
    }

    @Test public void expandSecondRequiresVisibleProofInFirstSlotThenObservedExit() {
        var p = released(Action.EXPAND_SECOND);
        assertEquals(B, p.goal().first());
        assertFalse(p.goal().rememberPair());
        assertEquals(CHECK_LAYOUT, ack(p, true).stage());
        assertEquals(LAUNCH_FIRST, see(p, EMPTY).stage());
        assertEquals(CHECK_FIRST, ack(p, true).stage());
        assertEquals(CHECK_FIRST, see(p, new Status(true, false, B, null, 400)).stage());
        assertEquals(EXPAND, see(p, REPLACED).stage());
        assertEquals(CHECK_EXPAND, ack(p, true).stage());
        assertEquals(CHECK_EXPAND, see(p, REPLACED).stage());
        assertEquals(SINGLE, see(p, DISABLED).stage());
        var back = new PaneTransition(Action.OPEN, p.source(), 0);
        ack(back, true);
        assertEquals(LAUNCH_FIRST, see(back, REPLACED).stage());
        assertEquals(CHECK_FIRST, ack(back, true).stage());
        assertEquals(LAUNCH_SECOND, see(back, RETAINED).stage());
        assertEquals(A, back.goal().first());
        assertEquals(B, back.goal().second());
        assertEquals(400, back.goal().ratio());
    }

    @Test public void preflightRejectsChangedOrderAndRatioBeforeAnyLayout() {
        for (Status changed : new Status[]{new Status(true, true, B, A, 400),
                new Status(true, false, A, B, 700), new Status(false, true, A, B, 400)}) {
            var p = begin(Action.SWAP);
            assertEquals(UNVERIFIED, see(p, changed).stage());
        }
        var missing = begin(Action.EXPAND_FIRST);
        var read = see(missing, null);
        assertEquals(CHECK_SOURCE, read.stage());
        assertEquals(UNVERIFIED, missing.expire(read, read.deadlineMs()).stage());
    }

    @Test public void releaseRejectionKeepsPreviousPairButLostReplyCannotClaimIt() {
        var p = begin(Action.SWAP);
        see(p, COVERED);
        assertEquals(KEEP_SOURCE, ack(p, false).stage());
        assertEquals(ORIGINAL, p.source());
        var uncertain = begin(Action.SWAP);
        var request = see(uncertain, COVERED);
        assertEquals(FAILED, uncertain.acknowledged(request, true, request.deadlineMs()).stage());
    }

    @Test public void rejectionAfterReleaseNeverRetriesAnAppOrOverwritesOrigin() {
        for (Action action : new Action[]{Action.SWAP, Action.EXPAND_SECOND}) {
            var p = released(action);
            ack(p, true);
            assertEquals(LAUNCH_FIRST, see(p, EMPTY).stage());
            assertEquals(FAILED, ack(p, false).stage());
            assertNull(ack(p, true));
            assertEquals(ORIGINAL, p.source());
            var later = released(action);
            ack(later, true);
            see(later, REPLACED);
            assertEquals(FAILED, ack(later, false).stage());
            assertEquals(ORIGINAL, later.source());
        }
    }

    @Test public void conflictingPackageCannotBeOpenedInBothPanes() {
        var p = released(Action.SWAP);
        ack(p, true);
        assertEquals(FAILED, see(p, new Status(true, true, A, "org.player/Alt", 400)).stage());
        var sibling = begin(Action.OPEN);
        ack(sibling, true);
        assertEquals(LAUNCH_FIRST, see(sibling, new Status(true, true, null, "org.maps.pro/Other", 400)).stage());
    }

    @Test public void cancelAndReplacementIgnoreEveryOldTicketEvenAtIdenticalTimes() {
        var p = begin(Action.SWAP);
        var original = p.ticket();
        var identical = begin(Action.SWAP).ticket();
        assertEquals(original, identical);
        assertFalse(p.owns(identical));
        assertNull(p.observed(identical, COVERED, 100));
        var layout = see(p, COVERED);
        assertFalse(p.owns(original));
        assertNull(p.observed(original, COVERED, 2000));
        assertNull(p.expire(original, 30_000));
        p.cancel();
        assertNull(p.acknowledged(layout, true, 2000));
        assertNull(p.expire(layout, 40_000));
        assertNull(p.ticket());
    }

    @Test public void queuedLaunchCanOnlyDispatchWhileActiveAndBeforeItsDeadline() {
        var p = begin(Action.OPEN);
        assertFalse(p.dispatchable(p.ticket(), 0));
        ack(p, true);
        var launch = see(p, EMPTY);
        assertTrue(p.dispatchable(launch, launch.deadlineMs() - 1));
        assertFalse(p.dispatchable(launch, launch.deadlineMs()));
        ack(p, true);
        assertFalse(p.dispatchable(launch, 1200));
        var second = see(p, RETAINED);
        assertTrue(p.dispatchable(second, 1600));
        p.cancel();
        assertFalse(p.dispatchable(second, 1700));
        assertFalse(p.dispatchable(null, 1800));
    }

    @Test public void delayedObservationsDoNotExtendDeadlineOrRepeatFirstLaunch() {
        var p = begin(Action.OPEN);
        ack(p, true);
        var launch = see(p, EMPTY);
        var first = ack(p, true);
        assertNull(p.acknowledged(launch, true, 1001));
        for (int i = 0; i < 20; i++) {
            var again = p.observed(p.ticket(), null, 1100L + i * 650L);
            assertEquals(CHECK_FIRST, again.stage());
            assertTrue(again.delayMs() >= 500L);
            assertEquals(first.deadlineMs(), again.deadlineMs());
        }
        assertEquals(FAILED, p.observed(p.ticket(), RETAINED, first.deadlineMs()).stage());
    }

    @Test public void retriesAreBoundedAndOnlyForEnablingLayout() {
        var p = begin(Action.OPEN);
        for (int i = 0; i < 3; i++) {
            Ticket retry = ack(p, false);
            assertEquals(LAYOUT, retry.stage());
            assertTrue(retry.delayMs() >= 500L);
        }
        assertEquals(FAILED, ack(p, false).stage());
        assertNull(ack(p, true));
    }

    @Test public void exactRetainedPairDoesNotRequireAnotherAppLaunch() {
        var p = begin(Action.OPEN);
        ack(p, true);
        assertEquals(PAIR_REQUESTED, see(p, new Status(true, true, A, B, 400)).stage());
        assertFalse(p.goal().rememberPair());
    }

    @Test public void invalidPairNeverStarts() {
        assertThrows(IllegalArgumentException.class, () -> new PaneTransition(Action.SWAP,
                new SplitSelection(A, "org.maps/Other", 500, true), 0));
        assertThrows(IllegalArgumentException.class, () -> new PaneTransition(Action.EXPAND_SECOND,
                new SplitSelection(A, B, 0, true), 0));
    }

    @Test public void allRatiosRoundTripAcrossSwapAndBothExpansions() {
        for (int ratio = 250; ratio <= 750; ratio++) {
            var pair = new SplitSelection(A, B, ratio, true);
            var swapped = new PaneTransition(Action.SWAP, pair, 0).goal();
            assertEquals(ratio, swapped.ratio());
            assertEquals(pair, new PaneTransition(Action.SWAP, swapped, 0).goal());
            for (Action action : new Action[]{Action.EXPAND_FIRST, Action.EXPAND_SECOND}) {
                var expansion = new PaneTransition(action, pair, 0);
                assertEquals(pair, new PaneTransition(Action.OPEN, expansion.source(), 0).goal());
            }
        }
    }
}
