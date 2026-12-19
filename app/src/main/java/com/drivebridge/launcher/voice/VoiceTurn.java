package com.drivebridge.launcher.voice;

import com.drivebridge.launcher.core.VoiceCommand;

/** Main-thread ownership of speech callbacks and one pending confirmation. */
final class VoiceTurn {
    private long revision;
    private VoiceCommand pending;

    long token() { return revision; }
    boolean current(long token) { return token==revision; }

    void cancel() {
        revision++;
        pending=null;
    }

    boolean offer(long token, VoiceCommand command) {
        if(!current(token) || pending!=null || command==null ||
                command.action()==VoiceCommand.Action.UNKNOWN)return false;
        pending=command;
        return true;
    }

    boolean reviewing(long token, VoiceCommand command) {
        return current(token) && command!=null && pending==command;
    }

    boolean awaitingReview() { return pending!=null; }

    /** Keep the visible review on a failed second listen. Retire the old recognizer token. */
    void stopListening(long token) {
        if(current(token))revision++;
    }

    VoiceCommand take(long token) {
        if(!current(token) || pending==null)return null;
        VoiceCommand accepted=pending;
        cancel();
        return accepted;
    }
}
