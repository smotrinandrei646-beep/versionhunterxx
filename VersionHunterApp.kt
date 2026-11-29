package com.versionhunterx.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.versionhunterx.core.*
import kotlinx.coroutines.delay

/** Точка входа: setContent { VersionHunterApp(viewModel()) } */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VersionHunterApp(vm: VersionHunterViewModel) {
    VhxTheme {
        val s by vm.ui.collectAsState()
        var splash by remember { mutableStateOf(true) }
        var tab by remember { mutableIntStateOf(0) }
        val snack = remember { SnackbarHostState() }
        LaunchedEffect(Unit) { delay(1700); splash = false }
        LaunchedEffect(s.message, s.error) { (s.message ?: s.error)?.let { snack.showSnackbar(it); vm.clearMessage() } }

        Crossfade(splash, label = "splash") { showSplash ->
            if (showSplash) Splash() else
                Scaffold(
                    containerColor = Bg,
                    snackbarHost = { SnackbarHost(snack) },
                    bottomBar = { if (s.selected == null) BottomBar(tab) { tab = it } }
                ) { pad ->
                    Box(Modifier.padding(pad).fillMaxSize().background(Bg)) {
                        when {
                            s.selected != null -> DetailScreen(vm, s)
                            tab == 0 -> HomeScreen(vm, s)
                            tab == 1 -> FavoritesScreen(vm, s)
                            tab == 2 -> UpdatesScreen(vm, s)
                            else -> SettingsScreen(vm)
                        }
                        s.busy?.let { BusyBar(it, Modifier.align(Alignment.BottomCenter)) }
                    }
                }
        }
    }
}

@Composable
private fun Splash() {
    Box(Modifier.fillMaxSize().background(HeaderBrush).background(Bg.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            RadarLogo(180.dp)
            GradientText("VersionHunterX", 34)
            Text("APK-Радар", color = TextDim, fontSize = 16.sp)
        }
    }
}

@Composable
private fun BottomBar(tab: Int, onTab: (Int) -> Unit) {
    NavigationBar(containerColor = Card1) {
        val items = listOf("Поиск" to Icons.Default.Search, "Избранное" to Icons.Default.Favorite,
            "Обновления" to Icons.Default.Notifications, "Настройки" to Icons.Default.Settings)
        items.forEachIndexed { i, (label, icon) ->
            NavigationBarItem(selected = tab == i, onClick = { onTab(i) }, icon = { Icon(icon, label) }, label = { Text(label, fontSize = 11.sp, maxLines = 1) },
                colors = NavigationBarItemDefaults.colors(selectedIconColor = Color.White, indicatorColor = Purple, selectedTextColor = Purple,
                    unselectedIconColor = TextDim, unselectedTextColor = TextDim))
        }
    }
}

@Composable
private fun BusyBar(text: String, modifier: Modifier) {
    Surface(modifier.padding(16.dp), shape = RoundedCornerShape(50), color = Card2, tonalElevation = 8.dp) {
        Row(Modifier.padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Purple)
            Spacer(Modifier.width(12.dp)); Text(text, fontSize = 14.sp)
        }
    }
}

