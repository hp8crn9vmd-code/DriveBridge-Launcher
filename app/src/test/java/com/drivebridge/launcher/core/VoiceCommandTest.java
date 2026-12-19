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
    @Test public void streetAddressesPreserveSpellingPunctuationAndNumbers() {
        for(String prefix:List.of("ابدأ رحلة إلى ","ابداء رحلة الى ","خذني إلى ","وديني على ","Navigate to ","Start a trip to ")) {
            String address="شارع الملك عبدالله الثاني، عمّان 12";
            var result=VoiceCommand.parse(prefix+address);
            assertEquals(NAVIGATE,result.action());
            assertEquals(address,result.payload());
        }
        assertEquals("Main St, 12 & 3",VoiceCommand.parse("Take me to Main St, 12 & 3").payload());
        assertEquals(UNKNOWN,VoiceCommand.proposal("NAVIGATE").action());
        assertEquals(UNKNOWN,VoiceCommand.proposal("IN_APP").action());
        assertNotEquals(NAVIGATE,VoiceCommand.parse("لا تبدأ رحلة إلى عمان").action());
        assertNotEquals(NAVIGATE,VoiceCommand.parse("navigate to ").action());
    }
    @Test public void separateSearchFromLauncherLookup() {
        var result=VoiceCommand.parse("ابحث داخل الخرائط عن أقرب محطة شحن");
        assertEquals(IN_APP,result.action());
        assertEquals("الخرائط",result.appName());
        assertEquals("أقرب محطة شحن",result.payload());
        assertEquals("maps",VoiceCommand.parse("Search in Maps for coffee").appName());
        assertEquals(SEARCH,VoiceCommand.parse("ابحث عن الخرائط").action());
        assertEquals(UNKNOWN,VoiceCommand.parse("search in Maps for a\nb").action());
    }
    @Test public void agentCannotSubstituteArgumentsOrChainCommands() {
        String text="I need directions to Queen St";
        assertEquals("Queen St",VoiceCommand.reviewed(text,"NAVIGATE|Queen St").payload());
        for(String answer:List.of("NAVIGATE|King St","NAVIGATE|","OPEN|Maps","PLACES|Queen St|NEXT","HOME\nNEXT","IN_APP","TOGGLE_PLAYBACK"))
            assertEquals(UNKNOWN,VoiceCommand.reviewed(text,answer).action());
        assertEquals("محطة شحن",VoiceCommand.reviewed("بدي محطة شحن","PLACES|محطة شحن").payload());
        assertEquals(OPEN,VoiceCommand.reviewed("Run Calendar","OPEN|Calendar").action());
    }
    @Test public void requireUnambiguousConfirmation() {
        for(String yes:List.of("ابدأ","نعم","Confirm","yes."))assertTrue(VoiceCommand.confirmed(yes));
        for(String no:List.of("لا تبدأ","Cancel","not yes","yes cancel",""))assertFalse(VoiceCommand.confirmed(no));
    }
    @Test public void regionalCommands() {
        assertEquals("أقرب محطة شحن",VoiceCommand.parse("وين أقرب محطة شحن").payload());
        assertEquals(IN_APP,VoiceCommand.parse("Find nearest hospital").action());
        assertEquals(PAUSE,VoiceCommand.parse("وقف الأغاني").action());
        assertEquals(FAVORITES,VoiceCommand.parse("اعرض المفضلة").action());
    }

    @Test public void regionalDirectionsPreserveTheOriginalPayload() {
        String address="شارع الملكة رانيا، عمّان 42";
        for(String prefix:List.of("بدي أروح على ","لو سمحت ودّيني ع ","خدني على ","وصلني إلى ",
                "Give me directions to ","Directions to ")) {
            var trip=VoiceCommand.parse(prefix+address);
            assertEquals(NAVIGATE,trip.action());
            assertEquals(address,trip.payload());
        }
        for(String s:List.of("ما بدي أروح على عمان","لا توديني ع عمان","بدي أروح","Directions to "))
            assertNotEquals(NAVIGATE,VoiceCommand.parse(s).action());
    }

    @Test public void distinguishAppLookupFromPlacesInLocalSpeech() {
        assertTrue(VoiceCommand.parse("افتحلي واتساب").exact("WhatsApp"));
        var query=VoiceCommand.parse("دورلي على يوتيوب عن Android 17");
        assertEquals(IN_APP,query.action());
        assertEquals("يوتيوب",query.appName());
        assertEquals("Android 17",query.payload());
        var places=VoiceCommand.parse("دور لي على أقرب محطة شحن");
        assertEquals(IN_APP,places.action());
        assertEquals("maps",places.appName());
        assertEquals("أقرب محطة شحن",places.payload());
        assertEquals(UNKNOWN,VoiceCommand.parse("لا تفتحلي واتساب").action());
    }
}
