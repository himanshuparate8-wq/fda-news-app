package com.fdaranews.app

import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

data class SyncedUserData(
    val savedIds: Set<String>,
    val checklists: Map<String, ImpactChecklist>,
    val privateNotes: Map<String, String>,
)

/**
 * Local-first cloud sync for private per-user Firestore subcollections:
 * users/{uid}/bookmarks, users/{uid}/checklists, users/{uid}/notes.
 * Merges by updatedAt (newer wins) and migrates local data on first sync.
 */
object CloudSync {
    private val db get() = FirebaseFirestore.getInstance()

    private fun userRef(uid: String) = db.collection("users").document(uid)

    suspend fun syncOnStart(uid: String, store: Store): SyncedUserData {
        val localSaved = store.savedIds
        val localChecklists = store.loadChecklists()
        val now = System.currentTimeMillis()

        // 1. Bookmarks
        val mergedSaved = localSaved.toMutableSet()
        try {
            val remoteBm = userRef(uid).collection("bookmarks").get().await()
            val remoteIds = HashSet<String>()
            for (d in remoteBm.documents) {
                remoteIds.add(d.id)
                if (d.getBoolean("saved") != false) mergedSaved.add(d.id)
            }
            // Migrate any local bookmarks missing on server
            for (id in localSaved) {
                if (id !in remoteIds) pushBookmark(uid, id, true)
            }
            store.savedIds = mergedSaved
        } catch (_: Exception) {}

        // 2. Checklists (merge by updatedAt)
        val mergedCl = localChecklists.toMutableMap()
        try {
            val remoteCl = userRef(uid).collection("checklists").get().await()
            val remoteMap = HashMap<String, ImpactChecklist>()
            for (d in remoteCl.documents) {
                val c = ImpactChecklist(
                    itemId = d.id,
                    title = d.getString("title") ?: "",
                    agency = d.getString("agency") ?: "FDA",
                    url = d.getString("url") ?: "",
                    appliesToUs = d.getString("appliesToUs") ?: "Unreviewed",
                    changeControlNeeded = d.getBoolean("changeControlNeeded") ?: false,
                    submissionNeeded = d.getBoolean("submissionNeeded") ?: false,
                    notes = d.getString("notes") ?: "",
                    updatedAtMillis = d.getLong("updatedAt") ?: 0L,
                )
                remoteMap[d.id] = c
                val local = mergedCl[d.id]
                if (local == null || c.updatedAtMillis > local.updatedAtMillis) {
                    mergedCl[d.id] = c
                }
            }
            // Push any local checklists that are newer or missing remotely
            for ((id, local) in localChecklists) {
                val rem = remoteMap[id]
                if (rem == null || local.updatedAtMillis > rem.updatedAtMillis) {
                    pushChecklist(uid, if (local.updatedAtMillis == 0L) local.copy(updatedAtMillis = now) else local)
                }
            }
            for (c in mergedCl.values) store.saveChecklist(c)
        } catch (_: Exception) {}

        // 3. Private per-user notes
        val privateNotes = HashMap<String, String>()
        try {
            val remoteNotes = userRef(uid).collection("notes").get().await()
            for (d in remoteNotes.documents) {
                val txt = d.getString("text") ?: ""
                if (txt.isNotBlank()) privateNotes[d.id] = txt
            }
        } catch (_: Exception) {}

        return SyncedUserData(mergedSaved, mergedCl, privateNotes)
    }

    suspend fun pushBookmark(uid: String, itemId: String, saved: Boolean) {
        try {
            val ref = userRef(uid).collection("bookmarks").document(itemId)
            if (saved) {
                ref.set(mapOf("saved" to true, "updatedAt" to System.currentTimeMillis()), SetOptions.merge()).await()
            } else {
                ref.delete().await()
            }
        } catch (_: Exception) {}
    }

    suspend fun pushChecklist(uid: String, c: ImpactChecklist) {
        try {
            val data = mapOf(
                "title" to c.title,
                "agency" to c.agency,
                "url" to c.url,
                "appliesToUs" to c.appliesToUs,
                "changeControlNeeded" to c.changeControlNeeded,
                "submissionNeeded" to c.submissionNeeded,
                "notes" to c.notes,
                "updatedAt" to if (c.updatedAtMillis > 0L) c.updatedAtMillis else System.currentTimeMillis(),
            )
            userRef(uid).collection("checklists").document(c.itemId).set(data, SetOptions.merge()).await()
        } catch (_: Exception) {}
    }

    suspend fun pushPrivateNote(uid: String, itemId: String, text: String) {
        try {
            val ref = userRef(uid).collection("notes").document(itemId)
            if (text.isBlank()) ref.delete().await()
            else ref.set(mapOf("text" to text.trim(), "updatedAt" to System.currentTimeMillis()), SetOptions.merge()).await()
        } catch (_: Exception) {}
    }
}
