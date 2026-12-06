namespace VersionHunterX;

// Имена файлов и папка загрузок по настройкам раздела «Загрузки».
public static class DownloadNamer
{
    public static string BuildFileName(string name, string version, string abi, string source, string? sha256 = null)
    {
        var t = SettingsService.Str("dl.nameTemplate");
        if (string.IsNullOrWhiteSpace(t)) t = "{name}_{version}";
        t = t.Replace("{name}", name).Replace("{version}", version).Replace("{abi}", abi)
             .Replace("{source}", source).Replace("{date}", DateTime.Now.ToString("yyyy-MM-dd"))
             .Replace("{sha8}", string.IsNullOrEmpty(sha256) ? "" : sha256[..Math.Min(8, sha256.Length)]);

        foreach (var ch in Path.GetInvalidFileNameChars()) t = t.Replace(ch, '_');
        t = string.Join("_", t.Split(' ', StringSplitOptions.RemoveEmptyEntries)).Trim('_', '.', '-');
        if (t.Length == 0) t = "app";

        t = SettingsService.Str("dl.nameCase") switch
        {
            "нижний регистр" => t.ToLowerInvariant(),
            "ВЕРХНИЙ РЕГИСТР" => t.ToUpperInvariant(),
            _ => t
        };
        return t.EndsWith(".apk", StringComparison.OrdinalIgnoreCase) ? t : t + ".apk";
    }

    public static string TargetDirectory(string source)
    {
        string dir = Path.Combine(FileSystem.AppDataDirectory, "downloads");
        var pref = SettingsService.Str("dl.folder");
#if ANDROID
        try
        {
            if (pref == "Загрузки")
                dir = Android.OS.Environment.GetExternalStoragePublicDirectory(Android.OS.Environment.DirectoryDownloads)?.AbsolutePath ?? dir;
            else if (pref == "Документы")
                dir = Android.OS.Environment.GetExternalStoragePublicDirectory(Android.OS.Environment.DirectoryDocuments)?.AbsolutePath ?? dir;
        }
        catch { }
#endif
        if (SettingsService.Bool("dl.subfolderBySource")) dir = Path.Combine(dir, source);
        try { Directory.CreateDirectory(dir); }
        catch { dir = Path.Combine(FileSystem.AppDataDirectory, "downloads"); Directory.CreateDirectory(dir); }
        return dir;
    }

    // Не перезаписывает существующие файлы: app.apk → app (1).apk
    public static string UniquePath(string dir, string fileName)
    {
        var path = Path.Combine(dir, fileName);
        if (!File.Exists(path)) return path;
        var stem = Path.GetFileNameWithoutExtension(fileName);
        var ext = Path.GetExtension(fileName);
        for (int i = 1; i < 1000; i++)
        {
            path = Path.Combine(dir, $"{stem} ({i}){ext}");
            if (!File.Exists(path)) return path;
        }
        return path;
    }

    // Автоочистка по настройкам (dl.keepLast, dl.autoCleanDays)
    public static void Cleanup(string dir)
    {
        try
        {
            var files = new DirectoryInfo(dir).GetFiles("*.apk").OrderByDescending(f => f.LastWriteTimeUtc).ToList();
            int keep = SettingsService.Int("dl.keepLast"), days = SettingsService.Int("dl.autoCleanDays");
            for (int i = 0; i < files.Count; i++)
            {
                bool tooMany = keep > 0 && i >= keep;
                bool tooOld = days > 0 && (DateTime.UtcNow - files[i].LastWriteTimeUtc).TotalDays > days;
                if (tooMany || tooOld) { try { files[i].Delete(); } catch { } }
            }
        }
        catch { }
    }
}
