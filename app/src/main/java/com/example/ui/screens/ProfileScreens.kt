package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Work
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.db.UserEntity
import com.example.data.localization.AppLanguage
import com.example.data.localization.Strings
import com.example.data.model.ServiceCatalog
import com.example.ui.components.AutoLocationFetcher
import com.example.ui.components.LocationPickerInput
import com.example.ui.components.HelpSupportDialog
import com.example.ui.theme.BackgroundLight
import com.example.ui.theme.BorderStroke
import com.example.ui.theme.DeepIndigo
import com.example.ui.theme.DeepIndigoContainer
import com.example.ui.theme.SoftOrange
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusGreenContainer
import com.example.ui.theme.StatusYellowContainer
import com.example.ui.theme.SurfaceVariantLight
import com.example.ui.theme.TextSlate
import com.example.ui.theme.TextSlateMuted
import com.example.ui.theme.liquidGlassCard
import com.example.ui.theme.AppleSystemBlue
import com.example.ui.theme.ForestContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HairlineStone
import com.example.ui.theme.LinenWhite
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.OatGround
import com.example.ui.theme.PineInk
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageSecondary
import com.example.ui.theme.SlateMoss
import com.example.ui.theme.AppleSystemGreen
import com.example.ui.theme.ForestContainer
import com.example.ui.theme.ForestPrimary
import com.example.ui.theme.HairlineStone
import com.example.ui.theme.LinenWhite
import com.example.ui.theme.MadderClay
import com.example.ui.theme.MossJade
import com.example.ui.theme.MossJadeContainer
import com.example.ui.theme.OatGround
import com.example.ui.theme.PineInk
import com.example.ui.theme.SageContainer
import com.example.ui.theme.SageSecondary
import com.example.ui.theme.SlateMoss
import com.example.ui.theme.AppleSystemGreenContainer
import com.example.ui.theme.AppleSystemOrange
import com.example.ui.theme.AppleSystemOrangeDark
import com.example.ui.theme.AppleSystemOrangeContainer
import com.example.ui.theme.AppleSystemIndigo
import com.example.ui.theme.AppleSystemTeal
import com.example.ui.theme.AppleLabelPrimary
import com.example.ui.theme.AppleLabelSecondary

/**
 * Customer Profile Screen
 */
