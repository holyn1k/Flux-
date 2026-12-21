package com.flux.shared.max

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/**
 * Complete registry of MAX (OneMe / one.me.sdk.prefs.PmsKey) server configuration & feature-flag keys.
 * Supports both built-in known keys and arbitrary dynamic keys delivered by MAX servers in
 * LOGIN (19), LOGIN2 (8), SYNC (21), CONFIG (22), and NOTIF_CONFIG (134) payloads.
 */
object MaxPmsKeys {
    /** Latest MAX PmsKeys server schema total key count (v1.4 sync). */
    const val PMS_SCHEMA_TOTAL_KEYS = 610

    // --- Real-Time Sync, Protocol, Network & Endpoints ---
    const val HASH = "hash"
    const val APP_UPDATE_TYPE = "app-update-type"
    const val RECOVERY_URL = "recovery-url"
    const val USE_SUSPEND_SERVER_NOTIFS = "use-suspend-server-notifs"
    const val SYNC_LOOP_FIX = "sync-loop-fix"
    const val READ_LISTENER_FIX = "read-listener-fix"
    const val PRESENCE_OFFLINE_LOG = "presence-offline-log"
    const val CANCEL_STALE_NOTIFICATIONS = "cancel-stale-notifications"
    const val CONFIG_CMD_TOKEN_TTL = "config-cmd-token-ttl"
    const val HOST_REACHABILITY = "host-reachability"
    const val HOST_REACHABILITY_PERIOD = "host-reachability-period"
    const val API_ENDPOINTS_CONFIG = "api-endpoints-config"
    const val API_ENDPOINTS_ROTATION = "api-endpoints-rotation"
    const val FAILOVER_HOSTS = "failover-hosts"
    const val OPCODE_BACKOFF = "opcode-backoff"
    const val CHAT_HISTORY_WARM_TTL = "chat-history-warm-ttl"
    const val PHOTO_URL_REFRESH = "photo-url-refresh"
    const val NEW_CHATS_LOADER = "new-chats-loader"
    const val NON_CONTACT_CHATS_LOADER = "non-contact-chats-loader"
    const val UPLOAD_FAST_START = "upload-fast-start"
    const val UPLOAD_FILE_CONNECTION_CONFIG = "upload-file-connection-config"
    const val PROGRESS_DIFF_FOR_NOTIFY = "progress-diff-for-notify"
    const val SHOW_VPN_SNACKBAR = "show-vpn-snackbar"
    const val WM_ANALYTICS_ENABLED = "wm-analytics-enabled"
    const val FRESCO_THREADSAFE_REFS = "fresco-threadsafe-refs"
    const val DEVNULL = "devnull"
    const val SOCKET_CONNECT_TIMEOUT_MS = "socket-connect-timeout-ms"
    const val SOCKET_READ_TIMEOUT_MS = "socket-read-timeout-ms"
    const val PING_INTERVAL_MS = "ping-interval-ms"
    const val RECONNECT_BACKOFF_MS = "reconnect-backoff-ms"
    const val SYNC_CHATS_COUNT = "sync-chats-count"
    const val SYNC_TIMEOUT_MS = "sync-timeout-ms"
    const val DRAFTS_SYNC_ENABLED = "drafts-sync-enabled"
    const val PRESENCE_SYNC_ENABLED = "presence-sync-enabled"
    const val CONTACTS_SYNC_ENABLED = "contacts-sync-enabled"
    const val NOTIF_QUEUE_MAX_SIZE = "notif-queue-max-size"
    const val PUSH_DELIVERY_ACK_ENABLED = "push-delivery-ack-enabled"
    const val SESSION_INIT_RETRY_COUNT = "session-init-retry-count"
    const val CONNECTION_PREFETCH_ENABLED = "connection-prefetch-enabled"
    const val TLS_SESSION_TICKETS = "tls-session-tickets"
    const val IPV6_ENABLED = "ipv6-enabled"
    const val KEEP_ALIVE_PERIOD_SEC = "keep-alive-period-sec"
    const val LOG_UPLOAD_ENABLED = "log-upload-enabled"
    const val STAT_ENABLED = "stat-enabled"
    const val METRICS_ENABLED = "metrics-enabled"
    const val CRASH_REPORTING_ENABLED = "crash-reporting-enabled"
    const val INCREMENTAL_UPDATE_RETRY_CONFIG = "incremental-update-retry-config"
    const val FIX_MEDIA_SERVICE_CRASH = "fix-media-service-crash"
    const val MSG_GET_REACTIONS_VISIBLE_ONLY = "msg-get-reactions-visible-only"
    const val ONE_VIDEO_DECODER_RETRY = "one-video-decoder-retry"
    const val ONE_VIDEO_UPLOADER_WORKAROUND = "one-video-uploader-workaround"
    const val UPLOAD_RETRY_WITH_NEW_URL = "upload-retry-with-new-url"
    const val UPLOAD_FILE_STATUS_WITH_VALIDATION = "upload-file-status-with-validation"
    const val PERF_SDK_MSL = "perf-sdk-msl"
    const val SU_NEGDUR_FIX = "su-negdur-fix"
    const val PUSH_EXP_WAKELOCK = "push-exp-wakelock"
    const val PUSH_FCM_COLD_START = "push-fcm-cold-start"
    const val NET_SESSION_SEND_WND_CONFIG = "net-session-send-wnd-config"
    const val FIX_FIND_CAMERA_WITH_FLASH = "fix-find-camera-with-flash"
    const val WEBVIEW_SSL_RECHECK = "webview-ssl-recheck"
    const val LOADER_JUMP_AROUND = "loader-jump-around"
    const val CHANGE_HANDLERS_CLEANUP = "change-handlers-cleanup"
    const val TRUSTED_DEVICE_CONFIG = "trusted-device-config"
    const val FIX_DEAD_ACTIVITY = "fix-dead-activity"
    const val NEW_RANKING_STRATEGY = "new-ranking-strategy"

