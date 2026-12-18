package com.drivebridge.launcher.voice;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Future;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Called by the UI thread. Keep only the latest request if inference is slow to stop. */
final class VoiceWorker implements AutoCloseable {
    private final ThreadPoolExecutor executor=new ThreadPoolExecutor(
            1,1,30,TimeUnit.SECONDS,new ArrayBlockingQueue<>(1),
            task->new Thread(task,"LauncherVoice"));
    private Future<?> current;

    VoiceWorker() { executor.allowCoreThreadTimeOut(true); }

    void submit(Runnable request) {
        if(executor.isShutdown())return;
        cancel();
        current=executor.submit(request);
    }

    void cancel() {
        if(current==null)return;
        current.cancel(true);
        current=null;
        executor.purge();
    }

    @Override public void close() {
        cancel();
        executor.shutdownNow();
    }
}
