package com.example.myapplication.keyboard

import kotlin.math.round
import kotlin.math.ceil

data class RowGrid(val cells: Int, val offset: Float = 0f, val fromRight: Boolean = false) {
    fun start(columns: Float) = if (fromRight) columns - cells - offset else offset
}

object GridEditing {
    fun quarter(value: Float) = round(value * 4) / 4
    fun isQuarter(value: Float) = value.isFinite() && kotlin.math.abs(value * 4 - round(value * 4)) < .001f

    // Upgrade old numeric layouts without dropping labels, actions or deleted keys.
    fun migrate(old: KeyboardLayout): KeyboardLayout {
        val rounded = old.keys.map { it.copy(x = quarter(it.x), y = it.y.toInt().toFloat(),
            width = quarter(it.width).coerceAtLeast(.25f), height = 1f) }
        val required = rounded.groupBy { it.y }.values.maxOfOrNull { row -> row.sumOf { it.width.toDouble() } } ?: old.columns.toDouble()
        val columns = maxOf(ceil(old.columns), ceil(required).toFloat()).coerceAtMost(20f)
        var result = old.copy(columns = columns, rows = ceil(old.rows), keys = emptyList(), rowGrids = emptyMap())
        for (key in rounded.sortedWith(compareBy({ it.y }, { it.x }))) {
            var placed: KeySpec? = null
            val original = key.copy(width = key.width.coerceAtMost(columns))
            if (result.copy(keys = result.keys + original).validate() == null) placed = original
            if (placed == null) {
                val order = (key.y.toInt() until 10).toList() + (0 until key.y.toInt()).toList()
                for (row in order) {
                    val space = result.copy(rows = maxOf(result.rows, row + 1f))
                    for (q in 0..((columns - original.width) * 4).toInt()) {
                        val candidate = original.copy(x = q / 4f, y = row.toFloat())
                        if (space.copy(keys = space.keys + candidate).validate() == null) {
                            placed = candidate; result = space; break
                        }
                    }
                    if (placed != null) break
                }
            }
            require(placed != null) { "Not enough space to migrate this layout" }
            result = result.copy(keys = result.keys + placed)
        }
        return result
    }

    fun maxWidth(layout: KeyboardLayout, key: KeySpec): Float {
        val row = layout.row(key.y.toInt())
        val end = layout.keys.filter { it.id != key.id && it.y == key.y && it.x >= key.x }
            .minOfOrNull { it.x } ?: (row.start(layout.columns) + row.cells)
        return (end - key.x).coerceAtLeast(.1f)
    }

    /** Insertion can flow across rows; swap exchanges slots, including their widths. */
    fun place(layout: KeyboardLayout, id: String, rawX: Float, rawY: Float, swap: Boolean = false): KeyboardLayout? {
        if (!rawX.isFinite() || !rawY.isFinite()) return null
        if (swap && (rawY < 0 || rawY >= layout.rows || rawX < 0 || rawX >= layout.columns)) return layout
        var base = layout
        if (rawY < 0) base = insertRow(base, true) ?: return null
        else if (rawY >= base.rows) base = insertRow(base, false) ?: return null
        val source = base.keys.firstOrNull { it.id == id } ?: return null
        val row = if (rawY < 0) 0 else rawY.toInt().coerceIn(0, base.rows.toInt()-1)
        val x = rawX.coerceIn(0f, base.columns)
        val target = base.keys.firstOrNull { it.id != id && it.y.toInt() == row && x >= it.x && x <= it.x + it.width }
        if (swap && target == null) return layout
        if (swap && target != null) return base.copy(keys = base.keys.map {
            when (it.id) {
                source.id -> it.copy(x = target.x, y = target.y, width = target.width)
                target.id -> it.copy(x = source.x, y = source.y, width = source.width)
                else -> it
            }
        }).takeIf { it.validate() == null }
        val rows = (0 until base.rows.toInt()).map { n -> base.keys.filter { it.id != id && it.y.toInt() == n }.sortedBy { it.x }.toMutableList() }.toMutableList()
        val index = rows[row].indexOfFirst { x < it.x + it.width / 2 }.let { if (it < 0) rows[row].size else it }
        rows[row].add(index, source.copy(width = source.width.coerceAtMost(base.columns)))
        val grids = base.rowGrids.toMutableMap()
        val affected = mutableSetOf(row, source.y.toInt())
        var current = row
        while (current < rows.size) {
            val list = rows[current]
            if (list.sumOf { it.width.toDouble() } <= base.columns + .001) break
            if (current + 1 == rows.size) { if (rows.size >= 10) return null; rows.add(mutableListOf()) }
            val overflow = mutableListOf<KeySpec>()
            while (list.sumOf { it.width.toDouble() } > base.columns + .001 && list.isNotEmpty()) overflow.add(0, list.removeAt(list.lastIndex))
            rows[current + 1].addAll(0, overflow); affected += current + 1; current++
        }
        val keys = rows.flatMapIndexed { n, list ->
            if (n !in affected) list else {
                grids[n] = RowGrid(base.columns.toInt())
                var cursor = 0f
                list.map { key -> key.copy(x = cursor, y = n.toFloat()).also { cursor += key.width } }
            }
        }
        return base.copy(rows = rows.size.toFloat(), keys = keys, rowGrids = grids).takeIf { it.validate() == null }
    }

