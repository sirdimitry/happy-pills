package local.doseclock.med;
import android.app.*;
import java.io.*;
import java.util.regex.*;
import com.googlecode.tesseract.android.TessBaseAPI;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.content.*;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import org.json.*;

public class Main extends Activity {
 final boolean night(){return (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)==android.content.res.Configuration.UI_MODE_NIGHT_YES;}
 int BG,SUR,FG,SUB,MINT,WARN,EDGE,SOFT,NAV,HIGHLIGHT,ONACCENT,RIPPLE;
 int[] periodFills;
 void applyPalette(){
  boolean n=night();BG=n?0xff171823:0xfff7f6fa;SUR=n?0xff212334:0xffffffff;FG=n?0xfff1eff9:0xff222435;SUB=n?0xffb4b5cb:0xff51566f;
  MINT=n?0xffc9bff1:0xff544d87;WARN=n?0xffffc08f:0xff78491e;EDGE=n?0xff383a52:0xffe0ddea;SOFT=n?0xff2a2c41:0xffedeaf4;
  NAV=n?0xff1e2030:0xfff0eef5;HIGHLIGHT=n?0xff302c47:0xffe9e6f3;ONACCENT=n?0xff231d38:Color.WHITE;RIPPLE=n?0x50c9bff1:0x38544d87;
  periodFills=n?new int[]{0xff30303d,0xff293448,0xff303149,0xff333047}:new int[]{0xfff1ebef,0xffe8edf7,0xffeeedf6,0xffeae7f3};
 }
 void touchMotion(TextView v){
  v.setOnTouchListener((w,e)->{
   if(!android.animation.ValueAnimator.areAnimatorsEnabled())return false;
   int action=e.getActionMasked();
   if(action==MotionEvent.ACTION_DOWN || action==MotionEvent.ACTION_UP || action==MotionEvent.ACTION_CANCEL){
    boolean down=action==MotionEvent.ACTION_DOWN;float scale=down?.975f:1f;
    w.animate().cancel();w.animate().scaleX(scale).scaleY(scale).setDuration(down?75:125).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
   }
   return false;
  });
 }
 static final String CHANNEL="dose_reminders", TEST="local.doseclock.TEST", ALARM="local.doseclock.ALARM";
 static final String[] SHAPES={"Не указана","Круглая","Овальная","Капсула кремовая","Овальная розовая","Маленькая круглая","Круглая с риской","Крупная миндалевидная","Светло-розовая овальная"};
 static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm");
 LinearLayout page; boolean all=false,stockTab=false; float lid=-1f; android.animation.ValueAnimator eyeAnimation;
 boolean hideNames(){return prefs(this).getBoolean("privacy_eye",false);} LocalDate selected=LocalDate.now();
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("private_plan",0);}
 static JSONObject item(int id,String name,String dose,String time,String start,String end,boolean on,int shape,String note){
  JSONObject o=new JSONObject();try{o.put("id",id).put("name",name).put("dose",dose).put("time",time).put("start",start).put("end",end).put("on",on).put("shape",shape).put("note",note);}catch(Exception e){throw new IllegalArgumentException(e);}return o;
 }
 static JSONArray rows(Context c){return stored(c,"rows");}
 static JSONArray stored(Context c,String key){
  try{return new JSONArray(prefs(c).getString(key,"[]"));}catch(JSONException bad){return new JSONArray();}
 }
 static JSONObject find(Context c,int id){JSONArray a=rows(c);for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&o.optInt("id")==id)return o;}return null;}
 static boolean applies(JSONObject o,LocalDate d){try{return (o.optString("start").isEmpty()||!d.isBefore(LocalDate.parse(o.optString("start"))))&&(o.optString("end").isEmpty()||!d.isAfter(LocalDate.parse(o.optString("end"))));}catch(Exception e){return false;}}
 static String mark(int id,LocalDate d){return "taken_"+id+"_"+d;}
 static boolean allowed(Context c){return ((AlarmManager)c.getSystemService(ALARM_SERVICE)).canScheduleExactAlarms();}
 static boolean notifyAllowed(Context c){return ((NotificationManager)c.getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled();}
 static PendingIntent alarm(Context c,int id,String action,long stamp){return PendingIntent.getBroadcast(c,id,new Intent(c,Alerts.class).setAction(action).putExtra("id",id).putExtra("stamp",stamp),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static PendingIntent opening(Context c){return PendingIntent.getActivity(c,0,new Intent(c,Main.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);}
 static void schedule(Context c,JSONObject o){
  int id=o.optInt("id");AlarmManager m=(AlarmManager)c.getSystemService(ALARM_SERVICE);m.cancel(alarm(c,id,ALARM,0));
  if(!o.optBoolean("on")||!allowed(c)||!notifyAllowed(c))return;
  try{
   LocalDate d=LocalDate.now();String start=o.optString("start");if(!start.isEmpty()&&d.isBefore(LocalDate.parse(start)))d=LocalDate.parse(start);
   LocalTime t=LocalTime.parse(o.optString("time"));long now=System.currentTimeMillis();long when=d.atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
   if(when<=now||prefs(c).getBoolean(mark(id,d),false)){d=d.plusDays(1);when=d.atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();}
   if(applies(o,d))m.setAlarmClock(new AlarmManager.AlarmClockInfo(when,opening(c)),alarm(c,id,ALARM,when));
  }catch(RuntimeException ignored){}
 }
 static void sync(Context c){JSONArray a=rows(c);for(int i=0;i<a.length();i++)if(a.optJSONObject(i)!=null)schedule(c,a.optJSONObject(i));syncStock(c);}
static final String STOCK="local.doseclock.STOCK";
 static JSONArray stocks(Context c){return stored(c,"stock_public_v1");}
 static String stockName(JSONObject stock){return stock.optString("name");}
 void addStock(){
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),0);
  EditText name=field(fields,"Название","");name.setHint("Название препарата");
  AlertDialog d=new AlertDialog.Builder(this).setTitle("Добавить упаковку").setView(fields)
     .setNegativeButton("Отмена",null).setPositiveButton("Добавить",null).create();d.show();
  d.getButton(-1).setOnClickListener(v->{
   String text=name.getText().toString().trim();if(text.isEmpty()){name.setError("Нужно название");return;}
   JSONArray items=stocks(this);
   for(int i=0;i<items.length();i++){JSONObject x=items.optJSONObject(i);if(x!=null&&stockName(x).equalsIgnoreCase(text)){d.dismiss();editStock(i);return;}}
   int i=items.length();JSONObject x=stockData(i,-1,0,"","",false);
   try{x.put("name",text);}catch(JSONException invalid){return;}
   items.put(x);prefs(this).edit().putString("stock_public_v1",items.toString()).commit();
   d.dismiss();draw();editStock(i);
  });
 }
 static JSONObject stockData(int i,int q,int per,String start,String end,boolean on){
  JSONObject o=new JSONObject();try{return o.put("i",i).put("q",q).put("per",per).put("start",start).put("end",end).put("on",on);}catch(JSONException bad){return o;}
 }
 static LocalDate runout(JSONObject o){
  try{int q=o.optInt("q",-1), per=o.optInt("per");if(!o.optBoolean("on")||q<0||per<1)return null;
   LocalDate start=LocalDate.parse(o.optString("start"));String e=o.optString("end");LocalDate last=e.isEmpty()?null:LocalDate.parse(e);
   LocalDate missing=start.plusDays(q/per);
   if(last!=null&&(last.isBefore(start)||missing.isAfter(last)))return null;
   return q>0&&q%per==0?missing.minusDays(1):missing;
  }catch(Exception invalid){return null;}
 }

 static final DateTimeFormatter STOCK_CLOCK=DateTimeFormatter.ofPattern("dd.MM 'в' HH:mm");
 static class StockForecast {
  LocalDateTime last; int left; boolean finished; StockForecast(LocalDateTime l,int q,boolean f){last=l;left=q;finished=f;}
 }
 static StockForecast precise(Context c,JSONObject stock){
  try{
   int k=stock.optInt("i"), qty=stock.optInt("q",-1), per=stock.optInt("per");if(k<0||stockName(stock).isEmpty()||qty<0||per<1)return null;
   LocalDate start=LocalDate.parse(stock.optString("start")); LocalDateTime from=LocalDateTime.parse(stock.optString("from",start.atStartOfDay().toString()));
   String endText=stock.optString("end"); LocalDate end=endText.isEmpty()?null:LocalDate.parse(endText);
   JSONArray a=rows(c); LocalDateTime last=null;
   for(int day=0;day<3660;day++){
    LocalDate d=start.plusDays(day);
    if(end!=null&&d.isAfter(end))return last==null?null:new StockForecast(last,qty,true);
    TreeMap<LocalTime,Integer> slots=new TreeMap<>();int total=0;
    for(int i=0;i<a.length();i++){
     JSONObject row=a.optJSONObject(i);if(row==null||!row.optBoolean("on")||!stockName(stock).equalsIgnoreCase(row.optString("name").trim())||!applies(row,d))continue;
     Matcher m=Pattern.compile("^([1-9]\\d?)[ \\t]+(?:таблет|таб\\.|капсул|капс\\.)",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE).matcher(row.optString("dose").trim());if(!m.find())return null;
     LocalTime at=LocalTime.parse(row.optString("time"));if(slots.containsKey(at))return null;
     int amount=Integer.parseInt(m.group(1));total+=amount;slots.put(at,amount);
    }
    if(total!=per)return null;
    for(Map.Entry<LocalTime,Integer> slot:slots.entrySet()){
     LocalDateTime at=d.atTime(slot.getKey());if(at.isBefore(from))continue;
     if(qty<slot.getValue())return new StockForecast(last,qty,false);
     qty-=slot.getValue();last=at;
    }
    if(end!=null&&d.equals(end))return last==null?null:new StockForecast(last,qty,true);
    if(qty==0&&last!=null)return new StockForecast(last,0,false);

   }
  }catch(Exception invalid){}
  return null;
 }
 static long stockSignal(Context c,JSONObject o,LocalDate d){
  StockForecast f=precise(c,o);
  if(f!=null)return f.finished?-1:(f.last==null?0:f.last.atZone(ZoneId.systemDefault()).toInstant().minus(Duration.ofHours(24)).toEpochMilli());
  return d==null?-1:d.minusDays(1).atTime(9,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
 }
 static String stockMark(JSONObject o,LocalDate d){return "stock_alert_"+o.optInt("i")+"_"+o.optInt("q")+"_"+o.optInt("per")+"_"+o.optString("start")+"_"+d;}
 static void syncStock(Context c){
  JSONArray a=stocks(c);AlarmManager m=(AlarmManager)c.getSystemService(ALARM_SERVICE);
  for(int i=0;i<a.length();i++){
   JSONObject o=a.optJSONObject(i);if(o==null)continue;int id=90000+i;m.cancel(alarm(c,id,STOCK,0));
   LocalDate d=runout(o);if(d==null||!allowed(c)||!notifyAllowed(c)||prefs(c).getBoolean(stockMark(o,d),false))continue;
   String e=o.optString("end");if(!e.isEmpty()&&LocalDate.now().isAfter(LocalDate.parse(e)))continue;
   long signal=stockSignal(c,o,d);if(signal<0)continue;
   long when=Math.max(signal,System.currentTimeMillis()+2500);
   try{m.setAlarmClock(new AlarmManager.AlarmClockInfo(when,opening(c)),alarm(c,id,STOCK,when));}catch(SecurityException ignored){}
  }
 }
 static void postStock(Context c,int id){int n=id-90000;if(n<0)return;JSONObject o=stocks(c).optJSONObject(n);if(o==null)return;LocalDate d=runout(o);
  long expected=stockSignal(c,o,d);if(d==null||expected<0||System.currentTimeMillis()+1000<expected||prefs(c).getBoolean(stockMark(o,d),false)||!notifyAllowed(c))return;
  StockForecast f=precise(c,o);post(c,id,"Заканчивается: "+stockName(o),"По расчёту запаса: "+(f!=null&&f.last!=null?f.last.format(STOCK_CLOCK):d.format(DateTimeFormatter.ofPattern("dd.MM")))+". Проверь остаток. Если курс ещё идёт, пополни запас по назначению.");
  prefs(c).edit().putBoolean(stockMark(o,d),true).commit();
 }
 void drawStock(){
  add(page,t("Запас лекарств",24,FG,true),5);
  add(page,t("Если расписание приёмов полное, напомним за 24 часа до последнего приёма по запасу. Когда известен только расход в сутки, напомним утром накануне.",14,SUB,false),16);
  add(page,btn("Добавить упаковку",true,this::addStock),10);
  JSONArray a=stocks(this);
  for(int i=0;i<a.length();i++){final int k=i;JSONObject o=a.optJSONObject(i);if(o==null)continue;
   LinearLayout p=col();p.setBackground(box(SUR,22));p.setPadding(dp(15),dp(13),dp(15),dp(13));add(p,t(stockName(o),19,FG,true),4);
   int q=o.optInt("q",-1);String label=q<0?"Остаток ещё не указан":"Учтено при вводе: "+q+" шт.";
   LocalDate d=runout(o);String hint=!o.optBoolean("on")?"Напоминание выключено · нужно сверить данные":d==null?"Запаса хватает до конца указанного курса":"Запас до "+d.format(DateTimeFormatter.ofPattern("dd.MM"))+" · напоминание накануне";
   StockForecast f=precise(this,o);
   if(f!=null&&f.last!=null)hint=(f.finished?"Последний приём курса: ":"Последний приём по запасу: ")+f.last.format(STOCK_CLOCK)+" · останется "+f.left+" шт.";
   else if(f!=null&&f.last==null&&!f.finished)hint="Текущего запаса уже не хватает на полный приём";
   int full=o.optInt("pack",-1), daily=o.optInt("per");if(full>0&&daily>0)hint+="\nПолная пачка: "+full+" шт. · "+(full/daily)+" полн. дн."+(full%daily==0?"":" + "+full%daily+" шт.");
   String expiry=o.optString("pack_expiry");if(!expiry.isEmpty())hint+="\nГоден до: "+displayPackExpiry(expiry);
   add(p,t(label,15,MINT,true),4);add(p,t(hint,13,SUB,false),8);LinearLayout actions=row();share(actions,btn("Ввести вручную",false,()->editStock(k)),0);share(actions,btn("Фото упаковки",true,()->photoOptions(k)),8);add(p,actions,0);add(page,p,10);}
 }
 void editStock(int k){editStock(k,-1,false);}
 void editStock(int k,int found,boolean scanned){editStock(k,found,scanned,null);}
 void editStock(int k,int found,boolean scanned,Bundle restored){
  JSONObject o=stocks(this).optJSONObject(k);if(o==null)return;
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),0);ScrollView sc=new ScrollView(this);sc.addView(fields);
  if(scanned)add(fields,t(found>0?"На фото найдено: "+found+" шт. Сверь число с упаковкой.":"На фото не удалось уверенно прочесть количество. Введи его с упаковки.",14,found>0?MINT:WARN,true),10);
  EditText pack=field(fields,"Количество в полной пачке, шт.",found>0?String.valueOf(found):(o.optInt("pack",-1)<0?"":String.valueOf(o.optInt("pack"))));
  EditText q=field(fields,"Фактический остаток, шт.",o.optInt("q",-1)<0?"":String.valueOf(o.optInt("q")));
  pack.setInputType(2);q.setInputType(2);
  EditText per=field(fields,"Штук в сутки по подтверждённому назначению",o.optInt("per")<1?"":String.valueOf(o.optInt("per")));
  EditText start=field(fields,"Дата пересчёта / начала курса · ГГГГ-ММ-ДД",o.optString("start").isEmpty()?LocalDate.now().toString():o.optString("start"));
  EditText expiry=field(fields,"Дата «годен до» с упаковки (необязательно)",scanned?"":displayPackExpiry(o.optString("pack_expiry")));
  expiry.setHint("ММ.ГГГГ или ДД.ММ.ГГГГ");
  final boolean[] fresh={false};
  add(fields,btn("Пачка новая: взять полное количество",false,()->{
   if(pack.getText().toString().trim().isEmpty()){pack.setError("Укажи число на упаковке");return;}
   q.setText(pack.getText().toString().trim());start.setText(LocalDate.now().toString());if(!fresh[0]&&expiry.getText().toString().trim().equals(displayPackExpiry(o.optString("pack_expiry"))))expiry.setText("");fresh[0]=true;
  }),10);
  EditText end=field(fields,"Последний день курса · ГГГГ-ММ-ДД",o.optString("end"));
  Switch on=new Switch(this);on.setText("Напомнить о пополнении");on.setChecked(o.optBoolean("on"));per.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){}
   public void afterTextChanged(android.text.Editable s){try{if(Integer.parseInt(s.toString())>0&&!q.getText().toString().trim().isEmpty())on.setChecked(true);}catch(NumberFormatException ignored){}}
  });add(fields,on,8);add(fields,t("Без подтверждённого расхода сохраним запас без напоминания. Фото не меняет расписание приёма.",12,SUB,false),8);
  AlertDialog d=new AlertDialog.Builder(this).setTitle(stockName(o)).setView(sc).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();d.show();
  EditText[] draftFields={pack,q,per,start,end,expiry};
  if(restored!=null){
   for(int i=0;i<draftFields.length;i++)if(restored.containsKey("field"+i))draftFields[i].setText(restored.getString("field"+i));
   on.setChecked(restored.getBoolean("on"));fresh[0]=restored.getBoolean("fresh");
  }
  stockDialog=d;
  stockDraft=()->{Bundle state=new Bundle();state.putInt("k",k);state.putInt("found",found);state.putBoolean("scanned",scanned);state.putBoolean("on",on.isChecked());state.putBoolean("fresh",fresh[0]);for(int i=0;i<draftFields.length;i++)state.putString("field"+i,draftFields[i].getText().toString());return state;};
  d.setOnDismissListener(ignored->{if(stockDialog==d){stockDialog=null;stockDraft=null;}});
  d.getButton(-1).setOnClickListener(v->{String st=start.getText().toString().trim(),en=end.getText().toString().trim();try{
   String qtext=q.getText().toString().trim(), ptext=pack.getText().toString().trim(), dt=per.getText().toString().trim();
   int qty=qtext.isEmpty()?-1:Integer.parseInt(qtext),full=ptext.isEmpty()?-1:Integer.parseInt(ptext),daily=dt.isEmpty()?0:Integer.parseInt(dt);
   if(full==0||full>100000||qty>100000||daily<0||daily>100)throw new IllegalArgumentException();
   if(on.isChecked()&&(daily<1||qty<0)){if(daily<1)per.setError("Укажи подтверждённый расход в сутки");if(qty<0)q.setError("Укажи фактический остаток");return;}
   LocalDate s=LocalDate.parse(st);if(!en.isEmpty()&&LocalDate.parse(en).isBefore(s))throw new IllegalArgumentException();
   String exp;
   try{exp=packExpiry(expiry.getText().toString());}catch(RuntimeException invalid){expiry.setError("Укажи дату с упаковки: ММ.ГГГГ или ДД.ММ.ГГГГ");return;}
   JSONArray a=stocks(this);JSONObject saved=new JSONObject(a.optJSONObject(k).toString());JSONObject changed=stockData(k,qty,daily,st,en,on.isChecked());
   for(Iterator<String> keys=changed.keys();keys.hasNext();){String key=keys.next();saved.put(key,changed.get(key));}
   saved.put("pack",full).put("pack_expiry",exp);
   if(fresh[0]||qty!=o.optInt("q",-1)||!st.equals(o.optString("start"))||!saved.has("from"))saved.put("from",(s.equals(LocalDate.now())?LocalDateTime.now().withSecond(0).withNano(0):s.atStartOfDay()).toString());
   a.put(k,saved);prefs(this).edit().putString("stock_public_v1",a.toString()).commit();syncStock(this);d.dismiss();draw();
  }catch(Exception bad){q.setError("Проверь целые числа и даты");}});
 }

 static String packExpiry(String raw){
  String v=raw.trim();if(v.isEmpty())return "";
  String[] p=v.split("[./-]",-1);if(p.length!=2&&p.length!=3)throw new IllegalArgumentException();
  for(String f:p)if(!f.matches("[0-9]{1,4}"))throw new IllegalArgumentException();
  if(p[0].length()==4){
   int y=Integer.parseInt(p[0]),m=Integer.parseInt(p[1]);if(y<1900||p[1].length()>2)throw new IllegalArgumentException();
   return p.length==2?YearMonth.of(y,m).toString():p[2].length()<=2?LocalDate.of(y,m,Integer.parseInt(p[2])).toString():badExpiry();
  }
  String year=p[p.length-1];if(year.length()!=4||p[0].length()>2||(p.length==3&&p[1].length()>2))throw new IllegalArgumentException();
  int y=Integer.parseInt(year);if(y<1900)throw new IllegalArgumentException();
  return p.length==2?YearMonth.of(y,Integer.parseInt(p[0])).toString():LocalDate.of(y,Integer.parseInt(p[1]),Integer.parseInt(p[0])).toString();
 }
 static String badExpiry(){throw new IllegalArgumentException();}
 static String displayPackExpiry(String stored){
  if(stored.isEmpty())return "";
  try{return stored.length()==7?YearMonth.parse(stored).format(DateTimeFormatter.ofPattern("MM.yyyy")):LocalDate.parse(stored).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));}
  catch(RuntimeException invalid){return stored;}
 }

 int scanK=-1; String photoToken,scanSource; static final int CAPTURE=38, PICK=39;
 private AlertDialog stockDialog;
 private ProgressDialog packWait;
 private java.util.function.Supplier<Bundle> stockDraft;
 private Bundle restoreStockDraft;
 private boolean scanningPackage,packStateSaved;
 private static final java.util.concurrent.ExecutorService PACK_OCR=java.util.concurrent.Executors.newSingleThreadExecutor();
 @Override protected void onSaveInstanceState(Bundle b){
  packStateSaved=true;b.putBoolean("stockTab",stockTab);b.putInt("scanK",scanK);b.putString("photoToken",photoToken);b.putString("scanSource",scanSource);
  b.putBundle("stockDraft",stockDraft==null?restoreStockDraft:stockDraft.get());super.onSaveInstanceState(b);
 }
 void restorePackState(Bundle b){if(b!=null){scanSource=b.getString("scanSource");restoreStockDraft=b.getBundle("stockDraft");}}
 void resumePackState(){
  packStateSaved=false;
  if(restoreStockDraft!=null){Bundle draft=restoreStockDraft;restoreStockDraft=null;int k=draft.getInt("k",-1);if(k>=0&&k<stocks(this).length())editStock(k,draft.getInt("found",-1),draft.getBoolean("scanned"),draft);}
  if(scanSource!=null&&!scanningPackage&&scanK>=0&&scanK<stocks(this).length())readPackage();
 }
 @Override protected void onDestroy(){
  if(packWait!=null){packWait.dismiss();packWait=null;}
  if(stockDialog!=null)stockDialog.dismiss();
  super.onDestroy();
 }
 void photoOptions(int k){
  new AlertDialog.Builder(this).setTitle("Фото упаковки").setItems(new String[]{"Сфотографировать","Выбрать готовое фото","Ввести без фото"},(d,i)->{
   if(i==2){editStock(k);return;}
   scanK=k;
   try{if(i==1){Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");startActivityForResult(pick,PICK);return;}
    photoToken=UUID.randomUUID().toString();Uri uri=cameraUri(photoToken);Intent in=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
    in.putExtra(MediaStore.EXTRA_OUTPUT,uri);in.setClipData(ClipData.newRawUri("Фото упаковки",uri));in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    startActivityForResult(in,CAPTURE);
   }catch(Exception e){clearPackageScan();editStock(k,-1,true);}
  }).setNegativeButton("Отмена",null).show();
 }
 static Uri cameraUri(String token){return Uri.parse("content://local.doseclock.med.capture/"+token);}
 static File cameraFile(Context c,String token){return new File(c.getCacheDir(),"pack-"+token+".jpg");}
 void clearPackageScan(){
  if(photoToken!=null){try{revokeUriPermission(cameraUri(photoToken),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(RuntimeException ignored){}cameraFile(this,photoToken).delete();}
  photoToken=null;scanK=-1;scanSource=null;
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request!=CAPTURE&&request!=PICK)return;
  int k=scanK;
  if(k<0||k>=stocks(this).length()){clearPackageScan();return;}
  if(result!=RESULT_OK){clearPackageScan();return;}
  Uri src=null;
  if(request==CAPTURE&&photoToken!=null){
   File file=cameraFile(this,photoToken);
   if(file.length()==0&&data!=null&&data.getExtras()!=null){
    Object thumbnail=data.getExtras().get("data");
    if(thumbnail instanceof Bitmap)try(OutputStream out=new FileOutputStream(file)){((Bitmap)thumbnail).compress(Bitmap.CompressFormat.JPEG,95,out);}catch(IOException ignored){}
   }
   if(file.length()>0)src=cameraUri(photoToken);
  }else if(data!=null)src=data.getData();
  if(src==null){clearPackageScan();editStock(k,-1,true);return;}
  scanSource=src.toString();readPackage();
 }
 void readPackage(){
  if(scanningPackage)return;scanningPackage=true;
  final int k=scanK;final Uri src=Uri.parse(scanSource);
  if(packWait!=null)packWait.dismiss();
  packWait=ProgressDialog.show(this,"Фото упаковки","Ищу количество таблеток…",true,false);
  PACK_OCR.execute(()->{
   int guess=-1;
   try{guess=scanImage(src);}catch(Exception|LinkageError ignore){}
   final int value=guess;
   runOnUiThread(()->{
    scanningPackage=false;if(isFinishing()||isDestroyed()||packStateSaved)return;
    if(packWait!=null){packWait.dismiss();packWait=null;}scanningPackage=false;
    clearPackageScan();editStock(k,value,true);
   });
  });
 }
 int scanImage(Uri src)throws Exception{
  Bitmap bitmap;
  if(Build.VERSION.SDK_INT>=28){
   bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),src),(d,info,s)->{
    d.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
    int w=info.getSize().getWidth(),h=info.getSize().getHeight(),longest=Math.max(w,h);
    if(longest>2200)d.setTargetSize(Math.max(1,w*2200/longest),Math.max(1,h*2200/longest));
   });
  }else{
   BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
   try(InputStream in=getContentResolver().openInputStream(src)){BitmapFactory.decodeStream(in,null,opts);}
   opts.inJustDecodeBounds=false;opts.inSampleSize=1;while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2200)opts.inSampleSize*=2;
   try(InputStream in=getContentResolver().openInputStream(src)){bitmap=BitmapFactory.decodeStream(in,null,opts);}
  }
  if(bitmap==null)return -1;
  TessBaseAPI tess=null;
  try{
   File root=new File(getFilesDir(),"ocr-v1"), td=new File(root,"tessdata");if(!td.isDirectory()&&!td.mkdirs())return -1;
   for(String lang:new String[]{"rus","eng"}){
    File dest=new File(td,lang+".traineddata");
    if(dest.length()>100000)continue;
    File temp=new File(td,lang+".tmp");
    try(InputStream in=getAssets().open(lang+".traineddata");OutputStream out=new FileOutputStream(temp)){byte[] buf=new byte[32768];for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);}
    if(!temp.renameTo(dest))throw new IOException("OCR model");
   }
   tess=new TessBaseAPI();if(!tess.init(root.getAbsolutePath(),"rus+eng"))return -1;
   Set<Integer> values=new HashSet<>();
   // Layout modes are complementary: sparse text for a box front, uniform block for a narrow side.
   for(int mode:new int[]{11,6})scanPass(tess,bitmap,mode,values);
   if(values.size()!=0)return values.size()==1?values.iterator().next():-1;
   // EXIF is already honored by ImageDecoder. These passes handle sideways text on the box itself.
   for(int deg:new int[]{90,270,180}){
    Matrix rotation=new Matrix();rotation.setRotate(deg);
    Bitmap rotated=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),rotation,true);
    try{scanPass(tess,rotated,11,values);}finally{if(rotated!=bitmap)rotated.recycle();}
    if(values.size()>1)return -1;
   }
   return values.size()==1?values.iterator().next():-1;
  }finally{if(tess!=null)tess.recycle();bitmap.recycle();}
 }
 static void scanPass(TessBaseAPI tess,Bitmap bm,int mode,Set<Integer> values){
  tess.setPageSegMode(mode);tess.setImage(bm);values.addAll(packCandidates(tess.getUTF8Text()));
 }
 static final String PACK_UNIT="(?:табл?(?:ет(?:ок|ки|ка)?)?\\.?|капс(?:ул(?:ы|а)?)?\\.?|шт\\.?|tablets?|capsules?|pcs\\.?)";
 static final String PACK_COUNT="([1-9][0-9]{0,3})(?![0-9]|[.,][0-9]|\\s*(?:мг|mg|g|г|мкг|mcg|мл|ml|iu|ме)(?![\\p{L}])|\\s*%)";
 static final Pattern[] PACK_RULES={
  Pattern.compile("(?<![\\p{L}\\p{N}.,+\\-])"+PACK_COUNT+"[ \\t\\r\\n]*"+PACK_UNIT+"(?![\\p{L}])"),
  Pattern.compile("(?:№|\\bno\\.?|\\bn[°º]|#)[ \\t]*"+PACK_COUNT),
  Pattern.compile("(?:количество[ \\t]+"+PACK_UNIT+"|в[ \\t]+упаковке)[ \\t]*[:=][ \\t]*"+PACK_COUNT)};
 static Set<Integer> packCandidates(String raw){
  Set<Integer> values=new HashSet<>();
  if(raw==null)return values;
  String s=raw.toLowerCase(Locale.ROOT).replace('\u00a0',' ').replace('\u202f',' ').replaceAll("[ \\t]+"," ");
  // Dosage, calendar/lot values, bare numbers, and decimal doses are not package counts.
  for(Pattern rule:PACK_RULES){Matcher m=rule.matcher(s);while(m.find()){
   String prefix=s.substring(Math.max(0,m.start()-40),m.start());
   if(prefix.matches("(?s).*(?:блистер[а-я]*|blisters?)\\s+(?:по|of)\\s*$")||prefix.matches("(?s).*(?:партия|серия|lot|batch)[ \\t]*[:#]?[ \\t]*$"))continue;
   String suffix=s.substring(m.end(),Math.min(m.end()+6,s.length()));if(suffix.matches("(?s)^[-+/.][0-9].*"))continue;
   values.add(Integer.parseInt(m.group(1)));
  }}
  return values;
 }
 static int packCount(String raw){Set<Integer> values=packCandidates(raw);return values.size()==1?values.iterator().next():-1;}
 public static class Capture extends ContentProvider{
  @Override public boolean onCreate(){return true;}
  File path(Uri u){
   String id=u.getLastPathSegment();
   if(u.getPathSegments().size()!=1||id==null||!id.matches("[0-9a-f-]{36}"))throw new SecurityException("Invalid capture id");
   return cameraFile(getContext(),id);
  }
  @Override public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{return ParcelFileDescriptor.open(path(u),ParcelFileDescriptor.parseMode(mode));}
  @Override public String getType(Uri u){return "image/jpeg";}
  @Override public Cursor query(Uri u,String[] p,String w,String[] a,String sort){
   File f=path(u);String[] cols=p==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:p;MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];
   for(int i=0;i<cols.length;i++)row[i]=OpenableColumns.DISPLAY_NAME.equals(cols[i])?"package.jpg":OpenableColumns.SIZE.equals(cols[i])?f.length():null;
   c.addRow(row);return c;
  }
  @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
  @Override public int update(Uri u,ContentValues v,String w,String[] a){throw new UnsupportedOperationException();}
  @Override public int delete(Uri u,String w,String[] a){throw new UnsupportedOperationException();}
 }


 static final String LIVE_ACTION="local.doseclock.LIVE", LIVE_STOP="local.doseclock.LIVE_STOP", LIVE_CHANNEL="next_dose_live";
 static final int LIVE_ID=99997;
 static final long LIVE_WINDOW=20*60*1000L;
 static long nextUpcoming(Context c,long now){
  JSONArray a=rows(c);ZoneId zone=ZoneId.systemDefault();LocalDate today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();long next=Long.MAX_VALUE;
  for(int i=0;i<a.length();i++){
   JSONObject o=a.optJSONObject(i);if(o==null||!o.optBoolean("on"))continue;
   try{LocalDate first=o.optString("start").isEmpty()?today.minusDays(1):LocalDate.parse(o.optString("start"));LocalDate lower=Instant.ofEpochMilli(now-LIVE_WINDOW).atZone(zone).toLocalDate();if(first.isBefore(lower))first=lower;
    for(int k=0;k<3;k++){LocalDate day=first.plusDays(k);if(!applies(o,day)||prefs(c).getBoolean(mark(o.optInt("id"),day),false))continue;
     long at=day.atTime(LocalTime.parse(o.optString("time"))).atZone(zone).toInstant().toEpochMilli();
     if(liveEligible(at,now))next=Math.min(next,at);
    }
   }catch(Exception invalid){}
  }
  return next;
 }
 static boolean liveEligible(long at,long now){return now < at+LIVE_WINDOW;}
 static void syncLive(Context c){
  if(Build.VERSION.SDK_INT<36)return;
  NotificationManager n=(NotificationManager)c.getSystemService(NOTIFICATION_SERVICE);
  AlarmManager alarms=(AlarmManager)c.getSystemService(ALARM_SERVICE);
  PendingIntent refresh=alarm(c,LIVE_ID,LIVE_ACTION,0);
  alarms.cancel(refresh);
  if(!prefs(c).getBoolean("live_dose",true)||!notifyAllowed(c)||!allowed(c)){n.cancel(LIVE_ID);return;}
  long now=System.currentTimeMillis(), at=nextUpcoming(c,now);
  if(at==Long.MAX_VALUE){n.cancel(LIVE_ID);return;}
  try{
   if(at-now>LIVE_WINDOW){n.cancel(LIVE_ID);alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at-LIVE_WINDOW,refresh);return;}
   NotificationChannel ch=new NotificationChannel(LIVE_CHANNEL,"Ближайший приём на экране блокировки",NotificationManager.IMPORTANCE_LOW);
   ch.setDescription("Тихая карточка перед приёмом; только время, без названий и дозировок");ch.setSound(null,null);ch.enableVibration(false);ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);n.createNotificationChannel(ch);
   String time=Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(CLOCK);
   Notification.Builder b=new Notification.Builder(c,LIVE_CHANNEL).setSmallIcon(R.drawable.pill_face_notice)
    .setContentTitle(time).setContentIntent(opening(c)).setOnlyAlertOnce(true).setOngoing(true).setShowWhen(true).setWhen(at)
    .setTimeoutAfter(at+LIVE_WINDOW-now).setVisibility(Notification.VISIBILITY_PUBLIC).setShortCriticalText(time)
    .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,"Отключить карточку",alarm(c,LIVE_ID,LIVE_STOP,0)).build());
   if(n.canPostPromotedNotifications()){Bundle x=new Bundle();x.putBoolean("android.requestPromotedOngoing",true);b.addExtras(x);}
   n.notify(LIVE_ID,b.build());
   alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at+LIVE_WINDOW,refresh);
  }catch(SecurityException ignored){}
 }
 void liveControls(){
  if(Build.VERSION.SDK_INT<36)return;
  Switch toggle=new Switch(this);toggle.setText("Время приёма в Now Bar");toggle.setTextColor(FG);toggle.setChecked(prefs(this).getBoolean("live_dose",true));
  toggle.setOnCheckedChangeListener((w,on)->{prefs(this).edit().putBoolean("live_dose",on).apply();syncLive(this);draw();});add(page,toggle,5);
  add(page,t("За 20 минут до и до 20 минут после приёма · только значок и время. Обычные напоминания отдельно.",13,SUB,false),7);
  NotificationManager n=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
  if(toggle.isChecked()&&!n.canPostPromotedNotifications())add(page,btn("Разрешить живые уведомления",false,()->{
   try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
   catch(ActivityNotFoundException missing){startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
  }),10);
 }

 static void channel(Context c){NotificationManager n=(NotificationManager)c.getSystemService(NOTIFICATION_SERVICE);NotificationChannel ch=new NotificationChannel(CHANNEL,"Время приёма",NotificationManager.IMPORTANCE_HIGH);ch.setDescription("Звук и вибрация для расписания приёма");ch.enableVibration(true);ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);n.createNotificationChannel(ch);}
 static void post(Context c,int id,String title,String body){
  channel(c);Notification publicNotice=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.pill_face_notice).setContentTitle("Happy Pills").setContentText("Открой напоминание").build();
  Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.pill_face_notice).setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body)).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicNotice).setContentIntent(opening(c)).setAutoCancel(true).build();
  ((NotificationManager)c.getSystemService(NOTIFICATION_SERVICE)).notify(id,n);
 }
 public static class Alerts extends BroadcastReceiver{
  public void onReceive(Context c,Intent i){String action=i.getAction();
   if(LIVE_STOP.equals(action)){prefs(c).edit().putBoolean("live_dose",false).apply();syncLive(c);return;}
   if(LIVE_ACTION.equals(action)){syncLive(c);return;}
   if(STOCK.equals(action)){postStock(c,i.getIntExtra("id",-1));return;}
   if(TEST.equals(action)){post(c,99999,"Проверка уведомлений","Всё сработало. Это не напоминание о приёме.");return;}
   if(!ALARM.equals(action)){sync(c);syncLive(c);return;}
   JSONObject o=find(c,i.getIntExtra("id",-1)); if(o==null||!o.optBoolean("on"))return;
   long stamp=i.getLongExtra("stamp",0);LocalDate date=Instant.ofEpochMilli(stamp).atZone(ZoneId.systemDefault()).toLocalDate();int id=o.optInt("id");
   if(date.equals(LocalDate.now())&&applies(o,date)&&!prefs(c).getBoolean(mark(id,date),false)&&System.currentTimeMillis()-stamp<3600000L)
    post(c,id,o.optString("time")+"  ·  "+o.optString("name"),o.optString("dose")+" — "+o.optString("note"));
   schedule(c,o);syncLive(c);
  }
 }

 public void onCreate(Bundle b){super.onCreate(b);applyPalette();if(b!=null){stockTab=b.getBoolean("stockTab");scanK=b.getInt("scanK",-1);photoToken=b.getString("photoToken");}restorePackState(b);getWindow().getDecorView().setSystemUiVisibility(night()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);channel(this);rows(this);}
 public void onResume(){super.onResume();sync(this);syncLive(this);draw();resumePackState();}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);sync(this);syncLive(this);draw();}
 int dp(float x){return (int)(getResources().getDisplayMetrics().density*x+.5f);}
 GradientDrawable box(int color,int r){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r));return b;}
 TextView t(String val,float size,int color,boolean bold){TextView v=new TextView(this);v.setText(val);v.setTextSize(size);v.setTextColor(color);v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return v;}
 void add(LinearLayout parent,View child,int margin){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(margin);parent.addView(child,lp);}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView btn(String text,boolean primary,Runnable action){TextView b=t(text,14,primary?ONACCENT:FG,true);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));b.setPadding(dp(13),0,dp(13),0);b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary&& !night()?0x44ffffff:RIPPLE),box(primary?MINT:SOFT,15),box(0xffffffff,15)));b.setOnClickListener(v->{v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);action.run();});b.setFocusable(true);touchMotion(b);return b;}
 void share(LinearLayout l,View v,int j){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginStart(dp(j));l.addView(v,p);}


 FrameLayout dayStage;LinearLayout dayPanel, previewPanel;int previewStep, moveToken;boolean sliding;
 void removePreview(){
  if(dayStage!=null&&previewPanel!=null)dayStage.removeView(previewPanel);
  previewPanel=null;previewStep=0;
 }
 void addPreview(int step){
  if(dayStage==null||step==0)return;
  if(previewPanel!=null&&step==previewStep)return;removePreview();previewStep=step;
  LocalDate d=selected.plusDays(step);LinearLayout p=col();previewPanel=p;p.setBackgroundColor(BG);
  p.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  dayStage.addView(p,new FrameLayout.LayoutParams(-1,Math.max(1,dayPanel.getHeight())));
  p.setTranslationX(step*dayStage.getWidth());renderDay(daily(d),(ScrollView)page.getParent(),p,d);
  if(p.getChildCount()==0)add(p,t("На этот день записей нет.",17,SUB,false),16);
 }
 ArrayList<JSONObject> daily(LocalDate day){
  JSONArray all=rows(this);ArrayList<JSONObject> out=new ArrayList<>();
  for(int i=0;i<all.length();i++){JSONObject o=all.optJSONObject(i);if(o!=null&&o.optBoolean("on")&&applies(o,day))out.add(o);}
  out.sort(Comparator.comparing(o->o.optString("time")));return out;
 }
 void turnDay(int step,boolean animate){finishTurn(step,animate);}
 void moveCards(float dx){
  if(dayPanel==null||dayStage==null||!android.animation.ValueAnimator.areAnimatorsEnabled())return;
  int w=dayStage.getWidth();if(w<=0)return;dx=Math.max(-w,Math.min(w,dx));
  int step=dx<0?1:dx>0?-1:0; if(step!=0)addPreview(step);
  dayPanel.setTranslationX(dx);if(previewPanel!=null)previewPanel.setTranslationX(previewStep*w+dx);
 }
 void finishTurn(int step,boolean animate){
  if(sliding)return;
  if(!animate||dayPanel==null||dayStage==null||dayStage.getWidth()<1||!android.animation.ValueAnimator.areAnimatorsEnabled()){
   if(step!=0){selected=selected.plusDays(step);draw();}return;
  }
  int token=++moveToken,w=dayStage.getWidth();LinearLayout old=dayPanel;
  if(step!=0)addPreview(step);LinearLayout incoming=previewPanel;
  sliding=true;float end=step==0?0:-w*step;
  if(incoming!=null)incoming.animate().translationX(step==0?previewStep*w:0).setDuration(step==0?145:205).setInterpolator(new android.view.animation.DecelerateInterpolator()).start();
  old.animate().translationX(end).setDuration(step==0?145:205).setInterpolator(new android.view.animation.DecelerateInterpolator()).withEndAction(()->{
   if(token!=moveToken)return;sliding=false;removePreview();
   if(step!=0){selected=selected.plusDays(step);draw();}
  }).start();
 }

 TextView dayArrow(boolean forward){
  TextView v=t(forward?"›":"‹",27,MINT,true);
  v.setContentDescription(forward?"Следующий день":"Предыдущий день");
  v.setGravity(Gravity.CENTER);v.setMinWidth(dp(46));v.setMinHeight(dp(48));v.setIncludeFontPadding(false);v.setFocusable(true);
  v.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(NAV,EDGE,10),box(Color.WHITE,10)));
  v.setOnClickListener(w->{w.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);turnDay(forward?1:-1,true);});
  touchMotion(v);return v;
 }
 class DayScroll extends ScrollView {
  float startX,startY;boolean canSwipe,horizontal;int touch;
  DayScroll(){super(Main.this);touch=ViewConfiguration.get(Main.this).getScaledTouchSlop();}
  @Override public boolean dispatchTouchEvent(MotionEvent e){
   int a=e.getActionMasked();if(sliding)return true;
   if(a==MotionEvent.ACTION_DOWN){
    startX=e.getX();startY=e.getY();horizontal=false;canSwipe=!all&&!stockTab&&startX>dp(28)&&startX<getWidth()-dp(28);
   }
   if(e.getPointerCount()>1||a==MotionEvent.ACTION_CANCEL){canSwipe=false;if(horizontal){horizontal=false;finishTurn(0,true);return true;}}
   float dx=e.getX()-startX,dy=e.getY()-startY;
   if(canSwipe&&!horizontal&&a==MotionEvent.ACTION_MOVE){
    if(Math.abs(dy)>touch&&Math.abs(dy)>Math.abs(dx))canSwipe=false;
    else if(Math.abs(dx)>Math.max(dp(22),touch)&&Math.abs(dx)>1.65f*Math.abs(dy)){
     MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();horizontal=true;
    }
   }
   if(horizontal){
    if(a==MotionEvent.ACTION_MOVE)moveCards(dx);
    if(a==MotionEvent.ACTION_UP){horizontal=false;canSwipe=false;int step=Math.abs(dx)>=dp(60)&&Math.abs(dx)>1.35f*Math.abs(dy)?(dx<0?1:-1):0;post(()->finishTurn(step,true));}
    return true;
   }
   return super.dispatchTouchEvent(e);
  }
 }

 View redacted(int width){
  FrameLayout slot=new FrameLayout(this);slot.setMinimumHeight(dp(19));
  View strip=new View(this);strip.setBackground(box(night()?0xffa4a0b7:0xff39384a,4));
  FrameLayout.LayoutParams p=new FrameLayout.LayoutParams(dp(width),dp(9),Gravity.START|Gravity.CENTER_VERTICAL);slot.addView(strip,p);
  slot.setContentDescription("Скрыто");return slot;
 }
 View privacyEye(){
  if(lid<0)lid=hideNames()?1f:0f;
  View eye=new View(this){
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   final Path path=new Path();
   @Override public CharSequence getAccessibilityClassName(){return "android.widget.Button";}
   @Override protected void onDraw(Canvas c){
    super.onDraw(c);c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(dp(24)/24f,dp(24)/24f);
    float h=1f-lid;
    p.setColor(MINT);p.setAlpha(255);p.setStrokeWidth(1.7f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    path.reset();path.moveTo(-10,0);path.cubicTo(-4,-9*h,4,-9*h,10,0);path.cubicTo(4,4+4*h,-4,4+4*h,-10,0);c.drawPath(path,p);
    if(lid>.05f){p.setAlpha(Math.round(230*lid));c.drawLine(-5,3,-6,5,p);c.drawLine(0,3.8f,0,6,p);c.drawLine(5,3,6,5,p);}
    p.setAlpha(Math.round(255*h));p.setStyle(Paint.Style.FILL);c.drawCircle(0,0,2.4f*h,p);c.restore();
   }
  };
  eye.setTag("privacy-eye");eye.setFocusable(true);eye.setContentDescription(hideNames()?"Показать названия лекарств":"Скрыть названия лекарств");
  eye.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),box(SOFT,13),box(Color.WHITE,13)));
  eye.setOnClickListener(v->{
   v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
   boolean hide=!hideNames();
   int scrollY=page.getParent() instanceof ScrollView?((ScrollView)page.getParent()).getScrollY():0;
   if(eyeAnimation!=null)eyeAnimation.cancel();
   prefs(this).edit().putBoolean("privacy_eye",hide).apply();
   final float target=hide?1f:0f;
   if(!android.animation.ValueAnimator.areAnimatorsEnabled())lid=target;
   draw();
   final View newEye=page.findViewWithTag("privacy-eye");
   if(page.getParent() instanceof ScrollView){ScrollView sc=(ScrollView)page.getParent();sc.post(()->sc.scrollTo(0,scrollY));}
   if(newEye!=null&&android.animation.ValueAnimator.areAnimatorsEnabled()){
    eyeAnimation=android.animation.ValueAnimator.ofFloat(lid,target);eyeAnimation.setDuration(190);
    eyeAnimation.setInterpolator(new android.view.animation.AccelerateDecelerateInterpolator());
    eyeAnimation.addUpdateListener(a->{lid=(Float)a.getAnimatedValue();newEye.invalidate();});eyeAnimation.start();
   }
  });return eye;
 }
 void draw(){
  moveToken++;sliding=false;dayStage=null;dayPanel=null;previewPanel=null;previewStep=0;
  int inset=getResources().getIdentifier("status_bar_height","dimen","android");int top=inset>0?getResources().getDimensionPixelSize(inset):dp(24);
  ScrollView s=new DayScroll();s.setBackgroundColor(BG);s.setFillViewport(true);page=col();page.setPadding(dp(22),top+dp(14),dp(22),dp(68));s.addView(page);setContentView(s);
  if(stockTab)add(page,t("Happy Pills",34,FG,true),2);
  else{LinearLayout mast=row();TextView brand=t("Happy Pills",34,FG,true);mast.addView(brand,new LinearLayout.LayoutParams(0,-2,1));mast.addView(privacyEye(),new LinearLayout.LayoutParams(dp(48),dp(48)));add(page,mast,2);}
  add(page,t("Расписание лекарств",15,SUB,false),15);
  LinearLayout nav=row();nav.setPadding(dp(4),dp(3),dp(4),dp(3));nav.setBackground(framed(NAV,EDGE,14));share(nav,tab("Расписание",!all&&!stockTab,()->{stockTab=false;all=false;draw();}),0);share(nav,tab("Все записи",all&&!stockTab,()->{stockTab=false;all=true;draw();}),2);share(nav,tab("Запас",stockTab,()->{stockTab=true;draw();}),2);add(page,nav,16);
  if(!notifyAllowed(this)||!allowed(this)){LinearLayout p=col();p.setPadding(dp(14),dp(14),dp(14),dp(14));p.setBackground(box(SUR,20));add(p,t("Напоминания ещё не готовы",17,WARN,true),4);add(p,t("Разреши уведомления и точные напоминания. Пока доступы выключены, расписание не звенит.",14,SUB,false),8);
   if(!notifyAllowed(this))add(p,btn("Разрешить уведомления",true,()->{if(Build.VERSION.SDK_INT>=33&&!prefs(this).getBoolean("asked",false)){prefs(this).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);}else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}),8);
   if(!allowed(this))add(p,btn("Разрешить точное время",true,()->startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())))),0);add(page,p,16);}
  if(stockTab){drawStock();return;}
  if(all){liveControls();add(page,btn("Проверить уведомление",false,()->{
   if(!notifyAllowed(this)){Toast.makeText(this,"Сначала разреши уведомления",Toast.LENGTH_LONG).show();return;}
   if(!allowed(this)){post(this,99999,"Проверка уведомлений","Это не напоминание о приёме. Точное время пока не разрешено.");return;}
   long stamp=System.currentTimeMillis()+8000;
   ((AlarmManager)getSystemService(ALARM_SERVICE)).setAlarmClock(new AlarmManager.AlarmClockInfo(stamp,opening(this)),alarm(this,99999,TEST,stamp));Toast.makeText(this,"Тестовое уведомление через 8 секунд",Toast.LENGTH_SHORT).show();
  }),10);}

  if(!all){LinearLayout date=row();date.addView(dayArrow(false));TextView dd=t((selected.equals(LocalDate.now())?"Сегодня":selected.equals(LocalDate.now().plusDays(1))?"Завтра":selected.equals(LocalDate.now().minusDays(1))?"Вчера":selected.format(DateTimeFormatter.ofPattern("d MMM",new Locale("ru")))),20,FG,true);dd.setGravity(Gravity.CENTER);share(date,dd,0);date.addView(dayArrow(true));add(page,date,14);}
  if(all)add(page,t("Записи и черновики",21,FG,true),10);
  JSONArray a=rows(this);ArrayList<JSONObject> view=new ArrayList<>();int drafts=0;
  for(int j=0;j<a.length();j++){JSONObject o=a.optJSONObject(j);if(o==null)continue;if(!o.optBoolean("on"))drafts++;if(all||o.optBoolean("on")&&applies(o,selected))view.add(o);}
  if(!all)view.sort(Comparator.comparing(o->o.optString("time")));
  if(all){for(JSONObject o:view)card(o,page,false,selected);}else{dayStage=new FrameLayout(this);dayStage.setClipChildren(true);dayPanel=col();dayPanel.setBackgroundColor(BG);dayStage.addView(dayPanel,new FrameLayout.LayoutParams(-1,-2));add(page,dayStage,0);renderDay(view,s,dayPanel,selected);}
  if(view.isEmpty())add(page,t("На этот день записей нет.",17,SUB,false),16);
  if(!all&&drafts>0)add(page,btn("Проверить черновики · "+drafts,false,()->{all=true;draw();}),12);
  add(page,btn("＋ Добавить приём",true,()->edit(null)),12);
  add(page,t("Рисунки условные. Сверяй препарат и дозу с упаковкой и назначением.",13,SUB,false),0);
 }

 static final String[] PERIOD_LABELS={"Утро","Обед","Ужин","Перед сном"};
 static final String[] PERIOD_TIMES={"до 12:00","12:00–16:59","17:00–21:59","с 22:00"};

 static int periodOf(String time){
  try{int h=LocalTime.parse(time).getHour();return h<12?0:h<17?1:h<22?2:3;}
  catch(Exception ignored){return 0;}
 }
 GradientDrawable framed(int color,int edge,int radius){GradientDrawable b=box(color,radius);b.setStroke(dp(1),edge);return b;}
 TextView tab(String title,boolean selected,Runnable click){
  TextView v=t(title,13,selected?MINT:SUB,selected);v.setGravity(Gravity.CENTER);
  v.setMinHeight(dp(48));v.setPadding(dp(4),0,dp(4),0);v.setSelected(selected);v.setFocusable(true);
  GradientDrawable fill=selected?framed(HIGHLIGHT,EDGE,11):box(Color.TRANSPARENT,11);
  v.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),fill,box(Color.WHITE,11)));
  v.setOnClickListener(vv->{vv.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);click.run();});touchMotion(v);return v;
 }
 void renderDay(ArrayList<JSONObject> schedule,ScrollView sc,LinearLayout host,LocalDate date){
  String upcoming=""; ArrayList<String> names=new ArrayList<>();
  if(date.equals(LocalDate.now())){
   LocalTime now=LocalTime.now().withSecond(0).withNano(0);
   for(JSONObject o:schedule){
    if(prefs(this).getBoolean(mark(o.optInt("id"),date),false))continue;
    String when=o.optString("time");try{if(LocalTime.parse(when).isBefore(now))continue;}catch(Exception invalid){continue;}
    if(upcoming.isEmpty())upcoming=when;if(!when.equals(upcoming))break;names.add(o.optString("name"));
   }
  }
  final View[] nextLabel={null};
  if(!upcoming.isEmpty()){
   LinearLayout next=col();next.setPadding(dp(15),dp(11),dp(13),dp(11));next.setBackground(framed(HIGHLIGHT,EDGE,17));
   add(next,t("Ближайший приём  ·  "+upcoming,15,MINT,true),2);
   if(hideNames())add(next,redacted(103),0);else add(next,t(android.text.TextUtils.join(" + ",names),14,FG,false),0);
   next.setContentDescription("Ближайший приём "+upcoming+". Перейти к лекарствам.");
   next.setFocusable(true);next.setOnClickListener(v->{if(nextLabel[0]!=null){Rect r=new Rect();nextLabel[0].getDrawingRect(r);page.offsetDescendantRectToMyCoords(nextLabel[0],r);sc.smoothScrollTo(0,r.top-dp(10));}});add(host,next,15);
  }
  int shown=-1;String clock="";LinearLayout group=null;boolean hasCard=false;
  for(JSONObject o:schedule){
   String when=o.optString("time");int section=periodOf(when);
   if(section!=shown){
    shown=section;clock="";hasCard=false;
    group=col();group.setPadding(dp(12),dp(8),dp(12),dp(5));group.setBackground(framed(periodFills[section],EDGE,20));add(host,group,9);
    LinearLayout band=row();band.setPadding(dp(5),dp(1),dp(5),dp(3));
    TextView title=t(PERIOD_LABELS[section],18,FG,true);title.setAccessibilityHeading(true);share(band,title,0);
    band.addView(t(PERIOD_TIMES[section],12,SUB,false));add(group,band,3);
   }
   if(hasCard){View rule=new View(this);rule.setBackgroundColor(EDGE);LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));line.setMargins(dp(5),dp(2),dp(5),dp(2));group.addView(rule,line);}
   if(!when.equals(clock)){
    clock=when;boolean isNext=when.equals(upcoming);
    TextView label=t(isNext?when+"  ·  ближайший":when,13,isNext?MINT:SUB,true);label.setPadding(dp(5),dp(3),0,dp(1));label.setAccessibilityHeading(true);
    add(group,label,2);if(isNext)nextLabel[0]=label;
   }
   card(o,group,true,date);hasCard=true;
  }
 }

 void card(JSONObject o,LinearLayout host,boolean grouped,LocalDate date){int id=o.optInt("id");boolean active=o.optBoolean("on"),done=!all&&prefs(this).getBoolean(mark(id,date),false);
  LinearLayout card=col();card.setPadding(dp(grouped?5:15),dp(grouped?2:13),dp(grouped?5:15),dp(grouped?2:12));if(!grouped)card.setBackground(framed(SUR,EDGE,17));LinearLayout r=row();Pill pill=new Pill(hideNames()?0:o.optInt("shape"));r.addView(pill,new LinearLayout.LayoutParams(dp(grouped?42:54),dp(grouped?42:54)));LinearLayout copy=col();LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginStart(dp(grouped?9:12));r.addView(copy,p);

  if(!grouped||done||!active)add(copy,t(active?(grouped?"Принято":o.optString("time")+(done?"  ·  Принято":"")):"ЧЕРНОВИК · БЕЗ УВЕДОМЛЕНИЙ",12,active?MINT:WARN,true),3);
  if(hideNames()){add(copy,redacted(122),3);if(!o.optString("dose").isEmpty())add(copy,redacted(73),0);}
  else{add(copy,t(o.optString("name"),19,FG,true),3);if(!o.optString("dose").isEmpty())add(copy,t(o.optString("dose"),14,SUB,false),0);}
  add(card,r,grouped?4:8);
  if(!hideNames()){String note=o.optString("note");if(!grouped||!note.isEmpty())add(card,t(note,14,SUB,false),grouped?5:10);}
  LinearLayout actions=row();
  if(!all&&!date.isAfter(LocalDate.now()))share(actions,btn(done?"Отменить отметку":"Принял",!done,()->{prefs(this).edit().putBoolean(mark(id,date),!done).apply();if(!done)((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(id);schedule(this,o);syncLive(this);int y=page.getParent() instanceof ScrollView?((ScrollView)page.getParent()).getScrollY():0;draw();if(page.getParent() instanceof ScrollView){ScrollView sv=(ScrollView)page.getParent();sv.post(()->sv.scrollTo(0,y));}}),0);
  share(actions,btn("Изменить",false,()->edit(o)),!all&&!date.isAfter(LocalDate.now())?8:0);add(card,actions,0);
  if(!grouped&&courseSlot(o)){
   String last=o.optString("end");String label="Конец курса";
   try{if(!last.isEmpty())label+=" · "+LocalDate.parse(last).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));}catch(RuntimeException ignored){}
   TextView course=tab(label,false,()->pickCourseEnd(o));course.setContentDescription(label+". Изменить дату вручную");
   add(card,course,0);
  }
  add(host,card,grouped?3:10);
 }
 class Pill extends View {int shape;Paint p=new Paint(3);Pill(int sh){super(Main.this);shape=sh;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
  protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();p.setColor(SOFT);c.drawRoundRect(0,0,w,h,dp(14),dp(14),p);
   c.save();c.rotate(-24,w/2,h/2);float l=w*.22f,r=w*.78f,top=h*.32f,bot=h*.68f;
   if(shape==0){p.setColor(MINT);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(h*.39f);c.drawText("?",w/2,h*.64f,p);}
   else{int color=shape==4?0xffefa18d:shape==8?0xffefb8c5:shape==3?0xfff0e2b9:0xffbed9d0;p.setShader(new LinearGradient(0,top,0,bot,new int[]{0xfff7f4e7,color,0xff7c837b},null,Shader.TileMode.CLAMP));

    if(shape==1||shape==5||shape==6)c.drawCircle(w/2,h/2,w*(shape==5?.16f:.24f),p);
    else if(shape==7){Path path=new Path();path.moveTo(w*.14f,h*.50f);path.cubicTo(w*.31f,h*.25f,w*.69f,h*.25f,w*.86f,h*.50f);path.cubicTo(w*.69f,h*.75f,w*.31f,h*.75f,w*.14f,h*.50f);path.close();c.drawPath(path,p);}
    else if(shape==3){c.drawRoundRect(w*.26f,h*.37f,w*.74f,h*.63f,h*.13f,h*.13f,p);p.setShader(null);p.setColor(0xffc7ad82);p.setStrokeWidth(dp(1));c.drawLine(w/2,h*.375f,w/2,h*.625f,p);}
    else c.drawRoundRect(l,top,r,bot,h*.17f,h*.17f,p);p.setShader(null);
    if(shape==4||shape==6){p.setColor(shape==6?0xff768880:0xffa66154);p.setStrokeWidth(dp(1));c.drawLine(w/2,top+dp(3),w/2,bot-dp(3),p);}}
   c.restore();}
 }
 static boolean courseSlot(JSONObject o){
  if(o==null||!o.optBoolean("on"))return false;
  String start=o.optString("start"), end=o.optString("end");
  return start.isEmpty()||!start.equals(end)||o.optBoolean("course_edit");
 }
 static boolean sameCourse(JSONObject a,JSONObject b){
  return courseSlot(a)&&courseSlot(b)&&a.optString("name").trim().equalsIgnoreCase(b.optString("name").trim())
      &&a.optString("dose").trim().equals(b.optString("dose").trim())&&a.optString("end").equals(b.optString("end"));
 }
 void changeCourseEnd(JSONObject seed,String end){
  JSONArray current=rows(this), inventory=stocks(this);
  // Match the exact recurring course and its previous date, never isolated doses or unrelated courses.
  JSONObject live=find(this,seed.optInt("id"));if(!sameCourse(live,seed)){draw();return;}
  ArrayList<JSONObject> group=new ArrayList<>();boolean otherCourse=false;
  try{
   LocalDate last=end.isEmpty()?null:LocalDate.parse(end);
   for(int i=0;i<current.length();i++){
    JSONObject slot=current.optJSONObject(i);
    if(sameCourse(slot,live)){
     String st=slot.optString("start");
     if(last!=null&&!st.isEmpty()&&last.isBefore(LocalDate.parse(st))){
      Toast.makeText(this,"Последний день не может быть раньше начала приёма",Toast.LENGTH_LONG).show();return;
     }
     group.add(slot);
    }else if(courseSlot(slot)&&slot.optString("name").trim().equalsIgnoreCase(live.optString("name").trim())) otherCourse=true;
   }
   for(JSONObject slot:group)slot.put("end",end).put("course_edit",true);
   SharedPreferences.Editor change=prefs(this).edit().putString("rows",current.toString());
   // Inventory shares a single course boundary only when the drug has no other recurring course.
   if(!otherCourse){
    for(int k=0;k<inventory.length();k++){
     JSONObject stock=inventory.optJSONObject(k);
     if(stock!=null&&stockName(stock).equalsIgnoreCase(live.optString("name").trim())){
      stock.put("end",end);change.putString("stock_public_v1",inventory.toString());break;
     }
    }
   }
   if(!change.commit()){Toast.makeText(this,"Не удалось сохранить дату",Toast.LENGTH_LONG).show();return;}
   for(JSONObject slot:group)schedule(this,slot);
   syncStock(this);syncLive(this);draw();
  }catch(RuntimeException|JSONException invalid){Toast.makeText(this,"Не удалось изменить дату курса",Toast.LENGTH_LONG).show();}
 }
 void pickCourseEnd(JSONObject o){
  String old=o.optString("end"); LocalDate initial=LocalDate.now();
  try{if(!old.isEmpty())initial=LocalDate.parse(old);}catch(RuntimeException ignored){}
  DatePickerDialog picker=new DatePickerDialog(this,(view,y,m,d)->changeCourseEnd(o,LocalDate.of(y,m+1,d).toString()),
   initial.getYear(),initial.getMonthValue()-1,initial.getDayOfMonth());
  picker.setTitle("Последний день приёма (включительно)");
  if(!old.isEmpty())picker.setButton(DialogInterface.BUTTON_NEUTRAL,"Без даты окончания",(dialog,which)->
   new AlertDialog.Builder(this).setTitle("Убрать дату окончания?")
    .setMessage("Приёмы этого курса продолжат повторяться, пока ты не укажешь новую дату.")
    .setNegativeButton("Отмена",null).setPositiveButton("Убрать дату",(d,w)->changeCourseEnd(o,"")).show());
  picker.show();
 }
 EditText field(LinearLayout l,String label,String current){add(l,t(label,13,SUB,true),2);EditText e=new EditText(this);e.setSingleLine(true);e.setText(current);e.setTextColor(FG);add(l,e,8);return e;}
 void edit(JSONObject prev){
  JSONObject o=prev==null?item((int)(System.currentTimeMillis()%1000000000)+100000,"","","","","",false,0,""):prev;
  LinearLayout outer=col();outer.setPadding(dp(18),0,dp(18),0);ScrollView sc=new ScrollView(this);sc.addView(outer);
  EditText name=field(outer,"Название",o.optString("name")),dose=field(outer,"Количество / дозировка (например, 1 таб. · 10 мг)",o.optString("dose")),time=field(outer,"Время · ЧЧ:ММ",o.optString("time")),start=field(outer,"С даты · ГГГГ-ММ-ДД (необязательно)",o.optString("start")),end=field(outer,"По дату включительно · ГГГГ-ММ-ДД",o.optString("end")),note=field(outer,"Заметка",o.optString("note"));
  Spinner shape=new Spinner(this);shape.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,SHAPES));shape.setSelection(Math.max(0,Math.min(o.optInt("shape"),SHAPES.length-1)));add(outer,shape,8);
  Switch on=new Switch(this);on.setText("Включить подтверждённое напоминание");on.setChecked(o.optBoolean("on"));add(outer,on,8);
  AlertDialog d=new AlertDialog.Builder(this).setTitle(prev==null?"Новый приём":"Изменить приём").setView(sc).setNegativeButton("Отмена",null).setPositiveButton("Сохранить",null).create();d.show();
  d.getButton(-1).setOnClickListener(v->{String n=name.getText().toString().trim(), amt=dose.getText().toString().trim(),ti=time.getText().toString().trim(),st=start.getText().toString().trim(),en=end.getText().toString().trim();
   if(n.isEmpty()){name.setError("Введи название");return;}if(on.isChecked()&&amt.isEmpty()){dose.setError("Сверь количество или дозу и введи её");return;}
   try{if(on.isChecked()||!ti.isEmpty())ti=LocalTime.parse(ti).format(CLOCK);}catch(Exception invalid){time.setError("Введи время, например 07:00");return;}
   try{if(!st.isEmpty())LocalDate.parse(st);if(!en.isEmpty())LocalDate.parse(en);if(!st.isEmpty()&&!en.isEmpty()&&LocalDate.parse(st).isAfter(LocalDate.parse(en)))throw new Exception();}catch(Exception invalid){end.setError("Проверь формат и порядок дат");return;}
   JSONObject q=item(o.optInt("id"),n,amt,ti,st,en,on.isChecked(),shape.getSelectedItemPosition(),note.getText().toString().trim());
   if(o.optBoolean("course_edit"))try{q.put("course_edit",true);}catch(JSONException impossible){throw new IllegalStateException(impossible);}
   JSONArray old=rows(this), newer=new JSONArray();boolean placed=false;for(int j=0;j<old.length();j++){JSONObject a=old.optJSONObject(j);if(a==null)continue;if(a.optInt("id")==q.optInt("id")){newer.put(q);placed=true;}else newer.put(a);}if(!placed)newer.put(q);
   prefs(this).edit().putString("rows",newer.toString()).commit();schedule(this,q);syncStock(this);syncLive(this);d.dismiss();draw();
  });
 }
}
