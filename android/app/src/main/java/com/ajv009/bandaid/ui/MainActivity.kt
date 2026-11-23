package com.ajv009.bandaid.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Watch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import com.ajv009.bandaid.ui.log.LogScreen
import com.ajv009.bandaid.ui.settings.SetupScreen
import com.ajv009.bandaid.ui.buttons.ButtonsScreen
import com.ajv009.bandaid.ui.faces.FacesPage
import com.ajv009.bandaid.ui.faces.FacesScreen
import com.ajv009.bandaid.ui.speech.VoicePart
import com.ajv009.bandaid.ui.speech.VoiceTab
import com.ajv009.bandaid.ui.webhook.WebhookPage

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { BandAidTheme { Home() } }
    }
}

private enum class Tab(val label: String, val title: String, val icon: ImageVector) {
    LOG("Log", "Log", Icons.Filled.History),
    BUTTONS("Buttons", "Band buttons", Icons.Filled.TouchApp),
    FACES("Faces", "Watch faces", Icons.Filled.Watch),
    VOICE("Voice", "Voice", Icons.Filled.GraphicEq),
    SETUP("Setup", "Setup", Icons.Filled.Settings),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Home() {
    var tab by rememberSaveable { mutableStateOf(Tab.LOG) }
    var voicePart by rememberSaveable { mutableStateOf(VoicePart.SPEECH) }
    var webhookPage by rememberSaveable { mutableStateOf(WebhookPage.MAIN) }
    var facesPage by rememberSaveable { mutableStateOf(FacesPage.LIST) }
    val inFacesSub = tab == Tab.FACES && facesPage != FacesPage.LIST
    val inSubPage = (tab == Tab.VOICE && webhookPage != WebhookPage.MAIN) || inFacesSub
    val back = { if (inFacesSub) facesPage = if (facesPage == FacesPage.DETAIL) FacesPage.BROWSE else FacesPage.LIST else webhookPage = WebhookPage.MAIN }
    BackHandler(enabled = inSubPage) { back() }
    Scaffold(
        topBar = {
            TopAppBar(navigationIcon = {
                if (inSubPage) IconButton(onClick = { back() }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back")
                }
            }, title = {
                // Small app name above the tab title, so the title isn't read as the app's name
                Column {
                    Text("GB Band-Aid", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(if (inFacesSub) facesPage.title.orEmpty() else if (inSubPage) webhookPage.title else tab.title)
                }
            })
        },
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it; webhookPage = WebhookPage.MAIN },
                        icon = { Icon(it.icon, contentDescription = null) },
                        label = { Text(it.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                Tab.BUTTONS -> ButtonsScreen()
                Tab.FACES -> FacesScreen(facesPage) { facesPage = it }
                Tab.VOICE -> VoiceTab(voicePart, { voicePart = it }, webhookPage, { webhookPage = it },
                    openServers = { webhookPage = WebhookPage.MAIN; tab = Tab.SETUP })
                Tab.LOG -> LogScreen(onOpenSpeech = { voicePart = VoicePart.SPEECH; tab = Tab.VOICE }, onOpenSetup = { tab = Tab.SETUP })
                Tab.SETUP -> SetupScreen()
            }
        }
    }
}
