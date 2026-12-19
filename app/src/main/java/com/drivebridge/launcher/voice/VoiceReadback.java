package com.drivebridge.launcher.voice;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import java.util.Locale;
import java.util.function.Consumer;

/** Speak only with an installed offline voice. A failed readback cannot open a confirmation mic. */
final class VoiceReadback {
    private final Handler main=new Handler(Looper.getMainLooper());
    private TextToSpeech speech;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private int epoch;

    void cancel(){
        epoch++;
        main.removeCallbacksAndMessages(null);
        TextToSpeech old=speech;
        speech=null;
        if(old!=null) {
            try { old.stop(); } catch(RuntimeException ignored) { }
            try { old.shutdown(); } catch(RuntimeException ignored) { }
        }
        if(audio!=null && focus!=null) {
            try { audio.abandonAudioFocusRequest(focus); } catch(RuntimeException ignored) { }
        }
        focus=null;
        audio=null;
    }

    private boolean acquire(Context context,Runnable interrupted) {
        audio=context.getSystemService(AudioManager.class);
        if(audio==null)return false;
        var attributes=new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANT)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build();
        if(speech.setAudioAttributes(attributes)!=TextToSpeech.SUCCESS)return false;
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attributes)
                .setOnAudioFocusChangeListener(change->{
                    if(change<0)interrupted.run();
                },main).build();
        return audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
    }

    void say(Context context,String tag,String text,Consumer<Boolean> done){
        cancel();
        int token=epoch;
        Consumer<Boolean> finish=complete->{
            if(token!=epoch)return;
            cancel();
            done.accept(complete);
        };
        Runnable failed=()->finish.accept(false);
        main.postDelayed(failed,12000);
        try {
            speech=new TextToSpeech(context.getApplicationContext(),status->main.post(()->{
                if(token!=epoch)return;
                try {
                    if(status!=TextToSpeech.SUCCESS){failed.run();return;}
                    Locale locale=Locale.forLanguageTag(tag);
                    Voice chosen=null;
                    var voices=speech.getVoices();
                    if(voices!=null)for(Voice v:voices){
                        if(v.isNetworkConnectionRequired() || !v.getLocale().getLanguage().equals(locale.getLanguage())
                                || v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))continue;
                        chosen=v;
                        if(v.getLocale().equals(locale))break;
                    }
                    if(chosen==null || speech.setVoice(chosen)!=TextToSpeech.SUCCESS){failed.run();return;}
                    var listener=new UtteranceProgressListener(){
                        public void onStart(String id){}
                        public void onDone(String id){main.post(()->finish.accept(true));}
                        public void onError(String id){main.post(failed);}
                        @Override public void onStop(String id,boolean interrupted){main.post(failed);}
                    };
                    if(speech.setOnUtteranceProgressListener(listener)!=TextToSpeech.SUCCESS
                            || !acquire(context,failed)
                            || speech.speak(text,TextToSpeech.QUEUE_FLUSH,null,"review")!=TextToSpeech.SUCCESS)
                        failed.run();
                }catch(RuntimeException unavailable){failed.run();}
            }));
        }catch(RuntimeException unavailable){failed.run();}
    }
}
