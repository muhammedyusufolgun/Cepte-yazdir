package com.olgun.cepteyazdir;

import android.app.Activity;
import android.app.AlertDialog;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.content.Intent;
import android.content.ActivityNotFoundException;
import android.content.res.ColorStateList;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;

public class MainActivity extends Activity {
    private static final int PHOTO = 101, DOCUMENT = 102;
    private static final int BG = 0xfff5f8fc, BLUE = 0xff1679ba, DARK = 0xff172c42, GRAY = 0xff62778b;
    private Uri uri;
    private String name, mime;
    private TextView selectionName, selectionDetail, print, clear;
    private ImageView selectedIcon;
    private AlertDialog infoDialog;
    private UsbPrinterConnection usbConnection;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            String saved = state.getString("uri");
            if (saved != null) uri = Uri.parse(saved);
            name = state.getString("name");
            mime = state.getString("mime");
        }
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        LinearLayout root = vertical();
        root.setBackgroundColor(BG);
        root.setPadding(dp(18), dp(10), dp(18), dp(10));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                v.setPadding(dp(18) + bars.left, dp(10) + bars.top, dp(18) + bars.right, dp(10) + bars.bottom);
            } else {
                v.setPadding(dp(18)+insets.getSystemWindowInsetLeft(),dp(10)+insets.getSystemWindowInsetTop(),dp(18)+insets.getSystemWindowInsetRight(),dp(10)+insets.getSystemWindowInsetBottom());
            }
            return insets.consumeSystemWindowInsets();
        });
        // Lay out behind system bars on old versions as well, and apply their insets once.
        if (android.os.Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        TextView title = text("Cepte Yazdır", 24, Color.WHITE, true);
        title.setGravity(Gravity.CENTER);
        title.setBackground(shape(Color.BLACK, Color.TRANSPARENT, 25));
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(54)));
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        LinearLayout.LayoutParams scrollParams = new LinearLayout.LayoutParams(-1, 0, 1);
        scrollParams.topMargin = dp(14);
        root.addView(scroll, scrollParams);
        LinearLayout body = vertical();
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        body.setPadding(dp(1),dp(3),dp(1),dp(10));
        scroll.addView(body, new ScrollView.LayoutParams(-1,-2));

        TextView intro = text("Fotoğraf ve belgelerinizi yazdırın", 16, DARK, true);
        intro.setGravity(Gravity.CENTER);
        body.addView(intro, new LinearLayout.LayoutParams(-1,-2));
        TextView desc = text("Ağ üzerinden veya uyumlu bir yazdırma hizmetiyle baskı alın.", 13, GRAY, false);
        desc.setGravity(Gravity.CENTER);
        add(body, desc, 6, -2);
        LinearLayout choices = new LinearLayout(this);
        choices.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams choicesParams = new LinearLayout.LayoutParams(-1,-2);
        choicesParams.topMargin = dp(22); body.addView(choices, choicesParams);
        LinearLayout photo = choice(R.drawable.ic_photo,"Fotoğraf seç","Galeri ve resimler", v -> pick(true));
        LinearLayout doc = choice(R.drawable.ic_document,"Belge seç","PDF, TXT, Word, Excel", v -> pick(false));
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0,dp(132),1);
        left.rightMargin = dp(6); choices.addView(doc,left);
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0,dp(132),1);
        right.leftMargin = dp(6); choices.addView(photo,right);

        TextView selectionTitle = text("Seçilen dosya",15,DARK,true);
        selectionTitle.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        add(body,selectionTitle,14,dp(40));
        LinearLayout selected = new LinearLayout(this);
        selected.setGravity(Gravity.CENTER_VERTICAL);
        selected.setPadding(dp(13),dp(13),dp(13),dp(13));
        selected.setBackground(shape(Color.WHITE,0xffdce7f0,17));
        add(body,selected,2,-2);
        selectedIcon = new ImageView(this);
        selectedIcon.setImageResource(R.drawable.ic_document);
        selectedIcon.setBackground(shape(0xffeaf4fb,Color.TRANSPARENT,12));
        selectedIcon.setPadding(dp(9),dp(9),dp(9),dp(9));
        selected.addView(selectedIcon,new LinearLayout.LayoutParams(dp(48),dp(48)));
        LinearLayout fileText = vertical();
        LinearLayout.LayoutParams f = new LinearLayout.LayoutParams(0,-2,1); f.leftMargin=dp(12);
        selected.addView(fileText,f);
        selectionName = text("",15,DARK,true);
        selectionName.setMaxLines(2);
        selectionName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        fileText.addView(selectionName);
        selectionDetail = text("",12,GRAY,false);
        add(fileText,selectionDetail,4,-2);
        clear = text("×",24,GRAY,true);
        clear.setContentDescription("Seçimi kaldır");
        clear.setGravity(Gravity.CENTER);
        clear.setBackground(ripple(Color.TRANSPARENT, 0xffdce7f0, 25));
        selected.addView(clear,new LinearLayout.LayoutParams(dp(48),dp(48)));
        clear.setOnClickListener(v -> { uri=null; name=null; mime=null; refresh(); });

        print = button("Yazdır", true, v -> startPrint());
        add(body, print, 17, dp(54));

        final String tipText = "Yazıcıyı yazdırma ekranından seçebilir, sayfa ve kopya ayarlarını düzenleyebilirsiniz. ";
        final String settingsLabel = "Yazıcı\u00a0ayarları";
        final String gap = "\u00a0\u00a0\u00a0";
        final String infoLabel = "Bilgi";
        SpannableString links = new SpannableString(tipText + settingsLabel + gap + infoLabel);
        links.setSpan(linkSpan(v -> openSettings()),tipText.length(),tipText.length()+settingsLabel.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int infoStart = tipText.length()+settingsLabel.length()+gap.length();
        links.setSpan(linkSpan(v -> showPrinterHelp()),infoStart,infoStart+infoLabel.length(),Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        TextView tip = text("",13,GRAY,false);
        tip.setText(links);
        tip.setMovementMethod(LinkMovementMethod.getInstance());
        tip.setHighlightColor(Color.TRANSPARENT);
        tip.setGravity(Gravity.CENTER);
        tip.setLineSpacing(dp(3),1f);
        tip.setPadding(dp(9),dp(9),dp(9),dp(9));
        add(body,tip,13,-2);

        TextView usbStatus = text("USB bağlantısı",13,DARK,true);
        usbStatus.setGravity(Gravity.CENTER);
        usbStatus.setMinHeight(dp(48));
        usbStatus.setPadding(dp(8),dp(6),dp(8),dp(6));
        usbStatus.setBackground(ripple(0xffeaf4fb,0xffdce7f0,12));
        add(body,usbStatus,4,-2);
        usbConnection = new UsbPrinterConnection(this,usbStatus);

        TextView signature = text("Muhammed Yusuf OLGUN", 13, 0xffa0aab4, false);
        signature.setGravity(Gravity.CENTER);
        signature.setPadding(0,dp(7),0,dp(3));
        root.addView(signature,new LinearLayout.LayoutParams(-1,-2));
        setContentView(root);
        root.requestApplyInsets();
        refresh();
    }

    private void refresh() {
        boolean has = uri != null;
        selectionName.setText(has ? name : "Dosya seçilmedi");
        boolean photo = has && mime != null && mime.startsWith("image/");
        selectionDetail.setText(has ? (photo ? "Fotoğraf" : ("application/pdf".equals(mime) ? "PDF belgesi" : OfficeDocument.isWord(mime) ? "Word belgesi • temel baskı" : OfficeDocument.isExcel(mime) ? "Excel tablosu • temel baskı" : "Metin belgesi")) : "Yazdırmak için bir dosya seçin.");
        selectedIcon.setImageResource(photo ? R.drawable.ic_photo : R.drawable.ic_document);
        clear.setVisibility(has ? View.VISIBLE : View.GONE);
        print.setEnabled(has);
        print.setBackground(ripple(has ? 0xff90caf9 : 0xffc8e5fa, Color.TRANSPARENT, 16));
        print.setTextColor(has ? DARK : GRAY);
    }

    private void pick(boolean photo) {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        intent.setType(photo ? "image/*" : "*/*");
        if (!photo) intent.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","text/plain",OfficeDocument.DOCX,OfficeDocument.DOC,OfficeDocument.XLSX,OfficeDocument.XLS});
        try { startActivityForResult(intent,photo?PHOTO:DOCUMENT); }
        catch(ActivityNotFoundException e) { toast("Dosya seçici bulunamadı."); }
    }
    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request,result,data);
        if (result != RESULT_OK || data == null || data.getData() == null || (request != PHOTO && request != DOCUMENT)) return;
        Uri chosen = data.getData();
        String type = getContentResolver().getType(chosen);
        String display = null;
        try (Cursor c = getContentResolver().query(chosen,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if (c != null && c.moveToFirst()) display = c.getString(0);
        } catch(Exception ignored) { }
        if (display == null || display.trim().isEmpty()) display = request == PHOTO ? "Fotoğraf" : "Belge";
        String lower = display.toLowerCase(java.util.Locale.ROOT);
        if (request == PHOTO) {
            if (type == null || !type.startsWith("image/")) type = "image/*";
        } else if ("application/pdf".equals(type) || lower.endsWith(".pdf")) type = "application/pdf";
        else if ("text/plain".equals(type) || lower.endsWith(".txt")) type = "text/plain";
        else { String office = OfficeDocument.resolveMime(type, lower); if (office == null) { toast("Lütfen PDF, TXT, Word veya Excel dosyası seçin."); return; } type = office; }
        // The activity grant survives configuration changes; no broad storage access is requested.
        uri = chosen; name = display; mime = type; refresh();
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        if (uri != null) out.putString("uri",uri.toString());
        out.putString("name",name); out.putString("mime",mime);
    }
    private void startPrint() {
        if (uri == null) return;
        PrintManager manager = (PrintManager)getSystemService(PRINT_SERVICE);
        if (manager == null) { toast("Yazdırma sistemi kullanılamıyor."); return; }
        PrintAttributes.MediaSize media = OfficeDocument.isExcel(mime) ? PrintAttributes.MediaSize.ISO_A4.asLandscape() : PrintAttributes.MediaSize.ISO_A4;
        PrintAttributes attrs = new PrintAttributes.Builder().setMediaSize(media).setColorMode(PrintAttributes.COLOR_MODE_COLOR).setMinMargins(PrintAttributes.Margins.NO_MARGINS).build();
        try { manager.print(name, new LocalPrintAdapter(this,uri,name,mime),attrs); }
        catch(Exception e) { toast("Yazdırma ekranı açılamadı."); }
    }
    @Override protected void onStart() {
        super.onStart();
        if (usbConnection != null) usbConnection.start();
    }
    @Override protected void onStop() {
        if (usbConnection != null) usbConnection.stop();
        super.onStop();
    }
    @Override protected void onDestroy() {
        if (usbConnection != null) usbConnection.destroy();
        if (infoDialog != null) infoDialog.dismiss();
        super.onDestroy();
    }

    private void showPrinterHelp() {
        String instructions =
                "VARSAYILAN YAZDIRMA HİZMETİ\n" +
                "Android’in yerleşik yazdırma hizmetidir; Cepte Yazdır kendi yazıcı sürücüsünü kurmaz.\n\n" +
                "AĞ YAZICISI EKLEME\n" +
                "1. Telefonu ve yazıcıyı aynı yerel ağa bağlayın (Wi-Fi veya yazıcının Ethernet bağlantısı).\n" +
                "2. Yazıcı ayarları > Varsayılan Yazdırma Hizmeti bölümünü açın ve etkinleştirin.\n" +
                "3. Üç nokta menüsünden Yazıcı ekle seçeneğine dokunun. Bulunamazsa, hizmet destekliyorsa yazıcının IP adresini girin.\n" +
                "4. Uygulamaya dönüp Yazdır ekranında yazıcıyı seçin.\n\n" +
                "MARKA VE MODEL\n" +
                "Mopria uyumlu modelleri önce varsayılan hizmetle deneyin. Gerekirse Yazdırma > Eklenti indir üzerinden üreticinin resmî hizmetini kurun. Örnekler: HP Print Service Plugin, Canon Print Service, Epson Print Enabler, Brother Print Service Plugin. Model uyumluluğunu üreticinin destek sitesinden kontrol edin.";
        if (infoDialog != null && infoDialog.isShowing()) return;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Bilgi")
                .setMessage(instructions)
                .setCancelable(true)
                .create();
        infoDialog = dialog;
        dialog.setOnDismissListener(ignored -> {
            if (infoDialog == dialog) infoDialog = null;
        });
        dialog.setCanceledOnTouchOutside(true);
        dialog.show();
    }
    private ClickableSpan linkSpan(View.OnClickListener click) {
        return new ClickableSpan() {
            @Override public void onClick(View widget) { click.onClick(widget); }
            @Override public void updateDrawState(TextPaint ds) {
                ds.setColor(BLUE);
                ds.setUnderlineText(true);
            }
        };
    }
    private void openSettings() {
        try { startActivity(new Intent("android.settings.ACTION_PRINT_SETTINGS")); }
        catch(ActivityNotFoundException e) { startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)); }
    }
    private void toast(String s) { Toast.makeText(this,s,Toast.LENGTH_LONG).show(); }
    private int dp(float n) { return Math.round(n*getResources().getDisplayMetrics().density); }
    private LinearLayout vertical() { LinearLayout l=new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
    private TextView text(String s,int size,int color,boolean bold) {
        TextView t=new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL)); return t;
    }
    private GradientDrawable shape(int color,int stroke,int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if(stroke != Color.TRANSPARENT) d.setStroke(dp(1),stroke); return d;
    }
    private RippleDrawable ripple(int fill,int stroke,int radius) {
        return new RippleDrawable(ColorStateList.valueOf(0x220f6b9f),shape(fill,stroke,radius),shape(Color.WHITE,Color.TRANSPARENT,radius));
    }
    private void add(LinearLayout parent,View view,int margin,int height) {
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,height); params.topMargin=dp(margin); parent.addView(view,params);
    }
    private TextView button(String label,boolean primary,View.OnClickListener click) {
        TextView v=text(label,16,primary?Color.WHITE:BLUE,true);
        v.setGravity(Gravity.CENTER); v.setBackground(ripple(primary?BLUE:Color.WHITE,primary?Color.TRANSPARENT:0xffc6dfef,16));
        v.setOnClickListener(click); v.setFocusable(true); v.setAccessibilityDelegate(new View.AccessibilityDelegate(){
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host,info); info.setClassName(Button.class.getName());
            }
        }); return v;
    }
    private LinearLayout choice(int icon,String label,String detail,View.OnClickListener click) {
        LinearLayout card=vertical(); card.setGravity(Gravity.CENTER); card.setPadding(dp(6),dp(9),dp(6),dp(9));
        card.setBackground(ripple(Color.WHITE,0xffdce7f0,19)); card.setOnClickListener(click); card.setFocusable(true);
        card.setContentDescription(label+", "+detail);
        ImageView img=new ImageView(this); img.setImageResource(icon); img.setPadding(dp(9),dp(9),dp(9),dp(9));
        img.setBackground(shape(0xffe7f3fb,Color.TRANSPARENT,16)); card.addView(img,new LinearLayout.LayoutParams(dp(56),dp(56)));
        TextView heading=text(label,16,DARK,true); heading.setGravity(Gravity.CENTER); add(card,heading,9,-2);
        TextView sub=text(detail,12,GRAY,false); sub.setGravity(Gravity.CENTER); add(card,sub,3,-2);
        return card;
    }
}
