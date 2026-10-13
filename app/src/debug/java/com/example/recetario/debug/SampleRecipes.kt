package com.example.recetario.debug

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.recetario.core.data.IoDispatcher
import com.example.recetario.core.data.RecipeFileStore
import com.example.recetario.core.data.RecipeRepository
import com.example.recetario.core.data.model.Ingredient
import com.example.recetario.core.data.model.Recipe
import com.example.recetario.core.data.model.RecipeCategory
import com.example.recetario.core.data.model.RecipeFilter
import com.example.recetario.core.data.model.RecipeSort
import com.example.recetario.core.data.model.SourceType
import com.example.recetario.core.data.model.StoredFile
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val SCAN_JPEG_QUALITY = 92

@HiltViewModel
class SampleRecipesViewModel @Inject constructor(
    private val repository: RecipeRepository,
    private val fileStore: RecipeFileStore,
    @param:IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : ViewModel() {

    private val message = MutableStateFlow<SampleMessage?>(null)
    val result: StateFlow<SampleMessage?> = message.asStateFlow()

    fun load() {
        viewModelScope.launch {
            val existing = existingSamples().map { it.name }.toSet()
            val scan = withContext(ioDispatcher) {
                fileStore.newScanFile().also { file ->
                    file.outputStream().use { SampleRecipePage.render().compress(Bitmap.CompressFormat.JPEG, SCAN_JPEG_QUALITY, it) }
                }
            }
            val missing = sampleRecipes(StoredFile(scan.name, fileStore.sha256(scan))).filter { it.name !in existing }
            missing.forEach { repository.save(it) }
            if (missing.none { it.scanPages.isNotEmpty() }) fileStore.delete(listOf(scan.name))
            message.value = SampleMessage.Loaded(missing.size)
        }
    }

    fun remove() {
        viewModelScope.launch {
            val samples = existingSamples()
            samples.forEach { summary -> repository.delete(summary.id)?.let { repository.purgeFiles(it) } }
            message.value = SampleMessage.Removed(samples.size)
        }
    }

    private suspend fun existingSamples() =
        repository.observeSummaries(RecipeFilter(), RecipeSort.Name).first().filter { it.name in sampleNames }
}

sealed interface SampleMessage {
    data class Loaded(val count: Int) : SampleMessage
    data class Removed(val count: Int) : SampleMessage
}

private val sampleNames = sampleRecipes(StoredFile("", "")).map { it.name }.toSet()

private fun ingredients(vararg lines: String) = lines.map { Ingredient(it) }

private fun sampleRecipes(scanPage: StoredFile) = listOf(
    Recipe(
        name = "Pastel de elote de la abuela Rosa",
        category = RecipeCategory.Dessert,
        servings = 8,
        prepMinutes = 20,
        cookMinutes = 50,
        ingredients = ingredients(
            "5 elotes desgranados",
            "1 lata de leche condensada",
            "1/2 taza de aceite",
            "3 huevos",
            "1 1/2 cdas. de polvo de hornear",
            "1 taza de azúcar morena",
            "una pizca de sal",
            "mantequilla al gusto",
        ),
        steps = listOf(
            "Licuar los elotes con la leche y el aceite.",
            "Agregar los huevos, el polvo y la sal.",
            "Vaciar en molde engrasado con mantequilla y hornear a 180 °C por 50 minutos.",
        ),
        notes = "Queda más rico con elote tierno.",
        origin = "la abuela Rosa",
        sourceType = SourceType.Digitized,
        favorite = true,
        scanPages = listOf(scanPage),
    ),
    Recipe(
        name = "Chilaquiles verdes",
        category = RecipeCategory.Breakfast,
        servings = 4,
        prepMinutes = 15,
        cookMinutes = 20,
        ingredients = ingredients(
            "12 tortillas del día anterior",
            "1/2 kg de tomate verde",
            "2 chiles serranos",
            "1/4 de cebolla",
            "1 diente de ajo",
            "1 taza de caldo de pollo",
            "Aceite para freír",
            "Crema y queso fresco al gusto",
        ),
        steps = listOf(
            "Corta las tortillas en triángulos y fríelas en el aceite hasta que estén doradas.",
            "Hierve los tomates y los chiles; lícualos con la cebolla, el ajo y el caldo.",
            "Cocina la salsa 5 minutos y agrega las tortillas fritas.",
            "Sirve con crema y queso fresco.",
        ),
    ),
    Recipe(
        name = "Sopa de fideo",
        category = RecipeCategory.Lunch,
        servings = 6,
        prepMinutes = 10,
        cookMinutes = 25,
        ingredients = ingredients(
            "200 g de fideo",
            "3 jitomates",
            "1/4 de cebolla",
            "1 diente de ajo",
            "1.5 litros de caldo de pollo",
            "2 cucharadas de aceite",
        ),
        steps = listOf(
            "Dora el fideo en el aceite sin dejar de mover.",
            "Licúa los jitomates con la cebolla y el ajo y agrégalos al fideo.",
            "Añade el caldo y cocina a fuego bajo hasta que el fideo esté suave.",
        ),
    ),
    Recipe(
        name = "Enfrijoladas",
        category = RecipeCategory.Dinner,
        servings = 4,
        prepMinutes = 10,
        cookMinutes = 15,
        ingredients = ingredients(
            "2 tazas de frijoles cocidos",
            "1 taza de su caldo",
            "1 chile chipotle",
            "12 tortillas",
            "Queso fresco al gusto",
        ),
        steps = listOf(
            "Licúa los frijoles con su caldo y el chipotle.",
            "Calienta la salsa de frijol hasta que espese un poco.",
            "Pasa las tortillas calientes por la salsa, dóblalas y sirve con queso.",
        ),
    ),
    Recipe(
        name = "Agua de jamaica",
        category = RecipeCategory.Drink,
        servings = 8,
        prepMinutes = 15,
        ingredients = ingredients("1 taza de flor de jamaica", "2 litros de agua", "1/2 taza de azúcar"),
        steps = listOf(
            "Hierve la jamaica en un litro de agua por 5 minutos.",
            "Cuela, agrega el resto del agua y endulza al gusto.",
        ),
        favorite = true,
    ),
    Recipe(
        name = "Arroz rojo",
        category = RecipeCategory.Lunch,
        servings = 6,
        prepMinutes = 10,
        cookMinutes = 30,
        ingredients = ingredients(
            "2 tazas de arroz",
            "2 jitomates",
            "1/4 de cebolla",
            "1 zanahoria en cubos",
            "4 tazas de caldo de pollo",
        ),
        steps = listOf(
            "Fríe el arroz hasta que esté dorado.",
            "Licúa los jitomates con la cebolla y agrégalos al arroz.",
            "Añade el caldo y la zanahoria; cocina tapado a fuego bajo 20 minutos.",
        ),
    ),
    Recipe(
        name = "Flan napolitano",
        category = RecipeCategory.Dessert,
        servings = 10,
        prepMinutes = 20,
        cookMinutes = 60,
        ingredients = ingredients(
            "1 taza de azúcar",
            "5 huevos",
            "1 lata de leche condensada",
            "1 lata de leche evaporada",
            "190 g de queso crema",
            "1 cucharadita de vainilla",
        ),
        steps = listOf(
            "Carameliza el azúcar en el molde.",
            "Licúa los huevos, las leches, el queso crema y la vainilla.",
            "Vierte sobre el caramelo y hornea a baño maría por una hora.",
        ),
        notes = "Refrigera al menos 4 horas antes de desmoldar.",
    ),
    Recipe(
        name = "Salsa macha",
        category = RecipeCategory.Other,
        ingredients = ingredients("1 taza de aceite", "10 chiles de árbol", "3 dientes de ajo", "Sal al gusto"),
        steps = listOf("Fríe el ajo y los chiles a fuego bajo.", "Muele todo con sal y guarda en un frasco."),
    ),
)
