package local.doseclock.med;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.lang.reflect.*;
import java.util.concurrent.atomic.*;
import org.json.*;
import local.doseclock.med.next.R;

/** Checks interface-only changes with synthetic data; never runs on the production package. */
public final class UiAuditInstrumentedTest extends Instrumentation {
 private String theme="dark";
 public void onCreate(Bundle args){super.onCreate(args);if(args!=null)theme=args.getString("theme","dark");start();}
 static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);}
 void ui(Runnable r){AtomicReference<Throwable> fail=new AtomicReference<>();runOnMainSync(()->{try{r.run();}catch(Throwable x){fail.set(x);}});if(fail.get()!=null)throw new AssertionError(fail.get());}
 void waitUi(){SystemClock.sleep(450);waitForIdleSync();}
 static Object get(Main app,String name){try{Field f=Main.class.getDeclaredField(name);f.setAccessible(true);return f.get(app);}catch(Exception e){throw new AssertionError(e);}}
 static void set(Main app,String name,Object value){try{Field f=Main.class.getDeclaredField(name);f.setAccessible(true);f.set(app,value);}catch(Exception e){throw new AssertionError(e);}}
 static Object call(Main app,String name,Class<?>[] types,Object... args){try{Method m=Main.class.getDeclaredMethod(name,types);m.setAccessible(true);return m.invoke(app,args);}catch(Exception e){throw new AssertionError(e);}}
 static ScrollView scroll(Main a){return (ScrollView)a.page.getParent();}
 static View text(View root,String label){
  if(root instanceof TextView&&label.contentEquals(((TextView)root).getText()))return root;
  if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=text(g.getChildAt(i),label);if(v!=null)return v;}}
  return null;
 }
 static View action(View root,String label){View v=text(root,label);while(v!=null&&!v.isClickable()&&v.getParent() instanceof View)v=(View)v.getParent();return v;}
 static AlertDialog active(Main app){
  for(Object d:(java.util.Set<?>)get(app,"dialogRegistry"))if(d instanceof AlertDialog&&((AlertDialog)d).isShowing())return (AlertDialog)d;return null;
 }
 static View decor(AlertDialog d){check(d!=null,"dialog exists");return d.getWindow().getDecorView();}
 static void take(UiAutomation auto,Context c,String name)throws Exception{
  android.graphics.Bitmap b=auto.takeScreenshot();
  if(b==null)return;java.io.File dir=c.getExternalFilesDir(null);if(dir==null)return;
  try(java.io.OutputStream out=new java.io.FileOutputStream(new java.io.File(dir,name+".png"))){b.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out);}finally{b.recycle();}
 }
 @Override public void onStart(){
  Bundle out=new Bundle();StringBuilder log=new StringBuilder();int failures=0;
  try{
   Context c=getTargetContext();check(c.getPackageName().endsWith(".qamotion"),"QA guard");
   AppReleaseTest.main(new String[0]);CabinetInputTest.main(new String[0]);CatalogClassificationTest.main(new String[0]);CourseTest.main(new String[0]);MedicineRecapJsonTest.main(new String[0]);MedicineRecapTest.main(new String[0]);PackOrderTest.main(new String[0]);PhotoPackTest.main(new String[0]);PrescriptionFieldsTest.main(new String[0]);QuickIntakeTest.main(new String[0]);
   log.append("PASS all 10 prior regression suites\n");
   JSONArray schedule=new JSONArray(),cabinet=new JSONArray();
   LocalDate date=LocalDate.now();
   for(int i=0;i<18;i++){
    String name="QA sample "+(i+1);
    schedule.put(Main.item(950000+i,name,"1 tablet",String.format(java.util.Locale.ROOT,"%02d:00",6+i%16),"","",true,1,"Synthetic QA only"));
    cabinet.put(Main.stockData(i,50,50,"","",true).put("name",name));
   }
   Main.prefs(c).edit().clear().putString("rows",schedule.toString()).putString("stock_public_v1",cabinet.toString()).putBoolean("delivery_enabled",false).putString("ui_language","ru").putString("ui_theme",theme).commit();
   c.getSharedPreferences("app_release",0).edit().clear().putLong("last",System.currentTimeMillis()).commit();
   Main app=(Main)startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(c,"local.doseclock.med.Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   waitUi();
   AtomicInteger dayY=new AtomicInteger(),allY=new AtomicInteger(),cabY=new AtomicInteger();
   ui(()->{scroll(app).scrollTo(0,440);dayY.set(scroll(app).getScrollY());check(dayY.get()>200,"schedule long enough");app.openMainTab(1,false);});
   waitUi();
   ui(()->{scroll(app).scrollTo(0,610);allY.set(scroll(app).getScrollY());check(allY.get()>300,"all long enough");app.openMainTab(2,false);});
   waitUi();
   ui(()->{scroll(app).scrollTo(0,310);cabY.set(scroll(app).getScrollY());check(cabY.get()>150,"cabinet long enough");app.openMainTab(0,false);});
   waitUi();
   ui(()->{check(scroll(app).getScrollY()==dayY.get(),"day scroll restored "+scroll(app).getScrollY());app.openMainTab(1,false);});
   waitUi();
   ui(()->{check(scroll(app).getScrollY()==allY.get(),"all scroll restored "+scroll(app).getScrollY());app.openMainTab(2,false);});
   waitUi();
   ui(()->check(scroll(app).getScrollY()==cabY.get(),"cabinet scroll restored"));
   log.append("PASS independent scroll for three tabs\n");
   ui(()->{app.onPause();set(app,"backgroundAt",SystemClock.elapsedRealtime()-31L*60*1000);app.onResume();});
   waitUi();
   ui(()->{check(app.stockTab&&scroll(app).getScrollY()==cabY.get(),"resume after 31 minutes preserves context");app.openMainTab(0,false);});
   waitUi();
   log.append("PASS resume after 31 minutes\n");
   AtomicReference<AlertDialog> parent=new AtomicReference<>(),child=new AtomicReference<>(),third=new AtomicReference<>();AtomicReference<EditText> draft=new AtomicReference<>();
   ui(()->{EditText input=new EditText(app);input.setText("unfinished QA draft");draft.set(input);
     parent.set(app.formDialog().setTitle("Parent").setView(input).setPositiveButton("Save",null).create());parent.get().show();
     child.set(app.pillDialog().setTitle("Child").setMessage("choose").setPositiveButton("OK",null).create());app.showStep(parent.get(),child.get());});
   waitUi();
   ui(()->{check(!parent.get().isShowing()&&child.get().isShowing(),"only child visible");third.set(app.pillDialog().setTitle("Third").setMessage("confirm").create());app.showStep(child.get(),third.get());});
   waitUi();
   ui(()->{check(!parent.get().isShowing()&&!child.get().isShowing()&&third.get().isShowing(),"only third visible");third.get().dismiss();});
   waitUi();
   ui(()->{check(child.get().isShowing()&&!parent.get().isShowing(),"cancel restores immediate predecessor");child.get().dismiss();});
   waitUi();
   ui(()->{check(parent.get().isShowing()&&draft.get().getText().toString().equals("unfinished QA draft"),"original draft retained");parent.get().dismiss();});
   waitUi();
   log.append("PASS sequential dialogs and retained draft\n");
   ui(()->{scroll(app).scrollTo(0,350);dayY.set(scroll(app).getScrollY());c.getSharedPreferences("app_release",0).edit().putString("available","99.99").commit();call(app,"renderReleaseBanner",new Class<?>[]{boolean.class},true);});
   waitUi();
   ui(()->{View banner=(View)get(app,"releaseBanner");check(banner!=null&&banner.getParent() instanceof FrameLayout,"release overlay");check(scroll(app).getScrollY()==dayY.get(),"no scroll shift on release");c.getSharedPreferences("app_release",0).edit().putString("dismissed","99.99").commit();call(app,"renderReleaseBanner",new Class<?>[]{boolean.class},false);check(scroll(app).getScrollY()==dayY.get(),"no shift on dismissal");});
   log.append("PASS release notice does not move content\n");
   ui(()->{scroll(app).scrollTo(0,0);call(app,"openSettings",new Class<?>[0]);});
   waitUi();take(getUiAutomation(),c,"audit-settings-"+theme);
   ui(()->{AlertDialog d=active(app);check(text(decor(d),app.label(R.string.entries_backups))!=null,"backup accessible in settings");check(text(decor(d),app.label(R.string.hp_happy_pills_on_github_208))!=null,"github accessible");View v=action(decor(d),app.label(R.string.entries_reminders));check(v!=null,"reminder link");v.performClick();});
   waitUi();
   ui(()->{AlertDialog d=active(app);check(text(decor(d),app.label(R.string.hp_test_notification_210))!=null,"reminder test retained");d.dismiss();});
   ui(()->{app.openMainTab(2,false);});waitUi();
   ui(()->{scroll(app).scrollTo(0,0);});waitUi();take(getUiAutomation(),c,"audit-cabinet-"+theme);
   ui(()->app.newMedicineForm("QA new medicine",null,null,0));waitUi();
   AtomicReference<AlertDialog> stock=new AtomicReference<>();
   ui(()->{stock.set((AlertDialog)get(app,"stockDialog"));
    for(int key:new int[]{DialogInterface.BUTTON_POSITIVE,DialogInterface.BUTTON_NEGATIVE}){
      Button b=stock.get().getButton(key);check(b!=null&&b.isShown(),"editor action visible");
      check(b.getLayout()!=null,"editor action laid out");
      for(int line=0;line<b.getLayout().getLineCount();line++)check(b.getLayout().getEllipsisCount(line)==0,"action label not ellipsized");
      check(b.getLayout().getHeight()<=b.getHeight(),"action label not clipped vertically");
    }
    View v=action(decor(stock.get()),app.label(R.string.redesign_appearance_details));check(v!=null,"appearance disclosure exists");v.performClick();});
   waitUi();take(getUiAutomation(),c,"audit-form-"+theme);
   ui(()->{check(stock.get().isShowing(),"stock editor stays visible");stock.get().dismiss();check(Main.stocks(app).length()==18,"cancelling editor preserves inventory");});
   log.append("PASS settings, stock editor, full action labels, disclosure, no inventory mutation\n");
   ui(app::finish);
  }catch(Throwable failure){failures++;log.append("FAIL ").append(android.util.Log.getStackTraceString(failure)).append('\n');}
  out.putString("stream",log.toString());out.putInt("failures",failures);finish(failures==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,out);
 }
}
