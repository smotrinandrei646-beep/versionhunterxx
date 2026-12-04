package com.versionhunterx

import android.Manifest
import android.app.Application
import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.roundToInt

val SORTS = listOf("Новее", "Больше", "Меньше", "Имя", "Звёзды", "Источник")
val POPULAR = listOf("NewPipe", "Termux", "Aurora Store", "Signal", "Mastodon", "VLC")
const val VERSION = "13.50"

object Dl { val map = mutableMapOf<Long, Apk>(); val auto = mutableSetOf<Long>() }

val LocalDl = staticCompositionLocalOf<(Apk) -> Unit> { {} }

fun sha256(c: Context, uri: Uri): String {
    val md = MessageDigest.getInstance("SHA-256")
    c.contentResolver.openInputStream(uri)!!.use { s ->
        val b = ByteArray(65536)
        while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) }
    }
    return md.digest().joinToString("") { "%02x".format(it) }
}

fun installUri(c: Context, uri: Uri) {
    runCatching {
        c.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

private val ABI_TOKENS = listOf(
    "arm64-v8a" to "arm64-v8a", "arm64" to "arm64-v8a", "armeabi-v7a" to "armeabi-v7a",
    "armv7" to "armeabi-v7a", "x86_64" to "x86_64", "x86" to "x86",
)

fun abiOk(file: String): Boolean {
    val f = file.lowercase()
    if (f.contains("universal")) return true
    val mentioned = ABI_TOKENS.filter { f.contains(it.first) }.map { it.second }
    if (mentioned.isEmpty()) return true
    val mine = Build.SUPPORTED_ABIS.map { it.lowercase() }
    return mentioned.any { it in mine }
}

class MainVM(app: Application) : AndroidViewModel(app) {
    private val store = Store(app)
    var query by mutableStateOf("")
    var textFilter by mutableStateOf("")
    var loading by mutableStateOf(false)
    var results by mutableStateOf<List<Apk>?>(null)
    var failed by mutableStateOf<List<String>>(emptyList())
    var sources by mutableStateOf(store.sources())
    var token by mutableStateOf(store.token)
    var theme by mutableIntStateOf(store.theme)
    var dynamic by mutableStateOf(store.dynamic)
    var abiOnly by mutableStateOf(store.abiOnly)
    var showPre by mutableStateOf(store.showPre)
    var autoInstall by mutableStateOf(store.autoInstall)
    var bgCheck by mutableStateOf(store.bgCheck)
    var wifiOnly by mutableStateOf(store.wifiOnly)
    var maxAge by mutableIntStateOf(store.maxAge)
    var bgHours by mutableIntStateOf(store.bgHours)
    var depth by mutableIntStateOf(store.depth)
    var sort by mutableIntStateOf(store.sort)
    var verifiedOnly by mutableStateOf(store.verifiedOnly)
    var accent by mutableIntStateOf(store.accent)
    var checking by mutableStateOf(false)
    var checkingInst by mutableStateOf(false)
    val updates = mutableStateMapOf<String, String>()
    val fd = mutableStateMapOf<String, Pair<String, Long>>()
    val expanded = mutableStateMapOf<String, List<Apk>>()
    val cmp = mutableStateListOf<Apk>()
    val favorites = mutableStateListOf<Apk>().apply { addAll(store.favorites()) }
    val history = mutableStateListOf<String>().apply { addAll(store.history()) }
    val custom = mutableStateListOf<String>().apply { addAll(store.customRepos()) }

    fun updateTheme(v: Int) { theme = v; store.theme = v }
    fun updateDynamic(v: Boolean) { dynamic = v; store.dynamic = v }
    fun updateAbiOnly(v: Boolean) { abiOnly = v; store.abiOnly = v }
    fun updateShowPre(v: Boolean) { showPre = v; store.showPre = v }
    fun updateAutoInstall(v: Boolean) { autoInstall = v; store.autoInstall = v }
    fun updateBgCheck(v: Boolean) { bgCheck = v; store.bgCheck = v }
    fun updateWifiOnly(v: Boolean) { wifiOnly = v; store.wifiOnly = v }
    fun updateMaxAge(v: Int) { maxAge = v; store.maxAge = v }
    fun updateBgHours(v: Int) { bgHours = v; store.bgHours = v }
    fun updateDepth(v: Int) { depth = v; store.depth = v }
    fun nextSort() { sort = (sort + 1) % SORTS.size; store.sort = sort }
    fun updateVerifiedOnly(v: Boolean) { verifiedOnly = v; store.verifiedOnly = v }
    fun updateAccent(v: Int) { accent = v.coerceIn(0, 4); store.accent = accent }
    fun saveToken(t: String) { token = t; store.token = t }

    fun toggleSource(s: String) {
        val n = if (s in sources) sources - s else sources + s
        if (n.isNotEmpty()) { sources = n; store.saveSources(n) }
    }
    fun selectAllSources() { sources = Sources.all.filter { it != "Мои" }.toSet(); store.saveSources(sources) }

    fun isFav(a: Apk) = favorites.any { it.dl == a.dl }

    fun toggleFav(a: Apk) {
        if (!favorites.removeAll { it.dl == a.dl }) favorites.add(a)
        store.saveFavorites(favorites.toList())
    }

    fun clearFavorites() { favorites.clear(); store.saveFavorites(emptyList()) }

    fun toggleCmp(a: Apk) {
        val i = cmp.indexOfFirst { it.dl == a.dl }
        if (i >= 0) cmp.removeAt(i) else { if (cmp.size >= 2) cmp.clear(); cmp.add(a) }
    }

    fun addCustom(src: String, repo: String): Boolean {
        val clean = repo.trim()
        if (src !in Sources.all || src == "F-Droid" || !Regex("^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$").matches(clean)) return false
        val e = "$src|$clean"
        if (custom.contains(e)) return false
        custom.add(e); store.saveCustom(custom.toList()); return true
    }

    fun removeCustom(e: String) { custom.remove(e); store.saveCustom(custom.toList()) }

    fun loadAll(a: Apk) {
        viewModelScope.launch {
            runCatching { Sources.repoReleases(a.src, a.repo, token, 30) }.onSuccess { if (it.isNotEmpty()) expanded[a.repo] = it }
        }
    }

    fun exportFavs(): String = JSONArray(favorites.map { it.toJson() }).toString()

    fun importFavs(s: String): Int = runCatching {
        var n = 0
        JSONArray(s).objs().map { Apk.fromJson(it) }.forEach { a ->
            if (favorites.none { f -> f.dl == a.dl }) { favorites.add(a); n++ }
        }
        store.saveFavorites(favorites.toList())
        n
    }.getOrDefault(-1)

    fun exportAll(): String = JSONObject().put("v", 2)
        .put("fav", JSONArray(favorites.map { it.toJson() }))
        .put("hist", JSONArray(history.toList()))
        .put("custom", JSONArray(custom.toList()))
        .put("sources", JSONArray(sources.toList()))
        .put("prefs", JSONObject().put("theme", theme).put("dynamic", dynamic).put("abiOnly", abiOnly)
            .put("showPre", showPre).put("autoInstall", autoInstall).put("wifiOnly", wifiOnly)
            .put("maxAge", maxAge).put("depth", depth).put("sort", sort)
            .put("verifiedOnly", verifiedOnly).put("accent", accent)).toString()

    fun importAll(s: String): Boolean = runCatching {
        val o = JSONObject(s)
        o.optJSONArray("fav").objs().map { Apk.fromJson(it) }.forEach { a -> if (favorites.none { f -> f.dl == a.dl }) favorites.add(a) }
        o.optJSONArray("hist")?.let { h -> for (i in 0 until h.length()) { val x = h.getString(i); if (x !in history) history.add(x) } }
        o.optJSONArray("custom")?.let { c -> for (i in 0 until c.length()) { val x = c.getString(i); if (x !in custom) custom.add(x) } }
        o.optJSONArray("sources")?.let { arr -> sources = (0 until arr.length()).map { arr.getString(it) }.filter { it in Sources.all }.toSet().ifEmpty { sources }; store.saveSources(sources) }
        o.optJSONObject("prefs")?.let { p ->
            updateTheme(p.optInt("theme", theme)); updateDynamic(p.optBoolean("dynamic", dynamic))
            updateAbiOnly(p.optBoolean("abiOnly", abiOnly)); updateShowPre(p.optBoolean("showPre", showPre))
            updateAutoInstall(p.optBoolean("autoInstall", autoInstall)); updateWifiOnly(p.optBoolean("wifiOnly", wifiOnly))
            updateMaxAge(p.optInt("maxAge", maxAge)); updateDepth(p.optInt("depth", depth))
            sort = p.optInt("sort", sort).coerceIn(0, SORTS.lastIndex); store.sort = sort
            updateVerifiedOnly(p.optBoolean("verifiedOnly", verifiedOnly)); updateAccent(p.optInt("accent", accent))
        }
        store.saveFavorites(favorites.toList()); store.saveHistory(history.toList()); store.saveCustom(custom.toList())
        true
    }.getOrDefault(false)

    fun checkUpdates() {
        if (checking) return
        viewModelScope.launch {
            checking = true
            favorites.toList().distinctBy { it.repo }.map { f ->
                async { runCatching { Sources.latestTag(f.src, f.repo, token) }.getOrNull()?.let { f.repo to it } }
            }.awaitAll().filterNotNull().forEach { updates[it.first] = it.second }
            checking = false
        }
    }

    fun checkInstalled(list: List<Inst>) {
        if (checkingInst) return
        viewModelScope.launch {
            checkingInst = true
            list.chunked(8).forEach { chunk ->
                chunk.map { i -> async { runCatching { Sources.fdroidLatest(i.pkg) }.getOrNull()?.let { i.pkg to it } } }
                    .awaitAll().filterNotNull().forEach { fd[it.first] = it.second }
            }
            checkingInst = false
        }
    }

    fun removeHistory(h: String) { history.remove(h); store.saveHistory(history.toList()) }
    fun clearHistory() { history.clear(); store.saveHistory(emptyList()) }

    fun shown(l: List<Apk>): List<Apk> {
        val cutoff = if (maxAge > 0) {
            val c = java.util.Calendar.getInstance()
            c.add(java.util.Calendar.DAY_OF_YEAR, -maxAge)
            String.format(java.util.Locale.US, "%04d-%02d-%02d", c.get(java.util.Calendar.YEAR), c.get(java.util.Calendar.MONTH) + 1, c.get(java.util.Calendar.DAY_OF_MONTH))
        } else ""
        val f = l.filter {
            (showPre || !it.pre) && (!abiOnly || abiOk(it.file)) &&
                (!verifiedOnly || it.sha.isNotBlank()) &&
                (cutoff.isEmpty() || it.date.isEmpty() || it.date >= cutoff) &&
                (textFilter.isBlank() || (it.repo + it.file + it.tag).contains(textFilter, true))
        }
        return when (sort) {
            1 -> f.sortedByDescending { it.size }
            2 -> f.sortedBy { if (it.size <= 0) Long.MAX_VALUE else it.size }
            3 -> f.sortedBy { (it.repo + it.file).lowercase() }
            4 -> f.sortedByDescending { it.stars }
            5 -> f.sortedBy { it.src.lowercase() }
            else -> f.sortedByDescending { it.date }
        }
    }

    fun search(q: String = query) {
        val t = q.trim()
        if (t.isEmpty()) return
        query = t
        history.remove(t); history.add(0, t)
        while (history.size > 30) history.removeAt(history.lastIndex)
        store.saveHistory(history.toList())
        loading = true
        expanded.clear()
        viewModelScope.launch {
            val tasks = sources.map { s ->
                async {
                    s to runCatching {
                        if (s == "Мои") Sources.custom(custom.toList(), t, token) else Sources.search(s, t, token, depth)
                    }
                }
            }.awaitAll()
            results = tasks.flatMap { it.second.getOrDefault(emptyList()) }
            failed = tasks.filter { it.second.isFailure }.map { it.first }
            loading = false
        }
    }
}

class MainActivity : ComponentActivity() {
    private val dlReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            val id = i.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1)
            val a = Dl.map.remove(id) ?: return
            val install = Dl.auto.remove(id)
            val dm = c.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val uri = dm.getUriForDownloadedFile(id) ?: return
            val pending = goAsync()
            val ui = Handler(Looper.getMainLooper())
            Thread {
                val ok: Boolean? = if (a.sha.isNotEmpty()) runCatching { sha256(c, uri) == a.sha.lowercase() }.getOrNull() else null
                ui.post {
                    when (ok) {
                        true -> Toast.makeText(c, "SHA-256 совпал ✓", Toast.LENGTH_SHORT).show()
                        false -> Toast.makeText(c, "SHA-256 НЕ СОВПАЛ. Установка отменена", Toast.LENGTH_LONG).show()
                        null -> {}
                    }
                    if (install && ok != false) installUri(c, uri)
                }
                pending.finish()
            }.start()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ContextCompat.registerReceiver(this, dlReceiver, IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE), ContextCompat.RECEIVER_EXPORTED)
        setContent {
            val vm: MainVM = viewModel()
            VhxTheme(vm) { App(vm) }
        }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(dlReceiver) }
        super.onDestroy()
    }
}

