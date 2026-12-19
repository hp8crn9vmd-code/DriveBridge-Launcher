package com.drivebridge.launcher.voice;

/** Action labels must fit before they can share a row. All sizes use the same pixel units. */
final class VoiceLayout {
    private VoiceLayout() {}

    record Rows(boolean oneRow,boolean stackReview,boolean stackTools) {}

    static Rows rows(int available,int reviewCell,int toolCell) {
        return new Rows(available>=2*reviewCell+3*toolCell,
                available<2*reviewCell,available<3*toolCell);
    }
}
