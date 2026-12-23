package io.github.easybuster200.wardrobe.data

private const val DAY = 24 * 60 * 60 * 1000L

/** When the wardrobe was last backed up, and until when the reminder was put off. Zero means never. */
data class BackupTimes(val last: Long, val snoozedUntil: Long)

/** True when something was added since the last backup, and that backup (or the first item) is a month old. */
fun BackupTimes.isBackupDue(items: List<Item>, outfits: List<Outfit>, now: Long): Boolean {
    val added = items.map { it.createdAt } + outfits.map { it.createdAt }
    if (added.none { it > last }) return false
    val since = if (last > 0) last else added.min()
    return now - since >= 30 * DAY && now >= snoozedUntil
}

/** "Later" keeps the reminder away for a week. */
fun snoozeFrom(now: Long) = now + 7 * DAY