@Composable
fun VhxTheme(vm: MainVM, content: @Composable () -> Unit) {
    val dark = when (vm.theme) { 1 -> false; 2, 3 -> true; else -> isSystemInDarkTheme() }
    val ctx = LocalContext.current
    var cs = when {
        vm.dynamic && Build.VERSION.SDK_INT >= 31 -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    if (vm.theme == 3) cs = cs.copy(background = Color.Black, surface = Color.Black, surfaceContainer = Color(0xFF121212))
    val accents = listOf(Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFF16A085), Color(0xFFE879A8), Color(0xFFFFA726))
    val chosen = accents[vm.accent.coerceIn(0, accents.lastIndex)]
    cs = cs.copy(primary = chosen, secondary = chosen, tertiary = chosen)
    MaterialTheme(colorScheme = cs, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun App(vm: MainVM) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var settings by remember { mutableStateOf(false) }
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<Apk?>(null) }
    val storagePerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        val a = pending
        pending = null
        if (a != null) {
            if (ok) download(ctx, a, vm.autoInstall, vm.wifiOnly)
            else Toast.makeText(ctx, "Без доступа к памяти загрузка невозможна", Toast.LENGTH_LONG).show()
        }
    }
    val startDl: (Apk) -> Unit = { a ->
        if (Build.VERSION.SDK_INT in 23..28 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED
        ) { pending = a; storagePerm.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE) }
        else download(ctx, a, vm.autoInstall, vm.wifiOnly)
    }
    CompositionLocalProvider(LocalDl provides startDl) {
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { Text("VersionHunterX") },
                actions = { IconButton({ settings = true }) { Icon(Icons.Default.Settings, "Настройки") } },
            )
        },
        bottomBar = {
            NavigationBar {
                listOf(
                    "Поиск" to Icons.Default.Search, "Избранное" to Icons.Default.Favorite,
                    "Загрузки" to Icons.Default.ArrowDropDown, "Приложения" to Icons.Default.Build,
                    "История" to Icons.Default.DateRange,
                ).forEachIndexed { i, (l, ic) ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Icon(ic, l) }, label = { Text(l, maxLines = 1, style = MaterialTheme.typography.labelSmall) })
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            when (tab) {
                0 -> SearchTab(vm)
                1 -> FavoritesTab(vm)
                2 -> DownloadsTab()
                3 -> InstalledTab(vm) { tab = 0 }
                else -> HistoryTab(vm) { tab = 0 }
            }
        }
    }
    }
    if (settings) SettingsDialog(vm) { settings = false }
    if (vm.cmp.size == 2) CompareDialog(vm)
}

