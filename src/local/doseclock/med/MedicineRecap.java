package local.doseclock.med;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;

/**
 * Local, side-effect-free statistics. Snapshots represent acknowledged intake events,
 * not future schedule rows or reconstructed stock. Amount is an ordinary decimal
 * (e.g. "2.5" ml), never StockMeasure's internal thousandths.
 */
final class MedicineRecap {
 static final String UNKNOWN="unknown";
 private static final Set<String> UNITS=Collections.unmodifiableSet(new HashSet<>(Arrays.asList("pcs","ml","g","doses","drops")));
 private static final Pattern MARK=Pattern.compile("^taken_([0-9]{1,10})_([0-9]{4}-[0-9]{2}-[0-9]{2})$");
 private static final Pattern DECIMAL=Pattern.compile("^[0-9]{1,14}(?:\\.[0-9]{1,6})?$");
 private static final BigDecimal ZERO=BigDecimal.ZERO;

 static String clean(String value){return value==null?"":value.trim().replaceAll("\\s+"," ");}
 private static String key(String value){return clean(value).toLowerCase(Locale.ROOT);}
 private static LocalDate day(String value){try{return LocalDate.parse(value);}catch(RuntimeException invalid){return null;}}
 private static String text(JSONObject value,String name){return value==null||value.isNull(name)?"":clean(value.optString(name,""));}
 private static BigDecimal number(String value,boolean allowZero){
  if(value==null||!DECIMAL.matcher(value).matches())return null;
  try {BigDecimal n=new BigDecimal(value);return n.signum()>0||allowZero&&n.signum()==0?n.stripTrailingZeros():null;}
  catch(NumberFormatException invalid){return null;}
 }
 static String normalizeForm(String raw){
  String s=key(raw);
  if(s.isEmpty()||Arrays.asList("unknown","unspecified","not specified","неизвестно","не указано","не задано").contains(s))return UNKNOWN;
  if(Arrays.asList("tablet","tablets","pill","pills","таблетка","таблетки","таблеток","таб.").contains(s))return "tablet";
  if(Arrays.asList("capsule","capsules","капсула","капсулы","капсул","капс.").contains(s))return "capsule";
  if(Arrays.asList("sachet","sachets","саше","пакетик","пакетики").contains(s))return "sachet";
  if(Arrays.asList("syrup","syrups","сироп","сиропы").contains(s))return "syrup";
  if(Arrays.asList("suspension","suspensions","суспензия","суспензии").contains(s))return "suspension";
  if(Arrays.asList("powder","powders","порошок","порошки").contains(s))return "powder";
  if(Arrays.asList("drop","drops","капли","капля","капель").contains(s))return "drops";
  if(Arrays.asList("injection","injections","shot","shots","инъекция","инъекции","инъекций","укол","уколы").contains(s))return "injection";
  if(Arrays.asList("liquid","solution","oral solution","жидкость","раствор").contains(s))return "liquid";
  if(Arrays.asList("other","другое","прочее").contains(s))return "other";
  return UNKNOWN; // unrecognized input is not the explicit "other" choice
 }
 static String normalizeCategory(String raw){
  String s=key(raw);
  if(s.isEmpty()||Arrays.asList("unknown","unspecified","not specified","неизвестно","не указано","не задано").contains(s))return UNKNOWN;
  if(Arrays.asList("antihistamine","antihistamines","anti-histamine","антигистаминный","антигистаминные","антигистаминные препараты").contains(s))return "antihistamine";
  if(Arrays.asList("allergy","allergies","противоаллергические","от аллергии","аллергия").contains(s))return "allergy";
  if(Arrays.asList("antibiotic","antibiotics","антибиотик","антибиотики").contains(s))return "antibiotic";
  if(Arrays.asList("analgesic","analgesics","painkiller","painkillers","обезболивающее","обезболивающие","анальгетики","pain_fever","от боли и жара").contains(s))return "pain_fever";
  if(Arrays.asList("supplement","dietary supplement","бад","биологически активная добавка").contains(s))return "supplement";
  if(Arrays.asList("vitamin","vitamins","витамин","витамины","vitamins_supplements","витамины и добавки").contains(s))return "vitamins_supplements";
  if(Arrays.asList("cardiovascular","cardiac","heart","сердечно-сосудистые","кардиологические").contains(s))return "cardiovascular";
  if(Arrays.asList("gastrointestinal","digestive","gastro","жкт","гастроэнтерологические").contains(s))return "digestive";
  if(Arrays.asList("antiviral","antivirals","противовирусные").contains(s))return "antiviral";
  if(Arrays.asList("antifungal","antifungals","противогрибковые").contains(s))return "antifungal";
  if(Arrays.asList("respiratory","дыхательные","дыхательная система").contains(s))return "respiratory";
  if(Arrays.asList("skin","кожа","дерматологические").contains(s))return "skin";
  if(Arrays.asList("hormones","hormonal","гормоны","гормональные").contains(s))return "hormones";
  if(Arrays.asList("other","другое","прочее").contains(s))return "other";
  return UNKNOWN; // only the canonical choices are meaningful
 }
 static String normalizeColor(String raw){
  String s=key(raw);
  if(s.isEmpty()||Arrays.asList("unknown","unspecified","not specified","неизвестно","не указано").contains(s))return UNKNOWN;
  return Arrays.asList("white","gray","black","red","purple","pink","green","yellow","orange","brown","blue","turquoise","beige","cream","raspberry","clear","multicolor").contains(s)?s:UNKNOWN;
 }
 static String shapeClass(int shape){
  if(shape==1||shape==5||shape==6)return "round";
  if(shape==2||shape==4||shape==7||shape==8)return "oval"; // including large rounded oval
  return UNKNOWN; // 0 unspecified, 3 capsule icon is not a tablet shape
 }
 static String normalizeCurrency(String raw){
  String value=clean(raw).toUpperCase(Locale.ROOT);
  if(!value.matches("[A-Z]{3}")||"XXX".equals(value)||"XTS".equals(value))return "";
  try{Currency.getInstance(value);return value;}catch(IllegalArgumentException invalid){return "";}
 }

