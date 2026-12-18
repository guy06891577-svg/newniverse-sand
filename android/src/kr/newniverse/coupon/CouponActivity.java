package kr.newniverse.coupon;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.*;
import android.provider.MediaStore;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;

/**
 * 뉴니버스 쿠폰함 (기프티콘·쿠폰 기한 지킴이).
 * - 다른 앱에서 「공유 → 뉴니버스 쿠폰함」 또는 쿠폰함 안 「쿠폰 추가」(시스템 사진 선택창)로 등록 (전체 사진 권한 없음)
 * - 바코드 + 한국어 유효기간 인식은 별도 프로세스(:ocr)의 CouponScanActivity에서 실행
 * - 매장 화면에서는 바코드(또는 원본 사진)를 크게 보여 주고 화면 밝기를 자동으로 최대로 올림(닫으면 복원)
 */
public class CouponActivity extends Activity {
  public static final String EXTRA_COUPON_ID = "coupon_id";

  static final int REQ_PICK = 6211;
  static final int REQ_SCAN = 6212;
  static final int REQ_NOTI = 6213;

  static final int MODE_LIST = 0, MODE_CONFIRM = 1, MODE_STORE = 2;

  CouponStore store;
  FrameLayout root;
  float d;
  int topInset, botInset;

  int mode = MODE_LIST;
  boolean directEntry = false; // 공유·홈카드·알림으로 바로 들어온 경우

  // 확인/수정 카드 상태
  String draftId = "";        // 수정 모드면 기존 id, 새 등록이면 ""
  String draftImgFile = "";   // files/coupons/ 안의 파일명
  boolean draftIsTemp = false;
  String draftTitle = "";
  String draftExpiry = "";
  String draftBarcode = "";
  int draftFormat = 0;
  boolean draftAmbig = false;

  // 매장 화면 상태
  String storeId = "";
  boolean showOrigPhoto = false;
  boolean brightBoosted = false;
  float savedBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE;

  int dp(float v){ return Math.round(v * d); }

  @Override protected void onCreate(Bundle b){
    super.onCreate(b);
    d = getResources().getDisplayMetrics().density;
    store = new CouponStore(getFilesDir());

    Window w = getWindow();
    w.setStatusBarColor(0xFF07061A);
    w.setNavigationBarColor(0xFF07061A);

    root = new FrameLayout(this);
    root.setBackground(bgCosmic());
    root.setOnApplyWindowInsetsListener((v, ins) -> {
      if(Build.VERSION.SDK_INT >= 30){
        Insets i = ins.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
        topInset = i.top; botInset = i.bottom;
      }else{
        topInset = ins.getSystemWindowInsetTop();
        botInset = ins.getSystemWindowInsetBottom();
      }
      render();
      return ins;
    });
    setContentView(root);
    handleIntent(getIntent());
  }

  @Override protected void onNewIntent(Intent intent){
    super.onNewIntent(intent);
    setIntent(intent);
    handleIntent(intent);
  }

  void handleIntent(Intent i){
    if(i == null){ mode = MODE_LIST; directEntry = false; render(); return; }
    String act = i.getAction();
    if(Intent.ACTION_SEND.equals(act) && i.getType() != null && i.getType().startsWith("image/")){
      Uri u = getSharedUri(i);
      if(u != null){
        directEntry = true;
        importAndScan(u);
        return;
      }
      toast("공유받은 사진을 열 수 없어요");
    }
    String cid = i.getStringExtra(EXTRA_COUPON_ID);
    if(cid != null && !cid.isEmpty()){
      store.load();
      if(store.get(cid) != null){
        directEntry = true;
        openStore(cid);
        return;
      }
    }
    directEntry = false;
    mode = MODE_LIST;
    render();
  }

