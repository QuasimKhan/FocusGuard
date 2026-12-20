package com.focusguard.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import androidx.work.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.KeyStore
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal fun InputStream.readBounded(limit: Int = 30 * 1024 * 1024): ByteArray = use {
    val out = ByteArrayOutputStream()
    val bytes = ByteArray(8192)
    while (true) {
        val count = it.read(bytes)
        if (count < 0) break
        require(count > 0 && out.size() + count <= limit)
        out.write(bytes, 0, count)
    }
    out.toByteArray()
}

// A document is publishable only after the provider closes it and returns identical content.
internal fun writeGeneration(raw: ByteArray, open: () -> java.io.OutputStream?, verify: () -> Boolean,
                             discard: () -> Unit) {
    try {
        requireNotNull(open()).use { it.write(raw) }
        check(verify())
    } catch (failure: Exception) {
        runCatching(discard)
        throw failure
    }
}

data class BackupStatus(val enabled: Boolean = false, val saved: Long = 0, val message: String = "")

class BackupManager(private val context: Context) {
    private val prefs by lazy { context.getSharedPreferences("backup_device", Context.MODE_PRIVATE) }
    private val system by lazy { AtomicFile(File(context.filesDir, "portable.json")) }
    private val io = Mutex()
    private val schedule = Mutex()
    private var pending: Job? = null
    private var urgent = false
    val status = MutableStateFlow(BackupStatus())
    private val resolver get() = context.contentResolver

    private fun publish(message: String) {
        status.value = BackupStatus(prefs.contains("tree"),prefs.getLong("verified",0),message)
    }

    fun systemSnapshot(): Snapshot? {
        if (!system.baseFile.exists() && !File(system.baseFile.path + ".bak").exists()) return null
        return Snapshot.decode(system.openRead().readBounded(Snapshot.MAX_PAYLOAD))
    }

    fun preserve(state: FocusState) {
        atomicWrite(AtomicFile(File(context.noBackupFilesDir, "before-restore.json")), Snapshot.from(state).encode())
    }

    private fun atomicWrite(file: AtomicFile, raw: ByteArray) {
        val stream = file.startWrite()
        try {
            stream.write(raw)
            file.finishWrite(stream)
        } catch (e: Exception) {
            file.failWrite(stream)
            throw e
        }
    }

    fun resume(state: FocusState) {
        if (prefs.getLong("published",-1) != state.revision || !system.baseFile.exists()) changed(state,true)
        else {
            if (prefs.contains("tree") && prefs.getLong("exported",-1) != state.revision) enqueue()
            publish(if (prefs.contains("tree")) {
                if (prefs.getLong("exported",-1) == state.revision) "Verified local copy" else "Changes pending"
            } else "")
        }
    }

    // Coalesce high-frequency usage writes. Settings and completed sessions take priority.
    @Synchronized fun changed(state: FocusState, immediate: Boolean = false) {
        publish(if (prefs.contains("tree")) "Changes pending" else "")
        if (pending?.isActive == true) {
            if (!immediate || urgent) return
            pending?.cancel()
        }
        urgent = immediate
        pending = context.repo.scope.launch {
            delay(if (immediate) 1200L else 60000L)
            schedule.withLock {
                val latest = context.repo.state.value ?: state
                try {
                    atomicWrite(system,Snapshot.from(latest).validate().encode())
                    prefs.edit().putLong("published",latest.revision).apply()
                    if (prefs.contains("tree")) enqueue()
                } catch (e: Exception) {
                    if (e is CancellationException) throw e
                    publish("Backup pending. Retry when storage is available.")
                } finally {
                    synchronized(this@BackupManager) {
                        if (pending == coroutineContext[Job]) {
                            pending = null
                            val current = context.repo.state.value
                            if (current != null && (current.days !== latest.days || current.settings != latest.settings))
                                changed(current, current.settings != latest.settings)
                        }
                    }
                }
            }
        }
    }

    private fun enqueue() {
        val request = OneTimeWorkRequestBuilder<LocalBackupWorker>().setInitialDelay(2, TimeUnit.SECONDS).build()
        WorkManager.getInstance(context).enqueueUniqueWork("focus-backup", ExistingWorkPolicy.KEEP, request)
    }

