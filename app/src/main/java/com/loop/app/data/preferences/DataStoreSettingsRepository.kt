package com.loop.app.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.loop.app.domain.model.DistanceUnit
import com.loop.app.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "loop_settings")

@Singleton
class DataStoreSettingsRepository @Inject constructor(
    @ApplicationContext private val context: Context
) : SettingsRepository {

    override val distanceUnit: Flow<DistanceUnit> = context.dataStore.data
        .catch { error ->
            if (error is IOException) emit(emptyPreferences()) else throw error
        }
        .map { preferences ->
            DistanceUnit.valueOf(preferences[DISTANCE_UNIT_KEY] ?: DistanceUnit.MILES.name)
        }

    override suspend fun setDistanceUnit(unit: DistanceUnit) {
        context.dataStore.edit { preferences ->
            preferences[DISTANCE_UNIT_KEY] = unit.name
        }
    }

    private companion object {
        val DISTANCE_UNIT_KEY = stringPreferencesKey("distance_unit")
    }
}