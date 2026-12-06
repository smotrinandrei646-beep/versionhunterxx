namespace VersionHunterX;

public enum SettingKind { Switch, Slider, Choice, Text, Secret, Color, Button }

public sealed record SettingDef(
    string Key, string Category, string Title, string Description, SettingKind Kind, object Default,
    double Min = 0, double Max = 1, double Step = 1, string Unit = "",
    string[]? Options = null, Func<Page, Task>? Run = null);

public sealed record CategoryDef(string Id, string Icon, string Title, string Subtitle);

// Каталог ВСЕХ настроек приложения. Чтобы добавить новую — просто допиши одну строку здесь,
// интерфейс, сохранение, сброс, поиск и экспорт подхватятся автоматически.
public static class SettingsCatalog
{
    public static readonly List<CategoryDef> Categories = new();
    public static readonly List<SettingDef> All = new();
    public static readonly Dictionary<string, SettingDef> ByKey = new();

    static readonly string[] Abis = { "Любая", "arm64-v8a", "armeabi-v7a", "x86_64", "x86" };
    static readonly string[] Sorts = { "Релевантность", "Новые", "Звёзды", "Размер", "Имя А–Я" };
    static readonly string[] Intervals = { "Выкл", "Каждые 3 часа", "Каждые 6 часов", "Каждые 12 часов", "Раз в сутки", "Раз в неделю" };

    static SettingsCatalog()
    {
        Build();
        foreach (var d in All) ByKey[d.Key] = d;
    }

    static void Cat(string id, string icon, string title, string sub) => Categories.Add(new(id, icon, title, sub));
    static void Sw(string c, string k, string t, string d, bool def) => All.Add(new(k, c, t, d, SettingKind.Switch, def));
    static void Sl(string c, string k, string t, string d, double def, double min, double max, double step = 1, string unit = "") =>
        All.Add(new(k, c, t, d, SettingKind.Slider, def, min, max, step, unit));
    static void Ch(string c, string k, string t, string d, string def, params string[] o) =>
        All.Add(new(k, c, t, d, SettingKind.Choice, def, Options: o));
    static void Tx(string c, string k, string t, string d, string def = "", bool secret = false) =>
        All.Add(new(k, c, t, d, secret ? SettingKind.Secret : SettingKind.Text, def));
    static void Co(string c, string k, string t, string d, string def) => All.Add(new(k, c, t, d, SettingKind.Color, def));
    static void Bt(string c, string k, string t, string d, Func<Page, Task> run) =>
        All.Add(new(k, c, t, d, SettingKind.Button, "", Run: run));

    public static IEnumerable<SettingDef> Search(string query)
    {
        var words = (query ?? "").ToLowerInvariant().Split(' ', StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);
        if (words.Length == 0) return Enumerable.Empty<SettingDef>();
        return All.Where(d =>
        {
            var hay = (d.Title + " " + d.Description + " " + d.Key).ToLowerInvariant();
            return words.All(w => hay.Contains(w));
        });
    }

