package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Group
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.auth.UatTestAccount
import com.example.auth.UatTestAccounts
import com.example.auth.onGoogleSignInClicked
import com.example.domain.model.UserRole
import com.example.ui.theme.JetBrainsMonoFamily

private enum class LoginPortalMode {
    PASIEN,
    PETUGAS
}

private val NavyDeep = Color(0xFF062C5E)
private val NavyMid = Color(0xFF0B467C)
private val TealMid = Color(0xFF047A8F)
private val CyanBright = Color(0xFF0AA1A4)
private val HeadingNavy = Color(0xFF102A43)
private val SubtleBorder = Color(0xFFD5E1E8)
private val LinkBlue = Color(0xFF0B68A8)

private val PrimaryPillGradient = Brush.horizontalGradient(
    colors = listOf(Color(0xFF083973), Color(0xFF046C84), Color(0xFF009A98))
)

/**
 * SAGITA V3.1 Dual-Portal Login Screen (Login Pasien & Login Petugas):
 * - Phone (< 600.dp): Deep navy-teal hero banner with curved clinical ribbons,
 *   3 role-adaptive frosted icons, overlapping rounded white sheet, segmented
 *   Pasien / Petugas pill toggle, MRN / NIP + password form, and gradient CTA.
 * - Tablet / PC (>= 600.dp): Asymmetric split layout (48% clinical hero + 52% white auth card).
 *
 * Supports both the 7 UAT test accounts and real Google Sign-In (Credential Manager) for Cloud Firestore.
 */