    private fun wrappingKey(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "focus-export"
        (store.getKey(alias,null) as? SecretKey)?.let { return it }
        check(create)
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(alias,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setKeySize(256)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }

    suspend fun enable(tree: Uri, pass: CharArray) = withContext(Dispatchers.IO) {
        io.withLock {
            resolver.takePersistableUriPermission(tree, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val salt = BackupCrypto.randomSalt()
            val secret = BackupCrypto.derive(pass,salt)
            val wrapping = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, wrappingKey(true)) }
            val wrapped = wrapping.doFinal(secret.encoded)
            check(prefs.edit().clear().putString("tree",tree.toString())
                .putString("salt",BackupCrypto.encode(salt)).putString("nonce",BackupCrypto.encode(wrapping.iv))
                .putString("wrapped",BackupCrypto.encode(wrapped)).commit())
            publish("Changes pending")
        }
        enqueue()
    }

    suspend fun disable() = withContext(Dispatchers.IO) {
        io.withLock {
            val folder = prefs.getString("tree",null)
            check(prefs.edit().clear().commit())
            folder?.let { runCatching { resolver.releasePersistableUriPermission(Uri.parse(it),
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
            KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry("focus-export")
            publish("Automatic saves stopped. Saved files remain in Documents.")
        }
    }

    suspend fun export() = withContext(Dispatchers.IO) {
        io.withLock {
            val tree = prefs.getString("tree",null)?.let(Uri::parse) ?: return@withLock
            fun value(k: String) = requireNotNull(prefs.getString(k,null))
            try {
                val wrapping = Cipher.getInstance("AES/GCM/NoPadding")
                wrapping.init(Cipher.DECRYPT_MODE, wrappingKey(false), GCMParameterSpec(128, BackupCrypto.decode(value("nonce"))))
                val bytes = wrapping.doFinal(BackupCrypto.decode(value("wrapped")))
                val secret = try { SecretKeySpec(bytes,"AES") } finally { bytes.fill(0) }
                val source = requireNotNull(context.repo.state.value)
                val snapshot = Snapshot.from(source)
                val raw = BackupCrypto.seal(snapshot.encode(),secret,value("salt"))
                val folder = DocumentsContract.buildDocumentUriUsingTree(tree,DocumentsContract.getTreeDocumentId(tree))
                val uri = requireNotNull(DocumentsContract.createDocument(resolver,folder,"application/json",
                    "FocusGuard-${snapshot.savedAt}.json"))
                val previous = prefs.getString("previous",null)
                val latest = prefs.getString("latest",null)
                check(uri.toString() != previous && uri.toString() != latest)
                writeGeneration(raw, { resolver.openOutputStream(uri,"w") }, {
                    BackupCrypto.open(requireNotNull(resolver.openInputStream(uri)).readBounded()) { secret } == snapshot
                }, { DocumentsContract.deleteDocument(resolver,uri) })
                check(prefs.edit().putString("previous",latest).putString("latest",uri.toString())
                    .putLong("exported",source.revision).putLong("verified",snapshot.savedAt).commit())
                if (previous != null && previous != latest && previous != uri.toString()) {
                    runCatching { DocumentsContract.deleteDocument(resolver,Uri.parse(previous)) }
                }
                publish("Verified local copy")
                if (context.repo.state.value?.days !== source.days || context.repo.state.value?.settings != source.settings) changed(source)
            } catch (e: Exception) {
                if (e is CancellationException) throw e
                publish("Save failed. Check free space or choose the folder again.")
                throw e
            }
        }
    }

    suspend fun read(uri: Uri, pass: CharArray): Snapshot = withContext(Dispatchers.IO) {
        try {
            val data = requireNotNull(resolver.openInputStream(uri)).readBounded()
            BackupCrypto.open(data) { BackupCrypto.derive(pass,it) }
        } finally { pass.fill(0.toChar()) }
    }
}

class LocalBackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context,params) {
    override suspend fun doWork(): Result {
        return try {
            applicationContext.repo.initialize().join()
            applicationContext.repo.backup.export()
            Result.success()
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }
}
