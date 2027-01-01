package com.achapauta.app;

import static org.junit.Assert.assertEquals;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

/** Separado porque também roda com a versão anterior instalada. */
@RunWith(AndroidJUnit4.class)
public class DadosTest {
    @Test
    public void guardaDado() {
        InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("dados", 0).edit().putString("prova", "ok").commit();
    }

    @Test
    public void dadoContinua() {
        assertEquals("ok", InstrumentationRegistry.getInstrumentation().getTargetContext().getSharedPreferences("dados", 0).getString("prova", ""));
    }
}
