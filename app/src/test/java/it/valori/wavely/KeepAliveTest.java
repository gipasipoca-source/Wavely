package it.valori.wavely;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.Manifest;
import android.app.Application;
import android.app.Notification;
import android.app.Service;
import android.content.Intent;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ServiceController;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowSettings;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = {33, 35})
public class KeepAliveTest {
    @Test
    public void viveSoloFinoAQuandoIlVisualizerEAcceso() {
        Application c = RuntimeEnvironment.getApplication();
        shadowOf(c).grantPermissions(Manifest.permission.RECORD_AUDIO);
        ShadowSettings.setCanDrawOverlays(true);
        Visual.get(c).style(new VisualStyle());
        assertNull(shadowOf(c).getNextStartedService());

        Visual.get(c).style(VisualStyle.parse("{\"on\":true,\"height\":120}"));
        Intent start = shadowOf(c).getNextStartedService();
        assertNotNull(start);
        assertEquals(KeepAlive.class.getName(), start.getComponent().getClassName());
        // Avvio già chiesto: non si ripete a ogni cambio del player.
        Visual.get(c).update();
        assertNull(shadowOf(c).getNextStartedService());

        ServiceController<KeepAlive> s = Robolectric.buildService(KeepAlive.class, start).create();
        assertEquals(Service.START_STICKY, s.get().onStartCommand(start, 0, 1));
        Notification n = shadowOf(s.get()).getLastForegroundNotification();
        assertNotNull(n);
        assertEquals(1, n.actions.length);

        // "Spegni" dalla notifica: visualizer spento, il resto delle impostazioni resta.
        s.get().onStartCommand(shadowOf(n.actions[0].actionIntent).getSavedIntent(), 0, 2);
        assertFalse(Visual.get(c).style().on);
        assertEquals(120, Visual.get(c).style().height);
        assertTrue(shadowOf(s.get()).isStoppedBySelf());
        s.destroy();
    }
}