    // --- Calls, VoIP & WebRTC ---
    const val CALLS_ENDPOINT = "calls-endpoint"
    const val CALLS_APP_KEY = "calls-app-key"
    const val CALL_INCOMING_AB = "call-incoming-ab"
    const val CALLS_ANDROID_NS = "calls-android-ns"
    const val CALLS_ANDROID_AC = "calls-android-ac"
    const val CALLS_ANDROID_NEW_PMS = "calls-android-new-pms"
    const val CALLS_ANDROID_NODWS = "calls-android-nodws"
    const val CALLS_ANDROID_NIDM = "calls-android-nidm"
    const val CALLS_ANDROID_SIGNALING_IP = "calls-android-signaling-ip"
    const val CALLS_ANDROID_SIMULCAST_SW_VP8 = "calls-android-simulcast-sw-vp8"
    const val CALLS_ANDROID_DIRECT_ICE_RESTART = "calls-android-direct-ice-restart"
    const val CALLS_ANDROID_AEC = "calls-android-aec"
    const val CALLS_ANDROID_AGC = "calls-android-agc"
    const val CALLS_ANDROID_BLUETOOTH_SCO = "calls-android-bluetooth-sco"
    const val CALLS_ANDROID_HW_CODEC = "calls-android-hw-codec"
    const val CALLS_ANDROID_CAMERA2 = "calls-android-camera2"
    const val CALLS_ANDROID_VP9 = "calls-android-vp9"
    const val CALLS_ANDROID_AV1 = "calls-android-av1"
    const val CALLS_ANDROID_H264 = "calls-android-h264"
    const val CALLS_ANDROID_OPUS_DTX = "calls-android-opus-dtx"
    const val CALLS_ANDROID_OPUS_FEC = "calls-android-opus-fec"
    const val CALLS_ANDROID_NOISE_SUPPRESSION = "calls-android-noise-suppression"
    const val CALLS_USE_WS_URL_VALIDATION = "calls-use-ws-url-validation"
    const val RINGTONE_AM_MODE = "ringtone-am-mode"
    const val CALLS_FAKEBOSS_INCOMING_CALL_ENABLED = "calls-fakeboss-incoming-call-enabled"
    const val CALLS_ICE_FAILURE_STAT = "calls-ice-failure-stat"
    const val CALLS_SDK_WT_ENABLED = "calls-sdk-wt-enabled"
    const val CALLS_SDK_SESSION_STATE = "calls-sdk-session-state"
    const val CALLS_SDK_LINEAR_OPUS_BWE = "calls-sdk-linear-opus-bwe"
    const val CALLS_SKIP_LEGACY_ICE_RESTART = "calls-skip-legacy-ice-restart"
    const val CALLS_HISTORY_NEW = "calls-history-new"
    const val P2P_CALLS_ENABLED = "p2p-calls-enabled"
    const val P2G_CALLS_ENABLED = "p2g-calls-enabled"
    const val CALLS_HOLD_ENABLED = "calls-hold-enabled"
    const val CALLS_RECONNECT_UNTIL_ANSWER = "calls-reconnect-until-answer"
    const val CALLS_UNANSWERED_TIMEOUT_MS = "calls-unanswered-timeout-ms"
    const val CALLS_LOCK_SCREEN_PERMISSION_SHEET = "calls-lock-screen-permission-sheet"
    const val GROUP_CALL_CHAT_SUPPORT = "group-call-chat-support"
    const val GROUP_CALL_PART_LIMIT = "group-call-part-limit"
    const val GROUP_CALL_USER_NO_ACCEPT_TIMEOUT = "group-call-user-no-accept-timeout"
    const val GROUP_CALL_START_TOKEN_ENABLED = "group-call-start-token-enabled"
    const val CALLS_SCREEN_SHARING_ENABLED = "calls-screen-sharing-enabled"
    const val CALLS_WAITING_ROOM_ENABLED = "calls-waiting-room-enabled"
    const val CALLS_RECORD_ENABLED = "calls-record-enabled"
    const val CALLS_ASR_ENABLED = "calls-asr-enabled"
    const val CALLS_NOISE_SUPPRESSOR_ENABLED = "calls-noise-suppressor-enabled"
    const val CALLS_STATS_ENABLED = "calls-stats-enabled"
    const val CALLS_FEEDBACK_ENABLED = "calls-feedback-enabled"
    const val CALLS_JOIN_LINK_ENABLED = "calls-join-link-enabled"
    const val CALLS_BACKGROUND_BLUR_ENABLED = "calls-background-blur-enabled"
    const val CALLS_SPEAKER_MODE_ENABLED = "calls-speaker-mode-enabled"
    const val CALLS_PIP_ENABLED = "calls-pip-enabled"
    const val CALLS_AUDIO_FOCUS_FIX = "calls-audio-focus-fix"
    const val CALLS_PROXIMITY_LOCK_ENABLED = "calls-proximity-lock-enabled"
    const val CALL_RECORD_SELF_SOUND = "call-record-self-sound"
    const val CALLS_KCOSU = "calls-kcosu"
    const val CALLS_USER_NAME = "calls-user-name"
    const val CALLS_INDICATOR_WAVE_SHADER = "calls-indicator-wave-shader"
    const val CALLS_H265_DISABLED = "calls-h265-disabled"
    const val CALLS_WT_DISABLED = "calls-wt-disabled"
    const val CALLS_WTHS_TMT = "calls-wths-tmt"
    const val CALLS_MAB = "calls-mab"
    const val CALLS_UNSTABLE_TEXT = "calls-unstable-text"
    const val CALLS_NETWORK_WAIT_INDICATOR = "calls-network-wait-indicator"
    const val CALLS_FIRST_FRAME_LISTEN = "calls-first-frame-listen"
    const val CALLS_PIP_HOLD = "calls-pip-hold"
    const val CALLS_STAT_TRIGGER = "calls-stat-trigger"
    const val CALLS_NOLACE_OFF = "calls-nolace-off"
    const val CALLS_STAT_EXT_ID = "calls-stat-ext-id"
    const val CALLS_REWORK_FREEZE_STATS = "calls-rework-freeze-stats"
    const val CALLS_CONNECTION_TEXT = "calls-connection-text"
    const val CORE_TELECOM = "core-telecom"
    const val CORE_TELECOM_CONFIG = "core-telecom-config"
    const val CALLS_INCOMING_REPLACE = "calls-incoming-replace"
    const val FILTER_STALE_CALL_PUSH = "filter-stale-call-push"
    const val SHOW_VOLUME_SLIDER = "show-volume-slider"

    // --- Media, Audio, Video Notes, Transcription & Viewer ---
    const val AUDIO_PREFETCH = "audio-prefetch"
    const val VIDEO_PREFETCH = "video-prefetch"
    const val VIDEO_PREFETCH_MAX_DURATION = "video-prefetch-max-duration"
    const val CALC_VIDEO_WAVE = "calc-video-wave"
    const val MEDIA_THUMBHASH = "media-thumbhash"
    const val MEDIASAVES_CONTEXT = "mediasaves-context"
    const val MEDIASAVES_MENU = "mediasaves-menu"
    const val ENABLE_VIDEO_MESSAGES_TRANSCRIPTION = "enable-video-messages-transcription"
    const val VOICE_TRANSCRIPTION_ENABLED = "voice-transcription-enabled"
    const val VALID_INTERVAL_AUDIO_START_TIME = "valid-interval-audio-start-time"
    const val PHOTO_PINCH_TO_ZOOM = "photo-pinch-to-zoom"
    const val CHAT_VIDEO_AUTOPLAY_UPDATE_TIMER = "chat-video-autoplay-update-timer"
    const val VIDEO_MESSAGES_ENABLED = "video-messages-enabled"
    const val VOICE_MESSAGES_ENABLED = "voice-messages-enabled"
    const val VIDEO_COMPRESSION_QUALITY = "video-compression-quality"
    const val PHOTO_COMPRESSION_QUALITY = "photo-compression-quality"
    const val MAX_VIDEO_DURATION_SEC = "max-video-duration-sec"
    const val MAX_AUDIO_DURATION_SEC = "max-audio-duration-sec"
    const val MAX_VIDEO_MESSAGE_DURATION_SEC = "max-video-message-duration-sec"
    const val MAX_FILE_SIZE_BYTES = "max-file-size-bytes"
    const val MAX_ATTACH_COUNT = "max-attach-count"
    const val ANIMOJI_ENABLED = "animoji-enabled"
    const val LOTTIE_STICKERS_ENABLED = "lottie-stickers-enabled"
    const val WEBM_STICKERS_ENABLED = "webm-stickers-enabled"
    const val STICKERS_STORE_ENABLED = "stickers-store-enabled"
    const val GIF_SEARCH_ENABLED = "gif-search-enabled"
    const val MEDIA_GALLERY_NEW_UI = "media-gallery-new-ui"
    const val MEDIA_EDITOR_ENABLED = "media-editor-enabled"
    const val VIDEO_TRIMMER_ENABLED = "video-trimmer-enabled"
    const val PHOTO_HD_UPLOAD_ENABLED = "photo-hd-upload-enabled"