@Composable
fun LoginScreen(
    onAuthSuccess: () -> Unit,
    onUatLoginSuccess: (UatTestAccount) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var portalMode by rememberSaveable { mutableStateOf(LoginPortalMode.PASIEN) }
    var identifier by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var showForgotDialog by remember { mutableStateOf(false) }
    var showSupportOrAccountDialog by remember { mutableStateOf(false) }

    val triggerGoogleSignIn = {
        isLoading = true
        errorMessage = null
        onGoogleSignInClicked(
            context = context,
            credentialManager = credentialManager,
            onAuthSuccess = {
                isLoading = false
                onAuthSuccess()
            },
            onAuthError = { msg ->
                isLoading = false
                errorMessage = msg
            },
            scope = scope,
            onAuthCancelled = {
                isLoading = false
            }
        )
    }

    val handlePortalSubmit = {
        errorMessage = null
        val matched = UatTestAccounts.authenticate(identifier, password)
        if (matched == null) {
            errorMessage = if (portalMode == LoginPortalMode.PASIEN) {
                "No Rekam Medis / username atau kata sandi tidak sesuai. (Uji Pasien: SAGITAHD-PASIEN / 123456)"
            } else {
                "ID Petugas / NIP atau kata sandi tidak sesuai. (Contoh: SAGITA-SA / 123456 atau SAGITA-KARU / 1233456)"
            }
        } else if (portalMode == LoginPortalMode.PASIEN && matched.profile.role != UserRole.PASIEN) {
            errorMessage = "Akun ${matched.username} terdaftar sebagai ${matched.profile.role.labelId}. Silakan pilih tab Petugas untuk masuk."
        } else if (portalMode == LoginPortalMode.PETUGAS && matched.profile.role == UserRole.PASIEN) {
            errorMessage = "Akun ${matched.username} terdaftar sebagai Pasien. Silakan pilih tab Pasien untuk masuk."
        } else {
            onUatLoginSuccess(matched)
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color.White)
            .testTag("sagita_login_screen")
    ) {
        val isAsymmetricWide = maxWidth >= 600.dp

        if (isAsymmetricWide) {
            Row(modifier = Modifier.fillMaxSize()) {
                SagitaPortalHeroBanner(
                    mode = portalMode,
                    compact = false,
                    modifier = Modifier
                        .weight(0.48f)
                        .fillMaxHeight()
                )
                Box(
                    modifier = Modifier
                        .weight(0.52f)
                        .fillMaxHeight()
                        .background(Color.White)
                        .verticalScroll(rememberScrollState())
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 32.dp, vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    LoginPortalFormContent(
                        mode = portalMode,
                        identifier = identifier,
                        password = password,
                        passwordVisible = passwordVisible,
                        isLoading = isLoading,
                        errorMessage = errorMessage,
                        onModeChange = { nextMode ->
                            portalMode = nextMode
                            identifier = ""
                            password = ""
                            errorMessage = null
                        },
                        onIdentifierChange = { identifier = it.trimStart() },
                        onPasswordChange = { password = it },
                        onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                        onSubmit = handlePortalSubmit,
                        onForgotPasswordClick = { showForgotDialog = true },
                        onSecondaryLinkClick = { showSupportOrAccountDialog = true },
                        onGoogleSignInClick = triggerGoogleSignIn,
                        modifier = Modifier.widthIn(max = 440.dp)
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
            ) {
                SagitaPortalHeroBanner(
                    mode = portalMode,
                    compact = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(295.dp)
                )
                Surface(
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    color = Color.White,
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset(y = (-24).dp)
                ) {
                    LoginPortalFormContent(
                        mode = portalMode,
                        identifier = identifier,
                        password = password,
                        passwordVisible = passwordVisible,
                        isLoading = isLoading,
                        errorMessage = errorMessage,
                        onModeChange = { nextMode ->
                            portalMode = nextMode
                            identifier = ""
                            password = ""
                            errorMessage = null
                        },
                        onIdentifierChange = { identifier = it.trimStart() },
                        onPasswordChange = { password = it },
                        onTogglePasswordVisibility = { passwordVisible = !passwordVisible },
                        onSubmit = handlePortalSubmit,
                        onForgotPasswordClick = { showForgotDialog = true },
                        onSecondaryLinkClick = { showSupportOrAccountDialog = true },
                        onGoogleSignInClick = triggerGoogleSignIn,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 22.dp, vertical = 22.dp)
                    )
                }
            }
        }
    }

    if (showForgotDialog) {
        AlertDialog(
            onDismissRequest = { showForgotDialog = false },
            title = {
                Text(
                    text = if (portalMode == LoginPortalMode.PASIEN) "Bantuan Kata Sandi Pasien" else "Reset Akses Petugas"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (portalMode == LoginPortalMode.PASIEN) {
                            "Hubungi Perawat Primer (PP) atau Kepala Ruangan Unit Hemodialisis untuk reset kata sandi akun pasien Anda."
                        } else {
                            "Hubungi Super Admin IT Unit HD (Eric Rahman Januar, S.Kep., Ners) untuk pemulihan akses ID Petugas / NIP."
                        },
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = if (portalMode == LoginPortalMode.PASIEN) {
                            "Akun Uji UAT Pasien:\n• SAGITAHD-PASIEN (atau RM-HD-1001)\n• Sandi: 123456"
                        } else {
                            "Akun Uji UAT Petugas:\n• SAGITA-SA / 123456\n• SAGITA-KARU / 1233456\n• SAGITA-PP / 123456\n• SAGITA-PA / 123456\n• SAGITA-DOKTER / 123456\n• SAGITA-FARMASI / 123456"
                        },
                        fontFamily = JetBrainsMonoFamily,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showForgotDialog = false }) {
                    Text("Mengerti")
                }
            }
        )
    }

    if (showSupportOrAccountDialog) {
        val accountsForMode = if (portalMode == LoginPortalMode.PASIEN) {
            UatTestAccounts.patientAccounts()
        } else {
            UatTestAccounts.staffAccounts()
        }

        AlertDialog(
            onDismissRequest = { showSupportOrAccountDialog = false },
            title = {
                Text(
                    text = if (portalMode == LoginPortalMode.PASIEN) {
                        "Daftar Mandiri / Akun Uji Pasien"
                    } else {
                        "Hubungi Admin IT & Daftar Akun Uji"
                    }
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (portalMode == LoginPortalMode.PASIEN) {
                            "Anda dapat mendaftar mandiri secara real-time menggunakan Akun Google, atau pilih akun uji UAT pasien di bawah:"
                        } else {
                            "Admin IT SAGITA V3.1: Eric Rahman Januar, S.Kep., Ners (eric.rahman80@gmail.com). Pilih akun uji petugas di bawah untuk mengisi ID otomatis:"
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                    accountsForMode.forEach { acc ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    identifier = acc.username
                                    errorMessage = null
                                    showSupportOrAccountDialog = false
                                }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = acc.username,
                                        fontFamily = JetBrainsMonoFamily,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                    Text(
                                        text = acc.profile.role.labelId,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "Pilih",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = LinkBlue,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showSupportOrAccountDialog = false
                        triggerGoogleSignIn()
                    }
                ) {
                    Text("Masuk dengan Google")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSupportOrAccountDialog = false }) {
                    Text("Tutup")
                }
            }
        )
    }
}

