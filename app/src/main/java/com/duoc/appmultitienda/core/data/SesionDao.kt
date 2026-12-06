package com.duoc.appmultitienda.core.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface SesionDao {
    @Query("SELECT * FROM sesiones WHERE servidor = :servidor LIMIT 1")
    suspend fun leer(servidor: String): SesionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun guardar(sesion: SesionEntity)
}