    // --- Chats, Channels, Comments, Multipin, Polls & Messaging ---
    const val CHANNEL_VIEW_CONFIG = "channel-view-config"
    const val CHANNEL_SWITCH_ENABLED = "channel-switch-enabled"
    const val VIEWS_COUNT_ENABLED = "views-count-enabled"
    const val FORWARDED_POST_VIEWS = "forwarded-post-views"
    const val COMMENTS_ENABLED = "comments-enabled"
    const val COMMENTS_REACTIONS_ENABLED = "comments-reactions-enabled"
    const val COMMENTS_ATTACHMENTS = "comments-attachments"
    const val COMMENTS_NOTIF_MESSAGE = "comments-notif-message"
    const val COMMENTS_NOTIF_DELETE = "comments-notif-delete"
    const val COMMENTS_NOTIF_REACT = "comments-notif-react"
    const val MULTIPIN_DIALOG = "multipin-dialog"
    const val MULTIPIN_CHAT = "multipin-chat"
    const val MULTIPIN_CHANNEL = "multipin-channel"
    const val MULTIPIN_FORALL_LIMIT = "multipin-forall-limit"
    const val MULTIPIN_FORME_LIMIT = "multipin-forme-limit"
    const val MULTIPIN_SAVED_MESSAGES_ALIAS = "multipin-saved-messages-alias"
    const val SILENT_MESSAGES = "silent-messages"
    const val SCHEDULED_MESSAGES_ENABLED = "scheduled-messages-enabled"
    const val POLLS_V2 = "polls-v2"
    const val ADAPT_BUBBLE_WIDTH = "adapt-bubble-width"
    const val NEW_WIDTH_TEXT_BUBBLES_MOB = "new-width-text-bubbles-mob"
    const val UNIQUE_FAVORITES = "unique-favorites"
    const val SAVED_MESSAGES_ALIASES = "saved-messages-aliases"
    const val NOT_CONTACT_PLACEHOLDER = "not-contact-placeholder"
    const val ORGANIZATION_PLACEHOLDER = "organization-placeholder"
    const val BLOCKED_USERS = "blocked-users"
    const val MAX_MSG_LENGTH = "max-msg-length"
    const val MAX_CAPTION_LENGTH = "max-caption-length"
    const val MAX_PARTICIPANTS = "max-participants"
    const val MAX_ADMINS_COUNT = "max-admins-count"
    const val MAX_DESCRIPTION_LENGTH = "max-description-length"
    const val MAX_THEME_LENGTH = "max-theme-length"
    const val MAX_FAVORITE_CHATS = "max-favorite-chats"
    const val MAX_FAVORITE_STICKER_SETS = "max-favorite-sticker-sets"
    const val MAX_FAVORITE_STICKERS = "max-favorite-stickers"
    const val MAX_RECENT_STICKERS = "max-recent-stickers"
    const val CHAT_READ_MARK_DEBOUNCE_MS = "chat-read-mark-debounce-ms"
    const val TYPING_SEND_INTERVAL_MS = "typing-send-interval-ms"
    const val TYPING_TIMEOUT_MS = "typing-timeout-ms"
    const val EDIT_TIMEOUT_SEC = "edit-timeout-sec"
    const val DELETE_FOR_ALL_TIMEOUT_SEC = "delete-for-all-timeout-sec"
    const val REACTIONS_ENABLED = "reactions-enabled"
    const val REACTIONS_MAX_COUNT = "reactions-max-count"
    const val REACTIONS_DOUBLE_TAP_ENABLED = "reactions-double-tap-enabled"
    const val MARKDOWN_ENABLED = "markdown-enabled"
    const val SPOILERS_ENABLED = "spoilers-enabled"
    const val QUOTES_ENABLED = "quotes-enabled"
    const val LINK_PREVIEW_ENABLED = "link-preview-enabled"
    const val INSTANT_VIEW_ENABLED = "instant-view-enabled"
    const val CHANNEL_CREATION_ENABLED = "channel-creation-enabled"
    const val GROUP_CREATION_ENABLED = "group-creation-enabled"
    const val CHAT_INVITE_LINKS_ENABLED = "chat-invite-links-enabled"
    const val INVITE_LINK_PREFIX = "invite-link-prefix"
    const val SHORTNAME_MIN_LENGTH = "shortname-min-length"
    const val SHORTNAME_MAX_LENGTH = "shortname-max-length"
    const val MESSAGE_FORWARDING_NO_AUTHOR = "message-forwarding-no-author"
    const val CHAT_MENTIONS_ALL_ENABLED = "chat-mentions-all-enabled"
    const val CHAT_TOPICS_ENABLED = "chat-topics-enabled"
    const val CHAT_SLOW_MODE_ENABLED = "chat-slow-mode-enabled"
    const val CHAT_JOIN_REQUESTS_ENABLED = "chat-join-requests-enabled"
    const val P2P_BUSINESS_STATUS_BANNER = "p2p-business-status-banner"
    const val CHANNEL_RECOM_ALL_SUBSCRIPTIONS = "channel-recom-all-subscriptions"
    const val CHANNEL_RECOM_REFETCH = "channel-recom-refetch"
    const val CHANNEL_RECOM_WITHOUT_SUB = "channel-recom-without-sub"
    const val CHANNEL_RECOM_WITHOUT_SUB_LIMIT = "channel-recom-without-sub-limit"
    const val CHANNEL_RECOM_WITHOUT_SUB_AGE = "channel-recom-without-sub-age"
    const val CHANNEL_RECOM_WITHOUT_SUB_HIDE = "channel-recom-without-sub-hide"
    const val PMB_INLINE = "pmb-inline"
    const val CHAT_PIN_SHORTCUT = "chat-pin-shortcut"

    // --- Stories / Moments ---
    const val STORIES_ENDPOINT = "stories-endpoint"
    const val STORIES_CONFIG = "stories-config"
    const val STORIES_ENABLED = "stories-enabled"
    const val STORIES_DOUBLE_TAP_REACTION = "stories-double-tap-reaction"
    const val STORIES_OPENING_ANIMATION = "stories-opening-animation"
    const val STORIES_PORTRAIT_ENCODING = "stories-portrait-encoding"
    const val STORIES_BLACKLIST = "stories-blacklist"
    const val STORIES_HISTORY = "stories-history"
    const val STORIES_MAX_DURATION_SEC = "stories-max-duration-sec"
    const val STORIES_MAX_COUNT = "stories-max-count"
    const val STORIES_TTL_SEC = "stories-ttl-sec"
    const val STORIES_REACTIONS_ENABLED = "stories-reactions-enabled"
    const val STORIES_REPLIES_ENABLED = "stories-replies-enabled"
    const val STORIES_VIEWS_ENABLED = "stories-views-enabled"
    const val STORIES_VIDEO_ENABLED = "stories-video-enabled"
    const val STORIES_PHOTO_ENABLED = "stories-photo-enabled"
    const val STORIES_ARCHIVE_ENABLED = "stories-archive-enabled"
    const val STORIES_STICKERPOST_LAYER = "stories-stickerpost-layer"
    const val STORIES_CHANNEL_ENTRY_POINT = "stories-channel-entry-point"
    const val STORIES_DEFAULT_TTL_OPTIONS = "stories-default-ttl-options"

    // --- Folders, Search & Contacts ---
    const val FOLDERS_ENABLED = "folders-enabled"
    const val FOLDER_ARCHIVE = "folder-archive"
    const val FOLDERS_EXCLUDE_CHATS = "folders-exclude-chats"
    const val FOLDER_MENTION_FILTER = "folder-mention-filter"
    const val FOLDERS_MAX_COUNT = "folders-max-count"
    const val FOLDERS_MAX_CHATS = "folders-max-chats"
    const val SEARCH_SHORTNAMES = "search-shortnames"
    const val SEARCH_BOT_SHORTNAMES = "search-bot-shortnames"
    const val SEARCH_ZERO_STATE = "search-zero-state"
    const val SEARCH_ZERO_STATE_CONFIG = "search-zero-state-config"
    const val SEARCH_LIMITS_RESULTS = "search-limits-results"
    const val LOCAL_COLLAPSED_LIMIT = "local-collapsed-limit"
    const val GLOBAL_COLLAPSED_LIMIT = "global-collapsed-limit"
    const val GLOBAL_EXPANDED_LIMIT = "global-expanded-limit"
    const val GLOBAL_SEARCH_NEW_UI = "global-search-new-ui"
    const val CONTACT_SHARING = "contact-sharing"
    const val CONTACTS_SYNC_PERIOD_SEC = "contacts-sync-period-sec"
    const val CONTACTS_INVITE_ENABLED = "contacts-invite-enabled"

    // --- Bots, Mini Apps, Maps, Payments & Integrations ---
    const val WEBAPP_PHONE_HASH = "webapp-phone-hash"
    const val WEBAPP_ENABLED = "webapp-enabled"
    const val WEBAPP_PR_V2 = "webapp-pr-v2"
    const val WEBAPP_BIOMETRY_ENABLED = "webapp-biometry-enabled"
    const val WEBAPP_FULLSCREEN_ENABLED = "webapp-fullscreen-enabled"
    const val BOT_COMMANDS_ENABLED = "bot-commands-enabled"
    const val BOT_INLINE_KEYBOARD_ENABLED = "bot-inline-keyboard-enabled"
    const val BOT_MENU_BUTTON_ENABLED = "bot-menu-button-enabled"
    const val TRANSFER_ENTRY_POINT = "transfer-entry-point"
    const val Y_MAP = "y-map"
    const val LIVE_LOCATION_ENABLED = "live-location-enabled"
    const val LIVE_LOCATION_MAX_DURATION_SEC = "live-location-max-duration-sec"
    const val LOCATION_SHARING_ENABLED = "location-sharing-enabled"
    const val DIGITAL_ID_URL = "digital-id-url"
    const val DIGITAL_ID_BOT_ID = "digital-id-bot-id"

    // --- Auth, Security, Multiaccount, Appearance & Dev ---
    const val MULTIACCOUNT = "multiaccount"
    const val QR_AUTH_ENABLED = "qr-auth-enabled"
    const val TWOFA_ENABLED = "twofa-enabled"
    const val PASSCODE_ENABLED = "passcode-enabled"
    const val SESSIONS_MANAGEMENT_ENABLED = "sessions-management-enabled"
    const val PROFILE_DELETION_ENABLED = "profile-deletion-enabled"
    const val ACCOUNT_FREEZE_ENABLED = "account-freeze-enabled"
    const val PRIVACY_SETTINGS_V2 = "privacy-settings-v2"
    const val NOTIFICATIONS_SETTINGS_V2 = "notifications-settings-v2"
    const val APPEARANCE_THEMES_ENABLED = "appearance-themes-enabled"
    const val CHAT_BACKGROUNDS_ENABLED = "chat-backgrounds-enabled"
    const val SECRET_CHATS_ENABLED = "secret-chats-enabled"
    const val DEBUG_MENU_ENABLED = "debug-menu-enabled"
    const val LOGS_VIEWER_ENABLED = "logs-viewer-enabled"
    const val MAGIC_ROOM_ENABLED = "magic-room-enabled"

