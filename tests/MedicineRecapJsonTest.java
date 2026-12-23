package local.doseclock.med;

import java.time.LocalDate;
import java.math.BigDecimal;
import java.util.*;
import org.json.*;

public final class MedicineRecapJsonTest {
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);System.out.println("PASS "+name);}
 public static void main(String[] args)throws Exception{
  JSONArray rows=new JSONArray()
   .put(new JSONObject().put("id",1).put("name","Tablet historical").put("dose","3 tablets").put("shape",1).put("med_form","tablet").put("med_category","antibiotic"))
   .put(new JSONObject().put("id",2).put("name","Quick historical").put("quick_qty",2500).put("quick_unit","ml").put("dose","2.5 ml"))
   .put(new JSONObject().put("id",3).put("name","Deleted mark"))
   .put(new JSONObject().put("id",4).put("name","Ambiguous A"))
   .put(new JSONObject().put("id",4).put("name","Ambiguous B"));
  Map<String,Object> marks=new LinkedHashMap<>();
  marks.put("taken_1_2026-01-03",true);marks.put("taken_2_2026-02-20",true);marks.put("taken_3_2026-02-21",false);
  marks.put("taken_4_2026-02-22",true);marks.put("taken_999_2026-02-22",true);marks.put("taken_2_2026-02-31",true);
  JSONArray existing=new JSONArray()
   .put(new JSONObject().put("key","taken_3_2026-02-21").put("date","2026-02-21").put("name","Deleted mark").put("form","tablet"))
   .put(new JSONObject().put("key","taken_1_2026-01-03").put("date","2026-01-03").put("name","Tablet historical").put("form","tablet")
    .put("shape",6).put("amount","1.5").put("unit","pcs").put("color","white").put("category","antibiotics"))
   .put(new JSONObject().put("key","taken_1_2026-01-03").put("date","2026-01-03").put("name","Duplicate legacy").put("legacy",true));
  JSONArray snapshots=MedicineRecap.legacySnapshots(rows,marks,existing);
  check(snapshots.length()==2,"true marked legacy and snapshot only; no false/malformed/ambiguous/orphan/duplicate");
  JSONObject quick=snapshots.getJSONObject(1);
  check(quick.optBoolean("legacy")&&quick.optString("amount").equals("2.5")&&quick.optString("unit").equals("ml")
    &&quick.optString("form").equals("unknown"),"explicit legacy quick amount unscaled; form unknown");
  JSONArray purchases=new JSONArray().put(new JSONObject().put("id","one").put("date","2026-02-01").put("name","Synthetic")
    .put("amount","3.25").put("currency","RUB")).put(new JSONObject().put("id","two").put("date","2026-02-02")
    .put("amount","4.25").put("currency","USD")).put(new JSONObject().put("id","bad").put("date","2026-02-02").put("amount","4.25").put("currency",""));
  MedicineRecap.Period recap=MedicineRecap.summarize(2026,LocalDate.parse("2026-12-22"),snapshots,purchases).total;
  check(recap.intakes==2&&recap.legacyIntakes==1,"JSON summary matches two historical events");
  check(recap.roundTablets.compareTo(new BigDecimal("1.5"))==0,"actual immutable snapshot preferred over legacy");
  check(recap.form("unknown").intakes==1&&recap.form("unknown").amount("ml").compareTo(new BigDecimal("2.5"))==0,"known legacy volume with no inferred form");
  check(recap.spending.size()==2&&recap.spent("RUB").compareTo(new BigDecimal("3.25"))==0&&recap.spent("USD").compareTo(new BigDecimal("4.25"))==0,"JSON confirmed expenses kept separate");
  JSONArray onlyLegacy=MedicineRecap.legacySnapshots(rows,marks,new JSONArray());
  MedicineRecap.Period uncertain=MedicineRecap.summarize(2026,LocalDate.parse("2026-12-22"),onlyLegacy,null).total;
  check(uncertain.intakes==2&&uncertain.unknownQuantityIntakes==1&&uncertain.distinctMedicines()==2,"legacy marks names/dates without mutable dose");
 }
}
