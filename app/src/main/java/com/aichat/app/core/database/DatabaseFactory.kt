package com.aichat.app.core.database

import android.content.Context
import androidx.room.Room
import com.aichat.app.core.security.KeyStoreManager
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

object DatabaseFactory {
    fun create(context: Context, keyStoreManager: KeyStoreManager): AppDatabase {
        val passphrase = keyStoreManager.databasePassphrase()
        val factory = SupportOpenHelperFactory(passphrase)
        return Room.databaseBuilder(
            context.applicationContext,
            AppDatabase::class.java,
            "aichat.db",
        )
            .openHelperFactory(factory)
            .addMigrations(
                AppDatabase.MIGRATION_1_2,
                AppDatabase.MIGRATION_2_3,
                AppDatabase.MIGRATION_3_4,
            )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }
}
