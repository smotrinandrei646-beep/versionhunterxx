namespace VersionHunterX;

public partial class CustomizationPage : ContentPage
{
    public CustomizationPage()
    {
        InitializeComponent();

        ThemePicker.ItemsSource = SettingsService.Themes;
        StartPicker.ItemsSource = SettingsService.StartPages;
        LangPicker.ItemsSource = SettingsService.Languages;
        SortPicker.ItemsSource = SettingsService.Sorts;
        AbiPicker.ItemsSource = SettingsService.Abis;
        IntervalPicker.ItemsSource = SettingsService.Intervals;

        BindingContext = SettingsService.Current;
        BuildAccentChips();
    }

    void BuildAccentChips()
    {
        foreach (var hex in SettingsService.AccentPresets)
        {
            var chip = new Border
            {
                WidthRequest = 40,
                HeightRequest = 40,
                Margin = new Thickness(0, 0, 8, 8),
                StrokeShape = new Microsoft.Maui.Controls.Shapes.RoundRectangle { CornerRadius = 20 },
                BackgroundColor = Color.FromArgb(hex),
                StrokeThickness = 0
            };
            var tap = new TapGestureRecognizer();
            tap.Tapped += (_, _) =>
            {
                SettingsService.Current.AccentColor = hex;
                if (SettingsService.Current.Haptics)
                    try { HapticFeedback.Default.Perform(HapticFeedbackType.Click); } catch { }
            };
            chip.GestureRecognizers.Add(tap);
            AccentPanel.Children.Add(chip);
        }
    }

    async void OnExport(object? s, EventArgs e)
    {
        await Clipboard.Default.SetTextAsync(SettingsService.Export());
        await DisplayAlert("Готово", "Настройки скопированы в буфер обмена.", "OK");
    }

    async void OnImport(object? s, EventArgs e)
    {
        var text = await Clipboard.Default.GetTextAsync();
        var ok = !string.IsNullOrWhiteSpace(text) && SettingsService.Import(text);
        await DisplayAlert(ok ? "Готово" : "Ошибка", ok ? "Настройки импортированы." : "В буфере нет корректного JSON.", "OK");
    }

    async void OnReset(object? s, EventArgs e)
    {
        if (!await DisplayAlert("Сброс", "Вернуть все настройки по умолчанию?", "Да", "Нет")) return;
        SettingsService.Reset();
    }

    async void OnClearHistory(object? s, EventArgs e)
    {
        if (!await DisplayAlert("История", "Удалить всю историю?", "Да", "Нет")) return;
        SettingsService.ClearHistory();
    }

    protected override void OnDisappearing()
    {
        base.OnDisappearing();
        SettingsService.Save();
    }
}
