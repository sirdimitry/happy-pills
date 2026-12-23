package local.doseclock.med;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

public final class MedicineRecapTest {
 static int count=0;
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);count++;System.out.println("PASS "+name);}
 static void eq(BigDecimal v,String r,String name){check(v.compareTo(new BigDecimal(r))==0,name+" ("+v+")");}
 static MedicineRecap.Intake intake(String id,String date,String name,String form,int shape,String color,String category,String amount,String unit,boolean legacy){
  return new MedicineRecap.Intake(id,LocalDate.parse(date),name,form,shape,color,category,amount,unit,legacy);
 }
 static MedicineRecap.Purchase buy(String id,String date,String price,String currency){
  return new MedicineRecap.Purchase(id,LocalDate.parse(date),"Demo medicine",price,currency);
 }
 public static void main(String[] args) {
  List<MedicineRecap.Intake> records=Arrays.asList(
   intake("1","2026-01-03","Example A","tablet",1,"white","antihistamines","2","pcs",false),
   intake("1","2026-01-03","Example A","tablet",1,"white","antihistamines","2","pcs",false), // duplicate
   intake("2","2026-02-01","example a","таблетки",4,"pink","Антигистаминные","1.5","pcs",false),
   intake("3","2026-02-04","Example B","tablet",7,"unknown","antibiotic","1","pcs",false),
   intake("4","2026-02-05","Example B","tablet",0,"unknown","antibiotic","1","pcs",false),
   intake("5","2026-03-02","Example C","capsule",3,"cream","vitamin","2","pcs",false),
   intake("6","2026-04-03","Example Syrup","syrup",0,"","other","12.5","ml",false),
   intake("7","2026-04-04","Example Drops","drops",0,"","other","7","drops",false),
   intake("8","2026-04-05","Example Injection","injection",0,"","other","","",false), // known event, unknown quantity
   intake("9","2026-04-06","Example Unknown","",0,"","","5","pcs",false), // never counted as tablets
   intake("10","2026-04-07","Cetrin", "",1,"","","","",true), // name never used to guess class
   intake("11","2025-12-31","Out of year","tablet",1,"white","other","5","pcs",false),
   intake("12","2026-12-31","Future","tablet",1,"white","other","7","pcs",false),
   intake("13","2026-04-08","Legacy later exact","",0,"","","","",true),
   intake("13","2026-04-08","Legacy later exact","tablet",5,"white","other","1","pcs",false),
   intake("14","2026-04-09","Example Injection","injection",0,"","other","2.25","ml",false)
  );
  List<MedicineRecap.Purchase> expenses=Arrays.asList(
   buy("p1","2026-01-03","100.10","RUB"), buy("p1","2026-01-03","100.10","RUB"),
   buy("p2","2026-01-04","5.50","USD"),buy("p3","2026-02-01","0.20","RUB"),
   buy("p4","2026-02-02","20","INVALID"),buy("p5","2026-01-01","-10","RUB"),
   buy("p6","2026-12-31","1000","RUB"),buy("p7","2025-01-01","10","RUB"),
   buy("p8","2026-02-09","0","EUR")
  );
  MedicineRecap.Summary s=MedicineRecap.summarizeTyped(2026,LocalDate.parse("2026-12-22"),records,expenses);
  MedicineRecap.Period p=s.total;
  check(p.intakes==12,"unique actual mark count; excludes duplicate/outside-year/future");
  check(p.distinctMedicines()==9,"medicine names casefolded and distinct");
  eq(p.tabletUnits,"6.5","tablet count excludes unknown form/other units");
  eq(p.roundTablets,"3","round shapes");
  eq(p.ovalTablets,"2.5","oval shapes including large rounded oval");
  eq(p.otherTablets,"0","large rounded oval is counted as oval");
  eq(p.unknownShapeTablets,"1","unknown tablet shape");
  eq(p.capsuleUnits,"2","separate capsules");
  eq(p.form("syrup").amount("ml"),"12.5","syrup volume decimal exact");
  eq(p.form("drops").amount("drops"),"7","drops separate unit");
  check(p.form("injection").intakes==2&&p.form("injection").unknownAmountIntakes==1,"injection marks separate from known amounts");
  eq(p.form("injection").amount("ml"),"2.25","injection volume not inferred shot count");
  check(p.form("unknown").intakes==2&&p.unknownQuantityIntakes==2,"unknown data preserved");
  check(p.legacyIntakes==1,"exact snapshot overrides same-ID legacy");
  check(p.category("antihistamine").intakes==2&&p.category("antihistamine").distinctMedicines()==1,"explicit categories normalized");
  check(p.category("unknown").intakes==2,"drug name classification forbidden");
  check(p.colors.get("white").intakes==2,"pill colors tracked separately, intake count");
  check(p.purchases==4&&p.spending.size()==3,"unique confirmed dated purchases/currency");
  eq(p.spent("RUB"),"100.30","RUB decimal exact");
  eq(p.spent("USD"),"5.50","USD remains separate");
  eq(p.spent("EUR"),"0","free purchase recorded");
  eq(s.month(1).spent("RUB"),"100.10","January purchases");
  eq(s.month(2).spent("RUB"),"0.20","February purchases");
  check(s.month(12).intakes==0&&s.months.size()==12,"future day excluded and full calendar");
  check(MedicineRecap.normalizeCurrency("XXX").isEmpty(),"no fake unknown currency");
  check(MedicineRecap.normalizeCategory("gastrointestinal").equals("digestive")&&MedicineRecap.normalizeCategory("analgesic").equals("pain_fever")&&MedicineRecap.normalizeCategory("vitamin").equals("vitamins_supplements"),"category codes match MedicineAppearance");
  check(MedicineRecap.normalizeForm("powder").equals("powder")&&MedicineRecap.normalizeForm("suspension").equals("suspension"),"separate powder and suspension");
  check(MedicineRecap.normalizeCategory("allergy").equals("allergy")&&MedicineRecap.normalizeCategory("antihistamine").equals("antihistamine"),"allergy and antihistamine groups kept distinct");
  check(MedicineRecap.shapeClass(3).equals("unknown"),"capsule icon never interpreted as tablet shape");
  boolean immutable=false;try{p.spending.put("RUB",BigDecimal.ZERO);}catch(UnsupportedOperationException ok){immutable=true;}
  check(immutable,"summary immutable");
  System.out.println("PASS "+count+" assertions");
 }
}
