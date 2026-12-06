namespace VersionHunterX;

// Готовые стили одним нажатием. Сначала сбрасываются разделы оформления, затем применяются значения пресета.
public static class ThemePresets
{
    static readonly string[] VisualCategories = { "ui", "colors", "font", "card", "anim" };

    public static readonly Dictionary<string, (string Key, object Value)[]> All = new()
    {
        ["Классика"] = Array.Empty<(string, object)>(),
        ["🌌 Киберпанк"] = new (string, object)[]
        {
            ("ui.theme", "AMOLED"), ("ui.accent", "#00E5FF"), ("colors.gradientEnd", "#D500F9"), ("ui.cornerRadius", 4.0),
            ("font.family", "Monospace"), ("font.uppercaseTitles", true), ("ui.borders", true), ("ui.borderWidth", 1.0),
            ("colors.surfaceTint", 10.0), ("card.elevation", 0.0), ("colors.badgeStyle", "Контур")
        },
        ["🌸 Сакура"] = new (string, object)[]
        {
            ("ui.theme", "Светлая"), ("ui.accent", "#D81B60"), ("colors.gradientEnd", "#FF8A65"), ("ui.cornerRadius", 28.0),
            ("font.family", "Sans-serif Medium"), ("ui.density", "Комфортная"), ("colors.surfaceTint", 35.0)
        },
        ["🟢 Матрица"] = new (string, object)[]
        {
            ("ui.theme", "AMOLED"), ("ui.accent", "#00E676"), ("colors.gradientEnd", "#1B5E20"), ("font.family", "Monospace"),
            ("ui.borders", true), ("ui.cornerRadius", 0.0), ("ui.density", "Компактная"), ("colors.badgeStyle", "Только текст")
        },
        ["⚪ Минимализм"] = new (string, object)[]
        {
            ("ui.theme", "Светлая"), ("ui.accent", "#424242"), ("colors.gradientHeader", false), ("ui.cornerRadius", 8.0),
            ("card.elevation", 0.0), ("ui.shadows", false), ("ui.density", "Компактная"), ("anim.enabled", false),
            ("card.showLicense", false), ("colors.surfaceTint", 0.0)
        },
        ["🌇 Закат"] = new (string, object)[]
        {
            ("ui.theme", "Тёмная"), ("ui.accent", "#FF7043"), ("colors.gradientEnd", "#AB47BC"), ("ui.cornerRadius", 24.0),
            ("colors.surfaceTint", 40.0)
        },
        ["🌊 Океан"] = new (string, object)[]
        {
            ("ui.theme", "Тёмная"), ("ui.accent", "#29B6F6"), ("colors.gradientEnd", "#00897B"), ("ui.cornerRadius", 20.0),
            ("colors.surfaceTint", 45.0)
        },
        ["♿ Крупно и чётко"] = new (string, object)[]
        {
            ("ui.theme", "Светлая"), ("ui.accent", "#1565C0"), ("colors.contrast", "Максимальный"), ("ui.fontScale", 1.4),
            ("ui.density", "Комфортная"), ("a11y.highContrast", true), ("a11y.boldText", true), ("a11y.largeTouch", true),
            ("anim.reduceMotion", true)
        },
        ["🛡 Параноик"] = new (string, object)[]
        {
            ("sec.vtAuto", true), ("sec.vtBlockDownload", true), ("sec.requireHttps", true), ("sec.warnPermissions", true),
            ("sec.warnUnverified", true), ("dl.confirm", true), ("dl.verifyAfter", true), ("priv.hidePreviews", true),
            ("priv.incognito", true), ("filter.hideNoApk", true), ("filter.hideForks", true)
        },
        ["📉 Экономия трафика"] = new (string, object)[]
        {
            ("net.lowDataMode", true), ("dl.wifiOnly", true), ("upd.wifiOnly", true), ("card.thumbnail", "Нет"),
            ("ui.showAppIcons", false), ("search.perPage", 20.0), ("net.cacheTtlMin", 720.0), ("anim.skeleton", false)
        },
    };

    public static void Apply(string name)
    {
        if (!All.TryGetValue(name, out var items)) return;
        SettingsService.ResetCategories(VisualCategories);
        foreach (var (key, value) in items) SettingsService.Set(key, value);
        Feedback.Tap();
    }
}
