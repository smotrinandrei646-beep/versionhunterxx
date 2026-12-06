using Microsoft.Maui.Controls.Shapes;

namespace VersionHunterX;

// Мини-библиотека оформленных элементов: всё подчиняется настройкам и темам.
public static class Ui
{
    public static readonly string[] Palette =
    {
        "#6750A4", "#7C4DFF", "#3949AB", "#1E88E5", "#039BE5", "#00ACC1", "#00897B", "#43A047",
        "#7CB342", "#C0CA33", "#FDD835", "#FFB300", "#FB8C00", "#F4511E", "#E53935", "#D81B60",
        "#8E24AA", "#6D4C41", "#546E7A", "#00E5FF", "#00E676", "#FF4081", "#FFFFFF", "#000000"
    };

    static readonly List<WeakReference<Border>> Cards = new();

    public static Color C(string? hex, Color fallback)
    {
        hex = (hex ?? "").Trim();
        if (hex.Length == 0) return fallback;
        if (hex[0] != '#') hex = "#" + hex;
        return Color.TryParse(hex, out var c) && c != null ? c : fallback;
    }

    public static void SkinPage(Page p) => p.SetDynamicResource(VisualElement.BackgroundColorProperty, "PageBg");

    public static Label Text(string text, string role = "body")
    {
        var l = new Label { Text = text };
        l.SetDynamicResource(Label.FontFamilyProperty, "AppFont");
        l.SetDynamicResource(Label.LineHeightProperty, "LineSpacing");
        l.SetDynamicResource(Label.CharacterSpacingProperty, "LetterSpacing");
        switch (role)
        {
            case "title":
                l.SetDynamicResource(Label.FontSizeProperty, "TitleFontSize");
                l.SetDynamicResource(Label.TextColorProperty, "TextPrimary");
                l.SetDynamicResource(Label.FontAttributesProperty, "TitleAttrs");
                break;
            case "bold":
                l.SetDynamicResource(Label.FontSizeProperty, "BaseFontSize");
                l.SetDynamicResource(Label.TextColorProperty, "TextPrimary");
                l.FontAttributes = FontAttributes.Bold;
                break;
            case "muted":
                l.SetDynamicResource(Label.FontSizeProperty, "SmallFontSize");
                l.SetDynamicResource(Label.TextColorProperty, "TextSecondary");
                l.SetDynamicResource(Label.FontAttributesProperty, "DescAttrs");
                break;
            case "accent":
                l.SetDynamicResource(Label.FontSizeProperty, "BaseFontSize");
                l.SetDynamicResource(Label.TextColorProperty, "Primary");
                l.FontAttributes = FontAttributes.Bold;
                break;
            default:
                l.SetDynamicResource(Label.FontSizeProperty, "BaseFontSize");
                l.SetDynamicResource(Label.TextColorProperty, "TextPrimary");
                break;
        }
        return l;
    }

    public static Border Card(View content, bool padded = true)
    {
        var b = new Border { Content = content };
        b.SetDynamicResource(VisualElement.BackgroundColorProperty, "CardBg");
        b.SetDynamicResource(Border.StrokeProperty, "CardStroke");
        b.SetDynamicResource(Border.StrokeThicknessProperty, "CardStrokeWidth");
        if (padded) b.SetDynamicResource(Border.PaddingProperty, "CardPadding");
        Register(b);
        return b;
    }

    // Карточка-шапка с градиентом
    public static Border Hero(View content)
    {
        var b = new Border { Content = content, StrokeThickness = 0 };
        b.SetDynamicResource(VisualElement.BackgroundProperty, "HeaderBrush");
        b.SetDynamicResource(Border.PaddingProperty, "CardPadding");
        Register(b);
        return b;
    }

    static void Register(Border b)
    {
        ApplyShape(b);
        lock (Cards) Cards.Add(new WeakReference<Border>(b));
    }

    static void ApplyShape(Border b)
    {
        double r = SettingsService.Num("ui.cornerRadius");
        b.StrokeShape = new RoundRectangle { CornerRadius = new CornerRadius(r) };
        double el = SettingsService.Bool("ui.shadows") ? SettingsService.Num("card.elevation") : 0;
        b.Shadow = el > 0
            ? new Shadow { Brush = new SolidColorBrush(Colors.Black), Opacity = 0.22f, Radius = (float)el, Offset = new Point(0, el / 3) }
            : null!;
    }

    public static void RefreshCards()
    {
        lock (Cards)
        {
            Cards.RemoveAll(w => !w.TryGetTarget(out _));
            foreach (var w in Cards)
                if (w.TryGetTarget(out var b)) ApplyShape(b);
        }
    }

    public static Button Primary(string text, EventHandler onClick)
    {
        var b = new Button { Text = text, CornerRadius = 22 };
        b.SetDynamicResource(VisualElement.BackgroundColorProperty, "Primary");
        b.SetDynamicResource(Button.TextColorProperty, "OnPrimary");
        b.SetDynamicResource(Button.FontFamilyProperty, "AppFont");
        b.SetDynamicResource(VisualElement.MinimumHeightRequestProperty, "MinTouch");
        b.Clicked += (s, e) => { Feedback.Tap(); onClick(s, e); };
        return b;
    }

