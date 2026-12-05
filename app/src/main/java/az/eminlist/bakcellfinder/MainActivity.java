package az.eminlist.bakcellfinder;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Typeface;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.text.Editable;
import android.text.TextWatcher;
import android.content.Intent;
import android.net.Uri;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.*;
import org.json.*;

public class MainActivity extends Activity {
    private EditText query;
    private LinearLayout results;
    private TextView status;
    private final ArrayList<Item> all = new ArrayList<>();
    private final HashSet<String> sold = new HashSet<>();
    private boolean loaded = false;
    private boolean composition = false;
    private static final String API_TREE = "https://api.github.com/repos/Eminlist/Bakcell/git/trees/main?recursive=1";
    private static class Item { String number, category; int price; Item(String n,String c,int p){number=n;category=c;price=p;} }

    @Override public void onCreate(Bundle b) { super.onCreate(b); buildUi(); loadData(); }
    private int dp(float v){ return (int)(v*getResources().getDisplayMetrics().density+0.5f); }
    private TextView text(String s,int size,int color,boolean bold){ TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(null,Typeface.BOLD);return t; }
    private void buildUi(){
        ScrollView scroll=new ScrollView(this); LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(18),dp(22),dp(18),dp(18));root.setBackgroundColor(Color.rgb(247,248,250));scroll.addView(root);setContentView(scroll);
        TextView title=text("BAKCELL",26,Color.rgb(180,20,45),true);root.addView(title);
        root.addView(text("Nömrə axtarış sistemi",16,Color.DKGRAY,false));
        query=new EditText(this);query.setSingleLine(true);query.setTextSize(18);query.setHint("Məsələn: 055, 316, 22 22");query.setInputType(2);LinearLayout.LayoutParams qp=new LinearLayout.LayoutParams(-1,dp(54));qp.topMargin=dp(18);root.addView(query,qp);
        CheckBox mode=new CheckBox(this);mode.setText("Rəqəmlərin tərkibinə görə axtar (yerindən asılı deyil)");root.addView(mode);mode.setOnCheckedChangeListener((v,c)->{composition=c;search();});
        status=text("Baza yoxlanılır...",13,Color.GRAY,false);root.addView(status);
        results=new LinearLayout(this);results.setOrientation(1);LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-1,-2);rp.topMargin=dp(12);root.addView(results,rp);
        Button official=new Button(this);official.setText("Bakcell rəsmi nömrə səhifəsi");root.addView(official);official.setOnClickListener(v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://bakcell.com/number-sale?tab=esim"))));
        query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){search();}public void afterTextChanged(Editable e){}});
    }
    private void loadData(){ status.setText("GitHub bazası yoxlanılır..."); new Thread(()->{ try{
        HttpURLConnection c=(HttpURLConnection)new URL(API_TREE).openConnection();c.setConnectTimeout(15000);c.setReadTimeout(20000);c.setRequestProperty("Accept","application/vnd.github+json");
        if(c.getResponseCode()!=200) throw new Exception("GitHub bazasına giriş yoxdur (HTTP "+c.getResponseCode()+"). Bakcell repozitoriyası hazırda şəxsi ola bilər.");
        StringBuilder sb=new StringBuilder();try(BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream()))){String line;while((line=r.readLine())!=null)sb.append(line);} JSONObject tree=new JSONObject(sb.toString());JSONArray entries=tree.getJSONArray("tree");ArrayList<String> paths=new ArrayList<>();
        for(int i=0;i<entries.length();i++){JSONObject e=entries.getJSONObject(i);String p=e.optString("path");if(p.startsWith("Number/")&&p.endsWith(".json")&&!p.endsWith("Dublikat.json"))paths.add(p);}
        for(String path:paths){String raw="https://raw.githubusercontent.com/Eminlist/Bakcell/main/"+path;HttpURLConnection fc=(HttpURLConnection)new URL(raw).openConnection();fc.setConnectTimeout(15000);fc.setReadTimeout(30000);if(fc.getResponseCode()!=200)continue;StringBuilder data=new StringBuilder();try(BufferedReader r=new BufferedReader(new InputStreamReader(fc.getInputStream()))){String line;while((line=r.readLine())!=null)data.append(line);}fc.disconnect();JSONArray arr=new JSONArray(data.toString());String file=path.substring(path.lastIndexOf('/')+1);int price=3;String[] parts=file.replace(".json","").split("_");if(parts.length>1)try{price=Integer.parseInt(parts[parts.length-1]);}catch(Exception ignored){}String category=parts[0];for(int j=0;j<arr.length();j++){Object o=arr.get(j);if(o instanceof String){String n=(String)o;all.add(new Item(n,category,price));}else if(o instanceof JSONObject){JSONObject obj=(JSONObject)o;String n=obj.optString("number","");if(!n.isEmpty())all.add(new Item(n,category,obj.optInt("price",price)));}}}
        loaded=true;runOnUiThread(()->{status.setText("Baza yükləndi: "+all.size()+" nömrə. Mövcudluq rəsmi saytda ayrıca təsdiqlənməlidir.");search();});
    }catch(Exception ex){runOnUiThread(()->status.setText("Baza yüklənmədi: "+ex.getMessage()+" Nömrələrin mövcudluğu təsdiqlənmir."));}}).start(); }
    private void search(){ if(results==null)return;results.removeAllViews();String q=query.getText().toString().replaceAll("\\D","");if(q.length()<2){return;}if(!loaded){return;}int shown=0;for(Item it:all){if(sold.contains(it.number))continue;String digits=it.number.replaceAll("\\D","");boolean match=composition?containsDigits(digits,q):digits.contains(q);if(match){LinearLayout row=new LinearLayout(this);row.setOrientation(1);row.setPadding(dp(12),dp(10),dp(12),dp(10));row.setBackgroundColor(Color.WHITE);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(7);results.addView(row,lp);TextView n=text(it.number,19,Color.BLACK,true);row.addView(n);row.addView(text(it.category+"  •  "+it.price+" AZN",13,Color.DKGRAY,false));Button check=new Button(this);check.setText("Bakcell-də yoxla");row.addView(check);check.setOnClickListener(v->startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://bakcell.com/number-sale?tab=esim"))));shown++;if(shown>=100)break;}}if(shown==0)results.addView(text("Uyğun nömrə tapılmadı.",14,Color.GRAY,false));else status.setText("Tapılan nəticə: "+shown+" (ilk 100 göstərilir). Rəsmi mövcudluq təsdiqi deyil."); }
    private boolean containsDigits(String number,String q){int[] have=new int[10],need=new int[10];for(char c:number.toCharArray())if(Character.isDigit(c))have[c-'0']++;for(char c:q.toCharArray())need[c-'0']++;for(int i=0;i<10;i++)if(need[i]>have[i])return false;return true;}
}
