package com.example.ui.i18n

import androidx.compose.runtime.Immutable

@Immutable
interface AppStrings {
    val appName: String
    val tagline: String
    val navHome: String
    val navChat: String
    val navMemories: String
    val navCalendar: String
    val navProfile: String
    // Onboarding, Profile Setup & Lock
    val welcomeTitle: String
    val welcomeTitleAccent: String
    val welcomeSubtitle: String
    val nextBtn: String
    val yourNameLabel: String
    val myNicknameLabel: String
    val startSpaceBtn: String
    val tourFeaturesBtn: String
    val startChoiceTitle: String
    val startChoiceSubtitle: String
    val setupProfileOptionBtn: String
    val importAppDataBtn: String
    val importInvalidExtMsg: String
    val setupProfileTitle: String
    val profileSetupRequiredHint: String
    val ageLabel: String
    val birthdayLabel: String
    val governorateLabel: String
    val cityLabel: String
    val uploadPhotoOriginalBtn: String
    val doneBtn: String
    val unlockTitle: String
    val enterPinHint: String
    val unlockBtn: String
    val useBiometricBtn: String
    val wrongPinMsg: String
    // Pairing & 15-Digit E2EE Verification
    val connectPartner: String
    val pairedSuccessTitle: String
    val pairedSuccessSubtitle: String
    val connectedViaWifi: String
    val offlineQueueMode: String
    val e2eeVerifiedBadge: String
    val wifiLanTab: String
    val zeroTierTab: String
    val qrTab: String
    val scanPeersBtn: String
    val manualConnectTitle: String
    val zeroTierMyAddressLabel: String
    val zeroTierHintDesc: String
    val ipAddressHint: String
    val portHint: String
    val connectBtn: String
    val disconnectSessionBtn: String
    val myQrTitle: String
    val scanPartnerQrBtn: String
    val sasVerifyTitle: String
    val sasVerifyBody: String
    val my15CodeLabel: String
    val enterPartner15CodeLabel: String
    val verifyPairBtn: String
    val wrong15CodeMsg: String
    val sasReject: String
    val noPeersFound: String
    val copiedToClipboardMsg: String
    val tapCodeToCopyHint: String
    val pairingCodeTitle: String
    val pairingCodeInputHint: String
    val connectByCodeBtn: String
    val disconnectPartnerBtn: String
    val partnerDisconnectedTitle: String
    val partnerDisconnectedBody: String
    val keepDataSameFormatBtn: String
    val wipeAllDataNowBtn: String
    val savePhotoBtn: String
    val savePhotoConfirmTitle: String
    val savePhotoConfirmBody: String
    val photoSavedMsg: String
    val photoSaveFailedMsg: String
    val saveQrBtn: String
    val qrSavedMsg: String
    val uploadQrImageBtn: String
    val qrNotFoundInImageMsg: String
    val partnerNotConnectedCallMsg: String
    // Home
    val homeGreetingDefault: String
    val togetherForDays: String
    val togetherOneDayLabel: String
    val daysLeftPrefix: String
    val dayLabel: String
    val sendHeartPulse: String
    val loveYouLotsBtn: String
    val loveLettersBtn: String
    val freeVoiceCallBtn: String
    val notificationsBtn: String
    val customizeHomeBtn: String
    val resetHomeBtn: String
    val pickCoverPhoto: String
    val coverGalleryTitle: String
    val coverModeAuto25s: String
    val coverModeSwipe: String
    val tapPhotoToEditHint: String
    val exitShowcaseBtn: String
    val exitAppTitle: String
    val exitAppBody: String
    val exitAppConfirmBtn: String
    val statusMoodTitle: String
    val partnerOfflineNotice: String
    val recentActivityTitle: String
    val clearAll: String
    // Chat & Calls
    val typeMessageHint: String
    val searchChatHint: String
    val searchByDate: String
    val clearSearch: String
    val stickersAndEmojis: String
    val gifSelfieBtn: String
    val gifFilterWarmRose: String
    val gifFilterGoldenHour: String
    val gifFilterSoftCream: String
    val gifCapturing: String
    val sendLoveToChatBtn: String
    val favoritesTab: String
    val recordVoiceHint: String
    val walkieTalkieMode: String
    val sendFileBtn: String
    val sendVideoBtn: String
    val stickerSuggestionsLabel: String
    val stickerSuggestionsDesc: String
    val recalledPlaceholder: String
    val recallForBoth: String
    val deleteForMe: String
    val replyAction: String
    val selectMessageAction: String
    val selectAllAction: String
    val copyAction: String
    val copySelectedAction: String
    val saveFavorite: String
    val removeFavorite: String
    val noFavoritesChatMsg: String
    val emptyChatTitle: String
    val emptyChatBody: String
    val videoCallBtn: String
    val callConnectingLabel: String
    val callRingingLabel: String
    val callRingingIn: String
    val callRingingVideoIn: String
    val callActive: String
    val callVideoActive: String
    val answerCall: String
    val endCall: String
    val muteMic: String
    val speakerOn: String
    val toggleVideoLabel: String
    val switchCameraLabel: String
    // Love Letters
    val loveLettersTitle: String
    val writeLoveLetter: String
    val letterTitleHint: String
    val letterBodyHint: String
    val stationeryLabel: String
    val backgroundMusicLabel: String
    val scheduleDeliveryLabel: String
    val deliverNow: String
    val deliverLater1Hr: String
    val deliverTomorrow: String
    val deliverIn3Days: String
    val deliverIn7Days: String
    val deliverIn10Days: String
    val sendLetterBtn: String
    val scheduledLockedPrefix: String
    val emptyLettersBody: String
    // Memories, Albums & Notes
    val storyTab: String
    val albumsTab: String
    val notesTab: String
    val gridViewLabel: String
    val listViewLabel: String
    val createAlbumBtn: String
    val editAlbumTitle: String
    val deleteAlbumAction: String
    val albumCoverLabel: String
    val addPhotosToAlbumBtn: String
    val removeFromAlbumBtn: String
    val smartFavoritesAlbum: String
    val smartPhotosAlbum: String
    val smartVideosAlbum: String
    val smartNotesAlbum: String
    val addPhotoBtn: String
    val addVideoBtn: String
    val downloadAllPhotosBtn: String
    val albumNameHint: String
    val photoCaptionHint: String
    val editMemoryTitle: String
    val writeNoteBtn: String
    val editNoteAction: String
    val addToFavoritesAction: String
    val removeFromFavoritesAction: String
    val writeAloneMode: String
    val writeTogetherMode: String
    val changeMemoryDateBtn: String
    val saveDraftBtn: String
    val publishNoteBtn: String
    val draftBadge: String
    val emptyMemoriesBody: String
    val emptyNotesBody: String
    // Photo Editor
    val redoBtn: String
    val locationStickerBtn: String
    val brushSizeLabel: String
    val fontStyleLabel: String
    val textOutlineLabel: String
    val locationPickerTitle: String
    val customLocationHint: String
    // Calendar & Special Days
    val eventsTab: String
    val specialDaysTab: String
    val addCalendarItem: String
    val addEventTitle: String
    val addSpecialDayTitle: String
    val eventTitleHint: String
    val eventNotesHint: String
    val eventTimeLabel: String
    val todayCountdownLabel: String
    val countFromDayOneLabel: String
    val repeatAnnuallyLabel: String
    val pinToHomeLabel: String
    val alertLabel: String
    val alertNone: String
    val alertAtTime: String
    val alert1Hour: String
    val alert1Day: String
    val exportToPhoneCal: String
    val milestone100Days: String
    // My Account, Social & Security
    val profileTitle: String
    val editProfileBtn: String
    val statusMessageLabel: String
    val statusMessageHint: String
    val genderLabel: String
    val genderMale: String
    val genderFemale: String
    val socialLinksTitle: String
    val addSocialLinkBtn: String
    val platformHint: String
    val handleUrlHint: String
    val themeModeTitle: String
    val themeAuto: String
    val themeLight: String
    val themeDark: String
    val themeRomanticDay: String
    val themeBurgundy: String
    val languageTitle: String
    val langAuto: String
    val langArEg: String
    val langEn: String
    val securityPrivacyTitle: String
    val enablePinLock: String
    val enableBiometric: String
    val setPinPrompt: String
    val deviceInfoBtn: String
    val backupRestoreTitle: String
    val backupRestoreSubtitle: String
    val backupIncludesAllDesc: String
    val exportBackupBtn: String
    val restoreBackupBtn: String
    val backupPasswordHint: String
    val confirmPasswordHint: String
    val passwordsMismatchErr: String
    val backupPasswordCreateDesc: String
    val backupPasswordEnterDesc: String
    val backupPasswordTooShortErr: String
    val backupEncryptSaveBtn: String
    val backupDecryptRestoreBtn: String
    val unpairKeepDataBtn: String
    val disconnectDialogBody: String
    val disconnectKeepDataGoPairingBtn: String
    val disconnectDeleteAllDataBtn: String
    // Browser Access (Web Portal & Desktop Mode)
    val webAccessTitle: String
    val webAccessDesc: String
    val webAccessToggleLabel: String
    val webAccessWifiUrlLabel: String
    val webAccessZeroTierUrlLabel: String
    val webAccessOpenBrowserBtn: String
    val webAccessActiveSessionsPrefix: String
    val webAccessRevokeBtn: String
    val webAccessApprovalTitle: String
    val webAccessApprovalBodyPrefix: String
    val webAccessApproveBtn: String
    val webAccessRejectBtn: String
    val webAccessCodeTitle: String
    val webAccessCodeBody: String
    val trustedBrowsersTitle: String
    val removeTrustedBrowserConfirm: String
    val scanBrowserQrBtn: String
    val noTrustedBrowsersMsg: String
    val lessThanOneDayLabel: String
    val callEndedMsg: String
    val partnerCustomNicknameLabel: String
    val statusEmojiLabel: String
    val wrongPinLockedPrefix: String
    val emptyHomeCoverPrompt: String
    val appSoundsMusicTitle: String
    val appSoundsMusicSubtitle: String
    val testSoundBtn: String
    val soundEffectsLabel: String
    val soundEffectsDesc: String
    val appMusicLabel: String
    val appMusicDesc: String
    val appMusicDialogTitle: String
    val appMusicOffLabel: String
    val homeSpecialDayPickerTitle: String
    val homeSpecialDayPickerSubtitle: String
    val pinSpecialDayForHomeBtn: String
    val openFullCalendarBtn: String
    val setHolidaysBtn: String
    val holidaysDialogDesc: String
    val callVoiceAnsweredLabel: String
    val callVideoAnsweredLabel: String
    val callCanceledLabel: String
    val callNoAnswerLabel: String
    val callMissedLabel: String
    val alertSettingsTitle: String
    val notifyChatLabel: String
    val notifyCallsLabel: String
    val notifyCalendarLabel: String
    val notifyHeartLabel: String
    val enableLoginAlertLabel: String
    val enableLoginAlertDesc: String
    val registeredDateLabel: String
    val lastAccessDateLabel: String
    val callLogBtn: String
    val noCallLogsMsg: String
    val deleteConfirmTitle: String
    val deleteCalendarItemConfirmBody: String
    val deleteCallLogsConfirmBody: String
    val editAction: String
    val editedLabel: String
    val editingMessageHint: String
    val onlineLabel: String
    val offlineLabel: String
    val typingNowLabel: String
    val webServerRunningNotifTitle: String
    val webServerRunningNotifBody: String
    val floatingHeartsToggleLabel: String
    val chooseCallTypeTitle: String
    val screenShareBtn: String
    val stopScreenShareBtn: String
    val screenShareConfirmTitle: String
    val screenShareConfirmBody: String
    val screenShareActiveLabel: String
    val customRingtoneLabel: String
    val chooseRingtoneBtn: String
    val resetRingtoneBtn: String
    val defaultRingtoneLabel: String
    val voiceSlideUpCancelHint: String
    val voiceRecordingCanceledMsg: String
    val displayPrefsTitle: String
    val stickersToolLabel: String
    val zodiacSignLabel: String
    val sendPhotosAndVideosBtn: String
    val batchMediaComposerTitle: String
    val batchCaptionHint: String
    val editPhotoBtn: String
    val addMoreMediaBtn: String
    val sendBtn: String
    val batchMediaViewerTitle: String
    val longPressToSelectHint: String
    val deleteSelectedBtn: String
    val deleteBatchConfirmBody: String
    val settingsTitle: String
    val selectBtn: String
    val selectAllBtn: String
    val clearSelectionBtn: String
    val staticStickersTab: String
    val animatedStickersTab: String
    val dragToDeleteHint: String
    val deleteMemoryConfirmBody: String
    val deleteNoteConfirmBody: String
    val deleteAlbumConfirmBody: String
    val deleteLetterConfirmBody: String
    val deleteSelectedMemoriesConfirmBody: String
    val deleteSelectedAlbumsConfirmBody: String
    val deleteSelectedNotesConfirmBody: String
    val deleteSelectedLettersConfirmBody: String
    val deleteNotificationsConfirmBody: String
    val clearAllNotificationsConfirmBody: String
    val deleteCoverConfirmBody: String
    val resetCoverConfirmBody: String
    val deleteSocialLinkConfirmBody: String
    val deleteMessageConfirmBody: String
    val saveBtn: String
    val cancelBtn: String
    val closeBtn: String
    val deleteBtn: String
    val aboutAppTitle: String
    val aboutAppSubtitle: String
    val aboutAppDescription: String
    val versionLabel: String
    val pickMediaBtn: String
    val editOrAddPhotoTitle: String
    val editOrAddPhotoBody: String
    val editPhotoChoiceBtn: String
    val addWithoutEditBtn: String
    val chooseAlbumTitle: String
    val addToAlbumBtn: String
    val removeFromAlbumSelectedBtn: String
    val commentMemoryBtn: String
    val addFromPhotosBtn: String
    val videoSpeedLabel: String
    val videoLoopLabel: String
    val openExternalLinkTitle: String
    val openExternalLinkWarning: String
    val openInBrowserBtn: String
    val themeCalmGroup: String
    val themeRomanticGroup: String
    val themeSubAuto: String
    val themeSubLight: String
    val themeSubDark: String
    val themeRomanticAuto: String
    val familyResourcesTitle: String
    val familyResourcesSubtitle: String
    val mawaddaTitle: String
    val mawaddaSubtitle: String
    val almentorTitle: String
    val almentorSubtitle: String
    val sakanTitle: String
    val sakanSubtitle: String
    val addPhotosTitle: String
    val addVideosTitle: String
    val addPhotosAndVideosTitle: String
    val textBorderFrameLabel: String
    val textBorderColorLabel: String
    val manageBrowserSessionsTitle: String
    val privateRelayTitle: String
    val privateRelaySubtitle: String
    val privateRelayDesc: String
    val privateRelayToggleLabel: String
    val privateRelayUrlLabel: String
    val privateRelayUrlHint: String
    val privateRelayTokenLabel: String
    val privateRelayTokenHint: String
    val privateRelayTestBtn: String
    val privateRelayTestingLabel: String
    val privateRelayInvalidUrlMsg: String
    val privateRelayTestOkPrefix: String
    val privateRelayTestFailPrefix: String
    val privateRelaySavedMsg: String
    val privateRelayViewScriptBtn: String
    val privateRelayScriptDialogTitle: String
    val privateRelayScriptDialogNote: String
    val privateRelayCopyScriptBtn: String
    val privateRelayScriptCopiedMsg: String
}