    public static Button Tonal(string text, EventHandler onClick)
    {
        var b = new Button { Text = text, CornerRadius = 20 };
        b.SetDynamicResource(VisualElement.BackgroundColorProperty, "PrimaryContainer");
        b.SetDynamicResource(Button.TextColorProperty, "TextPrimary");
        b.SetDynamicResource(Button.FontFamilyProperty, "AppFont");
        b.SetDynamicResource(VisualElement.MinimumHeightRequestProperty, "MinTouch");
        b.Clicked += (s, e) => { Feedback.Tap(); onClick(s, e); };
        return b;
    }

    public static View Badge(string text, Color color)
    {
        var lbl = new Label { Text = text, FontSize = 11, VerticalOptions = LayoutOptions.Center };
        lbl.SetDynamicResource(Label.FontFamilyProperty, "AppFont");
        var b = new Border
        {
            Content = lbl,
            Padding = new Thickness(8, 3),
            Margin = new Thickness(0, 0, 6, 6),
            StrokeThickness = 0,
            StrokeShape = new RoundRectangle { CornerRadius = new CornerRadius(SettingsService.Bool("card.compactBadges") ? 4 : 10) }
        };
        switch (SettingsService.Str("colors.badgeStyle"))
        {
            case "Контур":
                b.Stroke = new SolidColorBrush(color); b.StrokeThickness = 1;
                b.BackgroundColor = Colors.Transparent; lbl.TextColor = color; break;
            case "Только текст":
                b.BackgroundColor = Colors.Transparent; b.Padding = new Thickness(0, 3, 8, 3); lbl.TextColor = color; break;
            default:
                b.BackgroundColor = color; lbl.TextColor = color.GetLuminosity() > 0.6 ? Colors.Black : Colors.White; break;
        }
        return b;
    }

    // Живой предпросмотр карточки результата — отражает настройки внешнего вида
    public static Border PreviewCard()
    {
        bool showIcon = SettingsService.Bool("ui.showAppIcons") && SettingsService.Str("card.thumbnail") != "Нет";
        double size = SettingsService.Num("ui.iconSize");
        double rad = SettingsService.Str("ui.iconShape") switch { "Круг" => size / 2, "Квадрат" => 0, _ => size * 0.25 };

        var info = new VerticalStackLayout { Spacing = 4 };
        var title = Text(SettingsService.Bool("font.uppercaseTitles") ? "AURORA PLAYER" : "Aurora Player", "bold");
        info.Children.Add(title);

        if (SettingsService.Bool("card.showDescription"))
        {
            var d = Text("Лёгкий медиаплеер с открытым кодом без рекламы и трекеров.", "muted");
            d.MaxLines = Math.Max(1, SettingsService.Int("card.descLines"));
            d.LineBreakMode = LineBreakMode.TailTruncation;
            info.Children.Add(d);
        }

        var badges = new FlexLayout { Wrap = Microsoft.Maui.Layouts.FlexWrap.Wrap };
        var star = C(SettingsService.Str("colors.star"), Colors.Gold);
        if (SettingsService.Bool("card.showSource"))
        {
            var src = SettingsService.Bool("card.sourceBadgeColor") ? C(SourceManager.All[0].ColorHex, Colors.Gray) : Colors.Gray;
            badges.Children.Add(Badge("GitHub", src));
        }
        if (SettingsService.Bool("card.showVersion")) badges.Children.Add(Badge("v2.4.1", Colors.SlateGray));
        if (SettingsService.Bool("card.showStars")) badges.Children.Add(Badge("⭐ 1.2k", star));
        if (SettingsService.Bool("card.showForks")) badges.Children.Add(Badge("🍴 84", Colors.SlateGray));
        if (SettingsService.Bool("card.showSize")) badges.Children.Add(Badge("12 МБ", Colors.SlateGray));
        if (SettingsService.Bool("card.showDate")) badges.Children.Add(Badge("3 дня назад", Colors.SlateGray));
        if (SettingsService.Bool("card.showLicense")) badges.Children.Add(Badge("GPL-3.0", Colors.SlateGray));
        if (SettingsService.Bool("card.showAbi")) badges.Children.Add(Badge("arm64-v8a", Colors.SlateGray));
        if (SettingsService.Int("card.newBadgeDays") > 0) badges.Children.Add(Badge("NEW", C(SettingsService.Str("colors.success"), Colors.Green)));
        info.Children.Add(badges);

        if (SettingsService.Bool("card.showHash"))
        {
            var h = Text("a3f9c2d1…8e7b", "muted");
            if (SettingsService.Bool("font.monoHashes")) h.FontFamily = "monospace";
            info.Children.Add(h);
        }
        if (SettingsService.Bool("card.inlineDownload"))
            info.Children.Add(Primary("Скачать", (_, _) => { }));

        var grid = new Grid { ColumnSpacing = 12 };
        if (showIcon)
        {
            grid.ColumnDefinitions.Add(new ColumnDefinition(GridLength.Auto));
            var icon = new Border
            {
                WidthRequest = size, HeightRequest = size, StrokeThickness = 0, VerticalOptions = LayoutOptions.Start,
                StrokeShape = new RoundRectangle { CornerRadius = new CornerRadius(rad) },
                Content = new Label { Text = "📦", FontSize = size * 0.5, HorizontalOptions = LayoutOptions.Center, VerticalOptions = LayoutOptions.Center }
            };
            icon.SetDynamicResource(VisualElement.BackgroundColorProperty, "PrimaryContainer");
            grid.Children.Add(icon);
        }
        grid.ColumnDefinitions.Add(new ColumnDefinition(GridLength.Star));
        Grid.SetColumn(info, showIcon ? 1 : 0);
        grid.Children.Add(info);
        return Card(grid);
    }
}