    /**
     * All registered PmsKeys recognized natively by Flux.
     * Note: [MaxPmsConfigStore] also stores any additional dynamic keys pushed by MAX servers.
     */
    val ALL_KEYS: Set<String> = linkedSetOf(
        // Real-Time Sync, Protocol, Network & Endpoints
        HASH,
        APP_UPDATE_TYPE,
        RECOVERY_URL,
        USE_SUSPEND_SERVER_NOTIFS,
        SYNC_LOOP_FIX,
        READ_LISTENER_FIX,
        PRESENCE_OFFLINE_LOG,
        CANCEL_STALE_NOTIFICATIONS,
        CONFIG_CMD_TOKEN_TTL,
        HOST_REACHABILITY,
        HOST_REACHABILITY_PERIOD,
        API_ENDPOINTS_CONFIG,
        API_ENDPOINTS_ROTATION,
        FAILOVER_HOSTS,
        OPCODE_BACKOFF,
        CHAT_HISTORY_WARM_TTL,
        PHOTO_URL_REFRESH,
        NEW_CHATS_LOADER,
        NON_CONTACT_CHATS_LOADER,
        UPLOAD_FAST_START,
        UPLOAD_FILE_CONNECTION_CONFIG,
        PROGRESS_DIFF_FOR_NOTIFY,
        SHOW_VPN_SNACKBAR,
        WM_ANALYTICS_ENABLED,
        FRESCO_THREADSAFE_REFS,
        DEVNULL,
        SOCKET_CONNECT_TIMEOUT_MS,
        SOCKET_READ_TIMEOUT_MS,
        PING_INTERVAL_MS,
        RECONNECT_BACKOFF_MS,
        SYNC_CHATS_COUNT,
        SYNC_TIMEOUT_MS,
        DRAFTS_SYNC_ENABLED,
        PRESENCE_SYNC_ENABLED,
        CONTACTS_SYNC_ENABLED,
        NOTIF_QUEUE_MAX_SIZE,
        PUSH_DELIVERY_ACK_ENABLED,
        SESSION_INIT_RETRY_COUNT,
        CONNECTION_PREFETCH_ENABLED,
        TLS_SESSION_TICKETS,
        IPV6_ENABLED,
        KEEP_ALIVE_PERIOD_SEC,
        LOG_UPLOAD_ENABLED,
        STAT_ENABLED,
        METRICS_ENABLED,
        CRASH_REPORTING_ENABLED,
        INCREMENTAL_UPDATE_RETRY_CONFIG,
        FIX_MEDIA_SERVICE_CRASH,
        MSG_GET_REACTIONS_VISIBLE_ONLY,
        ONE_VIDEO_DECODER_RETRY,
        ONE_VIDEO_UPLOADER_WORKAROUND,
        UPLOAD_RETRY_WITH_NEW_URL,
        UPLOAD_FILE_STATUS_WITH_VALIDATION,
        PERF_SDK_MSL,
        SU_NEGDUR_FIX,
        PUSH_EXP_WAKELOCK,
        PUSH_FCM_COLD_START,
        NET_SESSION_SEND_WND_CONFIG,
        FIX_FIND_CAMERA_WITH_FLASH,
        WEBVIEW_SSL_RECHECK,
        LOADER_JUMP_AROUND,
        CHANGE_HANDLERS_CLEANUP,
        TRUSTED_DEVICE_CONFIG,
        FIX_DEAD_ACTIVITY,
        NEW_RANKING_STRATEGY,

        // Calls, VoIP & WebRTC
        CALLS_ENDPOINT,
        CALLS_APP_KEY,
        CALL_INCOMING_AB,
        CALLS_ANDROID_NS,
        CALLS_ANDROID_AC,
        CALLS_ANDROID_NEW_PMS,
        CALLS_ANDROID_NODWS,
        CALLS_ANDROID_NIDM,
        CALLS_ANDROID_SIGNALING_IP,
        CALLS_ANDROID_SIMULCAST_SW_VP8,
        CALLS_ANDROID_DIRECT_ICE_RESTART,
        CALLS_ANDROID_AEC,
        CALLS_ANDROID_AGC,
        CALLS_ANDROID_BLUETOOTH_SCO,
        CALLS_ANDROID_HW_CODEC,
        CALLS_ANDROID_CAMERA2,
        CALLS_ANDROID_VP9,
        CALLS_ANDROID_AV1,
        CALLS_ANDROID_H264,
        CALLS_ANDROID_OPUS_DTX,
        CALLS_ANDROID_OPUS_FEC,
        CALLS_ANDROID_NOISE_SUPPRESSION,
        CALLS_USE_WS_URL_VALIDATION,
        RINGTONE_AM_MODE,
        CALLS_FAKEBOSS_INCOMING_CALL_ENABLED,
        CALLS_ICE_FAILURE_STAT,
        CALLS_SDK_WT_ENABLED,
        CALLS_SDK_SESSION_STATE,
        CALLS_SDK_LINEAR_OPUS_BWE,
        CALLS_SKIP_LEGACY_ICE_RESTART,
        CALLS_HISTORY_NEW,
        P2P_CALLS_ENABLED,
        P2G_CALLS_ENABLED,
        CALLS_HOLD_ENABLED,
        CALLS_RECONNECT_UNTIL_ANSWER,
        CALLS_UNANSWERED_TIMEOUT_MS,
        CALLS_LOCK_SCREEN_PERMISSION_SHEET,
        GROUP_CALL_CHAT_SUPPORT,
        GROUP_CALL_PART_LIMIT,
        GROUP_CALL_USER_NO_ACCEPT_TIMEOUT,
        GROUP_CALL_START_TOKEN_ENABLED,
        CALLS_SCREEN_SHARING_ENABLED,
        CALLS_WAITING_ROOM_ENABLED,
        CALLS_RECORD_ENABLED,
        CALLS_ASR_ENABLED,
        CALLS_NOISE_SUPPRESSOR_ENABLED,
        CALLS_STATS_ENABLED,
        CALLS_FEEDBACK_ENABLED,
        CALLS_JOIN_LINK_ENABLED,
        CALLS_BACKGROUND_BLUR_ENABLED,
        CALLS_SPEAKER_MODE_ENABLED,
        CALLS_PIP_ENABLED,
        CALLS_AUDIO_FOCUS_FIX,
        CALLS_PROXIMITY_LOCK_ENABLED,
        CALL_RECORD_SELF_SOUND,
        CALLS_KCOSU,
        CALLS_USER_NAME,
        CALLS_INDICATOR_WAVE_SHADER,
        CALLS_H265_DISABLED,
        CALLS_WT_DISABLED,
        CALLS_WTHS_TMT,
        CALLS_MAB,
        CALLS_UNSTABLE_TEXT,
        CALLS_NETWORK_WAIT_INDICATOR,
        CALLS_FIRST_FRAME_LISTEN,
        CALLS_PIP_HOLD,
        CALLS_STAT_TRIGGER,
        CALLS_NOLACE_OFF,
        CALLS_STAT_EXT_ID,
        CALLS_REWORK_FREEZE_STATS,
        CALLS_CONNECTION_TEXT,
        CORE_TELECOM,
        CORE_TELECOM_CONFIG,
        CALLS_INCOMING_REPLACE,
        FILTER_STALE_CALL_PUSH,
        SHOW_VOLUME_SLIDER,

        // Media, Audio, Video Notes, Transcription & Viewer
        AUDIO_PREFETCH,
        VIDEO_PREFETCH,
        VIDEO_PREFETCH_MAX_DURATION,
        CALC_VIDEO_WAVE,
        MEDIA_THUMBHASH,
        MEDIASAVES_CONTEXT,
        MEDIASAVES_MENU,
        ENABLE_VIDEO_MESSAGES_TRANSCRIPTION,
        VOICE_TRANSCRIPTION_ENABLED,
        VALID_INTERVAL_AUDIO_START_TIME,
        PHOTO_PINCH_TO_ZOOM,
        CHAT_VIDEO_AUTOPLAY_UPDATE_TIMER,
        VIDEO_MESSAGES_ENABLED,
        VOICE_MESSAGES_ENABLED,
        VIDEO_COMPRESSION_QUALITY,
        PHOTO_COMPRESSION_QUALITY,
        MAX_VIDEO_DURATION_SEC,
        MAX_AUDIO_DURATION_SEC,
        MAX_VIDEO_MESSAGE_DURATION_SEC,
        MAX_FILE_SIZE_BYTES,
        MAX_ATTACH_COUNT,
        ANIMOJI_ENABLED,
        LOTTIE_STICKERS_ENABLED,
        WEBM_STICKERS_ENABLED,
        STICKERS_STORE_ENABLED,
        GIF_SEARCH_ENABLED,
        MEDIA_GALLERY_NEW_UI,
        MEDIA_EDITOR_ENABLED,
        VIDEO_TRIMMER_ENABLED,
        PHOTO_HD_UPLOAD_ENABLED,

        // Chats, Channels, Comments, Multipin, Polls & Messaging
        CHANNEL_VIEW_CONFIG,
        CHANNEL_SWITCH_ENABLED,
        VIEWS_COUNT_ENABLED,
        FORWARDED_POST_VIEWS,
        COMMENTS_ENABLED,
        COMMENTS_REACTIONS_ENABLED,
        COMMENTS_ATTACHMENTS,
        COMMENTS_NOTIF_MESSAGE,
        COMMENTS_NOTIF_DELETE,
        COMMENTS_NOTIF_REACT,
        MULTIPIN_DIALOG,
        MULTIPIN_CHAT,
        MULTIPIN_CHANNEL,
        MULTIPIN_FORALL_LIMIT,
        MULTIPIN_FORME_LIMIT,
        MULTIPIN_SAVED_MESSAGES_ALIAS,
        SILENT_MESSAGES,
        SCHEDULED_MESSAGES_ENABLED,
        POLLS_V2,
        ADAPT_BUBBLE_WIDTH,
        NEW_WIDTH_TEXT_BUBBLES_MOB,
        UNIQUE_FAVORITES,
        SAVED_MESSAGES_ALIASES,
        NOT_CONTACT_PLACEHOLDER,
        ORGANIZATION_PLACEHOLDER,
        BLOCKED_USERS,
        MAX_MSG_LENGTH,
        MAX_CAPTION_LENGTH,
        MAX_PARTICIPANTS,
        MAX_ADMINS_COUNT,
        MAX_DESCRIPTION_LENGTH,
        MAX_THEME_LENGTH,
        MAX_FAVORITE_CHATS,
        MAX_FAVORITE_STICKER_SETS,
        MAX_FAVORITE_STICKERS,
        MAX_RECENT_STICKERS,
        CHAT_READ_MARK_DEBOUNCE_MS,
        TYPING_SEND_INTERVAL_MS,
        TYPING_TIMEOUT_MS,
        EDIT_TIMEOUT_SEC,
        DELETE_FOR_ALL_TIMEOUT_SEC,
        REACTIONS_ENABLED,
        REACTIONS_MAX_COUNT,
        REACTIONS_DOUBLE_TAP_ENABLED,
        MARKDOWN_ENABLED,
        SPOILERS_ENABLED,
        QUOTES_ENABLED,
        LINK_PREVIEW_ENABLED,
        INSTANT_VIEW_ENABLED,
        CHANNEL_CREATION_ENABLED,
        GROUP_CREATION_ENABLED,
        CHAT_INVITE_LINKS_ENABLED,
        INVITE_LINK_PREFIX,
        SHORTNAME_MIN_LENGTH,
        SHORTNAME_MAX_LENGTH,
        MESSAGE_FORWARDING_NO_AUTHOR,
        CHAT_MENTIONS_ALL_ENABLED,
        CHAT_TOPICS_ENABLED,
        CHAT_SLOW_MODE_ENABLED,
        CHAT_JOIN_REQUESTS_ENABLED,
        P2P_BUSINESS_STATUS_BANNER,
        CHANNEL_RECOM_ALL_SUBSCRIPTIONS,
        CHANNEL_RECOM_REFETCH,
        CHANNEL_RECOM_WITHOUT_SUB,
        CHANNEL_RECOM_WITHOUT_SUB_LIMIT,
        CHANNEL_RECOM_WITHOUT_SUB_AGE,
        CHANNEL_RECOM_WITHOUT_SUB_HIDE,
        PMB_INLINE,
        CHAT_PIN_SHORTCUT,

        // Stories / Moments
        STORIES_ENDPOINT,
        STORIES_CONFIG,
        STORIES_ENABLED,
        STORIES_DOUBLE_TAP_REACTION,
        STORIES_OPENING_ANIMATION,
        STORIES_PORTRAIT_ENCODING,
        STORIES_BLACKLIST,
        STORIES_HISTORY,
        STORIES_MAX_DURATION_SEC,
        STORIES_MAX_COUNT,
        STORIES_TTL_SEC,
        STORIES_REACTIONS_ENABLED,
        STORIES_REPLIES_ENABLED,
        STORIES_VIEWS_ENABLED,
        STORIES_VIDEO_ENABLED,
        STORIES_PHOTO_ENABLED,
        STORIES_ARCHIVE_ENABLED,
        STORIES_STICKERPOST_LAYER,
        STORIES_CHANNEL_ENTRY_POINT,
        STORIES_DEFAULT_TTL_OPTIONS,

        // Folders, Search & Contacts
        FOLDERS_ENABLED,
        FOLDER_ARCHIVE,
        FOLDERS_EXCLUDE_CHATS,
        FOLDER_MENTION_FILTER,
        FOLDERS_MAX_COUNT,
        FOLDERS_MAX_CHATS,
        SEARCH_SHORTNAMES,
        SEARCH_BOT_SHORTNAMES,
        SEARCH_ZERO_STATE,
        SEARCH_ZERO_STATE_CONFIG,
        SEARCH_LIMITS_RESULTS,
        LOCAL_COLLAPSED_LIMIT,
        GLOBAL_COLLAPSED_LIMIT,
        GLOBAL_EXPANDED_LIMIT,
        GLOBAL_SEARCH_NEW_UI,
        CONTACT_SHARING,
        CONTACTS_SYNC_PERIOD_SEC,
        CONTACTS_INVITE_ENABLED,

        // Bots, Mini Apps, Maps, Payments & Integrations
        WEBAPP_PHONE_HASH,
        WEBAPP_ENABLED,
        WEBAPP_PR_V2,
        WEBAPP_BIOMETRY_ENABLED,
        WEBAPP_FULLSCREEN_ENABLED,
        BOT_COMMANDS_ENABLED,
        BOT_INLINE_KEYBOARD_ENABLED,
        BOT_MENU_BUTTON_ENABLED,
        TRANSFER_ENTRY_POINT,
        Y_MAP,
        LIVE_LOCATION_ENABLED,
        LIVE_LOCATION_MAX_DURATION_SEC,
        LOCATION_SHARING_ENABLED,
        DIGITAL_ID_URL,
        DIGITAL_ID_BOT_ID,

        // Auth, Security, Multiaccount, Appearance & Dev
        MULTIACCOUNT,
        QR_AUTH_ENABLED,
        TWOFA_ENABLED,
        PASSCODE_ENABLED,
        SESSIONS_MANAGEMENT_ENABLED,
        PROFILE_DELETION_ENABLED,
        ACCOUNT_FREEZE_ENABLED,
        PRIVACY_SETTINGS_V2,
        NOTIFICATIONS_SETTINGS_V2,
        APPEARANCE_THEMES_ENABLED,
        CHAT_BACKGROUNDS_ENABLED,
        SECRET_CHATS_ENABLED,
        DEBUG_MENU_ENABLED,
        LOGS_VIEWER_ENABLED,
        MAGIC_ROOM_ENABLED
    )

