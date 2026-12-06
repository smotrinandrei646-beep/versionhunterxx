namespace VersionHunterX;

public partial class SettingsCategoryPage : ContentPage, IRefreshable
{
    static readonly HashSet<string> PreviewCategories = new() { "ui", "colors", "font", "card" };
    readonly CategoryDef _cat;
    Border? _preview;

    public SettingsCategoryPage(CategoryDef cat)
    {
        InitializeComponent();
        _cat = cat;
        Title = $"{cat.Icon} {cat.Title}";
        Ui.SkinPage(this);
        Build();
    }

    public void Refresh() => Build();

    void Build()
    {
        Host.Children.Clear();
        _preview = null;
        Host.Children.Add(Ui.Text(_cat.Subtitle, "muted"));

        if (PreviewCategories.Contains(_cat.Id))
        {
            Host.Children.Add(Ui.Text("Предпросмотр", "accent"));
            _preview = Ui.PreviewCard();
            Host.Children.Add(_preview);
        }

        foreach (var d in SettingsCatalog.All.Where(x => x.Category == _cat.Id))
            Host.Children.Add(SettingRows.Build(d, this));
    }

    protected override void OnAppearing() { base.OnAppearing(); SettingsService.Changed += OnChanged; }
    protected override void OnDisappearing() { base.OnDisappearing(); SettingsService.Changed -= OnChanged; SettingsService.SaveNow(); }

    void OnChanged(string key)
    {
        if (_preview == null) return;
        int i = Host.Children.IndexOf(_preview);
        if (i < 0) return;
        _preview = Ui.PreviewCard();
        Host.Children[i] = _preview;
    }

    async void OnResetCategory(object? sender, EventArgs e)
    {
        if (!await DisplayAlert("Сброс раздела", $"Сбросить «{_cat.Title}» по умолчанию?", "Сбросить", "Отмена")) return;
        SettingsService.ResetCategory(_cat.Id);
        Build();
    }
}
