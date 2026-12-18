package com.drivebridge.launcher.voice;

import com.drivebridge.launcher.core.VoiceCommand;
import org.junit.Test;
import static org.junit.Assert.*;

public class VoiceTurnTest {
    private final VoiceCommand trip=VoiceCommand.parse("Navigate to Main Street");

    @Test public void canceledCallbacksCannotReplaceANewRoute() {
        var turn=new VoiceTurn();
        long old=turn.token();
        assertTrue(turn.offer(old,trip));
        turn.cancel();
        var next=VoiceCommand.parse("Navigate to King Street");
        assertFalse(turn.offer(old,trip));
        assertTrue(turn.offer(turn.token(),next));
        assertFalse(turn.reviewing(old,trip));
        assertEquals(null,turn.take(old));
        assertEquals(next,turn.take(turn.token()));
    }

    @Test public void confirmationIsSingleUse() {
        var turn=new VoiceTurn();
        long token=turn.token();
        assertFalse(turn.offer(token,VoiceCommand.unknown()));
        assertTrue(turn.offer(token,trip));
        assertFalse(turn.offer(token,VoiceCommand.parse("Open music")));
        assertTrue(turn.reviewing(token,trip));
        assertEquals(trip,turn.take(token));
        assertFalse(turn.current(token));
        assertEquals(null,turn.take(token));
        assertEquals(null,turn.take(turn.token()));
    }

    @Test public void editOrDismissDropsProposal() {
        var turn=new VoiceTurn();
        long token=turn.token();
        assertTrue(turn.offer(token,trip));
        turn.cancel();
        assertFalse(turn.reviewing(token,trip));
        assertFalse(turn.offer(token,trip));
        assertEquals(null,turn.take(turn.token()));
    }
}
