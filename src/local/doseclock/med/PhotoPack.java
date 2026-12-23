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
 final String[] lines,fields;final int count;final Set<Integer> quantities;final boolean strengthConflict;
 PhotoPack(String[] lines,String[] fields,Set<Integer> qty){this(lines,fields,qty,false);}
 PhotoPack(String[] lines,String[] fields,Set<Integer> qty,boolean strengthConflict){
  this.lines=lines;this.fields=fields;this.strengthConflict=strengthConflict;
  quantities=Collections.unmodifiableSet(new LinkedHashSet<>(qty));count=qty.size()==1?qty.iterator().next():-1;
 }
 // Only case/spacing equivalence. Never convert mg to mcg, translate units,
 // change decimal values, infer missing denominators or merge partial doses.
 static String strengthKey(String value){return value.toLowerCase(Locale.ROOT).replaceAll("[\\p{Z}\\s]+","");}
 static boolean conflictingStrengths(Set<String> values){
  String key=null;for(String v:values){String k=strengthKey(v);if(k.isEmpty())continue;if(key!=null&&!key.equals(k))return true;key=k;}return false;
 }
 static String uniqueStrength(Set<String> values){return values.isEmpty()||conflictingStrengths(values)?"":values.iterator().next();}

 static String cleanTitle(String raw){
  if(raw==null)return "";
  String s=raw.trim().replaceAll("[\\p{Z}\\s]+"," ").replaceAll("^[«“\\x22®]+|[»”\\x22®]+$","").trim();
  if(s.length()<4||s.length()>48||!s.matches("^[\\p{L}][\\p{L}\\p{M}’' -]*[\\p{L}]$"))return "";
  String low=s.toLowerCase(Locale.ROOT);
  String compact=low.replaceAll("[^\\p{L}]","");
  if(compact.matches("час(?:а|ов)?|hours?|hrs?")||compact.startsWith("оталлерги")||compact.startsWith("противаллерги")||compact.contains("allergyrelief")||compact.startsWith("forallerg")||compact.contains("reddys"))return "";
  if(low.matches(".*(?:способству|очищени|источник|снижени|волокон|применени|хранени|support|ingredients|dietary|capsules|tablets|supplement|servings?|способ |капсул|таблет|годен|партия|нетто).*"))return "";
  if(low.split("[ -]+").length>3)return "";
  if(s.matches(".*[А-Яа-яЁё].*")&&s.matches(".*[A-Za-z].*"))return "";
  return s;
 }
 private static final Pattern LATIN_INLINE=Pattern.compile("(?iu)^([A-Z][A-Z’' -]{2,44}[A-Z])\\s*(?:®|™)?\\s+((?:[1-9]\\d{0,4}(?:[.,]\\d+)?\\s*(?:mg|mcg|g|ml|iu)(?![\\p{L}])|[1-9]\\d{0,3}\\s*(?:tablets?|capsules?|softgels?|sachets?)(?![\\p{L}])).*)$");
 static String titleFromLine(String raw){
  if(raw==null)return "";
  String normal=raw.replaceAll("[\\p{Z}\\s]+"," ").trim();
  Matcher inline=LATIN_INLINE.matcher(normal);
  if(!inline.matches())return cleanTitle(normal);
  String title=cleanTitle(inline.group(1)),low=title.toLowerCase(Locale.ROOT);
  if(low.matches(".*\\b(?:contains?|each|take|dose|serving|net|weight|strength|lot|batch|expiry|ingredients?|adults?|children|daily)\\b.*")||low.matches("extra|relief"))return "";
  return title;
 }
 static boolean latinTitle(String input){
  String t=cleanTitle(input);
  return t.matches("(?i)[a-z][a-z '’-]{2,45}[a-z]")&&java.util.Arrays.stream(t.split("[ -]+")).anyMatch(w->w.length()>=3);
 }
 static PhotoPack mergeLanguages(PhotoPack primary,PhotoPack secondary,PhotoPack latin){
  java.util.LinkedHashMap<String,String> names=new java.util.LinkedHashMap<>();
  Set<Integer> qty=new LinkedHashSet<>();
  String[] fields=new String[5];java.util.Arrays.fill(fields,"");
  for(PhotoPack p:new PhotoPack[]{primary,secondary}){
   if(p==null)continue;qty.addAll(p.quantities);
   for(int i=1;i<fields.length;i++){
    String f=p.fields[i];if(f.isEmpty())continue;
    if(i==1){if(fields[i].isEmpty())fields[i]=f;continue;}
    if(fields[i].isEmpty())fields[i]=f;else if(!fields[i].equalsIgnoreCase(f))fields[i]="";
   }
  }
  Set<String> allStrengths=new LinkedHashSet<>();boolean strengthConflict=false;
  for(PhotoPack p:new PhotoPack[]{primary,secondary,latin}){
   if(p==null)continue;strengthConflict|=p.strengthConflict;
   if(!p.fields[1].isEmpty())allStrengths.add(p.fields[1]);
  }
  strengthConflict|=conflictingStrengths(allStrengths);
  if(strengthConflict)fields[1]="";
  String n=primary==null?"":cleanTitle(primary.fields[0]),s=secondary==null?"":cleanTitle(secondary.fields[0]),
         l=latin==null?"":cleanTitle(latin.fields[0]);
  if(!n.isEmpty()&&n.equalsIgnoreCase(s))fields[0]=s;
  else if(latinTitle(l)&&s.equalsIgnoreCase(l))fields[0]=l;
  else if(n.isEmpty()&&(s.isEmpty()||l.isEmpty()))fields[0]=s.isEmpty()?l:s;
  else if(s.isEmpty()&&l.isEmpty())fields[0]=n;
  // When distinct scripts disagree, show both rather than silently identifying the drug.
  // A verified label spelling is a suggestion, not a match by identity or GTIN.
  for(String candidate:new String[]{fields[0],l,s,n})putTitle(names,logoSuggestion(candidate));
  for(PhotoPack p:new PhotoPack[]{latin,secondary,primary})if(p!=null)for(String line:p.lines)putTitle(names,logoSuggestion(line));
  if(!logoSuggestion(fields[0]).isEmpty())fields[0]="";
  for(String candidate:new String[]{fields[0],l,s,n})if(logoSuggestion(candidate).isEmpty())putTitle(names,candidate);
  for(int j=0;j<5;j++)for(PhotoPack p:new PhotoPack[]{latin,secondary,primary}){
   if(p!=null&&j<p.lines.length&&logoSuggestion(p.lines[j]).isEmpty())putTitle(names,p.lines[j]);
  }
  return new PhotoPack(names.values().stream().limit(5).toArray(String[]::new),fields,qty,strengthConflict);
 }
 static String logoSuggestion(String name){return "CETRINC".equalsIgnoreCase(name)?"CETRINE":"";}
 static void putTitle(java.util.Map<String,String> choices,String raw){
  String text=titleFromLine(raw);if(!text.isEmpty())choices.putIfAbsent(text.toLowerCase(Locale.ROOT),text);
 }
 // OCR-only extraction: standalone printed strength, or an exact ingredient
 // and strength after a trade/generic-name separator. Require complete units.
 // Do not infer a unit, accept a mixed-script unit, or join distant lines.
 private static final String OCR_DOSE_TERM="(?:"+AMOUNT+")\\s*(?:\u043c\u043a\u0433|mcg|\u043c\u0433|mg|\u043c\u0435|iu|%)(?!\\p{L})(?:\\s*/\\s*(?:(?:"+AMOUNT+")\\s*)?(?:\u043c\u043b|ml|\u0433|g))?";
 private static final Pattern OCR_STRENGTH=Pattern.compile("(?iu)^(?:[\\p{L}\\p{M} '\\u2019-]+\\|\\s*[\\p{L}\\p{M} '\\u2019-]+\\s+)?("+OCR_DOSE_TERM+"(?:\\s*\\+\\s*"+OCR_DOSE_TERM+")*)\\s*\\.?$");
 static PhotoPack recognizedLine(String raw){
  PhotoPack base=parse(raw);String[] fields=base.fields.clone();
  if(fields[1].isEmpty()&&!base.strengthConflict&&raw!=null){
   String line=raw.trim().replaceAll("[\\p{Z}\\s]+"," ");
   Matcher m=OCR_STRENGTH.matcher(line);
   if(m.matches())fields[1]=m.group(1).trim();
  }
  return new PhotoPack(base.lines,fields,base.quantities,base.strengthConflict);
 }
 static PhotoPack parse(String ocr){
  String text=ocr==null?"":ocr.substring(0,Math.min(ocr.length(),6000));
  Set<String> choices=new LinkedHashSet<>(),names=new LinkedHashSet<>(),volumes=new LinkedHashSet<>(),strengths=new LinkedHashSet<>();
  StringBuilder visible=new StringBuilder();Set<Integer> qty=new LinkedHashSet<>();
  for(String raw:text.split("\\R")){
   String line=raw.replaceAll("[\\p{Z}\\s]+"," ").trim();
   if(line.length()<2||line.length()>110)continue;
   visible.append(line).append('\n');
   String title=titleFromLine(line);if(choices.size()<12&&!title.isEmpty())choices.add(title);
   capture(NAME,line,names);capture(VOLUME,line,volumes);capture(STRENGTH,line,strengths);
   Matcher sachet=SACHET.matcher(line);while(sachet.find())qty.add(Integer.parseInt(sachet.group(1)));
  }
  qty.addAll(packCandidates(visible.toString()));
  return new PhotoPack(choices.toArray(new String[0]),new String[]{unique(names),uniqueStrength(strengths),"","",unique(volumes)},qty,conflictingStrengths(strengths));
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