@Composable
private fun SagitaPortalHeroBanner(
    mode: LoginPortalMode,
    compact: Boolean,
    modifier: Modifier = Modifier
) {
    val previewHero = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_sagita_clinical_hero_1798564015066)
    } else null
    val previewLogo = if (LocalInspectionMode.current) {
        painterResource(R.drawable.img_sagita_icon_fg_1798564016054)
    } else null

    val featureBadges = if (mode == LoginPortalMode.PASIEN) {
        listOf(
            Triple(Icons.Outlined.WaterDrop, "Asupan", "Cairan"),
            Triple(Icons.Outlined.CalendarMonth, "Jadwal", "HD"),
            Triple(Icons.Outlined.BarChart, "Pemantauan", "Kepatuhan")
        )
    } else {
        listOf(
            Triple(Icons.Outlined.Group, "Manajemen", "Pasien"),
            Triple(Icons.AutoMirrored.Outlined.FactCheck, "Verifikasi", "Data"),
            Triple(Icons.Outlined.CalendarMonth, "Jadwal", "Hemodialisis")
        )
    }

    Box(
        modifier = modifier
            .background(
                Brush.linearGradient(
                    colors = listOf(NavyDeep, NavyMid, TealMid, CyanBright)
                )
            )
    ) {
        // Clinical hemodialysis artwork softly blended on the right half
        AsyncImage(
            model = R.drawable.img_sagita_clinical_hero_1798564015066,
            contentDescription = stringResource(R.string.cd_clinical_hero),
            placeholder = previewHero,
            error = previewHero,
            contentScale = ContentScale.Crop,
            alpha = 0.42f,
            modifier = Modifier
                .fillMaxSize()
                .align(Alignment.CenterEnd)
        )

        // Left-to-right navy gradient veil + curved translucent teal ribbons matching mockup
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.0f to NavyDeep.copy(alpha = 0.96f),
                        0.46f to NavyMid.copy(alpha = 0.80f),
                        0.78f to TealMid.copy(alpha = 0.42f),
                        1.0f to NavyDeep.copy(alpha = 0.35f)
                    )
                )
            )

            // Swooping translucent cyan ribbon curve in the center
            val ribbonPath = Path().apply {
                moveTo(size.width * 0.48f, 0f)
                cubicTo(
                    size.width * 0.28f, size.height * 0.35f,
                    size.width * 0.62f, size.height * 0.68f,
                    size.width * 0.34f, size.height
                )
                lineTo(size.width * 0.44f, size.height)
                cubicTo(
                    size.width * 0.72f, size.height * 0.66f,
                    size.width * 0.38f, size.height * 0.35f,
                    size.width * 0.58f, 0f
                )
                close()
            }
            drawPath(
                path = ribbonPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF4DD0E1).copy(alpha = 0.42f),
                        Color(0xFF00ACC1).copy(alpha = 0.22f),
                        Color(0xFF80DEEA).copy(alpha = 0.45f)
                    )
                )
            )

            // Subtle luminous highlight orb on right side
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color(0xFF80DEEA).copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    center = Offset(size.width * 0.84f, size.height * 0.48f),
                    radius = size.width * 0.28f
                ),
                radius = size.width * 0.28f,
                center = Offset(size.width * 0.84f, size.height * 0.48f)
            )
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .padding(
                    start = if (compact) 20.dp else 32.dp,
                    end = if (compact) 16.dp else 28.dp,
                    top = if (compact) 16.dp else 32.dp,
                    bottom = if (compact) 34.dp else 32.dp
                ),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Brand logo + SAGITA title + full name
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 58.dp else 68.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .border(1.5.dp, Color(0xFF80DEEA).copy(alpha = 0.85f), CircleShape)
                        .padding(4.dp)
                ) {
                    AsyncImage(
                        model = R.drawable.img_sagita_icon_fg_1798564016054,
                        contentDescription = stringResource(R.string.cd_sagita_logo),
                        placeholder = previewLogo,
                        error = previewLogo,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(CircleShape)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "SAGITA",
                        style = MaterialTheme.typography.headlineMedium.copy(
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp
                        ),
                        color = Color.White
                    )
                    Text(
                        text = "Smart Application for\nGuiding Intake Therapy\nAdherence",
                        style = MaterialTheme.typography.bodySmall.copy(lineHeight = 16.sp),
                        color = Color.White.copy(alpha = 0.90f)
                    )
                }
            }

            // Bottom-aligned 3 frosted circular feature badges matching mockup
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = if (compact) Arrangement.End else Arrangement.Start,
                verticalAlignment = Alignment.Top
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 12.dp else 18.dp)) {
                    featureBadges.forEach { (icon, line1, line2) ->
                        HeroCircularFeatureBadge(
                            icon = icon,
                            label = "$line1\n$line2"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroCircularFeatureBadge(
    icon: ImageVector,
    label: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp),
        modifier = Modifier.width(66.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(CircleShape)
                .background(Color(0xFF0A4D68).copy(alpha = 0.72f))
                .border(1.dp, Color(0xFFB2EBF2).copy(alpha = 0.75f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(19.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                lineHeight = 12.sp,
                fontWeight = FontWeight.Medium
            ),
            color = Color.White.copy(alpha = 0.94f),
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun LoginPortalFormContent(
    mode: LoginPortalMode,
    identifier: String,
    password: String,
    passwordVisible: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onModeChange: (LoginPortalMode) -> Unit,
    onIdentifierChange: (String) -> Unit,
    onPasswordChange: (String) -> Unit,
    onTogglePasswordVisibility: () -> Unit,
    onSubmit: () -> Unit,
    onForgotPasswordClick: () -> Unit,
    onSecondaryLinkClick: () -> Unit,
    onGoogleSignInClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isPasien = mode == LoginPortalMode.PASIEN

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Segmented Pill Switcher: Pasien | Petugas
        PortalSegmentedToggle(
            selectedMode = mode,
            onModeChange = onModeChange
        )

        Spacer(modifier = Modifier.height(2.dp))

        // 2. Centered Welcome Title & Subtitle
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = if (isPasien) "Selamat Datang Pasien" else "Selamat Datang Petugas",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = HeadingNavy,
                textAlign = TextAlign.Center
            )
            Text(
                text = if (isPasien) {
                    "Pantau asupan cairan dan jadwal hemodialisis Anda."
                } else {
                    "Akses pemantauan dan manajemen pasien hemodialisis."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF5A6E82),
                textAlign = TextAlign.Center
            )
        }

        if (errorMessage != null) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(12.dp)
                )
            }
        }

        // 3. Field 1: No Rekam Medis / ID Petugas / NIP
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isPasien) "No Rekam Medis" else "ID Petugas / NIP",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = HeadingNavy
            )
            OutlinedTextField(
                value = identifier,
                onValueChange = onIdentifierChange,
                placeholder = {
                    Text(
                        text = if (isPasien) "Masukkan nomor rekam medis" else "Masukkan ID Petugas / NIP",
                        color = Color(0xFF8FA3B5)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = if (isPasien) Icons.Outlined.Person else Icons.Outlined.Badge,
                        contentDescription = null,
                        tint = NavyMid
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TealMid,
                    unfocusedBorderColor = SubtleBorder,
                    focusedContainerColor = Color(0xFFFAFCFD),
                    unfocusedContainerColor = Color(0xFFFAFCFD)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("uat_username_input")
            )
        }

        // 4. Field 2: Kata Sandi + Lupa kata sandi?
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Kata Sandi",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = HeadingNavy
            )
            OutlinedTextField(
                value = password,
                onValueChange = onPasswordChange,
                placeholder = {
                    Text(text = "••••••", color = Color(0xFF8FA3B5))
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = NavyMid
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = onTogglePasswordVisibility,
                        modifier = Modifier.testTag("toggle_password_visibility")
                    ) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff,
                            contentDescription = if (passwordVisible) "Sembunyikan kata sandi" else "Tampilkan kata sandi",
                            tint = TealMid
                        )
                    }
                },
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = TealMid,
                    unfocusedBorderColor = SubtleBorder,
                    focusedContainerColor = Color(0xFFFAFCFD),
                    unfocusedContainerColor = Color(0xFFFAFCFD)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("uat_password_input")
            )

            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.CenterEnd
            ) {
                TextButton(
                    onClick = onForgotPasswordClick,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("forgot_password_button")
                ) {
                    Text(
                        text = "Lupa kata sandi?",
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = LinkBlue
                    )
                }
            }
        }

        // 5. Primary Gradient Pill Button: Masuk / Masuk sebagai Petugas
        val canSubmit = !isLoading && identifier.isNotBlank() && password.isNotBlank()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(RoundedCornerShape(50))
                .background(
                    brush = if (canSubmit) {
                        PrimaryPillGradient
                    } else {
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF083973).copy(alpha = 0.55f), Color(0xFF009A98).copy(alpha = 0.55f))
                        )
                    }
                )
                .clickable(enabled = canSubmit, onClick = onSubmit)
                .testTag("uat_login_button"),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (isPasien) "Masuk" else "Masuk sebagai Petugas",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = Color.White
            )
        }

        // 6. Footer Links exactly matching mockup (functional dialogs + Google Sign-In)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isPasien) {
                Text(
                    text = "Belum punya akun? ",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF5A6E82)
                )
                TextButton(
                    onClick = onSecondaryLinkClick,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("patient_register_link")
                ) {
                    Text(
                        text = "Buat Akun  |  Daftar mandiri pasien",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LinkBlue
                    )
                }
            } else {
                Text(
                    text = "Butuh bantuan akses? ",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF5A6E82)
                )
                TextButton(
                    onClick = onSecondaryLinkClick,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier.testTag("staff_admin_help_link")
                ) {
                    Text(
                        text = "Hubungi Admin IT",
                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                        color = LinkBlue
                    )
                }
            }
        }

        // 7. Always-available Google Sign-In button for live Firebase Cloud Firestore sync
        OutlinedButton(
            onClick = onGoogleSignInClick,
            enabled = !isLoading,
            shape = RoundedCornerShape(50),
            border = BorderStroke(1.dp, SubtleBorder),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = HeadingNavy),
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("google_sign_in_button")
        ) {
            if (isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Memverifikasi akun Google...", style = MaterialTheme.typography.labelLarge)
            } else {
                Icon(
                    imageVector = Icons.Outlined.VerifiedUser,
                    contentDescription = null,
                    tint = TealMid,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.login_google_cta),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }

        Text(
            text = stringResource(R.string.sagita_copyright),
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFF7B8FA3),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
private fun PortalSegmentedToggle(
    selectedMode: LoginPortalMode,
    onModeChange: (LoginPortalMode) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF6F9FB),
        border = BorderStroke(1.dp, SubtleBorder),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PortalSegmentItem(
                label = "Pasien",
                icon = if (selectedMode == LoginPortalMode.PASIEN) Icons.Outlined.Person else Icons.Outlined.Group,
                selected = selectedMode == LoginPortalMode.PASIEN,
                onClick = { onModeChange(LoginPortalMode.PASIEN) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("login_tab_pasien")
            )
            PortalSegmentItem(
                label = "Petugas",
                icon = if (selectedMode == LoginPortalMode.PETUGAS) Icons.Outlined.VerifiedUser else Icons.Outlined.Group,
                selected = selectedMode == LoginPortalMode.PETUGAS,
                onClick = { onModeChange(LoginPortalMode.PETUGAS) },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("login_tab_petugas")
            )
        }
    }
}

@Composable
private fun PortalSegmentItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(11.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (selected) Modifier.background(PrimaryPillGradient)
                else Modifier.background(Color.Transparent)
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) Color.White else HeadingNavy,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) Color.White else HeadingNavy
            )
        }
    }
}
