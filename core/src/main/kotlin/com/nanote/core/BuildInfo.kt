package com.nanote.core

/**
 * Single source of truth for the app version.
 * Mirrors the web app convention (Nanote-Web src/lib/nanote/version.ts).
 */
object BuildInfo {
    const val APP_NAME = "Nanote"
    const val APP_VERSION = "2.0.0"

    /** Web app version this native port was migrated from. */
    const val WEB_BASE_VERSION = "1.9.1"

    const val RELEASES_URL = "https://github.com/ahmedhaidr999-droid/Nanote-Android/releases"
}
