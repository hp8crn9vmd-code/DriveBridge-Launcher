package com.drivebridge.launcher.core;

import org.junit.Test;
import static org.junit.Assert.*;

public class SessionReadTest {
    @Test public void stoppedUpdateCannotAnnounceOnRestart() {
        var updates=new SessionRead();
        var before=updates.begin(4);
        updates.invalidate();
        assertFalse(updates.complete(before,4,true));
        var after=updates.begin(5);
        assertFalse(updates.complete(before,5,true));
        assertTrue(updates.complete(after,5,true));
        assertFalse(updates.complete(after,5,true));
    }

    @Test public void hiddenAndWrongSessionResultsStayConsumed() {
        var reads=new SessionRead();
        var ticket=reads.begin(6);
        assertFalse(reads.complete(ticket,7,true));
        assertFalse(reads.complete(ticket,6,true));
        var hidden=reads.begin(7);
        assertFalse(reads.complete(hidden,7,false));
        assertFalse(reads.complete(hidden,7,true));
    }

    @Test public void mediaCommandSupersedesOlderPoll() {
        var reads=new SessionRead();
        var before=reads.begin(7);
        reads.invalidate();
        var stale=reads.begin(7);
        var latest=reads.begin(7);
        assertFalse(reads.complete(before,7,true));
        assertFalse(reads.complete(stale,7,true));
        assertTrue(reads.complete(latest,7,true));
        assertFalse(reads.complete(latest,7,true));
    }

    @Test public void sameAppCanRestartWithoutAcceptingOldHostReply() {
        var launches=new LaunchRequestGate<String>();
        var old=launches.begin(11,"maps");
        assertTrue(launches.invalidate());
        var fresh=launches.begin(12,"maps");
        assertFalse(launches.complete(old,12));
        assertTrue(launches.pending());
        assertTrue(launches.complete(fresh,12));
        assertFalse(launches.complete(old,12));
    }

    @Test public void queuedWeatherLookupIsCanceledEvenIfDemandReturns() {
        var weather=new WeatherWork();
        var old=weather.begin();
        assertFalse(old.canceled());
        weather.invalidate();
        assertTrue(old.canceled());
        assertNull(weather.begin());
        assertFalse(weather.complete(old));
        var fresh=weather.begin();
        assertFalse(fresh.canceled());
        assertFalse(weather.complete(old));
        assertTrue(weather.complete(fresh));
    }
}
