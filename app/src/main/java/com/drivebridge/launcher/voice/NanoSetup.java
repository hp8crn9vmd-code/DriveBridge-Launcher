package com.drivebridge.launcher.voice;

import com.google.mlkit.genai.common.DownloadCallback;
import com.google.mlkit.genai.common.FeatureStatus;
import android.widget.TextView;
import java.util.concurrent.TimeUnit;

/** One system-managed request across dialog recreation. Never block speech or retain an Activity. */
final class NanoSetup {
    private static final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private static java.lang.ref.WeakReference<TextView> target;
    private static boolean busy;
    private static String status="Checking";

    private NanoSetup() {}

    static void attach(TextView label) {
        target=new java.lang.ref.WeakReference<>(label);
        if(busy){ display(status); return; }
        if(android.os.Build.VERSION.SDK_INT<34){ display("Unavailable • Direct commands active"); return; }
        busy=true;
        display("Checking");
        new Thread(NanoSetup::prepare,"NanoSetup").start();
    }

    private static void display(String message) {
        status=message;
        TextView label=target.get();
        if(label!=null)label.setText("Gemini Nano · "+message);
    }

    private static void prepare() {
        String outcome="Setup paused • Reopen to retry";
        try {
            var model=com.google.mlkit.genai.prompt.Generation.INSTANCE.getClient();
            try {
                var client=com.google.mlkit.genai.prompt.java.GenerativeModelFutures.from(model);
                int state=client.checkStatus().get(15,TimeUnit.SECONDS);
                if(state==FeatureStatus.DOWNLOADABLE) {
                    main.post(()->display("Requesting download"));
                    var request=client.download(new DownloadCallback(){
                        private long last=-1;
                        @Override public void onDownloadStarted(long bytes){
                            main.post(()->display("Downloading"));
                        }
                        @Override public void onDownloadProgress(long bytes){
                            long mb=bytes/1048576;
                            if(mb<=last)return;
                            last=mb;
                            main.post(()->display("Downloading · "+mb+" MB"));
                        }
                    });
                    try { request.get(60,TimeUnit.MINUTES); }
                    finally { if(!request.isDone())request.cancel(false); }
                    state=client.checkStatus().get(15,TimeUnit.SECONDS);
                }
                if(state==FeatureStatus.AVAILABLE)outcome="Ready";
                else if(state==FeatureStatus.DOWNLOADING)outcome="Downloading via AICore";
                else if(state==FeatureStatus.UNAVAILABLE)outcome="Unavailable • Direct commands active";
            } finally { model.close(); }
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch(Exception | LinkageError unavailable) {
            // Keep the local parser usable even when AICore is missing.
        } finally {
            String result=outcome;
            main.post(()->{ busy=false; display(result); });
        }
    }
}
