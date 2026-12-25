package ir.promptmate.app;

import android.app.Activity;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import ir.promptmate.app.ai.PromptProfile;
import ir.promptmate.app.data.SettingsStore;
import ir.promptmate.app.ui.Ui;

/**
 * Optional personal profile editor. Every field is short and can be left empty.
 * Nothing is sent anywhere here; the profile is stored on the device and only the
 * relevant parts are added to a prompt request.
 */
public class ProfileActivity extends Activity {
    private SettingsStore store;
    private EditText styleEt, techEt, constraintsEt, researchEt, codingEt, ambiguityEt, projectsEt;

    private int dp(float v) {
        return Ui.dp(this, v);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.BG);
        getWindow().setNavigationBarColor(Ui.BG);
        store = new SettingsStore(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        root.setBackgroundColor(Ui.BG);

        LinearLayout header = Ui.row(this);
        header.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        header.setPadding(dp(16), dp(14), dp(16), dp(8));
        TextView back = Ui.pill(this, "‹ بازگشت", false);
        back.setOnClickListener(v -> finish());
        header.addView(back);
        TextView title = Ui.text(this, "پروفایل شخصی", 20, Ui.TEXT, true);
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tlp.setMarginStart(dp(12));
        header.addView(title, tlp);
        root.addView(header, Ui.lpMatchWrap());

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        content.setPadding(dp(16), dp(8), dp(16), dp(32));

        TextView intro = Ui.text(this, "این اطلاعات اختیاری است. فقط بخش‌هایی که به موضوع درخواست مربوط‌اند به مدل فرستاده می‌شوند و باعث طولانی شدن بی‌دلیل پرامپت نمی‌شوند. هر فیلد را می‌توانی خالی بگذاری یا بعداً پاک کنی.\nرمز، کلید API، اطلاعات پزشکی یا هر چیز حساس را اینجا ننویس.", 12.5f, Ui.MUTED, false);
        intro.setLineSpacing(0, 1.4f);
        content.addView(intro, Ui.lpMatchWrap());

        PromptProfile current = store.profile();

        styleEt = addField(content, "سبک نگارش", "مثلاً: رسمی و مستقیم، بدون مقدمه", current.style, 2);
        techEt = addField(content, "سطح دانش فنی", "مثلاً: برنامه‌نویس متوسط، با اصطلاحات فنی آشنا", current.techLevel, 2);
        constraintsEt = addField(content, "قواعد ثابت", "مثلاً: همیشه فارسی جواب بده؛ از تعریف کردن و تعارف شروع نکن", current.constraints, 3);
        researchEt = addField(content, "ترجیح تحقیق و منابع", "مثلاً: فقط منابع معتبر با لینک و تاریخ، ترجیحاً ۲۰۲۴ به بعد", current.research, 3);
        codingEt = addField(content, "ترجیح برنامه‌نویسی", "مثلاً: Kotlin، تست واحد، توضیح کوتاه بعد از کد", current.coding, 3);
        ambiguityEt = addField(content, "برخورد با ابهام", "مثلاً: فرض معقول بگذار و آخر پرامپت یک خط «فرض:» بنویس", current.ambiguity, 3);
        projectsEt = addField(content, "پروژه‌های من", "هر خط یک پروژه: نام: توضیح کوتاه\nمثلاً: مونو: اپ اندروید یادداشت‌برداری با Kotlin", current.projectsText, 4);

        TextView save = Ui.button(this, "ذخیره پروفایل", 0);
        save.setOnClickListener(v -> save());
        LinearLayout.LayoutParams slp = Ui.lpMatchWrap();
        slp.topMargin = dp(18);
        content.addView(save, slp);

        TextView clear = Ui.button(this, "پاک کردن همه", 2);
        clear.setOnClickListener(v -> {
            store.setProfile(null);
            styleEt.setText("");
            techEt.setText("");
            constraintsEt.setText("");
            researchEt.setText("");
            codingEt.setText("");
            ambiguityEt.setText("");
            projectsEt.setText("");
            Ui.toast(this, "پروفایل پاک شد.");
        });
        LinearLayout.LayoutParams clp = Ui.lpMatchWrap();
        clp.topMargin = dp(8);
        content.addView(clear, clp);

        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        setContentView(root);
    }

    private EditText addField(LinearLayout parent, String label, String hint, String value, int lines) {
        TextView l = Ui.text(this, label, 13, Ui.MUTED, true);
        LinearLayout.LayoutParams llp = Ui.lpMatchWrap();
        llp.topMargin = dp(16);
        parent.addView(l, llp);

        EditText et = new EditText(this);
        et.setHint(hint);
        et.setHintTextColor(Ui.HINT);
        et.setTextColor(Ui.TEXT);
        et.setTextSize(14.5f);
        et.setBackground(Ui.fieldBg(this, Ui.SURFACE2, 14));
        int p = dp(12);
        et.setPadding(p, p, p, p);
        et.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        et.setMinLines(lines);
        et.setMaxLines(lines + 3);
        et.setLineSpacing(0, 1.25f);
        et.setText(value == null ? "" : value);
        LinearLayout.LayoutParams elp = Ui.lpMatchWrap();
        elp.topMargin = dp(6);
        parent.addView(et, elp);
        return et;
    }

    private void save() {
        PromptProfile p = new PromptProfile();
        p.style = styleEt.getText().toString().trim();
        p.techLevel = techEt.getText().toString().trim();
        p.constraints = constraintsEt.getText().toString().trim();
        p.research = researchEt.getText().toString().trim();
        p.coding = codingEt.getText().toString().trim();
        p.ambiguity = ambiguityEt.getText().toString().trim();
        p.projectsText = projectsEt.getText().toString().trim();
        if (p.isEmpty()) {
            store.setProfile(null);
        } else {
            store.setProfile(p);
        }
        Ui.toast(this, "پروفایل ذخیره شد ✓");
        finish();
    }
}