@Composable
fun SearchTab(vm: MainVM) {
    val focus = LocalFocusManager.current
    val go = { focus.clearFocus(); vm.search() }
    val sctx = LocalContext.current
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        val t = r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (t != null) { vm.query = t; vm.search(t) }
    }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(
            value = vm.query, onValueChange = { vm.query = it },
            modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(28.dp),
            placeholder = { Text("Название или owner/repo") },
            trailingIcon = { IconButton(go) { Icon(Icons.Default.Search, "Найти") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { go() }),
        )
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Sources.all.forEach { s -> FilterChip(selected = s in vm.sources, onClick = { vm.toggleSource(s) }, label = { Text(s) }) }
            AssistChip(onClick = { vm.selectAllSources() }, label = { Text("Все источники") })
            AssistChip(onClick = { vm.nextSort() }, label = { Text("Сортировка: ${SORTS[vm.sort]}") })
            FilterChip(selected = vm.verifiedOnly, onClick = { vm.updateVerifiedOnly(!vm.verifiedOnly) }, label = { Text("Только SHA-256") })
            if (vm.textFilter.isNotBlank() || vm.verifiedOnly) AssistChip(onClick = { vm.textFilter = ""; vm.updateVerifiedOnly(false) }, label = { Text("Сбросить фильтры") })
            AssistChip(onClick = {
                runCatching {
                    voice.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM))
                }.onFailure { Toast.makeText(sctx, "Голосовой ввод недоступен", Toast.LENGTH_SHORT).show() }
            }, label = { Text("Голосом") })
        }
        val res = vm.results
        when {
            vm.loading -> Box(Modifier.fillMaxSize(), Alignment.Center) { CircularProgressIndicator() }
            res == null -> Welcome(vm)
            else -> {
                if (vm.failed.isNotEmpty())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Не ответили: ${vm.failed.joinToString()}" + (if ("GitHub" in vm.failed) ". Для GitHub добавьте токен в настройках" else ""), Modifier.weight(1f), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        TextButton({ go() }) { Text("Повторить") }
                    }
                OutlinedTextField(
                    vm.textFilter, { vm.textFilter = it }, Modifier.fillMaxWidth(), singleLine = true,
                    shape = RoundedCornerShape(28.dp), placeholder = { Text("Фильтр по результатам") },
                )
                val list = vm.shown(res)
                ApkList(vm, list, "Ничего не нашли.\nПопробуйте другое название, источник или отключите фильтры в настройках.",
                    "Найдено: ${list.size} APK в ${list.map { it.repo }.distinct().size} проектах")
            }
        }
    }
}

@Composable
fun Welcome(vm: MainVM) {
    Box(Modifier.fillMaxSize().padding(16.dp), Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Ищем APK в релизах GitHub, Codeberg, GitLab, GitCode и Gitee, а также в каталоге F-Droid.\nМожно ввести точный репозиторий: owner/repo.\nЧип «Мои»: ваши репозитории из настроек (запрос * покажет все).",
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                POPULAR.forEach { p -> AssistChip(onClick = { vm.search(p) }, label = { Text(p) }) }
            }
            if (vm.history.isNotEmpty()) {
                Text("Недавние", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    vm.history.take(6).forEach { h -> AssistChip(onClick = { vm.search(h) }, label = { Text(h) }) }
                }
            }
        }
    }
}

@Composable
fun Empty(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), Alignment.Center) {
        Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun FavoritesTab(vm: MainVM) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({ vm.checkUpdates() }, enabled = vm.favorites.isNotEmpty() && !vm.checking) {
                if (vm.checking) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp)); Text("Проверить обновления")
            }
            TextButton({
                clip.setText(AnnotatedString(vm.exportFavs()))
                Toast.makeText(ctx, "Избранное скопировано в буфер", Toast.LENGTH_SHORT).show()
            }, enabled = vm.favorites.isNotEmpty()) { Text("Экспорт") }
            TextButton({
                val n = vm.importFavs(clip.getText()?.text ?: "")
                Toast.makeText(ctx, if (n < 0) "В буфере нет экспорта избранного" else "Добавлено: $n", Toast.LENGTH_SHORT).show()
            }) { Text("Импорт") }
        }
        ApkList(vm, vm.favorites, "Пока пусто.\nНажмите ♥ у нужного APK.", null)
    }
}

