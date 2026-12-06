namespace VersionHunterX;

public enum LockMode { Unlock, SetNew }

public partial class LockPage : ContentPage
{
    readonly LockMode _mode;
    readonly TaskCompletionSource<bool> _tcs;
    readonly int _len;
    string _entered = "";
    string? _first;
    int _fails;
    bool _busy;

    public LockPage(LockMode mode, TaskCompletionSource<bool> tcs, int length)
    {
        InitializeComponent();
        _mode = mode; _tcs = tcs; _len = length <= 0 ? 4 : length;
        Ui.SkinPage(this);
        Prompt.SetDynamicResource(Label.TextColorProperty, "TextPrimary");
        Dots.SetDynamicResource(Label.TextColorProperty, "Primary");
        CancelBtn.SetDynamicResource(Button.TextColorProperty, "TextSecondary");
        CancelBtn.IsVisible = mode == LockMode.SetNew;
        Prompt.Text = mode == LockMode.SetNew ? "Придумай новый PIN" : "Введи PIN-код";
        BuildPad();
        UpdateDots();
    }

    void BuildPad()
    {
        for (int r = 0; r < 4; r++) Pad.RowDefinitions.Add(new RowDefinition(GridLength.Auto));
        for (int c = 0; c < 3; c++) Pad.ColumnDefinitions.Add(new ColumnDefinition(GridLength.Star));

        string[] keys = { "1", "2", "3", "4", "5", "6", "7", "8", "9", "", "0", "⌫" };
        for (int i = 0; i < keys.Length; i++)
        {
            if (keys[i].Length == 0) continue;
            var k = keys[i];
            var b = Ui.Tonal(k, (_, _) => OnKey(k));
            b.FontSize = 22; b.HeightRequest = 64;
            Grid.SetRow(b, i / 3); Grid.SetColumn(b, i % 3);
            Pad.Children.Add(b);
        }
    }

    void UpdateDots() => Dots.Text = string.Join(" ", Enumerable.Range(0, _len).Select(i => i < _entered.Length ? "●" : "○"));

    async void OnKey(string k)
    {
        if (_busy) return;
        if (k == "⌫") { if (_entered.Length > 0) _entered = _entered[..^1]; UpdateDots(); return; }
        if (_entered.Length >= _len) return;
        _entered += k;
        UpdateDots();
        if (_entered.Length < _len) return;

        _busy = true;
        await Task.Delay(120);
        if (_mode == LockMode.Unlock) await HandleUnlock(); else await HandleSetNew();
        _busy = false;
    }

    async Task HandleUnlock()
    {
        if (await AppLockService.VerifyAsync(_entered))
        {
            await Navigation.PopModalAsync(false);
            _tcs.TrySetResult(true);
            return;
        }
        _fails++;
        Feedback.Heavy();
        _entered = ""; UpdateDots();
        int max = SettingsService.Int("priv.maxAttempts");
        if (_fails >= max)
        {
            int wait = SettingsService.Int("priv.lockoutSec");
            Pad.IsEnabled = false;
            for (int s = wait; s > 0; s--)
            {
                Prompt.Text = $"Слишком много попыток.\nПодожди {s} с";
                await Task.Delay(1000);
            }
            Pad.IsEnabled = true; _fails = 0;
            Prompt.Text = "Введи PIN-код";
        }
        else Prompt.Text = $"Неверный PIN. Осталось попыток: {max - _fails}";
    }

    async Task HandleSetNew()
    {
        if (_first == null)
        {
            _first = _entered; _entered = ""; UpdateDots();
            Prompt.Text = "Повтори PIN ещё раз";
            return;
        }
        if (_first == _entered)
        {
            await AppLockService.SetPinAsync(_entered);
            await Navigation.PopModalAsync(false);
            _tcs.TrySetResult(true);
            return;
        }
        Feedback.Heavy();
        _first = null; _entered = ""; UpdateDots();
        Prompt.Text = "PIN не совпал. Придумай заново";
    }

    async void OnCancel(object? sender, EventArgs e)
    {
        await Navigation.PopModalAsync(false);
        _tcs.TrySetResult(false);
    }

    protected override bool OnBackButtonPressed() => _mode == LockMode.Unlock;
}