 // Typed input also makes the arithmetic independently testable without Android.
 static final class Intake {
  final String id,name,form,color,category,unit;
  final int shape;
  final LocalDate date;
  final BigDecimal amount;
  final boolean legacy;
  Intake(String id,LocalDate date,String name,String form,int shape,String color,String category,String amount,String unit,boolean legacy){
   this.id=clean(id);this.date=date;this.name=clean(name);
   this.form=normalizeForm(form);this.shape=shape;
   this.color=normalizeColor(color);this.category=normalizeCategory(category);this.legacy=legacy;
   String u=key(unit);BigDecimal q=number(clean(amount),false);
   this.unit=UNITS.contains(u)&&q!=null?u:"";this.amount=this.unit.isEmpty()?null:q;
  }
  static Intake fromJson(JSONObject row){
   if(row==null)return null;
   return new Intake(text(row,"key"),day(text(row,"date")),text(row,"name"),text(row,"form"),
    row.optInt("shape",0),text(row,"color"),text(row,"category"),text(row,"amount"),text(row,"unit"),row.optBoolean("legacy",false));
  }
  boolean valid(){return !id.isEmpty()&&date!=null&&!name.isEmpty();}
 }
 static final class Purchase {
  final String id,name,currency;
  final LocalDate date;
  final BigDecimal amount;
  Purchase(String id,LocalDate date,String name,String amount,String currency){
   this.id=clean(id);this.date=date;this.name=clean(name);this.amount=number(clean(amount),true);this.currency=normalizeCurrency(currency);
  }
  static Purchase fromJson(JSONObject row){
   return row==null?null:new Purchase(text(row,"id"),day(text(row,"date")),text(row,"name"),text(row,"amount"),text(row,"currency"));
  }
  boolean valid(){return !id.isEmpty()&&date!=null&&amount!=null&&!currency.isEmpty();}
 }

