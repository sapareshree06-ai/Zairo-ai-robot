package com.zairo
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import android.os.Bundle
//import androidx.compose.ui.tooling.preview.Preview
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.Stroke
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import androidx.compose.runtime.*
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.delay
import kotlin.random.Random
import androidx.compose.animation.core.*
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import android.annotation.SuppressLint
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.*
import androidx.camera.core.Preview
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.CameraSelector
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import android.content.Context
import android.content.Intent
import android.speech.SpeechRecognizer
import android.speech.RecognizerIntent
import android.speech.RecognitionListener
import android.speech.tts.TextToSpeech
import java.io.IOException
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.shape.CircleShape
import android.util.Log
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.animation.core.animateFloatAsState
import kotlin.math.sin
import kotlin.math.cos



enum class ZairoState {
    IDLE,
    LISTENING,
    HAPPY,
    SAD,
    ANGRY,
    ANNOYED,
    RAGEBAITED,
    EXCITED,
    CUTE
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Keep screen always on
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        // Hide system bars (status + navigation)
        WindowCompat.setDecorFitsSystemWindows(window, false)

        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        setContent {
            RobotFace()
        }
    }
}
@SuppressLint("UnsafeOptInUsageError")
@Composable
fun CameraView(onFaceDetected: (Float, Float) -> Unit) {

    val context = androidx.compose.ui.platform.LocalContext.current

    AndroidView(
        modifier = Modifier.size(1.dp),
        factory = { ctx ->
        val previewView = PreviewView(ctx)

        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)

        cameraProviderFuture.addListener({

            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider!!)
            }

            val faceDetector = FaceDetection.getClient(
                FaceDetectorOptions.Builder()
                    .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                    .build()
            )

            val analysis = ImageAnalysis.Builder().build()

            analysis.setAnalyzer(ContextCompat.getMainExecutor(ctx)) { imageProxy ->

                val mediaImage = imageProxy.image
                if (mediaImage != null) {

                    val image = InputImage.fromMediaImage(
                        mediaImage,
                        imageProxy.imageInfo.rotationDegrees
                    )

                    faceDetector.process(image)
                        .addOnSuccessListener { faces ->

                            if (faces.isNotEmpty()) {

                                val face = faces[0]
                                val centerX = face.boundingBox.centerX().toFloat()
                                val centerY = face.boundingBox.centerY().toFloat()

                                val width = image.width.toFloat()
                                val height = image.height.toFloat()

                                // Normalize (-1 to 1)
                                val normalizedX = (centerX / width - 0.5f) * 2
                                val normalizedY = (centerY / height - 0.5f) * 2

                                onFaceDetected(-normalizedX, normalizedY) // flip X
                                println("FACE DETECTED: $normalizedX , $normalizedY")
                            }

                        }

                        .addOnCompleteListener {
                            imageProxy.close()
                        }
                }
            }

            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(
                ctx as ComponentActivity,
                CameraSelector.DEFAULT_FRONT_CAMERA,
                preview,
                analysis
            )

        }, ContextCompat.getMainExecutor(ctx))

        previewView
    })
}

