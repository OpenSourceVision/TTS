package com.example.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.AppDatabase
import com.example.data.BackupPackage
import com.example.data.CombinedBackupPackage
import com.example.data.HistoryEntity
import com.example.data.LocalBackupStorageHelper
import com.example.data.RuleBackupRepository
import com.example.data.RuleCache
import com.example.data.RuleEntity
import com.example.data.RuleGroupEntity
import com.example.data.SettingsEntity
import com.example.data.WebDavConfigPackage
import com.example.data.WebDavHelper
import com.example.util.CrashHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class TtsEngineInfo(
    val packageName: String,
    val label: String
)

enum class GroupSortOrder(val label: String) {
    TIME_ASC("创建时间正序"),
    TIME_DESC("创建时间倒序"),
    NAME_ASC("名称字母正序"),
    NAME_DESC("名称字母倒序"),
    COUNT_DESC("规则数量降序"),
    COUNT_ASC("规则数量升序")
}

private const val PREF_USER_CLEARED_RULES = "user_cleared_rules"

class TtsViewModel(
    // 工厂方法固定传入 applicationContext（随进程存活），ViewModel 持有它不会泄漏 Activity
    @Suppress("StaticFieldLeak") private val context: Context,
    private val database: AppDatabase
) : ViewModel() {

    val appDao = database.appDao()
    private val backupRepo = RuleBackupRepository(context, appDao)
    private val prefs = context.getSharedPreferences("tts_prefs", Context.MODE_PRIVATE)
    private var autoBackupJob: Job? = null

    private val _ruleSortOrder = MutableStateFlow(GroupSortOrder.TIME_ASC)
    val ruleSortOrder: StateFlow<GroupSortOrder> = _ruleSortOrder.asStateFlow()

    fun updateRuleSortOrder(order: GroupSortOrder) {
        _ruleSortOrder.value = order
    }

    val settingsState: StateFlow<SettingsEntity> = appDao.getSettingsFlow()
        .map { it ?: SettingsEntity() }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = SettingsEntity()
        )

    val historyState: StateFlow<List<HistoryEntity>> = appDao.getHistoryFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val ruleGroupsState: StateFlow<List<RuleGroupEntity>> = appDao.getAllRuleGroupsFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    val rulesState: StateFlow<List<RuleEntity>> = appDao.getAllRulesFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _engines = MutableStateFlow<List<TtsEngineInfo>>(emptyList())
    val engines: StateFlow<List<TtsEngineInfo>> = _engines.asStateFlow()

    private val _toastEvent = MutableSharedFlow<String>()
    val toastEvent: SharedFlow<String> = _toastEvent.asSharedFlow()

    private val previewPlayer = TtsPreviewPlayer(
        scope = viewModelScope,
        appDao = appDao,
        onErrorMessage = { msg -> _toastEvent.emit(msg) }
    )
    val isTesting: StateFlow<Boolean> = previewPlayer.isTesting

    init {
        viewModelScope.launch(Dispatchers.IO) {
            LocalBackupStorageHelper.ensureLocalTtsDirs(context)

            if (appDao.getSettings() == null) {
                appDao.saveSettings(SettingsEntity())
            }

            val existingGroups = appDao.getAllRuleGroups()
            // 用户主动清空规则后不再自动回填（区分「首次安装空库」与「主动清空」）
            if (existingGroups.isEmpty() && !prefs.getBoolean(PREF_USER_CLEARED_RULES, false)) {
                val restoredLocally = backupRepo.restoreFromLocalAutoBackup()
                if (!restoredLocally) {
                    val settings = appDao.getSettings()
                    var restoredWebDav = false
                    if (settings != null && settings.webdavUrl.isNotBlank()) {
                        val rulesFileName = settings.webdavPath.ifBlank { "tts_rules_backup.json" }
                        val downloadResult = WebDavHelper.downloadFile(
                            url = settings.webdavUrl,
                            username = settings.webdavUsername,
                            password = settings.webdavPassword,
                            dirName = settings.webdavDir,
                            fileName = rulesFileName
                        )
                        if (downloadResult.isSuccess) {
                            restoredWebDav = backupRepo.tryParseAndImportBackup(downloadResult.getOrThrow())
                        }
                    }
                    if (!restoredWebDav) {
                        setupDefaultReferenceRules()
                    }
                }
            } else {
                backupRepo.saveAutoBackup()
            }
        }
    }

    private fun scheduleAutoBackup() {
        autoBackupJob?.cancel()
        autoBackupJob = viewModelScope.launch {
            delay(800)
            backupRepo.saveAutoBackup()
        }
    }

    private suspend fun setupDefaultReferenceRules() {
        val group1Id = appDao.insertRuleGroup(RuleGroupEntity(name = "重-虫", replacement = ""))
        appDao.insertRule(
            RuleEntity(
                groupId = group1Id,
                target = "一重",
                replacement = "一虫",
                matchWord = "",
                isForwardMatch = true,
                isEnabled = true
            )
        )

        val group2Id = appDao.insertRuleGroup(RuleGroupEntity(name = "重-众", replacement = ""))
        appDao.insertRule(
            RuleEntity(
                groupId = group2Id,
                target = "重要",
                replacement = "众要",
                matchWord = "",
                isForwardMatch = true,
                isEnabled = true
            )
        )

        RuleCache.clear()
    }

    fun resetToDefaultTemplate() {
        viewModelScope.launch(Dispatchers.IO) {
            appDao.clearAllRules()
            appDao.clearAllRuleGroups()
            setupDefaultReferenceRules()
            scheduleAutoBackup()
            _toastEvent.emit("已恢复默认规则（重-虫、重-众）")
        }
    }

    fun loadEngines(context: Context) {
        viewModelScope.launch {
            val list = previewPlayer.loadEngines(context)
            _engines.value = list
            withContext(Dispatchers.IO) {
                val settings = appDao.getSettings() ?: SettingsEntity()
                if (list.isNotEmpty() && (settings.targetEnginePackage.isEmpty() || list.none { it.packageName == settings.targetEnginePackage })) {
                    appDao.saveSettings(settings.copy(targetEnginePackage = list.first().packageName))
                }
            }
        }
    }

    fun updateSettings(settings: SettingsEntity) {
        viewModelScope.launch {
            appDao.saveSettings(settings)
        }
    }

    fun playTest(context: Context, text: String, enginePackage: String, rate: Float, pitch: Float) {
        previewPlayer.play(context, text, enginePackage, rate, pitch)
    }

    fun stopTest() {
        previewPlayer.stop()
    }

    fun clearHistory() {
        viewModelScope.launch {
            appDao.clearHistory()
            CrashHandler.clearCrashLogs(context)
            _toastEvent.emit("所有请求日志和崩溃记录已清空")
        }
    }

    fun copyLegadoConfig(context: Context, ipType: String = "127.0.0.1") {
        viewModelScope.launch {
            val ip = if (ipType == "127.0.0.1") "127.0.0.1" else LegadoConfigHelper.getWifiIpAddress(context)
            val json = LegadoConfigHelper.buildConfigJson(ip, settingsState.value.port)
            LegadoConfigHelper.copyToClipboard(context, json)
            _toastEvent.emit("已复制到剪切板")
        }
    }

    fun importToLegado(context: Context, ipType: String = "127.0.0.1") {
        viewModelScope.launch {
            val ip = if (ipType == "127.0.0.1") "127.0.0.1" else LegadoConfigHelper.getWifiIpAddress(context)
            val json = LegadoConfigHelper.buildConfigJson(ip, settingsState.value.port)
            if (LegadoConfigHelper.launchImportIntent(context, json)) {
                _toastEvent.emit("已调起【阅读】App导入配置")
            } else {
                LegadoConfigHelper.copyToClipboard(context, json)
                _toastEvent.emit("未检测到阅读App，已自动复制配置JSON到剪贴板，请在阅读App中手动导入。")
            }
        }
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean =
        LegadoConfigHelper.isIgnoringBatteryOptimizations(context)

    fun requestIgnoreBatteryOptimizations(context: Context) {
        if (!LegadoConfigHelper.openBatteryOptimizationSettings(context)) {
            viewModelScope.launch {
                _toastEvent.emit("请手动在系统设置中允许本应用后台运行（加入电池优化白名单）")
            }
        }
    }

    fun addRuleGroup(name: String, replacement: String) {
        viewModelScope.launch {
            if (name.isBlank()) {
                _toastEvent.emit("分组名称不能为空")
                return@launch
            }
            appDao.insertRuleGroup(RuleGroupEntity(name = name, replacement = replacement))
            RuleCache.clear()
            scheduleAutoBackup()
            _toastEvent.emit("新增分组 '$name' 成功")
        }
    }

    fun updateRuleGroup(groupId: Long, name: String, replacement: String) {
        viewModelScope.launch {
            if (name.isBlank()) {
                _toastEvent.emit("分组名称不能为空")
                return@launch
            }
            val existing = appDao.getAllRuleGroups().find { it.id == groupId } ?: return@launch
            appDao.insertRuleGroup(existing.copy(name = name, replacement = replacement))
            val rules = appDao.getRulesForGroup(groupId)
            for (rule in rules) {
                if (rule.target == existing.name) {
                    appDao.insertRule(rule.copy(target = name))
                }
            }
            RuleCache.clear()
            scheduleAutoBackup()
            _toastEvent.emit("修改分组成功")
        }
    }

    fun deleteRuleGroup(groupId: Long) {
        viewModelScope.launch {
            appDao.deleteRuleGroupById(groupId)
            appDao.deleteRulesByGroupId(groupId)
            RuleCache.clear()
            scheduleAutoBackup()
            _toastEvent.emit("已删除该分组及其全部规则")
        }
    }

    fun addRule(groupId: Long, target: String, replacement: String, matchWord: String, isForwardMatch: Boolean) {
        viewModelScope.launch {
            if (target.isBlank() || replacement.isBlank()) {
                _toastEvent.emit("目标字与替换字不能为空")
                return@launch
            }
            appDao.insertRule(
                RuleEntity(
                    groupId = groupId,
                    target = target,
                    replacement = replacement,
                    matchWord = matchWord,
                    isForwardMatch = isForwardMatch
                )
            )
            RuleCache.clear()
            scheduleAutoBackup()
            _toastEvent.emit("新增规则成功")
        }
    }

    fun updateRule(ruleId: Long, target: String, replacement: String) {
        viewModelScope.launch {
            if (target.isBlank() || replacement.isBlank()) {
                _toastEvent.emit("目标正则与替换字不能为空")
                return@launch
            }
            val existing = appDao.getAllRules().find { it.id == ruleId } ?: return@launch
            appDao.insertRule(existing.copy(target = target, replacement = replacement))
            RuleCache.clear()
            scheduleAutoBackup()
            _toastEvent.emit("修改规则成功")
        }
    }

    fun deleteRule(ruleId: Long) {
        viewModelScope.launch {
            appDao.deleteRuleById(ruleId)
            RuleCache.clear()
            scheduleAutoBackup()
            _toastEvent.emit("删除规则成功")
        }
    }

    fun clearAllRules() {
        autoBackupJob?.cancel()
        autoBackupJob = null
        viewModelScope.launch {
            appDao.clearAllRuleGroups()
            appDao.clearAllRules()
            RuleCache.clear()
            prefs.edit().putBoolean(PREF_USER_CLEARED_RULES, true).apply()
            backupRepo.clearAutoBackup()
            _toastEvent.emit("所有发音与替换规则已清空")
        }
    }

    fun toggleRuleEnabled(rule: RuleEntity) {
        viewModelScope.launch {
            appDao.insertRule(rule.copy(isEnabled = !rule.isEnabled))
            RuleCache.clear()
            scheduleAutoBackup()
            _toastEvent.emit("规则状态已更新")
        }
    }

    fun testWebDavConnection(url: String, username: String, password: String, dirName: String = "", onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            onResult(WebDavHelper.testConnection(url, username, password, dirName))
        }
    }

    fun backupToWebDav(onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            try {
                val settings = appDao.getSettings() ?: SettingsEntity()
                if (settings.webdavUrl.isBlank()) {
                    onResult(Result.failure(Exception("请先配置 WebDav 服务器地址")))
                    return@launch
                }

                val rulesStr = backupRepo.exportRulesToJsonString()
                val rulesPkg = BackupPackage(version = 1, rulesJson = rulesStr)
                val rulesFileName = settings.webdavPath.ifBlank { "tts_rules_backup.json" }
                val rulesResult = WebDavHelper.uploadFile(
                    url = settings.webdavUrl,
                    username = settings.webdavUsername,
                    password = settings.webdavPassword,
                    dirName = settings.webdavDir,
                    fileName = rulesFileName,
                    content = rulesPkg.toJsonString()
                )
                if (rulesResult.isFailure) {
                    onResult(rulesResult)
                    return@launch
                }

                val webdavPkg = WebDavConfigPackage(
                    version = 1,
                    webdavUrl = settings.webdavUrl,
                    webdavUsername = settings.webdavUsername,
                    webdavPassword = settings.webdavPassword,
                    webdavDir = settings.webdavDir,
                    webdavPath = settings.webdavPath
                )
                val webdavResult = WebDavHelper.uploadFile(
                    url = settings.webdavUrl,
                    username = settings.webdavUsername,
                    password = settings.webdavPassword,
                    dirName = settings.webdavDir,
                    fileName = "webdav_config.json",
                    content = webdavPkg.toJsonString()
                )

                if (webdavResult.isSuccess) {
                    _toastEvent.emit("云端备份成功")
                    onResult(Result.success(Unit))
                } else {
                    onResult(webdavResult)
                }
            } catch (e: Exception) {
                onResult(Result.failure(e))
            }
        }
    }

    fun restoreFromWebDav(onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            try {
                val settings = appDao.getSettings() ?: SettingsEntity()
                if (settings.webdavUrl.isBlank()) {
                    onResult(Result.failure(Exception("请先配置 WebDav 服务器地址")))
                    return@launch
                }

                var restoredRules = false
                var restoredWebDav = false

                val rulesFileName = settings.webdavPath.ifBlank { "tts_rules_backup.json" }
                val downloadRulesResult = WebDavHelper.downloadFile(
                    url = settings.webdavUrl,
                    username = settings.webdavUsername,
                    password = settings.webdavPassword,
                    dirName = settings.webdavDir,
                    fileName = rulesFileName
                )
                if (downloadRulesResult.isSuccess) {
                    val pkg = BackupPackage.fromJsonString(downloadRulesResult.getOrThrow())
                    if (pkg != null) {
                        restoredRules = backupRepo.importBackupPackage(pkg)
                    }
                }

                val currentSettings = appDao.getSettings() ?: SettingsEntity()
                val downloadWebDavResult = WebDavHelper.downloadFile(
                    url = currentSettings.webdavUrl,
                    username = currentSettings.webdavUsername,
                    password = currentSettings.webdavPassword,
                    dirName = currentSettings.webdavDir,
                    fileName = "webdav_config.json"
                )
                if (downloadWebDavResult.isSuccess) {
                    val pkg = WebDavConfigPackage.fromJsonString(downloadWebDavResult.getOrThrow())
                    if (pkg != null) {
                        appDao.saveSettings(
                            currentSettings.copy(
                                webdavUrl = pkg.webdavUrl,
                                webdavUsername = pkg.webdavUsername,
                                webdavPassword = pkg.webdavPassword,
                                webdavDir = pkg.webdavDir,
                                webdavPath = pkg.webdavPath
                            )
                        )
                        restoredWebDav = true
                    }
                }

                if (restoredRules || restoredWebDav) {
                    _toastEvent.emit("云端恢复成功")
                    onResult(Result.success(Unit))
                } else {
                    onResult(Result.failure(Exception("下载或解析云端备份失败")))
                }
            } catch (e: Exception) {
                onResult(Result.failure(e))
            }
        }
    }

    fun backupToLocalDefaultDir(onResult: (Result<String>) -> Unit) {
        viewModelScope.launch {
            try {
                val saveResult = withContext(Dispatchers.IO) {
                    LocalBackupStorageHelper.ensureLocalTtsDirs(context)
                    val jsonContent = backupRepo.buildCombinedBackupJson()
                    if (jsonContent.isBlank()) {
                        Result.failure(Exception("生成备份配置失败"))
                    } else {
                        LocalBackupStorageHelper.saveToTtsDirectory(
                            context = context,
                            content = jsonContent,
                            fileName = LocalBackupStorageHelper.BACKUP_FILE_NAME
                        )
                    }
                }
                if (saveResult.isSuccess) {
                    _toastEvent.emit("已覆盖备份至 ${saveResult.getOrThrow()}")
                }
                onResult(saveResult)
            } catch (e: Exception) {
                onResult(Result.failure(e))
            }
        }
    }

    fun restoreFromLocalDefaultDir(
        onNotFound: () -> Unit,
        onResult: (Result<String>) -> Unit
    ) {
        viewModelScope.launch {
            try {
                val found = withContext(Dispatchers.IO) {
                    LocalBackupStorageHelper.ensureLocalTtsDirs(context)
                    LocalBackupStorageHelper.readFromTtsDirectory(
                        context = context,
                        preferredFileNames = listOf(
                            LocalBackupStorageHelper.BACKUP_FILE_NAME,
                            LocalBackupStorageHelper.AUTO_BACKUP_FILE_NAME
                        )
                    )
                }
                if (found == null) {
                    onNotFound()
                    return@launch
                }
                val (content, source) = found
                restoreFromLocalString(content) { restoreResult ->
                    if (restoreResult.isSuccess) {
                        onResult(Result.success(source))
                    } else {
                        onResult(Result.failure(restoreResult.exceptionOrNull() ?: Exception("恢复配置失败")))
                    }
                }
            } catch (e: Exception) {
                onResult(Result.failure(e))
            }
        }
    }

    fun restoreFromLocalString(jsonStr: String, onResult: (Result<Unit>) -> Unit) {
        viewModelScope.launch {
            try {
                var restored = false

                val combinedPkg = CombinedBackupPackage.fromJsonString(jsonStr)
                if (combinedPkg != null) {
                    if (combinedPkg.rulesPackage != null) {
                        restored = backupRepo.importBackupPackage(combinedPkg.rulesPackage) || restored
                    }
                    if (combinedPkg.webdavPackage != null) {
                        val currentSettings = appDao.getSettings() ?: SettingsEntity()
                        appDao.saveSettings(
                            currentSettings.copy(
                                webdavUrl = combinedPkg.webdavPackage.webdavUrl,
                                webdavUsername = combinedPkg.webdavPackage.webdavUsername,
                                webdavPassword = combinedPkg.webdavPackage.webdavPassword,
                                webdavDir = combinedPkg.webdavPackage.webdavDir,
                                webdavPath = combinedPkg.webdavPackage.webdavPath
                            )
                        )
                        restored = true
                    }
                    if (restored) {
                        _toastEvent.emit("完整备份恢复成功")
                        onResult(Result.success(Unit))
                        return@launch
                    }
                }

                val rulesPkg = BackupPackage.fromJsonString(jsonStr)
                if (rulesPkg != null) {
                    val success = backupRepo.importBackupPackage(rulesPkg)
                    if (success) {
                        _toastEvent.emit("规则配置恢复成功")
                        onResult(Result.success(Unit))
                    } else {
                        onResult(Result.failure(Exception("导入规则备份数据失败")))
                    }
                    return@launch
                }

                val webdavPkg = WebDavConfigPackage.fromJsonString(jsonStr)
                if (webdavPkg != null) {
                    val settings = appDao.getSettings() ?: SettingsEntity()
                    appDao.saveSettings(
                        settings.copy(
                            webdavUrl = webdavPkg.webdavUrl,
                            webdavUsername = webdavPkg.webdavUsername,
                            webdavPassword = webdavPkg.webdavPassword,
                            webdavDir = webdavPkg.webdavDir,
                            webdavPath = webdavPkg.webdavPath
                        )
                    )
                    _toastEvent.emit("WebDAV 配置恢复成功")
                    onResult(Result.success(Unit))
                    return@launch
                }

                onResult(Result.failure(Exception("配置文件格式无法解析")))
            } catch (e: Exception) {
                onResult(Result.failure(e))
            }
        }
    }

    override fun onCleared() {
        autoBackupJob?.cancel()
        previewPlayer.stop()
        super.onCleared()
    }
}

class TtsViewModelFactory(private val context: Context, private val database: AppDatabase) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(TtsViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return TtsViewModel(context.applicationContext, database) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}
