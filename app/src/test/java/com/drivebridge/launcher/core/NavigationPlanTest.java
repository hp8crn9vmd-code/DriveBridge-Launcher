package com.drivebridge.launcher.core;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.drivebridge.launcher.core.NavigationPlan.*;

public class NavigationPlanTest {
    private static final Provider GOOGLE=new Provider(GOOGLE_MAPS+"/.Main",GOOGLE_MAPS,"Maps");
    private static final Provider OTHER=new Provider("test.maps/.Viewer","test.maps","Road Viewer");
    private static final String HOUSE="شارع الملكة رانيا، عمّان 42";
    private static final String OFFICE="Garden Street, 16 & 18";

    private static String saved(Place p) {return p==Place.HOME?HOUSE:OFFICE;}
    private static NavigationPlan plan(String input,Provider selected) {
        var result=resolve(VoiceCommand.parse(input),selected==null?null:selected.key(),
                selected,GOOGLE,NavigationPlanTest::saved);
        assertNotNull(result.plan());
        return result.plan();
    }

    @Test public void exactHomeAndWorkAliasesUseSavedValues() {
        for(String phrase:List.of("Take me home","Navigate to my home","ودّيني عالبيت","خذني إلى المنزل",
                "بدي أروح عالبيت","وديني على البيت")) {
            var route=plan(phrase,GOOGLE);
            assertEquals(Place.HOME,route.place());
            assertEquals(HOUSE,route.query());
            assertEquals(Kind.DIRECTIONS,route.kind());
        }
        for(String phrase:List.of("Navigate to work","Take me to the office","وديني عالشغل","وصلني إلى الدوام")){
            var route=plan(phrase,GOOGLE);
            assertEquals(Place.WORK,route.place());
            assertEquals(OFFICE,route.query());
        }
    }

    @Test public void homePageAndLongerStreetNamesAreNotPlaceAliases() {
        assertEquals(VoiceCommand.Action.HOME,VoiceCommand.parse("Go home").action());
        assertEquals(VoiceCommand.Action.HOME,VoiceCommand.parse("الشاشة الرئيسية").action());
        for(String text:List.of("Home Street","Work Road 8","البيت القديم")) {
            var route=plan("Navigate to "+text,null);
            assertEquals(text,route.query());
            assertNull(route.place());
        }
        assertFalse(handles(VoiceCommand.parse("لا توديني عالبيت")));
    }

    @Test public void unsetPlaceAndRemovedProviderNeverFallThrough() {
        for(Place p:Place.values()) {
            var missing=resolve(p.command(),null,null,GOOGLE,unused->null);
            assertNull(missing.plan());
            assertTrue(missing.error().contains(p.title));
            assertNull(resolve(p.command(),OTHER.key(),null,GOOGLE,NavigationPlanTest::saved).plan());
            assertNull(resolve(p.command(),OTHER.key(),GOOGLE,GOOGLE,NavigationPlanTest::saved).plan());
            assertNull(resolve(p.command(),null,null,null,NavigationPlanTest::saved).plan());
        }
    }

    @Test public void genericMapAppReceivesAPlaceLookupNotDrivingInstructions() {
        var route=plan("Navigate to work",OTHER);
        assertEquals(Kind.SHOW_ADDRESS,route.kind());
        assertEquals("Show",route.button());
        assertTrue(route.prompt().contains(OTHER.label()));
        assertEquals("geo:0,0?q=Garden+Street%2C+16+%26+18",
                route.uri(s->URLEncoder.encode(s,StandardCharsets.UTF_8)));
    }

    @Test public void googleNavigationUsesExactlyOneEncodedQuery() {
        var trip=plan("Drive to A & B?x=2#test",null);
        assertEquals(GOOGLE,trip.provider());
        assertEquals("Start",trip.button());
        int[] calls={0};
        assertEquals("google.navigation:q=A+%26+B%3Fx%3D2%23test&mode=d",
                trip.uri(s->{calls[0]++;return URLEncoder.encode(s,StandardCharsets.UTF_8);}));
        assertEquals(1,calls[0]);
        assertFalse(trip.toString().contains("test"));
    }

