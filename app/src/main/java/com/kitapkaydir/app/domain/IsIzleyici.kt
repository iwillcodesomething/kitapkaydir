package com.kitapkaydir.app.domain

/**
 * V9.4: ağır işlerin hangi iş parçacığında çalıştığını testin görebilmesi için kanca (uygulamada boş, maliyetsiz).
 * `IsParcacigiTest` dinleyici takar ve Keşfet destesi, öneriler ve katalog kurulumunun ana iş parçacığında
 * çalışmadığını doğrular.
 */
object IsIzleyici {
    @Volatile var dinleyici: ((String) -> Unit)? = null

    fun bildir(is_: String) { dinleyici?.invoke(is_) }
}