// ───────────────────────── ГЛАВНАЯ ─────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeScreen(vm: VersionHunterViewModel, s: UiState) {
    val ctx = LocalContext.current
    val suggestions = listOf("NewPipe", "Termux", "Aurora Store", "Bitwarden", "VLC", "Telegram", "Obtainium", "Signal")
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                RadarLogo(56.dp)
                Column { GradientText("VersionHunterX", 26); Text("Ищи версии. Проверяй файлы. Читай на русском.", color = TextDim, fontSize = 13.sp) }
            }
        }
        item {
            OutlinedTextField(
                s.query, vm::setQuery, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(20.dp),
                placeholder = { Text("Название приложения или пакета") },
                leadingIcon = { Icon(Icons.Default.Search, null, tint = Purple) },
                trailingIcon = { if (s.query.isNotEmpty()) IconButton({ vm.setQuery("") }) { Icon(Icons.Default.Close, "Очистить") } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { vm.search() }),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Purple, unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                    focusedContainerColor = Card1, unfocusedContainerColor = Card1)
            )
        }
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(listOf(Source.GITHUB, Source.CODEBERG, Source.GITLAB, Source.FDROID)) { src ->
                    val on = src in s.options.sources
                    FilterChip(on, { vm.setOptions(s.options.copy(sources = if (on) s.options.sources - src else s.options.sources + src)) },
                        label = { Text(src.title) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = sourceColor(src).copy(alpha = 0.25f), selectedLabelColor = sourceColor(src)))
                }
                item {
                    FilterChip(s.options.onlyWithApk, { vm.setOptions(s.options.copy(onlyWithApk = !s.options.onlyWithApk)) }, label = { Text("Только с APK") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = Good.copy(alpha = 0.25f), selectedLabelColor = Good))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GradientButton("Искать", Modifier.weight(1.4f)) { vm.search() }
                OutlinedButton({ StoreLinks.openGooglePlay(ctx, s.query) }, Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) { Text("Google Play", maxLines = 1) }
                OutlinedButton({ StoreLinks.openFDroid(ctx, s.query) }, Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) { Text("F-Droid", maxLines = 1) }
            }
        }
        if (s.loading) { items(4) { SkeletonCard() } }
        else if (s.results.isEmpty()) {
            if (s.history.isNotEmpty()) {
                item { SectionTitle("Недавнее") }
                item { LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(s.history.take(12)) { Pill(it, Cyan) { vm.search(it) } } } }
            }
            item { SectionTitle("Популярное") }
            item { LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(suggestions) { Pill(it, Purple) { vm.search(it) } } } }
            item { Spacer(Modifier.height(8.dp)); FeatureGrid() }
        } else {
            item { Text("Найдено: ${s.results.size}", color = TextDim, fontSize = 13.sp) }
            items(s.results) { ResultCard(it) { vm.open(it) } }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun FeatureGrid() {
    val f = listOf("Безопасность файла" to "VirusTotal, SHA-256, подпись, разрешения", "ИИ-перевод" to "README и релизы на русском",
        "Версии" to "Все релизы и выбор под твой телефон", "Обновления" to "Уведомления о новых версиях")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        f.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (t, d) -> SoftCard(Modifier.weight(1f)) { Text(t, fontWeight = FontWeight.Bold, fontSize = 14.sp); Spacer(Modifier.height(4.dp)); Text(d, color = TextDim, fontSize = 12.sp) } }
            }
        }
    }
}

@Composable
private fun ResultCard(r: RepoResult, onClick: () -> Unit) {
    SoftCard(Modifier.fillMaxWidth(), onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppAvatar(r.fullName)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(r.fullName.substringAfter('/'), fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1)
                Text(r.fullName.substringBefore('/', ""), color = TextDim, fontSize = 12.sp, maxLines = 1)
            }
            if (r.apks.isNotEmpty()) Pill("APK ${r.apks.size}", Good, filled = true)
        }
        if (r.description.isNotBlank()) { Spacer(Modifier.height(10.dp)); Text(r.description, color = TextDim, fontSize = 13.sp, maxLines = 2) }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Pill(r.source.title, sourceColor(r.source))
            if (r.stars > 0) Pill("★ ${r.stars}", Warn)
            r.latestVersion?.let { Pill(it, Cyan) }
        }
    }
}

// ───────────────────────── ДЕТАЛИ ─────────────────────────

