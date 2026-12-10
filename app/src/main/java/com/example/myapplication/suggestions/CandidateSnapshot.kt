package com.example.myapplication.suggestions

data class CandidateSnapshot(val generation: Long, val cursor: Int, val before: String, val after: String) {
    fun matches(generation: Long, selectionStart: Int, selectionEnd: Int, before: String, after: String): Boolean =
        this.generation == generation && cursor >= 0 && cursor == selectionStart && selectionStart == selectionEnd &&
            this.before == before && this.after == after
}

