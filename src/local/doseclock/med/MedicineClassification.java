package local.doseclock.med;
import java.util.*;
final class MedicineClassification {
 static String key(String s){return s==null?"":s.trim().toLowerCase(Locale.ROOT).replace('ё','е').replaceAll("\\s+"," ");}
 static String category(String[] record){
  if(record==null||record.length<9||record[5].trim().isEmpty())return "unknown";
  String inn=key(record[1]);
  if(Arrays.asList("цетиризин","cetirizine","левоцетиризин","levocetirizine","лоратадин","loratadine","дезлоратадин","desloratadine","фексофенадин","fexofenadine").contains(inn))return "antihistamine";
  if(Arrays.asList("амоксициллин","amoxicillin","ампициллин","ampicillin","кларитромицин","clarithromycin","азитромицин","azithromycin","эритромицин","erythromycin","рокситромицин","roxithromycin","спирамицин","spiramycin","джозамицин","josamycin").contains(inn))return "antibiotic";
  if(Arrays.asList("омепразол","omeprazole","эзомепразол","esomeprazole","пантопразол","pantoprazole","лансопразол","lansoprazole","рабепразол","rabeprazole","декслансопразол","dexlansoprazole").contains(inn))return "digestive";
  return "unknown";
 }
 static String unique(List<String[]> matches){String selected=null;
  for(String[] r:matches){String c=category(r);if(c.equals("unknown")||(selected!=null&&!selected.equals(c)))return "unknown";selected=c;}
  return selected==null?"unknown":selected;
 }
 private MedicineClassification(){}
}
