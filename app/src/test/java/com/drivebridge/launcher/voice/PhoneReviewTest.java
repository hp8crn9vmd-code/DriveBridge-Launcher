package com.drivebridge.launcher.voice;

import com.drivebridge.launcher.core.VoiceCommand;
import java.util.List;
import org.junit.Test;
import static com.drivebridge.launcher.core.VoiceCommand.Action.*;
import static org.junit.Assert.*;

public class PhoneReviewTest {
    @Test public void recognizedCallRequestsCarryNoNumberOrContact() {
        for (String phrase : List.of("Call Example Person","Please dial +1 555 0100",
                "phone 555-0100", "Open contacts", "show contacts please",
                "لو سمحت اتصل بأحمد", "اتصل على ١٢٣٤", "رن على أحمد", "افتح جهات الاتصال")) {
            VoiceCommand result = VoiceCommand.parse(phrase);
            assertEquals(PHONE_REVIEW, result.action());
            assertEquals("", result.payload());
            assertEquals("", result.query());
        }
    }

    @Test public void reviewIsOnlyForTheChosenAppAndCanBeConsumedOnce() {
        var turn = new VoiceTurn();
        var review = VoiceCommand.parse("Call Example");
        long token = turn.token();
        assertTrue(turn.offer(token, review));
        assertTrue(turn.awaitingReview());
        assertSame(review, turn.take(token));
        assertNull(turn.take(token));
        assertFalse(turn.offer(token, review));
    }

    @Test public void editOrCancelDiscardsPhoneReviewAndModelCannotSynthesizeIt() {
        var turn = new VoiceTurn();
        long token = turn.token();
        assertTrue(turn.offer(token, VoiceCommand.parse("Dial 555")));
        turn.cancel();
        assertNull(turn.take(token));
        assertFalse(turn.awaitingReview());
        assertEquals(UNKNOWN, VoiceCommand.proposal("PHONE_REVIEW").action());
        assertEquals(UNKNOWN, VoiceCommand.reviewed("Example", "PHONE_REVIEW|Example").action());
    }

    @Test public void appLinksAndNonPhoneCommandsKeepTheirMeaning() {
        assertEquals(PHONE, VoiceCommand.parse("Open phone").action());
        assertEquals(PHONE, VoiceCommand.parse("افتح الهاتف").action());
        assertEquals(NOTIFICATIONS, VoiceCommand.parse("الإشعارات").action());
        assertEquals(OPEN, VoiceCommand.parse("Open Calendar").action());
        assertEquals(NAVIGATE, VoiceCommand.parse("Navigate to Call Street").action());
        assertEquals(UNKNOWN, VoiceCommand.parse("Callback").action());
    }
}
