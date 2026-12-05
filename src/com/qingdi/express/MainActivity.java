package com.qingdi.express;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.app.ProgressDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.ContentValues;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Space;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {

    private static final int REQ_NOTIFICATION = 11;
    private static final int REQ_SAVE_CODE = 12;
    private static final int MAX_SUBSCRIPTIONS = 50;
    private static final int TAB_QUERY = 0;
    private static final int TAB_SUBS = 1;
    private static final int TAB_SETTINGS = 2;

    private Store store;
    private ExecutorService io;
    private Handler main;

    private FrameLayout tabHost;
    private ScrollView queryPage;
    private ScrollView subsPage;
    private ScrollView settingsPage;

    private LinearLayout recentContainer;
    private LinearLayout listContainer;
    private View queryEmpty;
    private View subsEmpty;
    private TextView subsSubtitle;
    private TextView queryAll;
    private TextView notifyStatus;
    private ImageView refreshAllIcon;

    private TextView carrierValue;
    private EditText numberInput;
    private EditText phoneInput;
    private Button queryButton;

    private final FrameLayout[] navPills = new FrameLayout[3];
    private final ImageView[] navIcons = new ImageView[3];
    private final TextView[] navLabels = new TextView[3];

    private String selectedCarrierCode = null;
    private String selectedCarrierName = null;
    private boolean querying = false;
    private boolean refreshingAll = false;
    private boolean darkTheme = true;
    private int tabIndex = TAB_QUERY;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        darkTheme = getSharedPreferences("qingdi_ui", MODE_PRIVATE)
                .getBoolean("dark_theme", true);
        setTheme(darkTheme ? R.style.AppTheme : R.style.AppThemeLight);
        super.onCreate(savedInstanceState);
        Ui.setDark(darkTheme);
        applySystemBars();

        store = new Store(this);
        io = Executors.newSingleThreadExecutor();
        main = new Handler(Looper.getMainLooper());

        Notify.ensureChannel(this);
        CheckJobService.schedule(this);
        buildUi();
        handleIntent(getIntent());
    }

    private void applySystemBars() {
        getWindow().setStatusBarColor(Ui.BG);
        // Android 7.1 及以下没有浅色导航栏图标，浅色主题下把系统导航栏留深色。
        getWindow().setNavigationBarColor(!darkTheme && Build.VERSION.SDK_INT < Build.VERSION_CODES.O
                ? Color.parseColor("#111318") : Ui.BG);
        int flags = 0;
        if (!darkTheme) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            }
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store == null) return;
        refreshList();
        updateNotifyStatus();
        CheckJobService.schedule(this);
    }

    @Override
    protected void onDestroy() {
        if (io != null) io.shutdownNow();
        super.onDestroy();
    }

    @Override
    public void onBackPressed() {
        if (tabIndex != TAB_QUERY) {
            selectTab(TAB_QUERY);
            return;
        }
        super.onBackPressed();
    }

    // ------------------------------------------------------------ 外壳

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG);

        tabHost = new FrameLayout(this);
        queryPage = buildQueryPage();
        subsPage = buildSubsPage();
        settingsPage = buildSettingsPage();
        tabHost.addView(queryPage, matchFrame());
        tabHost.addView(subsPage, matchFrame());
        tabHost.addView(settingsPage, matchFrame());
        settingsPage.setVisibility(View.GONE);

        root.addView(tabHost, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        View line = new View(this);
        line.setBackgroundColor(Ui.LINE);
        root.addView(line, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));

        root.addView(buildBottomNav(), new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(66)));

        setContentView(root);
        selectTab(TAB_QUERY);
        refreshList();
        updateNotifyStatus();
    }

    private FrameLayout.LayoutParams matchFrame() {
        return new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
    }

    private LinearLayout newPageContent() {
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(18), dp(20), dp(30));
        return content;
    }

    private ScrollView wrapPage(LinearLayout content) {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private void addPageHeader(LinearLayout content, String overline, String title,
                               String subtitle, View right) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);

        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        row.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView over = Ui.text(this, overline, 10.5f, Ui.PRIMARY, true);
        over.setLetterSpacing(0.08f);
        titles.addView(over);

        TextView titleView = Ui.text(this, title, 31, Ui.TEXT, true);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(2);
        titles.addView(titleView, titleLp);

        TextView sub = Ui.text(this, subtitle, 12.5f, Ui.MUTED, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(6);
        titles.addView(sub, subLp);

        if (right != null) {
            LinearLayout.LayoutParams rightLp = new LinearLayout.LayoutParams(dp(44), dp(44));
            rightLp.leftMargin = dp(12);
            rightLp.topMargin = dp(14);
            row.addView(right, rightLp);
        }

        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.bottomMargin = dp(22);
        content.addView(row, rowLp);
    }

    private View circleButton(int iconRes, int tint, View.OnClickListener listener) {
        FrameLayout wrap = new FrameLayout(this);
        wrap.setBackground(Ui.background(this, Ui.SURFACE, 999));
        wrap.setClickable(true);
        wrap.setFocusable(true);
        wrap.setOnClickListener(listener);

        ImageView icon = Ui.icon(this, iconRes, 22, tint);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(22), dp(22));
        iconLp.gravity = Gravity.CENTER;
        wrap.addView(icon, iconLp);
        return wrap;
    }

    // ------------------------------------------------------------ 查询页

    private ScrollView buildQueryPage() {
        LinearLayout content = newPageContent();

        addPageHeader(content, "轻递 · 不登录 · 无广告", "查快递",
                "粘贴单号，物流一动就通知你",
                circleButton(R.drawable.ic_bell, Ui.PRIMARY, v -> onNotifyRowClick()));

        content.addView(buildSearchCard());
        content.addView(buildRecentHeader());
        content.addView(buildRecentEmpty());
        recentContainer = new LinearLayout(this);
        recentContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(recentContainer);
        content.addView(buildPromoCard());

        TextView footer = Ui.text(this,
                "物流数据来自快递100公开查询页，仅供参考。",
                10.5f, Ui.FAINT, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(22);
        content.addView(footer, footerLp);

        return wrapPage(content);
    }

    private View buildSearchCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.background(this, Ui.SURFACE, 28));
        card.setPadding(dp(18), dp(18), dp(18), dp(18));

        LinearLayout labelRow = new LinearLayout(this);
        labelRow.setOrientation(LinearLayout.HORIZONTAL);
        labelRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView label = Ui.text(this, "快递单号", 11.5f, Ui.MUTED, false);
        labelRow.addView(label);
        Space s = new Space(this);
        labelRow.addView(s, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView auto = Ui.text(this, "自动识别", 10.5f, Ui.PRIMARY, true);
        labelRow.addView(auto);
        card.addView(labelRow);

        final LinearLayout numberField = new LinearLayout(this);
        numberField.setOrientation(LinearLayout.HORIZONTAL);
        numberField.setGravity(Gravity.CENTER_VERTICAL);
        numberField.setPadding(dp(14), 0, dp(14), 0);
        numberField.setBackground(Ui.strokeBackground(
                this, Ui.FIELD, Ui.OUTLINE, 22, 1f));

        ImageView searchIcon = Ui.icon(this, R.drawable.ic_nav_search, 20, Ui.MUTED);
        numberField.addView(searchIcon, new LinearLayout.LayoutParams(dp(20), dp(20)));

        numberInput = new EditText(this);
        numberInput.setSingleLine(true);
        numberInput.setTextSize(16);
        numberInput.setTextColor(Ui.TEXT);
        numberInput.setHintTextColor(Ui.FAINT);
        numberInput.setHint("输入或粘贴快递单号");
        numberInput.setBackgroundColor(Color.TRANSPARENT);
        numberInput.setPadding(dp(10), 0, 0, 0);
        numberInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        numberInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        numberInput.setIncludeFontPadding(false);
        numberInput.setGravity(Gravity.CENTER_VERTICAL);
        numberField.addView(numberInput, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.MATCH_PARENT, 1f));

        numberInput.setOnFocusChangeListener((v, hasFocus) -> numberField.setBackground(
                Ui.strokeBackground(this, Ui.FIELD,
                        hasFocus ? Ui.PRIMARY : Ui.OUTLINE, 22, hasFocus ? 1.5f : 1f)));
        numberInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE
                    || (event != null && event.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                subscribe();
                return true;
            }
            return false;
        });

        LinearLayout.LayoutParams fieldLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(60));
        fieldLp.topMargin = dp(9);
        card.addView(numberField, fieldLp);

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(10);
        card.addView(row, rowLp);

        LinearLayout carrierBox = new LinearLayout(this);
        carrierBox.setOrientation(LinearLayout.VERTICAL);
        carrierBox.setGravity(Gravity.CENTER_VERTICAL);
        carrierBox.setPadding(dp(13), dp(7), dp(13), dp(7));
        carrierBox.setBackground(Ui.strokeBackground(
                this, Ui.FIELD, Ui.OUTLINE, 20, 1f));
        carrierBox.setClickable(true);
        carrierBox.setFocusable(true);
        carrierBox.setOnClickListener(v -> showCarrierPicker());
        row.addView(carrierBox, new LinearLayout.LayoutParams(0, dp(60), 1f));

        TextView carrierLabel = Ui.text(this, "快递公司", 9.5f, Ui.MUTED, false);
        carrierBox.addView(carrierLabel);
        carrierValue = Ui.text(this, "自动识别 ▾", 13, Ui.TEXT_2, true);
        carrierValue.setSingleLine(true);
        carrierValue.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams cvLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cvLp.topMargin = dp(2);
        carrierBox.addView(carrierValue, cvLp);

        LinearLayout phoneBox = new LinearLayout(this);
        phoneBox.setOrientation(LinearLayout.VERTICAL);
        phoneBox.setGravity(Gravity.CENTER_VERTICAL);
        phoneBox.setPadding(dp(13), dp(7), dp(13), dp(7));
        phoneBox.setBackground(Ui.strokeBackground(
                this, Ui.FIELD, Ui.OUTLINE, 20, 1f));
        LinearLayout.LayoutParams phoneBoxLp = new LinearLayout.LayoutParams(0, dp(60), 1f);
        phoneBoxLp.leftMargin = dp(10);
        row.addView(phoneBox, phoneBoxLp);

        TextView phoneLabel = Ui.text(this, "手机后四位", 9.5f, Ui.MUTED, false);
        phoneBox.addView(phoneLabel);
        phoneInput = new EditText(this);
        phoneInput.setSingleLine(true);
        phoneInput.setTextSize(13);
        phoneInput.setTextColor(Ui.TEXT);
        phoneInput.setHintTextColor(Ui.FAINT);
        phoneInput.setHint("选填");
        phoneInput.setBackgroundColor(Color.TRANSPARENT);
        phoneInput.setPadding(0, 0, 0, 0);
        phoneInput.setInputType(InputType.TYPE_CLASS_NUMBER);
        phoneInput.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        phoneInput.setIncludeFontPadding(false);
        phoneInput.setGravity(Gravity.CENTER_VERTICAL);
        phoneBox.addView(phoneInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        queryButton = new Button(this);
        queryButton.setText("查询并订阅");
        queryButton.setTextSize(15.5f);
        queryButton.setTextColor(Ui.ON_BUTTON);
        queryButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        queryButton.setAllCaps(false);
        queryButton.setBackground(Ui.primaryButtonBackground(this));
        queryButton.setStateListAnimator(null);
        queryButton.setPadding(0, 0, 0, 0);
        queryButton.setOnClickListener(v -> subscribe());
        LinearLayout.LayoutParams btnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(54));
        btnLp.topMargin = dp(14);
        card.addView(queryButton, btnLp);

        TextView note = Ui.text(this,
                "第一次查询后自动加入订阅 · 不登录 · 不会扣费",
                10.5f, Ui.MUTED, false);
        note.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(10);
        card.addView(note, noteLp);

        return card;
    }

    private View buildRecentHeader() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(26);
        lp.bottomMargin = dp(10);
        row.setLayoutParams(lp);

        TextView title = Ui.text(this, "最近订阅", 17.5f, Ui.TEXT, true);
        row.addView(title);
        Space space = new Space(this);
        row.addView(space, new LinearLayout.LayoutParams(0, 1, 1f));

        queryAll = Ui.text(this, "查看全部 ›", 12, Ui.PRIMARY, true);
        queryAll.setPadding(dp(8), dp(6), 0, dp(6));
        queryAll.setOnClickListener(v -> selectTab(TAB_SUBS));
        row.addView(queryAll);
        return row;
    }

    private View buildRecentEmpty() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.background(this, Ui.SURFACE_LOW, 24));
        card.setPadding(dp(16), dp(18), dp(16), dp(18));
        card.setOnClickListener(v -> {
            selectTab(TAB_QUERY);
            if (numberInput != null) {
                numberInput.requestFocus();
                showKeyboard(numberInput);
            }
        });

        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(Ui.background(this, Ui.SURFACE_HIGH, 999));
        ImageView icon = Ui.icon(this, R.drawable.ic_nav_box, 21, Ui.PRIMARY);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(21), dp(21));
        iconLp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, iconLp);
        card.addView(iconWrap, new LinearLayout.LayoutParams(dp(42), dp(42)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textsLp.leftMargin = dp(12);
        card.addView(texts, textsLp);

        texts.addView(Ui.text(this, "还没有订阅", 14, Ui.TEXT, true));
        TextView sub = Ui.text(this, "查一个快递，订阅会自动出现在这里。", 11.5f, Ui.MUTED, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(3);
        texts.addView(sub, subLp);

        queryEmpty = card;
        return card;
    }

    private View buildPromoCard() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBackground(Ui.background(this, Ui.SURFACE_LOW, 24));
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(16);
        card.setLayoutParams(lp);

        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(Ui.background(this, Ui.SURFACE_HIGH, 999));
        ImageView icon = Ui.icon(this, R.drawable.ic_info, 20, Ui.PRIMARY);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(20), dp(20));
        iconLp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, iconLp);
        card.addView(iconWrap, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textsLp.leftMargin = dp(12);
        card.addView(texts, textsLp);
        texts.addView(Ui.text(this, "为什么没有广告？", 13.5f, Ui.TEXT, true));
        TextView sub = Ui.text(this,
                "不卖会员、不接广告，查询走公开物流接口，数据只留在本机。",
                11.5f, Ui.MUTED, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(3);
        texts.addView(sub, subLp);
        return card;
    }

    // ------------------------------------------------------------ 订阅页

    private ScrollView buildSubsPage() {
        LinearLayout content = newPageContent();

        refreshAllIcon = Ui.icon(this, R.drawable.ic_refresh, 22, Ui.PRIMARY);
        FrameLayout refreshWrap = new FrameLayout(this);
        refreshWrap.setBackground(Ui.background(this, Ui.SURFACE, 999));
        refreshWrap.setClickable(true);
        refreshWrap.setFocusable(true);
        refreshWrap.setContentDescription("全部刷新");
        FrameLayout.LayoutParams rIconLp = new FrameLayout.LayoutParams(dp(22), dp(22));
        rIconLp.gravity = Gravity.CENTER;
        refreshWrap.addView(refreshAllIcon, rIconLp);
        refreshWrap.setOnClickListener(v -> refreshAll());

        addPageHeader(content, "自动检查 · 物流变化通知", "订阅",
                "每 30 分钟检查一次，省电模式可能延后",
                refreshWrap);

        subsSubtitle = Ui.text(this, "", 12, Ui.MUTED, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.bottomMargin = dp(12);
        content.addView(subsSubtitle, subLp);

        subsEmpty = buildSubsEmpty();
        content.addView(subsEmpty);

        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(listContainer);

        TextView footer = Ui.text(this,
                "系统会在后台自动检查；强行停止 App 后检查会暂停，重新打开即可恢复。",
                10.5f, Ui.FAINT, false);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(18);
        content.addView(footer, footerLp);

        return wrapPage(content);
    }

    private View buildSubsEmpty() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setGravity(Gravity.CENTER_HORIZONTAL);
        card.setBackground(Ui.background(this, Ui.SURFACE, 28));
        card.setPadding(dp(24), dp(32), dp(24), dp(30));

        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(Ui.background(this, Ui.SURFACE_HIGH, 999));
        ImageView icon = Ui.icon(this, R.drawable.ic_nav_box, 26, Ui.PRIMARY);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(26), dp(26));
        iconLp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, iconLp);
        card.addView(iconWrap, new LinearLayout.LayoutParams(dp(56), dp(56)));

        TextView title = Ui.text(this, "还没有订阅", 17, Ui.TEXT, true);
        title.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.topMargin = dp(14);
        card.addView(title, titleLp);

        TextView body = Ui.text(this,
                "输入单号，第一次查询后自动加入订阅。\n物流有变化时，轻递会发通知。",
                12, Ui.MUTED, false);
        body.setGravity(Gravity.CENTER);
        body.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = dp(6);
        card.addView(body, bodyLp);

        Button go = new Button(this);
        go.setText("去查快递");
        go.setTextSize(13);
        go.setTextColor(Ui.ON_BUTTON);
        go.setAllCaps(false);
        go.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        go.setBackground(Ui.primaryButtonBackground(this));
        go.setStateListAnimator(null);
        go.setPadding(dp(20), 0, dp(20), 0);
        go.setOnClickListener(v -> {
            selectTab(TAB_QUERY);
            if (numberInput != null) {
                numberInput.requestFocus();
                showKeyboard(numberInput);
            }
        });
        LinearLayout.LayoutParams goLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, dp(40));
        goLp.topMargin = dp(18);
        card.addView(go, goLp);

        return card;
    }

    // ------------------------------------------------------------ 设置页

    private ScrollView buildSettingsPage() {
        LinearLayout content = newPageContent();
        addPageHeader(content, "轻递 · 免费且无广告", "设置",
                "外观、通知、关于和本机数据", null);

        addSectionLabel(content, "外观");
        LinearLayout appearanceGroup = new LinearLayout(this);
        appearanceGroup.setOrientation(LinearLayout.VERTICAL);
        appearanceGroup.setBackground(Ui.background(this, Ui.SURFACE, 24));
        LinearLayout themeRow = buildSettingRow(R.drawable.ic_theme, "深色模式",
                "关闭后使用白色主题", false, false, false, null);
        Switch themeSwitch = new Switch(this);
        themeSwitch.setChecked(darkTheme);
        themeSwitch.setShowText(false);
        themeSwitch.setContentDescription("切换深色或浅色主题");
        LinearLayout.LayoutParams switchLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        switchLp.leftMargin = dp(8);
        themeRow.addView(themeSwitch, switchLp);
        themeRow.setClickable(true);
        themeRow.setFocusable(true);
        themeRow.setOnClickListener(v -> themeSwitch.toggle());
        themeSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked == darkTheme) return;
            getSharedPreferences("qingdi_ui", MODE_PRIVATE)
                    .edit().putBoolean("dark_theme", isChecked).apply();
            recreate();
        });
        appearanceGroup.addView(themeRow);
        content.addView(appearanceGroup);

        addSectionLabel(content, "通知与检查");
        LinearLayout group = new LinearLayout(this);
        group.setOrientation(LinearLayout.VERTICAL);
        group.setBackground(Ui.background(this, Ui.SURFACE, 24));

        group.addView(buildSettingRow(R.drawable.ic_bell, "通知提醒", "",
                false, true, true, v -> onNotifyRowClick()));
        group.addView(groupDivider());
        group.addView(buildSettingRow(R.drawable.ic_clock, "自动检查", "约每 30 分钟 · 由系统调度",
                false, true, false, v -> showAutoCheckInfo()));
        group.addView(groupDivider());
        group.addView(buildSettingRow(R.drawable.ic_info, "数据来源", "快递100公开查询页",
                false, true, false, v -> showDataSourceInfo()));
        content.addView(group);

        addSectionLabel(content, "订阅数据");
        LinearLayout dataGroup = new LinearLayout(this);
        dataGroup.setOrientation(LinearLayout.VERTICAL);
        dataGroup.setBackground(Ui.background(this, Ui.SURFACE, 24));
        dataGroup.addView(buildSettingRow(R.drawable.ic_trash, "清空全部订阅",
                "删除本机的订阅记录，不再自动检查", true, true, false,
                v -> confirmClearAll()));
        content.addView(dataGroup);

        addSectionLabel(content, "关于");
        LinearLayout aboutGroup = new LinearLayout(this);
        aboutGroup.setOrientation(LinearLayout.VERTICAL);
        aboutGroup.setBackground(Ui.background(this, Ui.SURFACE, 24));
        aboutGroup.addView(buildSettingRow(R.drawable.ic_info, "关于轻递",
                "版本 " + AppConfig.VERSION + " · 开源与免责声明", false, true, false,
                v -> showAbout()));
        aboutGroup.addView(groupDivider());
        aboutGroup.addView(buildSettingRow(R.drawable.ic_heart, "支持开发",
                "微信赞赏码 · 完全自愿，不影响任何功能", false, true, false,
                v -> showDonate()));
        aboutGroup.addView(groupDivider());
        aboutGroup.addView(buildSettingRow(R.drawable.ic_info, "GitHub 仓库",
                "github.com/" + AppConfig.GITHUB_HANDLE + "/qingdi · 浏览器打开",
                false, true, false, v -> openBrowser(AppConfig.GITHUB_URL)));
        aboutGroup.addView(groupDivider());
        aboutGroup.addView(buildSettingRow(R.drawable.ic_info, "免责声明",
                "点击通过浏览器查看完整说明", false, true, false,
                v -> openBrowser(AppConfig.DISCLAIMER_URL)));
        content.addView(aboutGroup);

        TextView footer = Ui.text(this,
                "物流数据仅供参考，公开接口可能延迟或调整。\n"
                        + "通知权限未开启时，订阅仍会保留，但收不到提醒。",
                10.5f, Ui.FAINT, false);
        footer.setGravity(Gravity.CENTER);
        footer.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(24);
        content.addView(footer, footerLp);

        return wrapPage(content);
    }

    private void addSectionLabel(LinearLayout content, String text) {
        TextView label = Ui.text(this, text, 11.5f, Ui.MUTED, true);
        label.setLetterSpacing(0.04f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(8);
        content.addView(label, lp);
    }

    private View groupDivider() {
        View line = new View(this);
        line.setBackgroundColor(Ui.LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        lp.leftMargin = dp(16);
        lp.rightMargin = dp(16);
        line.setLayoutParams(lp);
        return line;
    }

    private LinearLayout buildSettingRow(int iconRes, String title, String subtitle,
                                         boolean danger, boolean chevron,
                                         boolean bindNotify, View.OnClickListener listener) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(14), dp(14), dp(14));
        if (listener != null) {
            row.setClickable(true);
            row.setFocusable(true);
            row.setOnClickListener(listener);
        }

        FrameLayout iconWrap = new FrameLayout(this);
        iconWrap.setBackground(Ui.background(this,
                danger ? Ui.RED_BG : Ui.SURFACE_HIGH, 999));
        ImageView icon = Ui.icon(this, iconRes, 19, danger ? Ui.RED : Ui.PRIMARY);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(19), dp(19));
        iconLp.gravity = Gravity.CENTER;
        iconWrap.addView(icon, iconLp);
        row.addView(iconWrap, new LinearLayout.LayoutParams(dp(38), dp(38)));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textsLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textsLp.leftMargin = dp(12);
        row.addView(texts, textsLp);

        TextView titleView = Ui.text(this, title, 14.5f, danger ? Ui.RED : Ui.TEXT, true);
        texts.addView(titleView);

        TextView subView = Ui.text(this, subtitle, 11.5f, Ui.MUTED, false);
        subView.setMaxLines(2);
        subView.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subLp.topMargin = dp(2);
        texts.addView(subView, subLp);
        if (bindNotify) notifyStatus = subView;

        if (chevron) {
            ImageView more = Ui.icon(this, R.drawable.ic_chevron_right, 18, Ui.FAINT);
            LinearLayout.LayoutParams moreLp = new LinearLayout.LayoutParams(dp(18), dp(18));
            moreLp.leftMargin = dp(8);
            row.addView(more, moreLp);
        }
        return row;
    }

    private void updateNotifyStatus() {
        if (notifyStatus == null) return;
        boolean can = Notify.canNotify(this);
        notifyStatus.setText(can ? "已开启 · 物流变化会通知你" : "未开启 · 点击开启通知");
        notifyStatus.setTextColor(can ? Ui.MUTED : Ui.RED);
    }

    private void onNotifyRowClick() {
        if (Notify.canNotify(this)) {
            openNotificationSettings();
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                != PackageManager.PERMISSION_GRANTED) {
            SharedPreferences prefs = getSharedPreferences("qingdi_ui", MODE_PRIVATE);
            if (!prefs.getBoolean("asked_notify", false)) {
                prefs.edit().putBoolean("asked_notify", true).apply();
                requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},
                        REQ_NOTIFICATION);
                return;
            }
        }
        openNotificationSettings();
    }

    private void openNotificationSettings() {
        try {
            Intent intent;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            } else {
                intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
            }
            startActivity(intent);
        } catch (Exception e) {
            try {
                startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.parse("package:" + getPackageName())));
            } catch (Exception ignored) {
                toast("请到系统设置里打开轻递的通知权限");
            }
        }
    }

    private void showAutoCheckInfo() {
        new AlertDialog.Builder(this)
                .setTitle("自动检查")
                .setMessage("订阅后由 Android 的 JobScheduler 约每 30 分钟检查一次，"
                        + "不需要 App 一直开着，也不会常驻通知。\n\n"
                        + "省电模式或厂商后台限制可能让检查延后；"
                        + "打开 App 点订阅页右上角的刷新按钮可以立即检查。")
                .setPositiveButton("知道了", null)
                .show();
    }

    private void showDataSourceInfo() {
        new AlertDialog.Builder(this)
                .setTitle("数据来源")
                .setMessage("查询数据来自快递100公开查询页，免登录、免密钥，仅供参考。\n\n"
                        + "单号只会发送给该查询接口，订阅记录只保存在本机，"
                        + "没有账号、广告或分析 SDK。")
                .setPositiveButton("知道了", null)
                .show();
    }

    private void showAbout() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(Ui.background(this, Ui.SURFACE, 28));
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(22), dp(22), dp(18));
        scroll.addView(box, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout closeRow = new LinearLayout(this);
        closeRow.setOrientation(LinearLayout.HORIZONTAL);
        closeRow.setGravity(Gravity.END);
        TextView close = Ui.text(this, "×", 26, Ui.MUTED, false);
        close.setPadding(dp(10), 0, 0, dp(2));
        close.setOnClickListener(v -> dialog.dismiss());
        closeRow.addView(close);
        box.addView(closeRow);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.mipmap.ic_launcher);
        logo.setAdjustViewBounds(true);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(64), dp(64));
        logoLp.gravity = Gravity.CENTER_HORIZONTAL;
        logoLp.topMargin = dp(-8);
        box.addView(logo, logoLp);

        TextView name = Ui.text(this, "轻递", 24, Ui.TEXT, true);
        name.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nameLp.topMargin = dp(10);
        box.addView(name, nameLp);

        TextView version = Ui.text(this, "版本 " + AppConfig.VERSION + " · 免费 · 无广告 · 不登录",
                12, Ui.MUTED, false);
        version.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams versionLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        versionLp.topMargin = dp(3);
        box.addView(version, versionLp);

        TextView intro = Ui.text(this,
                "查快递、订阅物流，物流有变化时通知你。\n"
                        + "输入单号即可使用，不需要账号。",
                12, Ui.TEXT_2, false);
        intro.setGravity(Gravity.CENTER);
        intro.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams introLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        introLp.topMargin = dp(12);
        box.addView(intro, introLp);

        LinearLayout links = new LinearLayout(this);
        links.setOrientation(LinearLayout.VERTICAL);
        links.setBackground(Ui.background(this, Ui.SURFACE_LOW, 20));
        LinearLayout.LayoutParams linksLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        linksLp.topMargin = dp(18);
        box.addView(links, linksLp);

        links.addView(buildSettingRow(R.drawable.ic_info, "GitHub 仓库",
                "github.com/" + AppConfig.GITHUB_HANDLE + "/qingdi · 浏览器打开",
                false, true, false, v -> openBrowser(AppConfig.GITHUB_URL)));
        links.addView(groupDivider());
        links.addView(buildSettingRow(R.drawable.ic_info, "完整免责声明",
                "点击通过浏览器跳转", false, true, false,
                v -> openBrowser(AppConfig.DISCLAIMER_URL)));
        links.addView(groupDivider());
        links.addView(buildSettingRow(R.drawable.ic_info, "开源许可",
                "MIT License · 点击在浏览器查看", false, true, false,
                v -> openBrowser(AppConfig.LICENSE_URL)));

        TextView disclaimer = Ui.text(this, AppConfig.SHORT_DISCLAIMER,
                11.5f, Ui.MUTED, false);
        disclaimer.setLineSpacing(dp(3), 1f);
        disclaimer.setBackground(Ui.background(this, Ui.SURFACE_LOW, 18));
        disclaimer.setPadding(dp(14), dp(13), dp(14), dp(13));
        LinearLayout.LayoutParams disclaimerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        disclaimerLp.topMargin = dp(14);
        box.addView(disclaimer, disclaimerLp);

        TextView author = Ui.text(this,
                "作者 " + AppConfig.AUTHOR + "  ·  @" + AppConfig.GITHUB_HANDLE,
                11, Ui.FAINT, false);
        author.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams authorLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        authorLp.topMargin = dp(14);
        box.addView(author, authorLp);

        Button closeBtn = new Button(this);
        closeBtn.setText("关闭");
        closeBtn.setTextSize(14);
        closeBtn.setAllCaps(false);
        closeBtn.setTextColor(Ui.ON_BUTTON);
        closeBtn.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        closeBtn.setBackground(Ui.primaryButtonBackground(this));
        closeBtn.setStateListAnimator(null);
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams closeBtnLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48));
        closeBtnLp.topMargin = dp(16);
        box.addView(closeBtn, closeBtnLp);

        dialog.setContentView(scroll);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.86f);
            window.setLayout(width, height);
            window.setGravity(Gravity.CENTER);
        }
    }

    // ------------------------------------------------------------ 支持开发

    private void showDonate() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(Ui.background(this, Ui.SURFACE, 28));
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(16), dp(16), dp(18));
        scroll.addView(box, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(18), dp(18), dp(18), dp(18));
        GradientDrawable heroBg = new GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT,
                darkTheme
                        ? new int[]{Color.parseColor("#38446B"), Color.parseColor("#6A405D")}
                        : new int[]{Color.parseColor("#4E5D8A"), Color.parseColor("#7A4E78")});
        heroBg.setCornerRadius(dp(24));
        hero.setBackground(heroBg);

        TextView heart = Ui.text(this, "♥", 23, Color.WHITE, true);
        heart.setGravity(Gravity.CENTER);
        heart.setBackground(Ui.background(this, Color.parseColor("#33FFFFFF"), 999));
        hero.addView(heart, new LinearLayout.LayoutParams(dp(46), dp(46)));

        LinearLayout heroTexts = new LinearLayout(this);
        heroTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams heroTextsLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        heroTextsLp.leftMargin = dp(13);
        hero.addView(heroTexts, heroTextsLp);
        heroTexts.addView(Ui.text(this, "支持开发", 21, Color.WHITE, true));
        TextView heroSub = Ui.text(this, "你的支持，是持续维护与更新的动力", 11.5f,
                Color.parseColor("#E6E9FF"), false);
        LinearLayout.LayoutParams heroSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroSubLp.topMargin = dp(3);
        heroTexts.addView(heroSub, heroSubLp);
        box.addView(hero);

        TextView donateTitle = Ui.text(this, "♥  微信扫码捐赠", 15.5f, Ui.TEXT, true);
        donateTitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams donateTitleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        donateTitleLp.topMargin = dp(18);
        box.addView(donateTitle, donateTitleLp);

        TextView authorChip = Ui.text(this,
                "作者 " + AppConfig.AUTHOR + "  ·  @" + AppConfig.GITHUB_HANDLE,
                11, Ui.PRIMARY, true);
        authorChip.setGravity(Gravity.CENTER);
        authorChip.setBackground(Ui.background(this, Ui.PRIMARY_CONTAINER, 999));
        authorChip.setPadding(dp(12), dp(5), dp(12), dp(5));
        LinearLayout.LayoutParams authorChipLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        authorChipLp.gravity = Gravity.CENTER_HORIZONTAL;
        authorChipLp.topMargin = dp(9);
        box.addView(authorChip, authorChipLp);

        LinearLayout qrCard = new LinearLayout(this);
        qrCard.setOrientation(LinearLayout.VERTICAL);
        qrCard.setGravity(Gravity.CENTER_HORIZONTAL);
        qrCard.setBackground(Ui.background(this, Color.WHITE, 20));
        qrCard.setPadding(dp(10), dp(10), dp(10), dp(10));
        qrCard.setClipToOutline(true);
        LinearLayout.LayoutParams qrCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        qrCardLp.topMargin = dp(14);
        box.addView(qrCard, qrCardLp);

        ImageView qr = new ImageView(this);
        qr.setImageResource(R.drawable.donate_code);
        qr.setAdjustViewBounds(true);
        qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
        qrCard.addView(qr, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView saveHint = Ui.text(this,
                "保存二维码到相册后，打开微信「扫一扫」→ 相册选择图片即可。",
                11.5f, Ui.MUTED, false);
        saveHint.setGravity(Gravity.CENTER);
        saveHint.setLineSpacing(dp(3), 1f);
        LinearLayout.LayoutParams saveHintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        saveHintLp.topMargin = dp(12);
        box.addView(saveHint, saveHintLp);

        TextView note = Ui.text(this, AppConfig.DONATE_THANKS,
                12, Ui.TEXT_2, false);
        note.setLineSpacing(dp(3), 1f);
        note.setBackground(Ui.background(this, Ui.PRIMARY_CONTAINER, 18));
        note.setPadding(dp(14), dp(13), dp(14), dp(13));
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteLp.topMargin = dp(14);
        box.addView(note, noteLp);

        TextView browserLink = Ui.text(this, "项目主页 · 点击在浏览器中打开",
                11.5f, Ui.PRIMARY, true);
        browserLink.setGravity(Gravity.CENTER);
        browserLink.setPadding(0, dp(14), 0, dp(4));
        browserLink.setOnClickListener(v -> openBrowser(AppConfig.GITHUB_URL));
        box.addView(browserLink);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(12);
        box.addView(actions, actionsLp);

        Button save = new Button(this);
        save.setText("保存赞赏码");
        save.setTextSize(14);
        save.setAllCaps(false);
        save.setTextColor(Ui.ON_BUTTON);
        save.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        save.setBackground(Ui.primaryButtonBackground(this));
        save.setStateListAnimator(null);
        save.setPadding(0, 0, 0, 0);
        save.setOnClickListener(v -> saveDonateCode());
        actions.addView(save, new LinearLayout.LayoutParams(0, dp(48), 1.35f));

        Button close = new Button(this);
        close.setText("关闭");
        close.setTextSize(14);
        close.setAllCaps(false);
        close.setTextColor(Ui.TEXT_2);
        close.setBackground(Ui.background(this, Ui.SURFACE_HIGH, 999));
        close.setStateListAnimator(null);
        close.setPadding(0, 0, 0, 0);
        close.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(0, dp(48), 1f);
        closeLp.leftMargin = dp(8);
        actions.addView(close, closeLp);

        TextView footer = Ui.text(this,
                "赞赏码由作者提供；轻递不会记录支付信息。感谢每一份支持。",
                10, Ui.FAINT, false);
        footer.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams footerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        footerLp.topMargin = dp(10);
        box.addView(footer, footerLp);

        dialog.setContentView(scroll);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.94f);
            int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.9f);
            window.setLayout(width, height);
            window.setGravity(Gravity.CENTER);
        }
    }

    private void saveDonateCode() {
        if (Build.VERSION.SDK_INT <= 28
                && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE},
                    REQ_SAVE_CODE);
            return;
        }

        Bitmap bitmap = BitmapFactory.decodeResource(getResources(), R.drawable.donate_code);
        if (bitmap == null) {
            toast("赞赏码读取失败");
            return;
        }

        try {
            if (Build.VERSION.SDK_INT >= 29) {
                String fileName = "qingdi_donate_" + System.currentTimeMillis() + ".png";
                ContentValues values = new ContentValues();
                values.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                values.put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/轻递");
                values.put(MediaStore.Images.Media.IS_PENDING, 1);
                Uri uri = getContentResolver().insert(
                        MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                if (uri == null) throw new Exception("insert failed");
                OutputStream out = getContentResolver().openOutputStream(uri);
                if (out == null) throw new Exception("open failed");
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                out.close();
                values.clear();
                values.put(MediaStore.Images.Media.IS_PENDING, 0);
                getContentResolver().update(uri, values, null, null);
                toast("已保存到相册，打开微信扫一扫 → 相册选择即可");
            } else {
                String url = MediaStore.Images.Media.insertImage(
                        getContentResolver(), bitmap, "轻递赞赏码", "支持开发");
                if (url == null) throw new Exception("save failed");
                toast("已保存到相册，打开微信扫一扫 → 相册选择即可");
            }
        } catch (Exception e) {
            toast("保存失败，请检查存储权限后再试");
        } finally {
            bitmap.recycle();
        }
    }

    private void openBrowser(String url) {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addCategory(Intent.CATEGORY_BROWSABLE);
            startActivity(intent);
        } catch (Exception e) {
            toast("没有可用的浏览器，无法打开链接");
        }
    }

    private void confirmClearAll() {
        final List<Store.Shipment> items = store.load();
        if (items.isEmpty()) {
            toast("现在没有订阅");
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("清空全部订阅？")
                .setMessage("将删除 " + items.size() + " 个订阅，之后不再自动检查。")
                .setNegativeButton("取消", null)
                .setPositiveButton("清空", (dialog, which) -> {
                    store.saveAll(new ArrayList<>());
                    refreshList();
                    toast("订阅已清空");
                })
                .show();
    }

    // ------------------------------------------------------------ 底部导航

    private View buildBottomNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER);
        bar.setBackgroundColor(Ui.BG);
        bar.setPadding(dp(10), dp(4), dp(10), dp(4));

        bar.addView(navItem(TAB_QUERY, R.drawable.ic_nav_search, "查快递"), navLp());
        bar.addView(navItem(TAB_SUBS, R.drawable.ic_nav_box, "订阅"), navLp());
        bar.addView(navItem(TAB_SETTINGS, R.drawable.ic_nav_settings, "设置"), navLp());
        return bar;
    }

    private LinearLayout.LayoutParams navLp() {
        return new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f);
    }

    private View navItem(final int index, int iconRes, String label) {
        LinearLayout item = new LinearLayout(this);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER);
        item.setClickable(true);
        item.setFocusable(true);
        item.setOnClickListener(v -> selectTab(index));

        FrameLayout pill = new FrameLayout(this);
        pill.setBackgroundColor(Color.TRANSPARENT);
        ImageView icon = Ui.icon(this, iconRes, 21, Ui.MUTED);
        FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(dp(21), dp(21));
        iconLp.gravity = Gravity.CENTER;
        pill.addView(icon, iconLp);
        item.addView(pill, new LinearLayout.LayoutParams(dp(56), dp(30)));

        TextView text = Ui.text(this, label, 10.5f, Ui.MUTED, false);
        text.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.topMargin = dp(3);
        item.addView(text, textLp);

        navPills[index] = pill;
        navIcons[index] = icon;
        navLabels[index] = text;
        return item;
    }

    private void selectTab(int index) {
        tabIndex = index;
        queryPage.setVisibility(index == TAB_QUERY ? View.VISIBLE : View.GONE);
        subsPage.setVisibility(index == TAB_SUBS ? View.VISIBLE : View.GONE);
        settingsPage.setVisibility(index == TAB_SETTINGS ? View.VISIBLE : View.GONE);

        for (int i = 0; i < 3; i++) {
            boolean selected = i == index;
            navPills[i].setBackground(selected
                    ? Ui.background(this, Ui.NAV_SELECTED, 999)
                    : new ColorDrawable(Color.TRANSPARENT));
            navIcons[i].setColorFilter(selected ? Ui.PRIMARY : Ui.MUTED);
            navLabels[i].setTextColor(selected ? Ui.TEXT : Ui.MUTED);
            navLabels[i].setTypeface(Typeface.create("sans-serif-medium",
                    selected ? Typeface.BOLD : Typeface.NORMAL));
        }
        if (index != TAB_QUERY) hideKeyboard();
        if (index == TAB_SETTINGS) updateNotifyStatus();
        if (index == TAB_SUBS) refreshList();
    }

    // ------------------------------------------------------------ 订阅列表

    private void refreshList() {
        if (recentContainer == null || listContainer == null) return;
        List<Store.Shipment> items = store.load();
        int count = items.size();

        subsSubtitle.setText(count == 0
                ? "还没有订阅，去查一个快递吧"
                : "共 " + count + " 个 · 每 30 分钟自动检查");
        queryAll.setVisibility(count > 0 ? View.VISIBLE : View.GONE);

        queryEmpty.setVisibility(count > 0 ? View.GONE : View.VISIBLE);
        recentContainer.setVisibility(count > 0 ? View.VISIBLE : View.GONE);
        recentContainer.removeAllViews();
        listContainer.removeAllViews();
        subsEmpty.setVisibility(count > 0 ? View.GONE : View.VISIBLE);
        listContainer.setVisibility(count > 0 ? View.VISIBLE : View.GONE);

        for (int i = 0; i < Math.min(3, count); i++) {
            View card = buildShipmentCard(items.get(i));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            recentContainer.addView(card, lp);
        }

        if (count > 0) {
            for (Store.Shipment s : items) {
                View card = buildShipmentCard(s);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.bottomMargin = dp(10);
                listContainer.addView(card, lp);
            }
        }
        refreshAllIcon.setAlpha(refreshingAll ? 0.35f : 1f);
        updateNotifyStatus();
    }

    private View buildShipmentCard(final Store.Shipment s) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.background(this, Ui.SURFACE, 24));
        card.setPadding(dp(16), dp(15), dp(16), dp(14));
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(v -> showDetail(s, false));
        card.setOnLongClickListener(v -> {
            copyText(s.number);
            toast("单号已复制");
            return true;
        });

        LinearLayout top = new LinearLayout(this);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView carrier = Ui.text(this, s.carrierName, 10.5f, Ui.PRIMARY, true);
        carrier.setBackground(Ui.background(this, Ui.CHIP_BG, 999));
        carrier.setPadding(dp(9), dp(3), dp(9), dp(3));
        top.addView(carrier);

        if (s.unread) {
            TextView fresh = Ui.text(this, "有更新", 9.5f, Ui.ORANGE, true);
            fresh.setBackground(Ui.background(this, Ui.ORANGE_BG, 999));
            fresh.setPadding(dp(8), dp(3), dp(8), dp(3));
            LinearLayout.LayoutParams freshLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            freshLp.leftMargin = dp(6);
            top.addView(fresh, freshLp);
        }

        Space space = new Space(this);
        top.addView(space, new LinearLayout.LayoutParams(0, 1, 1f));

        TextView status = Ui.text(this, s.statusText.length() > 0 ? s.statusText : "待更新",
                10.5f, Ui.statusColor(s), true);
        status.setBackground(Ui.background(this, Ui.statusBg(s), 999));
        status.setPadding(dp(9), dp(3), dp(9), dp(3));
        top.addView(status);
        card.addView(top);

        TextView number = Ui.mono(this, s.number, 15.5f, Ui.TEXT, true);
        number.setLetterSpacing(0.02f);
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        numLp.topMargin = dp(10);
        card.addView(number, numLp);

        String latest = s.latestContext;
        if (latest == null || latest.length() == 0) latest = "等待物流更新…";
        TextView context = Ui.text(this, latest, 12.5f, Ui.TEXT_2, false);
        context.setMaxLines(2);
        context.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams ctxLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        ctxLp.topMargin = dp(5);
        card.addView(context, ctxLp);

        LinearLayout bottom = new LinearLayout(this);
        bottom.setOrientation(LinearLayout.HORIZONTAL);
        bottom.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bottomLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bottomLp.topMargin = dp(9);
        card.addView(bottom, bottomLp);

        String time = s.latestTime.length() > 0 ? s.latestTime : Ui.fullTime(s.updatedAt);
        bottom.addView(Ui.text(this, time, 10.5f, Ui.FAINT, false));

        Space bottomSpace = new Space(this);
        bottom.addView(bottomSpace, new LinearLayout.LayoutParams(0, 1, 1f));

        bottom.addView(Ui.text(this, "查看详情 ›", 11.5f, Ui.PRIMARY, true));
        return card;
    }

    // ------------------------------------------------------------ 查询交互

    private void showCarrierPicker() {
        List<TrackApi.Carrier> carriers = TrackApi.commonCarriers();
        final String[] labels = new String[carriers.size() + 1];
        labels[0] = "自动识别（推荐）";
        int checked = 0;
        for (int i = 0; i < carriers.size(); i++) {
            labels[i + 1] = carriers.get(i).name;
            if (carriers.get(i).code.equals(selectedCarrierCode)) checked = i + 1;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("选择快递公司");
        builder.setSingleChoiceItems(labels, checked, (dialog, which) -> {
            if (which == 0) {
                selectedCarrierCode = null;
                selectedCarrierName = null;
            } else {
                TrackApi.Carrier c = carriers.get(which - 1);
                selectedCarrierCode = c.code;
                selectedCarrierName = c.name;
            }
            carrierValue.setText(selectedCarrierName == null ? "自动识别 ▾" : selectedCarrierName + " ▾");
            carrierValue.setTextColor(Ui.TEXT);
            dialog.dismiss();
        });
        builder.setNegativeButton("取消", null);
        builder.show();
    }

    private void subscribe() {
        if (querying) return;
        final String number = normalizeNumber(numberInput.getText().toString());
        if (number.length() < 6 || !number.matches("[A-Z0-9]{6,32}")) {
            toast("单号格式不对，请输入 6–32 位字母或数字");
            numberInput.requestFocus();
            return;
        }
        String phone = phoneInput.getText().toString().trim();
        if (phone.length() > 0 && phone.length() != 4) {
            toast("手机号后四位需要填满 4 位");
            phoneInput.requestFocus();
            return;
        }

        final String finalPhone = phone;
        final String fixedCode = selectedCarrierCode;
        final String fixedName = selectedCarrierName;

        if (store.load().size() >= MAX_SUBSCRIPTIONS) {
            toast("订阅已满（最多 " + MAX_SUBSCRIPTIONS + " 个），先删掉一些吧");
            return;
        }

        hideKeyboard();
        setQuerying(true);

        io.execute(() -> {
            try {
                String code = fixedCode;
                String name = fixedName;
                if (code == null || name == null) {
                    TrackApi.Carrier detected = TrackApi.detect(number);
                    if (detected == null) {
                        throw new TrackApi.ApiException("没识别出快递公司，请手动选择一下");
                    }
                    code = detected.code;
                    name = detected.name;
                }

                TrackApi.Result result = TrackApi.query(code, number, finalPhone);
                String id = Store.idOf(code, number);
                Store.Shipment shipment = store.find(id);
                boolean isNew = shipment == null;
                if (shipment == null) {
                    shipment = new Store.Shipment();
                    shipment.id = id;
                    shipment.number = number;
                }

                if (!"empty".equals(result.signature) || shipment.events.isEmpty()) {
                    CheckJobService.apply(shipment, result);
                }
                if (shipment.signature == null || shipment.signature.length() == 0) {
                    shipment.signature = "empty";
                }
                shipment.carrierCode = code;
                shipment.carrierName = name;
                shipment.phone = finalPhone;
                shipment.unread = false;
                shipment.updatedAt = System.currentTimeMillis();
                store.upsert(shipment);
                CheckJobService.schedule(MainActivity.this);

                final Store.Shipment done = shipment;
                final boolean added = isNew;
                main.post(() -> {
                    if (isFinishing()) return;
                    setQuerying(false);
                    numberInput.setText("");
                    refreshList();
                    selectTab(TAB_QUERY);
                    showDetail(done, added);
                    if (added) {
                        toast("已加入订阅，物流有变化会通知你");
                    } else {
                        toast("已刷新并更新订阅");
                    }
                    ensureNotificationPermission();
                });
            } catch (Exception e) {
                String message = e.getMessage();
                if (message == null || message.length() == 0) message = "查询失败，请稍后再试";
                final String finalMessage = message;
                main.post(() -> {
                    if (isFinishing()) return;
                    setQuerying(false);
                    toast(finalMessage);
                });
            }
        });
    }

    private void refreshAll() {
        if (refreshingAll || querying) return;
        final List<Store.Shipment> items = store.load();
        if (items.isEmpty()) {
            toast("还没有订阅，先查一个快递吧");
            return;
        }

        refreshingAll = true;
        refreshAllIcon.setAlpha(0.35f);
        queryButton.setEnabled(false);
        queryButton.setAlpha(0.65f);
        queryButton.setTextColor(Ui.MUTED);
        final ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("正在刷新 " + items.size() + " 个订阅…");
        progress.setCancelable(true);
        progress.show();

        io.execute(() -> {
            int changed = 0;
            int failed = 0;
            for (Store.Shipment snapshot : items) {
                Store.Shipment s = store.find(snapshot.id);
                if (s == null) continue;
                try {
                    TrackApi.Result result = TrackApi.query(s.carrierCode, s.number, s.phone);
                    if ("empty".equals(result.signature)) {
                        if (s.events.isEmpty()) {
                            s.updatedAt = System.currentTimeMillis();
                            store.upsert(s);
                        }
                        continue;
                    }
                    if (!result.signature.equals(s.signature)) {
                        CheckJobService.apply(s, result);
                        s.unread = true;
                        changed++;
                    }
                    s.updatedAt = System.currentTimeMillis();
                    store.upsert(s);
                } catch (Exception e) {
                    failed++;
                }
            }

            final int changedCount = changed;
            final int failedCount = failed;
            main.post(() -> {
                refreshingAll = false;
                if (!isFinishing()) {
                    if (progress.isShowing()) progress.dismiss();
                    queryButton.setEnabled(!querying);
                    queryButton.setAlpha(querying ? 0.65f : 1f);
                    queryButton.setTextColor(querying ? Ui.MUTED : Ui.ON_BUTTON);
                    refreshAllIcon.setAlpha(1f);
                    refreshList();
                    String text;
                    if (changedCount > 0) {
                        text = "刷新完成，" + changedCount + " 个快递有新动态";
                    } else {
                        text = "刷新完成，暂时没有新动态";
                    }
                    if (failedCount > 0) text += "（" + failedCount + " 个查询失败）";
                    toast(text);
                }
            });
        });
    }

    private void refreshOne(final Store.Shipment original, final boolean reopenDetail) {
        final Store.Shipment s = store.find(original.id);
        if (s == null) {
            toast("这个订阅已经删除了");
            return;
        }
        final ProgressDialog progress = new ProgressDialog(this);
        progress.setMessage("正在刷新物流…");
        progress.setCancelable(false);
        progress.show();

        io.execute(() -> {
            try {
                TrackApi.Result result = TrackApi.query(s.carrierCode, s.number, s.phone);
                boolean hasNew = false;
                if (!"empty".equals(result.signature)) {
                    hasNew = !result.signature.equals(s.signature);
                    if (hasNew) {
                        CheckJobService.apply(s, result);
                    }
                }
                s.unread = false;
                s.updatedAt = System.currentTimeMillis();
                store.upsert(s);

                final boolean changed = hasNew;
                main.post(() -> {
                    if (isFinishing()) return;
                    if (progress.isShowing()) progress.dismiss();
                    refreshList();
                    toast(changed ? "查到新的物流动态了" : "已是最新物流信息");
                    if (reopenDetail) {
                        Store.Shipment updated = store.find(s.id);
                        if (updated != null) showDetail(updated, false);
                    }
                });
            } catch (Exception e) {
                String message = e.getMessage();
                if (message == null || message.length() == 0) message = "刷新失败，请稍后再试";
                final String finalMessage = message;
                main.post(() -> {
                    if (isFinishing()) return;
                    if (progress.isShowing()) progress.dismiss();
                    toast(finalMessage);
                    if (reopenDetail) {
                        Store.Shipment updated = store.find(s.id);
                        if (updated != null) showDetail(updated, false);
                    }
                });
            }
        });
    }

    // ------------------------------------------------------------ 详情弹窗

    private void showDetail(final Store.Shipment source, final boolean justAdded) {
        if (source == null) return;
        store.markRead(source.id);
        Notify.cancel(this, source.id);
        Store.Shipment fresh = store.find(source.id);
        final Store.Shipment s = fresh == null ? source : fresh;
        refreshList();

        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackground(Ui.background(this, Ui.SURFACE, 28));
        scroll.setVerticalScrollBarEnabled(false);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(22), dp(20), dp(22), dp(18));
        scroll.addView(box, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleTexts = new LinearLayout(this);
        titleTexts.setOrientation(LinearLayout.VERTICAL);
        titleRow.addView(titleTexts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        titleTexts.addView(Ui.text(this, s.carrierName, 20, Ui.TEXT, true));
        LinearLayout.LayoutParams numLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        numLp.topMargin = dp(4);
        titleTexts.addView(Ui.mono(this, s.number, 13, Ui.MUTED, false), numLp);
        TextView close = Ui.text(this, "×", 27, Ui.MUTED, false);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(10), 0, 0, dp(2));
        close.setOnClickListener(v -> dialog.dismiss());
        titleRow.addView(close);
        box.addView(titleRow);

        LinearLayout statusRow = new LinearLayout(this);
        statusRow.setOrientation(LinearLayout.HORIZONTAL);
        statusRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams statusRowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusRowLp.topMargin = dp(14);
        box.addView(statusRow, statusRowLp);

        TextView status = Ui.text(this, s.statusText.length() > 0 ? s.statusText : "待更新",
                11.5f, Ui.statusColor(s), true);
        status.setBackground(Ui.background(this, Ui.statusBg(s), 999));
        status.setPadding(dp(10), dp(4), dp(10), dp(4));
        statusRow.addView(status);

        TextView copy = Ui.text(this, "复制单号", 11, Ui.PRIMARY, true);
        copy.setPadding(dp(12), dp(4), 0, dp(4));
        copy.setOnClickListener(v -> {
            copyText(s.number);
            toast("单号已复制");
        });
        statusRow.addView(copy);

        Space statusSpace = new Space(this);
        statusRow.addView(statusSpace, new LinearLayout.LayoutParams(0, 1, 1f));

        statusRow.addView(Ui.text(this, "更新于 " + Ui.fullTime(s.updatedAt),
                10.5f, Ui.FAINT, false));

        View divider = new View(this);
        divider.setBackgroundColor(Ui.LINE);
        LinearLayout.LayoutParams dividerLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
        dividerLp.topMargin = dp(16);
        dividerLp.bottomMargin = dp(16);
        box.addView(divider, dividerLp);

        box.addView(Ui.text(this,
                "物流轨迹" + (s.events.isEmpty() ? "" : " · " + s.events.size() + " 条"),
                14, Ui.TEXT, true));

        if (s.events.isEmpty()) {
            TextView empty = Ui.text(this,
                    "暂时没有物流信息。单号刚发出时可能需要等一会儿，\n可以稍后点「刷新」再看看。",
                    12.5f, Ui.MUTED, false);
            LinearLayout.LayoutParams emptyLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            emptyLp.topMargin = dp(12);
            box.addView(empty, emptyLp);
        } else {
            for (int i = 0; i < s.events.size(); i++) {
                Store.Event event = s.events.get(i);
                boolean latest = i == 0;

                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rowLp.topMargin = dp(14);
                box.addView(row, rowLp);

                TextView dot = Ui.text(this, "●", 10.5f,
                        latest ? Ui.PRIMARY : Ui.OUTLINE, false);
                dot.setGravity(Gravity.TOP);
                dot.setPadding(0, dp(2), dp(9), 0);
                row.addView(dot);

                LinearLayout textBox = new LinearLayout(this);
                textBox.setOrientation(LinearLayout.VERTICAL);
                row.addView(textBox, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                TextView context = Ui.text(this, event.context, 13,
                        latest ? Ui.TEXT : Ui.TEXT_2, latest);
                textBox.addView(context);

                String timeText = event.time;
                if (latest) timeText += "  ·  最新";
                TextView time = Ui.text(this, timeText, 10.5f,
                        latest ? Ui.PRIMARY : Ui.FAINT, false);
                LinearLayout.LayoutParams timeLp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                timeLp.topMargin = dp(4);
                textBox.addView(time, timeLp);
            }
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(22);
        box.addView(actions, actionsLp);

        Button delete = actionButton("删除", Ui.RED_BG, Ui.RED);
        delete.setOnClickListener(v -> {
            dialog.dismiss();
            confirmDelete(s);
        });
        actions.addView(delete, new LinearLayout.LayoutParams(0, dp(46), 1f));

        Button refresh = actionButton("刷新", Ui.SURFACE_HIGH, Ui.PRIMARY);
        refresh.setOnClickListener(v -> {
            dialog.dismiss();
            refreshOne(s, true);
        });
        LinearLayout.LayoutParams refreshLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        refreshLp.leftMargin = dp(8);
        actions.addView(refresh, refreshLp);

        Button closeBtn = actionButton("关闭", Ui.PRIMARY, Ui.ON_PRIMARY);
        closeBtn.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams closeLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        closeLp.leftMargin = dp(8);
        actions.addView(closeBtn, closeLp);

        if (justAdded) {
            TextView added = Ui.text(this, "已加入订阅。物流有变化时，会通过通知告诉你。",
                    11, Ui.GREEN, false);
            added.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams addedLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            addedLp.topMargin = dp(12);
            box.addView(added, addedLp);
        }

        dialog.setContentView(scroll);
        dialog.show();

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            int width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92f);
            int height = (int) (getResources().getDisplayMetrics().heightPixels * 0.82f);
            window.setLayout(width, height);
            window.setGravity(Gravity.CENTER);
        }
    }

    private Button actionButton(String text, int bg, int textColor) {
        Button button = new Button(this);
        button.setText(text);
        button.setTextSize(13.5f);
        button.setTextColor(textColor);
        button.setAllCaps(false);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(Ui.background(this, bg, 999));
        button.setStateListAnimator(null);
        button.setPadding(0, 0, 0, 0);
        return button;
    }

    private void confirmDelete(final Store.Shipment s) {
        new AlertDialog.Builder(this)
                .setTitle("删除订阅？")
                .setMessage("删除后不会再自动检查 " + s.number + " 的物流。")
                .setNegativeButton("取消", null)
                .setPositiveButton("删除", (dialog, which) -> {
                    store.remove(s.id);
                    refreshList();
                    toast("已删除订阅");
                })
                .show();
    }

    // ------------------------------------------------------------ 权限与杂项

    private void ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return;
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                == PackageManager.PERMISSION_GRANTED) return;

        SharedPreferences prefs = getSharedPreferences("qingdi_ui", MODE_PRIVATE);
        if (prefs.getBoolean("asked_notify", false)) {
            toast("通知权限未开启，可在设置里点「通知提醒」开启");
            return;
        }
        prefs.edit().putBoolean("asked_notify", true).apply();
        requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, REQ_NOTIFICATION);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQ_NOTIFICATION) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            toast(granted ? "通知已开启，物流变化会提醒你" : "没开通知也没关系，订阅仍会保留");
            updateNotifyStatus();
        } else if (requestCode == REQ_SAVE_CODE) {
            boolean granted = grantResults.length > 0
                    && grantResults[0] == PackageManager.PERMISSION_GRANTED;
            if (granted) {
                saveDonateCode();
            } else {
                toast("没有存储权限，无法保存到相册");
            }
        }
    }

    private void handleIntent(Intent intent) {
        if (intent == null) return;
        final String openId = intent.getStringExtra("open_id");
        if (openId == null) return;
        intent.removeExtra("open_id");
        main.postDelayed(() -> {
            Store.Shipment s = store.find(openId);
            if (s != null) {
                showDetail(s, false);
            } else {
                toast("这个订阅已经不存在了");
            }
        }, 300);
    }

    private void setQuerying(boolean value) {
        querying = value;
        if (queryButton == null) return;
        queryButton.setEnabled(!value);
        queryButton.setText(value ? "正在查询…" : "查询并订阅");
        queryButton.setTextColor(value ? Ui.MUTED : Ui.ON_BUTTON);
    }

    private void showKeyboard(View view) {
        view.postDelayed(() -> {
            InputMethodManager imm =
                    (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
        }, 120);
    }

    private void hideKeyboard() {
        View view = getCurrentFocus();
        if (view == null) return;
        InputMethodManager imm =
                (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
    }

    private void copyText(String text) {
        ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (cm != null) {
            cm.setPrimaryClip(ClipData.newPlainText("快递单号", text));
        }
    }

    private String normalizeNumber(String raw) {
        if (raw == null) return "";
        return raw.trim().replaceAll("[\\s\\-]", "").toUpperCase(Locale.CHINA);
    }

    private int dp(float value) {
        return Ui.dp(this, value);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
