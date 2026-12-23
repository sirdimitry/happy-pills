package local.doseclock.med;

import java.time.*;
import java.util.*;
import java.util.regex.*;

final class PrescriptionFields {
 final String name, dose, start, end;
 final List<String> times;
 final int slots;

 private static final Pattern NAME=Pattern.compile("(?iu)^([\\p{L}][\\p{L}0-9 .-]{0,80}?)(?=\\s+(?:\\d+(?:[.,]\\d+)?\\s*(?:мг|мкг|г|мл|mg|mcg|g|ml|табл|капс)|(?:по|принимать|take|dose:)\\s+\\d))");
 private static final Pattern FORM=Pattern.compile("(?iu)\\s+(?:таб(?:летки|леток|летка|л)?\\.?|капс(?:улы|ул|ула)?\\.?|раствор|суспензия|порошок|tablets?|capsules?|solution)$");
 // The package strength alone does not establish a dose.
 private static final Pattern DOSE=Pattern.compile("(?iu)(?:^|[^\\p{L}])(?:по|принимать|принять|take|dose:)\\s+(\\d+(?:[.,]\\d+|/\\d+)?\\s*(?:таб(?:летк[уиеа]|леток|л)?\\.?|капс(?:ул[уы]|ул)?\\.?|доз[уы]?|пакетик[аи]?|саше|кап(?:ел[ьи]|ли)|мкг|мг|мл|г|tablets?|capsules?|sachets?|drops?|mcg|mg|ml|g))(?![\\p{L}\\d])");
 private static final Pattern TIME=Pattern.compile("(?<![\\d:])([01]?\\d|2[0-3]):([0-5]\\d)(?![\\d:])");
 private static final Pattern CLOCK_LIST=Pattern.compile("(?iu)(?:(?<!\\p{L})(?:в|at)\\s+|[,;]\\s*)(?:[01]?\\d|2[0-3]):[0-5]\\d");
 private static final Pattern UNSAFE_TIMING=Pattern.compile("(?iu)по\\s+необходимости|по\\s+требованию|при\\s+(?:болях|боли|симптомах)|as needed|prn|каждые|через|every|если|\\d+:\\d+\\s*[-–—]\\s*\\d+:\\d+|до\\s+\\d+:\\d+|после\\s+\\d+:\\d+|не\\s+(?:принимать|ранее|позже)|до\\s+или|(?:или|or)\\s+\\d+:\\d+");
 private static final Pattern FREQUENCY=Pattern.compile("(?iu)(?<!\\d)([1-4])\\s*(?:раз(?:а)?\\s*(?:в\\s*(?:день|сутки)|/\\s*(?:день|дн\\.?|сут\\.?))|times?\\s*(?:a|per)\\s*day)");
 private static final Pattern DATE_RANGE=Pattern.compile("(?iu)(?<!\\p{L})(?:с|from)\\s+(\\d{2}\\.\\d{2}\\.\\d{4})\\s+(?:по|through)\\s+(\\d{2}\\.\\d{2}\\.\\d{4})");
 PrescriptionFields(String name,String dose,String start,String end,List<String> times,int slots){this.name=name;this.dose=dose;this.start=start;this.end=end;this.times=Collections.unmodifiableList(times);this.slots=slots;}
 static String normalized(String text){return text.replace('\u00a0',' ').replace('\u202f',' ').trim().toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("\\s+"," ");}
 private static final Pattern STRENGTH=Pattern.compile("(?iu)(?<![\\d.,])(\\d+(?:[.,]\\d+)?\\s*(?:мкг|мг|г|mcg|mg|g)(?:\\s*/\\s*(?:\\d+(?:[.,]\\d+)?\\s*)?(?:мл|ml|г|g))?)(?![\\p{L}\\d])");
 private static String strengthKey(String v){return normalized(v).replaceAll("\\s+","").replace(',','.').replace("мкг","mcg").replace("мг","mg").replace("мл","ml").replace("г","g");}
 private static String formKey(String v){String x=normalized(v);String result="";
  String[][] keys={{"tablet","таблет","табл.","tablet"},{"capsule","капсул","капс.","capsul"},{"drops","капли","капель","drops"},{"solution","раствор","solution"},{"suspension","суспенз","suspension"},{"powder","порош","powder"},{"gel","гель","gel"}};
  for(String[] pair:keys)for(int i=1;i<pair.length;i++)if(x.contains(pair[i])){if(!result.isEmpty()&&!result.equals(pair[0]))return "";result=pair[0];}
  return result;
 }
 // Match explicit label details only. Do not equate different strengths or convert units.
 static int productFit(String instruction,String strength,String form){
  String leading=instruction.replace('\u00a0',' ').replace('\u202f',' ').split("(?iu)\\s+(?:по|принимать|принять|take|dose:)\\s+",2)[0];
  Matcher m=STRENGTH.matcher(leading);String expected="",actual="";
  if(m.find()){expected=strengthKey(m.group(1));if(m.find())expected="";}
  m=STRENGTH.matcher(strength);if(m.find()){actual=strengthKey(m.group(1));if(m.find())actual="";}
  String wantedForm=formKey(instruction),actualForm=formKey(form);int matches=0;
  if(!expected.isEmpty()&&!actual.isEmpty()){if(!expected.equals(actual))return -1;matches++;}
  if(!wantedForm.isEmpty()&&!actualForm.isEmpty()){if(!wantedForm.equals(actualForm))return -1;matches++;}
  return matches;
 }
 private static final Pattern HEADING=Pattern.compile("(?iu)^\\s*(?:медикаментозная\\s+терапия|лекарственная\\s+терапия|назначенные\\s+препараты|medications)\\s*:\\s*");
 private static final Pattern NEW_PRODUCT=Pattern.compile("(?iu)^[\\p{L}][\\p{L}0-9 .-]{1,100}\\s*\\(");
 private static final Pattern CONTINUATION=Pattern.compile("(?iu)^(?:по\\s+\\d|принимать\\s+\\d|принять\\s+\\d|длительность|курс|внутрь|внутримышечно|внутривенно|наружно|после еды|до еды|во время еды|\\d+\\s*(?:раз|р\\.)\\s*/\\s*дн|(?:мг|мкг|мл|г)\\s*\\))");
 private static final Pattern PRODUCT_FORM=Pattern.compile("(?iu)\\s+(?:таб(?:летки|леток|летка|л)?\\.?|капс(?:улы|ул|ула)?\\.?|порошок|пор\\.?|р[-–]р|раствор|суспензия|капли|гель|мазь|крем|спрей|аэрозоль|лиофилизат|tablets?|capsules?|solution|powder)(?![\\p{L}])");
 static List<String> groupLines(String raw){
  ArrayList<String> result=new ArrayList<>();String pending="";int appended=0;
  for(String source:raw.split("\\r?\\n")){
   String line=source.replace('\u00a0',' ').replace('\u202f',' ').trim();
   if(line.isEmpty())continue;
   boolean heading=HEADING.matcher(line).find();if(heading)line=HEADING.matcher(line).replaceFirst("").trim();
   if(line.isEmpty()){if(!pending.isEmpty())result.add(pending);pending="";appended=0;continue;}
   boolean newProduct=NEW_PRODUCT.matcher(line).find();
   boolean open=parenBalance(pending)>0;
   boolean next=CONTINUATION.matcher(line).find();
   boolean wrap=!heading&&!newProduct&&appended<8&&(!pending.isEmpty())&&(open||(next&&(pending.endsWith(",")||pending.endsWith(";")||NEW_PRODUCT.matcher(pending).find()||NAME.matcher(pending).find())));
   if(wrap){pending+=" "+line;appended++;}
   else{if(!pending.isEmpty())result.add(pending);pending=line;appended=0;}
  }
  if(!pending.isEmpty())result.add(pending);return result;
 }
 private static int parenBalance(String line){int n=0;for(int i=0;i<line.length();i++){char c=line.charAt(i);if(c=='(')n++;else if(c==')')n--;}return n;}
 private static String tradeInParentheses(String line){
  Matcher paren=Pattern.compile("^[\\p{L}][\\p{L}0-9 .-]{1,100}\\s*\\(([^()]*)\\)").matcher(line);
  if(!paren.find())return "";
  String inside=paren.group(1).replace("®","").replace("™","").trim();
  Matcher form=PRODUCT_FORM.matcher(inside);
  if(!form.find())return "";
  String candidate=inside.substring(0,form.start()).trim();
  return candidate.matches("[\\p{L}][\\p{L}0-9 .-]{0,80}")?candidate:"";
 }
 static String sourceKey(String note){
  ArrayList<String> contents=new ArrayList<>();
  for(String raw:note.split("\\r?\\n")){
   String line=raw.trim();
   if(line.matches("(?iu)^(При[её]м|Intake)\\s+\\d+\\s+(из|of)\\s+\\d+\\s*$"))continue;
   if(line.matches("(?iu)^(Выбранный препарат|Selected product)\\s*:.*"))continue;
   if(!line.isEmpty())contents.add(line);
  }
  return normalized(HEADING.matcher(String.join(" ",contents)).replaceFirst(""));
 }
 static String importKey(String note,int slot,int total){
  String key=sourceKey(note);return key.isEmpty()||slot<1||total<1||slot>total?"":key+"\u001f"+slot+"/"+total;
 }
 static String exactDraftKey(String note,int slot,int total,String name,String dose,String time,String start,String end,int shape){
  String key=importKey(note,slot,total);
  if(key.isEmpty())return "";
  // Only fully equivalent unmodified copies are candidates for removal; keep distinct dates,
  // confirmed names, selected products, quantities and user-assigned pill appearances.
  return key+"\u001f"+normalized(note.replaceAll("\\r?\\n"," "))+"\u001f"+normalized(name)+"\u001f"+normalized(dose)+"\u001f"+time+"\u001f"+start+"\u001f"+end+"\u001f"+shape;
 }
 static int[] slotMarker(String note){
  Matcher m=Pattern.compile("(?iu)(?:^|\\n)(?:При[её]м|Intake)\\s+(\\d+)\\s+(?:из|of)\\s+(\\d+)\\s*(?:$|\\n)").matcher(note);
  if(!m.find())return new int[]{0,0};
  try{int n=Integer.parseInt(m.group(1)),total=Integer.parseInt(m.group(2));return n>0&&n<=total&&total<=10?new int[]{n,total}:new int[]{0,0};}catch(RuntimeException invalid){return new int[]{0,0};}
 }
 static String prescriptionDate(String raw){
  String text=raw.replace('\u00a0',' ').replace('\u202f',' ');
  String date="(\\d{2}\\.\\d{2}\\.\\d{4}|\\d{4}-\\d{2}-\\d{2})";
  String[] labels={"дата\\s+назначения|prescription\\s+date|назначен[оа]\\s+от",
   "дата\\s+(?:при[её]ма|посещения|консультации|осмотра|выписки)|дата\\s+документа|visit\\s+date|discharge\\s+date"};
  for(String tag:labels){
   Matcher m=Pattern.compile("(?iu)(?:"+tag+")\\s*[:=]?\\s*"+date).matcher(text);LinkedHashSet<String> found=new LinkedHashSet<>();
   while(m.find())try{found.add(DateTimeEntry.parseDate(m.group(1),true).toString());}catch(RuntimeException invalid){}
   if(found.size()==1)return found.iterator().next();if(found.size()>1)return "";
  }
  return "";
 }
 static String[] suggestedCourseDates(String start,String end,String documentDate,int duration){
  String first=start,last=end;
  try{
   if(first.isEmpty()&&!documentDate.isEmpty()&&(last.isEmpty()||!LocalDate.parse(documentDate).isAfter(LocalDate.parse(last))))first=LocalDate.parse(documentDate).toString();
   if(last.isEmpty()&&!first.isEmpty()&&duration>0&&duration<=366)last=LocalDate.parse(first).plusDays(duration-1L).toString();
  }catch(RuntimeException invalid){return new String[]{start,end};}
  return new String[]{first,last};
 }
 static int durationDays(String text){
  Matcher m=Pattern.compile("(?iu)(?:длительность|курс|в течение|duration|for)\\s*[:=]?\\s*(\\d{1,3})\\s*(дн\\.?|дней|день|дня|нед\\.?|недел[ьиая]|days?|weeks?)(?![\\p{L}\\d])").matcher(text.replace('\u00a0',' ').replace('\u202f',' '));
  int found=0;while(m.find()){int n=Integer.parseInt(m.group(1));String unit=normalized(m.group(2));if(unit.startsWith("нед")||unit.startsWith("week"))n*=7;if(n<1||n>366||found!=0&&found!=n)return 0;found=n;}return found;
 }
 static String iconKind(String text){
  String v=normalized(text);
  // Packaging/form illustration only; never infer tablet shape or color from a name.
  if(v.contains("порош")||v.contains("powder")||v.contains("саше"))return "powder";
  if(v.contains("капсул")||v.contains("капс.")||v.contains("capsul"))return "capsule";
  if(v.contains("таблет")||v.contains("табл.")||v.contains("таб.")||v.contains("tablet"))return "tablet";
  if(v.contains("инъекц")||v.contains("ампул")||v.contains("injection"))return "vial";
  if(v.contains("капли")||v.contains("капель")||v.contains("раствор")||v.contains("суспенз")||v.contains("drops")||v.contains("solution")||v.contains("suspension"))return "bottle";
  return "generic";
 }
 static String mealHint(String text){
  Matcher m=Pattern.compile("(?iu)(?:за\\s+\\d+\\s*(?:мин(?:ут[уы]?)?\\.?|час(?:а|ов)?|minutes?|hours?)\\s+до\\s+еды|через\\s+\\d+\\s*(?:мин(?:ут[уы]?)?\\.?|час(?:а|ов)?)\\s+после\\s+еды|(?:до|после|во время)\\s+еды|натощак|(?:before|after|with)\\s+(?:a\\s+)?(?:meal|food))").matcher(text.replace('\u00a0',' '));
  LinkedHashSet<String> found=new LinkedHashSet<>();while(m.find())found.add(m.group());return String.join(" · ",found);
 }
 static String mealRelation(String text){
  String hint=normalized(mealHint(text));if(hint.contains(" · ")||hint.isEmpty())return "";
  if(hint.contains("до еды")||hint.startsWith("before"))return "before";
  if(hint.contains("после еды")||hint.startsWith("after"))return "after";
  if(hint.contains("во время еды")||hint.startsWith("with"))return "during";
  return "";
 }
 static Integer mealOffset(String text){
  String relation=mealRelation(text);if(!relation.equals("before")&&!relation.equals("after"))return null;
  String hint=mealHint(text);Matcher m=Pattern.compile("(?iu)^(?:за|через)\\s+(\\d{1,3})\\s*(мин(?:ут[уы]?)?\\.?|час(?:а|ов)?)\\s+(?:до|после)\\s+еды$").matcher(hint);
  if(!m.matches())return null;int n=Integer.parseInt(m.group(1));if(normalized(m.group(2)).startsWith("час"))n*=60;if(n<1||n>720)return null;
  return relation.equals("before")?-n:n;
 }
 static String applyMealOffset(String anchor,Integer offset){
  try{LocalTime base=LocalTime.parse(anchor);int minutes=base.getHour()*60+base.getMinute()+(offset==null?0:offset);
   if(minutes<0||minutes>=24*60)return "";return String.format(Locale.ROOT,"%02d:%02d",minutes/60,minutes%60);
  }catch(RuntimeException invalid){return "";}
 }
 static String displayName(String name){
  if(name.isEmpty()||!name.equals(name.toUpperCase(Locale.ROOT)))return name;
  String[] words=name.split(" ",-1);for(int i=0;i<words.length;i++)if(words[i].length()>2){String low=words[i].toLowerCase(Locale.ROOT);words[i]=low.substring(0,1).toUpperCase(Locale.ROOT)+low.substring(1);}
  return String.join(" ",words);
 }
 static PrescriptionFields parse(String text){
  String clean=text.replace('\u00a0',' ').replace('\u202f',' ').trim().replaceFirst("^\\s*(?:\\d+[.)]|[-•])\\s*","").replaceFirst("(?iu)^(?:препарат|назначение|medication)\\s*:\\s*","");
  clean=HEADING.matcher(clean).replaceFirst("").trim();Matcher nm=NAME.matcher(clean);String name=tradeInParentheses(clean);if(name.isEmpty()&&nm.find())name=FORM.matcher(nm.group(1).trim()).replaceFirst("").trim();
  String dose=""; Matcher dm=DOSE.matcher(clean);int doseCount=0;boolean ambiguous=false;
  while(dm.find()){String value=dm.group(1).trim();if(doseCount++>0&&!dose.equalsIgnoreCase(value))ambiguous=true;dose=value;}
  if(ambiguous||doseCount!=1||clean.matches("(?iu).*(?:\\d\\s*[-–—]\\s*\\d|\\d\\s*(?:или|or)\\s*\\d).*"))dose="";
  int slots=1;boolean freqConflict=false;Matcher fm=FREQUENCY.matcher(clean);int specified=0;
  while(fm.find()){int n=Integer.parseInt(fm.group(1));if(specified!=0&&specified!=n)freqConflict=true;specified=n;}
  if(!freqConflict&&specified>0)slots=specified;
  List<String> times=new ArrayList<>();boolean risky=UNSAFE_TIMING.matcher(clean).find();
  if(!risky&&!freqConflict&&CLOCK_LIST.matcher(clean).find()){
   Matcher tm=TIME.matcher(clean);LinkedHashSet<String> found=new LinkedHashSet<>();
   while(tm.find())found.add(String.format(Locale.ROOT,"%02d:%s",Integer.parseInt(tm.group(1)),tm.group(2)));
   if(found.size()<=4&&(specified==0||found.size()==specified))times.addAll(found);
  }
  if(!times.isEmpty())slots=times.size();
  // Conditional/as-needed orders are never converted to recurring intakes.
  if(risky||freqConflict){slots=1;times.clear();}
  String start="",end="";Matcher dates=DATE_RANGE.matcher(clean);
  if(dates.find()){try{
   java.time.format.DateTimeFormatter f=java.time.format.DateTimeFormatter.ofPattern("dd.MM.uuuu").withResolverStyle(java.time.format.ResolverStyle.STRICT);
   LocalDate st=LocalDate.parse(dates.group(1),f),en=LocalDate.parse(dates.group(2),f);
   if(!st.isAfter(en)&&!dates.find()){start=st.toString();end=en.toString();}
  }catch(RuntimeException invalid){}}
  return new PrescriptionFields(name,dose,start,end,times,slots);
 }
}
