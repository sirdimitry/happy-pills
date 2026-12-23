package local.doseclock.med;

import java.time.*;
import java.util.*;
import org.json.*;

public final class QuickIntakeTest {
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("PASS "+name);}
 public static void main(String[] args)throws Exception{
  LocalDateTime now=LocalDateTime.parse("2026-12-21T09:10");
  JSONObject med=new JSONObject().put("name","Test tablet");
  JSONArray plan=new JSONArray().put(new JSONObject().put("id",123456));
  JSONObject row=Main.quickIntakeRow(plan,med,1,StockMeasure.PCS,"1 pcs",now,123456);
  check(row.getInt("id")==123457,"new mark does not overwrite an existing dose");
  check(Main.archived(row)&&!row.getBoolean("on"),"no reminder");
  check(Main.applies(row,now.toLocalDate())&&!Main.applies(row,now.toLocalDate().plusDays(1)),"no recurrence");
  check(Main.quickIntake(row)&&row.getInt("quick_qty")==1&&row.getString("quick_unit").equals("pcs"),"exact cabinet quantity");
  Map<String,Object> marks=new HashMap<>();
  marks.put(Main.mark(row.getInt("id"),now.toLocalDate()),true);
  JSONArray history=Main.clearPlanRows(plan.put(row),marks);
  check(history.length()==1&&Main.quickIntake(history.getJSONObject(0)),"clearing course preserves one-off history");
  Main.Batch live=new Main.Batch(new JSONObject().put("q",4).put("from","2026-12-01T10:00:00"));
  Main.Batch expired=new Main.Batch(new JSONObject().put("q",10).put("from","2026-12-01T10:00:00").put("pack_expiry","2026-12-20"));
  List<Main.Batch> stock=Arrays.asList(expired,live);
  check(Main.spend(stock,new Main.Slot(row.getInt("id"),1,now))&&live.q==3&&expired.q==10,"one confirmed dose only uses valid stock");
  check(!Main.spend(stock,new Main.Slot(7,4,now))&&live.q==3,"overspend does not change stock");
  JSONObject liquid=Main.quickIntakeRow(plan,med,2500,StockMeasure.ML,"2.5 ml",now,555555);
  check(liquid.optInt("quick_qty")==2500&&liquid.optString("quick_unit").equals("ml"),"fractional volume is retained exactly");
 }
}