@Composable
private fun DetailScreen(vm: VersionHunterViewModel, s: UiState) {
    val r = s.selected ?: return
    val ctx = LocalContext.current
    var dtab by remember(r.fullName) { mutableIntStateOf(0) }
    val apks = remember(r, s.releases) { ApkRanker.sorted((r.apks + s.releases.firstOrNull { !it.prerelease }?.apks.orEmpty()).distinctBy { it.url }) }
    val fav = s.favorites.any { it.source == r.source && it.fullName == r.fullName }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().background(HeaderBrush).padding(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    IconButton(vm::close) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                    Row {
                        IconButton({ vm.toggleFavorite(r) }) { Icon(if (fav) Icons.Default.Favorite else Icons.Default.FavoriteBorder, "Избранное", tint = if (fav) Pink else TextMain) }
                        IconButton({ StoreLinks.openUrl(ctx, r.pageUrl) }) { Icon(Icons.Default.Share, "Открыть") }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AppAvatar(r.fullName, 72.dp); Spacer(Modifier.width(16.dp))
                    Column {
                        Text(r.fullName.substringAfter('/'), fontSize = 24.sp, fontWeight = FontWeight.ExtraBold)
                        Text(r.fullName.substringBefore('/', ""), color = TextDim)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Pill(r.source.title, sourceColor(r.source)); if (r.stars > 0) Pill("★ ${r.stars}", Warn); r.latestVersion?.let { Pill(it, Cyan) }
                    r.language?.let { Pill(it, Pink) }
                }
                if (r.description.isNotBlank()) Text(r.description, color = TextDim)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GradientButton(if (apks.isEmpty()) "Нет APK" else "Скачать лучший", Modifier.weight(1f), apks.isNotEmpty()) { apks.firstOrNull()?.let(vm::download) }
                    OutlinedButton({ vm.trackUpdates(r, s.report?.packageName) }, shape = RoundedCornerShape(16.dp)) { Icon(Icons.Default.Notifications, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Следить") }
                }
            }
        }

        TabRow(dtab, containerColor = Color.Transparent, contentColor = Purple) {
            listOf("Скачать", "Описание", "Версии").forEachIndexed { i, t -> Tab(dtab == i, { dtab = i }, text = { Text(t, fontWeight = FontWeight.SemiBold) }) }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (dtab) {
                0 -> DownloadTab(vm, s, apks)
                1 -> DescriptionTab(vm, s)
                else -> VersionsTab(s)
            }
        }
        Spacer(Modifier.height(90.dp))
    }
}

@Composable
private fun DownloadTab(vm: VersionHunterViewModel, s: UiState, apks: List<ApkAsset>) {
    if (apks.isEmpty()) SoftCard(Modifier.fillMaxWidth()) { Text("В релизах нет APK", fontWeight = FontWeight.Bold); Text("Попробуй вкладку «Версии» или другой источник.", color = TextDim, fontSize = 13.sp) }
    apks.take(8).forEachIndexed { i, a ->
        SoftCard(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(a.name, fontWeight = FontWeight.SemiBold, maxLines = 2, fontSize = 14.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        if (i == 0 && ApkRanker.score(a.name) > 0) Pill("Подходит твоему телефону", Good)
                        formatSize(a.sizeBytes).takeIf { it.isNotEmpty() }?.let { Pill(it, Cyan) }
                        if (a.checksumUrl != null) Pill("Есть хэш автора", Purple)
                    }
                }
                Spacer(Modifier.width(10.dp))
                IconButton({ vm.download(a) }) { Icon(Icons.Default.KeyboardArrowDown, "Скачать", tint = Purple) }
            }
        }
    }
    when (val d = s.download) {
        is DlState.Progress -> SoftCard(Modifier.fillMaxWidth()) {
            val p = if (d.total > 0) d.done.toFloat() / d.total else 0f
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("Загрузка…", fontWeight = FontWeight.Bold); Text("${(p * 100).toInt()}%", color = Purple) }
            Spacer(Modifier.height(8.dp)); LinearProgressIndicator({ p }, Modifier.fillMaxWidth().height(8.dp), color = Purple, trackColor = Card2)
            TextButton(vm::cancelDownload) { Text("Отмена") }
        }
        is DlState.Failed -> SoftCard(Modifier.fillMaxWidth()) { Text("Ошибка загрузки", color = Bad, fontWeight = FontWeight.Bold); Text(d.message, color = TextDim, fontSize = 13.sp) }
        else -> {}
    }
    s.report?.let { SecurityCard(vm, s, it) }
}

