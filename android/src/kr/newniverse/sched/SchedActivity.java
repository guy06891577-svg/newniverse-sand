package kr.newniverse.sched;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/**
 * v63 뉴니버스 일정 등록 (종이 안내문·청첩장·알림장 사진 OCR + 모바일 청첩장 링크 → 확인 카드 → 달력 1초 등록).
 * 무조건 자동 저장하지 않고 확인 카드에서 날짜·시간·제목·장소를 확인/수정한 뒤 한 번 눌러 저장해요.
 */
public class SchedActivity extends Activity {
  public static final String EXTRA_URL = "sched_url";
  public static final String EXTRA_SMS_TEXT = "sched_sms_text";

  private static final int REQ_OCR = 6301;
  private static final int REQ_PICK_IMG = 6302;
  private static final int REQ_CAL_PERM = 6303;

  private float d;
  private LinearLayout body;
  private TextView statusTv;
  private File tempScanFile;
  private SchedParser.Draft currentDraft;
  private EditText etTitle, etLoc, etUrlInput;
  private Button btnDate, btnTime, btnAllDay, btnSave;
  private boolean pendingSaveAfterPerm = false;

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    d = getResources().getDisplayMetrics().density;
    Window w = getWindow();
    if(Build.VERSION.SDK_INT >= 30) w.setDecorFitsSystemWindows(true);
    w.setStatusBarColor(0xFF0B0A1C);
    w.setNavigationBarColor(0xFF0B0A1C);

    ScrollView sv = new ScrollView(this);
    sv.setFillViewport(true);
    sv.setBackgroundColor(0xFF0B0A1C);

    body = new LinearLayout(this);
    body.setOrientation(LinearLayout.VERTICAL);
    int pad = dp(20);
    body.setPadding(pad, dp(28), pad, dp(36));
    sv.addView(body, new ScrollView.LayoutParams(-1, -2));
    setContentView(sv);

