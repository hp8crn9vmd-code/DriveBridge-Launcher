package com.drivebridge.launcher.core;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.drivebridge.launcher.core.WidgetLayout.Kind.*;
public class WidgetLayoutTest{
    @Test public void savedLayoutRoundTripsAndDraftIsIndependent(){
        var saved=WidgetLayout.defaults();
        var draft=saved.move(FAVORITES,-2).change(WEATHER,true,true);
        assertEquals(CLOCK,saved.widgets().get(0).kind());
        assertEquals(FAVORITES,draft.widgets().get(0).kind());
        assertEquals(draft.widgets(),WidgetLayout.decode(draft.encode()).widgets());
    }
    @Test public void layoutPacksCompactAndWideCards(){
        var p=WidgetLayout.defaults();
        assertEquals(java.util.List.of(new WidgetLayout.Cell(CLOCK,0,0,1),
            new WidgetLayout.Cell(NAVIGATION,0,1,1),new WidgetLayout.Cell(FAVORITES,1,0,2)),p.cells(800));
        assertEquals(java.util.List.of(new WidgetLayout.Cell(CLOCK,0,0,1),
            new WidgetLayout.Cell(NAVIGATION,1,0,1),new WidgetLayout.Cell(FAVORITES,2,0,1)),p.cells(400));
    }
    @Test public void equivalentVisiblePlansAvoidReparenting(){
        var layout=WidgetLayout.defaults();
        assertEquals(layout.renderPlan(320),layout.renderPlan(639));
        assertEquals(layout.renderPlan(640),layout.renderPlan(1280));
        assertEquals(layout.renderPlan(800),layout.change(WEATHER,false,true).renderPlan(800));
        assertNotEquals(layout.renderPlan(639),layout.renderPlan(640));
        assertNotEquals(layout.renderPlan(800),layout.change(WEATHER,true,false).renderPlan(800));
        assertNotEquals(layout.renderPlan(800),layout.move(FAVORITES,-2).renderPlan(800));
    }
    @Test public void columnCountRemainsPartOfPlanEvenWithOneCompactCard(){
        var layout=WidgetLayout.defaults().change(NAVIGATION,false,false).change(FAVORITES,false,false);
        assertEquals(layout.cells(639),layout.cells(640));
        assertNotEquals(layout.renderPlan(639),layout.renderPlan(640));
    }
    @Test public void corruptUnknownDuplicateAndEmptyLayoutsRecover(){
        var d=WidgetLayout.defaults().widgets();
        for(String raw:new String[]{null,"","v2","v1;CLOCK,1,0;CLOCK,1,0;FAVORITES,1,1;WEATHER,0,0",
            "v1;CLOCK,0,0;NAVIGATION,0,0;FAVORITES,0,0;WEATHER,0,0","v1;CLOCK,2,0;NAVIGATION,1,0;FAVORITES,1,1;WEATHER,0,0"})
            assertEquals(d,WidgetLayout.decode(raw).widgets());
    }
    @Test public void legacyLayoutMigratesWithoutChangingUserOrderOrVisibility(){
        var migrated=WidgetLayout.decode("v1;FAVORITES,1,0;CLOCK,0,1;NAVIGATION,1,1;WEATHER,1,0");
        assertEquals(java.util.List.of(new WidgetLayout.Widget(FAVORITES,true,false),
            new WidgetLayout.Widget(CLOCK,false,true),new WidgetLayout.Widget(NAVIGATION,true,true),
            new WidgetLayout.Widget(WEATHER,true,false),new WidgetLayout.Widget(MUSIC,false,true),new WidgetLayout.Widget(VOICE,false,false),new WidgetLayout.Widget(CONNECTION,false,false),new WidgetLayout.Widget(PHONE,false,false)),migrated.widgets());
        assertTrue(migrated.encode().startsWith("v5;"));
        assertEquals(migrated.widgets(),WidgetLayout.decode(migrated.encode()).widgets());
    }
    @Test public void musicVisibilityIsOptionalAndPersists(){
        var saved=WidgetLayout.defaults().change(MUSIC,true,false).move(MUSIC,-4);
        assertEquals(MUSIC,saved.cells(800).get(0).kind());
        assertEquals(saved.widgets(),WidgetLayout.decode(saved.encode()).widgets());
        assertEquals(WidgetLayout.defaults().widgets(),WidgetLayout.decode("v1;CLOCK,1,0;NAVIGATION,1,0;FAVORITES,1,1;MUSIC,1,0").widgets());
    }
    @Test public void v2MigrationKeepsMusicAndAddsDisabledVoice(){
        var migrated=WidgetLayout.decode("v2;MUSIC,1,0;CLOCK,0,0;NAVIGATION,1,0;FAVORITES,1,1;WEATHER,0,0");
        assertEquals(MUSIC,migrated.widgets().get(0).kind());
        assertTrue(migrated.widgets().get(0).visible());
        assertFalse(migrated.widgets().get(0).wide());
        assertEquals(new WidgetLayout.Widget(VOICE,false,false),migrated.widgets().get(5));
        var draft=migrated.change(VOICE,true,true).move(VOICE,-5);
        assertEquals(VOICE,draft.cells(800).get(0).kind());
        assertEquals(draft.widgets(),WidgetLayout.decode(draft.encode()).widgets());
    }
    @Test public void v3MigrationPreservesVoiceAndAddsDisabledConnection(){
        var migrated=WidgetLayout.decode("v3;VOICE,1,1;MUSIC,1,0;CLOCK,0,0;NAVIGATION,1,0;FAVORITES,1,1;WEATHER,0,0");
        assertEquals(new WidgetLayout.Widget(VOICE,true,true),migrated.widgets().get(0));
        assertEquals(new WidgetLayout.Widget(CONNECTION,false,false),migrated.widgets().get(6));
        var draft=migrated.change(CONNECTION,true,false).move(CONNECTION,-6);
        assertEquals(CONNECTION,draft.cells(800).get(0).kind());
        assertEquals(draft.widgets(),WidgetLayout.decode(draft.encode()).widgets());
    }
    @Test public void v4MigrationPreservesConnectionAndAddsDisabledPhone(){
        var migrated=WidgetLayout.decode("v4;CONNECTION,1,1;VOICE,1,0;MUSIC,1,0;CLOCK,0,0;NAVIGATION,1,0;FAVORITES,1,1;WEATHER,0,0");
        assertEquals(new WidgetLayout.Widget(CONNECTION,true,true),migrated.widgets().get(0));
        assertEquals(new WidgetLayout.Widget(PHONE,false,false),migrated.widgets().get(7));
        var draft=migrated.change(PHONE,true,true).move(PHONE,-7);
        assertEquals(PHONE,draft.cells(800).get(0).kind());
        assertEquals(draft.widgets(),WidgetLayout.decode(draft.encode()).widgets());
    }
    @Test public void allVisibilityWidthAndScreenCombinationsDoNotOverlap(){
        int count=0;
        for(int visible=1;visible<256;visible++)for(int wide=0;wide<256;wide++)for(int dp:new int[]{240,480,639,640,800,1280}){
            var model=WidgetLayout.defaults();
            // Enable all first so the last-visible invariant cannot distort the intended combination.
            for(var kind:WidgetLayout.Kind.values())model=model.change(kind,true,false);
            for(var kind:WidgetLayout.Kind.values())model=model.change(kind,(visible&(1<<kind.ordinal()))!=0,(wide&(1<<kind.ordinal()))!=0);
            var cells=model.cells(dp);
            assertEquals(Integer.bitCount(visible),cells.size());
            java.util.HashSet<String> occupied=new java.util.HashSet<>();
            for(var cell:cells)for(int col=cell.column();col<cell.column()+cell.span();col++){
                assertTrue(col>=0&&col<(dp>=640?2:1));
                assertTrue(occupied.add(cell.row()+":"+col));
            }
            assertEquals(model.widgets(),WidgetLayout.decode(model.encode()).widgets());
            count++;
        }
        assertEquals(391680,count);
    }
}
