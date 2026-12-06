#if ANDROID
using Android.Views;
#endif

namespace VersionHunterX;

public static class Feedback
{
    public static void Tap() => Haptic(HapticFeedbackType.Click);
    public static void Heavy() => Haptic(HapticFeedbackType.LongPress);

    static void Haptic(HapticFeedbackType t)
    {
        if (!SettingsService.Bool("fb.haptics")) return;
        var strength = SettingsService.Str("fb.hapticStrength");
        if (strength == "Лёгкая") t = HapticFeedbackType.Click;
        else if (strength == "Сильная") t = HapticFeedbackType.LongPress;
        try { HapticFeedback.Default.Perform(t); } catch { }
    }

    public static void Toast(string message)
    {
        if (!SettingsService.Bool("fb.toasts")) return;
#if ANDROID
        try
        {
            var len = SettingsService.Str("fb.toastDuration") == "Длинный" ? Android.Widget.ToastLength.Long : Android.Widget.ToastLength.Short;
            Android.Widget.Toast.MakeText(Platform.AppContext, message, len)?.Show();
        }
        catch { }
#endif
    }
}

public static class ScreenGuard
{
    public static void Apply(bool secure)
    {
#if ANDROID
        try
        {
            var window = Platform.CurrentActivity?.Window;
            if (window == null) return;
            if (secure) window.SetFlags(WindowManagerFlags.Secure, WindowManagerFlags.Secure);
            else window.ClearFlags(WindowManagerFlags.Secure);
        }
        catch { }
#endif
    }
}

public static class RuntimeEffects
{
    public static void Apply()
    {
        try { DeviceDisplay.Current.KeepScreenOn = SettingsService.Bool("ui.keepScreenOn"); } catch { }
        ScreenGuard.Apply(SettingsService.Bool("priv.hidePreviews"));
    }
}
