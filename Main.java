package com.onrender.market_zone.twa;

import android.app.*; import android.content.*; import android.graphics.*; import android.net.Uri; import android.os.*;
import android.provider.MediaStore; import android.util.Base64; import android.view.*; import android.widget.*;
import java.io.*; import java.net.*; import java.util.*; import org.json.*;

public class Main extends Activity {
  static final String SITE = "https://market-zone.onrender.com";
  LinearLayout page; SharedPreferences prefs; JSONArray items = new JSONArray(), photos = new JSONArray();
  String query = "", screen = "home"; boolean fr; Uri shot;

  String t(String ar, String f) { return fr ? f : ar; }
  public void onCreate(Bundle b) {
    super.onCreate(b);
    prefs = getSharedPreferences("mz", 0); fr = Locale.getDefault().getLanguage().equals("fr");
    frame(); home(); load();
  }
  public void onBackPressed() { if (screen.equals("home")) finish(); else home(); }

  ScrollView scroll; TextView status; Button[] tabs;
  void frame() {
    LinearLayout root = column(), bar = new LinearLayout(this);
    root.setFitsSystemWindows(true);
    tabs = new Button[] { button(t("الرئيسية", "Accueil"), v -> { query = ""; home(); load(); }),
      button(t("أضف", "Vendre"), v -> { if (cookie().isEmpty()) { account(); toast(t("سجّل الدخول للنشر", "Connectez-vous pour vendre")); } else sell(); }),
      button(t("المفضلة", "Favoris"), v -> favorites()), button(t("حسابي", "Compte"), v -> account()) };
    for (Button tab : tabs) bar.addView(tab, weight());
    status = new TextView(this); status.setPadding(24, 4, 24, 4);
    page = column(); page.setPadding(24, 12, 24, 48);
    scroll = new ScrollView(this); scroll.addView(page);
    root.addView(bar); root.addView(status); root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    setContentView(root);
  }
  // Each screen only replaces the body and marks its tab.
  void screen(String name) {
    screen = name; page.removeAllViews(); scroll.scrollTo(0, 0);
    int active = name.equals("sell") ? 1 : name.equals("fav") ? 2 : name.equals("account") ? 3 : 0;
    for (int i = 0; i < tabs.length; i++) tabs[i].setTypeface(null, i == active ? Typeface.BOLD : Typeface.NORMAL);
    for (int i = 0; i < tabs.length; i++) tabs[i].setAlpha(i == active ? 1f : 0.6f);
  }
  LinearLayout column() { LinearLayout l = new LinearLayout(this); l.setOrientation(LinearLayout.VERTICAL); return l; }
  LinearLayout.LayoutParams weight() { return new LinearLayout.LayoutParams(0, -2, 1); }
  TextView text(String s, int size) { TextView v = new TextView(this); v.setText(s); v.setTextSize(size); v.setPadding(0, 8, 0, 8); page.addView(v); return v; }
  Button button(String s, View.OnClickListener c) { Button v = new Button(this); v.setText(s); v.setAllCaps(false); v.setOnClickListener(c); return v; }
  void action(String s, View.OnClickListener c) { page.addView(button(s, c)); }
  EditText input(String hint, int type) { EditText e = new EditText(this); e.setHint(hint); e.setInputType(type); page.addView(e); return e; }
  void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_LONG).show(); }
  String cookie() { return prefs.getString("cookie", ""); }

  interface Done { void run(String body) throws Exception; }
  String problem = "";
  void call(String path, JSONObject body, Done done, Runnable failed) {
    status.setText(t("جارٍ الاتصال بالخادم… (قد يستغرق دقيقة)", "Connexion au serveur… (jusqu’à une minute)"));
    new Thread(() -> {
      try {
        HttpURLConnection c = (HttpURLConnection) new URL(SITE + "/api/" + path).openConnection();
        c.setConnectTimeout(70000); c.setReadTimeout(70000); c.setRequestProperty("Cookie", cookie());
        if (body != null) {
          c.setDoOutput(true); c.setRequestProperty("Content-Type", "application/json");
          c.getOutputStream().write(body.toString().getBytes("UTF-8"));
        }
        if (c.getResponseCode() >= 300) throw new IOException("HTTP " + c.getResponseCode());
        String set = c.getHeaderField("Set-Cookie");
        if (set != null) prefs.edit().putString("cookie", set.split(";")[0]).apply();
        ByteArrayOutputStream out = new ByteArrayOutputStream(); InputStream in = c.getInputStream();
        byte[] buf = new byte[8192]; for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
        String result = out.toString("UTF-8");
        runOnUiThread(() -> { status.setText(""); try { done.run(result); } catch (Exception e) { problem = e.getClass().getSimpleName(); failed.run(); } });
      } catch (Exception e) { problem = e.getMessage() != null && e.getMessage().startsWith("HTTP") ? e.getMessage() : e.getClass().getSimpleName(); runOnUiThread(() -> { status.setText(""); failed.run(); }); }
    }).start();
  }
  Runnable error() { return () -> toast(problem.equals("HTTP 400") ? t("تحقق من كل الحقول وأضف صورة", "Vérifiez tous les champs et ajoutez une photo")
    : problem.equals("HTTP 401") ? t("البريد أو كلمة السر غير صحيحة", "E-mail ou mot de passe incorrect")
    : problem.equals("HTTP 409") ? t("البريد مسجل من قبل", "E-mail déjà inscrit")
    : t("تعذرت العملية: ", "Échec : ") + problem); }
  void load() {
    call("listings", null, r -> {
      items = new JSONArray(r); write("cache", r);
      if (screen.equals("home")) home();
    }, () -> {
      // Offline: show the last listings saved on the phone.
      try { items = new JSONArray(read("cache")); if (screen.equals("home")) home(); } catch (Exception ignored) {}
      toast(t("دون اتصال: عرض المحفوظ", "Hors ligne : annonces enregistrées"));
    });
  }
  void write(String name, String s) { try (FileOutputStream o = openFileOutput(name, 0)) { o.write(s.getBytes("UTF-8")); } catch (IOException ignored) {} }
  String read(String name) throws IOException {
    try (Scanner s = new Scanner(openFileInput(name), "UTF-8")) { return s.useDelimiter("\\A").next(); }
  }

  void home() {
    screen("home");
    EditText q = input(t("ابحث عن منتج أو مدينة", "Chercher un produit ou une ville"), 1); q.setText(query);
    action(t("بحث / تحديث", "Chercher / actualiser"), v -> { query = q.getText().toString(); home(); load(); });
    action(t("كيف يعمل الشراء؟", "Comment acheter ?"), v -> about());
    int found = 0;
    for (int i = 0; i < items.length(); i++) {
      JSONObject l = items.optJSONObject(i);
      if (l.optString("status").equals("active") && (l.optString("title") + " " + l.optString("city")).toLowerCase().contains(query.toLowerCase())) { card(l); found++; }
    }
    if (found == 0) text(t("لا توجد إعلانات", "Aucune annonce"), 16);
  }
  void about() {
    screen("about");
    text(t("Market Zone إعلانات مبوبة بين الأشخاص. لا توجد متاجر شريكة، والتطبيق لا يبيع ولا يقبض أي مال. تواصل مع البائع بالهاتف أو WhatsApp، واتفقا على الدفع والتسليم. عاين المنتج قبل أن تدفع.",
      "Market Zone est un service de petites annonces entre particuliers. Aucun magasin partenaire. L’application ne vend rien et n’encaisse aucun paiement. Contactez le vendeur par téléphone ou WhatsApp, puis convenez du paiement et de la remise. Vérifiez le produit avant de payer."), 17);
  }
  Bitmap picture(String data) { byte[] b = Base64.decode(data.substring(data.indexOf(',') + 1), 0); return BitmapFactory.decodeByteArray(b, 0, b.length); }
  void image(String data, View.OnClickListener c) {
    ImageView v = new ImageView(this); v.setImageBitmap(picture(data)); v.setAdjustViewBounds(true); v.setMaxHeight(700); v.setOnClickListener(c); page.addView(v);
  }
  String price(JSONObject l) { return l.optInt("price") + " " + l.optString("currency"); }
  void card(JSONObject l) {
    JSONArray im = l.optJSONArray("images");
    if (im != null && im.length() > 0) image(im.optString(0), v -> detail(l));
    text(l.optString("title") + "\n" + price(l) + " · " + l.optString("city"), 18).setOnClickListener(v -> detail(l));
  }
  Set<String> saved() { return new HashSet<>(prefs.getStringSet("fav", new HashSet<>())); }
  void favorites() {
    screen("fav");
    text(saved().isEmpty() ? t("لا توجد مفضلة بعد. افتح إعلانًا واحفظه.", "Aucun favori. Ouvrez une annonce et ajoutez-la.") : t("مفضلتك", "Vos favoris"), 18);
    for (int i = 0; i < items.length(); i++) if (saved().contains("" + items.optJSONObject(i).optInt("id"))) card(items.optJSONObject(i));
  }
  void open(String action, String uri) {
    try { startActivity(new Intent(action, Uri.parse(uri))); } catch (ActivityNotFoundException e) { toast(t("لا يوجد تطبيق مناسب", "Aucune application disponible")); }
  }
  void detail(JSONObject l) {
    screen("detail");
    JSONArray im = l.optJSONArray("images");
    for (int i = 0; im != null && i < im.length(); i++) image(im.optString(i), null);
    text(l.optString("title"), 22); text(price(l), 20);
    text(l.optString("city") + " · " + l.optString("seller") + "\n\n" + l.optString("description"), 16);
    String phone = l.optString("phone"), id = "" + l.optInt("id");
    String intl = phone.startsWith("0") && l.optInt("wilaya") > 0 ? "213" + phone.substring(1) : phone.replace("+", "");
    action(t("اتصال", "Appeler"), v -> open(Intent.ACTION_DIAL, "tel:" + phone));
    action("WhatsApp", v -> open(Intent.ACTION_VIEW, "https://wa.me/" + intl));
    action(t("مشاركة", "Partager"), v -> startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain")
      .putExtra(Intent.EXTRA_TEXT, l.optString("title") + " " + SITE + "/?ad=" + id), null)));
    action(saved().contains(id) ? t("إزالة من المفضلة", "Retirer des favoris") : t("حفظ في المفضلة", "Ajouter aux favoris"), v -> {
      Set<String> s = saved(); if (!s.remove(id)) s.add(id); prefs.edit().putStringSet("fav", s).apply(); detail(l);
    });
    if (l.optBoolean("mine")) action(t("حذف الإعلان", "Supprimer l’annonce"), v -> new AlertDialog.Builder(this)
      .setMessage(t("حذف نهائي؟", "Supprimer définitivement ?")).setNegativeButton(android.R.string.cancel, null)
      .setPositiveButton(android.R.string.ok, (d, w) -> {
        try { call("action", new JSONObject().put("id", l.optInt("id")).put("action", "delete"), r -> { home(); load(); }, error()); } catch (JSONException ignored) {}
      }).show());
    action(t("المحادثة والإبلاغ على الموقع", "Messagerie et signalement (site)"), v -> open(Intent.ACTION_VIEW, SITE + "/?ad=" + id));
  }
  void account() {
    screen("account");
    text(t("حسابي", "Mon compte"), 20);
    if (!cookie().isEmpty()) {
      text(t("أنت مسجل الدخول", "Vous êtes connecté"), 18);
      action(t("خروج", "Déconnexion"), v -> { prefs.edit().remove("cookie").apply(); account(); load(); });
      action(t("كل ميزات الحساب (الموقع)", "Toutes les options (site)"), v -> open(Intent.ACTION_VIEW, SITE));
      return;
    }
    EditText name = input(t("الاسم (للتسجيل الجديد)", "Nom (inscription)"), 1), mail = input("E-mail", 33), pass = input(t("كلمة السر (8+)", "Mot de passe (8+)"), 129);
    View.OnClickListener send = v -> {
      try {
        call((Boolean.TRUE.equals(v.getTag()) ? "register" : "login"), new JSONObject().put("name", name.getText()).put("email", mail.getText().toString().trim())
          .put("password", pass.getText().toString()), r -> { home(); load(); }, error());
      } catch (JSONException ignored) {}
    };
    action(t("دخول", "Connexion"), send);
    Button register = button(t("إنشاء حساب", "Créer un compte"), send); register.setTag(true); page.addView(register);
  }
  void sell() {
    screen("sell");
    text(t("إعلان جديد", "Nouvelle annonce"), 20);
    EditText title = input(t("العنوان", "Titre"), 1), price = input(t("السعر (دج)", "Prix (DA)"), 2), wilaya = input(t("رقم الولاية 1-69", "N° de wilaya 1-69"), 2),
      city = input(t("المدينة", "Ville"), 1), phone = input(t("الهاتف", "Téléphone"), 3), about = input(t("الوصف والحالة", "Description et état"), 131073);
    TextView count = text("", 14);
    if (Build.VERSION.SDK_INT >= 29) action(t("التقط صورة بالكاميرا", "Prendre une photo"), v -> {
      ContentValues cv = new ContentValues(); cv.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
      shot = getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cv);
      try { startActivityForResult(new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, shot), 1); } catch (ActivityNotFoundException e) { error().run(); }
    });
    action(t("اختر من المعرض", "Choisir dans la galerie"), v -> startActivityForResult(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*"), 2));
    action(t("نشر", "Publier"), v -> {
      try {
        JSONObject b = new JSONObject().put("title", title.getText()).put("category", 10).put("price", price.getText()).put("currency", "DZD")
          .put("condition", "used").put("wilaya", wilaya.getText()).put("city", city.getText()).put("phone", phone.getText())
          .put("description", about.getText()).put("images", photos);
        v.setEnabled(false);
        call("listings", b, r -> { photos = new JSONArray(); toast(t("تم النشر", "Publiée")); home(); load(); }, () -> { v.setEnabled(true); error().run(); });
      } catch (JSONException ignored) {}
    });
    count.setText(t("الصور: ", "Photos : ") + photos.length() + "/3");
  }
  protected void onActivityResult(int req, int res, Intent data) {
    Uri u = req == 1 ? shot : data == null ? null : data.getData();
    if (res != RESULT_OK || u == null || photos.length() >= 3) return;
    try {
      BitmapFactory.Options o = new BitmapFactory.Options(); o.inSampleSize = 4;
      Bitmap b = BitmapFactory.decodeStream(getContentResolver().openInputStream(u), null, o);
      float k = Math.min(1f, 900f / Math.max(b.getWidth(), b.getHeight()));
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      Bitmap.createScaledBitmap(b, (int) (b.getWidth() * k), (int) (b.getHeight() * k), true).compress(Bitmap.CompressFormat.JPEG, 70, out);
      photos.put("data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), 2));
      toast(t("أضيفت الصورة ", "Photo ajoutée ") + photos.length() + "/3");
    } catch (Exception e) { error().run(); }
  }
}
