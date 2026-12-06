namespace VersionHunterX;

public sealed record SourceInfo(string Id, string Title, string SettingKey, string ColorHex);

// Список источников, их порядок, включение и временное отключение «падающих» источников.
public static class SourceManager
{
    public static readonly SourceInfo[] All =
    {
        new("github", "GitHub", "src.github", "#24292F"),
        new("codeberg", "Codeberg", "src.codeberg", "#2185D0"),
        new("gitcode", "GitCode", "src.gitcode", "#C71D23"),
        new("fdroid", "F-Droid", "src.fdroid", "#1976D2"),
        new("gitlab", "GitLab", "src.gitlab", "#FC6D26"),
    };

    static readonly Dictionary<string, int> Failures = new();
    static readonly HashSet<string> Tripped = new();

    public static SourceInfo? Find(string idOrTitle) =>
        All.FirstOrDefault(s => s.Id.Equals(idOrTitle, StringComparison.OrdinalIgnoreCase) || s.Title.Equals(idOrTitle, StringComparison.OrdinalIgnoreCase));

    public static bool IsEnabled(string idOrTitle)
    {
        var s = Find(idOrTitle);
        if (s == null) return true;
        return SettingsService.Bool(s.SettingKey) && !Tripped.Contains(s.Id);
    }

    // Включённые источники, приоритетный — первым
    public static List<SourceInfo> Enabled()
    {
        var first = SettingsService.Str("src.priority");
        return All.Where(s => IsEnabled(s.Id)).OrderByDescending(s => s.Title == first).ToList();
    }

    public static int TimeoutSeconds => SettingsService.Int("src.timeoutSec");
    public static int MaxParallel => SettingsService.Bool("src.parallel") ? SettingsService.Int("src.maxParallel") : 1;

    public static void ReportSuccess(string id) { Failures.Remove(id); }

    public static void ReportFailure(string id)
    {
        if (!SettingsService.Bool("src.autoDisableFailing")) return;
        Failures[id] = Failures.GetValueOrDefault(id) + 1;
        if (Failures[id] >= SettingsService.Int("src.failThreshold")) Tripped.Add(id);
    }

    public static void ResetFailures() { Failures.Clear(); Tripped.Clear(); }

    public static string Token(string id) => id switch
    {
        "github" => SettingsService.Str("src.githubToken"),
        "gitlab" => SettingsService.Str("src.gitlabToken"),
        "codeberg" => SettingsService.Str("src.codebergToken"),
        _ => ""
    };
}
