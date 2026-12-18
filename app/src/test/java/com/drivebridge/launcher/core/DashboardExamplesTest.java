package com.drivebridge.launcher.core;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;
import static org.junit.Assert.*;
import static com.drivebridge.launcher.core.VoiceCommand.Action.*;

/** Test actual displayed suggestions, including the no-model path. */
public class DashboardExamplesTest {
    @Test public void suggestionsAreDirectCommands() throws Exception {
        Path file=Path.of("src/main/res/values/strings.xml");
        if(!Files.isRegularFile(file))file=Path.of("app").resolve(file);
        var factory=DocumentBuilderFactory.newInstance();
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl",true);
        var nodes=factory.newDocumentBuilder().parse(file.toFile()).getElementsByTagName("string");
        var commands=new HashMap<String,String>();
        for(int i=0;i<nodes.getLength();i++) {
            var node=nodes.item(i);
            commands.put(node.getAttributes().getNamedItem("name").getNodeValue(),node.getTextContent());
        }
        var places=VoiceCommand.parse(commands.get("board_nearby"));
        assertEquals(IN_APP,places.action());
        assertEquals("maps",places.appName());
        assertFalse(places.payload().isBlank());
        var trip=VoiceCommand.parse(commands.get("board_route_sample"));
        assertEquals(NAVIGATE,trip.action());
        assertFalse(trip.payload().isBlank());
        assertEquals(NEXT,VoiceCommand.parse(commands.get("board_song_sample")).action());
    }
}
