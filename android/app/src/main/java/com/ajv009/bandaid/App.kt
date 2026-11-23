package com.ajv009.bandaid

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import com.ajv009.bandaid.band.AndroidGb
import com.ajv009.bandaid.band.BandActivity
import com.ajv009.bandaid.band.BandSession
import com.ajv009.bandaid.band.GbLink
import com.ajv009.bandaid.band.ReRegisterWorker
import com.ajv009.bandaid.bridge.CallerGuard
import com.ajv009.bandaid.data.HistoryStore
import com.ajv009.bandaid.data.Settings
import com.ajv009.bandaid.faces.BrowseModel
import com.ajv009.bandaid.faces.FaceCache
import com.ajv009.bandaid.faces.FacesHub
import com.ajv009.bandaid.faces.GbFaces
import com.ajv009.bandaid.faces.ImageLoader
import com.ajv009.bandaid.faces.OptionStore
import com.ajv009.bandaid.faces.UrlZeppNet
import com.ajv009.bandaid.faces.ZeppClient
import com.ajv009.bandaid.pipeline.Pipeline
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.ajv009.bandaid.tree.TreeStore
import com.ajv009.bandaid.trigger.PressLog
import com.ajv009.bandaid.trigger.PressRunner

/** Holds the app-wide singletons; the voice service and the UI run in this one process. */
class App : Application() {
    lateinit var settings: Settings
        private set
    lateinit var history: HistoryStore
        private set
    lateinit var callers: CallerGuard
        private set
    lateinit var pipeline: Pipeline
        private set
    lateinit var trees: TreeStore
        private set
    lateinit var gb: GbLink
        private set
    lateinit var session: BandSession
        private set
    lateinit var bandActivity: BandActivity
        private set
    lateinit var faces: FacesHub
        private set
    lateinit var zepp: ZeppClient
        private set
    lateinit var browse: BrowseModel
        private set

    override fun onCreate() {
        super.onCreate()
        settings = Settings(this)
        history = HistoryStore(filesDir.resolve("history"))
        callers = CallerGuard(this)
        pipeline = Pipeline(this, settings, history)
        trees = TreeStore(this)
        gb = AndroidGb.link(this, callers)
        val runner = PressRunner({ trees.current }, { settings.current.hooks }, style = { settings.current.pressStyle })
        bandActivity = BandActivity(this)
        val pressLog = PressLog({ trees.current }, history::add)
        val keyPrefs = getSharedPreferences("band", Context.MODE_PRIVATE)
        session = BandSession({ trees.current }, { id, v, via, _ ->
            val started = System.currentTimeMillis()
            runner.press(id, v, via).also { pressLog.record(id, it, System.currentTimeMillis() - started) }
        },
            loadKey = { keyPrefs.getString("pressKey", null) }, saveKey = { keyPrefs.edit().putString("pressKey", it).apply() },
            style = { settings.current.pressStyle })
        zepp = ZeppClient(UrlZeppNet)
        val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val faceCache = FaceCache(filesDir.resolve("faces"), cacheDir.resolve("faces-browse"))
        val optionPrefs = getSharedPreferences("browse", Context.MODE_PRIVATE)
        browse = BrowseModel(zepp, appScope, object : OptionStore {
            override var saved: String?
                get() = optionPrefs.getString("options", null)
                set(v) { optionPrefs.edit().putString("options", v).apply() }
        }, faceCache)
        faces = FacesHub(GbFaces(gb, GbFaces.broadcaster(this)), zepp, ImageLoader(UrlZeppNet), faceCache, appScope)
        Thread { gb.register() }.start()
        ReRegisterWorker.schedule(this)
        getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(
            NotificationChannel(CHANNEL_DOWNLOADS, "Model downloads", NotificationManager.IMPORTANCE_LOW),
            NotificationChannel(CHANNEL_ALERTS, "Setup alerts", NotificationManager.IMPORTANCE_DEFAULT),
        ))
    }

    companion object {
        const val CHANNEL_DOWNLOADS = "downloads"
        const val CHANNEL_ALERTS = "alerts"

        fun get(context: Context): App = context.applicationContext as App
    }
}
