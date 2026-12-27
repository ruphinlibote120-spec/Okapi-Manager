package com.okapi.manager

import android.app.AlarmManager
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.util.Calendar

/** La notification de l'assistance est programmée à 18 h pile, au prochain 18 h. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RappelAssistanceTest {
    @Test
    fun programmeeADixHuitHeuresPile() {
        val app: Context = ApplicationProvider.getApplicationContext()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        Notify.schedule(app)
        val am = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
        val soir = am.scheduledAlarms.single { shadowOf(it.operation).savedIntent.getStringExtra("kind") == "assistance" }
        val c = Calendar.getInstance().apply { timeInMillis = soir.triggerAtTime }
        assertEquals(18, c.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, c.get(Calendar.MINUTE))
        assertEquals(0, c.get(Calendar.SECOND))
        assertTrue(soir.triggerAtTime - System.currentTimeMillis() in 0..24 * 3600_000L)
        assertEquals(AlarmManager.RTC_WAKEUP, soir.type)
    }
}
