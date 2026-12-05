package az.eminlist.bakcellfinder;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.Editable;
import android.text.TextWatcher;
import org.json.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.*;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import android.util.Base64;
import android.util.JsonReader;
import android.util.JsonToken;

public class MainActivity extends Activity {
    private static final String TREE_URL = "https://api.github.com/repos/Eminlist/Bakcell/git/trees/main?recursive=1";
    private EditText tokenInput;
    private static final String BAKCELL_URL = "https://bakcell.com/number-sale?tab=esim";
    private static final int BG = Color.rgb(247,248,250), INK = Color.rgb(27,31,38), RED = Color.rgb(190,24,52);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayList<Item> database = new ArrayList<>(), filtered = new ArrayList<>();
    private final HashSet<String> seen = new HashSet<>(), sold = new HashSet<>();
    private EditText query;
    private LinearLayout resultList;
    private TextView status, count;
    private CheckBox composition;
    private Spinner sortSpinner;
    private ScrollView scroll;
    private int rendered = 0;
    private boolean loaded = false, loading = false;

    static class Item {
        final String number, category, key;
        final int price;
        Item(String n, String c, int p) { number=n; category=c; price=p; key=digits(n); }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        sold.addAll(getPreferences(0).getStringSet("sold_numbers", new HashSet<String>()));
        buildUi();
        loadDatabase();
    }

    @Override protected void onResume() {
        super.onResume();
        checkForUpdates();
    }

