package com.drivebridge.launcher.voice;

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
    private Button run, download;
    private int generation;
    private VoiceCommand proposal;
    private String language;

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
        generation++;
        if(work!=null)work.cancel(true);
        work=null;
        if(recognizer!=null){
            SpeechRecognizer old=recognizer;
            recognizer=null;
            old.destroy();
        }
        proposal=null;
    }

    private boolean live(int token) {
        return token==generation && dialog!=null && dialog.isShowing()
                && !owner.isFinishing() && !owner.isDestroyed();
    }

    private Button button(LinearLayout row,String text,Runnable task) {
        Button b=new Button(row.getContext());
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(v->task.run());
        row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
        return b;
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
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(state);
        input=new EditText(context);
        input.setHint("Open apps, maps, favorites or an app by name");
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
                download.setVisibility(View.GONE);
                state.setText("Local commands • Run to submit");
            }
        });
        LinearLayout tools=new LinearLayout(context);
        body.addView(tools);
        button(tools,"Check Nano",()->infer("",false));
        download=button(tools,"Download",()->infer("",true));
        download.setVisibility(View.GONE);
        button(tools,"Cancel",this::close);
        ScrollView scroll=new ScrollView(context);
        scroll.addView(body);
        dialog=builder.setView(scroll).create();
        dialog.setOnDismissListener(d->{if(d==dialog){invalidate();dialog=null;}});
        dialog.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
        dialog.show();
        input.requestFocus();
        state.setText("Choose a language for on-device speech, or type a command.");
        if(start && owner.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
            listen(language);
    }

    private void listen(String tag) {
        invalidate();
        run.setText("Run");
        download.setVisibility(View.GONE);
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
        input.setText("");
        int token=generation;
        try {
            recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(owner);
            recognizer.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){if(live(token))state.setText("Listening • "+tag);}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float f){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){if(live(token))state.setText("Recognizing…");}
                public void onError(int code){
                    if(!live(token))return;
                    invalidate();
                    state.setText(code==12 || code==13?"Install the offline speech language or type a command."
                            :"Speech unavailable or unclear. Tap a language to retry, or type.");
                }
                public void onResults(Bundle data){
                    if(!live(token))return;
                    List<String> lines=data==null?null:data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(lines==null || lines.isEmpty()){onError(7);return;}
                    input.setText(lines.get(0));
                    submit();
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
            state.setText("Speech service unavailable. Type a command.");
        }
    }

    private void submit() {
        if(proposal!=null){dispatch(proposal);return;}
        String text=input.getText().toString().trim();
        if(text.isEmpty() || text.length()>160){state.setText("Enter a short command.");return;}
        VoiceCommand command=VoiceCommand.parse(text);
        if(command.action()!=VoiceCommand.Action.UNKNOWN)dispatch(command);
        else infer(text,false);
    }

    private void dispatch(VoiceCommand command) {
        close();
        execute.accept(command);
    }

    private void infer(String text,boolean install) {
        invalidate();
        int token=generation;
        run.setText("Run");
        download.setVisibility(View.GONE);
        state.setText(install?"Downloading Gemini Nano…":text.isEmpty()?"Checking Gemini Nano…":"Asking Gemini Nano…");
        work=worker.submit(()->{
            LocalNano.Result result=LocalNano.run(text,install);
            owner.runOnUiThread(()->{
                if(!live(token))return;
                switch(result.state()){
                    case OFFLINE -> state.setText("Gemini Nano unavailable. Try a direct command like Open apps.");
                    case FAILED -> state.setText("Nano request failed. Try Open apps or check AICore.");
                    case DOWNLOADING -> state.setText("Nano download in progress. Check again later.");
                    case DOWNLOAD -> {
                        download.setVisibility(View.VISIBLE);
                        state.setText("Gemini Nano requires a model download. Data charges may apply.");
                    }
                    case READY -> {
                        if(result.command()==null)state.setText("Gemini Nano ready on this device.");
                        else if(result.command().action()==VoiceCommand.Action.UNKNOWN)
                            state.setText("Command unclear. Try Open apps or Open maps.");
                        else {
                            proposal=result.command();
                            state.setText("Gemini Nano suggests: "+proposal.action().name().replace('_',' '));
                            run.setText("Confirm");
                        }
                    }
                }
            });
        });
    }
}