@Composable
private fun SecurityCard(vm: VersionHunterViewModel, s: UiState, rep: ApkReport) {
    SoftCard(Modifier.fillMaxWidth()) {
        Text("Проверка безопасности", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
        Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) { RiskGauge(rep.risk) }
        Text("SHA-256: ${rep.sha256.take(20)}…", color = TextDim, fontSize = 12.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            rep.packageName?.let { Pill(it, Cyan) }; rep.versionName?.let { Pill("v$it", Purple) }; formatSize(rep.sizeBytes).takeIf { it.isNotEmpty() }?.let { Pill(it, Pink) }
        }
        rep.reasons.forEach { reason ->
            val bad = listOf("НЕ совпадает", "вредонос", "подделк", "без подписи", "Не удалось").any { reason.contains(it, true) }
            val ok = listOf("совпадает", "детектов нет").any { reason.contains(it, true) } && !bad
            Row(Modifier.padding(vertical = 3.dp), verticalAlignment = Alignment.Top) {
                Icon(if (ok) Icons.Default.Check else if (bad) Icons.Default.Warning else Icons.Default.Info, null,
                    tint = if (ok) Good else if (bad) Bad else Warn, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp)); Text(reason, fontSize = 13.sp)
            }
        }
        if (rep.dangerous.isNotEmpty()) {
            SectionTitle("Разрешения")
            rep.dangerous.take(8).forEach { p ->
                Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(8.dp).background(if (p.level >= 3) Bad else if (p.level == 2) Warn else Cyan, RoundedCornerShape(50)))
                    Spacer(Modifier.width(10.dp)); Text(p.title, fontSize = 13.sp)
                }
            }
        }
        if (rep.trackers.isNotEmpty()) { SectionTitle("Трекеры"); Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { rep.trackers.take(3).forEach { Pill(it, Warn) } } }
        s.reportExplained?.let { Spacer(Modifier.height(10.dp)); Surface(shape = RoundedCornerShape(14.dp), color = Card2) { Text(it, Modifier.padding(12.dp), fontSize = 13.sp) } }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(vm::explainReport, Modifier.weight(1f), shape = RoundedCornerShape(16.dp)) { Text("Объяснить ИИ", maxLines = 1) }
            GradientButton(if (rep.risk == RiskLevel.HIGH) "Заблокировано" else "Установить", Modifier.weight(1f), rep.risk != RiskLevel.HIGH) { vm.install() }
        }
    }
}

@Composable
private fun DescriptionTab(vm: VersionHunterViewModel, s: UiState) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GradientButton("Перевести README", Modifier.weight(1f), s.readmeOriginal != null) { vm.translateReadme() }
        OutlinedButton(vm::summarize, Modifier.weight(1f), enabled = s.readmeOriginal != null, shape = RoundedCornerShape(16.dp)) { Text("Что это?") }
    }
    s.aiSummary?.let { SoftCard(Modifier.fillMaxWidth()) { Text("Кратко", fontWeight = FontWeight.Bold, color = Purple); Spacer(Modifier.height(6.dp)); Text(it, fontSize = 14.sp) } }
    SoftCard(Modifier.fillMaxWidth()) {
        Text(if (s.readmeTranslated != null) "README (перевод)" else "README", fontWeight = FontWeight.Bold, color = Cyan)
        Spacer(Modifier.height(6.dp))
        Text(s.readmeTranslated ?: s.readmeOriginal?.take(4000) ?: "Загружается…", fontSize = 13.sp, color = TextMain)
    }
}

@Composable
private fun VersionsTab(s: UiState) {
    if (s.releases.isEmpty()) { Text("Релизы загружаются или не найдены", color = TextDim); return }
    s.releases.take(15).forEach { rel ->
        SoftCard(Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(rel.tag, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (rel.prerelease) Pill("пре-релиз", Warn)
                    Pill("APK ${rel.apks.size}", if (rel.apks.isEmpty()) TextDim else Good)
                }
            }
            rel.publishedAt?.take(10)?.let { Text(it, color = TextDim, fontSize = 12.sp) }
            if (rel.notes.isNotBlank()) { Spacer(Modifier.height(6.dp)); Text(rel.notes.take(220), fontSize = 13.sp, color = TextDim, maxLines = 5) }
        }
    }
}

