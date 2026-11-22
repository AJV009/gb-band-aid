package com.ajv009.bandaid.bridge

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/** An app that tried to talk to the voice service, identified by package name and signing certificate. */
data class Caller(val pkg: String, val label: String, val cert: String) {
    fun matches(other: Caller) = pkg == other.pkg && cert == other.cert
}

/**
 * Decides which apps may send audio. A package name alone can be faked by any app, so an app is only
 * trusted when both its package name and its signing certificate (SHA-256) match one the user allowed.
 * Unknown callers are listed as pending until the user allows or dismisses them.
 */
class CallerGuard(private val context: Context) {
    private val prefs = context.getSharedPreferences("callers", Context.MODE_PRIVATE)
    private val allowedFlow = MutableStateFlow(read(ALLOWED))
    private val pendingFlow = MutableStateFlow(read(PENDING))
    private val verdicts = HashMap<String, Boolean>()

    val allowed: StateFlow<List<Caller>> = allowedFlow
    val pending: StateFlow<List<Caller>> = pendingFlow

    /** Called for every message, so the answer is cached until the lists change or the uid's packages (or their update times) change, which covers a uid reused after an uninstall. */
    @Synchronized
    fun isAllowed(uid: Int): Boolean {
        val vkey = verdictKey(uid, currentPackages(uid))
        verdicts[vkey]?.let { return it }
        val callers = identify(uid)
        val ok = callers.any { c -> allowedFlow.value.any { it.matches(c) } }
        if (!ok) callers.filter { c -> pendingFlow.value.none { it.matches(c) } }
            .takeIf { it.isNotEmpty() }
            ?.let { save(PENDING, pendingFlow.value + it) }
        verdicts[vkey] = ok
        return ok
    }

    /**
     * True when the installed [pkg] is an allowed caller (package + signing certificate). An unknown but
     * installed package is added to the pending list, so the user can approve it.
     */
    fun isAllowedPackage(pkg: String): Boolean =
        runCatching { isAllowed(context.packageManager.getPackageUid(pkg, 0)) }.getOrDefault(false)

    /** The newest pending caller, for the "allow this app?" notification. */
    fun latestPending(): Caller? = pendingFlow.value.lastOrNull()

    @Synchronized
    fun allow(caller: Caller) {
        save(ALLOWED, allowedFlow.value.filterNot { it.matches(caller) } + caller)
        save(PENDING, pendingFlow.value.filterNot { it.matches(caller) })
    }

    /** Makes [list] the allowed callers (a backup import); pending ones that are now allowed are cleared. */
    @Synchronized
    fun replaceAllowed(list: List<Caller>) {
        save(ALLOWED, list)
        save(PENDING, pendingFlow.value.filterNot { p -> list.any { it.matches(p) } })
    }

    @Synchronized
    fun dismiss(caller: Caller) = save(PENDING, pendingFlow.value.filterNot { it.matches(caller) })

    @Synchronized
    fun revoke(caller: Caller) = save(ALLOWED, allowedFlow.value.filterNot { it.matches(caller) })

    private fun currentPackages(uid: Int): List<Pair<String, Long>> {
        val pm = context.packageManager
        return pm.getPackagesForUid(uid).orEmpty().map { pkg ->
            pkg to (runCatching { pm.getPackageInfo(pkg, 0).lastUpdateTime }.getOrDefault(-1L))
        }
    }

    private fun identify(uid: Int): List<Caller> {
        val pm = context.packageManager
        return pm.getPackagesForUid(uid).orEmpty().mapNotNull { pkg ->
            runCatching {
                val info = pm.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
                val signers = info.signingInfo?.apkContentsSigners.orEmpty()
                val cert = signers.map { sha256(it.toByteArray()) }.sorted().joinToString(",")
                val label = info.applicationInfo?.loadLabel(pm)?.toString() ?: pkg
                Caller(pkg, label, cert)
            }.getOrNull()
        }
    }

    private fun save(key: String, list: List<Caller>) {
        prefs.edit().putString(key, JSONArray(list.map {
            JSONObject().put("pkg", it.pkg).put("label", it.label).put("cert", it.cert)
        }).toString()).apply()
        if (key == ALLOWED) allowedFlow.value = list else pendingFlow.value = list
        verdicts.clear()
    }

    private fun read(key: String): List<Caller> = runCatching {
        val array = JSONArray(prefs.getString(key, "[]"))
        (0 until array.length()).map {
            val o = array.getJSONObject(it)
            Caller(o.getString("pkg"), o.getString("label"), o.getString("cert"))
        }
    }.getOrDefault(emptyList())

    companion object {
        private const val ALLOWED = "allowed"
        private const val PENDING = "pending"

        /** Cache key for a uid and its packages with their last update times. */
        fun verdictKey(uid: Int, packages: List<Pair<String, Long>>): String =
            "$uid|" + packages.sortedBy { it.first }.joinToString(",") { "${it.first}:${it.second}" }

        fun sha256(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(":") { "%02X".format(it) }
    }
}
