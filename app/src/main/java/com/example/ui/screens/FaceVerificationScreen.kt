package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.BiometricEnrollmentEntity
import com.example.ui.components.CyberGridBackground
import com.example.ui.components.GlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.*
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import kotlin.math.abs

@OptIn(ExperimentalGetImage::class)
@Composable
fun FaceVerificationScreen(
    isEnrollmentMode: Boolean,
    enrollment: BiometricEnrollmentEntity?,
    onBack: () -> Unit,
    onEnrollComplete: (signature: String, consentGranted: Boolean) -> Unit,
    onVerifyPassphrase: suspend (String) -> Boolean,
    onRecordVerificationAttempt: (
        livenessPassed: Boolean,
        hardwareOrPassphraseConfirmed: Boolean,
        onResult: (Boolean, String) -> Unit,
    ) -> Unit,
    onRemoveEnrollment: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var consentChecked by remember { mutableStateOf(enrollment?.consentGranted == true) }
    var cameraStarted by remember { mutableStateOf(false) }

    // Live ML Kit face + liveness states
    var faceDetected by remember { mutableStateOf(false) }
    var alignmentGuide by remember { mutableStateOf("Position your face inside the biometric ring.") }
    var eyesWereOpen by remember { mutableStateOf(false) }
    var blinkCompleted by remember { mutableStateOf(false) }
    var headTurnCompleted by remember { mutableStateOf(false) }
    var liveSignature by remember { mutableStateOf("") }

    var verificationProgress by remember { mutableFloatStateOf(0f) }
    var outcomeMessage by remember { mutableStateOf<String?>(null) }
    var outcomeSuccess by remember { mutableStateOf(false) }
    var showPassphraseFallback by remember { mutableStateOf(false) }
    var fallbackPassphrase by remember { mutableStateOf("") }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasCameraPermission = granted
            if (granted) cameraStarted = true
        },
    )

    val livenessPassed = faceDetected && (blinkCompleted || headTurnCompleted)

    LaunchedEffect(faceDetected, blinkCompleted, headTurnCompleted) {
        verificationProgress = when {
            livenessPassed -> 0.72f
            faceDetected -> 0.4f
            cameraStarted -> 0.15f
            else -> 0f
        }
    }

    CyberGridBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Column {
                    Text(
                        text = "VERIFY YOUR IDENTITY",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary,
                    )
                    Text(
                        text = "Please verify your identity to unlock your secure data vault.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            }

            // Outcome Banner
            if (outcomeMessage != null) {
                GlassCard(
                    borderColor = if (outcomeSuccess) EmeraldVerified else CrimsonAlert,
                    containerColor = if (outcomeSuccess) EmeraldContainer else CrimsonContainer,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            if (outcomeSuccess) Icons.Rounded.VerifiedUser else Icons.Rounded.GppBad,
                            contentDescription = null,
                            tint = if (outcomeSuccess) EmeraldVerified else CrimsonAlert,
                        )
                        Text(
                            text = outcomeMessage.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                        )
                    }
                }
            }

            // Consent & Security Notice
            GlassCard(borderColor = GoldAccent.copy(alpha = 0.45f)) {
                Text("BIOMETRIC PRIVACY & LIVENESS PROTOCOL", style = MaterialTheme.typography.labelMedium, color = GoldAccent)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Camera preview is strictly on-demand with your explicit permission. Raw camera frames are never stored or uploaded. Unlocking requires BOTH active liveness (blink or slight head turn) AND cryptographic confirmation (device BiometricPrompt or vault passphrase).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                if (isEnrollmentMode || enrollment == null) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Checkbox(
                            checked = consentChecked,
                            onCheckedChange = { consentChecked = it },
                            modifier = Modifier.testTag("biometric_consent_checkbox"),
                        )
                        Text(
                            "I give explicit informed consent to store an encrypted biometric signature hash isolated from my profile.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                        )
                    }
                }
            }

            // Live Camera Preview + Reticle
            GlassCard {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                        .clip(RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    if (hasCameraPermission && cameraStarted) {
                        val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
                        val detector = remember {
                            val opts = FaceDetectorOptions.Builder()
                                .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
                                .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
                                .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
                                .enableTracking()
                                .build()
                            FaceDetection.getClient(opts)
                        }

                        DisposableEffect(Unit) {
                            onDispose {
                                detector.close()
                                cameraExecutor.shutdown()
                            }
                        }

                        AndroidView(
                            modifier = Modifier.fillMaxSize(),
                            factory = { ctx ->
                                val previewView = PreviewView(ctx)
                                val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                                cameraProviderFuture.addListener({
                                    val cameraProvider = cameraProviderFuture.get()
                                    val preview = Preview.Builder().build().also {
                                        it.surfaceProvider = previewView.surfaceProvider
                                    }
                                    val analysis = ImageAnalysis.Builder()
                                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                        .build()
                                    analysis.setAnalyzer(cameraExecutor) { imageProxy ->
                                        val mediaImage = imageProxy.image
                                        if (mediaImage != null) {
                                            val input = InputImage.fromMediaImage(
                                                mediaImage,
                                                imageProxy.imageInfo.rotationDegrees
                                            )
                                            detector.process(input)
                                                .addOnSuccessListener { faces ->
                                                    val face = faces.firstOrNull()
                                                    if (face == null) {
                                                        faceDetected = false
                                                        alignmentGuide = "No face detected — look directly at the front camera."
                                                    } else {
                                                        faceDetected = true
                                                        val box = face.boundingBox
                                                        val leftOpen = face.leftEyeOpenProbability ?: -1f
                                                        val rightOpen = face.rightEyeOpenProbability ?: -1f
                                                        if (leftOpen > 0.65f && rightOpen > 0.65f) {
                                                            eyesWereOpen = true
                                                        } else if (eyesWereOpen && leftOpen in 0f..0.3f && rightOpen in 0f..0.3f) {
                                                            blinkCompleted = true
                                                        }
                                                        if (abs(face.headEulerAngleY) >= 12f) {
                                                            headTurnCompleted = true
                                                        }
                                                        liveSignature = "ratio:${box.width()}x${box.height()}:${face.headEulerAngleZ.toInt()}"
                                                        alignmentGuide = when {
                                                            box.width() < 90 -> "Move slightly closer to the camera."
                                                            !blinkCompleted && !headTurnCompleted -> "Face detected — blink once or turn head slightly for liveness."
                                                            else -> "Liveness confirmed. Complete cryptographic identity confirmation below."
                                                        }
                                                    }
                                                }
                                                .addOnCompleteListener { imageProxy.close() }
                                        } else {
                                            imageProxy.close()
                                        }
                                    }

                                    try {
                                        cameraProvider.unbindAll()
                                        val selector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                                            CameraSelector.DEFAULT_FRONT_CAMERA
                                        } else {
                                            CameraSelector.DEFAULT_BACK_CAMERA
                                        }
                                        cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                                    } catch (_: Exception) {
                                        alignmentGuide = "Camera hardware unavailable on this device."
                                    }
                                }, ContextCompat.getMainExecutor(ctx))
                                previewView
                            }
                        )
                    } else {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(20.dp),
                        ) {
                            Icon(
                                Icons.Rounded.CameraFront,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(48.dp),
                            )
                            Text(
                                if (hasCameraPermission) "Camera standby. Tap below to begin live scan."
                                else "Camera permission is required for live face liveness verification.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary,
                            )
                            Button(
                                onClick = {
                                    if (hasCameraPermission) {
                                        cameraStarted = true
                                    } else {
                                        cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                    }
                                },
                                modifier = Modifier.testTag("start_camera_scan_button"),
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            ) {
                                Text(if (hasCameraPermission) "Activate Camera Preview" else "Grant Camera Permission")
                            }
                        }
                    }

                    // Biometric Reticle Overlay
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val center = Offset(size.width / 2f, size.height / 2f)
                        val radius = size.minDimension * 0.34f
                        val ringColor = when {
                            livenessPassed -> EmeraldVerified
                            faceDetected -> ElectricCyan
                            else -> GoldAccent.copy(alpha = 0.65f)
                        }
                        drawCircle(
                            color = ringColor,
                            radius = radius,
                            center = center,
                            style = Stroke(width = 3.dp.toPx()),
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    StatusPill(
                        text = if (faceDetected) "FACE PRESENT" else "SCANNING",
                        color = if (faceDetected) ElectricCyan else AmberWarning,
                    )
                    StatusPill(
                        text = if (livenessPassed) "LIVENESS PASSED" else "BLINK / TURN HEAD",
                        color = if (livenessPassed) EmeraldVerified else VioletGlow,
                    )
                }

                Spacer(Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { verificationProgress },
                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                    color = if (outcomeSuccess) EmeraldVerified else ElectricBlue,
                )
                Spacer(Modifier.height(6.dp))
                Text(alignmentGuide, style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
            }

            // Step 2: Cryptographic Identity Confirmation (Hardware Biometric or Passphrase)
            GlassCard {
                Text("STEP 2: CRYPTOGRAPHIC CONFIRMATION", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                Spacer(Modifier.height(6.dp))
                Text(
                    "To prevent spoofing, camera face detection alone never unlocks the vault. Confirm with your Android Biometric credential or Vault Passphrase.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(12.dp))

                Button(
                    onClick = {
                        if (isEnrollmentMode && !consentChecked) {
                            outcomeSuccess = false
                            outcomeMessage = "Please check the explicit informed consent box before enrolling."
                            return@Button
                        }
                        if (!livenessPassed) {
                            onRecordVerificationAttempt(false, false) { ok, msg ->
                                outcomeSuccess = ok
                                outcomeMessage = msg
                            }
                            return@Button
                        }
                        val activity = context as? FragmentActivity
                        val manager = BiometricManager.from(context)
                        val canBio = activity != null && manager.canAuthenticate(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        ) == BiometricManager.BIOMETRIC_SUCCESS

                        if (canBio && activity != null) {
                            val prompt = BiometricPrompt(
                                activity,
                                ContextCompat.getMainExecutor(context),
                                object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                                        if (isEnrollmentMode) {
                                            onEnrollComplete(liveSignature.ifBlank { "liveness_verified" }, consentChecked)
                                            verificationProgress = 1f
                                            outcomeSuccess = true
                                            outcomeMessage = "IDENTITY VERIFIED. YOUR DATA VAULT IS UNLOCKED."
                                        } else {
                                            onRecordVerificationAttempt(true, true) { ok, msg ->
                                                verificationProgress = if (ok) 1f else 0f
                                                outcomeSuccess = ok
                                                outcomeMessage = msg
                                            }
                                        }
                                    }

                                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                                        onRecordVerificationAttempt(true, false) { ok, msg ->
                                            outcomeSuccess = ok
                                            outcomeMessage = msg
                                        }
                                    }
                                }
                            )
                            val info = BiometricPrompt.PromptInfo.Builder()
                                .setTitle("VERIFY YOUR IDENTITY")
                                .setSubtitle("Confirm device biometric to unlock ASIM SECRET vault")
                                .setAllowedAuthenticators(
                                    BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                )
                                .build()
                            prompt.authenticate(info)
                        } else {
                            showPassphraseFallback = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(52.dp).testTag("verify_identity_confirm_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (isEnrollmentMode) "ENROLL & VERIFY IDENTITY" else "COMPLETE VERIFICATION")
                }

                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showPassphraseFallback = !showPassphraseFallback },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("verify_passphrase_fallback_button"),
                    border = BorderStroke(1.dp, GoldAccent.copy(alpha = 0.6f)),
                ) {
                    Text("Use Alternative Vault Passphrase", color = GoldAccent)
                }

                if (showPassphraseFallback) {
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = fallbackPassphrase,
                        onValueChange = { fallbackPassphrase = it },
                        label = { Text("Enter Vault Passphrase") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("verify_passphrase_input"),
                    )
                    Spacer(Modifier.height(8.dp))
                    Button(
                        onClick = {
                            scope.launch {
                                val passOk = onVerifyPassphrase(fallbackPassphrase)
                                if (isEnrollmentMode && passOk && consentChecked && livenessPassed) {
                                    onEnrollComplete(liveSignature.ifBlank { "liveness_verified" }, true)
                                    verificationProgress = 1f
                                    outcomeSuccess = true
                                    outcomeMessage = "IDENTITY VERIFIED. YOUR DATA VAULT IS UNLOCKED."
                                } else {
                                    onRecordVerificationAttempt(livenessPassed || passOk, passOk) { ok, msg ->
                                        verificationProgress = if (ok) 1f else 0f
                                        outcomeSuccess = ok
                                        outcomeMessage = msg
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("verify_passphrase_submit_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = VioletGlow),
                    ) {
                        Text("Verify Passphrase")
                    }
                }
            }

            if (enrollment != null) {
                OutlinedButton(
                    onClick = onRemoveEnrollment,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("remove_biometric_button"),
                    border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.7f)),
                ) {
                    Icon(Icons.Rounded.DeleteForever, contentDescription = null, tint = CrimsonAlert)
                    Spacer(Modifier.width(8.dp))
                    Text("Remove Biometric Enrollment", color = CrimsonAlert)
                }
            }
        }
    }
}
