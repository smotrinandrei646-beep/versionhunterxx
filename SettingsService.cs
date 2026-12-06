using System.Text;
using System.Text.Json;

namespace VersionHunterX;

// Хранилище настроек. Сохраняются только изменённые значения (settings.json).
public static class SettingsService
{
    static readonly string FilePath = Path.Combine(FileSystem.AppDataDirectory, "settings.json");
    static readonly string BackupPath = Path.Combine(FileSystem.AppDataDirectory, "settings.backup.json");
    static readonly object Gate = new();
    static readonly Dictionary<string, object> Values = new();
    static CancellationTokenSource? _saveCts;
    static bool _loaded;

    public static event Action<string>? Changed;

    // Вызови один раз при старте (App ctor после InitializeComponent). Безопасно вызывать повторно.
    public static void Load()
    {
        if (!_loaded)
        {
            _loaded = true;
            try
            {
                if (File.Exists(FilePath))
                    lock (Gate)
                        foreach (var kv in ParseValues(File.ReadAllText(FilePath))) Values[kv.Key] = kv.Value;
            }
            catch { /* повреждённый файл — стартуем с настроек по умолчанию */ }

            StatsService.Load();
            StatsService.Hit("launches");
            if (Bool("colors.randomAccentOnLaunch"))
                lock (Gate) Values["ui.accent"] = Ui.Palette[Random.Shared.Next(Ui.Palette.Length)];
        }
        ThemeEngine.Attach();
        ThemeEngine.Apply();
        RuntimeEffects.Apply();
    }

    // ---------- чтение ----------
    public static object? GetRaw(string key)
    {
        if (!_loaded) Load();
        lock (Gate)
        {
            if (Values.TryGetValue(key, out var v)) return v;
        }
        return SettingsCatalog.ByKey.TryGetValue(key, out var d) ? d.Default : null;
    }
    public static bool Bool(string key) => GetRaw(key) is bool b && b;
    public static double Num(string key) => GetRaw(key) is double d ? d : 0;
    public static int Int(string key) => (int)Math.Round(Num(key));
    public static string Str(string key) => GetRaw(key)?.ToString() ?? "";

    // ---------- запись ----------
    public static void Set(string key, object value)
    {
        if (!SettingsCatalog.ByKey.TryGetValue(key, out var d) || d.Kind == SettingKind.Button) return;

        if (value is double dv)
        {
            double step = d.Step <= 0 ? 1 : d.Step;
            dv = d.Min + Math.Round((Math.Clamp(dv, d.Min, d.Max) - d.Min) / step) * step;
            value = Math.Round(dv, 4);
        }
        if (d.Kind == SettingKind.Choice && (value is not string s || d.Options == null || !d.Options.Contains(s))) return;
        if (Equals(GetRaw(key), value)) return;

        lock (Gate)
        {
            if (Equals(value, d.Default)) Values.Remove(key); else Values[key] = value;
        }
        StatsService.Hit("settingsChanged");
        Changed?.Invoke(key);
        ThemeEngine.Apply();
        RuntimeEffects.Apply();
        QueueSave();
    }

    public static bool IsModified(string key) { lock (Gate) return Values.ContainsKey(key); }

    public static int ModifiedCount(string? category = null)
    {
        lock (Gate)
        {
            if (category == null) return Values.Count;
            return Values.Keys.Count(k => SettingsCatalog.ByKey.TryGetValue(k, out var d) && d.Category == category);
        }
    }

    public static void ResetKeys(IEnumerable<string> keys)
    {
        lock (Gate) foreach (var k in keys) Values.Remove(k);
        AfterBulkChange();
    }

    public static void ResetCategory(string id) =>
        ResetKeys(SettingsCatalog.All.Where(d => d.Category == id).Select(d => d.Key).ToList());

    public static void ResetCategories(IEnumerable<string> ids)
    {
        var set = ids.ToHashSet();
        ResetKeys(SettingsCatalog.All.Where(d => set.Contains(d.Category)).Select(d => d.Key).ToList());
    }

    public static void ResetAll()
    {
        lock (Gate) Values.Clear();
        AfterBulkChange();
    }

    static void AfterBulkChange()
    {
        Changed?.Invoke("*");
        ThemeEngine.Apply();
        RuntimeEffects.Apply();
        QueueSave();
    }

    // ---------- экспорт / импорт ----------
    public static string ExportJson() { lock (Gate) return Serialize(); }

    public static bool Import(string json)
    {
        try
        {
            var parsed = ParseValues(json);
            if (parsed.Count == 0 && !json.Contains("VersionHunterX", StringComparison.OrdinalIgnoreCase)) return false;
            lock (Gate)
            {
                Values.Clear();
                foreach (var kv in parsed) Values[kv.Key] = kv.Value;
            }
            AfterBulkChange();
            return true;
        }
        catch { return false; }
    }

    // ---------- сохранение ----------
    static void QueueSave()
    {
        _saveCts?.Cancel();
        var cts = _saveCts = new CancellationTokenSource();
        Task.Run(async () =>
        {
            try { await Task.Delay(400, cts.Token); SaveNow(); }
            catch (OperationCanceledException) { }
        });
    }

    public static void SaveNow()
    {
        try
        {
            string json;
            lock (Gate) json = Serialize();
            File.WriteAllText(FilePath, json);
            if (Bool("adv.autoBackup")) File.WriteAllText(BackupPath, json);
        }
        catch { }
    }

    static string Serialize()
    {
        using var ms = new MemoryStream();
        var opts = new JsonWriterOptions { Indented = true, Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping };
        using (var w = new Utf8JsonWriter(ms, opts))
        {
            w.WriteStartObject();
            w.WriteString("app", "VersionHunterX");
            w.WriteNumber("schema", 2);
            w.WriteStartObject("values");
            foreach (var kv in Values.OrderBy(k => k.Key, StringComparer.Ordinal))
            {
                switch (kv.Value)
                {
                    case bool b: w.WriteBoolean(kv.Key, b); break;
                    case double d: w.WriteNumber(kv.Key, d); break;
                    default: w.WriteString(kv.Key, kv.Value.ToString()); break;
                }
            }
            w.WriteEndObject();
            w.WriteEndObject();
        }
        return Encoding.UTF8.GetString(ms.ToArray());
    }

    static Dictionary<string, object> ParseValues(string json)
    {
        var res = new Dictionary<string, object>();
        using var doc = JsonDocument.Parse(json);
        var root = doc.RootElement;
        if (root.ValueKind != JsonValueKind.Object) return res;
        var src = root.TryGetProperty("values", out var v) && v.ValueKind == JsonValueKind.Object ? v : root;
        foreach (var p in src.EnumerateObject())
        {
            if (!SettingsCatalog.ByKey.TryGetValue(p.Name, out var d)) continue;
            if (!TryConvert(d, p.Value, out var val)) continue;
            if (!Equals(val, d.Default)) res[p.Name] = val;
        }
        return res;
    }

    static bool TryConvert(SettingDef d, JsonElement e, out object val)
    {
        val = "";
        switch (d.Kind)
        {
            case SettingKind.Switch:
                if (e.ValueKind is JsonValueKind.True or JsonValueKind.False) { val = e.GetBoolean(); return true; }
                return false;
            case SettingKind.Slider:
                if (e.ValueKind == JsonValueKind.Number) { val = Math.Clamp(e.GetDouble(), d.Min, d.Max); return true; }
                return false;
            case SettingKind.Choice:
                if (e.ValueKind == JsonValueKind.String && d.Options != null && d.Options.Contains(e.GetString() ?? ""))
                { val = e.GetString()!; return true; }
                return false;
            case SettingKind.Button:
                return false;
            default:
                if (e.ValueKind == JsonValueKind.String) { val = e.GetString() ?? ""; return true; }
                return false;
        }
    }

    // ---------- служебное ----------
    public static void ClearHistory()
    {
        try
        {
            var f = Path.Combine(FileSystem.AppDataDirectory, "history.json");
            if (File.Exists(f)) File.Delete(f);
        }
        catch { }
    }

    public static void ClearCache()
    {
        try
        {
            var dir = new DirectoryInfo(FileSystem.CacheDirectory);
            foreach (var f in dir.GetFiles()) { try { f.Delete(); } catch { } }
            foreach (var d in dir.GetDirectories()) { try { d.Delete(true); } catch { } }
        }
        catch { }
    }
}
