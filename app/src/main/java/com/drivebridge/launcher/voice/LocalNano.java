package com.drivebridge.launcher.voice;

import com.google.mlkit.genai.common.FeatureStatus;
import com.google.mlkit.genai.prompt.Generation;
import com.google.mlkit.genai.prompt.java.GenerativeModelFutures;
import com.drivebridge.launcher.core.VoiceCommand;
import java.util.concurrent.TimeUnit;

/** Worker only. No cloud fallback or installed-app inventory in the prompt. */
final class LocalNano {
    enum State { READY, OFFLINE, FAILED }
    record Result(State state,VoiceCommand command) {}
    static Result run(String text) {
        try {
            var model=Generation.INSTANCE.getClient();
            try {
                var client=GenerativeModelFutures.from(model);
                int status=client.checkStatus().get(10,TimeUnit.SECONDS);
                if(status!=FeatureStatus.AVAILABLE)return new Result(State.OFFLINE,null);
                if(android.os.Build.VERSION.SDK_INT<34)return new Result(State.OFFLINE,null);
                String answer=CommandAgent.suggest(model,text);
                return new Result(State.READY,VoiceCommand.reviewed(text,answer));
            } finally { model.close(); }
        } catch(InterruptedException stopped) {
            Thread.currentThread().interrupt();
        } catch(Exception | LinkageError unavailable) {
            return new Result(State.FAILED,null);
        }
        return new Result(State.FAILED,null);
    }
}
