package local.doseclock.med;
import android.app.*;
import local.doseclock.med.next.R;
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
  // Warm paper, quiet violet ink, and amber only for attention. Same semantic roles in both themes.
  boolean n=night();BG=n?0xff19181f:0xfff8f6f1;SUR=n?0xff25232d:0xfffffefd;FG=n?0xfff5f0f9:0xff252334;SUB=n?0xffc1b9cc:0xff595568;
  MINT=n?0xffd5c6fc:0xff52427b;WARN=n?0xffffce95:0xff80501e;EDGE=n?0xff423d4d:0xffe1dbd5;SOFT=n?0xff302d3b:0xffefece8;
  NAV=n?0xff25232d:0xfffffefd;HIGHLIGHT=n?0xff363045:0xffeee8fa;ONACCENT=n?0xff291e40:Color.WHITE;RIPPLE=n?0x40d5c6fc:0x3052427b;
  periodFills=n?new int[]{0xff302c35,0xff2a303e,0xff302b3e,0xff2d2b37}:new int[]{0xfff4eee5,0xffeaf0f3,0xfff0ebf4,0xffeeebf1};
 }
 void touchMotion(View v){MotionFeedback.bind(v,MotionFeedback.BUTTON);}
 void rowMotion(View v){MotionFeedback.bind(v,MotionFeedback.ROW);}
 void iconMotion(View v){MotionFeedback.bind(v,MotionFeedback.ICON);}
 // A checkmark and confirmation haptic are emitted only after the existing commit succeeds.
 void animateIntakeReceipt(TextView button,int receipt,Runnable finish){
  button.setClickable(false);
  button.animate().cancel();
  String status=label(receipt);
  button.setText("\u2713 "+status);
  button.setContentDescription(status);
  button.announceForAccessibility(status);
  boolean undo=receipt==R.string.intake_undone_short;
  int fill=undo?HIGHLIGHT:(night()?0xffb5e7cc:0xff236746);
  int ink=undo?MINT:(night()?0xff173727:Color.WHITE);
  button.setTextColor(ink);button.setBackground(framed(fill,fill,12));
  MotionFeedback.committed(button);
  if(!motion()||!button.isAttachedToWindow()){
   button.setScaleX(1f);button.setScaleY(1f);finish.run();return;
  }
  // The committed operation is independent of animation callbacks and view attachment.
  new Handler(Looper.getMainLooper()).postDelayed(finish,MotionFeedback.RECEIPT_MS+35);
 }
 static final String CHANNEL="dose_reminders", TEST="local.doseclock.TEST", ALARM="local.doseclock.ALARM";
 static final int[] SHAPES={R.string.hp_not_specified_0,R.string.hp_round_1,R.string.hp_oval_2,R.string.recap_shape_capsule,R.string.recap_shape_oval_score,R.string.hp_small_round_5,R.string.hp_scored_round_6,R.string.recap_shape_large_oval,R.string.recap_shape_long};
 static final DateTimeFormatter CLOCK=DateTimeFormatter.ofPattern("HH:mm");
 LinearLayout page; boolean all=false,stockTab=false;
 private int detailStock=-1,listY=0,resumeY=0;
 private boolean recapOpen=false;private int recapYear=LocalDate.now().getYear();
 private String resumeKey="",displayedKey="";
 private final LinkedHashMap<String,Integer> viewportPositions=new LinkedHashMap<>();
 private void saveViewport(){
  if(page==null||displayedKey.isEmpty())return;
  viewportPositions.remove(displayedKey);viewportPositions.put(displayedKey,scrollY());
  while(viewportPositions.size()>64)viewportPositions.remove(viewportPositions.keySet().iterator().next());
 }
 private void restoreViewportState(Bundle b){
  if(b==null)return;Bundle positions=b.getBundle("viewportPositions");
  if(positions!=null)for(String key:positions.keySet())viewportPositions.put(key,Math.max(0,positions.getInt(key)));
 }
 private void saveViewportState(Bundle b){
  saveViewport();Bundle positions=new Bundle();
  for(Map.Entry<String,Integer> entry:viewportPositions.entrySet())positions.putInt(entry.getKey(),entry.getValue());
  b.putBundle("viewportPositions",positions);
 }
 private int scrollY(){return page!=null&&page.getParent() instanceof ScrollView?((ScrollView)page.getParent()).getScrollY():0;}
 private String where(){return stockTab?(recapOpen?"recap:"+recapYear:"cabinet:"+detailStock):all?"all":"day:"+selected;}
 private void rememberScroll(){if(page!=null){saveViewport();resumeY=scrollY();resumeKey=displayedKey;}}
 private void restoreScroll(int y){
  if(page==null||!(page.getParent() instanceof ScrollView))return;
  ScrollView s=(ScrollView)page.getParent();if(y>0){
   Runnable restore=()->{if(page!=null&&page.getParent()==s)s.scrollTo(0,y);};
   if(s.isLaidOut())s.post(restore);
   else s.addOnLayoutChangeListener(new View.OnLayoutChangeListener(){public void onLayoutChange(View v,int l,int t,int r,int b,int ol,int ot,int or,int ob){s.removeOnLayoutChangeListener(this);restore.run();}});
  }
 }
 @Override protected void onPause(){releaseForeground=false;rememberScroll();backgroundAt=android.os.SystemClock.elapsedRealtime();super.onPause();}
 private boolean courseJustEnded=false;
 private long backgroundAt=0;
 private boolean endedCourse(){
  JSONArray plan=rows(this);LocalDate today=LocalDate.now();boolean ended=false;
  for(int j=0;j<plan.length();j++){JSONObject r=plan.optJSONObject(j);if(r==null||!r.optBoolean("on"))continue;
   String end=r.optString("end");if(end.isEmpty())continue;
   try{if(!LocalDate.parse(end).isBefore(today))return false;ended=true;}catch(RuntimeException invalid){return false;}
  }
  return ended;
 }
 private void defaultTab(){
  all=false;stockTab=endedCourse();detailStock=-1;recapOpen=false;selected=LocalDate.now();courseJustEnded=stockTab;
  resumeKey="";resumeY=0;listY=0;viewportPositions.clear();
 }
 float lid=-1f; android.animation.ValueAnimator eyeAnimation;
 boolean hideNames(){return prefs(this).getBoolean("privacy_eye",false);} LocalDate selected=LocalDate.now();
 static android.content.SharedPreferences prefs(Context c){return c.getSharedPreferences("private_plan",0);}
 static JSONObject item(int id,String name,String dose,String time,String start,String end,boolean on,int shape,String note){
  JSONObject o=new JSONObject();try{o.put("id",id).put("name",name).put("dose",dose).put("time",time).put("start",start).put("end",end).put("on",on).put("shape",shape).put("note",note);}catch(Exception e){throw new IllegalArgumentException(e);}return o;
 }
 static JSONArray rows(Context c){return stored(c,"rows");}
 static boolean archived(JSONObject row){return row.optBoolean("stopped_treatment");}
 static boolean canClearPlan(JSONArray plan){
  for(int j=0;j<plan.length();j++){JSONObject row=plan.optJSONObject(j);if(row!=null&&!archived(row))return true;}
  return false;
 }
 static JSONArray clearPlanRows(JSONArray plan,Map<String,?> ledger)throws JSONException{
  Set<Integer> taken=new HashSet<>();
  for(Map.Entry<String,?> e:ledger.entrySet()){
   String key=e.getKey();
   if(Boolean.TRUE.equals(e.getValue())&&markKey(key))taken.add(Integer.parseInt(key.substring(6,key.lastIndexOf('_'))));
  }
  JSONArray saved=new JSONArray();
  for(int j=0;j<plan.length();j++){
   JSONObject row=plan.optJSONObject(j);
   if(row==null||!taken.contains(row.optInt("id")))continue;
   JSONObject history=new JSONObject(row.toString());
   history.put("on",false).put("stopped_treatment",true).remove("note");history.remove("prescription_document_id");history.remove("prescription_document_ids");
   saved.put(history);
  }
  return saved;
 }
 void clearPlanDialog(){
  pillDialog().setTitle(label(R.string.clear_plan))
   .setMessage(label(R.string.clear_plan_description))
   .setNegativeButton(label(R.string.hp_cancel_13),null)
   .setPositiveButton(label(R.string.clear_plan_confirm),(d,w)->{
    SharedPreferences p=prefs(this);JSONArray before=rows(this);
    if(!canClearPlan(before)&&documents(this).length()==0&&p.getString("plan_document","").isEmpty())return;
    try{
     if(!p.edit().putString("rows",clearPlanRows(before,p.getAll()).toString()).remove("plan_document").remove("plan_documents").commit())throw new IOException();
    }catch(JSONException|IOException failed){
     Toast.makeText(this,label(R.string.clear_plan_failed),Toast.LENGTH_LONG).show();return;
    }
    courseRow=-1; focusLiveTime="";
    AlarmManager alarms=(AlarmManager)getSystemService(ALARM_SERVICE);
    NotificationManager notifications=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
    for(int j=0;j<before.length();j++){
     JSONObject row=before.optJSONObject(j);if(row==null||archived(row))continue;
     int id=row.optInt("id");alarms.cancel(alarm(this,id,ALARM,0));notifications.cancel(id);
    }
    for(int j=0;j<stocks(this).length();j++) notifications.cancel(90000+j);
    syncStock(this);syncLive(this);selected=LocalDate.now();draw();
    Toast.makeText(this,label(R.string.clear_plan_done),Toast.LENGTH_SHORT).show();
   }).show();
 }
 static JSONArray stored(Context c,String key){
  try{return new JSONArray(prefs(c).getString(key,"[]"));}catch(JSONException bad){return new JSONArray();}
 }
 static JSONObject find(Context c,int id){JSONArray a=rows(c);for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o!=null&&o.optInt("id")==id)return o;}return null;}
 static boolean applies(JSONObject o,LocalDate d){try{return (o.optString("start").isEmpty()||!d.isBefore(LocalDate.parse(o.optString("start"))))&&(o.optString("end").isEmpty()||!d.isAfter(LocalDate.parse(o.optString("end"))));}catch(Exception e){return false;}}
 static String mark(int id,LocalDate d){return "taken_"+id+"_"+d;}
 static String recapMark(String key){return "recap_intake_"+key;}
 static String recapPurchase(String id){return "recap_purchase_"+id;}
 static String explicitForm(String value){
  String low=value.toLowerCase(Locale.ROOT);
  if(low.matches("(?s).*(?:саше|пакетик|sachet).*")&&!low.matches("(?s).*(?:таблет|капсул|tablet|capsul).*"))return "sachet";
  if(low.matches("(?s)^\\s*(?:порош|powder).*"))return "powder";
  if(low.matches("(?s).*(?:таблет|(?:^|[^\\p{L}])таб\\.|tablet).*"))return "tablet";
  if(low.matches("(?s).*(?:капсул|capsul).*"))return "capsule";
  if(low.matches("(?s).*(?:сироп|syrup).*"))return "syrup";
  if(low.matches("(?s).*(?:суспензи|suspension).*"))return "suspension";
  if(low.matches("(?s).*(?:инъекц|укол|injection|injectable).*"))return "injection";
  if(low.matches("(?s).*(?:капл|drops).*"))return "drops";
  if(low.matches("(?s).*(?:порош|powder).*"))return "powder";
  if(low.matches("(?s).*(?:раствор|жидкост|solution|liquid).*"))return "liquid";
  return "unknown";
 }
 static String knownMedicineForm(JSONObject medicine,JSONObject row){
  if(medicine!=null){
   String selected=MedicineAppearance.form(medicine);if(!selected.equals("unknown"))return selected;
   String known="unknown";
   try{JSONArray ps=packs(medicine);for(int j=0;j<ps.length();j++){
    JSONObject pack=ps.optJSONObject(j),profile=pack==null?null:pack.optJSONObject("product_profile");if(profile==null)continue;
    String form=explicitForm(profile.optString("form"));if(form.equals("unknown"))continue;
    if(!known.equals("unknown")&&!known.equals(form)){known="unknown";break;}known=form;
   }}catch(Exception invalid){}
   if(!known.equals("unknown"))return known;
  }
  return explicitForm(row.optString("dose"));
 }
 static JSONObject documentedIntake(Context c,JSONObject row,String key,LocalDate date)throws JSONException{
  JSONArray inv=stocks(c);JSONObject med=inv.optJSONObject(cabinetIndex(inv,row.optString("name")));String form=knownMedicineForm(med,row);
  String unit=quickIntake(row)?row.optString("quick_unit"):med==null?StockMeasure.PCS:stockUnit(med);
  int qty=quickIntake(row)?row.optInt("quick_qty",-1):stockDose(row,unit);
  if(!quickIntake(row)&&qty<=0){
   for(String candidate:new String[]{StockMeasure.ML,StockMeasure.GRAM,StockMeasure.DOSES,StockMeasure.DROPS}){int n=StockMeasure.explicit(row.optString("dose").trim(),candidate);if(n>0){qty=n;unit=candidate;break;}}
  }
  if(qty<=0||!Arrays.asList(StockMeasure.PCS,StockMeasure.ML,StockMeasure.GRAM,StockMeasure.DOSES,StockMeasure.DROPS).contains(unit)||qty>StockMeasure.max(unit)){qty=-1;unit="";}
  String amount=qty<0?"":StockMeasure.input(qty,unit);
  if(!quickIntake(row)&&qty<=0&&(form.equals("tablet")||form.equals("capsule"))){
   Matcher fraction=Pattern.compile("(?iu)^([0-9]{1,4}(?:[.,][0-9]{1,3})?)\\s*(?:таблет\\p{L}*|таб\\.|капсул\\p{L}*|капс\\.|tablets?|capsules?)(?:\\s|$)").matcher(row.optString("dose").trim());
   if(fraction.find())try{java.math.BigDecimal explicit=new java.math.BigDecimal(fraction.group(1).replace(',','.'));if(explicit.signum()>0){amount=explicit.stripTrailingZeros().toPlainString();unit="pcs";}}catch(RuntimeException invalid){}
  }
  return new JSONObject().put("key",key).put("date",date.toString()).put("name",row.optString("name"))
   .put("category",MedicineAppearance.category(med)).put("form",form)
   .put("color",MedicineAppearance.color(med)).put("shape",rowDisplayShape(c,row))
   .put("unit",unit).put("amount",amount).put("legacy",false);
 }
 static JSONArray recapRecords(Context c,boolean purchases){
  Map<String,?> all=prefs(c).getAll();JSONArray result=new JSONArray();String prefix=purchases?"recap_purchase_":"recap_intake_";
  for(Map.Entry<String,?> e:all.entrySet()){
   if(!e.getKey().startsWith(prefix)||!(e.getValue() instanceof String))continue;
   try{JSONObject record=new JSONObject((String)e.getValue());String id=record.optString(purchases?"id":"key");
    if(!e.getKey().equals(prefix+id)||(!purchases&&!Boolean.TRUE.equals(all.get(id))))continue;result.put(record);
   }catch(JSONException invalid){}
  }
  return result;
 }
 static String validPrice(String raw){
  String value=raw.trim().replace(',','.');if(value.isEmpty())return "";
  if(!value.matches("[0-9]{1,8}(?:\\.[0-9]{1,2})?"))throw new IllegalArgumentException();
  java.math.BigDecimal price=new java.math.BigDecimal(value);if(price.signum()<0||price.compareTo(new java.math.BigDecimal("99999999.99"))>0)throw new IllegalArgumentException();
  return price.stripTrailingZeros().toPlainString();
 }
 static final String[] PURCHASE_CURRENCIES={"RUB","USD","EUR","KZT","GBP","INR","CNY","AED","JPY","BYN","TRY"};
 static boolean allowed(Context c){return ((AlarmManager)c.getSystemService(ALARM_SERVICE)).canScheduleExactAlarms();}
 static boolean delivery(Context c){return prefs(c).getBoolean("delivery_enabled",false);}
 void deliveryControls(LinearLayout panel,AlertDialog parent,Runnable refresh){
  add(panel,entryAction(label(delivery(this)?R.string.hp_pause_reminders_9:R.string.hp_enable_reminders_10),15,()->{
   if(delivery(this)){prefs(this).edit().putBoolean("delivery_enabled",false).commit();sync(this);syncLive(this);draw();refresh.run();return;}
   showStep(parent,pillDialog().setTitle(label(R.string.hp_enable_reminders_11))
    .setMessage(label(R.string.hp_you_ll_get_notifications_for_the_confirmed_schedule_12))
    .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_enable_14),(d,w)->{
     prefs(this).edit().putBoolean("delivery_enabled",true).commit();sync(this);syncLive(this);draw();refresh.run();
    }).create());
  }),0);
 }
 static final int EXPORT_BACKUP=5191, IMPORT_BACKUP=5192, COURSE_PHOTO=5193, STOCK_DOC=5194, CABINET_JSON=5195, CABINET_ZIP=5196, CABINET_IMPORT=5197, PLAN_DOC=5198;
 void pickCabinetImport(){
  Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
  i.putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/json","application/zip","application/x-zip-compressed","application/octet-stream","text/plain"});
  startActivityForResult(i,CABINET_IMPORT);
 }
 void loadCabinetImport(Uri uri){
  AlertDialog wait=processingPanel(label(R.string.cab_import),label(R.string.cab_reading));
  PACK_OCR.execute(()->{
   try{
    CabinetTransfer.Draft draft=CabinetTransfer.read(getContentResolver().openInputStream(uri),getCacheDir());
    runOnUiThread(()->{
     if(isFinishing()||isDestroyed()){draft.close();return;}
     wait.dismiss();reviewCabinetImport(draft);
    });
   }catch(Exception invalid){runOnUiThread(()->{
    if(isFinishing()||isDestroyed())return;wait.dismiss();
    Toast.makeText(this,label(R.string.cab_import_failed),Toast.LENGTH_LONG).show();
   });}
  });
 }
 static int cabinetTarget(JSONArray a,String name){
  for(int i=0;i<a.length();i++){
   JSONObject x=a.optJSONObject(i);
   if(x!=null&&stockName(x).trim().equalsIgnoreCase(name.trim()))return i;
  }
  return -1;
 }
 static boolean cabinetConflict(JSONObject current,CabinetTransfer.Pack draft)throws JSONException{
  JSONArray existing=packs(current);
  for(int j=0;j<existing.length();j++){
   JSONObject p=existing.getJSONObject(j);
   if(packUnit(p).equals(StockMeasure.PCS)&&p.optInt("q",-1)<0&&p.optInt("pack",-1)<0
      &&p.optString("pack_expiry").isEmpty()&&p.optString("photo").isEmpty()&&p.optString("gtin").isEmpty()
      &&p.optJSONObject("product_profile")==null)continue;
   if(!packUnit(p).equals(draft.unit))return true;
   JSONObject profile=p.optJSONObject("product_profile");
   if(profile!=null)for(String key:new String[]{"strength","form"}){
    String before=profile.optString(key),now=draft.profile.optString(key);
    if(!before.isEmpty()&&!now.isEmpty()&&!compareField(before).equals(compareField(now)))return true;
   }
  }
  return false;
 }
 void reviewCabinetImport(CabinetTransfer.Draft data){
  if(data.packs.isEmpty()){data.close();Toast.makeText(this,label(R.string.cab_import_empty),Toast.LENGTH_LONG).show();return;}
  LinearLayout root=col();root.setPadding(dp(18),dp(8),dp(18),dp(10));
  add(root,t(label(R.string.cab_import_review_help),14,SUB,false),8);
  ArrayList<CheckBox> checks=new ArrayList<>();JSONArray inventory=stocks(this);
  Set<String> seen=new HashSet<>();
  for(CabinetTransfer.Pack p:data.packs){
   boolean duplicate=!seen.add(p.name.toLowerCase(Locale.ROOT).replaceAll("\\s+"," "));
   int target=cabinetTarget(inventory,p.name);boolean conflict=false;
   if(target>=0){try{conflict=cabinetConflict(inventory.optJSONObject(target),p);}catch(JSONException invalid){conflict=true;}}
   CheckBox c=new CheckBox(this);c.setTextColor(FG);c.setButtonTintList(ColorStateList.valueOf(MINT));c.setMinHeight(dp(52));c.setPadding(dp(3),dp(5),dp(6),dp(5));
   String dose=p.profile.optString("strength"),form=p.profile.optString("form");
   String content=p.name+(dose.isEmpty()?"":" · "+dose)+(form.isEmpty()?"":" · "+form);
   content+="\n"+getString(R.string.cab_import_left,p.left<0?label(R.string.cab_unknown_short):amountText(p.left,p.unit));
   if(p.full>=0)content+=" · "+getString(R.string.cab_import_full,amountText(p.full,p.unit));
   if(!p.expiry.isEmpty())content+=" · "+getString(R.string.cab_import_expiry,p.expiry);
   if(!p.photo.isEmpty())content+=" · "+label(R.string.cab_import_has_photo);
   if(conflict)content+="\n"+label(R.string.cab_import_conflict);
   else if(target>=0||duplicate)content+="\n"+label(R.string.cab_import_duplicate);
   if(p.estimated)content+=" · "+label(R.string.cab_import_estimated);
   c.setText(content);c.setEnabled(!conflict);c.setChecked(target<0&&!conflict&&!duplicate);checks.add(c);
   LinearLayout panel=cabinetCard();add(panel,c,0);add(root,panel,6);
  }
  ScrollView sc=new ScrollView(this);sc.addView(root);
  final boolean[] writing={false};
  AlertDialog d=pillDialog().setTitle(label(R.string.cab_import_review)).setView(sc)
    .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.cab_import_add),null).create();
  d.setOnDismissListener(x->{if(!writing[0])data.close();});d.show();
  Runnable update=()->{int n=0;for(CheckBox c:checks)if(c.isChecked())n++;
   Button add=d.getButton(AlertDialog.BUTTON_POSITIVE);add.setEnabled(n>0);add.setText(getString(R.string.cab_import_add_count,n));};
  for(CheckBox c:checks)c.setOnCheckedChangeListener((v,checked)->update.run());update.run();
  d.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   ArrayList<CabinetTransfer.Pack> chosen=new ArrayList<>();
   for(int i=0;i<checks.size();i++)if(checks.get(i).isChecked())chosen.add(data.packs.get(i));
   if(chosen.isEmpty())return;writing[0]=true;d.dismiss();commitCabinetImport(data,chosen);
  });
 }
 void commitCabinetImport(CabinetTransfer.Draft data,List<CabinetTransfer.Pack> chosen){
  AlertDialog wait=processingPanel(label(R.string.cab_import),label(R.string.cab_reading));
  final String base=prefs(this).getString("stock_public_v1","");
  PACK_OCR.execute(()->{
   ArrayList<File> created=new ArrayList<>();String replacement=null;
   try{
    JSONArray next=base.isEmpty()?new JSONArray():new JSONArray(base);LocalDateTime now=LocalDateTime.now();
    for(CabinetTransfer.Pack p:chosen){
     int k=cabinetTarget(next,p.name);JSONObject m;
     if(k<0){k=next.length();if(k>=250)throw new IOException("size");m=stockData(k,-1,0,"","",false).put("name",p.name).put("packs",new JSONArray());}
     else{m=next.getJSONObject(k);if(cabinetConflict(m,p))throw new IOException("conflict");}
     if(p.shape>=0&&!m.has("shape"))m.put("shape",p.shape);if(!m.has("pill_color")&&p.color!=null)m.put("pill_color",p.color);if(!m.has("bottle_color")&&p.bottle!=null)m.put("bottle_color",p.bottle);if(!m.has("med_form")&&p.form!=null)m.put("med_form",p.form);if(!m.has("med_category")&&p.category!=null)m.put("med_category",p.category);
     JSONArray list=packs(m);if(list.length()>=250)throw new IOException("size");
     JSONObject batch=new JSONObject().put("batch_id",UUID.randomUUID().toString()).put("added",now.toString())
       .put("from",p.left<0?"":now.toString()).put("pack_expiry",p.expiry);
     if(StockMeasure.measured(p.unit))batch.put("measure",p.unit).put("measure_full",p.full).put("measure_left",p.left).put("q",-1).put("pack",-1);
     else batch.put("q",p.left).put("pack",p.full);
     if(p.estimated)batch.put("measure_estimate",true);
     if(p.profile.length()>0)batch.put("product_profile",p.profile);
     if(!p.gtin.isEmpty())batch.put("gtin",p.gtin);
     if(!p.photo.isEmpty()){
      File source=data.photos.get(p.photo);String id=UUID.randomUUID().toString();File dst=packagePhoto(id);
      if(source==null||dst==null||!dst.getParentFile().isDirectory()&&!dst.getParentFile().mkdirs())throw new IOException("photo");
      created.add(dst);CabinetTransfer.copyImage(source,dst);batch.put("photo",id);
     }
     list.put(batch);recountStock(m,list);next.put(k,m);
    }
    replacement=next.toString();
   }catch(Exception invalid){}finally{data.close();}
   final String fresh=replacement;
   runOnUiThread(()->{
    boolean gone=isFinishing()||isDestroyed();
    boolean ok=!gone&&fresh!=null&&base.equals(prefs(this).getString("stock_public_v1",""))&&
      prefs(this).edit().putString("stock_public_v1",fresh).commit();
    if(!ok){for(File f:created)f.delete();}
    if(gone)return;wait.dismiss();
    if(ok){syncStock(this);draw();Toast.makeText(this,getString(R.string.cab_import_done,chosen.size()),Toast.LENGTH_LONG).show();}
    else Toast.makeText(this,label(R.string.cab_import_failed),Toast.LENGTH_LONG).show();
   });
  });
 }
 void cabinetExportPicker(boolean zip){
  Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
   .setType(zip?"application/zip":"application/json")
   .putExtra(Intent.EXTRA_TITLE,zip?"happy-pills-cabinet.zip":"happy-pills-cabinet.json");
  startActivityForResult(i,zip?CABINET_ZIP:CABINET_JSON);
 }
 void saveCabinetExport(Uri uri,boolean zip){
  PACK_OCR.execute(()->{
   boolean saved=false;
   try{
    JSONArray items=stocks(this), output=new JSONArray();
    Map<String,File> photos=new LinkedHashMap<>();
    Map<String,List<Batch>> cache=new HashMap<>();
    LocalDateTime now=LocalDateTime.now();
    for(int k=0;k<items.length();k++){
     JSONObject medicine=items.optJSONObject(k);if(medicine==null)continue;
     String name=stockName(medicine);if(name.trim().isEmpty())continue;
     String key=stockKey(medicine);List<Batch> live=cache.get(key);
     if(live==null){live=actualStock(this,medicine,now);cache.put(key,live);}
     JSONArray result=new JSONArray(), source=packs(medicine);
     for(int j=0;j<source.length();j++){
      JSONObject pack=source.getJSONObject(j);String unit=packUnit(pack);
      int amount=-1,original=pack.optInt(StockMeasure.measured(unit)?"measure_full":"pack",-1);
      for(Batch b:live)if(b.stockIndex==medicine.optInt("i",-1)&&b.index==j){amount=b.q;break;}
      JSONObject record=new JSONObject().put("unit",unit)
       .put("remaining",exportQuantity(amount,unit)).put("full",exportQuantity(original,unit))
       .put("expiry",pack.optString("pack_expiry").isEmpty()?JSONObject.NULL:pack.optString("pack_expiry"));
      if(pack.optBoolean("measure_estimate"))record.put("estimated",true);
      JSONObject profile=pack.optJSONObject("product_profile");
      if(profile!=null)for(String field:PROFILE_KEYS){String val=profile.optString(field);if(!val.isEmpty())record.put(field,val);}
      String gtin=pack.optString("gtin");if(gtin.matches("[0-9]{8,14}"))record.put("gtin",gtin);
      if(zip){File image=packagePhoto(pack.optString("photo"));if(image!=null&&image.isFile()){
       String path="photos/"+(k+1)+"-"+(j+1)+".jpg";photos.put(path,image);record.put("photo",path);
      }}
      result.put(record);
     }
     JSONObject med=new JSONObject().put("name",name).put("packages",result);int shape=cabinetDefinedShape(items,name);if(shape>=0)med.put("shape",shape);else if(cabinetDisplayShape(this,medicine)>0)med.put("shape",cabinetDisplayShape(this,medicine));for(String field:new String[]{"pill_color","bottle_color","med_form","med_category"})if(medicine.has(field))med.put(field,medicine.optString(field));output.put(med);
    }
    JSONObject doc=new JSONObject().put("format","happy-pills-cabinet").put("version",1).put("medicines",output);
    byte[] bytes=doc.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8);
    try(OutputStream raw=getContentResolver().openOutputStream(uri,"wt")){
     if(raw==null)throw new IOException();
     if(!zip)raw.write(bytes);
     else try(java.util.zip.ZipOutputStream archive=new java.util.zip.ZipOutputStream(raw)){
      archive.putNextEntry(new java.util.zip.ZipEntry("cabinet.json"));archive.write(bytes);archive.closeEntry();
      byte[] buffer=new byte[8192];
      for(Map.Entry<String,File> image:photos.entrySet()){
       archive.putNextEntry(new java.util.zip.ZipEntry(image.getKey()));
       try(InputStream in=new FileInputStream(image.getValue())){int n;while((n=in.read(buffer))!=-1)archive.write(buffer,0,n);}
       archive.closeEntry();
      }
     }
    }
    saved=true;
   }catch(Exception failure){}
   final boolean ok=saved;runOnUiThread(()->{if(!isFinishing()&&!isDestroyed())Toast.makeText(this,label(ok?R.string.cab_export_ok:R.string.cab_export_failed),Toast.LENGTH_LONG).show();});
  });
 }
 static Object exportQuantity(int n,String unit){
  return n<0?JSONObject.NULL:(StockMeasure.scaled(unit)?java.math.BigDecimal.valueOf(n,3).stripTrailingZeros():Integer.valueOf(n));
 }
 void backupPicker(boolean export){
  Intent i=new Intent(export?Intent.ACTION_CREATE_DOCUMENT:Intent.ACTION_OPEN_DOCUMENT);
  i.setType("application/json");i.addCategory(Intent.CATEGORY_OPENABLE);
  if(export)i.putExtra(Intent.EXTRA_TITLE,"happy-pills-backup.json");
  startActivityForResult(i,export?EXPORT_BACKUP:IMPORT_BACKUP);
 }
 static byte[] readLimit(InputStream f) throws IOException {return readWithLimit(f,1000000);}
 static byte[] readWithLimit(InputStream f,int limit) throws IOException {
  if(f==null)throw new IOException();
  ByteArrayOutputStream o=new ByteArrayOutputStream();
  byte[] b=new byte[8192];
  for(int n;(n=f.read(b))!=-1;){if(o.size()+n>limit)throw new IOException();o.write(b,0,n);}
  return o.toByteArray();
 }
 static boolean markKey(String k){return k.matches("taken_[0-9]{1,10}_[0-9]{4}-[0-9]{2}-[0-9]{2}");}
 void backupResult(boolean export,Uri uri){
  try{
   if(export){
    JSONObject marks=new JSONObject(), markTimes=new JSONObject();
    for(Map.Entry<String,?> entry:prefs(this).getAll().entrySet())
     if(markKey(entry.getKey())&&Boolean.TRUE.equals(entry.getValue())){
      String k=entry.getKey();marks.put(k,true);
      if(prefs(this).contains(markTime(k)))markTimes.put(k,prefs(this).getString(markTime(k),""));
     }
    JSONObject data=new JSONObject().put("schema",1).put("rows",rows(this)).put("stock",stocks(this)).put("marks",marks).put("markTimes",markTimes).put("planDocuments",documents(this)).put("recapIntakes",recapRecords(this,false)).put("recapPurchases",recapRecords(this,true));
    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
     if(out==null)throw new IOException();
     out.write(data.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));
    }
    Toast.makeText(this,label(R.string.hp_backup_saved_the_file_contains_private_information_17),Toast.LENGTH_LONG).show();
   }else{
    JSONObject data;
    try(InputStream in=getContentResolver().openInputStream(uri)){data=new JSONObject(new String(readWithLimit(in,16000000),java.nio.charset.StandardCharsets.UTF_8));}
    if(data.getInt("schema")!=1)throw new JSONException("schema");
    JSONArray rr=data.getJSONArray("rows"),ss=data.getJSONArray("stock");
    JSONObject mm=data.getJSONObject("marks"), mt=data.optJSONObject("markTimes");Set<Integer> ids=new HashSet<>();
    if(rr.length()>10000||ss.length()>250||mm.length()>10000)throw new JSONException("size");
    for(int k=0;k<rr.length();k++){
     JSONObject x=rr.getJSONObject(k);int id=x.getInt("id");
     if(id<=0||!ids.add(id)||x.getString("name").trim().isEmpty())throw new JSONException("row");
     if(x.optBoolean("on")){if(x.getString("dose").trim().isEmpty())throw new JSONException("dose");LocalTime.parse(x.getString("time"));}
     String st=x.optString("start"),end=x.optString("end");
     LocalDate a=st.isEmpty()?null:LocalDate.parse(st), b=end.isEmpty()?null:LocalDate.parse(end);
     if(a!=null&&b!=null&&b.isBefore(a))throw new JSONException("course");
    }
    for(int k=0;k<ss.length();k++){
     JSONObject x=ss.getJSONObject(k);
     if(x.getInt("i")!=k||x.getString("name").trim().isEmpty()||x.getInt("q")< -1||x.getInt("q")>100000)throw new JSONException("stock");
     if(x.optBoolean("on"))LocalDate.parse(x.getString("start"));
     if(!x.optString("end").isEmpty())LocalDate.parse(x.getString("end"));
    }
    for(Iterator<String> it=mm.keys();it.hasNext();){String k=it.next();if(!markKey(k)||!mm.getBoolean(k)||!ids.contains(Integer.parseInt(k.split("_")[1])))throw new JSONException("mark");LocalDate.parse(k.split("_")[2]);}
    if(mt!=null){
     if(mt.length()>mm.length())throw new JSONException("mark times");
     for(Iterator<String> it=mt.keys();it.hasNext();){String k=it.next();
      if(!mm.has(k)||!LocalDateTime.parse(mt.getString(k)).toLocalDate().equals(LocalDate.parse(k.split("_")[2])))throw new JSONException("mark time");
     }
    }
    JSONArray importedDocs=data.optJSONArray("planDocuments"),existingDocs=documents(this);JSONArray mergedDocs=new JSONArray(existingDocs.toString());
    if(importedDocs!=null){if(importedDocs.length()>200)throw new JSONException("documents");HashSet<String> seenDocs=new HashSet<>();
     for(int j=0;j<importedDocs.length();j++){JSONObject doc=importedDocs.getJSONObject(j);String id=doc.getString("id"),body=doc.getString("text");
      if(!id.matches("[0-9a-fA-F-]{36}")||body.length()>30000||!seenDocs.add(id))throw new JSONException("document");
      JSONObject earlier=documentById(mergedDocs,id);if(earlier==null)mergedDocs.put(doc);else if(!earlier.toString().equals(doc.toString()))throw new JSONException("document conflict");
     }
    }
    final JSONArray backupIntakes=data.optJSONArray("recapIntakes")==null?new JSONArray():data.optJSONArray("recapIntakes");
    final JSONArray backupPurchases=data.optJSONArray("recapPurchases")==null?new JSONArray():data.optJSONArray("recapPurchases");
    if(backupIntakes.length()>10000||backupPurchases.length()>10000)throw new JSONException("recap limits");
    HashSet<String> recapKeys=new HashSet<>();
    for(int j=0;j<backupIntakes.length();j++){
     JSONObject snapshot=backupIntakes.getJSONObject(j);String key=snapshot.getString("key");
     if(!markKey(key)||!mm.optBoolean(key)||!snapshot.optString("date").equals(key.substring(key.lastIndexOf('_')+1))||snapshot.optString("name").isEmpty()||snapshot.toString().length()>2000||!recapKeys.add(key))throw new JSONException("recap intake");
    }
    recapKeys.clear();
    for(int j=0;j<backupPurchases.length();j++){
     JSONObject purchase=backupPurchases.getJSONObject(j);String id=purchase.getString("id");
     if(!id.matches("[0-9a-fA-F-]{36}")||purchase.optString("name").isEmpty()||purchase.toString().length()>1000||!recapKeys.add(id)||validPrice(purchase.getString("amount")).isEmpty()||!Arrays.asList(PURCHASE_CURRENCIES).contains(purchase.getString("currency")))throw new JSONException("recap purchase");
     LocalDate.parse(purchase.getString("date"));
    }
    final String finalDocs=mergedDocs.toString(),originalDocs=existingDocs.toString();
    JSONArray existingRows=rows(this),existingStock=stocks(this);
    boolean extend=existingRows.length()!=0||existingStock.length()!=0;
    if(extend&&(delivery(this)||!data.has("extendFrom")))throw new JSONException("not a migration extension");
    if(extend){
     LocalDate d=LocalDate.parse(data.getString("extendFrom"));
     verifyExtension(existingRows,rr,d);
    }
    String originalRows=existingRows.toString(),originalStock=existingStock.toString();
    String finalRows=rr.toString(),finalStock=existingStock.length()==0?ss.toString():originalStock;
    pillDialog().setTitle(extend?label(R.string.hp_extend_the_schedule_18):label(R.string.hp_review_backup_19))
     .setMessage(extend?label(R.string.hp_entries_after_import_20)+rr.length()+label(R.string.hp_your_stock_and_dose_history_will_be_kept_reminders_21):label(R.string.hp_entries_22)+rr.length()+label(R.string.hp_packs_23)+ss.length()+label(R.string.hp_dose_marks_24)+mm.length()+label(R.string.hp_notifications_will_stay_off_25))
     .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(extend?label(R.string.hp_extend_26):label(R.string.hp_import_27),(d,w)->{
      if(delivery(this)||!originalRows.equals(rows(this).toString())||!originalStock.equals(stocks(this).toString())||!originalDocs.equals(documents(this).toString())){
       Toast.makeText(this,label(R.string.hp_the_data_has_changed_open_the_backup_again_28),Toast.LENGTH_LONG).show();return;
      }
      android.content.SharedPreferences current=prefs(this);
      android.content.SharedPreferences.Editor e=current.edit().putString("rows",finalRows).putString("stock_public_v1",finalStock).putString(DOCUMENTS_KEY,finalDocs).putBoolean("delivery_enabled",false);
      for(Iterator<String> it=mm.keys();it.hasNext();){String k=it.next();if(!current.contains(k)){
       e.putBoolean(k,true);if(mt!=null&&mt.has(k))e.putString(markTime(k),mt.optString(k));
      }}
      for(int j=0;j<backupIntakes.length();j++){JSONObject x=backupIntakes.optJSONObject(j);String key=recapMark(x.optString("key"));if(!current.contains(key))e.putString(key,x.toString());}
      for(int j=0;j<backupPurchases.length();j++){JSONObject x=backupPurchases.optJSONObject(j);String key=recapPurchase(x.optString("id"));if(!current.contains(key))e.putString(key,x.toString());}
      if(e.commit()){sync(this);syncLive(this);draw();}
     }).show();
   }
  }catch(Exception invalid){Toast.makeText(this,export?label(R.string.hp_couldn_t_save_the_backup_29):label(R.string.hp_couldn_t_open_the_backup_the_format_or_schedule_doe_30),Toast.LENGTH_LONG).show();}
 }
 static void verifyExtension(JSONArray existing,JSONArray full,LocalDate day)throws JSONException{
  HashMap<Integer,JSONObject> entries=new HashMap<>();
  for(int k=0;k<full.length();k++){JSONObject o=full.getJSONObject(k);entries.put(o.getInt("id"),o);}
  if(existing.length()==0)throw new JSONException("no matching schedule");
  for(int k=0;k<existing.length();k++){
   JSONObject prior=existing.getJSONObject(k), next=entries.get(prior.getInt("id"));
   if(next==null||!day.toString().equals(prior.optString("start"))||!day.toString().equals(prior.optString("end"))||!applies(next,day))
    throw new JSONException("schedule dates conflict");
   for(String field:new String[]{"name","dose","time","note"})
    if(!prior.optString(field).equals(next.optString(field)))throw new JSONException("schedule conflict");
   if(prior.optBoolean("on")!=next.optBoolean("on")||prior.optInt("shape")!=next.optInt("shape"))
    throw new JSONException("schedule display conflict");
  }
 }
 static boolean notifyAllowed(Context c){return ((NotificationManager)c.getSystemService(NOTIFICATION_SERVICE)).areNotificationsEnabled();}
 static PendingIntent alarm(Context c,int id,String action,long stamp){return PendingIntent.getBroadcast(c,id,new Intent(c,Alerts.class).setAction(action).putExtra("id",id).putExtra("stamp",stamp),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 static PendingIntent opening(Context c){return PendingIntent.getActivity(c,0,new Intent(c,Main.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);}
 static void schedule(Context c,JSONObject o){
  int id=o.optInt("id");AlarmManager m=(AlarmManager)c.getSystemService(ALARM_SERVICE);m.cancel(alarm(c,id,ALARM,0));
  if(!delivery(c)||!o.optBoolean("on")||!allowed(c)||!notifyAllowed(c))return;
  try{
   LocalDate d=LocalDate.now();String start=o.optString("start");if(!start.isEmpty()&&d.isBefore(LocalDate.parse(start)))d=LocalDate.parse(start);
   LocalTime t=LocalTime.parse(o.optString("time"));long now=System.currentTimeMillis();long when=d.atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
   if(when<=now||prefs(c).getBoolean(mark(id,d),false)){d=d.plusDays(1);when=d.atTime(t).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();}
   if(applies(o,d))m.setAlarmClock(new AlarmManager.AlarmClockInfo(when,opening(c)),alarm(c,id,ALARM,when));
  }catch(RuntimeException ignored){}
 }
 static void sync(Context c){JSONArray a=rows(c);for(int i=0;i<a.length();i++)if(a.optJSONObject(i)!=null&&!archived(a.optJSONObject(i)))schedule(c,a.optJSONObject(i));syncStock(c);}
static final String STOCK="local.doseclock.STOCK";
 static JSONArray stocks(Context c){return stored(c,"stock_public_v1");}
 static String stockName(JSONObject stock){return stock.optString("name");}
 static String stockKey(JSONObject stock){return stockName(stock).trim().toLowerCase(Locale.ROOT);}
 static boolean firstStock(JSONArray stock,int k){JSONObject o=stock.optJSONObject(k);if(o==null)return false;
  String key=stockKey(o);for(int i=0;i<k;i++){JSONObject first=stock.optJSONObject(i);if(first!=null&&stockKey(first).equals(key))return false;}return true;
 }
 static int validShape(int shape){return shape>=0&&shape<SHAPES.length?shape:0;}
 static int cabinetIndex(JSONArray all,String name){
  String key=name.trim().toLowerCase(Locale.ROOT);if(key.isEmpty())return -1;
  for(int j=0;j<all.length();j++){JSONObject v=all.optJSONObject(j);if(v!=null&&stockKey(v).equals(key))return j;}return -1;
 }
 static int cabinetDefinedShape(JSONArray all,String name){
  String key=name.trim().toLowerCase(Locale.ROOT);if(key.isEmpty())return -1;
  for(int j=0;j<all.length();j++){JSONObject v=all.optJSONObject(j);if(v!=null&&stockKey(v).equals(key)&&v.has("shape"))return validShape(v.optInt("shape"));}
  return -1;
 }
 static int cabinetDisplayShape(Context c,JSONObject stock){
  int value=cabinetDefinedShape(stocks(c),stockName(stock));if(value>=0)return value;
  int legacy=0;JSONArray plan=rows(c);
  for(int j=0;j<plan.length();j++){JSONObject row=plan.optJSONObject(j);if(row==null||!sameName(stock,row))continue;
   int shape=validShape(row.optInt("shape"));if(shape==0)continue;
   if(legacy!=0&&legacy!=shape)return 0;legacy=shape;
  }
  return legacy;
 }
 static int rowDisplayShape(Context c,JSONObject row){
  int shape=cabinetDefinedShape(stocks(c),row.optString("name"));return shape>=0?shape:validShape(row.optInt("shape"));
 }
 static String cabinetVisualForm(Context c,JSONObject stock){
  String form=knownMedicineForm(stock,new JSONObject());if(!form.equals("unknown"))return form;
  JSONArray all=rows(c);String candidate="unknown";
  for(int j=0;j<all.length();j++){JSONObject r=all.optJSONObject(j);if(r==null||!sameName(stock,r))continue;String kind=knownMedicineForm(null,r);
   if(kind.equals("unknown"))continue;if(!candidate.equals("unknown")&&!candidate.equals(kind))return "unknown";candidate=kind;}
  return candidate;
 }
 View medicineVisualEditor(int[] shape,boolean[] changed,MedicineAppearance.State appearance,String inferred){
  String[] labels=Arrays.stream(SHAPES).mapToObj(this::label).toArray(String[]::new);
  LinearLayout area=col();add(area,t(label(R.string.med_appearance_form),13,SUB,true),2);add(area,MedicineAppearance.formPicker(this,appearance),8);
  LinearLayout line=row();line.setMinimumHeight(dp(56));line.setGravity(Gravity.CENTER_VERTICAL);line.setPadding(dp(9),dp(6),dp(8),dp(6));
  line.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(SOFT,EDGE,ROW_RADIUS),box(Color.WHITE,ROW_RADIUS)));
  Pill icon=new Pill(validShape(shape[0]),appearance.color,inferred,appearance.bottle);LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(dp(42),dp(42));image.setMarginEnd(dp(10));line.addView(icon,image);
  TextView name=t("",15,FG,true);line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
  View chevron=pillChevron(false);line.addView(chevron,new LinearLayout.LayoutParams(dp(28),dp(28)));line.setFocusable(true);
  add(area,line,8);add(area,MedicineAppearance.colorPicker(this,appearance),6);
  LinearLayout bottleRow=row();bottleRow.setGravity(Gravity.CENTER_VERTICAL);bottleRow.setMinimumHeight(dp(52));bottleRow.setPadding(dp(12),dp(4),dp(8),dp(4));bottleRow.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(SOFT,EDGE,ROW_RADIUS),box(Color.WHITE,ROW_RADIUS)));
  TextView bottleLabel=t("",15,FG,true);bottleRow.addView(bottleLabel,new LinearLayout.LayoutParams(0,-2,1));bottleRow.addView(pillChevron(false),new LinearLayout.LayoutParams(dp(28),dp(28)));add(area,bottleRow,6);
  java.util.function.Supplier<String> effective=()->!appearance.form.equals("unknown")||appearance.formChanged()?appearance.form:inferred;
  Runnable refresh=()->{String form=effective.get();boolean special=MedicineAppearance.specialForm(form);name.setText(special?MedicineAppearance.formLabel(this,form):labels[validShape(shape[0])]);icon.shape=validShape(shape[0]);icon.formCode=form;icon.colorCode=appearance.color;icon.bottleCode=appearance.bottle;icon.invalidate();MotionFeedback.pulse(icon);
   chevron.setVisibility(special?View.GONE:View.VISIBLE);line.setClickable(!special);line.setContentDescription(name.getText());bottleRow.setVisibility(MedicineAppearance.liquidForm(form)&&!form.equals("injection")?View.VISIBLE:View.GONE);
   bottleLabel.setText(getString(R.string.med_bottle_color,MedicineAppearance.colorLabel(this,appearance.bottle)));bottleRow.setContentDescription(bottleLabel.getText());};
  appearance.onColorChange=refresh;appearance.onFormChange=refresh;appearance.onBottleChange=refresh;
  bottleRow.setOnClickListener(v->{MotionFeedback.tap(v);MedicineAppearance.State picker=new MedicineAppearance.State(appearance.bottle,null,null);LinearLayout palette=col();palette.setPadding(dp(18),dp(8),dp(18),dp(12));add(palette,MedicineAppearance.colorPicker(this,picker),0);
   showStep(dialogFor(v),pillDialog().setTitle(label(R.string.med_bottle_title)).setView(palette).setNegativeButton(label(R.string.hp_cancel_13),null)
    .setPositiveButton(label(R.string.hp_save_changes_117),(d,w)->{appearance.bottle=picker.color;refresh.run();}).create());});
  line.setOnClickListener(v->{if(MedicineAppearance.specialForm(effective.get()))return;MotionFeedback.tap(v);selectInline(line,labels,validShape(shape[0]),which->{
   shape[0]=which;changed[0]=true;refresh.run();
  });});rowMotion(line);rowMotion(bottleRow);refresh.run();return area;
 }
 void medicinePhoto(int k){
  JSONObject medicine=stocks(this).optJSONObject(k);if(medicine==null)return;
  try{
   LocalDateTime now=LocalDateTime.now();List<Batch> all=actualStock(this,medicine,now);sortDisplayPacks(all,activeBatch(all,now),now);
   if(all.isEmpty()){photoOptions(k);return;}
   if(all.size()==1){Batch b=all.get(0);photoOptions(b.stockIndex,b.index);return;}
   String[] names=new String[all.size()];
   for(int j=0;j<all.size();j++){JSONObject pack=all.get(j).o;String exp=displayPackExpiry(pack.optString("pack_expiry"));names[j]=label(R.string.hp_pack_60)+(j+1)+(exp.isEmpty()?"":" / "+exp);}
   pillDialog().setTitle(label(R.string.cab_choose_photo_pack)).setItems(names,(d,i)->{Batch b=all.get(i);photoOptions(b.stockIndex,b.index);}).setNegativeButton(label(R.string.hp_cancel_13),null).show();
  }catch(Exception invalid){Toast.makeText(this,label(R.string.cab_edit_retry),Toast.LENGTH_LONG).show();}
 }
 void suggestMedicineGroup(EditText name,MedicineAppearance.State state){
  final android.os.Handler handler=new android.os.Handler(getMainLooper());final Runnable[] pending={null};
  Runnable request=()->{if(pending[0]!=null)handler.removeCallbacks(pending[0]);String query=name.getText().toString().trim();if(query.isEmpty()||state.categoryManual||!state.category.equals("unknown"))return;
   pending[0]=()->{if(!name.isAttachedToWindow())return;Context app=getApplicationContext();PACK_OCR.execute(()->{try{String category=MedicineClassification.unique(OfficialCatalog.searchName(app,query));runOnUiThread(()->{if(name.isAttachedToWindow()&&name.getText().toString().trim().equals(query))state.suggestCategory(category);});}catch(IOException|RuntimeException unavailable){}});};handler.postDelayed(pending[0],550);
  };
  name.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){} public void onTextChanged(CharSequence s,int start,int before,int count){if(state.categorySuggested&&!state.categoryManual){state.category="unknown";state.categorySuggested=false;if(state.onCategoryRefresh!=null)state.onCategoryRefresh.run();}request.run();}public void afterTextChanged(android.text.Editable s){}});name.post(request);
 }
 void editCabinetMedicine(int k){
  JSONObject medicine=stocks(this).optJSONObject(k);if(medicine==null)return;
  final String oldName=stockName(medicine),oldKey=stockKey(medicine);
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),dp(8));ScrollView sc=new ScrollView(this);sc.addView(fields);
  EditText name=field(fields,label(R.string.hp_name_31),oldName);
  int[] shape={cabinetDisplayShape(this,medicine)};boolean[] changed={false};
  MedicineAppearance.State appearance=new MedicineAppearance.State(medicine);
  add(fields,medicineVisualEditor(shape,changed,appearance,cabinetVisualForm(this,medicine)),6);
  add(fields,t(label(R.string.med_appearance_category),13,SUB,true),2);add(fields,MedicineAppearance.categoryPicker(this,appearance),8);suggestMedicineGroup(name,appearance);
  add(fields,t(label(R.string.med_appearance_group_hint),12,SUB,false),6);
  add(fields,t(label(R.string.cab_shape_hint),13,SUB,false),10);
  add(fields,t(label(R.string.cab_pack_edit_hint),13,SUB,false),8);
  AlertDialog d=formDialog().setTitle(label(R.string.cab_edit_medicine)).setView(sc).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_save_changes_117),null).create();
  final String[] confirmed={""};
  java.util.function.Consumer<Boolean> commit=new java.util.function.Consumer<Boolean>(){public void accept(Boolean photo){
   String next=name.getText().toString().trim();String key=next.toLowerCase(Locale.ROOT);
   if(next.isEmpty()||next.length()>150){name.setError(label(R.string.hp_enter_a_name_35));name.requestFocus();return;}
   JSONArray cabinet=stocks(Main.this),plan=rows(Main.this);JSONObject current=cabinet.optJSONObject(k);
   if(current==null||!oldKey.equals(stockKey(current))){Toast.makeText(Main.this,label(R.string.cab_edit_retry),Toast.LENGTH_LONG).show();return;}
   if(!oldKey.equals(key)){
    for(int j=0;j<cabinet.length();j++){JSONObject v=cabinet.optJSONObject(j);if(v!=null&&key.equals(stockKey(v))){name.setError(label(R.string.cab_name_exists));name.requestFocus();return;}}
    for(int j=0;j<plan.length();j++){JSONObject v=plan.optJSONObject(j);if(v!=null&&next.equalsIgnoreCase(v.optString("name").trim())){name.setError(label(R.string.cab_name_exists));name.requestFocus();return;}}
   }
   if(!next.equals(oldName)&&!next.equals(confirmed[0])){
    final boolean openPhoto=photo;
    showStep(d,pillDialog().setTitle(label(R.string.cab_rename_confirm)).setMessage(label(R.string.cab_rename_explain)).setNegativeButton(label(R.string.hp_cancel_13),null)
     .setPositiveButton(label(R.string.hp_save_changes_117),(q,w)->{confirmed[0]=next;accept(openPhoto);}).create());return;
   }
   try{
    for(int j=0;j<cabinet.length();j++){JSONObject v=cabinet.optJSONObject(j);if(v!=null&&oldKey.equals(stockKey(v))){v.put("name",next);if(changed[0])v.put("shape",validShape(shape[0]));appearance.writeChangedTo(v);}}
    for(int j=0;j<plan.length();j++){JSONObject v=plan.optJSONObject(j);if(v!=null&&v.optString("name").trim().equalsIgnoreCase(oldName.trim())){
     v.put("name",next);if(changed[0])v.put("shape",validShape(shape[0]));
    }}
    if(!prefs(Main.this).edit().putString("stock_public_v1",cabinet.toString()).putString("rows",plan.toString()).commit())throw new IOException();
    d.dismiss();refreshStockScreen(k);syncLive(Main.this);Toast.makeText(Main.this,label(R.string.cab_edit_saved),Toast.LENGTH_SHORT).show();
    if(photo)medicinePhoto(k);
   }catch(Exception invalid){Toast.makeText(Main.this,label(R.string.cab_edit_retry),Toast.LENGTH_LONG).show();}
  }};
  add(fields,btn(label(R.string.cab_save_choose_photo),false,()->commit.accept(true)),8);
  d.show();d.getButton(-1).setOnClickListener(v->commit.accept(false));
 }
 static final int NEW_MED=-2, LIVE_SCAN=941;
 void addStock(){addStock("");}
 void addStock(String suggested){
  scheduleFromNewPack=false;
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),0);
  ScrollView menuScroll=new ScrollView(this);menuScroll.addView(fields);
  AlertDialog d=pillDialog().setTitle(label(R.string.hp_add_a_medication_to_stock_33)).setView(menuScroll)
   .setNegativeButton(label(R.string.hp_cancel_13),null).create();
  add(fields,cabinetRoute(1,R.string.cab_scan,R.string.cab_scan_hint,()->{
   d.dismiss();startActivityForResult(new Intent(this,CodeCamera.class).putExtra("suggested",suggested),LIVE_SCAN);
  }),8);
  add(fields,cabinetRoute(2,R.string.cab_add_pack_photo,R.string.cab_add_pack_photo_hint,()->{d.dismiss();cabinetPackagePhoto(suggested);}),8);
  add(fields,cabinetRoute(0,R.string.cab_manual,R.string.cab_manual_hint,()->{
   d.dismiss();newMedicineForm(suggested,null,null,0);
  }),3);
  d.show();
 }
 View cabinetRoute(int kind,int title,int note,Runnable action){
  LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);line.setMinimumHeight(dp(76));line.setPadding(dp(12),dp(10),dp(12),dp(10));
  line.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(kind==1?HIGHLIGHT:SUR,EDGE,16),box(Color.WHITE,16)));
  View icon=new View(this){
   @Override protected void onDraw(Canvas c){
    super.onDraw(c);c.save();c.scale(getWidth()/24f,getHeight()/24f);Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    paint.setColor(MINT);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.7f);paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
    if(kind==2){c.drawRoundRect(3,6,21,19,3,3,paint);c.drawCircle(12,12.5f,3.7f,paint);c.drawLine(8,4,16,4,paint);}
    else if(kind==1){for(int x=4;x<=20;x+=4)c.drawLine(x,6,x,18,paint);c.drawLine(4,3,8,3,paint);c.drawLine(16,21,20,21,paint);}
    else{Path p=new Path();p.moveTo(5,15);p.lineTo(15,5);p.lineTo(19,9);p.lineTo(9,19);p.lineTo(4,20);p.close();c.drawPath(p,paint);c.drawLine(13,7,17,11,paint);}
    c.restore();
   }
  };
  icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);line.addView(icon,new LinearLayout.LayoutParams(dp(23),dp(23)));
  LinearLayout copy=col();copy.setPadding(dp(12),0,dp(8),0);
  add(copy,t(label(title),16,FG,true),2);add(copy,t(label(note),13,SUB,false),0);
  line.addView(copy,new LinearLayout.LayoutParams(0,-2,1));
  TextView arrow=t("›",24,MINT,false);arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);line.addView(arrow);
  line.setContentDescription(label(title)+". "+label(note));line.setFocusable(true);
  line.setOnClickListener(v->{MotionFeedback.tap(v);action.run();});rowMotion(line);return line;
 }
 void lookupCabinetCode(String suggested,PackCodes.Result codes){
  if(codes==null||codes.gtin.isEmpty()||codes.conflict){newMedicineForm(suggested,codes!=null&&!codes.conflict?codes:null,null,R.string.cab_scan_unmatched);return;}
  if(cabLookup!=null)return;
  cabLookup=new Bundle();cabLookup.putString("suggested",suggested);codes.save(cabLookup);
  packWait=processingPanel(label(R.string.cab_scan),label(R.string.stock_catalog_loading));
  final Context app=getApplicationContext();
  PACK_OCR.execute(()->{
   String[] data=null;int message=R.string.cab_scan_unknown;
   try{data=OfficialCatalog.lookup(app,Collections.singleton(codes.gtin)).get(codes.gtin);}catch(IOException error){message=R.string.stock_catalog_unavailable;}
   final String[] match=data;final int info=message;
   runOnUiThread(()->{
    if(isFinishing()||isDestroyed()||packStateSaved)return;
    cabLookup=null;if(packWait!=null){packWait.dismiss();packWait=null;}newMedicineForm(suggested,codes,match,match==null?info:R.string.cab_scan_catalog);
   });
  });
 }
 void newMedicineForm(String suggested,PackCodes.Result codes,String[] ref,int info){
  Bundle seed=new Bundle();seed.putInt("k",NEW_MED);seed.putInt("found",ref==null?-1:CatalogPack.count(ref));seed.putBoolean("scanned",true);
  seed.putString("suggested",suggested);seed.putStringArray("catalogRef",ref);seed.putInt("catalogInfo",info);if(codes!=null)codes.save(seed);
  editStock(NEW_MED,seed.getInt("found"),true,seed,0);
 }
 int stockByGtin(JSONArray stocks,String code)throws JSONException{
  if(code.isEmpty())return -1;
  for(int k=0;k<stocks.length();k++){JSONObject o=stocks.optJSONObject(k);if(o==null)continue;JSONArray all=packs(o);
   for(int j=0;j<all.length();j++)if(code.equals(all.getJSONObject(j).optString("gtin")))return k;
  }return -1;
 }
 void cabinetPackagePhoto(String suggested){
  String[] choices={label(R.string.hp_take_a_photo_133),label(R.string.hp_choose_from_gallery_134)};
  pillDialog().setTitle(label(R.string.cab_add_pack_photo)).setItems(choices,(d,i)->openCabinetImage(suggested,false,i==1))
   .setNegativeButton(label(R.string.hp_cancel_13),null).show();
 }
 void newMedicinePhotoForm(String suggested,String photo,PackCodes.Result codes,PhotoPack data){
  Bundle seed=new Bundle();seed.putInt("k",NEW_MED);seed.putInt("found",data.count);seed.putBoolean("scanned",true);
  seed.putString("suggested",suggested);seed.putString("photo",photo);seed.putStringArray("photoFields",data.fields);
  seed.putStringArray("photoLines",data.lines);seed.putInt("catalogInfo",data.lines.length==0?R.string.cab_photo_no_text:R.string.cab_photo_review);
  if(codes!=null&&!codes.conflict)codes.save(seed);editStock(NEW_MED,data.count,true,seed,0);
 }
 void fallbackCabinetCodePhoto(String suggested){fallbackCabinetCode(suggested,false);}
 void fallbackCabinetCode(String suggested,boolean gallery){openCabinetImage(suggested,true,gallery);}
 void openCabinetImage(String suggested,boolean barcodeOnly,boolean gallery){
  scanK=NEW_MED;scanPackIndex=-1;scanCodeOnly=barcodeOnly;scanSuggested=suggested;
  try{
   if(gallery){startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*"),PICK);return;}
   photoToken=UUID.randomUUID().toString();Uri uri=cameraUri(photoToken);Intent in=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
   in.putExtra(MediaStore.EXTRA_OUTPUT,uri);in.setClipData(ClipData.newRawUri(label(R.string.hp_pack_photo_139),uri));
   in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
   startActivityForResult(in,CAPTURE);
  }catch(RuntimeException failure){clearPackageScan();newMedicineForm(suggested,null,null,R.string.cab_camera_unavailable);}
 }
 static JSONObject stockData(int i,int q,int per,String start,String end,boolean on){
  JSONObject o=new JSONObject();try{return o.put("i",i).put("q",q).put("per",per).put("start",start).put("end",end).put("on",on);}catch(JSONException bad){return o;}
 }
 static DateTimeFormatter stockClock(Context c){return DateTimeFormatter.ofPattern(Copy.text(c,R.string.hp_mmm_d_at_hh_mm_36),Copy.language(c));}
 static final String STOCK_EXPIRY="local.doseclock.STOCK_EXPIRY";
 static final Pattern COUNTED_DOSE=Pattern.compile("^([1-9]\\d{0,3})\\s+(?:саше|пакетик\\p{L}*|ампул\\p{L}*|шприц\\p{L}*|суппозитор\\p{L}*|свеч\\p{L}*|пластыр\\p{L}*|sachets?|ampoules?|syringes?|suppositories|suppository|patch(?:es)?)\\.?$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
 static final Pattern UNIT_DOSE=Pattern.compile("^([1-9]\\d?)[ \\t]+(?:таблет\\p{L}*|таб\\.|капсул\\p{L}*|капс\\.|tablets?\\b|capsules?\\b)",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
 static LocalDate expiryDate(JSONObject o){
  String d=o.optString("pack_expiry");if(d.isEmpty())return LocalDate.MAX;
  return d.length()==7?YearMonth.parse(d).atEndOfMonth():LocalDate.parse(d);
 }
 static JSONArray packs(JSONObject stock)throws JSONException{
  JSONArray values=stock.optJSONArray("packs");if(values!=null)return values;
  return new JSONArray().put(new JSONObject().put("q",stock.optInt("q",-1)).put("pack",stock.optInt("pack",-1))
   .put("pack_expiry",stock.optString("pack_expiry")).put("from",stock.optString("from")));
 }
 static String packUnit(JSONObject p){String unit=p.optString("measure");return StockMeasure.measured(unit)?unit:StockMeasure.PCS;}
 static String stockUnit(JSONObject s){
  String unit=null;
  try{JSONArray a=packs(s);for(int i=0;i<a.length();i++){
   JSONObject p=a.getJSONObject(i);
   if(p.optInt("q",-1)<0&&p.optInt("pack",-1)<0&&!StockMeasure.measured(packUnit(p))&&p.optString("photo").isEmpty()&&p.optString("gtin").isEmpty()&&p.optString("pack_expiry").isEmpty())continue;
   String u=packUnit(p);if(unit!=null&&!unit.equals(u))return StockMeasure.MIXED;unit=u;
  }}catch(JSONException invalid){return StockMeasure.MIXED;}
  return unit==null?StockMeasure.PCS:unit;
 }
 static int stockDose(JSONObject row,String unit){
  String s=row.optString("dose").trim();
  if(StockMeasure.measured(unit)){int n=StockMeasure.explicit(s,unit);return n>0?n:-1;}
  if(!StockMeasure.PCS.equals(unit))return -1;
  Matcher m=UNIT_DOSE.matcher(s);if(m.find())return Integer.parseInt(m.group(1));
  m=COUNTED_DOSE.matcher(s);return m.matches()?Integer.parseInt(m.group(1)):-1;
 }
 String amountText(long n,String unit){
  String amount=StockMeasure.input(n,unit);if("ru".equals(Copy.language(this).getLanguage()))amount=amount.replace('.',',');
  return amount+" "+label(StockMeasure.ML.equals(unit)?R.string.measure_unit_ml:StockMeasure.GRAM.equals(unit)?R.string.measure_unit_g:StockMeasure.DOSES.equals(unit)?R.string.measure_unit_doses:StockMeasure.DROPS.equals(unit)?R.string.measure_unit_drops:R.string.hp_units_50).trim();
 }
 static class Batch {
  int q,index,stockIndex; final LocalDate expiry; final LocalDateTime from; final JSONObject o;
  final TreeMap<LocalDateTime,Integer> priorities=new TreeMap<>();
  Batch(JSONObject o){this.o=o;q=o.optInt(StockMeasure.measured(packUnit(o))?"measure_left":"q",-1);expiry=expiryDate(o);String f=o.optString("from");from=f.isEmpty()?null:LocalDateTime.parse(f);
   JSONObject changes=o.optJSONObject("use_priority");
   if(changes!=null)for(Iterator<String> it=changes.keys();it.hasNext();){String when=it.next();int pos=changes.optInt(when,-1);
    if(pos>=0)try{priorities.put(LocalDateTime.parse(when),pos);}catch(RuntimeException invalid){}
   }
  }
  int priority(LocalDateTime at){Map.Entry<LocalDateTime,Integer> entry=priorities.floorEntry(at);return entry==null?Integer.MAX_VALUE:entry.getValue();}
  String address(){return stockIndex+":"+index;}
  boolean usableAt(LocalDateTime at){return q>0&&from!=null&&!at.isBefore(from)&&!at.toLocalDate().isAfter(expiry);}
 }
 static List<Batch> batches(JSONObject stock)throws JSONException{
  JSONArray a=packs(stock);List<Batch> result=new ArrayList<>();
  if(a.length()>250)throw new JSONException("pack count");
  for(int j=0;j<a.length();j++){Batch b=new Batch(a.getJSONObject(j));b.index=j;b.stockIndex=stock.optInt("i",-1);result.add(b);}
  result.sort(Comparator.comparing((Batch b)->b.expiry).thenComparing(b->b.from,Comparator.nullsFirst(Comparator.naturalOrder())));
  return result;
 }
 static final class Slot {
  final int id,amount;final LocalDateTime at;
  Slot(int i,int q,LocalDateTime t){id=i;amount=q;at=t;}
 }
 static boolean spend(List<Batch> batches,Slot slot){
  long usable=0;
  for(Batch b:batches)if(b.q>0&&b.from!=null&&!slot.at.isBefore(b.from)&&!slot.at.toLocalDate().isAfter(b.expiry))usable+=b.q;
  if(usable<slot.amount)return false;
  consume(batches,slot);return true;
 }
 // Stable sort preserves the original expiry-first policy until a manual order takes effect.
 // Recording the effective time means replay/undo never moves an old debit to another pack.
 static List<Batch> orderedForUse(List<Batch> batches,LocalDateTime at){
  boolean custom=false;for(Batch b:batches)if(b.priority(at)!=Integer.MAX_VALUE){custom=true;break;}
  if(!custom)return batches;
  ArrayList<Batch> ordered=new ArrayList<>(batches);
  ordered.sort(Comparator.comparingInt(b->b.priority(at)));return ordered;
 }
 static void consume(List<Batch> batches,Slot slot){
  int n=slot.amount;
  for(Batch b:orderedForUse(batches,slot.at))if(b.usableAt(slot.at)){int use=Math.min(n,b.q);b.q-=use;n-=use;if(n==0)break;}
 }
 static class StockForecast {
  LocalDateTime last,missing; LocalDate through; long left,available,shortage; String unit=StockMeasure.PCS; boolean finished,courseBound,approximate;
 }
 static boolean sameName(JSONObject s,JSONObject row){return stockName(s).trim().equalsIgnoreCase(row.optString("name").trim());}
 static JSONObject matchRow(Context c,JSONObject stock){
  JSONArray rows=rows(c);JSONObject matched=null;String sig=null;String unit=stockUnit(stock);
  for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r==null||!r.optBoolean("on")||!sameName(stock,r))continue;
   if(stockDose(r,unit)<1)return null;
   if(StockMeasure.measured(unit)){matched=r;continue;}
   Matcher m=UNIT_DOSE.matcher(r.optString("dose").trim());if(!m.find()){
    Matcher exact=COUNTED_DOSE.matcher(r.optString("dose"));if(!exact.matches())return null;
    String key=exact.group().substring(exact.end(1)).trim().toLowerCase(Locale.ROOT);
    if(sig!=null&&!sig.equals(key))return null;sig=key;matched=r;continue;
   }
   String dose=r.optString("dose").trim(), key=(m.group().toLowerCase(Locale.ROOT).contains("капс")||m.group().toLowerCase(Locale.ROOT).contains("caps"))?"capsule":"tablet";
   key+=dose.substring(m.end()).replaceAll("[\\s·]","").toLowerCase(Locale.ROOT);
   if(sig!=null&&!sig.equals(key))return null;sig=key;matched=r;
  }return matched;
 }
 // Pack quantities are checkpoints. A mark spends stock only after its checkpoint;
 // removing the mark restores the corresponding stock without modifying the checkpoint.
 static String markTime(String key){return "stock_at_"+key;}
 static LocalDateTime takenAt(Map<String,?> prefs,String key,LocalDateTime planned){
  Object saved=prefs.get(markTime(key));
  if(saved instanceof String)try{return LocalDateTime.parse((String)saved);}catch(RuntimeException invalid){}
  return planned;
 }
 static List<Batch> actualStock(Context c,JSONObject stock,LocalDateTime now)throws JSONException{
  JSONArray inventory=stocks(c);List<Batch> lot=new ArrayList<>();String medicineKey=stockKey(stock);
  for(int i=0;i<inventory.length();i++){JSONObject item=inventory.optJSONObject(i);
   if(item!=null&&stockKey(item).equals(medicineKey))lot.addAll(batches(item));
  }
  lot.sort(Comparator.comparing((Batch b)->b.expiry).thenComparing(b->b.from,Comparator.nullsFirst(Comparator.naturalOrder())));

  String unit=stockUnit(stock);
  if(lot.stream().anyMatch(b->!packUnit(b.o).equals(unit)))return lot;
  boolean activeMatch=matchRow(c,stock)!=null;
  JSONArray plan=rows(c);Map<Integer,JSONObject> byId=new HashMap<>();
  for(int i=0;i<plan.length();i++){JSONObject r=plan.optJSONObject(i);if(r!=null&&sameName(stock,r)&&(activeMatch||archived(r)))byId.put(r.optInt("id"),r);}
  Map<String,?> ledger=prefs(c).getAll();ArrayList<Slot> used=new ArrayList<>();
  for(Map.Entry<String,?> e:ledger.entrySet()){
   String key=e.getKey();if(!Boolean.TRUE.equals(e.getValue())||!markKey(key))continue;
   try{
    int split=key.lastIndexOf('_'),id=Integer.parseInt(key.substring(6,split));
    LocalDate day=LocalDate.parse(key.substring(split+1));JSONObject r=byId.get(id);
    if(r==null||day.isAfter(now.toLocalDate()))continue;
    int qty=quickIntake(r)?(unit.equals(r.optString("quick_unit"))?r.optInt("quick_qty",-1):-1):stockDose(r,unit);
    if(qty<1||qty>StockMeasure.max(unit))continue;
    LocalDateTime planned=day.atTime(LocalTime.parse(r.optString("time")));
    used.add(new Slot(id,qty,takenAt(ledger,key,planned)));
   }catch(RuntimeException invalid){}
  }
  used.sort(Comparator.comparing((Slot s)->s.at).thenComparingInt(s->s.id));
  for(Slot slot:used)consume(lot,slot);
  return lot;
 }
 static int packRemaining(Context c,JSONObject stock,int index,int fallback){
  try{for(Batch b:actualStock(c,stock,LocalDateTime.now()))if(b.stockIndex==stock.optInt("i",-1)&&b.index==index)return b.q;}catch(Exception invalid){}
  return fallback;
 }
 static StockForecast precise(Context c,JSONObject stock){
  try{
   if(matchRow(c,stock)==null)return null;
   String unit=stockUnit(stock);
   LocalDateTime now=LocalDateTime.now();List<Batch> batches=actualStock(c,stock,now);
   for(Batch b:batches)if(b.q<0||b.from==null||!packUnit(b.o).equals(unit))return null;
   JSONArray a=rows(c); List<JSONObject> schedule=new ArrayList<>(); LocalDate through=null;boolean unbounded=false;
   for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o==null||!o.optBoolean("on")||!sameName(stock,o))continue;schedule.add(o);
    String date=o.optString("end");if(date.isEmpty())unbounded=true;else{LocalDate e=LocalDate.parse(date);if(through==null||e.isAfter(through))through=e;}
   }
   schedule.sort(Comparator.comparing(o->LocalTime.parse(o.optString("time"))));
   StockForecast f=new StockForecast();f.courseBound=!unbounded;f.through=through;f.unit=unit;f.approximate=batches.stream().anyMatch(b->b.o.optBoolean("measure_estimate"));
   for(Batch b:batches)if(!now.toLocalDate().isAfter(b.expiry))f.available+=b.q;
   LocalDateTime cutoff=now.withSecond(0).withNano(0);
   for(LocalDate day=now.toLocalDate();!day.isAfter(now.toLocalDate().plusDays(3660));day=day.plusDays(1)){
    if(!unbounded&&through!=null&&day.isAfter(through)){
     f.left=0;for(Batch b:batches)if(!now.toLocalDate().isAfter(b.expiry)&&!through.isAfter(b.expiry))f.left+=b.q;
     f.finished=f.missing==null;return f;}
    ArrayList<Slot> next=new ArrayList<>();
    for(JSONObject r:schedule){
     if(!applies(r,day))continue;LocalDateTime at=day.atTime(LocalTime.parse(r.optString("time")));if(at.isBefore(cutoff))continue;
     int amount=stockDose(r,unit);if(amount<1)return null;
     Slot slot=new Slot(r.optInt("id"),amount,at);
     if(!prefs(c).getBoolean(mark(slot.id,day),false))next.add(slot);
    }
    for(Slot slot:next){if(!spend(batches,slot)){
     if(f.missing==null){f.missing=slot.at;for(Batch b:batches)if(!slot.at.isBefore(b.from)&&!day.isAfter(b.expiry))f.left+=b.q;}
     if(unbounded)return f;
     long available=0;for(Batch b:batches)if(b.usableAt(slot.at))available+=b.q;
     consume(batches,slot);
     f.shortage+=slot.amount-available;
    }else if(f.missing==null)f.last=slot.at;}

   }
  }catch(Exception invalid){}
  return null;
 }
 static long stockSignal(StockForecast f){
  if(f==null||f.finished||f.missing==null||f.approximate)return -1;
  return f.last==null?0:f.last.atZone(ZoneId.systemDefault()).toInstant().minus(Duration.ofHours(24)).toEpochMilli();
 }
 static String stockMark(int k,StockForecast f){return "stock_auto_"+k+"_"+f.missing;}
 static String expiryMark(int k,Batch b){return "expiry_"+k+"_"+b.o.optString("batch_id","original")+"_"+b.expiry;}
 static Batch nextExpiry(Context c,int k,JSONObject o){
  try{for(Batch b:batches(o))if(!b.expiry.equals(LocalDate.MAX)&&!prefs(c).getBoolean(expiryMark(k,b),false))return b;}catch(Exception invalid){}
  return null;
 }
 static long expiresAt(Batch b){return b.expiry.plusDays(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();}
 static void armStock(Context c,AlarmManager m,int id,String type,long when){
  m.cancel(alarm(c,id,type,0));if(when<0)return;when=Math.max(when,System.currentTimeMillis()+2500);
  try{m.setAlarmClock(new AlarmManager.AlarmClockInfo(when,opening(c)),alarm(c,id,type,when));}catch(SecurityException ignored){}
 }
 static void syncStock(Context c){
  JSONArray a=stocks(c);AlarmManager m=(AlarmManager)c.getSystemService(ALARM_SERVICE);
  boolean enabled=delivery(c)&&allowed(c)&&notifyAllowed(c);
  for(int i=0;i<a.length();i++){JSONObject o=a.optJSONObject(i);if(o==null)continue;
   StockForecast f=enabled&&firstStock(a,i)?precise(c,o):null;long when=stockSignal(f);
   armStock(c,m,90000+i,STOCK,when>=0&&!prefs(c).getBoolean(stockMark(i,f),false)?when:-1);
   Batch exp=enabled?nextExpiry(c,i,o):null;armStock(c,m,93000+i,STOCK_EXPIRY,exp==null?-1:expiresAt(exp));
  }
 }
 static void postStock(Context c,int id){
  int k=id-90000;if(k<0)return;JSONArray stock=stocks(c);if(!firstStock(stock,k))return;JSONObject o=stock.optJSONObject(k);if(o==null||!delivery(c)||!notifyAllowed(c))return;
  StockForecast f=precise(c,o);long expected=stockSignal(f);
  if(expected<0||System.currentTimeMillis()+1000<expected||prefs(c).getBoolean(stockMark(k,f),false))return;
  post(c,id,Copy.text(c,R.string.hp_running_low_39)+stockName(o),f.last==null?Copy.text(c,R.string.hp_not_enough_for_the_next_full_dose_40):Copy.text(c,R.string.hp_last_full_dose_41)+f.last.format(stockClock(c))+".");prefs(c).edit().putBoolean(stockMark(k,f),true).commit();
 }
 static void postExpiry(Context c,int id){
  int k=id-93000;if(k<0)return;JSONObject o=stocks(c).optJSONObject(k);if(o==null||!delivery(c)||!notifyAllowed(c))return;
  Batch b=nextExpiry(c,k,o);if(b==null||System.currentTimeMillis()<expiresAt(b))return;
  post(c,id,Copy.text(c,R.string.hp_pack_expired_42),Copy.text(c,R.string.hp_pack_43)+stockName(o)+Copy.text(c,R.string.hp_it_no_longer_counts_toward_your_stock_44),true);
  prefs(c).edit().putBoolean(expiryMark(k,b),true).commit();syncStock(c);
 }
 static boolean hasCurrentPlan(Context c,String name){
  JSONArray plan=rows(c);LocalDate today=LocalDate.now();
  for(int j=0;j<plan.length();j++){
   JSONObject r=plan.optJSONObject(j);if(r==null||!r.optBoolean("on")||!r.optString("name").trim().equalsIgnoreCase(name.trim()))continue;
   try{if(r.optString("end").isEmpty()||!LocalDate.parse(r.optString("end")).isBefore(today))return true;}catch(RuntimeException invalid){}
  }
  return false;
 }
 String stockCount(JSONObject o){
  try{long count=0;boolean estimated=false;LocalDateTime now=LocalDateTime.now();String unit=stockUnit(o);
   for(Batch b:actualStock(this,o,now)){if(now.toLocalDate().isAfter(b.expiry))continue;if(!unit.equals(packUnit(b.o)))return label(R.string.measure_mixed);if(b.q<0)return label(StockMeasure.measured(unit)?R.string.measure_unknown:R.string.hp_stock_not_entered_52);estimated|=b.o.optBoolean("measure_estimate");count+=b.q;}
   return StockMeasure.measured(unit)?getString(estimated?R.string.measure_now_approx:R.string.measure_now,amountText(count,unit)):getString(R.string.stock_now,count);
  }catch(Exception invalid){return label(R.string.hp_stock_not_entered_52);}
 }
 String courseResult(StockForecast f){
  if(f.courseBound){
   if(f.shortage>0)return StockMeasure.measured(f.unit)?getString(R.string.measure_need,amountText(f.shortage,f.unit)):getString(R.string.course_need,f.shortage);
   if(f.left==0)return label(R.string.course_exact);
   return StockMeasure.measured(f.unit)?getString(R.string.measure_extra,amountText(f.left,f.unit)):getString(R.string.course_extra,f.left);
  }
  return label(R.string.course_date_missing);
 }
 void stockSummary(LinearLayout card,JSONObject o){
  add(card,t(stockCount(o),15,FG,true),4);
  if(!hasCurrentPlan(this,stockName(o)))return;
  StockForecast f=precise(this,o);
  if(f==null){add(card,t(label(StockMeasure.measured(stockUnit(o))?R.string.measure_dose_label:R.string.stock_review),13,SUB,false),3);return;}
  if(f.approximate)add(card,t(label(R.string.measure_estimate_info),13,SUB,false),4);
  if(f.courseBound)add(card,t(courseResult(f),15,f.shortage>0||f.missing!=null?WARN:FG,true),3);
  else if(f.last!=null)add(card,t(getString(R.string.stock_until_dose,f.last.format(stockClock(this))),15,FG,true),3);
  if(f.missing!=null)add(card,t(getString(R.string.stock_next_missing,f.missing.format(stockClock(this))),13,f.courseBound&&f.shortage>0||!f.missing.isAfter(LocalDateTime.now().plusHours(24))?WARN:SUB,false),2);
  if(f.courseBound&&f.last!=null&&f.missing!=null)add(card,t(label(R.string.hp_last_full_dose_41)+f.last.format(stockClock(this)),13,SUB,false),2);
 }
 LinearLayout cabinetCard(){
  LinearLayout p=col();p.setBackground(framed(SUR,EDGE,20));p.setPadding(dp(16),dp(14),dp(16),dp(14));return p;
 }
 void closeStockDetail(){View previous=currentPageView();detailStock=-1;recapOpen=false;packExpansion.clear();draw();restoreScroll(listY);animatePageChange(previous,-1,false);}
 private boolean hasNestedScreen(){return stockTab&&(recapOpen||detailStock>=0&&stocks(this).optJSONObject(detailStock)!=null);}
 @Override public void onBackPressed(){if(hasNestedScreen()){closeStockDetail();return;}super.onBackPressed();}
 private Api33Back systemBack;
 private void syncSystemBack(){
  if(Build.VERSION.SDK_INT<33)return;
  boolean nested=hasNestedScreen();
  if(nested&&systemBack==null)systemBack=new Api33Back(this);
  else if(!nested&&systemBack!=null){systemBack.clear();systemBack=null;}
 }
 // Register only on the nested screen. At the root, Android owns Back and its home animation.
 @android.annotation.TargetApi(33)
 private static final class Api33Back {
  private final android.window.OnBackInvokedDispatcher dispatcher;
  private final android.window.OnBackInvokedCallback callback;
  Api33Back(Main activity){
   dispatcher=activity.getOnBackInvokedDispatcher();
   callback=()->{if(activity.hasNestedScreen())activity.closeStockDetail();};
   dispatcher.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT,callback);
  }
  void clear(){dispatcher.unregisterOnBackInvokedCallback(callback);}
 }
 String recapNumber(java.math.BigDecimal value){
  java.text.NumberFormat f=java.text.NumberFormat.getNumberInstance(Copy.language(this));f.setMaximumFractionDigits(3);return f.format(value);
 }
 String recapNumber(long value){return recapNumber(java.math.BigDecimal.valueOf(value));}
 String recapAmount(java.math.BigDecimal qty,String unit){
  String unitLabel=label(StockMeasure.ML.equals(unit)?R.string.measure_unit_ml:StockMeasure.GRAM.equals(unit)?R.string.measure_unit_g:StockMeasure.DOSES.equals(unit)?R.string.measure_unit_doses:StockMeasure.DROPS.equals(unit)?R.string.measure_unit_drops:R.string.hp_units_50).trim();
  return recapNumber(qty)+" "+unitLabel;
 }
 String recapSpending(Map<String,java.math.BigDecimal> values){
  ArrayList<String> parts=new ArrayList<>();for(Map.Entry<String,java.math.BigDecimal> e:values.entrySet())parts.add(recapNumber(e.getValue())+" "+e.getKey());return android.text.TextUtils.join(" · ",parts);
 }
 void recapRow(LinearLayout card,String name,String value,boolean privacy){
  LinearLayout line=row();line.setGravity(Gravity.TOP);TextView title=privacy?privateText(name,14,FG,false):t(name,14,FG,false);
  line.addView(title,new LinearLayout.LayoutParams(0,-2,1.1f));TextView amount=t(value,14,MINT,true);amount.setGravity(Gravity.END);amount.setPadding(dp(8),0,0,0);line.addView(amount,new LinearLayout.LayoutParams(0,-2,1));add(card,line,8);
 }
 void recapHeading(LinearLayout card,int title){add(card,t(label(title),17,FG,true),9);}
 String recapTally(MedicineRecap.Tally entry){
  ArrayList<String> values=new ArrayList<>();values.add(getString(R.string.recap_intake_count,entry.intakes));
  for(Map.Entry<String,java.math.BigDecimal> e:entry.amounts.entrySet())values.add(recapAmount(e.getValue(),e.getKey()));
  return android.text.TextUtils.join(" · ",values);
 }
 void drawMedicineRecap(){
  LocalDate today=LocalDate.now();LinearLayout header=row();header.setGravity(Gravity.CENTER_VERTICAL);
  LinearLayout.LayoutParams backParams=new LinearLayout.LayoutParams(dp(48),dp(48));backParams.setMarginStart(-dp(10));header.addView(stockBackIcon(),backParams);
  header.addView(t(label(R.string.recap_title),25,FG,true),new LinearLayout.LayoutParams(0,-2,1));add(page,header,8);
  LinearLayout years=row();TextView prev=btn("‹",false,()->{recapYear=Math.max(1900,recapYear-1);draw();});prev.setContentDescription(label(R.string.recap_prev_year));
  years.addView(prev,new LinearLayout.LayoutParams(dp(48),dp(48)));TextView year=t(String.valueOf(recapYear),23,FG,true);year.setGravity(Gravity.CENTER);if(Build.VERSION.SDK_INT>=28)year.setAccessibilityHeading(true);year.setMinHeight(dp(48));years.addView(year,new LinearLayout.LayoutParams(0,-2,1));
  TextView next=btn("›",false,()->{recapYear=Math.min(today.getYear(),recapYear+1);draw();});next.setContentDescription(label(R.string.recap_next_year));next.setEnabled(recapYear<today.getYear());if(!next.isEnabled())next.setAlpha(.45f);years.addView(next,new LinearLayout.LayoutParams(dp(48),dp(48)));add(page,years,10);
  JSONArray events=recapRecords(this,false);try{events=MedicineRecap.legacySnapshots(rows(this),prefs(this).getAll(),events);}catch(JSONException invalid){}
  MedicineRecap.Summary data=MedicineRecap.summarize(recapYear,today,events,recapRecords(this,true));MedicineRecap.Period total=data.total;
  LinearLayout hero=cabinetCard();hero.setBackground(framed(HIGHLIGHT,EDGE,20));recapHeading(hero,R.string.recap_year_title);
  add(hero,t(recapNumber(total.intakes),43,MINT,true),1);add(hero,t(label(R.string.recap_recorded_intakes),16,FG,true),9);
  recapRow(hero,label(R.string.recap_distinct_medicines),recapNumber(total.distinctMedicines()),false);
  recapRow(hero,label(R.string.recap_tablets),recapNumber(total.tabletUnits),false);recapRow(hero,label(R.string.recap_capsules),recapNumber(total.capsuleUnits),false);
  if(total.intakes==0)add(hero,t(label(R.string.recap_no_intakes),13,SUB,false),5);
  else if(total.legacyIntakes>0||total.unknownQuantityIntakes>0)add(hero,t(getString(R.string.recap_legacy_note,total.legacyIntakes,total.unknownQuantityIntakes),13,SUB,false),5);
  add(page,hero,10);
  LinearLayout inventory=cabinetCard();recapHeading(inventory,R.string.recap_cabinet_now);
  JSONArray cupboard=stocks(this);Set<String> medicines=new HashSet<>();long knownTablets=0,knownCapsules=0;int unknownPacks=0,packCount=0;LocalDateTime now=LocalDateTime.now();
  for(int j=0;j<cupboard.length();j++){JSONObject med=cupboard.optJSONObject(j);if(med==null||stockKey(med).isEmpty()||!medicines.add(stockKey(med)))continue;
   try{String form=knownMedicineForm(med,new JSONObject());for(Batch b:actualStock(this,med,now)){
    if(today.isAfter(b.expiry))continue;packCount++;if(b.q<0){unknownPacks++;continue;}if(!StockMeasure.PCS.equals(packUnit(b.o)))continue;
    if(form.equals("tablet"))knownTablets+=b.q;else if(form.equals("capsule"))knownCapsules+=b.q;
   }}catch(Exception invalid){}
  }
  recapRow(inventory,label(R.string.recap_distinct_medicines),recapNumber(medicines.size()),false);recapRow(inventory,label(R.string.recap_packs_now),recapNumber(packCount),false);
  recapRow(inventory,label(R.string.recap_tablets),recapNumber(knownTablets),false);recapRow(inventory,label(R.string.recap_capsules),recapNumber(knownCapsules),false);
  if(unknownPacks>0)add(inventory,t(getString(R.string.recap_unknown_packs,unknownPacks),12,SUB,false),5);add(page,inventory,10);
  if(total.tabletUnits.signum()>0){
   LinearLayout shapes=cabinetCard();recapHeading(shapes,R.string.recap_geometry);
   recapRow(shapes,label(R.string.recap_round),recapNumber(total.roundTablets),false);recapRow(shapes,label(R.string.recap_oval),recapNumber(total.ovalTablets),false);recapRow(shapes,label(R.string.recap_other_shape),recapNumber(total.otherTablets),false);if(total.unknownShapeTablets.signum()>0)recapRow(shapes,label(R.string.recap_unknown_shape),recapNumber(total.unknownShapeTablets),false);
   if(total.roundTablets.signum()>0&&total.ovalTablets.signum()>0){String fun=total.roundTablets.compareTo(total.ovalTablets)>0?label(R.string.recap_round_wins):total.roundTablets.compareTo(total.ovalTablets)<0?label(R.string.recap_oval_wins):label(R.string.recap_shape_tie);add(shapes,t(fun,14,MINT,true),4);}
   add(page,shapes,10);
  }
  String mostColor="";java.math.BigDecimal best=java.math.BigDecimal.ZERO;boolean tie=false;
  LinearLayout colors=cabinetCard();recapHeading(colors,R.string.recap_colors);
  ArrayList<Map.Entry<String,MedicineRecap.Tally>> ranked=new ArrayList<>(total.colors.entrySet());ranked.sort((a,b)->b.getValue().amount("pcs").compareTo(a.getValue().amount("pcs")));
  for(Map.Entry<String,MedicineRecap.Tally> entry:ranked){String code=entry.getKey();if(code.equals("unknown"))continue;java.math.BigDecimal qty=entry.getValue().amount("pcs");if(qty.signum()==0)continue;
   LinearLayout line=row();line.setGravity(Gravity.CENTER_VERTICAL);View dot=new View(this);dot.setBackground(framed(MedicineAppearance.colorArgb(code,MINT),EDGE,100));LinearLayout.LayoutParams circle=new LinearLayout.LayoutParams(dp(24),dp(24));circle.setMarginEnd(dp(8));line.addView(dot,circle);line.addView(t(MedicineAppearance.colorLabel(this,code),14,FG,false),new LinearLayout.LayoutParams(0,-2,1));line.addView(t(recapNumber(qty),14,MINT,true));add(colors,line,8);
   int cmp=qty.compareTo(best);if(cmp>0){best=qty;mostColor=code;tie=false;}else if(cmp==0)tie=true;
  }
  if(best.signum()>0){if(!tie)add(colors,t(getString(R.string.recap_color_of_year,MedicineAppearance.colorLabel(this,mostColor)),15,MINT,true),4);add(page,colors,10);}
  if(!total.forms.isEmpty()){
   LinearLayout forms=cabinetCard();recapHeading(forms,R.string.recap_forms);
   for(Map.Entry<String,MedicineRecap.Tally> entry:total.forms.entrySet())recapRow(forms,MedicineAppearance.formLabel(this,entry.getKey()),recapTally(entry.getValue()),false);
   add(page,forms,10);
  }
  if(!total.categories.isEmpty()){
   LinearLayout categories=cabinetCard();recapHeading(categories,R.string.recap_categories);
   ArrayList<Map.Entry<String,MedicineRecap.Tally>> groups=new ArrayList<>(total.categories.entrySet());groups.sort(Comparator.comparingInt((Map.Entry<String,MedicineRecap.Tally> e)->e.getValue().intakes).reversed());
   for(Map.Entry<String,MedicineRecap.Tally> e:groups)recapRow(categories,MedicineAppearance.categoryLabel(this,e.getKey()),getString(R.string.recap_intake_count,e.getValue().intakes),false);
   add(page,categories,10);
  }
  if(!total.medicines.isEmpty()){
   LinearLayout meds=cabinetCard();recapHeading(meds,R.string.recap_medicines);ArrayList<Map.Entry<String,MedicineRecap.Tally>> sorted=new ArrayList<>(total.medicines.entrySet());sorted.sort(Comparator.comparingInt((Map.Entry<String,MedicineRecap.Tally> e)->e.getValue().intakes).reversed());
   for(Map.Entry<String,MedicineRecap.Tally> e:sorted)recapRow(meds,e.getKey(),recapTally(e.getValue()),true);
   add(page,meds,10);
  }
  LinearLayout expenses=cabinetCard();recapHeading(expenses,R.string.recap_expenses);
  if(total.spending.isEmpty())add(expenses,t(label(R.string.recap_no_expenses),14,SUB,false),5);
  else{add(expenses,t(recapSpending(total.spending),27,MINT,true),4);add(expenses,t(getString(R.string.recap_purchases_count,total.purchases),13,SUB,false),5);}
  add(expenses,t(label(R.string.recap_spending_note),12,SUB,false),5);
  add(page,expenses,10);
  LinearLayout months=cabinetCard();recapHeading(months,R.string.recap_months);int last=recapYear==today.getYear()?today.getMonthValue():12;
  for(int m=1;m<=last;m++){
   MedicineRecap.Period value=data.month(m);String month=java.time.Month.of(m).getDisplayName(java.time.format.TextStyle.FULL_STANDALONE,Copy.language(this));String count=getString(R.string.recap_intake_count,value.intakes);
   recapRow(months,month,count+(value.spending.isEmpty()?"":"\n"+recapSpending(value.spending)),false);
  }
  add(page,months,10);add(page,t(label(R.string.recap_local_note),12,SUB,false),8);
 }
 void drawStock(){
  if(recapOpen){drawMedicineRecap();return;}
  JSONArray a=stocks(this);
  if(detailStock>=0){JSONObject o=a.optJSONObject(detailStock);if(o!=null){drawStockDetail(detailStock,o);return;}detailStock=-1;}
  add(page,t(label(R.string.hp_my_medicine_cabinet_45),24,FG,true),10);
  add(page,btn(label(R.string.hp_add_medication_47),true,this::addStock),8);
  LinearLayout reports=adaptiveActions();TextView report=entryAction(label(R.string.hp_prescription_report_48),14,this::documentOptions);report.setGravity(Gravity.CENTER);putAction(reports,report,0);
  TextView stats=entryAction(label(R.string.recap_title),14,()->{View previous=currentPageView();listY=scrollY();recapOpen=true;recapYear=LocalDate.now().getYear();draw();animatePageChange(previous,1,false);});stats.setGravity(Gravity.CENTER);putAction(reports,stats,8);add(page,reports,8);
  Set<String> seen=new HashSet<>();
  for(int i=0;i<a.length();i++){final int k=i;JSONObject o=a.optJSONObject(i);if(o==null)continue;
   String name=stockName(o);if(!seen.add(stockKey(o)))continue;
   LinearLayout p=cabinetCard();
   LinearLayout top=row();String visualForm=cabinetVisualForm(this,o);
   View symbol=new Pill(cabinetDisplayShape(this,o),MedicineAppearance.color(o),visualForm,MedicineAppearance.bottleColor(o));
   LinearLayout.LayoutParams symbolSize=new LinearLayout.LayoutParams(dp(48),dp(48));symbolSize.setMarginEnd(dp(12));top.addView(symbol,symbolSize);
   LinearLayout words=col();TextView title=t(name,18,FG,true);add(words,title,4);
   boolean large=tightActions();if(!large)stockSummary(words,o);top.addView(words,new LinearLayout.LayoutParams(0,-2,1));
   ImageView arrow=pillChevron(false);top.addView(arrow,new LinearLayout.LayoutParams(dp(28),dp(32)));add(p,top,0);
   if(large){LinearLayout summary=col();summary.setPadding(0,dp(6),0,0);stockSummary(summary,o);add(p,summary,0);}
   p.setMinimumHeight(dp(64));p.setFocusable(true);p.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(SUR,EDGE,20),box(Color.WHITE,20)));
   p.setOnClickListener(v->{MotionFeedback.tap(v);View previous=currentPageView();listY=scrollY();packExpansion.clear();detailStock=k;draw();animatePageChange(previous,1,false);});
   rowMotion(p);add(page,p,9);
  }
  JSONArray plan=rows(this);
  for(int i=0;i<plan.length();i++){JSONObject r=plan.optJSONObject(i);if(r==null||!r.optBoolean("on"))continue;
   String name=r.optString("name").trim();if(name.isEmpty()||!hasCurrentPlan(this,name)||!seen.add(name.toLowerCase(Locale.ROOT)))continue;
   LinearLayout p=cabinetCard();add(p,t(name,19,FG,true),5);
   add(p,t(label(R.string.hp_stock_not_entered_52),14,SUB,false),3);
   add(p,btn(label(R.string.hp_add_medication_47),false,()->addStock(name)),0);add(page,p,9);
  }
  LinearLayout transfer=adaptiveActions();
  putAction(transfer,btn(label(R.string.cab_import),false,this::pickCabinetImport),0);
  putAction(transfer,btn(label(R.string.cab_export_short),false,()->pillDialog().setTitle(label(R.string.cab_export))
   .setItems(new String[]{label(R.string.cab_export_json),label(R.string.cab_export_zip)},(d,i)->cabinetExportPicker(i==1))
   .setNegativeButton(label(R.string.hp_cancel_13),null).show()),8);
  add(page,transfer,10);
 }
 static final String[] PROFILE_KEYS={"trade","strength","form","maker","volume"};
 static final int[] PROFILE_LABELS={R.string.pack_trade,R.string.pack_strength,R.string.pack_form,R.string.pack_manufacturer,R.string.cab_volume};
 static final class CatalogDiff {
  final String key,previous,official;final int title;final boolean replace;
  CatalogDiff(String k,int t,String p,String o,boolean safe){key=k;title=t;previous=p;official=o;replace=safe;}
 }
 static String compareField(String s){return s.trim().replaceAll("[\\p{Z}\\s]+"," ").toLowerCase(Locale.ROOT).replace('ё','е');}
 List<CatalogDiff> calcDiffs(JSONObject item,JSONObject pack,String[] ref){
  List<CatalogDiff> result=new ArrayList<>();JSONObject own=pack.optJSONObject("product_profile");
  String[] source={ref[0],ref[2],ref[3],ref[4],CatalogPack.volume(ref)};
  for(int i=0;i<PROFILE_KEYS.length;i++){
   String previous=own==null?"":own.optString(PROFILE_KEYS[i]),official=source[i];
   if(previous.isEmpty()&&i==0)previous=stockName(item);
   if(!official.isEmpty()&&!compareField(previous).equals(compareField(official)))
    result.add(new CatalogDiff(PROFILE_KEYS[i],PROFILE_LABELS[i],previous,official,true));
  }
  int full=CatalogPack.count(ref);int saved=pack.optInt("pack",-1);
  if(!StockMeasure.measured(packUnit(pack))&&full>0&&saved!=full)result.add(new CatalogDiff("pack",R.string.hp_units_in_a_full_pack_106,saved<0?"":Integer.toString(saved),Integer.toString(full),pack.optInt("q",-1)<=full));
  return result;
 }
 void appendReview(LinearLayout host,int k,JSONObject item,int packIndex,String gtin,String[] official){
  try{JSONArray a=packs(item);for(int i=0;i<a.length();i++){
   final int index=i;JSONObject pack=a.getJSONObject(i);if(i!=packIndex||!gtin.equals(pack.optString("gtin")))continue;
   List<CatalogDiff> differences=calcDiffs(item,pack,official);
   if(differences.isEmpty()){add(host,t(getString(R.string.catalog_match_pack,i+1),13,MINT,true),8);continue;}
   LinearLayout block=col();block.setPadding(dp(10),dp(8),dp(10),dp(8));block.setBackground(framed(SOFT,EDGE,13));
   add(block,t(getString(R.string.catalog_compare_pack,i+1),15,FG,true),5);
   boolean offered=false;
   for(CatalogDiff d:differences){
    add(block,t(label(d.title),13,FG,true),2);
    add(block,t(getString(R.string.catalog_before,d.previous.isEmpty()?label(R.string.catalog_not_entered):d.previous),13,SUB,false),2);
    add(block,t(getString(R.string.catalog_official,d.official),13,FG,false),4);
    if(!d.replace)add(block,t(label(R.string.catalog_check_size),13,WARN,false),4);else offered=true;
   }
   if(offered)add(block,packAction(label(R.string.catalog_choose_changes),MINT,()->reviewCatalog(k,index,gtin,pack.toString(),differences)),0);
   add(host,block,8);
  }}catch(JSONException invalid){}
 }
 void reviewCatalog(int k,int index,String gtin,String oldPack,List<CatalogDiff> differences){
  LinearLayout fields=col();fields.setPadding(dp(16),dp(8),dp(16),dp(8));ScrollView sc=new ScrollView(this);sc.addView(fields);
  add(fields,t(label(R.string.catalog_confirm_scope),14,SUB,false),10);
  ArrayList<CheckBox> selections=new ArrayList<>();ArrayList<CatalogDiff> offered=new ArrayList<>();
  for(CatalogDiff diff:differences){
   if(!diff.replace)continue;CheckBox b=new CheckBox(this);b.setMinHeight(dp(48));b.setTextColor(FG);
   b.setText(label(diff.title)+"\n"+(diff.previous.isEmpty()?label(R.string.catalog_not_entered):diff.previous)+" → "+diff.official);add(fields,b,4);
   selections.add(b);offered.add(diff);
  }
  AlertDialog d=pillDialog().setTitle(label(R.string.catalog_choose_changes)).setView(sc)
    .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.catalog_accept_selected),null).create();d.show();
  d.getButton(-1).setEnabled(false);
  for(CheckBox cb:selections)cb.setOnCheckedChangeListener((v,isChecked)->{
   boolean enabled=false;for(CheckBox choice:selections)enabled|=choice.isChecked();d.getButton(-1).setEnabled(enabled);
  });
  d.getButton(-1).setOnClickListener(v->{
   try{
    JSONArray stock=stocks(this);JSONObject item=stock.getJSONObject(k);JSONArray list=packs(item);JSONObject pack=list.getJSONObject(index);
    if(!gtin.equals(pack.optString("gtin"))||!oldPack.equals(pack.toString()))throw new JSONException("pack changed");
    JSONObject local=pack.optJSONObject("product_profile");if(local==null)local=new JSONObject();
    for(int i=0;i<offered.size();i++)if(selections.get(i).isChecked()){
     CatalogDiff diff=offered.get(i);
     if("pack".equals(diff.key)){int n=Integer.parseInt(diff.official);if(pack.optInt("q",-1)>n)throw new JSONException("pack count");pack.put("pack",n);}
     else local.put(diff.key,diff.official);
    }
    if(local.length()>0)pack.put("product_profile",local);
    recountStock(item,list);
    if(!prefs(this).edit().putString("stock_public_v1",stock.toString()).commit())throw new IOException();
    int y=scrollY();d.dismiss();draw();restoreScroll(y);
   }catch(Exception changed){d.dismiss();Toast.makeText(this,label(R.string.catalog_pack_changed),Toast.LENGTH_LONG).show();}
  });
 }
 void openCatalogSettings(){
  final int[] days={7,30,0};int selected=0;for(int j=0;j<days.length;j++)if(CatalogUpdate.days(this)==days[j])selected=j;
  LinearLayout panel=col();panel.setPadding(dp(20),dp(8),dp(20),dp(8));
  add(panel,t(getString(R.string.catalog_snapshot,CatalogUpdate.date(this)),15,FG,true),5);
  TextView info=t("",13,SUB,false);add(panel,info,5);
  add(panel,t(label(R.string.catalog_network_scope),13,SUB,false),12);
  RadioGroup options=new RadioGroup(this);options.setOrientation(RadioGroup.VERTICAL);
  int[] labels={R.string.catalog_weekly,R.string.catalog_monthly,R.string.catalog_manual};
  for(int i=0;i<days.length;i++){RadioButton b=new RadioButton(this);b.setId(View.generateViewId());b.setText(label(labels[i]));b.setTextColor(FG);b.setMinHeight(dp(48));b.setTag(days[i]);options.addView(b);if(i==selected)options.check(b.getId());}
  options.setOnCheckedChangeListener((group,id)->{View v=group.findViewById(id);if(v==null)return;CatalogUpdate.settings(this).edit().putInt("interval",(int)v.getTag()).apply();CatalogUpdate.schedule(this,false);});
  add(panel,options,8);
  add(panel,btn(label(R.string.catalog_check_now),false,()->{CatalogUpdate.schedule(this,true);info.setText(label(R.string.catalog_queued));}),2);
  ScrollView sc=new ScrollView(this);sc.addView(panel);
  AlertDialog dialog=pillDialog().setTitle(label(R.string.catalog_settings)).setView(sc).setPositiveButton(label(R.string.hp_close_98),null).create();
  Runnable show=()->{
   long check=CatalogUpdate.settings(this).getLong("checked",0);
   if(CatalogUpdate.settings(this).getBoolean("failed",false))info.setText(label(R.string.catalog_refresh_failed));
   else if(check==0)info.setText(label(R.string.catalog_not_checked));
   else info.setText(getString(R.string.catalog_last_checked,java.time.Instant.ofEpochMilli(check).atZone(ZoneId.systemDefault()).toLocalDate().toString()));
   ((TextView)panel.getChildAt(0)).setText(getString(R.string.catalog_snapshot,CatalogUpdate.date(this)));
  };
  android.content.SharedPreferences.OnSharedPreferenceChangeListener observer=(data,key)->{if(!"attempt".equals(key)&&!"interval".equals(key))show.run();};
  CatalogUpdate.settings(this).registerOnSharedPreferenceChangeListener(observer);
  dialog.setOnDismissListener(d->CatalogUpdate.settings(this).unregisterOnSharedPreferenceChangeListener(observer));
  show.run();dialog.show();
 }
 void safeCatalogLink(String url){
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(ActivityNotFoundException no){Toast.makeText(this,label(R.string.hp_no_browser_available_209),Toast.LENGTH_SHORT).show();}
 }
 void appendRegistry(LinearLayout host,int stockIndex,JSONObject o,int packIndex){
  LinearLayout card=cabinetCard();add(card,t(label(R.string.stock_reference),17,FG,true),7);
  LinkedHashSet<String> ids=new LinkedHashSet<>();String photo=null;
  try{JSONArray a=packs(o);for(int i=packIndex;i<=packIndex&&i<a.length();i++){
   JSONObject pack=a.getJSONObject(i);String id=pack.optString("gtin");
   if(!id.isEmpty()&&id.equals(PackCodes.normalize(id)))ids.add(id);
   if(photo==null){String ref=pack.optString("photo");File f=packagePhoto(ref);if(f!=null&&f.isFile())photo=ref;}
  }}catch(Exception invalid){}
  if(photo!=null){
   final String ref=photo;File f=packagePhoto(ref);BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=3;
   Bitmap bitmap=BitmapFactory.decodeFile(f.getPath(),opts);
   if(bitmap!=null){
    ImageView hero=new ImageView(this);hero.setScaleType(ImageView.ScaleType.FIT_CENTER);hero.setImageBitmap(bitmap);hero.setContentDescription(label(R.string.hp_view_photo_65));hero.setFocusable(true);hero.setOnClickListener(v->{MotionFeedback.tap(v);showPackagePhoto(ref);});rowMotion(hero);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(135));lp.bottomMargin=dp(8);card.addView(hero,lp);
   }
  }
  LinearLayout lookup=col();add(card,lookup,5);
  add(lookup,t(label(ids.isEmpty()?R.string.stock_scan_first:R.string.stock_catalog_loading),14,SUB,false),5);
  add(card,packAction(label(R.string.stock_open_grls),MINT,()->safeCatalogLink(OfficialCatalog.REGISTER)),2);
  if(!ids.isEmpty()){
   add(card,packAction(label(R.string.stock_mdlp_source),MINT,()->safeCatalogLink(OfficialCatalog.DATASET)),0);
   add(card,packAction(label(R.string.stock_price_registry_source),MINT,()->safeCatalogLink(OfficialCatalog.RETAIL_SOURCE)),0);
  }
  add(host,card,10);
  if(ids.isEmpty())return;
  final Context app=getApplicationContext();
  new Thread(()->{
   Map<String,String[]> loaded=null;try{loaded=OfficialCatalog.lookup(app,ids);}catch(IOException invalid){}
   final Map<String,String[]> found=loaded;
   runOnUiThread(()->{
    if(isFinishing()||isDestroyed()||!lookup.isAttachedToWindow())return;
    lookup.removeAllViews();
    if(found==null){add(lookup,t(label(R.string.stock_catalog_unavailable),14,SUB,false),5);return;}
    for(String id:ids){String[] r=found.get(id);
     if(r==null){add(lookup,t(getString(R.string.stock_gtin_missing,id),13,SUB,false),7);continue;}
     String heading=r[0].isEmpty()?r[6]:r[0];
     add(lookup,t(heading,16,FG,true),3);
     ArrayList<String> details=new ArrayList<>();for(int index:new int[]{1,2,3,4})if(!r[index].isEmpty()&&!heading.equalsIgnoreCase(r[index])&&!details.contains(r[index]))details.add(r[index]);
     if(!details.isEmpty())add(lookup,t(android.text.TextUtils.join(" · ",details),14,FG,false),4);
     if(!r[6].isEmpty()&&!heading.equalsIgnoreCase(r[6]))add(lookup,t(r[6],13,SUB,false),4);
     if(!r[7].isEmpty())add(lookup,t(getString(R.string.stock_primary_count,r[7]),13,SUB,false),4);
     if(!r[8].isEmpty())add(lookup,t(getString(R.string.stock_primary_size,r[8]),13,SUB,false),4);
     add(lookup,t(getString(R.string.stock_reg_and_gtin,r[5],id),13,SUB,false),6);
     appendReview(lookup,stockIndex,o,packIndex,id,r);
    }
    add(lookup,t(getString(R.string.catalog_snapshot,CatalogUpdate.date(this)),12,SUB,false),2);
   });
  },"offline-gtin-lookup").start();
 }
 void appendProductBarcode(LinearLayout card,JSONObject pack){
  String gtin=pack.optString("gtin");
  if(gtin.isEmpty())return;
  Bitmap b=OfficialCatalog.barcode(gtin);if(b==null)return;
  ImageView img=new ImageView(this);img.setScaleType(ImageView.ScaleType.FIT_CENTER);img.setImageBitmap(b);
  img.setContentDescription(getString(R.string.stock_gtin,gtin));
  LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(69));p.bottomMargin=dp(3);card.addView(img,p);
  add(card,t(getString(R.string.stock_gtin,gtin),12,SUB,false),7);
 }
 static LocalDateTime packExactAdded(Batch b){
  String d=b.o.optString("added");
  if(!d.isEmpty())try{return LocalDateTime.parse(d);}catch(RuntimeException invalid){}
  return null;
 }
 static LocalDateTime packAdded(Batch b){LocalDateTime d=packExactAdded(b);return d!=null?d:b.from;}
 final Map<String,Boolean> packExpansion=new HashMap<>();
 final class PackLine {
  final Batch batch;final LinearLayout wrapper,header,details;final ImageView arrow,grip;final Runnable reveal;
  PackLine(Batch b,LinearLayout w,LinearLayout h,LinearLayout d,ImageView a,ImageView g,Runnable show){
   batch=b;wrapper=w;header=h;details=d;arrow=a;grip=g;reveal=show;
  }
  boolean open(){return details.getVisibility()==View.VISIBLE;}
  void open(boolean open,boolean animate){
   details.setVisibility(open?View.VISIBLE:View.GONE);chevronTo(arrow,open,animate);header.setSelected(open);
   packExpansion.put(batch.address(),open);if(open)reveal.run();
  }
 }
 static final int PACK_MOVE_UP=0x010f1001,PACK_MOVE_DOWN=0x010f1002;
 void redrawPackOrder(int y){draw();restoreScroll(y);}
 boolean moveStockPack(List<PackLine> lines,int from,int to){
  if(from==to||from<0||to<0||from>=lines.size()||to>=lines.size())return false;
  try{
   ArrayList<PackLine> reordered=new ArrayList<>(lines);
   reordered.add(to,reordered.remove(from));
   JSONArray all=stocks(this);
   String at=LocalDateTime.now().toString();
   for(int pos=0;pos<reordered.size();pos++){
    Batch old=reordered.get(pos).batch;JSONObject item=all.getJSONObject(old.stockIndex);
    JSONArray list=packs(item);JSONObject pack=list.getJSONObject(old.index);
    if(!pack.toString().equals(old.o.toString()))throw new IOException();
    JSONObject changes=pack.optJSONObject("use_priority");
    if(changes==null){changes=new JSONObject();pack.put("use_priority",changes);}
    changes.put(at,pos);
    item.put("packs",list);
   }
   if(!prefs(this).edit().putString("stock_public_v1",all.toString()).commit())throw new IOException();
   syncStock(this);
   int y=scrollY();
   page.post(()->{if(hasNestedScreen()){
    redrawPackOrder(y);
    LinearLayout current=page;
    if(motion())current.post(()->{
     View moved=current.findViewWithTag("pack:"+reordered.get(to).batch.address());
     if(moved!=null){
      float distance=dp(from<to?-8:8);moved.setTranslationY(distance);
      moved.animate().translationY(0).setDuration(170).setInterpolator(SOFT_EASE).start();
     }
    });
   }});
   return true;
  }catch(Exception changed){
   Toast.makeText(this,label(R.string.pack_order_not_saved),Toast.LENGTH_SHORT).show();return false;
  }
 }
 void previewPackMove(List<PackLine> lines,int from,int to){
  int step=from>=0?lines.get(from).wrapper.getHeight()+dp(5):0;
  for(int n=0;n<lines.size();n++){
   LinearLayout view=lines.get(n).wrapper;
   float dy=from<0||to<0?0:from<to&&n>from&&n<=to?-step:from>to&&n>=to&&n<from?step:0;
   view.animate().cancel();
   if(motion())view.animate().translationY(dy).setDuration(150).setInterpolator(SOFT_EASE).start();else view.setTranslationY(dy);
  }
 }
 void packDrag(LinearLayout list,List<PackLine> lines,Runnable onCollapse){
  final int[] highlighted={-1};
  final float[] screenY={Float.NaN};
  final Runnable[] auto={null};
  final ScrollView sc=page.getParent() instanceof ScrollView?(ScrollView)page.getParent():null;
  auto[0]=()->{
   if(sc==null||!list.isAttachedToWindow()||Float.isNaN(screenY[0]))return;
   int[] xy=new int[2];sc.getLocationOnScreen(xy);
   float rel=screenY[0]-xy[1];int margin=dp(50);
   int shift=rel<margin?-dp(10):rel>sc.getHeight()-margin?dp(10):0;
   if(shift!=0){sc.scrollBy(0,shift);list.postOnAnimation(auto[0]);}
  };
  list.setOnDragListener((v,event)->{
   Object state=event.getLocalState();if(!(state instanceof PackLine)||!lines.contains(state))return false;
   PackLine origin=(PackLine)state;
   switch(event.getAction()){
    case DragEvent.ACTION_DRAG_STARTED:
     for(PackLine line:lines)line.open(false,false);onCollapse.run();origin.wrapper.setAlpha(.28f);return true;
    case DragEvent.ACTION_DRAG_LOCATION:
    case DragEvent.ACTION_DROP:
     int to=packDragTarget(lines,event.getY());
     if(event.getAction()==DragEvent.ACTION_DROP){boolean moved=moveStockPack(lines,lines.indexOf(origin),to);if(moved)MotionFeedback.confirm(list);return moved;}
     if(highlighted[0]!=to){
      highlighted[0]=to;MotionFeedback.tick(list);
      previewPackMove(lines,lines.indexOf(origin),to);
     }
     int[] xy=new int[2];list.getLocationOnScreen(xy);screenY[0]=xy[1]+event.getY();
     list.removeCallbacks(auto[0]);list.postOnAnimation(auto[0]);return true;
    case DragEvent.ACTION_DRAG_EXITED:
    case DragEvent.ACTION_DRAG_ENDED:
     screenY[0]=Float.NaN;list.removeCallbacks(auto[0]);
     if(highlighted[0]>=0)previewPackMove(lines,-1,-1);
     highlighted[0]=-1;origin.wrapper.setAlpha(1f);return true;
    default:return true;
   }
  });
  for(int i=0;i<lines.size();i++){
   PackLine line=lines.get(i);final int index=i;
   Runnable menu=()->{
    if(!line.batch.usableAt(LocalDateTime.now())){
     pillDialog().setTitle(R.string.pack_use_now).setMessage(R.string.pack_use_unavailable).setPositiveButton(android.R.string.ok,null).show();return;
    }
    if(index==0){
     pillDialog().setTitle(R.string.pack_already_active).setMessage(R.string.pack_already_active_body)
       .setPositiveButton(R.string.pill_ok,null).show();return;
    }
    pillDialog().setTitle(R.string.pack_use_question).setMessage(getString(R.string.pack_use_body,index+1))
      .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(R.string.pill_ok,(dialog,which)->moveStockPack(lines,index,0)).show();
   };
   line.header.setOnLongClickListener(v->{menu.run();return true;});
   bindPackTouch(line,menu);
   line.header.setAccessibilityDelegate(new View.AccessibilityDelegate(){
    @Override public void onInitializeAccessibilityNodeInfo(View host,android.view.accessibility.AccessibilityNodeInfo info){
     super.onInitializeAccessibilityNodeInfo(host,info);
     info.addAction(line.open()?android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_COLLAPSE:android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction.ACTION_EXPAND);
     if(index>0)info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(PACK_MOVE_UP,label(R.string.pack_move_up)));
     if(index+1<lines.size())info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(PACK_MOVE_DOWN,label(R.string.pack_move_down)));
    }
    @Override public boolean performAccessibilityAction(View host,int action,Bundle args){
     if(action==android.view.accessibility.AccessibilityNodeInfo.ACTION_EXPAND||action==android.view.accessibility.AccessibilityNodeInfo.ACTION_COLLAPSE){host.performClick();return true;}
     if(action==PACK_MOVE_UP||action==PACK_MOVE_DOWN)return moveStockPack(lines,index,index+(action==PACK_MOVE_UP?-1:1));
     return super.performAccessibilityAction(host,action,args);
    }
   });
   line.header.setOnKeyListener((v,code,event)->event.getAction()==KeyEvent.ACTION_DOWN&&event.isAltPressed()&&
    (code==KeyEvent.KEYCODE_DPAD_UP||code==KeyEvent.KEYCODE_DPAD_DOWN)&&
    moveStockPack(lines,index,index+(code==KeyEvent.KEYCODE_DPAD_UP?-1:1)));
  }
 }
 // Scroll until Android's hold threshold is approached; only then claim this pointer.
 // Movement after arming starts a local drag. Stationary hold opens ordinary pack actions.
 void bindPackTouch(PackLine line,Runnable menu){
  View header=line.header;
  final int slop=ViewConfiguration.get(this).getScaledTouchSlop();
  final int systemHold=ViewConfiguration.getLongPressTimeout();
  final int armDelay=Math.max(160,systemHold*2/3),menuDelay=Math.max(systemHold+240,armDelay+280);
  class Hold implements View.OnTouchListener {
   float x,y;boolean held,dragReady,handled;
   final Runnable arm=()->{
    if(!held||handled||!header.isAttachedToWindow())return;
    dragReady=true;line.grip.setVisibility(View.VISIBLE);
    if(motion()){line.grip.setAlpha(0f);line.grip.animate().alpha(1f).setDuration(115).start();}
    if(header.getParent()!=null)header.getParent().requestDisallowInterceptTouchEvent(true);
   };
   final Runnable context=()->{
    if(!held||handled||!header.isAttachedToWindow())return;
    handled=true;reset();
    header.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);menu.run();
   };
   void reset(){
    header.removeCallbacks(arm);header.removeCallbacks(context);
    line.grip.setVisibility(View.INVISIBLE);header.setPressed(false);
    if(dragReady&&header.getParent()!=null)header.getParent().requestDisallowInterceptTouchEvent(false);
    MotionFeedback.release(header,false);
    held=false;dragReady=false;
   }
   @Override public boolean onTouch(View view,MotionEvent event){
    switch(event.getActionMasked()){
     case MotionEvent.ACTION_DOWN:
      reset();handled=false;held=true;x=event.getX();y=event.getY();header.setPressed(true);
      MotionFeedback.press(header,MotionFeedback.ROW);
      header.postDelayed(arm,armDelay);header.postDelayed(context,menuDelay);return true;
     case MotionEvent.ACTION_MOVE:
      if(held&&(Math.abs(event.getX()-x)>slop||Math.abs(event.getY()-y)>slop)){
       handled=true;
       if(dragReady&&header.startDragAndDrop(null,new View.DragShadowBuilder(header),line,0))
        header.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
       reset();
      }
      return true;
     case MotionEvent.ACTION_UP:
      boolean tap=held&&!handled&&!dragReady;reset();if(tap)header.performClick();return true;
     case MotionEvent.ACTION_POINTER_DOWN:
     case MotionEvent.ACTION_CANCEL:reset();return true;
     default:return true;
    }
   }
  }
  Hold touch=new Hold();
  header.setOnTouchListener(touch);
  header.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
   @Override public void onViewAttachedToWindow(View view){}
   @Override public void onViewDetachedFromWindow(View view){touch.reset();}
  });
 }
 static int packDragTarget(List<PackLine> lines,float y){
  for(int i=0;i<lines.size();i++)if(y<lines.get(i).wrapper.getBottom())return i;
  return lines.size()-1;
 }
 static Batch activeBatch(List<Batch> actual,LocalDateTime now){
  for(Batch b:orderedForUse(actual,now))if(b.usableAt(now))return b;
  return null;
 }
 static void sortDisplayPacks(List<Batch> actual,Batch active,LocalDateTime now){
  actual.sort(Comparator.comparingInt((Batch b)->b.priority(now))
   .thenComparing(Main::packAdded,Comparator.nullsFirst(Comparator.naturalOrder())).thenComparingInt(b->b.stockIndex).thenComparingInt(b->b.index));
  if(active!=null&&actual.stream().noneMatch(b->b.priority(now)!=Integer.MAX_VALUE)){actual.remove(active);actual.add(0,active);}
 }
 int displayPackNumber(JSONObject item,int pos){
  try{
   LocalDateTime now=LocalDateTime.now();List<Batch> all=actualStock(this,item,now);sortDisplayPacks(all,activeBatch(all,now),now);
   for(int i=0;i<all.size();i++)if(all.get(i).stockIndex==item.optInt("i",-1)&&all.get(i).index==pos)return i+1;
  }catch(Exception invalid){}
  return pos+1;
 }
 static JSONObject quickIntakeRow(JSONArray plan,JSONObject stock,int qty,String unit,String dose,LocalDateTime now,int candidate)throws JSONException{
  Set<Integer> ids=new HashSet<>();
  for(int j=0;j<plan.length();j++){JSONObject r=plan.optJSONObject(j);if(r!=null)ids.add(r.optInt("id"));}
  while(ids.contains(candidate))candidate++;
  String day=now.toLocalDate().toString();
  return item(candidate,stockName(stock),dose,now.toLocalTime().format(CLOCK),day,day,false,0,"")
   .put("stopped_treatment",true).put("quick_unit",unit).put("quick_qty",qty);
 }
 static boolean quickIntake(JSONObject row){return row.has("quick_unit");}
 void quickIntakeDialog(int k){
  JSONObject stock=stocks(this).optJSONObject(k);if(stock==null)return;
  String unit=stockUnit(stock),name=stockName(stock);
  if(StockMeasure.MIXED.equals(unit)){Toast.makeText(this,label(R.string.quick_unavailable),Toast.LENGTH_LONG).show();return;}
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),dp(10));
  add(fields,t(name,17,FG,true),4);
  add(fields,t(label(R.string.quick_hint),14,SUB,false),8);
  String unitLabel=amountText(1,unit).split(" ",2)[1];
  EditText amount=field(fields,getString(R.string.quick_amount,unitLabel),StockMeasure.PCS.equals(unit)?"1":"");
  amount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|(StockMeasure.scaled(unit)?android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL:0));
  AlertDialog d=pillDialog().setTitle(R.string.quick_intake).setView(fields)
   .setNegativeButton(R.string.hp_cancel_13,null).setPositiveButton(R.string.hp_mark_taken_232,null).create();
  d.show();
  final boolean[] saved={false};
  d.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
   if(saved[0])return;
   int qty=StockMeasure.read(amount.getText().toString(),unit);
   if(qty<=0){amount.setError(label(R.string.quick_invalid));MotionFeedback.reject(v);return;}
   JSONObject fresh=stocks(this).optJSONObject(k);
   if(fresh==null||!stockKey(stock).equals(stockKey(fresh))||!unit.equals(stockUnit(fresh))){
    amount.setError(label(R.string.quick_unavailable));return;
   }
   LocalDateTime now=LocalDateTime.now();
   try{
    List<Batch> usable=actualStock(this,fresh,now);
    if(usable.stream().anyMatch(b->!unit.equals(packUnit(b.o)))||
       !spend(usable,new Slot(0,qty,now))){amount.setError(label(R.string.quick_not_enough));return;}
    JSONArray plan=rows(this);
    if(plan.length()>=10000){amount.setError(label(R.string.quick_unavailable));return;}
    JSONObject entry=quickIntakeRow(plan,fresh,qty,unit,amountText(qty,unit),now,(int)(System.currentTimeMillis()%1000000000)+100000);
    String key=mark(entry.optInt("id"),now.toLocalDate());
    if(!prefs(this).edit().putString("rows",plan.put(entry).toString()).putBoolean(key,true).putString(markTime(key),now.toString())
       .putString(recapMark(key),documentedIntake(this,entry,key,now.toLocalDate()).toString()).commit())throw new IOException();
    saved[0]=true;
    d.setCancelable(false);d.setCanceledOnTouchOutside(false);
    d.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);
    LinearLayout origin=page;
    animateIntakeReceipt((TextView)v,R.string.hp_taken_228,()->{
     if(d.isShowing())d.dismiss();
     if(!isFinishing()&&!isDestroyed()&&page==origin)refreshStockScreen(k);
     if(!isFinishing()&&!isDestroyed())Toast.makeText(this,label(R.string.quick_saved),Toast.LENGTH_SHORT).show();
    });
   }catch(IOException|JSONException|RuntimeException invalid){amount.setError(label(R.string.quick_unavailable));}
  });
 }
 void undoQuickIntake(int id,LocalDate day,Runnable onDone){
  String key=mark(id,day);
  pillDialog().setTitle(R.string.hp_undo_231).setMessage(R.string.quick_undo_hint)
   .setNegativeButton(R.string.hp_cancel_13,null).setPositiveButton(R.string.hp_undo_231,(d,w)->{
    if(!prefs(this).getBoolean(key,false))return;
    JSONArray plan=rows(this), kept=new JSONArray();boolean removed=false;
    for(int j=0;j<plan.length();j++){
     JSONObject row=plan.optJSONObject(j);
     if(row!=null&&row.optInt("id")==id&&quickIntake(row)){removed=true;continue;}
     if(row!=null)kept.put(row);
    }
    if(!removed)return;
    if(prefs(this).edit().putString("rows",kept.toString()).remove(key).remove(markTime(key)).remove(recapMark(key)).commit()){
     onDone.run();Toast.makeText(this,label(R.string.quick_undone),Toast.LENGTH_SHORT).show();
    }else Toast.makeText(this,label(R.string.quick_unavailable),Toast.LENGTH_LONG).show();
   }).show();
 }
 void appendRecentQuickIntake(int k,JSONObject stock){
  LocalDate today=LocalDate.now();String day=today.toString();
  JSONArray plan=rows(this);
  for(int j=plan.length()-1;j>=0;j--){
   JSONObject row=plan.optJSONObject(j);
   if(row==null||!quickIntake(row)||!sameName(stock,row)||!day.equals(row.optString("start")))continue;
   int id=row.optInt("id");if(!prefs(this).getBoolean(mark(id,today),false))continue;
   LinearLayout recent=cabinetCard();
   add(recent,t(getString(R.string.quick_latest,row.optString("time"),row.optString("dose")),14,FG,true),3);
   add(recent,entryAction(label(R.string.hp_undo_231),14,()->undoQuickIntake(id,today,()->refreshStockScreen(k))),0);
   add(page,recent,10);return;
  }
 }
 void drawStockDetail(int k,JSONObject o){

  LinearLayout heading=row();
  LinearLayout.LayoutParams backParams=new LinearLayout.LayoutParams(dp(48),dp(48));
  backParams.setMarginStart(-dp(10));backParams.setMarginEnd(dp(2));
  heading.addView(stockBackIcon(),backParams);
  heading.setGravity(Gravity.CENTER_VERTICAL);
  TextView medicationTitle=t(stockName(o),25,FG,true);
  heading.addView(medicationTitle,new LinearLayout.LayoutParams(0,-2,1));
  TextView editMedicineButton=t(label(R.string.cab_edit_short),14,MINT,true);
  editMedicineButton.setGravity(Gravity.CENTER);editMedicineButton.setMinHeight(dp(48));editMedicineButton.setPadding(dp(10),dp(6),dp(10),dp(6));
  editMedicineButton.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(HIGHLIGHT,EDGE,13),box(Color.WHITE,13)));
  android.graphics.drawable.Drawable pencil=getDrawable(R.drawable.ic_medicine_edit).mutate();
  pencil.setTint(MINT);pencil.setBounds(0,0,dp(16),dp(16));editMedicineButton.setCompoundDrawablesRelative(pencil,null,null,null);editMedicineButton.setCompoundDrawablePadding(dp(6));
  editMedicineButton.setContentDescription(label(R.string.cab_edit_medicine));editMedicineButton.setFocusable(true);
  editMedicineButton.setOnClickListener(v->{MotionFeedback.tap(v);editCabinetMedicine(k);});touchMotion(editMedicineButton);
  LinearLayout.LayoutParams changeParams=new LinearLayout.LayoutParams(-2,-2);changeParams.setMarginStart(dp(6));heading.addView(editMedicineButton,changeParams);
  add(page,heading,7);
  LinearLayout summary=cabinetCard();LinearLayout summaryTop=row();int visual=cabinetDisplayShape(this,o);
  summaryTop.setGravity(Gravity.CENTER_VERTICAL);String displayForm=cabinetVisualForm(this,o);Pill shapeIcon=new Pill(visual,MedicineAppearance.color(o),displayForm,MedicineAppearance.bottleColor(o));LinearLayout.LayoutParams shapeSize=new LinearLayout.LayoutParams(dp(46),dp(46));shapeSize.setMarginEnd(dp(10));summaryTop.addView(shapeIcon,shapeSize);
  LinearLayout summaryText=col();stockSummary(summaryText,o);
  String appearanceLabel=MedicineAppearance.specialForm(displayForm)?MedicineAppearance.formLabel(this,displayForm):label(SHAPES[visual]);String pillColor=MedicineAppearance.color(o);if(!pillColor.equals("unknown"))appearanceLabel+=" · "+MedicineAppearance.colorLabel(this,pillColor);
  String category=MedicineAppearance.category(o),form=MedicineAppearance.form(o);
  if(!form.equals("unknown")&&!MedicineAppearance.specialForm(displayForm))appearanceLabel+=" · "+MedicineAppearance.formLabel(this,form);
  if(!category.equals("unknown"))add(summaryText,t(MedicineAppearance.categoryLabel(this,category),13,MINT,true),2);
  add(summaryText,t(appearanceLabel,13,SUB,false),3);summaryTop.addView(summaryText,new LinearLayout.LayoutParams(0,-2,1));add(summary,summaryTop,7);
  add(page,summary,10);
  add(page,btn(label(R.string.quick_intake),true,()->quickIntakeDialog(k)),10);
  appendRecentQuickIntake(k,o);
  if(hasCurrentPlan(this,stockName(o))){
   LinearLayout plan=cabinetCard();add(plan,t(label(R.string.stock_from_prescription),17,FG,true),5);
   JSONArray a=rows(this);ArrayList<JSONObject> doses=new ArrayList<>();LocalDate today=LocalDate.now();
   for(int i=0;i<a.length();i++){JSONObject r=a.optJSONObject(i);if(r==null||!r.optBoolean("on")||!sameName(o,r))continue;
    try{if(r.optString("end").isEmpty()||!LocalDate.parse(r.optString("end")).isBefore(today))doses.add(r);}catch(RuntimeException invalid){}
   }
   doses.sort(Comparator.comparing(r->r.optString("time")));
   for(JSONObject dose:doses){
    String note=dose.optString("note").trim(),end=dose.optString("end");
    add(plan,t(dose.optString("time")+" · "+dose.optString("dose")+(note.isEmpty()?"":"\n"+note)+(end.isEmpty()?"":"\n"+getString(R.string.stock_through,end)),14,FG,false),7);
   }
   add(page,plan,10);
  }
  LinearLayout p=cabinetCard();add(p,t(label(R.string.stock_packs),17,FG,true),8);
    try{LocalDateTime now=LocalDateTime.now();List<Batch> actual=actualStock(this,o,now);
     Batch active=activeBatch(actual,now);
     sortDisplayPacks(actual,active,now);
     JSONArray stock=stocks(this);
     LinearLayout packList=col();ArrayList<PackLine> lines=new ArrayList<>();
     LinearLayout collapse=row();collapse.setMinimumHeight(dp(48));collapse.setPadding(dp(10),0,dp(8),0);
     collapse.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(SOFT,EDGE,ROW_RADIUS),box(Color.WHITE,ROW_RADIUS)));
     TextView collapseText=t(label(R.string.pack_collapse_all),13,MINT,true);
     collapse.addView(collapseText,new LinearLayout.LayoutParams(0,-2,1));
     ImageView collapseArrow=pillChevron(false);
     collapse.addView(collapseArrow,new LinearLayout.LayoutParams(dp(28),dp(26)));collapse.setFocusable(true);
     Runnable collapseLabel=()->{
      boolean any=lines.stream().anyMatch(PackLine::open);
      collapseText.setText(label(any?R.string.pack_collapse_all:R.string.pack_expand_all));
      chevronTo(collapseArrow,any,true);
     };
     if(actual.size()>1){
      collapse.setOnClickListener(v->{MotionFeedback.tick(v);boolean open=lines.stream().noneMatch(PackLine::open);
       packTransition(p);for(PackLine line:lines)line.open(open,true);collapseLabel.run();});rowMotion(collapse);
      add(p,collapse,6);
      add(p,t(label(R.string.pack_drag_hint),12,SUB,false),9);
     }
     add(p,packList,3);
    int number=0;for(Batch b:actual){
    final int packIndex=b.index,owner=b.stockIndex,displayNumber=++number;JSONObject pack=b.o;
    JSONObject item=stock.optJSONObject(owner);if(item==null)continue;int j=displayNumber-1;
    LocalDate exp=expiryDate(pack);boolean expired=LocalDate.now().isAfter(exp);
    String unit=packUnit(pack);boolean measured=StockMeasure.measured(unit);int capacity=pack.optInt("measure_full",-1);
    String labelPack=label(R.string.hp_pack_60)+(j+1)+(pack.optInt("pack",-1)>0?" · "+pack.optInt("pack")+label(R.string.hp_units_50):"")+" · "+(expired?label(R.string.hp_expired_61)+displayPackExpiry(pack.optString("pack_expiry")):exp.equals(LocalDate.MAX)?label(R.string.hp_expiry_not_entered_62):label(R.string.hp_expires_63)+displayPackExpiry(pack.optString("pack_expiry")));
    if(measured&&capacity>0)labelPack+=" · "+amountText(capacity,unit);
    int bottleMl=StockMeasure.read(pack.optString("measure_bottle_ml"),StockMeasure.ML);
    if(StockMeasure.DROPS.equals(unit)&&bottleMl>0)labelPack+=" · "+amountText(bottleMl,StockMeasure.ML);
    int remaining=b.q;boolean known=remaining>=0;
    if(known)labelPack+=" · "+(measured?getString(pack.optBoolean("measure_estimate")?R.string.measure_left_approx:R.string.measure_left,amountText(remaining,unit)):getString(R.string.pack_left,remaining));
    else if(measured)labelPack+=" · "+label(R.string.measure_unknown);
     if(b==active)labelPack+=" · "+label(R.string.pack_in_use);
     final LinearLayout details=col();details.setPadding(dp(6),0,dp(6),dp(5));
     final boolean[] loaded={false};final Runnable reveal=()->{if(!loaded[0]){loaded[0]=true;appendRegistry(details,owner,item,packIndex);}};
     boolean expanded=packExpansion.getOrDefault(b.address(),b==active||actual.size()==1);
     LinearLayout wrapper=col();wrapper.setTag("pack:"+b.address());
     LinearLayout header=row();header.setMinimumHeight(dp(56));header.setPadding(dp(9),dp(7),dp(8),dp(7));header.setGravity(Gravity.CENTER_VERTICAL);
     header.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(b==active?HIGHLIGHT:SOFT,b==active?MINT:EDGE,12),box(Color.WHITE,12)));
     ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);thumb.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
     thumb.setBackground(box(SUR,8));thumb.setClipToOutline(true);
     File thumbnail=packagePhoto(pack.optString("photo"));Bitmap preview=null;
     if(thumbnail!=null&&thumbnail.isFile()){
      BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;BitmapFactory.decodeFile(thumbnail.getPath(),opts);
      int sample=1;while(Math.max(opts.outWidth,opts.outHeight)/sample>dp(100))sample*=2;
      opts.inJustDecodeBounds=false;opts.inSampleSize=sample;preview=BitmapFactory.decodeFile(thumbnail.getPath(),opts);
     }
     if(preview!=null)thumb.setImageBitmap(preview);
     else{thumb.setImageResource(R.drawable.pill_face_notice);thumb.setImageTintList(ColorStateList.valueOf(MINT));thumb.setScaleType(ImageView.ScaleType.CENTER_INSIDE);}
     LinearLayout.LayoutParams image=new LinearLayout.LayoutParams(dp(31),dp(31));image.setMarginEnd(dp(8));header.addView(thumb,image);
     LinearLayout names=col();
     add(names,t(label(R.string.hp_pack_60)+(j+1),14,expired?(night()?0xffffaaaa:0xff9d203a):FG,true),0);
     if(b==active||expired)add(names,t(label(b==active?R.string.pack_in_use:R.string.pack_expired_badge),11,b==active?MINT:WARN,true),0);
     header.addView(names,new LinearLayout.LayoutParams(0,-2,1));
     ImageView grip=new ImageView(this);grip.setImageResource(R.drawable.ic_pack_grip);grip.setImageTintList(ColorStateList.valueOf(MINT));grip.setScaleType(ImageView.ScaleType.CENTER);
     if(actual.size()>1){grip.setVisibility(View.INVISIBLE);
      grip.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);header.addView(grip,new LinearLayout.LayoutParams(dp(23),dp(24)));}
     ImageView arrow=pillChevron(expanded);
     header.addView(arrow,new LinearLayout.LayoutParams(dp(28),dp(30)));
     header.setContentDescription(labelPack);header.setFocusable(true);
     PackLine line=new PackLine(b,wrapper,header,details,arrow,grip,reveal);lines.add(line);
     header.setOnClickListener(v->{MotionFeedback.tick(v);packTransition(p);line.open(!line.open(),true);collapseLabel.run();});
     add(wrapper,header,5);add(wrapper,details,3);add(packList,wrapper,5);
     add(details,t(labelPack,13,SUB,false),6);
    JSONObject profile=pack.optJSONObject("product_profile");
    if(profile!=null){ArrayList<String> own=new ArrayList<>();for(String key:PROFILE_KEYS){String val=profile.optString(key);if(!val.isEmpty())own.add(val);}
     if(!own.isEmpty())add(details,t(android.text.TextUtils.join(" · ",own),14,FG,true),5);
    }
    appendProductBarcode(details,pack);File photo=packagePhoto(pack.optString("photo"));
    if(photo!=null&&photo.isFile()){
     add(details,btn(expired||courseArchived(this,o)?label(R.string.hp_open_archived_photo_64):label(R.string.hp_view_photo_65),false,()->showPackagePhoto(pack.optString("photo"))),4);
     add(details,btn(label(R.string.cab_replace_pack_photo),false,()->photoOptions(owner,packIndex)),4);
    }
    else add(details,btn(label(R.string.hp_add_photo_to_pack_66)+(j+1),false,()->photoOptions(owner,packIndex)),4);
    LinearLayout packActions=row();packActions.setPadding(dp(2),0,0,0);
    TextView change=packAction(label(R.string.hp_edit_67),MINT,()->editStock(owner,-1,false,null,packIndex));
    TextView remove=packAction(label(R.string.hp_delete_68),night()?0xffffb4ae:0xff9d203a,()->deleteStockPack(owner,packIndex));
    change.setContentDescription(label(R.string.hp_edit_pack_69)+(j+1));remove.setContentDescription(label(R.string.hp_delete_pack_70)+(j+1));
    TextView code=packAction(label(R.string.hp_scan_71),MINT,()->photoOptions(owner,packIndex,true));code.setContentDescription(label(R.string.hp_scan_code_for_pack_72)+(j+1));
    packActions.addView(change);packActions.addView(code);packActions.addView(remove);add(details,packActions,5);
    LocalDateTime added=packExactAdded(b);if(added!=null)add(details,t(getString(R.string.pack_added_on,added.toLocalDate().format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.MEDIUM).withLocale(Copy.language(this)))),12,SUB,false),5);
    if(!pack.optString("recap_price").isEmpty())add(details,t(label(R.string.recap_price_paid)+": "+pack.optString("recap_price")+" "+pack.optString("recap_currency")+" / "+pack.optString("recap_date"),13,SUB,false),5);
     line.open(expanded,false);
    }
    collapseLabel.run();if(lines.size()>1)packDrag(packList,lines,collapseLabel);
    }catch(Exception invalid){}
   LinearLayout actions=row();share(actions,btn(label(R.string.hp_new_pack_manually_73),false,()->editStock(k,-1,true)),0);share(actions,btn(label(R.string.hp_new_pack_by_photo_74),true,()->photoOptions(k)),8);add(p,actions,6);add(p,btn(label(R.string.hp_scan_barcode_qr_or_data_matrix_75),false,()->chooseCodePack(k)),0);add(page,p,10);
 }
 TextView packAction(String label,int color,Runnable onClick){
  TextView v=t(label,14,color,true);v.setMinHeight(dp(48));v.setMinWidth(dp(68));v.setGravity(Gravity.CENTER);
  v.setPadding(dp(6),0,dp(9),0);v.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),null,box(Color.WHITE,10)));
  v.setFocusable(true);v.setOnClickListener(w->{MotionFeedback.tap(w);onClick.run();});touchMotion(v);return v;
 }
 static void recountStock(JSONObject stock,JSONArray list)throws JSONException{
  int total=0;boolean missing=false;for(int j=0;j<list.length();j++){int n=list.getJSONObject(j).optInt("q",-1);if(n<0)missing=true;else total+=n;}
  stock.put("packs",list).put("q",missing?-1:Math.min(total,100000));
 }
 boolean photoStillUsed(JSONArray all,String photo)throws JSONException{
  for(int i=0;i<all.length();i++){JSONObject stock=all.optJSONObject(i);if(stock==null)continue;JSONArray list=packs(stock);
   for(int j=0;j<list.length();j++)if(photo.equals(list.getJSONObject(j).optString("photo")))return true;
  }return false;
 }
 void refreshStockScreen(int k){
  int y=page.getParent() instanceof ScrollView?((ScrollView)page.getParent()).getScrollY():0;
  NotificationManager n=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);n.cancel(90000+k);n.cancel(93000+k);
  syncStock(this);draw();if(page.getParent() instanceof ScrollView){ScrollView sc=(ScrollView)page.getParent();sc.post(()->sc.scrollTo(0,y));}
 }
 void deleteStockPack(int k,int j){
  JSONObject stock=stocks(this).optJSONObject(k);if(stock==null)return;
  final String key;
  try{key=packs(stock).getJSONObject(j).toString();}catch(JSONException bad){return;}
  pillDialog().setTitle(label(R.string.hp_delete_pack_70)+displayPackNumber(stock,j)+"?")
   .setMessage(stockName(stock)+label(R.string.hp_the_pack_and_its_photo_will_be_removed_from_stock_y_76))
   .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_delete_68),(dialog,which)->{
    try{
     JSONArray all=stocks(this);JSONObject entry=all.getJSONObject(k);JSONArray list=packs(entry);
     JSONObject current=list.getJSONObject(j);if(!key.equals(current.toString()))throw new IOException();
     String photo=current.optString("photo");list.remove(j);recountStock(entry,list);
     boolean shared=!photo.isEmpty()&&photoStillUsed(all,photo);
     if(!prefs(this).edit().putString("stock_public_v1",all.toString()).commit())throw new IOException();
     File file=packagePhoto(photo);if(!shared&&file!=null)file.delete();
     refreshStockScreen(k);Toast.makeText(this,label(R.string.hp_pack_removed_from_stock_77),Toast.LENGTH_SHORT).show();
    }catch(Exception changed){Toast.makeText(this,label(R.string.hp_couldn_t_delete_this_pack_open_it_again_78),Toast.LENGTH_LONG).show();}
   }).show();
 }
 static final String DOCUMENTS_KEY="plan_documents";
 static JSONArray documents(Context c){return stored(c,DOCUMENTS_KEY);}
 static String documentFingerprint(String text){return PrescriptionFields.normalized(text);}
 static JSONObject documentById(JSONArray docs,String id){
  if(id==null||id.isEmpty())return null;
  for(int j=0;j<docs.length();j++){JSONObject d=docs.optJSONObject(j);if(d!=null&&id.equals(d.optString("id")))return d;}return null;
 }
 static JSONObject documentByText(JSONArray docs,String text){
  String key=documentFingerprint(text);for(int j=0;j<docs.length();j++){JSONObject d=docs.optJSONObject(j);if(d!=null&&key.equals(documentFingerprint(d.optString("text"))))return d;}return null;
 }
 static LinkedHashSet<String> documentIds(JSONObject row){
  LinkedHashSet<String> ids=new LinkedHashSet<>();if(row==null)return ids;JSONArray list=row.optJSONArray("prescription_document_ids");
  if(list!=null)for(int j=0;j<list.length();j++){String id=list.optString(j,"");if(!id.isEmpty())ids.add(id);}
  String old=row.optString("prescription_document_id");if(!old.isEmpty())ids.add(old);return ids;
 }
 static void setDocumentIds(JSONObject row,Collection<String> ids)throws JSONException{
  JSONArray values=new JSONArray();for(String id:ids)if(id!=null&&!id.isEmpty())values.put(id);
  if(values.length()==0){row.remove("prescription_document_id");row.remove("prescription_document_ids");}
  else row.put("prescription_document_id",values.optString(0)).put("prescription_document_ids",values);
 }
 static boolean linkedTo(JSONObject row,String id){return !id.isEmpty()&&documentIds(row).contains(id);}
 static JSONObject newDocument(String text)throws JSONException{
  return new JSONObject().put("id",UUID.randomUUID().toString()).put("text",text).put("created",LocalDateTime.now().toString()).put("title","");
 }
 static Set<String> documentSourceKeys(String text){
  HashSet<String> keys=new HashSet<>();for(String line:PrescriptionFields.groupLines(text)){String k=PrescriptionFields.sourceKey(line);if(!k.isEmpty())keys.add(k);}return keys;
 }
 void migratePrescriptionDocuments(){
  SharedPreferences p=prefs(this);String legacy=p.getString("plan_document","").trim();if(legacy.isEmpty())return;
  try{
   JSONArray docs=documents(this),schedule=rows(this);
   JSONObject doc=documentByText(docs,legacy);if(doc==null){doc=newDocument(legacy);docs.put(doc);}
   String id=doc.getString("id");Set<String> sources=documentSourceKeys(legacy);
   for(int j=0;j<schedule.length();j++){
    JSONObject row=schedule.optJSONObject(j);
    if(row!=null&&row.optBoolean("prescription_import")&&!archived(row)&&documentIds(row).isEmpty()&&sources.contains(PrescriptionFields.sourceKey(row.optString("note"))))setDocumentIds(row,Collections.singleton(id));
   }
   p.edit().putString(DOCUMENTS_KEY,docs.toString()).putString("rows",schedule.toString()).remove("plan_document").commit();
  }catch(JSONException invalid){/* Do not discard the legacy document on migration failure. */}
 }
 String documentTitle(JSONObject d){
  if(d==null)return label(R.string.plan_doc_unknown);
  String title=d.optString("title").trim();if(!title.isEmpty()&&!hideNames())return title;
  String prescriptionDate=PrescriptionFields.prescriptionDate(d.optString("text"));if(!prescriptionDate.isEmpty())return getString(R.string.plan_doc_written_date,DateTimeEntry.dateDisplay(LocalDate.parse(prescriptionDate),russianDates()));
  String created=d.optString("created");try{created=LocalDateTime.parse(created).format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"));}catch(RuntimeException invalid){}
  return getString(R.string.plan_doc_default,created);
 }
 String documentLabels(JSONObject row){
  LinkedHashSet<String> ids=documentIds(row);if(ids.isEmpty())return row.optBoolean("prescription_import")?label(R.string.plan_doc_unlinked):"";
  JSONArray docs=documents(this);ArrayList<String> labels=new ArrayList<>();
  for(String id:ids){JSONObject d=documentById(docs,id);if(d!=null)labels.add(documentTitle(d));}
  return labels.isEmpty()?label(R.string.plan_doc_unlinked):String.join(" · ",labels);
 }
 void managePrescriptionDocuments(){
  JSONArray docs=documents(this);if(docs.length()==0){pillDialog().setTitle(label(R.string.plan_docs_title)).setMessage(label(R.string.plan_docs_empty)).setPositiveButton(label(R.string.plan_import_title),(d,i)->planDocumentOptions()).setNegativeButton(label(R.string.hp_cancel_13),null).show();return;}
  ArrayList<String> ids=new ArrayList<>(),labels=new ArrayList<>();JSONArray schedule=rows(this);
  for(int j=docs.length()-1;j>=0;j--){JSONObject doc=docs.optJSONObject(j);if(doc==null)continue;String id=doc.optString("id");int count=0;for(int k=0;k<schedule.length();k++){JSONObject row=schedule.optJSONObject(k);if(row!=null&&!archived(row)&&linkedTo(row,id))count++;}
   ids.add(id);labels.add(documentTitle(doc)+"\n"+getString(R.string.plan_doc_entries,count));}
  pillDialog().setTitle(label(R.string.plan_docs_title)).setItems(labels.toArray(new String[0]),(d,i)->documentMenu(ids.get(i))).setNegativeButton(label(R.string.hp_close_98),null).show();
 }
 void documentMenu(String id){
  JSONObject doc=documentById(documents(this),id);if(doc==null){managePrescriptionDocuments();return;}
  pillDialog().setTitle(documentTitle(doc)).setItems(new String[]{label(R.string.plan_doc_open),label(R.string.plan_doc_rename),label(R.string.plan_doc_delete)},(d,i)->{
   if(i==0){planDocumentText(doc.optString("text"),id);return;}if(i==1){renamePrescriptionDocument(id);return;}previewDeletePrescription(id);
  }).setNegativeButton(label(R.string.hp_cancel_13),null).show();
 }
 void renamePrescriptionDocument(String id){
  JSONObject original=documentById(documents(this),id);if(original==null)return;
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),0);EditText title=field(fields,label(R.string.plan_doc_name),original.optString("title"));
  pillDialog().setTitle(label(R.string.plan_doc_rename)).setView(fields).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_save_264),(d,i)->{
   JSONArray docs=documents(this);JSONObject current=documentById(docs,id);if(current==null)return;
   try{String value=title.getText().toString().trim();current.put("title",value.length()>100?value.substring(0,100):value);if(prefs(this).edit().putString(DOCUMENTS_KEY,docs.toString()).commit())draw();}catch(JSONException invalid){}
  }).show();
 }
 static boolean rowHasHistory(JSONObject row,Map<String,?> ledger){
  if(archived(row))return true;
  String prefix="taken_"+row.optInt("id")+"_";for(String key:ledger.keySet())if(key.startsWith(prefix)||key.startsWith("stock_at_"+prefix))return true;
  return false;
 }
 static final class DocumentRemoval {
  final JSONArray rows,docs;final ArrayList<Integer> cancelled=new ArrayList<>();
  DocumentRemoval(JSONArray r,JSONArray d){rows=r;docs=d;}
 }
 static DocumentRemoval removePrescriptionDocument(JSONArray previous,JSONArray docs,String id,Map<String,?> ledger)throws JSONException{
  JSONArray remaining=new JSONArray(),keptDocs=new JSONArray();DocumentRemoval result=new DocumentRemoval(remaining,keptDocs);
  for(int j=0;j<docs.length();j++){JSONObject d=docs.optJSONObject(j);if(d!=null&&!id.equals(d.optString("id")))keptDocs.put(d);}
  for(int j=0;j<previous.length();j++){
   JSONObject row=previous.optJSONObject(j);if(row==null)continue;LinkedHashSet<String> ids=documentIds(row);
   if(!ids.remove(id)){remaining.put(row);continue;}
   JSONObject copy=new JSONObject(row.toString());setDocumentIds(copy,ids);
   if(!ids.isEmpty()){remaining.put(copy);continue;} // Still belongs to another prescription; leave its schedule intact.
   result.cancelled.add(row.optInt("id"));
   if(rowHasHistory(row,ledger)){copy.put("on",false).put("stopped_treatment",true);copy.remove("note");remaining.put(copy);}
  }
  return result;
 }
 void previewDeletePrescription(String id){
  SharedPreferences p=prefs(this);JSONArray docs=documents(this),schedule=rows(this);JSONObject doc=documentById(docs,id);
  if(doc==null)return;
  String originalDocs=docs.toString(),originalRows=schedule.toString();Map<String,?> ledger=p.getAll();Set<String> sources=documentSourceKeys(doc.optString("text"));
  int drafts=0,active=0,shared=0,historical=0,changed=0,unrelated=0;LinkedHashMap<String,Integer> names=new LinkedHashMap<>();HashSet<String> namesKeys=new HashSet<>();
  for(int j=0;j<schedule.length();j++){
   JSONObject row=schedule.optJSONObject(j);if(row==null||!linkedTo(row,id))continue;String name=row.optString("name");namesKeys.add(PrescriptionFields.normalized(name));
   if(archived(row)){historical++;continue;}
   names.put(name,names.getOrDefault(name,0)+1);
   if(documentIds(row).size()>1)shared++;else if(row.optBoolean("on"))active++;else drafts++;
   if(rowHasHistory(row,ledger))historical++;
   if(!sources.contains(PrescriptionFields.sourceKey(row.optString("note"))))changed++;
  }
  for(int j=0;j<schedule.length();j++){JSONObject row=schedule.optJSONObject(j);if(row!=null&&!archived(row)&&!linkedTo(row,id)&&namesKeys.contains(PrescriptionFields.normalized(row.optString("name"))))unrelated++;}
  StringBuilder summary=new StringBuilder(getString(R.string.plan_doc_delete_counts,active,drafts,shared,historical,unrelated)).append("\n\n");
  if(changed>0)summary.append(getString(R.string.plan_doc_changed,changed)).append("\n\n");
  for(Map.Entry<String,Integer> entry:names.entrySet())summary.append("• ").append(hideNames()?label(R.string.hp_hidden_188):PrescriptionFields.displayName(entry.getKey())).append(" — ").append(entry.getValue()).append("\n");
  summary.append("\n").append(label(R.string.plan_doc_delete_guard));
  pillDialog().setTitle(label(R.string.plan_doc_delete)).setMessage(summary.toString())
   .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.plan_doc_delete),(d,i)->{
    if(!originalRows.equals(rows(this).toString())||!originalDocs.equals(documents(this).toString())){Toast.makeText(this,label(R.string.plan_doc_changed_retry),Toast.LENGTH_LONG).show();return;}
    try{
     DocumentRemoval result=removePrescriptionDocument(schedule,docs,id,p.getAll());
     if(!p.edit().putString("rows",result.rows.toString()).putString(DOCUMENTS_KEY,result.docs.toString()).commit())throw new IOException();
     AlarmManager alarms=(AlarmManager)getSystemService(ALARM_SERVICE);NotificationManager notices=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
     for(int rowId:result.cancelled){alarms.cancel(alarm(this,rowId,ALARM,0));notices.cancel(rowId);}
     courseRow=-1;focusLiveTime="";syncStock(this);syncLive(this);draw();
     Toast.makeText(this,label(R.string.plan_doc_deleted),Toast.LENGTH_LONG).show();
    }catch(JSONException|IOException failed){Toast.makeText(this,label(R.string.plan_import_failed),Toast.LENGTH_LONG).show();}
   }).show();
 }
 void planDocumentOptions(){
  String[] options=documents(this).length()==0?new String[]{label(R.string.hp_choose_pdf_photo_or_text_79),label(R.string.hp_paste_text_80)}:
   new String[]{label(R.string.hp_choose_pdf_photo_or_text_79),label(R.string.hp_paste_text_80),label(R.string.plan_docs_title)};
  pillDialog().setTitle(label(R.string.plan_import_title)).setItems(options,(dialog,i)->{
   if(i==1){planDocumentText("");return;}if(i==2){managePrescriptionDocuments();return;}
   Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
    .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/*","text/plain"});startActivityForResult(pick,PLAN_DOC);
  }).setNegativeButton(label(R.string.hp_cancel_13),null).show();
 }
 void planDocumentText(String raw){planDocumentText(raw,"");}
 void planDocumentText(String raw,String documentId){
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),0);
  add(fields,t(label(R.string.plan_import_review_text),14,SUB,false),8);
  EditText entry=field(fields,label(R.string.hp_medications_from_the_prescription_83),raw.length()>30000?raw.substring(0,30000):raw);
  entry.setSingleLine(false);entry.setMinLines(5);entry.setMaxLines(12);
  AlertDialog d=pillDialog().setTitle(label(R.string.hp_review_prescription_text_84)).setView(fields)
   .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.plan_import_select),null).create();d.show();
  d.getButton(-1).setOnClickListener(v->{
   String text=entry.getText().toString().trim();
   if(text.isEmpty()){entry.setError(label(R.string.hp_no_text_found_paste_the_instructions_manually_86));return;}
   d.dismiss();planDocumentLines(text,documentId);
  });
 }
 void planDocumentLines(String text,String documentId){
  ArrayList<String> lines=new ArrayList<>(PrescriptionFields.groupLines(text));
  if(lines.isEmpty()){planDocumentText(text,documentId);return;}
  if(lines.size()>100){Toast.makeText(this,label(R.string.plan_import_too_many),Toast.LENGTH_LONG).show();planDocumentText(text,documentId);return;}
  LinearLayout layout=col();layout.setPadding(dp(18),0,dp(18),dp(8));ScrollView sc=new ScrollView(this);sc.addView(layout);
  add(layout,t(label(R.string.plan_import_lines_hint),14,SUB,false),12);
  ArrayList<CheckBox> chosen=new ArrayList<>();ArrayList<EditText> names=new ArrayList<>();
  ArrayList<PrescriptionFields> parsed=new ArrayList<>();ArrayList<String[]> selectedProducts=new ArrayList<>();
  for(String line:lines){
   PrescriptionFields fields=PrescriptionFields.parse(line);parsed.add(fields);String[] selected={"",""};selectedProducts.add(selected);
   CheckBox check=new CheckBox(this);check.setText(line);check.setTextColor(FG);chosen.add(check);add(layout,check,2);
   LinearLayout detail=col();add(layout,detail,8);detail.setVisibility(View.GONE);
   EditText name=field(detail,label(R.string.hp_name_31),fields.name);names.add(name);
   add(detail,t(planFieldSummary(fields),13,SUB,false),8);
   TextView match=t(label(R.string.plan_match_waiting),13,SUB,false);add(detail,match,4);
   ArrayList<PlanProduct> matches=new ArrayList<>();String[] queried={""};boolean[] working={false};
   Runnable lookup=()->{
    String query=name.getText().toString().trim();selected[0]="";selected[1]="";matches.clear();queried[0]=query;
    if(query.isEmpty()){match.setText(label(R.string.plan_match_enter));return;}
    working[0]=true;match.setText(label(R.string.plan_match_searching));
    Context app=getApplicationContext();
    ArrayList<PlanProduct> available=planCabinetProducts(query);
    PACK_OCR.execute(()->{
     List<String[]> records=Collections.emptyList();boolean ok=true;
     try{records=OfficialCatalog.searchName(app,query);}catch(IOException|RuntimeException invalid){ok=false;}
     ArrayList<PlanProduct> found=new ArrayList<>(available);
     ArrayList<PlanProduct> registry=new ArrayList<>();
     for(String[] r:records){String title=r[0]+" • "+r[2]+" • "+r[3]+" • "+r[4];int fit=PrescriptionFields.productFit(line,r[2],r[3]);
      int status=fit<0?R.string.plan_match_conflict:fit==2?R.string.plan_match_precise:fit==1?R.string.plan_match_partial:R.string.plan_match_name_only;
      registry.add(new PlanProduct(r[0],label(R.string.plan_match_registry)+": "+title+" — "+label(status),title,false,fit));
     }
     registry.sort((a,b)->Integer.compare(b.fit,a.fit));found.addAll(registry);
     final boolean success=ok;
     runOnUiThread(()->{
      if(isFinishing()||isDestroyed()||!queried[0].equals(query)||!name.getText().toString().trim().equals(query))return;
      working[0]=false;matches.clear();matches.addAll(found);
      String msg=getString(R.string.plan_match_counts,available.size(),found.size()-available.size());
      match.setText(msg+(success?"":"\n"+label(R.string.plan_match_unavailable)));
     });
    });
   };
   add(detail,btn(label(R.string.plan_match_check),false,lookup),4);
   add(detail,btn(label(R.string.plan_match_choose),false,()->{
    if(working[0]&&queried[0].equals(name.getText().toString().trim())){Toast.makeText(this,label(R.string.plan_match_searching),Toast.LENGTH_SHORT).show();return;}
    if(!queried[0].equals(name.getText().toString().trim())){lookup.run();return;}
    if(matches.isEmpty()){Toast.makeText(this,label(R.string.plan_match_no_results),Toast.LENGTH_LONG).show();return;}
    ArrayList<PlanProduct> snapshot=new ArrayList<>(matches);
    String[] choices=new String[snapshot.size()];for(int i=0;i<choices.length;i++)choices[i]=snapshot.get(i).label;
    AlertDialog chooser=pillDialog().setTitle(label(R.string.plan_match_choose)).setItems(choices,null).setNegativeButton(label(R.string.hp_cancel_13),null).create();
    showStep(dialogFor(name),chooser);
    chooser.getListView().setOnItemClickListener((list,item,i,id)->{
     PlanProduct choice=snapshot.get(i);
     showStep(chooser,pillDialog().setTitle(label(R.string.plan_match_verify)).setMessage(choice.label+"\n\n"+label(R.string.plan_match_verify_hint))
      .setNegativeButton(label(R.string.hp_cancel_13),null)
      .setPositiveButton(label(R.string.hp_confirm_250),(dialog,n)->{name.setText(choice.name);selected[0]=choice.details;selected[1]=choice.name;queried[0]=choice.name;match.setText(choice.label);chooser.dismiss();}).create());
    });
   }),4);
   check.setOnCheckedChangeListener((b,on)->{detail.setVisibility(on?View.VISIBLE:View.GONE);if(on&&!queried[0].equals(name.getText().toString().trim()))lookup.run();});
  }
  AlertDialog d=formDialog().setTitle(label(R.string.plan_import_select)).setView(sc)
   .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.plan_import_create),null).create();d.show();
  d.getButton(-1).setOnClickListener(v->{
   ArrayList<ImportCandidate> candidates=new ArrayList<>();
   for(int j=0;j<lines.size();j++)if(chosen.get(j).isChecked()){
    String name=names.get(j).getText().toString().trim();if(name.isEmpty()){names.get(j).setError(label(R.string.hp_enter_a_name_265));return;}
    PrescriptionFields fields=parsed.get(j);String[] choice=selectedProducts.get(j);String product=choice[1].equals(name)?choice[0]:"";
    for(int slot=0;slot<fields.slots;slot++){
     String time=slot<fields.times.size()?fields.times.get(slot):"";
     String note=lines.get(j)+(fields.slots>1?"\n"+getString(R.string.plan_import_slot,slot+1,fields.slots):"")+(product.isEmpty()?"":"\n"+label(R.string.plan_match_selected)+": "+product);
     String[] dates=PrescriptionFields.suggestedCourseDates(fields.start,fields.end,PrescriptionFields.prescriptionDate(text),PrescriptionFields.durationDays(note));
     candidates.add(new ImportCandidate(name,fields.dose,time,dates[0],dates[1],note,slot+1,fields.slots,!dates[0].equals(fields.start)||!dates[1].equals(fields.end)));
    }
   }
   if(candidates.isEmpty()){Toast.makeText(this,label(R.string.plan_import_choose_one),Toast.LENGTH_LONG).show();return;}
   reviewPrescriptionImport(text,documentId,candidates,d);
  });
 }
 static final class ImportCandidate{
  final String name,dose,time,start,end,note;final int slot,total;final boolean dateSuggested;
  ImportCandidate(String n,String d,String t,String s,String e,String q,int i,int count,boolean suggested){name=n;dose=d;time=t;start=s;end=e;note=q;slot=i;total=count;dateSuggested=suggested;}
  String identity(){return PrescriptionFields.importKey(note,slot,total);}
 }
 static boolean sameNameForImport(JSONObject row,ImportCandidate c){return PrescriptionFields.normalized(row.optString("name")).equals(PrescriptionFields.normalized(c.name));}
 static boolean rangesOverlap(String start,String end,String otherStart,String otherEnd){
  try{
   LocalDate s=start.isEmpty()?null:LocalDate.parse(start),e=end.isEmpty()?null:LocalDate.parse(end),os=otherStart.isEmpty()?null:LocalDate.parse(otherStart),oe=otherEnd.isEmpty()?null:LocalDate.parse(otherEnd);
   return !(e!=null&&os!=null&&e.isBefore(os))&&!(oe!=null&&s!=null&&oe.isBefore(s));
  }catch(RuntimeException invalid){return true;}
 }
 static boolean sameImportedInstruction(JSONObject row,ImportCandidate c){
  if(!row.optBoolean("prescription_import")||!sameNameForImport(row,c))return false;
  int[] at=prescriptionSlots(row);String identity=PrescriptionFields.importKey(row.optString("note"),at[0],at[1]);if(identity.isEmpty()||!identity.equals(c.identity()))return false;
  return (c.dose.isEmpty()||PrescriptionFields.normalized(c.dose).equals(PrescriptionFields.normalized(row.optString("dose"))))&&
   (c.time.isEmpty()||c.time.equals(row.optString("time")))&&(c.start.isEmpty()||c.start.equals(row.optString("start")))&&(c.end.isEmpty()||c.end.equals(row.optString("end")));
 }
 void reviewPrescriptionImport(String text,String preferredId,ArrayList<ImportCandidate> candidates,AlertDialog selection){
  migratePrescriptionDocuments();removeDuplicatePrescriptionDrafts();
  JSONArray docs=documents(this),schedule=rows(this);String originalDocs=docs.toString(),originalRows=schedule.toString();
  JSONObject doc=preferredId.isEmpty()?documentByText(docs,text):documentById(docs,preferredId);
  if(!preferredId.isEmpty()&&doc==null){Toast.makeText(this,label(R.string.plan_doc_changed_retry),Toast.LENGTH_LONG).show();return;}
  try{if(doc==null){doc=newDocument(text);docs.put(doc);}else doc.put("text",text);}catch(JSONException invalid){Toast.makeText(this,label(R.string.plan_import_failed),Toast.LENGTH_LONG).show();return;}
  final String id=doc.optString("id");ArrayList<ImportCandidate> fresh=new ArrayList<>(),conflicts=new ArrayList<>();
  LinkedHashMap<ImportCandidate,Integer> shared=new LinkedHashMap<>();HashSet<String> selectedKeys=new HashSet<>();int already=0;
  for(ImportCandidate candidate:candidates){
   String identity=candidate.identity();if(!identity.isEmpty()&&!selectedKeys.add(identity)){already++;continue;}
   ArrayList<JSONObject> exact=new ArrayList<>();boolean present=false,overlap=false;
   for(int j=0;j<schedule.length();j++){
    JSONObject row=schedule.optJSONObject(j);if(row==null||archived(row)||quickIntake(row))continue;
    int[] at=prescriptionSlots(row);String rowIdentity=PrescriptionFields.importKey(row.optString("note"),at[0],at[1]);
    if(linkedTo(row,id)&&!identity.isEmpty()&&identity.equals(rowIdentity)){present=true;break;}
    if(!sameNameForImport(row,candidate)||!rangesOverlap(candidate.start,candidate.end,row.optString("start"),row.optString("end")))continue;
    overlap=true;
    if(!documentIds(row).isEmpty()&&sameImportedInstruction(row,candidate))exact.add(row);
   }
   if(present){already++;continue;}
   if(exact.size()==1){shared.put(candidate,exact.get(0).optInt("id"));continue;}
   if(overlap){conflicts.add(candidate);continue;}
   fresh.add(candidate);
  }
  final int skipped=already;
  final JSONArray readyDocs=docs;
  java.util.function.Consumer<Boolean> finish=separate->{
   if(!originalRows.equals(rows(this).toString())||!originalDocs.equals(documents(this).toString())){Toast.makeText(this,label(R.string.plan_doc_changed_retry),Toast.LENGTH_LONG).show();return;}
   try{
    JSONArray current=rows(this);HashSet<Integer> ids=new HashSet<>();
    for(int j=0;j<current.length();j++){JSONObject row=current.optJSONObject(j);if(row!=null)ids.add(row.optInt("id"));}
    ArrayList<ImportCandidate> create=new ArrayList<>(fresh);int linked=0;
    if(separate){create.addAll(shared.keySet());create.addAll(conflicts);}
    else for(Map.Entry<ImportCandidate,Integer> entry:shared.entrySet()){
     for(int j=0;j<current.length();j++){JSONObject row=current.optJSONObject(j);if(row!=null&&row.optInt("id")==entry.getValue()){LinkedHashSet<String> refs=documentIds(row);refs.add(id);setDocumentIds(row,refs);linked++;break;}}
    }
    int next=(int)(System.currentTimeMillis()%1000000000)+100000;
    for(ImportCandidate candidate:create){
     while(ids.contains(next))next++;ids.add(next);
     JSONObject row=item(next++,candidate.name,candidate.dose,candidate.time,candidate.start,candidate.end,false,0,candidate.note);
     row.put("prescription_import",true).put("prescription_slot",candidate.slot).put("prescription_slots",candidate.total);if(candidate.dateSuggested)row.put("prescription_date_suggested",true);setDocumentIds(row,Collections.singleton(id));current.put(row);
    }
    if(!prefs(this).edit().putString("rows",current.toString()).putString(DOCUMENTS_KEY,readyDocs.toString()).commit())throw new IOException();
    selection.dismiss();stockTab=false;all=true;draw();
    Toast.makeText(this,getString(R.string.plan_doc_import_result,create.size(),linked,skipped+(separate?0:conflicts.size())),Toast.LENGTH_LONG).show();
   }catch(JSONException|IOException failed){Toast.makeText(this,label(R.string.plan_import_failed),Toast.LENGTH_LONG).show();}
  };
  if(shared.isEmpty()&&conflicts.isEmpty()){finish.accept(false);return;}
  StringBuilder msg=new StringBuilder(getString(R.string.plan_doc_import_compare,fresh.size(),shared.size(),conflicts.size(),already)).append("\n\n");
  LinkedHashSet<String> names=new LinkedHashSet<>();for(ImportCandidate c:shared.keySet())names.add(c.name);for(ImportCandidate c:conflicts)names.add(c.name);for(String name:names)msg.append("• ").append(hideNames()?label(R.string.hp_hidden_188):PrescriptionFields.displayName(name)).append("\n");
  msg.append("\n").append(label(R.string.plan_doc_overlap_hint));
  AlertDialog comparison=pillDialog().setTitle(label(R.string.plan_doc_compare_title)).setMessage(msg.toString())
   .setNegativeButton(label(R.string.hp_cancel_13),null)
   .setPositiveButton(label(R.string.plan_doc_without_duplicates),(d,w)->finish.accept(false))
   .setNeutralButton(label(R.string.plan_doc_add_separately),null).create();
  showStep(selection,comparison);
  comparison.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v->{
   AlertDialog confirmation=pillDialog().setTitle(label(R.string.plan_doc_add_separately)).setMessage(label(R.string.plan_doc_separate_warning))
    .setNegativeButton(label(R.string.hp_cancel_13),null)
    .setPositiveButton(label(R.string.hp_confirm_250),(dd,ww)->{finish.accept(true);comparison.dismiss();}).create();
   showStep(comparison,confirmation);
  });
 }
 static final class PlanProduct {
  final String name,label,details;final boolean cabinet;final int fit;
  PlanProduct(String n,String l,String d,boolean c){this(n,l,d,c,0);} PlanProduct(String n,String l,String d,boolean c,int f){name=n;label=l;details=d;cabinet=c;fit=f;}
 }
 ArrayList<PlanProduct> planCabinetProducts(String name){
  ArrayList<PlanProduct> found=new ArrayList<>();JSONArray a=stocks(this);
  for(int j=0;j<a.length();j++){
   JSONObject m=a.optJSONObject(j);if(m==null||!PrescriptionFields.normalized(stockName(m)).equals(PrescriptionFields.normalized(name)))continue;
   LinkedHashSet<String> variants=new LinkedHashSet<>();
   try{for(Batch b:batches(m)){
    JSONObject info=b.o.optJSONObject("product_profile");if(info==null)continue;
    String description=(info.optString("trade")+" "+info.optString("strength")+" "+info.optString("form")+" "+info.optString("maker")).trim();
    if(!description.isEmpty())variants.add(description);
   }}catch(JSONException invalid){}
   String desc=variants.isEmpty()?stockName(m):String.join(" / ",variants);
   found.add(new PlanProduct(stockName(m),label(R.string.plan_match_cabinet)+": "+desc+" • "+stockCount(m),desc,true));
  }
  return found;
 }
 String planFieldSummary(PrescriptionFields fields){
  String unknown=label(R.string.plan_import_check_missing);
  String time=fields.times.isEmpty()?unknown:String.join(", ",fields.times);
  String dose=fields.dose.isEmpty()?unknown:fields.dose;
  String dates=fields.start.isEmpty()||fields.end.isEmpty()?unknown:fields.start+" — "+fields.end;
  return getString(R.string.plan_import_summary,dose,time,fields.slots,dates);
 }
 void documentOptions(){
  pillDialog().setTitle(label(R.string.hp_prescription_report_48))
   .setItems(new String[]{label(R.string.hp_choose_pdf_photo_or_text_79),label(R.string.hp_paste_text_80),label(R.string.hp_use_current_schedule_81)},(d,i)->{
    if(i==2){showStockReport(null);return;}if(i==1){documentText("");return;}
    Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
      .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/*","text/plain"});startActivityForResult(pick,STOCK_DOC);
   }).setNegativeButton(label(R.string.hp_cancel_13),null).show();
 }
 void documentText(String original){
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),0);
  add(fields,t(label(R.string.hp_review_the_extracted_text_this_report_does_not_chan_82),14,SUB,false),8);
  EditText entry=field(fields,label(R.string.hp_medications_from_the_prescription_83),original.length()>30000?original.substring(0,30000):original);
  entry.setSingleLine(false);entry.setMinLines(4);entry.setMaxLines(10);
  pillDialog().setTitle(label(R.string.hp_review_prescription_text_84)).setView(fields).setNegativeButton(label(R.string.hp_cancel_13),null)
  .setPositiveButton(label(R.string.hp_view_report_85),(d,i)->{String txt=entry.getText().toString().trim();if(txt.isEmpty()){Toast.makeText(this,label(R.string.hp_no_text_found_paste_the_instructions_manually_86),Toast.LENGTH_LONG).show();return;}showStockReport(txt);}).show();
 }
 void showStockReport(String document){
  JSONArray inventory=stocks(this),plan=rows(this);
  LinkedHashMap<String,JSONObject> byName=new LinkedHashMap<>();
  for(int j=0;j<inventory.length();j++){JSONObject o=inventory.optJSONObject(j);if(o!=null)byName.putIfAbsent(stockKey(o),o);}
  for(int j=0;j<plan.length();j++){JSONObject o=plan.optJSONObject(j);if(o!=null&&o.optBoolean("on"))byName.putIfAbsent(o.optString("name").trim().toLowerCase(Locale.ROOT),null);}
  StringBuilder buy=new StringBuilder(), enough=new StringBuilder(), verify=new StringBuilder();
  for(Map.Entry<String,JSONObject> e:byName.entrySet()){
   JSONObject item=e.getValue();String name=item==null?e.getKey():stockName(item);if(!hasCurrentPlan(this,name))continue;
   if(document!=null&&!document.toLowerCase(Locale.ROOT).contains(name.toLowerCase(Locale.ROOT)))continue;
   StockForecast f=item==null?null:precise(this,item);
   if(f==null){verify.append("• ").append(name).append(label(R.string.hp_check_the_stock_dosage_form_and_schedule_87)).append((char)10);continue;}
   String strength=matchRow(this,item).optString("dose");
   StringBuilder group=f.finished?enough:buy;
   group.append("• ").append(name).append(" · ").append(strength).append(" — ");
   if(f.approximate)group.append(label(R.string.measure_approx_tag)).append(" ");
   if(f.finished)group.append(courseResult(f));
   else {group.append(label(R.string.hp_first_dose_not_covered_89)).append(f.missing.format(stockClock(this)));if(f.shortage>0&&f.courseBound)group.append(StockMeasure.measured(f.unit)?" · "+getString(R.string.measure_need,amountText(f.shortage,f.unit)):label(R.string.hp_get_90)+f.shortage+label(R.string.hp_units_to_finish_the_course_91));}
   group.append((char)10);
  }
  if(document!=null)verify.append(label(R.string.hp_matched_by_name_check_the_dosage_form_strength_and_92));
  if(buy.length()+enough.length()+verify.length()==0)verify.append(label(R.string.hp_no_confirmed_entries_to_compare_93));
  LinearLayout container=col();container.setPadding(dp(18),0,dp(18),dp(10));ScrollView sc=new ScrollView(this);sc.addView(container);
  stockReportSection(container,label(R.string.hp_to_buy_94),buy,WARN);
  stockReportSection(container,label(R.string.hp_enough_in_stock_95),enough,MINT);
  stockReportSection(container,label(R.string.hp_needs_review_96),verify,SUB);
  AlertDialog.Builder d=pillDialog().setTitle(label(R.string.hp_medicine_cabinet_report_97)).setView(sc).setNegativeButton(label(R.string.hp_close_98),null);
  if(buy.length()>0)d.setPositiveButton(label(R.string.hp_copy_list_99),(dlg,which)->{
   android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
   ClipData clip=ClipData.newPlainText(label(R.string.hp_shopping_list_100),buy.toString());if(Build.VERSION.SDK_INT>=24){PersistableBundle meta=new PersistableBundle();meta.putBoolean("android.content.extra.IS_SENSITIVE",true);clip.getDescription().setExtras(meta);}cb.setPrimaryClip(clip);
  });d.show();
 }
 void stockReportSection(LinearLayout host,String label,StringBuilder content,int color){
  if(content.length()==0)return;LinearLayout card=col();card.setPadding(dp(13),dp(11),dp(13),dp(12));card.setBackground(framed(SUR,EDGE,15));
  add(card,t(label,17,color,true),5);add(card,t(content.toString().trim(),14,FG,false),0);add(host,card,8);
 }
 static boolean courseArchived(Context c,JSONObject stock){
  JSONArray a=rows(c);boolean matched=false;
  for(int i=0;i<a.length();i++){JSONObject r=a.optJSONObject(i);if(r==null||!r.optBoolean("on")||!sameName(stock,r))continue;matched=true;
   try{if(!LocalDate.now().isAfter(LocalDate.parse(r.optString("end"))))return false;}catch(RuntimeException bad){return false;}
  }return matched;
 }
 void editStock(int k){editStock(k,-1,false);}
 void editStock(int k,int found,boolean scanned){editStock(k,found,scanned,null,0);}
 void editStock(int k,int found,boolean scanned,Bundle restored){editStock(k,found,scanned,restored,restored==null?0:restored.getInt("packIndex",0));}
 void editStock(int k,int found,boolean scanned,Bundle restored,int packIndex){
  final boolean newMed=k==NEW_MED;
  final String[] ref=newMed&&restored!=null?restored.getStringArray("catalogRef"):null;
  final String[] ocr=newMed&&restored!=null?restored.getStringArray("photoFields"):null;
  final String[] ocrLines=newMed&&restored!=null?restored.getStringArray("photoLines"):null;
  final int info=newMed&&restored!=null?restored.getInt("catalogInfo"):0;
  final String suggested=newMed&&restored!=null?restored.getString("suggested",""):"";
  JSONObject o=newMed?stockData(k,-1,0,"","",false):stocks(this).optJSONObject(k);if(o==null)return;
  JSONObject initial;
  try{initial=scanned?new JSONObject():packs(o).getJSONObject(packIndex);}catch(Exception bad){return;}
  if(restored!=null){pendingPackPhoto=restored.getString("photo");pendingCode=PackCodes.Result.restore(restored);}
  final String pending=scanned?pendingPackPhoto:null;
  final PackCodes.Result codes=pendingCode;
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),0);ScrollView sc=new ScrollView(this);sc.addView(fields);
  String firstName=suggested;
  if(newMed&&codes!=null){try{int linked=stockByGtin(stocks(this),codes.gtin);if(linked>=0)firstName=stockName(stocks(this).getJSONObject(linked));}catch(JSONException invalid){}}
  if(newMed&&firstName.isEmpty()&&ref!=null)firstName=ref[0];
  if(newMed&&firstName.isEmpty()&&ocr!=null)firstName=ocr[0];
  final EditText drugName=newMed?field(fields,label(R.string.hp_name_31),firstName):null;
  final int[] newShape={restored==null?0:validShape(restored.getInt("cabShape",0))};final boolean[] newShapeChanged={restored!=null&&restored.getBoolean("cabShapeChanged")};
  MedicineAppearance.State newAppearance=new MedicineAppearance.State(restored==null?null:restored.getString("recapColor"),restored==null?null:restored.getString("recapCategory"),restored==null?null:restored.getString("recapForm"));
  if(restored!=null){newAppearance.bottle=MedicineAppearance.normalizeColor(restored.getString("recapBottle"));newAppearance.categoryManual=restored.getBoolean("categoryManual");newAppearance.categorySuggested=restored.getBoolean("categorySuggested");}
  if(newMed&&ref!=null&&newAppearance.form.equals("unknown")&&CatalogPack.isSachet(ref))newAppearance.form="sachet";
  if(newMed&&ref!=null)newAppearance.suggestCategory(MedicineClassification.category(ref));
  if(newMed&&ref==null&&ocr!=null&&newAppearance.form.equals("unknown")&&explicitForm(ocr[2]).equals("sachet"))newAppearance.form="sachet";
  final LinearLayout appearanceFields=col();
  if(newMed){add(appearanceFields,medicineVisualEditor(newShape,newShapeChanged,newAppearance,"unknown"),8);
   add(appearanceFields,t(label(R.string.med_appearance_category),13,SUB,true),2);add(appearanceFields,MedicineAppearance.categoryPicker(this,newAppearance),8);suggestMedicineGroup(drugName,newAppearance);add(appearanceFields,t(label(R.string.med_appearance_group_hint),12,SUB,false),4);
  }
  if(newMed&&info!=0)add(fields,t(label(info),13,ref==null?SUB:MINT,true),8);
  if(newMed&&pending!=null){
   LinearLayout actions=row();
   share(actions,btn(label(R.string.hp_view_photo_65),false,()->showPackagePhoto(pending)),0);
   if(ocrLines!=null&&ocrLines.length>0)share(actions,btn(label(R.string.cab_pick_name_line),false,()->{
    showStep(stockDialog,pillDialog().setTitle(label(R.string.cab_pick_name_line)).setItems(ocrLines,(dlg,i)->drugName.setText(ocrLines[i]))
     .setNegativeButton(label(R.string.hp_cancel_13),null).create());
   }),8);
   add(fields,actions,7);
  }
  if(newMed&&ref!=null){
   String count=found>0?Integer.toString(found):label(R.string.catalog_not_entered);
   String source=String.join(" · ",Arrays.asList(ref[0],ref[2],ref[3],CatalogPack.volume(ref)).stream().filter(x->!x.isEmpty()).toArray(String[]::new));
   add(fields,t(source+(found>0?"\n"+label(R.string.hp_units_in_a_full_pack_106)+": "+count:""),13,SUB,false),8);
  }
  if(scanned&&!newMed)add(fields,t(found>0?label(R.string.hp_from_photo_101)+found+label(R.string.hp_units_check_against_the_pack_102):label(R.string.hp_enter_the_number_manually_if_it_wasn_t_recognized_103),14,found>0?MINT:SUB,true),10);
  JSONObject matching=matchRow(this,o);if(matching!=null)add(fields,t(label(R.string.hp_schedule_104)+matching.optString("dose")+label(R.string.hp_only_add_the_same_strength_and_dosage_form_105),13,SUB,false),10);
  EditText pack=field(fields,label(R.string.hp_units_in_a_full_pack_106),found>0?String.valueOf(found):initial.optInt("pack",-1)<0?"":String.valueOf(initial.optInt("pack")));
  final int shown=packRemaining(this,o,scanned?-1:packIndex,initial.optInt("q",-1));
  EditText q=field(fields,label(R.string.hp_units_remaining_107),scanned&&found>0&&!newMed?String.valueOf(found):shown<0?"":String.valueOf(shown));
  TextView packLabel=(TextView)fields.getChildAt(fields.indexOfChild(pack)-1);
  TextView qLabel=(TextView)fields.getChildAt(fields.indexOfChild(q)-1);
  String sizeHint=ref!=null?CatalogPack.volume(ref):ocr==null?"":ocr[4],formHint=ref!=null?ref[3]:ocr==null?"":ocr[2];
  String units0=scanned?(found>0?StockMeasure.PCS:StockMeasure.detect(sizeHint,formHint,ref==null?"":ref[6])):packUnit(initial);
  if(newMed&&CatalogPack.isSachet(ref))units0=StockMeasure.PCS;
  if(scanned&&!newMed&&StockMeasure.measured(stockUnit(o)))units0=stockUnit(o);
  final String[] unit={restored==null?units0:restored.getString("measureUnit",units0)};
  final String[] unitOptions={StockMeasure.PCS,StockMeasure.ML,StockMeasure.GRAM,StockMeasure.DOSES,StockMeasure.DROPS};
  int[] unitLabels={R.string.measure_pcs,R.string.measure_ml,R.string.measure_g,R.string.measure_doses,R.string.measure_drops};
  String[] unitNames=Arrays.stream(unitLabels).mapToObj(this::label).toArray(String[]::new);
  TextView unitButton=btn("",false,()->{});
  fields.addView(unitButton,fields.indexOfChild(packLabel),new LinearLayout.LayoutParams(-1,-2));
  CheckBox unknownAmount=new CheckBox(this);unknownAmount.setText(label(R.string.measure_unknown));unknownAmount.setTextColor(FG);
  add(fields,unknownAmount,3);
  TextView measureHint=t(label(R.string.measure_manual),13,SUB,false);add(fields,measureHint,5);
  TextView pcsHint=t(label(found>0?R.string.cab_remaining_help:R.string.cab_photo_units_hint),13,SUB,false);if(newMed)add(fields,pcsHint,5);
  CheckBox estimate=new CheckBox(this);estimate.setText(label(R.string.measure_estimate));estimate.setTextColor(FG);
  estimate.setChecked(restored==null?initial.optBoolean("measure_estimate"):restored.getBoolean("measureEstimated",initial.optBoolean("measure_estimate")));
  final String[] ratio={restored==null?initial.optString("measure_drops_per_ml"):restored.getString("measureRatio",initial.optString("measure_drops_per_ml")),restored==null?initial.optString("measure_bottle_ml"):restored.getString("measureBottleMl",initial.optString("measure_bottle_ml"))};
  TextView calcDrops=btn(label(R.string.measure_calc_drops),false,()->dropsCalculator(sizeHint,ratio,pack,estimate));
  add(fields,calcDrops,5);add(fields,estimate,5);
  TextView calcUsed=btn("",false,()->usedCalculator(newMed?drugName.getText().toString().trim():stockName(o),unit[0],pack,q,unknownAmount));add(fields,calcUsed,5);
  Runnable changeLabels=()->{
   String selected=unit[0];boolean measured=StockMeasure.measured(selected);
   int pos=Arrays.asList(unitOptions).indexOf(selected);if(pos<0)pos=0;
   unitButton.setText(label(R.string.measure_label)+": "+unitNames[pos]);
   calcUsed.setText(label(StockMeasure.ML.equals(selected)?R.string.measure_volume_calc:R.string.measure_used));
   packLabel.setText(label(StockMeasure.ML.equals(selected)?R.string.measure_full_ml:StockMeasure.GRAM.equals(selected)?R.string.measure_full_g:StockMeasure.DOSES.equals(selected)?R.string.measure_full_doses:StockMeasure.DROPS.equals(selected)?R.string.measure_full_drops:R.string.hp_units_in_a_full_pack_106));
   qLabel.setText(label(StockMeasure.ML.equals(selected)?R.string.measure_left_ml:StockMeasure.GRAM.equals(selected)?R.string.measure_left_g:StockMeasure.DOSES.equals(selected)?R.string.measure_left_doses:StockMeasure.DROPS.equals(selected)?R.string.measure_left_drops:R.string.hp_units_remaining_107));
   int inputType=android.text.InputType.TYPE_CLASS_NUMBER|(StockMeasure.scaled(selected)?android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL:0);
   pack.setInputType(inputType);q.setInputType(inputType);
   unknownAmount.setVisibility(measured?View.VISIBLE:View.GONE);measureHint.setVisibility(measured?View.VISIBLE:View.GONE);
   calcDrops.setVisibility(StockMeasure.DROPS.equals(selected)?View.VISIBLE:View.GONE);estimate.setVisibility(StockMeasure.DROPS.equals(selected)?View.VISIBLE:View.GONE);
   pcsHint.setVisibility(measured?View.GONE:View.VISIBLE);q.setEnabled(!measured||!unknownAmount.isChecked());
  };
  if(StockMeasure.measured(unit[0])){
   int capacity=scanned?StockMeasure.explicit(sizeHint,unit[0]):initial.optInt("measure_full",-1);
   pack.setText(StockMeasure.input(capacity,unit[0]));q.setText(scanned?"":StockMeasure.input(shown,unit[0]));
   unknownAmount.setChecked(!scanned&&shown<0);
  }
  unknownAmount.setOnCheckedChangeListener((check,unknownNow)->{if(unknownNow)q.setText("");changeLabels.run();});
  changeLabels.run();
  unitButton.setOnClickListener(v->selectInline(unitButton,unitNames,Arrays.asList(unitOptions).indexOf(unit[0]),which->{
   String next=unitOptions[which];
   if(!next.equals(unit[0])){
    unit[0]=next;unknownAmount.setChecked(false);estimate.setChecked(false);ratio[0]="";ratio[1]="";
    pack.setText(StockMeasure.input(StockMeasure.measured(next)?StockMeasure.explicit(sizeHint,next):found,next));q.setText("");
    changeLabels.run();
   }
  }));
  LinearLayout expiryRow=row(),expiryColumn=col();share(expiryRow,expiryColumn,0);
  EditText expiry=field(expiryColumn,label(R.string.hp_expires_mm_yyyy_or_dd_mm_yyyy_108),displayPackExpiry(codes!=null&&!codes.expiry.isEmpty()?codes.expiry:initial.optString("pack_expiry")));
  TextView magnify=btn(label(R.string.hp_magnify_109),false,this::openExpiryMagnifier);magnify.setContentDescription(label(R.string.hp_magnify_the_expiry_date_on_the_pack_110));
  LinearLayout.LayoutParams magnifyParams=new LinearLayout.LayoutParams(-2,-2);magnifyParams.setMarginStart(dp(8));expiryRow.addView(magnify,magnifyParams);add(fields,expiryRow,7);
  CheckBox unknown=new CheckBox(this);unknown.setText(label(R.string.hp_expiry_not_known_yet_111));unknown.setChecked(!scanned&&initial.optString("pack_expiry").isEmpty()&&(codes==null||codes.expiry.isEmpty()));add(fields,unknown,6);
  if(scanned||StockMeasure.measured(unit[0]))add(fields,btn(label(R.string.hp_use_full_pack_quantity_112),false,()->{unknownAmount.setChecked(false);q.setText(pack.getText().toString().trim());}),8);
  add(fields,t(newMed?label(R.string.cab_stock_only):scanned?label(R.string.hp_this_pack_will_be_added_to_your_stock_if_it_s_open_113):label(R.string.hp_only_this_pack_will_change_no_new_entry_will_be_cre_114),12,SUB,false),8);
  if(newMed){
   appearanceFields.setVisibility(restored!=null&&restored.getBoolean("appearanceOpen")?View.VISIBLE:View.GONE);
   add(fields,disclosure(label(R.string.redesign_appearance_details),appearanceFields),3);add(fields,appearanceFields,6);
  }
  JSONObject previousProfile=initial.optJSONObject("product_profile");
  LinearLayout purchaseFields=col();purchaseFields.setVisibility(View.GONE);
  View purchaseToggle=disclosure(label(R.string.recap_purchase_details),purchaseFields);
  add(fields,purchaseToggle,3);add(fields,purchaseFields,5);
  EditText cost=field(purchaseFields,label(R.string.recap_price_paid),initial.optString("recap_price"));
  cost.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
  final String[] currency={initial.optString("recap_currency","RUB")};
  if(!Arrays.asList(PURCHASE_CURRENCIES).contains(currency[0]))currency[0]="RUB";
  TextView currencyButton=btn(label(R.string.recap_currency)+": "+currency[0],false,()->{});
  currencyButton.setOnClickListener(v->selectInline(currencyButton,PURCHASE_CURRENCIES,Arrays.asList(PURCHASE_CURRENCIES).indexOf(currency[0]),i->{currency[0]=PURCHASE_CURRENCIES[i];currencyButton.setText(label(R.string.recap_currency)+": "+currency[0]);}));
  add(purchaseFields,currencyButton,6);
  EditText purchaseDate=dateField(purchaseFields,label(R.string.recap_purchase_date),initial.optString("recap_date"));
  add(purchaseFields,btn(label(R.string.recap_purchase_today),false,()->purchaseDate.setText(LocalDate.now().toString())),5);
  add(purchaseFields,t(label(R.string.recap_purchase_hint),12,SUB,false),5);
  if(!initial.optString("recap_price").isEmpty()||!initial.optString("recap_date").isEmpty())purchaseFields.setVisibility(View.VISIBLE);
  if(restored!=null){cost.setText(restored.getString("recapPrice",cost.getText().toString()));purchaseDate.setText(restored.getString("recapDate",purchaseDate.getText().toString()));
   currency[0]=restored.getString("recapCurrency",currency[0]);if(!Arrays.asList(PURCHASE_CURRENCIES).contains(currency[0]))currency[0]="RUB";currencyButton.setText(label(R.string.recap_currency)+": "+currency[0]);
   if(restored.getBoolean("recapPurchaseOpen",false))purchaseFields.setVisibility(View.VISIBLE);
  }
  LinearLayout optional=col();optional.setVisibility(View.VISIBLE);
  View editInfo=disclosure(label(R.string.pack_fields_optional),optional);if(!newMed)add(fields,editInfo,1);add(fields,optional,5);
  String[] known=ref!=null?new String[]{ref[0],ref[2],ref[3],ref[4],CatalogPack.volume(ref)}:ocr;
  EditText[] profileFields=new EditText[PROFILE_KEYS.length];
  for(int i=0;i<PROFILE_KEYS.length;i++){
   profileFields[i]=newMed&&(i==0||i==3)?null:field(optional,label(PROFILE_LABELS[i]),known!=null?known[i]:previousProfile==null?"":previousProfile.optString(PROFILE_KEYS[i]));
  }
  AlertDialog d=formDialog().setTitle(newMed?label(R.string.hp_add_a_medication_to_stock_33):(scanned?label(R.string.hp_new_pack_115):label(R.string.hp_edit_pack_69)+displayPackNumber(o,packIndex))+" · "+stockName(o)).setView(sc).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(newMed?label(R.string.hp_add_34):scanned?label(R.string.hp_add_pack_116):label(R.string.hp_save_changes_117),null).create();d.show();
  EditText[] entries={pack,q,expiry,profileFields[0],profileFields[1],profileFields[2],profileFields[3],profileFields[4],drugName};
  if(restored!=null){for(int i=0;i<entries.length;i++)if(entries[i]!=null&&restored.containsKey("field"+i))entries[i].setText(restored.getString("field"+i));if(restored.containsKey("unknown"))unknown.setChecked(restored.getBoolean("unknown"));unknownAmount.setChecked(restored.getBoolean("measureUnknown",unknownAmount.isChecked()));}
  stockDialog=d;
  stockDraft=()->{Bundle state=new Bundle();state.putInt("k",k);state.putInt("packIndex",packIndex);state.putInt("found",found);state.putBoolean("scanned",scanned);state.putBoolean("unknown",unknown.isChecked());state.putString("measureUnit",unit[0]);state.putBoolean("measureUnknown",unknownAmount.isChecked());state.putBoolean("measureEstimated",estimate.isChecked());state.putString("measureRatio",ratio[0]);state.putString("measureBottleMl",ratio[1]);state.putString("photo",pending);state.putString("suggested",suggested);state.putStringArray("catalogRef",ref);state.putStringArray("photoFields",ocr);state.putStringArray("photoLines",ocrLines);state.putInt("catalogInfo",info);state.putInt("cabShape",newShape[0]);state.putBoolean("cabShapeChanged",newShapeChanged[0]);state.putString("recapColor",newAppearance.color);state.putString("recapCategory",newAppearance.category);state.putBoolean("categoryManual",newAppearance.categoryManual);state.putBoolean("categorySuggested",newAppearance.categorySuggested);state.putString("recapForm",newAppearance.form);state.putString("recapBottle",newAppearance.bottle);state.putBoolean("recapAppearanceChanged",newAppearance.changed()||(restored!=null&&restored.getBoolean("recapAppearanceChanged")));state.putString("recapPrice",cost.getText().toString());state.putString("recapDate",purchaseDate.getText().toString());state.putString("recapCurrency",currency[0]);state.putBoolean("recapPurchaseOpen",purchaseFields.getVisibility()==View.VISIBLE);state.putBoolean("appearanceOpen",appearanceFields.getVisibility()==View.VISIBLE);if(codes!=null)codes.save(state);for(int i=0;i<entries.length;i++)if(entries[i]!=null)state.putString("field"+i,entries[i].getText().toString());return state;};
  if(codes!=null&&codes.recognized())add(fields,t(codes.display(this),13,SUB,false),8);
  final boolean[] savedPhoto={false};
  d.setOnDismissListener(ignored->{if(stockDialog==d){stockDialog=null;stockDraft=null;}
   if(!packStateSaved&&!savedPhoto[0]&&pending!=null){File photo=packagePhoto(pending);if(photo!=null)photo.delete();}
   if(!packStateSaved){pendingPackPhoto=null;pendingCode=null;}
  });
  final String[] confirmedMerge={""};
  d.getButton(-1).setOnClickListener(v->{try{
   String typedName=newMed?drugName.getText().toString().trim():"";
   if(newMed&&(typedName.isEmpty()||typedName.length()>200)){drugName.setError(label(R.string.hp_enter_a_name_35));drugName.requestFocus();return;}
   String qText=q.getText().toString().trim(),packText=pack.getText().toString().trim();
   boolean measured=StockMeasure.measured(unit[0]);
   boolean unknownStock=measured&&unknownAmount.isChecked();
   int qty=unknownStock||qText.isEmpty()?-1:StockMeasure.read(qText,unit[0]);
   int full=packText.isEmpty()?-1:StockMeasure.read(packText,unit[0]);
   if((newMed||scanned||measured)&&qty<0&&!unknownStock){q.setError(label(measured?R.string.measure_manual:R.string.cab_remaining_help));q.requestFocus();return;}
   if((!packText.isEmpty()&&full<1)||(!qText.isEmpty()&&qty<0&&!unknownStock)||(full>=0&&qty>full)||(!measured&&scanned&&full<1))throw new IllegalArgumentException();
   String exp;
   try{exp=packExpiry(expiry.getText().toString());if(exp.isEmpty()&&!unknown.isChecked())throw new IllegalArgumentException();}catch(RuntimeException bad){expiry.setError(label(R.string.hp_enter_the_expiry_date_or_mark_it_as_unknown_118));return;}
   JSONArray a=stocks(this);int target=k;
   if(newMed){
    target=-1;for(int u=0;u<a.length();u++){JSONObject item=a.optJSONObject(u);if(item!=null&&stockName(item).trim().equalsIgnoreCase(typedName)){target=u;break;}}
    int linked=codes==null?-1:stockByGtin(a,codes.gtin);
    if(linked>=0&&target!=linked){drugName.setError(label(R.string.hp_this_code_is_already_linked_to_another_entry_check_122));drugName.requestFocus();return;}
    if(target>=0){
     JSONArray existing=packs(a.getJSONObject(target));
     for(int u=0;u<existing.length();u++){
      JSONObject prev=existing.getJSONObject(u).optJSONObject("product_profile");if(prev==null)continue;
      for(int f:new int[]{1,2}){String before=prev.optString(PROFILE_KEYS[f]),now=profileFields[f].getText().toString().trim();
       if(!before.isEmpty()&&!now.isEmpty()&&!compareField(before).equals(compareField(now))){
        drugName.setError(label(R.string.cab_different_variant));drugName.requestFocus();return;
       }
      }
     }
     if(!typedName.equals(confirmedMerge[0])){
      showStep(d,pillDialog().setTitle(label(R.string.cab_existing_title)).setMessage(label(R.string.cab_existing_msg))
       .setPositiveButton(label(R.string.hp_add_pack_116),(dlg,which)->{confirmedMerge[0]=typedName;d.getButton(-1).performClick();})
       .setNegativeButton(label(R.string.hp_cancel_13),null).create());return;
     }
    }
   }
   if(target<0)target=a.length();
   JSONObject saved=target<a.length()?a.getJSONObject(target):stockData(target,-1,0,"","",false).put("name",typedName);
   if(newMed&&newShapeChanged[0])saved.put("shape",validShape(newShape[0]));
   if(newMed){
    String groupBefore=MedicineAppearance.category(saved);String formBefore=MedicineAppearance.form(saved);
    if(target>=a.length())newAppearance.writeTo(saved);
    else if(restored!=null&&restored.getBoolean("recapAppearanceChanged")){if(!newAppearance.color.equals("unknown"))saved.put("pill_color",newAppearance.color);if(!newAppearance.bottle.equals("unknown"))saved.put("bottle_color",newAppearance.bottle);if(!newAppearance.form.equals("unknown"))saved.put("med_form",newAppearance.form);if(!newAppearance.category.equals("unknown"))saved.put("med_category",newAppearance.category);}
    else newAppearance.writeChangedTo(saved);
    if(target<a.length()&&!newAppearance.categoryManual&&!groupBefore.equals("unknown"))saved.put("med_category",groupBefore);
    if(target<a.length()&&!formBefore.equals("unknown")&&CatalogPack.isSachet(ref)&&!newAppearance.formChanged())saved.put("med_form",formBefore);
   }
   JSONArray ps=packs(saved);
   for(int i=0;i<ps.length();i++){
    if(!scanned&&i==packIndex)continue;
    JSONObject other=ps.getJSONObject(i);
    if(!StockMeasure.measured(packUnit(other))&&other.optInt("q",-1)<0&&other.optInt("pack",-1)<0&&other.optString("pack_expiry").isEmpty()&&other.optString("photo").isEmpty()&&other.optString("gtin").isEmpty())continue;
    if(!packUnit(other).equals(unit[0])){unitButton.setError(label(R.string.measure_mismatch));Toast.makeText(this,label(R.string.measure_mismatch),Toast.LENGTH_LONG).show();return;}
   }
   if(scanned&&ps.length()==1){
    JSONObject first=ps.getJSONObject(0);
    if(!StockMeasure.measured(packUnit(first))&&first.optInt("q",-1)<0&&first.optInt("pack",-1)<0&&first.optString("pack_expiry").isEmpty()&&first.optString("photo").isEmpty()&&first.optString("gtin").isEmpty())ps=new JSONArray();
   }
   if(scanned&&ps.length()>=250)throw new IllegalArgumentException();
   JSONObject batch=new JSONObject(initial.toString());
   batch.put("pack",measured?-1:full).put("pack_expiry",exp);
   if(measured)batch.put("measure",unit[0]).put("measure_full",full).put("q",-1);
   else{batch.remove("measure");batch.remove("measure_full");batch.remove("measure_left");}
   if(StockMeasure.DROPS.equals(unit[0])&&estimate.isChecked())batch.put("measure_estimate",true).put("measure_drops_per_ml",ratio[0]).put("measure_bottle_ml",ratio[1]);
   else{batch.remove("measure_estimate");batch.remove("measure_drops_per_ml");batch.remove("measure_bottle_ml");}
   JSONObject profile=new JSONObject();for(int i=0;i<PROFILE_KEYS.length;i++){
    String typed=profileFields[i]!=null?profileFields[i].getText().toString().trim():known==null?"":known[i];if(typed.length()>440){optional.setVisibility(View.VISIBLE);profileFields[i].setError(label(R.string.catalog_field_long));return;}
    if(!typed.isEmpty())profile.put(PROFILE_KEYS[i],typed);
   }
   if(profile.length()==0)batch.remove("product_profile");else batch.put("product_profile",profile);
   if(scanned)batch.put("added",LocalDateTime.now().toString());
   else if(!batch.has("added")&&!initial.optString("from").isEmpty())batch.put("added",initial.optString("from"));
   if(scanned||qty!=shown||!unit[0].equals(packUnit(initial))){
    batch.put(measured?"measure_left":"q",qty).put("from",qty<0?"":LocalDateTime.now().toString());
   }
   if(!batch.has("batch_id"))batch.put("batch_id",UUID.randomUUID().toString());
   String paid="",paidDate="";
   try{paid=validPrice(cost.getText().toString());}catch(RuntimeException invalid){purchaseFields.setVisibility(View.VISIBLE);cost.setError(label(R.string.recap_price_invalid));cost.requestFocus();return;}
   if(!purchaseDate.getText().toString().trim().isEmpty())try{
    LocalDate date=DateTimeEntry.parseDate(purchaseDate.getText().toString(),russianDates());if(date.isAfter(LocalDate.now()))throw new IllegalArgumentException();paidDate=date.toString();
   }catch(RuntimeException invalid){purchaseFields.setVisibility(View.VISIBLE);purchaseDate.setError(label(R.string.recap_invalid_purchase_date));purchaseDate.requestFocus();return;}
   if(!paid.isEmpty()&&paidDate.isEmpty()){purchaseFields.setVisibility(View.VISIBLE);purchaseDate.setError(label(R.string.recap_date_required));purchaseDate.requestFocus();return;}
   batch.put("recap_price",paid).put("recap_date",paidDate).put("recap_currency",currency[0]);
   if(pending!=null)batch.put("photo",pending);
   if(codes!=null){
    if(codes.conflict){expiry.setError(label(R.string.hp_the_codes_dont_match_rescan_one_pack_at_a_time_119));return;}
    if(!codes.serial.isEmpty()){
     for(int i=0;i<a.length();i++){JSONObject entry=a.optJSONObject(i);if(entry==null)continue;JSONArray allPacks=packs(entry);
      for(int j=0;j<allPacks.length();j++)if((scanned||i!=target||j!=packIndex)&&codes.serial.equals(allPacks.getJSONObject(j).optString("serial"))){q.setError(label(R.string.hp_this_pack_is_already_in_stock_120));return;}
     }batch.put("serial",codes.serial);
    }
    if(!codes.gtin.isEmpty()){
     if(!initial.optString("gtin").isEmpty()&&!codes.gtin.equals(initial.optString("gtin"))){pack.setError(label(R.string.hp_the_code_differs_from_this_pack_s_saved_code_check_121));pack.requestFocus();return;}
     batch.put("gtin",codes.gtin);
     for(int i=0;i<a.length();i++){JSONObject entry=a.optJSONObject(i);if(entry==null||i==target)continue;JSONArray allPacks=packs(entry);
      for(int j=0;j<allPacks.length();j++)if(codes.gtin.equals(allPacks.getJSONObject(j).optString("gtin"))){q.setError(label(R.string.hp_this_code_is_already_linked_to_another_entry_check_122));return;}
     }
    }
   }
   if(scanned)ps.put(batch);else ps.put(packIndex,batch);
   recountStock(saved,ps);a.put(target,saved);
   android.content.SharedPreferences.Editor transaction=prefs(this).edit().putString("stock_public_v1",a.toString());
   String purchaseId=batch.optString("batch_id");
   if(!paid.isEmpty()&&!paidDate.isEmpty()){
    JSONObject purchase=new JSONObject().put("id",purchaseId).put("date",paidDate).put("name",stockName(saved)).put("amount",paid).put("currency",currency[0]);
    transaction.putString(recapPurchase(purchaseId),purchase.toString());
   }else if(!scanned&&initial.has("recap_price"))transaction.remove(recapPurchase(purchaseId));
   if(!transaction.commit())throw new IOException();
   boolean addToSchedule=newMed&&scheduleFromNewPack;scheduleFromNewPack=false;
   savedPhoto[0]=true;d.dismiss();refreshStockScreen(target);
   if(addToSchedule)editNewDose(stockName(saved));
  }catch(Exception bad){q.setError(label(R.string.hp_check_the_pack_quantity_and_the_number_remaining_123));}});
 }

 void usedVolumeCalculator(EditText pack,EditText remaining,CheckBox unknown){
  int full=StockMeasure.read(pack.getText().toString(),StockMeasure.ML);
  if(full<=0){pack.setError(label(R.string.measure_enter_full));pack.requestFocus();return;}
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),dp(10));
  String[] options={label(R.string.measure_unit_ml),label(R.string.measure_teaspoon),label(R.string.measure_tablespoon),label(R.string.measure_labeled_cup)};
  int[] selected={0};
  TextView measureButton=btn(options[0],false,()->{});add(fields,measureButton,5);
  EditText used=field(fields,label(R.string.measure_total_used),"");
  int numeric=android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;
  used.setInputType(numeric);
  EditText toolVolume=field(fields,label(R.string.measure_labeled_cup_ml),"");toolVolume.setInputType(numeric);
  View toolLabel=fields.getChildAt(fields.indexOfChild(toolVolume)-1);
  toolLabel.setVisibility(View.GONE);toolVolume.setVisibility(View.GONE);
  TextView hint=t("",12,SUB,false);add(fields,hint,5);
  java.util.function.IntSupplier amount=()->{
   String raw=used.getText().toString();
   if(selected[0]==0)return StockMeasure.read(raw,StockMeasure.ML);
   int factor=selected[0]==1?5000:selected[0]==2?15000:StockMeasure.read(toolVolume.getText().toString(),StockMeasure.ML);
   if(factor<=0)return -1;
   return StockMeasure.read(raw,StockMeasure.ML)==0?0:StockMeasure.measureToMl(raw,factor);
  };
  Runnable update=()->{
   int n=amount.getAsInt();
   hint.setText(n>=0&&n<=full?getString(R.string.measure_volume_summary,amountText(n,StockMeasure.ML),amountText(full-n,StockMeasure.ML)):"");
   hint.setVisibility(hint.length()>0?View.VISIBLE:View.GONE);
  };
  android.text.TextWatcher watcher=new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int start,int count,int after){}
   public void onTextChanged(CharSequence s,int start,int before,int count){update.run();}
   public void afterTextChanged(android.text.Editable e){}
  };
  used.addTextChangedListener(watcher);toolVolume.addTextChangedListener(watcher);update.run();
  measureButton.setOnClickListener(v->{
   PopupMenu menu=new PopupMenu(this,measureButton);
   for(int n=0;n<options.length;n++)menu.getMenu().add(0,n,n,options[n]);
   menu.setOnMenuItemClickListener(item->{int i=item.getItemId();
    if(i!=selected[0]){selected[0]=i;used.setText("");measureButton.setText(options[i]);
     toolLabel.setVisibility(i==3?View.VISIBLE:View.GONE);toolVolume.setVisibility(i==3?View.VISIBLE:View.GONE);update.run();}
    return true;});menu.show();
  });
  AlertDialog d=pillDialog().setTitle(label(R.string.measure_volume_calc)).setView(fields).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(R.string.pill_ok,null).create();showStep(stockDialog,d);
  d.getButton(-1).setOnClickListener(v->{
   if(selected[0]==3&&StockMeasure.read(toolVolume.getText().toString(),StockMeasure.ML)<=0){toolVolume.setError(label(R.string.measure_labeled_cup_ml));return;}
   int n=amount.getAsInt();
   if(n<0||n>full){used.setError(label(R.string.measure_bad_used));return;}
   unknown.setChecked(false);remaining.setText(StockMeasure.input(full-n,StockMeasure.ML));d.dismiss();
  });
 }
 void usedCalculator(String medicine,String unit,EditText pack,EditText remaining,CheckBox unknown){
  if(StockMeasure.ML.equals(unit)){usedVolumeCalculator(pack,remaining,unknown);return;}
  int full=StockMeasure.read(pack.getText().toString(),unit);
  if(full<=0){pack.setError(label(R.string.measure_enter_full));pack.requestFocus();return;}
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),dp(10));
  add(fields,t(label(R.string.measure_used_help),13,SUB,false),6);
  EditText times=field(fields,label(R.string.measure_taken_times),"");
  String suggested="";int candidate=-1;boolean equal=true;JSONArray schedule=rows(this);
  for(int i=0;i<schedule.length();i++){
   JSONObject row=schedule.optJSONObject(i);if(row==null||!row.optBoolean("on")||!medicine.equalsIgnoreCase(row.optString("name").trim()))continue;
   int dose=stockDose(row,unit);if(dose<1||(candidate>0&&candidate!=dose)){equal=false;break;}candidate=dose;
  }
  if(equal&&candidate>0)suggested=StockMeasure.input(candidate,unit);
  EditText per=field(fields,label(R.string.measure_per_use)+" ("+amountText(0,unit).substring(2)+")",suggested);
  times.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  per.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|(StockMeasure.scaled(unit)?android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL:0));
  AlertDialog d=pillDialog().setTitle(label(R.string.measure_used)).setView(fields).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(R.string.pill_ok,null).create();showStep(stockDialog,d);
  d.getButton(-1).setOnClickListener(v->{
   int count=StockMeasure.read(times.getText().toString(),StockMeasure.PCS);
   int dose=StockMeasure.read(per.getText().toString(),unit);
   int left=StockMeasure.remaining(full,count,dose);
   if(left<0){per.setError(label(R.string.measure_bad_used));return;}
   unknown.setChecked(false);remaining.setText(StockMeasure.input(left,unit));d.dismiss();
  });
 }
 void dropsCalculator(String labelSize,String[] ratio,EditText pack,CheckBox estimate){
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),dp(10));
  add(fields,t(label(R.string.measure_drops_help),13,SUB,false),6);
  EditText volume=field(fields,label(R.string.measure_full_ml),ratio[1].isEmpty()?StockMeasure.input(StockMeasure.explicit(labelSize,StockMeasure.ML),StockMeasure.ML):ratio[1]);
  EditText coefficient=field(fields,label(R.string.measure_drops_per_ml),ratio[0]);
  int numeric=android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL;
  volume.setInputType(numeric);coefficient.setInputType(numeric);
  AlertDialog d=pillDialog().setTitle(label(R.string.measure_calc_drops)).setView(fields).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(R.string.pill_ok,null).create();showStep(stockDialog,d);
  d.getButton(-1).setOnClickListener(v->{
   int ml=StockMeasure.read(volume.getText().toString(),StockMeasure.ML),r=StockMeasure.read(coefficient.getText().toString(),StockMeasure.ML);
   int total=StockMeasure.estimateDrops(ml,r);
   if(total<1){coefficient.setError(label(R.string.measure_bad_used));return;}
   ratio[0]=StockMeasure.input(r,StockMeasure.ML);ratio[1]=StockMeasure.input(ml,StockMeasure.ML);pack.setText(Integer.toString(total));estimate.setChecked(true);d.dismiss();
  });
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

 int scanK=-1,scanPackIndex=-1; String photoToken,scanSource,pendingPackPhoto,scanSuggested=""; PackCodes.Result pendingCode; static final int CAPTURE=38, PICK=39;
 private static final int EXPIRY_ZOOM=940;
 private String expiryZoomToken;
 private Bitmap expiryZoomPhoto;
 private AlertDialog stockDialog,cropDialog;
 void openExpiryMagnifier(){
  try{startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_DEFAULT).setPackage("com.sec.android.app.magnifier"));return;}
  catch(ActivityNotFoundException|SecurityException noMagnifier){}
  expiryZoomToken=UUID.randomUUID().toString();
  Uri uri=cameraUri(expiryZoomToken);Intent in=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
  in.putExtra(MediaStore.EXTRA_OUTPUT,uri);in.setClipData(ClipData.newRawUri(label(R.string.hp_expiry_marking_124),uri));
  in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
  try{startActivityForResult(in,EXPIRY_ZOOM);}
  catch(RuntimeException missing){clearExpiryZoom();Toast.makeText(this,label(R.string.hp_couldn_t_open_the_camera_125),Toast.LENGTH_SHORT).show();}
 }
 void clearExpiryZoom(){
  if(expiryZoomToken==null)return;
  try{revokeUriPermission(cameraUri(expiryZoomToken),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(RuntimeException ignored){}
  cameraFile(this,expiryZoomToken).delete();expiryZoomToken=null;
 }
 private PackageCropView cropView;
 private RectF cropSelection,confirmedCrop;
 private boolean scanCodeOnly,manualCodeCrop;
 private AlertDialog packWait;
 private java.util.function.Supplier<Bundle> stockDraft;
 private Bundle restoreStockDraft,cabLookup,restoreCabLookup;
 private boolean scanningPackage,packStateSaved;
 private static final java.util.concurrent.ExecutorService PACK_OCR=java.util.concurrent.Executors.newSingleThreadExecutor();
 @Override protected void onSaveInstanceState(Bundle b){b.putInt("courseRow",courseRow);b.putBoolean("allTab",all);b.putString("selectedDay",selected.toString());b.putBoolean("reopenSettings",reopenSettings);rememberScroll();b.putString("resumeKey",resumeKey);b.putInt("resumeY",resumeY);saveViewportState(b);b.putInt("detailStock",detailStock);b.putBoolean("recapOpen",recapOpen);b.putInt("recapYear",recapYear);b.putInt("listY",listY);b.putBoolean("courseJustEnded",courseJustEnded);
  packStateSaved=true;b.putBoolean("scheduleFromNewPack",scheduleFromNewPack);b.putBoolean("stockTab",stockTab);b.putInt("scanK",scanK);b.putInt("scanPackIndex",scanPackIndex);b.putString("photoToken",photoToken);b.putString("scanSource",scanSource);b.putString("scanSuggested",scanSuggested);b.putBoolean("scanCodeOnly",scanCodeOnly);b.putBoolean("manualCodeCrop",manualCodeCrop);
  b.putParcelable("cropSelection",cropView==null?cropSelection:cropView.selection());b.putParcelable("confirmedCrop",confirmedCrop);
  b.putString("expiryZoomToken",expiryZoomToken);
  b.putBundle("cabLookup",cabLookup==null?restoreCabLookup:cabLookup);b.putBundle("stockDraft",stockDraft==null?restoreStockDraft:stockDraft.get());super.onSaveInstanceState(b);
 }
 void restorePackState(Bundle b){if(b!=null){scheduleFromNewPack=b.getBoolean("scheduleFromNewPack");expiryZoomToken=b.getString("expiryZoomToken");scanSource=b.getString("scanSource");scanSuggested=b.getString("scanSuggested","");scanCodeOnly=b.getBoolean("scanCodeOnly");manualCodeCrop=b.getBoolean("manualCodeCrop");cropSelection=b.getParcelable("cropSelection");confirmedCrop=b.getParcelable("confirmedCrop");scanPackIndex=b.getInt("scanPackIndex",-1);restoreStockDraft=b.getBundle("stockDraft");restoreCabLookup=b.getBundle("cabLookup");}}
 void resumePackState(){
  packStateSaved=false;
  if(restoreCabLookup!=null){Bundle work=restoreCabLookup;restoreCabLookup=null;lookupCabinetCode(work.getString("suggested",""),PackCodes.Result.restore(work));}
  if(restoreStockDraft!=null){Bundle draft=restoreStockDraft;restoreStockDraft=null;int k=draft.getInt("k",-1);if(k==NEW_MED||(k>=0&&k<stocks(this).length()))editStock(k,draft.getInt("found",-1),draft.getBoolean("scanned"),draft);}
  if(expiryZoomPhoto!=null){Bitmap photo=expiryZoomPhoto;expiryZoomPhoto=null;showZoomPhoto(photo,label(R.string.hp_expiry_date_pinch_to_zoom_126));}
  if(scanSource!=null&&!scanningPackage&&(scanK==NEW_MED||(scanK>=0&&scanK<stocks(this).length())))continuePackagePhoto();
 }
 @Override protected void onDestroy(){
  if(systemBack!=null){systemBack.clear();systemBack=null;}
  if(packWait!=null){packWait.dismiss();packWait=null;}
  if(stockDialog!=null)stockDialog.dismiss();if(cropDialog!=null)cropDialog.dismiss();
  super.onDestroy();
 }
 void chooseCodePack(int k){
  JSONObject stock=stocks(this).optJSONObject(k);if(stock==null)return;
  try{
   LocalDateTime now=LocalDateTime.now();List<Batch> list=actualStock(this,stock,now);
   sortDisplayPacks(list,activeBatch(list,now),now);
   String[] options=new String[list.size()+1];
   for(int j=0;j<list.size();j++)options[j]=label(R.string.hp_update_pack_128)+(j+1);
   options[list.size()]=label(R.string.hp_add_a_new_pack_129);
   pillDialog().setTitle(label(R.string.hp_which_pack_is_this_code_for_130)).setItems(options,(d,i)->{
    if(i==list.size())photoOptions(k,-1,true);
    else{Batch b=list.get(i);photoOptions(b.stockIndex,b.index,true);}
   }).setNegativeButton(label(R.string.hp_cancel_13),null).show();
  }catch(JSONException bad){Toast.makeText(this,label(R.string.hp_couldn_t_open_the_pack_list_127),Toast.LENGTH_SHORT).show();}
 }
 void photoOptions(int k){photoOptions(k,-1);}
 void photoOptions(int k,int packIndex){photoOptions(k,packIndex,false);}
 void photoOptions(int k,int packIndex,boolean codeOnly){
  JSONObject entry=stocks(this).optJSONObject(k);int number=entry==null||packIndex<0?packIndex+1:displayPackNumber(entry,packIndex);
  String[] options=codeOnly?new String[]{label(R.string.hp_take_a_close_up_of_the_code_131),label(R.string.hp_choose_a_code_photo_132)}:packIndex<0?new String[]{label(R.string.hp_take_a_photo_133),label(R.string.hp_choose_from_gallery_134),label(R.string.hp_enter_without_a_photo_135)}:new String[]{label(R.string.hp_take_a_photo_133),label(R.string.hp_choose_from_gallery_134)};
  pillDialog().setTitle(codeOnly?(packIndex<0?label(R.string.hp_new_pack_code_136):label(R.string.hp_code_for_pack_137)+number):packIndex<0?label(R.string.hp_new_pack_photo_138):label(R.string.hp_add_photo_to_pack_66)+number).setItems(options,(d,i)->{
   if(i==2){editStock(k,-1,true);return;}
   scanK=k;scanPackIndex=packIndex;scanCodeOnly=codeOnly;
   try{if(i==1){Intent pick=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("image/*");startActivityForResult(pick,PICK);return;}
    photoToken=UUID.randomUUID().toString();Uri uri=cameraUri(photoToken);Intent in=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
    in.putExtra(MediaStore.EXTRA_OUTPUT,uri);in.setClipData(ClipData.newRawUri(label(R.string.hp_pack_photo_139),uri));in.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
    startActivityForResult(in,CAPTURE);
   }catch(Exception e){clearPackageScan();if(packIndex<0)editStock(k,-1,true);else Toast.makeText(this,label(R.string.hp_couldn_t_open_the_camera_or_gallery_140),Toast.LENGTH_LONG).show();}
  }).setNegativeButton(label(R.string.hp_cancel_13),null).show();
 }
 void savePackagePhoto(int k,int j,String id){
  File photo=packagePhoto(id);
  if(photo==null||!photo.isFile()){Toast.makeText(this,label(R.string.hp_couldn_t_save_this_photo_try_a_different_image_141),Toast.LENGTH_LONG).show();return;}
  try{
   JSONArray all=stocks(this);JSONObject stock=all.getJSONObject(k);JSONArray ps=packs(stock);JSONObject p=ps.getJSONObject(j);
   String prior=p.optString("photo");
   p.put("photo",id);stock.put("packs",ps);
   boolean unused=!prior.isEmpty()&&!prior.equals(id)&&!photoStillUsed(all,prior);
   if(!prefs(this).edit().putString("stock_public_v1",all.toString()).commit())throw new IOException();
   if(unused){File previous=packagePhoto(prior);if(previous!=null)previous.delete();}
   draw();Toast.makeText(this,label(R.string.hp_photo_saved_the_stock_count_didn_t_change_142),Toast.LENGTH_SHORT).show();showPackagePhoto(id);
  }catch(Exception invalid){photo.delete();Toast.makeText(this,label(R.string.hp_couldn_t_attach_the_photo_to_this_pack_143),Toast.LENGTH_LONG).show();}
 }
 static Uri cameraUri(String token){return Uri.parse("content://local.doseclock.med.next.capture/"+token);}
 static File cameraFile(Context c,String token){return new File(c.getCacheDir(),"pack-"+token+".jpg");}
 void clearPackageScan(){
  if(scanSource!=null&&photoToken==null)
   try{getContentResolver().releasePersistableUriPermission(Uri.parse(scanSource),Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
  if(photoToken!=null){try{revokeUriPermission(cameraUri(photoToken),Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION);}catch(RuntimeException ignored){}cameraFile(this,photoToken).delete();}
  photoToken=null;scanK=-1;scanSuggested="";scanPackIndex=-1;scanSource=null;scanCodeOnly=false;manualCodeCrop=false;cropSelection=null;confirmedCrop=null;
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(request==LIVE_SCAN){
   if(result==RESULT_OK&&data!=null){
    String suggested=data.getStringExtra("suggested");if(suggested==null)suggested="";
    int mode=data.getIntExtra("scan_mode",0);
    if(mode==CodeCamera.PHOTO||mode==CodeCamera.GALLERY)fallbackCabinetCode(suggested,mode==CodeCamera.GALLERY);
    else if(mode==CodeCamera.MANUAL)newMedicineForm(suggested,null,null,0);
    else lookupCabinetCode(suggested,PackCodes.Result.restore(data.getExtras()));
   }
   return;
  }
  if(request==EXPIRY_ZOOM){
   try{if(result==RESULT_OK&&expiryZoomToken!=null){
    if(cameraFile(this,expiryZoomToken).length()>0)expiryZoomPhoto=packageBitmap(cameraUri(expiryZoomToken),3300);
    else if(data!=null&&data.getExtras()!=null){Object thumb=data.getExtras().get("data");if(thumb instanceof Bitmap)expiryZoomPhoto=(Bitmap)thumb;}
   }}catch(Exception bad){Toast.makeText(this,label(R.string.hp_couldn_t_open_the_expiry_photo_144),Toast.LENGTH_SHORT).show();}
   finally{clearExpiryZoom();}return;
  }
  if(request==CABINET_IMPORT){
   if(result==RESULT_OK&&data!=null&&data.getData()!=null)loadCabinetImport(data.getData());return;
  }
  if(request==CABINET_JSON||request==CABINET_ZIP){
   if(result==RESULT_OK&&data!=null&&data.getData()!=null)saveCabinetExport(data.getData(),request==CABINET_ZIP);return;
  }
  if(request==EXPORT_BACKUP||request==IMPORT_BACKUP){
   if(result==RESULT_OK&&data!=null&&data.getData()!=null)backupResult(request==EXPORT_BACKUP,data.getData());return;
  }
  if(request==STOCK_DOC||request==PLAN_DOC){
   final boolean plan=request==PLAN_DOC;
   if(result==RESULT_OK&&data!=null&&data.getData()!=null){
    Uri uri=data.getData();
    AlertDialog wait=processingPanel(label(R.string.hp_reading_prescription_145),label(R.string.hp_this_file_is_processed_on_your_phone_146));
    PACK_OCR.execute(()->{
     String value="",error="";try{value=readDocument(uri);}catch(Exception|LinkageError bad){error=documentError(bad);}
     final String text=value,failure=error;
     runOnUiThread(()->{if(isFinishing()||isDestroyed())return;wait.dismiss();
      if(!failure.isEmpty()){pillDialog().setTitle(label(R.string.hp_couldn_t_read_this_file_147)).setMessage(failure)
       .setPositiveButton(label(R.string.hp_paste_text_80),(dlg,i)->{if(plan)planDocumentText("");else documentText("");}).setNegativeButton(label(R.string.hp_close_98),null).show();}
      else if(plan)planDocumentText(text);else documentText(text);
     });
    });
   }return;
  }
  if(request==COURSE_PHOTO){
   if(result==RESULT_OK&&data!=null&&data.getData()!=null&&courseRow>0)readCoursePhoto(data.getData(),courseRow);return;
  }
  if(request!=CAPTURE&&request!=PICK)return;
  int k=scanK;
  if(k!=NEW_MED&&(k<0||k>=stocks(this).length())){clearPackageScan();return;}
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
  if(src==null){int j=scanPackIndex;String suggested=scanSuggested;clearPackageScan();if(k==NEW_MED)newMedicineForm(suggested,null,null,R.string.hp_no_photo_received_148);else if(j<0)editStock(k,-1,true);else Toast.makeText(this,label(R.string.hp_no_photo_received_148),Toast.LENGTH_SHORT).show();return;}
  if(request==PICK&&data!=null&&(data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0)
   try{getContentResolver().takePersistableUriPermission(src,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
  scanSource=src.toString();continuePackagePhoto();
 }
 void continuePackagePhoto(){
  if(confirmedCrop!=null||(scanCodeOnly&&!manualCodeCrop)){readPackage();return;}
  if(cropDialog!=null)return;
  final Bitmap preview;
  try{preview=packageBitmap(Uri.parse(scanSource),1050);}catch(Exception bad){
   int k=scanK,j=scanPackIndex;String suggested=scanSuggested;clearPackageScan();
   Toast.makeText(this,label(R.string.hp_couldn_t_open_the_photo_149),Toast.LENGTH_LONG).show();if(k==NEW_MED)newMedicineForm(suggested,null,null,R.string.hp_couldn_t_open_the_photo_149);else if(j<0)editStock(k,-1,true);return;}
  LinearLayout fields=col();fields.setPadding(dp(12),0,dp(12),0);
  add(fields,t(scanCodeOnly?label(R.string.hp_frame_the_entire_code_leaving_a_small_margin_around_150):label(R.string.hp_drag_the_corners_around_the_box_keep_the_printed_te_151),14,SUB,false),6);
  PackageCropView view=new PackageCropView(this,preview,cropSelection);cropView=view;
  fields.addView(view,new LinearLayout.LayoutParams(-1,Math.min(dp(490),Math.max(dp(160),getResources().getDisplayMetrics().heightPixels-dp(310)))));
  add(fields,btn(label(R.string.hp_keep_the_whole_photo_152),false,view::reset),0);
  AlertDialog box=pillDialog().setTitle(scanCodeOnly?label(R.string.hp_select_the_code_in_the_photo_153):label(R.string.hp_crop_pack_photo_154)).setView(fields).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_done_155),null).create();
  cropDialog=box;
  box.setOnDismissListener(d->{cropDialog=null;cropView=null;preview.recycle();if(!packStateSaved&&confirmedCrop==null)clearPackageScan();});
  box.show();box.getButton(-1).setOnClickListener(v->{confirmedCrop=view.selection();box.dismiss();readPackage();});
 }
 Bitmap packageBitmap(Uri src,int limit)throws IOException{
  if(Build.VERSION.SDK_INT>=28)return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),src),(dec,info,source)->{
   dec.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);int w=info.getSize().getWidth(),h=info.getSize().getHeight(),longest=Math.max(w,h);
   if(longest>limit)dec.setTargetSize(Math.max(1,w*limit/longest),Math.max(1,h*limit/longest));
  });
  BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
  try(InputStream in=getContentResolver().openInputStream(src)){BitmapFactory.decodeStream(in,null,opts);}
  opts.inJustDecodeBounds=false;opts.inSampleSize=Math.max(1,Integer.highestOneBit(Math.max(opts.outWidth,opts.outHeight)/limit));
  try(InputStream in=getContentResolver().openInputStream(src)){Bitmap b=BitmapFactory.decodeStream(in,null,opts);if(b==null)throw new IOException();return b;}
 }
 void readPackage(){
  if(scanningPackage)return;scanningPackage=true;
  final int k=scanK,j=scanPackIndex;final String suggested=scanSuggested;final Uri src=Uri.parse(scanSource);final boolean codeOnly=scanCodeOnly;final RectF crop=confirmedCrop;
  if(packWait!=null)packWait.dismiss();
  packWait=processingPanel(label(R.string.hp_pack_photo_139),codeOnly?label(R.string.hp_reading_the_code_on_your_phone_156):j>=0?label(R.string.hp_saving_photo_157):label(R.string.hp_reading_pack_quantity_158));
  PACK_OCR.execute(()->{
   int guess=-1;PhotoPack textData=null;
   final String photo=codeOnly?null:copyPackagePhoto(src,crop);
   final File saved=packagePhoto(photo);
   if(!codeOnly&&j<0&&saved!=null)try{
    if(k==NEW_MED)textData=readCabinetPhoto(saved);
    else guess=scanImage(Uri.fromFile(saved));
   }catch(Exception|LinkageError ignore){}
   final int value=guess;
   final PhotoPack packageText=textData==null?PhotoPack.parse(""):textData;
   Bitmap preview=null;PackCodes.Result parsed=null;
   Bitmap region=null;
   try{if(codeOnly||j<0){
    preview=codeOnly?packageBitmap(src,2500):saved==null?null:BitmapFactory.decodeFile(saved.getPath());
    if(preview!=null){if(codeOnly&&crop!=null){
     int w=preview.getWidth(),h=preview.getHeight(),x=Math.max(0,Math.min(w-1,(int)Math.floor(w*crop.left))),y=Math.max(0,Math.min(h-1,(int)Math.floor(h*crop.top)));
     int right=Math.max(x+1,Math.min(w,(int)Math.ceil(w*crop.right))),bottom=Math.max(y+1,Math.min(h,(int)Math.ceil(h*crop.bottom)));
     region=Bitmap.createBitmap(preview,x,y,right-x,bottom-y);
    }parsed=PackCodes.decode(region==null?preview:region);}
   }}
   catch(Exception|LinkageError bad){}finally{if(region!=null&&region!=preview)region.recycle();if(preview!=null)preview.recycle();}
   final PackCodes.Result codes=parsed;
   runOnUiThread(()->{
    scanningPackage=false;if(isFinishing()||isDestroyed()||packStateSaved){File temp=packagePhoto(photo);if(temp!=null)temp.delete();return;}
    if(packWait!=null){packWait.dismiss();packWait=null;}scanningPackage=false;
    if(codeOnly&&(codes==null||!codes.recognized())){
     final boolean[] keep={false};
     AlertDialog retry=pillDialog().setTitle(label(R.string.hp_code_not_recognized_159)).setMessage(label(R.string.hp_select_the_code_in_this_photo_or_take_a_closer_one_160))
     .setPositiveButton(label(R.string.hp_select_code_161),(d,i)->{keep[0]=true;manualCodeCrop=true;confirmedCrop=null;continuePackagePhoto();})
     .setNeutralButton(label(R.string.hp_enter_manually_162),(d,i)->{keep[0]=true;clearPackageScan();if(k==NEW_MED)newMedicineForm(suggested,null,null,0);else editStock(k,-1,j<0,null,Math.max(0,j));})
     .setNegativeButton(label(R.string.hp_retake_163),(d,i)->{keep[0]=true;clearPackageScan();if(k==NEW_MED)fallbackCabinetCodePhoto(suggested);else photoOptions(k,j,true);}).create();
     retry.setOnDismissListener(d->{if(!keep[0]&&!packStateSaved)clearPackageScan();});retry.show();return;
    }
    clearPackageScan();
    if(k==NEW_MED){
     if(codeOnly)lookupCabinetCode(suggested,codes);
     else if(photo!=null)newMedicinePhotoForm(suggested,photo,codes,packageText);
     else newMedicineForm(suggested,null,null,R.string.hp_couldn_t_open_the_photo_149);
     return;
    }
    if(codeOnly){pendingCode=codes;editStock(k,-1,j<0,null,Math.max(0,j));return;}
    if(j>=0){savePackagePhoto(k,j,photo);return;}
    pendingPackPhoto=photo;pendingCode=codes;editStock(k,value,true);
   });
  });
 }
 File packagePhoto(String id){
  if(id==null||!id.matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}"))return null;
  return new File(new File(getFilesDir(),"package-photos"),id+".jpg");
 }
 String copyPackagePhoto(Uri src,RectF crop){
  String id=UUID.randomUUID().toString();File dst=packagePhoto(id);
  if(!dst.getParentFile().isDirectory()&&!dst.getParentFile().mkdirs())return null;
  Bitmap b=null, cropped=null;
  try{b=packageBitmap(src,2500);cropped=b;
   if(crop!=null){int w=b.getWidth(),h=b.getHeight();
    int x=Math.max(0,Math.min(w-1,(int)Math.floor(w*crop.left))),y=Math.max(0,Math.min(h-1,(int)Math.floor(h*crop.top)));
    int r=Math.max(x+1,Math.min(w,(int)Math.ceil(w*crop.right))),bot=Math.max(y+1,Math.min(h,(int)Math.ceil(h*crop.bottom)));
    cropped=Bitmap.createBitmap(b,x,y,r-x,bot-y);
   }
   try(OutputStream out=new FileOutputStream(dst)){if(!cropped.compress(Bitmap.CompressFormat.JPEG,91,out))throw new IOException();}return id;
  }catch(Exception bad){dst.delete();return null;}finally{if(cropped!=null&&cropped!=b)cropped.recycle();if(b!=null)b.recycle();}
 }
 void showPackagePhoto(String id){
  File f=packagePhoto(id);Bitmap b=f==null?null:BitmapFactory.decodeFile(f.getPath());
  if(b==null){Toast.makeText(this,label(R.string.hp_this_photo_is_unavailable_on_this_phone_164),Toast.LENGTH_SHORT).show();return;}
  showZoomPhoto(b,label(R.string.hp_pack_photo_139));
 }
 void showZoomPhoto(Bitmap b,String title){
  ImageView image=new ImageView(this);image.setImageBitmap(b);image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  ScaleGestureDetector pinch=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
   @Override public boolean onScale(ScaleGestureDetector d){float scale=Math.min(5,Math.max(1,image.getScaleX()*d.getScaleFactor()));image.setPivotX(d.getFocusX());image.setPivotY(d.getFocusY());image.setScaleX(scale);image.setScaleY(scale);return true;}
  });image.setOnTouchListener((v,e)->{pinch.onTouchEvent(e);return true;});
  AlertDialog dlg=pillDialog().setTitle(title).setView(image).setPositiveButton(label(R.string.hp_close_98),null).create();
  showStep(stockDialog,dlg,()->{image.setImageDrawable(null);b.recycle();});
 }
 PhotoPack readCabinetPhoto(File photo)throws IOException{
  Bitmap b=packageBitmap(Uri.fromFile(photo),2200);TessBaseAPI tess=null;
  try{
   PhotoPack neural=null;
   try{neural=NeuralPackOcr.run(getAssets(),b);}catch(Exception|LinkageError unavailable){}
   PhotoPack secondary=null,latin=null;
   try{tess=createOcr();secondary=PackPhotoOcr.run(tess,b);}catch(Exception|LinkageError unavailable){}
   finally{if(tess!=null){tess.recycle();tess=null;}}
   try{tess=createOcr("eng");latin=PackPhotoOcr.runLatin(tess,b);}catch(Exception|LinkageError unavailable){}
   return PhotoPack.mergeLanguages(neural,secondary,latin);
  }finally{if(tess!=null)tess.recycle();b.recycle();}
 }
 int scanImage(Uri src)throws Exception{return (Integer)scanImage(src,false);}
 Object scanImage(Uri src,boolean document)throws Exception{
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
  return recognizeBitmap(bitmap,document);
 }
 TessBaseAPI createOcr()throws IOException{return createOcr("rus+eng");}
 TessBaseAPI createOcr(String languages)throws IOException{
   File root=new File(getFilesDir(),"ocr-v1"), td=new File(root,"tessdata");if(!td.isDirectory()&&!td.mkdirs())throw new IOException("OCR model");
   for(String lang:new String[]{"rus","eng"}){
    File dest=new File(td,lang+".traineddata");
    if(dest.length()>100000)continue;
    File temp=new File(td,lang+".tmp");
    try(InputStream in=getAssets().open(lang+".traineddata");OutputStream out=new FileOutputStream(temp)){byte[] buf=new byte[32768];for(int n;(n=in.read(buf))!=-1;)out.write(buf,0,n);}
    if(!temp.renameTo(dest))throw new IOException("OCR model");
   }
  TessBaseAPI tess=new TessBaseAPI();
  if(!tess.init(root.getAbsolutePath(),languages)){tess.recycle();throw new IOException("OCR model");}
  return tess;
 }
 Object recognizeBitmap(Bitmap bitmap,boolean document)throws Exception{
  TessBaseAPI tess=null;
  try{
   tess=createOcr();
   if(document){tess.setPageSegMode(6);tess.setImage(bitmap);return tess.getUTF8Text();}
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
 String documentError(Throwable failure){
  if(failure instanceof SecurityException)return label(R.string.hp_the_pdf_is_password_protected_or_unavailable_choose_165);
  if("PDF_SIZE".equals(failure.getMessage()))return label(R.string.hp_choose_a_pdf_up_to_20_mb_and_20_pages_or_paste_the_166);
  return label(R.string.hp_check_that_the_file_opens_on_your_phone_you_can_try_167);
 }
 String readDocument(Uri uri)throws Exception{
  String type=getContentResolver().getType(uri);
  if(type!=null&&type.startsWith("text/")){
   try(InputStream in=getContentResolver().openInputStream(uri)){return new String(readLimit(in),java.nio.charset.StandardCharsets.UTF_8);}
  }
  boolean pdf="application/pdf".equals(type);
  if(!pdf&&(type==null||"application/octet-stream".equals(type))){
   try(InputStream in=getContentResolver().openInputStream(uri)){byte[] intro=new byte[5];pdf=in!=null&&in.read(intro)==5&&"%PDF-".equals(new String(intro,java.nio.charset.StandardCharsets.US_ASCII));}
  }
  if(pdf)return readPdf(uri);
  Object content=scanImage(uri,true);return content instanceof String?(String)content:"";
 }
 String readPdf(Uri uri)throws Exception{
  File file=File.createTempFile("document-",".pdf",getCacheDir());
  try{
   try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(file)){
    if(in==null)throw new IOException();
    byte[] buf=new byte[16384];int total=0;
    for(int n;(n=in.read(buf))!=-1;){total+=n;if(total>20*1024*1024)throw new IOException("PDF_SIZE");out.write(buf,0,n);}
   }
   StringBuilder text=new StringBuilder();TessBaseAPI tess=null;
   try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
       android.graphics.pdf.PdfRenderer pdf=new android.graphics.pdf.PdfRenderer(fd)){
    if(pdf.getPageCount()>20)throw new IOException("PDF_SIZE");
    for(int i=0;i<pdf.getPageCount();i++){
     try(android.graphics.pdf.PdfRenderer.Page page=pdf.openPage(i)){
      StringBuilder pageText=new StringBuilder();
      if(Build.VERSION.SDK_INT>=35){
       try{for(android.graphics.pdf.content.PdfPageTextContent part:page.getTextContents()){
        String content=part.getText();if(content!=null&&!content.trim().isEmpty())pageText.append(content).append((char)10);
       }}catch(RuntimeException unsupported){pageText.setLength(0);}
      }
      if(pageText.toString().trim().length()<32){
       if(tess==null)tess=createOcr();
       float scale=Math.min(3f,2400f/Math.max(page.getWidth(),page.getHeight()));
       Bitmap b=Bitmap.createBitmap(Math.max(1,Math.round(page.getWidth()*scale)),Math.max(1,Math.round(page.getHeight()*scale)),Bitmap.Config.ARGB_8888);
       try{
        b.eraseColor(Color.WHITE);page.render(b,null,null,android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
        tess.setPageSegMode(3);tess.setImage(b);
        String ocr=tess.getUTF8Text();if(ocr!=null&&ocr.trim().length()>pageText.toString().trim().length()){pageText.setLength(0);pageText.append(ocr);}
       }finally{b.recycle();}
      }
      if(text.length()>0)text.append((char)10).append((char)10);
      text.append(pageText);
     }
    }
   }finally{if(tess!=null)tess.recycle();}
   return text.toString();
  }finally{file.delete();}
 }
 static void scanPass(TessBaseAPI tess,Bitmap bm,int mode,Set<Integer> values){
  tess.setPageSegMode(mode);tess.setImage(bm);values.addAll(packCandidates(tess.getUTF8Text()));
 }
 static Set<Integer> packCandidates(String raw){return PhotoPack.packCandidates(raw);}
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
 static final String OPEN_LIVE="local.doseclock.med.next.OPEN_LIVE";
 String focusLiveTime="";
 static PendingIntent openingLive(Context c,long at){
  Intent i=new Intent(c,Main.class).setAction(OPEN_LIVE).setData(Uri.parse("happypills://dose/"+at))
   .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP).putExtra("live_at",at);
  return PendingIntent.getActivity(c,LIVE_ID,i,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
 }
 int pendingAudit=-1;
 Dialog auditCard;
 void showAuditCard(){
  if(pendingAudit<0||isFinishing())return;
  int i=pendingAudit;pendingAudit=-1;
  if(auditCard!=null)auditCard.dismiss();
  Dialog card=new Dialog(this);
  auditCard=card;card.requestWindowFeature(Window.FEATURE_NO_TITLE);
  LinearLayout body=col();body.setBackground(box(SUR,22));body.setClipToOutline(true);
  ImageView image=new ImageView(this);
  image.setImageBitmap(CabinetAudit.art(i,false));image.setAdjustViewBounds(true);image.setScaleType(ImageView.ScaleType.FIT_CENTER);
  image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  body.addView(image,new LinearLayout.LayoutParams(-1,-2));
  TextView caption=t(CabinetAudit.caption(this,i),16,FG,true);
  caption.setGravity(Gravity.CENTER);caption.setPadding(dp(20),dp(15),dp(20),dp(19));
  body.addView(caption,new LinearLayout.LayoutParams(-1,-2));
  card.setContentView(body);card.setCancelable(true);card.setCanceledOnTouchOutside(true);
  card.setOnDismissListener(d->{if(auditCard==card)auditCard=null;});
  Window w=card.getWindow();
  if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setGravity(Gravity.CENTER);w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.52f);}
  card.show();
  if(w!=null)w.setLayout(Math.min(dp(390),getResources().getDisplayMetrics().widthPixels-dp(40)),WindowManager.LayoutParams.WRAP_CONTENT);
 }
 void selectLive(Intent i){
  if(i!=null&&CabinetAudit.OPEN.equals(i.getAction())){
   int issue=i.getIntExtra(CabinetAudit.NOTE,-1);
   pendingAudit=issue>=0&&issue<CabinetAudit.COUNT?issue:Math.floorMod(CabinetAudit.prefs(this).getInt("next_note",1)-1,CabinetAudit.COUNT);
   setIntent(new Intent(this,Main.class));
   all=false;stockTab=true;detailStock=-1;recapOpen=false;viewportPositions.remove("cabinet:-1");resumeKey="";resumeY=0;backgroundAt=0;focusLiveTime="";courseJustEnded=endedCourse();return;
  }
  if(i==null||!OPEN_LIVE.equals(i.getAction()))return;
  long now=System.currentTimeMillis(),at=i.getLongExtra("live_at",0);
  if(at<=0||at<now-LIVE_WINDOW||at>now+LIVE_WINDOW||at!=nextUpcoming(this,now))at=nextUpcoming(this,now);
  all=false;stockTab=false;detailStock=-1;recapOpen=false;resumeKey="";resumeY=0;focusLiveTime="";
  if(at==Long.MAX_VALUE){selected=LocalDate.now();return;}
  ZonedDateTime point=Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault());
  selected=point.toLocalDate();focusLiveTime=point.format(CLOCK);
 }
 @Override protected void onNewIntent(Intent i){
  super.onNewIntent(i);setIntent(i);selectLive(i);
 }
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
  if(!delivery(c)||!prefs(c).getBoolean("live_dose",true)||!notifyAllowed(c)||!allowed(c)){n.cancel(LIVE_ID);return;}
  long now=System.currentTimeMillis(), at=nextUpcoming(c,now);
  if(at==Long.MAX_VALUE){n.cancel(LIVE_ID);return;}
  try{
   if(at-now>LIVE_WINDOW){n.cancel(LIVE_ID);alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at-LIVE_WINDOW,refresh);return;}
   NotificationChannel ch=new NotificationChannel(LIVE_CHANNEL,Copy.text(c,R.string.hp_next_dose_on_the_lock_screen_174),NotificationManager.IMPORTANCE_LOW);
   ch.setDescription(Copy.text(c,R.string.hp_a_quiet_card_with_the_time_and_a_generic_message_no_175));ch.setSound(null,null);ch.enableVibration(false);ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);n.createNotificationChannel(ch);
   String time=Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).format(CLOCK);
   Notification.Builder b=new Notification.Builder(c,LIVE_CHANNEL).setSmallIcon(R.drawable.pill_face_notice)
    .setContentTitle(time).setContentText(Copy.text(c,R.string.forget)).setContentIntent(openingLive(c,at)).setOnlyAlertOnce(true).setOngoing(true).setShowWhen(false)
    .setTimeoutAfter(at+LIVE_WINDOW-now).setVisibility(Notification.VISIBILITY_PUBLIC).setShortCriticalText("")
    .addAction(new Notification.Action.Builder((android.graphics.drawable.Icon)null,Copy.text(c,R.string.hp_turn_off_this_card_176),alarm(c,LIVE_ID,LIVE_STOP,0)).build());
   if(n.canPostPromotedNotifications()){Bundle x=new Bundle();x.putBoolean("android.requestPromotedOngoing",true);b.addExtras(x);}
   n.notify(LIVE_ID,b.build());
   alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,at+LIVE_WINDOW,refresh);
  }catch(SecurityException ignored){}
 }
 void liveControls(LinearLayout panel,Runnable refresh){
  if(Build.VERSION.SDK_INT<36)return;
  entryRule(panel);
  Switch toggle=new Switch(this);toggle.setMinHeight(dp(48));toggle.setTextSize(15);toggle.setPaddingRelative(dp(9),0,dp(9),0);toggle.setSwitchPadding(dp(10));toggle.setText(label(R.string.hp_dose_time_in_now_bar_177));toggle.setTextColor(FG);toggle.setChecked(prefs(this).getBoolean("live_dose",true));
  toggle.setOnCheckedChangeListener((w,on)->{prefs(this).edit().putBoolean("live_dose",on).apply();syncLive(this);draw();refresh.run();});add(panel,toggle,0);
  TextView info=t(label(R.string.hp_from_20_minutes_before_to_20_minutes_after_a_dose_n_178),13,SUB,false);info.setPaddingRelative(dp(9),0,dp(9),dp(6));add(panel,info,0);
  NotificationManager n=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
  if(toggle.isChecked()&&!n.canPostPromotedNotifications())add(panel,entryAction(label(R.string.hp_allow_live_notifications_179),15,()->{
   try{startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
   catch(ActivityNotFoundException missing){startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}
  }),10);
 }

 static void channel(Context c){NotificationManager n=(NotificationManager)c.getSystemService(NOTIFICATION_SERVICE);NotificationChannel ch=new NotificationChannel(CHANNEL,Copy.text(c,R.string.hp_dose_reminders_180),NotificationManager.IMPORTANCE_HIGH);ch.setDescription(Copy.text(c,R.string.hp_sound_and_vibration_for_scheduled_doses_181));ch.enableVibration(true);ch.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);n.createNotificationChannel(ch);}
 static void post(Context c,int id,String title,String body){post(c,id,title,body,false);}
 static void post(Context c,int id,String title,String body,boolean red){
  channel(c);Notification publicNotice=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.pill_face_notice).setContentTitle("Happy Pills").setContentText(Copy.text(c,R.string.hp_open_reminder_182)).build();
  Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.pill_face_notice).setContentTitle(title).setContentText(body).setColor(red?0xffbe123c:0xff6d5aa8).setStyle(new Notification.BigTextStyle().bigText(body)).setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(publicNotice).setContentIntent(opening(c)).setAutoCancel(true).build();
  ((NotificationManager)c.getSystemService(NOTIFICATION_SERVICE)).notify(id,n);
 }
 public static class Alerts extends BroadcastReceiver{
  public void onReceive(Context c,Intent i){String action=i.getAction();
   if(Intent.ACTION_LOCALE_CHANGED.equals(action)){channel(c);syncLive(c);return;}
   if(LIVE_STOP.equals(action)){prefs(c).edit().putBoolean("live_dose",false).apply();syncLive(c);return;}
   if(LIVE_ACTION.equals(action)){syncLive(c);return;}
   if(STOCK.equals(action)){postStock(c,i.getIntExtra("id",-1));return;}
   if(STOCK_EXPIRY.equals(action)){postExpiry(c,i.getIntExtra("id",-1));return;}
   if(TEST.equals(action)){post(c,99999,Copy.text(c,R.string.hp_notification_test_183),Copy.text(c,R.string.hp_the_test_worked_this_isn_t_a_dose_reminder_184));return;}
   if(!ALARM.equals(action)){sync(c);syncLive(c);return;}
   JSONObject o=find(c,i.getIntExtra("id",-1)); if(o==null||!o.optBoolean("on"))return;
   long stamp=i.getLongExtra("stamp",0);LocalDate date=Instant.ofEpochMilli(stamp).atZone(ZoneId.systemDefault()).toLocalDate();int id=o.optInt("id");
   if(date.equals(LocalDate.now())&&applies(o,date)&&!prefs(c).getBoolean(mark(id,date),false)&&System.currentTimeMillis()-stamp<3600000L)
    post(c,id,o.optString("time")+"  ·  "+o.optString("name"),o.optString("dose")+" — "+o.optString("note"));
   schedule(c,o);syncLive(c);
  }
 }

 @Override protected void attachBaseContext(Context base){super.attachBaseContext(Copy.appearance(base));}
 String label(int id){return getString(id);}
 // Release check is isolated from medicine state; no continuous service or timer.
 private static boolean releaseInFlight=false;
 private static final java.util.ArrayList<java.lang.ref.WeakReference<Main>> releaseWaiters=new java.util.ArrayList<>();
 private View releaseBanner;
 private FrameLayout releaseHost;
 private TextView releaseStatus;
 private TextView releaseCheckButton,releaseOpenButton;
 private boolean releaseForeground=false;
 private android.content.SharedPreferences releasePrefs(){return getSharedPreferences("app_release",MODE_PRIVATE);}
 private String installedVersion(){
  try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception ex){return "";}
 }
 private String availableRelease(){
  String v=releasePrefs().getString("available","");
  try{return AppRelease.compare(v,installedVersion())>0?v:"";}catch(RuntimeException invalid){return "";}
 }
 private void openReleasePage(){
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(AppRelease.RELEASES)));}
  catch(ActivityNotFoundException e){Toast.makeText(this,label(R.string.hp_no_browser_available_209),Toast.LENGTH_SHORT).show();}
 }
 private void checkAppRelease(boolean manual){
  if(manual&&releaseStatus!=null){releaseStatus.setText(label(R.string.app_update_checking));releaseCheckButton.setEnabled(false);}
  if(releaseInFlight){
   for(java.lang.ref.WeakReference<Main> ref:releaseWaiters)if(ref.get()==this)return;
   releaseWaiters.add(new java.lang.ref.WeakReference<>(this));return;
  }
  if(!manual&&!AppRelease.due(releasePrefs().getLong("last",0),System.currentTimeMillis(),releasePrefs().getBoolean("failed",false)))return;
  releaseInFlight=true;releaseWaiters.add(new java.lang.ref.WeakReference<>(this));
  final Context app=getApplicationContext();final String installed=installedVersion();
  new Thread(()->{
   String v=null;try{v=AppRelease.fetch(installed);}catch(Exception unavailable){}
   final String result=v;
   android.content.SharedPreferences.Editor edit=app.getSharedPreferences("app_release",MODE_PRIVATE).edit().putLong("last",System.currentTimeMillis()).putBoolean("failed",result==null);
   if(result!=null)edit.putString("available",result);
   edit.apply();
   new Handler(Looper.getMainLooper()).post(()->{
    releaseInFlight=false;
    java.util.ArrayList<java.lang.ref.WeakReference<Main>> targets=new java.util.ArrayList<>(releaseWaiters);releaseWaiters.clear();
    for(java.lang.ref.WeakReference<Main> ref:targets){
     Main activity=ref.get();if(activity!=null&&!activity.isFinishing()&&!activity.isDestroyed())activity.releaseResult(result);
    }
   });
  },"happy-pills-release").start();
 }
 private void releaseResult(String result){
  if(releaseStatus!=null){
   releaseStatus.setText(result==null?label(R.string.app_update_failed):result.isEmpty()?label(R.string.app_update_current):getString(R.string.app_update_available,result));
   releaseCheckButton.setEnabled(true);releaseOpenButton.setVisibility(availableRelease().isEmpty()?View.GONE:View.VISIBLE);
  }
  if(releaseForeground)renderReleaseBanner(true);
 }
 private void renderReleaseBanner(boolean animate){
  if(releaseHost==null)return;
  String v=availableRelease();
  boolean show=!v.isEmpty()&&!v.equals(releasePrefs().getString("dismissed",""));
  if(!show){if(releaseBanner!=null&&releaseBanner.getParent()==releaseHost)releaseHost.removeView(releaseBanner);releaseBanner=null;return;}
  if(releaseBanner!=null&&releaseBanner.getParent()==releaseHost&&v.equals(releaseBanner.getTag()))return;
  if(releaseBanner!=null&&releaseBanner.getParent()==releaseHost)releaseHost.removeView(releaseBanner);
  final int fill=night()?0xff59451f:0xffffefb8,ink=night()?0xffffedb8:0xff49370d,edge=night()?0xff967942:0xffe6c46b;
  LinearLayout card=col();card.setTag(v);card.setPadding(dp(14),dp(10),dp(14),dp(10));card.setBackground(framed(fill,edge,16));
  LinearLayout heading=row();TextView title=t(getString(R.string.app_update_available,v),16,ink,true);if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
  heading.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  TextView close=t("×",24,ink,true);close.setGravity(Gravity.CENTER);close.setContentDescription(label(R.string.app_update_dismiss));close.setFocusable(true);
  heading.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48)));
  close.setOnClickListener(x->{MotionFeedback.tap(x);releasePrefs().edit().putString("dismissed",v).apply();renderReleaseBanner(false);});iconMotion(close);
  add(card,heading,2);
  TextView action=t(label(R.string.app_update_open),14,ink,true);action.setMinHeight(dp(48));action.setGravity(Gravity.CENTER);action.setPadding(dp(8),dp(6),dp(8),dp(6));action.setFocusable(true);
  action.setBackground(new RippleDrawable(ColorStateList.valueOf(0x3049370d),framed(fill,edge,12),box(Color.WHITE,12)));
  action.setOnClickListener(x->{MotionFeedback.tap(x);openReleasePage();});touchMotion(action);add(card,action,0);
  FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(-1,-2,Gravity.TOP);
  lp.setMargins(dp(18),dp(4),dp(18),0);card.setElevation(dp(5));card.setClickable(true);
  releaseHost.addView(card,lp);releaseBanner=card;
  if(animate&&motion()){card.setAlpha(0f);card.setTranslationY(-dp(6));card.animate().alpha(1f).translationY(0f).setDuration(180).setInterpolator(SOFT_EASE).start();}
 }
 private boolean reopenSettings;
 private void chooseSetting(String key,String value,AlertDialog d){
  if(value.equals(prefs(this).getString(key,Copy.SYSTEM)))return;
  prefs(this).edit().putString(key,value).apply();
  d.dismiss();reopenSettings=true;recreate();
 }
 private void settingChoices(LinearLayout panel,int title,String key,String[] values,int[] labels,AlertDialog d){
  String chosen=prefs(this).getString(key,Copy.SYSTEM);int index=Arrays.asList(values).indexOf(chosen);
  if(index<0)index=0;final int current=index;
  LinearLayout line=row();line.setMinimumHeight(dp(52));line.setFocusable(true);line.setPaddingRelative(dp(8),dp(4),dp(6),dp(4));
  LinearLayout words=col();add(words,t(label(title),16,FG,true),2);add(words,t(label(labels[current]),14,SUB,false),0);share(line,words,0);
  line.addView(pillChevron(false),new LinearLayout.LayoutParams(dp(28),dp(28)));
  String[] names=Arrays.stream(labels).mapToObj(this::label).toArray(String[]::new);
  line.setContentDescription(label(title)+": "+names[current]);
  entryFeedback(line,()->selectInline(line,names,current,i->chooseSetting(key,values[i],d)));
  add(panel,line,6);entryRule(panel);
 }
 private void openGithub(){
  try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://github.com/sirdimitry/happy-pills")));}
  catch(ActivityNotFoundException e){Toast.makeText(this,label(R.string.hp_no_browser_available_209),Toast.LENGTH_SHORT).show();}
 }
 private void openReminderSettings(){
  LinearLayout panel=col();panel.setPadding(dp(18),0,dp(18),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(panel);
  AlertDialog d=pillDialog().setTitle(label(R.string.entries_reminders)).setView(scroll).setPositiveButton(label(R.string.hp_close_98),null).create();
  Runnable refresh=()->{d.dismiss();new Handler(Looper.getMainLooper()).post(this::openReminderSettings);};
  deliveryControls(panel,d,refresh);liveControls(panel,refresh);entryRule(panel);
  add(panel,entryAction(label(R.string.hp_test_notification_210),15,this::testEntryNotification),0);
  d.show();
 }
 private void openBackupSettings(){
  LinearLayout panel=col();panel.setPadding(dp(18),0,dp(18),dp(8));
  AlertDialog d=pillDialog().setTitle(label(R.string.entries_backups)).setView(panel).setPositiveButton(label(R.string.hp_close_98),null).create();
  add(panel,entryAction(label(R.string.hp_save_a_backup_15),15,()->{d.dismiss();backupPicker(true);}),0);
  entryRule(panel);add(panel,entryAction(label(R.string.hp_open_a_backup_16),15,()->{d.dismiss();backupPicker(false);}),0);d.show();
 }
 private void openSettings(){
  LinearLayout fields=col();fields.setPadding(dp(20),dp(10),dp(20),0);
  ScrollView sc=new ScrollView(this);sc.addView(fields);
  AlertDialog d=pillDialog().setTitle(label(R.string.settings)).setView(sc).setPositiveButton(label(R.string.hp_close_98),null).create();
  settingChoices(fields,R.string.language,Copy.LANGUAGE,new String[]{Copy.SYSTEM,"en","ru"},new int[]{R.string.follow_system,R.string.english,R.string.russian},d);
  settingChoices(fields,R.string.theme,Copy.THEME,new String[]{Copy.SYSTEM,"light","dark"},new int[]{R.string.follow_system,R.string.light,R.string.dark},d);
  Switch audit=new Switch(this);audit.setText(label(R.string.audit_toggle));audit.setMinHeight(dp(48));audit.setChecked(CabinetAudit.enabled(this));
  audit.setOnCheckedChangeListener((v,checked)->{CabinetAudit.prefs(this).edit().putBoolean(CabinetAudit.ENABLED,checked).apply();CabinetAudit.schedule(this);});
  add(fields,audit,9);
  add(fields,btn(label(R.string.catalog_settings),false,()->{d.dismiss();openCatalogSettings();}),10);
  add(fields,btn(label(R.string.entries_reminders),false,()->{d.dismiss();openReminderSettings();}),8);
  add(fields,btn(label(R.string.entries_backups),false,()->{d.dismiss();openBackupSettings();}),8);
  add(fields,entryAction(label(R.string.hp_happy_pills_on_github_208),14,this::openGithub),8);
  add(fields,t(getString(R.string.app_version,installedVersion()),15,SUB,true),8);
  releaseStatus=t("",14,SUB,false);releaseStatus.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  String available=availableRelease();if(!available.isEmpty())releaseStatus.setText(getString(R.string.app_update_available,available));
  else if(releaseInFlight)releaseStatus.setText(label(R.string.app_update_checking));
  releaseCheckButton=btn(label(R.string.app_update_check),false,()->checkAppRelease(true));
  releaseCheckButton.setEnabled(!releaseInFlight);add(fields,releaseCheckButton,4);add(fields,releaseStatus,8);
  releaseOpenButton=btn(label(R.string.app_update_open),false,this::openReleasePage);
  releaseOpenButton.setVisibility(available.isEmpty()?View.GONE:View.VISIBLE);add(fields,releaseOpenButton,8);
  d.setOnDismissListener(x->{releaseStatus=null;releaseCheckButton=null;releaseOpenButton=null;});
  d.show();
 }
 private View stockBackIcon(){
  ImageButton b=new ImageButton(this);
  b.setImageResource(R.drawable.ic_stock_chevron);b.setScaleType(ImageView.ScaleType.CENTER);
  b.setImageTintList(ColorStateList.valueOf(MINT));
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),null,box(Color.WHITE,14)));
  b.setContentDescription(label(R.string.stock_back_accessible));b.setFocusable(true);
  b.setOnClickListener(v->{MotionFeedback.tap(v);closeStockDetail();});iconMotion(b);
  return b;
 }
 private View settingsIcon(){
  ImageButton b=new ImageButton(this);b.setImageResource(R.drawable.ic_settings);b.setImageTintList(ColorStateList.valueOf(MINT));b.setScaleType(ImageView.ScaleType.CENTER);
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(SOFT,EDGE,15),box(Color.WHITE,15)));
  b.setContentDescription(label(R.string.settings));b.setFocusable(true);
  b.setOnClickListener(v->{MotionFeedback.tap(v);openSettings();});iconMotion(b);return b;
 }
 public void onCreate(Bundle b){super.onCreate(b);applyPalette();if(b!=null){courseRow=b.getInt("courseRow",-1);stockTab=b.getBoolean("stockTab");all=b.getBoolean("allTab");detailStock=b.getInt("detailStock",-1);recapOpen=b.getBoolean("recapOpen",false);recapYear=b.getInt("recapYear",LocalDate.now().getYear());listY=b.getInt("listY");courseJustEnded=b.getBoolean("courseJustEnded");resumeKey=b.getString("resumeKey","");resumeY=b.getInt("resumeY");reopenSettings=b.getBoolean("reopenSettings");try{selected=LocalDate.parse(b.getString("selectedDay",""));}catch(RuntimeException invalid){}scanK=b.getInt("scanK",-1);photoToken=b.getString("photoToken");}restoreViewportState(b);restorePackState(b);if(b==null){defaultTab();selectLive(getIntent());}getWindow().getDecorView().setSystemUiVisibility(night()?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);channel(this);rows(this);migratePrescriptionDocuments();removeDuplicatePrescriptionDrafts();}
 public void onResume(){super.onResume();releaseForeground=true;sync(this);syncLive(this);CatalogUpdate.schedule(this,false);CabinetAudit.schedule(this);courseJustEnded=endedCourse();draw();resumePackState();if(reopenSettings){reopenSettings=false;openSettings();}showAuditCard();checkAppRelease(false);}
 public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);sync(this);syncLive(this);draw();}
 int dp(float x){return (int)(getResources().getDisplayMetrics().density*x+.5f);}
 static final int PANEL_RADIUS=24,ROW_RADIUS=15;
 static final android.view.animation.Interpolator SOFT_EASE=new android.view.animation.PathInterpolator(.2f,.72f,.24f,1f);
 boolean motion(){return MotionFeedback.enabled();}
 TextView panelHeading(CharSequence value){
  TextView title=t(value.toString(),21,FG,true);title.setPadding(dp(22),dp(20),dp(22),dp(12));
  if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);return title;
 }
 private final Set<AlertDialog> dialogRegistry=Collections.newSetFromMap(new WeakHashMap<AlertDialog,Boolean>());
 AlertDialog dialogFor(View anchor){
  if(anchor==null)return null;View root=anchor.getRootView();
  for(AlertDialog d:dialogRegistry)if(d.getWindow()!=null&&d.getWindow().getDecorView()==root)return d;
  return null;
 }
 void selectInline(View anchor,CharSequence[] choices,int current,java.util.function.IntConsumer chosen){
  PopupMenu menu=new PopupMenu(this,anchor);
  for(int n=0;n<choices.length;n++){MenuItem item=menu.getMenu().add(1,n,n,choices[n]);if(current>=0){item.setCheckable(true);item.setChecked(n==current);}}
  if(current>=0)menu.getMenu().setGroupCheckable(1,true,true);
  menu.setOnMenuItemClickListener(item->{chosen.accept(item.getItemId());return true;});
  menu.show();
 }
 AlertDialog.Builder pillDialog(){return new PillDialogBuilder(false);}
 AlertDialog.Builder formDialog(){return new PillDialogBuilder(true);}
 void showStep(AlertDialog parent,AlertDialog child){showStep(parent,child,()->{});}
 void showStep(AlertDialog parent,AlertDialog child,Runnable onDismiss){
  if(parent==null){child.setOnDismissListener(ignored->onDismiss.run());child.show();return;}
  View decor=parent.getWindow()==null?null:parent.getWindow().getDecorView();
  parent.hide();
  child.setOnDismissListener(ignored->{
   onDismiss.run();
   if(!isFinishing()&&!isDestroyed()&&decor!=null&&decor.isAttachedToWindow())parent.show();
  });
  try{child.show();}catch(RuntimeException failure){if(decor!=null&&decor.isAttachedToWindow())parent.show();throw failure;}
 }
 final class PillDialogBuilder extends AlertDialog.Builder {
  final boolean form;
  PillDialogBuilder(boolean full){super(Main.this,R.style.PillDialogTheme);form=full;}
  @Override public AlertDialog.Builder setTitle(CharSequence value){
   return super.setCustomTitle(panelHeading(value));
  }
  @Override public AlertDialog.Builder setTitle(int value){return setTitle(getText(value));}
  @Override public AlertDialog.Builder setItems(CharSequence[] opts,DialogInterface.OnClickListener selected){
   BaseAdapter adapter=new BaseAdapter(){
    @Override public int getCount(){return opts.length;}
    @Override public CharSequence getItem(int position){return opts[position];}
    @Override public long getItemId(int position){return position;}
    @Override public View getView(int position,View old,ViewGroup parent){
     LinearLayout gutter=col();gutter.setPadding(dp(14),dp(3),dp(14),dp(3));
     LinearLayout cell=row();cell.setMinimumHeight(dp(52));cell.setPadding(dp(12),dp(8),dp(8),dp(8));
     cell.setBackground(framed(SOFT,EDGE,ROW_RADIUS));
     TextView label=t(getItem(position).toString(),15,FG,true);
     cell.addView(label,new LinearLayout.LayoutParams(0,-2,1));
     cell.addView(pillChevron(false),new LinearLayout.LayoutParams(dp(28),dp(26)));
     gutter.addView(cell,new LinearLayout.LayoutParams(-1,-2));return gutter;
    }
   };
   return super.setAdapter(adapter,selected);
  }
  @Override public AlertDialog create(){AlertDialog dlg=super.create();skinDialog(dlg,form);dialogRegistry.add(dlg);return dlg;}
  @Override public AlertDialog show(){AlertDialog dlg=create();dlg.show();return dlg;}
 }
 void skinDialog(AlertDialog dialog){skinDialog(dialog,false);}
 void skinDialog(AlertDialog dialog,boolean form){
  Window w=dialog.getWindow();if(w==null)return;
  w.setBackgroundDrawable(new InsetDrawable(framed(SUR,EDGE,PANEL_RADIUS),dp(1)));
  w.setDimAmount(.58f);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
  w.setWindowAnimations(motion()?R.style.HappyMotionDialog:R.style.HappyMotionNone);
  View decor=w.getDecorView();
  decor.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
   @Override public boolean onPreDraw(){
    if(!dialog.isShowing()||decor.getWidth()==0)return true;
    decor.getViewTreeObserver().removeOnPreDrawListener(this);
    int avail=getResources().getDisplayMetrics().widthPixels-dp(36);
    int width=Math.max(dp(1),Math.min(dp(form?600:490),form?getResources().getDisplayMetrics().widthPixels:avail));
    int height=form?WindowManager.LayoutParams.MATCH_PARENT:WindowManager.LayoutParams.WRAP_CONTENT;
    if(w.getAttributes().width!=width||w.getAttributes().height!=height){w.setLayout(width,height);}
    TextView message=dialog.findViewById(android.R.id.message);
    if(message!=null){message.setTextColor(SUB);message.setTextSize(15);message.setLineSpacing(dp(2),1f);}
    ListView list=dialog.getListView();
    if(list!=null){
     list.setDivider(null);list.setDividerHeight(0);list.setPadding(0,dp(2),0,dp(6));
     list.setSelector(new InsetDrawable(new RippleDrawable(ColorStateList.valueOf(RIPPLE),null,box(Color.WHITE,ROW_RADIUS)),dp(14),dp(3),dp(14),dp(3)));
     list.setDrawSelectorOnTop(true);list.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
     list.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
    }
    for(int key:new int[]{DialogInterface.BUTTON_NEGATIVE,DialogInterface.BUTTON_NEUTRAL,DialogInterface.BUTTON_POSITIVE}){
     Button b=dialog.getButton(key);if(b==null||b.getVisibility()!=View.VISIBLE)continue;
     boolean main=key==DialogInterface.BUTTON_POSITIVE;
     b.setAllCaps(false);b.setTextSize(14);b.setMinHeight(dp(48));
      b.setMinWidth(Math.max(dp(80),(int)Math.ceil(b.getPaint().measureText(b.getText().toString()))+dp(28)));
      b.setPadding(dp(14),0,dp(14),0);
     b.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
     int[][] states={{-android.R.attr.state_enabled},{}};
     b.setTextColor(new ColorStateList(states,new int[]{SUB,main?ONACCENT:FG}));
     StateListDrawable fill=new StateListDrawable();
     fill.addState(states[0],framed(SOFT,EDGE,13));fill.addState(states[1],framed(main?MINT:SUR,main?MINT:EDGE,13));
     RippleDrawable press=new RippleDrawable(ColorStateList.valueOf(main&&!night()?0x44ffffff:RIPPLE),fill,box(Color.WHITE,13));
     b.setBackground(new InsetDrawable(press,dp(3),dp(3),dp(3),dp(3)));
     b.setStateListAnimator(null);touchMotion(b);
    }
    return true;
   }
  });
 }
 AlertDialog processingPanel(String title,String message){
  LinearLayout body=row();body.setPadding(dp(21),dp(3),dp(21),dp(21));body.setMinimumHeight(dp(66));
  ProgressBar spin=new ProgressBar(this,null,android.R.attr.progressBarStyleSmall);
  spin.setIndeterminateTintList(ColorStateList.valueOf(MINT));
  spin.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  LinearLayout.LayoutParams icon=new LinearLayout.LayoutParams(dp(24),dp(24));icon.setMarginEnd(dp(13));
  body.addView(spin,icon);body.addView(t(message,15,SUB,false),new LinearLayout.LayoutParams(0,-2,1));
  return pillDialog().setTitle(title).setView(body).setCancelable(false).show();
 }
 ImageView pillChevron(boolean open){
  ImageView i=new ImageView(this);i.setImageResource(R.drawable.ic_list_chevron);i.setScaleType(ImageView.ScaleType.CENTER);
  i.setImageTintList(ColorStateList.valueOf(MINT));i.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  i.setRotation(open?90f:0f);return i;
 }
 void chevronTo(ImageView arrow,boolean open,boolean animate){
  float angle=open?90f:0f;arrow.animate().cancel();
  if(animate&&motion()&&arrow.isLaidOut())arrow.animate().rotation(angle).setDuration(235).setInterpolator(MotionFeedback.ENTER).start();
  else arrow.setRotation(angle);
 }
 void packTransition(LinearLayout card){
  if(!motion()||!card.isLaidOut())return;
  android.transition.TransitionSet set=new android.transition.TransitionSet();
  set.addTransition(new android.transition.ChangeBounds().setDuration(MotionFeedback.REVEAL_MS));
  set.addTransition(new android.transition.Fade().setDuration(185));
  set.setOrdering(android.transition.TransitionSet.ORDERING_TOGETHER);
  set.setInterpolator(MotionFeedback.ENTER);
  android.transition.TransitionManager.endTransitions(card);android.transition.TransitionManager.beginDelayedTransition(card,set);
 }
 // UI corners only. Pill, ampoule and package illustrations retain their actual shapes.
 GradientDrawable box(int color,int r){GradientDrawable b=new GradientDrawable();b.setColor(color);b.setCornerRadius(dp(r*.5f));return b;}
 TextView t(String val,float size,int color,boolean bold){TextView v=new TextView(this);v.setText(val);v.setTextSize(size);v.setTextColor(color);v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return v;}
 void add(LinearLayout parent,View child,int margin){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(margin);parent.addView(child,lp);}
 LinearLayout col(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);return l;}
 LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView btn(String text,boolean primary,Runnable action){TextView b=t(text,14,primary?ONACCENT:FG,true);b.setGravity(Gravity.CENTER);b.setMinHeight(dp(48));b.setPadding(dp(13),dp(8),dp(13),dp(8));b.setBackground(new RippleDrawable(ColorStateList.valueOf(primary&& !night()?0x44ffffff:RIPPLE),(primary?box(MINT,12):framed(SUR,EDGE,12)),box(0xffffffff,12)));b.setOnClickListener(v->{MotionFeedback.tap(v);action.run();});b.setFocusable(true);touchMotion(b);return b;}
 void share(LinearLayout l,View v,int j){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginStart(dp(j));l.addView(v,p);}
 boolean tightActions(){return getResources().getConfiguration().screenWidthDp<420&&getResources().getConfiguration().fontScale>=1.25f;}
 LinearLayout adaptiveActions(){return tightActions()?col():row();}
 void putAction(LinearLayout host,View child,int gap){
  if(host.getOrientation()==LinearLayout.VERTICAL){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(gap);host.addView(child,lp);}
  else share(host,child,gap);
 }


 FrameLayout dayStage;LinearLayout dayPanel, previewPanel;int previewStep, moveToken;boolean sliding;
 final LinkedHashMap<LocalDate,Float> shownProgress=new LinkedHashMap<>();
 View disclosure(String title,LinearLayout content){
  LinearLayout line=row();line.setMinimumHeight(dp(48));line.setPaddingRelative(dp(8),dp(2),dp(4),dp(2));line.setFocusable(true);
  TextView text=t(title,15,FG,true);share(line,text,0);ImageView arrow=pillChevron(content.getVisibility()==View.VISIBLE);
  line.addView(arrow,new LinearLayout.LayoutParams(dp(28),dp(30)));
  Runnable update=()->{boolean open=content.getVisibility()==View.VISIBLE;chevronTo(arrow,open,false);line.setContentDescription(title+", "+label(open?R.string.hp_collapse_227:R.string.hp_expand_226));};
  content.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->update.run());update.run();
  entryFeedback(line,()->{boolean open=content.getVisibility()!=View.VISIBLE;content.setVisibility(open?View.VISIBLE:View.GONE);update.run();chevronTo(arrow,open,true);});
  return line;
 }
 View currentPageView(){return page==null?null:(View)page.getParent();}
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
  if(p.getChildCount()==0)add(p,t(label(R.string.hp_nothing_scheduled_for_this_day_185),17,SUB,false),16);
 }
 ArrayList<JSONObject> daily(LocalDate day){
  JSONArray all=rows(this);ArrayList<JSONObject> out=new ArrayList<>();
  for(int i=0;i<all.length();i++){JSONObject o=all.optJSONObject(i);if(o!=null&&applies(o,day)&&(o.optBoolean("on")||archived(o)&&prefs(this).getBoolean(mark(o.optInt("id"),day),false)))out.add(o);}
  out.sort(Comparator.comparing(o->o.optString("time")));return out;
 }
 void turnDay(int step,boolean animate){finishTurn(step,animate);}
 void moveCards(float dx){
  if(dayPanel==null||dayStage==null||!android.animation.ValueAnimator.areAnimatorsEnabled())return;
  int w=dayStage.getWidth();if(w<=0)return;dx=Math.max(-w,Math.min(w,dx));
  int step=dx<0?1:dx>0?-1:0; if(step!=0)addPreview(step);
  float f=Math.min(1f,Math.abs(dx)/w);
  dayPanel.setTranslationX(dx);dayPanel.setAlpha(1f-.22f*f);
  if(previewPanel!=null){previewPanel.setTranslationX(previewStep*w+dx);previewPanel.setAlpha(.76f+.24f*f);}
 }
 void finishTurn(int step,boolean animate){
  if(sliding)return;
  if(!animate||dayPanel==null||dayStage==null||dayStage.getWidth()<1||!motion()){
   if(dayPanel!=null){dayPanel.setTranslationX(0);dayPanel.setAlpha(1f);}removePreview();
   if(step!=0){selected=selected.plusDays(step);draw();}return;
  }
  int token=++moveToken,w=dayStage.getWidth();LinearLayout old=dayPanel;
  if(step!=0)addPreview(step);LinearLayout incoming=previewPanel;
  sliding=true;float end=step==0?0:-w*step;
  int duration=step==0?180:MotionFeedback.SWIPE_MS;
  if(incoming!=null)incoming.animate().translationX(step==0?previewStep*w:0).alpha(step==0?.76f:1f).setDuration(duration).setInterpolator(MotionFeedback.ENTER).start();
  old.animate().translationX(end).alpha(step==0?1f:.7f).setDuration(duration).setInterpolator(MotionFeedback.ENTER).withEndAction(()->{
   if(token!=moveToken)return;sliding=false;removePreview();old.setAlpha(1f);
   if(step!=0){selected=selected.plusDays(step);draw();View date=page.findViewWithTag("motion-day-title");MotionFeedback.appear(date,dp(22)*step,0);}
  }).start();
 }

 TextView dayArrow(boolean forward){
  TextView v=t(forward?"›":"‹",27,MINT,true);
  v.setContentDescription(forward?label(R.string.hp_next_day_186):label(R.string.hp_previous_day_187));
  v.setGravity(Gravity.CENTER);v.setMinWidth(dp(48));v.setMinHeight(dp(48));v.setIncludeFontPadding(false);v.setFocusable(true);
  v.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(NAV,EDGE,10),box(Color.WHITE,10)));
  v.setOnClickListener(w->{MotionFeedback.tick(w);turnDay(forward?1:-1,true);});
  iconMotion(v);return v;
 }
 class DayScroll extends ScrollView {
  float startX,startY;boolean canSwipe,horizontal,dayGesture,threshold;int touch;
  boolean insideSwipeArea(float x){
   int left=dp(28),right=dp(28);
   WindowInsets window=getRootWindowInsets();
   if(window!=null&&Build.VERSION.SDK_INT>=29){
    android.graphics.Insets system=Build.VERSION.SDK_INT>=30?window.getInsets(WindowInsets.Type.systemGestures()):window.getSystemGestureInsets();
    left=Math.max(left,system.left);right=Math.max(right,system.right);
   }
   return x>left&&x<getWidth()-right;
  }
  float longSwipeDistance(){return Math.max(dp(112),getWidth()*.48f);}
   DayScroll(){super(Main.this);touch=ViewConfiguration.get(Main.this).getScaledTouchSlop();
    setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);setScrollBarStyle(View.SCROLLBARS_INSIDE_OVERLAY);setScrollbarFadingEnabled(true);
    if(Build.VERSION.SDK_INT>=29)setVerticalScrollbarThumbDrawable(box(EDGE,4));
   }
  @Override public boolean dispatchTouchEvent(MotionEvent e){
   int a=e.getActionMasked();if(sliding||tabSlide!=null)return true;
   if(a==MotionEvent.ACTION_DOWN){
    startX=e.getX();startY=e.getY();horizontal=false;threshold=false;
    dayGesture=!all&&!stockTab; SwipeDraftRow draft=all&&!stockTab?swipeDraftAt(e.getRawX(),e.getRawY()):null;
    if(revealedDraft!=null&&revealedDraft!=draft)revealedDraft.settle(false);
    canSwipe=draft==null&&!hasNestedScreen()&&insideSwipeArea(startX);
   }
   if(e.getPointerCount()>1||a==MotionEvent.ACTION_CANCEL){canSwipe=false;if(horizontal){horizontal=false;if(dayGesture)finishTurn(0,true);return true;}}
   float dx=e.getX()-startX,dy=e.getY()-startY;
   if(canSwipe&&!horizontal&&a==MotionEvent.ACTION_MOVE){
    if(Math.abs(dy)>touch&&Math.abs(dy)>Math.abs(dx))canSwipe=false;
    else if(Math.abs(dx)>Math.max(dp(22),touch)&&Math.abs(dx)>1.65f*Math.abs(dy)){
     MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();horizontal=true;
    }
   }
   if(horizontal){
    if(a==MotionEvent.ACTION_MOVE&&dayGesture){
     boolean crossed=Math.abs(dx)>=dp(60);if(crossed&&!threshold)MotionFeedback.tick(this);threshold=crossed;
     float limit=longSwipeDistance()*.70f;
     moveCards(Math.max(-limit,Math.min(limit,dx)));
    }
    if(a==MotionEvent.ACTION_UP){
     horizontal=false;canSwipe=false;int step=Math.abs(dx)>=dp(60)&&Math.abs(dx)>1.35f*Math.abs(dy)?(dx<0?1:-1):0;
     if(Math.abs(dx)>=longSwipeDistance()){
      int next=(stockTab?2:all?1:0)+(getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?-step:step);
      if(step!=0&&next>=0&&next<=2)post(()->{
       if(isAttachedToWindow()){MotionFeedback.tick(this);openMainTab(next,true);}
      });
      else if(dayGesture)post(()->finishTurn(0,true));
     }else if(dayGesture)post(()->finishTurn(step,true));
    }
    return true;
   }
   return super.dispatchTouchEvent(e);
  }
 }

 TextView privateText(String content,float size,int color,boolean bold){
  if(!hideNames())return t(content,size,color,bold);
  TextView v=new TextView(this){
   private android.text.Layout measured;
   @Override protected void onMeasure(int ws,int hs){
    int w=View.MeasureSpec.getMode(ws)==View.MeasureSpec.UNSPECIFIED?Math.max(1,(int)Math.ceil(android.text.Layout.getDesiredWidth(content,getPaint()))):Math.max(1,View.MeasureSpec.getSize(ws));
    measured=android.text.StaticLayout.Builder.obtain(content,0,content.length(),getPaint(),w)
      .setIncludePad(getIncludeFontPadding()).setBreakStrategy(getBreakStrategy()).setHyphenationFrequency(getHyphenationFrequency()).build();
    int desired=Math.max(1,(int)Math.ceil(android.text.Layout.getDesiredWidth(content,getPaint())));
    setMeasuredDimension(resolveSize(desired,ws),resolveSize(measured.getHeight(),hs));
   }
   private final Paint ink=new Paint();
   @Override protected void onDraw(Canvas c){
    if(measured==null)return;ink.setColor(Color.BLACK);
    for(int i=0;i<measured.getLineCount();i++){float l=measured.getLineLeft(i),r=measured.getLineRight(i);if(r<=l)continue;
     c.drawRect(l,measured.getLineTop(i)+dp(2),r,measured.getLineBottom(i)-dp(2),ink);}
   }
  };
  v.setTextSize(size);v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));
  v.setContentDescription(label(R.string.hp_hidden_188));v.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
  return v;
 }
 View privacyEye(){
  if(lid<0)lid=hideNames()?1f:0f;
  View eye=new View(this){
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   final Path path=new Path();
   @Override public CharSequence getAccessibilityClassName(){return "android.widget.Button";}
   @Override protected void onDraw(Canvas c){
    super.onDraw(c);c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(dp(24)/24f,dp(24)/24f);
    float open=1f-lid;
    p.setColor(MINT);p.setStrokeWidth(1.48f);p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
    // Keep the eye centered as the upper lid becomes the closed arc.
    float corner=-.8f*lid, arch=-6.7f*open+4f*lid;
    path.reset();path.moveTo(-9.2f,corner);path.cubicTo(-6.3f,arch,6.3f,arch,9.2f,corner);
    c.drawPath(path,p);
    if(open>.025f){
     path.reset();path.moveTo(-9.2f,corner);path.cubicTo(-6.3f,6.7f*open,6.3f,6.7f*open,9.2f,corner);
     p.setAlpha(Math.round(255*open));c.drawPath(path,p);
     p.setStrokeWidth(1.22f);c.drawCircle(0,-.2f*lid,2.85f*open,p);
     p.setStyle(Paint.Style.FILL);c.drawCircle(0,-.2f*lid,1.05f*open,p);
    }
    if(lid>.55f){
     float lash=(lid-.55f)/.45f;
     p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.13f);p.setAlpha(Math.round(235*lash));
     c.drawLine(-4.5f,2.15f,-5.7f,2.15f+1.9f*lash,p);
     c.drawLine(0,2.85f,0,2.85f+2.25f*lash,p);
     c.drawLine(4.5f,2.15f,5.7f,2.15f+1.9f*lash,p);
    }
    c.restore();
   }
  };
  eye.setTag("privacy-eye");eye.setFocusable(true);eye.setContentDescription(hideNames()?label(R.string.hp_show_medication_names_189):label(R.string.hp_hide_medication_names_190));
  if(Build.VERSION.SDK_INT>=30)eye.setStateDescription(hideNames()?label(R.string.hp_names_hidden_191):label(R.string.hp_names_visible_192));
  eye.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),framed(SOFT,EDGE,15),box(Color.WHITE,15)));
  eye.setOnClickListener(v->{
   MotionFeedback.tap(v);
   boolean hide=!hideNames();
   int scrollY=page.getParent() instanceof ScrollView?((ScrollView)page.getParent()).getScrollY():0;
   if(eyeAnimation!=null)eyeAnimation.cancel();
   prefs(this).edit().putBoolean("privacy_eye",hide).apply();
   final float target=hide?1f:0f;
   if(!android.animation.ValueAnimator.areAnimatorsEnabled())lid=target;
   draw();
   final View newEye=findViewById(android.R.id.content).findViewWithTag("privacy-eye");
   if(page.getParent() instanceof ScrollView){ScrollView sc=(ScrollView)page.getParent();sc.post(()->sc.scrollTo(0,scrollY));}
   if(newEye!=null&&android.animation.ValueAnimator.areAnimatorsEnabled()){
    eyeAnimation=android.animation.ValueAnimator.ofFloat(lid,target);eyeAnimation.setDuration(220);
    eyeAnimation.setInterpolator(new android.view.animation.PathInterpolator(.22f,.72f,.24f,1f));
    eyeAnimation.addUpdateListener(a->{lid=(Float)a.getAnimatedValue();newEye.invalidate();});eyeAnimation.start();
   }
  });iconMotion(eye);return eye;
 }
 class MainShell extends LinearLayout {
  View tabStrip;final int[] tabLocation=new int[2];
  float downX,downY;boolean tracking,swiping,motionNav;
  MainShell(){super(Main.this);setOrientation(VERTICAL);}
  @Override public boolean dispatchTouchEvent(MotionEvent e){
   int action=e.getActionMasked();
   // During page motion, only the stable bottom navigation remains tappable.
   // A new tab cancels the previous visual transition; stale intake buttons stay blocked.
   if(tabSlide!=null||sliding){
    if(action==MotionEvent.ACTION_DOWN){
     motionNav=false;if(tabStrip!=null){
      tabStrip.getLocationOnScreen(tabLocation);
      motionNav=e.getRawX()>=tabLocation[0]&&e.getRawX()<tabLocation[0]+tabStrip.getWidth()
       &&e.getRawY()>=tabLocation[1]&&e.getRawY()<tabLocation[1]+tabStrip.getHeight();
     }
    }
    if(!motionNav)return true;
    boolean result=super.dispatchTouchEvent(e);
    if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)motionNav=false;
    return result;
   }
   if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL)motionNav=false;
   if(action==MotionEvent.ACTION_DOWN){
    tracking=false;swiping=false;downX=e.getRawX();downY=e.getRawY();
    if(tabStrip!=null){
     tabStrip.getLocationOnScreen(tabLocation);
     tracking=downX>=tabLocation[0]&&downX<tabLocation[0]+tabStrip.getWidth()
       &&downY>=tabLocation[1]&&downY<tabLocation[1]+tabStrip.getHeight();
    }
   }
   if(e.getPointerCount()>1||action==MotionEvent.ACTION_CANCEL){
    tracking=false;if(swiping){swiping=false;return true;}
   }
   float dx=e.getRawX()-downX,dy=e.getRawY()-downY;
   if(tracking&&!swiping&&action==MotionEvent.ACTION_MOVE){
    int slop=ViewConfiguration.get(Main.this).getScaledTouchSlop();
    if(Math.abs(dy)>slop&&Math.abs(dy)>Math.abs(dx))tracking=false;
    else if(Math.abs(dx)>Math.max(dp(22),slop)&&Math.abs(dx)>1.65f*Math.abs(dy)){
     MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);
     super.dispatchTouchEvent(cancel);cancel.recycle();swiping=true;
    }
   }
   if(swiping){
    if(action==MotionEvent.ACTION_UP){
     tracking=false;swiping=false;
     if(Math.abs(dx)>=dp(60)&&Math.abs(dx)>1.35f*Math.abs(dy)){
      int step=dx<0?1:-1;
      int next=(stockTab?2:all?1:0)+(getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?-step:step);
      if(next>=0&&next<=2)post(()->{if(isAttachedToWindow()){
       MotionFeedback.tick(this);openMainTab(next,true);
      }});
     }
    }
    return true;
   }
   return super.dispatchTouchEvent(e);
  }
 }
 android.animation.ValueAnimator tabSlide;
 void animatePageChange(View old,int direction,boolean swipe){
  if(!motion()||old==null||old.getWidth()<1||direction==0||!(page.getParent() instanceof DayScroll))return;
  View incoming=(View)page.getParent();
  if(!(incoming.getParent() instanceof FrameLayout))return;
  int width=old.getWidth();
  if(old.getParent() instanceof ViewGroup)((ViewGroup)old.getParent()).removeView(old);
  FrameLayout container=(FrameLayout)incoming.getParent();
  old.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);old.setFocusable(false);
  container.addView(old,0,new FrameLayout.LayoutParams(-1,-1));
  float offset=direction*width*(swipe?1f:.45f);
  incoming.setTranslationX(offset);incoming.setAlpha(1f);
  android.animation.ValueAnimator animator=android.animation.ValueAnimator.ofFloat(0f,1f);
  tabSlide=animator;
  animator.setDuration(swipe?MotionFeedback.SWIPE_MS:MotionFeedback.PAGE_MS);
  animator.setInterpolator(MotionFeedback.ENTER);
  animator.addUpdateListener(a->{
   float progress=(Float)a.getAnimatedValue();
   old.setTranslationX(-offset*.7f*progress);old.setAlpha(1f-.38f*progress);
   incoming.setTranslationX(offset*(1f-progress));
  });
  animator.addListener(new android.animation.AnimatorListenerAdapter(){
   @Override public void onAnimationEnd(android.animation.Animator a){
    container.removeView(old);incoming.setTranslationX(0f);incoming.setAlpha(1f);
    if(tabSlide==animator)tabSlide=null;
   }
  });
  // Begin on the first laid-out frame instead of spending the animation
  // duration on measuring the newly constructed scroll view.
  incoming.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener(){
   @Override public boolean onPreDraw(){
    if(incoming.getViewTreeObserver().isAlive())incoming.getViewTreeObserver().removeOnPreDrawListener(this);
    if(tabSlide==animator&&incoming.isAttachedToWindow())animator.start();
    else if(tabSlide==animator){tabSlide=null;container.removeView(old);incoming.setTranslationX(0);incoming.setAlpha(1);}
    return true;
   }
  });
 }
 void openMainTab(int tab,boolean swipe){
  int from=stockTab?2:all?1:0;
  if(tab==from){if(tab==2&&hasNestedScreen())closeStockDetail();return;}
  View old=currentPageView();
  int direction=Integer.signum(tab-from)*(old!=null&&old.getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?-1:1);
  if(dayPanel!=null){dayPanel.setTranslationX(0);dayPanel.setAlpha(1);removePreview();}
  stockTab=tab==2;all=tab==1;
  draw();animatePageChange(old,direction,swipe);
 }
 void draw(){
  saveViewport();displayedKey=where();
  if(revealedDraft!=null){revealedDraft.front.animate().cancel();revealedDraft=null;}swipeDraftRows.clear();
  if(tabSlide!=null){android.animation.ValueAnimator previous=tabSlide;tabSlide=null;previous.cancel();}
  syncSystemBack();
  moveToken++;sliding=false;dayStage=null;dayPanel=null;previewPanel=null;previewStep=0;
  MainShell shell=new MainShell();shell.setBackgroundColor(BG);
  shell.setOnApplyWindowInsetsListener((v,insets)->{
   if(Build.VERSION.SDK_INT>=30){
    android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
    v.setPadding(bars.left,bars.top,bars.right,bars.bottom);
   }else v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
     insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
   return insets;
  });
  LinearLayout header=col();header.setPadding(dp(18),dp(9),dp(18),0);add(shell,header,0);
  LinearLayout mast=row();
  TextView brand=t("Happy Pills",29,FG,true);brand.setTypeface(Typeface.create("sans-serif-condensed",Typeface.BOLD));brand.setLetterSpacing(-.02f);
  mast.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
  View eye=privacyEye();if(stockTab)eye.setVisibility(View.GONE);
  mast.addView(eye,new LinearLayout.LayoutParams(dp(48),dp(48)));
  LinearLayout.LayoutParams settingsParams=new LinearLayout.LayoutParams(dp(48),dp(48));settingsParams.setMarginStart(dp(6));
  mast.addView(settingsIcon(),settingsParams);add(header,mast,10);
  FrameLayout content=new FrameLayout(this);releaseHost=content;content.setClipChildren(true);content.setClipToPadding(true);
  shell.addView(content,new LinearLayout.LayoutParams(-1,0,1));
  DayScroll s=new DayScroll();s.setBackgroundColor(BG);s.setFillViewport(true);
  content.addView(s,new FrameLayout.LayoutParams(-1,-1));
  page=col();page.setPadding(dp(18),dp(2),dp(18),dp(24));s.addView(page);
  View separator=new View(this);separator.setBackgroundColor(EDGE);shell.addView(separator,new LinearLayout.LayoutParams(-1,dp(1)));
  LinearLayout nav=row();shell.tabStrip=nav;nav.setPadding(dp(12),dp(6),dp(12),dp(6));nav.setBackgroundColor(NAV);
  share(nav,navItem(0,label(R.string.hp_schedule_194),!all&&!stockTab),0);
  share(nav,navItem(1,label(R.string.hp_all_entries_195),all&&!stockTab),4);
  share(nav,navItem(2,label(R.string.hp_cabinet_196),stockTab),4);
  add(shell,nav,0);setContentView(shell);
  shell.requestApplyInsets();renderReleaseBanner(false);restoreScroll(viewportPositions.getOrDefault(displayedKey,0));
  if(!notifyAllowed(this)||!allowed(this)){LinearLayout p=col();p.setPadding(dp(14),dp(14),dp(14),dp(14));p.setBackground(box(SUR,20));add(p,t(label(R.string.hp_reminders_aren_t_ready_197),17,WARN,true),4);add(p,t(label(R.string.hp_allow_notifications_and_exact_alarms_to_receive_on_198),14,SUB,false),8);
   if(!notifyAllowed(this))add(p,btn(label(R.string.hp_allow_notifications_199),true,()->{if(Build.VERSION.SDK_INT>=33&&!prefs(this).getBoolean("asked",false)){prefs(this).edit().putBoolean("asked",true).apply();requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},7);}else startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));}),8);
   if(!allowed(this))add(p,btn(label(R.string.hp_allow_exact_alarms_200),true,()->startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+getPackageName())))),0);add(page,p,16);}
  if(!delivery(this)){
   add(page,t(label(R.string.hp_reminders_are_off_201),14,WARN,true),8);
  }
  if(stockTab){drawStock();return;}
  if(!all){LinearLayout date=row();date.addView(dayArrow(false));
   LinearLayout dateText=col();dateText.setTag("motion-day-title");TextView dd=t((selected.equals(LocalDate.now())?label(R.string.hp_today_202):selected.equals(LocalDate.now().plusDays(1))?label(R.string.hp_tomorrow_203):selected.equals(LocalDate.now().minusDays(1))?label(R.string.hp_yesterday_204):selected.format(DateTimeFormatter.ofPattern("EEEE",Copy.language(this)))),23,FG,true);
   dd.setGravity(Gravity.CENTER);if(Build.VERSION.SDK_INT>=28)dd.setAccessibilityHeading(true);add(dateText,dd,0);
   TextView calendarDate=t(selected.format(DateTimeFormatter.ofPattern("d MMM yyyy",Copy.language(this))),13,SUB,false);calendarDate.setGravity(Gravity.CENTER);add(dateText,calendarDate,0);
   share(date,dateText,0);date.addView(dayArrow(true));add(page,date,12);}
  if(all){drawEntries();return;}
  JSONArray a=rows(this);ArrayList<JSONObject> view=daily(selected);int drafts=0;
  for(int j=0;j<a.length();j++){JSONObject o=a.optJSONObject(j);if(o!=null&&!o.optBoolean("on")&&!archived(o))drafts++;}
  {dayStage=new FrameLayout(this);dayStage.setClipChildren(true);dayPanel=col();dayPanel.setBackgroundColor(BG);dayStage.addView(dayPanel,new FrameLayout.LayoutParams(-1,-2));add(page,dayStage,0);renderDay(view,s,dayPanel,selected);}
  if(view.isEmpty())add(page,t(label(R.string.hp_nothing_scheduled_for_this_day_185),17,SUB,false),16);
  if(!all&&drafts>0)add(page,btn(label(R.string.hp_review_drafts_206)+drafts,false,()->{all=true;draw();}),12);
  add(page,btn(label(R.string.hp_add_dose_207),true,this::addDoseOptions),12);
  LinearLayout docActions=cabinetCard();add(docActions,t(label(R.string.redesign_plan_tools),17,FG,true),8);
  add(docActions,btn(label(R.string.plan_import_title),false,this::planDocumentOptions),6);
  if(documents(this).length()>0)add(docActions,btn(getString(R.string.plan_docs_count,documents(this).length()),false,this::managePrescriptionDocuments),6);
  if(canClearPlan(a)||documents(this).length()>0||!prefs(this).getString("plan_document","").isEmpty())add(docActions,entryAction(label(R.string.clear_plan),14,this::clearPlanDialog),0);
  add(page,docActions,12);
  add(page,t(label(R.string.hp_illustrations_are_for_reference_only_check_the_medi_214),13,SUB,false),0);
 }

 void drawEntries(){
  LinearLayout header=adaptiveActions();
  TextView title=t(label(R.string.hp_all_entries_195),22,FG,true);if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);
  TextView create=btn(label(R.string.hp_add_dose_207),true,this::addDoseOptions);
  if(header.getOrientation()==LinearLayout.VERTICAL){putAction(header,title,0);putAction(header,create,8);}
  else{share(header,title,0);create.setMaxWidth(dp(160));LinearLayout.LayoutParams action=new LinearLayout.LayoutParams(-2,-2);action.setMarginStart(dp(8));header.addView(create,action);}
  add(page,header,12);

  ArrayList<JSONObject> scheduled=new ArrayList<>(),drafts=new ArrayList<>();
  JSONArray data=rows(this);
  for(int i=0;i<data.length();i++){JSONObject item=data.optJSONObject(i);if(item!=null&&!archived(item))(item.optBoolean("on")?scheduled:drafts).add(item);}
  scheduled.sort(Comparator.comparing(o->o.optString("time")));
  LinearLayout group=null;int lastPeriod=-1;String lastTime=null;
  for(JSONObject item:scheduled){
   String time=item.optString("time");int section=periodOf(time);
   if(lastPeriod!=section){group=entrySection(label(PERIOD_LABELS[section]),periodFills[section]);lastPeriod=section;lastTime=null;}
   if(lastTime!=null)entryRule(group);
   if(!time.equals(lastTime)){
    TextView stamp=t(time,13,SUB,true);stamp.setPadding(dp(9),dp(5),dp(9),0);if(Build.VERSION.SDK_INT>=28)stamp.setAccessibilityHeading(true);
    add(group,stamp,0);lastTime=time;
   }
   entryItem(group,item);
  }
  if(!drafts.isEmpty()){
   LinearLayout panel=entrySection(label(R.string.entries_drafts),SUR);
   TextView help=t(label(R.string.entries_draft_hint),13,SUB,false);help.setPadding(dp(9),0,dp(9),dp(6));add(panel,help,0);
   LinkedHashMap<String,ArrayList<JSONObject>> courses=new LinkedHashMap<>();
   for(JSONObject item:drafts){
    String key=item.optBoolean("prescription_import")?PrescriptionFields.sourceKey(item.optString("note")):"";
    String groupKey=key.isEmpty()?"row:"+item.optInt("id"):"prescription:"+documentIds(item).toString()+"\n"+key+"\n"+PrescriptionFields.normalized(item.optString("name"));
    courses.computeIfAbsent(groupKey,k->new ArrayList<>()).add(item);
   }
   boolean first=true;for(ArrayList<JSONObject> course:courses.values()){
    if(!first)entryRule(panel);first=false;
    if(course.get(0).optBoolean("prescription_import"))prescriptionDraftGroup(panel,course);
    else entryItem(panel,course.get(0));
   }
  }
  if(scheduled.isEmpty()&&drafts.isEmpty()){
   LinearLayout empty=cabinetCard();add(empty,t(label(R.string.entries_empty),16,FG,true),0);add(page,empty,14);
  }
  add(page,t(label(R.string.hp_illustrations_are_for_reference_only_check_the_medi_214),13,SUB,false),0);
 }

 LinearLayout entrySection(String name,int color){
  LinearLayout panel=col();panel.setPadding(dp(7),dp(10),dp(7),dp(5));panel.setBackground(framed(color,EDGE,20));
  TextView title=t(name,17,FG,true);if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);title.setPadding(dp(9),0,dp(9),0);add(panel,title,4);
  add(page,panel,12);return panel;
 }
 void entryRule(LinearLayout panel){
  View rule=new View(this);rule.setBackgroundColor(EDGE);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(1));lp.setMargins(dp(9),dp(2),dp(9),dp(2));panel.addView(rule,lp);
 }
 void entryFeedback(View v,Runnable action){
  v.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),null,box(Color.WHITE,12)));v.setFocusable(true);
  v.setOnClickListener(tap->{MotionFeedback.tap(tap);action.run();});rowMotion(v);
 }
 TextView entryAction(String text,int size,Runnable action){
  TextView v=t(text,size,MINT,true);v.setMinHeight(dp(48));v.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
  v.setPaddingRelative(dp(9),dp(3),dp(9),dp(3));entryFeedback(v,action);return v;
 }
 View entryChevron(){
  View arrow=new View(this){
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas c){
    p.setColor(MINT);p.setStrokeWidth(dp(1.6f));p.setStrokeCap(Paint.Cap.ROUND);
    float x=getWidth()/2f,y=getHeight()/2f,k=getLayoutDirection()==View.LAYOUT_DIRECTION_RTL?-1:1;
    c.drawLine(x-k*dp(2),y-dp(5),x+k*dp(3),y,p);c.drawLine(x+k*dp(3),y,x-k*dp(2),y+dp(5),p);
   }
  };
  arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return arrow;
 }
 final ArrayList<SwipeDraftRow> swipeDraftRows=new ArrayList<>();
 SwipeDraftRow revealedDraft;
 SwipeDraftRow swipeDraftAt(float x,float y){
  Rect r=new Rect();
  for(SwipeDraftRow row:swipeDraftRows)if(row.isShown()&&row.getGlobalVisibleRect(r)&&r.contains((int)x,(int)y))return row;
  return null;
 }
 View swipeDraft(JSONObject entry,View content){
  if(protectedAnyDraft(entry,prefs(this).getAll()))return content;
  SwipeDraftRow row=new SwipeDraftRow(()->deletePrescriptionDraft(entry.optInt("id")),content);swipeDraftRows.add(row);return row;
 }
 class SwipeDraftRow extends FrameLayout{
  final FrameLayout front;final TextView action;final int actionWidth,slop;final Runnable deleteAction;
  float downX,downY,startingOffset;boolean opened,dragging,rejected,closingTap;
  SwipeDraftRow(Runnable delete,View content){
   super(Main.this);deleteAction=delete;actionWidth=dp(96);slop=ViewConfiguration.get(Main.this).getScaledTouchSlop();
   setClipChildren(true);setClipToPadding(true);
   action=t(label(R.string.plan_swipe_delete),14,Color.WHITE,true);action.setGravity(Gravity.CENTER);action.setMinHeight(dp(43));
   action.setBackground(new RippleDrawable(ColorStateList.valueOf(0x55ffffff),box(night()?0xffb93c4d:0xffbd3348,10),box(Color.WHITE,10)));
   action.setVisibility(View.INVISIBLE);action.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   FrameLayout.LayoutParams right=new FrameLayout.LayoutParams(actionWidth,-1,Gravity.RIGHT);addView(action,right);
   action.setOnClickListener(v->{if(!opened)return;MotionFeedback.tap(v);settle(false);deleteAction.run();});touchMotion(action);
   front=new FrameLayout(Main.this);front.setBackground(box(SUR,10));front.addView(content,new FrameLayout.LayoutParams(-1,-2));addView(front,new FrameLayout.LayoutParams(-1,-2));
  }
  void settle(boolean show){
   front.animate().cancel();opened=show;dragging=false;closingTap=false;
   if(show){
    if(revealedDraft!=null&&revealedDraft!=this)revealedDraft.settle(false);
    revealedDraft=this;action.setVisibility(View.VISIBLE);action.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
   }else{if(revealedDraft==this)revealedDraft=null;action.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);}
   if(motion()){
    front.animate().translationX(show?-actionWidth:0).setDuration(215).setInterpolator(MotionFeedback.ENTER)
     .withEndAction(()->{if(!opened&&!dragging)action.setVisibility(View.INVISIBLE);}).start();
   }else{front.setTranslationX(show?-actionWidth:0);if(!show)action.setVisibility(View.INVISIBLE);}
  }
  @Override public boolean onInterceptTouchEvent(MotionEvent e){
   switch(e.getActionMasked()){
    case MotionEvent.ACTION_DOWN:
     downX=e.getX();downY=e.getY();startingOffset=front.getTranslationX();dragging=false;rejected=false;
     closingTap=opened&&downX<getWidth()-actionWidth;
     return closingTap;
    case MotionEvent.ACTION_MOVE:
     if(dragging)return true;
     if(rejected||e.getPointerCount()>1)return false;
     float dx=e.getX()-downX,dy=e.getY()-downY;
     if(Math.abs(dy)>slop&&Math.abs(dy)>Math.abs(dx)){rejected=true;return false;}
     if(Math.abs(dx)>Math.max(slop,dp(9))&&Math.abs(dx)>1.4f*Math.abs(dy)&&(dx<0||opened)){
      dragging=true;front.animate().cancel();action.setVisibility(View.VISIBLE);getParent().requestDisallowInterceptTouchEvent(true);MotionFeedback.tick(this);return true;
     }
     return false;
    case MotionEvent.ACTION_CANCEL:case MotionEvent.ACTION_UP:rejected=false;return false;
   }
   return false;
  }
  @Override public boolean onTouchEvent(MotionEvent e){
   int a=e.getActionMasked();float dx=e.getX()-downX,dy=e.getY()-downY;
   if(a==MotionEvent.ACTION_DOWN)return closingTap||super.onTouchEvent(e);
   if(a==MotionEvent.ACTION_MOVE){
    if(!dragging&&closingTap&&Math.abs(dx)>Math.max(slop,dp(9))&&Math.abs(dx)>1.4f*Math.abs(dy)){dragging=true;front.animate().cancel();action.setVisibility(View.VISIBLE);getParent().requestDisallowInterceptTouchEvent(true);}
    if(dragging){float offset=Math.max(-actionWidth,Math.min(0,startingOffset+dx));front.setTranslationX(offset);return true;}
    return closingTap;
   }
   if(a==MotionEvent.ACTION_UP&&(dragging||closingTap)){
    boolean show=dragging&&front.getTranslationX()<-actionWidth*.36f;
    if(opened&&dx>dp(28))show=false;
    settle(show);getParent().requestDisallowInterceptTouchEvent(false);return true;
   }
   if(a==MotionEvent.ACTION_CANCEL&&(dragging||closingTap)){settle(opened);getParent().requestDisallowInterceptTouchEvent(false);return true;}
   return super.onTouchEvent(e);
  }
 }
 void prescriptionDraftGroup(LinearLayout panel,ArrayList<JSONObject> entries){
  entries.sort(Comparator.comparingInt(o->prescriptionSlots(o)[0]));JSONObject sample=entries.get(0);
  LinearLayout group=col();group.setGravity(Gravity.CENTER_VERTICAL);group.setPadding(dp(9),dp(8),dp(3),dp(8));
  LinearLayout heading=row();heading.setGravity(Gravity.CENTER_VERTICAL);
  heading.addView(medicationIcon(sample),new LinearLayout.LayoutParams(dp(36),dp(36)));
  LinearLayout info=col();share(heading,info,10);
  add(info,privateText(PrescriptionFields.displayName(sample.optString("name")),17,FG,true),2);
  String dose=sample.optString("dose");boolean uniform=true;for(JSONObject entry:entries)if(!dose.equals(entry.optString("dose")))uniform=false;
  int duration=PrescriptionFields.durationDays(sample.optString("note"));String hint=PrescriptionFields.mealHint(sample.optString("note"));
  ArrayList<String> meta=new ArrayList<>();if(uniform&&!dose.isEmpty())meta.add(dose);if(duration>0)meta.add(getString(R.string.plan_duration_days,duration));if(!hint.isEmpty())meta.add(hint);
  if(!meta.isEmpty())add(info,privateText(String.join(" · ",meta),13,SUB,false),0);
  String docLabel=documentLabels(sample);if(!docLabel.isEmpty())add(info,privateText(docLabel,12,SUB,false),1);
  HashSet<String> encountered=new HashSet<>();boolean conflict=false;int prescribed=0;ArrayList<String> times=new ArrayList<>();int missing=0;
  for(JSONObject entry:entries){
   int[] slot=prescriptionSlots(entry);prescribed=Math.max(prescribed,slot[1]);String identity=PrescriptionFields.importKey(entry.optString("note"),slot[0],slot[1]);if(!identity.isEmpty()&&!encountered.add(identity))conflict=true;
   String time=entry.optString("time");if(time.isEmpty())missing++;else times.add(time);
  }
  int expected=Math.max(entries.size(),prescribed);
  String schedule=getString(R.string.plan_group_daily,expected);
  if(entries.size()<expected)schedule+=" · "+getString(R.string.plan_group_partial,entries.size(),expected);
  else if(conflict)schedule+=" · "+label(R.string.plan_group_check_copies);
  if(!times.isEmpty())schedule+=" · "+String.join(", ",times);
  if(missing>0)schedule+=" · "+label(R.string.plan_group_set_times);
  add(info,t(schedule,13,missing>0||conflict?WARN:MINT,true),3);
  heading.addView(entryChevron(),new LinearLayout.LayoutParams(dp(26),dp(36)));
  add(group,heading,0);
  // The card is clickable once regardless of how many daily reminders it will generate.
  group.setContentDescription((hideNames()?label(R.string.hp_hidden_188):PrescriptionFields.displayName(sample.optString("name")))+", "+schedule);
  entryFeedback(group,()->editPrescriptionCourse(entries));
  boolean removable=true;for(JSONObject row:entries)if(protectedAnyDraft(row,prefs(this).getAll()))removable=false;
  if(removable){SwipeDraftRow swipe=new SwipeDraftRow(()->deletePrescriptionGroup(entries),group);swipeDraftRows.add(swipe);add(panel,swipe,0);}
  else add(panel,group,0);
 }
 void pickClockField(EditText time){
  LocalTime current=LocalTime.now();try{current=LocalTime.parse(time.getText().toString().trim());}catch(RuntimeException ignored){}
  TimePickerDialog picker=new TimePickerDialog(this,(view,h,m)->time.setText(String.format(Locale.ROOT,"%02d:%02d",h,m)),current.getHour(),current.getMinute(),true);
  skinDialog(picker);showStep(dialogFor(time),picker);
 }
 void suggestMorningEvening(String source,ArrayList<EditText> timeFields){
  if(timeFields.size()!=2)return;
  String relation=PrescriptionFields.mealRelation(source);Integer offset=PrescriptionFields.mealOffset(source);
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),dp(8));
  String hint=PrescriptionFields.mealHint(source);
  if(!hint.isEmpty())add(fields,t(label(R.string.plan_meal_instruction)+": "+hint,14,MINT,true),8);
  add(fields,t(label(offset!=null?R.string.plan_meal_exact_hint:R.string.plan_meal_choose_hint),13,SUB,false),8);
  boolean before=offset!=null&&offset<0,after=offset!=null&&offset>0;
  int morningLabel=before?R.string.plan_breakfast_start:after?R.string.plan_breakfast_end:relation.equals("before")?R.string.plan_before_breakfast:relation.equals("after")?R.string.plan_after_breakfast:relation.equals("during")?R.string.plan_during_breakfast:R.string.plan_morning_time;
  int eveningLabel=before?R.string.plan_dinner_start:after?R.string.plan_dinner_end:relation.equals("before")?R.string.plan_before_dinner:relation.equals("after")?R.string.plan_after_dinner:relation.equals("during")?R.string.plan_during_dinner:R.string.plan_evening_time;
  String breakfast=before?prefs(this).getString("meal_breakfast_start","08:00"):after?prefs(this).getString("meal_breakfast_end",""):relation.isEmpty()?"08:00":"";
  String dinner=before?prefs(this).getString("meal_dinner_start","20:00"):after?prefs(this).getString("meal_dinner_end",""):relation.isEmpty()?"20:00":"";
  EditText first=timeField(fields,label(morningLabel),breakfast);add(fields,btn(label(R.string.plan_pick_time),false,()->pickClockField(first)),6);
  EditText second=timeField(fields,label(eveningLabel),dinner);add(fields,btn(label(R.string.plan_pick_time),false,()->pickClockField(second)),6);
  AlertDialog d=pillDialog().setTitle(label(R.string.plan_morning_evening)).setView(fields).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.plan_use_times),null).create();showStep(dialogFor(timeFields.get(0)),d);
  d.getButton(-1).setOnClickListener(v->{
   String a=first.getText().toString().trim(),b=second.getText().toString().trim();
   String x=PrescriptionFields.applyMealOffset(a,offset),y=PrescriptionFields.applyMealOffset(b,offset);
   if(x.isEmpty()){first.setError(label(R.string.hp_enter_a_time_e_g_07_00_267));return;}if(y.isEmpty()){second.setError(label(R.string.hp_enter_a_time_e_g_07_00_267));return;}
   if(!LocalTime.parse(x).isBefore(LocalTime.parse(y))){second.setError(label(R.string.plan_group_distinct_times));return;}
   if(before||after)prefs(this).edit().putString(before?"meal_breakfast_start":"meal_breakfast_end",a).putString(before?"meal_dinner_start":"meal_dinner_end",b).apply();
   timeFields.get(0).setText(x);timeFields.get(1).setText(y);d.dismiss();
  });
 }
 void chooseIndividualPrescriptionIntake(ArrayList<JSONObject> entries){
  String[] options=new String[entries.size()];for(int j=0;j<entries.size();j++){
   JSONObject row=entries.get(j);int[] at=prescriptionSlots(row);String time=row.optString("time");
   options[j]=(at[1]>1?getString(R.string.plan_import_slot,at[0],at[1])+" · ":"")+(time.isEmpty()?label(R.string.plan_time_missing):time)+" · "+row.optString("dose");
  }
  pillDialog().setTitle(label(R.string.plan_group_individual)).setItems(options,(dialog,i)->{JSONObject current=find(this,entries.get(i).optInt("id"));if(current!=null)edit(current);}).setNegativeButton(label(R.string.hp_cancel_13),null).show();
 }
 void editPrescriptionCourse(ArrayList<JSONObject> previous){
  ArrayList<JSONObject> entries=new ArrayList<>();for(JSONObject item:previous){JSONObject live=find(this,item.optInt("id"));if(live==null||protectedAnyDraft(live,prefs(this).getAll())){Toast.makeText(this,label(R.string.plan_doc_changed_retry),Toast.LENGTH_LONG).show();return;}entries.add(live);}
  if(entries.size()==1){edit(entries.get(0));return;}
  entries.sort(Comparator.comparingInt(o->prescriptionSlots(o)[0]));JSONObject first=entries.get(0);
  HashSet<Integer> slotIds=new HashSet<>();int intended=prescriptionSlots(first)[1];boolean uniform=true;
  for(JSONObject row:entries){
   int[] pos=prescriptionSlots(row);if(pos[0]<1||!slotIds.add(pos[0])||pos[1]!=intended||!row.optString("name").equalsIgnoreCase(first.optString("name"))||
    !row.optString("start").equals(first.optString("start"))||!row.optString("end").equals(first.optString("end"))||
    !row.optString("dose").equals(first.optString("dose"))||!documentIds(row).equals(documentIds(first)))uniform=false;
  }
  if(!uniform||entries.size()!=intended){chooseIndividualPrescriptionIntake(entries);return;}
  LinearLayout outer=col();outer.setPadding(dp(18),0,dp(18),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(outer);
  add(outer,t(label(R.string.plan_group_review),14,SUB,false),10);
  String doc=documentLabels(first);if(!doc.isEmpty())add(outer,t(doc,12,SUB,false),8);
  EditText name=field(outer,label(R.string.hp_name_31),first.optString("name"));lockLinkedMedicineName(outer,name,first.optString("name"));
  EditText dose=field(outer,label(R.string.hp_quantity_dose_e_g_1_tablet_10_mg_256),first.optString("dose"));
  ArrayList<EditText> timeFields=new ArrayList<>();
  for(int j=0;j<entries.size();j++){
   final int index=j;EditText time=timeField(outer,getString(R.string.plan_group_time,j+1),entries.get(j).optString("time"));timeFields.add(time);
   add(outer,btn(getString(R.string.plan_group_pick_time,j+1),false,()->pickClockField(time)),8);
  }
  if(entries.size()==2&&PrescriptionFields.parse(first.optString("note")).times.isEmpty())add(outer,btn(label(R.string.plan_morning_evening),false,()->suggestMorningEvening(first.optString("note"),timeFields)),10);
  String[] suggested=reviewDates(first);
  EditText start=dateField(outer,label(R.string.plan_date_from),suggested[0]);
  EditText end=dateField(outer,label(R.string.plan_date_through),suggested[1]);
  if(!suggested[0].equals(first.optString("start"))||!suggested[1].equals(first.optString("end"))||first.optBoolean("prescription_date_suggested"))add(outer,t(label(R.string.plan_date_review_suggestion),13,SUB,false),4);
  int duration=PrescriptionFields.durationDays(first.optString("note"));if(duration>0)add(outer,t(getString(R.string.plan_duration_days,duration),13,SUB,false),4);
  add(outer,btn(label(R.string.plan_pick_start),false,()->pickReviewDate(start,date->start.setText(date.toString()))),5);
  add(outer,btn(label(R.string.plan_pick_end),false,()->pickReviewDate(end,date->end.setText(date.toString()))),5);
  CheckBox noEnd=new CheckBox(this);noEnd.setText(label(R.string.hp_no_end_date_252));noEnd.setTextColor(FG);noEnd.setChecked(false);
  noEnd.setOnCheckedChangeListener((v,checked)->{if(checked)end.setText("");end.setEnabled(!checked);});add(outer,noEnd,6);
  watchCourseDates(start,end,noEnd,duration);
  end.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){if(s.length()>0&&noEnd.isChecked())noEnd.setChecked(false);}public void afterTextChanged(android.text.Editable e){}});
  TextView source=t(label(R.string.plan_group_source),13,MINT,true);add(outer,source,3);
  String raw=first.optString("note").replaceAll("(?im)^\\s*(?:При[её]м|Intake)\\s+\\d+\\s+(?:из|of)\\s+\\d+\\s*$","").trim();add(outer,t(raw,13,SUB,false),10);
  Switch on=new Switch(this);on.setText(label(R.string.hp_enable_confirmed_reminder_261));on.setChecked(false);add(outer,on,8);
  final String snapshot=rows(this).toString();
  AlertDialog d=formDialog().setTitle(PrescriptionFields.displayName(first.optString("name"))).setView(scroll).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_save_264),null)
   .setNeutralButton(label(R.string.plan_group_individual),(dlg,i)->chooseIndividualPrescriptionIntake(entries)).create();d.show();
  d.getButton(-1).setOnClickListener(v->{
   String n=name.getText().toString().trim(),amount=dose.getText().toString().trim(),st=start.getText().toString().trim(),en=end.getText().toString().trim();
   if(n.isEmpty()){name.setError(label(R.string.hp_enter_a_name_265));return;}
   if(on.isChecked()&&amount.isEmpty()){dose.setError(label(R.string.hp_check_and_enter_the_quantity_or_dose_266));return;}
   if(on.isChecked()&&duration>0&&st.isEmpty()){start.setError(label(R.string.plan_group_start_required));return;}
   if(on.isChecked()&&en.isEmpty()&&!noEnd.isChecked()){end.setError(label(R.string.plan_import_end_confirm));return;}
   try{if(!st.isEmpty())st=DateTimeEntry.parseDate(st,russianDates()).toString();if(!en.isEmpty())en=DateTimeEntry.parseDate(en,russianDates()).toString();if(!st.isEmpty()&&!en.isEmpty()&&LocalDate.parse(st).isAfter(LocalDate.parse(en)))throw new IllegalArgumentException();}catch(RuntimeException invalid){end.setError(label(R.string.plan_date_error));return;}
   ArrayList<String> values=new ArrayList<>();HashSet<String> distinct=new HashSet<>();
   for(EditText field:timeFields){String value=field.getText().toString().trim();try{if(on.isChecked()||!value.isEmpty())value=DateTimeEntry.parseTime(value).format(CLOCK);}catch(RuntimeException invalid){field.setError(label(R.string.hp_enter_a_time_e_g_07_00_267));return;}if(!value.isEmpty()&&!distinct.add(value)){field.setError(label(R.string.plan_group_distinct_times));return;}values.add(value);}
   if(!snapshot.equals(rows(this).toString())){Toast.makeText(this,label(R.string.plan_doc_changed_retry),Toast.LENGTH_LONG).show();return;}
   JSONArray current=rows(this);HashMap<Integer,Integer> indices=new HashMap<>();for(int j=0;j<entries.size();j++)indices.put(entries.get(j).optInt("id"),j);
   ArrayList<JSONObject> changed=new ArrayList<>();
   try{
    for(int j=0;j<current.length();j++){
     JSONObject row=current.optJSONObject(j);if(row==null)continue;Integer index=indices.get(row.optInt("id"));if(index==null)continue;
     if(protectedAnyDraft(row,prefs(this).getAll()))throw new IOException();
     row.put("name",n).put("dose",amount).put("time",values.get(index)).put("start",st).put("end",en).put("on",on.isChecked());row.remove("prescription_date_suggested");changed.add(row);
    }
    if(changed.size()!=entries.size()||!prefs(this).edit().putString("rows",current.toString()).commit())throw new IOException();
   }catch(IOException|JSONException invalid){Toast.makeText(this,label(R.string.plan_import_failed),Toast.LENGTH_LONG).show();return;}
   for(JSONObject row:changed)schedule(this,row);int y=scrollY();syncStock(this);syncLive(this);d.dismiss();draw();restoreScroll(y);
  });
 }
 void deletePrescriptionGroup(ArrayList<JSONObject> entries){
  if(entries.size()==1){deletePrescriptionDraft(entries.get(0).optInt("id"));return;}
  JSONObject first=entries.get(0);HashSet<Integer> ids=new HashSet<>();for(JSONObject row:entries){if(protectedAnyDraft(row,prefs(this).getAll()))return;ids.add(row.optInt("id"));}
  String title=hideNames()?label(R.string.hp_hidden_188):PrescriptionFields.displayName(first.optString("name"));String snapshot=rows(this).toString();
  int shared=0;for(JSONObject row:entries)shared=Math.max(shared,documentIds(row).size());
  pillDialog().setTitle(label(R.string.plan_delete_draft)).setMessage(title+"\n\n"+getString(R.string.plan_group_delete_confirm,ids.size())+(shared>1?"\n\n"+getString(R.string.plan_delete_shared_draft,shared):""))
   .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.plan_delete_draft),(d,w)->{
    if(!snapshot.equals(rows(this).toString())){Toast.makeText(this,label(R.string.plan_doc_changed_retry),Toast.LENGTH_LONG).show();return;}
    SharedPreferences p=prefs(this);JSONArray current=rows(this),remaining=new JSONArray();ArrayList<Integer> removed=new ArrayList<>();
    for(int j=0;j<current.length();j++){JSONObject row=current.optJSONObject(j);if(row==null)continue;
     if(!ids.contains(row.optInt("id"))){remaining.put(row);continue;}if(protectedAnyDraft(row,p.getAll()))return;removed.add(row.optInt("id"));
    }
    if(removed.size()!=ids.size()||!p.edit().putString("rows",remaining.toString()).commit()){Toast.makeText(this,label(R.string.plan_import_failed),Toast.LENGTH_LONG).show();return;}
    for(int id:removed){((AlarmManager)getSystemService(ALARM_SERVICE)).cancel(alarm(this,id,ALARM,0));((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(id);}
    int y=scrollY();syncStock(this);syncLive(this);draw();restoreScroll(y);
   }).show();
 }
 void entryItem(LinearLayout group,JSONObject item){
  LinearLayout button=row();button.setGravity(Gravity.TOP);button.setPaddingRelative(dp(9),dp(6),dp(3),dp(6));button.setMinimumHeight(dp(48));
  button.addView(medicationIcon(item),new LinearLayout.LayoutParams(dp(36),dp(36)));
  LinearLayout details=col();share(button,details,10);
  boolean imported=item.optBoolean("prescription_import"),draft=!item.optBoolean("on");
  String name=imported?PrescriptionFields.displayName(item.optString("name")):item.optString("name"),dose=item.optString("dose"),note=item.optString("note");
  add(details,privateText(name,17,FG,true),1);
  if(!dose.isEmpty())add(details,t(dose,14,SUB,false),0);
  String shortInfo="";
  if(imported){
   String docLabel=documentLabels(item);if(!docLabel.isEmpty())add(details,privateText(docLabel,12,SUB,false),1);
   if(draft){
    int[] slot=prescriptionSlots(item);
    String time=item.optString("time");shortInfo=time.isEmpty()?label(R.string.plan_time_missing):time;
    if(slot[1]>1)shortInfo+=" · "+getString(R.string.plan_import_slot,slot[0],slot[1]);
    add(details,t(shortInfo,13,time.isEmpty()?WARN:MINT,false),2);
   }
   String hint=PrescriptionFields.mealHint(note);int duration=PrescriptionFields.durationDays(note);
   String detail=(duration>0?getString(R.string.plan_duration_days,duration):"")+(duration>0&&!hint.isEmpty()?" · ":"")+hint;
   if(!detail.isEmpty())add(details,privateText(detail,12,SUB,false),1);
  }else if(!note.isEmpty())add(details,privateText(note,13,SUB,false),0);
  button.addView(entryChevron(),new LinearLayout.LayoutParams(dp(26),dp(36)));
  String spoken=hideNames()?label(R.string.hp_hidden_188):name;
  if(!dose.isEmpty())spoken+=", "+dose;if(!shortInfo.isEmpty())spoken+=", "+shortInfo;
  if(!imported&&!note.isEmpty()&&!hideNames())spoken+=", "+note;
  button.setContentDescription(spoken+", "+label(R.string.hp_edit_67));
  details.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
  entryFeedback(button,()->edit(item));add(group,draft?swipeDraft(item,button):button,0);
  String end=item.optString("end");
  if(courseSlot(item)&&!end.isEmpty()){
   String caption=label(R.string.hp_course_end_233);
   try{caption+=" · "+LocalDate.parse(end).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));}catch(RuntimeException ignored){}
   TextView course=entryAction(caption,13,()->courseOptions(item));course.setPaddingRelative(dp(55),0,dp(9),0);
   course.setContentDescription(caption+label(R.string.hp_edit_the_date_manually_234));add(group,course,0);
  }
 }

 void testEntryNotification(){
   if(!notifyAllowed(this)){Toast.makeText(this,label(R.string.hp_allow_notifications_first_211),Toast.LENGTH_LONG).show();return;}
   if(!allowed(this)){post(this,99999,label(R.string.hp_notification_test_183),label(R.string.hp_this_isn_t_a_dose_reminder_exact_alarms_aren_t_enab_212));return;}
   long stamp=System.currentTimeMillis()+8000;
   ((AlarmManager)getSystemService(ALARM_SERVICE)).setAlarmClock(new AlarmManager.AlarmClockInfo(stamp,opening(this)),alarm(this,99999,TEST,stamp));Toast.makeText(this,label(R.string.hp_test_notification_in_8_seconds_213),Toast.LENGTH_SHORT).show();
 }

 static final int[] PERIOD_LABELS={R.string.hp_morning_215,R.string.hp_lunch_216,R.string.hp_dinner_217,R.string.hp_bedtime_218};
 static final int[] PERIOD_TIMES={R.string.hp_before_12_00_219,0,0,R.string.hp_from_22_00_220};

 static int periodOf(String time){
  try{int h=LocalTime.parse(time).getHour();return h<12?0:h<17?1:h<22?2:3;}
  catch(Exception ignored){return 0;}
 }
 GradientDrawable framed(int color,int edge,int radius){GradientDrawable b=box(color,radius);b.setStroke(dp(1),edge);return b;}
 TextView tab(String title,boolean selected,Runnable click){
  TextView v=t(title,13,selected?MINT:SUB,selected);v.setGravity(Gravity.CENTER);
  v.setMinHeight(dp(48));v.setPadding(dp(4),dp(6),dp(4),dp(6));v.setSelected(selected);v.setFocusable(true);
  GradientDrawable fill=selected?framed(HIGHLIGHT,EDGE,11):box(Color.TRANSPARENT,11);
  v.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),fill,box(Color.WHITE,11)));
  v.setOnClickListener(vv->{MotionFeedback.tap(vv);click.run();});touchMotion(v);return v;
 }
 View navItem(int kind,String title,boolean selected){
  LinearLayout chip=col();chip.setGravity(Gravity.CENTER);chip.setMinimumHeight(dp(64));chip.setPadding(dp(4),dp(5),dp(4),dp(5));
  chip.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),selected?framed(HIGHLIGHT,EDGE,12):box(Color.TRANSPARENT,12),box(Color.WHITE,12)));
  chip.setSelected(selected);chip.setFocusable(true);chip.setContentDescription(title);
  View icon=new View(this){
   final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas c){
    c.save();c.translate(getWidth()/2f,getHeight()/2f);c.scale(dp(24)/24f,dp(24)/24f);
    ink.setColor(selected?MINT:SUB);ink.setStyle(Paint.Style.STROKE);ink.setStrokeWidth(1.7f);ink.setStrokeCap(Paint.Cap.ROUND);ink.setStrokeJoin(Paint.Join.ROUND);
    if(kind==0){c.drawRoundRect(-9,-7,9,9,2,2,ink);c.drawLine(-5,-10,-5,-4,ink);c.drawLine(5,-10,5,-4,ink);c.drawLine(-9,-2,9,-2,ink);c.drawLine(-4,3,-1,6,ink);c.drawLine(-1,6,5,0,ink);}
    else if(kind==1){for(int y=-7;y<=7;y+=7){c.drawCircle(-7,y,1,ink);c.drawLine(-2,y,9,y,ink);}}
    else{c.drawRoundRect(-9,-8,9,8,2,2,ink);c.drawLine(0,-4,0,4,ink);c.drawLine(-4,0,4,0,ink);}
    c.restore();
   }
  };
  icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  chip.addView(icon,new LinearLayout.LayoutParams(dp(28),dp(28)));
  TextView caption=t(title,13,selected?MINT:SUB,selected);caption.setGravity(Gravity.CENTER);
  float usable=dp((getResources().getConfiguration().screenWidthDp-32)/3f-8);
  if(kind==0&&caption.getPaint().measureText(title)>usable)caption.setText(label(R.string.redesign_schedule_short));
  if(kind==1&&caption.getPaint().measureText(title)>usable)caption.setText(label(R.string.redesign_entries_short));
  caption.setMinLines(getResources().getConfiguration().fontScale>=1.25f?2:1);caption.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_BALANCED);caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  add(chip,caption,0);
  chip.setOnClickListener(v->{MotionFeedback.tick(v);openMainTab(kind,false);});MotionFeedback.bind(chip,MotionFeedback.NAV);
  return chip;
 }
  void renderDay(ArrayList<JSONObject> schedule,ScrollView sc,LinearLayout host,LocalDate date){
  ArrayList<JSONObject> completed=new ArrayList<>(), pending=new ArrayList<>();
  for(JSONObject o:schedule){
   if(prefs(this).getBoolean(mark(o.optInt("id"),date),false))completed.add(o);
   else pending.add(o);
  }
  schedule=pending;
  // Counts refer only to saved intake marks for this date, not clinical advice or dose calculation.
  int total=completed.size()+pending.size();
  if(total>0){
   LinearLayout summary=cabinetCard();summary.setPadding(dp(14),dp(10),dp(14),dp(11));summary.setBackground(framed(SUR,EDGE,18));
   String counts=getString(R.string.redesign_marked_count,completed.size(),total);
   TextView tally=t(counts,18,MINT,true);tally.setContentDescription(label(R.string.redesign_day_progress)+": "+counts);
   if(Build.VERSION.SDK_INT>=28)tally.setAccessibilityHeading(true);add(summary,tally,6);
   final float target=completed.size()/(float)total;
   final boolean real=host==dayPanel;
   final float initial=real?shownProgress.getOrDefault(date,0f):target;
   if(real){shownProgress.put(date,target);if(shownProgress.size()>32)shownProgress.remove(shownProgress.keySet().iterator().next());}
   View progress=new View(this){
    final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);float fraction=target;android.animation.ValueAnimator fillAnimator;
    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();if(real&&motion()&&Math.abs(initial-target)>.001f){
     fraction=initial;fillAnimator=android.animation.ValueAnimator.ofFloat(initial,target);fillAnimator.setDuration(300);
     fillAnimator.setInterpolator(MotionFeedback.ENTER);fillAnimator.addUpdateListener(a->{fraction=(Float)a.getAnimatedValue();invalidate();});fillAnimator.start();}}
    @Override protected void onDetachedFromWindow(){if(fillAnimator!=null)fillAnimator.cancel();fraction=target;super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas c){
     float h=getHeight(),w=getWidth();ink.setColor(SOFT);c.drawRoundRect(0,0,w,h,h/2,h/2,ink);
     float filled=w*fraction;if(filled>0){ink.setColor(MINT);c.save();c.clipRect(0,0,filled,h);c.drawRoundRect(0,0,w,h,h/2,h/2,ink);c.restore();}
    }
   };
   progress.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
   summary.addView(progress,new LinearLayout.LayoutParams(-1,dp(7)));
   add(host,summary,10);
  }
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
   LinearLayout next=col();next.setPadding(dp(14),dp(10),dp(14),dp(10));next.setBackground(framed(HIGHLIGHT,EDGE,20));
   LinearLayout reminder=row();TextView nextTime=t(upcoming,27,FG,true);nextTime.setLetterSpacing(-.025f);
   TextView heading=t(label(R.string.redesign_next_title),14,MINT,true);
   if(getResources().getConfiguration().fontScale>=1.35f&&getResources().getConfiguration().screenWidthDp<400){
    reminder.setOrientation(LinearLayout.VERTICAL);reminder.setGravity(Gravity.START);
    add(reminder,heading,1);add(reminder,nextTime,0);
   }else{reminder.addView(nextTime,new LinearLayout.LayoutParams(-2,-2));share(reminder,heading,12);}
   add(next,reminder,4);
   LinearLayout namesRow=row();share(namesRow,privateText(android.text.TextUtils.join(" + ",names),15,FG,false),0);
   ImageView nextChevron=pillChevron(false);namesRow.addView(nextChevron,new LinearLayout.LayoutParams(dp(26),dp(28)));add(next,namesRow,1);
   next.setContentDescription(label(R.string.hp_next_dose_222)+upcoming+label(R.string.hp_go_to_medications_223));
   next.setFocusable(true);next.setOnClickListener(v->{if(nextLabel[0]!=null){MotionFeedback.tap(v);Rect r=new Rect();nextLabel[0].getDrawingRect(r);page.offsetDescendantRectToMyCoords(nextLabel[0],r);if(motion()){sc.smoothScrollTo(0,r.top-dp(10));nextLabel[0].postDelayed(()->{if(nextLabel[0].isShown())MotionFeedback.pulse(nextLabel[0]);},260);}else sc.scrollTo(0,r.top-dp(10));}});rowMotion(next);add(host,next,15);
  }
  final String focus=host==dayPanel?focusLiveTime:"";
  int shown=-1;String clock="";LinearLayout group=null;boolean hasCard=false;
  for(JSONObject o:schedule){
   String when=o.optString("time");int section=periodOf(when);
   if(section!=shown){
    shown=section;clock="";hasCard=false;
   group=col();group.setPadding(dp(12),dp(12),dp(12),dp(8));group.setBackground(framed(periodFills[section],EDGE,20));add(host,group,12);
    LinearLayout band=col();band.setPadding(dp(5),0,dp(5),dp(4));
    TextView title=t(label(PERIOD_LABELS[section]),18,FG,true);if(Build.VERSION.SDK_INT>=28)title.setAccessibilityHeading(true);add(band,title,1);
    add(band,t(section==1?"12:00–16:59":section==2?"17:00–21:59":label(PERIOD_TIMES[section]),13,SUB,false),0);add(group,band,3);
   }
   if(hasCard){View rule=new View(this);rule.setBackgroundColor(EDGE);LinearLayout.LayoutParams line=new LinearLayout.LayoutParams(-1,dp(1));line.setMargins(dp(5),dp(2),dp(5),dp(2));group.addView(rule,line);}
   if(!when.equals(clock)){
    clock=when;boolean isNext=when.equals(upcoming);
    TextView label=t(when,13,isNext?MINT:SUB,true);label.setPadding(dp(5),dp(3),0,dp(1));if(Build.VERSION.SDK_INT>=28)label.setAccessibilityHeading(true);
    add(group,label,2);if(isNext)nextLabel[0]=label;
    if(when.equals(focus)){sc.post(()->{if(!label.isAttachedToWindow())return;Rect r=new Rect();label.getDrawingRect(r);sc.offsetDescendantRectToMyCoords(label,r);sc.scrollTo(0,r.top-dp(10));focusLiveTime="";});}
   }
   card(o,group,true,date);hasCard=true;
  }
  if(!completed.isEmpty())appendCompleted(host,date,completed);
 }

 void appendCompleted(LinearLayout host,LocalDate date,ArrayList<JSONObject> completed){
  LinearLayout panel=col();panel.setPadding(dp(12),dp(2),dp(12),dp(2));panel.setBackground(framed(SUR,EDGE,17));
  LinearLayout content=col();content.setVisibility(View.GONE);
  String label=label(R.string.hp_taken_225)+completed.size();
  boolean[] open={false};
  TextView toggle=t(label+"  ▾",15,SUB,true);
  toggle.setMinHeight(dp(48));toggle.setGravity(Gravity.CENTER_VERTICAL);toggle.setFocusable(true);
  toggle.setContentDescription(label+label(R.string.hp_expand_226));
  toggle.setBackground(new RippleDrawable(ColorStateList.valueOf(RIPPLE),box(Color.TRANSPARENT,11),box(Color.WHITE,11)));
  toggle.setOnClickListener(v->{
   MotionFeedback.tick(v);packTransition(panel);open[0]=!open[0];
   toggle.setText(label+(open[0]?"  ▴":"  ▾"));toggle.setContentDescription(label+(open[0]?label(R.string.hp_collapse_227):label(R.string.hp_expand_226)));
   content.setVisibility(open[0]?View.VISIBLE:View.GONE);
  });touchMotion(toggle);
  add(panel,toggle,0);
  String last="";
  for(JSONObject o:completed){
   String time=o.optString("time");
   if(!time.equals(last)){TextView hours=t(time,13,SUB,true);if(Build.VERSION.SDK_INT>=28)hours.setAccessibilityHeading(true);add(content,hours,2);last=time;}
   card(o,content,true,date);
  }
  add(panel,content,0);add(host,panel,9);
 }

 boolean toggleTaken(int id,LocalDate day,boolean expected){
  String key=mark(id,day);
  if(prefs(this).getBoolean(key,false)!=expected)return false;
  android.content.SharedPreferences.Editor edit=prefs(this).edit().putBoolean(key,!expected);
  if(expected){edit.remove(markTime(key));edit.remove(recapMark(key));}
  else{
   if(day.equals(LocalDate.now()))edit.putString(markTime(key),LocalDateTime.now().toString());
   JSONObject actual=find(this,id);if(actual!=null)try{edit.putString(recapMark(key),documentedIntake(this,actual,key,day).toString());}catch(JSONException invalid){}
  }
  return edit.commit();
 }
 TextView intakeAction(JSONObject o,int id,LocalDate day,boolean done){
  TextView button=btn(done?label(R.string.hp_undo_231):label(R.string.hp_mark_taken_232),!done,()->{});
  button.setOnClickListener(v->{
   if(!v.isClickable())return;
   LinearLayout origin=page;
   if(!toggleTaken(id,day,done)){
    // Stale controls may be visible during a day/tab transition. Never confirm a failed save.
    if(prefs(this).getBoolean(mark(id,day),false)==done)
     {MotionFeedback.reject(v);Toast.makeText(this,label(R.string.intake_save_failed),Toast.LENGTH_LONG).show();}
    return;
   }
   if(!done)((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(id);
   schedule(this,o);syncStock(this);syncLive(this);
   animateIntakeReceipt(button,done?R.string.intake_undone_short:R.string.hp_taken_228,()->{
    if(isFinishing()||isDestroyed()||page!=origin)return;
    int y=scrollY();draw();restoreScroll(y);
   });
  });
  return button;
 }
 void card(JSONObject o,LinearLayout host,boolean grouped,LocalDate date){int id=o.optInt("id");boolean historical=archived(o),active=o.optBoolean("on")||historical,done=!all&&prefs(this).getBoolean(mark(id,date),false);
  LinearLayout card=col();card.setPadding(dp(grouped?5:15),dp(grouped?2:13),dp(grouped?5:15),dp(grouped?2:12));if(!grouped)card.setBackground(framed(SUR,EDGE,17));LinearLayout r=row();View pill=medicationIcon(o);r.addView(pill,new LinearLayout.LayoutParams(dp(grouped?42:54),dp(grouped?42:54)));LinearLayout copy=col();LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMarginStart(dp(grouped?9:12));r.addView(copy,p);

  if(!grouped||done||!active)add(copy,t(active?(grouped?(quickIntake(o)?o.optString("time")+" · ":"")+label(R.string.hp_taken_228):o.optString("time")+(done?label(R.string.hp_taken_229):"")):label(R.string.hp_draft_no_reminders_230),12,active?MINT:WARN,true),3);
  add(copy,privateText(o.optBoolean("prescription_import")?PrescriptionFields.displayName(o.optString("name")):o.optString("name"),19,FG,true),3);
  if(!o.optString("dose").isEmpty())add(copy,t(o.optString("dose"),14,SUB,false),0);
  if(!historical){
    r.setMinimumHeight(dp(48));r.setFocusable(true);r.setContentDescription((hideNames()?label(R.string.hp_hidden_188):o.optString("name"))+(o.optString("dose").isEmpty()?"":", "+o.optString("dose"))+", "+label(R.string.hp_edit_67));
    entryFeedback(r,()->edit(o));
   }
   add(card,r,grouped?4:8);
  String note=o.optString("note");if(o.optBoolean("prescription_import")){String hint=PrescriptionFields.mealHint(note);if(!hint.isEmpty())add(card,privateText(hint,13,SUB,false),grouped?5:10);}else if(!grouped||!note.isEmpty())add(card,t(note,14,SUB,false),grouped?5:10);
  if(historical){
   if(quickIntake(o)&&done)add(card,entryAction(label(R.string.hp_undo_231),14,()->undoQuickIntake(id,date,()->{syncStock(this);draw();})),0);
   add(host,card,grouped?3:10);return;
  }
  LinearLayout actions=adaptiveActions();
  if(!all&&!date.isAfter(LocalDate.now()))putAction(actions,intakeAction(o,id,date,done),0);
  putAction(actions,btn(label(R.string.hp_edit_67),false,()->edit(o)),!all&&!date.isAfter(LocalDate.now())?8:0);
  if(actions.getChildCount()==2&&actions.getOrientation()==LinearLayout.HORIZONTAL){((LinearLayout.LayoutParams)actions.getChildAt(0).getLayoutParams()).weight=1.5f;}
  add(card,actions,0);
  if(!grouped&&courseSlot(o)){
   String last=o.optString("end");String label=last.isEmpty()?label(R.string.course_set_end):label(R.string.hp_course_end_233);
   try{if(!last.isEmpty())label+=" · "+LocalDate.parse(last).format(DateTimeFormatter.ofPattern("dd.MM.yyyy"));}catch(RuntimeException ignored){}
   TextView course=tab(label,false,()->courseOptions(o));course.setContentDescription(label+label(R.string.hp_edit_the_date_manually_234));
   if(!last.isEmpty())add(card,course,0);
  }
  add(host,card,grouped?3:10);
 }
 static int[] prescriptionSlots(JSONObject item){
  int n=item.optInt("prescription_slot"),total=item.optInt("prescription_slots");if(n>0&&n<=total)return new int[]{n,total};
  int[] marker=PrescriptionFields.slotMarker(item.optString("note"));if(marker[1]>0)return marker;
  if(item.optBoolean("prescription_import")&&PrescriptionFields.parse(item.optString("note")).slots==1)return new int[]{1,1};
  return marker;
 }
 static boolean protectedAnyDraft(JSONObject row,Map<String,?> ledger){
  return row==null||row.optBoolean("on")||archived(row)||quickIntake(row)||rowHasHistory(row,ledger);
 }
 static boolean protectedDraft(JSONObject row,Map<String,?> ledger){
  return protectedAnyDraft(row,ledger)||!row.optBoolean("prescription_import");
 }
 static String duplicateDraftKey(JSONObject row){
  int[] at=prescriptionSlots(row);String key=PrescriptionFields.exactDraftKey(row.optString("note"),at[0],at[1],row.optString("name"),row.optString("dose"),row.optString("time"),row.optString("start"),row.optString("end"),row.optInt("shape"));return key.isEmpty()?"":documentIds(row).toString()+"\n"+key;
 }
 void removeDuplicatePrescriptionDrafts(){
  SharedPreferences prefs=prefs(this);JSONArray before=rows(this),after=new JSONArray();Map<String,?> ledger=prefs.getAll();HashSet<String> copies=new HashSet<>();ArrayList<Integer> removed=new ArrayList<>();
  for(int j=0;j<before.length();j++){
   JSONObject row=before.optJSONObject(j);if(row==null)continue;
   if(protectedDraft(row,ledger)){after.put(row);continue;}
   String signature=duplicateDraftKey(row);
   if(signature.isEmpty()||copies.add(signature))after.put(row);else removed.add(row.optInt("id"));
  }
  if(removed.isEmpty()||!prefs.edit().putString("rows",after.toString()).commit())return;
  AlarmManager alarms=(AlarmManager)getSystemService(ALARM_SERVICE);NotificationManager notices=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
  for(int id:removed){alarms.cancel(alarm(this,id,ALARM,0));notices.cancel(id);}
  Toast.makeText(this,getString(R.string.plan_duplicates_removed,removed.size()),Toast.LENGTH_LONG).show();
 }
 void deletePrescriptionDraft(int id){
  JSONObject draft=find(this,id);if(protectedAnyDraft(draft,prefs(this).getAll()))return;
  int[] at=prescriptionSlots(draft);String selectedName=hideNames()?label(R.string.hp_hidden_188):PrescriptionFields.displayName(draft.optString("name"));String selectedSlot=at[1]>1?" · "+getString(R.string.plan_import_slot,at[0],at[1]):"";
  pillDialog().setTitle(label(R.string.plan_delete_draft)).setMessage(selectedName+selectedSlot+"\n\n"+label(R.string.plan_delete_draft_confirm)+(documentIds(draft).size()>1?"\n\n"+getString(R.string.plan_delete_shared_draft,documentIds(draft).size()):""))
   .setNegativeButton(label(R.string.hp_cancel_13),null)
   .setPositiveButton(label(R.string.plan_delete_draft),(d,w)->{
    JSONObject fresh=find(this,id);SharedPreferences p=prefs(this);if(protectedAnyDraft(fresh,p.getAll()))return;
    JSONArray before=rows(this),after=new JSONArray();for(int j=0;j<before.length();j++){JSONObject row=before.optJSONObject(j);if(row!=null&&row.optInt("id")!=id)after.put(row);}
    if(!p.edit().putString("rows",after.toString()).commit()){Toast.makeText(this,label(R.string.plan_import_failed),Toast.LENGTH_LONG).show();return;}
    ((AlarmManager)getSystemService(ALARM_SERVICE)).cancel(alarm(this,id,ALARM,0));
    ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(id);int y=scrollY();syncStock(this);syncLive(this);draw();restoreScroll(y);
   }).show();
 }
 View medicationIcon(JSONObject item){
  int shape=rowDisplayShape(this,item);JSONArray inv=stocks(this);JSONObject stock=inv.optJSONObject(cabinetIndex(inv,item.optString("name")));String color=MedicineAppearance.color(stock);
  String form=knownMedicineForm(stock,item);if(MedicineAppearance.specialForm(form)||form.equals("capsule")||shape>0||!item.optBoolean("prescription_import")||!color.equals(MedicineAppearance.UNKNOWN))return new Pill(shape,color,form,MedicineAppearance.bottleColor(stock));
  return new PrescriptionIcon(PrescriptionFields.iconKind(item.optString("note")));
 }
 class PrescriptionIcon extends View {
  final String kind;Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  PrescriptionIcon(String v){super(Main.this);kind=v;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
  @Override protected void onDraw(Canvas c){
   float w=getWidth(),h=getHeight();paint.setStyle(Paint.Style.FILL);paint.setColor(SOFT);c.drawRoundRect(0,0,w,h,dp(14),dp(14),paint);
   paint.setColor(MINT);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(dp(1.4f),w*.045f));paint.setStrokeCap(Paint.Cap.ROUND);paint.setStrokeJoin(Paint.Join.ROUND);
   if("tablet".equals(kind)){c.drawCircle(w*.40f,h*.39f,w*.16f,paint);c.drawCircle(w*.62f,h*.62f,w*.16f,paint);c.drawLine(w*.39f,h*.28f,w*.39f,h*.50f,paint);}
   else if("capsule".equals(kind)){c.save();c.rotate(-38,w/2,h/2);c.drawRoundRect(w*.20f,h*.35f,w*.80f,h*.65f,h*.15f,h*.15f,paint);c.drawLine(w*.5f,h*.35f,w*.5f,h*.65f,paint);c.restore();}
   else if("powder".equals(kind)){c.drawRoundRect(w*.27f,h*.18f,w*.73f,h*.80f,dp(2),dp(2),paint);c.drawLine(w*.28f,h*.29f,w*.72f,h*.29f,paint);c.drawLine(w*.28f,h*.69f,w*.72f,h*.69f,paint);c.drawCircle(w*.5f,h*.50f,w*.04f,paint);}
   else if("bottle".equals(kind)||"vial".equals(kind)){c.drawRoundRect(w*.30f,h*.32f,w*.70f,h*.80f,dp(3),dp(3),paint);c.drawRoundRect(w*.36f,h*.16f,w*.64f,h*.32f,dp(1),dp(1),paint);c.drawLine(w*.35f,h*.54f,w*.65f,h*.54f,paint);}
   else{c.drawRoundRect(w*.24f,h*.21f,w*.76f,h*.79f,dp(3),dp(3),paint);c.drawLine(w*.50f,h*.36f,w*.50f,h*.64f,paint);c.drawLine(w*.36f,h*.50f,w*.64f,h*.50f,paint);}
   paint.setStyle(Paint.Style.FILL);
  }
 }
 static int colorBlend(int from,int to,float part){return Color.rgb((int)(Color.red(from)*(1-part)+Color.red(to)*part),(int)(Color.green(from)*(1-part)+Color.green(to)*part),(int)(Color.blue(from)*(1-part)+Color.blue(to)*part));}
 class Pill extends View {int shape;String colorCode,formCode,bottleCode;Paint p=new Paint(3);Pill(int sh){this(sh,MedicineAppearance.UNKNOWN);}Pill(int sh,String color){this(sh,color,"unknown","unknown");}
  Pill(int sh,String color,String form,String bottle){super(Main.this);shape=sh;colorCode=MedicineAppearance.normalizeColor(color);formCode=form;bottleCode=MedicineAppearance.normalizeColor(bottle);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
  private void drawSpecial(Canvas c,float w,float h){
   int tint=MedicineAppearance.colorArgb(colorCode,formCode.equals("powder")?0xfff4f0e2:0xffe6e9e9);
   if("clear".equals(colorCode))tint=0xffb5dce7;
   int edge=0xff94a6b0;float m=Math.min(w,h);p.setShader(null);p.setStyle(Paint.Style.FILL);
   if(formCode.equals("sachet")){
    c.save();c.rotate(-15,w*.5f,h*.5f);p.setColor(edge);c.drawRoundRect(w*.27f,h*.12f,w*.73f,h*.88f,m*.035f,m*.035f,p);
    p.setColor(tint);c.drawRoundRect(w*.30f,h*.15f,w*.70f,h*.85f,m*.025f,m*.025f,p);
    p.setColor(colorBlend(tint,edge,.45f));c.drawRect(w*.30f,h*.17f,w*.70f,h*.25f,p);c.drawRect(w*.30f,h*.75f,w*.70f,h*.83f,p);
    p.setColor(colorBlend(tint,Color.WHITE,.55f));c.drawRoundRect(w*.33f,h*.31f,w*.37f,h*.68f,m*.02f,m*.02f,p);c.restore();
   }else if(formCode.equals("powder")){
    c.save();c.rotate(-24,w*.5f,h*.5f);p.setColor(0xffb9c9d2);c.drawRoundRect(w*.45f,h*.50f,w*.90f,h*.62f,m*.06f,m*.06f,p);
    p.setColor(edge);c.drawOval(w*.09f,h*.36f,w*.55f,h*.69f,p);p.setColor(0xffdce4e8);c.drawOval(w*.12f,h*.37f,w*.52f,h*.64f,p);
    Path mound=new Path();mound.moveTo(w*.14f,h*.53f);mound.cubicTo(w*.18f,h*.39f,w*.23f,h*.19f,w*.34f,h*.23f);mound.cubicTo(w*.44f,h*.26f,w*.47f,h*.40f,w*.52f,h*.53f);mound.quadTo(w*.34f,h*.65f,w*.14f,h*.53f);mound.close();
    p.setShader(new LinearGradient(0,h*.23f,0,h*.62f,colorBlend(tint,Color.WHITE,.23f),colorBlend(tint,Color.BLACK,.12f),Shader.TileMode.CLAMP));c.drawPath(mound,p);p.setShader(null);c.restore();
   }else if(formCode.equals("injection")){
    c.save();c.rotate(22,w*.50f,h*.50f);Path amp=new Path();amp.moveTo(w*.46f,h*.12f);amp.lineTo(w*.54f,h*.12f);amp.lineTo(w*.55f,h*.28f);amp.lineTo(w*.64f,h*.42f);amp.lineTo(w*.64f,h*.78f);amp.quadTo(w*.64f,h*.88f,w*.55f,h*.88f);amp.lineTo(w*.45f,h*.88f);amp.quadTo(w*.36f,h*.88f,w*.36f,h*.78f);amp.lineTo(w*.36f,h*.42f);amp.lineTo(w*.45f,h*.28f);amp.close();
    p.setColor(0x608ea7b8);c.drawPath(amp,p);c.save();c.clipPath(amp);p.setColor(tint);c.drawRoundRect(w*.37f,h*.51f,w*.63f,h*.86f,m*.055f,m*.055f,p);c.restore();
    p.setStyle(Paint.Style.STROKE);p.setColor(edge);p.setStrokeWidth(m*.035f);c.drawPath(amp,p);p.setColor(0xffe3eef1);p.setStrokeWidth(m*.025f);c.drawLine(w*.43f,h*.45f,w*.43f,h*.75f,p);p.setStyle(Paint.Style.FILL);c.restore();
   }else{
    int outer=MedicineAppearance.colorArgb(bottleCode,0xff819ba9);boolean colored=MedicineAppearance.hasSingleColor(bottleCode);float capTop=formCode.equals("drops")?.13f:.17f;
    p.setColor(colorBlend(outer,Color.BLACK,.20f));c.drawRoundRect(w*.29f,h*capTop,w*.71f,h*.30f,m*.04f,m*.04f,p);
    p.setColor(outer);c.drawRoundRect(w*.23f,h*.30f,w*.77f,h*.88f,m*.09f,m*.09f,p);
    p.setColor(colored?colorBlend(outer,Color.WHITE,.20f):0xffc4d2d7);c.drawRoundRect(w*.27f,h*.35f,w*.73f,h*.84f,m*.07f,m*.07f,p);
    // White or colored contents remain visible even with an opaque colored bottle.
    p.setColor(tint);c.drawRoundRect(w*.33f,h*.49f,w*.67f,h*.78f,m*.045f,m*.045f,p);
    p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(m*.027f);p.setColor(colorBlend(outer,Color.BLACK,.18f));c.drawRoundRect(w*.33f,h*.49f,w*.67f,h*.78f,m*.045f,m*.045f,p);p.setStyle(Paint.Style.FILL);
    p.setColor(colorBlend(outer,Color.WHITE,.65f));c.drawRoundRect(w*.29f,h*.40f,w*.32f,h*.73f,m*.015f,m*.015f,p);
   }
  }
  protected void onDraw(Canvas c){float w=getWidth(),h=getHeight();p.setColor(SOFT);c.drawRoundRect(0,0,w,h,dp(14),dp(14),p);
   if(MedicineAppearance.specialForm(formCode)){drawSpecial(c,w,h);return;}
   int shape="capsule".equals(formCode)?3:this.shape;c.save();c.rotate(-24,w/2,h/2);float l=w*.22f,r=w*.78f,top=h*.32f,bot=h*.68f;
   if(shape==0){p.setColor(MINT);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(h*.39f);c.drawText("?",w/2,h*.64f,p);}
   else{int fallback=shape==4?0xffefa18d:shape==8?0xffefb8c5:shape==3?0xfff0e2b9:0xffbed9d0;
    int color=MedicineAppearance.colorArgb(colorCode,fallback);int light=MedicineAppearance.hasSingleColor(colorCode)?colorBlend(color,Color.WHITE,.30f):0xfff7f4e7;
    int dark=MedicineAppearance.hasSingleColor(colorCode)?colorBlend(color,Color.BLACK,.24f):0xff7c837b;
    if(MedicineAppearance.isMulticolor(colorCode)){light=0xffdad4e3;color=0xffa4afcc;dark=0xffb3a5bd;}
    p.setShader(new LinearGradient(0,top,0,bot,new int[]{light,color,dark},null,Shader.TileMode.CLAMP));

    if(shape==1||shape==5||shape==6)c.drawCircle(w/2,h/2,w*(shape==5?.16f:.24f),p);
    else if(shape==7)c.drawRoundRect(w*.12f,h*.31f,w*.88f,h*.69f,h*.19f,h*.19f,p);
    else if(shape==2)c.drawOval(w*.22f,h*.31f,w*.78f,h*.69f,p);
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
  return courseSlot(a)&&courseSlot(b)&&documentIds(a).equals(documentIds(b))&&a.optString("name").trim().equalsIgnoreCase(b.optString("name").trim())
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
      Toast.makeText(this,label(R.string.hp_the_last_day_can_t_be_earlier_than_the_first_dose_235),Toast.LENGTH_LONG).show();return;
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
   if(!change.commit()){Toast.makeText(this,label(R.string.hp_couldn_t_save_the_date_236),Toast.LENGTH_LONG).show();return;}
   for(JSONObject slot:group)schedule(this,slot);
   syncStock(this);syncLive(this);draw();
  }catch(RuntimeException|JSONException invalid){Toast.makeText(this,label(R.string.hp_couldn_t_change_the_course_end_date_237),Toast.LENGTH_LONG).show();}
 }
 int courseRow=-1;
 void courseOptions(JSONObject o){
  pillDialog().setTitle(label(R.string.hp_end_of_course_238))
    .setItems(new String[]{label(R.string.hp_choose_a_date_manually_239),label(R.string.hp_no_end_date_252),label(R.string.hp_paste_prescription_instructions_240),label(R.string.hp_choose_a_pdf_or_photo_of_the_prescription_241)},(d,w)->{
     if(w==0){pickCourseEnd(o);return;}
     if(w==1){if(!o.optString("end").isEmpty())confirmNoCourseEnd(o);return;}
     if(w==2){courseExcerpt(o,"");return;}
     courseRow=o.optInt("id");
     Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
        .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"application/pdf","image/*","text/plain"});
     startActivityForResult(picker,COURSE_PHOTO);
    }).setNegativeButton(label(R.string.hp_cancel_13),null).show();
 }
 void readCoursePhoto(Uri uri,int id){
  AlertDialog wait=processingPanel(label(R.string.hp_reading_prescription_145),label(R.string.hp_text_recognition_runs_on_your_phone_242));
  PACK_OCR.execute(()->{
   String draft="",error="";try{draft=readDocument(uri);}catch(Exception|LinkageError ignored){error=documentError(ignored);}
   final String failure=error;
   final String copy=draft;
   runOnUiThread(()->{
    if(isFinishing()||isDestroyed())return;wait.dismiss();
    if(!failure.isEmpty())Toast.makeText(this,failure,Toast.LENGTH_LONG).show();
    JSONObject item=find(this,id);if(item!=null)courseExcerpt(item,copy);
   });
  });
 }
 void courseExcerpt(JSONObject o,String suggestedText){
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),0);
  add(fields,t(label(R.string.hp_keep_only_the_instruction_for_this_medication_check_243),14,SUB,false),8);
  EditText excerpt=new EditText(this);excerpt.setText(suggestedText);excerpt.setTextColor(FG);excerpt.setMinLines(3);excerpt.setMaxLines(8);add(fields,excerpt,8);
  AlertDialog d=pillDialog().setTitle(o.optString("name")).setView(fields)
    .setNegativeButton(label(R.string.hp_cancel_13),null).setNeutralButton(label(R.string.hp_enter_manually_244),(a,w)->pickCourseEnd(o)).setPositiveButton(label(R.string.hp_find_date_245),null).create();d.show();
  d.getButton(-1).setOnClickListener(v->{
   LocalDate start=null;
   try{start=LocalDate.parse(o.optString("start"));}catch(RuntimeException ignored){}
   LocalDate date=CourseText.extract(excerpt.getText().toString(),start);
   if(date==null){excerpt.setError(label(R.string.hp_no_clear_date_found_clarify_the_instructions_or_sel_246));return;}
   pillDialog().setTitle(label(R.string.hp_confirm_the_course_end_247))
     .setMessage(o.optString("name")+label(R.string.hp_nproposed_last_dose_date_248)+date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))+label(R.string.hp_check_it_against_your_prescription_249))
     .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_confirm_250),(a,w)->{d.dismiss();changeCourseEnd(o,date.toString());}).show();
  });
 }
 void confirmNoCourseEnd(JSONObject o){
  pillDialog().setTitle(label(R.string.hp_remove_the_end_date_253))
   .setMessage(label(R.string.hp_doses_will_continue_to_repeat_until_you_set_a_new_e_254))
   .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_remove_date_255),(d,w)->changeCourseEnd(o,"")).show();
 }
 void pickCourseEnd(JSONObject o){
  String old=o.optString("end"); LocalDate initial=LocalDate.now();
  try{if(!old.isEmpty())initial=LocalDate.parse(old);}catch(RuntimeException ignored){}
  DatePickerDialog picker=new DatePickerDialog(this,R.style.PillDialogTheme,(view,y,m,d)->changeCourseEnd(o,LocalDate.of(y,m+1,d).toString()),
   initial.getYear(),initial.getMonthValue()-1,initial.getDayOfMonth());
  picker.setTitle(label(R.string.hp_last_dose_date_inclusive_251));
  if(!old.isEmpty())picker.setButton(DialogInterface.BUTTON_NEUTRAL,label(R.string.hp_no_end_date_252),(dialog,which)->
   pillDialog().setTitle(label(R.string.hp_remove_the_end_date_253))
    .setMessage(label(R.string.hp_doses_will_continue_to_repeat_until_you_set_a_new_e_254))
    .setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_remove_date_255),(d,w)->changeCourseEnd(o,"")).show());
  skinDialog(picker);picker.show();
 }
 boolean russianDates(){return "ru".equals(Copy.language(this).getLanguage());}
 EditText timeField(LinearLayout parent,String title,String value){
  EditText field=field(parent,title,value);field.setHint("HH:MM");attachDigitMask(field,false);return field;
 }
 EditText dateField(LinearLayout parent,String title,String value){
  EditText field=field(parent,title,value);field.setHint(russianDates()?"ДД.ММ.ГГГГ":"YYYY-MM-DD");attachDigitMask(field,true);return field;
 }
 void attachDigitMask(EditText field,boolean date){
  final boolean dayFirst=russianDates();final boolean[] changing={false};
  field.setKeyListener(android.text.method.DigitsKeyListener.getInstance("0123456789:.-/"));field.setRawInputType(android.text.InputType.TYPE_CLASS_NUMBER);
  String current=field.getText().toString();field.setText(date?DateTimeEntry.dateMask(current,dayFirst):DateTimeEntry.timeMask(current));
  field.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence value,int start,int count,int after){}
   public void onTextChanged(CharSequence value,int start,int before,int count){}
   public void afterTextChanged(android.text.Editable editable){
    if(changing[0])return;String raw=editable.toString();String masked=date?DateTimeEntry.dateMask(raw,dayFirst):DateTimeEntry.timeMask(raw);if(masked.equals(raw))return;
    int pos=Math.max(0,Math.min(field.getSelectionStart(),raw.length()));int digits=DateTimeEntry.digits(raw.substring(0,pos)).length();
    changing[0]=true;try{
     editable.replace(0,editable.length(),masked);int cursor=0,count=0;
     while(cursor<masked.length()&&count<digits){if(Character.isDigit(masked.charAt(cursor)))count++;cursor++;}
     if(pos==raw.length())cursor=masked.length();
     field.setSelection(Math.min(cursor,field.length()));
    }finally{changing[0]=false;}
   }
  });
 }
 void watchCourseDates(EditText start,EditText end,CheckBox noEnd,int duration){
  if(duration<=0)return;final String[] proposed={""};
  try{String current=DateTimeEntry.parseDate(start.getText().toString(),russianDates()).plusDays(duration-1L).toString();
   if(!end.getText().toString().isEmpty()&&DateTimeEntry.parseDate(end.getText().toString(),russianDates()).toString().equals(current))proposed[0]=current;
  }catch(RuntimeException ignored){}
  start.addTextChangedListener(new android.text.TextWatcher(){
   public void beforeTextChanged(CharSequence s,int a,int c,int f){}
   public void onTextChanged(CharSequence s,int a,int b,int c){}
   public void afterTextChanged(android.text.Editable editable){
    if(noEnd.isChecked())return;try{
     LocalDate first=DateTimeEntry.parseDate(editable.toString(),russianDates());String computed=first.plusDays(duration-1L).toString();
     String existing=end.getText().toString().trim();boolean replace=existing.isEmpty()||(!proposed[0].isEmpty()&&DateTimeEntry.parseDate(existing,russianDates()).toString().equals(proposed[0]));
     if(replace){proposed[0]=computed;end.setText(computed);}
    }catch(RuntimeException invalid){}
   }
  });
 }
 String[] reviewDates(JSONObject row){
  String start=row.optString("start"),end=row.optString("end");if(row.optBoolean("on")||!row.optBoolean("prescription_import"))return new String[]{start,end};
  String date="";JSONArray docs=documents(this);HashSet<String> known=new HashSet<>();
  for(String id:documentIds(row)){JSONObject doc=documentById(docs,id);if(doc!=null){String found=PrescriptionFields.prescriptionDate(doc.optString("text"));if(!found.isEmpty())known.add(found);}}
  if(known.size()==1)date=known.iterator().next();
  return PrescriptionFields.suggestedCourseDates(start,end,date,PrescriptionFields.durationDays(row.optString("note")));
 }
 EditText field(LinearLayout l,String label,String current){add(l,t(label,13,SUB,true),2);EditText e=new EditText(this);e.setSingleLine(true);e.setText(current);e.setTextColor(FG);add(l,e,8);return e;}
 boolean scheduleFromNewPack;
 void addDoseOptions(){
  scheduleFromNewPack=false;
  LinearLayout fields=col();fields.setPadding(dp(18),0,dp(18),dp(8));
  ScrollView menu=new ScrollView(this);menu.addView(fields);
  AlertDialog d=pillDialog().setTitle(R.string.hp_new_dose_262).setView(menu)
   .setNegativeButton(R.string.hp_cancel_13,null).create();
  add(fields,cabinetRoute(3,R.string.dose_from_cabinet,R.string.dose_from_cabinet_hint,()->{d.dismiss();pickStockForDose();}),8);
  add(fields,cabinetRoute(1,R.string.cab_scan,R.string.dose_scan_hint,()->{
   d.dismiss();scheduleFromNewPack=true;startActivityForResult(new Intent(this,CodeCamera.class).putExtra("suggested",""),LIVE_SCAN);
  }),8);
  add(fields,cabinetRoute(2,R.string.cab_add_pack_photo,R.string.dose_photo_hint,()->{
   d.dismiss();
   String[] choices={label(R.string.hp_take_a_photo_133),label(R.string.hp_choose_from_gallery_134)};
   pillDialog().setTitle(R.string.cab_add_pack_photo).setItems(choices,(p,i)->{
    scheduleFromNewPack=true;openCabinetImage("",false,i==1);
   }).setNegativeButton(R.string.hp_cancel_13,null).show();
  }),8);
  add(fields,cabinetRoute(0,R.string.cab_manual,R.string.dose_manual_hint,()->{d.dismiss();edit(null);}),3);
  d.show();
 }
 void pickStockForDose(){
  LinkedHashMap<String,String> names=new LinkedHashMap<>();
  JSONArray a=stocks(this);
  for(int j=0;j<a.length();j++){JSONObject o=a.optJSONObject(j);if(o!=null&&!stockKey(o).isEmpty())names.putIfAbsent(stockKey(o),stockName(o));}
  String[] options=names.values().toArray(new String[0]);
  AlertDialog.Builder chooser=pillDialog().setTitle(R.string.dose_from_cabinet);
  if(options.length==0)chooser.setMessage(R.string.dose_empty_cabinet).setPositiveButton(R.string.dose_choose_other,(d,i)->addDoseOptions());
  else chooser.setItems(options,(dialog,i)->editNewDose(options[i]));
  chooser.setNegativeButton(R.string.hp_cancel_13,null).show();
 }
 void editNewDose(String name){
  LocalDate today=LocalDate.now(),first=selected.isAfter(today)?selected:today;
  editDose(null,item((int)(System.currentTimeMillis()%1000000000)+100000,name,"","",first.toString(),"",true,0,""));
 }
 void edit(JSONObject prev){editDose(prev,prev==null?item((int)(System.currentTimeMillis()%1000000000)+100000,"","","","","",false,0,""):prev);}
 void pickReviewDate(EditText target,java.util.function.Consumer<LocalDate> result){
  LocalDate date=LocalDate.now();try{date=DateTimeEntry.parseDate(target.getText().toString().trim(),russianDates());}catch(RuntimeException ignored){}
  DatePickerDialog picker=new DatePickerDialog(this,R.style.PillDialogTheme,(view,y,m,d)->result.accept(LocalDate.of(y,m+1,d)),date.getYear(),date.getMonthValue()-1,date.getDayOfMonth());
  skinDialog(picker);showStep(dialogFor(target),picker);
 }
 void lockLinkedMedicineName(LinearLayout outer,EditText field,String name){
  if(cabinetIndex(stocks(this),name)<0)return;
  field.setKeyListener(null);field.setTextIsSelectable(false);field.setCursorVisible(false);field.setLongClickable(false);field.setClickable(false);field.setFocusableInTouchMode(false);field.setFocusable(false);field.setEnabled(false);field.setTextColor(FG);
  TextView hint=t(label(R.string.cab_schedule_name_hint),12,SUB,false);outer.addView(hint,outer.indexOfChild(field)+1,new LinearLayout.LayoutParams(-1,-2));
 }
 void editDose(JSONObject prev,JSONObject o){
  LinearLayout outer=col();outer.setPadding(dp(18),0,dp(18),0);ScrollView sc=new ScrollView(this);sc.addView(outer);
  String[] suggested=reviewDates(o);
  EditText name=field(outer,label(R.string.hp_name_31),o.optString("name")),dose=field(outer,label(R.string.hp_quantity_dose_e_g_1_tablet_10_mg_256),o.optString("dose")),time=timeField(outer,label(R.string.hp_time_hh_mm_257),o.optString("time")),start=dateField(outer,label(R.string.plan_date_from),suggested[0]),end=dateField(outer,label(R.string.plan_date_through),suggested[1]),note=field(outer,label(R.string.hp_note_260),o.optString("note"));
  lockLinkedMedicineName(outer,name,o.optString("name"));
  note.setSingleLine(false);note.setMinLines(2);note.setMaxLines(5);
  boolean imported=o.optBoolean("prescription_import");
  if(imported){
   TextView heading=t(documentLabels(o)+"\n"+label(R.string.plan_review_hint)+((!suggested[0].equals(o.optString("start"))||!suggested[1].equals(o.optString("end"))||o.optBoolean("prescription_date_suggested"))?"\n"+label(R.string.plan_date_review_suggestion):""),14,SUB,false);heading.setPadding(0,dp(4),0,dp(8));outer.addView(heading,0);
   TextView pickTime=btn(label(R.string.plan_pick_time),false,()->{
    LocalTime current=LocalTime.now();try{current=LocalTime.parse(time.getText().toString().trim());}catch(RuntimeException ignored){}
    TimePickerDialog picker=new TimePickerDialog(this,(view,h,m)->time.setText(String.format(Locale.ROOT,"%02d:%02d",h,m)),current.getHour(),current.getMinute(),true);
    skinDialog(picker);showStep(dialogFor(time),picker);
   });outer.addView(pickTime,outer.indexOfChild(time)+1,new LinearLayout.LayoutParams(-1,-2));
   int duration=PrescriptionFields.durationDays(o.optString("note"));
   TextView pickStart=btn(label(R.string.plan_pick_start),false,()->pickReviewDate(start,date->start.setText(date.toString())));outer.addView(pickStart,outer.indexOfChild(start)+1,new LinearLayout.LayoutParams(-1,-2));
   if(duration>0){TextView durationInfo=t(getString(R.string.plan_duration_days,duration),13,SUB,false);outer.addView(durationInfo,outer.indexOfChild(pickStart)+1);}
   TextView pickEnd=btn(label(R.string.plan_pick_end),false,()->pickReviewDate(end,date->end.setText(date.toString())));outer.addView(pickEnd,outer.indexOfChild(end)+1,new LinearLayout.LayoutParams(-1,-2));
  }
  end.setHint(label(R.string.hp_no_end_date_252));
  CheckBox noEnd=new CheckBox(this);noEnd.setText(label(R.string.hp_no_end_date_252));noEnd.setTextColor(FG);noEnd.setMinHeight(dp(48));
  noEnd.setChecked(suggested[1].isEmpty()&&(!o.optBoolean("prescription_import")||o.optBoolean("on")));end.setEnabled(!noEnd.isChecked());
  noEnd.setOnCheckedChangeListener((v,checked)->{if(checked)end.setText("");end.setEnabled(!checked);});
  if(imported)end.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){if(s.length()>0&&noEnd.isChecked())noEnd.setChecked(false);}public void afterTextChanged(android.text.Editable e){}});
  outer.addView(noEnd,outer.indexOfChild(end)+1,new LinearLayout.LayoutParams(-1,-2));
  if(imported&&!o.optBoolean("on"))watchCourseDates(start,end,noEnd,PrescriptionFields.durationDays(o.optString("note")));
  final int[] shape={rowDisplayShape(this,o)};
  Switch on=new Switch(this);on.setText(label(R.string.hp_enable_confirmed_reminder_261));on.setChecked(o.optBoolean("on"));add(outer,on,8);
  AlertDialog.Builder editor=formDialog().setTitle(prev==null?label(R.string.hp_new_dose_262):label(R.string.hp_edit_dose_263)).setView(sc).setNegativeButton(label(R.string.hp_cancel_13),null).setPositiveButton(label(R.string.hp_save_264),null);
  if(prev!=null&&!protectedAnyDraft(o,prefs(this).getAll()))editor.setNeutralButton(label(R.string.plan_delete_draft),(dialog,i)->deletePrescriptionDraft(o.optInt("id")));
  AlertDialog d=editor.create();d.show();
  d.getButton(-1).setOnClickListener(v->{String n=name.getText().toString().trim(), amt=dose.getText().toString().trim(),ti=time.getText().toString().trim(),st=start.getText().toString().trim(),en=end.getText().toString().trim();
   if(n.isEmpty()){name.setError(label(R.string.hp_enter_a_name_265));return;}if(on.isChecked()&&o.optBoolean("prescription_import")&&en.isEmpty()&&!noEnd.isChecked()){end.setError(label(R.string.plan_import_end_confirm));return;}if(on.isChecked()&&amt.isEmpty()){dose.setError(label(R.string.hp_check_and_enter_the_quantity_or_dose_266));return;}
   try{if(on.isChecked()||!ti.isEmpty())ti=DateTimeEntry.parseTime(ti).format(CLOCK);}catch(Exception invalid){time.setError(label(R.string.hp_enter_a_time_e_g_07_00_267));return;}
   try{if(!st.isEmpty())st=DateTimeEntry.parseDate(st,russianDates()).toString();if(!en.isEmpty())en=DateTimeEntry.parseDate(en,russianDates()).toString();if(!st.isEmpty()&&!en.isEmpty()&&LocalDate.parse(st).isAfter(LocalDate.parse(en)))throw new Exception();}catch(Exception invalid){end.setError(label(R.string.plan_date_error));return;}
   if(prev!=null&&courseSlot(o)&&!en.equals(o.optString("end"))){
    if(!n.equals(o.optString("name"))||!amt.equals(o.optString("dose"))||!ti.equals(o.optString("time"))
     ||!st.equals(o.optString("start"))||on.isChecked()!=o.optBoolean("on")
     ||!note.getText().toString().trim().equals(o.optString("note"))){
     end.setError(label(R.string.hp_change_the_course_end_separately_to_update_all_its_269));return;
    }
    d.dismiss();changeCourseEnd(o,en);return;
   }
   JSONObject q=item(o.optInt("id"),n,amt,ti,st,en,on.isChecked(),shape[0],note.getText().toString().trim());
   if(o.optBoolean("course_edit")||o.optBoolean("prescription_import"))try{if(o.optBoolean("course_edit"))q.put("course_edit",true);if(o.optBoolean("prescription_import")){q.put("prescription_import",true);setDocumentIds(q,documentIds(o));int[] slot=prescriptionSlots(o);if(slot[1]>0)q.put("prescription_slot",slot[0]).put("prescription_slots",slot[1]);}}catch(JSONException impossible){throw new IllegalStateException(impossible);}
   JSONArray old=rows(this), newer=new JSONArray();boolean placed=false;for(int j=0;j<old.length();j++){JSONObject a=old.optJSONObject(j);if(a==null)continue;if(a.optInt("id")==q.optInt("id")){newer.put(q);placed=true;}else newer.put(a);}if(!placed)newer.put(q);
   prefs(this).edit().putString("rows",newer.toString()).commit();schedule(this,q);syncStock(this);syncLive(this);d.dismiss();draw();
  });
 }
}
