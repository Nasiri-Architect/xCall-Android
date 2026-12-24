// app/src/main/java/com/example/ui/i18n/AppStrings.kt
package com.example.ui.i18n

import androidx.compose.runtime.staticCompositionLocalOf
import com.example.core.data.prefs.AccentColorOption
import com.example.core.data.prefs.AppLanguage
import com.example.core.data.prefs.AudioQualityPreset
import com.example.core.data.prefs.ThemeMode
import com.example.core.data.prefs.VideoQualityPreset

interface AppStrings {
    val appName: String
    // Navigation
    val navHome: String
    val navDialer: String
    val navVoicemail: String
    val navSettings: String
    // Onboarding (minimal & non-technical)
    val onboardingTagline: String
    val onboardingPrivacyNote: String
    val onboardingGetStarted: String
    val onboardingSettingUp: String
    val onboardingRestore: String
    val restoreDialogTitle: String
    val restoreDialogBody: String
    val chooseBackupFile: String
    val backupContentLabel: String
    val backupPasswordLabel: String
    val restoreAction: String
    val cancel: String
    val retry: String
    val save: String
    val close: String
    val copy: String
    val copiedToast: String
    val share: String
    // Home
    val myIdLabel: String
    val statusConnected: String
    val statusConnecting: String
    val statusReconnecting: (Int) -> String
    val statusDisconnected: String
    val pendingQueueNotice: (Int) -> String
    val tabContacts: (Int) -> String
    val tabRequests: (Int) -> String
    val tabCalls: String
    val refresh: String
    val addContact: String
    val emptyContactsTitle: String
    val emptyContactsSubtitle: String
    val emptyRequestsTitle: String
    val emptyRequestsSubtitle: String
    val incomingRequests: String
    val outgoingRequests: String
    val pendingLabel: String
    val blockedUsers: String
    val unblock: String
    val emptyCallsTitle: String
    val emptyCallsSubtitle: String
    val voiceMessageLabel: String
    val attachmentLabel: String
    val voiceCall: String
    val videoCall: String
    val message: String
    val moreOptions: String
    val renameLocal: String
    val blockUser: String
    val deleteContact: String
    val requestAddSubtitle: String
    val accept: String
    val reject: String
    val missedOffline: String
    val missed: String
    val rejected: String
    val busy: String
    val cancelled: String
    val callDuration: (String) -> String
    val callAgain: String
    val addContactTitle: String
    val addContactHint: String
    val sendRequest: String
    val renameTitle: String
    val renameHint: String
    val nicknameLabel: String
    val shareIdMessage: (String) -> String
    val shareIdChooser: String
    // Dialer
    val dialerTitle: String
    val dialerSubtitle: String
    val dialerHint: String
    val quickContacts: String
    val clear: String
    val callContactDesc: (String) -> String
    // Chat
    val back: String
    val messagePlaceholder: String
    val send: String
    val sendPhoto: String
    val sendFile: String
    val recordVoice: String
    val chatEmptyPrivacy: String
    val micPermissionTitle: String
    val micPermissionBody: String
    val allow: String
    val recordingLabel: (String) -> String
    val lockRecording: String
    val stopAndPreview: String
    val discardPreview: String
    val voicePreviewLabel: (String) -> String
    val download: String
    val pause: String
    val play: String
    val photoLabel: String
    val messageErrorFallback: String
    val voiceHoldToRecord: String
    val voiceSlideLeftCancel: String
    val voiceReleaseToCancel: String
    val voiceSlideUpLock: String
    val voiceHoldTooShort: String
    val sendVoice: String
    val musicFileLabel: String
    // Profile
    val profileSection: String
    val profileDescription: String
    val firstNameLabel: String
    val lastNameLabel: String
    val bioLabel: String
    val saveProfile: String
    val profileSavedMsg: String
    val profilePhotoLabel: String
    val changePhoto: String
    val removePhoto: String
    val avatarUpdatedMsg: String
    val avatarRemovedMsg: String
    val avatarFailedMsg: String
    val editProfile: String
    // Media, Edit & Zero-Trace Delete
    val editedLabel: String
    val editMessage: String
    val editMessageTitle: String
    val saveToStorage: String
    val savedToStorageMsg: (String) -> String
    val saveFailedMsg: String
    val deleteForMe: String
    val deleteForEveryone: String
    val deleteMessageTitle: String
    val deleteMessageBody: String
    val selectMessage: String
    val selectedCount: (Int) -> String
    val selectAll: String
    val copiedMessagesToast: String
    val deleteSelectedTitle: (Int) -> String
    val deleteSelectedBody: String
    val openOrView: String
    val openWith: String
    val shareFile: String
    val fileOpenFailedMsg: String
    val fileMissingMsg: String
    val fileActionsDesc: String
    val mediaManager: String
    val mediaPhotos: String
    val mediaVoice: String
    val mediaFiles: String
    val noMediaYet: String
    val uploadingLabel: (Int) -> String
    // Groups & Channels
    val groupsAndChannels: String
    val createGroupOrChannel: String
    val typeGroup: String
    val typeChannel: String
    val groupNameLabel: String
    val groupDescLabel: String
    val selectMembers: String
    val membersCount: (Int) -> String
    val ownerOnlyPostHint: String
    val addMembers: String
    val deleteGroup: String
    val channelBadge: String
    val groupBadge: String
    val emptyGroupsTitle: String
    val emptyGroupsSubtitle: String
    val createAction: String
    // Stories
    val storiesTitle: String
    val yourStory: String
    val addStory: String
    val storyTextTab: String
    val storyPhotoTab: String
    val storyTextPlaceholder: String
    val storyCaptionPlaceholder: String
    val pickStoryPhoto: String
    val postStory: String
    val deleteStory: String
    val replyStory: String
    val noStoryPhoto: String
    val storyExpiresHint: String
    // Voicemail
    val voicemailTitle: String
    val filterAll: String
    val filterVoice: String
    val filterMissed: String
    val voicemailEmpty: String
    val viewInChat: String
    val missedCallTag: String
    val offlineCallTag: String
    val sendVoiceMessage: String
    // Settings
    val settingsTitle: String
    val languageSection: String
    val appearanceSection: String
    val themeModeLabel: String
    val accentColorLabel: String
    val serverSection: String
    val serverUrlLabel: String
    val checkConnection: String
    val checkingConnection: String
    val serverOnline: (String) -> String
    val serverUnreachable: String
    val saveAndReconnect: String
    val advancedPinToggle: String
    val optionalPinLabel: String
    val savePin: String
    val notificationsSection: String
    val notificationsToggle: String
    val autoDownloadVoiceToggle: String
    val audioQualitySection: String
    val videoQualitySection: String
    val batterySection: String
    val batteryExemptStatus: String
    val batteryRequestHint: String
    val requestBatteryExemption: String
    val manufacturerGuides: String
    val batteryGuidesTitle: String
    val gotIt: String
    val backupSection: String
    val backupDescription: String
    val createBackup: String
    val restoreBackup: String
    val createBackupTitle: String
    val createBackupHint: String
    val backupReadyTitle: String
    val backupReadyBody: String
    val saveFile: String
    val backupFileSelected: (String) -> String
    val backupEncryptedBadge: String
    val shareBackupFile: String
    val aboutSection: String
    val aboutBody: String
    // Status / Snackbars
    val serverSavedMsg: String
    val serverInvalidMsg: String
    val pinDisabledMsg: String
    val pinSavedMsg: String
    val pinInvalidMsg: String
    val backupCreatedMsg: String
    val backupRestoredMsg: (String) -> String
    val connectionFailedMsg: String
    // Live voice & video calling
    val incomingCall: String
    val incomingVideoCall: String
    val calling: String
    val ringing: String
    val connecting: String
    val callEnded: String
    val callDeclined: String
    val callBusy: String
    val callNoAnswer: String
    val callOffline: String
    val callCancelled: String
    val answer: String
    val decline: String
    val mute: String
    val unmute: String
    val speaker: String
    val earpiece: String
    val hangUp: String
    val cameraOn: String
    val cameraOff: String
    val switchCamera: String
    val switchToVideo: String
    val cameraOffRemote: String
    val cameraPermissionTitle: String
    val cameraPermissionBody: String
    val videoUpgradeRequestTitle: String
    val videoUpgradeRequestBody: (String) -> String
    val videoUpgradeWaiting: String
    val videoUpgradeDeclined: String
    val turnOnVideo: String
    val encryptedCallBadge: String
    val encryptedVideoCallBadge: String
    val leaveVoicePrompt: String
    val activeCallBanner: (String) -> String
    val notifPermissionHint: String
    val enableNotifications: String
    val newMessageTag: String
    val themeLabel: (ThemeMode) -> String
    val accentLabel: (AccentColorOption) -> String
    val audioQualityLabel: (AudioQualityPreset) -> String
    val videoQualityLabel: (VideoQualityPreset) -> String
    val formatError: (String) -> String
}

