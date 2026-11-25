package org.psst

import android.content.Context
import androidx.room.Room
import org.psst.audio.AudioDeviceMonitor
import org.psst.data.AlarmRepository
import org.psst.data.PsstDatabase
import org.psst.data.SettingsRepository
import org.psst.data.SoundLibrary
import org.psst.scheduling.AlarmScheduler

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: PsstDatabase = Room.databaseBuilder(appContext, PsstDatabase::class.java, "psst.db")
        .addMigrations(PsstDatabase.MIGRATION_1_2, PsstDatabase.MIGRATION_2_3, PsstDatabase.MIGRATION_3_4, PsstDatabase.MIGRATION_4_5, PsstDatabase.MIGRATION_5_6)
        .build()
    val settings = SettingsRepository(appContext)
    val repository = AlarmRepository(
        database.alarmDao(),
        database.skipRuleDao(),
        database.skipDateDao(),
        database.quickSkipDao(),
    )
    val soundLibrary = SoundLibrary(appContext)
    val audioDeviceMonitor = AudioDeviceMonitor(appContext)
    val scheduler = AlarmScheduler(appContext, repository, settings, soundLibrary)
}
