package com.kitapkaydir.app

import android.content.Context
import android.content.Intent
import android.net.Uri

/**
 * Uygulama içi bağlantılar: widget'taki "Oku" düğmesi doğrudan okuma oturumunu açar.
 * Kitap kimliği hem veri adresinde (Intent eşitliği için) hem ekte taşınır.
 */
object AppLinks {
    const val ACTION_READ = "com.kitapkaydir.app.action.READ"
    const val EXTRA_BOOK = "bookId"
    private const val NONE = "none"

    fun readIntent(context: Context, bookId: String?): Intent {
        val id = bookId ?: NONE
        return Intent(context, MainActivity::class.java)
            .setAction(ACTION_READ)
            .setData(Uri.parse("kitapkaydir://oku/" + Uri.encode(id)))
            .putExtra(EXTRA_BOOK, id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
    }

    fun openIntent(context: Context): Intent =
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

    /** Gelen Intent'in açacağı ekran yolu (NavHost rotası); okuma isteği değilse null. */
    fun routeFor(intent: Intent?): String? {
        if (intent?.action != ACTION_READ) return null
        val id = intent.getStringExtra(EXTRA_BOOK) ?: intent.data?.lastPathSegment ?: NONE
        return "session/$id"
    }
}
