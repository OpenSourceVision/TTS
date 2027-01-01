package com.example.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Single source of truth for exporting, parsing, atomically importing,
 * and persisting local/auto rule backups.
 */
class RuleBackupRepository(
    private val context: Context,
    private val appDao: AppDao
) {
    companion object {
        private const val PREFS_NAME = "tts_persistent_backup"
        private const val PREFS_KEY_AUTO_RULES = "auto_backup_rules"

        /**
         * Parses a rules JSON array into validated (group, rules) pairs in memory.
         * Returns null if empty or malformed so callers never wipe existing data.
         */
        fun parseRulesArray(rulesJson: String): List<Pair<RuleGroupEntity, List<RuleEntity>>>? {
            val trimmed = rulesJson.trim()
            if (trimmed.isBlank() || trimmed == "[]") return null
            return try {
                val jsonArray = JSONArray(trimmed)
                if (jsonArray.length() == 0) return null

                val result = mutableListOf<Pair<RuleGroupEntity, List<RuleEntity>>>()
                for (i in (jsonArray.length() - 1) downTo 0) {
                    val groupObj = jsonArray.getJSONObject(i)
                    val groupName = groupObj.getString("groupName")
                    val groupReplacement = groupObj.optString("groupReplacement", "")
                    val group = RuleGroupEntity(name = groupName, replacement = groupReplacement)

                    val rulesArray = groupObj.optJSONArray("rules") ?: JSONArray()
                    val parsedRules = mutableListOf<RuleEntity>()
                    for (j in (rulesArray.length() - 1) downTo 0) {
                        val ruleObj = rulesArray.getJSONObject(j)
                        parsedRules.add(
                            RuleEntity(
                                groupId = 0L,
                                target = ruleObj.getString("target"),
                                replacement = ruleObj.getString("replacement"),
                                matchWord = ruleObj.optString("matchWord", ""),
                                isForwardMatch = ruleObj.optBoolean("isForwardMatch", true),
                                isEnabled = ruleObj.optBoolean("isEnabled", true)
                            )
                        )
                    }
                    result.add(Pair(group, parsedRules))
                }
                result
            } catch (_: Exception) {
                null
            }
        }
    }

    suspend fun exportRulesToJsonString(): String = withContext(Dispatchers.IO) {
        try {
            val groups = appDao.getAllRuleGroups()
            val allRules = appDao.getAllRules()
            val rulesByGroup = allRules.groupBy { it.groupId }

            val jsonArray = JSONArray()
            for (group in groups) {
                val groupObj = JSONObject().apply {
                    put("groupName", group.name)
                    put("groupReplacement", group.replacement)
                    val rulesArray = JSONArray()
                    for (rule in rulesByGroup[group.id].orEmpty()) {
                        rulesArray.put(
                            JSONObject().apply {
                                put("target", rule.target)
                                put("replacement", rule.replacement)
                                put("matchWord", rule.matchWord)
                                put("isForwardMatch", rule.isForwardMatch)
                                put("isEnabled", rule.isEnabled)
                            }
                        )
                    }
                    put("rules", rulesArray)
                }
                jsonArray.put(groupObj)
            }
            jsonArray.toString(2)
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun buildCombinedBackupJson(): String = withContext(Dispatchers.IO) {
        try {
            val settings = appDao.getSettings() ?: SettingsEntity()
            val rulesStr = exportRulesToJsonString()
            if (rulesStr.isBlank()) return@withContext ""
            val combined = CombinedBackupPackage(
                version = 1,
                rulesPackage = BackupPackage(version = 1, rulesJson = rulesStr),
                webdavPackage = WebDavConfigPackage(
                    version = 1,
                    webdavUrl = settings.webdavUrl,
                    webdavUsername = settings.webdavUsername,
                    webdavPassword = settings.webdavPassword,
                    webdavDir = settings.webdavDir,
                    webdavPath = settings.webdavPath
                )
            )
            combined.toJsonString()
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun importBackupPackage(backup: BackupPackage, updateAutoBackup: Boolean = true): Boolean {
        val parsed = withContext(Dispatchers.IO) {
            parseRulesArray(backup.rulesJson)
        } ?: return false

        val ok = withContext(Dispatchers.IO) {
            try {
                appDao.replaceAllRuleGroupsAndRules(parsed)
                RuleCache.clear()
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
        if (ok && updateAutoBackup) {
            saveAutoBackup()
        }
        return ok
    }

    suspend fun tryParseAndImportBackup(content: String): Boolean {
        if (content.isBlank()) return false
        val combined = CombinedBackupPackage.fromJsonString(content)
        if (combined?.rulesPackage != null) {
            if (importBackupPackage(combined.rulesPackage, updateAutoBackup = false)) return true
        }
        val pkg = BackupPackage.fromJsonString(content)
        if (pkg != null) {
            if (importBackupPackage(pkg, updateAutoBackup = false)) return true
        }
        val trimmed = content.trim()
        if (trimmed.startsWith("[") && trimmed.endsWith("]")) {
            return importBackupPackage(BackupPackage(version = 1, rulesJson = trimmed), updateAutoBackup = false)
        }
        return false
    }

    suspend fun saveAutoBackup() {
        withContext(Dispatchers.IO) {
            try {
                val jsonStr = exportRulesToJsonString()
                if (jsonStr.isBlank() || jsonStr == "[]") return@withContext
                val pkgStr = BackupPackage(version = 1, rulesJson = jsonStr).toJsonString()

                try {
                    context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putString(PREFS_KEY_AUTO_RULES, pkgStr)
                        .apply()
                } catch (e: Exception) {
                    e.printStackTrace()
                }

                LocalBackupStorageHelper.saveToTtsDirectory(
                    context = context,
                    content = pkgStr,
                    fileName = LocalBackupStorageHelper.AUTO_BACKUP_FILE_NAME
                )
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    suspend fun clearAutoBackup() {
        withContext(Dispatchers.IO) {
            try {
                context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .remove(PREFS_KEY_AUTO_RULES)
                    .apply()
            } catch (e: Exception) {
                e.printStackTrace()
            }
            LocalBackupStorageHelper.deleteFromTtsDirectory(
                context = context,
                fileName = LocalBackupStorageHelper.AUTO_BACKUP_FILE_NAME
            )
        }
    }

    suspend fun restoreFromLocalAutoBackup(): Boolean = withContext(Dispatchers.IO) {
        // 1. SharedPreferences
        try {
            val prefContent = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREFS_KEY_AUTO_RULES, null)
            if (!prefContent.isNullOrBlank() && tryParseAndImportBackup(prefContent)) {
                return@withContext true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 2. Default TTS directory (Download/TTS, Documents/TTS, app TTS dirs)
        try {
            val ttsDirBackup = LocalBackupStorageHelper.readFromTtsDirectory(
                context = context,
                preferredFileNames = listOf(
                    LocalBackupStorageHelper.AUTO_BACKUP_FILE_NAME,
                    LocalBackupStorageHelper.BACKUP_FILE_NAME
                )
            )
            if (ttsDirBackup != null && tryParseAndImportBackup(ttsDirBackup.first)) {
                return@withContext true
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }

        // 3. Legacy paths compatibility
        val legacyFiles = listOfNotNull(
            File(context.filesDir, "tts_rules_auto_backup.json"),
            context.getExternalFilesDir(null)?.let { File(it, "tts_rules_auto_backup.json") },
            context.getExternalFilesDir(null)?.let { File(it, "tts_rules_backup.json") }
        )
        for (file in legacyFiles) {
            if (file.exists() && file.length() > 0) {
                try {
                    if (tryParseAndImportBackup(file.readText(Charsets.UTF_8))) return@withContext true
                } catch (_: Exception) {
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                val resolver = context.contentResolver
                val projection = arrayOf(MediaStore.MediaColumns._ID)
                resolver.query(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    projection,
                    "${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                    arrayOf("%tts%backup%.json"),
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                )?.use { cursor ->
                    val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                    while (cursor.moveToNext()) {
                        val uri = ContentUris.withAppendedId(
                            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                            cursor.getLong(idCol)
                        )
                        try {
                            val text = resolver.openInputStream(uri)?.use { stream ->
                                stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                            }
                            if (!text.isNullOrBlank() && tryParseAndImportBackup(text)) {
                                return@withContext true
                            }
                        } catch (_: Exception) {
                        }
                    }
                }
            } catch (_: Exception) {
            }
        }

        val publicDirs = listOfNotNull(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        )
        val candidateNames = listOf(
            "tts_rules_auto_backup.json",
            "tts_rules_backup.json",
            "TTS_Rules_Backup.json",
            "TTS_Forwarder_Backup.json"
        )
        for (dir in publicDirs) {
            if (!dir.exists() || !dir.isDirectory) continue
            for (name in candidateNames) {
                val file = File(dir, name)
                if (file.exists() && file.length() > 0) {
                    try {
                        if (tryParseAndImportBackup(file.readText(Charsets.UTF_8))) return@withContext true
                    } catch (_: Exception) {
                    }
                }
            }
        }
        false
    }
}