fun startListening(
    context: Context,
    tts: TextToSpeech,
    onListeningChange: (Boolean) -> Unit,
    onResult: (String) -> Unit
){

    val recognizer = SpeechRecognizer.createSpeechRecognizer(context)

    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
            RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
    }

    recognizer.setRecognitionListener(object : RecognitionListener {

        override fun onReadyForSpeech(params: Bundle?) {
            Log.d("VOICE", "READY")
        }

        override fun onBeginningOfSpeech() {
            onListeningChange(true)
            Log.d("VOICE", "USER STARTED SPEAKING")

            // 🔥 INTERRUPT AI SPEECH
            if (tts.isSpeaking) {
                tts.stop()
                Log.d("VOICE", "TTS INTERRUPTED")
            }
        }

        override fun onEndOfSpeech() {
            onListeningChange(false)
            Log.d("VOICE", "USER STOPPED SPEAKING")

            // restart listening quickly
            recognizer.startListening(intent)
        }

        override fun onResults(results: Bundle?) {

            val text = results
                ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                ?.get(0)

            Log.d("VOICE", "RESULT: $text")

            if (!text.isNullOrBlank()) {
                onResult(text)
            }

            // restart listening
            recognizer.startListening(intent)
        }

        override fun onError(error: Int) {
            Log.d("VOICE", "ERROR: $error")

            onListeningChange(false)

            android.os.Handler().postDelayed({
                recognizer.startListening(intent)
            }, 1000)
        }

        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onPartialResults(partialResults: Bundle?) {}
        override fun onEvent(eventType: Int, params: Bundle?) {}
    })

    recognizer.startListening(intent)
}
//@Preview(showBackground = true, widthDp = 800, heightDp = 400)
@Composable

fun RobotFace() {

    val context = androidx.compose.ui.platform.LocalContext.current

    var isListening by remember { mutableStateOf(false) }
    var textState by remember { mutableStateOf("") }

    val tts = remember {
        TextToSpeech(context) {}
    }

    // 🎤 Start listening ONCE
    LaunchedEffect(Unit) {

        // Permissions
        if (ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                context as ComponentActivity,
                arrayOf(Manifest.permission.RECORD_AUDIO),
                101
            )
        }

        startListening(
            context,
            tts,
            onListeningChange = {
                isListening = it
                Log.d("VOICE", "Listening: $it")
            }
        ) { userText ->

            Log.d("VOICE", "USER: $userText")

            textState = userText

            getAIResponse(userText) { reply ->

                Log.d("VOICE", "AI: $reply")

                if (!reply.isNullOrBlank()) {
                    if (tts.isSpeaking) tts.stop()

                    if (tts.isSpeaking) {
                        tts.stop()
                    }

                    tts.speak(reply, TextToSpeech.QUEUE_FLUSH, null, "ZAIRO_REPLY")
                }
            }
        }
    }

    // UI
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Black
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxSize()
        ) {

            val currentState = if (isListening) ZairoState.LISTENING else ZairoState.IDLE

            ZairoFace(
                state = currentState,
                amplitude = 0.5f // later you can connect mic RMS here
            )
        }
    }
}


@Composable
fun ZairoFace(
    state: ZairoState,
    amplitude: Float
) {

    val targetColor = when (state) {
        ZairoState.IDLE -> Color(0xFF00E5FF)
        ZairoState.LISTENING -> Color(0xFF2979FF)
        ZairoState.HAPPY -> Color(0xFF00E676)
        ZairoState.EXCITED -> Color(0xFFFFD600)
        ZairoState.SAD -> Color(0xFF90A4AE)
        ZairoState.ANNOYED -> Color(0xFFFF9100)
        ZairoState.ANGRY -> Color(0xFFFF1744)
        ZairoState.RAGEBAITED -> Color(0xFFD500F0)
        ZairoState.CUTE -> Color(0xFFF06292)
    }

    val animatedColor by animateColorAsState(targetValue = targetColor)

    val scale = remember { Animatable(1f) }

    LaunchedEffect(state) {
        if (state == ZairoState.LISTENING) {
            while (true) {
                scale.animateTo(1.03f, tween(400, easing = FastOutSlowInEasing))
                scale.animateTo(1f, tween(400, easing = FastOutSlowInEasing))
            }
        } else {
            scale.animateTo(1f, tween(600))
        }
    }

    // 👁 Blink logic
    var blink by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            delay((2000..4000).random().toLong())
            blink = true
            delay(220)
            blink = false
        }
    }

    Row(
        horizontalArrangement = Arrangement.spacedBy(40.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.graphicsLayer (
            scaleX = scale.value,
            scaleY = scale.value
        )
    ) {

        EyeCanvas(state, animatedColor, blink, offset = -1f)
        EyeCanvas(state, animatedColor, blink, offset = 1f)
    }
    if (state == ZairoState.HAPPY ||
        state == ZairoState.EXCITED ||
        state == ZairoState.CUTE
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(80.dp),
            modifier = Modifier.offset(y = 60.dp)
        ) {
            Blush()
            Blush()
        }
    }
}



