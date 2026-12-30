package com.myselfmanager.app.health

class HealthPermissionException(
    message: String,
    val blocksSync: Boolean,
) : Exception(message)
