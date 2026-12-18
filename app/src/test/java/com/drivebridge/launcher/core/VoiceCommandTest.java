package com.drivebridge.launcher.core;

import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.drivebridge.launcher.core.VoiceCommand.Action.*;

public class VoiceCommandTest {
    @Test public void bilingualDirectCommands() {
        assertEquals(APPS,VoiceCommand.parse("افتح قائمة التطبيقات").action());
        assertEquals(MAP,VoiceCommand.parse("إفتح الخَرائط").action());
        assertEquals(FAVORITES,VoiceCommand.parse("Please open favorites.").action());
        assertEquals(PLAY,VoiceCommand.parse("شغل الموسيقى").action());
        assertEquals(PAUSE,VoiceCommand.parse("pause music").action());
        assertEquals(SPLIT,VoiceCommand.parse("قسم الشاشة").action());
        assertEquals(NEXT,VoiceCommand.parse("الأغنية التالية").action());
    }
    @Test public void noGeneratedTargetsOrMultipleActions() {
        for(String s:List.of("OPEN","SEARCH","CALL","HOME APPS","android.intent.action.VIEW","MAP\nPHONE"))
            assertEquals(UNKNOWN,VoiceCommand.proposal(s).action());
        assertEquals(MAP,VoiceCommand.proposal("map").action());
        assertEquals(UNKNOWN,VoiceCommand.parse("لا تفتح الهاتف").action());
    }
    @Test public void aliasesDuplicatesAndSearch() {
        List<String> names=List.of("WhatsApp","WhatsApp Business","WhatsApp");
        assertEquals(List.of(0,2),VoiceCommand.parse("افتح واتساب").matches(names));
        assertEquals(List.of(0,1,2),VoiceCommand.parse("ابحث عن واتس اب").matches(names));
        assertFalse(VoiceCommand.parse("open wha").exact("WhatsApp"));
        assertTrue(VoiceCommand.parse("افتح واتساب").exact("WhatsApp"));
        assertTrue(VoiceCommand.parse("open unknown").matches(names).isEmpty());
    }
}
