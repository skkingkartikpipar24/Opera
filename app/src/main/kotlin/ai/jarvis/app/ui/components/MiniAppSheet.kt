package ai.jarvis.app.ui.components

import android.annotation.SuppressLint
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import ai.jarvis.app.selfmod.ActiveMiniApp
import ai.jarvis.app.voice.WakeWordDetectionService

/**
 * Interactive standalone Mini-App runner with a real native JavaScript bridge (`OperaBridge`).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun MiniAppDialog(
    miniApp: ActiveMiniApp,
    onDismiss: () -> Unit,
    onSendCommand: (String) -> Unit
) {
    val context = LocalContext.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color(0xFF0F1117)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xFF0F1117))
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF171A23))
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = miniApp.title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "OPERA Mini-App Runtime",
                            color = Color(0xFF10A37F),
                            fontSize = 11.sp
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close Mini-App",
                            tint = Color.White
                        )
                    }
                }
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                webViewClient = WebViewClient()
                                webChromeClient = WebChromeClient()
                                addJavascriptInterface(object {
                                    @JavascriptInterface
                                    fun speak(text: String) {
                                        WakeWordDetectionService.speak(text)
                                    }

                                    @JavascriptInterface
                                    fun runOperaCommand(command: String) {
                                        android.os.Handler(android.os.Looper.getMainLooper()).post {
                                            onSendCommand(command)
                                        }
                                    }

                                    @JavascriptInterface
                                    fun readFile(relPath: String): String {
                                        return ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
                                            .readSystemFile(relPath).getOrElse { "" }
                                    }

                                    @JavascriptInterface
                                    fun writeFile(relPath: String, content: String): Boolean {
                                        return kotlinx.coroutines.runBlocking {
                                            ai.jarvis.app.selfmod.OperaSystemFileManager.getInstance(context)
                                                .createOrEditSystemFile(relPath, content, append = false).isSuccess
                                        }
                                    }
                                }, "OperaBridge")
                                loadDataWithBaseURL("https://opera.local/", miniApp.htmlContent, "text/html", "UTF-8", null)
                            }
                        },
                        update = { wv ->
                            wv.loadDataWithBaseURL("https://opera.local/", miniApp.htmlContent, "text/html", "UTF-8", null)
                        }
                    )
                }
            }
        }
    }
}