    /**
     * Sensible Flux defaults used until overridden by live server values from MAX CONFIG/LOGIN/SYNC.
     */
    val DEFAULT_VALUES: Map<String, JsonElement> = linkedMapOf(
        USE_SUSPEND_SERVER_NOTIFS to JsonPrimitive(true),
        SYNC_LOOP_FIX to JsonPrimitive(true),
        READ_LISTENER_FIX to JsonPrimitive(true),
        PRESENCE_OFFLINE_LOG to JsonPrimitive(false),
        CANCEL_STALE_NOTIFICATIONS to JsonPrimitive(true),
        CONFIG_CMD_TOKEN_TTL to JsonPrimitive(900L),
        HOST_REACHABILITY_PERIOD to JsonPrimitive(60L),
        API_ENDPOINTS_ROTATION to JsonPrimitive(true),
        CHAT_HISTORY_WARM_TTL to JsonPrimitive(2500L),
        PHOTO_URL_REFRESH to JsonPrimitive(true),
        NEW_CHATS_LOADER to JsonPrimitive(true),
        NON_CONTACT_CHATS_LOADER to JsonPrimitive(true),
        UPLOAD_FAST_START to JsonPrimitive(true),
        PROGRESS_DIFF_FOR_NOTIFY to JsonPrimitive(5),
        SHOW_VPN_SNACKBAR to JsonPrimitive(false),
        PING_INTERVAL_MS to JsonPrimitive(25_000L),
        SYNC_CHATS_COUNT to JsonPrimitive(60),
        DRAFTS_SYNC_ENABLED to JsonPrimitive(true),
        PRESENCE_SYNC_ENABLED to JsonPrimitive(true),
        CONTACTS_SYNC_ENABLED to JsonPrimitive(true),
        PUSH_DELIVERY_ACK_ENABLED to JsonPrimitive(true),

        // Calls
        CALLS_ANDROID_NS to JsonPrimitive(true),
        CALLS_ANDROID_AC to JsonPrimitive(true),
        CALLS_ANDROID_NEW_PMS to JsonPrimitive(true),
        CALLS_ANDROID_NODWS to JsonPrimitive(false),
        CALLS_ANDROID_SIMULCAST_SW_VP8 to JsonPrimitive(false),
        CALLS_FAKEBOSS_INCOMING_CALL_ENABLED to JsonPrimitive(true),
        CALLS_HISTORY_NEW to JsonPrimitive(true),
        P2P_CALLS_ENABLED to JsonPrimitive(true),
        P2G_CALLS_ENABLED to JsonPrimitive(true),
        CALLS_HOLD_ENABLED to JsonPrimitive(true),
        CALLS_RECONNECT_UNTIL_ANSWER to JsonPrimitive(true),
        CALLS_UNANSWERED_TIMEOUT_MS to JsonPrimitive(45_000L),
        CALLS_LOCK_SCREEN_PERMISSION_SHEET to JsonPrimitive(true),
        GROUP_CALL_CHAT_SUPPORT to JsonPrimitive(true),
        GROUP_CALL_PART_LIMIT to JsonPrimitive(100),
        CALLS_SCREEN_SHARING_ENABLED to JsonPrimitive(true),
        CALLS_SPEAKER_MODE_ENABLED to JsonPrimitive(true),

        // Media & Viewer
        AUDIO_PREFETCH to JsonPrimitive(true),
        VIDEO_PREFETCH to JsonPrimitive(true),
        VIDEO_PREFETCH_MAX_DURATION to JsonPrimitive(60),
        CALC_VIDEO_WAVE to JsonPrimitive(true),
        MEDIA_THUMBHASH to JsonPrimitive(true),
        MEDIASAVES_CONTEXT to JsonPrimitive(true),
        MEDIASAVES_MENU to JsonPrimitive(true),
        ENABLE_VIDEO_MESSAGES_TRANSCRIPTION to JsonPrimitive(true),
        VOICE_TRANSCRIPTION_ENABLED to JsonPrimitive(true),
        PHOTO_PINCH_TO_ZOOM to JsonPrimitive(true),
        CHAT_VIDEO_AUTOPLAY_UPDATE_TIMER to JsonPrimitive(500L),
        VIDEO_MESSAGES_ENABLED to JsonPrimitive(true),
        VOICE_MESSAGES_ENABLED to JsonPrimitive(true),
        MAX_VIDEO_MESSAGE_DURATION_SEC to JsonPrimitive(60),
        ANIMOJI_ENABLED to JsonPrimitive(true),
        LOTTIE_STICKERS_ENABLED to JsonPrimitive(true),
        WEBM_STICKERS_ENABLED to JsonPrimitive(true),

        // Chats, Comments, Multipin & Messaging
        CHANNEL_SWITCH_ENABLED to JsonPrimitive(true),
        VIEWS_COUNT_ENABLED to JsonPrimitive(true),
        FORWARDED_POST_VIEWS to JsonPrimitive(true),
        COMMENTS_ENABLED to JsonPrimitive(true),
        COMMENTS_REACTIONS_ENABLED to JsonPrimitive(true),
        COMMENTS_ATTACHMENTS to JsonPrimitive(true),
        COMMENTS_NOTIF_MESSAGE to JsonPrimitive(true),
        COMMENTS_NOTIF_DELETE to JsonPrimitive(true),
        COMMENTS_NOTIF_REACT to JsonPrimitive(true),
        MULTIPIN_DIALOG to JsonPrimitive(true),
        MULTIPIN_CHAT to JsonPrimitive(true),
        MULTIPIN_CHANNEL to JsonPrimitive(true),
        MULTIPIN_FORALL_LIMIT to JsonPrimitive(5),
        MULTIPIN_FORME_LIMIT to JsonPrimitive(5),
        SILENT_MESSAGES to JsonPrimitive(true),
        SCHEDULED_MESSAGES_ENABLED to JsonPrimitive(true),
        POLLS_V2 to JsonPrimitive(true),
        ADAPT_BUBBLE_WIDTH to JsonPrimitive(true),
        BLOCKED_USERS to JsonPrimitive(true),
        REACTIONS_ENABLED to JsonPrimitive(true),
        REACTIONS_DOUBLE_TAP_ENABLED to JsonPrimitive(true),
        MARKDOWN_ENABLED to JsonPrimitive(true),
        SPOILERS_ENABLED to JsonPrimitive(true),
        QUOTES_ENABLED to JsonPrimitive(true),
        LINK_PREVIEW_ENABLED to JsonPrimitive(true),
        TYPING_TIMEOUT_MS to JsonPrimitive(5_000L),

        // Stories
        STORIES_ENABLED to JsonPrimitive(true),
        STORIES_DOUBLE_TAP_REACTION to JsonPrimitive(true),
        STORIES_OPENING_ANIMATION to JsonPrimitive(true),
        STORIES_PORTRAIT_ENCODING to JsonPrimitive(true),
        STORIES_BLACKLIST to JsonPrimitive(true),
        STORIES_HISTORY to JsonPrimitive(true),
        STORIES_REACTIONS_ENABLED to JsonPrimitive(true),
        STORIES_REPLIES_ENABLED to JsonPrimitive(true),
        STORIES_VIEWS_ENABLED to JsonPrimitive(true),

        // Folders, Search & Contacts
        FOLDERS_ENABLED to JsonPrimitive(true),
        FOLDER_ARCHIVE to JsonPrimitive(true),
        FOLDERS_EXCLUDE_CHATS to JsonPrimitive(true),
        FOLDER_MENTION_FILTER to JsonPrimitive(true),
        SEARCH_SHORTNAMES to JsonPrimitive(true),
        SEARCH_BOT_SHORTNAMES to JsonPrimitive(true),
        SEARCH_ZERO_STATE to JsonPrimitive(true),
        GLOBAL_SEARCH_NEW_UI to JsonPrimitive(true),
        CONTACT_SHARING to JsonPrimitive(true),

        // Bots, WebApps & Multiaccount
        WEBAPP_ENABLED to JsonPrimitive(true),
        WEBAPP_PHONE_HASH to JsonPrimitive(true),
        BOT_COMMANDS_ENABLED to JsonPrimitive(true),
        BOT_INLINE_KEYBOARD_ENABLED to JsonPrimitive(true),
        BOT_MENU_BUTTON_ENABLED to JsonPrimitive(true),
        MULTIACCOUNT to JsonPrimitive(true),
        QR_AUTH_ENABLED to JsonPrimitive(true),
        TWOFA_ENABLED to JsonPrimitive(true),
        SESSIONS_MANAGEMENT_ENABLED to JsonPrimitive(true),
        PRIVACY_SETTINGS_V2 to JsonPrimitive(true),
        LIVE_LOCATION_ENABLED to JsonPrimitive(true),

        // MAX 1.4 PMS Defaults (610-key schema)
        UPLOAD_RETRY_WITH_NEW_URL to JsonPrimitive(true),
        UPLOAD_FILE_STATUS_WITH_VALIDATION to JsonPrimitive(true),
        OPCODE_BACKOFF to JsonPrimitive(true),
        FIX_MEDIA_SERVICE_CRASH to JsonPrimitive(true),
        ONE_VIDEO_DECODER_RETRY to JsonPrimitive(true),
        ONE_VIDEO_UPLOADER_WORKAROUND to JsonPrimitive(true),
        MSG_GET_REACTIONS_VISIBLE_ONLY to JsonPrimitive(true),
        WEBVIEW_SSL_RECHECK to JsonPrimitive(true),
        FIX_FIND_CAMERA_WITH_FLASH to JsonPrimitive(true),
        CHANGE_HANDLERS_CLEANUP to JsonPrimitive(true),
        FIX_DEAD_ACTIVITY to JsonPrimitive(true),
        SU_NEGDUR_FIX to JsonPrimitive(true),
        CALL_RECORD_SELF_SOUND to JsonPrimitive(true),
        CALLS_USER_NAME to JsonPrimitive(true),
        CALLS_UNSTABLE_TEXT to JsonPrimitive(true),
        CALLS_NETWORK_WAIT_INDICATOR to JsonPrimitive(true),
        CALLS_CONNECTION_TEXT to JsonPrimitive(true),
        CALLS_PIP_HOLD to JsonPrimitive(true),
        FILTER_STALE_CALL_PUSH to JsonPrimitive(true),
        SHOW_VOLUME_SLIDER to JsonPrimitive(true),
        P2P_BUSINESS_STATUS_BANNER to JsonPrimitive(true),
        WEBAPP_PR_V2 to JsonPrimitive(true),
        STORIES_STICKERPOST_LAYER to JsonPrimitive(true),
        STORIES_CHANNEL_ENTRY_POINT to JsonPrimitive(true),
        STORIES_DEFAULT_TTL_OPTIONS to JsonPrimitive("6,12,24,48"),
        CHANNEL_RECOM_ALL_SUBSCRIPTIONS to JsonPrimitive(true),
        CHANNEL_RECOM_REFETCH to JsonPrimitive(true),
        PMB_INLINE to JsonPrimitive(true),
        CHAT_PIN_SHORTCUT to JsonPrimitive(true),
        SEARCH_LIMITS_RESULTS to JsonPrimitive(true),
        LOCAL_COLLAPSED_LIMIT to JsonPrimitive(5),
        GLOBAL_COLLAPSED_LIMIT to JsonPrimitive(10),
        GLOBAL_EXPANDED_LIMIT to JsonPrimitive(40)
    )
}