    static void Build()
    {
        string c;

        // ───────────── 1. ВНЕШНИЙ ВИД ─────────────
        c = "ui"; Cat(c, "🎨", "Внешний вид", "Тема, акцент, скругления, плотность, иконки");
        Ch(c, "ui.theme", "Тема", "Светлая, тёмная, AMOLED (чистый чёрный) или как в системе", "Системная", "Системная", "Светлая", "Тёмная", "AMOLED");
        Co(c, "ui.accent", "Акцентный цвет", "Главный цвет приложения: кнопки, переключатели, ссылки", "#6750A4");
        Sw(c, "ui.dynamicTint", "Тонировать фон под акцент", "Фон и карточки слегка окрашиваются в цвет акцента", true);
        Sl(c, "ui.cornerRadius", "Скругление карточек", "0 — острые углы, 40 — почти капсулы", 16, 0, 40, 1, "dp");
        Ch(c, "ui.density", "Плотность интерфейса", "Расстояния между элементами", "Обычная", "Комфортная", "Обычная", "Компактная", "Ультра-компактная");
        Sl(c, "ui.fontScale", "Размер текста", "Общий масштаб шрифта", 1.0, 0.8, 1.6, 0.05, "×");
        Ch(c, "ui.language", "Язык интерфейса", "Выбор сохраняется; тексты подключаются в твоих страницах", "Русский", "Русский", "English", "Українська", "Deutsch", "Español");
        Ch(c, "ui.startPage", "Стартовая страница", "Что открывать при запуске", "Поиск", "Поиск", "Избранное", "История", "Обновления", "Последняя открытая");
        Sw(c, "ui.showAppIcons", "Показывать иконки приложений", "Иконки в списках и карточках", true);
        Ch(c, "ui.iconShape", "Форма иконок", "Круг, скруглённый квадрат или квадрат", "Скруглённый квадрат", "Круг", "Скруглённый квадрат", "Квадрат");
        Sl(c, "ui.iconSize", "Размер иконок", "В карточках результатов", 48, 24, 72, 4, "dp");
        Sw(c, "ui.borders", "Обводка карточек", "Тонкая рамка вокруг карточек", false);
        Sl(c, "ui.borderWidth", "Толщина обводки", "Работает, если обводка включена", 1, 0.5, 4, 0.5, "dp");
        Sw(c, "ui.shadows", "Тени карточек", "Мягкая тень (сила — в разделе «Карточки»)", true);
        Sw(c, "ui.keepScreenOn", "Не гасить экран", "Пока приложение открыто", false);

        // ───────────── 2. ЦВЕТА ─────────────
        c = "colors"; Cat(c, "🌈", "Цвета и стиль", "Градиенты, контраст, статусные цвета, бейджи");
        Co(c, "colors.success", "Цвет «Безопасно»", "Проверка пройдена, обновление найдено", "#43A047");
        Co(c, "colors.warning", "Цвет «Внимание»", "Предупреждения", "#FB8C00");
        Co(c, "colors.danger", "Цвет «Опасно»", "Угрозы, ошибки, удаление", "#E53935");
        Co(c, "colors.star", "Цвет звёзд", "Рейтинг репозиториев", "#FFC107");
        Sw(c, "colors.gradientHeader", "Градиентные шапки", "Градиент вместо однотонной заливки", true);
        Co(c, "colors.gradientEnd", "Второй цвет градиента", "Конец градиента шапки", "#00ACC1");
        Ch(c, "colors.contrast", "Контраст текста", "Для яркого солнца и плохого зрения", "Обычный", "Обычный", "Повышенный", "Максимальный");
        Sl(c, "colors.surfaceTint", "Насыщенность фона", "Сила тонировки фона акцентом", 20, 0, 100, 5, "%");
        Sw(c, "colors.randomAccentOnLaunch", "Случайный акцент при запуске", "Каждый запуск — новый цвет", false);
        Ch(c, "colors.badgeStyle", "Стиль бейджей", "Как выглядят метки (источник, версия, ABI)", "Заливка", "Заливка", "Контур", "Только текст");
        Sl(c, "colors.dividerOpacity", "Прозрачность разделителей", "0 — скрыть", 40, 0, 100, 5, "%");

        // ───────────── 3. ШРИФТЫ ─────────────
        c = "font"; Cat(c, "🔤", "Шрифты и текст", "Гарнитура, интервалы, регистр");
        Ch(c, "font.family", "Шрифт", "Системные гарнитуры Android (без доп. файлов)", "Системный",
            "Системный", "Sans-serif", "Sans-serif Light", "Sans-serif Medium", "Condensed", "Serif", "Monospace", "Casual", "Cursive");
        Sl(c, "font.titleScale", "Размер заголовков", "Относительно основного текста", 1.0, 0.8, 1.8, 0.05, "×");
        Ch(c, "font.titleWeight", "Насыщенность заголовков", "Обычный или жирный", "Жирный", "Обычный", "Жирный");
        Sl(c, "font.lineSpacing", "Межстрочный интервал", "Плотность строк", 1.15, 1.0, 2.0, 0.05, "×");
        Sl(c, "font.letterSpacing", "Межбуквенный интервал", "Расстояние между буквами", 0, -1, 3, 0.25, "");
        Sl(c, "font.descScale", "Размер описаний", "Серый вторичный текст", 0.85, 0.6, 1.2, 0.05, "×");
        Sw(c, "font.monoHashes", "Хэши моноширинным шрифтом", "SHA-256 читать проще", true);
        Sw(c, "font.uppercaseTitles", "ЗАГОЛОВКИ ЗАГЛАВНЫМИ", "Названия приложений капсом", false);
        Sw(c, "font.italicDescriptions", "Курсив в описаниях", "Описания курсивом", false);

        // ───────────── 4. КАРТОЧКИ ─────────────
        c = "card"; Cat(c, "🃏", "Карточки результатов", "Что показывать и как выглядит карточка");
        Ch(c, "card.layout", "Вид списка", "Список, сетка, подробные или минимальные карточки", "Список", "Список", "Сетка", "Подробные", "Минимальные");
        Sl(c, "card.gridColumns", "Колонок в сетке", "Только для вида «Сетка»", 2, 2, 4, 1, "");
        Sw(c, "card.showStars", "Показывать звёзды", "Рейтинг репозитория", true);
        Sw(c, "card.showForks", "Показывать форки", "Количество форков", false);
        Sw(c, "card.showSize", "Показывать размер APK", "В мегабайтах", true);
        Sw(c, "card.showDate", "Показывать дату обновления", "Когда вышла последняя версия", true);
        Sw(c, "card.showSource", "Показывать источник", "GitHub, F-Droid и т.д.", true);
        Sw(c, "card.showLicense", "Показывать лицензию", "MIT, GPL, Apache…", false);
        Sw(c, "card.showDescription", "Показывать описание", "Краткое описание проекта", true);
        Sw(c, "card.showVersion", "Показывать версию", "Номер последней версии", true);
        Sw(c, "card.showAbi", "Показывать архитектуру", "arm64-v8a и др.", false);
        Sw(c, "card.showHash", "Показывать SHA-256 в карточке", "Сокращённый хэш", false);
        Sl(c, "card.descLines", "Строк описания", "Сколько строк показывать", 2, 1, 6, 1, "стр.");
        Sl(c, "card.elevation", "Сила тени", "Высота карточки над фоном", 4, 0, 16, 1, "dp");
        Sl(c, "card.spacing", "Расстояние между карточками", "Вертикальный отступ", 10, 0, 32, 2, "dp");
        Sw(c, "card.swipeActions", "Свайпы по карточке", "Свайп — в избранное / скрыть", true);
        Sw(c, "card.longPressMenu", "Меню по долгому нажатию", "Скопировать ссылку, поделиться, скрыть", true);
        Sw(c, "card.sourceBadgeColor", "Цветные бейджи источников", "У каждого источника свой цвет", true);
        Sl(c, "card.newBadgeDays", "Метка NEW", "Сколько дней показывать (0 — выкл)", 14, 0, 60, 1, "дн.");
        Sw(c, "card.inlineDownload", "Кнопка «Скачать» в карточке", "Скачивание без открытия деталей", true);
        Sw(c, "card.compactBadges", "Компактные бейджи", "Меньше скругление и отступы", false);
        Ch(c, "card.thumbnail", "Превью", "Иконка, скриншот или ничего", "Иконка", "Иконка", "Скриншот", "Нет");
        Ch(c, "card.tapAction", "Нажатие по карточке", "Что делать при тапе", "Открыть детали", "Открыть детали", "Сразу скачать", "Открыть в браузере");

        // ───────────── 5. НАВИГАЦИЯ ─────────────
        c = "nav"; Cat(c, "🧭", "Навигация и макет", "Меню, кнопки, жесты, выход");
        Ch(c, "nav.style", "Стиль навигации", "Вкладки снизу, сверху или боковое меню", "Вкладки снизу", "Вкладки снизу", "Вкладки сверху", "Боковое меню");
        Ch(c, "nav.labels", "Подписи вкладок", "Показывать названия", "Всегда", "Всегда", "Только выбранная", "Скрыть");
        Sw(c, "nav.stickyHeader", "Закреплённая шапка", "Шапка не уезжает при прокрутке", true);
        Sw(c, "nav.fabSearch", "Плавающая кнопка поиска", "Быстрый доступ к поиску", false);
        Ch(c, "nav.fabPosition", "Позиция плавающей кнопки", "Где находится кнопка", "Справа", "Справа", "Слева", "По центру");
        Sw(c, "nav.hideOnScroll", "Прятать панели при прокрутке", "Больше места под список", false);
        Sw(c, "nav.pullToRefresh", "Потяни для обновления", "Жест обновления списка", true);
        Sw(c, "nav.doubleTapToTop", "Двойной тап по вкладке — наверх", "Быстрый возврат к началу", true);
        Ch(c, "nav.backAction", "Кнопка «Назад» на главной", "Что делать при выходе", "Двойное нажатие для выхода", "Сразу выходить", "Двойное нажатие для выхода", "Спрашивать");
        Sw(c, "nav.oneHanded", "Режим одной руки", "Основные кнопки ближе к низу", false);
        Sw(c, "nav.rememberScroll", "Запоминать позицию списка", "Вернуться туда же", true);
        Sw(c, "nav.openLinksInApp", "Открывать ссылки внутри приложения", "Вместо внешнего браузера", true);

        // ───────────── 6. АНИМАЦИИ ─────────────
        c = "anim"; Cat(c, "✨", "Анимации", "Скорость, переходы, эффекты");
        Sw(c, "anim.enabled", "Анимации включены", "Общий выключатель", true);
        Sl(c, "anim.speed", "Скорость анимаций", "Меньше — медленнее", 1, 0.25, 3, 0.25, "×");
        Ch(c, "anim.pageTransition", "Переход между страницами", "Эффект появления страницы", "Плавная", "Нет", "Плавная", "Слайд", "Масштаб");
        Sw(c, "anim.listStagger", "Каскадное появление списка", "Карточки появляются по очереди", true);
        Sl(c, "anim.staggerDelay", "Задержка каскада", "Между карточками", 40, 0, 200, 10, "мс");
        Sw(c, "anim.buttonPress", "Анимация нажатия кнопок", "Лёгкое сжатие", true);
        Sw(c, "anim.skeleton", "Скелетон загрузки", "Заглушки вместо спиннера", true);
        Sw(c, "anim.confetti", "Конфетти после скачивания", "Праздник!", false);
        Sw(c, "anim.reduceMotion", "Уменьшить движение", "Отключает тяжёлые эффекты", false);

        // ───────────── 7. ИСТОЧНИКИ ─────────────
        c = "src"; Cat(c, "🌐", "Источники", "Где искать APK, токены и таймауты");
        Sw(c, "src.github", "GitHub", "Релизы репозиториев", true);
        Sw(c, "src.codeberg", "Codeberg", "Открытый хостинг", true);
        Sw(c, "src.gitcode", "GitCode", "Китайский хостинг", true);
        Sw(c, "src.fdroid", "F-Droid", "Каталог свободных приложений", true);
        Sw(c, "src.gitlab", "GitLab", "Релизы GitLab", true);
        Ch(c, "src.priority", "Приоритетный источник", "Его результаты показываются первыми", "GitHub", "GitHub", "Codeberg", "GitCode", "F-Droid", "GitLab");
        Tx(c, "src.githubToken", "GitHub токен", "Больше лимитов запросов. Хранится на устройстве", "", true);
        Tx(c, "src.gitlabToken", "GitLab токен", "Для приватных и частых запросов", "", true);
        Tx(c, "src.codebergToken", "Codeberg токен", "Необязательно", "", true);
        Tx(c, "src.fdroidRepo", "Репозиторий F-Droid", "Адрес индекса", "https://f-droid.org/repo");
        Tx(c, "src.gitlabInstance", "Адрес GitLab", "Можно свой сервер", "https://gitlab.com");
        Tx(c, "src.customSources", "Свои источники", "URL через запятую (для расширений)");
        Sl(c, "src.timeoutSec", "Таймаут источника", "Сколько ждать ответа", 15, 3, 60, 1, "с");
        Sw(c, "src.parallel", "Искать параллельно", "Быстрее, но больше нагрузка", true);
        Sl(c, "src.maxParallel", "Макс. параллельных запросов", "Одновременно", 4, 1, 8, 1, "");
        Sw(c, "src.showErrors", "Показывать ошибки источников", "Плашка «источник недоступен»", false);
        Sw(c, "src.fallbackMirror", "Использовать зеркала", "Если основной адрес недоступен", true);
        Sw(c, "src.githubReleasesOnly", "GitHub: только релизы", "Игнорировать репозитории без релизов", false);
        Sw(c, "src.autoDisableFailing", "Временно отключать падающие источники", "До перезапуска приложения", true);
        Sl(c, "src.failThreshold", "Порог ошибок подряд", "После скольких ошибок отключать", 3, 1, 10, 1, "");

        // ───────────── 8. ПОИСК ─────────────
        c = "search"; Cat(c, "🔍", "Поиск", "Сортировка, подсказки, операторы");
        Ch(c, "search.sort", "Сортировка", "Как упорядочивать результаты", "Релевантность", Sorts);
        Sw(c, "search.reverse", "Обратный порядок", "Развернуть сортировку", false);
        Sl(c, "search.perPage", "Результатов на странице", "Больше — дольше загрузка", 30, 10, 100, 5, "");
        Sl(c, "search.debounceMs", "Задержка поиска при вводе", "Пауза перед запросом", 400, 0, 1500, 50, "мс");
        Sw(c, "search.live", "Живой поиск", "Искать по мере ввода", true);
        Sl(c, "search.minChars", "Мин. символов для поиска", "Короче — не ищем", 2, 1, 5, 1, "");
        Sw(c, "search.suggestions", "Подсказки", "Варианты при вводе", true);
        Sl(c, "search.recentCount", "Недавних запросов", "Сколько показывать", 8, 0, 20, 1, "");
        Tx(c, "search.defaultQuery", "Запрос по умолчанию", "Подставляется при открытии поиска");
        Sw(c, "search.autoFocus", "Автофокус на поле поиска", "Сразу открывать клавиатуру", false);
        Sw(c, "search.clearOnOpen", "Очищать поле при открытии", "Начинать с пустого", false);
        Sw(c, "search.fuzzy", "Нечёткий поиск", "Находить с опечатками", true);
        Sw(c, "search.infiniteScroll", "Бесконечная прокрутка", "Подгружать при прокрутке", true);
        Sw(c, "search.rememberFilters", "Запоминать фильтры", "Между сессиями", true);
        Sw(c, "search.operators", "Операторы в запросе", "stars:>100  source:github  abi:arm64-v8a  -слово", true);
        Sw(c, "search.inDescription", "Искать в описании", "Не только в названии", true);
        Sw(c, "search.inTopics", "Искать по темам (topics)", "Теги репозиториев", false);
        Ch(c, "search.matchMode", "Режим совпадения", "Как трактовать несколько слов", "Все слова", "Любое слово", "Все слова", "Точная фраза");

        // ───────────── 9. ФИЛЬТРЫ ─────────────
        c = "filter"; Cat(c, "🧪", "Фильтры результатов", "Что скрывать и что требовать");
        Sl(c, "filter.minStars", "Минимум звёзд", "Скрывать менее популярные", 0, 0, 1000, 10, "★");
        Sw(c, "filter.hideForks", "Скрывать форки", "Только оригиналы", true);
        Sw(c, "filter.hideArchived", "Скрывать архивные", "Заброшенные проекты", true);
        Sw(c, "filter.hidePrerelease", "Скрывать пре-релизы", "Бета, альфа, RC", false);
        Sw(c, "filter.hideNoApk", "Скрывать без APK", "Где нет собранных файлов", true);
        Sw(c, "filter.hideMirrors", "Скрывать зеркала", "Репозитории «mirror of …»", true);
        Sw(c, "filter.hideDuplicates", "Скрывать дубликаты", "Одно приложение из нескольких источников", true);
        Ch(c, "filter.abi", "Архитектура", "Нужна твоему устройству", "Любая", Abis);
        Sw(c, "filter.hideIncompatible", "Скрывать несовместимые", "Если требуют более новый Android", true);
        Sl(c, "filter.deviceApi", "API твоего Android", "Android 14 = 34, 15 = 35, 16 = 36", 34, 21, 37, 1, "API");
        Sl(c, "filter.maxSizeMb", "Максимальный размер", "0 — без ограничения", 0, 0, 1000, 10, "МБ");
        Sl(c, "filter.minSizeMb", "Минимальный размер", "Отсекает пустышки", 0, 0, 100, 1, "МБ");
        Sl(c, "filter.updatedDays", "Обновлено не позже", "0 — любое время", 0, 0, 1095, 30, "дн.");
        Tx(c, "filter.blockedWords", "Стоп-слова", "Через запятую: casino, crack, hack");
        Tx(c, "filter.requiredWords", "Обязательные слова", "Хотя бы одно из списка");
        Tx(c, "filter.blockedRepos", "Чёрный список репозиториев", "owner/name через запятую");
        Tx(c, "filter.trustedOwners", "Доверенные авторы", "owner через запятую");
        Sw(c, "filter.onlyTrusted", "Только доверенные авторы", "Показывать только из списка выше", false);

        // ───────────── 10. ВЕРСИИ ─────────────
        c = "ver"; Cat(c, "🏷", "Версии и релизы", "Каналы, сортировка, changelog");
        Ch(c, "ver.channel", "Канал версий", "Какие релизы показывать", "Все", "Стабильные", "Бета", "Нестабильные", "Все");
        Sw(c, "ver.showAll", "Показывать все версии", "Полная история релизов", true);
        Sl(c, "ver.maxList", "Макс. версий в списке", "Сколько показывать", 20, 1, 100, 1, "");
        Ch(c, "ver.sort", "Сортировка версий", "Порядок в списке", "Новые", "Новые", "Старые", "Номер версии");
        Sw(c, "ver.compareInstalled", "Сравнивать с установленной", "Если приложение уже стоит", true);
        Sw(c, "ver.highlightNewer", "Подсвечивать новые", "Версии новее установленной", true);
        Sw(c, "ver.showChangelog", "Показывать changelog", "Описание релиза", true);
        Sl(c, "ver.changelogLines", "Строк changelog", "Сколько показывать свёрнутым", 8, 3, 50, 1, "");
        Sw(c, "ver.showVersionCode", "Показывать versionCode", "Технический номер", false);
        Sw(c, "ver.showReleaseDate", "Показывать дату релиза", "Рядом с версией", true);
        Sw(c, "ver.semver", "Умное сравнение версий", "Разбирать 1.2.3-beta как semver", true);
        Sw(c, "ver.ignoreDowngrade", "Не предлагать понижение версии", "Скрывать старее установленной", true);
        Sw(c, "ver.pinVersions", "Закрепление версий", "Не обновлять выбранные приложения", true);

        // ───────────── 11. БЕЗОПАСНОСТЬ ─────────────
        c = "sec"; Cat(c, "🛡", "Безопасность APK", "VirusTotal, хэши, разрешения, подписи");
        Sw(c, "sec.vtAuto", "Автопроверка VirusTotal", "Проверять перед скачиванием", true);
        Tx(c, "sec.vtKey", "Ключ VirusTotal API", "Бесплатный ключ с virustotal.com", "", true);
        Sl(c, "sec.vtThreshold", "Порог угроз", "Предупреждать, если детектов ≥", 1, 0, 10, 1, "дет.");
        Sw(c, "sec.vtBlockDownload", "Блокировать при угрозе", "Не давать скачать опасное", false);
        Sl(c, "sec.vtCacheHours", "Кэш проверок", "Не проверять повторно", 24, 1, 168, 1, "ч");
        Sw(c, "sec.sha256", "Считать SHA-256", "Контрольная сумма файла", true);
        Ch(c, "sec.showHash", "Показ хэша", "Как выводить SHA-256", "Сокращённый", "Скрыт", "Сокращённый", "Полный");
        Sw(c, "sec.compareHash", "Сверять с хэшем релиза", "Если автор его опубликовал", true);
        Sw(c, "sec.signatureCheck", "Проверять подпись APK", "Показывать сертификат", true);
        Sw(c, "sec.warnUnverified", "Предупреждать о непроверенных APK", "Перед скачиванием", true);
        Sw(c, "sec.warnUnknownSource", "Предупреждать об источнике", "Если источник не в доверенных", false);
        Sw(c, "sec.warnPermissions", "Предупреждать об опасных разрешениях", "Из списка ниже", true);
        Tx(c, "sec.dangerPerms", "Опасные разрешения", "Через запятую",
            "READ_SMS,SEND_SMS,RECEIVE_SMS,READ_CALL_LOG,RECORD_AUDIO,READ_CONTACTS,BIND_ACCESSIBILITY_SERVICE,BIND_DEVICE_ADMIN,SYSTEM_ALERT_WINDOW,REQUEST_INSTALL_PACKAGES");
        Sw(c, "sec.warnOldApi", "Предупреждать о старом targetSdk", "Приложение может быть небезопасным", true);
        Sw(c, "sec.warnPrerelease", "Предупреждать о пре-релизах", "Бета может быть нестабильной", true);
        Sw(c, "sec.requireHttps", "Только HTTPS", "Отказываться от http-ссылок", true);
        Ch(c, "sec.analysisDepth", "Глубина анализа APK", "Быстрый / стандартный / глубокий", "Стандартный", "Быстрый", "Стандартный", "Глубокий");

        // ───────────── 12. ПРИВАТНОСТЬ ─────────────
        c = "priv"; Cat(c, "🔒", "Приватность и блокировка", "PIN-код, скриншоты, инкогнито");
        Sw(c, "priv.lockEnabled", "Блокировка PIN-кодом", "Запрашивать PIN при открытии", false);
        Ch(c, "priv.lockTimeout", "Блокировать через", "После сворачивания приложения", "Сразу", "Сразу", "30 секунд", "1 минута", "5 минут", "15 минут");
        Ch(c, "priv.pinLength", "Длина PIN", "Для нового PIN-кода", "4", "4", "6");
        Bt(c, "priv.setPin", "Установить / сменить PIN", "Хранится только хэш, в защищённом хранилище", p => AppLockService.SetPinFlowAsync(p));
        Bt(c, "priv.removePin", "Удалить PIN", "Блокировка перестанет работать", async p =>
        {
            if (await p.DisplayAlert("PIN", "Удалить PIN-код?", "Удалить", "Отмена"))
            {
                await AppLockService.RemovePinAsync();
                Feedback.Toast("PIN удалён");
            }
        });
        Sl(c, "priv.maxAttempts", "Попыток ввода PIN", "Потом временная блокировка", 5, 3, 10, 1, "");
        Sl(c, "priv.lockoutSec", "Время блокировки", "После превышения попыток", 30, 10, 600, 10, "с");
        Sw(c, "priv.hidePreviews", "Защита от скриншотов", "Чёрный экран в «Недавних» и на скриншотах", false);
        Sw(c, "priv.incognito", "Режим инкогнито", "Не записывать историю и запросы", false);
        Sw(c, "priv.clearOnExit", "Очищать историю при выходе", "Полная чистка", false);
        Sw(c, "priv.hideNotifContent", "Скрывать текст уведомлений", "Только «Есть обновления»", false);
        Sw(c, "priv.anonymizeLogs", "Анонимизировать логи", "Без токенов и ключей", true);

        // ───────────── 13. ЗАГРУЗКИ ─────────────
        c = "dl"; Cat(c, "⬇", "Загрузки", "Папка, имена файлов, повторы, очистка");
        Sw(c, "dl.wifiOnly", "Только по Wi-Fi", "Не тратить мобильный трафик", false);
        Sw(c, "dl.confirm", "Подтверждать скачивание", "Диалог перед загрузкой", true);
        Sw(c, "dl.offerInstall", "Предлагать установку после загрузки", "Сразу открыть установщик", true);
        Tx(c, "dl.nameTemplate", "Шаблон имени файла", "{name} {version} {abi} {source} {date} {sha8}", "{name}_{version}_{abi}");
        Ch(c, "dl.nameCase", "Регистр имени файла", "Как писать имя", "Как есть", "Как есть", "нижний регистр", "ВЕРХНИЙ РЕГИСТР");
        Ch(c, "dl.folder", "Папка загрузок", "Куда сохранять", "Приватная папка приложения", "Приватная папка приложения", "Загрузки", "Документы");
        Sw(c, "dl.subfolderBySource", "Подпапки по источникам", "GitHub/, F-Droid/ …", false);
        Sl(c, "dl.retries", "Повторов при ошибке", "Автоматически", 3, 0, 10, 1, "");
        Sl(c, "dl.parallel", "Одновременных загрузок", "Сколько файлов сразу", 2, 1, 5, 1, "");
        Sl(c, "dl.speedLimit", "Лимит скорости", "0 — без лимита", 0, 0, 50, 1, "МБ/с");
        Sw(c, "dl.resume", "Докачка", "Продолжать после обрыва", true);
        Sw(c, "dl.verifyAfter", "Проверять файл после загрузки", "Хэш и подпись", true);
        Sw(c, "dl.deleteAfterInstall", "Удалять APK после установки", "Экономия места", false);
        Sl(c, "dl.keepLast", "Хранить последних файлов", "0 — не ограничивать", 0, 0, 50, 1, "");
        Sl(c, "dl.autoCleanDays", "Автоочистка старше", "0 — отключено", 0, 0, 90, 1, "дн.");
        Sw(c, "dl.notifyProgress", "Прогресс в уведомлении", "Шторка Android", true);
        Sw(c, "dl.openFolderAfter", "Открывать папку после загрузки", "Показать файл", false);
        Sl(c, "dl.lowStorageMb", "Предупреждение о месте", "Когда свободно меньше", 300, 50, 2000, 50, "МБ");
        Ch(c, "dl.formats", "Форматы", "Какие пакеты скачивать", "APK и XAPK", "Только APK", "APK и XAPK", "Все");

        // ───────────── 14. ОБНОВЛЕНИЯ ─────────────
        c = "upd"; Cat(c, "🔔", "Обновления и уведомления", "Проверка, тихие часы, сводки");
        Ch(c, "upd.interval", "Проверять обновления", "Как часто искать новые версии", "Каждые 12 часов", Intervals);
        Sw(c, "upd.checkOnLaunch", "Проверять при запуске", "Дополнительно к расписанию", true);
        Sw(c, "upd.wifiOnly", "Только по Wi-Fi", "Фоновая проверка", true);
        Sw(c, "upd.notify", "Уведомления об обновлениях", "Показывать в шторке", true);
        Ch(c, "upd.digest", "Режим уведомлений", "Сразу или сводкой", "Сразу", "Сразу", "Сводка раз в день", "Сводка раз в неделю");
        Ch(c, "upd.sound", "Звук уведомлений", "Тип сигнала", "Системный", "Системный", "Тихо", "Вибрация");
        Sw(c, "upd.quietHours", "Тихие часы", "Не беспокоить ночью", true);
        Sl(c, "upd.quietFrom", "Тихие часы: с", "Час начала", 22, 0, 23, 1, "ч");
        Sl(c, "upd.quietTo", "Тихие часы: до", "Час окончания", 7, 0, 23, 1, "ч");
        Sw(c, "upd.onlyFavorites", "Только для избранного", "Остальное не отслеживать", false);
        Sw(c, "upd.groupNotifs", "Группировать уведомления", "Одно общее вместо многих", true);
        Sl(c, "upd.maxPerNotification", "Макс. приложений в сводке", "Остальные — «и ещё N»", 5, 1, 20, 1, "");
        Sw(c, "upd.showBadge", "Бейдж на иконке", "Число обновлений", true);
        Sw(c, "upd.autoDownload", "Автозагрузка обновлений", "Скачивать, но не ставить", false);
        Sw(c, "upd.prerelease", "Пре-релизы в обновлениях", "Бета-версии тоже", false);
        Tx(c, "upd.ignoreList", "Игнорировать обновления", "owner/name через запятую");

        // ───────────── 15. ИЗБРАННОЕ И ИСТОРИЯ ─────────────
        c = "fav"; Cat(c, "⭐", "Избранное и история", "Метки, заметки, лимиты, очистка");
        Ch(c, "fav.sort", "Сортировка избранного", "Порядок в списке", "Недавно добавленные", "Недавно добавленные", "По имени", "По звёздам", "По обновлению");
        Ch(c, "fav.groupBy", "Группировка", "Разделы в избранном", "Нет", "Нет", "Источник", "Метка");
        Sw(c, "fav.tags", "Метки", "Свои теги для приложений", true);
        Sw(c, "fav.notes", "Заметки", "Текст к избранному", true);
        Sw(c, "fav.confirmRemove", "Подтверждать удаление", "Диалог при удалении из избранного", true);
        Sw(c, "fav.autoFavDownloaded", "Автодобавлять скачанное", "Всё скачанное — в избранное", false);
        Sw(c, "fav.showUpdateBadge", "Бейдж «есть обновление»", "На карточке избранного", true);
        Sw(c, "fav.pinUpdated", "Поднимать обновлённые", "Наверх списка", true);
        Sw(c, "hist.save", "Сохранять историю", "Просмотренное и скачанное", true);
        Sl(c, "hist.limit", "Лимит истории", "Сколько записей хранить", 100, 10, 1000, 10, "");
        Sl(c, "hist.keepDays", "Хранить дней", "0 — бессрочно", 90, 0, 365, 5, "дн.");
        Sw(c, "hist.dedupe", "Убирать повторы", "Одна запись на приложение", true);
        Sw(c, "hist.groupByDate", "Группировать по датам", "Сегодня / Вчера / Ранее", true);
        Sw(c, "hist.showTime", "Показывать время", "Рядом с записью", true);
        Sw(c, "hist.saveQueries", "Запоминать поисковые запросы", "Для подсказок", true);
        Bt(c, "hist.clear", "Очистить историю", "Удаляет файл истории безвозвратно", async p =>
        {
            if (await p.DisplayAlert("История", "Удалить всю историю?", "Удалить", "Отмена"))
            {
                SettingsService.ClearHistory();
                Feedback.Toast("История очищена");
            }
        });

        // ───────────── 16. СЕТЬ И КЭШ ─────────────
        c = "net"; Cat(c, "📡", "Сеть и кэш", "Таймауты, прокси, экономия трафика");
        Sw(c, "net.cacheEnabled", "Кэшировать результаты", "Быстрее и меньше трафика", true);
        Sl(c, "net.cacheTtlMin", "Время жизни кэша", "Как долго результаты считаются свежими", 60, 5, 1440, 5, "мин");
        Sl(c, "net.cacheMaxMb", "Размер кэша", "Максимум на диске", 100, 10, 500, 10, "МБ");
        Bt(c, "net.clearCache", "Очистить кэш", "Удаляет временные файлы", async p =>
        {
            SettingsService.ClearCache();
            Feedback.Toast("Кэш очищен");
            await Task.CompletedTask;
        });
        Sl(c, "net.timeoutSec", "Общий таймаут запросов", "HTTP-клиент", 20, 5, 120, 1, "с");
        Sl(c, "net.retries", "Повторов запроса", "При сбое сети", 2, 0, 5, 1, "");
        Tx(c, "net.userAgent", "User-Agent", "Как представляться серверам", "VersionHunterX/2.0 (Android)");
        Tx(c, "net.proxy", "Прокси", "host:port (пусто — без прокси)");
        Sw(c, "net.compression", "Сжатие (gzip/brotli)", "Меньше трафика", true);
        Sw(c, "net.lowDataMode", "Режим экономии трафика", "Без превью и фоновых запросов", false);
        Sw(c, "net.offlineMode", "Офлайн-режим", "Только кэш, без сети", false);
        Sw(c, "net.mobileWarning", "Предупреждать о мобильном трафике", "Перед большими загрузками", true);

        // ───────────── 17. ОТКЛИК ─────────────
        c = "fb"; Cat(c, "📳", "Вибро и уведомления в приложении", "Хаптика и тосты");
        Sw(c, "fb.haptics", "Вибро-отклик", "На нажатия и переключатели", true);
        Ch(c, "fb.hapticStrength", "Сила отклика", "Лёгкая / обычная / сильная", "Обычная", "Лёгкая", "Обычная", "Сильная");
        Sw(c, "fb.hapticDownload", "Отклик при загрузке", "Начало и конец", true);
        Sw(c, "fb.hapticErrors", "Отклик при ошибках", "Тройная вибрация", true);
        Sw(c, "fb.toasts", "Всплывающие сообщения", "Короткие подсказки внизу", true);
        Ch(c, "fb.toastDuration", "Длительность сообщений", "Как долго видны", "Короткий", "Короткий", "Длинный");
        Sw(c, "fb.sounds", "Звуки интерфейса", "Клики и сигналы", false);

        // ───────────── 18. ДОСТУПНОСТЬ ─────────────
        c = "a11y"; Cat(c, "♿", "Доступность", "Контраст, крупные элементы, простой режим");
        Sw(c, "a11y.highContrast", "Высокий контраст", "Максимально чёткий текст", false);
        Sw(c, "a11y.largeTouch", "Крупные элементы нажатия", "Кнопки выше", false);
        Sl(c, "a11y.minTouchDp", "Мин. высота кнопок", "При включённых крупных элементах", 48, 40, 72, 4, "dp");
        Sw(c, "a11y.boldText", "Жирный текст", "Заголовки всегда жирные", false);
        Sw(c, "a11y.showLabels", "Подписи у иконок", "Текст рядом с иконкой", true);
        Sw(c, "a11y.hints", "Подсказки для TalkBack", "Описания элементов", true);
        Sw(c, "a11y.simpleMode", "Простой режим", "Меньше деталей на экране", false);

        // ───────────── 19. ДОПОЛНИТЕЛЬНО ─────────────
        c = "adv"; Cat(c, "🧰", "Дополнительно", "Для гиков: отладка, бэкап, статистика");
        Tx(c, "adv.nickname", "Твой ник", "Показывается на экране статистики", "Охотник");
        Sw(c, "adv.autoBackup", "Автобэкап настроек", "Копия settings.backup.json при каждом изменении", true);
        Sw(c, "adv.devMode", "Режим разработчика", "Дополнительные пункты меню", false);
        Sw(c, "adv.debugOverlay", "Отладочная панель", "FPS и запросы поверх экрана", false);
        Ch(c, "adv.logLevel", "Уровень логов", "Подробность записи", "Ошибки", "Выкл", "Ошибки", "Предупреждения", "Подробно");
        Sw(c, "adv.experimental", "Экспериментальные функции", "Нестабильное, но интересное", false);
        Sw(c, "adv.showRawJson", "Показывать сырой JSON", "В деталях релиза", false);
        Sw(c, "adv.easterEggs", "Пасхалки", "Скрытые сюрпризы", true);
        Bt(c, "adv.openStats", "📊 Статистика и достижения", "Твои цифры и ранги", p => p.Navigation.PushAsync(new StatsPage()));
        Bt(c, "adv.debugInfo", "ℹ Отладочная информация", "Сводка по настройкам", p =>
            p.DisplayAlert("Отладка",
                $"Настроек всего: {All.Count}\nИзменено тобой: {SettingsService.ModifiedCount()}\nТёмная тема: {ThemeEngine.IsDark}\nПапка данных: {FileSystem.AppDataDirectory}",
                "OK"));
        Bt(c, "adv.resetStats", "Сбросить статистику", "Обнулит счётчики и достижения", async p =>
        {
            if (await p.DisplayAlert("Статистика", "Обнулить всю статистику?", "Сбросить", "Отмена"))
            {
                StatsService.Reset();
                Feedback.Toast("Статистика сброшена");
            }
        });
    }
}
