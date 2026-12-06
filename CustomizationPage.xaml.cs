namespace VersionHunterX;

// Главный экран кастомизации: шапка, поиск по настройкам, пресеты, разделы, инструменты.
public partial class CustomizationPage : ContentPage, IRefreshable
{
    public CustomizationPage()
    {
        InitializeComponent();
        Ui.SkinPage(this);
        Search.SetDynamicResource(SearchBar.TextColorProperty, "TextPrimary");
        Search.SetDynamicResource(SearchBar.PlaceholderColorProperty, "TextSecondary");
        Refresh();
    }

    protected override void OnAppearing()
    {
        base.OnAppearing();
        Refresh();
    }

    public void Refresh()
    {
        BuildHeader();
        BuildPresets();
        BuildCategories();
        BuildTools();
        if (!string.IsNullOrWhiteSpace(Search.Text)) BuildResults(Search.Text);
    }

    void StyleSectionTitle(Label l, string text)
    {
        l.Text = text;
        l.FontAttributes = FontAttributes.Bold;
        l.SetDynamicResource(Label.TextColorProperty, "Primary");
        l.SetDynamicResource(Label.FontSizeProperty, "BaseFontSize");
        l.SetDynamicResource(Label.FontFamilyProperty, "AppFont");
    }

    void BuildHeader()
    {
        HeaderHost.Children.Clear();
        var rank = StatsService.Rank();
        var stack = new VerticalStackLayout { Spacing = 4 };
        var hello = new Label { Text = $"Привет, {SettingsService.Str("adv.nickname")}! 👋", TextColor = Colors.White, FontAttributes = FontAttributes.Bold };
        hello.SetDynamicResource(Label.FontSizeProperty, "TitleFontSize");
        hello.SetDynamicResource(Label.FontFamilyProperty, "AppFont");
        var info = new Label
        {
            Text = $"Настроек: {SettingsCatalog.All.Count} • изменено тобой: {SettingsService.ModifiedCount()}\nРанг: {rank.Title}",
            TextColor = Colors.White, Opacity = 0.92
        };
        info.SetDynamicResource(Label.FontSizeProperty, "SmallFontSize");
        info.SetDynamicResource(Label.FontFamilyProperty, "AppFont");
        stack.Children.Add(hello);
        stack.Children.Add(info);
        HeaderHost.Children.Add(Ui.Hero(stack));
    }

    void BuildPresets()
    {
        StyleSectionTitle(PresetsTitle, "🎭 Быстрые стили");
        PresetPanel.Children.Clear();
        foreach (var name in ThemePresets.All.Keys)
        {
            var n = name;
            var b = Ui.Tonal(n, (_, _) =>
            {
                ThemePresets.Apply(n);
                Feedback.Toast($"Стиль «{n}» применён");
                Refresh();
            });
            b.Margin = new Thickness(0, 0, 8, 8);
            PresetPanel.Children.Add(b);
        }
    }

    void BuildCategories()
    {
        StyleSectionTitle(CategoriesTitle, "📂 Разделы");
        CategoryHost.Children.Clear();
        foreach (var cat in SettingsCatalog.Categories)
        {
            var c = cat;
            int total = SettingsCatalog.All.Count(d => d.Category == c.Id);
            int mod = SettingsService.ModifiedCount(c.Id);

            var icon = new Label { Text = c.Icon, FontSize = 28, VerticalOptions = LayoutOptions.Center };
            var texts = new VerticalStackLayout { Spacing = 2, Children = { Ui.Text(c.Title, "bold"), Ui.Text(c.Subtitle, "muted") } };
            var count = Ui.Text(mod > 0 ? $"{total} • ●{mod}" : $"{total}", mod > 0 ? "accent" : "muted");
            count.VerticalOptions = LayoutOptions.Center;

            var g = new Grid { ColumnSpacing = 12 };
            g.ColumnDefinitions.Add(new ColumnDefinition(GridLength.Auto));
            g.ColumnDefinitions.Add(new ColumnDefinition(GridLength.Star));
            g.ColumnDefinitions.Add(new ColumnDefinition(GridLength.Auto));
            Grid.SetColumn(icon, 0); Grid.SetColumn(texts, 1); Grid.SetColumn(count, 2);
            g.Children.Add(icon); g.Children.Add(texts); g.Children.Add(count);

            var card = Ui.Card(g);
            card.GestureRecognizers.Add(new TapGestureRecognizer
            {
                Command = new Command(async () =>
                {
                    Feedback.Tap();
                    await Navigation.PushAsync(new SettingsCategoryPage(c));
                })
            });
            CategoryHost.Children.Add(card);
        }
    }