@Composable
fun Blush() {

    val alpha by animateFloatAsState(
        targetValue = 0.4f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200),
            repeatMode = RepeatMode.Reverse
        )
    )

    Box(
        modifier = Modifier
            .size(120.dp)
            .background(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFFFF4081).copy(alpha = alpha),
                        Color.Transparent
                    )
                )
            )
    )
}

@Composable
fun EyeCanvas(
    state: ZairoState,
    color: Color,
    blink: Boolean,
    offset: Float
) {

    // 🔥 Subtle scale (no over-zoom)
    val animatedScale by animateFloatAsState(
        targetValue = if (state == ZairoState.LISTENING) 1.04f
        else if (state == ZairoState.EXCITED) 1.08f
        else 1f,
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "eyeScale"
    )

    // 🌊 Smooth blob motion
    val time = rememberInfiniteTransition(label = "blobMotion")

    val blobShift by time.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(6000, easing = LinearEasing)
        ),
        label = "blobShift"
    )
    val blinkProgress by animateFloatAsState(
        targetValue = if (blink) 1f else 0f,
        animationSpec = tween(500, easing = FastOutSlowInEasing),
        label = "blink"
    )

    Canvas(
        modifier = Modifier
            .size(130.dp)
            .graphicsLayer {
                scaleX = animatedScale
                scaleY = animatedScale
            }
    ) {

        val w = size.width
        val h = size.height

        val eyeWidth = w * 0.55f
        val eyeHeight = h * 0.75f

        val left = center.x - eyeWidth / 2

// 👇 THEN blink logic


        // 🌟 PREMIUM GLOW (softer falloff)
        val glow = Brush.radialGradient(
            colors = listOf(
                color,
                color.copy(alpha = 0.5f),
                color.copy(alpha = 0.15f),
                Color.Transparent
            ),
            radius = w * 0.7f,
            center = center
        )


        val blinkHeight = eyeHeight * (1f - 0.85f * blinkProgress)
        val top = center.y - blinkHeight / 2

        // 🔥 soft eyelid (not harsh line)
        if (blinkProgress > 0.01f) {
            drawRoundRect(
                brush = glow,
                topLeft = androidx.compose.ui.geometry.Offset(0f, top),
                size = androidx.compose.ui.geometry.Size(w, blinkHeight),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(x = blinkHeight / 2,y=blinkHeight / 2)

            )
            return@Canvas
        }

        when (state) {

            // 🌊 PREMIUM BLOB (smoother + less noisy)
            ZairoState.IDLE, ZairoState.LISTENING, ZairoState.CUTE -> {

                val eyeWidth = w * 0.55f
                val eyeHeight = h * 0.75f

                val left = center.x - eyeWidth / 2
                val topRect = center.y - eyeHeight / 2

                val blinkHeight = eyeHeight * (1f - 0.9f * blinkProgress)
                val top = center.y - blinkHeight / 2

                drawRoundRect(
                    brush = glow,
                    topLeft = Offset(left, top), // 👈 IMPORTANT (use left)
                    size = Size(eyeWidth, blinkHeight), // 👈 IMPORTANT (use eyeWidth)
                    cornerRadius = CornerRadius(
                        x = blinkHeight / 2,
                        y = blinkHeight / 2
                    )
                )

            }

            // 😊 Happy (softer curve)
            ZairoState.HAPPY -> {
                drawArc(
                    brush = glow,
                    startAngle = 10f,
                    sweepAngle = 160f,
                    useCenter = false,
                    style = Stroke(width = 22f, cap = StrokeCap.Round)
                )
            }

            // 😢 Sad (less harsh)
            ZairoState.SAD -> {
                drawArc(
                    brush = glow,
                    startAngle = 190f,
                    sweepAngle = 160f,
                    useCenter = false,
                    style = Stroke(width = 22f, cap = StrokeCap.Round)
                )
            }

            // 😠 Angry (controlled sharpness)
            ZairoState.ANGRY -> {
                drawLine(
                    brush = glow,
                    start = androidx.compose.ui.geometry.Offset(0f, h * 0.9f),
                    end = androidx.compose.ui.geometry.Offset(w, h * 0.1f),
                    strokeWidth = 22f,
                    cap = StrokeCap.Round
                )
            }

            // 😒 Annoyed (clean capsule)
            ZairoState.ANNOYED -> {
                drawRoundRect(
                    brush = glow,
                    size = androidx.compose.ui.geometry.Size(w, h * 0.22f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(200f, 200f)
                )
            }

            // 🤯 Excited (glow expansion, not harsh size)
            ZairoState.EXCITED -> {
                drawCircle(
                    brush = glow,
                    radius = w / 2.2f
                )
            }

            // ⚡ Ragebaited (clean glitch, not messy)
            ZairoState.RAGEBAITED -> {
                drawCircle(
                    color = Color.Red.copy(alpha = 0.5f),
                    radius = w / 3,
                    center = center.copy(x = center.x - 4)
                )
                drawCircle(
                    color = Color.Blue.copy(alpha = 0.5f),
                    radius = w / 3,
                    center = center.copy(x = center.x + 4)
                )
                drawCircle(
                    brush = glow,
                    radius = w / 3
                )
            }
        }
    }
}