/**
 * Live snapshot of real-time synchronization status and MAX PmsKeys configuration.
 */
data class MaxRealtimeSyncState(
    val isLive: Boolean = false,
    val pushEventsCount: Long = 0L,
    val lastPushEventMs: Long = 0L,
    val lastDeltaSyncMs: Long = 0L,
    val lastConfigSyncMs: Long = 0L,
    val configHash: String = "",
    val serverPmsKeysCount: Int = 0,
    val registeredPmsKeysCount: Int = MaxPmsKeys.ALL_KEYS.size,
    val activeSubscribedChatId: Long? = null,
    val lastSyncSource: String = ""
)

/**
 * Immutable snapshot of merged MAX PmsKeys (defaults + live server overrides).
 */
data class MaxPmsConfigSnapshot(
    val serverValues: Map<String, JsonElement> = emptyMap(),
    val configHash: String = "",
    val updatedAtMs: Long = 0L
) {
    val totalRegisteredKeys: Int get() = MaxPmsKeys.ALL_KEYS.size
    val totalServerKeys: Int get() = serverValues.size
    val totalEffectiveKeys: Int get() = (MaxPmsKeys.ALL_KEYS + serverValues.keys).size

    fun hasServerValue(key: String): Boolean = serverValues.containsKey(key)

    fun raw(key: String): JsonElement? = serverValues[key] ?: MaxPmsKeys.DEFAULT_VALUES[key]

    fun getBoolean(key: String, default: Boolean = false): Boolean {
        val el = raw(key) ?: return default
        return runCatching {
            val prim = el.jsonPrimitive
            prim.booleanOrNull ?: when (prim.contentOrNull?.trim()?.lowercase()) {
                "true", "1", "yes", "on", "enabled" -> true
                "false", "0", "no", "off", "disabled" -> false
                else -> default
            }
        }.getOrDefault(default)
    }

    fun getInt(key: String, default: Int = 0): Int {
        val el = raw(key) ?: return default
        return runCatching {
            val prim = el.jsonPrimitive
            prim.intOrNull ?: prim.contentOrNull?.trim()?.toIntOrNull() ?: default
        }.getOrDefault(default)
    }

    fun getLong(key: String, default: Long = 0L): Long {
        val el = raw(key) ?: return default
        return runCatching {
            val prim = el.jsonPrimitive
            prim.longOrNull ?: prim.contentOrNull?.trim()?.toLongOrNull() ?: default
        }.getOrDefault(default)
    }

    fun getDouble(key: String, default: Double = 0.0): Double {
        val el = raw(key) ?: return default
        return runCatching {
            val prim = el.jsonPrimitive
            prim.doubleOrNull ?: prim.contentOrNull?.trim()?.toDoubleOrNull() ?: default
        }.getOrDefault(default)
    }

    fun getString(key: String, default: String = ""): String {
        val el = raw(key) ?: return default
        return runCatching { el.jsonPrimitive.contentOrNull ?: el.toString() }.getOrDefault(default)
    }

    fun getStringList(key: String): List<String> {
        val el = raw(key) ?: return emptyList()
        return when (el) {
            is JsonArray -> el.mapNotNull { item ->
                runCatching { item.jsonPrimitive.contentOrNull?.trim() }.getOrNull()?.takeIf { it.isNotBlank() }
            }
            is JsonPrimitive -> el.contentOrNull
                ?.split(',', ';', '\n')
                ?.map { it.trim() }
                ?.filter { it.isNotBlank() }
                .orEmpty()
            else -> emptyList()
        }
    }

    fun getJsonObject(key: String): JsonObject? = raw(key) as? JsonObject

    // --- Typed Feature Accessors ---
    val useSuspendServerNotifs: Boolean get() = getBoolean(MaxPmsKeys.USE_SUSPEND_SERVER_NOTIFS, true)
    val syncLoopFix: Boolean get() = getBoolean(MaxPmsKeys.SYNC_LOOP_FIX, true)
    val readListenerFix: Boolean get() = getBoolean(MaxPmsKeys.READ_LISTENER_FIX, true)
    val cancelStaleNotifications: Boolean get() = getBoolean(MaxPmsKeys.CANCEL_STALE_NOTIFICATIONS, true)
    val configCmdTokenTtlSec: Long get() = getLong(MaxPmsKeys.CONFIG_CMD_TOKEN_TTL, 900L).coerceIn(60L, 86_400L)
    val chatHistoryWarmTtlMs: Long
        get() {
            val rawVal = getLong(MaxPmsKeys.CHAT_HISTORY_WARM_TTL, 2_500L)
            val ms = if (rawVal in 1L..120L) rawVal * 1000L else rawVal
            return ms.coerceIn(1_200L, 12_000L)
        }
    val pingIntervalMs: Long get() = getLong(MaxPmsKeys.PING_INTERVAL_MS, 25_000L).coerceIn(10_000L, 60_000L)
    val typingTimeoutMs: Long get() = getLong(MaxPmsKeys.TYPING_TIMEOUT_MS, 5_000L).coerceIn(2_500L, 12_000L)
    val syncChatsCount: Int get() = getInt(MaxPmsKeys.SYNC_CHATS_COUNT, 60).coerceIn(30, 120)
    val photoUrlRefreshEnabled: Boolean get() = getBoolean(MaxPmsKeys.PHOTO_URL_REFRESH, true)
    val photoPinchToZoomEnabled: Boolean get() = getBoolean(MaxPmsKeys.PHOTO_PINCH_TO_ZOOM, true)
    val commentsEnabled: Boolean get() = getBoolean(MaxPmsKeys.COMMENTS_ENABLED, true)
    val commentsReactionsEnabled: Boolean get() = getBoolean(MaxPmsKeys.COMMENTS_REACTIONS_ENABLED, true)
    val commentsAttachmentsEnabled: Boolean get() = getBoolean(MaxPmsKeys.COMMENTS_ATTACHMENTS, true)
    val commentsNotifMessage: Boolean get() = getBoolean(MaxPmsKeys.COMMENTS_NOTIF_MESSAGE, true)
    val commentsNotifDelete: Boolean get() = getBoolean(MaxPmsKeys.COMMENTS_NOTIF_DELETE, true)
    val commentsNotifReact: Boolean get() = getBoolean(MaxPmsKeys.COMMENTS_NOTIF_REACT, true)
    val videoMessagesTranscriptionEnabled: Boolean
        get() = getBoolean(MaxPmsKeys.ENABLE_VIDEO_MESSAGES_TRANSCRIPTION, true)
    val silentMessagesEnabled: Boolean get() = getBoolean(MaxPmsKeys.SILENT_MESSAGES, true)
    val scheduledMessagesEnabled: Boolean get() = getBoolean(MaxPmsKeys.SCHEDULED_MESSAGES_ENABLED, true)
    val multipinDialogEnabled: Boolean get() = getBoolean(MaxPmsKeys.MULTIPIN_DIALOG, true)
    val multipinChatEnabled: Boolean get() = getBoolean(MaxPmsKeys.MULTIPIN_CHAT, true)
    val multipinChannelEnabled: Boolean get() = getBoolean(MaxPmsKeys.MULTIPIN_CHANNEL, true)
    val multipinForAllLimit: Int get() = getInt(MaxPmsKeys.MULTIPIN_FORALL_LIMIT, 5).coerceIn(1, 20)
    val multipinForMeLimit: Int get() = getInt(MaxPmsKeys.MULTIPIN_FORME_LIMIT, 5).coerceIn(1, 20)
    val storiesDoubleTapReaction: Boolean get() = getBoolean(MaxPmsKeys.STORIES_DOUBLE_TAP_REACTION, true)
    val storiesOpeningAnimation: Boolean get() = getBoolean(MaxPmsKeys.STORIES_OPENING_ANIMATION, true)
    val storiesPortraitEncoding: Boolean get() = getBoolean(MaxPmsKeys.STORIES_PORTRAIT_ENCODING, true)
    val p2pCallsEnabled: Boolean get() = getBoolean(MaxPmsKeys.P2P_CALLS_ENABLED, true)
    val p2gCallsEnabled: Boolean get() = getBoolean(MaxPmsKeys.P2G_CALLS_ENABLED, true)
    val callsHoldEnabled: Boolean get() = getBoolean(MaxPmsKeys.CALLS_HOLD_ENABLED, true)
    val callsReconnectUntilAnswer: Boolean get() = getBoolean(MaxPmsKeys.CALLS_RECONNECT_UNTIL_ANSWER, true)
    val callsUnansweredTimeoutMs: Long get() = getLong(MaxPmsKeys.CALLS_UNANSWERED_TIMEOUT_MS, 45_000L).coerceIn(15_000L, 120_000L)
    val callsLockScreenPermissionSheet: Boolean get() = getBoolean(MaxPmsKeys.CALLS_LOCK_SCREEN_PERMISSION_SHEET, true)
    val folderArchiveEnabled: Boolean get() = getBoolean(MaxPmsKeys.FOLDER_ARCHIVE, true)
    val foldersExcludeChatsEnabled: Boolean get() = getBoolean(MaxPmsKeys.FOLDERS_EXCLUDE_CHATS, true)
    val folderMentionFilterEnabled: Boolean get() = getBoolean(MaxPmsKeys.FOLDER_MENTION_FILTER, true)
    val searchShortnamesEnabled: Boolean get() = getBoolean(MaxPmsKeys.SEARCH_SHORTNAMES, true)
    val searchBotShortnamesEnabled: Boolean get() = getBoolean(MaxPmsKeys.SEARCH_BOT_SHORTNAMES, true)
    val channelSwitchEnabled: Boolean get() = getBoolean(MaxPmsKeys.CHANNEL_SWITCH_ENABLED, true)
    val viewsCountEnabled: Boolean get() = getBoolean(MaxPmsKeys.VIEWS_COUNT_ENABLED, true)
    val forwardedPostViewsEnabled: Boolean get() = getBoolean(MaxPmsKeys.FORWARDED_POST_VIEWS, true)
    val pollsV2Enabled: Boolean get() = getBoolean(MaxPmsKeys.POLLS_V2, true)
    val multiaccountEnabled: Boolean get() = getBoolean(MaxPmsKeys.MULTIACCOUNT, true)
    val showVpnSnackbar: Boolean get() = getBoolean(MaxPmsKeys.SHOW_VPN_SNACKBAR, false)
    val apiEndpointsRotationEnabled: Boolean get() = getBoolean(MaxPmsKeys.API_ENDPOINTS_ROTATION, true)
    val failoverHosts: List<String> get() = getStringList(MaxPmsKeys.FAILOVER_HOSTS)

    // --- MAX 1.4 Typed PMS Accessors (610-key schema) ---
    val uploadRetryWithNewUrl: Boolean get() = getBoolean(MaxPmsKeys.UPLOAD_RETRY_WITH_NEW_URL, true)
    val uploadFileStatusWithValidation: Boolean get() = getBoolean(MaxPmsKeys.UPLOAD_FILE_STATUS_WITH_VALIDATION, true)
    val opcodeBackoffEnabled: Boolean get() = getBoolean(MaxPmsKeys.OPCODE_BACKOFF, true)
    val msgGetReactionsVisibleOnly: Boolean get() = getBoolean(MaxPmsKeys.MSG_GET_REACTIONS_VISIBLE_ONLY, true)
    val oneVideoDecoderRetry: Boolean get() = getBoolean(MaxPmsKeys.ONE_VIDEO_DECODER_RETRY, true)
    val webviewSslRecheckEnabled: Boolean get() = getBoolean(MaxPmsKeys.WEBVIEW_SSL_RECHECK, true)
    val webappPrV2Enabled: Boolean get() = getBoolean(MaxPmsKeys.WEBAPP_PR_V2, true)
    val p2pBusinessStatusBannerEnabled: Boolean get() = getBoolean(MaxPmsKeys.P2P_BUSINESS_STATUS_BANNER, true)
    val pmbInlineEnabled: Boolean get() = getBoolean(MaxPmsKeys.PMB_INLINE, true)
    val chatPinShortcutEnabled: Boolean get() = getBoolean(MaxPmsKeys.CHAT_PIN_SHORTCUT, true)
    val showVolumeSliderEnabled: Boolean get() = getBoolean(MaxPmsKeys.SHOW_VOLUME_SLIDER, true)
    val callRecordSelfSoundEnabled: Boolean get() = getBoolean(MaxPmsKeys.CALL_RECORD_SELF_SOUND, true)
    val callsUserNameEnabled: Boolean get() = getBoolean(MaxPmsKeys.CALLS_USER_NAME, true)
    val callsConnectionTextEnabled: Boolean get() = getBoolean(MaxPmsKeys.CALLS_CONNECTION_TEXT, true)
    val callsUnstableTextEnabled: Boolean get() = getBoolean(MaxPmsKeys.CALLS_UNSTABLE_TEXT, true)
    val callsNetworkWaitIndicatorEnabled: Boolean get() = getBoolean(MaxPmsKeys.CALLS_NETWORK_WAIT_INDICATOR, true)
    val callsPipHoldEnabled: Boolean get() = getBoolean(MaxPmsKeys.CALLS_PIP_HOLD, true)
    val filterStaleCallPushEnabled: Boolean get() = getBoolean(MaxPmsKeys.FILTER_STALE_CALL_PUSH, true)
    val storiesStickerpostLayerEnabled: Boolean get() = getBoolean(MaxPmsKeys.STORIES_STICKERPOST_LAYER, true)
    val storiesChannelEntryPointEnabled: Boolean get() = getBoolean(MaxPmsKeys.STORIES_CHANNEL_ENTRY_POINT, true)
    val storiesDefaultTtlOptionsHours: List<Int>
        get() = getStringList(MaxPmsKeys.STORIES_DEFAULT_TTL_OPTIONS)
            .mapNotNull { it.toIntOrNull()?.takeIf { h -> h in 1..168 } }
            .ifEmpty { listOf(6, 12, 24, 48) }
    val searchLimitsResultsEnabled: Boolean get() = getBoolean(MaxPmsKeys.SEARCH_LIMITS_RESULTS, true)
    val localCollapsedLimit: Int get() = getInt(MaxPmsKeys.LOCAL_COLLAPSED_LIMIT, 5).coerceIn(3, 50)
    val globalCollapsedLimit: Int get() = getInt(MaxPmsKeys.GLOBAL_COLLAPSED_LIMIT, 10).coerceIn(5, 50)
    val globalExpandedLimit: Int get() = getInt(MaxPmsKeys.GLOBAL_EXPANDED_LIMIT, 40).coerceIn(10, 100)
    val channelRecomAllSubscriptionsEnabled: Boolean get() = getBoolean(MaxPmsKeys.CHANNEL_RECOM_ALL_SUBSCRIPTIONS, true)
    val channelRecomRefetchEnabled: Boolean get() = getBoolean(MaxPmsKeys.CHANNEL_RECOM_REFETCH, true)
    val channelRecomWithoutSubEnabled: Boolean get() = getBoolean(MaxPmsKeys.CHANNEL_RECOM_WITHOUT_SUB, false)

    fun toDisplayMap(): Map<String, String> {
        val merged = LinkedHashMap<String, String>(totalEffectiveKeys)
        for (k in MaxPmsKeys.ALL_KEYS) {
            val v = serverValues[k] ?: MaxPmsKeys.DEFAULT_VALUES[k]
            if (v != null) {
                merged[k] = formatElement(v)
            }
        }
        for ((k, v) in serverValues) {
            merged[k] = formatElement(v)
        }
        return merged
    }

    fun serializeServerValuesJson(): String {
        val obj = buildJsonObject {
            for ((k, v) in serverValues) {
                put(k, v)
            }
        }
        return MaxPacketCodec.json.encodeToString(JsonObject.serializer(), obj)
    }

    companion object {
        private fun formatElement(el: JsonElement): String = when (el) {
            is JsonPrimitive -> el.contentOrNull ?: el.toString()
            else -> el.toString()
        }

        fun fromPersistedJson(rawJson: String?, configHash: String = "", updatedAtMs: Long = 0L): MaxPmsConfigSnapshot {
            if (rawJson.isNullOrBlank()) return MaxPmsConfigSnapshot(configHash = configHash, updatedAtMs = updatedAtMs)
            return runCatching {
                val obj = MaxPacketCodec.json.parseToJsonElement(rawJson) as? JsonObject
                    ?: return MaxPmsConfigSnapshot(configHash = configHash, updatedAtMs = updatedAtMs)
                val map = LinkedHashMap<String, JsonElement>(obj.size)
                for ((k, v) in obj) {
                    if (k.isNotBlank()) map[k] = v
                }
                MaxPmsConfigSnapshot(
                    serverValues = map,
                    configHash = configHash,
                    updatedAtMs = updatedAtMs
                )
            }.getOrDefault(MaxPmsConfigSnapshot(configHash = configHash, updatedAtMs = updatedAtMs))
        }
    }
}
