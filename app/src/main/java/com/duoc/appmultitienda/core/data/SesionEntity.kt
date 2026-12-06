package com.duoc.appmultitienda.core.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * La sesion se guarda por URL de backend para no mezclar entornos.
 * tokenCifrado == null indica que la sesion fue cerrada expresamente.
 * Conservar la fila vacia impide restaurar por error un token legado de DataStore.
 */
@Entity(tableName = "sesiones")
data class SesionEntity(
    @PrimaryKey val servidor: String,
    val tokenCifrado: String?,
)
