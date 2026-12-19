import re
import sys

LORIE = sys.argv[1] + "/lorie/src/main"


def edit(path, fn):
    full = f"{LORIE}/{path}"
    text = open(full).read()
    out = fn(text)
    if out == text:
        sys.exit(f"patch did not apply: {path}")
    open(full, "w").write(out)


def defaults(text):
    for key, old, new in [
        ("fullscreen", "false", "true"),
        ("displayResolutionMode", "native", "auto"),
        ("touchMode", "1", "3"),
        ("hideCutout", "false", "true"),
        ("showAdditionalKbd", "true", "false"),
    ]:
        text = re.sub(
            rf'(app:key="{key}" app:defaultValue=")' + old + '"',
            rf'\g<1>{new}"',
            text,
        )
    return text


OVERLAY = """
    <LinearLayout
        android:layout_width="wrap_content"
        android:layout_height="wrap_content"
        android:layout_gravity="top|end"
        android:layout_margin="8dp"
        android:orientation="horizontal">

        <ImageButton
            android:id="@+id/pd_keyboard"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:alpha="0.55"
            android:background="#66000000"
            android:padding="8dp"
            android:src="@drawable/ic_extra_key_keyboard"
            android:tint="#FFFFFF"
            android:contentDescription="Keyboard" />

        <ImageButton
            android:id="@+id/pd_settings"
            android:layout_width="40dp"
            android:layout_height="40dp"
            android:layout_marginStart="8dp"
            android:alpha="0.55"
            android:background="#66000000"
            android:padding="8dp"
            android:src="@drawable/ic_extra_key_settings"
            android:tint="#FFFFFF"
            android:contentDescription="Settings" />
    </LinearLayout>
</FrameLayout>"""


def layout(text):
    text = stub(text)
    i = text.rindex("</FrameLayout>")
    return text[:i].rstrip() + "\n" + OVERLAY + text[i + len("</FrameLayout>"):]


WIRING = """findViewById(R.id.exit_button).setOnClickListener((l) -> finish());
        findViewById(R.id.pd_keyboard).setOnClickListener((l) -> toggleKeyboardVisibility());
        findViewById(R.id.pd_settings).setOnClickListener((l) -> startActivity(new Intent(this, LoriePreferences.class) {{ setAction(Intent.ACTION_MAIN); }}));"""


def activity(text):
    return text.replace("findViewById(R.id.exit_button).setOnClickListener((l) -> finish());", WIRING, 1)


def stub(text):
    text = text.replace('android:id="@+id/x11_image"', 'android:id="@+id/x11_image"\n                android:visibility="gone"', 1)
    text = text.replace('android:text="@string/not_connected"', 'android:text="Starting desktop..."', 1)
    row = """<LinearLayout
                android:layout_width="wrap_content"
                android:layout_height="wrap_content"
                android:orientation="horizontal">"""
    return text.replace(row, row.replace('android:orientation', 'android:visibility="gone"\n                android:orientation'), 1)


edit("res/xml/preferences.xml", defaults)
edit("res/layout/main_activity.xml", layout)
edit("java/com/termux/x11/MainActivity.java", activity)


def variants(text):
    return text.replace(
        '<string-array name="displayResolutionVariants">\n        <item>native</item>',
        '<string-array name="displayResolutionVariants">\n        <item>auto</item>\n        <item>native</item>',
        1,
    )


def autoscale(text):
    return text.replace(
        '            case "scaled": {',
        """            case "auto": {
                int dpi = activity.getResources().getDisplayMetrics().densityDpi;
                float factor = 208f / dpi;
                if (width * factor < 640) factor = 640f / width;
                w = Math.round(width * factor);
                h = Math.round(height * factor);
                break;
            }
            case "scaled": {""",
        1,
    )


edit("res/values/arrays.xml", variants)
edit("java/com/termux/x11/LorieView.java", autoscale)
