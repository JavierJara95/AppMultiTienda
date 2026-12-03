package com.duoc.appmultitienda.core.ui

import android.content.Context
import android.widget.Toast

internal fun Context.avisarPermisoDenegado() {
    Toast.makeText(this, "No cuentas con permisos para realizar esto", Toast.LENGTH_SHORT).show()
}
