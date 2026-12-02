package com.myself.app.settings

data class NasSettings(
    val baseUrl: String,
    val username: String,
    val password: String,
    val destinationFolder: String,
    val trustSelfSigned: Boolean,
    /** DSM device id (`did`) from a 2FA login. Null until the phone is trusted. */
    val deviceId: String? = null,
    /** True after DSM asks for a one-time code or revokes the saved device token. */
    val otpNeeded: Boolean = false,
    val baseFolder: String = DEFAULT_BASE_FOLDER,
    val deviceName: String = DEFAULT_DEVICE_NAME,
) {
    val isComplete: Boolean
        get() = baseUrl.isNotBlank() &&
            username.isNotBlank() &&
            password.isNotBlank() &&
            baseFolder.startsWith("/")

    fun healthFolder(): String = child("Samsung Health")
    fun foodFolder(): String = child("Food Log")
    fun workoutFolder(): String = child(WORKOUT_FOLDER)
    fun nutriFolder(): String = child(NUTRI_FOLDER)
    fun mindFolder(): String = child(MIND_FOLDER)

    /** The folder the others are in, absolute and without a trailing slash. */
    fun baseFolderPath(): String {
        val root = baseFolder.trim().trimEnd('/').ifBlank { DEFAULT_BASE_FOLDER }
        return if (root.startsWith("/")) root else "/$root"
    }

    private fun child(name: String): String = "${baseFolderPath()}/$name"

    companion object {
        const val DEFAULT_BASE_URL = ""
        const val DEFAULT_BASE_FOLDER = "/MyHealth"
        const val DEFAULT_DEVICE_NAME = "Myself"
        const val DEFAULT_FOLDER = "/MyHealth/Samsung Health"

        /** The app's own folders under the base folder. */
        const val WORKOUT_FOLDER = "Workouts"
        const val NUTRI_FOLDER = "Nutrition"
        const val MIND_FOLDER = "Mind"

        fun defaults() = NasSettings(
            baseUrl = DEFAULT_BASE_URL,
            username = "",
            password = "",
            destinationFolder = DEFAULT_FOLDER,
            trustSelfSigned = true,
            baseFolder = DEFAULT_BASE_FOLDER,
            deviceName = DEFAULT_DEVICE_NAME,
        )
    }
}