    handleIntent(getIntent());
  }

  @Override protected void onNewIntent(Intent intent){
    super.onNewIntent(intent);
    setIntent(intent);
    handleIntent(intent);
  }

  @Override protected void onDestroy(){
    super.onDestroy();
    cleanTemp();
  }

  private void cleanTemp(){
    if(tempScanFile != null){
      try { tempScanFile.delete(); } catch(Exception ignored){}
      tempScanFile = null;
    }
  }

  private void handleIntent(Intent intent){
    if(intent == null){ showEntryView(); return; }
    String action = intent.getAction();
    String type = intent.getType();

    // 1) 공유 → 뉴니버스 일정 등록 (이미지)
    if(Intent.ACTION_SEND.equals(action) && type != null && type.startsWith("image/")){
      Uri u = intent.getParcelableExtra(Intent.EXTRA_STREAM);
      if(u != null){ startOcrFromUri(u); return; }
    }
    // 2) 공유 → 뉴니버스 일정 등록 (텍스트 / 모바일 청첩장 URL)
    if(Intent.ACTION_SEND.equals(action) && type != null && type.startsWith("text/")){
      String txt = intent.getStringExtra(Intent.EXTRA_TEXT);
      if(txt != null && !txt.trim().isEmpty()){
        String url = SchedParser.extractFirstUrl(txt);
        if(!url.isEmpty()) fetchUrlAndShow(url, txt);
        else showDraftView(SchedParser.parseText(txt, System.currentTimeMillis(), "link"), "");
        return;
      }
    }
    // 3) 런처 홈 카드(SMS 모바일 청첩장)에서 열기
    String extraUrl = intent.getStringExtra(EXTRA_URL);
    String extraSms = intent.getStringExtra(EXTRA_SMS_TEXT);
    if(extraUrl != null && !extraUrl.trim().isEmpty()){
      fetchUrlAndShow(extraUrl.trim(), extraSms == null ? "" : extraSms);
      return;
    }
    // 4) 기본 진입 화면 (사진 고르기 + 링크 붙여넣기)
    showEntryView();
  }

  private void showHeader(String sub){
    body.removeAllViews();
    LinearLayout top = new LinearLayout(this);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);

    TextView h = new TextView(this);
    h.setText("뉴니버스 일정 등록");
    h.setTextColor(0xFFF3F6FF);
    h.setTextSize(22);
    h.setTypeface(null, Typeface.BOLD);
    top.addView(h, new LinearLayout.LayoutParams(0, -2, 1f));

    Button close = makeBtn("닫기", false);
    close.setOnClickListener(v -> finish());
    top.addView(close, new LinearLayout.LayoutParams(-2, dp(40)));
    body.addView(top);

    TextView st = new TextView(this);
    st.setText(sub);
    st.setTextColor(0xFFA9B4D4);
    st.setTextSize(14);
    st.setPadding(0, dp(6), 0, dp(18));
    body.addView(st);
    statusTv = st;
  }

  private void showEntryView(){
    showHeader("종이 안내문·청첩장 사진이나 모바일 청첩장 주소를 읽어요");

    LinearLayout card1 = makeCard();
    TextView t1 = makeLabel("사진에서 일정 읽기");
    TextView s1 = makeSub("청첩장·가정통신문·알림장 사진이나 캡처를 골라 주세요. 글자는 이 폰 안에서만 읽어요.");
    Button bPick = makeBtn("사진 고르기", true);
    bPick.setOnClickListener(v -> openPhotoPicker());
    card1.addView(t1);
    card1.addView(s1);
    card1.addView(bPick, lpTop(dp(12), dp(48)));
    body.addView(card1, lpTop(0, -2));

    LinearLayout card2 = makeCard();
    TextView t2 = makeLabel("모바일 청첩장·초대장 주소 읽기");
    TextView s2 = makeSub("카톡이나 브라우저에서 「공유 → 뉴니버스 일정 등록」으로 보내거나 아래에 주소를 붙여 넣어 주세요.");
    etUrlInput = makeInput("https://...");
    etUrlInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
    Button bFetch = makeBtn("주소에서 날짜 읽기", false);
    bFetch.setOnClickListener(v -> {
      String raw = etUrlInput.getText() == null ? "" : etUrlInput.getText().toString().trim();
      String u = SchedParser.extractFirstUrl(raw);
      if(u.isEmpty()){
        Toast.makeText(this, "http:// 또는 https:// 주소를 넣어 주세요", Toast.LENGTH_SHORT).show();
        return;
      }
      fetchUrlAndShow(u, "");
    });
    card2.addView(t2);
    card2.addView(s2);
    card2.addView(etUrlInput, lpTop(dp(10), -2));
    card2.addView(bFetch, lpTop(dp(10), dp(46)));
    body.addView(card2, lpTop(dp(14), -2));
  }

  private void openPhotoPicker(){
    try {
      Intent i;
      if(Build.VERSION.SDK_INT >= 33){
        i = new Intent(MediaStore.ACTION_PICK_IMAGES);
        i.setType("image/*");
      } else {
        i = new Intent(Intent.ACTION_GET_CONTENT);
        i.setType("image/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
      }
      startActivityForResult(i, REQ_PICK_IMG);
    } catch(Exception e){
      Toast.makeText(this, "사진 선택창을 열지 못했어요", Toast.LENGTH_SHORT).show();
    }
  }

  private void startOcrFromUri(Uri uri){
    showHeader("사진에서 날짜와 장소를 읽고 있어요…");
    new Thread(() -> {
      cleanTemp();
      try {
        File f = File.createTempFile("nv_sched_", ".img", getCacheDir());
        try(InputStream in = getContentResolver().openInputStream(uri);
            OutputStream out = new FileOutputStream(f)){
          if(in == null) throw new IOException("null stream");
          byte[] buf = new byte[16384];
          int n;
          while((n = in.read(buf)) > 0) out.write(buf, 0, n);
        }
        tempScanFile = f;
        runOnUiThread(() -> {
          Intent scan = new Intent(this, SchedScanActivity.class);
          scan.putExtra(SchedScanActivity.EXTRA_PATH, f.getAbsolutePath());
          startActivityForResult(scan, REQ_OCR);
          overridePendingTransition(0, 0);
        });
      } catch(Exception e){
        runOnUiThread(() -> {
          showEntryView();
          Toast.makeText(this, "사진을 읽지 못했어요", Toast.LENGTH_SHORT).show();
        });
      }
    }).start();
  }

  private void fetchUrlAndShow(final String url, final String fallbackSmsText){
    showHeader("모바일 청첩장 주소를 읽고 있어요…");
    LinearLayout card = makeCard();
    TextView tv = makeSub(url);
    card.addView(tv);
    body.addView(card);

    new Thread(() -> {
      SchedUrlFetch.Result res = SchedUrlFetch.fetch(url);
      long now = System.currentTimeMillis();
      SchedParser.Draft draft;
      String notice = "";
      if(res.ok){
        draft = SchedParser.parseHtml(res.html, res.finalUrl, now);
        if(!draft.hasDate() && fallbackSmsText != null && !fallbackSmsText.isEmpty()){
          SchedParser.Draft fromSms = SchedParser.parseText(fallbackSmsText, now, "sms");
          if(fromSms.hasDate()){
            fromSms.sourceUrl = url;
            if(fromSms.title.isEmpty() || fromSms.title.equals("일정")) fromSms.title = draft.title;
            if(fromSms.location.isEmpty()) fromSms.location = draft.location;
            draft = fromSms;
          }
        }
        if(!draft.hasDate()){
          notice = draft.jsOnlyFallback
              ? "이 페이지는 화면을 직접 그리는 방식이라 주소에서 날짜를 읽지 못했어요. 청첩장 화면을 캡처해 사진으로 공유하거나 아래에서 캡처 사진을 골라 주세요."
              : "페이지에서 날짜를 찾지 못했어요. 캡처 사진으로 읽거나 아래에서 날짜를 직접 골라 주세요.";
        }
      } else {
        draft = (fallbackSmsText != null && !fallbackSmsText.isEmpty())
            ? SchedParser.parseText(fallbackSmsText, now, "sms")
            : new SchedParser.Draft();
        draft.sourceType = "link";
        draft.sourceUrl = url;
        draft.jsOnlyFallback = true;
        notice = "주소를 열지 못했어요(" + res.err + "). 청첩장 화면을 캡처해 사진으로 공유하거나 아래에서 캡처 사진을 골라 주세요.";
      }
      final SchedParser.Draft finalDraft = draft;
      final String finalNotice = notice;
      runOnUiThread(() -> showDraftView(finalDraft, finalNotice));
    }).start();
  }

  private void showDraftView(SchedParser.Draft draft, String notice){
    currentDraft = draft != null ? draft : new SchedParser.Draft();
    if(!currentDraft.hasDate()){
      Calendar c = Calendar.getInstance(TimeZone.getTimeZone("Asia/Seoul"));
      currentDraft.year = c.get(Calendar.YEAR);
      currentDraft.month = c.get(Calendar.MONTH) + 1;
      currentDraft.day = c.get(Calendar.DAY_OF_MONTH);
    }
    showHeader("내용을 확인하고 눌러 주시면 뉴니버스 달력에 넣어요");

    if(notice != null && !notice.isEmpty()){
      LinearLayout warn = makeCard();
      GradientDrawable bg = new GradientDrawable();
      bg.setCornerRadius(dp(18));
      bg.setColor(0x269B8CFF);
      bg.setStroke(dp(1), 0x887FE7FF);
      warn.setBackground(bg);
      TextView nt = new TextView(this);
      nt.setText(notice);
      nt.setTextColor(0xFFEFF3FF);
      nt.setTextSize(14);
      nt.setLineSpacing(0, 1.35f);
      warn.addView(nt);
      Button bCap = makeBtn("캡처 사진에서 읽기", true);
      bCap.setOnClickListener(v -> openPhotoPicker());
      warn.addView(bCap, lpTop(dp(12), dp(46)));
      body.addView(warn, lpTop(0, -2));
    }

    LinearLayout card = makeCard();

    card.addView(makeLabel("일정 제목"));
    etTitle = makeInput("예: 김철수·이영희 결혼식");
    etTitle.setText(currentDraft.title == null ? "" : currentDraft.title);
    card.addView(etTitle, lpTop(dp(6), -2));

    card.addView(makeLabel("날짜"), lpTop(dp(14), -2));
    btnDate = makeBtn(formatDate(currentDraft), false);
    btnDate.setOnClickListener(v -> pickDate());
    card.addView(btnDate, lpTop(dp(6), dp(46)));

    card.addView(makeLabel("시간"), lpTop(dp(14), -2));
    LinearLayout timeRow = new LinearLayout(this);
    timeRow.setOrientation(LinearLayout.HORIZONTAL);
    btnTime = makeBtn(formatTime(currentDraft), false);
    btnTime.setOnClickListener(v -> pickTime());
    btnAllDay = makeBtn(currentDraft.hasTime ? "종일로 바꾸기" : "종일(시간 없음)", false);
    btnAllDay.setOnClickListener(v -> {
      currentDraft.hasTime = !currentDraft.hasTime;
      if(currentDraft.hasTime && currentDraft.hour < 0){ currentDraft.hour = 12; currentDraft.minute = 0; }
      btnTime.setText(formatTime(currentDraft));
      btnAllDay.setText(currentDraft.hasTime ? "종일로 바꾸기" : "종일(시간 없음)");
    });
    timeRow.addView(btnTime, new LinearLayout.LayoutParams(0, dp(46), 1f));
    LinearLayout.LayoutParams lpSp = new LinearLayout.LayoutParams(0, dp(46), 1f);
    lpSp.leftMargin = dp(8);
    timeRow.addView(btnAllDay, lpSp);
    card.addView(timeRow, lpTop(dp(6), -2));

    card.addView(makeLabel("장소"), lpTop(dp(14), -2));
    etLoc = makeInput("장소 또는 예식장 (선택)");
    etLoc.setText(currentDraft.location == null ? "" : currentDraft.location);
    card.addView(etLoc, lpTop(dp(6), -2));

    btnSave = makeBtn("달력에 넣기", true);
    btnSave.setOnClickListener(v -> doSaveToCalendar());
    card.addView(btnSave, lpTop(dp(20), dp(52)));

    Button bOther = makeBtn("다른 사진 고르기", false);
    bOther.setOnClickListener(v -> openPhotoPicker());
    card.addView(bOther, lpTop(dp(10), dp(44)));

    body.addView(card, lpTop(notice != null && !notice.isEmpty() ? dp(14) : 0, -2));
  }

  private void pickDate(){
    if(currentDraft == null) return;
    new DatePickerDialog(this, (view, y, m, dy) -> {
      currentDraft.year = y;
      currentDraft.month = m + 1;
      currentDraft.day = dy;
      if(btnDate != null) btnDate.setText(formatDate(currentDraft));
    }, currentDraft.year, Math.max(0, currentDraft.month - 1), Math.max(1, currentDraft.day)).show();
  }

  private void pickTime(){
    if(currentDraft == null) return;
    int h = currentDraft.hour >= 0 ? currentDraft.hour : 12;
    int m = Math.max(0, currentDraft.minute);
    new TimePickerDialog(this, (view, hh, mm) -> {
      currentDraft.hasTime = true;
      currentDraft.hour = hh;
      currentDraft.minute = mm;
      if(btnTime != null) btnTime.setText(formatTime(currentDraft));
      if(btnAllDay != null) btnAllDay.setText("종일로 바꾸기");
    }, h, m, false).show();
  }

  private void doSaveToCalendar(){
    if(currentDraft == null) return;
    if(etTitle != null) currentDraft.title = etTitle.getText() == null ? "" : etTitle.getText().toString().trim();
    if(etLoc != null) currentDraft.location = etLoc.getText() == null ? "" : etLoc.getText().toString().trim();
    if(currentDraft.title.isEmpty()) currentDraft.title = "일정";

    if(!SchedCal.granted(this)){
      pendingSaveAfterPerm = true;
      requestPermissions(new String[]{Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR}, REQ_CAL_PERM);
      return;
    }
    long r = SchedCal.save(this, currentDraft);
    if(r > 0){
      Toast.makeText(this, "뉴니버스 달력에 넣었어요", Toast.LENGTH_LONG).show();
      finish();
    } else if(r == 0){
      Toast.makeText(this, "이미 같은 일정이 달력에 있어요", Toast.LENGTH_LONG).show();
      finish();
    } else {
      Toast.makeText(this, "달력에 넣지 못했어요. 달력 권한을 확인해 주세요", Toast.LENGTH_LONG).show();
    }
  }

  @Override public void onRequestPermissionsResult(int req, String[] perms, int[] res){
    super.onRequestPermissionsResult(req, perms, res);
    if(req == REQ_CAL_PERM && pendingSaveAfterPerm){
      pendingSaveAfterPerm = false;
      if(SchedCal.granted(this)) doSaveToCalendar();
      else Toast.makeText(this, "달력 권한을 허용해야 일정을 넣을 수 있어요", Toast.LENGTH_LONG).show();
    }
  }

  @Override protected void onActivityResult(int req, int res, Intent data){
    super.onActivityResult(req, res, data);
    if(req == REQ_PICK_IMG){
      if(res == RESULT_OK && data != null && data.getData() != null){
        startOcrFromUri(data.getData());
      }
      return;
    }
    if(req == REQ_OCR){
      cleanTemp();
      if(res == RESULT_OK && data != null){
        String txt = data.getStringExtra(SchedScanActivity.EXTRA_OCR_TEXT);
        SchedParser.Draft dr = SchedParser.parseText(txt, System.currentTimeMillis(), "photo");
        String notice = dr.hasDate() ? "" : "사진에서 날짜를 또렷이 찾지 못했어요. 아래에서 날짜를 직접 골라 주세요.";
        showDraftView(dr, notice);
      } else {
        showEntryView();
        Toast.makeText(this, "사진 글자 읽기에 실패했어요", Toast.LENGTH_SHORT).show();
      }
    }
  }

  private String formatDate(SchedParser.Draft dr){
    return dr.year + "년 " + dr.month + "월 " + dr.day + "일";
  }

  private String formatTime(SchedParser.Draft dr){
    if(!dr.hasTime || dr.hour < 0) return "시간 고르기";
    String ap = dr.hour < 12 ? "오전" : "오후";
    int hh = dr.hour % 12; if(hh == 0) hh = 12;
    return ap + " " + hh + ":" + String.format(Locale.US, "%02d", dr.minute);
  }

  private LinearLayout makeCard(){
    LinearLayout ll = new LinearLayout(this);
    ll.setOrientation(LinearLayout.VERTICAL);
    int p = dp(18);
    ll.setPadding(p, p, p, p);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(22));
    bg.setColor(0x18FFFFFF);
    bg.setStroke(dp(1), 0x387FE7FF);
    ll.setBackground(bg);
    return ll;
  }

  private TextView makeLabel(String s){
    TextView tv = new TextView(this);
    tv.setText(s);
    tv.setTextColor(0xFFDCE8FF);
    tv.setTextSize(14);
    tv.setTypeface(null, Typeface.BOLD);
    return tv;
  }

  private TextView makeSub(String s){
    TextView tv = new TextView(this);
    tv.setText(s);
    tv.setTextColor(0xFFA9B4D4);
    tv.setTextSize(13);
    tv.setLineSpacing(0, 1.35f);
    tv.setPadding(0, dp(4), 0, 0);
    return tv;
  }

  private EditText makeInput(String hint){
    EditText et = new EditText(this);
    et.setHint(hint);
    et.setHintTextColor(0x77A9B4D4);
    et.setTextColor(0xFFF3F6FF);
    et.setTextSize(15);
    et.setSingleLine(true);
    int px = dp(14), py = dp(12);
    et.setPadding(px, py, px, py);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(14));
    bg.setColor(0x220B0A1C);
    bg.setStroke(dp(1), 0x449B8CFF);
    et.setBackground(bg);
    return et;
  }

  private Button makeBtn(String label, boolean primary){
    Button b = new Button(this);
    b.setText(label);
    b.setAllCaps(false);
    b.setTextSize(15);
    b.setTypeface(null, Typeface.BOLD);
    GradientDrawable bg = new GradientDrawable();
    bg.setCornerRadius(dp(16));
    if(primary){
      bg.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
      bg.setColors(new int[]{0xFF7FE7FF, 0xFF9B8CFF});
      b.setTextColor(0xFF0B0A1C);
    } else {
      bg.setColor(0x22FFFFFF);
      bg.setStroke(dp(1), 0x447FE7FF);
      b.setTextColor(0xFFEFF3FF);
    }
    b.setBackground(bg);
    return b;
  }

  private LinearLayout.LayoutParams lpTop(int top, int h){
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, h);
    lp.topMargin = top;
    return lp;
  }

  private int dp(int v){ return Math.round(v * d); }
}
