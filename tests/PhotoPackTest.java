package local.doseclock.med;
public final class PhotoPackTest {
 static void check(boolean b,String label){if(!b)throw new AssertionError(label);}
 public static void main(String[] args){
  PhotoPack bag=PhotoPack.parse("ПСИЛЛИУМ\nМасса нетто: 150 г\nПартия 5432");
  check(bag.count==-1&&bag.fields[0].isEmpty()&&"150 г".equals(bag.fields[4]),"net weight is not count or name");
  PhotoPack caps=PhotoPack.parse("Название: Пример\nДозировка: 250 мг\n30 капсул");
  check("Пример".equals(caps.fields[0])&&"250 мг".equals(caps.fields[1])&&caps.count==30,"explicit label fields");
  check(PhotoPack.parse("20 саше\n10 саше").count==-1,"ambiguous quantity");
  check(PhotoPack.parse("1 г на порцию\nупаковка № 55 мг\nГоден до 09/2027").count==-1,"no invented quantity from dose or date");
  check("500 \u043c\u0433".equals(PhotoPack.recognizedLine("500 \u043c\u0433").fields[1]),"explicit printed strength");
  check("60 \u043c\u0433 + 300 \u043c\u0433".equals(PhotoPack.recognizedLine("60 \u043c\u0433 + 300 \u043c\u0433").fields[1]),"compound printed strength");
  check("10 \u043c\u0433".equals(PhotoPack.recognizedLine("cetirizine | \u0446\u0435\u0442\u0438\u0440\u0438\u0437\u0438\u043d 10 \u043c\u0433").fields[1]),"printed strength after name separator");
  check("5 mg/5 ml".equals(PhotoPack.recognizedLine("5 mg/5 ml").fields[1]),"concentration preserves denominator");
  check(PhotoPack.recognizedLine("500 M\u0433").fields[1].isEmpty(),"mixed alphabet unit not repaired");
  check(PhotoPack.recognizedLine("500").fields[1].isEmpty(),"unit absent not guessed");
  check(PhotoPack.recognizedLine("take 500 mg daily").fields[1].isEmpty(),"directions not strength");
  check(PhotoPack.recognizedLine("5 mg/5").fields[1].isEmpty(),"incomplete denominator not accepted");
  check(PhotoPack.recognizedLine("20 \u0442\u0430\u0431\u043b\u0435\u0442\u043e\u043a").count==20,"quantity independent of strength");
  PhotoPack conflict=PhotoPack.parse("strength: 500 mg\nstrength: 1000 mg");
  check(conflict.strengthConflict&&conflict.fields[1].isEmpty(),"intra-source contradictory strength");
  PhotoPack merge=PhotoPack.mergeLanguages(conflict,PhotoPack.parse("strength: 500 mg"),null);
  check(merge.strengthConflict&&merge.fields[1].isEmpty(),"secondary cannot override ambiguous source");
  check(!PhotoPack.mergeLanguages(PhotoPack.parse("strength: 500 mg"),PhotoPack.parse("strength: 500MG"),null).strengthConflict,"equivalent case/spacing");
  check(PhotoPack.mergeLanguages(PhotoPack.parse("strength: 500 mg"),PhotoPack.parse("strength: 500 mcg"),null).strengthConflict,"different units remain contradictory");
  check(PhotoPack.mergeLanguages(PhotoPack.parse("strength: 500 mg"),null,PhotoPack.parse("strength: 1000 mg")).strengthConflict,"Latin fallback cannot hide contradiction");
  System.out.println("PASS: named fields, separate net weight, ambiguity and dates");
 }
}