object EgyptianArabicStrings : AppStrings {
    override val appName = "بيننا"
    override val tagline = "مساحتكم الخاصة المشفرة بدون نت"
    override val navHome = "الرئيسية"
    override val navChat = "الشات"
    override val navMemories = "الذكريات"
    override val navCalendar = "التقويم"
    override val navProfile = "حسابي"
    override val welcomeTitle = "تطبيق العلاقات"
    override val welcomeTitleAccent = "للأزواج والمحبين"
    override val welcomeSubtitle = "بيننا تطبيق موبايل للاتنين اللي بيحبوا بعض!\nشات وصور ومواعيد في مساحة خاصة ليكم الاتنين\u00A0بس.\nابدأوا دلوقتي واجمعوا كل لحظاتكم في علاقتكم."
    override val nextBtn = "التالي"
    override val yourNameLabel = "اسمك إيه؟"
    override val myNicknameLabel = "اسم الدلع (اختياري)"
    override val startSpaceBtn = "ابدأ مساحتكم"
    override val tourFeaturesBtn = "جولة فى مميزات التطبيق"
    override val startChoiceTitle = "جاهزين تبدأوا مساحتكم؟"
    override val startChoiceSubtitle = "اختار تجهيز ملفك الشخصي من جديد أو استيراد نسختك المحفوظة بامتداد (.baynana)"
    override val setupProfileOptionBtn = "إعداد ملفك الشخصي"
    override val importAppDataBtn = "استيراد بيانات التطبيق (.baynana)"
    override val importInvalidExtMsg = "من فضلك اختار ملف نسخة احتياطية بامتداد .baynana"
    override val setupProfileTitle = "إعداد ملفك الشخصي"
    override val profileSetupRequiredHint = "لازم تدخل الاسم وتاريخ الميلاد وترفع صورتك قبل المتابعة"
    override val ageLabel = "عمرك"
    override val birthdayLabel = "تاريخ ميلادك"
    override val governorateLabel = "المحافظة"
    override val cityLabel = "المدينة"
    override val uploadPhotoOriginalBtn = "رفع صورتك بالجودة الأصلية"
    override val doneBtn = "تم"
    override val unlockTitle = "بيننا مقفول للخصوصية"
    override val enterPinHint = "اكتب رمز الـ PIN (4-6 أرقام)"
    override val unlockBtn = "فتح التطبيق"
    override val useBiometricBtn = "فتح بالبصمة"
    override val wrongPinMsg = "الرمز غلط، جرب تاني"
    override val connectPartner = "ربط الشريك"
    override val pairedSuccessTitle = "تم الربط"
    override val pairedSuccessSubtitle = "مساحتكم الخاصة المشفرة جاهزة ليكم إنتو الاتنين 💞"
    override val connectedViaWifi = "متصلين سوا دلوقتي (تشفير تام)"
    override val offlineQueueMode = "غير متصلين دلوقتي — رسايلك بتتحفظ وتتبعت أول ما تتجمعوا"
    override val e2eeVerifiedBadge = "تشفير ما بعد الكم من طرف إلى طرف"
    override val wifiLanTab = "واي فاي"
    override val zeroTierTab = "ZeroTier"
    override val qrTab = "كود QR"
    override val scanPeersBtn = "دوّر على الأجهزة القريبة"
    override val manualConnectTitle = "الربط عن بُعد عبر شبكة ZeroTier One"
    override val zeroTierMyAddressLabel = "عنوانك على ZeroTier One (ابعته لشريكك):"
    override val zeroTierHintDesc = "اتصلوا بنفس شبكة ZeroTier One على الموبايلين، وبعدها اكتب عنوان IP بتاع شريكك على ZeroTier والبورت واضغط اتصال."
    override val ipAddressHint = "عنوان IP بتاع شريكك"
    override val portHint = "البورت"
    override val connectBtn = "اتصال"
    override val disconnectSessionBtn = "فصل الاتصال الحالي"
    override val myQrTitle = "كود الاقتران الخاص بيك"
    override val scanPartnerQrBtn = "امسح كود QR بتاع شريكك"
    override val sasVerifyTitle = "تأكيد أمان التشفير التام"
    override val sasVerifyBody = "اتأكدوا من تبادل كود التحقق المكون من 15 رقم بين الموبايلين عشان نضمن تشفير تام 100%:"
    override val my15CodeLabel = "الكود الخاص بيك (15 رقم)"
    override val enterPartner15CodeLabel = "اكتب كود الشريك (15 رقم)"
    override val verifyPairBtn = "تأكيد ودخول التطبيق"
    override val wrong15CodeMsg = "الكود مش مطابق — اتأكد من الـ 15 رقم على موبايل شريكك"
    override val sasReject = "إلغاء الربط"
    override val noPeersFound = "مفيش أجهزة قريبة ظاهرة على الواي فاي دلوقتي — تقدر تستخدم كود الربط المباشر تحت أو ZeroTier للربط عن بُعد."
    override val copiedToClipboardMsg = "تم نسخ الكود في الحافظة ✓"
    override val tapCodeToCopyHint = "اضغط على الكود مرة واحدة للنسخ تلقائياً"
    override val pairingCodeTitle = "كود الربط المباشر"
    override val pairingCodeInputHint = "الصق كود الربط بتاع شريكك أو IP:Port"
    override val connectByCodeBtn = "اتصال بالكود"
    override val disconnectPartnerBtn = "قطع الاتصال بيني وبين الشريك"
    override val partnerDisconnectedTitle = "شريكك قطع الاتصال"
    override val partnerDisconnectedBody = "شريكك فصل الربط من جهازه. تحب تسيب بياناتك بنفس الصيغة ولا تمسح كل البيانات؟"
    override val keepDataSameFormatBtn = "الاحتفاظ بالبيانات بنفس الصيغة والعودة للربط"
    override val wipeAllDataNowBtn = "مسح بيانات التطبيق بالكامل"
    override val savePhotoBtn = "حفظ الصورة"
    override val savePhotoConfirmTitle = "حفظ الصورة"
    override val savePhotoConfirmBody = "تحب تحفظ الصورة دي بالجودة الأصلية في معرض الموبايل؟"
    override val photoSavedMsg = "تم حفظ الصورة في المعرض ✓"
    override val photoSaveFailedMsg = "مقدرناش نحفظ الصورة، جرب تاني"
    override val saveQrBtn = "حفظ كود QR"
    override val qrSavedMsg = "تم حفظ كود QR في المعرض ✓"
    override val uploadQrImageBtn = "رفع صورة كود QR"
    override val qrNotFoundInImageMsg = "مفيش كود QR واضح في الصورة دي"
    override val partnerNotConnectedCallMsg = "الشريك مش متصل دلوقتي — اتأكد إنه فاتح التطبيق على نفس الواي فاي أو ZeroTier"
    override val homeGreetingDefault = "حكايتنا الحلوة"
    override val togetherForDays = "مع بعض بقالنا"
    override val togetherOneDayLabel = "مع بعض بقالنا يوم"
    override val daysLeftPrefix = "فاضل"
    override val dayLabel = "يوم"
    override val sendHeartPulse = "ابعت نبضة قلب"
    override val loveYouLotsBtn = "بحبك موت"
    override val loveLettersBtn = "جوابات الحب"
    override val freeVoiceCallBtn = "مكالمة مجانية"
    override val notificationsBtn = "الإشعارات"
    override val customizeHomeBtn = "تزيين الرئيسية"
    override val resetHomeBtn = "رجّع الخلفية الأصلية"
    override val pickCoverPhoto = "إضافة صور للخلفية"
    override val coverGalleryTitle = "صور الشاشة الرئيسية"
    override val coverModeAuto25s = "عرض صورة كل 25 ثانية"
    override val coverModeSwipe = "التنقل بالسحب يمين أو يسار"
    override val tapPhotoToEditHint = "اضغط على أي صورة للاختيارات، أو مطولاً للتحديد"
    override val exitShowcaseBtn = "خروج"
    override val exitAppTitle = "الخروج من التطبيق"
    override val exitAppBody = "متأكد إنك عايز تقفل تطبيق بيننا؟"
    override val exitAppConfirmBtn = "خروج من التطبيق"
    override val statusMoodTitle = "المزاج والجو"
    override val partnerOfflineNotice = "الشريك أوفلاين حالياً — آخر حالة محفوظة"
    override val recentActivityTitle = "آخر الأنشطة والإشعارات"
    override val clearAll = "مسح الكل"
    override val typeMessageHint = "اكتب رسالة للشريك..."
    override val searchChatHint = "دوّر في الرسايل..."
    override val searchByDate = "بحث بالتاريخ"
    override val clearSearch = "إلغاء البحث"
    override val stickersAndEmojis = "الملصقات والايموجى"
    override val gifSelfieBtn = "سيلفي متحرك GIF"
    override val gifFilterWarmRose = "وردي دافي"
    override val gifFilterGoldenHour = "ساعة الغروب"
    override val gifFilterSoftCream = "كريمي ناعم"
    override val gifCapturing = "بيتصور دلوقتي..."
    override val sendLoveToChatBtn = "بحبك موت"
    override val favoritesTab = "المفضلة"
    override val recordVoiceHint = "اضغط لتسجيل رسالة صوتية"
    override val walkieTalkieMode = "وضع اللاسلكي السريع (Walkie-Talkie)"
    override val sendFileBtn = "إرسال ملف"
    override val sendVideoBtn = "إرسال فيديو"
    override val stickerSuggestionsLabel = "اقتراح الملصقات التلقائي"
    override val stickerSuggestionsDesc = "اقترح ملصقات مناسبة تلقائياً أثناء الكتابة"
    override val recalledPlaceholder = "تم مسح الرسالة دي"
    override val recallForBoth = "مسح من عند الطرفين"
    override val deleteForMe = "مسح من عندي بس"
    override val replyAction = "رد"
    override val selectMessageAction = "تحديد الرسالة"
    override val selectAllAction = "تحديد الكل"
    override val copyAction = "نسخ الرسالة"
    override val copySelectedAction = "نسخ المحدد"
    override val saveFavorite = "حفظ في المفضلة"
    override val removeFavorite = "إزالة من المفضلة"
    override val noFavoritesChatMsg = "مفيش رسايل أو وسائط في المفضلة لسه"
    override val emptyChatTitle = "الشات مستني أول كلمة"
    override val emptyChatBody = "ابعت رسالة، ملصق متحرك، سيلفي GIF أو رسالة صوتية — كله مشفر بينكم بس."
    override val videoCallBtn = "مكالمة فيديو"
    override val callConnectingLabel = "جاري الاتصال بالشريك..."
    override val callRingingLabel = "بيرن..."
    override val callRingingIn = "مكالمة صوتية واردة"
    override val callRingingVideoIn = "مكالمة فيديو واردة"
    override val callActive = "مكالمة صوتية مشفرة شغالة"
    override val callVideoActive = "مكالمة فيديو مشفرة شغالة"
    override val answerCall = "رد على المكالمة"
    override val endCall = "قفل المكالمة"
    override val muteMic = "كتم المايك"
    override val speakerOn = "السبيكر"
    override val toggleVideoLabel = "الكاميرا"
    override val switchCameraLabel = "تبديل الكاميرا"
    override val loveLettersTitle = "جوابات الحب"
    override val writeLoveLetter = "اكتب جواب حب جديد"
    override val letterTitleHint = "عنوان الجواب (مثال: عشان بتوحشني)"
    override val letterBodyHint = "اكتب كلامك من قلبك..."
    override val stationeryLabel = "ستايل الورق"
    override val backgroundMusicLabel = "موسيقى هادية في الخلفية"
    override val scheduleDeliveryLabel = "ميعاد فتح الجواب"
    override val deliverNow = "يتفتح دلوقتي"
    override val deliverLater1Hr = "بعد ساعة"
    override val deliverTomorrow = "بعد يوم"
    override val deliverIn3Days = "بعد 3 أيام"
    override val deliverIn7Days = "بعد أسبوع"
    override val deliverIn10Days = "بعد 10 أيام"
    override val sendLetterBtn = "ابعت الجواب"
    override val scheduledLockedPrefix = "جواب متأجل — هيتفتح يوم"
    override val emptyLettersBody = "مفيش جوابات حب لسه. فاجئ شريكك بجواب دافئ مع موسيقى هادية!"
    override val storyTab = "الصور والفيديوهات"
    override val albumsTab = "الألبومات"
    override val notesTab = "الملاحظات"
    override val gridViewLabel = "شبكة"
    override val listViewLabel = "قائمة"
    override val createAlbumBtn = "إنشاء ألبوم"
    override val editAlbumTitle = "تعديل الألبوم"
    override val deleteAlbumAction = "حذف الألبوم"
    override val albumCoverLabel = "تغيير غلاف الألبوم"
    override val addPhotosToAlbumBtn = "إضافة صور للألبوم"
    override val removeFromAlbumBtn = "إزالة من الألبوم"
    override val smartFavoritesAlbum = "المفضلة"
    override val smartPhotosAlbum = "الصور"
    override val smartVideosAlbum = "الفيديوهات"
    override val smartNotesAlbum = "الملاحظات"
    override val addPhotoBtn = "إضافة صورة"
    override val addVideoBtn = "إضافة فيديو"
    override val downloadAllPhotosBtn = "تحميل الكل"
    override val albumNameHint = "اسم الألبوم (مثال: خروجاتنا)"
    override val photoCaptionHint = "اكتب تعليق على الذكرى..."
    override val editMemoryTitle = "تعديل الذكرى"
    override val writeNoteBtn = "ملاحظة جديدة"
    override val editNoteAction = "تعديل الملاحظة"
    override val addToFavoritesAction = "إضافة للمفضلة"
    override val removeFromFavoritesAction = "إزالة من المفضلة"
    override val writeAloneMode = "أكتب لوحدي (للقراءة فقط)"
    override val writeTogetherMode = "نكتب سوا (تعديل مشترك)"
    override val changeMemoryDateBtn = "تغيير تاريخ الذكرى"
    override val saveDraftBtn = "حفظ مسودة"
    override val publishNoteBtn = "حفظ ومشاركة"
    override val draftBadge = "مسودة"
    override val emptyMemoriesBody = "ألبومكم فاضي لسه — ضيفوا أول صورة أو فيديو عشان تبدأوا القصة."
    override val emptyNotesBody = "سجلوا أفكاركم وقوايمكم ومشاعركم هنا سوا أو لوحدك."
    override val redoBtn = "عكس الرجوع"
    override val locationStickerBtn = "المكان"
    override val brushSizeLabel = "حجم الفرشاة"
    override val fontStyleLabel = "نوع الخط"
    override val textOutlineLabel = "إطار للنص"
    override val locationPickerTitle = "إضافة المكان"
    override val customLocationHint = "اكتب اسم المكان أو المدينة..."
    override val eventsTab = "المواعيد"
    override val specialDaysTab = "الأيام المميزة"
    override val addCalendarItem = "إضافة موعد أو يوم مميز"
    override val addEventTitle = "إضافة موعد"
    override val addSpecialDayTitle = "إضافة يوم مميز"
    override val eventTitleHint = "العنوان (مثال: ذكرى خطوبتنا / خروجة القهوة)"
    override val eventNotesHint = "تفاصيل إضافية..."
    override val eventTimeLabel = "وقت الموعد"
    override val todayCountdownLabel = "النهاردة! 🎉"
    override val countFromDayOneLabel = "احسب يوم البداية كأول يوم (D+1)"
    override val repeatAnnuallyLabel = "يتكرر كل سنة (عد تنازلي)"
    override val pinToHomeLabel = "تثبيت في الشاشة الرئيسية"
    override val alertLabel = "التنبيه"
    override val alertNone = "بدون"
    override val alertAtTime = "في الموعد"
    override val alert1Hour = "قبل ساعة"
    override val alert1Day = "قبل يوم"
    override val exportToPhoneCal = "إضافة لتقويم الموبايل"
    override val milestone100Days = "كل 100 يوم مع بعض"
    override val profileTitle = "حسابي والإعدادات"
    override val editProfileBtn = "تعديل بياناتي"
    override val statusMessageLabel = "رسالة الحالة"
    override val statusMessageHint = "اكتب حالة قصيرة تظهر لشريكك..."
    override val genderLabel = "النوع"
    override val genderMale = "ذكر"
    override val genderFemale = "أنثى"
    override val socialLinksTitle = "روابط السوشيال ميديا"
    override val addSocialLinkBtn = "إضافة رابط سوشيال"
    override val platformHint = "اختر المنصة"
    override val handleUrlHint = "اليوزر أو الرابط الكامل"
    override val themeModeTitle = "مظهر التطبيق"
    override val themeAuto = "تلقائي"
    override val themeLight = "نهاري هادئ"
    override val themeDark = "ليلي مريح"
    override val themeRomanticDay = "نهاري رومانسي"
    override val themeBurgundy = "ليلي رومانسي"
    override val languageTitle = "اللغة"
    override val langAuto = "تلقائي"
    override val langArEg = "العامية المصرية"
    override val langEn = "English"
    override val securityPrivacyTitle = "الأمان والخصوصية"
    override val enablePinLock = "قفل التطبيق برمز PIN"
    override val enableBiometric = "فتح بالبصمة"
    override val setPinPrompt = "حدد رمز PIN جديد (4 إلى 6 أرقام)"
    override val deviceInfoBtn = "معلومات الجهاز المقترن والتشفير"
    override val backupRestoreTitle = "تصدير واستيراد بيانات التطبيق (أوفلاين)"
    override val backupRestoreSubtitle = "تصدير واستيراد الشات وبيانات التطبيق بالكامل"
    override val backupIncludesAllDesc = "بيشمل رسائل ووسائط الشات بالكامل، الذكريات والألبومات، الملاحظات، التقويم، جوابات الحب، وبيانات حسابك في ملف واحد مشفر (.baynana)."
    override val exportBackupBtn = "تصدير بيانات التطبيق (.baynana)"
    override val restoreBackupBtn = "استيراد بيانات التطبيق (.baynana)"
    override val backupPasswordHint = "كلمة المرور لحفظ النسخة"
    override val confirmPasswordHint = "تأكيد كلمة المرور"
    override val passwordsMismatchErr = "كلمتا المرور مش متطابقتين"
    override val backupPasswordCreateDesc = "أنشئ كلمة مرور لتشفير ملف التصدير (.baynana) — هتحتاج تكتبها لما تعمل استيراد لبياناتك."
    override val backupPasswordEnterDesc = "اكتب كلمة المرور اللي أنشأتها وقت تصدير ملف (.baynana) لفك التشفير واستيراد بياناتك."
    override val backupPasswordTooShortErr = "كلمة المرور لازم تكون 4 أحرف على الأقل"
    override val backupEncryptSaveBtn = "تشفير وحفظ الملف"
    override val backupDecryptRestoreBtn = "فك التشفير والاستيراد"
    override val unpairKeepDataBtn = "قطع الاتصال بيني وبين الشريك"
    override val disconnectDialogBody = "اختار طريقة قطع الاتصال بين جهازك وجهاز الشريك:"
    override val disconnectKeepDataGoPairingBtn = "القطع مع الاحتفاظ بالبيانات والعودة لشاشة الربط"
    override val disconnectDeleteAllDataBtn = "القطع مع مسح بيانات التطبيق بالكامل"
    override val webAccessTitle = "بيننا ويب"
    override val webAccessDesc = "فعّل الميزة دي عشان تفتح بيننا ويب من متصفح الكمبيوتر أو أي جهاز على نفس الشبكة أو ZeroTier بعد تأكيدك وكود من 5 أرقام."
    override val webAccessToggleLabel = "تشغيل بيننا ويب"
    override val webAccessWifiUrlLabel = "رابط الواي فاي المحلي:"
    override val webAccessZeroTierUrlLabel = "رابط ZeroTier عن بُعد:"
    override val webAccessOpenBrowserBtn = "فتح في المتصفح"
    override val webAccessActiveSessionsPrefix = "جلسات متصفح شغالة:"
    override val webAccessRevokeBtn = "قفل كل جلسات المتصفح"
    override val webAccessApprovalTitle = "طلب دخول بيننا ويب"
    override val webAccessApprovalBodyPrefix = "فيه متصفح عايز يفتح حسابك من:"
    override val webAccessApproveBtn = "موافقة وإظهار الكود"
    override val webAccessRejectBtn = "رفض"
    override val webAccessCodeTitle = "كود دخول المتصفح (5 أرقام)"
    override val webAccessCodeBody = "اكتب الكود ده في المتصفح خلال 3 دقايق عشان تفتح التطبيق (بيشتغل مرة واحدة بس):"
    override val trustedBrowsersTitle = "الأجهزة والمتصفحات المتصلة"
    override val removeTrustedBrowserConfirm = "هل متأكد إنك عايز تفصل الجهاز والمتصفح ده؟"
    override val scanBrowserQrBtn = "مسح QR المتصفح"
    override val noTrustedBrowsersMsg = "مفيش أجهزة أو متصفحات متصلة لسه"
    override val lessThanOneDayLabel = "أقل من يوم"
    override val callEndedMsg = "تم إنهاء المكالمة"
    override val partnerCustomNicknameLabel = "اسم دلع الشريك (اختياري)"
    override val statusEmojiLabel = "إيموجي الحالة"
    override val wrongPinLockedPrefix = "جربت كتير — استنى شوية:"
    override val emptyHomeCoverPrompt = "الشاشة الرئيسية مشتركة بينكم — اضغط لرفع صورة ليكم سوا"
    override val homeSpecialDayPickerTitle = "اليوم المميز على الرئيسية"
    override val homeSpecialDayPickerSubtitle = "اختر يوم مميز يظهر عداده في الشاشة الرئيسية أو أضف يوم جديد"
    override val pinSpecialDayForHomeBtn = "تثبيت على الرئيسية"
    override val openFullCalendarBtn = "فتح التقويم بالكامل"
    override val setHolidaysBtn = "الأعياد الرسمية"
    override val holidaysDialogDesc = "تفعيل أو إيقاف عرض الأعياد والمناسبات والعطلات الرسمية المصرية (ومناسبات عيد الحب) في التقويم"
    override val callVoiceAnsweredLabel = "مكالمة صوتية"
    override val callVideoAnsweredLabel = "مكالمة فيديو"
    override val callCanceledLabel = "تم إلغاء المكالمة"
    override val callNoAnswerLabel = "مفيش رد"
    override val callMissedLabel = "مكالمة فائتة"
    override val alertSettingsTitle = "إعدادات التنبيهات والإشعارات"
    override val notifyChatLabel = "إشعارات الرسائل والجوابات"
    override val notifyCallsLabel = "تنبيهات المكالمات الواردة"
    override val notifyCalendarLabel = "تذكير المواعيد والأيام المميزة"
    override val notifyHeartLabel = "تنبيهات نبضة القلب والشريك"
    override val enableLoginAlertLabel = "تنبيه دخول المتصفح"
    override val enableLoginAlertDesc = "يبعتلك إشعار فوراً لو في متصفح أو جهاز جديد فتح حسابك"
    override val appSoundsMusicTitle = "أصوات التطبيق والموسيقى"
    override val appSoundsMusicSubtitle = "المؤثرات الصوتية وموسيقى الخلفية"
    override val testSoundBtn = "تجربة الصوت"
    override val soundEffectsLabel = "المؤثرات الصوتية"
    override val soundEffectsDesc = "تشغيل أصوات تفاعلية لطيفة للأزرار والرسائل والإشعارات"
    override val appMusicLabel = "موسيقى التطبيق"
    override val appMusicDesc = "موسيقى خلفية هادية تتشغل جوه التطبيق"
    override val appMusicDialogTitle = "اختار موسيقى التطبيق"
    override val appMusicOffLabel = "غير مفعلة"
    override val registeredDateLabel = "تاريخ التسجيل"
    override val lastAccessDateLabel = "آخر دخول"
    override val callLogBtn = "سجل المكالمات"
    override val noCallLogsMsg = "مفيش مكالمات مسجلة لسه"
    override val deleteConfirmTitle = "تأكيد الحذف"
    override val deleteCalendarItemConfirmBody = "متأكد إنك عايز تحذف العنصر ده؟"
    override val deleteCallLogsConfirmBody = "متأكد إنك عايز تحذف المكالمات المحددة من السجل؟"
    override val editAction = "تعديل"
    override val editedLabel = "معدلة"
    override val editingMessageHint = "تعديل الرسالة..."
    override val onlineLabel = "متصل"
    override val offlineLabel = "غير متصل"
    override val typingNowLabel = "يكتب الآن..."
    override val webServerRunningNotifTitle = "خادم التطبيق يعمل الان"
    override val webServerRunningNotifBody = "تقدر تفتح بيننا من المتصفح على نفس الشبكة أو ZeroTier"
    override val floatingHeartsToggleLabel = "تفعيل القلوب المتحركة"
    override val chooseCallTypeTitle = "اختار نوع المكالمة"
    override val screenShareBtn = "مشاركة الشاشة"
    override val stopScreenShareBtn = "إيقاف مشاركة الشاشة"
    override val screenShareConfirmTitle = "مشاركة الشاشة"
    override val screenShareConfirmBody = "شريكك هيشوف محتوى شاشتك أثناء المكالمة. متأكد إنك عايز تبدأ مشاركة الشاشة؟"
    override val screenShareActiveLabel = "مشاركة الشاشة شغالة"
    override val customRingtoneLabel = "نغمة الرنين المخصصة"
    override val chooseRingtoneBtn = "اختيار نغمة من الجهاز"
    override val resetRingtoneBtn = "الرجوع للنغمة الافتراضية"
    override val defaultRingtoneLabel = "النغمة الافتراضية"
    override val voiceSlideUpCancelHint = "اسحب لفوق للإلغاء"
    override val voiceRecordingCanceledMsg = "تم إلغاء التسجيل"
    override val displayPrefsTitle = "تفضيلات العرض"
    override val stickersToolLabel = "ملصقات"
    override val zodiacSignLabel = "البرج"
    override val sendPhotosAndVideosBtn = "إرسال صور وفيديوهات"
    override val batchMediaComposerTitle = "تجهيز الصور والفيديوهات"
    override val batchCaptionHint = "اكتب رسالة تظهر مع الصور..."
    override val editPhotoBtn = "تعديل الصورة"
    override val addMoreMediaBtn = "إضافة المزيد"
    override val sendBtn = "إرسال"
    override val batchMediaViewerTitle = "الصور والفيديوهات"
    override val longPressToSelectHint = "اضغط مطولاً للتحديد، أو اضغط للعرض بالحجم الكامل"
    override val deleteSelectedBtn = "حذف المحدد"
    override val deleteBatchConfirmBody = "متأكد إنك عايز تحذف العناصر المحددة؟"
    override val settingsTitle = "الإعدادات"
    override val selectBtn = "تحديد"
    override val selectAllBtn = "تحديد الكل"
    override val clearSelectionBtn = "إلغاء التحديد"
    override val staticStickersTab = "ثابتة"
    override val animatedStickersTab = "متحركة"
    override val dragToDeleteHint = "اسحب هنا للحذف"
    override val deleteMemoryConfirmBody = "متأكد إنك عايز تحذف الذكرى دي؟"
    override val deleteNoteConfirmBody = "متأكد إنك عايز تحذف الملاحظة دي؟"
    override val deleteAlbumConfirmBody = "متأكد إنك عايز تحذف الألبوم ده؟ الصور هتفضل في الصور العامة."
    override val deleteLetterConfirmBody = "متأكد إنك عايز تحذف جواب الحب ده؟"
    override val deleteSelectedMemoriesConfirmBody = "متأكد إنك عايز تحذف الذكريات المحددة؟"
    override val deleteSelectedAlbumsConfirmBody = "متأكد إنك عايز تحذف الألبومات المحددة؟ الصور هتفضل في الصور العامة."
    override val deleteSelectedNotesConfirmBody = "متأكد إنك عايز تحذف الملاحظات المحددة؟"
    override val deleteSelectedLettersConfirmBody = "متأكد إنك عايز تحذف جوابات الحب المحددة؟"
    override val deleteNotificationsConfirmBody = "متأكد إنك عايز تحذف الإشعارات المحددة؟"
    override val clearAllNotificationsConfirmBody = "متأكد إنك عايز تمسح كل الإشعارات؟"
    override val deleteCoverConfirmBody = "متأكد إنك عايز تحذف الصورة دي من الشاشة الرئيسية؟"
    override val resetCoverConfirmBody = "متأكد إنك عايز ترجع الخلفية الأصلية وتمسح صور الشاشة الرئيسية؟"
    override val deleteSocialLinkConfirmBody = "متأكد إنك عايز تحذف رابط التواصل ده؟"
    override val deleteMessageConfirmBody = "متأكد إنك عايز تحذف الرسالة دي؟"
    override val saveBtn = "حفظ"
    override val cancelBtn = "إلغاء"
    override val closeBtn = "إغلاق"
    override val deleteBtn = "حذف"
    override val aboutAppTitle = "عن التطبيق"
    override val aboutAppSubtitle = "اسم التطبيق ورقم الإصدار"
    override val aboutAppDescription = welcomeSubtitle
    override val versionLabel = "الإصدار"
    override val pickMediaBtn = "صور وفيديوهات"
    override val editOrAddPhotoTitle = "إضافة الصورة"
    override val editOrAddPhotoBody = "عايز تعدل الصورة الأول ولا تضيفها على طول بدون تعديل؟"
    override val editPhotoChoiceBtn = "تعديلها"
    override val addWithoutEditBtn = "إضافة بدون تعديل"
    override val chooseAlbumTitle = "اختار الألبوم"
    override val addToAlbumBtn = "إضافة لألبوم"
    override val removeFromAlbumSelectedBtn = "إزالة من الألبوم"
    override val commentMemoryBtn = "التعليق على الذكرى"
    override val addFromPhotosBtn = "من الصور والفيديوهات"
    override val videoSpeedLabel = "السرعة"
    override val videoLoopLabel = "تكرار مستمر"
    override val openExternalLinkTitle = "تنبيه قبل فتح الرابط"
    override val openExternalLinkWarning = "الرابط ده هيخرجك بره التطبيق لمتصفح الهاتف. خلي بالك ومتفتحش روابط مش موثوقة عشان تحمي نفسك من مواقع التصيد والاختراق. متأكد إنك عايز تفتح الرابط؟"
    override val openInBrowserBtn = "فتح الرابط"
    override val themeCalmGroup = "هادئ ومريح"
    override val themeRomanticGroup = "رومانسي"
    override val themeSubAuto = "تلقائي"
    override val themeSubLight = "فاتح"
    override val themeSubDark = "غامق"
    override val themeRomanticAuto = "تلقائي (رومانسي)"
    override val familyResourcesTitle = "موارد لبناء الاسرة المصرية"
    override val familyResourcesSubtitle = "منصات موثوقة لبناء وتنمية الأسرة المصرية"
    override val mawaddaTitle = "مبادرة مودة"
    override val mawaddaSubtitle = "الموقع الرسمي لمبادرة مودة للوعي الأسري"
    override val almentorTitle = "المنتور"
    override val almentorSubtitle = "دورات ومحتوى العلاقات الأسرية على المنتور"
    override val sakanTitle = "سكن للإرشاد الأسري"
    override val sakanSubtitle = "منصة دار الإفتاء المصرية للإرشاد الأسري وبناء بيت مستقر"
    override val addPhotosTitle = "صور"
    override val addVideosTitle = "فيديوهات"
    override val addPhotosAndVideosTitle = "صور وفيديوهات"
    override val textBorderFrameLabel = "إطار دائرى للنص"
    override val textBorderColorLabel = "لون الإطار"
    override val manageBrowserSessionsTitle = "إدارة جلسات المتصفح"
    override val privateRelayTitle = "الوسيط الخاص (اختياري)"
    override val privateRelaySubtitle = "تسليم الرسائل لو الشريك أو الموبايل مقفولين"
    override val privateRelayDesc = "مقفول افتراضياً. لو شغّلت وسيطك الخاص على كمبيوتر أو سيرفر/ZeroTier، كل رسالة بتتختم بمفتاح مؤقت هجين (ML-KEM-768 + X25519 + C4V3) وتوصل مشفّرة 100% ومبيقدرش يقرأ حرف واحد أو يعرف مفاتيحكم."
    override val privateRelayToggleLabel = "تفعيل الوسيط الخاص (اختياري)"
    override val privateRelayUrlLabel = "رابط الوسيط الخاص (HTTP / HTTPS)"
    override val privateRelayUrlHint = "مثال: https://relay.mydomain.com أو http://10.147.20.10:8787"
    override val privateRelayTokenLabel = "كلمة مرور / توكن الوسيط (اختياري)"
    override val privateRelayTokenHint = "اختياري — بيتحفظ مشفّر جوه أمان الجهاز"
    override val privateRelayTestBtn = "اختبار الاتصال"
    override val privateRelayTestingLabel = "جاري الفحص..."
    override val privateRelayInvalidUrlMsg = "اكتب رابط صحيح يبدأ بـ https:// (أو http:// للشبكة المحلية / ZeroTier فقط) وبدون رموز إضافية"
    override val privateRelayTestOkPrefix = "الوسيط شغال ومتصل ✓"
    override val privateRelayTestFailPrefix = "تعذر الاتصال بالوسيط:"
    override val privateRelaySavedMsg = "تم حفظ إعدادات الوسيط الخاص ✓"
    override val privateRelayViewScriptBtn = "كود تشغيل الوسيط الخاص (Node.js)"
    override val privateRelayScriptDialogTitle = "كود خادم الوسيط الخاص"
    override val privateRelayScriptDialogNote = "شغّل الملف ده على جهازك أو VPS أو ZeroTier مع تفعيل HTTPS أو شبكة ZeroTier المشفّرة:"
    override val privateRelayCopyScriptBtn = "نسخ الكود"
    override val privateRelayScriptCopiedMsg = "تم نسخ كود الوسيط الخاص ✓"
}

