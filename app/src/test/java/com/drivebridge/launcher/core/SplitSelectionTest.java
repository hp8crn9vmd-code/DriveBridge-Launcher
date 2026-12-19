package com.drivebridge.launcher.core;

import com.headswap.desk.component.api.WorkspaceBounds;
import java.util.List;
import org.junit.Test;

import static com.drivebridge.launcher.core.SplitSelection.Observation.*;
import static org.junit.Assert.*;

public class SplitSelectionTest {
    private static final String A = "org.maps/Main", B = "org.music/Player";
    private final SplitSelection choice = new SplitSelection(A, B, 300, true);

    @Test public void onlyExactVisiblePairMatches() {
        assertEquals(VISIBLE, choice.observe(true, true, true, A, B, 300));
        assertEquals(HIDDEN, choice.observe(true, false, true, A, B, 300));
        assertEquals(HIDDEN, choice.observe(true, true, false, A, B, 300));
        assertEquals(MISMATCH, choice.observe(false, true, true, A, B, 300));
    }

    @Test public void reversedPanesOtherActivityOrOldRatioCannotConfirm() {
        assertEquals(MISMATCH, choice.observe(true, true, true, B, A, 300));
        assertEquals(MISMATCH, choice.observe(true, true, true, "org.maps/Other", B, 300));
        assertEquals(MISMATCH, choice.observe(true, true, true, A, null, 300));
        assertEquals(MISMATCH, choice.observe(true, true, true, A, B, 500));
        assertTrue(choice.owns(A, B));
        assertFalse(choice.owns(B, A));
    }

    @Test public void invalidSamePackageOrMissingRequestCannotBecomeVisible() {
        for (var request : List.of(new SplitSelection(A, "org.maps/Alt", 500, true),
                new SplitSelection(null, B, 500, true), new SplitSelection(A, B, 249, true))) {
            assertEquals(MISMATCH, request.observe(true, true, true, request.first(), request.second(), request.ratio()));
        }
    }

    @Test public void restoreDoesNotPromoteAnAutomaticPair() {
        var restored = new SplitSelection(A, B, 750, false);
        assertEquals(VISIBLE, restored.observe(true, true, true, A, B, 750));
        assertFalse(restored.rememberPair());
        assertTrue(choice.rememberPair());
    }

    @Test public void legacyAndCustomChoicesRemainSelectableWithoutSilentlyRounding() {
        assertEquals(List.of(300, 333, 400, 500, 600, 667, 700), SplitSelection.choices(500));
        for (int i = 250; i <= 750; i++) {
            var ratios = SplitSelection.choices(i);
            assertTrue(ratios.contains(i));
            assertEquals(ratios.size(), (int) ratios.stream().map(SplitSelection::label).distinct().count());
        }
        assertEquals("30 / 70", SplitSelection.label(300));
        assertEquals("33.4 / 66.6", SplitSelection.label(334));
        assertEquals("70 / 30", SplitSelection.label(700));
    }

    @Test public void onlyOneRatioPerOrderedPairCanConfirmAcrossAllSupportedValues() {
        for (int ratio = 250; ratio <= 750; ratio++) {
            assertEquals(ratio == 300 ? VISIBLE : MISMATCH, choice.observe(true, true, true, A, B, ratio));
            assertEquals(MISMATCH, choice.observe(true, true, true, B, A, ratio));
        }
    }

    @Test public void referenceSurfacesConfirmExactGeometryAndRejectShiftedSecondPane() {
        int cases = 0;
        for (int[] size : new int[][]{{710,319},{1280,720},{900,1400},{1920,720}}) {
            for (var edge : WorkspaceBounds.Edge.values()) {
                for (int ratio : SplitSelection.choices(500)) {
                    var layout = WorkspaceBounds.measure(size[0], size[1], edge, 48, 48, ratio);
                    assertNotNull(layout);
                    int[] second = wire(layout.second());
                    int side = switch (edge) { case BOTTOM -> 0; case TOP -> 1; case LEFT -> 2; case RIGHT -> 3; };
                    assertEquals(48, WorkspaceConfirmation.confirmedThickness(side, 48, size[0], size[1], true,
                            ratio, wire(layout.dock()), wire(layout.content()), wire(layout.first()), second));
                    second[layout.horizontal() ? 0 : 1]++;
                    assertEquals(0, WorkspaceConfirmation.confirmedThickness(side, 48, size[0], size[1], true,
                            ratio, wire(layout.dock()), wire(layout.content()), wire(layout.first()), second));
                    cases++;
                }
            }
        }
        assertEquals(112, cases);
    }

    private static int[] wire(WorkspaceBounds.Rect r) {
        return new int[]{r.left(), r.top(), r.width(), r.height()};
    }
}
