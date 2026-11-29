package com.versionhunterx.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.versionhunterx.core.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

data class UiState(
    val query: String = "",
    val loading: Boolean = false,
    val error: String? = null,
    val results: List<RepoResult> = emptyList(),
    val options: SearchOptions = SearchOptions(),
    val selected: RepoResult? = null,
    val releases: List<ReleaseInfo> = emptyList(),
    val readmeOriginal: String? = null,
    val readmeTranslated: String? = null,
    val aiSummary: String? = null,
    val download: DlState? = null,
    val downloadedFile: File? = null,
    val report: ApkReport? = null,
    val reportExplained: String? = null,
    val busy: String? = null,
    val favorites: List<RepoResult> = emptyList(),
    val history: List<String> = emptyList(),
    val updates: List<UpdateStatus> = emptyList(),
    val message: String? = null
)

class VersionHunterViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    val settings = SecureSettings(ctx)
    private val favs = FavoritesStore(ctx)
    private val hist = HistoryStore(ctx)
    private val tracked = TrackedStore(ctx)

    private val _ui = MutableStateFlow(UiState(favorites = favs.all(), history = hist.all()))
    val ui = _ui.asStateFlow()
    private var searchJob: Job? = null
    private var dlJob: Job? = null
    private var lastChecksumUrl: String? = null

    private fun err(e: Throwable) = e.message ?: "Неизвестная ошибка"

    fun setQuery(q: String) = _ui.update { it.copy(query = q) }
    fun setOptions(o: SearchOptions) = _ui.update { it.copy(options = o) }
    fun clearMessage() = _ui.update { it.copy(message = null, error = null) }

    fun search(q: String = _ui.value.query) {
        if (q.isBlank()) return
        hist.add(q)
        searchJob?.cancel()
        _ui.update { it.copy(query = q, loading = true, error = null, history = hist.all()) }
        searchJob = viewModelScope.launch {
            runCatching { SourceSearch.searchAll(q, _ui.value.options, settings.githubToken.ifBlank { null }) }
                .onSuccess { r -> _ui.update { it.copy(loading = false, results = r, error = if (r.isEmpty()) "Ничего не найдено" else null) } }
                .onFailure { e -> _ui.update { it.copy(loading = false, error = err(e)) } }
        }
    }

    fun open(r: RepoResult) {
        _ui.update { it.copy(selected = r, releases = emptyList(), readmeOriginal = null, readmeTranslated = null, aiSummary = null,
            download = null, downloadedFile = null, report = null, reportExplained = null) }
        viewModelScope.launch {
            val token = settings.githubToken.ifBlank { null }
            runCatching { SourceSearch.releases(r.source, r.fullName, token) }.onSuccess { rel -> _ui.update { it.copy(releases = rel) } }
            runCatching { SourceSearch.readme(r.source, r.fullName, token) }.onSuccess { t -> _ui.update { it.copy(readmeOriginal = t) } }
        }
    }

    fun close() = _ui.update { it.copy(selected = null) }

    fun translateReadme() = withKey(settings.aiKey, "Добавь ключ Anthropic в настройках") {
        val text = _ui.value.readmeOriginal ?: return@withKey
        busy("Перевожу README…") {
            val out = AiTranslator(settings.aiKey).translate(text, settings.targetLang)
            _ui.update { it.copy(readmeTranslated = out) }
        }
    }

    fun summarize() = withKey(settings.aiKey, "Добавь ключ Anthropic в настройках") {
        val text = _ui.value.readmeOriginal ?: return@withKey
        busy("Читаю README…") {
            val out = AiAssistant(settings.aiKey).whatIsThis(text, settings.targetLang)
            _ui.update { it.copy(aiSummary = out) }
        }
    }

    fun download(asset: ApkAsset) {
        dlJob?.cancel()
        lastChecksumUrl = asset.checksumUrl
        dlJob = viewModelScope.launch {
            Downloader.download(ctx, asset).collect { st ->
                _ui.update { it.copy(download = st, downloadedFile = (st as? DlState.Done)?.file ?: it.downloadedFile) }
                if (st is DlState.Done) scan(st.file)
            }
        }
    }

    fun cancelDownload() { dlJob?.cancel(); _ui.update { it.copy(download = null) } }

    fun scan(file: File) = busy("Проверяю файл…") {
        val rep = SafetyScanner.analyze(ctx, file, settings.virusTotalKey, lastChecksumUrl)
        _ui.update { it.copy(report = rep, reportExplained = null) }
    }

    fun explainReport() = withKey(settings.aiKey, "Добавь ключ Anthropic в настройках") {
        val rep = _ui.value.report ?: return@withKey
        busy("ИИ разбирает отчёт…") {
            val out = AiAssistant(settings.aiKey).explainReport(rep, settings.targetLang)
            _ui.update { it.copy(reportExplained = out) }
        }
    }

    fun install() {
        val f = _ui.value.downloadedFile ?: return
        val risk = _ui.value.report?.risk
        if (risk == RiskLevel.HIGH) { _ui.update { it.copy(message = "Установка заблокирована: высокий риск. Проверь отчёт.") }; return }
        if (!Installer.install(ctx, f)) _ui.update { it.copy(message = "Разреши установку из этого приложения и нажми ещё раз") }
    }

    fun toggleFavorite(r: RepoResult) { favs.toggle(r); _ui.update { it.copy(favorites = favs.all()) } }
    fun isFavorite(r: RepoResult) = favs.isFav(r)
    fun removeHistory(q: String) { hist.remove(q); _ui.update { it.copy(history = hist.all()) } }
    fun clearHistory() { hist.clear(); _ui.update { it.copy(history = emptyList()) } }

    fun trackUpdates(r: RepoResult, packageName: String?) {
        tracked.add(Tracked(r.source, r.fullName, packageName?.ifBlank { null }, r.latestVersion))
        UpdateWorker.schedule(ctx)
        _ui.update { it.copy(message = "Слежу за обновлениями: ${r.fullName}") }
    }

    fun checkUpdates() = busy("Проверяю обновления…") {
        val list = UpdateChecker.checkAll(ctx, tracked.all(), settings.githubToken.ifBlank { null })
        _ui.update { it.copy(updates = list, message = if (list.none { s -> s.hasUpdate }) "Все версии актуальны" else null) }
    }

    fun clearDownloads() { val mb = Downloader.clearCache(ctx) / 1024 / 1024; _ui.update { it.copy(message = "Очищено: $mb МБ") } }

    private fun withKey(key: String, msg: String, block: () -> Unit) { if (key.isBlank()) _ui.update { it.copy(message = msg) } else block() }

    private fun busy(label: String, block: suspend () -> Unit) {
        _ui.update { it.copy(busy = label) }
        viewModelScope.launch {
            runCatching { block() }.onFailure { e -> _ui.update { it.copy(message = err(e)) } }
            _ui.update { it.copy(busy = null) }
        }
    }
}
