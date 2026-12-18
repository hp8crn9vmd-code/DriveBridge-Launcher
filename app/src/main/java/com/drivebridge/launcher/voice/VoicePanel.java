package com.drivebridge.launcher.voice;

import com.google.mlkit.genai.common.DownloadCallback;
import com.google.mlkit.genai.common.FeatureStatus;
import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.speech.*;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import com.drivebridge.launcher.core.VoiceCommand;
import java.util.List;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** One visible push-to-talk session. Closing it invalidates every pending callback. */
public final class VoicePanel {
    public static final int MIC=4712;
    private final Activity owner;
    private final Consumer<VoiceCommand> execute;
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    private Future<?> work;
    private AlertDialog dialog;
    private SpeechRecognizer recognizer;
    private TextView state;
    private EditText input;
    private Button run;
    private final VoiceTurn turn=new VoiceTurn();
    private String language;
    private final VoiceReadback feedback=new VoiceReadback();

    private android.graphics.drawable.GradientDrawable shape(int color,int radius){
        var bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(radius*owner.getResources().getDisplayMetrics().density);
        return bg;
    }

    public VoicePanel(Activity owner,Consumer<VoiceCommand> execute) {
        this.owner=owner;
        this.execute=execute;
        language=owner.getSharedPreferences("dashboard",0).getString("voice_language","ar-JO");
    }

    public void close() {
        invalidate();
        if(dialog!=null)dialog.dismiss();
        dialog=null;
    }
    public void destroy() { close(); worker.shutdownNow(); }

    private void invalidate() {
        turn.cancel();
        feedback.cancel();
        if(work!=null)work.cancel(true);
        work=null;
        if(recognizer!=null){
            SpeechRecognizer old=recognizer;
            recognizer=null;
            old.destroy();
        }
    }

    private boolean live(long token) {
        return turn.current(token) && dialog!=null && dialog.isShowing()
                && !owner.isFinishing() && !owner.isDestroyed();
    }

