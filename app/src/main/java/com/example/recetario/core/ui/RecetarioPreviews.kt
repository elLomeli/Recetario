package com.example.recetario.core.ui

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

@Preview(name = "Teléfono claro", device = PHONE, showBackground = true)
@Preview(name = "Teléfono oscuro", device = PHONE, uiMode = NIGHT, showBackground = true)
@Preview(name = "Tablet claro", device = TABLET, showBackground = true)
@Preview(name = "Tablet oscuro", device = TABLET, uiMode = NIGHT, showBackground = true)
@Preview(name = "Fuente al 200 %", device = PHONE, fontScale = 2f, showBackground = true)
annotation class RecetarioPreviews

private const val PHONE = "spec:width=411dp,height=891dp"
private const val TABLET = "spec:width=1691dp,height=1056dp,dpi=280"
private const val NIGHT = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL
