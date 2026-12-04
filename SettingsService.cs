using System.Text.Json;

namespace VersionHunterX;

public static class SettingsService
{
    static readonly string FilePath = Path.Combine(FileSystem.AppDataDirectory, "settings.json");
    static readonly JsonSerializerOptions Json = new() { WriteIndented = true };

    public static AppSettings Current { get; private set; } = new();

    public static readonly string[] Themes = { "Системная", "Светлая", "Тёмная", "AMOLED" };
    public static readonly string[] StartPages = { "Поиск", "Избранное", "История" };
    public static readonly string[] Languages = { "Русский", "English" };
    public static readonly string[] Sorts = { "Релевантность", "Новые", "Звёзды", "Размер" };
    public static readonly string[] Abis = { "Любая", "arm64-v8a", "armeabi-v7a", "x86_64" };
    public static readonly string[] Intervals = { "Выкл", "Каждые 6 часов", "Каждые 12 часов", "Раз в сутки" };
    public static readonly string[] AccentPresets =
    {
        "#6750A4", "#E53935", "#D81B60", "#8E24AA", "#3949AB", "#1E88E5",
        "#00ACC1", "#00897B", "#43A047", "#FDD835", "#FB8C00", "#6D4C41"
    };

    public static void Load()
    {
        try
        {
            if (File.Exists(FilePath))
                Current = JsonSerializer.Deserialize<AppSettings>(File.ReadAllText(FilePath)) ?? new AppSettings();
        }
        catch { Current = new AppSettings(); }

        Current.PropertyChanged += (_, _) => { Save(); Apply(); };
        Apply();
    }

    public static void Save()
    {
        try { File.WriteAllText(FilePath, JsonSerializer.Serialize(Current, Json)); } catch { }
    }

    // Применяет тему и ресурсы. На страницах используй {DynamicResource Primary}, PageBg, CardRadius, FontScale.
    public static void Apply()
    {
        var app = Application.Current;
        if (app == null) return;

        app.UserAppTheme = Current.Theme switch
        {
            "Светлая" => AppTheme.Light,
            "Тёмная" or "AMOLED" => AppTheme.Dark,
            _ => AppTheme.Unspecified
        };

        Color accent;
        try { accent = Color.FromArgb(Current.AccentColor); } catch { accent = Color.FromArgb("#6750A4"); }

        app.Resources["Primary"] = accent;
        app.Resources["AccentColor"] = accent;
        app.Resources["CardRadius"] = new CornerRadius(Current.CardRadius);
        app.Resources["CardRadiusValue"] = Current.CardRadius;
        app.Resources["FontScale"] = Current.FontScale;
        app.Resources["BaseFontSize"] = 14 * Current.FontScale;
        app.Resources["TitleFontSize"] = 22 * Current.FontScale;
        app.Resources["ListSpacing"] = Current.CompactMode ? 4.0 : 12.0;
        app.Resources["CardPadding"] = new Thickness(Current.CompactMode ? 8 : 16);
        app.Resources["PageBg"] = Current.Theme == "AMOLED" ? Colors.Black : null!;
    }

    public static string Export() => JsonSerializer.Serialize(Current, Json);

    public static bool Import(string json)
    {
        try
        {
            var s = JsonSerializer.Deserialize<AppSettings>(json);
            if (s == null) return false;
            CopyInto(s);
            return true;
        }
        catch { return false; }
    }

    public static void Reset() => CopyInto(new AppSettings());

    static void CopyInto(AppSettings src)
    {
        foreach (var p in typeof(AppSettings).GetProperties().Where(p => p.CanRead && p.CanWrite))
            p.SetValue(Current, p.GetValue(src));
    }

    public static void ClearHistory()
    {
        try
        {
            var f = Path.Combine(FileSystem.AppDataDirectory, "history.json");
            if (File.Exists(f)) File.Delete(f);
        }
        catch { }
    }
}
