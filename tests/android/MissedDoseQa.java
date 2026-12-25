package local.doseclock.med;
import android.app.*;
import android.content.*;
import android.os.*;
import java.time.*;
import java.util.concurrent.atomic.*;
import org.json.*;
public final class MissedDoseQa extends Instrumentation{
 @Override public void onCreate(Bundle b){super.onCreate(b);start();}
 static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);System.out.println("PASS "+label);}
 static int remaining(Context c,JSONObject stock,LocalDateTime now)throws Exception{
  java.util.List<Main.Batch> b=Main.actualStock(c,stock,now);if(b.size()!=1)throw new AssertionError("synthetic pack count");return b.get(0).q;
 }
 @Override public void onStart(){
  Bundle out=new Bundle();StringBuilder log=new StringBuilder();int code=0;Context c=getTargetContext();
  try{
   if(!c.getPackageName().equals("local.doseclock.med.next.qamotion"))throw new SecurityException("QA package only");
   LocalDate today=LocalDate.now(),yesterday=today.minusDays(1);int id=994001;
   JSONObject row=Main.item(id,"QA tablet","1 tablet","08:00",yesterday.toString(),"",true,1,"Synthetic only");
   JSONObject stock=Main.stockData(0,30,30,"","",true).put("name","QA tablet").put("from",yesterday.minusDays(1).atStartOfDay().toString()).put("pack",30);
   Main.prefs(c).edit().clear().putString("rows",new JSONArray().put(row).toString()).putString("stock_public_v1",new JSONArray().put(stock).toString()).putBoolean("delivery_enabled",false).putString("ui_language","ru").commit();
   check(Main.applies(row,yesterday)&&Main.applies(row,today),"separate scheduled days");
   check(remaining(c,stock,yesterday.atTime(23,59))==30,"unconfirmed yesterday at 23:59: 30 tablets");
   check(remaining(c,stock,today.atTime(0,1))==30,"unconfirmed yesterday after midnight: 30 tablets");
   check(!Main.prefs(c).getBoolean(Main.mark(id,yesterday),false)&&!Main.prefs(c).getBoolean(Main.mark(id,today),false),"no automatic marks");
   check(!Main.mark(id,yesterday).equals(Main.mark(id,today)),"separate date-specific marks");
   Main.prefs(c).edit().putBoolean(Main.mark(id,today),true).commit();
   check(remaining(c,stock,today.atTime(10,0))==29,"only confirmed today's intake consumes one");
   Main.prefs(c).edit().putBoolean(Main.mark(id,yesterday),true).commit();
   check(remaining(c,stock,today.atTime(10,0))==28,"explicit late confirmation of yesterday consumes one");
   Main.prefs(c).edit().remove(Main.mark(id,yesterday)).commit();
   check(remaining(c,stock,today.atTime(10,0))==29,"undo restores yesterday's tablet");
   Main.prefs(c).edit().remove(Main.mark(id,today)).commit();
   check(remaining(c,stock,today.atTime(10,0))==30,"no confirmations means original stock");
   Main app=(Main)startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(c,"local.doseclock.med.Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   AtomicReference<Throwable> fail=new AtomicReference<>(); runOnMainSync(()->{try{
    check(app.daily(yesterday).size()==1&&app.daily(today).size()==1,"yesterday and today both separately visible");
    check(Main.prefs(c).getBoolean(Main.mark(id,yesterday),false)==false,"yesterday not recorded as taken");
    app.finish();
   }catch(Throwable e){fail.set(e);}});if(fail.get()!=null)throw new AssertionError(fail.get());
   log.append("PASS: missed dose persists on yesterday; independent today; 30 -> 30 across midnight; 29 only with confirmation; undo restores.");
  }catch(Throwable e){code=1;log.append("FAIL "+e.getClass().getSimpleName()+": "+e.getMessage());}
  finally{if(c.getPackageName().equals("local.doseclock.med.next.qamotion"))Main.prefs(c).edit().clear().commit();}
  out.putString("stream",log.toString());finish(code==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,out);
 }
}
