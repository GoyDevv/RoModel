package com.logosforgestudios.rublend

import android.content.Context
import android.content.pm.ActivityInfo
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.logosforgestudios.rublend.engine.io.ProjectStorage
import com.logosforgestudios.rublend.engine.scene.StudioSettings
import com.logosforgestudios.rublend.ui.hub.ProjectHubScreen
import com.logosforgestudios.rublend.ui.setup.SetupScreen
import com.logosforgestudios.rublend.ui.studio.StudioScreen
import com.logosforgestudios.rublend.ui.studio.StudioViewModel
import com.logosforgestudios.rublend.ui.theme.RuBlendTheme
import java.io.File

private const val CRASH_FILE = "last_crash.txt"

private sealed interface AppDestination {
    data object Setup : AppDestination
    data object ProjectHub : AppDestination
    data class Studio(val projectId: String) : AppDestination
}

private fun installCrashLogger(context: Context) {
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
        runCatching {
            File(context.filesDir, CRASH_FILE)
                .writeText(Log.getStackTraceString(throwable))
        }
        previous?.uncaughtException(thread, throwable)
    }
}

private fun readLastCrash(context: Context): String? = runCatching {
    File(context.filesDir, CRASH_FILE)
        .takeIf { it.exists() }
        ?.readText()
        ?.take(900)
}.getOrNull()

private fun clearLastCrash(context: Context) {
    runCatching { File(context.filesDir, CRASH_FILE).delete() }
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        installCrashLogger(applicationContext)

        // Lock landscape orientation for the 3D studio workspace
        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE

        enableEdgeToEdge()
        configureImmersiveFullscreen()

        setContent {
            RuBlendRoot()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureImmersiveFullscreen()
        }
    }

    private fun configureImmersiveFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }
}

@Composable
private fun RuBlendRoot() {
    val context = LocalContext.current
    val studioViewModel: StudioViewModel = viewModel()
    val studioState by studioViewModel.uiState.collectAsState()

    var settings by remember {
        mutableStateOf(ProjectStorage.loadSettings(context))
    }
    var activeProjectId by remember { mutableStateOf<String?>(null) }
    var crashText by remember { mutableStateOf(readLastCrash(context)) }

    val destination: AppDestination = when {
        !settings.setupComplete -> AppDestination.Setup
        activeProjectId == null -> AppDestination.ProjectHub
        else -> AppDestination.Studio(activeProjectId!!)
    }

    val destinationName = when (destination) {
        is AppDestination.Setup -> "Setup"
        is AppDestination.ProjectHub -> "ProjectHub"
        is AppDestination.Studio -> "Studio"
    }

    RuBlendTheme(preset = settings.themePreset) {
        Box(modifier = Modifier.fillMaxSize()) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background
            ) {
                AnimatedContent(
                    targetState = destination,
                    transitionSpec = {
                        (fadeIn(animationSpec = tween(220)) +
                            scaleIn(initialScale = 0.98f, animationSpec = tween(220))) togetherWith
                            (fadeOut(animationSpec = tween(180)) +
                                scaleOut(targetScale = 1.01f, animationSpec = tween(180)))
                    },
                    label = "RuBlendRootNavigation"
                ) { target ->
                    when (target) {
                        is AppDestination.Setup -> {
                            SetupScreen(
                                initialSettings = settings,
                                onSetupCompleted = { completedSettings ->
                                    ProjectStorage.saveSettings(context, completedSettings)
                                    settings = completedSettings
                                }
                            )
                        }

                        is AppDestination.ProjectHub -> {
                            ProjectHubScreen(
                                settings = settings,
                                onOpenProject = { projectId ->
                                    studioViewModel.loadProject(projectId)
                                    activeProjectId = projectId
                                },
                                onSettingsChanged = { updatedSettings: StudioSettings ->
                                    ProjectStorage.saveSettings(context, updatedSettings)
                                    settings = updatedSettings
                                }
                            )
                        }

                        is AppDestination.Studio -> {
                            StudioScreen(
                                viewModel = studioViewModel,
                                onBackToHub = {
                                    studioViewModel.saveProject()
                                    activeProjectId = null
                                }
                            )
                        }
                    }
                }
            }

            // ---- DEBUG OVERLAY (remove later) ----
            Text(
                text = "dest=$destinationName | project=${activeProjectId?.take(8) ?: "none"} | " +
                    "nodes=${studioState.scene.nodes.size} | status=${studioState.statusMessage ?: "-"}",
                color = Color(0xFF9EE493),
                fontSize = 10.sp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .background(Color(0xCC000000))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            )

            crashText?.let { text ->
                Text(
                    text = "LAST CRASH (tap to dismiss):\n$text",
                    color = Color(0xFFFF8A80),
                    fontSize = 9.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .background(Color(0xEE000000))
                        .padding(8.dp)
                        .clickable {
                            clearLastCrash(context)
                            crashText = null
                        }
                )
            }
        }
    }
}
