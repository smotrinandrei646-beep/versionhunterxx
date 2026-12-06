using System.Security.Cryptography;
using System.Text;

namespace VersionHunterX;

// PIN-блокировка. Хранится только соль и SHA-256 хэш — в SecureStorage (Android Keystore).
// Подключение: в App.CreateWindow →  var w = base.CreateWindow(s); AppLockService.Attach(w); return w;
public static class AppLockService
{
    const string HashKey = "vhx_pin_hash", SaltKey = "vhx_pin_salt", LenKey = "vhx_pin_len";
    static bool _showing;
    static DateTime _leftAt = DateTime.MinValue;

    // Ставь true перед системными диалогами (выбор файла, «Поделиться»), чтобы не блокировать при возврате
    public static bool SuppressNext { get; set; }

    public static void Attach(Window window)
    {
        window.Stopped += (_, _) => _leftAt = DateTime.UtcNow;
        window.Resumed += async (_, _) => await EnsureUnlockedAsync();
        window.Created += async (_, _) => await EnsureUnlockedAsync(true);
    }

    static TimeSpan Timeout() => SettingsService.Str("priv.lockTimeout") switch
    {
        "30 секунд" => TimeSpan.FromSeconds(30),
        "1 минута" => TimeSpan.FromMinutes(1),
        "5 минут" => TimeSpan.FromMinutes(5),
        "15 минут" => TimeSpan.FromMinutes(15),
        _ => TimeSpan.Zero
    };

    public static async Task<bool> HasPinAsync()
    {
        try { return !string.IsNullOrEmpty(await SecureStorage.Default.GetAsync(HashKey)); }
        catch { return false; }
    }

    static async Task<int> LengthAsync()
    {
        try { return int.TryParse(await SecureStorage.Default.GetAsync(LenKey), out var n) ? n : 4; }
        catch { return 4; }
    }

    static string Hash(string salt, string pin) =>
        Convert.ToBase64String(SHA256.HashData(Encoding.UTF8.GetBytes(salt + ":" + pin)));

    public static async Task SetPinAsync(string pin)
    {
        var salt = Convert.ToBase64String(RandomNumberGenerator.GetBytes(16));
        await SecureStorage.Default.SetAsync(SaltKey, salt);
        await SecureStorage.Default.SetAsync(HashKey, Hash(salt, pin));
        await SecureStorage.Default.SetAsync(LenKey, pin.Length.ToString());
    }

    public static async Task<bool> VerifyAsync(string pin)
    {
        try
        {
            var salt = await SecureStorage.Default.GetAsync(SaltKey);
            var hash = await SecureStorage.Default.GetAsync(HashKey);
            return salt != null && hash != null && CryptographicOperations.FixedTimeEquals(
                Encoding.UTF8.GetBytes(Hash(salt, pin)), Encoding.UTF8.GetBytes(hash));
        }
        catch { return false; }
    }

    public static Task RemovePinAsync()
    {
        SecureStorage.Default.Remove(HashKey);
        SecureStorage.Default.Remove(SaltKey);
        SecureStorage.Default.Remove(LenKey);
        return Task.CompletedTask;
    }

    public static async Task EnsureUnlockedAsync(bool launch = false)
    {
        if (SuppressNext) { SuppressNext = false; return; }
        if (_showing || !SettingsService.Bool("priv.lockEnabled") || !await HasPinAsync()) return;
        if (!launch && DateTime.UtcNow - _leftAt < Timeout()) return;
        if (launch) await Task.Delay(400);

        var nav = Shell.Current?.Navigation ?? Application.Current?.Windows.FirstOrDefault()?.Page?.Navigation;
        if (nav == null) return;

        _showing = true;
        try
        {
            var tcs = new TaskCompletionSource<bool>();
            await nav.PushModalAsync(new LockPage(LockMode.Unlock, tcs, await LengthAsync()), false);
            await tcs.Task;
        }
        finally { _showing = false; }
    }

    public static async Task SetPinFlowAsync(Page host)
    {
        int len = SettingsService.Str("priv.pinLength") == "6" ? 6 : 4;
        var tcs = new TaskCompletionSource<bool>();
        await host.Navigation.PushModalAsync(new LockPage(LockMode.SetNew, tcs, len), false);
        if (await tcs.Task) Feedback.Toast("PIN установлен");
    }
}
