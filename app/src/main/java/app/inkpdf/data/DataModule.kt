package app.inkpdf.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): InkDb =
        Room.databaseBuilder(context, InkDb::class.java, "inkpdf.db").addMigrations(InkDb.FROM_1, InkDb.FROM_2, InkDb.FROM_3).build()

    @Provides
    fun dao(database: InkDb): InkDao = database.dao()

    /** The settings of older versions move over the first time they are read. */
    @Provides
    @Singleton
    fun settings(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(migrations = listOf(SharedPreferencesMigration(context, "settings"))) {
            context.preferencesDataStoreFile("settings")
        }
}
