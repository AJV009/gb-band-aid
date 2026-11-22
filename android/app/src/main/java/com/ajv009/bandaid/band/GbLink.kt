package com.ajv009.bandaid.band

import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Band app id (decimal text on the intent API); must match the id in the band app. */
const val BAND_APP_ID = 5271193

/** Where the band's Bluetooth address is kept between runs. */
interface BandAddressStore {
    /** The band's address, or null when not known yet. */
    var address: String?
}

/**
 * The link to Gadgetbridge's watch-app intent API. Gadgetbridge builds and strips the transport frames itself,
 * so only base64 JSON bodies are exchanged. Gadgetbridge drops any request without a `device` extra, so every
 * message carries the stored band address; without one, nothing is sent and [status] says so.
 *
 * Messages go to every installed package whose name starts with the Gadgetbridge prefix (the list of allowed
 * voice callers is a separate thing); Gadgetbridge treats the creator of the `replyTo` PendingIntent as the
 * companion app. [installedPackages] and [transmit] are injected so the logic runs without Android.
 */
class GbLink(
    private val store: BandAddressStore,
    private val installedPackages: () -> List<String>,
    private val transmit: (Transmission) -> Unit,
) {
    /** One broadcast to make: [payload] is null for a plain registration. */
    data class Transmission(val pkg: String, val appId: String, val payload: String?, val device: String)

    /** What the last registration or send found. */
    enum class Status { NEEDS_ADDRESS, NO_GADGETBRIDGE, SENT }

    private val statusFlow = MutableStateFlow(if (store.address == null) Status.NEEDS_ADDRESS else Status.NO_GADGETBRIDGE)
    private val targetsFlow = MutableStateFlow(emptyList<String>())

    /** For the setup screen: "Band address needed", "no Gadgetbridge found" or fine. */
    val status: StateFlow<Status> = statusFlow

    /** The Gadgetbridge packages the last message went to. */
    val targets: StateFlow<List<String>> = targetsFlow

    /** The stored band address, or null. */
    val bandAddress: String? get() = store.address

    /** Stores [address] (what the setup screen saves) and registers again with it. */
    fun setBandAddress(address: String) {
        store.address = address.trim().ifEmpty { null }
        register()
    }

    /** Keeps the address of the first message's `device` extra when none is stored, then registers with it. */
    fun learnAddress(device: String?) {
        if (device.isNullOrBlank() || store.address != null) return
        setBandAddress(device)
    }

    /** Registers as the companion for the band app (the send intent without a payload). Does nothing without an address. */
    fun register() = broadcast(null)

    /** Sends [msg] to the band at the stored address. */
    fun send(msg: BandMessage) = broadcast(PayloadCodec.encode(msg.toJson()))

    private fun broadcast(payload: String?) {
        val device = store.address
        if (device == null) { statusFlow.value = Status.NEEDS_ADDRESS; return }
        val targets = installedPackages().filter { it.startsWith(GB_PREFIX) }.distinct()
        targetsFlow.value = targets
        statusFlow.value = if (targets.isEmpty()) Status.NO_GADGETBRIDGE else Status.SENT
        for (pkg in targets) {
            runCatching { transmit(Transmission(pkg, BAND_APP_ID.toString(), payload, device)) }
                .onFailure { Log.w(TAG, "send to $pkg failed: ${it.javaClass.simpleName}") }
        }
    }

    companion object {
        const val ACTION_SEND = "nodomain.freeyourgadget.gadgetbridge.command.SEND_WATCH_APP_MESSAGE"
        const val ACTION_RECEIVE = "nodomain.freeyourgadget.gadgetbridge.action.WATCH_APP_MESSAGE"
        const val GB_PREFIX = "nodomain.freeyourgadget.gadgetbridge"
        private const val TAG = "GbLink"
    }
}