 static final class Tally {
  final int intakes,unknownAmountIntakes;
  final Map<String,BigDecimal> amounts;
  final Set<String> medicineNames;
  private Tally(MutableTally m){
   intakes=m.intakes;unknownAmountIntakes=m.unknownAmountIntakes;
   amounts=Collections.unmodifiableMap(new LinkedHashMap<>(m.amounts));
   medicineNames=Collections.unmodifiableSet(new LinkedHashSet<>(m.medicines.values()));
  }
  BigDecimal amount(String unit){return amounts.getOrDefault(unit,ZERO);}
  int distinctMedicines(){return medicineNames.size();}
 }
 private static class MutableTally {
  int intakes,unknownAmountIntakes;
  final Map<String,BigDecimal> amounts=new LinkedHashMap<>();
  final Map<String,String> medicines=new LinkedHashMap<>();
  void accept(Intake i){
   intakes++;
   medicines.putIfAbsent(key(i.name),i.name);
   if(i.amount==null)unknownAmountIntakes++;else amounts.merge(i.unit,i.amount,BigDecimal::add);
  }
  void addName(String name){if(!clean(name).isEmpty())medicines.putIfAbsent(key(name),clean(name));}
 }
 static final class Period {
  final int intakes,unknownQuantityIntakes,legacyIntakes,purchases;
  final BigDecimal tabletUnits,roundTablets,ovalTablets,otherTablets,unknownShapeTablets,capsuleUnits;
  final Map<String,Tally> forms,categories,medicines,colors;
  final Map<String,BigDecimal> spending;
  final Set<String> medicineNames;
  private Period(MutablePeriod p){
   intakes=p.all.intakes;unknownQuantityIntakes=p.all.unknownAmountIntakes;legacyIntakes=p.legacyIntakes;purchases=p.purchases;
   tabletUnits=p.tabletUnits;roundTablets=p.roundTablets;ovalTablets=p.ovalTablets;otherTablets=p.otherTablets;
   unknownShapeTablets=p.unknownShapeTablets;capsuleUnits=p.capsuleUnits;
   forms=freeze(p.forms,null);categories=freeze(p.categories,null);medicines=freeze(p.medicines,p.all.medicines);colors=freeze(p.colors,null);
   spending=Collections.unmodifiableMap(new TreeMap<>(p.spending));
   medicineNames=Collections.unmodifiableSet(new LinkedHashSet<>(p.all.medicines.values()));
  }
  int distinctMedicines(){return medicineNames.size();}
  Tally form(String form){Tally t=forms.get(form);return t==null?new Tally(new MutableTally()):t;}
  Tally category(String category){Tally t=categories.get(category);return t==null?new Tally(new MutableTally()):t;}
  BigDecimal spent(String currency){return spending.getOrDefault(currency,ZERO);}
 }
 private static Map<String,Tally> freeze(Map<String,MutableTally> source,Map<String,String> display){
  Map<String,Tally> result=new LinkedHashMap<>();
  for(Map.Entry<String,MutableTally> e:source.entrySet())result.put(display==null?e.getKey():display.getOrDefault(e.getKey(),e.getKey()),new Tally(e.getValue()));
  return Collections.unmodifiableMap(result);
 }
 private static final class MutablePeriod {
  int legacyIntakes,purchases;
  BigDecimal tabletUnits=ZERO,roundTablets=ZERO,ovalTablets=ZERO,otherTablets=ZERO,unknownShapeTablets=ZERO,capsuleUnits=ZERO;
  final MutableTally all=new MutableTally();
  final Map<String,MutableTally> forms=new LinkedHashMap<>(),categories=new LinkedHashMap<>(),medicines=new LinkedHashMap<>(),colors=new LinkedHashMap<>();
  final Map<String,BigDecimal> spending=new TreeMap<>();
  void accept(Intake i){
   all.accept(i);if(i.legacy)legacyIntakes++;
   forms.computeIfAbsent(i.form,k->new MutableTally()).accept(i);
   categories.computeIfAbsent(i.category,k->new MutableTally()).accept(i);
   medicines.computeIfAbsent(key(i.name),k->new MutableTally()).accept(i);
   if("tablet".equals(i.form)||"capsule".equals(i.form))colors.computeIfAbsent(i.color,k->new MutableTally()).accept(i);
   if(i.amount==null||!"pcs".equals(i.unit))return; // do not infer tablets/capsules from ml or unspecified count
   if("tablet".equals(i.form)){
    tabletUnits=tabletUnits.add(i.amount);
    switch(shapeClass(i.shape)){
     case "round":roundTablets=roundTablets.add(i.amount);break;
     case "oval":ovalTablets=ovalTablets.add(i.amount);break;
     case "other":otherTablets=otherTablets.add(i.amount);break;
     default:unknownShapeTablets=unknownShapeTablets.add(i.amount);
    }
   }else if("capsule".equals(i.form))capsuleUnits=capsuleUnits.add(i.amount);
  }
  void accept(Purchase p){purchases++;spending.merge(p.currency,p.amount,BigDecimal::add);}
 }
 static final class Summary {
  final int year;
  final Period total;
  final List<Period> months; // zero-indexed Jan-Dec; month(1..12) convenience.
  private Summary(int year,MutablePeriod total,MutablePeriod[] month){
   this.year=year;this.total=new Period(total);
   List<Period> list=new ArrayList<>(12);for(MutablePeriod m:month)list.add(new Period(m));
   months=Collections.unmodifiableList(list);
  }
  Period month(int oneBased){if(oneBased<1||oneBased>12)throw new IllegalArgumentException("month");return months.get(oneBased-1);}
 }
 static Summary summarize(int year,LocalDate through,JSONArray snapshots,JSONArray purchases){
  List<Intake> intakeList=new ArrayList<>();
  List<Purchase> purchaseList=new ArrayList<>();
  if(snapshots!=null)for(int j=0;j<snapshots.length();j++)intakeList.add(Intake.fromJson(snapshots.optJSONObject(j)));
  if(purchases!=null)for(int j=0;j<purchases.length();j++)purchaseList.add(Purchase.fromJson(purchases.optJSONObject(j)));
  return summarizeTyped(year,through,intakeList,purchaseList);
 }
 static Summary summarizeTyped(int year,LocalDate through,Collection<Intake> snapshots,Collection<Purchase> purchases){
  if(through==null)throw new IllegalArgumentException("through");
  MutablePeriod total=new MutablePeriod();MutablePeriod[] months=new MutablePeriod[12];
  for(int j=0;j<12;j++)months[j]=new MutablePeriod();
  Map<String,Intake> unique=new LinkedHashMap<>();
  if(snapshots!=null)for(Intake i:snapshots){
   if(i==null||!i.valid())continue;
   Intake before=unique.get(i.id);
   if(before==null||before.legacy&&!i.legacy)unique.put(i.id,i);
  }
  for(Intake i:unique.values())if(i.date.getYear()==year&&!i.date.isAfter(through)){
   total.accept(i);months[i.date.getMonthValue()-1].accept(i);
  }
  Map<String,Purchase> bought=new LinkedHashMap<>();
  if(purchases!=null)for(Purchase p:purchases)if(p!=null&&p.valid())bought.putIfAbsent(p.id,p);
  for(Purchase p:bought.values())if(p.date.getYear()==year&&!p.date.isAfter(through)){
   total.accept(p);months[p.date.getMonthValue()-1].accept(p);
  }
  return new Summary(year,total,months);
 }

