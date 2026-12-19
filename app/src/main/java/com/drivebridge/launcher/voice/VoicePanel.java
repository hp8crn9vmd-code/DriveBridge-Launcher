package com.drivebridge.launcher.voice;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.WindowManager;
import com.drivebridge.launcher.R;
import com.drivebridge.launcher.ui.Ui;
import android.speech.*;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import com.drivebridge.launcher.core.VoiceCommand;
import com.drivebridge.launcher.core.NavigationPlan;
import java.util.function.Function;
import java.util.List;
import java.util.function.Consumer;

/** One visible push-to-talk session. Closing it invalidates every pending callback. */
public final class VoicePanel {
    public static final int MIC=4712;
    private final Activity owner;
    private final Consumer<VoiceCommand> execute;
    private final Function<VoiceCommand,NavigationPlan.Result> resolve;
    private final Consumer<NavigationPlan> navigate;
    private NavigationPlan mapReview;
    private final VoiceWorker worker=new VoiceWorker();
    private AlertDialog dialog;
    private SpeechRecognizer recognizer;
    private TextView state,review;
    private final Handler timer=new Handler(Looper.getMainLooper());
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

    public VoicePanel(Activity owner,Consumer<VoiceCommand> execute,
                      Function<VoiceCommand,NavigationPlan.Result> resolve,Consumer<NavigationPlan> navigate) {
        this.resolve=resolve;
        this.navigate=navigate;
        this.owner=owner;
        this.execute=execute;
        language=owner.getSharedPreferences("dashboard",0).getString("voice_language","ar-JO");
    }

    public void close() {
        invalidate();
        if(dialog!=null)dialog.dismiss();
        dialog=null;
    }
    public void destroy() { close(); worker.close(); }

    private void invalidate() {
        turn.cancel();
        mapReview=null;
        if(review!=null) {
            review.setVisibility(View.GONE);
            review.setText("");
        }
        stopWork();
    }

