using Microsoft.Maui.Controls.Shapes;

namespace VersionHunterX;

// Превращает настройки в динамические ресурсы приложения.
// На своих страницах используй {DynamicResource ...}: Primary, OnPrimary, PrimaryContainer, PageBg, CardBg,
// TextPrimary, TextSecondary, Outline, Success, Warning, Danger, StarColor, HeaderBrush, CardRadius,
// BaseFontSize, TitleFontSize, SmallFontSize, AppFont, LineSpacing, ListSpacing, CardPadding, MinTouch.
public static class ThemeEngine
{
    static bool _attached;
    public static bool IsDark { get; private set; }

    public static void Attach()
    {
        if (_attached || Application.Current == null) return;
        _attached = true;
        Application.Current.RequestedThemeChanged += (_, _) => Apply();
    }

    public static void Apply()
    {
        var app = Application.Current;
        if (app == null) return;

        string theme = SettingsService.Str("ui.theme");
        app.UserAppTheme = theme switch
        {
            "Светлая" => AppTheme.Light,
            "Тёмная" or "AMOLED" => AppTheme.Dark,
            _ => AppTheme.Unspecified
        };
        bool dark = theme switch
        {
            "Светлая" => false,
            "Тёмная" or "AMOLED" => true,
            _ => app.RequestedTheme == AppTheme.Dark
        };
        bool amoled = theme == "AMOLED";
        IsDark = dark;

        var accent = Ui.C(SettingsService.Str("ui.accent"), Color.FromArgb("#6750A4"));
        double h = accent.GetHue(), s = accent.GetSaturation(), l = accent.GetLuminosity();

        double hs = SettingsService.Bool("ui.dynamicTint") ? Math.Max(0.02, SettingsService.Num("colors.surfaceTint") / 100.0 * 0.5) : 0.0;
        int contrast = Array.IndexOf(new[] { "Обычный", "Повышенный", "Максимальный" }, SettingsService.Str("colors.contrast"));
        if (contrast < 0) contrast = 0;
        if (SettingsService.Bool("a11y.highContrast")) contrast = 2;

        Color primary = dark ? Color.FromHsla(h, Math.Min(1, s), Math.Max(l, 0.72)) : accent;
        Color onPrimary = primary.GetLuminosity() > 0.6 ? Colors.Black : Colors.White;
        Color container = dark ? Color.FromHsla(h, Math.Min(1, s * 0.6), 0.24) : Color.FromHsla(h, Math.Min(1, s * 0.8), 0.90);
        Color pageBg = amoled ? Colors.Black : Color.FromHsla(h, hs, dark ? 0.08 : 0.98);
        Color cardBg = Color.FromHsla(h, hs, amoled ? 0.07 : dark ? 0.14 : 0.94);
        Color text = dark ? Color.FromHsla(h, hs * 0.5, contrast >= 2 ? 1.0 : 0.93) : Color.FromHsla(h, hs * 0.5, contrast >= 2 ? 0.0 : 0.10);
        Color text2 = dark ? Color.FromHsla(h, hs * 0.5, contrast >= 1 ? 0.82 : 0.68) : Color.FromHsla(h, hs * 0.5, contrast >= 1 ? 0.25 : 0.38);
        Color outline = dark ? Color.FromHsla(h, hs, contrast >= 1 ? 0.55 : 0.28) : Color.FromHsla(h, hs, contrast >= 1 ? 0.45 : 0.82);

        var r = app.Resources;
        r["Primary"] = primary;
        r["AccentColor"] = primary;
        r["OnPrimary"] = onPrimary;
        r["PrimaryContainer"] = container;
        r["PageBg"] = pageBg;
        r["CardBg"] = cardBg;
        r["TextPrimary"] = text;
        r["TextSecondary"] = text2;
        r["Outline"] = outline;
        r["Success"] = Ui.C(SettingsService.Str("colors.success"), Colors.Green);
        r["Warning"] = Ui.C(SettingsService.Str("colors.warning"), Colors.Orange);
        r["Danger"] = Ui.C(SettingsService.Str("colors.danger"), Colors.Red);
        r["StarColor"] = Ui.C(SettingsService.Str("colors.star"), Colors.Gold);

        var end = Ui.C(SettingsService.Str("colors.gradientEnd"), primary);
        r["HeaderBrush"] = SettingsService.Bool("colors.gradientHeader")
            ? new LinearGradientBrush(new GradientStopCollection { new GradientStop(primary, 0f), new GradientStop(end, 1f) }, new Point(0, 0), new Point(1, 1))
            : new SolidColorBrush(primary);

        bool borders = SettingsService.Bool("ui.borders");
        r["CardStroke"] = new SolidColorBrush(borders ? outline : Colors.Transparent);
        r["CardStrokeWidth"] = borders ? SettingsService.Num("ui.borderWidth") : 0.0;
        double radius = SettingsService.Num("ui.cornerRadius");
        r["CardRadius"] = new CornerRadius(radius);
        r["CardRadiusValue"] = radius;

        var (list, pad, row) = SettingsService.Str("ui.density") switch
        {
            "Комфортная" => (16.0, 20.0, 64.0),
            "Компактная" => (6.0, 10.0, 44.0),
            "Ультра-компактная" => (2.0, 6.0, 36.0),
            _ => (12.0, 16.0, 54.0)
        };
        r["ListSpacing"] = list + SettingsService.Num("card.spacing") - 10;
        r["CardPadding"] = new Thickness(pad);
        r["RowHeight"] = row;

        double fs = SettingsService.Num("ui.fontScale");
        r["BaseFontSize"] = 14 * fs;
        r["TitleFontSize"] = 22 * fs * SettingsService.Num("font.titleScale");
        r["SmallFontSize"] = 14 * fs * SettingsService.Num("font.descScale");
        r["LineSpacing"] = SettingsService.Num("font.lineSpacing");
        r["LetterSpacing"] = SettingsService.Num("font.letterSpacing");
        r["AppFont"] = SettingsService.Str("font.family") switch
        {
            "Sans-serif" => "sans-serif",
            "Sans-serif Light" => "sans-serif-light",
            "Sans-serif Medium" => "sans-serif-medium",
            "Condensed" => "sans-serif-condensed",
            "Serif" => "serif",
            "Monospace" => "monospace",
            "Casual" => "casual",
            "Cursive" => "cursive",
            _ => ""
        };
        bool boldTitles = SettingsService.Str("font.titleWeight") == "Жирный" || SettingsService.Bool("a11y.boldText");
        r["TitleAttrs"] = boldTitles ? FontAttributes.Bold : FontAttributes.None;
        r["DescAttrs"] = SettingsService.Bool("font.italicDescriptions") ? FontAttributes.Italic : FontAttributes.None;
        r["MinTouch"] = SettingsService.Bool("a11y.largeTouch") ? SettingsService.Num("a11y.minTouchDp") : 40.0;

        double speed = SettingsService.Bool("anim.enabled") && !SettingsService.Bool("anim.reduceMotion") ? SettingsService.Num("anim.speed") : 0.0;
        r["AnimScale"] = speed;

        Ui.RefreshCards();
    }
}