    private int dp(float v) { return (int)(v * getResources().getDisplayMetrics().density + .5f); }
    private TextView label(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return t;
    }
    private GradientDrawable shape(int color, int radius, int stroke) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius));
        if (stroke != 0) d.setStroke(dp(1), stroke); return d;
    }
    private LinearLayout.LayoutParams lp(int w, int h, int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w,h); p.topMargin=dp(top); return p;
    }
    private void buildUi() {
        scroll = new ScrollView(this); scroll.setFillViewport(true); scroll.setBackgroundColor(BG);
        LinearLayout root = new LinearLayout(this); root.setOrientation(1); root.setPadding(dp(18),dp(24),dp(18),dp(24));
        scroll.addView(root); setContentView(scroll);

        LinearLayout hero = new LinearLayout(this); hero.setOrientation(1); hero.setPadding(dp(18),dp(18),dp(18),dp(18));
        hero.setBackground(shape(Color.WHITE,18,Color.rgb(235,237,241))); root.addView(hero);
        LinearLayout brandRow = new LinearLayout(this); brandRow.setOrientation(0); brandRow.setGravity(Gravity.CENTER_VERTICAL);
        ImageView brandIcon = new ImageView(this); brandIcon.setImageResource(R.drawable.bakcell_app_icon);
        brandRow.addView(brandIcon,new LinearLayout.LayoutParams(dp(42),dp(42)));
        TextView brand = label("bakcell",26,RED,true); LinearLayout.LayoutParams brandTextLp=new LinearLayout.LayoutParams(-2,-2); brandTextLp.leftMargin=dp(10); brandRow.addView(brand,brandTextLp);
        hero.addView(brandRow);
        hero.addView(label("NUMBER FINDER",12,Color.DKGRAY,true), lp(-1,-2,2));
        hero.addView(label("İstədiyin nömrə kombinasiyasını tap",15,INK,false),lp(-1,-2,10));
        tokenInput = new EditText(this); tokenInput.setSingleLine(true); tokenInput.setTextSize(13); tokenInput.setHint("GitHub token (yalnız limit üçün, vacib deyil)"); tokenInput.setInputType(129); tokenInput.setText(getSavedToken()); hero.addView(tokenInput,lp(-1,dp(48),12));
        Button saveToken = new Button(this); saveToken.setText("GitHub girişini yadda saxla"); hero.addView(saveToken,lp(-1,-2,4));
        saveToken.setOnClickListener(v->{ String t=tokenInput.getText().toString().trim(); if(t.isEmpty()){getPreferences(0).edit().remove("github_token_enc").apply();Toast.makeText(this,"Token silindi. Açıq GitHub bazası tokensiz oxunacaq.",Toast.LENGTH_SHORT).show();loadDatabase();return;} try{saveTokenSecurely(t);Toast.makeText(this,"Token bu cihazda şifrələnərək saxlanıldı",Toast.LENGTH_LONG).show();loadDatabase();}catch(Exception e){Toast.makeText(this,"Token yadda saxlanmadı: "+e.getMessage(),Toast.LENGTH_LONG).show();} });
        status = label("Baza ilə əlaqə yaradılır…",12,Color.GRAY,false); hero.addView(status,lp(-1,-2,8));

        query = new EditText(this); query.setSingleLine(true); query.setTextSize(18); query.setTextColor(INK);
        query.setHint("Məsələn: 310 və ya 22"); query.setInputType(2); query.setPadding(dp(14),0,dp(14),0);
        query.setBackground(shape(Color.WHITE,14,Color.rgb(220,224,230))); root.addView(query,lp(-1,dp(54),16));

        composition = new CheckBox(this); composition.setText("Kompozisiya: rəqəmlərin yeri vacib deyil");
        composition.setTextColor(INK); root.addView(composition,lp(-1,-2,5));
        composition.setOnCheckedChangeListener((b,v)->applySearch());

        LinearLayout controls = new LinearLayout(this); controls.setGravity(Gravity.CENTER_VERTICAL);
        controls.addView(label("Sıralama",13,Color.DKGRAY,true));
        sortSpinner = new Spinner(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item,
            new String[]{"Əvvəl ucuz","Əvvəl bahalı","Nömrəyə görə"});
        sortSpinner.setAdapter(adapter); controls.addView(sortSpinner,new LinearLayout.LayoutParams(0,dp(48),1));
        root.addView(controls,lp(-1,-2,8)); sortSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            public void onNothingSelected(android.widget.AdapterView<?> p){}
            public void onItemSelected(android.widget.AdapterView<?> p,View v,int pos,long id){ if(loaded) applySearch(); }
        });

        count = label("Axtarış üçün ən azı 2 rəqəm daxil et",13,Color.GRAY,false); root.addView(count,lp(-1,-2,8));
        resultList = new LinearLayout(this); resultList.setOrientation(1); root.addView(resultList,lp(-1,-2,10));
        scroll.setOnScrollChangeListener((View v,int sx,int sy,int ox,int oy)->{
            View child=scroll.getChildAt(0);
            if(child!=null && sy+scroll.getHeight()>=child.getHeight()-dp(260)) renderNext();
        });

        Button refresh = new Button(this); refresh.setText("Baz axtarışını yenilə".replace("Baz a","Baza "));
        root.addView(refresh,lp(-1,-2,14)); refresh.setOnClickListener(v->loadDatabase());
        Button official = new Button(this); official.setText("Bakcell rəsmi səhifəsində yoxla");
        root.addView(official,lp(-1,-2,4)); official.setOnClickListener(v->openBakcell());
        TextView note=label("Qeyd: nəticələr bazadakı nömrələrdir. Satışda olması Bakcell-in rəsmi səhifəsində ayrıca təsdiqlənməlidir.",12,Color.GRAY,false);
        root.addView(note,lp(-1,-2,8));

        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int st,int c,int a){}
            public void onTextChanged(CharSequence s,int st,int before,int c){applySearch();}
            public void afterTextChanged(Editable e){}
        });
    }


    private void checkForUpdates() {
        worker.execute(() -> {
            HttpURLConnection connection = null;
            try {
                URL url = new URL("https://api.github.com/repos/Eminlist/ChatGPT/releases/tags/latest");
                connection = (HttpURLConnection) url.openConnection();
                connection.setConnectTimeout(12000);
                connection.setReadTimeout(15000);
                connection.setRequestProperty("User-Agent", "BakcellNumberFinder/1.0");
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                int code = connection.getResponseCode();
                if (code == 404) return;
                if (code < 200 || code >= 300) return;
                ByteArrayOutputStream output = new ByteArrayOutputStream();
                try (InputStream input = connection.getInputStream()) {
                    byte[] buffer = new byte[4096];
                    int count;
                    while ((count = input.read(buffer)) != -1) output.write(buffer, 0, count);
                }
                JSONObject release = new JSONObject(output.toString("UTF-8"));
                // The release tag is intentionally the fixed string "latest".
                // Read the actual semantic app version from the release body instead.
                String releaseBody = release.optString("body", "");
                java.util.regex.Matcher versionMatcher =
                    java.util.regex.Pattern.compile("App version:\\s*([0-9]+(?:\\.[0-9]+)*)").matcher(releaseBody);
                String latestVersion = versionMatcher.find() ? versionMatcher.group(1) : "";
                String downloadUrl = "";
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        if ("app-debug.apk".equals(asset.optString("name"))) {
                            downloadUrl = asset.optString("browser_download_url", "");
                            break;
                        }
                    }
                }
                if (latestVersion.isEmpty() || downloadUrl.isEmpty()) return;
                String installedVersion = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
                if (compareVersions(latestVersion, installedVersion) <= 0) return;
                String lastPrompted = getPreferences(0).getString("last_update_prompt", "");
                if (latestVersion.equals(lastPrompted)) return;
                final String versionToInstall = latestVersion;
                final String apkUrl = downloadUrl;
                runOnUiThread(() -> new android.app.AlertDialog.Builder(this)
                    .setTitle("Yeni versiya mövcuddur")
                    .setMessage("Bakcell Nömrə Axtarışının yeni versiyası (" + versionToInstall + ") yayımlanıb. APK-nı endirmək istəyirsən?")
                    .setNegativeButton("Sonra", (dialog, which) ->
                        getPreferences(0).edit().putString("last_update_prompt", versionToInstall).apply())
                    .setPositiveButton("APK-nı endir", (dialog, which) -> {
                        getPreferences(0).edit().putString("last_update_prompt", versionToInstall).apply();
                        try {
                            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(apkUrl)));
                        } catch (Exception e) {
                            Toast.makeText(this, "Endirmə səhifəsi açıla bilmədi", Toast.LENGTH_LONG).show();
                        }
                    }).show());
            } catch (Exception ignored) {
                // Update checks must never interrupt normal app use.
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private int compareVersions(String first, String second) {
        try {
            String[] a = first.split("\\.");
            String[] b = (second == null ? "0" : second).split("\\.");
            for (int i = 0; i < Math.max(a.length, b.length); i++) {
                int x = i < a.length ? Integer.parseInt(a[i].replaceAll("[^0-9].*$", "")) : 0;
                int y = i < b.length ? Integer.parseInt(b[i].replaceAll("[^0-9].*$", "")) : 0;
                if (x != y) return Integer.compare(x, y);
            }
        } catch (Exception ignored) { }
        return first.compareTo(second == null ? "" : second);
    }

    private void loadDatabase() {
        if (loading) return; loading=true; loaded=false;
        status.setText("GitHub JSON bazası yüklənir (böyük fayllar dəstəklənir)…"); resultList.removeAllViews(); database.clear(); seen.clear();
        worker.execute(()->{
            try {
                String token=getSavedToken();
                // Both repositories are public; a token is optional and only increases GitHub API rate limits.
                JSONObject tree = new JSONObject(readUrl(TREE_URL,token));
                JSONArray entries = tree.getJSONArray("tree");
                ArrayList<JSONObject> files = new ArrayList<>();
                for(int i=0;i<entries.length();i++){
                    JSONObject e=entries.getJSONObject(i); String p=e.optString("path","");
                    if(p.startsWith("Number/") && p.toLowerCase(Locale.ROOT).endsWith(".json") && !p.toLowerCase(Locale.ROOT).contains("dublikat")) files.add(e);
                }
                Collections.sort(files,(a,b)->a.optString("path","").compareTo(b.optString("path","")));
                int readableFiles=0, simpleFiles=0, simpleFailures=0; String firstSimpleError="";
                for(JSONObject entry:files) {
                    String path=entry.optString("path","");
                    try {
                        String relative=path.substring("Number/".length());
                        String file=relative.substring(relative.lastIndexOf('/')+1).replace(".json","");
                        String category=relative.contains("/")?relative.substring(0,relative.indexOf('/')):(file.contains("_")?file.substring(0,file.lastIndexOf('_')):file);
                        int price=3;
                        if(!category.equalsIgnoreCase("Simple") && file.contains("_")) {
                            try { price=Integer.parseInt(file.substring(file.lastIndexOf('_')+1).replaceAll("[^0-9]","")); } catch(Exception ignored){}
                        }
                        readJsonFile(path,category,price);
                        readableFiles++;
                        if(path.startsWith("Number/Simple/")) simpleFiles++;
                    } catch(Exception fileError) {
                        if(path.startsWith("Number/Simple/")) { simpleFailures++; if(firstSimpleError.isEmpty()) firstSimpleError=path+" → "+fileError.getClass().getSimpleName()+": "+safeMessage(fileError); }
                    }
                }
                if(simpleFiles<3 || simpleFailures>0)
                    throw new IOException("Simple: oxunan "+simpleFiles+"/3, xəta "+simpleFailures+". İlk xəta: "+firstSimpleError);
                if(readableFiles==0) throw new IOException("Heç bir JSON faylı oxunmadı.");
                loaded=true;
                runOnUiThread(()->{loading=false;status.setText("Baza tam yükləndi · "+database.size()+" unikal nömrə · 3 əsas fayl yoxlanıldı");applySearch();});
            } catch(Exception ex) {
                runOnUiThread(()->{loading=false;status.setText("Baza yüklənmədi: "+safeMessage(ex)+" · İnterneti və GitHub API limitini yoxla.");});
            }
        });
    }

    // Stream the raw JSON to avoid Base64 copies and huge in-memory JSON arrays.
    private void readJsonFile(String path,String category,int price) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL("https://raw.githubusercontent.com/Eminlist/Bakcell/main/"+path).openConnection();
        c.setConnectTimeout(20000); c.setReadTimeout(60000);
        c.setRequestProperty("User-Agent","BakcellNumberFinder/1.0");
        int code=c.getResponseCode();
        if(code<200 || code>=300) { c.disconnect(); throw new IOException("HTTP "+code+" · "+path); }
        try(JsonReader reader=new JsonReader(new InputStreamReader(c.getInputStream(),"UTF-8"))) {
            reader.setLenient(true);
            if(reader.peek()!=JsonToken.BEGIN_ARRAY) throw new IOException("JSON array deyil: "+path);
            reader.beginArray();
            while(reader.hasNext()) {
                JsonToken token=reader.peek();
                if(token==JsonToken.STRING) addNumber(reader.nextString(),category,price);
                else if(token==JsonToken.BEGIN_OBJECT) readNumberObject(reader,category,price);
                else reader.skipValue();
            }
            reader.endArray();
        } finally { c.disconnect(); }
    }

    private void readNumberObject(JsonReader reader,String defaultCategory,int defaultPrice) throws Exception {
        String number="", category=defaultCategory; int price=defaultPrice;
        reader.beginObject();
        while(reader.hasNext()) {
            String name=reader.nextName();
            if(name.equals("number") || name.equals("phone") || name.equals("msisdn")) number=reader.nextString();
            else if(name.equals("category")) category=reader.nextString();
            else if(name.equals("price")) price=reader.nextInt();
            else if(name.equals("numbers") && reader.peek()==JsonToken.BEGIN_ARRAY) {
                reader.beginArray();
                while(reader.hasNext()) { if(reader.peek()==JsonToken.STRING) addNumber(reader.nextString(),category,price); else reader.skipValue(); }
                reader.endArray();
            } else reader.skipValue();
        }
        reader.endObject();
        if(!number.isEmpty()) addNumber(number,category,price);
    }

    private void collectJson(JSONArray arr,String category,int price) {
        for(int i=0;i<arr.length();i++) {
            Object value=arr.opt(i);
            if(value instanceof String) addNumber((String)value,category,price);
            else if(value instanceof JSONObject) {
                JSONObject o=(JSONObject)value;
                String n=o.optString("number",o.optString("phone",o.optString("msisdn","")));
                if(!n.isEmpty()) addNumber(n,o.optString("category",category),o.optInt("price",price));
                else {
                    JSONArray nested=o.optJSONArray("numbers");
                    if(nested!=null) collectJson(nested,category,price);
                }
            }
        }
    }
    private void addNumber(String n,String category,int price) {
        String d=digits(n); if(d.length()<5 || !seen.add(d)) return;
        database.add(new Item(n,category,price));
    }
    private String readUrl(String address,String token) throws Exception {
        HttpURLConnection c=(HttpURLConnection)new URL(address).openConnection();
        c.setConnectTimeout(18000); c.setReadTimeout(30000); c.setRequestProperty("User-Agent","BakcellNumberFinder/1.0");
        c.setRequestProperty("Accept","application/vnd.github+json, application/json");
        if(token!=null&&!token.isEmpty()) c.setRequestProperty("Authorization","Bearer "+token);
        int code=c.getResponseCode(); InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();
        ByteArrayOutputStream out=new ByteArrayOutputStream();
        try(InputStream stream=in){byte[] b=new byte[8192];int n;while((n=stream.read(b))!=-1)out.write(b,0,n);}
        c.disconnect(); if(code<200||code>=300)throw new IOException("HTTP "+code);
        return out.toString("UTF-8");
    }
    private SecretKey getOrCreateKey() throws Exception {
        java.security.KeyStore ks=java.security.KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
        if(ks.containsAlias("bakcell_github_token")) return ((SecretKey)ks.getKey("bakcell_github_token",null));
        KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");
        kg.init(new KeyGenParameterSpec.Builder("bakcell_github_token",KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build());
        return kg.generateKey();
    }
    private void saveTokenSecurely(String token) throws Exception {
        Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,getOrCreateKey());
        byte[] encrypted=c.doFinal(token.getBytes("UTF-8"));
        String packed=Base64.encodeToString(c.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(encrypted,Base64.NO_WRAP);
        getPreferences(0).edit().putString("github_token_enc",packed).apply();
    }
    private String getSavedToken() {
        try {
            String packed=getPreferences(0).getString("github_token_enc","");
            if(packed.isEmpty()) return "";
            String[] p=packed.split(":",2); Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
            c.init(Cipher.DECRYPT_MODE,getOrCreateKey(),new GCMParameterSpec(128,Base64.decode(p[0],Base64.DEFAULT)));
            return new String(c.doFinal(Base64.decode(p[1],Base64.DEFAULT)),"UTF-8");
        } catch(Exception e){return "";}
    }
    private static String digits(String s){return s==null?"":s.replaceAll("\\D","");}
    private String safeMessage(Exception e){String m=e.getMessage();return m==null?"naməlum xəta":m;}

    private void applySearch() {
        if(resultList==null)return;
        resultList.removeAllViews(); filtered.clear(); rendered=0;
        String q=digits(query.getText().toString());
        if(q.length()<2){count.setText("Axtarış üçün ən azı 2 rəqəm daxil et");return;}
        if(!loaded){count.setText("Baza hələ yüklənməyib");return;}
        boolean comp=composition.isChecked();
        for(Item it:database) {
            if(sold.contains(it.key))continue;
            boolean match=comp?containsDigits(it.key,q):it.key.contains(q);
            if(match)filtered.add(it);
        }
        int sort=sortSpinner.getSelectedItemPosition();
        if(sort==0)Collections.sort(filtered,(a,b)->Integer.compare(a.price,b.price));
        else if(sort==1)Collections.sort(filtered,(a,b)->Integer.compare(b.price,a.price));
        else Collections.sort(filtered,(a,b)->a.number.compareTo(b.number));
        count.setText(filtered.isEmpty() ? "Uyğun nömrə tapılmadı" : "Tapıldı: "+filtered.size()+" · Nəticələr hissə-hissə göstərilir");
        renderNext();
    }
    private boolean containsDigits(String number,String q) {
        int[] have=new int[10],need=new int[10];
        for(char ch:number.toCharArray()) if(ch>='0' && ch<='9') have[ch-'0']++;
        for(char ch:q.toCharArray()) if(ch>='0' && ch<='9') need[ch-'0']++;
        // Composition mode means exactly the same digits and counts, in any order.
        return Arrays.equals(have,need);
    }
    private void renderNext() {
        if(rendered>=filtered.size())return;
        int end=Math.min(rendered+40,filtered.size());
        while(rendered<end) addRow(filtered.get(rendered++));
    }
    private void addRow(Item item) {
        LinearLayout card=new LinearLayout(this);card.setOrientation(1);card.setPadding(dp(14),dp(12),dp(14),dp(10));
        card.setBackground(shape(Color.WHITE,14,Color.rgb(232,234,238)));
        LinearLayout.LayoutParams cp=lp(-1,-2,7);resultList.addView(card,cp);
        TextView num=label(item.number,20,INK,true);card.addView(num);
        card.addView(label(item.category+"  ·  "+item.price+" AZN",13,Color.DKGRAY,false),lp(-1,-2,3));
        LinearLayout actions=new LinearLayout(this);actions.setGravity(Gravity.CENTER_VERTICAL);card.addView(actions,lp(-1,-2,5));
        Button check=new Button(this);check.setText("Bakcell-də yoxla");actions.addView(check,new LinearLayout.LayoutParams(0,dp(46),1));
        check.setOnClickListener(v->openBakcell());
        Button mark=new Button(this);mark.setText("Alınıb");actions.addView(mark,new LinearLayout.LayoutParams(0,dp(46),1));
        mark.setOnClickListener(v->{
            new android.app.AlertDialog.Builder(this).setTitle("Nömrə alınıb?")
                .setMessage(item.number+" nömrəsini bu telefondakı siyahıdan gizlətmək istəyirsən?")
                .setNegativeButton("Ləğv et",null).setPositiveButton("Təsdiqlə",(d,w)->{
                    sold.add(item.key);getPreferences(0).edit().putStringSet("sold_numbers",new HashSet<>(sold)).apply();
                    applySearch();status.setText("Nömrə bu cihazda satılmış kimi işarələndi. GitHub bazası dəyişdirilmədi.");
                }).show();
        });
    }
    private void openBakcell() {
        try {startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(BAKCELL_URL)));}
        catch(Exception e){Toast.makeText(this,"Brauzer açıla bilmədi",Toast.LENGTH_SHORT).show();}
    }
    @Override protected void onDestroy(){super.onDestroy();worker.shutdownNow();}
}
