package com.duoc.appmultitienda.core.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/** Base SQLite exclusiva de la sesion. El inventario oficial permanece en Render. */
@Database(entities = [SesionEntity::class], version = 1, exportSchema = true)
abstract class SesionRoomDatabase : RoomDatabase() {
    abstract fun sesionDao(): SesionDao

    companion object {
        @Volatile private var instancia: SesionRoomDatabase? = null

        fun obtener(context: Context): SesionRoomDatabase =
            instancia ?: synchronized(this) {
                instancia ?: Room.databaseBuilder(
                    context.applicationContext,
                    SesionRoomDatabase::class.java,
                    "multitienda_sesion.db",
                ).build().also { instancia = it }
            }
    }
}
