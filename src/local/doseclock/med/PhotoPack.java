package local.doseclock.med;

import java.util.LinkedHashSet;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.Collections;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PhotoPack {
 private static final String AMOUNT="[1-9]\\d{0,4}(?:[.,]\\d{1,3})?|0[.,]\\d{1,3}";
 private static final Pattern NAME=Pattern.compile("(?iu)^(?:наименование|название|product name)\\s*[:=—]\\s*(.{2,100})$");
 private static final Pattern VOLUME=Pattern.compile("(?iu)^(?:масса\\s+нетто|вес\\s+нетто|масса\\s+упаковки|чистый\\s+объ[её]м|объ[её]м\\s+упаковки|net\\s+(?:wt\\.?|weight|volume|contents))\\s*[:=—]?\\s*(("+AMOUNT+")\\s*(?:кг|kg|г|g|мл|ml|л|l))(?!\\p{L})\\s*\\.?$");
 private static final Pattern STRENGTH=Pattern.compile("(?iu)^(?:дозировка|strength)\\s*[:=—]?\\s*(("+AMOUNT+")\\s*(?:мкг|mcg|мг|mg|ме|iu|%)(?!\\p{L})(?:\\s*/\\s*(?:(?:"+AMOUNT+")\\s*)?(?:мл|ml|г|g))?)\\s*\\.?$");
 private static final Pattern SACHET=Pattern.compile("(?iu)(?<![\\p{L}\\p{N}.,/\\-])([1-9]\\d{0,3})[ \\t]+(?:саше|sachets?)(?!\\p{L})");
 final String[] lines,fields;final int count;final Set<Integer> quantities;
 PhotoPack(String[] lines,String[] fields,Set<Integer> qty){
  this.lines=lines;this.fields=fields;quantities=Collections.unmodifiableSet(new LinkedHashSet<>(qty));count=qty.size()==1?qty.iterator().next():-1;
 }
 static String cleanTitle(String raw){
  if(raw==null)return "";
  String s=raw.trim().replaceAll("[\\p{Z}\\s]+"," ").replaceAll("^[«“\\x22®]+|[»”\\x22®]+$","").trim();
  if(s.length()<4||s.length()>48||!s.matches("^[\\p{L}][\\p{L}\\p{M}’' -]*[\\p{L}]$"))return "";
  String low=s.toLowerCase(Locale.ROOT);
  if(low.matches(".*(?:способству|очищени|источник|снижени|волокон|применени|хранени|support|ingredients|dietary|capsules|tablets|supplement|servings?|способ |капсул|таблет|годен|партия|нетто).*"))return "";
  if(low.split("[ -]+").length>3)return "";
  if(s.matches(".*[А-Яа-яЁё].*")&&s.matches(".*[A-Za-z].*"))return "";
  return s;
 }
 static PhotoPack parse(String ocr){
  String text=ocr==null?"":ocr.substring(0,Math.min(ocr.length(),6000));
  Set<String> choices=new LinkedHashSet<>(),names=new LinkedHashSet<>(),volumes=new LinkedHashSet<>(),strengths=new LinkedHashSet<>();
  StringBuilder visible=new StringBuilder();Set<Integer> qty=new LinkedHashSet<>();
  for(String raw:text.split("\\R")){
   String line=raw.replaceAll("[\\p{Z}\\s]+"," ").trim();
   if(line.length()<2||line.length()>110)continue;
   visible.append(line).append('\n');
   if(choices.size()<12&&!cleanTitle(line).isEmpty())choices.add(cleanTitle(line));
   capture(NAME,line,names);capture(VOLUME,line,volumes);capture(STRENGTH,line,strengths);
   Matcher sachet=SACHET.matcher(line);while(sachet.find())qty.add(Integer.parseInt(sachet.group(1)));
  }
  qty.addAll(packCandidates(visible.toString()));
  return new PhotoPack(choices.toArray(new String[0]),new String[]{unique(names),unique(strengths),"","",unique(volumes)},qty);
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
 private static void capture(Pattern p,String line,Set<String> out){Matcher m=p.matcher(line);if(m.matches())out.add(m.group(1));}
 private static String unique(Set<String> values){return values.size()==1?values.iterator().next():"";}
 boolean hasFields(){return count>0||!fields[0].isEmpty()||!fields[1].isEmpty()||!fields[4].isEmpty();}
}