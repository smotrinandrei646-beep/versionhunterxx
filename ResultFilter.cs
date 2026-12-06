namespace VersionHunterX;

public readonly record struct ResultInfo(
    string Name, string Owner, string Description, string Source,
    int Stars = 0, bool IsFork = false, bool IsArchived = false, bool IsPrerelease = false, bool HasApk = true,
    long SizeBytes = 0, DateTime? Updated = null, string? Abi = null, int? MinApi = null);

// Применяет настройки раздела «Фильтры» и «Поиск» к результатам.
// Использование:  var list = ResultFilter.Sort(ResultFilter.Apply(items, x => ToInfo(x)), x => ToInfo(x));
public static class ResultFilter
{
    static string[] List(string key) =>
        SettingsService.Str(key).Split(new[] { ',', ';', '\n' }, StringSplitOptions.RemoveEmptyEntries | StringSplitOptions.TrimEntries);

    public static bool Passes(in ResultInfo r)
    {
        if (!SourceManager.IsEnabled(r.Source)) return false;
        if (r.Stars < SettingsService.Int("filter.minStars")) return false;
        if (SettingsService.Bool("filter.hideForks") && r.IsFork) return false;
        if (SettingsService.Bool("filter.hideArchived") && r.IsArchived) return false;
        if (r.IsPrerelease && (SettingsService.Bool("filter.hidePrerelease") || SettingsService.Str("ver.channel") == "Стабильные")) return false;
        if (SettingsService.Bool("filter.hideNoApk") && !r.HasApk) return false;

        var hay = (r.Name + " " + r.Description).ToLowerInvariant();
        if (SettingsService.Bool("filter.hideMirrors") && hay.Contains("mirror of")) return false;

        var abi = SettingsService.Str("filter.abi");
        if (abi != "Любая" && !string.IsNullOrEmpty(r.Abi) && !r.Abi.Contains(abi, StringComparison.OrdinalIgnoreCase)) return false;

        if (SettingsService.Bool("filter.hideIncompatible") && r.MinApi is int min && min > SettingsService.Int("filter.deviceApi")) return false;

        double mb = r.SizeBytes / 1048576.0;
        int maxMb = SettingsService.Int("filter.maxSizeMb"), minMb = SettingsService.Int("filter.minSizeMb");
        if (maxMb > 0 && r.SizeBytes > 0 && mb > maxMb) return false;
        if (minMb > 0 && r.SizeBytes > 0 && mb < minMb) return false;

        int days = SettingsService.Int("filter.updatedDays");
        if (days > 0 && r.Updated is DateTime up && (DateTime.UtcNow - up).TotalDays > days) return false;

        if (List("filter.blockedWords").Any(w => hay.Contains(w.ToLowerInvariant()))) return false;
        var required = List("filter.requiredWords");
        if (required.Length > 0 && !required.Any(w => hay.Contains(w.ToLowerInvariant()))) return false;

        var full = $"{r.Owner}/{r.Name}";
        if (List("filter.blockedRepos").Any(b => b.Equals(full, StringComparison.OrdinalIgnoreCase))) return false;
        if (SettingsService.Bool("filter.onlyTrusted") && !List("filter.trustedOwners").Any(o => o.Equals(r.Owner, StringComparison.OrdinalIgnoreCase))) return false;
        return true;
    }

    public static IEnumerable<T> Apply<T>(IEnumerable<T> items, Func<T, ResultInfo> info)
    {
        var kept = new List<T>();
        var seen = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        int blocked = 0;
        foreach (var it in items)
        {
            var i = info(it);
            if (!Passes(i)) { blocked++; continue; }
            if (SettingsService.Bool("filter.hideDuplicates") && !seen.Add($"{i.Owner}/{i.Name}")) { blocked++; continue; }
            kept.Add(it);
        }
        if (blocked > 0) StatsService.Hit("blocked", blocked);
        return kept;
    }

    public static IEnumerable<T> Sort<T>(IEnumerable<T> items, Func<T, ResultInfo> info)
    {
        var mode = SettingsService.Str("search.sort");
        bool reverse = SettingsService.Bool("search.reverse");
        if (mode == "Релевантность") return reverse ? items.Reverse() : items;

        bool naturalDesc = mode != "Имя А–Я";
        bool desc = naturalDesc ^ reverse;
        Func<T, IComparable> key = mode switch
        {
            "Новые" => x => info(x).Updated ?? DateTime.MinValue,
            "Звёзды" => x => info(x).Stars,
            "Размер" => x => info(x).SizeBytes,
            _ => x => info(x).Name.ToLowerInvariant()
        };
        return desc ? items.OrderByDescending(key) : items.OrderBy(key);
    }

    public static int PageSize => SettingsService.Int("search.perPage");
}