data class Dwn(val id: Long, val title: String, val status: Int, val done: Long, val total: Long)

fun queryDownloads(ctx: Context): List<Dwn> {
    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    val out = mutableListOf<Dwn>()
    dm.query(DownloadManager.Query()).use { c ->
        while (c.moveToNext()) {
            out.add(
                Dwn(
                    c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_ID)),
                    c.getString(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE)) ?: "",
                    c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)),
                    c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR)),
                    c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)),
                )
            )
        }
    }
    return out.sortedByDescending { it.id }
}

@Composable
fun DownloadsTab() {
    val ctx = LocalContext.current
    var list by remember { mutableStateOf(emptyList<Dwn>()) }
    LaunchedEffect(Unit) {
        while (true) {
            list = withContext(Dispatchers.IO) { runCatching { queryDownloads(ctx) }.getOrDefault(emptyList()) }
            delay(1000)
        }
    }
    val dm = ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton({
                runCatching { ctx.startActivity(Intent(DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("Открыть «Загрузки»") }
            TextButton({
                list.filter { it.status == DownloadManager.STATUS_SUCCESSFUL || it.status == DownloadManager.STATUS_FAILED }
                    .forEach { dm.remove(it.id) }
            }, enabled = list.isNotEmpty()) { Text("Очистить завершённые") }
        }
        if (list.isEmpty()) Empty("Загрузок пока нет.\nНажмите «Скачать» у любого APK.")
        else LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
            items(list, key = { it.id }) { d ->
                val pct = if (d.total > 0) (d.done * 100 / d.total).toInt() else 0
                val running = d.status == DownloadManager.STATUS_RUNNING
                val finished = d.status == DownloadManager.STATUS_SUCCESSFUL || d.status == DownloadManager.STATUS_FAILED
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(16.dp)) {
                        Text(d.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            when (d.status) {
                                DownloadManager.STATUS_SUCCESSFUL -> "Готово · ${fmt(d.total)}"
                                DownloadManager.STATUS_FAILED -> "Ошибка загрузки"
                                DownloadManager.STATUS_PAUSED -> "Пауза · $pct%"
                                DownloadManager.STATUS_PENDING -> "Ожидание"
                                else -> "Загрузка $pct%"
                            },
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (running) LinearProgressIndicator(progress = { pct / 100f }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
                        Row {
                            if (d.status == DownloadManager.STATUS_SUCCESSFUL)
                                TextButton({ dm.getUriForDownloadedFile(d.id)?.let { installUri(ctx, it) } }) { Text("Установить") }
                            TextButton({ dm.remove(d.id) }) { Text(if (finished) "Удалить" else "Отменить") }
                        }
                    }
                }
            }
        }
    }
}

data class Inst(val label: String, val pkg: String, val ver: String, val vc: Long)

@Composable
fun InstalledTab(vm: MainVM, onSearch: () -> Unit) {
    val ctx = LocalContext.current
    val pm = ctx.packageManager
    val apps = remember {
        runCatching {
            pm.getInstalledApplications(0).filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }.map { ai ->
                val pi = runCatching { pm.getPackageInfo(ai.packageName, 0) }.getOrNull()
                Inst(pm.getApplicationLabel(ai).toString(), ai.packageName, pi?.versionName ?: "",
                    pi?.let { PackageInfoCompat.getLongVersionCode(it) } ?: 0L)
            }.sortedBy { it.label.lowercase() }
        }.getOrDefault(emptyList())
    }
    var f by remember { mutableStateOf("") }
    val list = apps.filter { it.label.contains(f, true) || it.pkg.contains(f, true) }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        OutlinedTextField(f, { f = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(28.dp), placeholder = { Text("Фильтр: ${apps.size} приложений") })
        FilledTonalButton({ vm.checkInstalled(apps) }, Modifier.padding(vertical = 8.dp), enabled = !vm.checkingInst && apps.isNotEmpty()) {
            if (vm.checkingInst) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Icon(Icons.Default.Refresh, null, Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp)); Text("Проверить обновления через F-Droid")
        }
        if (list.isEmpty()) Empty("Ничего нет.\nЕсли список пуст, возможно, система скрыла установленные приложения.")
        else LazyColumn(Modifier.fillMaxSize()) {
            items(list, key = { it.pkg }) { a ->
                val fdv = vm.fd[a.pkg]
                Row(Modifier.fillMaxWidth().clickable { vm.search(a.label); onSearch() }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(a.label, style = MaterialTheme.typography.bodyLarge)
                        Text("${a.pkg} · ${a.ver}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (fdv != null) {
                            val newer = fdv.second > a.vc
                            Text(if (newer) "Обновление в F-Droid: ${fdv.first}" else "В F-Droid версия не новее", style = MaterialTheme.typography.labelMedium,
                                color = if (newer) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton({ pm.getLaunchIntentForPackage(a.pkg)?.let { runCatching { ctx.startActivity(it) } } }) { Icon(Icons.Default.PlayArrow, "Открыть") }
                    IconButton({
                        runCatching {
                            ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${a.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }) { Icon(Icons.Default.Info, "О приложении") }
                    IconButton({
                        runCatching { ctx.startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${a.pkg}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }) { Icon(Icons.Default.Delete, "Удалить") }
                }
                HorizontalDivider()
            }
        }
    }
}

@Composable
fun ApkList(vm: MainVM, list: List<Apk>, emptyText: String, header: String?) {
    if (list.isEmpty()) { Empty(emptyText); return }
    val groups = list.groupBy { it.repo }.entries.toList()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
        if (header != null) item { Text(header, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        items(groups, key = { it.key }) { RepoCard(vm, it.key, it.value) }
        item { Text("Скачивайте только проверенные APK. Сверяйте SHA-256 и VirusTotal.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

private fun openUrl(ctx: Context, url: String) {
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun share(ctx: Context, a: Apk) {
    val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, "${a.repo} ${a.tag}\n${a.dl}")
    runCatching { ctx.startActivity(Intent.createChooser(i, "Поделиться").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun download(ctx: Context, a: Apk, auto: Boolean, wifi: Boolean) {
    if (!a.dl.startsWith("https://", true) || !a.file.endsWith(".apk", true)) {
        Toast.makeText(ctx, "Отклонена небезопасная ссылка или файл не APK", Toast.LENGTH_LONG).show()
        return
    }
    runCatching {
        val safeName = a.file.substringAfterLast("/").replace(Regex("[^A-Za-z0-9._-]"), "_").take(120).ifBlank { "download.apk" }
        val req = DownloadManager.Request(Uri.parse(a.dl))
            .setTitle(safeName).setDescription(a.repo)
            .setMimeType("application/vnd.android.package-archive")
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, safeName)
        if (wifi) req.setAllowedNetworkTypes(DownloadManager.Request.NETWORK_WIFI)
        val id = (ctx.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req)
        Dl.map[id] = a
        if (auto) Dl.auto.add(id)
        Toast.makeText(ctx, if (auto) "Загрузка началась, затем откроется установка" else "Загрузка началась", Toast.LENGTH_LONG).show()
    }.onFailure { openUrl(ctx, a.dl) }
}

private fun fmt(b: Long) = when {
    b <= 0 -> ""
    b >= 1_048_576 -> "%.1f МБ".format(b / 1_048_576.0)
    else -> "${b / 1024} КБ"
}

@Composable
fun RepoCard(vm: MainVM, repo: String, list: List<Apk>) {
    val ctx = LocalContext.current
    val first = list[0]
    val ex = vm.expanded[repo]?.let { vm.shown(it) }
    val l = if (ex != null && ex.isNotEmpty()) ex else list
    val latest = vm.updates[repo]
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(16.dp)) {
            Text(repo, style = MaterialTheme.typography.titleMedium)
            if (first.desc.isNotBlank()) Text(first.desc, style = MaterialTheme.typography.bodySmall, maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (latest != null && l.none { it.tag == latest })
                Text("Новая версия: $latest", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AssistChip(onClick = { openUrl(ctx, first.repoUrl) }, label = { Text(first.src + if (first.stars > 0) " · ★ ${first.stars}" else "") })
                if (first.src != "F-Droid" && vm.expanded[repo] == null)
                    AssistChip(onClick = { vm.loadAll(first) }, label = { Text("Все версии") })
            }
            l.forEach { a -> key(a.dl) { ApkRow(vm, a) } }
        }
    }
}

@Composable
fun ApkRow(vm: MainVM, a: Apk) {
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val startDl = LocalDl.current
    var notes by remember { mutableStateOf(false) }
    val inCmp = vm.cmp.any { it.dl == a.dl }
    HorizontalDivider(Modifier.padding(vertical = 8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${a.tag} · ${a.file}", style = MaterialTheme.typography.bodyMedium)
            Text(
                listOf(fmt(a.size), a.date, if (a.pre) "пре-релиз" else "", if (a.sha.isNotEmpty()) "SHA-256 ✓" else "")
                    .filter { it.isNotEmpty() }.joinToString(" · "),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton({ vm.toggleFav(a) }) {
            Icon(if (vm.isFav(a)) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "В избранное")
        }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ startDl(a) }) { Text("Скачать") }
        if (a.sha.isNotEmpty()) {
            FilledTonalButton({ openUrl(ctx, "https://www.virustotal.com/gui/file/${a.sha}") }) { Text("VirusTotal") }
            TextButton({ clip.setText(AnnotatedString(a.sha)); Toast.makeText(ctx, "SHA-256 скопирован", Toast.LENGTH_SHORT).show() }) { Text("SHA-256") }
        }
        TextButton({ vm.toggleCmp(a) }) { Text(if (inCmp) "✓ Для сравнения" else "Сравнить") }
        TextButton({ clip.setText(AnnotatedString(a.dl)); Toast.makeText(ctx, "Ссылка скопирована", Toast.LENGTH_SHORT).show() }) { Text("Ссылка") }
        if (a.notes.isNotBlank()) TextButton({ notes = !notes }) { Text(if (notes) "Скрыть" else "Что нового") }
        TextButton({ share(ctx, a) }) { Text("Поделиться") }
    }
    AnimatedVisibility(notes) { Text(a.notes, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall) }
}

@Composable
fun CmpRow(label: String, x: String, y: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, Modifier.weight(0.25f), style = MaterialTheme.typography.labelMedium)
        Text(x.ifBlank { "—" }, Modifier.weight(0.375f), style = MaterialTheme.typography.bodySmall,
            color = if (x != y) MaterialTheme.colorScheme.tertiary else Color.Unspecified)
        Text(y.ifBlank { "—" }, Modifier.weight(0.375f), style = MaterialTheme.typography.bodySmall,
            color = if (x != y) MaterialTheme.colorScheme.tertiary else Color.Unspecified)
    }
}

@Composable
fun CompareDialog(vm: MainVM) {
    val a = vm.cmp[0]
    val b = vm.cmp[1]
    val diff = if (a.size > 0 && b.size > 0) b.size - a.size else 0L
    AlertDialog(
        onDismissRequest = { vm.cmp.clear() },
        title = { Text("Сравнение версий") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                CmpRow("", "A", "B")
                CmpRow("Проект", a.repo, b.repo)
                CmpRow("Версия", a.tag, b.tag)
                CmpRow("Файл", a.file, b.file)
                CmpRow("Размер", fmt(a.size), fmt(b.size))
                CmpRow("Дата", a.date, b.date)
                CmpRow("Пре-релиз", if (a.pre) "да" else "нет", if (b.pre) "да" else "нет")
                CmpRow("SHA-256", a.sha.take(10), b.sha.take(10))
                if (diff != 0L) Text(
                    "Размер B относительно A: ${if (diff > 0) "+" else "−"}${fmt(abs(diff))}",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        confirmButton = { TextButton({ vm.cmp.clear() }) { Text("Закрыть") } },
    )
}

@Composable
fun HistoryTab(vm: MainVM, onPick: () -> Unit) {
    if (vm.history.isEmpty()) { Empty("История поиска пуста."); return }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        items(vm.history.toList(), key = { it }) { h ->
            Row(Modifier.fillMaxWidth().clickable { onPick(); vm.search(h) }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(h, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                IconButton({ vm.removeHistory(h) }) { Icon(Icons.Default.Close, "Удалить") }
            }
            HorizontalDivider()
        }
        item { TextButton({ vm.clearHistory() }) { Text("Очистить историю") } }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
fun SettingsDialog(vm: MainVM, onClose: () -> Unit) {
    var t by remember { mutableStateOf(vm.token) }
    var cs by remember { mutableStateOf("GitHub") }
    var cr by remember { mutableStateOf("") }
    val ctx = LocalContext.current
    val clip = LocalClipboardManager.current
    val perm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Настройки") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Тема", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Система", "Светлая", "Тёмная", "AMOLED").forEachIndexed { i, n ->
                        FilterChip(selected = vm.theme == i, onClick = { vm.updateTheme(i) }, label = { Text(n) })
                    }
                }
                if (Build.VERSION.SDK_INT >= 31) SwitchRow("Цвета Material You", vm.dynamic) { vm.updateDynamic(it) }
                Text("Акцентный цвет", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(Color(0xFF8B5CF6), Color(0xFF3B82F6), Color(0xFF16A085), Color(0xFFE879A8), Color(0xFFFFA726)).forEachIndexed { i, color ->
                        FilterChip(selected = vm.accent == i, onClick = { vm.updateAccent(i) }, label = { Text(listOf("Фиолетовый", "Синий", "Бирюзовый", "Розовый", "Оранжевый")[i]) })
                    }
                }
                SwitchRow("Показывать только APK с опубликованным SHA-256", vm.verifiedOnly) { vm.updateVerifiedOnly(it) }
                SwitchRow("Только для моего устройства (${Build.SUPPORTED_ABIS.first()})", vm.abiOnly) { vm.updateAbiOnly(it) }
                SwitchRow("Показывать пре-релизы", vm.showPre) { vm.updateShowPre(it) }
                SwitchRow("Открывать установку после загрузки", vm.autoInstall) { vm.updateAutoInstall(it) }
                SwitchRow("Загружать только по Wi-Fi", vm.wifiOnly) { vm.updateWifiOnly(it) }
                SwitchRow("Фоновая проверка избранного", vm.bgCheck) {
                    vm.updateBgCheck(it); scheduleChecks(ctx, it, vm.bgHours.toLong())
                    if (it && Build.VERSION.SDK_INT >= 33) perm.launch("android.permission.POST_NOTIFICATIONS")
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(6, 12, 24).forEach { h ->
                        FilterChip(selected = vm.bgHours == h, onClick = { vm.updateBgHours(h); if (vm.bgCheck) scheduleChecks(ctx, true, h.toLong()) }, label = { Text("Каждые $h ч") })
                    }
                }
                Text("Показывать релизы не старше", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0 to "Любые", 30 to "30 дней", 90 to "90 дней", 365 to "Год").forEach { (d, n) ->
                        FilterChip(selected = vm.maxAge == d, onClick = { vm.updateMaxAge(d) }, label = { Text(n) })
                    }
                }
                Text("Проектов на источник: ${vm.depth}", style = MaterialTheme.typography.labelLarge)
                Slider(vm.depth.toFloat(), { vm.updateDepth(it.roundToInt()) }, valueRange = 3f..10f, steps = 6)

                HorizontalDivider()
                Text("Свои репозитории (чип «Мои»)", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("GitHub", "Codeberg", "GitLab", "GitCode", "Gitee").forEach { n -> FilterChip(selected = cs == n, onClick = { cs = n }, label = { Text(n) }) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(cr, { cr = it }, Modifier.weight(1f), singleLine = true, placeholder = { Text("owner/repo") })
                    TextButton({ if (vm.addCustom(cs, cr)) cr = "" else Toast.makeText(ctx, "Проверьте источник и формат owner/repo", Toast.LENGTH_SHORT).show() }) { Text("Добавить") }
                }
                vm.custom.toList().forEach { e ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(e.replace("|", " · "), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        IconButton({ vm.removeCustom(e) }) { Icon(Icons.Default.Close, "Удалить") }
                    }
                }

                HorizontalDivider()
                Text("Данные", style = MaterialTheme.typography.labelLarge)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({
                        clip.setText(AnnotatedString(vm.exportAll()))
                        Toast.makeText(ctx, "Бэкап скопирован в буфер", Toast.LENGTH_SHORT).show()
                    }) { Text("Копировать бэкап") }
                    TextButton({
                        val ok = vm.importAll(clip.getText()?.text ?: "")
                        Toast.makeText(ctx, if (ok) "Восстановлено" else "В буфере нет бэкапа", Toast.LENGTH_SHORT).show()
                    }) { Text("Восстановить") }
                    TextButton({ vm.clearFavorites() }) { Text("Очистить избранное") }
                }

                HorizontalDivider()
                Text("API-токен необязателен для части источников. Для GitHub он повышает лимит запросов; для GitCode и Gitee может потребоваться доступ. Токен хранится только на устройстве.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(t, { t = it }, singleLine = true, label = { Text("API-токен") }, visualTransformation = PasswordVisualTransformation())
                Text("VersionHunterX $VERSION · SHA-256 доступен не у каждого релиза. Даже совпавший хеш не гарантирует безопасность APK.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton({ vm.saveToken(t.trim()); onClose() }) { Text("Готово") } },
    )
}
