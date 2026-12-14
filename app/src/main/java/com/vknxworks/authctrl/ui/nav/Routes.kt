package com.vknxworks.authctrl.ui.nav

import kotlinx.serialization.Serializable

// Tabs
@Serializable data object CodesRoute
@Serializable data object VaultRoute

// Opened from the profile picture: the You page, and Settings from there
@Serializable data object YouRoute
@Serializable data object SettingsRoute

/** Adding or editing an entry. Blank [uuid]: a new entry (filled in from a scan when there's a draft). */
@Serializable data class EditRoute(val uuid: String = "")

/** The entries a scan, link or file brought in, to pick which to add. */
@Serializable data object ImportPreviewRoute

/** Entries as QR codes, to move them to another phone. Blank [uuids]: all of them; otherwise comma-separated. */
@Serializable data class TransferRoute(val uuids: String = "", val google: Boolean = false)

/** Installed icon packs: add and remove them. */
@Serializable data object IconPacksRoute

@Serializable data object GroupsRoute