    private void stopWork() {
        timer.removeCallbacksAndMessages(null);
        feedback.cancel();
        worker.cancel();
        if(recognizer!=null){
            SpeechRecognizer old=recognizer;
            recognizer=null;
            try { old.destroy(); } catch(RuntimeException ignored) { }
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
        b.setMinWidth(0);
        b.setMinimumWidth(Ui.dp(owner,48));
        b.setMinHeight(Ui.dp(owner,48));
        b.setMinimumHeight(Ui.dp(owner,48));
        var bg=new android.graphics.drawable.StateListDrawable();
        bg.addState(new int[]{android.R.attr.state_pressed},shape(0xff157ea9,14));
        bg.addState(new int[]{android.R.attr.state_focused},shape(0xff24547a,14));
        bg.addState(new int[]{},shape("Run".equals(text)?0xff006b9a:0xff233551,14));
        b.setBackground(bg);
        b.setAllCaps(false);
        b.setPadding(Ui.dp(owner,10),Ui.dp(owner,6),Ui.dp(owner,10),Ui.dp(owner,6));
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
        state.setTextColor(0xff9ae4ff);
        state.setPadding(pad/2,0,pad/2,pad/3);
        state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(state);
        review=new TextView(context);
        review.setTextSize(19);
        review.setTextColor(0xffffffff);
        review.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        review.setGravity(android.view.Gravity.START);
        review.setPadding(pad/2,0,pad/2,pad/3);
        review.setVisibility(View.GONE);
        review.setSaveEnabled(false);
        review.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        body.addView(review);
        input=new EditText(context);
        input.setHint("Navigate to a street or open an app");
        input.setTextColor(0xffffffff);
        input.setHintTextColor(0xffb4c8df);
        input.setTextSize(18);
        input.setSingleLine();
        input.setTextDirection(View.TEXT_DIRECTION_FIRST_STRONG);
        input.setMinHeight(Ui.dp(owner,48));
        input.setImeOptions(EditorInfo.IME_ACTION_GO|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        input.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        input.setSaveEnabled(false);
        body.addView(input);
        var actions=new VoiceActions(context);
        body.addView(actions,new LinearLayout.LayoutParams(-1,-2));
        run=button(actions.review,"Run",this::submit);
        button(actions.review,"Cancel",this::close);
        button(actions.tools,"Arabic",()->listen("ar-JO"));
        button(actions.tools,"English",()->listen("en-US"));
        button(actions.tools,"Examples",()->{
            invalidate();
            run.setText("Run");
            state.setText("Navigate to Main Street • Search in Maps for coffee • Open apps");
        });
        input.setOnEditorActionListener((v,id,e)->{
            // Repeated Go/Enter must not confirm a proposal shown by an earlier key event.
            if(id==EditorInfo.IME_ACTION_GO){submitFromEditor();return true;}
            if(e!=null && e.getKeyCode()==android.view.KeyEvent.KEYCODE_ENTER){
                if(e.getAction()==android.view.KeyEvent.ACTION_UP)submitFromEditor();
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
        TextView nanoStatus=new TextView(context);
        nanoStatus.setTextSize(12);
        nanoStatus.setTextColor(0xffb4c8df);
        nanoStatus.setGravity(android.view.Gravity.CENTER);
        body.addView(nanoStatus);
        ScrollView scroll=new ScrollView(context);
        scroll.addView(body);
        dialog=builder.setView(scroll).create();
        dialog.setOnDismissListener(d->{if(d==dialog){invalidate();dialog=null;}});
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                |WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.getWindow().setBackgroundDrawable(shape(0xff101e34,20));
        dialog.show();
        var metrics=owner.getWindowManager().getCurrentWindowMetrics();
        var bars=metrics.getWindowInsets().getInsets(android.view.WindowInsets.Type.systemBars()
                |android.view.WindowInsets.Type.displayCutout());
        int available=metrics.getBounds().width()-bars.left-bars.right-Ui.dp(owner,24);
        if(available>0)dialog.getWindow().setLayout(Math.min(Ui.dp(owner,640),available),-2);
        NanoSetup.attach(nanoStatus);
        input.requestFocus();
        state.setText(start?"Choose a language or type a command."
                :"Microphone access denied. Type a command or tap a language to retry.");
        if(start && owner.checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED)
            listen(language);
    }

    private void listen(String tag) { listen(tag,null); }

    private void speechFailed(long token,int code) {
        if(!live(token))return;
        turn.stopListening(token);
        stopWork();
        if(turn.awaitingReview()) {
            state.setText("Voice confirmation unavailable. Review or cancel below.");
            return;
        }
        state.setText(code==SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED
                || code==SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE
                ?"Install the offline language or type a command."
                :"Speech unavailable or unclear. Retry or type a command.");
    }

    private void listen(String tag,VoiceCommand route) {
        if(route==null) {
            invalidate();
            run.setText("Run");
            language=tag;
            owner.getSharedPreferences("dashboard",0).edit().putString("voice_language",tag).apply();
        } else {
            if(!turn.reviewing(turn.token(),route))return;
            turn.stopListening(turn.token());
            stopWork();
        }
        if(owner.checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED) {
            if(route!=null){speechFailed(turn.token(),0);return;}
            close();
            owner.requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},MIC);
            return;
        }
        if(route==null)input.setText("");
        long token=turn.token();
        try {
            if(!SpeechRecognizer.isOnDeviceRecognitionAvailable(owner)){
                speechFailed(token,0);
                return;
            }
            recognizer=SpeechRecognizer.createOnDeviceSpeechRecognizer(owner);
            recognizer.setRecognitionListener(new RecognitionListener(){
                public void onReadyForSpeech(Bundle b){if(live(token))state.setText(route==null?"Listening • "+tag:"Say Confirm or Cancel • "+tag);}
                public void onBeginningOfSpeech(){}
                public void onRmsChanged(float f){}
                public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){if(live(token))state.setText("Recognizing…");}
                public void onError(int code){speechFailed(token,code);}
                public void onResults(Bundle data){
                    if(!live(token))return;
                    List<String> lines=data==null?null:data.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    if(lines==null || lines.isEmpty() || lines.get(0)==null || lines.get(0).isBlank()){
                        onError(SpeechRecognizer.ERROR_NO_MATCH);
                        return;
                    }
                    if(route!=null){
                        if(!turn.reviewing(token,route))return;
                        if(VoiceCommand.confirmed(lines.get(0)))dispatch(turn.take(token));
                        else close();
                        return;
                    }
                    VoiceCommand heard = VoiceCommand.parse(lines.get(0));
                    if (heard.action() == VoiceCommand.Action.PHONE_REVIEW) {
                        reviewPhone(heard);
                        return;
                    }
                    input.setText(lines.get(0));
                    submit(true);
                }
                public void onPartialResults(Bundle b){}
                public void onEvent(int i,Bundle b){}
            });
            state.setText("Starting on-device speech • "+tag);
            timer.postDelayed(()->speechFailed(token,SpeechRecognizer.ERROR_SPEECH_TIMEOUT),
                    route==null?15000:8000);
            recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE,tag)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true));
        } catch(RuntimeException failure) {
            speechFailed(token,0);
        }
    }

    private void submitFromEditor() {
        if(!turn.awaitingReview())submit();
    }

    private void submit(){submit(false);}

    private void showReview(VoiceCommand command,boolean model,boolean spoken) {
        NavigationPlan plan=null;
        if(NavigationPlan.handles(command)) {
            var result=resolve.apply(command);
            if(result.plan()==null){state.setText(result.error());return;}
            plan=result.plan();
            if(model && plan.place()!=null) {
                state.setText("For a saved address, say Navigate to Home or Navigate to Work.");
                return;
            }
        }
        if(!turn.offer(turn.token(),command))return;
        mapReview=plan;
        boolean route=command.action()==VoiceCommand.Action.NAVIGATE;
        boolean phone=command.action()==VoiceCommand.Action.PHONE_REVIEW;
        String action=phone?owner.getString(R.string.phone_review)
                :plan!=null?plan.prompt():command.action().name().replace('_',' ')+"?";
        String payload=plan!=null?plan.query():command.payload();
        state.setText((model?"Nano • ":"")+action);
        review.setText(payload);
        review.setVisibility(payload.isEmpty()?View.GONE:View.VISIBLE);
        var controller=input.getWindowInsetsController();
        if(controller!=null)controller.hide(android.view.WindowInsets.Type.ime());
        run.setText(phone?owner.getString(R.string.phone_review_button):plan==null?"Confirm":plan.button());
        if(spoken && route)readRoute(command);
    }

    private void reviewPhone(VoiceCommand command) {
        input.setText(""); // The text watcher invalidates every previous proposal and stops listening.
        showReview(command, false, false);
    }

    private void submit(boolean spoken) {
        if(!live(turn.token()))return;
        VoiceCommand accepted=turn.take(turn.token());
        if(accepted!=null){dispatch(accepted);return;}
        String text=input.getText().toString().trim();
        if(text.isEmpty() || text.length()>160){state.setText("Enter a short command.");return;}
        VoiceCommand command=VoiceCommand.parse(text);
        if(command.action()==VoiceCommand.Action.PHONE_REVIEW) {
            reviewPhone(command);
        } else if(command.action()==VoiceCommand.Action.NAVIGATE){
            invalidate();
            showReview(command,false,spoken);
        } else if(command.action()!=VoiceCommand.Action.UNKNOWN)dispatch(command);
        else infer(text,spoken);
    }

    private void dispatch(VoiceCommand command) {
        NavigationPlan approved=mapReview;
        close();
        if(approved!=null) {
            if(approved.command()==command)navigate.accept(approved);
        } else execute.accept(command);
    }

    private void readRoute(VoiceCommand command) {
        long pending=turn.token();
        boolean directions=mapReview.kind()==NavigationPlan.Kind.DIRECTIONS;
        String destination=mapReview.query();
        String prompt=language.startsWith("ar")
                ?(directions?"الوجهة ":"عرض العنوان في الخريطة ")+destination+". قل تأكيد أو إلغاء."
                :(directions?"Navigate to ":"Show address on map ")+destination+"? Say confirm or cancel.";
        feedback.say(owner,language,prompt,complete->{
            if(!live(pending) || !turn.reviewing(pending,command))return;
            if(!complete) {
                state.setText("Readback unavailable. Review or cancel below.");
                return;
            }
            timer.postDelayed(()->{
                if(live(pending) && turn.reviewing(pending,command))listen(language,command);
            },400);
        });
    }

    private void infer(String text,boolean spoken) {
        invalidate();
        long token=turn.token();
        run.setText("Run");
        state.setText("Understanding command…");
        worker.submit(()->{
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
                        else showReview(result.command(),true,spoken);
                    }
                }
            });
        });
    }
}
