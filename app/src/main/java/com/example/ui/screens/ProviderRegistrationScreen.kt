package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.core.content.FileProvider
import java.io.File
import java.util.Calendar
import java.util.TimeZone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.db.UserEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.model.ServiceCatalog
import com.example.data.remote.ConciergeMessage
import com.example.data.remote.ProviderOnboardingDraft
import com.example.ui.components.AutoLocationFetcher
import com.example.ui.components.LocationPickerInput
import com.example.ui.components.HomeaseLogoMark
import com.example.ui.components.PrimaryCtaButton
import com.example.ui.theme.ConciergeEmerald
import com.example.ui.theme.ConciergeEmeraldSoft
import com.example.ui.theme.ConciergePine
import com.example.ui.theme.ConciergePineDark
import com.example.voice.VoiceInteractionState
import org.json.JSONArray
import org.json.JSONObject
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.BorderStroke
import com.example.ui.theme.DeepIndigo
import com.example.ui.theme.DeepIndigoContainer
import com.example.ui.theme.SoftOrange
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.LiquidAmbientCanvas
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusYellowContainer
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextSlateMuted
import com.example.util.LocationHelper

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun ProviderRegistrationScreen(
    phoneNumber: String,
    language: AppLanguage,
    isSubmitting: Boolean = false,
    registrationError: String? = null,
    existingApplication: UserEntity? = null,
    rejectionReason: String? = null,
    isResubmission: Boolean = false,
    voiceConnected: Boolean = false,
    voiceState: VoiceInteractionState = VoiceInteractionState.IDLE,
    voiceMuted: Boolean = false,
    voiceUserTranscript: String = "",
    voiceAssistantTranscript: String = "",
    voiceError: String? = null,
    onboardingDraft: ProviderOnboardingDraft? = null,
    onboardingTurns: List<ConciergeMessage> = emptyList(),
    requestedDocumentTarget: String? = null,
    requestedLocationPin: Boolean = false,
    onStartVoiceOnboarding: (JSONObject) -> Unit = {},
    onStopVoiceOnboarding: () -> Unit = {},
    onToggleVoiceMute: () -> Unit = {},
    onSendVoiceTextTurn: (String) -> Unit = {},
    onSyncOnboardingDraft: (ProviderOnboardingDraft, JSONObject) -> Unit = { _, _ -> },
    onClearVoiceTriggers: () -> Unit = {},
    onSubmit: (UserEntity, () -> Unit) -> Unit = { _, _ -> },
    onGoToDashboard: () -> Unit = {},
    onClearError: () -> Unit = {}
) {
    val context = LocalContext.current
    // Current multi-step state: 1 to 4
    var currentStep by remember { mutableIntStateOf(1) }
    var isSubmittedConfirmation by remember { mutableStateOf(false) }

    // --- Step 1: Personal Information ---
    var fullName by remember(existingApplication?.name) { mutableStateOf(existingApplication?.name.orEmpty()) }
    var profilePhotoUri by remember(existingApplication?.profilePhotoUri) {
        mutableStateOf(existingApplication?.profilePhotoUri?.takeIf { it.isNotBlank() })
    }
    var cnicNumber by remember(existingApplication?.cnicNumber) {
        mutableStateOf(formatPakistaniCnic(existingApplication?.cnicNumber.orEmpty()))
    }
    var cnicFrontUri by remember(existingApplication?.cnicFrontUri) {
        mutableStateOf(existingApplication?.cnicFrontUri?.takeIf { it.isNotBlank() })
    }
    var cnicBackUri by remember(existingApplication?.cnicBackUri) {
        mutableStateOf(existingApplication?.cnicBackUri?.takeIf { it.isNotBlank() })
    }
    var dateOfBirth by remember(existingApplication?.dateOfBirth) { mutableStateOf(existingApplication?.dateOfBirth.orEmpty()) }
    var homeAddress by remember(existingApplication?.homeAddress) { mutableStateOf(existingApplication?.homeAddress.orEmpty()) }
    var cityArea by remember(existingApplication?.cityArea) { mutableStateOf(existingApplication?.cityArea.orEmpty()) }
    var providerLat by remember(existingApplication?.lat) { mutableStateOf(existingApplication?.lat) }
    var providerLng by remember(existingApplication?.lng) { mutableStateOf(existingApplication?.lng) }

    // Auto-detect device GPS location dynamically on screen launch when not already populated
    LaunchedEffect(Unit) {
        if (homeAddress.isBlank() && LocationHelper.hasLocationPermission(context) && LocationHelper.isLocationEnabled(context)) {
            val loc = LocationHelper.getCurrentLocation(context)
            if (loc != null) {
                homeAddress = loc.fullAddress
                cityArea = loc.cityArea
                providerLat = loc.latitude
                providerLng = loc.longitude
            }
        }
    }

    // --- Step 2: Professional Information ---
    val selectedCategories = remember(existingApplication?.categoriesCsv) {
        mutableStateListOf<String>().apply {
            existingApplication?.categoriesCsv
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                ?.let { addAll(it) }
        }
    }
    var experienceYears by remember(existingApplication?.yearsExperience) {
        mutableStateOf(existingApplication?.yearsExperience?.filter { it.isDigit() }.orEmpty())
    }
    var radiusKm by remember(existingApplication?.serviceRadiusKm) {
        mutableFloatStateOf((existingApplication?.serviceRadiusKm ?: 10).coerceIn(2, 40).toFloat())
    }
    var shopName by remember(existingApplication?.shopName) { mutableStateOf(existingApplication?.shopName.orEmpty()) }
    var businessPhotoUri by remember(existingApplication?.businessPhotoUri) {
        mutableStateOf(existingApplication?.businessPhotoUri?.takeIf { it.isNotBlank() })
    }
    var bio by remember(existingApplication?.bio) { mutableStateOf(existingApplication?.bio.orEmpty()) }

    // --- Step 3: Verification (Optional at this stage) ---
    var referenceName by remember(existingApplication?.referenceName) { mutableStateOf(existingApplication?.referenceName.orEmpty()) }
    var referencePhone by remember(existingApplication?.referencePhone) { mutableStateOf(existingApplication?.referencePhone.orEmpty()) }

    // --- Step 4: Payout Preference & Consent ---
    var payoutMethod by remember(existingApplication?.payoutMethod) {
        mutableStateOf(existingApplication?.payoutMethod?.takeIf { it.isNotBlank() } ?: "JazzCash")
    } // Cash, JazzCash, EasyPaisa
    var payoutAccountNumber by remember(existingApplication?.payoutAccountNumber) {
        mutableStateOf(existingApplication?.payoutAccountNumber.orEmpty())
    }
    var consentAgreed by remember { mutableStateOf(false) }

    // Photo selection target & bottom sheet state
    var pendingPhotoTarget by remember { mutableStateOf<PhotoUploadTarget?>(null) }
    var tempCameraUri by remember { mutableStateOf<Uri?>(null) }
    var isVoiceOnboardingMode by remember { mutableStateOf(true) }
    var voiceQuickReply by remember { mutableStateOf("") }

    fun buildSeedAndPatch(focus: String = when (currentStep) {
        2 -> "skills"
        3 -> "payout"
        4 -> "payout"
        else -> "identity"
    }): Pair<ProviderOnboardingDraft, JSONObject> {
        val expNum = experienceYears.filter { it.isDigit() }.toIntOrNull()
        val catsList = selectedCategories.toList()
        val obj = ProviderOnboardingDraft(
            fullName = fullName.trim().ifBlank { null },
            cnicNumber = cnicNumber.trim().ifBlank { null },
            dateOfBirth = dateOfBirth.trim().ifBlank { null },
            cityArea = cityArea.trim().ifBlank { null },
            homeAddress = homeAddress.trim().ifBlank { null },
            lat = providerLat,
            lng = providerLng,
            serviceCategories = catsList,
            yearsOfExperience = expNum,
            serviceRadiusKm = radiusKm.toInt().coerceIn(2, 40),
            businessName = shopName.trim().ifBlank { null },
            bio = bio.trim().ifBlank { null },
            referenceName = referenceName.trim().ifBlank { null },
            referencePhone = referencePhone.trim().ifBlank { null },
            payoutMethod = payoutMethod,
            payoutAccountNumber = if (payoutMethod == "Cash") "" else payoutAccountNumber.trim(),
            focusedCard = focus,
            hasProfilePhoto = !profilePhotoUri.isNullOrBlank(),
            hasCnicFront = !cnicFrontUri.isNullOrBlank(),
            hasCnicBack = !cnicBackUri.isNullOrBlank(),
            hasBusinessPhoto = !businessPhotoUri.isNullOrBlank()
        )
        val json = JSONObject().apply {
            obj.fullName?.let { put("full_name", it) }
            if (isValidPakistaniCnic(cnicNumber)) put("cnic_number", cnicNumber.trim())
            if (isAdultDateOfBirth(dateOfBirth)) put("date_of_birth", dateOfBirth.trim())
            obj.cityArea?.let { put("city_area", it) }
            obj.homeAddress?.let { put("home_address", it) }
            if (providerLat != null && providerLng != null) {
                put("lat", providerLat)
                put("lng", providerLng)
            }
            if (catsList.isNotEmpty()) put("service_categories", JSONArray(catsList))
            if (expNum != null) put("years_of_experience", expNum)
            put("service_radius_km", radiusKm.toInt().coerceIn(2, 40))
            put("payout_method", payoutMethod)
            put("payout_account_number", obj.payoutAccountNumber.orEmpty())
            put("has_profile_photo", obj.hasProfilePhoto)
            put("has_cnic_front", obj.hasCnicFront)
            put("has_cnic_back", obj.hasCnicBack)
            put("has_business_photo", obj.hasBusinessPhoto)
            put("focused_card", focus)
        }
        return obj to json
    }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val (_, json) = buildSeedAndPatch()
            onStartVoiceOnboarding(json)
        }
    }

    fun triggerVoiceMic() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (granted) {
            val (_, json) = buildSeedAndPatch()
            onStartVoiceOnboarding(json)
        } else {
            audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    // Apply incoming Gemini Live voice onboarding draft updates straight into the contextual cards
    LaunchedEffect(onboardingDraft) {
        val d = onboardingDraft ?: return@LaunchedEffect
        d.fullName?.takeIf { it.isNotBlank() }?.let { fullName = it }
        d.cnicNumber?.takeIf { it.isNotBlank() }?.let { cnicNumber = formatPakistaniCnic(it) }
        d.dateOfBirth?.takeIf { it.isNotBlank() }?.let { dateOfBirth = it }
        d.cityArea?.takeIf { it.isNotBlank() }?.let { cityArea = it }
        d.homeAddress?.takeIf { it.isNotBlank() }?.let { nextAddr ->
            if (!nextAddr.equals(homeAddress, ignoreCase = true)) {
                providerLat = d.lat
                providerLng = d.lng
            }
            homeAddress = nextAddr
        }
        if (d.serviceCategories.isNotEmpty()) {
            selectedCategories.clear()
            selectedCategories.addAll(d.serviceCategories)
        }
        d.yearsOfExperience?.let { experienceYears = it.toString() }
        d.serviceRadiusKm?.let { radiusKm = it.coerceIn(2, 40).toFloat() }
        d.businessName?.takeIf { it.isNotBlank() }?.let { shopName = it }
        d.bio?.takeIf { it.isNotBlank() }?.let { bio = it }
        d.referenceName?.takeIf { it.isNotBlank() }?.let { referenceName = it }
        d.referencePhone?.takeIf { it.isNotBlank() }?.let { referencePhone = it }
        d.payoutMethod?.takeIf { it.isNotBlank() }?.let { payoutMethod = it }
        d.payoutAccountNumber?.let { payoutAccountNumber = it }

        when (d.focusedCard) {
            "identity", "location", "documents" -> currentStep = 1
            "skills" -> currentStep = 2
            "payout", "review" -> currentStep = 4
        }
    }

    LaunchedEffect(requestedDocumentTarget) {
        val raw = requestedDocumentTarget ?: return@LaunchedEffect
        currentStep = 1
        pendingPhotoTarget = when (raw) {
            "profile_photo" -> PhotoUploadTarget.PROFILE
            "cnic_front" -> PhotoUploadTarget.CNIC_FRONT
            "cnic_back" -> PhotoUploadTarget.CNIC_BACK
            "business_photo" -> PhotoUploadTarget.BUSINESS
            else -> null
        }
        onClearVoiceTriggers()
    }

    LaunchedEffect(requestedLocationPin) {
        if (requestedLocationPin) {
            currentStep = 1
            onClearVoiceTriggers()
        }
    }

    LaunchedEffect(profilePhotoUri, cnicFrontUri, cnicBackUri, businessPhotoUri) {
        val (draftObj, patchJson) = buildSeedAndPatch()
        onSyncOnboardingDraft(draftObj, patchJson)
    }

    DisposableEffect(Unit) {
        onDispose { onStopVoiceOnboarding() }
    }

    // Camera launcher
    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        if (success && tempCameraUri != null) {
            val capturedName = when (pendingPhotoTarget) {
                PhotoUploadTarget.PROFILE -> { profilePhotoUri = tempCameraUri.toString(); "Profile Photo" }
                PhotoUploadTarget.CNIC_FRONT -> { cnicFrontUri = tempCameraUri.toString(); "CNIC Front Photo" }
                PhotoUploadTarget.CNIC_BACK -> { cnicBackUri = tempCameraUri.toString(); "CNIC Back Photo" }
                PhotoUploadTarget.BUSINESS -> { businessPhotoUri = tempCameraUri.toString(); "Workshop Photo" }
                null -> null
            }
            if (capturedName != null && voiceConnected) {
                onSendVoiceTextTurn("Uploaded $capturedName.")
            }
        }
        pendingPhotoTarget = null
    }

    fun launchCameraForTarget(target: PhotoUploadTarget) {
        try {
            val photosDir = File(context.cacheDir, "camera_photos").apply { mkdirs() }
            val photoFile = File(photosDir, "provider_${target.name.lowercase()}_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", photoFile)
            tempCameraUri = uri
            pendingPhotoTarget = target
            takePictureLauncher.launch(uri)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    // Photo picker launchers (Gallery)
    val profilePhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            profilePhotoUri = uri.toString()
            if (voiceConnected) onSendVoiceTextTurn("Uploaded Profile Photo.")
        }
        pendingPhotoTarget = null
    }

    val cnicFrontPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            cnicFrontUri = uri.toString()
            if (voiceConnected) onSendVoiceTextTurn("Uploaded CNIC Front Photo.")
        }
        pendingPhotoTarget = null
    }

    val cnicBackPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            cnicBackUri = uri.toString()
            if (voiceConnected) onSendVoiceTextTurn("Uploaded CNIC Back Photo.")
        }
        pendingPhotoTarget = null
    }

    val businessPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            businessPhotoUri = uri.toString()
        }
        pendingPhotoTarget = null
    }

    // Date of birth picker state
    var showDatePicker by remember { mutableStateOf(false) }
    val datePickerState = rememberDatePickerState()

    // Validation checks for steps (must match backend SQL enforcement)
    val cnicValid = isValidPakistaniCnic(cnicNumber)
    val dobAdult = isAdultDateOfBirth(dateOfBirth)
    val photosComplete = !profilePhotoUri.isNullOrBlank() &&
            !cnicFrontUri.isNullOrBlank() &&
            !cnicBackUri.isNullOrBlank()
    val expInt = experienceYears.filter { it.isDigit() }.toIntOrNull()
    val expValid = expInt != null && expInt in 0..70
    val payoutValid = payoutMethod == "Cash" || isValidMobileWalletNumber(payoutAccountNumber)

    val isStep1Valid = fullName.trim().length >= 2 &&
            cnicValid &&
            photosComplete &&
            dobAdult &&
            homeAddress.trim().length >= 3 &&
            cityArea.trim().length >= 2

    val isStep2Valid = selectedCategories.isNotEmpty() &&
            expValid &&
            radiusKm in 2f..40f &&
            cityArea.trim().length >= 2

    val canSubmit = isStep1Valid && isStep2Valid && payoutValid && consentAgreed

    val constructedUser = remember(
        phoneNumber, fullName, profilePhotoUri, cityArea, homeAddress,
        selectedCategories.toList(), experienceYears, radiusKm, cnicNumber,
        cnicFrontUri, cnicBackUri, dateOfBirth, shopName, businessPhotoUri,
        bio, referenceName, referencePhone, payoutMethod, payoutAccountNumber, consentAgreed
    ) {
        UserEntity(
            phone = phoneNumber,
            role = "PROVIDER",
            name = fullName.trim(),
            profilePhotoUri = profilePhotoUri,
            cityArea = cityArea.trim(),
            homeAddress = homeAddress.trim(),
            categoriesCsv = selectedCategories.joinToString(","),
            yearsExperience = "$experienceYears years",
            serviceRadiusKm = radiusKm.toInt(),
            cnicNumber = cnicNumber.trim(),
            cnicFrontUri = cnicFrontUri,
            cnicBackUri = cnicBackUri,
            dateOfBirth = dateOfBirth.trim(),
            shopName = shopName.trim(),
            businessPhotoUri = businessPhotoUri,
            bio = bio.trim(),
            referenceName = referenceName.trim(),
            referencePhone = referencePhone.trim(),
            payoutMethod = payoutMethod,
            payoutAccountNumber = if (payoutMethod == "Cash") "" else payoutAccountNumber.trim(),
            consentAgreed = consentAgreed,
            status = "PENDING",
            isOnline = false,
            lat = providerLat,
            lng = providerLng
        )
    }

    LiquidAmbientCanvas {
        if (isSubmittedConfirmation) {
            // ==========================================
            // CONFIRMATION SCREEN (Review pending 24h)
            // ==========================================
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Spacer(modifier = Modifier.height(20.dp))

                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(StatusYellowContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.HourglassTop,
                        contentDescription = "Pending Review",
                        tint = Color(0xFFD97706),
                        modifier = Modifier.size(48.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = Strings.get("pending_thanks_title", language),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSlate,
                    textAlign = TextAlign.Center,
                    lineHeight = 28.sp
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = Strings.get("pending_thanks_desc", language),
                    fontSize = 15.sp,
                    color = TextSlateMuted,
                    textAlign = TextAlign.Center,
                    lineHeight = 22.sp
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Status Badge
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(StatusYellowContainer)
                        .border(1.dp, Color(0xFFF59E0B), RoundedCornerShape(20.dp))
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFD97706))
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Status: ${Strings.get("pending_status_badge", language)}",
                            color = Color(0xFF92400E),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Review Policy Card
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    shape = RoundedCornerShape(16.dp),
                    border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(BorderStroke))
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Shield,
                                contentDescription = null,
                                tint = DeepIndigo,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (language == AppLanguage.URDU) "تصدیق کا عمل جاری ہے" else "Verification in Progress",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = DeepIndigo
                            )
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = if (language == AppLanguage.URDU)
                                "• شناختی کارڈ اور پیشہ ورانہ اسناد کی تصدیق کی جا رہی ہے۔\n• جانچ کے دوران لائیو آرڈرز عارضی طور پر موقوف رہیں گے۔\n• منظوری کے بعد آپ کو فوراً مطلع کیا جائے گا اور آپ آرڈرز وصول کر سکیں گے۔"
                            else
                                "• Manual check of CNIC and professional credentials is under review.\n• While pending, incoming live customer requests and job pings are paused.\n• Once approved, you will be notified and can immediately start accepting nearby jobs.",
                            fontSize = 13.sp,
                            color = TextSlate,
                            lineHeight = 19.sp
                        )

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 12.dp),
                            color = BorderStroke
                        )

                        Text(
                            text = "${if (language == AppLanguage.URDU) "درخواست گزار:" else "Applicant:"} ${constructedUser.name}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSlate
                        )
                        Text(
                            text = "${if (language == AppLanguage.URDU) "خدمات:" else "Services:"} ${selectedCategories.joinToString(", ") { it.replaceFirstChar { c -> c.uppercase() } }}",
                            fontSize = 13.sp,
                            color = TextSlateMuted
                        )
                        Text(
                            text = "${if (language == AppLanguage.URDU) "دائرہ کار:" else "Coverage Area:"} ${constructedUser.cityArea} (${constructedUser.serviceRadiusKm} km)",
                            fontSize = 13.sp,
                            color = TextSlateMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(30.dp))

                PrimaryCtaButton(
                    text = Strings.get("explore_dashboard", language),
                    onClick = {
                        onGoToDashboard()
                    },
                    backgroundColor = DeepIndigo,
                    isProviderStyle = true,
                    testTag = "goto_provider_dashboard_btn"
                )

                Spacer(modifier = Modifier.height(20.dp))
            }
        } else {
            // ==========================================
            // MULTI-STEP FORM
            // ==========================================
            Column(
                modifier = Modifier
                    .fillMaxSize()
            ) {
                // Top App Bar & Multi-Step Indicator
                Surface(
                    color = Color.White,
                    shadowElevation = 2.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                HomeaseLogoMark(size = 32.dp)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = Strings.get("provider_reg_title", language),
                                        fontSize = 17.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = DeepIndigo
                                    )
                                    Text(
                                        text = "Step $currentStep of 4: " + when (currentStep) {
                                            1 -> Strings.get("step_personal", language)
                                            2 -> Strings.get("step_professional", language)
                                            3 -> Strings.get("step_verification", language)
                                            else -> Strings.get("step_payout", language)
                                        },
                                        fontSize = 12.sp,
                                        color = TextSlateMuted,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            // Step Number Badge
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(DeepIndigoContainer)
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "$currentStep / 4",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DeepIndigo
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Gemini Live Voice Onboarding Stage (English & Urdu)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = ConciergePineDark,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("provider_onboarding_voice_stage")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        onClick = {
                                            if (voiceConnected) onStopVoiceOnboarding() else triggerVoiceMic()
                                        },
                                        shape = CircleShape,
                                        color = if (voiceConnected) ConciergeEmerald else ConciergePine,
                                        modifier = Modifier.size(44.dp).testTag("provider_onboarding_voice_orb")
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = if (voiceConnected) Icons.Default.GraphicEq else Icons.Default.Mic,
                                                contentDescription = "Voice Onboarding",
                                                tint = Color.White,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        val headline = when {
                                            voiceConnected && voiceState == VoiceInteractionState.SPEAKING ->
                                                if (language == AppLanguage.URDU) "رہنما بول رہا ہے…" else "HomEase Guide is speaking…"
                                            voiceConnected ->
                                                if (language == AppLanguage.URDU) "اردو / انگریزی میں بولیں…" else "Listening in Urdu & English…"
                                            else ->
                                                if (language == AppLanguage.URDU) "بول کر رجسٹریشن مکمل کریں" else "Tap mic to onboard by voice (Urdu / EN)"
                                        }
                                        Text(headline, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                        val caption = voiceAssistantTranscript.ifBlank {
                                            voiceUserTranscript.ifBlank {
                                                onboardingTurns.lastOrNull()?.content
                                                    ?: if (language == AppLanguage.URDU) "اپنا نام، شناختی کارڈ نمبر، مہارت اور علاقہ بتائیں۔"
                                                    else "Tell me your name, CNIC, trade skills & area — contextual cards below update live."
                                            }
                                        }
                                        Text(caption, color = ConciergeEmeraldSoft, fontSize = 11.5.sp, maxLines = 2)
                                    }
                                    if (voiceConnected) {
                                        IconButton(onClick = onToggleVoiceMute) {
                                            Icon(
                                                if (voiceMuted) Icons.Default.MicOff else Icons.Default.VolumeUp,
                                                contentDescription = "Mute",
                                                tint = Color.White
                                            )
                                        }
                                    }
                                }
                                if (voiceError != null) {
                                    Text(voiceError, color = Color(0xFFFDE68A), fontSize = 11.sp)
                                }
                                if (voiceConnected) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = voiceQuickReply,
                                            onValueChange = { voiceQuickReply = it },
                                            placeholder = {
                                                Text(
                                                    if (language == AppLanguage.URDU) "جواب لکھیں…" else "Or type to voice guide…",
                                                    color = Color.White.copy(alpha = 0.6f),
                                                    fontSize = 12.sp
                                                )
                                            },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedTextColor = Color.White,
                                                unfocusedTextColor = Color.White,
                                                focusedBorderColor = ConciergeEmerald,
                                                unfocusedBorderColor = Color.White.copy(alpha = 0.25f)
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                val clean = voiceQuickReply.trim()
                                                if (clean.isNotEmpty()) {
                                                    onSendVoiceTextTurn(clean)
                                                    voiceQuickReply = ""
                                                }
                                            }
                                        ) {
                                            Text("Send", color = ConciergeEmeraldSoft, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Progress bar
                        LinearProgressIndicator(
                            progress = { currentStep / 4f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = SoftOrange,
                            trackColor = BorderStroke,
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // Interactive step tabs row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StepChip(
                                stepNumber = 1,
                                title = "Personal",
                                isCurrent = currentStep == 1,
                                isCompleted = currentStep > 1,
                                onClick = { currentStep = 1 }
                            )
                            StepChip(
                                stepNumber = 2,
                                title = "Work",
                                isCurrent = currentStep == 2,
                                isCompleted = currentStep > 2,
                                onClick = { if (isStep1Valid) currentStep = 2 }
                            )
                            StepChip(
                                stepNumber = 3,
                                title = "Verify",
                                isCurrent = currentStep == 3,
                                isCompleted = currentStep > 3,
                                onClick = { if (isStep1Valid && isStep2Valid) currentStep = 3 }
                            )
                            StepChip(
                                stepNumber = 4,
                                title = "Payout",
                                isCurrent = currentStep == 4,
                                isCompleted = currentStep > 4,
                                onClick = { if (isStep1Valid && isStep2Valid) currentStep = 4 }
                            )
                        }
                    }
                }

                // Step Content Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Spacer(modifier = Modifier.height(16.dp))

                    if (isResubmission && !rejectionReason.isNullOrBlank()) {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                            shape = RoundedCornerShape(12.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = "Previous Review Feedback",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF991B1B)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = rejectionReason,
                                    fontSize = 12.sp,
                                    color = Color(0xFFB91C1C),
                                    lineHeight = 18.sp
                                )
                            }
                        }
                    }

                    // Deterministic Bilingual Step Guidance (100% local; zero CNIC/payout data sent to LLM)
                    val stepGuide = when (currentStep) {
                        1 -> if (language == AppLanguage.URDU)
                            "مرحلہ 1 رہنمائی: درست 13 ہندسوں کا شناختی کارڈ نمبر (XXXXX-XXXXXXX-X)، تاریخ پیدائش اور واضح پروفائل تصویر درج کریں۔ شناختی دستاویزات صرف ایڈمن تصدیق کے لیے محفوظ رہتی ہیں۔"
                        else
                            "Step 1 Guide: Enter your 13-digit CNIC (XXXXX-XXXXXXX-X), date of birth, and clear profile photo. Identity details stay encrypted and are reviewed solely by Operations."
                        2 -> if (language == AppLanguage.URDU)
                            "مرحلہ 2 رہنمائی: اپنی اصل مہارت (پلمبنگ، الیکٹریکل، اے سی یا اپلائنس) اور حقیقی سروس کوریج ریڈیس (2 تا 40 کلومیٹر) منتخب کریں تاکہ قریبی کام مل سکیں۔"
                        else
                            "Step 2 Guide: Choose only your genuine repair verticals and realistic travel radius (2-40 km) so nearby matching requests reach you accurately."
                        3 -> if (language == AppLanguage.URDU)
                            "مرحلہ 3 رہنمائی: شناختی کارڈ کے آگے اور پیچھے کی روشن اور واضح تصاویر اپ لوڈ کریں۔ دھندلی تصویر سے منظوری میں تاخیر ہو سکتی ہے۔"
                        else
                            "Step 3 Guide: Upload crisp, glare-free photos of both CNIC front and back. Blurry or cropped edges are the top reason applications are returned."
                        else -> if (language == AppLanguage.URDU)
                            "مرحلہ 4 رہنمائی: کیش، جاز کیش یا ایزی پیسہ کا انتخاب کریں۔ منظور شدہ پروفائلز کو فوری طور پر قریبی کام موصول ہوں گے۔"
                        else
                            "Step 4 Guide: Select Cash, JazzCash, or EasyPaisa and review consent. Once approved by admin, your account can go Online for live job requests."
                    }
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .testTag("provider_onboarding_guidance_banner"),
                        color = Color(0xFFF0F7F4),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF153C30).copy(alpha = 0.22f))
                    ) {
                        Text(
                            text = stepGuide,
                            fontSize = 12.sp,
                            lineHeight = 18.sp,
                            color = Color(0xFF153C30),
                            modifier = Modifier.padding(12.dp)
                        )
                    }

                    when (currentStep) {
                        1 -> {
                            // -------------------------------------------------------------
                            // STEP 1: PERSONAL INFORMATION
                            // -------------------------------------------------------------
                            SectionCard(
                                title = Strings.get("step_personal", language),
                                subtitle = "Basic personal details and CNIC documentation for verification"
                            ) {
                                // Profile Photo Upload (Required)
                                Text(
                                    text = Strings.get("profile_photo", language) + " *",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSlate
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(CircleShape)
                                            .background(DeepIndigoContainer)
                                            .border(2.dp, if (profilePhotoUri != null) StatusGreen else DeepIndigo, CircleShape)
                                            .clickable {
                                                pendingPhotoTarget = PhotoUploadTarget.PROFILE
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (profilePhotoUri != null) {
                                            AsyncImage(
                                                model = profilePhotoUri,
                                                contentDescription = "Profile Photo",
                                                modifier = Modifier.fillMaxSize(),
                                                contentScale = ContentScale.Crop
                                            )
                                        } else {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                Icon(
                                                    imageVector = Icons.Default.CameraAlt,
                                                    contentDescription = "Upload Profile Photo",
                                                    tint = DeepIndigo,
                                                    modifier = Modifier.size(26.dp)
                                                )
                                                Text("Photo", fontSize = 10.sp, color = DeepIndigo)
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(16.dp))

                                    Column {
                                        OutlinedButton(
                                            onClick = {
                                                pendingPhotoTarget = PhotoUploadTarget.PROFILE
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.testTag("upload_profile_photo_btn")
                                        ) {
                                            Icon(
                                                imageVector = if (profilePhotoUri != null) Icons.Default.Check else Icons.Default.PhotoCamera,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp),
                                                tint = if (profilePhotoUri != null) StatusGreen else DeepIndigo
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (profilePhotoUri != null) Strings.get("change_photo", language) else Strings.get("upload_photo", language),
                                                fontSize = 13.sp,
                                                color = DeepIndigo
                                            )
                                        }
                                        Text(
                                            text = if (profilePhotoUri != null) "✓ ${Strings.get("photo_selected", language)}" else "Clear face photo required",
                                            fontSize = 11.sp,
                                            color = if (profilePhotoUri != null) StatusGreen else TextSlateMuted
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                // Full Name
                                OutlinedTextField(
                                    value = fullName,
                                    onValueChange = { fullName = it },
                                    label = { Text(Strings.get("full_name", language) + " *") },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = DeepIndigo) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("provider_fullname_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = DeepIndigo,
                                        unfocusedBorderColor = BorderStroke
                                    )
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // CNIC Number
                                OutlinedTextField(
                                    value = cnicNumber,
                                    onValueChange = { cnicNumber = formatPakistaniCnic(it) },
                                    label = { Text(Strings.get("cnic_number", language) + " *") },
                                    placeholder = { Text(Strings.get("cnic_hint", language)) },
                                    isError = cnicNumber.isNotBlank() && !cnicValid,
                                    supportingText = if (cnicNumber.isNotBlank() && !cnicValid) {
                                        { Text("Format: XXXXX-XXXXXXX-X (13 digits)", fontSize = 11.sp) }
                                    } else null,
                                    leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null, tint = DeepIndigo) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("provider_cnic_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = DeepIndigo,
                                        unfocusedBorderColor = BorderStroke
                                    )
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // CNIC Photos Row (Front & Back)
                                Text(
                                    text = "CNIC Document Photos *",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSlate
                                )
                                Spacer(modifier = Modifier.height(6.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    // CNIC Front
                                    DocumentUploadCard(
                                        title = Strings.get("cnic_front_photo", language),
                                        uri = cnicFrontUri,
                                        testTag = "upload_cnic_front_btn",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            pendingPhotoTarget = PhotoUploadTarget.CNIC_FRONT
                                        }
                                    )

                                    // CNIC Back
                                    DocumentUploadCard(
                                        title = Strings.get("cnic_back_photo", language),
                                        uri = cnicBackUri,
                                        testTag = "upload_cnic_back_btn",
                                        modifier = Modifier.weight(1f),
                                        onClick = {
                                            pendingPhotoTarget = PhotoUploadTarget.CNIC_BACK
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(14.dp))

                                // Date of Birth (DatePickerDialog trigger)
                                OutlinedTextField(
                                    value = if (dateOfBirth.isNotBlank()) formatDobForDisplay(dateOfBirth) else "",
                                    onValueChange = { },
                                    readOnly = true,
                                    label = { Text(Strings.get("date_of_birth", language) + " *") },
                                    placeholder = { Text(Strings.get("date_of_birth_hint", language)) },
                                    leadingIcon = {
                                        Icon(
                                            Icons.Default.CalendarMonth,
                                            contentDescription = null,
                                            tint = DeepIndigo
                                        )
                                    },
                                    trailingIcon = {
                                        IconButton(onClick = { showDatePicker = true }) {
                                            Icon(
                                                Icons.Default.CalendarMonth,
                                                contentDescription = "Select Date of Birth",
                                                tint = DeepIndigo
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("provider_dob_input")
                                        .clickable { showDatePicker = true },
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = DeepIndigo,
                                        unfocusedBorderColor = BorderStroke
                                    ),
                                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                                        .also { interactionSource ->
                                            LaunchedEffect(interactionSource) {
                                                interactionSource.interactions.collect { interaction ->
                                                    if (interaction is androidx.compose.foundation.interaction.PressInteraction.Release) {
                                                        showDatePicker = true
                                                    }
                                                }
                                            }
                                        }
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Home Address & Service Base Location (InDrive/Uber style Autocomplete & Map Pin Picker)
                                LocationPickerInput(
                                    label = Strings.get("home_address", language),
                                    hint = Strings.get("home_address_hint", language),
                                    addressValue = homeAddress,
                                    cityAreaValue = cityArea,
                                    latitude = providerLat,
                                    longitude = providerLng,
                                    language = language,
                                    testTagPrefix = "provider_address",
                                    isRequired = true,
                                    showGpsShortcut = true,
                                    onLocationSelected = { address, city, lat, lng ->
                                        homeAddress = address
                                        cityArea = city
                                        providerLat = lat
                                        providerLng = lng
                                    }
                                )
                            }
                        }

                        2 -> {
                            // -------------------------------------------------------------
                            // STEP 2: PROFESSIONAL INFORMATION
                            // -------------------------------------------------------------
                            SectionCard(
                                title = Strings.get("step_professional", language),
                                subtitle = "Define your trade categories, coverage area, and business experience"
                            ) {
                                // Service Categories Multi-select Chips
                                Text(
                                    text = Strings.get("service_categories", language) + " *",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSlate
                                )
                                Text(
                                    text = Strings.get("service_categories_sub", language),
                                    fontSize = 12.sp,
                                    color = TextSlateMuted
                                )
                                Spacer(modifier = Modifier.height(10.dp))

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ServiceCatalog.categories.forEach { cat ->
                                        val isSelected = selectedCategories.contains(cat.id)
                                        FilterChip(
                                            selected = isSelected,
                                            onClick = {
                                                if (isSelected) {
                                                    if (selectedCategories.size > 1) {
                                                        selectedCategories.remove(cat.id)
                                                    }
                                                } else {
                                                    selectedCategories.add(cat.id)
                                                }
                                            },
                                            label = {
                                                val catTitle = Strings.get(cat.nameKey, language)
                                                Text(
                                                    text = "${cat.emoji} $catTitle",
                                                    fontSize = 13.sp,
                                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            leadingIcon = if (isSelected) {
                                                { Icon(Icons.Default.Done, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                            } else null,
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = DeepIndigo,
                                                selectedLabelColor = Color.White,
                                                selectedLeadingIconColor = Color.White,
                                                containerColor = Color.White,
                                                labelColor = TextSlate
                                            ),
                                            border = FilterChipDefaults.filterChipBorder(
                                                enabled = true,
                                                selected = isSelected,
                                                borderColor = if (isSelected) DeepIndigo else BorderStroke
                                            ),
                                            shape = RoundedCornerShape(20.dp),
                                            modifier = Modifier.testTag("cat_chip_${cat.id}")
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(18.dp))

                                // Years of Experience
                                OutlinedTextField(
                                    value = experienceYears,
                                    onValueChange = { experienceYears = it.filter { ch -> ch.isDigit() }.take(2) },
                                    label = { Text(Strings.get("years_experience", language) + " *") },
                                    placeholder = { Text(Strings.get("years_hint", language)) },
                                    isError = experienceYears.isNotBlank() && !expValid,
                                    leadingIcon = { Icon(Icons.Default.Handyman, contentDescription = null, tint = DeepIndigo) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("provider_exp_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = DeepIndigo,
                                        unfocusedBorderColor = BorderStroke
                                    )
                                )

                                Spacer(modifier = Modifier.height(18.dp))

                                // Service Area & Radius Slider
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = Strings.get("service_radius", language),
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextSlate
                                    )
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(DeepIndigoContainer)
                                            .padding(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "${radiusKm.toInt()} km",
                                            color = DeepIndigo,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }

                                Slider(
                                    value = radiusKm,
                                    onValueChange = { radiusKm = it },
                                    valueRange = 2f..40f,
                                    steps = 19,
                                    colors = SliderDefaults.colors(
                                        thumbColor = DeepIndigo,
                                        activeTrackColor = DeepIndigo,
                                        inactiveTrackColor = BorderStroke
                                    ),
                                    modifier = Modifier.testTag("service_radius_slider")
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Business / Shop Name (Optional)
                                OutlinedTextField(
                                    value = shopName,
                                    onValueChange = { shopName = it },
                                    label = { Text(Strings.get("business_name", language) + " (Optional)") },
                                    placeholder = { Text(Strings.get("business_name_hint", language)) },
                                    leadingIcon = { Icon(Icons.Default.Business, contentDescription = null, tint = DeepIndigo) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("provider_shop_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = DeepIndigo,
                                        unfocusedBorderColor = BorderStroke
                                    )
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Business / Shop Photo Upload (Optional)
                                DocumentUploadCard(
                                    title = Strings.get("business_photo", language),
                                    uri = businessPhotoUri,
                                    testTag = "upload_business_photo_btn",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        pendingPhotoTarget = PhotoUploadTarget.BUSINESS
                                    }
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Short Bio (Optional Textarea)
                                OutlinedTextField(
                                    value = bio,
                                    onValueChange = { bio = it },
                                    label = { Text(Strings.get("short_bio", language)) },
                                    placeholder = { Text(Strings.get("bio_placeholder", language)) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .testTag("provider_bio_input"),
                                    maxLines = 4,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = DeepIndigo,
                                        unfocusedBorderColor = BorderStroke
                                    )
                                )
                            }
                        }

                        3 -> {
                            // -------------------------------------------------------------
                            // STEP 3: VERIFICATION (Optional at this stage)
                            // -------------------------------------------------------------
                            SectionCard(
                                title = Strings.get("verification_section_title", language),
                                subtitle = Strings.get("verification_section_sub", language)
                            ) {
                                // Notice Banner
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(DeepIndigoContainer)
                                        .padding(14.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.Top) {
                                        Icon(
                                            imageVector = Icons.Default.Info,
                                            contentDescription = null,
                                            tint = DeepIndigo,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = "Verification reference is optional right now. You can provide a known community reference or skip to the next step. Formal trade licenses and police character certificates can be upgraded later as optional trust badges.",
                                            fontSize = 12.sp,
                                            color = DeepIndigo,
                                            lineHeight = 18.sp
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(16.dp))

                                Text(
                                    text = "Community / Trade Reference (Optional)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSlate
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                // Reference Name
                                OutlinedTextField(
                                    value = referenceName,
                                    onValueChange = { referenceName = it },
                                    label = { Text(Strings.get("reference_name", language)) },
                                    placeholder = { Text(Strings.get("reference_name_hint", language)) },
                                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, tint = DeepIndigo) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("provider_ref_name_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = DeepIndigo,
                                        unfocusedBorderColor = BorderStroke
                                    )
                                )

                                Spacer(modifier = Modifier.height(14.dp))

                                // Reference Phone
                                OutlinedTextField(
                                    value = referencePhone,
                                    onValueChange = { referencePhone = it },
                                    label = { Text(Strings.get("reference_phone", language)) },
                                    placeholder = { Text(Strings.get("reference_phone_hint", language)) },
                                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = DeepIndigo) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("provider_ref_phone_input"),
                                    singleLine = true,
                                    shape = RoundedCornerShape(12.dp),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = DeepIndigo,
                                        unfocusedBorderColor = BorderStroke
                                    )
                                )
                            }
                        }

                        4 -> {
                            // -------------------------------------------------------------
                            // STEP 4: PAYOUT PREFERENCE & CONSENT
                            // -------------------------------------------------------------
                            SectionCard(
                                title = Strings.get("step_payout", language),
                                subtitle = "Configure earnings payout method and accept provider terms"
                            ) {
                                Text(
                                    text = Strings.get("payout_section_title", language),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSlate
                                )
                                Text(
                                    text = Strings.get("payout_section_sub", language),
                                    fontSize = 12.sp,
                                    color = TextSlateMuted
                                )

                                Spacer(modifier = Modifier.height(12.dp))

                                // Payout Method Radio Group: Cash / JazzCash / EasyPaisa
                                listOf("Cash", "JazzCash", "EasyPaisa").forEach { method ->
                                    val isSelected = payoutMethod == method
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(if (isSelected) DeepIndigoContainer else Color.White)
                                            .border(1.dp, if (isSelected) DeepIndigo else BorderStroke, RoundedCornerShape(12.dp))
                                            .clickable { payoutMethod = method }
                                            .padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { payoutMethod = method },
                                            colors = RadioButtonDefaults.colors(
                                                selectedColor = DeepIndigo,
                                                unselectedColor = TextSlateMuted
                                            )
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = when (method) {
                                                    "Cash" -> Strings.get("payout_cash", language) + " (Direct in-hand)"
                                                    "JazzCash" -> Strings.get("payout_jazzcash", language) + " Mobile Wallet"
                                                    else -> Strings.get("payout_easypaisa", language) + " Mobile Wallet"
                                                },
                                                fontSize = 14.sp,
                                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                                color = if (isSelected) DeepIndigo else TextSlate
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                // Account / Mobile Wallet field (ONLY shown if JazzCash or EasyPaisa is selected)
                                AnimatedVisibility(visible = payoutMethod != "Cash") {
                                    Column {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        OutlinedTextField(
                                            value = payoutAccountNumber,
                                            onValueChange = { payoutAccountNumber = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13) },
                                            label = { Text(Strings.get("payout_account_number", language) + " *") },
                                            placeholder = { Text(Strings.get("payout_account_hint", language)) },
                                            isError = payoutAccountNumber.isNotBlank() && !payoutValid,
                                            supportingText = if (payoutMethod != "Cash" && !payoutValid) {
                                                { Text("Enter a valid mobile wallet number (03XXXXXXXXX)", fontSize = 11.sp) }
                                            } else null,
                                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null, tint = DeepIndigo) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("provider_payout_account_input"),
                                            singleLine = true,
                                            shape = RoundedCornerShape(12.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = DeepIndigo,
                                                unfocusedBorderColor = BorderStroke
                                            )
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(20.dp))

                                // Consent & Terms Checkbox
                                Text(
                                    text = Strings.get("consent_title", language),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = TextSlate
                                )
                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(if (consentAgreed) SoftOrangeContainer else Color.White)
                                        .border(1.dp, if (consentAgreed) SoftOrange else BorderStroke, RoundedCornerShape(12.dp))
                                        .clickable { consentAgreed = !consentAgreed }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = consentAgreed,
                                        onCheckedChange = { consentAgreed = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = SoftOrange,
                                            checkmarkColor = Color.White
                                        ),
                                        modifier = Modifier.testTag("provider_consent_checkbox")
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = Strings.get("consent_checkbox", language),
                                        fontSize = 13.sp,
                                        color = TextSlate,
                                        lineHeight = 18.sp
                                    )
                                }

                                if (!isStep1Valid || !isStep2Valid || !payoutValid) {
                                    Spacer(modifier = Modifier.height(12.dp))
                                    val missingMsg = when {
                                        !photosComplete -> "Please upload your profile photo and both CNIC front & back photos in Step 1."
                                        !cnicValid -> "Please enter a valid 13-digit CNIC (XXXXX-XXXXXXX-X) in Step 1."
                                        !dobAdult -> "Provider must be at least 18 years old with a valid date of birth."
                                        !isStep1Valid || !isStep2Valid -> "Please complete all required fields in Step 1 and Step 2 before submitting."
                                        else -> "Please enter a valid JazzCash / EasyPaisa account number (03XXXXXXXXX)."
                                    }
                                    Text(
                                        text = missingMsg,
                                        fontSize = 12.sp,
                                        color = Color(0xFFDC2626)
                                    )
                                }

                                if (registrationError != null) {
                                    Spacer(modifier = Modifier.height(16.dp))
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                                        shape = RoundedCornerShape(10.dp),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5))
                                    ) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(
                                                    imageVector = Icons.Default.Info,
                                                    contentDescription = null,
                                                    tint = Color(0xFFDC2626),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(
                                                    text = "Registration Failed",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = Color(0xFF991B1B)
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = registrationError,
                                                fontSize = 12.sp,
                                                color = Color(0xFFB91C1C),
                                                lineHeight = 16.sp
                                            )
                                            Spacer(modifier = Modifier.height(10.dp))
                                            OutlinedButton(
                                                onClick = {
                                                    onClearError()
                                                    onSubmit(constructedUser) {
                                                        isSubmittedConfirmation = true
                                                    }
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFDC2626)),
                                                modifier = Modifier.height(36.dp)
                                            ) {
                                                Text(
                                                    text = "Retry Submission",
                                                    fontSize = 12.sp,
                                                    color = Color(0xFFDC2626),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(24.dp))
                }

                // Bottom Navigation Action Bar
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (currentStep > 1) {
                            OutlinedButton(
                                onClick = { currentStep -= 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                                    .testTag("provider_step_back_btn"),
                                shape = RoundedCornerShape(12.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = TextSlate,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = Strings.get("back", language),
                                    fontSize = 15.sp,
                                    color = TextSlate,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        if (currentStep < 4) {
                            PrimaryCtaButton(
                                text = Strings.get("continue_btn", language),
                                onClick = {
                                    if (currentStep == 1 && isStep1Valid) {
                                        currentStep = 2
                                    } else if (currentStep == 2 && isStep2Valid) {
                                        currentStep = 3
                                    } else if (currentStep == 3) {
                                        currentStep = 4
                                    }
                                },
                                enabled = when (currentStep) {
                                    1 -> isStep1Valid
                                    2 -> isStep2Valid
                                    else -> true
                                },
                                backgroundColor = DeepIndigo,
                                modifier = Modifier.weight(1f),
                                testTag = "provider_step_next_btn"
                            )
                        } else {
                            PrimaryCtaButton(
                                text = if (isSubmitting) "Submitting..." else Strings.get("submit_verification", language),
                                onClick = {
                                    if (canSubmit && !isSubmitting) {
                                        onClearError()
                                        onSubmit(constructedUser) {
                                            isSubmittedConfirmation = true
                                        }
                                    }
                                },
                                enabled = canSubmit && !isSubmitting,
                                backgroundColor = SoftOrange,
                                modifier = Modifier.weight(1f),
                                testTag = "provider_submit_registration_btn"
                            )
                        }
                    }
                }
            }
        }
    }

    // Material 3 DatePickerDialog
    if (showDatePicker) {
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val selectedMillis = datePickerState.selectedDateMillis
                        if (selectedMillis != null) {
                            val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = selectedMillis
                            }
                            val year = cal.get(Calendar.YEAR)
                            val month = cal.get(Calendar.MONTH) + 1
                            val day = cal.get(Calendar.DAY_OF_MONTH)
                            dateOfBirth = String.format("%04d-%02d-%02d", year, month, day)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK", color = DeepIndigo, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel", color = TextSlateMuted)
                }
            }
        ) {
            DatePicker(
                state = datePickerState,
                showModeToggle = true
            )
        }
    }

    // Photo Source Selection Bottom Sheet (Camera vs Gallery)
    if (pendingPhotoTarget != null) {
        val target = pendingPhotoTarget!!
        val sheetTitle = when (target) {
            PhotoUploadTarget.PROFILE -> Strings.get("profile_photo", language)
            PhotoUploadTarget.CNIC_FRONT -> Strings.get("cnic_front_photo", language)
            PhotoUploadTarget.CNIC_BACK -> Strings.get("cnic_back_photo", language)
            PhotoUploadTarget.BUSINESS -> "Business Workplace Photo"
        }

        ModalBottomSheet(
            onDismissRequest = { pendingPhotoTarget = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = Color.White,
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 32.dp, top = 8.dp)
            ) {
                Text(
                    text = sheetTitle,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = DeepIndigo
                )
                Text(
                    text = "Select an option to upload your photo",
                    fontSize = 13.sp,
                    color = TextSlateMuted
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Option 1: Take Photo with Camera
                Surface(
                    onClick = {
                        launchCameraForTarget(target)
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = DeepIndigoContainer.copy(alpha = 0.5f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_source_camera_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(DeepIndigo),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoCamera,
                                contentDescription = "Camera",
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = "Take Photo",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DeepIndigo
                            )
                            Text(
                                text = "Use camera to capture directly",
                                fontSize = 12.sp,
                                color = TextSlateMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Option 2: Choose from Gallery
                Surface(
                    onClick = {
                        val pickerRequest = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        when (target) {
                            PhotoUploadTarget.PROFILE -> profilePhotoPicker.launch(pickerRequest)
                            PhotoUploadTarget.CNIC_FRONT -> cnicFrontPicker.launch(pickerRequest)
                            PhotoUploadTarget.CNIC_BACK -> cnicBackPicker.launch(pickerRequest)
                            PhotoUploadTarget.BUSINESS -> businessPhotoPicker.launch(pickerRequest)
                        }
                    },
                    shape = RoundedCornerShape(12.dp),
                    color = BackgroundLight,
                    border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("photo_source_gallery_btn")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(SoftOrangeContainer),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.PhotoLibrary,
                                contentDescription = "Gallery",
                                tint = SoftOrange,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(16.dp))
                        Column {
                            Text(
                                text = "Choose from Gallery",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = TextSlate
                            )
                            Text(
                                text = "Pick existing photo from files or gallery",
                                fontSize = 12.sp,
                                color = TextSlateMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StepChip(
    stepNumber: Int,
    title: String,
    isCurrent: Boolean,
    isCompleted: Boolean,
    onClick: () -> Unit
) {
    val bgColor = when {
        isCurrent -> DeepIndigo
        isCompleted -> StatusGreen
        else -> BorderStroke.copy(alpha = 0.5f)
    }
    val contentColor = when {
        isCurrent || isCompleted -> Color.White
        else -> TextSlateMuted
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (isCurrent) DeepIndigoContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(20.dp)
                .clip(CircleShape)
                .background(bgColor),
            contentAlignment = Alignment.Center
        ) {
            if (isCompleted) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(12.dp)
                )
            } else {
                Text(
                    text = "$stepNumber",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = contentColor
                )
            }
        }
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
            color = if (isCurrent) DeepIndigo else TextSlateMuted
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        shape = RoundedCornerShape(18.dp),
        border = CardDefaults.outlinedCardBorder().copy(brush = androidx.compose.ui.graphics.SolidColor(BorderStroke))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = DeepIndigo
            )
            Text(
                text = subtitle,
                fontSize = 12.sp,
                color = TextSlateMuted,
                lineHeight = 16.sp
            )
            Spacer(modifier = Modifier.height(16.dp))
            content()
        }
    }
}

@Composable
private fun DocumentUploadCard(
    title: String,
    uri: String?,
    testTag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Card(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        colors = CardDefaults.cardColors(
            containerColor = if (uri != null) DeepIndigoContainer.copy(alpha = 0.3f) else BackgroundLight
        ),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            if (uri != null) StatusGreen else BorderStroke
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (uri != null) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, StatusGreen, RoundedCornerShape(8.dp))
                ) {
                    AsyncImage(
                        model = uri,
                        contentDescription = title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = StatusGreen,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Attached",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = StatusGreen
                    )
                }
            } else {
                Icon(
                    imageVector = Icons.Default.CameraAlt,
                    contentDescription = null,
                    tint = DeepIndigo,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = title,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextSlate,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Tap to upload",
                    fontSize = 10.sp,
                    color = TextSlateMuted
                )
            }
        }
    }
}

private enum class PhotoUploadTarget {
    PROFILE,
    CNIC_FRONT,
    CNIC_BACK,
    BUSINESS
}

private fun formatDobForDisplay(isoDate: String): String {
    return try {
        val parts = isoDate.split("-")
        if (parts.size == 3) {
            val year = parts[0].toInt()
            val month = parts[1].toInt()
            val day = parts[2].toInt()
            val monthNames = arrayOf(
                "Jan", "Feb", "Mar", "Apr", "May", "Jun",
                "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
            )
            val monthStr = if (month in 1..12) monthNames[month - 1] else parts[1]
            String.format("%02d %s %04d", day, monthStr, year)
        } else {
            isoDate
        }
    } catch (e: Exception) {
        isoDate
    }
}

internal fun formatPakistaniCnic(raw: String): String {
    val digits = raw.filter { it.isDigit() }.take(13)
    return buildString {
        digits.forEachIndexed { idx, ch ->
            if (idx == 5 || idx == 12) append('-')
            append(ch)
        }
    }
}

internal fun isValidPakistaniCnic(cnic: String): Boolean {
    return Regex("^\\d{5}-\\d{7}-\\d$").matches(cnic.trim())
}

internal fun isAdultDateOfBirth(isoDate: String): Boolean {
    val parts = isoDate.trim().split("-")
    if (parts.size != 3) return false
    val y = parts[0].toIntOrNull() ?: return false
    val m = parts[1].toIntOrNull() ?: return false
    val d = parts[2].toIntOrNull() ?: return false
    if (m !in 1..12 || d !in 1..31) return false
    val dob = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(Calendar.YEAR, y)
        set(Calendar.MONTH, m - 1)
        set(Calendar.DAY_OF_MONTH, d)
    }
    val now = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
    var age = now.get(Calendar.YEAR) - dob.get(Calendar.YEAR)
    if (now.get(Calendar.DAY_OF_YEAR) < dob.get(Calendar.DAY_OF_YEAR)) {
        age--
    }
    return age in 18..100
}

internal fun isValidMobileWalletNumber(raw: String): Boolean {
    val digits = raw.filter { it.isDigit() }
    return digits.matches(Regex("^03\\d{9}$")) || digits.matches(Regex("^923\\d{9}$"))
}