object EnglishStrings : AppStrings {
    override val appName = "xMessenger"
    override val navHome = "Home"
    override val navDialer = "Dialer"
    override val navVoicemail = "Voicemail"
    override val navSettings = "Settings"
    override val onboardingTagline = "Private calls, chats, groups, and stories"
    override val onboardingPrivacyNote = "End-to-end encrypted. No phone number needed."
    override val onboardingGetStarted = "Get Started"
    override val onboardingSettingUp = "Setting up your account..."
    override val onboardingRestore = "Restore account"
    override val restoreDialogTitle = "Restore Account"
    override val restoreDialogBody = "Select your encrypted backup file (.xmbak or legacy .json) and enter your backup password."
    override val chooseBackupFile = "Choose backup file"
    override val backupContentLabel = "Legacy JSON backup (optional)"
    override val backupPasswordLabel = "Backup password"
    override val restoreAction = "Restore"
    override val cancel = "Cancel"
    override val retry = "Retry"
    override val save = "Save"
    override val close = "Close"
    override val copy = "Copy"
    override val copiedToast = "ID copied"
    override val share = "Share"
    override val myIdLabel = "My xMessenger ID"
    override val statusConnected = "Connected"
    override val statusConnecting = "Connecting..."
    override val statusReconnecting: (Int) -> String = { "Reconnecting ($it)" }
    override val statusDisconnected = "Offline"
    override val pendingQueueNotice: (Int) -> String = { "$it message(s) waiting to send" }
    override val tabContacts: (Int) -> String = { "Contacts ($it)" }
    override val tabRequests: (Int) -> String = { if (it > 0) "Requests ($it)" else "Requests" }
    override val tabCalls = "Calls"
    override val refresh = "Refresh"
    override val addContact = "Add contact"
    override val emptyContactsTitle = "No contacts yet"
    override val emptyContactsSubtitle = "Share your xMessenger ID with family or friends, or tap the button below to add theirs."
    override val emptyRequestsTitle = "No pending requests"
    override val emptyRequestsSubtitle = "Incoming, outgoing, and blocked contacts appear here."
    override val incomingRequests = "Incoming requests"
    override val outgoingRequests = "Sent requests"
    override val pendingLabel = "Pending"
    override val blockedUsers = "Blocked"
    override val unblock = "Unblock"
    override val emptyCallsTitle = "No calls yet"
    override val emptyCallsSubtitle = "Your recent and missed calls will show up here."
    override val voiceMessageLabel = "Voice message"
    override val attachmentLabel = "Attachment"
    override val voiceCall = "Voice call"
    override val videoCall = "Video call"
    override val message = "Message"
    override val moreOptions = "More options"
    override val renameLocal = "Edit name"
    override val blockUser = "Block"
    override val deleteContact = "Delete contact"
    override val requestAddSubtitle = "Wants to connect"
    override val accept = "Accept"
    override val reject = "Decline"
    override val missedOffline = "Missed (offline)"
    override val missed = "Missed"
    override val rejected = "Declined"
    override val busy = "Busy"
    override val cancelled = "Cancelled"
    override val callDuration: (String) -> String = { "Duration $it" }
    override val callAgain = "Call again"
    override val addContactTitle = "Add Contact"
    override val addContactHint = "Enter their xMessenger ID (6 characters, e.g. R9T-4W7, or legacy 5-char ID)."
    override val sendRequest = "Send request"
    override val renameTitle = "Local Name"
    override val renameHint = "Stored only on your device and never shared."
    override val nicknameLabel = "Name"
    override val shareIdMessage: (String) -> String = { "My xMessenger ID: $it" }
    override val shareIdChooser = "Share xMessenger ID"
    override val dialerTitle = "Dialer"
    override val dialerSubtitle = "Enter an xMessenger ID or pick a contact below."
    override val dialerHint = "6 characters (XXX-XXX) or legacy 5 • no O, I, L, 0, 1"
    override val quickContacts = "Contacts"
    override val clear = "Clear"
    override val callContactDesc: (String) -> String = { "Call $it" }
    override val back = "Back"
    override val messagePlaceholder = "Message..."
    override val send = "Send"
    override val sendPhoto = "Send photo"
    override val sendFile = "Send file"
    override val recordVoice = "Record voice message"
    override val chatEmptyPrivacy = "Messages, photos, files, and voice notes stay private and end-to-end encrypted."
    override val micPermissionTitle = "Microphone access"
    override val micPermissionBody = "xMessenger needs microphone permission to record voice messages. Audio is encrypted before sending."
    override val allow = "Allow"
    override val recordingLabel: (String) -> String = { "Recording $it" }
    override val lockRecording = "Lock recording"
    override val stopAndPreview = "Stop and preview"
    override val discardPreview = "Discard"
    override val voicePreviewLabel: (String) -> String = { "Preview • $it" }
    override val download = "Download"
    override val pause = "Pause"
    override val play = "Play"
    override val photoLabel = "Photo"
    override val messageErrorFallback = "Could not deliver or read this message."
    override val voiceHoldToRecord = "Hold to record voice message"
    override val voiceSlideLeftCancel = "Slide left to cancel"
    override val voiceReleaseToCancel = "Release to cancel"
    override val voiceSlideUpLock = "Slide up to lock"
    override val voiceHoldTooShort = "Hold the mic button to record a voice message."
    override val sendVoice = "Send voice"
    override val musicFileLabel = "Audio track"
    override val profileSection = "My Profile"
    override val profileDescription = "Shared with contacts and included in contact requests so people recognize you."
    override val firstNameLabel = "First name"
    override val lastNameLabel = "Last name"
    override val bioLabel = "About / Bio"
    override val saveProfile = "Save & share"
    override val profileSavedMsg = "Profile saved and shared with your contacts."
    override val profilePhotoLabel = "Profile photo"
    override val changePhoto = "Change photo"
    override val removePhoto = "Remove photo"
    override val avatarUpdatedMsg = "Profile photo updated and shared with contacts."
    override val avatarRemovedMsg = "Profile photo removed."
    override val avatarFailedMsg = "Could not load selected image."
    override val editProfile = "Edit profile"
    override val editedLabel = "Edited"
    override val editMessage = "Edit"
    override val editMessageTitle = "Edit Message"
    override val saveToStorage = "Save to device"
    override val savedToStorageMsg: (String) -> String = { "Saved to $it" }
    override val saveFailedMsg = "Could not save file to device storage."
    override val deleteForMe = "Delete completely (for me)"
    override val deleteForEveryone = "Delete completely (for everyone)"
    override val deleteMessageTitle = "Delete Completely"
    override val deleteMessageBody = "Local files will be securely wiped with zero overwrite so no trace remains."
    override val selectMessage = "Select"
    override val selectedCount: (Int) -> String = { "$it selected" }
    override val selectAll = "Select all"
    override val copiedMessagesToast = "Copied to clipboard"
    override val deleteSelectedTitle: (Int) -> String = { "Delete $it message(s)?" }
    override val deleteSelectedBody = "Selected local files will be securely wiped with zero overwrite."
    override val openOrView = "View / Open"
    override val openWith = "Open with..."
    override val shareFile = "Share"
    override val fileOpenFailedMsg = "Could not find an app to open this file. Try Share or Save to device."
    override val fileMissingMsg = "File is no longer available on this device."
    override val fileActionsDesc = "File options"
    override val mediaManager = "Shared Media"
    override val mediaPhotos = "Photos"
    override val mediaVoice = "Voice"
    override val mediaFiles = "Files"
    override val noMediaYet = "No media files yet"
    override val uploadingLabel: (Int) -> String = { "$it%" }
    override val groupsAndChannels = "Groups & Channels"
    override val createGroupOrChannel = "New Group / Channel"
    override val typeGroup = "Group"
    override val typeChannel = "Channel"
    override val groupNameLabel = "Name"
    override val groupDescLabel = "Description (optional)"
    override val selectMembers = "Select members"
    override val membersCount: (Int) -> String = { "$it member(s)" }
    override val ownerOnlyPostHint = "Only the channel owner can post messages."
    override val addMembers = "Add members"
    override val deleteGroup = "Delete completely"
    override val channelBadge = "Channel"
    override val groupBadge = "Group"
    override val emptyGroupsTitle = "No groups or channels"
    override val emptyGroupsSubtitle = "Create an encrypted group chat or broadcast channel with your contacts."
    override val createAction = "Create"
    override val storiesTitle = "Stories"
    override val yourStory = "My Story"
    override val addStory = "Add Story"
    override val storyTextTab = "Text"
    override val storyPhotoTab = "Photo"
    override val storyTextPlaceholder = "Share a thought..."
    override val storyCaptionPlaceholder = "Caption (optional)"
    override val pickStoryPhoto = "Choose photo"
    override val postStory = "Post Story"
    override val deleteStory = "Delete Story"
    override val replyStory = "Reply"
    override val noStoryPhoto = "Please select a photo first."
    override val storyExpiresHint = "Disappears automatically after 24 hours."
    override val voicemailTitle = "Voicemail & Missed"
    override val filterAll = "All"
    override val filterVoice = "Voice"
    override val filterMissed = "Missed"
    override val voicemailEmpty = "No voice messages or missed calls"
    override val viewInChat = "Open chat"
    override val missedCallTag = "Missed call"
    override val offlineCallTag = "Missed while offline"
    override val sendVoiceMessage = "Send voice message"
    override val settingsTitle = "Settings"
    override val languageSection = "Language"
    override val appearanceSection = "Appearance"
    override val themeModeLabel = "Theme"
    override val accentColorLabel = "Accent color"
    override val serverSection = "Server & Connection"
    override val serverUrlLabel = "Server URL (HTTPS)"
    override val checkConnection = "Check connection"
    override val checkingConnection = "Checking..."
    override val serverOnline: (String) -> String = { "Server is online ($it)" }
    override val serverUnreachable = "Could not reach the server. Check the URL and your internet connection."
    override val saveAndReconnect = "Save & reconnect"
    override val advancedPinToggle = "Advanced certificate pin"
    override val optionalPinLabel = "Optional SPKI Pin (sha256/...)"
    override val savePin = "Save pin"
    override val notificationsSection = "Notifications & Media"
    override val notificationsToggle = "Show message and missed call alerts"
    override val autoDownloadVoiceToggle = "Auto-download incoming voice messages"
    override val audioQualitySection = "Call Audio Quality"
    override val videoQualitySection = "Video Call Quality"
    override val batterySection = "Background Reliability"
    override val batteryExemptStatus = "xMessenger is excluded from battery restrictions."
    override val batteryRequestHint = "Disable battery optimization so calls and messages arrive instantly."
    override val requestBatteryExemption = "Allow background"
    override val manufacturerGuides = "Device guides"
    override val batteryGuidesTitle = "Battery Guides"
    override val gotIt = "Got it"
    override val backupSection = "Account Backup"
    override val backupDescription = "Save a fully encrypted binary backup (.xmbak) protected by your password. No readable data is stored in the file."
    override val createBackup = "Create backup"
    override val restoreBackup = "Restore"
    override val createBackupTitle = "Create Encrypted Backup"
    override val createBackupHint = "Choose a strong password (at least 8 characters). You will need it to restore."
    override val backupReadyTitle = "Encrypted Backup Ready"
    override val backupReadyBody = "Save or share this encrypted .xmbak file somewhere safe. Its contents cannot be read without your password."
    override val saveFile = "Save .xmbak file"
    override val backupFileSelected: (String) -> String = { "Selected: $it" }
    override val backupEncryptedBadge = "Binary encrypted (.xmbak)"
    override val shareBackupFile = "Share file"
    override val aboutSection = "About xMessenger"
    override val aboutBody = "xMessenger v0.11.0 • Voice & video calls, chats, groups, channels, and stories are end-to-end encrypted, and your contact names stay strictly on your device."
    override val serverSavedMsg = "Server URL saved. Reconnecting..."
    override val serverInvalidMsg = "Invalid server URL. It must start with https://"
    override val pinDisabledMsg = "Optional certificate pin cleared."
    override val pinSavedMsg = "Certificate pin saved. Restart the app to apply."
    override val pinInvalidMsg = "Invalid pin format (example: sha256/...)."
    override val backupCreatedMsg = "Encrypted backup is ready."
    override val backupRestoredMsg: (String) -> String = { "Account $it restored." }
    override val connectionFailedMsg = "Could not connect to the server. Check your internet connection and try again."
    override val incomingCall = "Incoming voice call"
    override val incomingVideoCall = "Incoming video call"
    override val calling = "Calling..."
    override val ringing = "Ringing..."
    override val connecting = "Connecting..."
    override val callEnded = "Call ended"
    override val callDeclined = "Call declined"
    override val callBusy = "Line busy"
    override val callNoAnswer = "No answer"
    override val callOffline = "Contact is offline"
    override val callCancelled = "Call cancelled"
    override val answer = "Answer"
    override val decline = "Decline"
    override val mute = "Mute"
    override val unmute = "Unmute"
    override val speaker = "Speaker"
    override val earpiece = "Earpiece"
    override val hangUp = "End"
    override val cameraOn = "Camera"
    override val cameraOff = "Cam off"
    override val switchCamera = "Flip"
    override val switchToVideo = "Video"
    override val cameraOffRemote = "Camera is off"
    override val cameraPermissionTitle = "Camera access"
    override val cameraPermissionBody = "xMessenger needs camera permission for video calls. Video stays end-to-end encrypted."
    override val videoUpgradeRequestTitle = "Switch to video call?"
    override val videoUpgradeRequestBody: (String) -> String = { "$it wants to turn on video." }
    override val videoUpgradeWaiting = "Waiting for contact to turn on video..."
    override val videoUpgradeDeclined = "Video request declined"
    override val turnOnVideo = "Turn on video"
    override val encryptedCallBadge = "End-to-end encrypted"
    override val encryptedVideoCallBadge = "Encrypted video call"
    override val leaveVoicePrompt = "Would you like to leave a private voice message instead?"
    override val activeCallBanner: (String) -> String = { "Return to call with $it" }
    override val notifPermissionHint = "Allow notifications so you never miss new messages or calls."
    override val enableNotifications = "Allow"
    override val newMessageTag = "New"
    override val themeLabel: (ThemeMode) -> String = { mode ->
        when (mode) {
            ThemeMode.DARK -> "Dark"
            ThemeMode.LIGHT -> "Light"
            ThemeMode.SYSTEM -> "System"
        }
    }
    override val accentLabel: (AccentColorOption) -> String = { accent ->
        when (accent) {
            AccentColorOption.TEAL -> "Teal"
            AccentColorOption.BLUE -> "Blue"
            AccentColorOption.EMERALD -> "Emerald"
            AccentColorOption.VIOLET -> "Violet"
            AccentColorOption.CORAL -> "Coral"
            AccentColorOption.AMBER -> "Amber"
        }
    }
    override val audioQualityLabel: (AudioQualityPreset) -> String = { preset ->
        when (preset) {
            AudioQualityPreset.ECONOMY -> "Low data"
            AudioQualityPreset.STANDARD -> "Standard"
            AudioQualityPreset.HIGH -> "High"
            AudioQualityPreset.ULTRA -> "Ultra"
        }
    }
    override val videoQualityLabel: (VideoQualityPreset) -> String = { preset ->
        when (preset) {
            VideoQualityPreset.LOW -> "Low (480p)"
            VideoQualityPreset.MEDIUM -> "Medium (720p)"
            VideoQualityPreset.HIGH -> "High (1080p)"
        }
    }
    override val formatError: (String) -> String = { code ->
        when (code) {
            "invalid_code" -> "Invalid ID. Enter 6 characters (XXX-XXX) or a legacy 5-character ID."
            "invalid_server_url" -> "Invalid server URL. It must start with https://."
            "rate_limit_exceeded" -> "Too many attempts. Please wait a moment."
            "not_an_accepted_contact" -> "This person is not in your contacts yet."
            "blob_too_large" -> "File exceeds the 250 MB limit."
            "blob_expired" -> "This file has expired."
            "not_found" -> "Not found."
            "password_too_short" -> "Password must be at least 8 characters."
            "backup_decrypt_failed" -> "Wrong password or damaged backup file."
            "invalid_backup_format", "unsupported_backup_format", "invalid_backup_data" -> "Invalid backup file."
            "storage_quota_exceeded" -> "Server storage is full."
            "turn_not_configured" -> "Voice relay is not configured on the server."
            "peer_keys_unavailable" -> "Contact is not reachable right now. Check your connection."
            "empty_blob", "empty_voice_file" -> "Selected file is empty."
            "invalid_json" -> "Server rejected request payload format."
            else -> "Something went wrong ($code)."
        }
    }
}