 /** Conservative fallback: true legacy marks with identifiable rows only. Never infer
  * a historical dose from today's mutable row or cabinet. An explicitly saved
  * archived quick_qty/quick_unit is the sole quantity exception. */
 static JSONArray legacySnapshots(JSONArray rows,Map<String,?> marks,JSONArray existing) throws JSONException {
  JSONArray result=new JSONArray();Set<String> seen=new HashSet<>();
  Map<String,JSONObject> byKey=new LinkedHashMap<>();
  if(existing!=null)for(int j=0;j<existing.length();j++){
   JSONObject o=existing.optJSONObject(j);Intake intake=Intake.fromJson(o);
   if(intake!=null&&intake.valid()){
    JSONObject before=byKey.get(intake.id);
    // The true mark ledger is authoritative for supplied taken_* snapshots.
    if(MARK.matcher(intake.id).matches()&&marks!=null&&!Boolean.TRUE.equals(marks.get(intake.id)))continue;
    if(before==null||before.optBoolean("legacy")&&!intake.legacy)byKey.put(intake.id,o);
   }
  }
  for(Map.Entry<String,JSONObject> e:byKey.entrySet()){seen.add(e.getKey());result.put(new JSONObject(e.getValue().toString()));}
  if(rows==null||marks==null)return result;
  Map<Integer,JSONObject> byId=new HashMap<>();Set<Integer> ambiguous=new HashSet<>();
  for(int j=0;j<rows.length();j++){
   JSONObject o=rows.optJSONObject(j);
   if(o==null||!o.has("id"))continue;
   int id=o.optInt("id",-1);if(id<0)continue;
   if(byId.putIfAbsent(id,o)!=null)ambiguous.add(id);
  }
  for(Map.Entry<String,?> e:marks.entrySet()){
   if(!Boolean.TRUE.equals(e.getValue())||seen.contains(e.getKey()))continue;
   Matcher match=MARK.matcher(e.getKey());if(!match.matches())continue;
   int id;try{id=Integer.parseInt(match.group(1));}catch(NumberFormatException invalid){continue;}
   LocalDate date=day(match.group(2));JSONObject row=byId.get(id);
   if(date==null||row==null||ambiguous.contains(id)||text(row,"name").isEmpty())continue;
   String amount="",unit="";
   String quick=text(row,"quick_unit");int qty=row.optInt("quick_qty",-1);
   if(UNITS.contains(quick)&&qty>0&&qty<=("ml".equals(quick)||"g".equals(quick)?5000000:100000)){
    unit=quick;amount=("ml".equals(quick)||"g".equals(quick)?BigDecimal.valueOf(qty,3):BigDecimal.valueOf(qty)).stripTrailingZeros().toPlainString();
   }
   result.put(new JSONObject().put("key",e.getKey()).put("date",date.toString()).put("name",text(row,"name"))
    .put("form",UNKNOWN).put("shape",0).put("color",UNKNOWN).put("category",UNKNOWN).put("amount",amount).put("unit",unit).put("legacy",true));
   seen.add(e.getKey());
  }
  return result;
 }
 private MedicineRecap(){}
}
