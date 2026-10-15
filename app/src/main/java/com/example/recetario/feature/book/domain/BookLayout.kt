package com.example.recetario.feature.book.domain

import com.example.recetario.core.data.model.RecipeCategory

sealed interface PageBlock {
    data class Title(val text: String) : PageBlock
    data class Info(val text: String) : PageBlock
    data object Ornament : PageBlock
    data object Photo : PageBlock
    data class Heading(val kind: HeadingKind) : PageBlock
    data class Ingredient(val text: String) : PageBlock
    data class Step(val number: Int, val text: String) : PageBlock
    data class Notes(val text: String) : PageBlock
    data class Signature(val text: String) : PageBlock

    val keepWithNext: Boolean
        get() = this is Title || this is Info || this is Ornament || this is Heading
}

enum class HeadingKind { Ingredients, Steps, Notes }

class MeasuredBlock(val block: PageBlock, val height: Float, val gapBefore: Float)

data class IndexRow(val recipeId: Long?, val category: RecipeCategory, val name: String?, val page: Int)

sealed interface BookPage {
    data object Cover : BookPage
    data object Endpaper : BookPage
    data class Index(val rows: List<IndexRow>, val first: Boolean) : BookPage
    data class Recipe(val recipeId: Long, val name: String, val blocks: List<MeasuredBlock>, val continued: Boolean) : BookPage
    data object Blank : BookPage
}

data class Spread(val left: BookPage?, val right: BookPage?)

class BookPlan(val pages: List<BookPage>, val twoUp: Boolean, val categoryPages: Map<RecipeCategory, Int>) {

    val indexPage: Int = pages.indexOfFirst { it is BookPage.Index }.coerceAtLeast(0)

    val spreadCount: Int = if (twoUp) pages.size / 2 + 1 else pages.size

    fun spread(index: Int): Spread = if (twoUp) {
        Spread(pages.getOrNull(index * 2 - 1).takeIf { index > 0 }, pages.getOrNull(index * 2))
    } else {
        Spread(null, pages.getOrNull(index))
    }

    fun spreadOf(page: Int): Int = if (twoUp) (page + 1) / 2 else page

    fun pagesOf(spread: Int): IntRange = if (twoUp) (spread * 2 - 1).coerceAtLeast(0)..spread * 2 else spread..spread

    fun pageOfRecipe(recipeId: Long): Int? =
        pages.indexOfFirst { it is BookPage.Recipe && it.recipeId == recipeId && !it.continued }.takeIf { it >= 0 }
}

class RecipeBlocks(val recipeId: Long, val name: String, val category: RecipeCategory, val blocks: List<MeasuredBlock>)

object BookLayout {

    fun paginate(blocks: List<MeasuredBlock>, firstPageHeight: Float, laterPageHeight: Float): List<List<MeasuredBlock>> {
        val pages = mutableListOf<List<MeasuredBlock>>()
        var current = mutableListOf<MeasuredBlock>()
        var used = 0f
        blocks.forEachIndexed { index, block ->
            val available = if (pages.isEmpty()) firstPageHeight else laterPageHeight
            if (current.isNotEmpty() && used + block.gapBefore + keptTogether(blocks, index) > available) {
                pages += current
                current = mutableListOf()
                used = 0f
            }
            used += (if (current.isEmpty()) 0f else block.gapBefore) + block.height
            current += block
        }
        if (current.isNotEmpty()) pages += current
        return pages
    }

    private fun keptTogether(blocks: List<MeasuredBlock>, from: Int): Float {
        var height = blocks[from].height
        var index = from
        while (blocks[index].block.keepWithNext && index + 1 < blocks.size) {
            index++
            height += blocks[index].gapBefore + blocks[index].height
        }
        return height
    }

    fun indexPageCount(rowCount: Int, rowsPerFirstPage: Int, rowsPerPage: Int): Int = when {
        rowCount <= rowsPerFirstPage -> 1
        else -> 1 + (rowCount - rowsPerFirstPage + rowsPerPage - 1) / rowsPerPage
    }

    fun plan(
        recipes: List<RecipeBlocks>,
        firstPageHeight: Float,
        laterPageHeight: Float,
        rowsPerFirstIndexPage: Int,
        rowsPerIndexPage: Int,
        twoUp: Boolean,
    ): BookPlan {
        val ordered = recipes.sortedBy { it.category.ordinal }
        val rowCount = ordered.size + ordered.map { it.category }.distinct().size
        val indexPages = indexPageCount(rowCount, rowsPerFirstIndexPage.coerceAtLeast(1), rowsPerIndexPage.coerceAtLeast(1))
        val recipePages = mutableListOf<BookPage.Recipe>()
        val firstPage = mutableMapOf<Long, Int>()
        val categoryPages = mutableMapOf<RecipeCategory, Int>()
        ordered.forEach { recipe ->
            val page = (if (twoUp) 2 else 1) + indexPages + recipePages.size
            firstPage[recipe.recipeId] = page
            categoryPages.putIfAbsent(recipe.category, page)
            paginate(recipe.blocks, firstPageHeight, laterPageHeight).forEachIndexed { part, blocks ->
                recipePages += BookPage.Recipe(recipe.recipeId, recipe.name, blocks, continued = part > 0)
            }
        }
        val rows = ordered.groupBy { it.category }.flatMap { (category, inCategory) ->
            listOf(IndexRow(null, category, null, categoryPages.getValue(category))) +
                inCategory.map { IndexRow(it.recipeId, category, it.name, firstPage.getValue(it.recipeId)) }
        }
        val indexChunks = buildList {
            add(rows.take(rowsPerFirstIndexPage.coerceAtLeast(1)))
            addAll(rows.drop(rowsPerFirstIndexPage.coerceAtLeast(1)).chunked(rowsPerIndexPage.coerceAtLeast(1)))
        }.take(indexPages)
        val pages = buildList {
            add(BookPage.Cover)
            if (twoUp) add(BookPage.Endpaper)
            indexChunks.forEachIndexed { index, chunk -> add(BookPage.Index(chunk, first = index == 0)) }
            repeat(indexPages - indexChunks.size) { add(BookPage.Index(emptyList(), first = false)) }
            addAll(recipePages)
            if (twoUp && size % 2 == 0) add(BookPage.Blank)
        }
        return BookPlan(pages, twoUp, categoryPages)
    }
}
