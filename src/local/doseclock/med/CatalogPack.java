package local.doseclock.med;

import java.util.Locale;
import java.util.regex.*;

final class CatalogPack {
 private static final Pattern TOTAL=Pattern.compile("(?iu)(?:№|\\bN(?:o\\.?|\\b))\\s*([1-9]\\d{0,3})(?!\\d|[.,]\\d)|(?<![\\d.,])([1-9]\\d{0,3})\\s*(?:таблет(?:ок|к[аи])|капсул[аы]?)(?!\\p{L})");
 private static final Pattern VOLUME=Pattern.compile("(?iu)(?:^|[,;]\\s*)([1-9]\\d{0,3}(?:[.,]\\d{1,3})?\\s*(?:мл|г|ml|g))(?:\\s*[,.;)]?\\s*)$");
 static int whole(String s){
  try{if(!s.matches("[1-9]\\d{0,4}(?:[.,]0{1,3})?"))return -1;return Integer.parseInt(s.split("[.,]",2)[0]);}
  catch(RuntimeException invalid){return -1;}
 }
 static boolean isSachet(String[] ref){
  if(ref==null||ref.length<9)return false;
  String f=ref[3].toLowerCase(Locale.ROOT),desc=ref[6].toLowerCase(Locale.ROOT);
  if(f.matches(".*(?:таблет|капсул|tablet|capsul).*"))return false;
  if(f.matches(".*(?:саше|пакетик|sachet).*"))return true;
  return f.matches(".*(?:порош|гель|суспензи|раствор|гранул|powder|gel|suspension|solution|granul).*")&&(desc.matches(".*(?:саше|пакетик|sachet).*")||(ref.length>=10&&ref[9].trim().toLowerCase(Locale.ROOT).matches("саше|пакетик|пакет|sachet|stick")));
 }
 static int count(String[] ref){
  String form=ref[3].toLowerCase(Locale.ROOT);
  if(!form.contains("таблет")&&!form.contains("капсул")){
   Matcher m=Pattern.compile("(?iu)(?<![\\d.,])([1-9]\\d{0,3})\\s*(?:ампул\\p{L}*|шприц\\p{L}*|саше|пакетик\\p{L}*|суппозитор\\p{L}*|пластыр\\p{L}*)(?!\\p{L})").matcher(ref[6]);
   int explicit=-1;
   while(m.find()){int n=Integer.parseInt(m.group(1));if(explicit>0&&n!=explicit)return -1;explicit=n;}
   int outer=whole(ref[7]);return explicit>0&&outer>0&&explicit!=outer?-1:explicit>0?explicit:isSachet(ref)?outer:-1;
  }
  int text=-1;Matcher m=TOTAL.matcher(ref[6]);
  while(m.find()){int n=Integer.parseInt(m.group(1)==null?m.group(2):m.group(1));if(text>0&&text!=n)return -1;text=n;}
  int outer=whole(ref[7]),inner=whole(ref[8]);
  long structured=(outer<1||inner<1)?-1:(long)outer*inner;
  if(structured>100000||(structured>0&&text>0&&text!=structured))return -1;
  return structured>0?(int)structured:text;
 }
 static String volume(String[] ref){
  if(isSachet(ref))return "";
  String f=ref[3].toLowerCase(Locale.ROOT);
  if(f.contains("таблет")||f.contains("капсул"))return "";
  if(ref[6].toLowerCase(Locale.ROOT).matches(".*(?:ампул|шприц|саше|пакетик).*")||whole(ref[7])>1)return "";
  if((f.contains("аэрозол")||f.contains("спрей")||f.contains("ингаляц"))&&f.contains("дозирован")&&whole(ref[7])==1){
   int doses=whole(ref[8]);if(doses>1)return doses+" доз";
  }
  Matcher m=VOLUME.matcher(ref[6]);
  if(!m.find())return "";
  String s=m.group(1);
  // A number followed by grams in a powder label may be strength per sachet.
  return (f.contains("порошок")||f.contains("лиофилизат")||f.contains("для приготовления"))?"":s;
 }
 private CatalogPack(){}
}