object PersianStrings : AppStrings {
    override val appName = "xMessenger"
    override val navHome = "خانه"
    override val navDialer = "شماره‌گیر"
    override val navVoicemail = "صوتی"
    override val navSettings = "تنظیمات"
    override val onboardingTagline = "تماس، پیام، گروه و استوری خصوصی"
    override val onboardingPrivacyNote = "رمزنگاری سرتاسری، بدون نیاز به شماره تلفن."
    override val onboardingGetStarted = "شروع"
    override val onboardingSettingUp = "در حال راه‌اندازی حساب..."
    override val onboardingRestore = "بازیابی حساب"
    override val restoreDialogTitle = "بازیابی حساب"
    override val restoreDialogBody = "فایل بکاپ رمزگذاری‌شده (.xmbak یا نسخه قدیمی .json) را انتخاب کرده و رمز عبور را وارد کنید."
    override val chooseBackupFile = "انتخاب فایل بکاپ"
    override val backupContentLabel = "متن بکاپ قدیمی (اختیاری)"
    override val backupPasswordLabel = "رمز عبور بکاپ"
    override val restoreAction = "بازیابی"
    override val cancel = "انصراف"
    override val retry = "تلاش مجدد"
    override val save = "ذخیره"
    override val close = "بستن"
    override val copy = "کپی"
    override val copiedToast = "کد کپی شد"
    override val share = "اشتراک‌گذاری"
    override val myIdLabel = "شناسه من"
    override val statusConnected = "متصل"
    override val statusConnecting = "در حال اتصال..."
    override val statusReconnecting: (Int) -> String = { "تلاش مجدد ($it)" }
    override val statusDisconnected = "آفلاین"
    override val pendingQueueNotice: (Int) -> String = { "$it پیام در صف ارسال" }
    override val tabContacts: (Int) -> String = { "مخاطبین ($it)" }
    override val tabRequests: (Int) -> String = { if (it > 0) "درخواست‌ها ($it)" else "درخواست‌ها" }
    override val tabCalls = "تماس‌ها"
    override val refresh = "به‌روزرسانی"
    override val addContact = "افزودن مخاطب"
    override val emptyContactsTitle = "هنوز مخاطبی ندارید"
    override val emptyContactsSubtitle = "شناسه خود را با خانواده یا دوستان به اشتراک بگذارید یا با دکمه پایین آن‌ها را اضافه کنید."
    override val emptyRequestsTitle = "درخواست جدیدی نیست"
    override val emptyRequestsSubtitle = "درخواست‌های دریافتی، ارسالی و کاربران مسدود اینجا نمایش داده می‌شوند."
    override val incomingRequests = "درخواست‌های ورودی"
    override val outgoingRequests = "درخواست‌های ارسالی"
    override val pendingLabel = "در انتظار"
    override val blockedUsers = "مسدودشده‌ها"
    override val unblock = "رفع مسدودیت"
    override val emptyCallsTitle = "تماسی ثبت نشده"
    override val emptyCallsSubtitle = "تماس‌های اخیر و بی‌پاسخ شما اینجا نمایش داده می‌شوند."
    override val voiceMessageLabel = "پیام صوتی"
    override val attachmentLabel = "فایل پیوست"
    override val voiceCall = "تماس صوتی"
    override val videoCall = "تماس تصویری"
    override val message = "پیام"
    override val moreOptions = "گزینه‌های بیشتر"
    override val renameLocal = "ویرایش نام"
    override val blockUser = "مسدود کردن"
    override val deleteContact = "حذف مخاطب"
    override val requestAddSubtitle = "درخواست ارتباط"
    override val accept = "قبول"
    override val reject = "رد"
    override val missedOffline = "بی‌پاسخ (آفلاین)"
    override val missed = "بی‌پاسخ"
    override val rejected = "رد شده"
    override val busy = "مشغول"
    override val cancelled = "لغو شده"
    override val callDuration: (String) -> String = { "مدت $it" }
    override val callAgain = "تماس مجدد"
    override val addContactTitle = "افزودن مخاطب"
    override val addContactHint = "شناسه ۶ حرفی مخاطب (مثلاً R9T-4W7) یا شناسه ۵ حرفی قدیمی را وارد کنید."
    override val sendRequest = "ارسال درخواست"
    override val renameTitle = "نام محلی"
    override val renameHint = "فقط روی دستگاه شما ذخیره می‌شود و هرگز ارسال نمی‌شود."
    override val nicknameLabel = "نام"
    override val shareIdMessage: (String) -> String = { "شناسه من در xMessenger: $it" }
    override val shareIdChooser = "اشتراک‌گذاری شناسه xMessenger"
    override val dialerTitle = "شماره‌گیر"
    override val dialerSubtitle = "شناسه مخاطب را وارد کنید یا از لیست پایین انتخاب نمایید."
    override val dialerHint = "۶ کاراکتر (XXX-XXX) یا ۵ کاراکتر قدیمی • بدون O, I, L, 0, 1"
    override val quickContacts = "مخاطبین"
    override val clear = "پاک کردن"
    override val callContactDesc: (String) -> String = { "تماس با $it" }
    override val back = "بازگشت"
    override val messagePlaceholder = "پیام..."
    override val send = "ارسال"
    override val sendPhoto = "ارسال تصویر"
    override val sendFile = "ارسال فایل"
    override val recordVoice = "ضبط پیام صوتی"
    override val chatEmptyPrivacy = "پیام‌ها، عکس‌ها، فایل‌ها و پیام‌های صوتی شما خصوصی و رمزنگاری‌شده هستند."
    override val micPermissionTitle = "دسترسی به میکروفون"
    override val micPermissionBody = "برای ضبط پیام صوتی به دسترسی میکروفون نیاز است. صدا پیش از ارسال رمزنگاری می‌شود."
    override val allow = "اجازه دادن"
    override val recordingLabel: (String) -> String = { "در حال ضبط $it" }
    override val lockRecording = "قفل ضبط"
    override val stopAndPreview = "توقف و پیش‌نمایش"
    override val discardPreview = "حذف"
    override val voicePreviewLabel: (String) -> String = { "پیش‌نمایش • $it" }
    override val download = "دانلود"
    override val pause = "توقف"
    override val play = "پخش"
    override val photoLabel = "تصویر"
    override val messageErrorFallback = "امکان ارسال یا خواندن این پیام وجود ندارد."
    override val voiceHoldToRecord = "برای ضبط نگه دارید"
    override val voiceSlideLeftCancel = "برای لغو به چپ بکشید"
    override val voiceReleaseToCancel = "برای لغو رها کنید"
    override val voiceSlideUpLock = "برای قفل به بالا بکشید"
    override val voiceHoldTooShort = "برای ضبط پیام صوتی، دکمه میکروفون را نگه دارید."
    override val sendVoice = "ارسال صدا"
    override val musicFileLabel = "فایل صوتی"
    override val profileSection = "پروفایل من"
    override val profileDescription = "هنگام ارسال درخواست ارتباط و برای مخاطبین تاییدشده ارسال می‌شود تا شما را بشناسند."
    override val firstNameLabel = "نام"
    override val lastNameLabel = "نام خانوادگی"
    override val bioLabel = "معرفی / بیو"
    override val saveProfile = "ذخیره و ارسال"
    override val profileSavedMsg = "پروفایل ذخیره و برای مخاطبین ارسال شد."
    override val profilePhotoLabel = "عکس پروفایل"
    override val changePhoto = "تغییر عکس"
    override val removePhoto = "حذف عکس"
    override val avatarUpdatedMsg = "عکس پروفایل به‌روزرسانی و برای مخاطبین ارسال شد."
    override val avatarRemovedMsg = "عکس پروفایل حذف شد."
    override val avatarFailedMsg = "امکان خواندن تصویر انتخاب‌شده وجود ندارد."
    override val editProfile = "ویرایش پروفایل"
    override val editedLabel = "ویرایش‌شده"
    override val editMessage = "ویرایش"
    override val editMessageTitle = "ویرایش پیام"
    override val saveToStorage = "ذخیره در حافظه"
    override val savedToStorageMsg: (String) -> String = { "در مسیر $it ذخیره شد" }
    override val saveFailedMsg = "ذخیره فایل در حافظه دستگاه ناموفق بود."
    override val deleteForMe = "حذف کامل (فقط برای من)"
    override val deleteForEveryone = "حذف کامل (برای همه)"
    override val deleteMessageTitle = "حذف کامل بدون اثر"
    override val deleteMessageBody = "فایل‌های محلی با بازنویسی صفر پاک می‌شوند تا هیچ اثری روی حافظه باقی نماند."
    override val selectMessage = "انتخاب"
    override val selectedCount: (Int) -> String = { "$it پیام انتخاب‌شده" }
    override val selectAll = "انتخاب همه"
    override val copiedMessagesToast = "پیام‌ها کپی شدند"
    override val deleteSelectedTitle: (Int) -> String = { "حذف $it پیام؟" }
    override val deleteSelectedBody = "فایل‌های محلی انتخاب‌شده با بازنویسی صفر به‌طور کامل پاک می‌شوند."
    override val openOrView = "مشاهده / باز کردن"
    override val openWith = "باز کردن با برنامه دیگر..."
    override val shareFile = "اشتراک‌گذاری"
    override val fileOpenFailedMsg = "برنامه‌ای برای باز کردن این فایل پیدا نشد. می‌توانید آن را ذخیره یا اشتراک‌گذاری کنید."
    override val fileMissingMsg = "این فایل دیگر روی دستگاه موجود نیست."
    override val fileActionsDesc = "گزینه‌های فایل"
    override val mediaManager = "مدیریت فایل‌ها"
    override val mediaPhotos = "تصاویر"
    override val mediaVoice = "صوتی"
    override val mediaFiles = "فایل‌ها"
    override val noMediaYet = "هنوز فایلی ارسال یا دریافت نشده"
    override val uploadingLabel: (Int) -> String = { "$it٪" }
    override val groupsAndChannels = "گروه‌ها و کانال‌ها"
    override val createGroupOrChannel = "گروه یا کانال جدید"
    override val typeGroup = "گروه"
    override val typeChannel = "کانال"
    override val groupNameLabel = "نام"
    override val groupDescLabel = "توضیحات (اختیاری)"
    override val selectMembers = "انتخاب اعضا"
    override val membersCount: (Int) -> String = { "$it عضو" }
    override val ownerOnlyPostHint = "فقط سازنده کانال می‌تواند پیام ارسال کند."
    override val addMembers = "افزودن عضو"
    override val deleteGroup = "حذف کامل"
    override val channelBadge = "کانال"
    override val groupBadge = "گروه"
    override val emptyGroupsTitle = "هنوز گروه یا کانالی ندارید"
    override val emptyGroupsSubtitle = "یک گروه رمزنگاری‌شده یا کانال اطلاع‌رسانی با مخاطبین خود بسازید."
    override val createAction = "ساختن"
    override val storiesTitle = "استوری‌ها"
    override val yourStory = "استوری من"
    override val addStory = "افزودن استوری"
    override val storyTextTab = "متن"
    override val storyPhotoTab = "تصویر"
    override val storyTextPlaceholder = "یه متن کوتاه بنویسید..."
    override val storyCaptionPlaceholder = "توضیح تصویر (اختیاری)"
    override val pickStoryPhoto = "انتخاب تصویر"
    override val postStory = "انتشار استوری"
    override val deleteStory = "حذف استوری"
    override val replyStory = "پاسخ"
    override val noStoryPhoto = "لطفاً ابتدا یک تصویر انتخاب کنید."
    override val storyExpiresHint = "پس از ۲۴ ساعت به‌صورت خودکار حذف می‌شود."
    override val voicemailTitle = "پیام‌های صوتی و بی‌پاسخ"
    override val filterAll = "همه"
    override val filterVoice = "صوتی"
    override val filterMissed = "بی‌پاسخ"
    override val voicemailEmpty = "پیام صوتی یا تماس بی‌پاسخی ثبت نشده"
    override val viewInChat = "مشاهده در چت"
    override val missedCallTag = "تماس بی‌پاسخ"
    override val offlineCallTag = "بی‌پاسخ (آفلاین)"
    override val sendVoiceMessage = "ارسال پیام صوتی"
    override val settingsTitle = "تنظیمات"
    override val languageSection = "زبان"
    override val appearanceSection = "ظاهر"
    override val themeModeLabel = "پوسته"
    override val accentColorLabel = "رنگ تاکیدی"
    override val serverSection = "سرور و اتصال"
    override val serverUrlLabel = "آدرس سرور (HTTPS)"
    override val checkConnection = "بررسی اتصال سرور"
    override val checkingConnection = "در حال بررسی..."
    override val serverOnline: (String) -> String = { "سرور متصل است ($it)" }
    override val serverUnreachable = "اتصال به سرور برقرار نشد. آدرس و اینترنت را بررسی کنید."
    override val saveAndReconnect = "ذخیره و اتصال مجدد"
    override val advancedPinToggle = "پین امنیتی پیشرفته"
    override val optionalPinLabel = "SPKI Pin اختیاری (sha256/...)"
    override val savePin = "ذخیره Pin"
    override val notificationsSection = "اعلان‌ها و رسانه"
    override val notificationsToggle = "نمایش اعلان پیام‌ها و تماس‌های بی‌پاسخ"
    override val autoDownloadVoiceToggle = "دانلود خودکار پیام‌های صوتی"
    override val audioQualitySection = "کیفیت صدای تماس"
    override val videoQualitySection = "کیفیت تماس تصویری"
    override val batterySection = "پایداری پس‌زمینه"
    override val batteryExemptStatus = "xMessenger از محدودیت باتری معاف است."
    override val batteryRequestHint = "برای دریافت فوری تماس‌ها و پیام‌ها، محدودیت باتری را بردارید."
    override val requestBatteryExemption = "اجازه فعالیت"
    override val manufacturerGuides = "راهنمای گوشی‌ها"
    override val batteryGuidesTitle = "راهنمای باتری"
    override val gotIt = "متوجه شدم"
    override val backupSection = "پشتیبان‌گیری حساب"
    override val backupDescription = "یک فایل بکاپ باینری کاملاً رمزگذاری‌شده (.xmbak) با رمز عبور بسازید. هیچ اطلاعات قابل خواندنی داخل فایل نیست."
    override val createBackup = "ساخت بکاپ"
    override val restoreBackup = "بازیابی"
    override val createBackupTitle = "ساخت بکاپ رمزگذاری‌شده"
    override val createBackupHint = "یک رمز عبور قوی (حداقل ۸ کاراکتر) انتخاب کنید. برای بازیابی به آن نیاز خواهید داشت."
    override val backupReadyTitle = "بکاپ رمزگذاری‌شده آماده است"
    override val backupReadyBody = "این فایل .xmbak رمزگذاری‌شده را در جای امن ذخیره یا ارسال کنید. بدون رمز عبور قابل خواندن نیست."
    override val saveFile = "ذخیره فایل .xmbak"
    override val backupFileSelected: (String) -> String = { "فایل انتخاب‌شده: $it" }
    override val backupEncryptedBadge = "باینری رمزگذاری‌شده (.xmbak)"
    override val shareBackupFile = "اشتراک‌گذاری فایل"
    override val aboutSection = "درباره xMessenger"
    override val aboutBody = "نسخه ۰.۱۱.۰ • تماس‌های صوتی و تصویری، پیام‌ها، گروه‌ها، کانال‌ها و استوری‌ها رمزنگاری سرتاسری می‌شوند و نام مخاطبین فقط روی دستگاه شما می‌ماند."
    override val serverSavedMsg = "آدرس سرور ذخیره شد. در حال اتصال مجدد..."
    override val serverInvalidMsg = "آدرس سرور نامعتبر است (باید با https:// شروع شود)."
    override val pinDisabledMsg = "پین اختیاری پاک شد."
    override val pinSavedMsg = "پین ذخیره شد (پس از بازنشانی برنامه اعمال می‌شود)."
    override val pinInvalidMsg = "فرمت پین نامعتبر است (مثال: sha256/...)."
    override val backupCreatedMsg = "بکاپ رمزشده آماده شد."
    override val backupRestoredMsg: (String) -> String = { "حساب $it بازیابی شد." }
    override val connectionFailedMsg = "برقراری ارتباط با سرور ممکن نشد. اتصال اینترنت را بررسی کنید."
    override val incomingCall = "تماس صوتی ورودی"
    override val incomingVideoCall = "تماس تصویری ورودی"
    override val calling = "در حال تماس..."
    override val ringing = "در حال زنگ خوردن..."
    override val connecting = "در حال اتصال..."
    override val callEnded = "تماس پایان یافت"
    override val callDeclined = "تماس رد شد"
    override val callBusy = "خط مشغول است"
    override val callNoAnswer = "پاسخی داده نشد"
    override val callOffline = "مخاطب آفلاین است"
    override val callCancelled = "تماس لغو شد"
    override val answer = "پاسخ"
    override val decline = "رد"
    override val mute = "بی‌صدا"
    override val unmute = "وصل صدا"
    override val speaker = "بلندگو"
    override val earpiece = "گوشی"
    override val hangUp = "پایان"
    override val cameraOn = "دوربین"
    override val cameraOff = "قطع تصویر"
    override val switchCamera = "چرخش"
    override val switchToVideo = "تصویری"
    override val cameraOffRemote = "دوربین خاموش است"
    override val cameraPermissionTitle = "دسترسی به دوربین"
    override val cameraPermissionBody = "برای تماس تصویری نیاز به دسترسی دوربین است. تصویر به‌صورت سرتاسری رمزنگاری می‌شود."
    override val videoUpgradeRequestTitle = "تبدیل به تماس تصویری؟"
    override val videoUpgradeRequestBody: (String) -> String = { "$it درخواست فعال کردن تصویر دارد." }
    override val videoUpgradeWaiting = "در انتظار پذیرش تماس تصویری..."
    override val videoUpgradeDeclined = "درخواست تماس تصویری رد شد"
    override val turnOnVideo = "فعال کردن تصویر"
    override val encryptedCallBadge = "تماس رمزنگاری‌شده سرتاسری"
    override val encryptedVideoCallBadge = "تماس تصویری رمزنگاری‌شده"
    override val leaveVoicePrompt = "می‌خواهید یک پیام صوتی خصوصی بگذارید؟"
    override val activeCallBanner: (String) -> String = { "بازگشت به تماس با $it" }
    override val notifPermissionHint = "برای باخبر شدن از پیام‌ها و تماس‌های جدید، اعلان‌ها را فعال کنید."
    override val enableNotifications = "فعال‌سازی"
    override val newMessageTag = "جدید"
    override val themeLabel: (ThemeMode) -> String = { mode ->
        when (mode) {
            ThemeMode.DARK -> "تیره"
            ThemeMode.LIGHT -> "روشن"
            ThemeMode.SYSTEM -> "سیستم"
        }
    }
    override val accentLabel: (AccentColorOption) -> String = { accent ->
        when (accent) {
            AccentColorOption.TEAL -> "سبزآبی"
            AccentColorOption.BLUE -> "آبی"
            AccentColorOption.EMERALD -> "زمردی"
            AccentColorOption.VIOLET -> "بنفش"
            AccentColorOption.CORAL -> "مرجانی"
            AccentColorOption.AMBER -> "کهربایی"
        }
    }
    override val audioQualityLabel: (AudioQualityPreset) -> String = { preset ->
        when (preset) {
            AudioQualityPreset.ECONOMY -> "مصرف کم"
            AudioQualityPreset.STANDARD -> "استاندارد"
            AudioQualityPreset.HIGH -> "باکیفیت"
            AudioQualityPreset.ULTRA -> "حداکثری"
        }
    }
    override val videoQualityLabel: (VideoQualityPreset) -> String = { preset ->
        when (preset) {
            VideoQualityPreset.LOW -> "کم (۴۸۰p)"
            VideoQualityPreset.MEDIUM -> "متوسط (۷۲۰p)"
            VideoQualityPreset.HIGH -> "بالا (۱۰۸۰p)"
        }
    }
    override val formatError: (String) -> String = { code ->
        when (code) {
            "invalid_code" -> "شناسه نامعتبر است (۶ کاراکتر XXX-XXX یا ۵ کاراکتر قدیمی)."
            "invalid_server_url" -> "آدرس سرور باید با https:// شروع شود."
            "rate_limit_exceeded" -> "تعداد درخواست‌ها زیاد است. کمی صبر کنید."
            "not_an_accepted_contact" -> "این کاربر هنوز در مخاطبین شما نیست."
            "blob_too_large" -> "حجم فایل بیشتر از ۲۵۰ مگابایت است."
            "blob_expired" -> "این فایل منقضی شده است."
            "not_found" -> "مورد پیدا نشد."
            "password_too_short" -> "رمز عبور باید حداقل ۸ کاراکتر باشد."
            "backup_decrypt_failed" -> "رمز عبور اشتباه یا فایل بکاپ آسیب دیده است."
            "invalid_backup_format", "unsupported_backup_format", "invalid_backup_data" -> "فایل بکاپ نامعتبر است."
            "storage_quota_exceeded" -> "فضای سرور پر شده است."
            "turn_not_configured" -> "رله صدا روی سرور پیکربندی نشده است."
            "peer_keys_unavailable" -> "مخاطب فعلاً در دسترس نیست. اتصال را بررسی کنید."
            "empty_blob", "empty_voice_file" -> "فایل خالی است."
            "invalid_json" -> "سرور قالب درخواست را نپذیرفت."
            else -> "خطا در انجام عملیات ($code)"
        }
    }
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { EnglishStrings }
val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.EN }
