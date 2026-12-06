using System.Globalization;
using Microsoft.Maui.Controls.Shapes;

namespace VersionHunterX;

public interface IRefreshable { void Refresh(); }

// Универсальный конструктор строки настройки по её описанию из каталога.
public static class SettingRows
{
    static void Cols(Grid g, params GridLength[] widths)
    {
        foreach (var w in widths) g.ColumnDefinitions.Add(new ColumnDefinition(w));
    }

    static string Fmt(SettingDef d, double v) =>
        v.ToString(d.Step < 1 ? "0.##" : "0", CultureInfo.InvariantCulture) + (d.Unit.Length > 0 ? " " + d.Unit : "");

    public static View Build(SettingDef d, Page host)
    {
        var title = Ui.Text(d.Title, "bold");
        var desc = Ui.Text(d.Description, "muted");
        var value = Ui.Text("", "accent");
        value.IsVisible = d.Kind == SettingKind.Slider;
        var reset = Ui.Text("↺", "accent");
        reset.IsVisible = d.Kind != SettingKind.Button && SettingsService.IsModified(d.Key);
        reset.GestureRecognizers.Add(new TapGestureRecognizer
        {
            Command = new Command(() => { SettingsService.ResetKeys(new[] { d.Key }); (host as IRefreshable)?.Refresh(); })
        });

        var top = new Grid { ColumnSpacing = 10 };
        Cols(top, GridLength.Star, GridLength.Auto, GridLength.Auto);
        Grid.SetColumn(title, 0); Grid.SetColumn(value, 1); Grid.SetColumn(reset, 2);
        top.Children.Add(title); top.Children.Add(value); top.Children.Add(reset);

        switch (d.Kind)
        {
            case SettingKind.Switch:
            {
                var sw = new Switch { IsToggled = SettingsService.Bool(d.Key), VerticalOptions = LayoutOptions.Center };
                sw.SetDynamicResource(Switch.OnColorProperty, "Primary");
                sw.Toggled += (_, e) =>
                {
                    SettingsService.Set(d.Key, e.Value);
                    reset.IsVisible = SettingsService.IsModified(d.Key);
                    if (SettingsService.Bool("fb.haptics")) Feedback.Tap();
                };
                var g = new Grid { ColumnSpacing = 12 };
                Cols(g, GridLength.Star, GridLength.Auto);
                var left = new VerticalStackLayout { Spacing = 2, Children = { top, desc } };
                Grid.SetColumn(left, 0); Grid.SetColumn(sw, 1);
                g.Children.Add(left); g.Children.Add(sw);
                return Ui.Card(g);
            }

            case SettingKind.Slider:
            {
                double cur = SettingsService.Num(d.Key);
                value.Text = Fmt(d, cur);
                var sl = new Slider(d.Min, d.Max, cur);
                sl.SetDynamicResource(Slider.MinimumTrackColorProperty, "Primary");
                sl.SetDynamicResource(Slider.ThumbColorProperty, "Primary");
                sl.ValueChanged += (_, e) =>
                {
                    double step = d.Step <= 0 ? 1 : d.Step;
                    double snapped = Math.Round(d.Min + Math.Round((e.NewValue - d.Min) / step) * step, 4);
                    if (Math.Abs(snapped - e.NewValue) > 1e-6) { sl.Value = snapped; return; }
                    value.Text = Fmt(d, snapped);
                    SettingsService.Set(d.Key, snapped);
                    reset.IsVisible = SettingsService.IsModified(d.Key);
                };
                return Ui.Card(new VerticalStackLayout { Spacing = 4, Children = { top, desc, sl } });
            }

            case SettingKind.Choice:
            {
                var p = new Picker { ItemsSource = d.Options, Title = d.Title };
                p.SetDynamicResource(Picker.TextColorProperty, "TextPrimary");
                p.SetDynamicResource(Picker.TitleColorProperty, "TextSecondary");
                p.SelectedItem = SettingsService.Str(d.Key);
                p.SelectedIndexChanged += (_, _) =>
                {
                    if (p.SelectedItem is string s)
                    {
                        SettingsService.Set(d.Key, s);
                        reset.IsVisible = SettingsService.IsModified(d.Key);
                        Feedback.Tap();
                    }
                };
                return Ui.Card(new VerticalStackLayout { Spacing = 2, Children = { top, desc, p } });
            }

            case SettingKind.Text:
            case SettingKind.Secret:
            {
                var e = new Entry { Text = SettingsService.Str(d.Key), Placeholder = "не задано", IsPassword = d.Kind == SettingKind.Secret };
                e.SetDynamicResource(Entry.TextColorProperty, "TextPrimary");
                e.SetDynamicResource(Entry.PlaceholderColorProperty, "TextSecondary");
                e.TextChanged += (_, a) =>
                {
                    SettingsService.Set(d.Key, a.NewTextValue ?? "");
                    reset.IsVisible = SettingsService.IsModified(d.Key);
                };
                return Ui.Card(new VerticalStackLayout { Spacing = 2, Children = { top, desc, e } });
            }

            case SettingKind.Color:
            {
                var preview = new BoxView { WidthRequest = 36, HeightRequest = 36, CornerRadius = 18, Color = Ui.C(SettingsService.Str(d.Key), Colors.Gray), VerticalOptions = LayoutOptions.Center };
                var entry = new Entry { Text = SettingsService.Str(d.Key), Placeholder = "#RRGGBB", MaxLength = 9, HorizontalOptions = LayoutOptions.Fill };
                entry.SetDynamicResource(Entry.TextColorProperty, "TextPrimary");
                entry.TextChanged += (_, a) =>
                {
                    var t = (a.NewTextValue ?? "").Trim();
                    if (t.Length > 0 && t[0] != '#') t = "#" + t;
                    if (t.Length >= 4 && Color.TryParse(t, out var col) && col != null)
                    {
                        preview.Color = col;
                        SettingsService.Set(d.Key, t.ToUpperInvariant());
                        reset.IsVisible = SettingsService.IsModified(d.Key);
                    }
                };
                var chips = new FlexLayout { Wrap = Microsoft.Maui.Layouts.FlexWrap.Wrap };
                foreach (var hex in Ui.Palette)
                {
                    var chip = new Border
                    {
                        WidthRequest = 34, HeightRequest = 34, Margin = new Thickness(0, 0, 8, 8), StrokeThickness = 1,
                        Stroke = new SolidColorBrush(Colors.Gray), BackgroundColor = Color.FromArgb(hex),
                        StrokeShape = new RoundRectangle { CornerRadius = new CornerRadius(17) }
                    };
                    var h = hex;
                    chip.GestureRecognizers.Add(new TapGestureRecognizer { Command = new Command(() => { entry.Text = h; Feedback.Tap(); }) });
                    chips.Children.Add(chip);
                }
                var row = new Grid { ColumnSpacing = 10 };
                Cols(row, GridLength.Auto, GridLength.Star);
                Grid.SetColumn(preview, 0); Grid.SetColumn(entry, 1);
                row.Children.Add(preview); row.Children.Add(entry);
                return Ui.Card(new VerticalStackLayout { Spacing = 6, Children = { top, desc, chips, row } });
            }

            default: // Button
            {
                var b = Ui.Primary(d.Title, async (_, _) =>
                {
                    if (d.Run != null) await d.Run(host);
                    (host as IRefreshable)?.Refresh();
                });
                return Ui.Card(new VerticalStackLayout { Spacing = 8, Children = { desc, b } });
            }
        }
    }
}
