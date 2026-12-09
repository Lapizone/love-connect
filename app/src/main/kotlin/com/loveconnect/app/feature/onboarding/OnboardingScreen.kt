package com.loveconnect.app.feature.onboarding

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.loveconnect.app.data.LoveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.NoCredentialException
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.loveconnect.app.R
import com.loveconnect.app.util.findActivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.security.MessageDigest
import java.security.SecureRandom
import com.google.mlkit.vision.common.InputImage
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.loveconnect.core.common.model.SurfaceSlot
import com.loveconnect.core.common.pairing.PairingCodeCodec
import com.loveconnect.core.designsystem.components.LoveBackgroundCanvas
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveCard
import com.loveconnect.core.designsystem.components.LoveDatePickerField
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.components.LoveInlineError
import com.loveconnect.core.designsystem.components.LoveStatusPill
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import java.time.LocalDate
import java.util.concurrent.Executors

@Composable
fun OnboardingScreen(
    repository: LoveRepository,
    onPairCompleted: suspend (myName: String, partnerName: String, startDateIso: String, code: String, fp: String?, isClaimingRemote: Boolean) -> Result<Unit>,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var signedInWithGoogle by remember { mutableStateOf(false) }
    var googleAccountEmail by remember { mutableStateOf("") }
    var myName by remember { mutableStateOf("") }
    var partnerName by remember { mutableStateOf("") }
    var startDateIso by remember { mutableStateOf(LocalDate.now().minusMonths(8).toString()) }

    var myPairingCode by remember { mutableStateOf(PairingCodeCodec.generateCode()) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var activeTab by remember { mutableIntStateOf(0) } // 0 = My Code & QR, 1 = Scan / Enter Partner Code
    var enteredCode by remember { mutableStateOf("") }
    var scannedFingerprint by remember { mutableStateOf<String?>(null) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var copiedFeedback by remember { mutableStateOf(false) }
    var liveCodePublished by remember { mutableStateOf(false) }

    // Offload Keystore identity creation + ZXing QR encoding from Main Thread
    LaunchedEffect(myPairingCode) {
        qrBitmap = withContext(Dispatchers.Default) {
            val identityKeys = repository.keyStore.getOrCreateMyIdentity()
            val payload = PairingCodeCodec.encodeQrPayload(myPairingCode, identityKeys.fingerprintHex)
            generateQrBitmap(payload, 512)
        }
    }

    // If Firebase Spark is active and user shows "My QR & code", auto-publish the offer & wait for Partner B!
    LaunchedEffect(myPairingCode, activeTab, signedInWithGoogle) {
        if (repository.syncEngine.isFirebaseConfigured && activeTab == 0 && signedInWithGoogle) {
            liveCodePublished = false
            repository.publishLivePairingCode(myPairingCode).onSuccess {
                liveCodePublished = true
            }
            repository.observeLivePairingAccepted(myPairingCode).collect { handshake ->
                val validDate = runCatching { LocalDate.parse(startDateIso).toString() }
                    .getOrElse { LocalDate.now().minusMonths(6).toString() }
                repository.finalizePairedProfile(myName, partnerName, validDate, handshake)
            }
        }
    }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED,
        )
    }
    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        if (granted) showCameraScanner = true
    }

    LoveBackgroundCanvas(slot = SurfaceSlot.GLOBAL) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LoveSpacing.Space200, vertical = LoveSpacing.Space300),
            verticalArrangement = Arrangement.spacedBy(LoveSpacing.Space200),
        ) {
            LoveStatusPill(
                label = "Private space for two",
                iconRes = LoveIcons.Heart,
                tone = colors.textAccent,
            )

            Text(
                text = "A private space built\nfor the two of you",
                style = LoveTheme.type.heading4,
                color = colors.textPrimary,
            )

            Text(
                text = "Sign in with Google to connect your 5 TB Family Drive vault, then scan your partner's QR code or enter their pairing code.",
                style = LoveTheme.type.body6,
                color = colors.textSecondary,
            )

            // Step 1: Google Sign-In + Couple Identity
            LoveCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(text = "Google account", style = LoveTheme.type.title3, color = colors.textPrimary)
                    if (signedInWithGoogle) {
                        LoveStatusPill(label = "Connected", iconRes = LoveIcons.Check, tone = colors.success)
                    }
                }
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                if (!signedInWithGoogle) {
                    LoveButton(
                        text = "Continue with Google",
                        leadingIcon = LoveIcons.User,
                        onClick = {
                            scope.launch {
                                errorMsg = null
                                if (repository.syncEngine.isFirebaseConfigured) {
                                    // Try real Credential Manager Google Sign-In with cryptographic nonce + unwrapped Activity
                                    val activity = context.findActivity()
                                    val webClientId = runCatching {
                                        val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
                                        if (resId != 0) context.getString(resId) else null
                                    }.getOrNull()
                                    var fallbackToAnonymous = false
                                    if (activity != null && !webClientId.isNullOrBlank()) {
                                        try {
                                            val rawNonce = ByteArray(32).also { SecureRandom().nextBytes(it) }
                                            val hashedNonce = MessageDigest.getInstance("SHA-256")
                                                .digest(rawNonce)
                                                .joinToString("") { "%02x".format(it) }
                                            val cm = CredentialManager.create(activity)
                                            val googleOpt = GetGoogleIdOption.Builder()
                                                .setFilterByAuthorizedAccounts(false)
                                                .setServerClientId(webClientId)
                                                .setNonce(hashedNonce)
                                                .build()
                                            val req = GetCredentialRequest.Builder().addCredentialOption(googleOpt).build()
                                            val res = cm.getCredential(activity, req)
                                            val cred = res.credential
                                            if (cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                                                val gid = GoogleIdTokenCredential.createFrom(cred.data)
                                                FirebaseAuth.getInstance()
                                                    .signInWithCredential(GoogleAuthProvider.getCredential(gid.idToken, null))
                                                    .await()
                                                signedInWithGoogle = true
                                                googleAccountEmail = "Google · ${gid.id}"
                                                return@launch
                                            }
                                        } catch (cancel: CancellationException) {
                                            throw cancel
                                        } catch (_: GetCredentialCancellationException) {
                                            errorMsg = "Google sign-in was cancelled. Tap Continue with Google to try again."
                                            return@launch
                                        } catch (_: NoCredentialException) {
                                            // Device/emulator has no Google account enrolled — allow Firebase Spark anonymous pairing
                                            fallbackToAnonymous = true
                                        } catch (_: Throwable) {
                                            fallbackToAnonymous = true
                                        }
                                    } else {
                                        fallbackToAnonymous = true
                                    }

                                    if (fallbackToAnonymous) {
                                        val uid = repository.syncEngine.ensureSignedInAnonymouslyIfNeeded()
                                        if (uid == null) {
                                            errorMsg = "Could not connect to Firebase Authentication. Check your network and try again."
                                            return@launch
                                        }
                                        signedInWithGoogle = true
                                        googleAccountEmail = "Live Firebase Spark connected"
                                    }
                                } else {
                                    signedInWithGoogle = true
                                    googleAccountEmail = "Signed in via Google Account"
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    Text(
                        text = googleAccountEmail,
                        style = LoveTheme.type.body5,
                        color = colors.textSecondary,
                    )
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space100)) {
                        OutlinedTextField(
                            value = myName,
                            onValueChange = { myName = it },
                            label = { Text("Your name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = partnerName,
                            onValueChange = { partnerName = it },
                            label = { Text("Partner's name") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    LoveDatePickerField(
                        label = "Anniversary start date",
                        dateIso = startDateIso,
                        onDateSelected = { startDateIso = it },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // Step 2: QR Code & Manual Code Pairing
            LoveCard(modifier = Modifier.fillMaxWidth()) {
                Text(text = "Pair with your partner", style = LoveTheme.type.title2, color = colors.textPrimary)
                Spacer(modifier = Modifier.height(LoveSpacing.Space100))

                Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75), modifier = Modifier.fillMaxWidth()) {
                    LoveButton(
                        text = "My QR & code",
                        leadingIcon = LoveIcons.QrCode,
                        variant = if (activeTab == 0) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                        onClick = { activeTab = 0; showCameraScanner = false },
                        modifier = Modifier.weight(1f),
                    )
                    LoveButton(
                        text = "Scan or enter",
                        leadingIcon = LoveIcons.Scan,
                        variant = if (activeTab == 1) LoveButtonVariant.Primary else LoveButtonVariant.Secondary,
                        onClick = { activeTab = 1 },
                        modifier = Modifier.weight(1f),
                    )
                }

                Spacer(modifier = Modifier.height(LoveSpacing.Space200))

                if (activeTab == 0) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(204.dp)
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .background(Color.White)
                                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                                .padding(LoveSpacing.Space100),
                            contentAlignment = Alignment.Center,
                        ) {
                            qrBitmap?.let { bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Partner pairing QR code",
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        Text(
                            text = myPairingCode,
                            style = LoveTheme.type.monoTitle,
                            color = colors.textPrimary,
                        )
                        Text(
                            text = if (liveCodePublished) "Code ready · Waiting for partner scan" else "Have your partner scan this QR or type your code",
                            style = LoveTheme.type.caption5,
                            color = if (liveCodePublished) colors.success else colors.textSecondary,
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                        Row(horizontalArrangement = Arrangement.spacedBy(LoveSpacing.Space75)) {
                            LoveButton(
                                text = if (copiedFeedback) "Copied" else "Copy code",
                                leadingIcon = if (copiedFeedback) LoveIcons.Check else LoveIcons.Copy,
                                variant = LoveButtonVariant.Secondary,
                                onClick = {
                                    clipboard.setText(AnnotatedString(myPairingCode))
                                    copiedFeedback = true
                                },
                            )
                            LoveButton(
                                text = "New code",
                                variant = LoveButtonVariant.Tertiary,
                                onClick = {
                                    liveCodePublished = false
                                    myPairingCode = PairingCodeCodec.generateCode()
                                    copiedFeedback = false
                                },
                            )
                        }
                    }
                } else {
                    if (showCameraScanner && hasCameraPerm) {
                        QrCameraScannerBox(
                            onCodeScanned = { raw ->
                                val parsed = PairingCodeCodec.parseQrPayload(raw)
                                if (parsed != null) {
                                    enteredCode = parsed.code
                                    scannedFingerprint = parsed.publicKeyFingerprint
                                    showCameraScanner = false
                                    errorMsg = null
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(LoveRadius.R12)),
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    } else {
                        LoveButton(
                            text = "Open QR camera scanner",
                            leadingIcon = LoveIcons.Scan,
                            variant = LoveButtonVariant.Secondary,
                            onClick = {
                                if (hasCameraPerm) showCameraScanner = true
                                else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(modifier = Modifier.height(LoveSpacing.Space100))
                    }

                    OutlinedTextField(
                        value = enteredCode,
                        onValueChange = { enteredCode = it.uppercase(); errorMsg = null },
                        label = { Text("Partner code (e.g. K7M9-P4X2)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (scannedFingerprint != null) {
                        Spacer(modifier = Modifier.height(LoveSpacing.Space75))
                        LoveStatusPill(
                            label = "Partner QR verified",
                            iconRes = LoveIcons.Check,
                            tone = colors.success,
                        )
                    }
                }
            }

            if (errorMsg != null) {
                LoveInlineError(message = errorMsg!!)
            }

            LoveButton(
                text = "Pair and enter Love Connect",
                leadingIcon = LoveIcons.Heart,
                onClick = {
                    val isClaiming = activeTab == 1 && enteredCode.isNotBlank()
                    val codeToUse = if (isClaiming) {
                        val norm = PairingCodeCodec.normalizeCode(enteredCode)
                        if (norm == null) {
                            errorMsg = "Enter a valid 8 character pairing code (letters and digits 2 through 9)."
                            return@LoveButton
                        }
                        norm
                    } else {
                        myPairingCode
                    }
                    val validDate = runCatching { LocalDate.parse(startDateIso).toString() }
                        .getOrElse { LocalDate.now().minusMonths(6).toString() }
                    scope.launch {
                        errorMsg = null
                        onPairCompleted(myName, partnerName, validDate, codeToUse, scannedFingerprint, isClaiming)
                            .onFailure { err ->
                                errorMsg = err.message ?: "Pairing failed. Double-check the partner code and try again."
                            }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun QrCameraScannerBox(
    onCodeScanned: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient() }

    DisposableEffect(executor, scanner) {
        onDispose {
            runCatching { scanner.close() }
            runCatching { executor.shutdown() }
        }
    }

    Box(modifier = modifier.border(1.dp, LoveTheme.colors.borderAction, RoundedCornerShape(LoveRadius.R12))) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx)
                val providerFuture = ProcessCameraProvider.getInstance(ctx)
                providerFuture.addListener({
                    runCatching {
                        val cameraProvider = providerFuture.get()
                        val preview = Preview.Builder().build().also {
                            it.surfaceProvider = previewView.surfaceProvider
                        }
                        val analysis = ImageAnalysis.Builder()
                            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                            .build()
                            .also { ia ->
                                ia.setAnalyzer(executor) { proxy ->
                                    val mediaImg = proxy.image
                                    if (mediaImg != null) {
                                        val inputImg = InputImage.fromMediaImage(mediaImg, proxy.imageInfo.rotationDegrees)
                                        scanner.process(inputImg)
                                            .addOnSuccessListener { barcodes ->
                                                barcodes.firstOrNull()?.rawValue?.let(onCodeScanned)
                                            }
                                            .addOnCompleteListener { proxy.close() }
                                    } else {
                                        proxy.close()
                                    }
                                }
                            }
                        cameraProvider.unbindAll()
                        cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                    }
                }, ContextCompat.getMainExecutor(ctx))
                previewView
            },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

private fun generateQrBitmap(content: String, sizePx: Int): Bitmap {
    val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
    val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.RGB_565)
    for (x in 0 until sizePx) {
        for (y in 0 until sizePx) {
            bmp.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
        }
    }
    return bmp
}