    void BuildTools()
    {
        StyleSectionTitle(ToolsTitle, "🧰 Инструменты");
        ToolsHost.Children.Clear();
        AddTool("📊 Статистика и достижения", async () => await Navigation.PushAsync(new StatsPage()));
        AddTool("📋 Экспорт настроек в буфер", ExportClipboard);
        AddTool("📥 Импорт настроек из буфера", ImportClipboard);
        AddTool("📤 Поделиться файлом настроек", ShareFile);
        AddTool("📂 Импорт настроек из файла", ImportFile);
        AddTool("♻ Сбросить ВСЁ по умолчанию", ResetAll);
    }

    void AddTool(string text, Func<Task> action)
    {
        var card = Ui.Card(Ui.Text(text, "bold"));
        card.GestureRecognizers.Add(new TapGestureRecognizer { Command = new Command(async () => { Feedback.Tap(); await action(); }) });
        ToolsHost.Children.Add(card);
    }

    // ---------- поиск ----------
    void OnSearchChanged(object? sender, TextChangedEventArgs e) => BuildResults(e.NewTextValue);

    void BuildResults(string? query)
    {
        bool searching = !string.IsNullOrWhiteSpace(query);
        ResultHost.IsVisible = searching;
        MainHost.IsVisible = !searching;
        ResultHost.Children.Clear();
        if (!searching) return;

        var found = SettingsCatalog.Search(query!).Take(40).ToList();
        if (found.Count == 0)
        {
            ResultHost.Children.Add(Ui.Text("Ничего не найдено. Попробуй другое слово.", "muted"));
            return;
        }
        ResultHost.Children.Add(Ui.Text($"Найдено: {found.Count}", "muted"));
        foreach (var d in found)
        {
            var cat = SettingsCatalog.Categories.FirstOrDefault(x => x.Id == d.Category);
            if (cat != null) ResultHost.Children.Add(Ui.Text($"{cat.Icon} {cat.Title}", "muted"));
            ResultHost.Children.Add(SettingRows.Build(d, this));
        }
    }

    // ---------- резервные копии ----------
    async Task ExportClipboard()
    {
        await Clipboard.Default.SetTextAsync(SettingsService.ExportJson());
        Feedback.Toast("Настройки скопированы в буфер");
    }

    async Task ImportClipboard()
    {
        var text = await Clipboard.Default.GetTextAsync();
        bool ok = !string.IsNullOrWhiteSpace(text) && SettingsService.Import(text);
        await DisplayAlert(ok ? "Готово" : "Ошибка", ok ? "Настройки импортированы." : "В буфере нет корректного JSON настроек.", "OK");
        Refresh();
    }

    async Task ShareFile()
    {
        var path = Path.Combine(FileSystem.CacheDirectory, "versionhunterx-settings.json");
        File.WriteAllText(path, SettingsService.ExportJson());
        AppLockService.SuppressNext = true;
        await Share.Default.RequestAsync(new ShareFileRequest { Title = "Настройки VersionHunterX", File = new ShareFile(path) });
    }

    async Task ImportFile()
    {
        AppLockService.SuppressNext = true;
        var file = await FilePicker.Default.PickAsync(new PickOptions { PickerTitle = "Выбери файл настроек (.json)" });
        if (file == null) return;
        using var stream = await file.OpenReadAsync();
        using var reader = new StreamReader(stream);
        var text = await reader.ReadToEndAsync();
        bool ok = SettingsService.Import(text);
        await DisplayAlert(ok ? "Готово" : "Ошибка", ok ? "Настройки импортированы из файла." : "Файл не похож на настройки VersionHunterX.", "OK");
        Refresh();
    }

    async Task ResetAll()
    {
        if (!await DisplayAlert("Сброс", "Вернуть ВСЕ настройки к значениям по умолчанию?", "Сбросить", "Отмена")) return;
        SettingsService.ResetAll();
        Feedback.Toast("Всё сброшено");
        Refresh();
    }
}
