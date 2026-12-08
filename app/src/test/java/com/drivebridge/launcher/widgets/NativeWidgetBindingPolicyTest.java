package com.drivebridge.launcher.widgets;

import org.junit.Test;
import static org.junit.Assert.*;

public class NativeWidgetBindingPolicyTest {
    @Test public void onlyExactGooglePackages() {
        assertTrue(NativeWidgetBindingPolicy.googlePackage("com.google.android.apps.bard"));
        assertTrue(NativeWidgetBindingPolicy.googlePackage("com.google.android.googlequicksearchbox"));
        assertFalse(NativeWidgetBindingPolicy.googlePackage("com.google.android.apps.bard.fake"));
        assertFalse(NativeWidgetBindingPolicy.googlePackage(null));
    }
    @Test public void exactProviderAndWidgetIdRequired() {
        assertTrue(NativeWidgetBindingPolicy.sameBinding(7,7,"p/A","p/A"));
        assertFalse(NativeWidgetBindingPolicy.sameBinding(7,8,"p/A","p/A"));
        assertFalse(NativeWidgetBindingPolicy.sameBinding(7,7,"p/B","p/A"));
        assertFalse(NativeWidgetBindingPolicy.sameBinding(7,7,"p/A",null));
        assertFalse(NativeWidgetBindingPolicy.sameBinding(0,0,"p/A","p/A"));
    }
    @Test public void stalePermissionOrConfigurationResultRejected() {
        assertTrue(NativeWidgetBindingPolicy.acceptsResult(true,731,731,7,true,7));
        assertTrue(NativeWidgetBindingPolicy.acceptsResult(true,732,732,7,true,null));
        assertFalse(NativeWidgetBindingPolicy.acceptsResult(false,731,731,7,true,7));
        assertFalse(NativeWidgetBindingPolicy.acceptsResult(true,732,731,7,true,7));
        assertFalse(NativeWidgetBindingPolicy.acceptsResult(true,731,731,7,true,8));
        assertFalse(NativeWidgetBindingPolicy.acceptsResult(true,731,731,7,false,7));
        assertFalse(NativeWidgetBindingPolicy.acceptsResult(true,731,731,0,true,0));
    }
}
