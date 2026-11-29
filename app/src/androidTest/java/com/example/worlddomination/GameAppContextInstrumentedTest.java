package com.example.worlddomination;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

@RunWith(AndroidJUnit4.class)
public final class GameAppContextInstrumentedTest {
    @Test
    public void configuredPackageLaunchesTheGameActivity() {
        Context appContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        String packageName = appContext.getPackageName();
        Intent launchIntent = appContext.getPackageManager().getLaunchIntentForPackage(packageName);

        assertNotNull("The game package must provide a launcher intent", launchIntent);
        assertEquals(new ComponentName(packageName, MainActivity.class.getName()),
                launchIntent.getComponent());
    }
}
