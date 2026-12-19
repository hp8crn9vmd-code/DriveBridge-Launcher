package com.drivebridge.launcher.voice;

import com.google.mlkit.genai.common.DownloadCallback;
import com.google.mlkit.genai.common.FeatureStatus;
import android.widget.TextView;
import java.util.concurrent.TimeUnit;

/** One system-managed request across dialog recreation. Never block speech or retain an Activity. */
final class NanoSetup {
    private static final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
    private static java.lang.ref.WeakReference<TextView> target;
    private static final NanoRequest gate=new NanoRequest();
    private static String status="Checking";

    private NanoSetup() {}

    static void attach(TextView label) {
        target=new java.lang.ref.WeakReference<>(label);
        if(android.os.Build.VERSION.SDK_INT<34){display("Unavailable • Direct commands active",false);return;}
        long token=gate.begin();
        if(token==0){display(status,false);return;}
        display("Checking",false);
        new Thread(()->prepare(token),"NanoSetup").start();
    }

    private static void display(String message,boolean retry) {
        status=message;
        TextView label=target.get();
        if(label==null)return;
        label.setText("Gemini Nano · "+message+(retry?" · Tap to retry":""));
        label.setMinHeight(retry?com.drivebridge.launcher.ui.Ui.dp(label.getContext(),48):0);
        label.setOnClickListener(retry?v->attach((TextView)v):null);
        label.setFocusable(retry);
        label.setClickable(retry);
    }

    private static void progress(long token,String message) {
        main.post(()->{if(gate.active(token))display(message,false);});
    }

    private static void prepare(long token) {
        String outcome="Setup paused";
        boolean retry=true;
        try {
            var model=com.google.mlkit.genai.prompt.Generation.INSTANCE.getClient();
            try {
                var client=com.google.mlkit.genai.prompt.java.GenerativeModelFutures.from(model);
                int state=client.checkStatus().get(15,TimeUnit.SECONDS);
                if(state==FeatureStatus.DOWNLOADABLE) {
                    progress(token,"Requesting download");
                    var request=client.download(new DownloadCallback(){
                        private long last=-1;
                        @Override public void onDownloadStarted(long bytes){
                            progress(token,"Downloading");
                        }
                        @Override public void onDownloadProgress(long bytes){
                            long mb=bytes/1048576;
                            if(mb<=last)return;
                            last=mb;
                            progress(token,"Downloading · "+mb+" MB");
                        }
                    });
                    try { request.get(60,TimeUnit.MINUTES); }
                    finally { if(!request.isDone())request.cancel(false); }
                    state=client.checkStatus().get(15,TimeUnit.SECONDS);
                }
                if(state==FeatureStatus.AVAILABLE){outcome="Ready";retry=false;}
                else if(state==FeatureStatus.DOWNLOADING)outcome="Downloading via AICore";
                else if(state==FeatureStatus.UNAVAILABLE){outcome="Unavailable • Direct commands active";retry=false;}
            } finally { model.close(); }
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch(Exception | LinkageError unavailable) {
            // Keep the local parser usable even when AICore is missing.
        } finally {
            String result=outcome;
            boolean allowRetry=retry;
            main.post(()->{if(gate.finish(token))display(result,allowRetry);});
        }
    }
}