// ───────────────────────── ОСТАЛЬНЫЕ ЭКРАНЫ ─────────────────────────

@Composable
private fun FavoritesScreen(vm: VersionHunterViewModel, s: UiState) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { GradientText("Избранное", 26) }
        if (s.favorites.isEmpty()) item { EmptyState("Пока пусто", "Нажми ♥ в карточке приложения, чтобы сохранить его здесь") }
        items(s.favorites) { ResultCard(it) { vm.open(it) } }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun UpdatesScreen(vm: VersionHunterViewModel, s: UiState) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { GradientText("Обновления", 26) }
        item { GradientButton("Проверить сейчас", Modifier.fillMaxWidth()) { vm.checkUpdates() } }
        if (s.updates.isEmpty()) item { EmptyState("Нет отслеживаемых", "Открой приложение и нажми «Следить» — я напомню о новой версии") }
        items(s.updates) { u ->
            SoftCard(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(u.tracked.fullName, fontWeight = FontWeight.Bold)
                        Text("${u.installed ?: "?"}  →  ${u.latest ?: "?"}", color = TextDim, fontSize = 13.sp)
                    }
                    Pill(if (u.hasUpdate) "Есть обновление" else "Актуально", if (u.hasUpdate) Warn else Good, filled = u.hasUpdate)
                }
            }
        }
        item { Spacer(Modifier.height(80.dp)) }
    }
}

@Composable
private fun SettingsScreen(vm: VersionHunterViewModel) {
    val st = vm.settings; val ctx = LocalContext.current
    var vt by remember { mutableStateOf(st.virusTotalKey) }; var ai by remember { mutableStateOf(st.aiKey) }
    var gh by remember { mutableStateOf(st.githubToken) }; var lang by remember { mutableStateOf(st.targetLang) }
    @Composable fun field(v: String, label: String, onChange: (String) -> Unit, secret: Boolean = true) = OutlinedTextField(
        v, onChange, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(16.dp),
        visualTransformation = if (secret) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        GradientText("Настройки", 26)
        SoftCard(Modifier.fillMaxWidth()) {
            Text("Ключи", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("Хранятся на телефоне в зашифрованном виде", color = TextDim, fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            field(vt, "VirusTotal API key", { vt = it; st.virusTotalKey = it }); Spacer(Modifier.height(8.dp))
            field(ai, "Anthropic API key (ИИ)", { ai = it; st.aiKey = it }); Spacer(Modifier.height(8.dp))
            field(gh, "GitHub token (необязательно)", { gh = it; st.githubToken = it })
        }
        SoftCard(Modifier.fillMaxWidth()) {
            Text("Перевод", fontWeight = FontWeight.Bold, fontSize = 17.sp); Spacer(Modifier.height(8.dp))
            field(lang, "Язык перевода", { lang = it; st.targetLang = it }, secret = false)
        }
        SoftCard(Modifier.fillMaxWidth()) {
            Text("Хранилище", fontWeight = FontWeight.Bold, fontSize = 17.sp); Spacer(Modifier.height(8.dp))
            OutlinedButton(vm::clearDownloads, shape = RoundedCornerShape(16.dp)) { Icon(Icons.Default.Delete, null, Modifier.size(18.dp)); Spacer(Modifier.width(8.dp)); Text("Очистить скачанные APK") }
            OutlinedButton(vm::clearHistory, shape = RoundedCornerShape(16.dp)) { Text("Очистить историю поиска") }
        }
        SoftCard(Modifier.fillMaxWidth(), onClick = { StoreLinks.openUrl(ctx, "https://github.com/smotrinandrei646-beep/versionhunterxx") }) {
            Text("О проекте", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("VersionHunterX — открытый проект. Нажми, чтобы открыть GitHub и поставить звезду ⭐", color = TextDim, fontSize = 13.sp)
        }
        Text("Скачивай приложения только из проверенных источников. Не каждый APK безопасен.", color = TextDim, fontSize = 12.sp)
        Spacer(Modifier.height(80.dp))
    }
}
