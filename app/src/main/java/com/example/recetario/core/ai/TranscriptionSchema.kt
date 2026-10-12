package com.example.recetario.core.ai

import com.example.recetario.core.data.model.RecipeCategory
import com.google.firebase.ai.type.Schema

object TranscriptionSchema {

    private val categories: List<String> = RecipeCategory.entries.map { it.key }

    val schema: Schema = Schema.obj(
        properties = mapOf(
            "titulo" to Schema.string(description = "Nombre de la receta tal como aparece"),
            "porciones" to Schema.integer(description = "Número de porciones", nullable = true),
            "tiempo_preparacion_min" to Schema.integer(description = "Minutos de preparación", nullable = true),
            "tiempo_coccion_min" to Schema.integer(description = "Minutos de cocción u horneado", nullable = true),
            "categoria" to Schema.enumeration(values = categories, description = "Categoría de la receta"),
            "ingredientes" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "texto_original" to Schema.string(description = "Renglón del ingrediente tal como está escrito"),
                        "cantidad" to Schema.double(description = "Cantidad numérica si se lee con claridad", nullable = true),
                        "unidad" to Schema.string(description = "Unidad de medida tal como aparece", nullable = true),
                        "nombre" to Schema.string(description = "Nombre del ingrediente"),
                    ),
                ),
            ),
            "pasos" to Schema.array(items = Schema.string(description = "Texto de un paso")),
            "notas" to Schema.string(description = "Notas, consejos u origen de la receta", nullable = true),
        ),
    )
}
