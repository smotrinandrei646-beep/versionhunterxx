using System.Text;
using System.Text.Json;

namespace VersionHunterX;

public readonly record struct RankInfo(string Title, long Score, long NextAt, string NextTitle, double Progress);
public sealed record Achievement(string Emoji, string Title, string Description, string Key, long Target);

// Локальная статистика (stats.json). Вызывай StatsService.Hit("searches") в нужных местах:
// searches, opens, downloads, favorites, vtChecks, shaChecks, updatesFound, shares, blocked.
public static class StatsService
{
    static readonly string FilePath = Path.Combine(FileSystem.AppDataDirectory, "stats.json");
    static readonly object Gate = new();
    static readonly Dictionary<string, long> Counters = new();
    static CancellationTokenSource? _cts;
    static bool _loaded;

    public static readonly (string Key, string Emoji, string Label)[] Defs =
    {
        ("launches", "🚀", "Запусков"), ("searches", "🔍", "Поисков"), ("opens", "📄", "Открыто карточек"),
        ("downloads", "⬇", "Загрузок"), ("favorites", "⭐", "В избранное"), ("vtChecks", "🛡", "Проверок VirusTotal"),
        ("shaChecks", "#️⃣", "Проверок хэша"), ("updatesFound", "🔔", "Найдено обновлений"), ("shares", "📤", "Поделились"),
        ("settingsChanged", "🎛", "Изменений настроек"), ("blocked", "🚫", "Скрыто фильтрами")
    };

    static readonly (long At, string Title)[] Ranks =
    {
        (0, "Новичок"), (25, "Следопыт"), (100, "Охотник за APK"), (300, "Мастер версий"),
        (1000, "Легенда репозиториев"), (5000, "Повелитель релизов")
    };

    public static readonly Achievement[] Achievements =
    {
        new("🔎", "Первый поиск", "Выполни первый поиск", "searches", 1),
        new("🧭", "Исследователь", "50 поисков", "searches", 50),
        new("🕵", "Охотник за версиями", "500 поисков", "searches", 500),
        new("📥", "Первая загрузка", "Скачай первый APK", "downloads", 1),
        new("📦", "Коллекционер", "25 загрузок", "downloads", 25),
        new("🛡", "Параноик", "10 проверок VirusTotal", "vtChecks", 10),
        new("#️⃣", "Хэш-мастер", "10 проверок хэша", "shaChecks", 10),
        new("💛", "Любимчик", "10 приложений в избранном", "favorites", 10),
        new("🎛", "Кастомайзер", "25 изменений настроек", "settingsChanged", 25),
        new("🧙", "Мастер настроек", "200 изменений настроек", "settingsChanged", 200),
        new("📅", "Постоянный клиент", "30 запусков", "launches", 30),
        new("🔔", "Ловец обновлений", "10 найденных обновлений", "updatesFound", 10),
    };

    public static void Load()
    {
        if (_loaded) return;
        _loaded = true;
        try
        {
            if (!File.Exists(FilePath)) return;
            using var doc = JsonDocument.Parse(File.ReadAllText(FilePath));
            lock (Gate)
                foreach (var p in doc.RootElement.EnumerateObject())
                    if (p.Value.ValueKind == JsonValueKind.Number) Counters[p.Name] = p.Value.GetInt64();
        }
        catch { }
    }

    public static void Hit(string key, long n = 1)
    {
        if (!_loaded) Load();
        lock (Gate) Counters[key] = Counters.GetValueOrDefault(key) + n;
        QueueSave();
    }

    public static long Get(string key)
    {
        if (!_loaded) Load();
        lock (Gate) return Counters.GetValueOrDefault(key);
    }

    public static void Reset()
    {
        lock (Gate) Counters.Clear();
        QueueSave();
    }

    public static RankInfo Rank()
    {
        long score = Get("searches") + Get("opens") + Get("downloads") * 5 + Get("favorites") * 2 + Get("vtChecks") * 3
                   + Get("shaChecks") * 2 + Get("updatesFound") * 2 + Get("settingsChanged") / 5 + Get("launches");
        int i = 0;
        for (int k = 0; k < Ranks.Length; k++) if (score >= Ranks[k].At) i = k;
        if (i == Ranks.Length - 1) return new RankInfo(Ranks[i].Title, score, Ranks[i].At, "Максимум!", 1.0);
        var (nextAt, nextTitle) = Ranks[i + 1];
        double progress = (double)(score - Ranks[i].At) / (nextAt - Ranks[i].At);
        return new RankInfo(Ranks[i].Title, score, nextAt, nextTitle, Math.Clamp(progress, 0, 1));
    }

    static void QueueSave()
    {
        _cts?.Cancel();
        var cts = _cts = new CancellationTokenSource();
        Task.Run(async () =>
        {
            try
            {
                await Task.Delay(1000, cts.Token);
                using var ms = new MemoryStream();
                using (var w = new Utf8JsonWriter(ms))
                {
                    w.WriteStartObject();
                    lock (Gate) foreach (var kv in Counters) w.WriteNumber(kv.Key, kv.Value);
                    w.WriteEndObject();
                }
                File.WriteAllText(FilePath, Encoding.UTF8.GetString(ms.ToArray()));
            }
            catch { }
        });
    }
}
