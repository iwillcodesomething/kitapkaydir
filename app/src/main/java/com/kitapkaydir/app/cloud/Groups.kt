package com.kitapkaydir.app.cloud

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await
import java.time.LocalDate
import java.time.temporal.IsoFields
import kotlin.random.Random

/**
 * Küçük, özel okuma grupları (Faz 4c; Yönerge kararı: v1'de özel küçük gruplar).
 *
 * - En fazla 10 üye, davet koduyla katılım; herkese açık arama ve sohbet yok.
 * - Paylaşılan tek şey: takma ad, bu haftaki okuma günü ve dakikası, hazır cesaret mesajları.
 * - Ortak hedef haftalık toplam okuma günüdür; kimse "geride kaldı" diye işaretlenmez.
 *
 * Firestore yapısı (kurallar: firestore.rules):
 *   groups/{gid}              name, code, ownerUid, memberUids[], goalDays, createdAt
 *   groups/{gid}/members/{uid} nickname, week, weekDays, weekMinutes, updatedAt
 *   groups/{gid}/cheers/{id}  fromUid, fromName, toUid, kind, at
 *   invites/{code}            gid
 */
object Groups {

    const val MAX_MEMBERS = 10
    const val MAX_GROUPS = 3

    enum class Cheer(val id: String, val tr: String, val en: String) {
        CLAP("clap", "👏 Harika gidiyorsun!", "👏 You're doing great!"),
        TOGETHER("together", "📖 Bugün birlikte okuyalım", "📖 Let's read together today"),
        KEEP("keep", "🔥 Devam, az kaldı!", "🔥 Keep going, almost there!"),
        WELCOME("welcome", "🌱 Geri dönmene sevindim", "🌱 Glad you're back"),
        ;

        companion object {
            fun from(id: String) = entries.firstOrNull { it.id == id }
        }
    }

    data class Group(
        val id: String,
        val name: String,
        val code: String,
        val ownerUid: String,
        val memberUids: List<String>,
        val goalDays: Int,
    )

    data class Member(val uid: String, val nickname: String, val weekDays: Int, val weekMinutes: Int)

    data class CheerEvent(val id: String, val fromName: String, val fromUid: String, val toUid: String, val kind: Cheer, val at: Long)

    class GroupException(val reason: Reason) : Exception(reason.name)

    enum class Reason { NOT_FOUND, FULL, TOO_MANY_GROUPS, ALREADY_MEMBER }