    @Test public void queryAndSavedAddressRemainSeparate() {
        var search=resolve(VoiceCommand.parse("Search in Maps for home"),OTHER.key(),OTHER,GOOGLE,
                p->{throw new AssertionError("A search must not expand saved addresses");});
        assertEquals("home",search.plan().query());
        assertEquals(Kind.SEARCH,search.plan().kind());
        assertEquals(OTHER,search.plan().provider());
        assertNull(search.plan().place());
        assertFalse(handles(VoiceCommand.parse("Search in YouTube for maps")));
    }

    @Test public void onlyExplicitGoogleSearchOverridesAnotherSelection() {
        assertEquals(GOOGLE,plan("Search in Google Maps for coffee",OTHER).provider());
        assertEquals(GOOGLE,plan("ابحث في خرائط جوجل عن محطة شحن",OTHER).provider());
        assertEquals(OTHER,plan("ابحث في الخرائط عن محطة شحن",OTHER).provider());
        assertNull(resolve(VoiceCommand.parse("Search in Google Maps for tea"),OTHER.key(),OTHER,null,
                NavigationPlanTest::saved).plan());
        assertNull(resolve(Place.HOME.command(),null,null,
                new Provider("lookalike/.Main","lookalike","Google Maps"),NavigationPlanTest::saved).plan());
    }

    @Test public void chargingIsASearchAndNeverStartsARoute() {
        for(String words:List.of("Find a charger","Find charging stations","أقرب محطة شحن",
                "دورلي على محطة شحن","وين في محطة شحن","ابحث عن محطات الشحن")){
            var search=plan(words,OTHER);
            assertEquals(OTHER,search.provider());
            assertEquals(Kind.SEARCH,search.kind());
            assertEquals(EV_SEARCH,search.query());
        }
        assertEquals(Kind.SEARCH,plan("Find nearest charging station",null).kind());
        assertEquals(Kind.SEARCH,plan("وين أقرب محطة شحن",OTHER).kind());
    }

    @Test public void staleAddressOrSelectedActivityChangesInvalidateTheReview() {
        var route=plan("Navigate to work",OTHER);
        assertEquals(route,resolve(route.command(),OTHER.key(),OTHER,GOOGLE,NavigationPlanTest::saved).plan());
        assertNotEquals(route,resolve(route.command(),OTHER.key(),OTHER,GOOGLE,p->"Park Street").plan());
        assertNotEquals(route,resolve(route.command(),GOOGLE.key(),GOOGLE,GOOGLE,NavigationPlanTest::saved).plan());
        var newActivity=new Provider("test.maps/.Second","test.maps",OTHER.label());
        assertNotEquals(route,resolve(route.command(),newActivity.key(),newActivity,GOOGLE,NavigationPlanTest::saved).plan());
    }

    @Test public void validationRejectsCorruptOrMisleadingDestinations() {
        assertTrue(valid(HOUSE));
        assertTrue(valid("A".repeat(160)));
        assertTrue(valid("31.9, 35.9"));
        assertFalse(valid(null));
        for(String s:List.of(""," ","...","A".repeat(161),"A\nB","road\t12","a\u202Eb","b\u2066a","a\u2028b","a\uD800")){
            assertFalse(valid(s));
            assertNull(resolve(Place.HOME.command(),null,null,GOOGLE,unused->s).plan());
        }
    }

    @Test public void boundWidgetMustMatchTheExactConsentedComponentAndId() {
        var stored=new NativeWidgets.Entry(51,"test.maps/test.maps.Widget");
        assertTrue(stored.matches(51,stored.provider()));
        assertFalse(stored.matches(50,stored.provider()));
        assertFalse(stored.matches(51,"test.maps/test.maps.SecondWidget"));
        assertFalse(stored.matches(51,"test.maps.other/test.maps.Widget"));
        assertFalse(stored.matches(51,null));
    }
}