@Composable
fun CustomerProfileView(
    user: UserEntity,
    language: AppLanguage,
    isGuestMode: Boolean = false,
    onToggleRole: () -> Unit,
    onToggleLanguage: () -> Unit,
    onSaveProfile: (name: String, cityArea: String, savedAddresses: String) -> Unit,
    onSignInFromGuest: () -> Unit = {},
    onReportSupportIssue: (category: String, description: String) -> Unit = { _, _ -> },
    onLogout: () -> Unit,
    onDeleteAccount: ((String?) -> Unit) -> Unit = { cb -> cb("Account deletion unavailable right now.") }
) {
    var isEditingName by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf(user.name) }
    var cityArea by remember { mutableStateOf(user.cityArea) }
    var addressesList by remember {
        mutableStateOf<MutableList<String>>(
            if (user.savedAddressesCsv.isNotBlank()) {
                user.savedAddressesCsv.split("|").filter { it.isNotBlank() }.toMutableList()
            } else {
                mutableListOf<String>()
            }
        )
    }

    var showAddAddressDialog by remember { mutableStateOf(false) }
    var showHelpDialog by remember { mutableStateOf(false) }
    var showLicensesDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }
    var showSaveToast by remember { mutableStateOf(false) }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmDialog(
            language = language,
            isDeleting = isDeletingAccount,
            errorMessage = deleteAccountError,
            onDismiss = {
                if (!isDeletingAccount) {
                    showDeleteAccountDialog = false
                    deleteAccountError = null
                }
            },
            onConfirmDelete = {
                isDeletingAccount = true
                deleteAccountError = null
                onDeleteAccount { err ->
                    isDeletingAccount = false
                    if (err == null) {
                        showDeleteAccountDialog = false
                    } else {
                        deleteAccountError = err
                    }
                }
            }
        )
    }

    if (showHelpDialog) {
        HelpSupportDialog(
            roleLabel = "Customer",
            onDismiss = { showHelpDialog = false }
        )
    }

    if (showLicensesDialog) {
        OpenSourceLicensesDialog(
            language = language,
            onDismiss = { showLicensesDialog = false }
        )
    }

    if (showAddAddressDialog) {
        AddAddressDialog(
            onAdd = { label, addr ->
                val newEntry = "$label: $addr"
                addressesList.add(newEntry)
                val combined = addressesList.joinToString("|")
                onSaveProfile(name, cityArea, combined)
                showAddAddressDialog = false
            },
            onDismiss = { showAddAddressDialog = false }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(com.example.ui.theme.ConciergePaper)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp)
            .testTag("customer_profile_view")
    ) {
        Text(
            text = Strings.get("nav_profile", language),
            fontFamily = com.example.ui.theme.homEaseFontFor(language, display = true),
            fontSize = 32.sp,
            fontWeight = FontWeight.Medium,
            color = com.example.ui.theme.ConciergeInk,
            modifier = Modifier.padding(bottom = 14.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassCard(shape = RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                com.example.ui.components.InitialsAvatar(
                    name = name.ifBlank { "Customer" },
                    isProvider = false,
                    size = 76.dp
                )

                Spacer(modifier = Modifier.height(14.dp))

                if (isEditingName) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Your Name") },
                            modifier = Modifier.weight(1f).testTag("customer_name_edit_input"),
                            shape = RoundedCornerShape(10.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                isEditingName = false
                                onSaveProfile(name, cityArea, addressesList.joinToString("|"))
                            }
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "Save", tint = StatusGreen)
                        }
                    }
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = name,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = TextSlate
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = { isEditingName = true },
                            modifier = Modifier.size(26.dp).testTag("edit_customer_name_btn")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = "Edit name", tint = DeepIndigo, modifier = Modifier.size(16.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Phone with verified badge (never show Verified in guest session)
                if (user.phone.isNotBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = user.phone,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            color = TextSlateMuted
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(StatusGreenContainer)
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = StatusGreen,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Verified",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = StatusGreen
                                )
                            }
                        }
                    }
                } else {
                    Text(
                        text = "Guest session",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = TextSlateMuted
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // City & Area Section with Auto-Detection and Manual Override
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Strings.get("city_and_area", language),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSlateMuted
                    )
                    Text(
                        text = if (language == AppLanguage.URDU) "جی پی ایس خودکار" else "GPS Auto-detect",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = DeepIndigo
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                LocationPickerInput(
                    label = Strings.get("city_area", language),
                    addressValue = cityArea,
                    cityAreaValue = cityArea,
                    latitude = user.lat,
                    longitude = user.lng,
                    language = language,
                    testTagPrefix = "customer_profile_city",
                    isRequired = false,
                    showGpsShortcut = true,
                    onLocationSelected = { address, city, _, _ ->
                        cityArea = if (city.isNotBlank()) city else address
                        onSaveProfile(name, cityArea, addressesList.joinToString("|"))
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Saved Addresses Section
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = Strings.get("saved_addresses", language),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSlate
                    )
                    IconButton(
                        onClick = { showAddAddressDialog = true },
                        modifier = Modifier.size(28.dp).testTag("add_address_btn")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Add address", tint = DeepIndigo)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (addressesList.isEmpty()) {
                    Text("No saved addresses yet.", fontSize = 13.sp, color = TextSlateMuted)
                } else {
                    addressesList.forEachIndexed { index, addr ->
                        val parts = addr.split(":", limit = 2)
                        val tag = if (parts.size > 1) parts[0].trim() else "Address"
                        val fullAddr = if (parts.size > 1) parts[1].trim() else addr

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(SurfaceVariantLight)
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = tag,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = DeepIndigo
                                )
                                Text(
                                    text = fullAddr,
                                    fontSize = 13.sp,
                                    color = TextSlate
                                )
                            }
                            IconButton(
                                onClick = {
                                    addressesList.removeAt(index)
                                    onSaveProfile(name, cityArea, addressesList.joinToString("|"))
                                },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Delete address",
                                    tint = Color(0xFFEF4444),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Apple Inset Grouped Settings Section
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = androidx.compose.foundation.BorderStroke(0.5.dp, Color(0x0F000000)),
            shadowElevation = 1.dp
        ) {
            Column {
                // Switch Language
                ProfileMenuRow(
                    icon = Icons.Default.Language,
                    title = Strings.get("app_language", language),
                    subtitle = if (language == AppLanguage.ENGLISH) "English" else "اردو",
                    badgeColor = ForestPrimary,
                    badgeContainerColor = ForestContainer,
                    onClick = onToggleLanguage
                )

                HorizontalDivider(
                    color = HairlineStone,
                    thickness = 1.dp,
                    modifier = Modifier.padding(start = 62.dp)
                )

                // Switch Role
                ProfileMenuRow(
                    icon = Icons.Default.SwapHoriz,
                    title = Strings.get("role_provider_title", language),
                    subtitle = Strings.get("switch_to_provider_sub", language),
                    badgeColor = SageSecondary,
                    badgeContainerColor = SageContainer,
                    onClick = onToggleRole
                )

                HorizontalDivider(
                    color = HairlineStone,
                    thickness = 1.dp,
                    modifier = Modifier.padding(start = 62.dp)
                )

                // Help & Support
                ProfileMenuRow(
                    icon = Icons.Default.HelpOutline,
                    title = Strings.get("help_and_support", language),
                    subtitle = if (language == AppLanguage.URDU) "ہیلپ لائن، عمومی سوالات اور واٹس ایپ" else "Helpline, FAQs & WhatsApp assistance",
                    badgeColor = MossJade,
                    badgeContainerColor = MossJadeContainer,
                    onClick = { showHelpDialog = true }
                )

                HorizontalDivider(
                    color = HairlineStone,
                    thickness = 1.dp,
                    modifier = Modifier.padding(start = 62.dp)
                )

                // Open Source Font Notices
                ProfileMenuRow(
                    icon = Icons.Default.Verified,
                    title = if (language == AppLanguage.URDU) "اوپن سورس لائسنس" else "Open-source notices",
                    subtitle = "Newsreader, Manrope, Noto Sans Arabic (OFL)",
                    badgeColor = ForestPrimary,
                    badgeContainerColor = ForestContainer,
                    onClick = { showLicensesDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Sign In (when Guest) or Logout Cell
        Surface(
            onClick = if (isGuestMode) onSignInFromGuest else onLogout,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag(if (isGuestMode) "customer_guest_signin_btn" else "customer_logout_btn"),
            shape = RoundedCornerShape(16.dp),
            color = if (isGuestMode) ForestPrimary else LinenWhite,
            border = androidx.compose.foundation.BorderStroke(1.dp, if (isGuestMode) ForestPrimary else HairlineStone),
            shadowElevation = 1.dp
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!isGuestMode) {
                        Icon(
                            Icons.Default.Logout,
                            contentDescription = null,
                            tint = MadderClay,
                            modifier = Modifier.size(17.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = if (isGuestMode) Strings.get("sign_in_cta", language) else Strings.get("logout_btn", language),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = if (isGuestMode) LinenWhite else MadderClay
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (!isGuestMode) {
            TextButton(
                onClick = { showDeleteAccountDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("customer_delete_account_btn")
            ) {
                Text(
                    text = if (language == AppLanguage.URDU) "اکاؤنٹ مستقل طور پر حذف کریں" else "Delete Account Permanently",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MadderClay
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
        } else {
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

@Composable
fun ProviderProfileView(
    user: UserEntity,
    language: AppLanguage,
    onToggleRole: () -> Unit,
    onToggleLanguage: () -> Unit,
    onCheckVerificationStatus: () -> Unit = {},
    onSaveProfile: (
        name: String,
        cityArea: String,
        categoriesCsv: String,
        yearsExperience: String,
        serviceRadiusKm: Int,
        bio: String,
        shopName: String,
        payoutMethod: String,
        payoutAccountNumber: String
    ) -> Unit,
    onLogout: () -> Unit,
    onDeleteAccount: ((String?) -> Unit) -> Unit = { cb -> cb("Account deletion unavailable right now.") }
) {
    var name by remember { mutableStateOf(user.name) }
    var cityArea by remember { mutableStateOf(user.cityArea) }
    var yearsExperience by remember { mutableStateOf(user.yearsExperience) }
    var serviceRadiusKm by remember { mutableFloatStateOf(user.serviceRadiusKm.toFloat().coerceIn(2f, 40f)) }
    var bio by remember { mutableStateOf(user.bio) }
    var shopName by remember { mutableStateOf(user.shopName) }
    var payoutMethod by remember { mutableStateOf(user.payoutMethod) }
    var payoutAccountNumber by remember { mutableStateOf(user.payoutAccountNumber) }

    val allCategoryOptions = ServiceCatalog.categories.map {
        it.id to Strings.get(it.nameKey, language)
    }

    var selectedCategories by remember {
        mutableStateOf(
            user.categoriesCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
        )
    }

    var showHelpDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var isDeletingAccount by remember { mutableStateOf(false) }
    var deleteAccountError by remember { mutableStateOf<String?>(null) }

    if (showDeleteAccountDialog) {
        DeleteAccountConfirmDialog(
            language = language,
            isDeleting = isDeletingAccount,
            errorMessage = deleteAccountError,
            onDismiss = {
                if (!isDeletingAccount) {
                    showDeleteAccountDialog = false
                    deleteAccountError = null
                }
            },
            onConfirmDelete = {
                isDeletingAccount = true
                deleteAccountError = null
                onDeleteAccount { err ->
                    isDeletingAccount = false
                    if (err == null) {
                        showDeleteAccountDialog = false
                    } else {
                        deleteAccountError = err
                    }
                }
            }
        )
    }
    var showLicensesDialog by remember { mutableStateOf(false) }

    if (showHelpDialog) {
        HelpSupportDialog(
            roleLabel = "Service Provider",
            onDismiss = { showHelpDialog = false }
        )
    }

    if (showLicensesDialog) {
        OpenSourceLicensesDialog(
            language = language,
            onDismiss = { showLicensesDialog = false }
        )
    }

    val isApproved = user.status == "APPROVED"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(com.example.ui.theme.ConciergePaper)
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 120.dp)
            .testTag("provider_profile_view")
    ) {
        Text(
            text = Strings.get("nav_account", language),
            fontFamily = com.example.ui.theme.homEaseFontFor(language, display = true),
            fontSize = 32.sp,
            fontWeight = FontWeight.Medium,
            color = com.example.ui.theme.ConciergeInk,
            modifier = Modifier.padding(bottom = 14.dp)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .liquidGlassCard(shape = RoundedCornerShape(22.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 22.dp, horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                com.example.ui.components.InitialsAvatar(
                    name = name.ifBlank { "Service Provider" },
                    isProvider = true,
                    size = 76.dp
                )

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = name,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp,
                    color = AppleLabelPrimary
                )

                if (shopName.isNotBlank()) {
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = shopName,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppleSystemBlue
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Phone & Badges
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = user.phone,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = AppleLabelSecondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(AppleSystemGreenContainer)
                            .padding(horizontal = 7.dp, vertical = 2.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = AppleSystemGreen,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Verified", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AppleSystemGreen)
                        }
                    }

                    if (user.yearsExperience.isNotBlank()) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color(0xFFEDE9FE))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                                .testTag("provider_experience_badge")
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Work,
                                    contentDescription = null,
                                    tint = AppleSystemIndigo,
                                    modifier = Modifier.size(12.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                val expLabel = if (user.yearsExperience.lowercase().contains("yr") || user.yearsExperience.lowercase().contains("year")) {
                                    user.yearsExperience
                                } else {
                                    "${user.yearsExperience} Yrs Exp"
                                }
                                Text(expLabel, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AppleSystemIndigo)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Apple Inset Grouped Frosted Glass Stats Widget
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFFF2F2F7).copy(alpha = 0.85f))
                        .border(0.5.dp, Color(0x12000000), RoundedCornerShape(16.dp))
                        .padding(vertical = 14.dp, horizontal = 12.dp)
                        .testTag("provider_rating_stats_card"),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Rating column
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Star,
                                contentDescription = null,
                                tint = AppleSystemOrange,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = String.format(java.util.Locale.US, "%.1f", user.avgRating),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppleLabelPrimary
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = Strings.get("average_rating", language),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = AppleLabelSecondary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .width(0.5.dp)
                            .background(Color(0xFFC6C6C8))
                    )

                    // Total Jobs column
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${user.totalJobs}",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = AppleLabelPrimary
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = Strings.get("jobs_completed", language),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = AppleLabelSecondary
                        )
                    }

                    if (user.yearsExperience.isNotBlank()) {
                        Box(
                            modifier = Modifier
                                .height(32.dp)
                                .width(0.5.dp)
                                .background(Color(0xFFC6C6C8))
                        )

                        // Experience column
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = user.yearsExperience.replace(Regex("[^0-9+]"), "").ifBlank { user.yearsExperience },
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                color = AppleLabelPrimary
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "Years Exp",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = AppleLabelSecondary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Apple Inset Verification Status Badge
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (isApproved) AppleSystemGreenContainer else AppleSystemOrangeContainer)
                        .border(0.5.dp, if (isApproved) AppleSystemGreen.copy(alpha = 0.25f) else AppleSystemOrange.copy(alpha = 0.25f), RoundedCornerShape(12.dp))
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isApproved) Icons.Default.Verified else Icons.Default.Work,
                            contentDescription = null,
                            tint = if (isApproved) AppleSystemGreen else AppleSystemOrangeDark,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isApproved) Strings.get("status_verified_approved", language) else Strings.get("status_pending_review", language),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isApproved) Color(0xFF065F46) else Color(0xFF92400E)
                        )
                    }
                    Text(
                        text = "Refresh",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = AppleSystemBlue,
                        modifier = Modifier
                            .clickable { onCheckVerificationStatus() }
                            .padding(4.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Professional Information Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = Strings.get("professional_details", language),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSlate
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Service Categories Chips
                Text(
                    text = Strings.get("service_categories", language),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSlateMuted
                )
                Spacer(modifier = Modifier.height(6.dp))

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    allCategoryOptions.chunked(2).forEach { rowPair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowPair.forEach { (catId, catLabel) ->
                                val isSelected = selectedCategories.contains(catId)
                                FilterChip(
                                    selected = isSelected,
                                    onClick = {
                                        selectedCategories = if (isSelected) {
                                            if (selectedCategories.size > 1) selectedCategories - catId else selectedCategories
                                        } else {
                                            selectedCategories + catId
                                        }
                                        onSaveProfile(
                                            name,
                                            cityArea,
                                            selectedCategories.joinToString(","),
                                            yearsExperience,
                                            serviceRadiusKm.toInt(),
                                            bio,
                                            shopName,
                                            payoutMethod,
                                            payoutAccountNumber
                                        )
                                    },
                                    label = { Text(catLabel, fontSize = 11.sp) },
                                    modifier = Modifier.weight(1f),
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = DeepIndigo,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                            if (rowPair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Service Base Location Input
                LocationPickerInput(
                    label = Strings.get("service_area", language),
                    addressValue = user.homeAddress,
                    cityAreaValue = cityArea,
                    latitude = user.lat,
                    longitude = user.lng,
                    language = language,
                    testTagPrefix = "provider_profile_service_area",
                    isRequired = true,
                    showGpsShortcut = true,
                    onLocationSelected = { address, city, _, _ ->
                        cityArea = if (city.isNotBlank()) city else address
                        onSaveProfile(
                            name,
                            cityArea,
                            selectedCategories.joinToString(","),
                            yearsExperience,
                            serviceRadiusKm.toInt(),
                            bio,
                            shopName,
                            payoutMethod,
                            payoutAccountNumber
                        )
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Service Radius Slider
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = Strings.get("service_radius", language),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = TextSlateMuted
                    )
                    Text(
                        text = "${serviceRadiusKm.toInt()} km",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Black,
                        color = DeepIndigo
                    )
                }
                Slider(
                    value = serviceRadiusKm,
                    onValueChange = { serviceRadiusKm = it },
                    onValueChangeFinished = {
                        onSaveProfile(
                            name,
                            cityArea,
                            selectedCategories.joinToString(","),
                            yearsExperience,
                            serviceRadiusKm.toInt(),
                            bio,
                            shopName,
                            payoutMethod,
                            payoutAccountNumber
                        )
                    },
                    valueRange = 2f..40f,
                    colors = SliderDefaults.colors(
                        thumbColor = DeepIndigo,
                        activeTrackColor = DeepIndigo
                    ),
                    modifier = Modifier.testTag("provider_radius_slider")
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Experience & Shop
                OutlinedTextField(
                    value = yearsExperience,
                    onValueChange = { yearsExperience = it },
                    label = { Text("Years of Experience") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = shopName,
                    onValueChange = { shopName = it },
                    label = { Text("Business / Shop Name (Optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = bio,
                    onValueChange = { bio = it },
                    label = { Text("Bio (Tell customers about your work)") },
                    modifier = Modifier.fillMaxWidth().height(90.dp),
                    shape = RoundedCornerShape(10.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Payout Method Section
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            border = androidx.compose.foundation.BorderStroke(1.dp, BorderStroke)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    text = Strings.get("payout_method", language),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextSlate
                )
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val payoutOptions = listOf(
                        Triple("Cash", "💵", Color(0xFF10B981)),
                        Triple("JazzCash", "JC", Color(0xFFD32F2F)),
                        Triple("EasyPaisa", "EP", Color(0xFF00A950))
                    )
                    payoutOptions.forEach { (method, badge, badgeBg) ->
                        val isSelected = payoutMethod.equals(method, ignoreCase = true)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (isSelected) DeepIndigo.copy(alpha = 0.08f) else Color(0xFFF8FAFC))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) DeepIndigo else Color(0xFFE2E8F0),
                                    shape = RoundedCornerShape(12.dp)
                                )
                                .clickable {
                                    payoutMethod = method
                                    onSaveProfile(
                                        name,
                                        cityArea,
                                        selectedCategories.joinToString(","),
                                        yearsExperience,
                                        serviceRadiusKm.toInt(),
                                        bio,
                                        shopName,
                                        payoutMethod,
                                        payoutAccountNumber
                                    )
                                }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(badgeBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = badge,
                                        fontSize = if (badge.length > 1) 9.sp else 12.sp,
                                        fontWeight = FontWeight.Black,
                                        color = Color.White
                                    )
                                }
                                Text(
                                    text = method,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) DeepIndigo else TextSlate,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                if (payoutMethod != "Cash") {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = payoutAccountNumber,
                        onValueChange = { payoutAccountNumber = it },
                        label = { Text("$payoutMethod Account / Mobile Number") },
                        placeholder = { Text("03XXXXXXXXX") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Save Changes Button
        Button(
            onClick = {
                onSaveProfile(
                    name,
                    cityArea,
                    selectedCategories.joinToString(","),
                    yearsExperience,
                    serviceRadiusKm.toInt(),
                    bio,
                    shopName,
                    payoutMethod,
                    payoutAccountNumber
                )
            },
            modifier = Modifier.fillMaxWidth().height(50.dp).testTag("save_provider_profile_btn"),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = DeepIndigo)
        ) {
            Text(Strings.get("save_profile_changes", language).uppercase(), fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Settings & Navigation Rows
        // Apple Inset Grouped Settings Section
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = androidx.compose.foundation.BorderStroke(0.5.dp, Color(0x0F000000)),
            shadowElevation = 1.dp
        ) {
            Column {
                ProfileMenuRow(
                    icon = Icons.Default.Language,
                    title = Strings.get("app_language", language),
                    subtitle = if (language == AppLanguage.ENGLISH) "English" else "اردو",
                    badgeColor = ForestPrimary,
                    badgeContainerColor = ForestContainer,
                    onClick = onToggleLanguage
                )

                HorizontalDivider(
                    color = HairlineStone,
                    thickness = 1.dp,
                    modifier = Modifier.padding(start = 62.dp)
                )

                ProfileMenuRow(
                    icon = Icons.Default.SwapHoriz,
                    title = Strings.get("role_customer_title", language),
                    subtitle = Strings.get("switch_to_customer_sub", language),
                    badgeColor = SageSecondary,
                    badgeContainerColor = SageContainer,
                    onClick = onToggleRole
                )

                HorizontalDivider(
                    color = HairlineStone,
                    thickness = 1.dp,
                    modifier = Modifier.padding(start = 62.dp)
                )

                ProfileMenuRow(
                    icon = Icons.Default.HelpOutline,
                    title = Strings.get("help_and_support", language),
                    subtitle = if (language == AppLanguage.URDU) "ہیلپ لائن، تنازعات اور واٹس ایپ" else "Helpline, Dispute Support & WhatsApp",
                    badgeColor = MossJade,
                    badgeContainerColor = MossJadeContainer,
                    onClick = { showHelpDialog = true }
                )

                HorizontalDivider(
                    color = HairlineStone,
                    thickness = 1.dp,
                    modifier = Modifier.padding(start = 62.dp)
                )

                ProfileMenuRow(
                    icon = Icons.Default.Verified,
                    title = if (language == AppLanguage.URDU) "اوپن سورس لائسنس" else "Open-source notices",
                    subtitle = "Newsreader, Manrope, Noto Sans Arabic (OFL)",
                    badgeColor = ForestPrimary,
                    badgeContainerColor = ForestContainer,
                    onClick = { showLicensesDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Surface(
            onClick = onLogout,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .testTag("provider_logout_btn"),
            shape = RoundedCornerShape(16.dp),
            color = LinenWhite,
            border = androidx.compose.foundation.BorderStroke(1.dp, HairlineStone),
            shadowElevation = 1.dp
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.Logout,
                        contentDescription = null,
                        tint = MadderClay,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = Strings.get("logout_btn", language),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp,
                        color = MadderClay
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        TextButton(
            onClick = { showDeleteAccountDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("provider_delete_account_btn")
        ) {
            Text(
                text = if (language == AppLanguage.URDU) "اکاؤنٹ مستقل طور پر حذف کریں" else "Delete Account Permanently",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MadderClay
            )
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun ProfileMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    badgeColor: Color = ForestPrimary,
    badgeContainerColor: Color = ForestContainer,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(badgeContainerColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = badgeColor,
                modifier = Modifier.size(18.dp)
            )
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                color = PineInk
            )
            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    color = SlateMoss
                )
            }
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = "Navigate",
            tint = HairlineStone,
            modifier = Modifier.size(16.dp)
        )
    }
}

@Composable
fun AddAddressDialog(
    onAdd: (label: String, address: String) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("Home") }
    var address by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Add Saved Address", fontWeight = FontWeight.Bold, fontSize = 18.sp)
        },
        text = {
            Column {
                Text("Label (e.g., Home, Office, Mother's House)", fontSize = 12.sp, color = TextSlateMuted)
                Spacer(modifier = Modifier.height(4.dp))
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp)
                )

                Spacer(modifier = Modifier.height(12.dp))

                LocationPickerInput(
                    label = "Full Street Address & Area",
                    addressValue = address,
                    testTagPrefix = "add_saved_address",
                    isRequired = true,
                    showGpsShortcut = true,
                    onLocationSelected = { selectedAddr, _, _, _ ->
                        address = selectedAddr
                    }
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (address.isNotBlank()) {
                        onAdd(label.ifBlank { "Address" }, address.trim())
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = DeepIndigo)
            ) {
                Text("Save Address")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSlateMuted)
            }
        }
    )
}

@Composable
fun OpenSourceLicensesDialog(
    language: AppLanguage,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val licenseText = remember {
        listOf(
            "Newsreader (SIL OFL)" to "licenses/newsreader.txt",
            "Manrope (SIL OFL)" to "licenses/manrope.txt",
            "Noto Sans Arabic (SIL OFL)" to "licenses/notosansarabic.txt"
        ).joinToString("\n\n----------------------------------------\n\n") { (heading, path) ->
            val body = try {
                context.assets.open(path).bufferedReader().use { it.readText() }
            } catch (_: Exception) {
                "SIL Open Font License 1.1"
            }
            "$heading\n$body"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LinenWhite,
        title = {
            Text(
                text = if (language == AppLanguage.URDU) "اوپن سورس لائسنس" else "Open-source font notices",
                fontFamily = com.example.ui.theme.HomEaseDisplayFont,
                fontWeight = FontWeight.Medium,
                color = PineInk
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .height(340.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = licenseText,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp,
                    color = SlateMoss
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ForestPrimary)
            ) {
                Text(Strings.get("close_btn", language), color = Color.White)
            }
        }
    )
}

@Composable
fun DeleteAccountConfirmDialog(
    language: AppLanguage,
    isDeleting: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit
) {
    val isUr = language == AppLanguage.URDU
    AlertDialog(
        onDismissRequest = { if (!isDeleting) onDismiss() },
        containerColor = LinenWhite,
        title = {
            Text(
                text = if (isUr) "اکاؤنٹ حذف کریں؟" else "Delete your HomEase account?",
                fontFamily = com.example.ui.theme.HomEaseDisplayFont,
                fontWeight = FontWeight.Medium,
                color = PineInk
            )
        },
        text = {
            Column {
                Text(
                    text = if (isUr) {
                        "یہ عمل آپ کا پروفائل، محفوظ پتے، AI گفتگو، اور ذاتی ڈیٹا مستقل طور پر حذف کر دے گا۔ فعال بکنگز مکمل یا منسوخ ہونا ضروری ہیں۔"
                    } else {
                        "This permanently deletes your profile, saved addresses, AI history, and personal details. Active or in-progress bookings must be completed or cancelled first."
                    },
                    fontSize = 13.sp,
                    color = SlateMoss,
                    lineHeight = 19.sp
                )
                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = errorMessage,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MadderClay
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmDelete,
                enabled = !isDeleting,
                colors = ButtonDefaults.buttonColors(containerColor = MadderClay)
            ) {
                Text(
                    text = if (isDeleting) {
                        if (isUr) "حذف ہو رہا ہے..." else "Deleting..."
                    } else {
                        if (isUr) "مستقل حذف کریں" else "Delete Permanently"
                    },
                    color = Color.White
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !isDeleting) {
                Text(Strings.get("cancel_btn", language), color = SlateMoss)
            }
        }
    )
}
