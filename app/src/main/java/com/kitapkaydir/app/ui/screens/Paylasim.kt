package com.kitapkaydir.app.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.widget.Toast
import com.kitapkaydir.app.share.GallerySaver
import com.kitapkaydir.app.ui.L

/** V8: 13 yaş altında paylaşım yerine galeriye kaydetme; sonucu kısa bir bildirimle söyler. */
internal fun saveToGallery(context: Context, bitmap: Bitmap, name: String) {
    val ok = GallerySaver.save(context, bitmap, name)
    Toast.makeText(
        context,
        if (ok) L.t("Galeriye kaydedildi.", "Saved to gallery.") else L.t("Bu cihazda galeriye kaydedilemedi.", "Couldn't save to the gallery on this device."),
        Toast.LENGTH_SHORT,
    ).show()
}
