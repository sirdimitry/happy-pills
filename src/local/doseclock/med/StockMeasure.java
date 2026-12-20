package local.doseclock.med;

import java.util.Locale;
import java.math.BigDecimal;
import java.util.regex.*;

final class StockMeasure {
 static final String PCS="pcs", ML="ml", GRAM="g", DOSES="doses", DROPS="drops", MIXED="mixed";
 private static final String NUM="[0-9]{1,5}(?:[.,][0-9]{1,3})?";
 private static final String ML_UNIT="(?:мл|ml|millilit(?:er|re)s?)",G_UNIT="(?:г|g|grams?)",DOSE_UNIT="(?:доз(?:а|ы)?|doses?|нажати(?:е|я|й)|sprays?|puffs?)",DROP_UNIT="(?:кап(?:ля|ли|ель)|drops?)";
 private static final Pattern ML_AMOUNT=amount(ML_UNIT),G_AMOUNT=amount(G_UNIT),DOSE_AMOUNT=amount(DOSE_UNIT),DROP_AMOUNT=amount(DROP_UNIT);
 private static Pattern amount(String unit){return Pattern.compile("^\\s*("+NUM+")\\s*"+unit+"\\.?\\s*$",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);}
 static String detect(String size,String form){return detect(size,form,"");}
 static String detect(String size,String form,String packageDescription){
  String f=form.toLowerCase(Locale.ROOT),p=packageDescription.toLowerCase(Locale.ROOT);
  if(f.startsWith("таблет")||f.startsWith("капсул")||f.startsWith("суппозитор")||f.startsWith("пластыр")||
     f.startsWith("tablets")||f.startsWith("capsules"))return PCS;
  if(p.matches(".*(?:ампул|шприц|саше|пакетик|unit-dose|ampoul|syringe|sachet).*"))return PCS;
  if(f.contains("лиофилизат")||f.contains("для приготовления")||f.contains("инъекц")||f.contains("внутривен")||f.contains("внутримышеч")||f.contains("подкожн")||f.contains("инфуз")||f.contains("газ медицинск"))return PCS;
  if((f.contains("аэрозол")||f.contains("спрей")||f.contains("ингаляц")||f.contains("spray")||f.contains("inhal"))&&f.contains("дозирован"))return DOSES;
  if(ML_AMOUNT.matcher(size).matches())return ML;
  if(G_AMOUNT.matcher(size).matches())return GRAM;
  if(DOSE_AMOUNT.matcher(size).matches())return DOSES;
  if(DROP_AMOUNT.matcher(size).matches())return DROPS;
  if(f.contains("крем")||f.contains("мазь")||f.contains("паста")||f.contains("гель")||f.contains("ointment")||f.contains("cream"))return GRAM;
  String s=form.toLowerCase(Locale.ROOT);
  if(s.contains("капл")||s.contains("суспенз")||s.contains("сироп")||s.contains("эмульс")||s.contains("раствор")||
     s.contains("drops")||s.contains("suspension")||s.contains("syrup")||s.contains("solution")||s.contains("emulsion"))return ML;
  return PCS;
 }
 static int read(String text,String unit){
  String s=text.trim();
  if(!s.matches(PCS.equals(unit)||DOSES.equals(unit)||DROPS.equals(unit)?"[0-9]{1,6}":NUM))return -1;
  try {
   int n=new BigDecimal(s.replace(',','.')).movePointRight(scaled(unit)?3:0).intValueExact();
   return n<=max(unit)?n:-1;
  }catch(ArithmeticException|NumberFormatException invalid){return -1;}
 }
 static boolean measured(String unit){return ML.equals(unit)||GRAM.equals(unit)||DOSES.equals(unit)||DROPS.equals(unit);}
 static boolean scaled(String unit){return ML.equals(unit)||GRAM.equals(unit);}
 static int max(String unit){return scaled(unit)?5000000:100000;}
 static int explicit(String text,String unit){
  Pattern p=ML.equals(unit)?ML_AMOUNT:GRAM.equals(unit)?G_AMOUNT:DOSES.equals(unit)?DOSE_AMOUNT:DROPS.equals(unit)?DROP_AMOUNT:null;
  if(p==null)return -1;
  Matcher m=p.matcher(text);
  return m.matches()?read(m.group(1),unit):-1;
 }
 static String input(long n,String unit){
  if(n<0)return "";
  return scaled(unit)?BigDecimal.valueOf(n,3).stripTrailingZeros().toPlainString():Long.toString(n);
 }
 static int measureToMl(String count,int mlPerMeasureMilli){
  int factor=read(count,ML);
  if(factor<=0||mlPerMeasureMilli<=0)return -1;
  long thousandths=(long)factor*mlPerMeasureMilli;
  if(thousandths%1000!=0)return -1;
  long mlMilli=thousandths/1000;
  return mlMilli<=max(ML)?(int)mlMilli:-1;
 }
 static int remaining(int full,int times,int dose){
  if(full<=0||times<0||dose<=0)return -1;
  long used=(long)times*dose;return used<=full?(int)(full-used):-1;
 }
 static int estimateDrops(int volumeMilli,int dropsPerMlMilli){
  if(volumeMilli<=0||dropsPerMlMilli<=0)return -1;
  long n=(long)volumeMilli*dropsPerMlMilli/1000000;
  return n>0&&n<=max(DROPS)?(int)n:-1;
 }
 private StockMeasure(){}
}
