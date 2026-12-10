package com.example.myapplication.translation

import com.google.mlkit.common.model.RemoteModelManager
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.translate.*

/** Downloads are only started by an explicit button, never by enabling or typing. */
object TranslationModels {
    val languages get() = TranslateLanguage.getAllLanguages().sortedBy { java.util.Locale.forLanguageTag(it).displayName }
    fun name(code: String) = java.util.Locale.forLanguageTag(code).displayName
    fun installed(done: (Set<String>?, String?) -> Unit) {
        RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel::class.java)
            .addOnSuccessListener { done(it.map { model -> model.language }.toSet() + "en", null) }
            .addOnFailureListener { done(null, "Could not read downloaded languages") }
    }
    fun download(code: String, done: (Boolean) -> Unit) {
        if (code == "en") { done(true); return }
        RemoteModelManager.getInstance().download(TranslateRemoteModel.Builder(code).build(), DownloadConditions.Builder().requireWifi().build())
            .addOnSuccessListener { done(true) }.addOnFailureListener { done(false) }
    }
    fun delete(code: String, done: (Boolean) -> Unit) {
        RemoteModelManager.getInstance().deleteDownloadedModel(TranslateRemoteModel.Builder(code).build())
            .addOnSuccessListener { done(true) }.addOnFailureListener { done(false) }
    }
}