object EnglishStrings : AppStrings {
    override val appName = "Baynana"
    override val tagline = "Your private encrypted space, zero internet"
    override val navHome = "Home"
    override val navChat = "Chat"
    override val navMemories = "Memories"
    override val navCalendar = "Calendar"
    override val navProfile = "My Account"
    override val welcomeTitle = "Relationship App"
    override val welcomeTitleAccent = "for Couples"
    override val welcomeSubtitle = "Baynana is a mobile app for couples in love!\nChat, photos & schedules in a space just\u00A0for\u00A0two.\nStart now and collect all your moments together."
    override val nextBtn = "Next"
    override val yourNameLabel = "Your name"
    override val myNicknameLabel = "Nickname (optional)"
    override val startSpaceBtn = "Create Your Space"
    override val tourFeaturesBtn = "Tour App Features"
    override val startChoiceTitle = "Ready to Start Your Space?"
    override val startChoiceSubtitle = "Set up a new profile or import your saved app data backup (.baynana)"
    override val setupProfileOptionBtn = "Set Up Your Profile"
    override val importAppDataBtn = "Import App Data (.baynana)"
    override val importInvalidExtMsg = "Please select a backup file with the .baynana extension"
    override val setupProfileTitle = "Set Up Your Profile"
    override val profileSetupRequiredHint = "Please enter your name, birthday, and photo before continuing"
    override val ageLabel = "Your age"
    override val birthdayLabel = "Birthday"
    override val governorateLabel = "Governorate"
    override val cityLabel = "City"
    override val uploadPhotoOriginalBtn = "Upload Profile Photo (Original Quality)"
    override val doneBtn = "Done"
    override val unlockTitle = "Baynana is Locked"
    override val enterPinHint = "Enter your 4–6 digit PIN"
    override val unlockBtn = "Unlock"
    override val useBiometricBtn = "Unlock with Biometrics"
    override val wrongPinMsg = "Incorrect PIN, please try again"
    override val connectPartner = "Pair Partner"
    override val pairedSuccessTitle = "Connected!"
    override val pairedSuccessSubtitle = "Your private encrypted space is now paired together 💞"
    override val connectedViaWifi = "Connected over Encrypted Channel"
    override val offlineQueueMode = "Currently offline — changes queue securely & sync when connected"
    override val e2eeVerifiedBadge = "Post-Quantum End-to-End Encryption"
    override val wifiLanTab = "Wi-Fi"
    override val zeroTierTab = "ZeroTier"
    override val qrTab = "QR Code"
    override val scanPeersBtn = "Scan Nearby Devices"
    override val manualConnectTitle = "Remote Connect via ZeroTier One"
    override val zeroTierMyAddressLabel = "Your ZeroTier One Address:"
    override val zeroTierHintDesc = "Connect both phones to the same ZeroTier One network, then enter your partner's ZeroTier IP and port to connect over the internet."
    override val ipAddressHint = "Partner ZeroTier IP (e.g. 10.147.20.5)"
    override val portHint = "Port"
    override val connectBtn = "Connect"
    override val disconnectSessionBtn = "Disconnect Session"
    override val myQrTitle = "Your Pairing QR Code"
    override val scanPartnerQrBtn = "Scan Partner's QR Code"
    override val sasVerifyTitle = "15-Digit E2EE Verification"
    override val sasVerifyBody = "Share your 15-digit code and enter your partner's 15-digit code below to verify encryption:"
    override val my15CodeLabel = "Your 15-Digit Code"
    override val enterPartner15CodeLabel = "Enter Partner's 15-Digit Code"
    override val verifyPairBtn = "Verify & Open Home"
    override val wrong15CodeMsg = "Partner code does not match — please double check"
    override val sasReject = "Reject"
    override val noPeersFound = "No nearby LAN devices found yet. Use Direct Pairing Code below or connect remotely via ZeroTier."
    override val copiedToClipboardMsg = "Code copied to clipboard ✓"
    override val tapCodeToCopyHint = "Tap code once to copy automatically"
    override val pairingCodeTitle = "Direct Pairing Code"
    override val pairingCodeInputHint = "Paste partner's pairing code or IP:Port"
    override val connectByCodeBtn = "Connect by Code"
    override val disconnectPartnerBtn = "Disconnect from Partner"
    override val partnerDisconnectedTitle = "Partner Disconnected"
    override val partnerDisconnectedBody = "Your partner ended the link. Keep your local data in the same format or wipe everything?"
    override val keepDataSameFormatBtn = "Keep Data & Return to Pairing"
    override val wipeAllDataNowBtn = "Delete All App Data"
    override val savePhotoBtn = "Save Photo"
    override val savePhotoConfirmTitle = "Save Photo"
    override val savePhotoConfirmBody = "Do you want to save this photo in original quality to your gallery?"
    override val photoSavedMsg = "Photo saved to Gallery ✓"
    override val photoSaveFailedMsg = "Could not save photo"
    override val saveQrBtn = "Save QR Code"
    override val qrSavedMsg = "QR Code saved to Gallery ✓"
    override val uploadQrImageBtn = "Upload QR Image"
    override val qrNotFoundInImageMsg = "No readable QR code found in this image"
    override val partnerNotConnectedCallMsg = "Partner is not connected right now — open Baynana on both phones over Wi-Fi or ZeroTier"
    override val homeGreetingDefault = "Our Cozy Space"
    override val togetherForDays = "Together for"
    override val togetherOneDayLabel = "Together for 1 day"
    override val daysLeftPrefix = "In"
    override val dayLabel = "days"
    override val sendHeartPulse = "Send Heart Pulse"
    override val loveYouLotsBtn = "Love you lots!"
    override val loveLettersBtn = "Love Letters"
    override val freeVoiceCallBtn = "Free Voice Call"
    override val notificationsBtn = "Notifications"
    override val customizeHomeBtn = "Decorate Home"
    override val resetHomeBtn = "Reset Cover"
    override val pickCoverPhoto = "Add Cover Photos"
    override val coverGalleryTitle = "Home Cover Photos"
    override val coverModeAuto25s = "Auto-change every 25s"
    override val coverModeSwipe = "Swipe Left & Right"
    override val tapPhotoToEditHint = "Tap any photo for options, or long-press to select"
    override val exitShowcaseBtn = "Exit"
    override val exitAppTitle = "Exit App"
    override val exitAppBody = "Are you sure you want to exit Baynana?"
    override val exitAppConfirmBtn = "Exit"
    override val statusMoodTitle = "Mood & Weather"
    override val partnerOfflineNotice = "Partner offline — showing last synced status"
    override val recentActivityTitle = "Activity & Notifications"
    override val clearAll = "Clear All"
    override val typeMessageHint = "Write a message to your partner..."
    override val searchChatHint = "Search messages..."
    override val searchByDate = "Search by Date"
    override val clearSearch = "Clear"
    override val stickersAndEmojis = "Stickers & Emojis"
    override val gifSelfieBtn = "GIF Selfie"
    override val gifFilterWarmRose = "Warm Rose"
    override val gifFilterGoldenHour = "Golden Hour"
    override val gifFilterSoftCream = "Soft Cream"
    override val gifCapturing = "Capturing..."
    override val sendLoveToChatBtn = "Love you lots!"
    override val favoritesTab = "Favorites"
    override val recordVoiceHint = "Tap to record voice note"
    override val walkieTalkieMode = "Walkie-Talkie Quick Mode"
    override val sendFileBtn = "Send File"
    override val sendVideoBtn = "Send Video"
    override val stickerSuggestionsLabel = "Auto Sticker Suggestions"
    override val stickerSuggestionsDesc = "Suggest matching stickers automatically while typing"
    override val recalledPlaceholder = "This message was deleted"
    override val recallForBoth = "Delete for Both"
    override val deleteForMe = "Delete for Me"
    override val replyAction = "Reply"
    override val selectMessageAction = "Select Message"
    override val selectAllAction = "Select All"
    override val copyAction = "Copy Message"
    override val copySelectedAction = "Copy Selected"
    override val saveFavorite = "Add to Favorites"
    override val removeFavorite = "Remove from Favorites"
    override val noFavoritesChatMsg = "No favorite messages yet"
    override val emptyChatTitle = "Your private chat awaits"
    override val emptyChatBody = "Send an encrypted message, animated sticker, GIF selfie, or voice note."
    override val videoCallBtn = "Video Call"
    override val callConnectingLabel = "Connecting..."
    override val callRingingLabel = "Ringing..."
    override val callRingingIn = "Incoming encrypted voice call"
    override val callRingingVideoIn = "Incoming encrypted video call"
    override val callActive = "Encrypted voice call active"
    override val callVideoActive = "Encrypted video call active"
    override val answerCall = "Answer"
    override val endCall = "End Call"
    override val muteMic = "Mute"
    override val speakerOn = "Speaker"
    override val toggleVideoLabel = "Camera"
    override val switchCameraLabel = "Switch Camera"
    override val loveLettersTitle = "Love Letters"
    override val writeLoveLetter = "Write a Love Letter"
    override val letterTitleHint = "Letter title"
    override val letterBodyHint = "Pour your heart out..."
    override val stationeryLabel = "Stationery Theme"
    override val backgroundMusicLabel = "Ambient Background Music"
    override val scheduleDeliveryLabel = "Delivery Schedule"
    override val deliverNow = "Open Immediately"
    override val deliverLater1Hr = "In 1 Hour"
    override val deliverTomorrow = "Tomorrow Morning"
    override val deliverIn3Days = "In 3 Days"
    override val deliverIn7Days = "In 7 Days"
    override val deliverIn10Days = "In 10 Days"
    override val sendLetterBtn = "Send Love Letter"
    override val scheduledLockedPrefix = "Scheduled letter — unlocks on"
    override val emptyLettersBody = "No love letters yet. Surprise your partner with a letter and gentle music!"
    override val storyTab = "Photos & Videos"
    override val albumsTab = "Albums"
    override val notesTab = "Notes"
    override val gridViewLabel = "Grid"
    override val listViewLabel = "List"
    override val createAlbumBtn = "Create Album"
    override val editAlbumTitle = "Edit Album"
    override val deleteAlbumAction = "Delete Album"
    override val albumCoverLabel = "Change Cover Photo"
    override val addPhotosToAlbumBtn = "Add Photos to Album"
    override val removeFromAlbumBtn = "Remove from Album"
    override val smartFavoritesAlbum = "Favorites"
    override val smartPhotosAlbum = "Photos"
    override val smartVideosAlbum = "Videos"
    override val smartNotesAlbum = "Notes"
    override val addPhotoBtn = "Add Photo"
    override val addVideoBtn = "Add Video"
    override val downloadAllPhotosBtn = "Save All"
    override val albumNameHint = "Album folder (e.g. Dates)"
    override val photoCaptionHint = "Write a caption..."
    override val editMemoryTitle = "Edit Memory"
    override val writeNoteBtn = "New Note"
    override val editNoteAction = "Edit Note"
    override val addToFavoritesAction = "Add to Favorites"
    override val removeFromFavoritesAction = "Remove from Favorites"
    override val writeAloneMode = "Write Alone (Partner reads only)"
    override val writeTogetherMode = "Write Together (Shared edits)"
    override val changeMemoryDateBtn = "Change Memory Date"
    override val saveDraftBtn = "Save Draft"
    override val publishNoteBtn = "Save & Share"
    override val draftBadge = "Draft"
    override val emptyMemoriesBody = "Your story timeline is ready for its first photo or video."
    override val emptyNotesBody = "Save shared lists, wishes, or personal thoughts here."
    override val redoBtn = "Redo"
    override val locationStickerBtn = "Location"
    override val brushSizeLabel = "Brush Size"
    override val fontStyleLabel = "Font Style"
    override val textOutlineLabel = "Text Outline"
    override val locationPickerTitle = "Add Location"
    override val customLocationHint = "Type place or city..."
    override val eventsTab = "Events"
    override val specialDaysTab = "Special Days"
    override val addCalendarItem = "Add Event or Special Day"
    override val addEventTitle = "Add Event"
    override val addSpecialDayTitle = "Add Special Day"
    override val eventTitleHint = "Title (e.g. Anniversary, Coffee Date)"
    override val eventNotesHint = "Notes..."
    override val eventTimeLabel = "Event Time"
    override val todayCountdownLabel = "Today! 🎉"
    override val countFromDayOneLabel = "Count start date as Day 1"
    override val repeatAnnuallyLabel = "Repeat every year (Countdown)"
    override val pinToHomeLabel = "Display on Home Screen"
    override val alertLabel = "Reminder"
    override val alertNone = "None"
    override val alertAtTime = "At time"
    override val alert1Hour = "1 hour before"
    override val alert1Day = "1 day before"
    override val exportToPhoneCal = "Export to Phone Calendar"
    override val milestone100Days = "100-Day Milestones"
    override val profileTitle = "My Account & Settings"
    override val editProfileBtn = "Edit Profile"
    override val statusMessageLabel = "Status Message"
    override val statusMessageHint = "Write a short status for your partner..."
    override val genderLabel = "Gender"
    override val genderMale = "Male"
    override val genderFemale = "Female"
    override val socialLinksTitle = "Social Media Links"
    override val addSocialLinkBtn = "Add Social Link"
    override val platformHint = "Select Platform"
    override val handleUrlHint = "Username or URL"
    override val themeModeTitle = "Appearance"
    override val themeAuto = "Auto"
    override val themeLight = "Calm Light"
    override val themeDark = "Cozy Dark"
    override val themeRomanticDay = "Romantic Day"
    override val themeBurgundy = "Romantic Night"
    override val languageTitle = "Language"
    override val langAuto = "Auto"
    override val langArEg = "العامية المصرية"
    override val langEn = "English"
    override val securityPrivacyTitle = "Security & Privacy"
    override val enablePinLock = "App Lock PIN"
    override val enableBiometric = "Biometric Unlock"
    override val setPinPrompt = "Set a 4–6 digit PIN"
    override val deviceInfoBtn = "Paired Device & Key Info"
    override val backupRestoreTitle = "App Data Export & Encrypted Backup"
    override val backupRestoreSubtitle = "Export & import full chat history & app data"
    override val backupIncludesAllDesc = "Includes all encrypted chat messages & media, memories & albums, notes, calendar events, love letters, and profile data in one .baynana file."
    override val exportBackupBtn = "Export App Data (.baynana)"
    override val restoreBackupBtn = "Import App Data (.baynana)"
    override val backupPasswordHint = "Backup password"
    override val confirmPasswordHint = "Confirm backup password"
    override val passwordsMismatchErr = "Passwords do not match"
    override val backupPasswordCreateDesc = "Create a password to encrypt your .baynana backup file — you'll need it when importing your data."
    override val backupPasswordEnterDesc = "Enter the password you created when exporting this .baynana file to decrypt and restore your data."
    override val backupPasswordTooShortErr = "Password must be at least 4 characters"
    override val backupEncryptSaveBtn = "Encrypt & Save"
    override val backupDecryptRestoreBtn = "Decrypt & Import"
    override val unpairKeepDataBtn = "Disconnect from Partner"
    override val disconnectDialogBody = "Choose how to disconnect your device from your partner:"
    override val disconnectKeepDataGoPairingBtn = "Disconnect, Keep Data & Return to Pairing"
    override val disconnectDeleteAllDataBtn = "Disconnect & Delete All App Data"
    override val webAccessTitle = "Baynana Web"
    override val webAccessDesc = "Enable this to open Baynana Web on your PC or any browser over local Wi-Fi or ZeroTier after your approval + a 5-digit one-time code."
    override val webAccessToggleLabel = "Enable Baynana Web"
    override val webAccessWifiUrlLabel = "Local Wi-Fi URL:"
    override val webAccessZeroTierUrlLabel = "ZeroTier Remote URL:"
    override val webAccessOpenBrowserBtn = "Open in Browser"
    override val webAccessActiveSessionsPrefix = "Active browser sessions:"
    override val webAccessRevokeBtn = "Revoke All Browser Sessions"
    override val webAccessApprovalTitle = "Baynana Web Request"
    override val webAccessApprovalBodyPrefix = "A browser is requesting access to Baynana from:"
    override val webAccessApproveBtn = "Approve & Show Code"
    override val webAccessRejectBtn = "Reject"
    override val webAccessCodeTitle = "5-Digit Browser Code"
    override val webAccessCodeBody = "Enter this one-time code in your browser within 3 minutes:"
    override val trustedBrowsersTitle = "Connected Browsers & Devices"
    override val removeTrustedBrowserConfirm = "Disconnect this browser device?"
    override val scanBrowserQrBtn = "Scan Browser QR"
    override val noTrustedBrowsersMsg = "No connected browsers yet"
    override val lessThanOneDayLabel = "Less than a day"
    override val callEndedMsg = "Call ended"
    override val partnerCustomNicknameLabel = "Partner's Nickname (optional)"
    override val statusEmojiLabel = "Status Emoji"
    override val wrongPinLockedPrefix = "Too many tries — wait:"
    override val emptyHomeCoverPrompt = "This Home screen is shared with your partner — tap to add a photo of the two of you"
    override val homeSpecialDayPickerTitle = "Home Special Day"
    override val homeSpecialDayPickerSubtitle = "Select a special day to display its counter on Home, or add a new one"
    override val pinSpecialDayForHomeBtn = "Show on Home"
    override val openFullCalendarBtn = "Open Full Calendar"
    override val setHolidaysBtn = "Official Holidays"
    override val holidaysDialogDesc = "Show or hide official Egyptian holidays & Valentine's occasions on your calendar"
    override val callVoiceAnsweredLabel = "Voice Call"
    override val callVideoAnsweredLabel = "Video Call"
    override val callCanceledLabel = "Canceled"
    override val callNoAnswerLabel = "No answer"
    override val callMissedLabel = "Missed call"
    override val alertSettingsTitle = "Alert & Notification Settings"
    override val notifyChatLabel = "Messages & Love Letters"
    override val notifyCallsLabel = "Incoming Calls"
    override val notifyCalendarLabel = "Calendar & Special Day Alerts"
    override val notifyHeartLabel = "Heart Pulse & Partner Activity"
    override val enableLoginAlertLabel = "Enable Login Alert"
    override val enableLoginAlertDesc = "Notify me immediately whenever a new browser logs into Baynana"
    override val appSoundsMusicTitle = "App Sounds & Music"
    override val appSoundsMusicSubtitle = "Sound effects & background music"
    override val testSoundBtn = "Test Sound"
    override val soundEffectsLabel = "Sound Effects"
    override val soundEffectsDesc = "Play subtle interactive tones for buttons, messages, and alerts"
    override val appMusicLabel = "App Music"
    override val appMusicDesc = "Soft background music while using the app"
    override val appMusicDialogTitle = "Choose App Music"
    override val appMusicOffLabel = "Off"
    override val registeredDateLabel = "Registered"
    override val lastAccessDateLabel = "Last Access"
    override val callLogBtn = "Call Log"
    override val noCallLogsMsg = "No calls recorded yet"
    override val deleteConfirmTitle = "Confirm Delete"
    override val deleteCalendarItemConfirmBody = "Are you sure you want to delete this item?"
    override val deleteCallLogsConfirmBody = "Are you sure you want to delete the selected calls?"
    override val editAction = "Edit"
    override val editedLabel = "Edited"
    override val editingMessageHint = "Edit message..."
    override val onlineLabel = "Online"
    override val offlineLabel = "Offline"
    override val typingNowLabel = "Typing..."
    override val webServerRunningNotifTitle = "Baynana web server is running"
    override val webServerRunningNotifBody = "Browser access is active on local Wi-Fi or ZeroTier"
    override val floatingHeartsToggleLabel = "Enable Floating Hearts"
    override val chooseCallTypeTitle = "Choose Call Type"
    override val screenShareBtn = "Share Screen"
    override val stopScreenShareBtn = "Stop Sharing"
    override val screenShareConfirmTitle = "Share Your Screen"
    override val screenShareConfirmBody = "Your partner will see your screen during the call. Start screen sharing?"
    override val screenShareActiveLabel = "Screen Sharing Active"
    override val customRingtoneLabel = "Custom Ringtone"
    override val chooseRingtoneBtn = "Choose Audio File"
    override val resetRingtoneBtn = "Reset to Default"
    override val defaultRingtoneLabel = "Default Ringtone"
    override val voiceSlideUpCancelHint = "Slide up to cancel"
    override val voiceRecordingCanceledMsg = "Recording canceled"
    override val displayPrefsTitle = "Display Preferences"
    override val stickersToolLabel = "Stickers"
    override val zodiacSignLabel = "Zodiac"
    override val sendPhotosAndVideosBtn = "Send Photos & Videos"
    override val batchMediaComposerTitle = "Send Photos & Videos"
    override val batchCaptionHint = "Write a message for these photos..."
    override val editPhotoBtn = "Edit Photo"
    override val addMoreMediaBtn = "Add More"
    override val sendBtn = "Send"
    override val batchMediaViewerTitle = "Photos & Videos"
    override val longPressToSelectHint = "Long-press to select, or tap to open full size"
    override val deleteSelectedBtn = "Delete Selected"
    override val deleteBatchConfirmBody = "Delete the selected items?"
    override val settingsTitle = "Settings"
    override val selectBtn = "Select"
    override val selectAllBtn = "Select All"
    override val clearSelectionBtn = "Clear Selection"
    override val staticStickersTab = "Static"
    override val animatedStickersTab = "Animated"
    override val dragToDeleteHint = "Drop here to delete"
    override val deleteMemoryConfirmBody = "Are you sure you want to delete this memory?"
    override val deleteNoteConfirmBody = "Are you sure you want to delete this note?"
    override val deleteAlbumConfirmBody = "Delete this album? Its photos will stay in Photos."
    override val deleteLetterConfirmBody = "Are you sure you want to delete this love letter?"
    override val deleteSelectedMemoriesConfirmBody = "Are you sure you want to delete the selected memories?"
    override val deleteSelectedAlbumsConfirmBody = "Delete the selected albums? Their photos will stay in Photos."
    override val deleteSelectedNotesConfirmBody = "Are you sure you want to delete the selected notes?"
    override val deleteSelectedLettersConfirmBody = "Are you sure you want to delete the selected love letters?"
    override val deleteNotificationsConfirmBody = "Are you sure you want to delete the selected notifications?"
    override val clearAllNotificationsConfirmBody = "Are you sure you want to clear all notifications?"
    override val deleteCoverConfirmBody = "Remove this photo from the Home Screen?"
    override val resetCoverConfirmBody = "Reset the Home Screen to the default background?"
    override val deleteSocialLinkConfirmBody = "Remove this social link?"
    override val deleteMessageConfirmBody = "Are you sure you want to delete this message?"
    override val saveBtn = "Save"
    override val cancelBtn = "Cancel"
    override val closeBtn = "Close"
    override val deleteBtn = "Delete"
    override val aboutAppTitle = "About App"
    override val aboutAppSubtitle = "App name and version"
    override val aboutAppDescription = welcomeSubtitle
    override val versionLabel = "Version"
    override val pickMediaBtn = "Photos & Videos"
    override val editOrAddPhotoTitle = "Add Photo"
    override val editOrAddPhotoBody = "Would you like to edit this photo first or add it without editing?"
    override val editPhotoChoiceBtn = "Edit Photo"
    override val addWithoutEditBtn = "Add As-Is"
    override val chooseAlbumTitle = "Choose Album"
    override val addToAlbumBtn = "Add to Album"
    override val removeFromAlbumSelectedBtn = "Remove"
    override val commentMemoryBtn = "Comment"
    override val addFromPhotosBtn = "Photos & Videos"
    override val videoSpeedLabel = "Speed"
    override val videoLoopLabel = "Loop"
    override val openExternalLinkTitle = "External Link Warning"
    override val openExternalLinkWarning = "This link will open in your phone's browser. Avoid untrusted or suspicious links to stay safe from phishing sites. Continue?"
    override val openInBrowserBtn = "Open Link"
    override val themeCalmGroup = "Calm & Comfortable"
    override val themeRomanticGroup = "Romantic"
    override val themeSubAuto = "Auto"
    override val themeSubLight = "Light"
    override val themeSubDark = "Dark"
    override val themeRomanticAuto = "Auto (Romantic)"
    override val familyResourcesTitle = "Egyptian Family Resources"
    override val familyResourcesSubtitle = "Trusted guides for Egyptian family wellbeing"
    override val mawaddaTitle = "Mawadda Initiative"
    override val mawaddaSubtitle = "Official Mawadda family awareness platform"
    override val almentorTitle = "Almentor"
    override val almentorSubtitle = "Family & relationships courses on Almentor"
    override val sakanTitle = "Sakan Family Guidance"
    override val sakanSubtitle = "Egypt's Dar Al-Ifta family counseling & guidance platform"
    override val addPhotosTitle = "Photos"
    override val addVideosTitle = "Videos"
    override val addPhotosAndVideosTitle = "Photos & Videos"
    override val textBorderFrameLabel = "Rounded Border Frame"
    override val textBorderColorLabel = "Border Color"
    override val manageBrowserSessionsTitle = "Manage Browser Sessions"
    override val privateRelayTitle = "Private Relay (Optional)"
    override val privateRelaySubtitle = "Deliver messages even while partner or phone is off"
    override val privateRelayDesc = "Disabled by default. If you self-host a private relay on your PC, VPS, or ZeroTier node, every envelope is sealed with ephemeral hybrid PQ keys (ML-KEM-768 + X25519 + C4V3) — your relay can never read plain text or keys."
    override val privateRelayToggleLabel = "Enable Private Relay (Optional)"
    override val privateRelayUrlLabel = "Private Relay URL (HTTP / HTTPS)"
    override val privateRelayUrlHint = "e.g. https://relay.example.com or http://10.147.20.10:8787"
    override val privateRelayTokenLabel = "Relay Auth Token (Optional)"
    override val privateRelayTokenHint = "Optional — stored Keystore-wrapped on device"
    override val privateRelayTestBtn = "Test Connection"
    override val privateRelayTestingLabel = "Testing..."
    override val privateRelayInvalidUrlMsg = "Enter a valid https:// URL (or http:// for LAN/ZeroTier hosts only)"
    override val privateRelayTestOkPrefix = "Relay reachable ✓"
    override val privateRelayTestFailPrefix = "Relay connection failed:"
    override val privateRelaySavedMsg = "Private Relay settings saved ✓"
    override val privateRelayViewScriptBtn = "View Self-Hosted Relay Code (Node.js)"
    override val privateRelayScriptDialogTitle = "Self-Hosted Relay Script"
    override val privateRelayScriptDialogNote = "Run this zero-dependency script on your PC, VPS, or ZeroTier node (prefer HTTPS or encrypted ZeroTier):"
    override val privateRelayCopyScriptBtn = "Copy Script"
    override val privateRelayScriptCopiedMsg = "Relay script copied to clipboard ✓"
}
