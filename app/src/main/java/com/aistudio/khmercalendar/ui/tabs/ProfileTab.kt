package com.aistudio.khmercalendar.ui.tabs

import android.Manifest
import android.app.AlarmManager
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import coil.compose.AsyncImage
import com.aistudio.khmercalendar.BuildConfig
import com.aistudio.khmercalendar.alarm.*
import com.aistudio.khmercalendar.calendar.*
import com.aistudio.khmercalendar.core.*
import com.aistudio.khmercalendar.data.*
import com.aistudio.khmercalendar.ui.auth.*
import com.aistudio.khmercalendar.ui.components.*
import com.aistudio.khmercalendar.ui.navigation.*
import com.aistudio.khmercalendar.ui.tabs.*
import com.aistudio.khmercalendar.ui.theme.*
import com.aistudio.khmercalendar.ui.theme.MyApplicationTheme
import com.aistudio.khmercalendar.widget.WidgetPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

// 6. PROFILE & SETTINGS
/**
 * Profile and settings. An account is optional: without one ([session] is null)
 * everything is stored on this phone and the screen offers sign-in for sync.
 */
@Composable
fun ProfileSettingsContent(
    onLogOut: () -> Unit,
    isDarkMode: Boolean = true,
    onDarkModeToggle: (Boolean) -> Unit = {},
    appLanguage: AppLanguage = AppLanguage.KM,
    onLanguageChange: (AppLanguage) -> Unit = {},
    onOpenSchedule: () -> Unit = {},
    session: AuthStore.Session? = null,
    onSignIn: () -> Unit = {},
    onAccountDeleted: () -> Unit = {}
) {
    val lang = LocalAppLanguage.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("khmer_calendar_prefs", android.content.Context.MODE_PRIVATE) }
    var silaNotifyEnabled by remember { mutableStateOf(SilaNotifier.isEnabled(context)) }
    // Android 13+ asks for notification permission the moment Sila notices are turned on.
    val silaPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        silaNotifyEnabled = granted
        SilaNotifier.setEnabled(context, granted)
        if (!granted) {
            Toast.makeText(
                context,
                tr(
                    lang,
                    "សូមអនុញ្ញាតការជូនដំណឹងក្នុងការកំណត់ទូរសព្ទ ដើម្បីទទួលដំណឹងថ្ងៃសីល",
                    "Allow notifications in your phone's Settings to get Sila day notices"
                ),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // Reminder / alarm settings (custom ringtone, ring behaviour, default time)
    val defaultRingtoneLabel = tr("លំនាំដើម", "Default")
    var ringtoneTitle by remember { mutableStateOf(AppStore.getRingtoneTitle(context) ?: defaultRingtoneLabel) }
    var insistent by remember { mutableStateOf(AppStore.isInsistent(context)) }
    var defaultReminderMinutes by remember { mutableIntStateOf(AppStore.getDefaultReminderMinutes(context)) }

    val ringtoneLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            @Suppress("DEPRECATION")
            val uri: Uri? = result.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
            val oldUri = AppStore.getRingtoneUri(context)
            AppStore.setRingtoneUri(context, uri?.toString())
            AlarmReceiver.pruneRingtoneChannel(context, oldUri, uri?.toString())
            val title = uri?.let { runCatching { RingtoneManager.getRingtone(context, it)?.getTitle(context) }.getOrNull() }
            AppStore.setRingtoneTitle(context, title)
            ringtoneTitle = title ?: defaultRingtoneLabel
        }
    }
    fun openRingtonePicker() {
        val intent = Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM or RingtoneManager.TYPE_NOTIFICATION)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Select reminder sound")
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, AppStore.getRingtoneUri(context)?.let { Uri.parse(it) })
        }
        ringtoneLauncher.launch(intent)
    }
    // The name is kept on this phone; it comes from the account when signing in.
    var userName by remember(session?.userId) { mutableStateOf(prefs.getString("user_name", null)?.takeIf { it.isNotBlank() }) }
    val shownName = userName ?: session?.displayName?.takeIf { it.isNotBlank() }
    val displayName = shownName ?: tr("ភ្ញៀវ", "Guest")
    var showEditNameDialog by remember { mutableStateOf(false) }
    var profileImageUri by remember { mutableStateOf(prefs.getString("profile_image_uri", null)?.let { Uri.parse(it) }) }
    var cloudSyncEnabled by remember(session?.userId) { mutableStateOf(AppStore.isCloudSyncPreferred(context)) }
    var showClearDataDialog by remember { mutableStateOf(false) }
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showDeleteAccountDialog by remember { mutableStateOf(false) }
    var showDeletionRequestDialog by remember { mutableStateOf(false) }
    var deletingAccount by remember { mutableStateOf(false) }
    var memberSinceYear by remember(session?.userId) {
        mutableStateOf(
            session?.createdAt?.take(4)?.toIntOrNull()
                ?: prefs.getInt("member_since", 0).takeIf { it > 0 }
        )
    }

    LaunchedEffect(session?.userId) {
        val s = session ?: return@LaunchedEffect
        // The account's creation date never changes, so once it is stored
        // there is nothing to fetch.
        if (s.createdAt?.take(4)?.toIntOrNull() == null) {
            val updated = AuthStore.fetchProfile(context, s.accessToken)
            val year = updated?.createdAt?.take(4)?.toIntOrNull()
            if (year != null) {
                prefs.edit().putInt("member_since", year).apply()
                memberSinceYear = year
            }
        }
    }

    /** Reset the screen after this phone's data was erased. */
    fun onLocalDataErased() {
        profileImageUri = null
        userName = null
        ringtoneTitle = defaultRingtoneLabel
        insistent = AppStore.isInsistent(context)
        defaultReminderMinutes = AppStore.getDefaultReminderMinutes(context)
    }

    val (NightBlack, _, PlumSurface, PlumCard, DeepBorder, _, SandText, GoldSubText, DimColor) = LocalAppColors.current

    // Helper to copy selected gallery URI to internal storage for persistence
    fun saveImageToInternalStorage(uri: Uri): Uri? {
        return try {
            val inputStream = context.contentResolver.openInputStream(uri)
            val file = File(context.filesDir, LocalData.PROFILE_PICTURE_FILE)
            val outputStream = FileOutputStream(file)
            inputStream?.use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }
            Uri.fromFile(file)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            uri?.let {
                val savedUri = saveImageToInternalStorage(it)
                if (savedUri != null) {
                    profileImageUri = savedUri
                    prefs.edit().putString("profile_image_uri", savedUri.toString()).apply()
                }
            }
        }
    )

    // Widget settings + a scope to push live updates to placed widgets.
    val scope = rememberCoroutineScope()
    var widgetLang by remember { mutableStateOf(WidgetPrefs.langSetting(context)) }
    var widgetTheme by remember { mutableStateOf(WidgetPrefs.themeSetting(context)) }

    // Edit Name Dialog
    if (showEditNameDialog) {
        var tempName by remember { mutableStateOf(shownName.orEmpty()) }
        AlertDialog(
            onDismissRequest = { showEditNameDialog = false },
            title = { Text(tr("ប្តូរឈ្មោះ", "Change Name"), color = SandText) },
            text = {
                TextField(
                    value = tempName,
                    onValueChange = { tempName = it },
                    label = { Text(tr("ឈ្មោះ", "Name")) },
                    singleLine = true,
                    colors = TextFieldDefaults.colors(
                        focusedTextColor = SandText,
                        unfocusedTextColor = SandText,
                        focusedContainerColor = PlumCard,
                        unfocusedContainerColor = PlumCard,
                        cursorColor = TraditionalGold,
                        focusedIndicatorColor = TraditionalGold,
                        unfocusedIndicatorColor = DeepBorder
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newName = tempName.trim()
                        if (newName.isNotEmpty()) {
                            userName = newName
                            prefs.edit().putString("user_name", newName).apply()
                        }
                        showEditNameDialog = false
                    }
                ) {
                    Text(tr("យល់ព្រម", "OK"), color = TraditionalGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditNameDialog = false }) {
                    Text(tr("បោះបង់", "Cancel"), color = GoldSubText)
                }
            },
            containerColor = PlumSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showClearDataDialog) {
        AlertDialog(
            onDismissRequest = { showClearDataDialog = false },
            title = { Text(tr("លុបទិន្នន័យលើទូរសព្ទនេះ?", "Delete data on this phone?"), color = SandText) },
            text = {
                Text(
                    if (session != null) {
                        tr(
                            "កំណត់ចំណាំ ការរំលឹក ថ្ងៃឈប់សម្រាកផ្ទាល់ខ្លួន កាលវិភាគការងារ និងរូបភាពប្រវត្តិរូប នឹងត្រូវលុបចេញពីទូរសព្ទនេះ។ ទិន្នន័យដែលបានធ្វើសមកាលកម្មទៅគណនីរបស់អ្នក មិនត្រូវបានលុបទេ។ ដើម្បីលុបវាផងដែរ សូមប្រើ «លុបគណនី»។",
                            "Notes, reminders, custom holidays, work schedules and the profile picture are removed from this phone. Data already synced to your account is not deleted; use \"Delete account\" for that."
                        )
                    } else {
                        tr(
                            "កំណត់ចំណាំ ការរំលឹក ថ្ងៃឈប់សម្រាកផ្ទាល់ខ្លួន កាលវិភាគការងារ និងរូបភាពប្រវត្តិរូប នឹងត្រូវលុបចេញពីទូរសព្ទនេះជាអចិន្ត្រៃយ៍។",
                            "Notes, reminders, custom holidays, work schedules and the profile picture are permanently removed from this phone."
                        )
                    },
                    color = GoldSubText,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        LocalData.eraseAll(context)
                        onLocalDataErased()
                        showClearDataDialog = false
                        scope.launch { WidgetPrefs.refresh(context) }
                        Toast.makeText(
                            context,
                            tr(lang, "បានលុបទិន្នន័យលើទូរសព្ទនេះ", "Data on this phone deleted"),
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("confirm_clear_data")
                ) {
                    Text(tr("លុប", "Delete"), color = CrimsonHoliday, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDataDialog = false }) {
                    Text(tr("បោះបង់", "Cancel"), color = GoldSubText)
                }
            },
            containerColor = PlumSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            title = { Text(tr("ចាកចេញពីគណនី?", "Sign out?"), color = SandText) },
            text = {
                Text(
                    tr(
                        "ទិន្នន័យរបស់អ្នកនៅលើទូរសព្ទនេះដដែល ប៉ុន្តែនឹងឈប់ធ្វើសមកាលកម្មរហូតដល់អ្នកចូលគណនីម្តងទៀត។",
                        "Your data stays on this phone, but it stops syncing until you sign in again."
                    ),
                    color = GoldSubText,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onLogOut()
                    },
                    modifier = Modifier.testTag("confirm_sign_out")
                ) {
                    Text(tr("ចាកចេញ", "Sign out"), color = TraditionalGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text(tr("បោះបង់", "Cancel"), color = GoldSubText)
                }
            },
            containerColor = PlumSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showDeleteAccountDialog && session != null) {
        AlertDialog(
            onDismissRequest = { if (!deletingAccount) showDeleteAccountDialog = false },
            title = { Text(tr("លុបគណនីជាអចិន្ត្រៃយ៍?", "Delete your account?"), color = SandText) },
            text = {
                Text(
                    tr(
                        "គណនី ${session.email} និងទិន្នន័យទាំងអស់ដែលបានរក្សាទុកលើម៉ាស៊ីនមេ (កំណត់ចំណាំ ការរំលឹក ថ្ងៃឈប់សម្រាក និងកាលវិភាគការងារ) នឹងត្រូវលុប ព្រមទាំងទិន្នន័យលើទូរសព្ទនេះផងដែរ។ សកម្មភាពនេះមិនអាចត្រឡប់វិញបានទេ។",
                        "The account ${session.email} and everything stored on the server (notes, reminders, holidays and work schedules) will be deleted, together with the data on this phone. This cannot be undone."
                    ),
                    color = GoldSubText,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !deletingAccount,
                    onClick = {
                        deletingAccount = true
                        scope.launch {
                            val result = AuthStore.deleteAccount(context)
                            deletingAccount = false
                            showDeleteAccountDialog = false
                            when (result) {
                                AuthStore.DeleteAccountResult.Deleted -> {
                                    LocalData.eraseAll(context)
                                    onLocalDataErased()
                                    WidgetPrefs.refresh(context)
                                    onAccountDeleted()
                                    Toast.makeText(
                                        context,
                                        tr(lang, "គណនីរបស់អ្នកត្រូវបានលុប", "Your account was deleted"),
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                                AuthStore.DeleteAccountResult.RequestByEmail -> showDeletionRequestDialog = true
                                is AuthStore.DeleteAccountResult.Failed -> Toast.makeText(
                                    context,
                                    if (lang == AppLanguage.EN) result.message else result.messageKm,
                                    Toast.LENGTH_LONG
                                ).show()
                            }
                        }
                    },
                    modifier = Modifier.testTag("confirm_delete_account")
                ) {
                    if (deletingAccount) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = CrimsonHoliday,
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(tr("លុបគណនី", "Delete account"), color = CrimsonHoliday, fontWeight = FontWeight.Bold)
                    }
                }
            },
            dismissButton = {
                TextButton(enabled = !deletingAccount, onClick = { showDeleteAccountDialog = false }) {
                    Text(tr("បោះបង់", "Cancel"), color = GoldSubText)
                }
            },
            containerColor = PlumSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    if (showDeletionRequestDialog) {
        val account = session
        AlertDialog(
            onDismissRequest = { showDeletionRequestDialog = false },
            title = { Text(tr("ស្នើសុំលុបគណនី", "Request account deletion"), color = SandText) },
            text = {
                Text(
                    tr(
                        "ម៉ាស៊ីនមេមិនអាចលុបគណនីដោយស្វ័យប្រវត្តិនៅពេលនេះបានទេ។ សូមផ្ញើសំណើតាមអ៊ីមែលទៅ ${AppLinks.SUPPORT_EMAIL} ហើយយើងនឹងលុបគណនី និងទិន្នន័យរបស់អ្នកក្នុងរយៈពេល ៣០ ថ្ងៃ។ សូមមើលព័ត៌មានបន្ថែមនៅ ${AppLinks.DELETE_ACCOUNT_URL}",
                        "The server could not delete the account automatically right now. Send a request to ${AppLinks.SUPPORT_EMAIL} and your account and data will be deleted within 30 days. More details: ${AppLinks.DELETE_ACCOUNT_URL}"
                    ),
                    color = GoldSubText,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeletionRequestDialog = false
                        val body = buildString {
                            appendLine("Please delete my Khmer Calendar account and all of its data.")
                            appendLine()
                            if (account != null) {
                                appendLine("Account email: ${account.email}")
                                appendLine("Account ID: ${account.userId}")
                            }
                        }
                        if (!context.composeSupportEmail("Account deletion request - Khmer Calendar", body)) {
                            context.openUrl(AppLinks.DELETE_ACCOUNT_URL)
                        }
                    },
                    modifier = Modifier.testTag("send_deletion_request")
                ) {
                    Text(tr("ផ្ញើអ៊ីមែល", "Send email"), color = TraditionalGold, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeletionRequestDialog = false }) {
                    Text(tr("បិទ", "Close"), color = GoldSubText)
                }
            },
            containerColor = PlumSurface,
            shape = RoundedCornerShape(16.dp)
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NightBlack)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Avatar row
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlumSurface, RoundedCornerShape(14.dp))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(GoldLotusBrush)
                        .clickable {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (profileImageUri != null) {
                        AsyncImage(
                            model = profileImageUri,
                            contentDescription = "Profile Picture",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop
                        )
                    } else {
                        Text(
                            shownName?.take(1)?.uppercase() ?: "👤",
                            fontSize = 24.sp,
                            color = OnAccent,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    // Overlay edit icon
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.2f)),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        Text("📷", fontSize = 10.sp, modifier = Modifier.padding(4.dp))
                    }
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showEditNameDialog = true }
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            displayName,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = SandText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("✏️", fontSize = 12.sp)
                    }
                    val year = memberSinceYear
                    val subtitle = when {
                        session == null -> tr("មិនទាន់ចូលគណនី · ទិន្នន័យនៅលើទូរសព្ទនេះ", "Not signed in · data stays on this phone")
                        year != null -> {
                            val khmerYear = year.toString().map { ch ->
                                if (ch in '0'..'9') ('០' + (ch - '0')) else ch
                            }.joinToString("")
                            tr("សមាជិកតាំងពីឆ្នាំ $khmerYear", "Member since $year")
                        }
                        else -> session.email
                    }
                    Text(subtitle, fontSize = 10.sp, color = GoldSubText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // Account & sync. Optional: without an account everything stays on this phone.
        item {
            Text(tr("គណនី និងសមកាលកម្ម (ACCOUNT & SYNC)", "ACCOUNT & SYNC"), fontSize = 10.sp, color = DimColor, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlumSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, DeepBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (session == null) {
                    Text(
                        tr(
                            "កម្មវិធីដំណើរការពេញលេញដោយមិនចាំបាច់មានគណនី។ ចូលគណនីប្រសិនបើអ្នកចង់រក្សាទុកកំណត់ចំណាំ ការរំលឹក និងកាលវិភាគការងារ ហើយប្រើវានៅលើទូរសព្ទផ្សេងទៀត។",
                            "The app works fully without an account. Sign in if you want to back up your notes, reminders and work schedules and use them on another phone."
                        ),
                        fontSize = 10.sp,
                        color = GoldSubText,
                        lineHeight = 14.sp
                    )
                    Button(
                        onClick = onSignIn,
                        colors = ButtonDefaults.buttonColors(containerColor = TraditionalGold),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .testTag("profile_sign_in"),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(tr("ចូល ឬបង្កើតគណនី", "Sign in or create account"), color = OnAccent, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("បានចូលជា", "Signed in as"), fontSize = 10.sp, color = GoldSubText)
                        Text(
                            session.email,
                            fontSize = 12.sp,
                            color = SandText,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.testTag("profile_account_email")
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(tr("សមកាលកម្មទិន្នន័យ", "Sync my data"), fontSize = 11.sp, color = SandText, fontWeight = FontWeight.Bold)
                            Text(
                                tr(
                                    "រក្សាទុកកំណត់ចំណាំ ការរំលឹក កាលវិភាគការងារ និងថ្ងៃឈប់សម្រាកផ្ទាល់ខ្លួនក្នុងគណនីរបស់អ្នក។",
                                    "Keep notes, reminders, work schedules and custom holidays in your account."
                                ),
                                fontSize = 10.sp,
                                color = GoldSubText,
                                lineHeight = 14.sp
                            )
                        }
                        Switch(
                            checked = cloudSyncEnabled,
                            onCheckedChange = { enabled ->
                                cloudSyncEnabled = enabled
                                AppStore.setCloudSyncEnabled(context, enabled)
                                if (enabled) scope.launch { SyncRepository.syncPending(context) }
                            },
                            modifier = Modifier.testTag("cloud_sync_switch"),
                            colors = SwitchDefaults.colors(checkedThumbColor = TraditionalGold, checkedTrackColor = TraditionalGold.copy(0.4f))
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showSignOutDialog = true },
                            modifier = Modifier.weight(1f).testTag("profile_sign_out"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = TraditionalGold),
                            border = BorderStroke(1.dp, TraditionalGold.copy(0.55f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(tr("ចាកចេញ", "Sign out"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = { showDeleteAccountDialog = true },
                            modifier = Modifier.weight(1f).testTag("profile_delete_account"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonHoliday),
                            border = BorderStroke(1.dp, CrimsonHoliday.copy(0.55f)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(tr("លុបគណនី", "Delete account"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        item {
            Text(tr("ភាសា និង ការជូនដំណឹង (LANGUAGES & ALERTS)", "LANGUAGE & ALERTS"), fontSize = 10.sp, color = DimColor, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlumSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, DeepBorder, RoundedCornerShape(12.dp))
            ) {
                // Functional language selector — switches the whole app live.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("ភាសា (Language)", "Language"), fontSize = 11.sp, color = SandText)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            AppLanguage.KM to "ខ្មែរ",
                            AppLanguage.EN to "English"
                        ).forEach { (langOption, label) ->
                            val isActive = appLanguage == langOption
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(20.dp))
                                    .background(if (isActive) TraditionalGold else PlumCard)
                                    .border(
                                        1.dp,
                                        if (isActive) TraditionalGold else DeepBorder,
                                        RoundedCornerShape(20.dp)
                                    )
                                    .clickable {
                                        onLanguageChange(langOption)
                                        scope.launch { WidgetPrefs.refresh(context) }
                                    }
                                    .padding(horizontal = 12.dp, vertical = 5.dp)
                            ) {
                                Text(
                                    label,
                                    fontSize = 10.sp,
                                    color = if (isActive) OnAccent else SandText,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(tr("ការផ្តល់ដំណឹងថ្ងៃសីល (Buddhist Sila Notification)", "Buddhist Sila Notification"), fontSize = 11.sp, color = SandText)
                        Text(
                            tr(
                                "ជូនដំណឹងម៉ោង ៦:០០ ព្រឹក នៅថ្ងៃ ៨ កើត ១៥ កើត ៨ រោច និងថ្ងៃចុងខែ (១៤ ឬ ១៥ រោច)",
                                "A 6:00 AM notice on the 8th and 15th waxing, 8th waning and last waning day"
                            ),
                            fontSize = 9.sp,
                            color = GoldSubText,
                            lineHeight = 13.sp
                        )
                    }
                    Switch(
                        checked = silaNotifyEnabled,
                        onCheckedChange = { enabled ->
                            val needsPermission = enabled &&
                                Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                                PackageManager.PERMISSION_GRANTED
                            if (needsPermission) {
                                silaPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                silaNotifyEnabled = enabled
                                SilaNotifier.setEnabled(context, enabled)
                            }
                        },
                        modifier = Modifier.testTag("sila_switch"),
                        colors = SwitchDefaults.colors(checkedThumbColor = TraditionalGold, checkedTrackColor = TraditionalGold.copy(0.4f))
                    )
                }
            }
        }

        // Work schedule entry
        item {
            Text(tr("កាលវិភាគ (SCHEDULE)", "SCHEDULE"), fontSize = 10.sp, color = DimColor, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlumSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, DeepBorder, RoundedCornerShape(12.dp))
                    .clickable { onOpenSchedule() }
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("🏭", fontSize = 16.sp)
                    Text(tr("កាលវិភាគការងារ (Work Schedule)", "Work Schedule"), fontSize = 11.sp, color = SandText)
                }
                Text("›", fontSize = 20.sp, color = TraditionalGold, fontWeight = FontWeight.Bold)
            }
        }

        // Reminder / alarm settings
        item {
            Text(tr("ការរំលឹក និងសំឡេងរោទ៍ (REMINDERS & ALARM)", "REMINDERS & ALARM"), fontSize = 10.sp, color = DimColor, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlumSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, DeepBorder, RoundedCornerShape(12.dp))
            ) {
                // Ringtone picker
                Row(
                    modifier = Modifier.fillMaxWidth().clickable { openRingtonePicker() }.padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("🎵", fontSize = 16.sp)
                        Text(tr("សំឡេងរោទ៍ (Ringtone)", "Alarm ringtone"), fontSize = 11.sp, color = SandText)
                    }
                    Text(ringtoneTitle, fontSize = 10.sp, color = TraditionalGold, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                // Default reminder time
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            android.app.TimePickerDialog(
                                context,
                                { _, h, m ->
                                    defaultReminderMinutes = h * 60 + m
                                    AppStore.setDefaultReminderMinutes(context, defaultReminderMinutes)
                                },
                                defaultReminderMinutes / 60, defaultReminderMinutes % 60, true
                            ).show()
                        }
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("⏰", fontSize = 16.sp)
                        Text(tr("ម៉ោងរំលឹកលំនាំដើម (Default time)", "Default reminder time"), fontSize = 11.sp, color = SandText)
                    }
                    Text("%02d:%02d".format(defaultReminderMinutes / 60, defaultReminderMinutes % 60), fontSize = 11.sp, color = TraditionalGold, fontWeight = FontWeight.Bold)
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                // Ring until dismissed (insistent)
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Text("🔁", fontSize = 16.sp)
                        Text(tr("រោទ៍រហូតដល់បិទ (Ring until dismissed)", "Ring until dismissed"), fontSize = 11.sp, color = SandText)
                    }
                    Switch(
                        checked = insistent,
                        onCheckedChange = { insistent = it; AppStore.setInsistent(context, it) },
                        colors = SwitchDefaults.colors(checkedThumbColor = TraditionalGold, checkedTrackColor = TraditionalGold.copy(0.4f))
                    )
                }
            }
        }

        // Dark/Light mode toggle
        item {
            Text(tr("ការបង្ហាញ (DISPLAY)", "DISPLAY"), fontSize = 10.sp, color = DimColor, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlumSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, DeepBorder, RoundedCornerShape(12.dp))
                    .padding(12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (isDarkMode) "🌙" else "☀️", fontSize = 16.sp)
                    Text(tr("របៀបតាមយប់/ថ្ងៃ (Dark Mode)", "Dark / Light Mode"), fontSize = 11.sp, color = SandText)
                }
                Switch(
                    checked = isDarkMode,
                    onCheckedChange = {
                        onDarkModeToggle(it)
                        scope.launch { WidgetPrefs.refresh(context) }
                    },
                    colors = SwitchDefaults.colors(checkedThumbColor = TraditionalGold, checkedTrackColor = TraditionalGold.copy(0.4f))
                )
            }
        }

        // Widget settings
        item {
            Text(tr("ផ្ទាំង Widget (WIDGET)", "WIDGET"), fontSize = 10.sp, color = DimColor, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlumSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, DeepBorder, RoundedCornerShape(12.dp))
            ) {
                // Widget language
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("ភាសា Widget (Language)", "Widget Language"), fontSize = 11.sp, color = SandText, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingChip(tr("តាមកម្មវិធី", "Follow"), widgetLang == WidgetPrefs.FOLLOW) {
                            widgetLang = WidgetPrefs.FOLLOW; WidgetPrefs.setLang(context, widgetLang); scope.launch { WidgetPrefs.refresh(context) }
                        }
                        SettingChip("ខ្មែរ", widgetLang == "km") {
                            widgetLang = "km"; WidgetPrefs.setLang(context, "km"); scope.launch { WidgetPrefs.refresh(context) }
                        }
                        SettingChip("EN", widgetLang == "en") {
                            widgetLang = "en"; WidgetPrefs.setLang(context, "en"); scope.launch { WidgetPrefs.refresh(context) }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                // Widget theme
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("ស្បែក Widget (Theme)", "Widget Theme"), fontSize = 11.sp, color = SandText, modifier = Modifier.weight(1f))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SettingChip(tr("តាមកម្មវិធី", "Follow"), widgetTheme == WidgetPrefs.FOLLOW) {
                            widgetTheme = WidgetPrefs.FOLLOW; WidgetPrefs.setTheme(context, widgetTheme); scope.launch { WidgetPrefs.refresh(context) }
                        }
                        SettingChip("🌙", widgetTheme == "dark") {
                            widgetTheme = "dark"; WidgetPrefs.setTheme(context, "dark"); scope.launch { WidgetPrefs.refresh(context) }
                        }
                        SettingChip("☀️", widgetTheme == "light") {
                            widgetTheme = "light"; WidgetPrefs.setTheme(context, "light"); scope.launch { WidgetPrefs.refresh(context) }
                        }
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                // Refresh now
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(tr("ផ្ទុក Widget ឡើងវិញ", "Refresh widget"), fontSize = 11.sp, color = SandText, modifier = Modifier.weight(1f))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(SkyBlue.copy(0.15f))
                            .border(1.dp, SkyBlue.copy(0.4f), RoundedCornerShape(20.dp))
                            .clickable {
                                scope.launch {
                                    WidgetPrefs.refresh(context)
                                    Toast.makeText(
                                        context,
                                        tr(lang, "បានផ្ទុក Widget ឡើងវិញ", "Widget refreshed"),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(tr("↻ ផ្ទុកឡើងវិញ", "↻ Refresh"), fontSize = 10.sp, color = SkyBlue, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Privacy, data and support
        item {
            Text(tr("ឯកជនភាព និងទិន្នន័យ (PRIVACY & DATA)", "PRIVACY & DATA"), fontSize = 10.sp, color = DimColor, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PlumSurface, RoundedCornerShape(12.dp))
                    .border(1.dp, DeepBorder, RoundedCornerShape(12.dp))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(tr("ការអនុញ្ញាត", "Permissions"), fontSize = 11.sp, color = SandText, fontWeight = FontWeight.Bold)
                    Text(
                        tr(
                            "ការជូនដំណឹង និងម៉ោងរោទ៍ពិតប្រាកដ ប្រើសម្រាប់ការរំលឹក និងថ្ងៃសីល។ អ៊ីនធឺណិតប្រើសម្រាប់ទាញយកថ្ងៃឈប់សម្រាក និងសមកាលកម្ម (ពេលចូលគណនី)។ ការស្កេនរូបភាពកាលវិភាគ ដំណើរការលើទូរសព្ទផ្ទាល់។",
                            "Notifications and exact alarms are used for reminders and Sila days. Internet is used to download holidays and, when signed in, to sync. Schedule photo scanning runs on the phone itself."
                        ),
                        fontSize = 10.sp,
                        color = GoldSubText,
                        lineHeight = 14.sp
                    )
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                SettingsLinkRow(
                    icon = "🔒",
                    label = tr("គោលការណ៍ឯកជនភាព", "Privacy policy"),
                    testTag = "privacy_policy_link"
                ) {
                    if (!context.openUrl(AppLinks.PRIVACY_POLICY_URL)) {
                        Toast.makeText(context, AppLinks.PRIVACY_POLICY_URL, Toast.LENGTH_LONG).show()
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                SettingsLinkRow(
                    icon = "✉️",
                    label = tr("ទាក់ទងផ្នែកជំនួយ", "Contact support"),
                    testTag = "contact_support_link"
                ) {
                    val body = "\n\nApp version: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                        "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
                    if (!context.composeSupportEmail("Khmer Calendar feedback", body)) {
                        Toast.makeText(context, AppLinks.SUPPORT_EMAIL, Toast.LENGTH_LONG).show()
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(DeepBorder))
                Box(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
                    OutlinedButton(
                        onClick = { showClearDataDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("clear_local_data"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonHoliday),
                        border = BorderStroke(1.dp, CrimsonHoliday.copy(0.55f)),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(tr("លុបទិន្នន័យលើទូរសព្ទនេះ", "Delete data on this phone"), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // App version
        item {
            Text(
                tr("ប្រតិទិនខ្មែរ · កំណែ ${BuildConfig.VERSION_NAME}", "Khmer Calendar · version ${BuildConfig.VERSION_NAME}"),
                fontSize = 10.sp,
                color = DimColor,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 12.dp)
            )
        }
    }
}

/** A tappable settings row that opens a page or another app. */
@Composable
private fun SettingsLinkRow(icon: String, label: String, testTag: String, onClick: () -> Unit) {
    val colors = LocalAppColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, fontSize = 16.sp)
            Text(label, fontSize = 11.sp, color = colors.text)
        }
        Text("›", fontSize = 20.sp, color = TraditionalGold, fontWeight = FontWeight.Bold)
    }
}

/** A small pill toggle used by the Widget settings rows. */
@Composable
private fun SettingChip(label: String, active: Boolean, onClick: () -> Unit) {
    val (NightBlack, _, _, PlumCard, DeepBorder, _, SandText, _, _) = LocalAppColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(20.dp))
            .background(if (active) TraditionalGold else PlumCard)
            .border(1.dp, if (active) TraditionalGold else DeepBorder, RoundedCornerShape(20.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 5.dp)
    ) {
        Text(
            label,
            fontSize = 10.sp,
            color = if (active) OnAccent else SandText,
            fontWeight = FontWeight.Bold
        )
    }
}
