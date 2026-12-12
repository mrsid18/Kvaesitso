package de.mm20.launcher2.backup

import java.io.File

interface Backupable {
    suspend fun backup(toDir: File)
    suspend fun restore(fromDir: File)

    /** Merge only how often apps are used from a backup, keeping everything else as it is. */
    suspend fun restoreAppRanking(fromDir: File) {}
}