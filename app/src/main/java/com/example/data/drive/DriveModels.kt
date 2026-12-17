package com.example.data.drive

enum class DriveConnectionStatus {
    DISCONNECTED,
    SYNCING,
    CONNECTED,
    ERROR;

    companion object {
        fun fromString(raw: String?): DriveConnectionStatus {
            return entries.firstOrNull { it.name == raw } ?: DISCONNECTED
        }
    }
}

data class DriveSyncStatusInfo(
    val isConnected: Boolean = false,
    val accountEmail: String? = null,
    val accountDisplayName: String? = null,
    val status: DriveConnectionStatus = DriveConnectionStatus.DISCONNECTED,
    val lastSyncedAt: Long = 0L,
    val errorRawMessage: String? = null,
    val errorFrenchExplanation: String? = null,
    val rootFolderId: String? = null
) {
    val accountLabel: String
        get() = when {
            !accountDisplayName.isNullOrBlank() && !accountEmail.isNullOrBlank() ->
                "$accountDisplayName ($accountEmail)"
            !accountEmail.isNullOrBlank() -> accountEmail
            !accountDisplayName.isNullOrBlank() -> accountDisplayName
            isConnected -> "Compte Google autorisé"
            else -> "Aucun compte connecté"
        }
}
