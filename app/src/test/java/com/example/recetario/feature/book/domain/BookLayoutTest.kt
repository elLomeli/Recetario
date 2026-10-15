package com.example.recetario.feature.book.domain

import com.example.recetario.core.data.model.RecipeCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BookLayoutTest {

    private fun block(block: PageBlock, height: Float = 10f, gap: Float = 0f) = MeasuredBlock(block, height, gap)

    private fun ingredients(count: Int) = (1..count).map { block(PageBlock.Ingredient("$it"), gap = 2f) }

    private fun recipe(id: Long, category: RecipeCategory, ingredientCount: Int = 2) = RecipeBlocks(
        recipeId = id,
        name = "Receta $id",
        category = category,
        blocks = listOf(block(PageBlock.Title("Receta $id")), block(PageBlock.Heading(HeadingKind.Ingredients), gap = 4f)) +
            ingredients(ingredientCount),
    )

    @Test
    fun aShortRecipeFitsInOnePage() {
        val pages = BookLayout.paginate(recipe(1, RecipeCategory.Lunch).blocks, 100f, 100f)

        assertEquals(1, pages.size)
    }

    @Test
    fun aLongRecipeContinuesOnTheNextPage() {
        val blocks = recipe(1, RecipeCategory.Lunch, ingredientCount = 10).blocks

        val pages = BookLayout.paginate(blocks, 60f, 60f)

        assertEquals(blocks, pages.flatten())
        assertTrue(pages.size > 1)
        pages.forEach { page -> assertTrue(page.sumOf { it.height.toDouble() } <= 60.0) }
    }

    @Test
    fun aHeadingNeverStaysAloneAtTheBottomOfAPage() {
        val blocks = ingredients(4) + block(PageBlock.Heading(HeadingKind.Steps)) + block(PageBlock.Step(1, "Licuar"))

        val pages = BookLayout.paginate(blocks, 55f, 55f)

        assertTrue(pages.first().last().block !is PageBlock.Heading)
        assertEquals(PageBlock.Heading(HeadingKind.Steps), pages[1].first().block)
    }

    @Test
    fun theIndexListsCategoriesAndRecipesWithTheirPages() {
        val plan = BookLayout.plan(
            recipes = listOf(recipe(1, RecipeCategory.Dessert), recipe(2, RecipeCategory.Breakfast), recipe(3, RecipeCategory.Dessert)),
            firstPageHeight = 100f,
            laterPageHeight = 100f,
            rowsPerFirstIndexPage = 10,
            rowsPerIndexPage = 10,
            twoUp = true,
        )

        val index = plan.pages.filterIsInstance<BookPage.Index>().single()
        assertEquals(
            listOf(null, 2L, null, 1L, 3L),
            index.rows.map { it.recipeId },
        )
        index.rows.filter { it.recipeId != null }.forEach { row ->
            val page = plan.pages[row.page] as BookPage.Recipe
            assertEquals(row.recipeId, page.recipeId)
        }
        assertEquals(plan.pageOfRecipe(2), plan.categoryPages[RecipeCategory.Breakfast])
        assertEquals(plan.pageOfRecipe(1), plan.categoryPages[RecipeCategory.Dessert])
    }

    @Test
    fun spreadsShowTheCoverAloneAndThenTwoPagesAtATime() {
        val plan = BookLayout.plan(listOf(recipe(1, RecipeCategory.Lunch)), 100f, 100f, 10, 10, twoUp = true)

        assertEquals(1, plan.pages.size % 2)
        assertNull(plan.spread(0).left)
        assertEquals(BookPage.Cover, plan.spread(0).right)
        assertEquals(BookPage.Endpaper, plan.spread(1).left)
        assertTrue(plan.spread(1).right is BookPage.Index)
        assertEquals(2, plan.spreadOf(plan.pageOfRecipe(1)!!))
        assertEquals(plan.spreadCount - 1, plan.spreadOf(plan.pages.lastIndex))
    }

    @Test
    fun aLongIndexTakesSeveralPagesAndPushesTheRecipes() {
        val recipes = (1L..12L).map { recipe(it, RecipeCategory.Lunch) }

        val plan = BookLayout.plan(recipes, 100f, 100f, rowsPerFirstIndexPage = 5, rowsPerIndexPage = 6, twoUp = false)

        val indexPages = plan.pages.filterIsInstance<BookPage.Index>()
        assertEquals(3, indexPages.size)
        assertEquals(13, indexPages.sumOf { it.rows.size })
        assertEquals(4, plan.pageOfRecipe(1))
        assertEquals(plan.pageOfRecipe(1), plan.spreadOf(plan.pageOfRecipe(1)!!))
    }
}
