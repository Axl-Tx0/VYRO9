package com.example.data.local

import android.content.Context
import android.util.Log
import com.example.R
import com.example.data.firebase.AppReleaseDoc
import com.example.data.firebase.OperationType
import com.example.data.firebase.ProMemberDoc
import com.example.data.firebase.UserProfileDoc
import com.example.data.firebase.VideoProjectDoc
import com.example.data.firebase.handleFirestoreError
import com.example.data.remote.ADMIN_EMAIL
import com.example.data.remote.AppReleaseInfo
import com.example.data.remote.GitHubUpdateService
import com.example.data.remote.isAdminEmail
import com.example.model.VyroProject
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

private const val TAG = "ProjectRepository"

class ProjectRepository(
    private val db: FirebaseFirestore,
    private val localDao: LocalProjectDao,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        db = FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        ),
        localDao = VyroProjectDatabase.getInstance(context.applicationContext).projectDao()
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google para sincronizar proyectos.")
    }

    fun observeProjects(userId: String): Flow<List<VyroProject>> {
        val localFlow = localDao.observeProjects(userId).map { entities ->
            entities.mapNotNull { entity ->
                VyroProjectSerializer.fromJson(entity.projectJson)
            }
        }

        val remoteFlow = flow {
            val uid = requireUserId()
            check(uid == userId) { "La sesión activa cambió." }
            val path = "users/$uid/projects"
            emitAll(
                db.collection("users").document(uid).collection("projects")
                    .snapshots()
                    .map { snapshot ->
                        snapshot.toObjects(
                            VideoProjectDoc::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        ).map { it.toDomain() }
                    }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val ex = firestoreError ?: (error as? Exception)
                        if (ex != null && auth.currentUser?.uid == uid) {
                            handleFirestoreError(ex, OperationType.LIST, path)
                        }
                        // Fallback gracefully to empty remote list while local Room continues serving
                        Log.w(TAG, "Remote project observation failed, relying on local cache", error)
                        emit(emptyList())
                    }
            )
        }

        return combine(localFlow, remoteFlow) { localList, remoteList ->
            val merged = LinkedHashMap<String, VyroProject>()
            // Prefer local when it has richer local paths/waveforms and newer or equal timestamp
            remoteList.forEach { merged[it.id] = it }
            localList.forEach { localProj ->
                val existing = merged[localProj.id]
                if (existing == null || localProj.updatedAtMs >= existing.updatedAtMs - 2000L) {
                    merged[localProj.id] = localProj
                }
            }
            merged.values.sortedByDescending { it.updatedAtMs }
        }
    }

    suspend fun getProject(projectId: String): VyroProject? {
        localDao.getProjectById(projectId)?.let { entity ->
            VyroProjectSerializer.fromJson(entity.projectJson)?.let { return it }
        }
        val uid = auth.currentUser?.uid ?: return null
        val path = "users/$uid/projects/$projectId"
        return try {
            val snap = db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .get().await()
            snap.toObject(VideoProjectDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?.toDomain()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            null
        }
    }

    suspend fun saveProject(project: VyroProject, syncToCloud: Boolean = true): Result<VyroProject> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val stamped = project.copy(
            userId = uid,
            updatedAtMs = System.currentTimeMillis()
        )
        // Always persist immediately in local Room storage for zero-lag editing & offline safety
        val json = VyroProjectSerializer.toJson(stamped)
        localDao.upsertProject(
            LocalProjectEntity(
                id = stamped.id,
                userId = uid,
                name = stamped.name,
                projectJson = json,
                updatedAtMs = stamped.updatedAtMs,
                syncedToCloud = false
            )
        )

        if (!syncToCloud) {
            return Result.success(stamped)
        }

        val docPath = "users/$uid/projects/${stamped.id}"
        return try {
            val docRef = db.collection("users").document(uid)
                .collection("projects").document(stamped.id)
            val existing = docRef.get().await()
            if (existing.exists()) {
                docRef.update(VideoProjectDoc.toUpdateMap(stamped, uid)).await()
            } else {
                docRef.set(VideoProjectDoc.toCreateMap(stamped, uid)).await()
            }
            localDao.upsertProject(
                LocalProjectEntity(
                    id = stamped.id,
                    userId = uid,
                    name = stamped.name,
                    projectJson = json,
                    updatedAtMs = stamped.updatedAtMs,
                    syncedToCloud = true
                )
            )
            Result.success(stamped)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteProject(projectId: String): Result<Unit> {
        localDao.deleteProjectById(projectId)
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val docPath = "users/$uid/projects/$projectId"
        return try {
            db.collection("users").document(uid)
                .collection("projects").document(projectId)
                .delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun syncUserSettings(settings: VyroUserSettings, displayName: String): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Usuario no autenticado."))
        val docPath = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Editor VYRO9" }.take(100)
            if (snap.exists()) {
                docRef.update(
                    mapOf(
                        "displayName" to safeName,
                        "theme" to settings.theme.id,
                        "language" to settings.languageCode,
                        "previewQuality" to settings.previewQuality.id,
                        "autoSaveEnabled" to settings.autoSaveEnabled,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "theme" to settings.theme.id,
                        "language" to settings.languageCode,
                        "previewQuality" to settings.previewQuality.id,
                        "autoSaveEnabled" to settings.autoSaveEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun fetchRemoteProfile(): UserProfileDoc? {
        val uid = auth.currentUser?.uid ?: return null
        val docPath = "users/$uid"
        return try {
            db.collection("users").document(uid).get().await()
                .toObject(UserProfileDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            null
        }
    }

    fun observeAppReleaseConfig(): Flow<AppReleaseInfo?> {
        if (auth.currentUser == null) return flowOf(null)
        val docPath = "app_config/release"
        return db.collection("app_config").document("release")
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snap ->
                val doc = snap.toObject(AppReleaseDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    ?: return@map null
                AppReleaseInfo(
                    latestVersionName = doc.latestVersionName,
                    latestVersionCode = doc.latestVersionCode.toInt().coerceAtLeast(1),
                    githubRepo = doc.githubRepo,
                    downloadUrl = doc.downloadUrl,
                    releaseNotes = doc.releaseNotes,
                    forceUpdate = doc.forceUpdate,
                    updatedByEmail = doc.updatedByEmail,
                    source = "Nube Administrador"
                )
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val ex = firestoreError ?: (error as? Exception)
                if (ex != null && auth.currentUser != null) {
                    handleFirestoreError(ex, OperationType.GET, docPath)
                }
                emit(null)
            }
    }

    suspend fun fetchAppReleaseConfig(): AppReleaseInfo? {
        val docPath = "app_config/release"
        return try {
            val snap = db.collection("app_config").document("release").get().await()
            val doc = snap.toObject(AppReleaseDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                ?: return null
            AppReleaseInfo(
                latestVersionName = doc.latestVersionName,
                latestVersionCode = doc.latestVersionCode.toInt().coerceAtLeast(1),
                githubRepo = doc.githubRepo,
                downloadUrl = doc.downloadUrl,
                releaseNotes = doc.releaseNotes,
                forceUpdate = doc.forceUpdate,
                updatedByEmail = doc.updatedByEmail,
                source = "Nube Administrador"
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            null
        }
    }

    suspend fun publishAppReleaseConfig(info: AppReleaseInfo): Result<AppReleaseInfo> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Debes iniciar sesión."))
        if (!isAdminEmail(user.email)) {
            return Result.failure(SecurityException("Solo el administrador ($ADMIN_EMAIL) puede publicar versiones."))
        }
        val normalizedRepo = GitHubUpdateService.normalizeRepoSlug(info.githubRepo)
            ?: return Result.failure(IllegalArgumentException("Usa el formato usuario/repositorio para GitHub."))
        val safeUrl = info.downloadUrl.trim().let { url ->
            if (url.startsWith("https://github.com/")) url
            else "https://github.com/$normalizedRepo/releases/latest"
        }.take(300)

        val payload = mapOf(
            "latestVersionName" to info.latestVersionName.trim().ifBlank { "1.0" }.take(32),
            "latestVersionCode" to info.latestVersionCode.coerceIn(1, 999999),
            "githubRepo" to normalizedRepo,
            "downloadUrl" to safeUrl,
            "releaseNotes" to info.releaseNotes.trim().take(1000),
            "forceUpdate" to info.forceUpdate,
            "updatedByEmail" to ADMIN_EMAIL,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        val docPath = "app_config/release"
        return try {
            db.collection("app_config").document("release").set(payload).await()
            Result.success(
                info.copy(
                    githubRepo = normalizedRepo,
                    downloadUrl = safeUrl,
                    updatedByEmail = ADMIN_EMAIL,
                    source = "Nube Administrador"
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    fun observeUserProStatus(email: String?): Flow<Boolean> {
        val clean = email?.trim()?.lowercase().orEmpty()
        if (clean.isBlank()) return flowOf(false)
        if (isAdminEmail(clean)) return flowOf(true)
        val docPath = "pro_members/$clean"
        return db.collection("pro_members").document(clean)
            .snapshots(MetadataChanges.EXCLUDE)
            .map { snap ->
                val doc = snap.toObject(ProMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                doc?.active == true && doc.plan == "PRO"
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val ex = firestoreError ?: (error as? Exception)
                if (ex != null && auth.currentUser != null) {
                    handleFirestoreError(ex, OperationType.GET, docPath)
                }
                emit(false)
            }
    }

    suspend fun checkUserProStatus(email: String?): Boolean {
        val clean = email?.trim()?.lowercase().orEmpty()
        if (clean.isBlank()) return false
        if (isAdminEmail(clean)) return true
        val docPath = "pro_members/$clean"
        return try {
            val snap = db.collection("pro_members").document(clean).get().await()
            val doc = snap.toObject(ProMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            doc?.active == true && doc.plan == "PRO"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docPath)
            false
        }
    }

    suspend fun listProMembers(): List<ProMemberDoc> {
        val user = auth.currentUser
        if (user == null || !isAdminEmail(user.email)) return emptyList()
        return try {
            db.collection("pro_members").get().await()
                .toObjects(ProMemberDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                .sortedBy { it.email }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, "pro_members")
            emptyList()
        }
    }

    suspend fun grantProAccess(targetEmail: String): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Debes iniciar sesión."))
        if (!isAdminEmail(user.email)) {
            return Result.failure(SecurityException("Solo $ADMIN_EMAIL puede asignar roles Pro."))
        }
        val clean = targetEmail.trim().lowercase()
        if (clean.length < 5 || !clean.contains("@")) {
            return Result.failure(IllegalArgumentException("Ingresa un correo electrónico válido."))
        }
        val payload = mapOf(
            "email" to clean,
            "plan" to "PRO",
            "active" to true,
            "grantedBy" to ADMIN_EMAIL,
            "updatedAt" to FieldValue.serverTimestamp()
        )
        return try {
            db.collection("pro_members").document(clean).set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "pro_members/$clean")
            Result.failure(e)
        }
    }

    suspend fun revokeProAccess(targetEmail: String): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("Debes iniciar sesión."))
        if (!isAdminEmail(user.email)) {
            return Result.failure(SecurityException("Solo $ADMIN_EMAIL puede revocar roles Pro."))
        }
        val clean = targetEmail.trim().lowercase()
        return try {
            db.collection("pro_members").document(clean).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "pro_members/$clean")
            Result.failure(e)
        }
    }
}