fun getAIResponse(userText: String, onResult: (String) -> Unit) {

    val client = okhttp3.OkHttpClient()

    val json = """
        {
          "model": "llama-3.1-8b-instant",
          "messages": [
            {"role": "user", "content": "$userText"}
          ]
        }
    """.trimIndent()

    val body = okhttp3.RequestBody.create(
        "application/json".toMediaTypeOrNull(),
        json
    )

    val request = okhttp3.Request.Builder()
        .url("https://api.groq.com/openai/v1/chat/completions")
        .addHeader("Authorization", "Bearer YOUR_APIKEY")
        .addHeader("Content-Type", "application/json")
        .post(body)
        .build()

    client.newCall(request).enqueue(object : okhttp3.Callback {

        override fun onFailure(call: okhttp3.Call, e: IOException) {
            Log.d("VOICE_DEBUG","FAIL: ${e.message}")
            onResult("Error")
        }

        override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {

            val responseBody = response.body?.string() ?: ""

            Log.d("VOICE_DEBUG","CODE: ${response.code}")
            Log.d("VOICE_DEBUG","BODY: $responseBody")

            if (!response.isSuccessful) {
                onResult("Error")
                return
            }

            val reply = try {
                val jsonObject = org.json.JSONObject(responseBody)
                val choices = jsonObject.getJSONArray("choices")
                val message = choices.getJSONObject(0).getJSONObject("message")
                message.getString("content")
            } catch (e: Exception) {
                Log.d("VOICE_DEBUG","PARSE ERROR: ${e.message}")
                null
            }

            onResult(reply ?: "No response")
        }
    })
}

@Composable

fun Eye(isListening: Boolean) {

    val size by animateDpAsState(
        targetValue = if (isListening) 140.dp else 100.dp,
        animationSpec = tween(800, easing = FastOutSlowInEasing)
    )

    val color by animateColorAsState(
        targetValue = if (isListening) Color.Red else Color.White,
        animationSpec = tween(800, easing = FastOutSlowInEasing)
    )

    Box(
        modifier = Modifier
            .size(size)
            .background(color, shape = CircleShape)
    )
}