  @SuppressWarnings("deprecation")
  static Uri getSharedUri(Intent i){
    if(Build.VERSION.SDK_INT >= 33){
      Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM, Uri.class);
      if(u != null) return u;
    }else{
      Uri u = i.getParcelableExtra(Intent.EXTRA_STREAM);
      if(u != null) return u;
    }
    if(i.getClipData() != null && i.getClipData().getItemCount() > 0){
      return i.getClipData().getItemAt(0).getUri();
    }
    return i.getData();
  }

  // ---------- 이미지 선택 & :ocr 프로세스 스캔 ----------

  void launchPicker(){
    try{
      Intent i;
      if(Build.VERSION.SDK_INT >= 33){
        i = new Intent(MediaStore.ACTION_PICK_IMAGES);
      }else{
        i = new Intent(Intent.ACTION_GET_CONTENT);
        i.addCategory(Intent.CATEGORY_OPENABLE);
      }
      i.setType("image/*");
      startActivityForResult(i, REQ_PICK);
    }catch(Exception e){
      toast("사진 선택 화면을 열 수 없어요");
    }
  }

  void importAndScan(Uri u){
    cleanupTempDraft();
    showLoading("사진 준비 중…");
    new Thread(() -> {
      String fname = "tmp_" + System.currentTimeMillis() + ".jpg";
      File dir = store.imgDir;
      if(!dir.exists()) dir.mkdirs();
      File out = new File(dir, fname);
      boolean ok = copyScaledJpeg(u, out, 2000);
      runOnUiThread(() -> {
        if(!ok){
          out.delete();
          toast("사진을 읽지 못했어요");
          if(directEntry) finish();
          else { mode = MODE_LIST; render(); }
          return;
        }
        draftId = "";
        draftImgFile = fname;
        draftIsTemp = true;
        draftTitle = "";
        draftExpiry = "";
        draftBarcode = "";
        draftFormat = 0;
        draftAmbig = false;

        Intent scan = new Intent(this, CouponScanActivity.class);
        scan.putExtra(CouponScanActivity.EXTRA_PATH, out.getAbsolutePath());
        try{
          startActivityForResult(scan, REQ_SCAN);
        }catch(Exception e){
          mode = MODE_CONFIRM;
          render();
        }
      });
    }, "nv-coupon-copy").start();
  }

  boolean copyScaledJpeg(Uri u, File dst, int max){
    Bitmap bm = null;
    try{
      ContentResolver cr = getContentResolver();
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      try(InputStream in = cr.openInputStream(u)){
        if(in == null) return false;
        BitmapFactory.decodeStream(in, null, o);
      }
      if(o.outWidth <= 0 || o.outHeight <= 0) return false;
      int s = 1;
      while(Math.max(o.outWidth, o.outHeight) / (s * 2) >= max) s *= 2;
      BitmapFactory.Options dec = new BitmapFactory.Options();
      dec.inSampleSize = s;
      try(InputStream in = cr.openInputStream(u)){
        if(in == null) return false;
        bm = BitmapFactory.decodeStream(in, null, dec);
      }
      if(bm == null) return false;
      int deg = 0;
      try(InputStream in = cr.openInputStream(u)){
        if(in != null){
          int or = new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL);
          deg = or == ExifInterface.ORIENTATION_ROTATE_90 ? 90
              : or == ExifInterface.ORIENTATION_ROTATE_180 ? 180
              : or == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        }
      }catch(Exception ignored){}
      float k = Math.min(1f, (float) max / Math.max(bm.getWidth(), bm.getHeight()));
      if(deg != 0 || k < 1f){
        Matrix m = new Matrix();
        if(k < 1f) m.postScale(k, k);
        if(deg != 0) m.postRotate(deg);
        Bitmap r = Bitmap.createBitmap(bm, 0, 0, bm.getWidth(), bm.getHeight(), m, true);
        if(r != bm) bm.recycle();
        bm = r;
      }
      try(FileOutputStream fos = new FileOutputStream(dst)){
        return bm.compress(Bitmap.CompressFormat.JPEG, 90, fos);
      }
    }catch(Throwable e){
      return false;
    }finally{
      if(bm != null) bm.recycle();
    }
  }

  @Override protected void onActivityResult(int req, int res, Intent data){
    if(req == REQ_PICK){
      if(res == RESULT_OK && data != null && data.getData() != null){
        importAndScan(data.getData());
      }
      return;
    }
    if(req == REQ_SCAN){
      if(res == RESULT_OK && data != null){
        draftBarcode = nz(data.getStringExtra(CouponScanActivity.RES_BARCODE));
        draftFormat = data.getIntExtra(CouponScanActivity.RES_FORMAT, 0);
        draftTitle = nz(data.getStringExtra(CouponScanActivity.RES_TITLE));
        draftExpiry = nz(data.getStringExtra(CouponScanActivity.RES_EXPIRY));
        draftAmbig = data.getBooleanExtra(CouponScanActivity.RES_AMBIG, false);
      }
      mode = MODE_CONFIRM;
      render();
      return;
    }
    super.onActivityResult(req, res, data);
  }

  void cleanupTempDraft(){
    if(draftIsTemp && draftImgFile != null && !draftImgFile.isEmpty()){
      File f = new File(store.imgDir, draftImgFile);
      if(f.exists()) f.delete();
    }
    draftIsTemp = false;
  }

  // ---------- 화면 밝기 최대화 & 복원 ----------

  void setMaxBrightness(boolean on){
    Window w = getWindow();
    if(w == null) return;
    if(on){
      if(!brightBoosted){
        savedBrightness = w.getAttributes().screenBrightness;
        brightBoosted = true;
      }
      WindowManager.LayoutParams lp = w.getAttributes();
      lp.screenBrightness = 1.0f;
      w.setAttributes(lp);
      w.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }else{
      if(brightBoosted){
        WindowManager.LayoutParams lp = w.getAttributes();
        lp.screenBrightness = savedBrightness;
        w.setAttributes(lp);
        brightBoosted = false;
      }
      w.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    }
  }

  @Override protected void onResume(){
    super.onResume();
    if(mode == MODE_STORE) setMaxBrightness(true);
  }

  @Override protected void onPause(){
    setMaxBrightness(false);
    super.onPause();
  }

  @Override protected void onDestroy(){
    setMaxBrightness(false);
    cleanupTempDraft();
    super.onDestroy();
  }

  @Override public void onBackPressed(){
    if(mode == MODE_CONFIRM){
      cleanupTempDraft();
      if(directEntry){ finish(); return; }
      if(!draftId.isEmpty() && store.get(draftId) != null){ openStore(draftId); return; }
      mode = MODE_LIST; render(); return;
    }
    if(mode == MODE_STORE){
      setMaxBrightness(false);
      if(directEntry){ finish(); return; }
      mode = MODE_LIST; render(); return;
    }
    super.onBackPressed();
  }

  // ---------- 화면 전환 ----------

  void openStore(String id){
    storeId = id;
    showOrigPhoto = false;
    mode = MODE_STORE;
    setMaxBrightness(true);
    render();
  }

  void openEdit(CouponStore.Coupon c){
    setMaxBrightness(false);
    draftId = c.id;
    draftImgFile = c.imageFile;
    draftIsTemp = false;
    draftTitle = c.title;
    draftExpiry = c.expiry;
    draftBarcode = c.barcode;
    draftFormat = c.barcodeFormat;
    draftAmbig = false;
    mode = MODE_CONFIRM;
    render();
  }

  void showLoading(String text){
    root.removeAllViews();
    TextView tv = new TextView(this);
    tv.setText(text);
    tv.setTextColor(0xFFEFF3FF);
    tv.setTextSize(16);
    tv.setPadding(dp(24), dp(16), dp(24), dp(16));
    tv.setBackground(glassCard(0xCC161C34, 0x5580B8FF, 22));
    root.addView(tv, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
  }

  void render(){
    if(mode == MODE_CONFIRM){ setMaxBrightness(false); renderConfirm(); }
    else if(mode == MODE_STORE){ setMaxBrightness(true); renderStore(); }
    else { setMaxBrightness(false); renderList(); }
  }

  // ---------- 1. 쿠폰 목록 화면 ----------

  void renderList(){
    root.removeAllViews();
    store.load();
    List<CouponStore.Coupon> all = store.list();
    long now = System.currentTimeMillis();

    LinearLayout wrap = new LinearLayout(this);
    wrap.setOrientation(LinearLayout.VERTICAL);
    wrap.setPadding(dp(18), topInset + dp(12), dp(18), botInset + dp(18));

    // 상단 바
    LinearLayout top = new LinearLayout(this);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.addView(iconBtn("back", () -> finish()));

    TextView h = new TextView(this);
    h.setText("뉴니버스 쿠폰함");
    h.setTextColor(0xFFF3F6FF);
    h.setTextSize(20);
    h.setTypeface(null, Typeface.BOLD);
    LinearLayout.LayoutParams hp = new LinearLayout.LayoutParams(0, -2, 1f);
    hp.setMargins(dp(10), 0, dp(8), 0);
    top.addView(h, hp);

    top.addView(pillBtn("쿠폰 추가", true, this::launchPicker));
    wrap.addView(top, new LinearLayout.LayoutParams(-1, -2));

    ScrollView sv = new ScrollView(this);
    sv.setVerticalScrollBarEnabled(false);
    LinearLayout listBox = new LinearLayout(this);
    listBox.setOrientation(LinearLayout.VERTICAL);
    listBox.setPadding(0, dp(14), 0, dp(24));

    if(all.isEmpty()){
      LinearLayout empty = new LinearLayout(this);
      empty.setOrientation(LinearLayout.VERTICAL);
      empty.setGravity(Gravity.CENTER_HORIZONTAL);
      empty.setPadding(dp(22), dp(34), dp(22), dp(34));
      empty.setBackground(glassCard(0x22FFFFFF, 0x339AB8FF, 22));

      empty.addView(lineIcon("coupon", dp(44), 0xFF8CC8FF));

      TextView t1 = new TextView(this);
      t1.setText("저장된 쿠폰이 없어요");
      t1.setTextColor(0xFFF3F6FF);
      t1.setTextSize(17);
      t1.setTypeface(null, Typeface.BOLD);
      t1.setPadding(0, dp(14), 0, dp(6));
      empty.addView(t1);

      TextView t2 = new TextView(this);
      t2.setText("카톡 등에서 「공유 → 뉴니버스 쿠폰함」으로 보내거나\n위 「쿠폰 추가」 단추로 사진을 골라 보세요.\n만료 7일 전과 1일 전에 조용히 알려 드려요.");
      t2.setTextColor(0xB8DDE6FF);
      t2.setTextSize(13.5f);
      t2.setGravity(Gravity.CENTER);
      t2.setLineSpacing(dp(4), 1f);
      t2.setPadding(0, 0, 0, dp(18));
      empty.addView(t2);

      empty.addView(pillBtn("사진에서 쿠폰 추가", true, this::launchPicker));
      listBox.addView(empty, new LinearLayout.LayoutParams(-1, -2));
    }else{
      boolean shownUsedHeader = false;
      for(CouponStore.Coupon c : all){
        if(c.used && !shownUsedHeader){
          shownUsedHeader = true;
          TextView uh = new TextView(this);
          uh.setText("사용 완료");
          uh.setTextColor(0x99B9C8EC);
          uh.setTextSize(13);
          uh.setTypeface(null, Typeface.BOLD);
          uh.setPadding(dp(4), dp(18), 0, dp(8));
          listBox.addView(uh);
        }
        listBox.addView(couponRow(c, now), lpMargin(0, 0, 0, dp(10)));
      }
    }

    sv.addView(listBox, new ScrollView.LayoutParams(-1, -2));
    wrap.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
    root.addView(wrap, new FrameLayout.LayoutParams(-1, -1));
  }

  View couponRow(CouponStore.Coupon c, long now){
    LinearLayout card = new LinearLayout(this);
    card.setOrientation(LinearLayout.HORIZONTAL);
    card.setGravity(Gravity.CENTER_VERTICAL);
    card.setPadding(dp(12), dp(12), dp(14), dp(12));
    Integer days = CouponParser.daysLeft(c.expiry, now);
    boolean urgent = !c.used && days != null && days >= 0 && days <= 1;
    boolean soon = !c.used && days != null && days >= 2 && days <= 7;
    int stroke = urgent ? 0x88FF7A9E : soon ? 0x7776C6FF : 0x339AB8FF;
    card.setBackground(glassCard(c.used ? 0x12FFFFFF : 0x20FFFFFF, stroke, 18));
    card.setAlpha(c.used ? 0.56f : 1f);
    card.setOnClickListener(v -> openStore(c.id));

    // 썸네일
    ImageView iv = new ImageView(this);
    iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
    iv.setBackground(glassCard(0x22000000, 0x22FFFFFF, 12));
    iv.setClipToOutline(true);
    File f = store.imageFileOf(c);
    Bitmap thumb = loadThumb(f, dp(56));
    if(thumb != null) iv.setImageBitmap(thumb);
    LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(56), dp(56));
    ip.setMargins(0, 0, dp(12), 0);
    card.addView(iv, ip);

    // 텍스트
    LinearLayout col = new LinearLayout(this);
    col.setOrientation(LinearLayout.VERTICAL);

    TextView title = new TextView(this);
    title.setText(c.title.isEmpty() ? "쿠폰" : c.title);
    title.setTextColor(0xFFF5F7FF);
    title.setTextSize(15.5f);
    title.setTypeface(null, Typeface.BOLD);
    title.setSingleLine(true);
    title.setEllipsize(android.text.TextUtils.TruncateAt.END);
    col.addView(title);

    TextView sub = new TextView(this);
    String expTxt = c.expiry.isEmpty() ? "기한 없음" : CouponParser.formatDisplayDate(c.expiry) + "까지";
    if(!c.barcode.isEmpty()) expTxt += " · 바코드 있음";
    sub.setText(expTxt);
    sub.setTextColor(0xA8D4E0FF);
    sub.setTextSize(12.5f);
    sub.setPadding(0, dp(3), 0, 0);
    col.addView(sub);

    card.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

    // D-day 배지
    TextView badge = new TextView(this);
    String bTxt = c.used ? "사용함" : CouponParser.ddayLabel(days);
    badge.setText(bTxt);
    badge.setTextSize(12);
    badge.setTypeface(null, Typeface.BOLD);
    badge.setPadding(dp(10), dp(5), dp(10), dp(5));
    int bBg = c.used ? 0x22FFFFFF : urgent ? 0x44FF5C8A : soon ? 0x3A62B8FF : 0x2295A8FF;
    int bFg = c.used ? 0xAAB8C4E0 : urgent ? 0xFFFFB3C8 : soon ? 0xFFBCE6FF : 0xFFD4DEFF;
    badge.setTextColor(bFg);
    badge.setBackground(glassCard(bBg, 0x33FFFFFF, 12));
    LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-2, -2);
    bp.setMargins(dp(8), 0, 0, 0);
    card.addView(badge, bp);

    return card;
  }

  // ---------- 2. 등록/수정 확인 카드 ----------

  void renderConfirm(){
    root.removeAllViews();

    ScrollView sv = new ScrollView(this);
    sv.setVerticalScrollBarEnabled(false);
    LinearLayout col = new LinearLayout(this);
    col.setOrientation(LinearLayout.VERTICAL);
    col.setPadding(dp(18), topInset + dp(12), dp(18), botInset + dp(24));

    // 상단 바
    LinearLayout top = new LinearLayout(this);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.addView(iconBtn("back", this::onBackPressed));
    TextView h = new TextView(this);
    h.setText(draftId.isEmpty() ? "쿠폰 저장 확인" : "쿠폰 정보 수정");
    h.setTextColor(0xFFF3F6FF);
    h.setTextSize(19);
    h.setTypeface(null, Typeface.BOLD);
    h.setPadding(dp(10), 0, 0, 0);
    top.addView(h);
    col.addView(top, lpMargin(0, 0, 0, dp(14)));

    // 바코드 미인식 안내 (사진 그대로 저장 허용)
    if(draftBarcode.isEmpty()){
      col.addView(infoBanner("쿠폰 바코드를 찾지 못했어요. 사진 그대로 저장할 수 있어요.", 0x308B7BFF, 0x66B0A4FF), lpMargin(0, 0, 0, dp(10)));
    }
    // 날짜 여러 개일 때 확인 안내
    if(draftAmbig && !draftExpiry.isEmpty()){
      col.addView(infoBanner("날짜가 여러 개 있어 가장 늦은 날을 골랐어요. 맞는지 확인해 주세요.", 0x2E5AC8FA, 0x6680D4FF), lpMargin(0, 0, 0, dp(10)));
    }

    // 메인 유리 카드
    LinearLayout card = new LinearLayout(this);
    card.setOrientation(LinearLayout.VERTICAL);
    card.setPadding(dp(16), dp(16), dp(16), dp(16));
    card.setBackground(glassCard(0x20FFFFFF, 0x449AC2FF, 22));

    // 사진 미리보기
    File imgFile = draftImgFile.isEmpty() ? null : new File(store.imgDir, draftImgFile);
    Bitmap preview = loadThumb(imgFile, dp(220));
    if(preview != null){
      ImageView iv = new ImageView(this);
      iv.setImageBitmap(preview);
      iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
      iv.setBackground(glassCard(0x33000000, 0x22FFFFFF, 14));
      iv.setPadding(dp(6), dp(6), dp(6), dp(6));
      card.addView(iv, new LinearLayout.LayoutParams(-1, dp(190)));
    }

    // 상품명
    card.addView(fieldLabel("상품명"), lpMargin(0, dp(14), 0, dp(6)));
    EditText etTitle = new EditText(this);
    etTitle.setText(draftTitle);
    etTitle.setHint("예: 스타벅스 아메리카노");
    etTitle.setHintTextColor(0x66C8D6F8);
    etTitle.setTextColor(0xFFF5F7FF);
    etTitle.setTextSize(15.5f);
    etTitle.setSingleLine(true);
    etTitle.setInputType(InputType.TYPE_CLASS_TEXT);
    etTitle.setPadding(dp(14), dp(11), dp(14), dp(11));
    etTitle.setBackground(glassCard(0x26FFFFFF, 0x448AB4FF, 14));
    card.addView(etTitle, new LinearLayout.LayoutParams(-1, -2));

    // 유효기간 (눌러서 바로 DatePickerDialog)
    card.addView(fieldLabel("유효기간 (누르면 바로 수정)"), lpMargin(0, dp(14), 0, dp(6)));
    LinearLayout dateRow = new LinearLayout(this);
    dateRow.setOrientation(LinearLayout.HORIZONTAL);
    dateRow.setGravity(Gravity.CENTER_VERTICAL);

    TextView dateBtn = new TextView(this);
    dateBtn.setTextSize(15.5f);
    dateBtn.setTypeface(null, Typeface.BOLD);
    dateBtn.setPadding(dp(14), dp(12), dp(14), dp(12));
    dateBtn.setBackground(glassCard(0x26FFFFFF, 0x5574C4FF, 14));
    Runnable refreshDateText = () -> {
      if(draftExpiry.isEmpty()){
        dateBtn.setText("날짜 없음 (알림 안 울림) · 눌러서 지정");
        dateBtn.setTextColor(0xAAD0DCFF);
      }else{
        Integer dl = CouponParser.daysLeft(draftExpiry, System.currentTimeMillis());
        dateBtn.setText(CouponParser.formatDisplayDate(draftExpiry) + " (" + CouponParser.ddayLabel(dl) + ")");
        dateBtn.setTextColor(0xFFBBE6FF);
      }
    };
    refreshDateText.run();
    dateBtn.setOnClickListener(v -> openDatePicker(ymd -> {
      draftExpiry = ymd;
      draftAmbig = false;
      refreshDateText.run();
    }));
    dateRow.addView(dateBtn, new LinearLayout.LayoutParams(0, -2, 1f));

    TextView clrBtn = pillBtn("없음", false, () -> {
      draftExpiry = "";
      draftAmbig = false;
      refreshDateText.run();
    });
    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(-2, -2);
    cp.setMargins(dp(8), 0, 0, 0);
    dateRow.addView(clrBtn, cp);
    card.addView(dateRow, new LinearLayout.LayoutParams(-1, -2));

    // 바코드 번호
    if(!draftBarcode.isEmpty()){
      card.addView(fieldLabel("바코드 번호"), lpMargin(0, dp(14), 0, dp(6)));
      TextView bcTv = new TextView(this);
      bcTv.setText(BarcodeDraw.formatDigits(draftBarcode));
      bcTv.setTextColor(0xFFE6EEFF);
      bcTv.setTextSize(15);
      bcTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
      bcTv.setPadding(dp(14), dp(11), dp(14), dp(11));
      bcTv.setBackground(glassCard(0x1CFFFFFF, 0x339AB8FF, 14));
      card.addView(bcTv, new LinearLayout.LayoutParams(-1, -2));
    }

    col.addView(card, new LinearLayout.LayoutParams(-1, -2));

    // 하단 취소 / 저장 단추
    LinearLayout acts = new LinearLayout(this);
    acts.setOrientation(LinearLayout.HORIZONTAL);
    TextView cancelBtn = bigBtn("취소", false, this::onBackPressed);
    TextView saveBtn = bigBtn("저장", true, () -> {
      draftTitle = etTitle.getText() == null ? "" : etTitle.getText().toString().trim();
      saveDraft();
    });
    LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0, -2, 1f);
    p1.setMargins(0, 0, dp(8), 0);
    LinearLayout.LayoutParams p2 = new LinearLayout.LayoutParams(0, -2, 1.4f);
    acts.addView(cancelBtn, p1);
    acts.addView(saveBtn, p2);
    col.addView(acts, lpMargin(0, dp(16), 0, 0));

    sv.addView(col, new ScrollView.LayoutParams(-1, -2));
    root.addView(sv, new FrameLayout.LayoutParams(-1, -1));
  }

  void openDatePicker(java.util.function.Consumer<String> onPick){
    Calendar cal = Calendar.getInstance();
    if(draftExpiry != null && draftExpiry.length() == 10){
      try{
        cal.set(Integer.parseInt(draftExpiry.substring(0, 4)),
                Integer.parseInt(draftExpiry.substring(5, 7)) - 1,
                Integer.parseInt(draftExpiry.substring(8, 10)));
      }catch(Exception ignored){}
    }
    DatePickerDialog dlg = new DatePickerDialog(this, (view, y, m, day) -> {
      String ymd = String.format(Locale.ROOT, "%04d-%02d-%02d", y, m + 1, day);
      onPick.accept(ymd);
    }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH));
    dlg.show();
  }

  void saveDraft(){
    String id = draftId.isEmpty() ? CouponStore.newId() : draftId;
    String finalImg = draftImgFile;
    if(draftIsTemp && draftImgFile != null && !draftImgFile.isEmpty()){
      File tmp = new File(store.imgDir, draftImgFile);
      String targetName = id + ".jpg";
      File target = new File(store.imgDir, targetName);
      if(tmp.exists() && tmp.renameTo(target)) finalImg = targetName;
      draftIsTemp = false;
    }
    CouponStore.Coupon old = draftId.isEmpty() ? null : store.get(draftId);
    CouponStore.Coupon c = new CouponStore.Coupon(
        id,
        draftTitle.isEmpty() ? "쿠폰" : draftTitle,
        draftExpiry,
        draftBarcode,
        draftFormat,
        finalImg,
        old != null && old.used,
        old != null ? old.createdAt : System.currentTimeMillis(),
        old != null ? old.usedAt : 0L
    );
    if(!store.upsert(c)){
      toast("저장하지 못했어요");
      return;
    }
    CouponAlarm.schedule(this);
    if(!c.expiry.isEmpty()) askNotifIfNeeded();
    toast("쿠폰을 저장했어요");
    directEntry = false;
    openStore(c.id);
  }

  void askNotifIfNeeded(){
    if(Build.VERSION.SDK_INT < 33) return;
    if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
    try{
      requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTI);
    }catch(Exception ignored){}
  }

  // ---------- 3. 매장 전체화면 ----------

  void renderStore(){
    root.removeAllViews();
    store.load();
    CouponStore.Coupon c = store.get(storeId);
    if(c == null){
      mode = MODE_LIST;
      renderList();
      return;
    }
    Integer days = CouponParser.daysLeft(c.expiry, System.currentTimeMillis());
    boolean[] bits = BarcodeDraw.encode1D(c.barcode, c.barcodeFormat);
    boolean canDraw1D = bits != null;

    LinearLayout wrap = new LinearLayout(this);
    wrap.setOrientation(LinearLayout.VERTICAL);
    wrap.setPadding(dp(18), topInset + dp(12), dp(18), botInset + dp(18));

    // 상단 바
    LinearLayout top = new LinearLayout(this);
    top.setOrientation(LinearLayout.HORIZONTAL);
    top.setGravity(Gravity.CENTER_VERTICAL);
    top.addView(iconBtn("back", this::onBackPressed));

    LinearLayout titleCol = new LinearLayout(this);
    titleCol.setOrientation(LinearLayout.VERTICAL);
    TextView tvTitle = new TextView(this);
    tvTitle.setText(c.title.isEmpty() ? "쿠폰" : c.title);
    tvTitle.setTextColor(0xFFF5F7FF);
    tvTitle.setTextSize(18);
    tvTitle.setTypeface(null, Typeface.BOLD);
    tvTitle.setSingleLine(true);
    tvTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
    titleCol.addView(tvTitle);

    TextView tvSub = new TextView(this);
    String expStr = c.expiry.isEmpty() ? "기한 없음" : CouponParser.formatDisplayDate(c.expiry) + "까지 · " + CouponParser.ddayLabel(days);
    if(c.used) expStr = "사용 완료 · " + expStr;
    tvSub.setText(expStr);
    tvSub.setTextColor(0xB8CFE2FF);
    tvSub.setTextSize(13);
    titleCol.addView(tvSub);

    LinearLayout.LayoutParams tp = new LinearLayout.LayoutParams(0, -2, 1f);
    tp.setMargins(dp(10), 0, dp(8), 0);
    top.addView(titleCol, tp);

    top.addView(pillBtn("수정", false, () -> openEdit(c)));
    wrap.addView(top, lpMargin(0, 0, 0, dp(14)));

    // 중앙 바코드 / 원본 사진 영역
    LinearLayout center = new LinearLayout(this);
    center.setOrientation(LinearLayout.VERTICAL);
    center.setGravity(Gravity.CENTER);
    center.setPadding(dp(16), dp(20), dp(16), dp(20));
    center.setBackground(glassCard(0xFFFFFFFF, 0x4480B8FF, 22));

    if(canDraw1D && !showOrigPhoto){
      // 깔끔하게 그린 1D 바코드 크게 표시
      BarcodeView bv = new BarcodeView(this, bits);
      center.addView(bv, new LinearLayout.LayoutParams(-1, dp(156)));

      TextView num = new TextView(this);
      num.setText(BarcodeDraw.formatDigits(c.barcode));
      num.setTextColor(0xFF0E1220);
      num.setTextSize(22);
      num.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
      num.setGravity(Gravity.CENTER);
      num.setPadding(0, dp(14), 0, 0);
      center.addView(num);
    }else{
      // 원본 이미지 크게 표시
      File img = store.imageFileOf(c);
      Bitmap bm = loadThumb(img, dp(900));
      if(bm != null){
        ImageView iv = new ImageView(this);
        iv.setImageBitmap(bm);
        iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
        center.addView(iv, new LinearLayout.LayoutParams(-1, 0, 1f));
      }else{
        TextView miss = new TextView(this);
        miss.setText("쿠폰 사진을 찾을 수 없어요");
        miss.setTextColor(0xFF22283C);
        miss.setTextSize(15);
        center.addView(miss);
      }
      if(!c.barcode.isEmpty()){
        TextView num = new TextView(this);
        num.setText(BarcodeDraw.formatDigits(c.barcode));
        num.setTextColor(0xFF0E1220);
        num.setTextSize(18);
        num.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        num.setGravity(Gravity.CENTER);
        num.setPadding(0, dp(10), 0, 0);
        center.addView(num);
      }
    }

    wrap.addView(center, new LinearLayout.LayoutParams(-1, 0, 1f));

    // 밝기 안내 + 원본/바코드 전환
    LinearLayout mid = new LinearLayout(this);
    mid.setOrientation(LinearLayout.HORIZONTAL);
    mid.setGravity(Gravity.CENTER_VERTICAL);
    TextView brNote = new TextView(this);
    brNote.setText("매장 인식용으로 화면을 가장 밝게 켰어요");
    brNote.setTextColor(0x99C4D6FF);
    brNote.setTextSize(12);
    mid.addView(brNote, new LinearLayout.LayoutParams(0, -2, 1f));

    if(canDraw1D){
      mid.addView(pillBtn(showOrigPhoto ? "바코드 크게 보기" : "원본 사진 보기", false, () -> {
        showOrigPhoto = !showOrigPhoto;
        renderStore();
      }));
    }
    wrap.addView(mid, lpMargin(0, dp(12), 0, dp(12)));

    // 하단 사용 완료 / 되돌리기 + 삭제
    LinearLayout bot = new LinearLayout(this);
    bot.setOrientation(LinearLayout.HORIZONTAL);

    TextView usedBtn = bigBtn(c.used ? "되돌리기" : "사용 완료", !c.used, () -> {
      boolean nextUsed = !c.used;
      store.setUsed(c.id, nextUsed, System.currentTimeMillis());
      CouponAlarm.schedule(this);
      toast(nextUsed ? "사용 완료로 옮겼어요" : "미사용 쿠폰으로 되돌렸어요");
      renderStore();
    });
    TextView delBtn = bigBtn("삭제", false, () -> confirmDelete(c));

    LinearLayout.LayoutParams bp1 = new LinearLayout.LayoutParams(0, -2, 1.6f);
    bp1.setMargins(0, 0, dp(8), 0);
    LinearLayout.LayoutParams bp2 = new LinearLayout.LayoutParams(0, -2, 0.8f);
    bot.addView(usedBtn, bp1);
    bot.addView(delBtn, bp2);
    wrap.addView(bot, new LinearLayout.LayoutParams(-1, -2));

    root.addView(wrap, new FrameLayout.LayoutParams(-1, -1));
  }

  void confirmDelete(CouponStore.Coupon c){
    new AlertDialog.Builder(this)
        .setTitle("쿠폰 삭제")
        .setMessage("「" + c.title + "」 쿠폰과 저장된 사본 사진을 지울까요?")
        .setNegativeButton("취소", null)
        .setPositiveButton("삭제", (dlg, which) -> {
          store.delete(c.id);
          CouponAlarm.schedule(this);
          toast("쿠폰을 지웠어요");
          setMaxBrightness(false);
          if(directEntry){ finish(); }
          else { mode = MODE_LIST; renderList(); }
        })
        .show();
  }

  // ---------- 공용 UI 부품 (유리 느낌 · 하늘색→보라 포인트 · 선 아이콘만) ----------

  GradientDrawable bgCosmic(){
    return new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
        new int[]{0xFF07061A, 0xFF0F122E, 0xFF151236});
  }

  GradientDrawable glassCard(int fill, int stroke, float radiusDp){
    GradientDrawable g = new GradientDrawable();
    g.setCornerRadius(dp(radiusDp));
    g.setColor(fill);
    g.setStroke(Math.max(1, dp(1)), stroke);
    return g;
  }

  GradientDrawable accentGrad(float radiusDp){
    GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,
        new int[]{0xFF5AC8FA, 0xFF8B7BFF});
    g.setCornerRadius(dp(radiusDp));
    return g;
  }

  TextView fieldLabel(String s){
    TextView tv = new TextView(this);
    tv.setText(s);
    tv.setTextColor(0xB8C6D8FF);
    tv.setTextSize(12.5f);
    tv.setTypeface(null, Typeface.BOLD);
    return tv;
  }

  TextView infoBanner(String text, int fill, int stroke){
    TextView tv = new TextView(this);
    tv.setText(text);
    tv.setTextColor(0xFFEAF2FF);
    tv.setTextSize(13);
    tv.setPadding(dp(14), dp(11), dp(14), dp(11));
    tv.setBackground(glassCard(fill, stroke, 14));
    return tv;
  }

  TextView pillBtn(String text, boolean primary, Runnable fn){
    TextView tv = new TextView(this);
    tv.setText(text);
    tv.setTextColor(primary ? 0xFF080A1A : 0xFFE8F0FF);
    tv.setTextSize(13.5f);
    tv.setTypeface(null, Typeface.BOLD);
    tv.setGravity(Gravity.CENTER);
    tv.setPadding(dp(14), dp(9), dp(14), dp(9));
    tv.setBackground(primary ? accentGrad(14) : glassCard(0x22FFFFFF, 0x449AB8FF, 14));
    tv.setOnClickListener(v -> fn.run());
    return tv;
  }

  TextView bigBtn(String text, boolean primary, Runnable fn){
    TextView tv = new TextView(this);
    tv.setText(text);
    tv.setTextColor(primary ? 0xFF080A1A : 0xFFE8F0FF);
    tv.setTextSize(15.5f);
    tv.setTypeface(null, Typeface.BOLD);
    tv.setGravity(Gravity.CENTER);
    tv.setPadding(dp(14), dp(14), dp(14), dp(14));
    tv.setBackground(primary ? accentGrad(16) : glassCard(0x20FFFFFF, 0x449AB8FF, 16));
    tv.setOnClickListener(v -> fn.run());
    return tv;
  }

  View iconBtn(String kind, Runnable fn){
    FrameLayout f = new FrameLayout(this);
    f.setBackground(glassCard(0x1EFFFFFF, 0x3A9AB8FF, 14));
    f.setLayoutParams(new LinearLayout.LayoutParams(dp(40), dp(40)));
    View ic = lineIcon(kind, dp(20), 0xFFE8F0FF);
    f.addView(ic, new FrameLayout.LayoutParams(dp(20), dp(20), Gravity.CENTER));
    f.setOnClickListener(v -> fn.run());
    return f;
  }

  View lineIcon(String kind, int sizePx, int color){
    return new View(this){
      final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
      {
        p.setStyle(Paint.Style.STROKE);
        p.setColor(color);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        setLayoutParams(new LinearLayout.LayoutParams(sizePx, sizePx));
      }
      @Override protected void onDraw(Canvas c){
        float w = getWidth(), h = getHeight();
        p.setStrokeWidth(Math.max(2f, w * 0.085f));
        if("back".equals(kind)){
          c.drawLine(w * 0.65f, h * 0.22f, w * 0.35f, h * 0.50f, p);
          c.drawLine(w * 0.35f, h * 0.50f, w * 0.65f, h * 0.78f, p);
        }else if("coupon".equals(kind)){
          RectF r = new RectF(w * 0.12f, h * 0.24f, w * 0.88f, h * 0.76f);
          c.drawRoundRect(r, w * 0.10f, w * 0.10f, p);
          c.drawLine(w * 0.64f, h * 0.26f, w * 0.64f, h * 0.74f, p);
          c.drawLine(w * 0.24f, h * 0.44f, w * 0.50f, h * 0.44f, p);
          c.drawLine(w * 0.24f, h * 0.58f, w * 0.42f, h * 0.58f, p);
        }
      }
    };
  }

  static final class BarcodeView extends View {
    final boolean[] bits;
    final Paint bar = new Paint();
    BarcodeView(Context c, boolean[] bits){
      super(c);
      this.bits = bits;
      bar.setColor(0xFF000000);
      bar.setStyle(Paint.Style.FILL);
    }
    @Override protected void onDraw(Canvas c){
      c.drawColor(0xFFFFFFFF);
      if(bits == null || bits.length == 0) return;
      float w = getWidth(), h = getHeight();
      float mod = w / bits.length;
      float top = h * 0.06f, bot = h * 0.94f;
      int i = 0;
      while(i < bits.length){
        if(!bits[i]){ i++; continue; }
        int j = i + 1;
        while(j < bits.length && bits[j]) j++;
        c.drawRect(i * mod, top, j * mod, bot, bar);
        i = j;
      }
    }
  }

  LinearLayout.LayoutParams lpMargin(int l, int t, int r, int b){
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(l, t, r, b);
    return lp;
  }

  Bitmap loadThumb(File f, int max){
    if(f == null || !f.exists()) return null;
    try{
      BitmapFactory.Options o = new BitmapFactory.Options();
      o.inJustDecodeBounds = true;
      BitmapFactory.decodeFile(f.getAbsolutePath(), o);
      if(o.outWidth <= 0 || o.outHeight <= 0) return null;
      int s = 1;
      while(Math.max(o.outWidth, o.outHeight) / (s * 2) >= max) s *= 2;
      BitmapFactory.Options dec = new BitmapFactory.Options();
      dec.inSampleSize = s;
      return BitmapFactory.decodeFile(f.getAbsolutePath(), dec);
    }catch(Throwable e){ return null; }
  }

  void toast(String s){ Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }
  static String nz(String s){ return s == null ? "" : s; }
}
