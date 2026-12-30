package com.fdaranews.app

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

@Immutable
data class TeamComment(
    val id: String,
    val uid: String,
    val name: String,
    val text: String,
    val createdAtMillis: Long,
)

object TeamNotesRepo {
    private val db get() = FirebaseFirestore.getInstance()

    fun listenComments(itemId: String, onChange: (List<TeamComment>, String?) -> Unit): ListenerRegistration =
        db.collection("notes").document(itemId).collection("comments")
            .orderBy("createdAt", Query.Direction.ASCENDING)
            .addSnapshotListener { snap, err ->
                if (err != null) { onChange(emptyList(), AccessRepo.friendlyError(err)); return@addSnapshotListener }
                val list = snap?.documents?.map { d ->
                    TeamComment(
                        id = d.id,
                        uid = d.getString("uid") ?: "",
                        name = d.getString("name") ?: "Member",
                        text = d.getString("text") ?: "",
                        createdAtMillis = (d.get("createdAt") as? Timestamp)?.toDate()?.time ?: 0L,
                    )
                } ?: emptyList()
                onChange(list, null)
            }

    suspend fun postComment(itemId: String, uid: String, name: String, text: String) {
        val data = hashMapOf<String, Any>(
            "uid" to uid,
            "name" to name.ifBlank { "Member" },
            "text" to text.trim().take(1000),
            "createdAt" to FieldValue.serverTimestamp(),
        )
        db.collection("notes").document(itemId).collection("comments").add(data).await()
    }

    suspend fun deleteComment(itemId: String, commentId: String) {
        db.collection("notes").document(itemId).collection("comments").document(commentId).delete().await()
    }
}

@Composable
fun TeamNotesSection(
    itemId: String,
    currentUid: String,
    currentName: String,
    canPost: Boolean,
    isAdmin: Boolean,
    onCommentPosted: () -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    val sem = LocalRegColors.current
    var comments by remember(itemId) { mutableStateOf<List<TeamComment>>(emptyList()) }
    var err by remember(itemId) { mutableStateOf<String?>(null) }
    var draft by remember(itemId) { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    DisposableEffect(itemId) {
        val reg = TeamNotesRepo.listenComments(itemId) { list, e ->
            comments = list
            err = e
        }
        onDispose { reg.remove() }
    }

    Surface(
        color = colors.surface,
        shape = RoundedCornerShape(RegRadius.card),
        border = regBorder(),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(Modifier.padding(RegSpacing.md), verticalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
            Text("Team notes (${comments.size})", style = MaterialTheme.typography.titleMedium)
            err?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = colors.error) }
            if (comments.isEmpty()) {
                Text("No team notes on this update yet.", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            } else {
                for (c in comments) {
                    HorizontalDivider(thickness = 1.dp, color = sem.border)
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                c.name + if (c.createdAtMillis > 0L) " · ${Feeds.formatIst(c.createdAtMillis)}" else "",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.onSurfaceVariant
                            )
                            Text(c.text, style = MaterialTheme.typography.bodyMedium)
                        }
                        if (isAdmin || c.uid == currentUid) {
                            IconButton(
                                onClick = { scope.launch { try { TeamNotesRepo.deleteComment(itemId, c.id) } catch (_: Exception) {} } },
                                modifier = Modifier.size(RegSpacing.minTouchTarget)
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete note", modifier = Modifier.size(16.dp), tint = colors.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            if (canPost) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RegSpacing.sm)) {
                    OutlinedTextField(
                        value = draft, onValueChange = { draft = it },
                        placeholder = { Text("Add a team note…") },
                        maxLines = 3,
                        shape = RoundedCornerShape(RegRadius.card),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        enabled = !busy && draft.isNotBlank(),
                        shape = RoundedCornerShape(RegRadius.button),
                        onClick = {
                            busy = true; err = null
                            scope.launch {
                                try {
                                    TeamNotesRepo.postComment(itemId, currentUid, currentName, draft)
                                    draft = ""
                                    onCommentPosted()
                                } catch (e: Exception) {
                                    err = AccessRepo.friendlyError(e)
                                }
                                busy = false
                            }
                        }
                    ) { Text("Post") }
                }
            } else {
                Text("Viewer role — ask an admin for Editor access to post team notes.", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            }
        }
    }
}