    /** Haftanın anahtarı (ISO hafta); eski haftanın sayıları ortak hedefe katılmaz. */
    fun weekKey(date: LocalDate = LocalDate.now()): String =
        "%d-W%02d".format(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

    /** Karışması zor harflerden 6 karakterlik davet kodu. */
    fun newCode(random: Random = Random.Default): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6).map { alphabet[random.nextInt(alphabet.length)] }.joinToString("")
    }

    fun normalizeCode(input: String): String = input.uppercase().filter { it.isLetterOrDigit() }.take(6)

    private val groups get() = Cloud.db.collection("groups")
    private val invites get() = Cloud.db.collection("invites")

    fun observeMine(uid: String): Flow<List<Group>> = callbackFlow {
        val reg: ListenerRegistration = groups.whereArrayContains("memberUids", uid)
            .addSnapshotListener { snap, _ ->
                trySend(snap?.documents?.mapNotNull { it.toGroup() }.orEmpty().sortedBy { it.name })
            }
        awaitClose { reg.remove() }
    }

    fun observeMembers(gid: String): Flow<List<Member>> = callbackFlow {
        val week = weekKey()
        val reg = groups.document(gid).collection("members").addSnapshotListener { snap, _ ->
            trySend(
                snap?.documents?.map { d ->
                    val sameWeek = d.getString("week") == week
                    Member(
                        uid = d.id,
                        nickname = d.getString("nickname").orEmpty(),
                        weekDays = if (sameWeek) (d.getLong("weekDays") ?: 0).toInt() else 0,
                        weekMinutes = if (sameWeek) (d.getLong("weekMinutes") ?: 0).toInt() else 0,
                    )
                }.orEmpty().sortedByDescending { it.weekDays },
            )
        }
        awaitClose { reg.remove() }
    }

    fun observeCheers(gid: String): Flow<List<CheerEvent>> = callbackFlow {
        val reg = groups.document(gid).collection("cheers")
            .orderBy("at", Query.Direction.DESCENDING).limit(20)
            .addSnapshotListener { snap, _ ->
                trySend(
                    snap?.documents?.mapNotNull { d ->
                        val kind = Cheer.from(d.getString("kind").orEmpty()) ?: return@mapNotNull null
                        CheerEvent(
                            id = d.id,
                            fromName = d.getString("fromName").orEmpty(),
                            fromUid = d.getString("fromUid").orEmpty(),
                            toUid = d.getString("toUid").orEmpty(),
                            kind = kind,
                            at = d.getTimestamp("at")?.toDate()?.time ?: 0L,
                        )
                    }.orEmpty(),
                )
            }
        awaitClose { reg.remove() }
    }

    suspend fun create(name: String, nickname: String, goalDays: Int, progress: Pair<Int, Int>): String {
        val uid = Cloud.uid()
        val mine = groups.whereArrayContains("memberUids", uid).get().await()
        if (mine.size() >= MAX_GROUPS) throw GroupException(Reason.TOO_MANY_GROUPS)
        val ref = groups.document()
        var code = newCode()
        // Çakışma olasılığı çok düşük; yine de birkaç kez dene.
        var tries = 0
        while (tries++ < 5 && invites.document(code).get().await().exists()) code = newCode()
        val batch = Cloud.db.batch()
        batch.set(
            ref,
            mapOf(
                "name" to name.trim().take(40),
                "code" to code,
                "ownerUid" to uid,
                "memberUids" to listOf(uid),
                "goalDays" to goalDays.coerceIn(3, 70),
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
        batch.set(invites.document(code), mapOf("gid" to ref.id))
        batch.commit().await()
        publishTo(ref.id, uid, nickname, progress)
        return ref.id
    }

    suspend fun join(codeInput: String, nickname: String, progress: Pair<Int, Int>): String {
        val uid = Cloud.uid()
        val code = normalizeCode(codeInput)
        val gid = invites.document(code).get().await().getString("gid") ?: throw GroupException(Reason.NOT_FOUND)
        val mine = groups.whereArrayContains("memberUids", uid).get().await()
        if (mine.documents.any { it.id == gid }) throw GroupException(Reason.ALREADY_MEMBER)
        if (mine.size() >= MAX_GROUPS) throw GroupException(Reason.TOO_MANY_GROUPS)
        val ref = groups.document(gid)
        try {
            Cloud.db.runTransaction { tx ->
                val snap = tx.get(ref)
                @Suppress("UNCHECKED_CAST")
                val members = snap.get("memberUids") as? List<String> ?: throw GroupException(Reason.NOT_FOUND)
                if (members.size >= MAX_MEMBERS) throw GroupException(Reason.FULL)
                tx.update(ref, "memberUids", members + uid)
            }.await()
        } catch (e: Exception) {
            // İşlem içinden fırlatılan hata sarılı gelebilir.
            val inner = generateSequence(e as Throwable) { it.cause }.filterIsInstance<GroupException>().firstOrNull()
            throw inner ?: e
        }
        publishTo(gid, uid, nickname, progress)
        return gid
    }

    suspend fun leave(gid: String, uid: String) {
        runCatching { groups.document(gid).collection("members").document(uid).delete().await() }
        groups.document(gid).update("memberUids", FieldValue.arrayRemove(uid)).await()
    }

    suspend fun leaveAll(uid: String) {
        groups.whereArrayContains("memberUids", uid).get().await().documents.forEach { leave(it.id, uid) }
    }

    /** Bu haftanın ilerlemesini üyesi olunan tüm gruplara yazar (takma ad korunur). */
    suspend fun publishProgress(progress: Pair<Int, Int>) {
        val uid = Cloud.currentUid() ?: return
        val mine = groups.whereArrayContains("memberUids", uid).get().await()
        for (doc in mine.documents) {
            val member = doc.reference.collection("members").document(uid)
            member.set(
                mapOf(
                    "week" to weekKey(),
                    "weekDays" to progress.first,
                    "weekMinutes" to progress.second,
                    "updatedAt" to FieldValue.serverTimestamp(),
                ),
                com.google.firebase.firestore.SetOptions.merge(),
            ).await()
        }
    }

    private suspend fun publishTo(gid: String, uid: String, nickname: String, progress: Pair<Int, Int>) {
        groups.document(gid).collection("members").document(uid).set(
            mapOf(
                "nickname" to nickname.trim().take(20),
                "week" to weekKey(),
                "weekDays" to progress.first,
                "weekMinutes" to progress.second,
                "updatedAt" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    suspend fun cheer(gid: String, fromName: String, toUid: String, kind: Cheer) {
        val uid = Cloud.uid()
        groups.document(gid).collection("cheers").add(
            mapOf(
                "fromUid" to uid,
                "fromName" to fromName,
                "toUid" to toUid,
                "kind" to kind.id,
                "at" to FieldValue.serverTimestamp(),
            ),
        ).await()
    }

    private fun com.google.firebase.firestore.DocumentSnapshot.toGroup(): Group? {
        @Suppress("UNCHECKED_CAST")
        val members = get("memberUids") as? List<String> ?: return null
        return Group(
            id = id,
            name = getString("name").orEmpty(),
            code = getString("code").orEmpty(),
            ownerUid = getString("ownerUid").orEmpty(),
            memberUids = members,
            goalDays = (getLong("goalDays") ?: 10).toInt(),
        )
    }
}
