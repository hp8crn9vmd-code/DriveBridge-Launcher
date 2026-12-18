package com.drivebridge.launcher.voice;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.Locale;

/** Use an installed offline voice. Stop playback before listening for approval. */
final class VoiceReadback {
    private final Handler main=new Handler(Looper.getMainLooper());
    private TextToSpeech speech;
    private int epoch;

    void cancel(){
        epoch++;
        main.removeCallbacksAndMessages(null);
        if(speech!=null){
            speech.stop();
            speech.shutdown();
            speech=null;
        }
    }

    void say(Context context,String tag,String text,Runnable done){
        cancel();
        int token=epoch;
        Runnable finish=()->{if(token==epoch){cancel();done.run();}};
        main.postDelayed(finish,12000);
        try {
            speech=new TextToSpeech(context.getApplicationContext(),status->main.post(()->{
                if(token!=epoch)return;
                try {
                    if(status!=TextToSpeech.SUCCESS){finish.run();return;}
                    Locale locale=Locale.forLanguageTag(tag);
                    Voice chosen=null;
                    var voices=speech.getVoices();
                    if(voices!=null)for(Voice v:voices){
                        if(v.isNetworkConnectionRequired() || !v.getLocale().getLanguage().equals(locale.getLanguage())
                                || v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))continue;
                        chosen=v;
                        if(v.getLocale().equals(locale))break;
                    }
                    if(chosen==null || speech.setVoice(chosen)!=TextToSpeech.SUCCESS){finish.run();return;}
                    speech.setOnUtteranceProgressListener(new UtteranceProgressListener(){
                        public void onStart(String id){}
                        public void onDone(String id){main.post(finish);}
                        public void onError(String id){main.post(finish);}
                    });
                    if(speech.speak(text,TextToSpeech.QUEUE_FLUSH,null,"review")!=TextToSpeech.SUCCESS)finish.run();
                }catch(RuntimeException unavailable){finish.run();}
            }));
        }catch(RuntimeException unavailable){finish.run();}
    }
}
