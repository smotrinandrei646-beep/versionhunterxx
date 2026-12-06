using System.Net;
using System.Net.Http.Headers;

namespace VersionHunterX;

// HTTP-клиент и проверки сети по настройкам раздела «Сеть и кэш».
public static class NetworkConfig
{
    public static HttpClient CreateHttpClient(string? bearerToken = null)
    {
        var handler = new HttpClientHandler();
        if (SettingsService.Bool("net.compression")) handler.AutomaticDecompression = DecompressionMethods.All;

        var proxy = SettingsService.Str("net.proxy").Trim();
        if (proxy.Length > 0)
        {
            try { handler.Proxy = new WebProxy(proxy.Contains("://") ? proxy : "http://" + proxy); handler.UseProxy = true; }
            catch { }
        }

        var client = new HttpClient(handler) { Timeout = TimeSpan.FromSeconds(Math.Max(5, SettingsService.Num("net.timeoutSec"))) };
        var ua = SettingsService.Str("net.userAgent");
        client.DefaultRequestHeaders.UserAgent.TryParseAdd(string.IsNullOrWhiteSpace(ua) ? "VersionHunterX/2.0" : ua);
        if (!string.IsNullOrWhiteSpace(bearerToken))
            client.DefaultRequestHeaders.Authorization = new AuthenticationHeaderValue("Bearer", bearerToken);
        return client;
    }

    public static bool IsOffline => SettingsService.Bool("net.offlineMode");

    public static bool IsOnWifi() =>
        Connectivity.Current.ConnectionProfiles.Contains(ConnectionProfile.WiFi) ||
        Connectivity.Current.ConnectionProfiles.Contains(ConnectionProfile.Ethernet);

    public static bool UrlAllowed(string url) =>
        !(SettingsService.Bool("sec.requireHttps") && url.StartsWith("http://", StringComparison.OrdinalIgnoreCase));

    // Можно ли сейчас скачивать? reason — что показать пользователю.
    public static bool CanDownload(out string reason)
    {
        reason = "";
        if (IsOffline) { reason = "Включён офлайн-режим"; return false; }
        if (Connectivity.Current.NetworkAccess != NetworkAccess.Internet) { reason = "Нет подключения к интернету"; return false; }
        if (SettingsService.Bool("dl.wifiOnly") && !IsOnWifi()) { reason = "Загрузка разрешена только по Wi-Fi"; return false; }
        return true;
    }

    public static bool InQuietHours()
    {
        if (!SettingsService.Bool("upd.quietHours")) return false;
        int from = SettingsService.Int("upd.quietFrom"), to = SettingsService.Int("upd.quietTo"), now = DateTime.Now.Hour;
        return from == to ? false : from < to ? now >= from && now < to : now >= from || now < to;
    }

    public static TimeSpan? UpdateInterval() => SettingsService.Str("upd.interval") switch
    {
        "Каждые 3 часа" => TimeSpan.FromHours(3),
        "Каждые 6 часов" => TimeSpan.FromHours(6),
        "Каждые 12 часов" => TimeSpan.FromHours(12),
        "Раз в сутки" => TimeSpan.FromDays(1),
        "Раз в неделю" => TimeSpan.FromDays(7),
        _ => null
    };
}
