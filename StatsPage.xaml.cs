namespace VersionHunterX;

public partial class StatsPage : ContentPage
{
    public StatsPage()
    {
        InitializeComponent();
        Ui.SkinPage(this);
        Build();
    }

    void Build()
    {
        Host.Children.Clear();
        var rank = StatsService.Rank();

        var nick = new Label { Text = $"🏆 {SettingsService.Str("adv.nickname")}", TextColor = Colors.White, FontAttributes = FontAttributes.Bold };
        nick.SetDynamicResource(Label.FontSizeProperty, "TitleFontSize");
        var rankLbl = new Label { Text = $"Ранг: {rank.Title} • очков: {rank.Score}", TextColor = Colors.White };
        rankLbl.SetDynamicResource(Label.FontSizeProperty, "BaseFontSize");
        var bar = new ProgressBar { Progress = rank.Progress, ProgressColor = Colors.White };
        var next = new Label
        {
            Text = rank.Progress >= 1 ? "Максимальный ранг достигнут!" : $"До «{rank.NextTitle}»: {Math.Max(0, rank.NextAt - rank.Score)} очков",
            TextColor = Colors.White, Opacity = 0.9
        };
        next.SetDynamicResource(Label.FontSizeProperty, "SmallFontSize");
        Host.Children.Add(Ui.Hero(new VerticalStackLayout { Spacing = 6, Children = { nick, rankLbl, bar, next } }));

        Host.Children.Add(Ui.Text("📈 Цифры", "accent"));
        var grid = new Grid { ColumnSpacing = 10, RowSpacing = 10 };
        grid.ColumnDefinitions.Add(new ColumnDefinition(GridLength.Star));
        grid.ColumnDefinitions.Add(new ColumnDefinition(GridLength.Star));
        int i = 0;
        foreach (var (key, emoji, label) in StatsService.Defs)
        {
            var cell = Ui.Card(new VerticalStackLayout
            {
                Spacing = 2,
                Children = { Ui.Text($"{emoji} {StatsService.Get(key)}", "title"), Ui.Text(label, "muted") }
            });
            if (i % 2 == 0) grid.RowDefinitions.Add(new RowDefinition(GridLength.Auto));
            Grid.SetRow(cell, i / 2); Grid.SetColumn(cell, i % 2);
            grid.Children.Add(cell);
            i++;
        }
        Host.Children.Add(grid);

        Host.Children.Add(Ui.Text("🎖 Достижения", "accent"));
        foreach (var a in StatsService.Achievements)
        {
            long cur = StatsService.Get(a.Key);
            bool done = cur >= a.Target;
            var title = Ui.Text($"{(done ? a.Emoji : "🔒")} {a.Title}", "bold");
            var desc = Ui.Text($"{a.Description} • {Math.Min(cur, a.Target)}/{a.Target}", "muted");
            var card = Ui.Card(new VerticalStackLayout { Spacing = 2, Children = { title, desc } });
            card.Opacity = done ? 1.0 : 0.55;
            Host.Children.Add(card);
        }
    }
}
