using System.ComponentModel;
using System.Runtime.CompilerServices;

namespace VersionHunterX;

// Все настройки приложения. Хранятся в settings.json (AppDataDirectory).
public class AppSettings : INotifyPropertyChanged
{
    public event PropertyChangedEventHandler? PropertyChanged;
    void Set<T>(ref T field, T value, [CallerMemberName] string? name = null)
    {
        if (EqualityComparer<T>.Default.Equals(field, value)) return;
        field = value;
        PropertyChanged?.Invoke(this, new PropertyChangedEventArgs(name));
    }

    // ---------- Внешний вид ----------
    string _theme = "Системная";            // Системная / Светлая / Тёмная / AMOLED
    public string Theme { get => _theme; set => Set(ref _theme, value); }

    string _accent = "#6750A4";
    public string AccentColor { get => _accent; set => Set(ref _accent, value); }

    double _radius = 16;
    public double CardRadius { get => _radius; set => Set(ref _radius, Math.Round(value)); }

    double _font = 1.0;
    public double FontScale { get => _font; set => Set(ref _font, Math.Round(value, 2)); }

    bool _compact;
    public bool CompactMode { get => _compact; set => Set(ref _compact, value); }

    bool _showIcons = true;
    public bool ShowAppIcons { get => _showIcons; set => Set(ref _showIcons, value); }

    string _startPage = "Поиск";            // Поиск / Избранное / История
    public string StartPage { get => _startPage; set => Set(ref _startPage, value); }

    string _lang = "Русский";
    public string Language { get => _lang; set => Set(ref _lang, value); }

    // ---------- Источники ----------
    bool _gh = true;  public bool UseGitHub   { get => _gh; set => Set(ref _gh, value); }
    bool _cb = true;  public bool UseCodeberg { get => _cb; set => Set(ref _cb, value); }
    bool _gc = true;  public bool UseGitCode  { get => _gc; set => Set(ref _gc, value); }
    bool _fd = true;  public bool UseFDroid   { get => _fd; set => Set(ref _fd, value); }
    bool _gl = true;  public bool UseGitLab   { get => _gl; set => Set(ref _gl, value); }

    string _token = "";
    public string GitHubToken { get => _token; set => Set(ref _token, value); }

    // ---------- Поиск и фильтры ----------
    string _sort = "Релевантность";         // Релевантность / Новые / Звёзды / Размер
    public string SortOrder { get => _sort; set => Set(ref _sort, value); }

    double _perPage = 30;
    public double ResultsPerPage { get => _perPage; set => Set(ref _perPage, Math.Round(value)); }

    bool _pre;
    public bool IncludePrereleases { get => _pre; set => Set(ref _pre, value); }

    string _abi = "Любая";                  // Любая / arm64-v8a / armeabi-v7a / x86_64
    public string Architecture { get => _abi; set => Set(ref _abi, value); }

    double _minSdk = 21;
    public double MinAndroidApi { get => _minSdk; set => Set(ref _minSdk, Math.Round(value)); }

    bool _hideForks = true;
    public bool HideForks { get => _hideForks; set => Set(ref _hideForks, value); }

    // ---------- Безопасность ----------
    bool _vt = true;
    public bool AutoVirusTotal { get => _vt; set => Set(ref _vt, value); }

    bool _sha = true;
    public bool AutoSha256 { get => _sha; set => Set(ref _sha, value); }

    bool _warn = true;
    public bool WarnUnverified { get => _warn; set => Set(ref _warn, value); }

    string _vtKey = "";
    public string VirusTotalKey { get => _vtKey; set => Set(ref _vtKey, value); }

    // ---------- Загрузки ----------
    bool _wifi;
    public bool WifiOnly { get => _wifi; set => Set(ref _wifi, value); }

    bool _confirm = true;
    public bool ConfirmBeforeDownload { get => _confirm; set => Set(ref _confirm, value); }

    bool _autoInstall;
    public bool OfferInstallAfterDownload { get => _autoInstall; set => Set(ref _autoInstall, value); }

    // ---------- Обновления и уведомления ----------
    bool _notify = true;
    public bool Notifications { get => _notify; set => Set(ref _notify, value); }

    string _interval = "Каждые 12 часов";   // Выкл / Каждые 6 часов / Каждые 12 часов / Раз в сутки
    public string UpdateCheckInterval { get => _interval; set => Set(ref _interval, value); }

    // ---------- История и прочее ----------
    double _historyLimit = 100;
    public double HistoryLimit { get => _historyLimit; set => Set(ref _historyLimit, Math.Round(value)); }

    bool _haptic = true;
    public bool Haptics { get => _haptic; set => Set(ref _haptic, value); }

    bool _saveHistory = true;
    public bool SaveHistory { get => _saveHistory; set => Set(ref _saveHistory, value); }
}
