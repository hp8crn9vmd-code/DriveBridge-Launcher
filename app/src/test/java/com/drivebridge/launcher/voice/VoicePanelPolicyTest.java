package com.drivebridge.launcher.voice;

import com.drivebridge.launcher.core.VoiceCommand;
import org.junit.Test;
import static org.junit.Assert.*;

public class VoicePanelPolicyTest {
    @Test public void reflowPreservesReviewPairAndFitsMeasuredLabels() {
        assertEquals(new VoiceLayout.Rows(true,false,false),VoiceLayout.rows(430,80,90));
        assertEquals(new VoiceLayout.Rows(false,false,false),VoiceLayout.rows(429,80,90));
        assertEquals(new VoiceLayout.Rows(false,false,true),VoiceLayout.rows(269,80,90));
        assertEquals(new VoiceLayout.Rows(false,true,true),VoiceLayout.rows(159,80,90));
    }

    @Test public void largeFontsAndNarrowWindowsCanUseMoreRows() {
        for(int width=150;width<=680;width++)for(int label=60;label<=150;label+=10){
            var plan=VoiceLayout.rows(width,label,label+12);
            if(plan.oneRow())assertTrue(width>=2*label+3*(label+12));
            if(!plan.stackReview())assertTrue(width>=2*label);
            if(!plan.stackTools())assertTrue(width>=3*(label+12));
        }
    }

    @Test public void timedOutConfirmationRetainsOnlyVisibleManualReview() {
        var turn=new VoiceTurn();
        var route=VoiceCommand.parse("Navigate to Main Street");
        long listen=turn.token();
        assertTrue(turn.offer(listen,route));
        turn.stopListening(listen);
        assertFalse(turn.current(listen));
        assertNull(turn.take(listen));
        assertTrue(turn.awaitingReview());
        assertEquals(route,turn.take(turn.token()));
        assertFalse(turn.awaitingReview());
        assertNull(turn.take(turn.token()));
    }

    @Test public void delayedTimeoutDoesNotStopNextRecognitionOrRestoreEditedReview() {
        var turn=new VoiceTurn();
        long old=turn.token();
        assertTrue(turn.offer(old,VoiceCommand.parse("Open maps")));
        turn.cancel();
        long next=turn.token();
        turn.stopListening(old);
        assertTrue(turn.current(next));
        assertFalse(turn.awaitingReview());
        assertTrue(turn.offer(next,VoiceCommand.parse("Navigate to First Avenue")));
        turn.stopListening(old);
        assertTrue(turn.current(next));
        assertEquals("First Avenue",turn.take(next).payload());
    }

    @Test public void repeatedOpenSharesSetupAndLateProgressCannotReplaceResult() {
        NanoRequest gate=new NanoRequest();
        long first=gate.begin();
        assertTrue(first>0);
        assertEquals(0L,gate.begin());
        assertTrue(gate.active(first));
        assertTrue(gate.finish(first));
        assertFalse(gate.active(first));
        long retry=gate.begin();
        assertNotEquals(first,retry);
        assertFalse(gate.finish(first));
        assertFalse(gate.active(first));
        assertTrue(gate.active(retry));
        assertTrue(gate.finish(retry));
        assertFalse(gate.finish(retry));
    }
}
