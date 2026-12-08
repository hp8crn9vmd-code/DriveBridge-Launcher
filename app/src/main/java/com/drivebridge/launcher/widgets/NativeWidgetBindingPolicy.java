package com.drivebridge.launcher.widgets;

/** Exact provider identity is part of a binding, never just an allocated integer. */
final class NativeWidgetBindingPolicy {
    private NativeWidgetBindingPolicy() {}
    static boolean googlePackage(String name) {
        return "com.google.android.apps.bard".equals(name) ||
                "com.google.android.googlequicksearchbox".equals(name);
    }
    static boolean sameBinding(int id, int expectedId, String actualProvider, String expectedProvider) {
        return id > 0 && id == expectedId && actualProvider != null &&
                !actualProvider.isEmpty() && actualProvider.equals(expectedProvider);
    }
    static boolean acceptsResult(boolean waiting, int stage, int request, int pendingId,
                                 boolean success, Integer returnedId) {
        return waiting && stage == request && pendingId > 0 && success &&
                (returnedId == null || returnedId == pendingId);
    }
}
