package com.gptremote.tv

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.media.MediaMetadataRetriever
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.LruCache
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.VideoFile
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class TvMainActivity : ComponentActivity() {

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ContextCompat.startForegroundService(this, Intent(this, TvCompanionService::class.java))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    background = Color(0xFF090D16),
                    surface = Color(0xFF111A2E),
                    primary = Color(0xFF22D3EE),
                )
            ) {
                val uiState by TvCompanionState.uiState.collectAsState()
                TvDashboardScreen(
                    uiState = uiState,
                    onOpenFile = ::openReceivedFile,
                    onSendFilesToPc = ::sendTvFilesToPc,
                    onSendFilesToPhone = ::sendTvFilesToPhone,
                )
            }
        }
    }

    private fun sendTvFilesToPhone(files: List<TvReceivedFile>) {
        val phoneHost = TvCompanionState.uiState.value.connectedPhone?.trim().orEmpty()
        if (phoneHost.isBlank()) {
            Toast.makeText(this, "Connect GPT Remote to this TV first", Toast.LENGTH_SHORT).show()
            return
        }
        if (files.isEmpty()) {
            Toast.makeText(this, "There are no TV files to send", Toast.LENGTH_SHORT).show()
            return
        }
        Thread {
            try {
                var sentCount = 0
                files.forEach { item ->
                    val file = File(item.absolutePath)
                    if (!file.isFile) return@forEach
                    val encodedName = URLEncoder.encode(file.name, "UTF-8")
                    val connection = (URL("http://$phoneHost:58770/upload?name=$encodedName").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 5000
                        readTimeout = 3_600_000
                        doOutput = true
                        setFixedLengthStreamingMode(file.length())
                        setRequestProperty("X-Filename", encodedName)
                        setRequestProperty("Connection", "close")
                    }
                    file.inputStream().buffered().use { input ->
                        connection.outputStream.buffered().use { output -> input.copyTo(output, 128 * 1024) }
                    }
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalStateException("GPT Remote returned HTTP $code")
                    connection.inputStream.bufferedReader().use { it.readText() }
                    connection.disconnect()
                    sentCount++
                }
                runOnUiThread {
                    Toast.makeText(this, "Sent $sentCount file(s) to GPT Remote", Toast.LENGTH_LONG).show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Could not send files to phone: ${error.message ?: "check the phone connection"}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun sendTvFilesToPc(host: String, files: List<TvReceivedFile>) {
        val cleanHost = host.trim().removePrefix("http://").removePrefix("https://").substringBefore("/")
        if (cleanHost.isBlank()) {
            Toast.makeText(this, "Enter the PC Wi-Fi IP address first", Toast.LENGTH_SHORT).show()
            return
        }
        if (files.isEmpty()) {
            Toast.makeText(this, "There are no TV files to send", Toast.LENGTH_SHORT).show()
            return
        }
        Thread {
            try {
                var sentCount = 0
                files.forEach { item ->
                    val file = File(item.absolutePath)
                    if (!file.isFile) return@forEach
                    val encodedName = URLEncoder.encode(file.name, "UTF-8")
                    val connection = (URL("http://$cleanHost:58768/upload?name=$encodedName").openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 5000
                        readTimeout = 3_600_000
                        doOutput = true
                        setFixedLengthStreamingMode(file.length())
                        setRequestProperty("X-Filename", encodedName)
                        setRequestProperty("Connection", "close")
                    }
                    file.inputStream().buffered().use { input ->
                        connection.outputStream.buffered().use { output -> input.copyTo(output, 128 * 1024) }
                    }
                    val code = connection.responseCode
                    if (code !in 200..299) throw IllegalStateException("PC returned HTTP $code")
                    connection.inputStream.bufferedReader().use { it.readText() }
                    connection.disconnect()
                    sentCount++
                }
                runOnUiThread {
                    Toast.makeText(this, "Sent $sentCount file(s) to PC", Toast.LENGTH_LONG).show()
                }
            } catch (error: Exception) {
                runOnUiThread {
                    Toast.makeText(this, "Could not send files: ${error.message ?: "check Wi-Fi and PC IP"}", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun openReceivedFile(item: TvReceivedFile) {
        val file = File(item.absolutePath)
        if (!file.exists()) {
            Toast.makeText(this, "File not found on TV storage", Toast.LENGTH_SHORT).show()
            return
        }
        val lower = file.name.lowercase(Locale.US)
        if (lower.endsWith(".apk") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (!packageManager.canRequestPackageInstalls()) {
                Toast.makeText(
                    this,
                    "Allow GPT Remote TV to install apps, then click the APK again",
                    Toast.LENGTH_LONG,
                ).show()
                runCatching {
                    startActivity(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES).apply {
                            data = Uri.parse("package:$packageName")
                        }
                    )
                }
                return
            }
        }

        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val ext = file.extension.lowercase(Locale.US)
        val mime = when {
            ext == "apk" -> "application/vnd.android.package-archive"
            ext.isNotBlank() -> MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
            else -> "*/*"
        }
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mime)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            startActivity(viewIntent)
        }.onFailure {
            val fallback = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "*/*")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching {
                startActivity(Intent.createChooser(fallback, "Open ${file.name}"))
            }.onFailure {
                Toast.makeText(this, "No TV app installed to open ${file.name}", Toast.LENGTH_LONG).show()
            }
        }
    }
}

@Composable
private fun TvDashboardScreen(
    uiState: TvCompanionUiState,
    onOpenFile: (TvReceivedFile) -> Unit,
    onSendFilesToPc: (String, List<TvReceivedFile>) -> Unit,
    onSendFilesToPhone: (List<TvReceivedFile>) -> Unit,
) {
    var showQr by remember { mutableStateOf(true) }
    var pcHost by remember { mutableStateOf("") }
    var castDismissedAt by remember { mutableLongStateOf(0L) }
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (true) {
            nowMs = System.currentTimeMillis()
            delay(1000L)
        }
    }

    val isCastingLive = uiState.castFrame != null &&
        (nowMs - uiState.castLastAtMs) < 5000L &&
        uiState.castLastAtMs > castDismissedAt

    if (isCastingLive && uiState.castFrame != null) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
        ) {
            Image(
                bitmap = uiState.castFrame.asImageBitmap(),
                contentDescription = "Live Phone Screen Cast",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            Surface(
                onClick = { castDismissedAt = uiState.castLastAtMs },
                color = Color(0xCC0F172A),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, Color(0xFF22D3EE)),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(20.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(Icons.Rounded.Cast, contentDescription = null, tint = Color(0xFF22D3EE))
                    Text(
                        "Phone Cast Live • OK to minimize",
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
        return
    }

    val qrBitmap = remember(uiState.qrPayload, showQr) {
        if (showQr && uiState.qrPayload.isNotBlank()) generateTvQrBitmap(uiState.qrPayload, 440) else null
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF090D16), Color(0xFF0F172A), Color(0xFF0B1120)),
                )
            )
            .padding(28.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Left panel: Identity, Wi-Fi IP, Pair Code, QR Code
            Column(
                modifier = Modifier
                    .weight(0.42f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    color = Color(0xFF131D33),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(54.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(Color(0xFF06B6D4), Color(0xFF2563EB)),
                                    )
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Tv,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "GPT Remote TV",
                                color = Color.White,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                uiState.deviceName,
                                color = Color(0xFF94A3B8),
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Surface(
                    color = Color(0xFF131D33),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                Icons.Rounded.Wifi,
                                contentDescription = null,
                                tint = Color(0xFF22D3EE),
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                if (uiState.localIps.isEmpty()) "Waiting for Wi-Fi IP..."
                                else "Wi-Fi IP: ${uiState.localIps.joinToString(", ")}",
                                color = Color.White,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 15.sp,
                            )
                        }
                        Text(
                            "Pair Code: ${uiState.pairCode}  •  HTTP ${TvCompanionService.HTTP_PORT}",
                            color = Color(0xFF38BDF8),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        if (uiState.connectedPhone != null) {
                            Text(
                                "Last Phone: ${uiState.connectedPhone}",
                                color = Color(0xFF4ADE80),
                                fontSize = 13.sp,
                            )
                        }
                    }
                }

                Surface(
                    color = Color(0xFF131D33),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Button(
                            onClick = { showQr = !showQr },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF1E293B),
                                contentColor = Color(0xFF22D3EE),
                            ),
                        ) {
                            Icon(Icons.Rounded.QrCode2, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(if (showQr) "Hide TV QR Code" else "Show TV QR Code")
                        }

                        if (qrBitmap != null) {
                            Box(
                                modifier = Modifier
                                    .size(190.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(Color.White)
                                    .padding(10.dp),
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "Scan from GPT Remote Phone App",
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                            Text(
                                "Scan in Phone App -> Smart TV -> File Share / Cast",
                                color = Color(0xFF94A3B8),
                                fontSize = 12.sp,
                            )
                        } else {
                            Text(
                                "QR Hidden • Phone on same Wi-Fi auto-discovers this TV.",
                                color = Color(0xFF94A3B8),
                                fontSize = 13.sp,
                            )
                        }
                    }
                }
            }

            // Right panel: Transfer Progress + Speed + Received Files & APKs (D-Pad Click to Open / Install)
            Column(
                modifier = Modifier
                    .weight(0.58f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val tp = uiState.transferProgress
                if (tp != null) {
                    val pct = if (tp.totalBytes > 0L) {
                        (tp.bytesDone.toFloat() / tp.totalBytes.toFloat()).coerceIn(0f, 1f)
                    } else 1f
                    val barColor = when {
                        tp.isComplete -> Color(0xFF4ADE80)
                        tp.isPaused -> Color(0xFFFBBF24)
                        else -> Color(0xFF22D3EE)
                    }
                    Surface(
                        color = Color(0xFF132238),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, barColor.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = when {
                                        tp.isComplete -> "Received ${tp.fileName}"
                                        tp.isPaused -> "Paused: ${tp.fileName}"
                                        else -> "Receiving ${tp.fileName}"
                                    },
                                    color = Color.White,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = if (tp.isPaused) {
                                        "Paused • ${(pct * 100).toInt()}%"
                                    } else {
                                        "${TvCompanionState.formatBytes(tp.bytesPerSec)}/s • ${(pct * 100).toInt()}%"
                                    },
                                    color = barColor,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            LinearProgressIndicator(
                                progress = { pct },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(99.dp)),
                                color = barColor,
                                trackColor = Color(0xFF1E293B),
                            )
                            if (!tp.isComplete) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    FilledTonalButton(
                                        onClick = { TvCompanionService.togglePauseFromTv() },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = Color(0xFF1E293B),
                                            contentColor = Color(0xFF22D3EE),
                                        ),
                                    ) {
                                        Icon(
                                            imageVector = if (tp.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (tp.isPaused) "Resume" else "Pause", fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { TvCompanionService.cancelFromTv() },
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, Color(0xFFF87171).copy(alpha = 0.65f)),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = null,
                                            tint = Color(0xFFF87171),
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Cancel", color = Color(0xFFF87171), fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                Surface(
                    color = Color(0xFF131D33),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            BasicTextField(
                                value = pcHost,
                                onValueChange = { pcHost = it },
                                singleLine = true,
                                textStyle = TextStyle(color = Color.White, fontSize = 14.sp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color(0xFF0B1120))
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                decorationBox = { inner ->
                                    if (pcHost.isBlank()) {
                                        Text("PC Wi-Fi IP address", color = Color(0xFF64748B), fontSize = 14.sp)
                                    }
                                    inner()
                                },
                            )
                            Button(
                                onClick = { onSendFilesToPc(pcHost, uiState.receivedFiles) },
                                enabled = pcHost.isNotBlank() && uiState.receivedFiles.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0EA5E9)),
                            ) {
                                Text("Send to PC")
                            }
                            OutlinedButton(
                                onClick = { onSendFilesToPhone(uiState.receivedFiles) },
                                enabled = uiState.connectedPhone != null && uiState.receivedFiles.isNotEmpty(),
                                border = BorderStroke(1.dp, Color(0xFF22D3EE)),
                            ) {
                                Text("Send to phone", color = Color(0xFF22D3EE))
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "Received Files & APKs (${uiState.receivedFiles.size})",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                "Press OK / Click to Open or Install",
                                color = Color(0xFF38BDF8),
                                fontSize = 13.sp,
                            )
                        }

                        if (uiState.receivedFiles.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center,
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        Icons.Rounded.FolderOpen,
                                        contentDescription = null,
                                        tint = Color(0xFF475569),
                                        modifier = Modifier.size(48.dp),
                                    )
                                    Text(
                                        "No files received yet",
                                        color = Color(0xFFCBD5E1),
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 16.sp,
                                    )
                                    Text(
                                        "Send APKs, movies, or photos from GPT Remote on your phone",
                                        color = Color(0xFF64748B),
                                        fontSize = 13.sp,
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                items(uiState.receivedFiles, key = { it.absolutePath }) { file ->
                                    TvFileRow(item = file, onClick = { onOpenFile(file) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private object TvThumbCache {
    private val cache = LruCache<String, Bitmap>(48)

    fun get(key: String): Bitmap? = cache.get(key)

    fun put(key: String, bmp: Bitmap) {
        cache.put(key, bmp)
    }
}

@Composable
private fun TvFileRow(
    item: TvReceivedFile,
    onClick: () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val lower = item.name.lowercase(Locale.US)
    val isVideo = lower.endsWith(".mp4") || lower.endsWith(".mkv") || lower.endsWith(".mov") ||
        lower.endsWith(".webm") || lower.endsWith(".avi") || lower.endsWith(".m4v")
    val isImage = lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") ||
        lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".bmp")
    val isApk = lower.endsWith(".apk")
    val icon = when {
        isApk -> Icons.Rounded.Android
        isVideo -> Icons.Rounded.VideoFile
        isImage -> Icons.Rounded.Image
        else -> Icons.Rounded.Description
    }
    val thumb by produceState<Bitmap?>(initialValue = TvThumbCache.get(item.absolutePath), item.absolutePath, item.sizeBytes) {
        val cached = TvThumbCache.get(item.absolutePath)
        if (cached != null) {
            value = cached
            return@produceState
        }
        if (!isVideo && !isImage && !isApk) {
            value = null
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            val loaded: Bitmap? = runCatching {
                when {
                    isVideo -> {
                        val mmr = MediaMetadataRetriever()
                        try {
                            mmr.setDataSource(item.absolutePath)
                            val frame = mmr.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                                ?: mmr.frameAtTime
                            frame?.let {
                                ThumbnailUtils.extractThumbnail(it, 112, 112, ThumbnailUtils.OPTIONS_RECYCLE_INPUT)
                            }
                        } finally {
                            runCatching { mmr.release() }
                        }
                    }
                    isImage -> {
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(item.absolutePath, bounds)
                        var sample = 1
                        while (bounds.outWidth / sample > 256 || bounds.outHeight / sample > 256) {
                            sample *= 2
                        }
                        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                        BitmapFactory.decodeFile(item.absolutePath, opts)?.let { bmp ->
                            ThumbnailUtils.extractThumbnail(bmp, 112, 112, ThumbnailUtils.OPTIONS_RECYCLE_INPUT)
                        }
                    }
                    isApk -> {
                        val pm = context.packageManager
                        @Suppress("DEPRECATION")
                        val pkgInfo = pm.getPackageArchiveInfo(item.absolutePath, 0)
                        val ai = pkgInfo?.applicationInfo?.apply {
                            sourceDir = item.absolutePath
                            publicSourceDir = item.absolutePath
                        }
                        val drw = ai?.loadIcon(pm)
                        if (drw != null) {
                            val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
                            val cvs = Canvas(bmp)
                            drw.setBounds(0, 0, cvs.width, cvs.height)
                            drw.draw(cvs)
                            bmp
                        } else null
                    }
                    else -> null
                }
            }.getOrNull()
            if (loaded != null) {
                TvThumbCache.put(item.absolutePath, loaded)
            }
            loaded
        }
    }
    val dateStr = remember(item.timestampMs) {
        SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(item.timestampMs))
    }

    Surface(
        onClick = onClick,
        color = if (focused) Color(0xFF1A2D4A) else Color(0xFF0E1627),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Color(0xFF22D3EE) else Color(0xFF1E293B),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged { focused = it.isFocused }
            .focusable(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (thumb != null) {
                Image(
                    bitmap = thumb!!.asImageBitmap(),
                    contentDescription = item.name,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, Color(0xFF334155), RoundedCornerShape(10.dp)),
                )
            } else {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = if (isApk) Color(0xFF4ADE80) else Color(0xFF22D3EE),
                    modifier = Modifier.size(32.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    item.name,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${TvCompanionState.formatBytes(item.sizeBytes)} • $dateStr",
                    color = Color(0xFF94A3B8),
                    fontSize = 12.sp,
                )
            }
            Text(
                if (lower.endsWith(".apk")) "INSTALL" else "OPEN",
                color = Color(0xFF22D3EE),
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
            )
        }
    }
}

private fun generateTvQrBitmap(payload: String, sizePx: Int): Bitmap? {
    return runCatching {
        val hints = mapOf(EncodeHintType.MARGIN to 1)
        val matrix = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix[x, y]) AndroidColor.BLACK else AndroidColor.WHITE
            }
        }
        Bitmap.createBitmap(pixels, sizePx, sizePx, Bitmap.Config.ARGB_8888)
    }.getOrNull()
}
