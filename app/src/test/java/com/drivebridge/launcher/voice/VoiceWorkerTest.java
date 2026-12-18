package com.drivebridge.launcher.voice;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import static org.junit.Assert.*;

public class VoiceWorkerTest {
    @Test public void stalledProviderDoesNotAccumulateCommands() throws Exception {
        var started=new CountDownLatch(1);
        var release=new CountDownLatch(1);
        var done=new CountDownLatch(1);
        var stale=new AtomicInteger();
        try(var worker=new VoiceWorker()) {
            worker.submit(()->{
                started.countDown();
                while(release.getCount()!=0) {
                    try { release.await(); }
                    catch(InterruptedException ignored) { /* simulate a slow provider */ }
                }
            });
            try {
                assertTrue(started.await(3,TimeUnit.SECONDS));
                for(int i=0;i<1000;i++)worker.submit(stale::incrementAndGet);
                worker.submit(done::countDown);
            } finally { release.countDown(); }
            assertTrue(done.await(3,TimeUnit.SECONDS));
            assertEquals(0,stale.get());
        }
    }

    @Test public void closeIsIdempotentAndDoesNotRestart() throws Exception {
        var worker=new VoiceWorker();
        worker.close();
        worker.close();
        var called=new CountDownLatch(1);
        worker.submit(called::countDown);
        assertFalse(called.await(100,TimeUnit.MILLISECONDS));
    }
}