    fun drop(layout: KeyboardLayout, id: String, x: Float, y: Float): KeyboardLayout? {
        val source = layout.keys.firstOrNull { it.id == id } ?: return null
        if (x < 0 || y < 0 || x >= layout.columns || y >= layout.rows) return null
        val target = layout.keys.firstOrNull { x >= it.x && x < it.x + it.width && y >= it.y && y < it.y + it.height }
        if (target?.id == id) return layout
        val direct = layout.copy(keys = layout.keys.map {
            when (it.id) {
                id -> it.copy(x = target?.x ?: x, y = target?.y ?: y.toInt().toFloat())
                target?.id -> it.copy(x = source.x, y = source.y)
                else -> it
            }
        })
        if (direct.validate() == null) return direct
        if (target == null) return null
        // Different-width keys exchange order; neighbours slide to make room.
        for (row in setOf(source.y.toInt(), target.y.toInt())) {
            val order = layout.keys.filter { it.y.toInt() == row }.map {
                when (it.id) { source.id -> target; target.id -> source; else -> it }
            }
            if (order.sumOf { it.width.toDouble() } > layout.row(row).cells + .001) return null
        }
        // Build the two rows together, including cross-row swaps.
        val affected = setOf(source.y.toInt(), target.y.toInt())
        val packedRows = affected.flatMap { row ->
            var cursor = layout.row(row).start(layout.columns)
            layout.keys.filter { it.y.toInt() == row }.sortedBy { it.x }.map { original ->
                val key = when (original.id) { source.id -> target; target.id -> source; else -> original }
                key.copy(x = cursor, y = row.toFloat()).also { cursor += key.width }
            }
        }
        return layout.copy(keys = layout.keys.filterNot { it.y.toInt() in affected } + packedRows)
            .takeIf { it.validate() == null }
    }

    fun insertRow(layout: KeyboardLayout, top: Boolean): KeyboardLayout? {
        if (layout.rows >= 10) return null
        val grids = (0 until layout.rows.toInt()).associate { (it + if (top) 1 else 0) to layout.row(it) }
        return layout.copy(rows = layout.rows + 1, keys = layout.keys.map { if (top) it.copy(y = it.y + 1) else it },
            rowGrids = grids + ((if (top) 0 else layout.rows.toInt()) to RowGrid(layout.columns.toInt())))
    }
    fun deleteRow(layout: KeyboardLayout, index: Int): KeyboardLayout? {
        if (layout.rows <= 1 || index !in 0 until layout.rows.toInt()) return null
        return layout.copy(rows = layout.rows - 1,
            keys = layout.keys.filterNot { it.y.toInt() == index }.map { if (it.y > index) it.copy(y = it.y - 1) else it },
            rowGrids = (0 until layout.rows.toInt()).filter { it != index }.associate {
                (if (it > index) it - 1 else it) to layout.row(it)
            }).takeIf { it.validate() == null }
    }
    fun moveRow(layout: KeyboardLayout, from: Int, to: Int): KeyboardLayout? {
        if (from !in 0 until layout.rows.toInt() || to !in 0 until layout.rows.toInt()) return null
        val order = (0 until layout.rows.toInt()).toMutableList().apply { add(to, removeAt(from)) }
        return layout.copy(keys = layout.keys.map { it.copy(y = order.indexOf(it.y.toInt()).toFloat()) },
            rowGrids = order.mapIndexed { index, old -> index to layout.row(old) }.toMap())
    }

    fun configureRow(layout: KeyboardLayout, index: Int, grid: RowGrid): KeyboardLayout? {
        val row = layout.keys.filter { it.y.toInt() == index }.sortedBy { it.x }
        var cursor = grid.start(layout.columns)
        val moved = row.map { it.copy(x = cursor).also { cursor += it.width } }
        return layout.copy(rowGrids = layout.rowGrids + (index to grid),
            keys = layout.keys.filterNot { it.y.toInt() == index } + moved).takeIf { it.validate() == null }
    }
}