    private Button button(LinearLayout row,String text,Runnable task) {
        Button b=new Button(row.getContext());
        b.setText(text);
        b.setTextColor(0xffffffff);
        b.setTextSize(15);
        b.setMinHeight(0);
        b.setMinimumHeight(Math.round(48*owner.getResources().getDisplayMetrics().density));
        var bg=new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed},shape(0xff157ea9,14));
        bg.addState(new int[]{android.R.attr.state_focused},shape(0xff24547a,14));
        bg.addState(new int[]{},shape("Run".equals(text)?0xff006b9a:0xff233551,14));
        b.setBackground(bg);
        b.setAllCaps(false);
        b.setOnClickListener(v->task.run());
        var lp=new LinearLayout.LayoutParams(0,-2,1);
        int margin=Math.round(3*owner.getResources().getDisplayMetrics().density);
        lp.setMargins(margin,margin,margin,margin);
        row.addView(b,lp);
        return b;
    }

    /** One system-managed request across dialog recreation. Never block speech or retain an Activity. */
    private static final class NanoSetup {
        private static final android.os.Handler main=new android.os.Handler(android.os.Looper.getMainLooper());
        private static java.lang.ref.WeakReference<TextView> target;
        private static boolean busy;
        private static String status="Checking";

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

    public void show(boolean start) {
        close();
        AlertDialog.Builder builder=new AlertDialog.Builder(owner);
        var context=builder.getContext();
        LinearLayout body=new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad=Math.round(14*owner.getResources().getDisplayMetrics().density);
        body.setPadding(pad,pad,pad,pad);
        state=new TextView(context);
        state.setTextSize(16);
        state.setTextColor(0xff9ae4ff);
        state.setPadding(pad/2,0,pad/2,pad/3);
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(state);
        input=new EditText(context);
        input.setHint("Navigate to a street or open an app");
        input.setTextColor(0xffffffff);
        input.setHintTextColor(0xffb4c8df);
        input.setTextSize(18);
        input.setSingleLine();
        input.setImeOptions(EditorInfo.IME_ACTION_GO|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSaveEnabled(false);
        body.addView(input);
        LinearLayout row=new LinearLayout(context);
        body.addView(row);
        button(row,"Arabic",()->listen("ar-JO"));
        button(row,"English",()->listen("en-US"));
        run=button(row,"Run",this::submit);
        input.setOnEditorActionListener((v,id,e)->{
            if(id==EditorInfo.IME_ACTION_GO){submit();return true;}
            if(e!=null && e.getKeyCode()==android.view.KeyEvent.KEYCODE_ENTER){
                if(e.getAction()==android.view.KeyEvent.ACTION_UP)submit();
                return true;
            }
            return false;});
        input.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable s){
                invalidate();
                run.setText("Run");

                state.setText("Local commands • Run to submit");
            }
        });
        LinearLayout tools=new LinearLayout(context);
        body.addView(tools);
        button(tools,"Examples",()->{invalidate();run.setText("Run");state.setText("Navigate to Main Street • Search in Maps for coffee • Open apps");});


        button(tools,"Cancel",this::close);
        TextView nanoStatus=new TextView(context);
        nanoStatus.setTextSize(12);
        nanoStatus.setTextColor(0xffb4c8df);
        nanoStatus.setGravity(android.view.Gravity.CENTER);
        body.addView(nanoStatus);
        ScrollView scroll=new ScrollView(context);
        scroll.addView(body);
        dialog=builder.setView(scroll).create();
        dialog.setOnDismissListener(d->{if(d==dialog){invalidate();dialog=null;}});
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.getWindow().setBackgroundDrawable(shape(0xff101e34,20));
        dialog.show();
        NanoSetup.attach(nanoStatus);
        input.requestFocus();
        state.setText("Choose a language for on-device speech, or type a command.");
        if(start && owner.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
            listen(language);
    }

    private void listen(String tag) { listen(tag,null); }

    private void listen(String tag,VoiceCommand route) {
        invalidate();
        run.setText("Run");

        language=tag;
        owner.getSharedPreferences("dashboard",0).edit().putString("voice_language",tag).apply();
        if(!SpeechRecognizer.isOnDeviceRecognitionAvailable(owner)){
            state.setText("On-device speech unavailable. Type a command or install speech support.");
            return;
        }
        if(owner.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            close();
            owner.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
            return;
        }
        if(route==null)input.setText("");
        else {turn.offer(turn.token(),route);run.setText("Start");}
        long token=turn.token();
        try {
            recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(owner);
            recognizer.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){if(live(token))state.setText(route==null?"Listening • "+tag:"Say Start or Cancel • "+tag);}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float f){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){if(live(token))state.setText("Recognizing…");}
                public void onError(int code){
                    if(!live(token))return;
                    invalidate();
                    run.setText("Run");
                    state.setText(code==12 || code==13?"Install the offline speech language or type a command."
                            :"Speech unavailable or unclear. Tap a language to retry, or type.");
                }
                public void onResults(Bundle data){
                    if(!live(token))return;
                    List<String> lines=data==null?null:data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(lines==null || lines.isEmpty()){onError(7);return;}
                    if(route!=null){
                        if(!turn.reviewing(token,route))return;
                        if(VoiceCommand.confirmed(lines.get(0)))dispatch(turn.take(token));
                        else close();
                        return;
                    }
                    input.setText(lines.get(0));
                    submit(true);
                }
                public void onPartialResults(Bundle b){}
                public void onEvent(int i,Bundle b){}
            });
            state.setText("Starting on-device speech • "+tag);
            recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,tag)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true));
        } catch(RuntimeException failure) {
            invalidate();
            run.setText("Run");
            state.setText("Speech service unavailable. Type a command.");
        }
    }

    private void submit(){submit(false);}

    private void submit(boolean spoken) {
        if(!live(turn.token()))return;
        VoiceCommand accepted=turn.take(turn.token());
        if(accepted!=null){dispatch(accepted);return;}
        String text=input.getText().toString().trim();
        if(text.isEmpty() || text.length()>160){state.setText("Enter a short command.");return;}
        VoiceCommand command=VoiceCommand.parse(text);
        if(command.action()==VoiceCommand.Action.NAVIGATE){
            invalidate();
            if(!turn.offer(turn.token(),command))return;
            state.setText("Start driving directions in Google Maps?");
            input.setSelection(input.length());
            run.setText("Start");
            if(spoken)readRoute(command);
        } else if(command.action()!=VoiceCommand.Action.UNKNOWN)dispatch(command);
        else infer(text,spoken);
    }

    private void dispatch(VoiceCommand command) {
        close();
        execute.accept(command);
    }

    private void readRoute(VoiceCommand command) {
        long pending=turn.token();
        String prompt=language.startsWith("ar")
                ?"الوجهة "+command.payload()+". قل ابدأ أو إلغاء."
                :"Navigate to "+command.payload()+"? Say start or cancel.";
        feedback.say(owner,language,prompt,()->input.postDelayed(()->{
            if(live(pending) && turn.reviewing(pending,command))listen(language,command);
        },400));
    }

    private void infer(String text,boolean spoken) {
        invalidate();
        long token=turn.token();
        run.setText("Run");

        state.setText("Understanding command…");
        work=worker.submit(()->{
            LocalNano.Result result=LocalNano.run(text);
            owner.runOnUiThread(()->{
                if(!live(token))return;
                switch(result.state()){
                    case OFFLINE -> state.setText("Direct commands available. Try Navigate to followed by an address.");
                    case FAILED -> state.setText("Try a direct command such as Open apps.");
                    case READY -> {
                        if(result.command()==null)state.setText("Gemini Nano ready on this device.");
                        else if(result.command().action()==VoiceCommand.Action.UNKNOWN)
                            state.setText("Command unclear. Try Open apps or Open maps.");
                        else {
                            VoiceCommand proposal=result.command();
                            if(!turn.offer(token,proposal))return;
                            boolean trip=proposal.action()==VoiceCommand.Action.NAVIGATE;
                            String action=proposal.action()==VoiceCommand.Action.IN_APP?"SEARCH MAPS":
                                    proposal.action().name().replace('_',' ');
                            String arg=proposal.payload();
                            state.setText("Nano • "+action+(arg.isEmpty()?"":" • "+arg));
                            run.setText(trip?"Start":"Confirm");
                            if(spoken && trip)readRoute(proposal);
                        }
                    }
                }
            });
        });
    }
}
