package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import android.content.Intent
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAddAlt1
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.AddMeSettings
import com.example.data.BlockedUser
import com.example.data.CallRelayConfig
import com.example.data.DeviceSession
import com.example.data.FeedPost
import com.example.data.ImagePreset
import com.example.data.ImageUtils
import com.example.data.PrivacyCheckupSettings
import com.example.data.PrivacyVisibilityResolver
import com.example.data.PrivateUser
import com.example.data.PublicProfile
import com.example.data.PulseGramRepository.PushTokenSyncReport
import com.example.notifications.PulseNotificationHelper
import com.example.notifications.PushRelayConfig
import com.example.notifications.RelayPingResult
import com.example.ui.components.GhostIcon
import com.example.ui.components.ProfileShareQrSheet
import com.example.ui.components.PulseAvatar
import com.example.ui.components.PulseMediaImage
import com.example.ui.theme.PulseEmerald
import com.example.ui.theme.PulseViolet
import kotlinx.coroutines.launch

private enum class FollowListMode {
    FOLLOWERS, FOLLOWING
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileTabScreen(
    privateUser: PrivateUser?,
    myProfile: PublicProfile?,
    posts: List<FeedPost>,
    savedPosts: List<FeedPost> = emptyList(),
    savedPostIds: Set<String>,
    savedPostTags: Map<String, List<String>> = emptyMap(),
    onOpenPost: (FeedPost) -> Unit = {},
    onRemoveBookmark: (FeedPost) -> Unit = {},
    onUpdateSavedPostTags: (postId: String, tags: List<String>) -> Unit = { _, _ -> },
    followersProfiles: List<PublicProfile>,
    followingProfiles: List<PublicProfile>,
    followingIds: Set<String>,
    followerIds: Set<String> = emptySet(),
    blockedUsers: List<BlockedUser> = emptyList(),
    callRelayConfig: CallRelayConfig = CallRelayConfig(),
    currentUserId: String,
    isDarkTheme: Boolean,
    ghostModeEnabled: Boolean,
    biometricLockEnabled: Boolean,
    interactionSoundsEnabled: Boolean = true,
    hapticFeedbackEnabled: Boolean = true,
    lastPushRelayStatus: String = "",
    onRefreshAndVerifyFcmToken: suspend (String) -> PushTokenSyncReport = {
        PushTokenSyncReport(localToken = it)
    },
    onPingPushRelay: suspend (String) -> RelayPingResult = {
        RelayPingResult(success = false, errorMessage = "Diagnostics unavailable")
    },
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleGhostMode: (Boolean) -> Unit,
    privacySettings: PrivacyCheckupSettings = PrivacyCheckupSettings(),
    onUpdatePrivacySettings: (PrivacyCheckupSettings) -> Unit = {},
    devices: List<DeviceSession> = emptyList(),
    currentDeviceId: String = "",
    addMeSettings: AddMeSettings = AddMeSettings(),
    onRemoveDevice: (String) -> Unit = {},
    onUpdateAddMeSettings: (AddMeSettings) -> Unit = {},
    onOpenProfileByLink: (String, Boolean) -> Unit = { _, _ -> },
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleInteractionSounds: (Boolean) -> Unit = {},
    onToggleHapticFeedback: (Boolean) -> Unit = {},
    onRequestNotificationPermission: () -> Unit,
    onSaveCallRelayConfig: (CallRelayConfig) -> Unit = {},
    onUnblockUser: (String) -> Unit = {},
    onCheckUsernameAvailable: (String, (Boolean) -> Unit) -> Unit = { _, cb -> cb(true) },
    onShowMessage: (String) -> Unit,
    onToggleFollow: (PublicProfile) -> Unit,
    onMessageUser: (PublicProfile) -> Unit,
    onOpenUserProfile: (PublicProfile) -> Unit = {},
    onUpdateProfile: (
        displayName: String,
        username: String,
        bio: String,
        about: String,
        avatarBase64: String?,
        bannerBase64: String?,
        onDone: () -> Unit
    ) -> Unit,
    onDeleteAccount: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedGridTab by remember { mutableIntStateOf(0) }
    var showEditSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var showSettingsScreen by remember { mutableStateOf(false) }
    var showPrivacyCheckupScreen by remember { mutableStateOf(false) }
    var showFullSavedSheet by remember { mutableStateOf(false) }
    var showShareQrSheet by remember { mutableStateOf(false) }
    var shareQrInitialTab by remember { mutableIntStateOf(0) }
    var activeFollowSheetMode by remember { mutableStateOf<FollowListMode?>(null) }

    val displayName = myProfile?.displayName?.ifBlank { privateUser?.displayName }
        ?: privateUser?.displayName ?: "Pulse User"
    val username = myProfile?.username?.ifBlank { privateUser?.username }
        ?: privateUser?.username ?: "pulse_user"
    val bio = myProfile?.bio ?: privateUser?.bio ?: ""
    val about = myProfile?.about ?: privateUser?.about ?: "Available on PulseGram"
    val avatarBase64 = myProfile?.avatarBase64 ?: privateUser?.avatarBase64 ?: ""
    val bannerBase64 = myProfile?.bannerBase64?.ifBlank { privateUser?.bannerBase64 }
        ?: privateUser?.bannerBase64 ?: ""

    val myPosts = remember(posts, currentUserId) { posts.filter { it.authorId == currentUserId } }
    val resolvedSavedPosts = remember(savedPosts, posts, savedPostIds) {
        if (savedPosts.isNotEmpty()) savedPosts
        else posts.filter { it.id in savedPostIds }
    }
    val activeList = if (selectedGridTab == 0) myPosts else resolvedSavedPosts
    val rows = remember(activeList) { activeList.chunked(3) }

    val bannerQuickPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = ImageUtils.compressUriToBase64(context, uri, ImagePreset.BANNER)
                if (compressed != null) {
                    onUpdateProfile(displayName, username, bio, about, null, compressed) {}
                } else {
                    onShowMessage("Could not process cover image")
                }
            }
        }
    }

    val avatarQuickPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val compressed = ImageUtils.compressUriToBase64(context, uri, ImagePreset.AVATAR)
                if (compressed != null) {
                    onUpdateProfile(displayName, username, bio, about, compressed, null) {}
                } else {
                    onShowMessage("Could not process profile photo")
                }
            }
        }
    }

    if (showPrivacyCheckupScreen) {
        PrivacyCheckupScreen(
            settings = privacySettings,
            ghostModeEnabled = ghostModeEnabled,
            blockedUsersCount = blockedUsers.size,
            onBack = { showPrivacyCheckupScreen = false },
            onUpdateSettings = onUpdatePrivacySettings,
            onToggleGhostMode = onToggleGhostMode
        )
        return
    }

    if (showSettingsScreen) {
        ProfileSettingsScreen(
            isDarkTheme = isDarkTheme,
            ghostModeEnabled = ghostModeEnabled,
            privacySettings = privacySettings,
            biometricLockEnabled = biometricLockEnabled,
            interactionSoundsEnabled = interactionSoundsEnabled,
            hapticFeedbackEnabled = hapticFeedbackEnabled,
            fcmToken = privateUser?.fcmToken ?: "",
            lastPushRelayStatus = lastPushRelayStatus,
            onRefreshAndVerifyFcmToken = onRefreshAndVerifyFcmToken,
            onPingPushRelay = onPingPushRelay,
            blockedUsers = blockedUsers,
            callRelayConfig = callRelayConfig,
            onBack = { showSettingsScreen = false },
            onToggleDarkTheme = onToggleDarkTheme,
            onToggleGhostMode = onToggleGhostMode,
            onUpdatePrivacySettings = onUpdatePrivacySettings,
            devices = devices,
            currentDeviceId = currentDeviceId,
            addMeSettings = addMeSettings,
            profileDisplayName = displayName,
            profileUsername = username,
            onRemoveDevice = onRemoveDevice,
            onUpdateAddMeSettings = onUpdateAddMeSettings,
            onOpenProfileByLink = onOpenProfileByLink,
            onToggleBiometricLock = onToggleBiometricLock,
            onToggleInteractionSounds = onToggleInteractionSounds,
            onToggleHapticFeedback = onToggleHapticFeedback,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onSaveCallRelayConfig = onSaveCallRelayConfig,
            onUnblockUser = onUnblockUser,
            onDeleteAccount = {
                showSettingsScreen = false
                onDeleteAccount()
            },
            onShowMessage = onShowMessage,
            onSignOut = {
                showSettingsScreen = false
                onSignOut()
            }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "@$username",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Box {
                        IconButton(
                            onClick = { showOverflowMenu = true },
                            modifier = Modifier.testTag("profile_more_menu_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.MoreVert,
                                contentDescription = "Profile menu and settings"
                            )
                        }
                        DropdownMenu(
                            expanded = showOverflowMenu,
                            onDismissRequest = { showOverflowMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Settings") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Settings, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showSettingsScreen = true
                                },
                                modifier = Modifier.testTag("menu_open_settings")
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.privacy_checkup_title)) },
                                leadingIcon = {
                                    Icon(Icons.Filled.Shield, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showPrivacyCheckupScreen = true
                                },
                                modifier = Modifier.testTag("menu_open_privacy_checkup")
                            )
                            DropdownMenuItem(
                                text = { Text("Edit Profile") },
                                leadingIcon = {
                                    Icon(Icons.Filled.Edit, contentDescription = null)
                                },
                                onClick = {
                                    showOverflowMenu = false
                                    showEditSheet = true
                                }
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item(key = "profile_header") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // Cover / Banner Image + Avatar overlap
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .clickable {
                                    bannerQuickPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("profile_banner_box")
                        ) {
                            if (bannerBase64.isNotBlank()) {
                                PulseMediaImage(
                                    imageBase64 = bannerBase64,
                                    contentDescription = "Profile cover banner",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    PulseEmerald.copy(alpha = 0.5f),
                                                    PulseViolet.copy(alpha = 0.55f),
                                                    MaterialTheme.colorScheme.surfaceContainer
                                                )
                                            )
                                        )
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = Color.Black.copy(alpha = 0.52f),
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.PhotoLibrary,
                                        contentDescription = "Upload cover banner",
                                        tint = Color.White,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (bannerBase64.isBlank()) "Add cover" else "Edit cover",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // Profile Avatar overlapping banner bottom
                        Box(
                            modifier = Modifier
                                .padding(start = 16.dp)
                                .align(Alignment.BottomStart)
                                .offset(y = 40.dp)
                                .clickable {
                                    avatarQuickPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                }
                                .testTag("profile_avatar_upload_trigger"),
                            contentAlignment = Alignment.BottomEnd
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(92.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.background)
                                    .padding(4.dp)
                            ) {
                                PulseAvatar(
                                    name = displayName,
                                    colorSeed = currentUserId,
                                    avatarBase64 = avatarBase64,
                                    size = 84.dp,
                                    online = !ghostModeEnabled
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .size(26.dp)
                                    .border(2.dp, MaterialTheme.colorScheme.background, CircleShape)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CameraAlt,
                                    contentDescription = "Upload profile picture",
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(5.dp)
                                )
                            }
                        }
                    }

                    // Stats row aligned right of avatar overlap
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 116.dp, end = 16.dp, top = 8.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        StatBlock(
                            value = myPosts.size.toString(),
                            label = "Posts",
                            onClick = { selectedGridTab = 0 },
                            tag = "profile_posts_stat"
                        )
                        StatBlock(
                            value = maxOf(followersProfiles.size, followerIds.size).toString(),
                            label = "Followers",
                            onClick = { activeFollowSheetMode = FollowListMode.FOLLOWERS },
                            tag = "profile_followers_stat"
                        )
                        StatBlock(
                            value = maxOf(followingProfiles.size, followingIds.size).toString(),
                            label = "Following",
                            onClick = { activeFollowSheetMode = FollowListMode.FOLLOWING },
                            tag = "profile_following_stat"
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Text(
                            text = displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontWeight = FontWeight.Bold
                        )
                        if (!privateUser?.email.isNullOrBlank()) {
                            Text(
                                text = privateUser?.email ?: "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (bio.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = bio,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        if (about.isNotBlank()) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
                            ) {
                                Text(
                                    text = "About: $about",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { showEditSheet = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("edit_profile_button")
                            ) {
                                Icon(Icons.Filled.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    "Edit Profile & Cover",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            OutlinedButton(
                                onClick = {
                                    shareQrInitialTab = 0
                                    showShareQrSheet = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("profile_share_button")
                            ) {
                                Icon(Icons.Filled.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(stringResource(R.string.profile_share_button), fontWeight = FontWeight.SemiBold)
                            }
                            Surface(
                                onClick = {
                                    shareQrInitialTab = 0
                                    showShareQrSheet = true
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("profile_qr_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Filled.QrCode2,
                                        contentDescription = stringResource(R.string.profile_qr_button_desc),
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                        if (showShareQrSheet) {
                            ProfileShareQrSheet(
                                displayName = displayName,
                                username = username,
                                allowAddByQr = addMeSettings.allowByQr,
                                initialTab = shareQrInitialTab,
                                onDismiss = { showShareQrSheet = false },
                                onOpenProfileByLink = onOpenProfileByLink
                            )
                        }
                    }
                }
            }

            item(key = "profile_tabs") {
                TabRow(
                    selectedTabIndex = selectedGridTab,
                    containerColor = MaterialTheme.colorScheme.background
                ) {
                    Tab(
                        selected = selectedGridTab == 0,
                        onClick = { selectedGridTab = 0 },
                        text = { Text("Posts (${myPosts.size})") },
                        icon = { Icon(Icons.Filled.GridOn, contentDescription = null) },
                        modifier = Modifier.testTag("profile_tab_posts")
                    )
                    Tab(
                        selected = selectedGridTab == 1,
                        onClick = { selectedGridTab = 1 },
                        text = { Text("Private (${resolvedSavedPosts.size})") },
                        icon = { Icon(Icons.Filled.Lock, contentDescription = null) },
                        modifier = Modifier.testTag("profile_tab_private_collection")
                    )
                }
            }

            if (selectedGridTab == 1) {
                item(key = "profile_private_collection_banner") {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("profile_private_collection_banner")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Lock,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "Private — visible only to you",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (resolvedSavedPosts.isNotEmpty()) {
                                TextButton(
                                    onClick = { showFullSavedSheet = true },
                                    modifier = Modifier.testTag("profile_open_saved_tags_button")
                                ) {
                                    Text("Filter & Tags")
                                }
                            }
                        }
                    }
                }
            }

            if (rows.isEmpty()) {
                item(key = "empty_grid") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(36.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (selectedGridTab == 0) "No posts yet" else "No saved posts",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (selectedGridTab == 0) "Share your first photo in the Feed tab!"
                            else "Tap the bookmark icon on any post to save it here.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                items(rows.size) { idx ->
                    val rowItems = rows[idx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 2.dp, vertical = 1.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        rowItems.forEach { post ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .aspectRatio(1f)
                                    .clickable { onOpenPost(post) }
                                    .testTag("profile_post_${post.id}")
                            ) {
                                PulseMediaImage(
                                    imageBase64 = post.imageBase64,
                                    contentDescription = post.caption.ifBlank { "Open post" },
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.matchParentSize()
                                )
                                if (selectedGridTab == 1) {
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .background(Color.Black.copy(alpha = 0.55f), CircleShape)
                                            .padding(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Bookmark,
                                            contentDescription = "Bookmarked",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }
                            }
                        }
                        repeat(3 - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showEditSheet) {
        EditProfileSheet(
            displayNameInitial = displayName,
            usernameInitial = username,
            bioInitial = bio,
            aboutInitial = about,
            avatarInitial = avatarBase64,
            bannerInitial = bannerBase64,
            onCheckUsernameAvailable = onCheckUsernameAvailable,
            onDismiss = { showEditSheet = false },
            onSave = { name, handle, b, ab, avatarB64, bannerB64 ->
                onUpdateProfile(name, handle, b, ab, avatarB64, bannerB64) {
                    showEditSheet = false
                }
            }
        )
    }

    activeFollowSheetMode?.let { mode ->
        val list = if (mode == FollowListMode.FOLLOWERS) followersProfiles else followingProfiles
        FollowListBottomSheet(
            mode = mode,
            profiles = list,
            followingIds = followingIds,
            followerIds = followerIds,
            onDismiss = { activeFollowSheetMode = null },
            onOpenUserProfile = { user ->
                activeFollowSheetMode = null
                onOpenUserProfile(user)
            },
            onToggleFollow = onToggleFollow,
            onMessageUser = { user ->
                activeFollowSheetMode = null
                onMessageUser(user)
            }
        )
    }

    if (showFullSavedSheet) {
        SavedPostsCollectionSheet(
            savedPosts = resolvedSavedPosts,
            savedPostTags = savedPostTags,
            onDismiss = { showFullSavedSheet = false },
            onOpenPost = { post ->
                showFullSavedSheet = false
                onOpenPost(post)
            },
            onRemoveBookmark = onRemoveBookmark,
            onUpdatePostTags = onUpdateSavedPostTags
        )
    }
}

@Composable
private fun StatBlock(
    value: String,
    label: String,
    onClick: () -> Unit,
    tag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag(tag)
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileSettingsScreen(
    isDarkTheme: Boolean,
    ghostModeEnabled: Boolean,
    privacySettings: PrivacyCheckupSettings = PrivacyCheckupSettings(),
    biometricLockEnabled: Boolean,
    interactionSoundsEnabled: Boolean,
    hapticFeedbackEnabled: Boolean,
    fcmToken: String,
    lastPushRelayStatus: String,
    onRefreshAndVerifyFcmToken: suspend (String) -> PushTokenSyncReport,
    onPingPushRelay: suspend (String) -> RelayPingResult,
    blockedUsers: List<BlockedUser>,
    callRelayConfig: CallRelayConfig,
    onBack: () -> Unit,
    onToggleDarkTheme: (Boolean) -> Unit,
    onToggleGhostMode: (Boolean) -> Unit,
    onUpdatePrivacySettings: (PrivacyCheckupSettings) -> Unit = {},
    devices: List<DeviceSession> = emptyList(),
    currentDeviceId: String = "",
    addMeSettings: AddMeSettings = AddMeSettings(),
    profileDisplayName: String = "",
    profileUsername: String = "",
    onRemoveDevice: (String) -> Unit = {},
    onUpdateAddMeSettings: (AddMeSettings) -> Unit = {},
    onOpenProfileByLink: (String, Boolean) -> Unit = { _, _ -> },
    onToggleBiometricLock: (Boolean) -> Unit,
    onToggleInteractionSounds: (Boolean) -> Unit,
    onToggleHapticFeedback: (Boolean) -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onSaveCallRelayConfig: (CallRelayConfig) -> Unit,
    onUnblockUser: (String) -> Unit,
    onDeleteAccount: () -> Unit,
    onShowMessage: (String) -> Unit,
    onSignOut: () -> Unit
) {
    BackHandler { onBack() }
    val context = LocalContext.current
    var showBlockedSheet by remember { mutableStateOf(false) }
    var showTurnDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showNotificationSoundsScreen by remember { mutableStateOf(false) }
    var showPrivacyCheckupScreen by remember { mutableStateOf(false) }
    var showManageDevicesScreen by remember { mutableStateOf(false) }
    var showAddMethodsScreen by remember { mutableStateOf(false) }
    var showMyQrSheet by remember { mutableStateOf(false) }
    val hasNotificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    } else {
        true
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    var fullScreenPopupAllowed by remember {
        mutableStateOf(PulseNotificationHelper.canUseFullScreenCallPopup(context))
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                fullScreenPopupAllowed = PulseNotificationHelper.canUseFullScreenCallPopup(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (showPrivacyCheckupScreen) {
        PrivacyCheckupScreen(
            settings = privacySettings,
            ghostModeEnabled = ghostModeEnabled,
            blockedUsersCount = blockedUsers.size,
            onBack = { showPrivacyCheckupScreen = false },
            onUpdateSettings = onUpdatePrivacySettings,
            onToggleGhostMode = onToggleGhostMode
        )
        return
    }

    if (showManageDevicesScreen) {
        ManageDevicesScreen(
            devices = devices,
            currentDeviceId = currentDeviceId,
            onBack = { showManageDevicesScreen = false },
            onRemoveDevice = onRemoveDevice
        )
        return
    }

    if (showAddMethodsScreen) {
        AddMethodsSettingsScreen(
            settings = addMeSettings,
            onBack = { showAddMethodsScreen = false },
            onUpdateSettings = onUpdateAddMeSettings,
            onOpenMyQrCode = { showMyQrSheet = true }
        )
        if (showMyQrSheet) {
            ProfileShareQrSheet(
                displayName = profileDisplayName,
                username = profileUsername,
                allowAddByQr = addMeSettings.allowByQr,
                initialTab = 0,
                onDismiss = { showMyQrSheet = false },
                onOpenProfileByLink = { raw, viaQr ->
                    showAddMethodsScreen = false
                    onBack()
                    onOpenProfileByLink(raw, viaQr)
                }
            )
        }
        return
    }

    if (showNotificationSoundsScreen) {
        NotificationSoundsScreen(
            onNavigateBack = { showNotificationSoundsScreen = false }
        )
        return
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("settings_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to profile")
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = "Privacy & Security",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showManageDevicesScreen = true }
                            .padding(vertical = 10.dp)
                            .testTag("open_manage_devices_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Devices,
                            contentDescription = stringResource(R.string.settings_manage_devices_title),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_manage_devices_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_manage_devices_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (devices.isNotEmpty()) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = devices.size.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showBlockedSheet = true }
                            .padding(vertical = 10.dp)
                            .testTag("open_block_list_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Block,
                            contentDescription = stringResource(R.string.settings_block_list_title),
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_block_list_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_block_list_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = stringResource(R.string.settings_block_list_count, blockedUsers.size),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showPrivacyCheckupScreen = true }
                            .padding(vertical = 10.dp)
                            .testTag("open_privacy_checkup_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = stringResource(R.string.settings_privacy_title),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_privacy_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.privacy_checkup_settings_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = privacySettings.levelLabel,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAddMethodsScreen = true }
                            .padding(vertical = 10.dp)
                            .testTag("open_add_methods_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PersonAddAlt1,
                            contentDescription = stringResource(R.string.settings_add_methods_title),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.settings_add_methods_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(R.string.settings_add_methods_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "${addMeSettings.enabledCount}/3",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GhostIcon(
                            tint = if (ghostModeEnabled) PulseViolet else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp),
                            contentDescription = "Ghost Mode"
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Ghost Mode",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Hide typing, delivered/seen double ticks, online status & mutual status views",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = ghostModeEnabled,
                            onCheckedChange = onToggleGhostMode,
                            modifier = Modifier.testTag("ghost_mode_settings_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Fingerprint,
                            contentDescription = "Biometric App Lock",
                            tint = if (biometricLockEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Biometric App Lock",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Require fingerprint, face, or device PIN on launch & resume",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = biometricLockEnabled,
                            onCheckedChange = { enable ->
                                if (!enable) {
                                    onToggleBiometricLock(false)
                                } else {
                                    val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                        BiometricManager.Authenticators.BIOMETRIC_WEAK or
                                        BiometricManager.Authenticators.DEVICE_CREDENTIAL
                                    val status = BiometricManager.from(context).canAuthenticate(authenticators)
                                    if (status == BiometricManager.BIOMETRIC_SUCCESS) {
                                        onToggleBiometricLock(true)
                                    } else {
                                        onShowMessage("Set up a fingerprint, face unlock, or screen lock in Android Settings first.")
                                    }
                                }
                            },
                            modifier = Modifier.testTag("biometric_lock_switch")
                        )
                    }
                }
            }

            Text(
                text = "Appearance & Notifications",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isDarkTheme) Icons.Filled.DarkMode else Icons.Filled.LightMode,
                            contentDescription = "Theme",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Dark Mode",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Sleek dark theme inspired by WhatsApp & Instagram",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isDarkTheme,
                            onCheckedChange = onToggleDarkTheme,
                            modifier = Modifier.testTag("theme_toggle_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VolumeUp,
                            contentDescription = "Interaction Sound Effects",
                            tint = if (interactionSoundsEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Interaction Sound Effects",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Subtle audio cues for likes, sent messages & posted stories",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = interactionSoundsEnabled,
                            onCheckedChange = onToggleInteractionSounds,
                            modifier = Modifier.testTag("interaction_sounds_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Vibration,
                            contentDescription = "Haptic Feedback",
                            tint = if (hapticFeedbackEnabled) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Haptic Feedback",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Gentle tactile pulses when liking, messaging & sharing",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Switch(
                            checked = hapticFeedbackEnabled,
                            onCheckedChange = onToggleHapticFeedback,
                            modifier = Modifier.testTag("haptic_feedback_switch")
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Notifications,
                            contentDescription = "Notifications",
                            tint = if (hasNotificationPermission) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Message Alerts & FCM",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = buildString {
                                    append(if (hasNotificationPermission) "Permission granted" else "Notification permission needed")
                                    append(" • ")
                                    append(if (fcmToken.isNotBlank()) "FCM token synced" else "Syncing FCM token...")
                                    append("\n")
                                    append(
                                        if (PushRelayConfig.PUSH_RELAY_URL.trim().startsWith("https://", ignoreCase = true)) {
                                            "Push relay configured • Tap-to-open alerts ready."
                                        } else {
                                            "Messages channel ready • Set PUSH_RELAY_URL in PushRelayConfig for closed-app pushes via Cloudflare Worker or OneSignal."
                                        }
                                    )
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!hasNotificationPermission) {
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = onRequestNotificationPermission,
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Enable")
                            }
                        } else {
                            Spacer(modifier = Modifier.width(8.dp))
                            OutlinedButton(
                                onClick = {
                                    PulseNotificationHelper.showSystemNotification(
                                        context = context,
                                        title = "PulseGram",
                                        body = "Local message alerts are working cleanly.",
                                        notificationId = 9001
                                    )
                                    onShowMessage("Test notification sent")
                                },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Test")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    PushDiagnosticsPanel(
                        hasNotificationPermission = hasNotificationPermission,
                        cachedFcmToken = fcmToken,
                        lastPushRelayStatus = lastPushRelayStatus,
                        onRefreshAndVerifyToken = onRefreshAndVerifyFcmToken,
                        onPingRelay = onPingPushRelay,
                        onShowMessage = onShowMessage
                    )
                    Spacer(modifier = Modifier.height(6.dp))

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showNotificationSoundsScreen = true }
                            .padding(vertical = 10.dp)
                            .testTag("open_notification_sounds_row"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.VolumeUp,
                            contentDescription = "Notification sounds",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Notification Sounds & Channels",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Preview & customize separate tones for messages, social alerts, voice & video calls",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Call,
                            contentDescription = stringResource(R.string.call_popup_settings_title),
                            tint = if (fullScreenPopupAllowed) PulseEmerald
                            else MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.call_popup_settings_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = stringResource(
                                    if (fullScreenPopupAllowed) R.string.call_popup_settings_allowed
                                    else R.string.call_popup_settings_restricted
                                ),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        PulseNotificationHelper.createFullScreenIntentSettingsIntent(context)
                                    )
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("call_fullscreen_popup_settings_button")
                        ) {
                            Text(if (fullScreenPopupAllowed) "Manage" else "Allow")
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showTurnDialog = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Router,
                            contentDescription = "Call relay",
                            tint = if (callRelayConfig.isConfigured) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Call Relay (TURN)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (callRelayConfig.isConfigured) "Custom TURN relay configured locally"
                                else "Google STUN + OpenRelay TURN fallback active (tap for custom TURN)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showBlockedSheet = true }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Block,
                            contentDescription = "Blocked users",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Blocked Users (${blockedUsers.size})",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Manage accounts hidden from your feed & Explore",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            OutlinedButton(
                onClick = onSignOut,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("sign_out_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Logout,
                    contentDescription = "Sign out",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Sign Out",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Bold
                )
            }

            TextButton(
                onClick = { showDeleteDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("delete_account_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Delete Account Data",
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.85f)
                )
            }
        }
    }

    if (showTurnDialog) {
        var turnUrl by remember(callRelayConfig) { mutableStateOf(callRelayConfig.turnUrl) }
        var turnUser by remember(callRelayConfig) { mutableStateOf(callRelayConfig.turnUsername) }
        var turnPass by remember(callRelayConfig) { mutableStateOf(callRelayConfig.turnCredential) }
        AlertDialog(
            onDismissRequest = { showTurnDialog = false },
            title = { Text("Optional TURN Call Relay") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Stored only on this device. Leave blank to stay on default public Google STUN servers.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = turnUrl,
                        onValueChange = { turnUrl = it },
                        label = { Text("TURN URL (turn:host:port)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnUser,
                        onValueChange = { turnUser = it },
                        label = { Text("Username") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = turnPass,
                        onValueChange = { turnPass = it },
                        label = { Text("Credential / Password") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onSaveCallRelayConfig(CallRelayConfig(turnUrl, turnUser, turnPass))
                    showTurnDialog = false
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTurnDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showBlockedSheet) {
        ModalBottomSheet(
            onDismissRequest = { showBlockedSheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "Blocked Users (${blockedUsers.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                if (blockedUsers.isEmpty()) {
                    Text(
                        text = "No blocked accounts.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(blockedUsers, key = { it.blockedUid }) { blocked ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                PulseAvatar(
                                    name = blocked.displayName.ifBlank { "User" },
                                    colorSeed = blocked.blockedUid,
                                    size = 40.dp
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = blocked.displayName.ifBlank { "User" },
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    if (blocked.username.isNotBlank()) {
                                        Text(
                                            text = "@${blocked.username}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                OutlinedButton(
                                    onClick = { onUnblockUser(blocked.blockedUid) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Unblock")
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete account data?") },
            text = {
                Text("This removes your PulseGram profile, public card, and @username reservation, then signs you out.")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        showDeleteDialog = false
                        onDeleteAccount()
                    }
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FollowListBottomSheet(
    mode: FollowListMode,
    profiles: List<PublicProfile>,
    followingIds: Set<String>,
    followerIds: Set<String> = emptySet(),
    onDismiss: () -> Unit,
    onOpenUserProfile: (PublicProfile) -> Unit = {},
    onToggleFollow: (PublicProfile) -> Unit,
    onMessageUser: (PublicProfile) -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            Text(
                text = if (mode == FollowListMode.FOLLOWERS) "Followers (${profiles.size})"
                else "Following (${profiles.size})",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))

            if (profiles.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp, horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Filled.People,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(40.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = if (mode == FollowListMode.FOLLOWERS) "No followers yet"
                        else "Not following anyone yet",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Search a friend's exact @username in Explore to connect.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp),
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(profiles, key = { it.userId }) { user ->
                        val isFollowing = user.userId in followingIds
                        val followsYou = user.userId in followerIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onOpenUserProfile(user) }
                                .padding(vertical = 6.dp, horizontal = 4.dp)
                                .testTag("follow_list_row_${user.userId}"),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PulseAvatar(
                                name = user.displayName,
                                colorSeed = user.userId,
                                avatarBase64 = PrivacyVisibilityResolver.visibleAvatarBase64(
                                    target = user,
                                    viewerUid = "",
                                    viewerFollowingIds = followingIds
                                ),
                                size = 44.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        append("@${user.username}")
                                        if (isFollowing && followsYou) append(" • Mutual")
                                        else if (followsYou) append(" • Follows you")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { onMessageUser(user) }) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Chat,
                                    contentDescription = "Message ${user.displayName}",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            if (isFollowing) {
                                OutlinedButton(
                                    onClick = { onToggleFollow(user) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Following")
                                }
                            } else {
                                Button(
                                    onClick = { onToggleFollow(user) },
                                    modifier = Modifier.height(48.dp)
                                ) {
                                    Text("Follow")
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditProfileSheet(
    displayNameInitial: String,
    usernameInitial: String,
    bioInitial: String,
    aboutInitial: String,
    avatarInitial: String,
    bannerInitial: String,
    onCheckUsernameAvailable: (String, (Boolean) -> Unit) -> Unit,
    onDismiss: () -> Unit,
    onSave: (
        displayName: String,
        username: String,
        bio: String,
        about: String,
        avatarBase64: String?,
        bannerBase64: String?
    ) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf(displayNameInitial) }
    var username by remember { mutableStateOf(usernameInitial) }
    var bio by remember { mutableStateOf(bioInitial) }
    var about by remember { mutableStateOf(aboutInitial) }
    var newAvatarBase64 by remember { mutableStateOf<String?>(null) }
    var newBannerBase64 by remember { mutableStateOf<String?>(null) }
    var handleStatusText by remember { mutableStateOf<String?>(null) }
    var handleIsAvailable by remember { mutableStateOf<Boolean?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                newAvatarBase64 = ImageUtils.compressUriToBase64(context, uri, ImagePreset.AVATAR)
            }
        }
    }

    val bannerPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                newBannerBase64 = ImageUtils.compressUriToBase64(context, uri, ImagePreset.BANNER)
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Edit Profile",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Cover banner preview + picker
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(100.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        bannerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                    .testTag("edit_banner_picker"),
                contentAlignment = Alignment.Center
            ) {
                val previewBanner = newBannerBase64 ?: bannerInitial
                if (previewBanner.isNotBlank()) {
                    PulseMediaImage(
                        imageBase64 = previewBanner,
                        contentDescription = "Cover banner preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(PulseEmerald.copy(alpha = 0.45f), PulseViolet.copy(alpha = 0.5f))
                                )
                            )
                    )
                }
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.55f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.PhotoLibrary,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "Tap to upload cover banner",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier.clickable {
                    avatarPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                },
                contentAlignment = Alignment.BottomEnd
            ) {
                PulseAvatar(
                    name = displayName.ifBlank { "Pulse" },
                    avatarBase64 = newAvatarBase64 ?: avatarInitial,
                    size = 86.dp
                )
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.CameraAlt,
                        contentDescription = "Change profile photo",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(6.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Tap avatar or cover to compress & upload",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f))
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = displayName,
                onValueChange = { displayName = it },
                label = { Text("Display Name") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_display_name_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = username,
                onValueChange = {
                    username = it
                    handleStatusText = null
                    handleIsAvailable = null
                },
                label = { Text("@username") },
                singleLine = true,
                trailingIcon = {
                    TextButton(
                        onClick = {
                            val norm = ImageUtils.normalizeHandle(username)
                            if (norm.length < 2) {
                                handleIsAvailable = false
                                handleStatusText = "Use at least 2 letters, numbers, or _"
                            } else {
                                onCheckUsernameAvailable(norm) { ok ->
                                    handleIsAvailable = ok
                                    handleStatusText = if (ok) "@$norm is available" else "@$norm is already taken"
                                }
                            }
                        }
                    ) {
                        Text("Check")
                    }
                },
                supportingText = handleStatusText?.let { msg ->
                    {
                        Text(
                            text = msg,
                            color = if (handleIsAvailable == true) PulseEmerald else MaterialTheme.colorScheme.error
                        )
                    }
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("edit_username_input")
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = bio,
                onValueChange = { bio = it },
                label = { Text("Bio") },
                maxLines = 3,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = about,
                onValueChange = { about = it },
                label = { Text("About status") },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(18.dp))
            Button(
                onClick = {
                    onSave(displayName, username, bio, about, newAvatarBase64, newBannerBase64)
                },
                enabled = displayName.isNotBlank() && username.trim().removePrefix("@").length >= 2,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("save_profile_button")
            ) {
                Text("Save Changes", fontWeight = FontWeight.Bold)
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}
