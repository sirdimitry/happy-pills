package local.doseclock.med;
public class PrescriptionFieldsTest{
 public static void main(String[] args){
  PrescriptionFields p=PrescriptionFields.parse("Цетрин 10 мг по 1 таблетке 2 раза в день в 08:00 и 20:00 с 22.12.2026 по 28.12.2026");
  if(!p.name.equals("Цетрин")||!p.dose.equals("1 таблетке")||p.slots!=2||p.times.size()!=2||!p.start.equals("2026-12-22"))throw new AssertionError("explicit fields");
  p=PrescriptionFields.parse("DemoMed 10 mg, 08:00");if(!p.dose.isEmpty())throw new AssertionError("strength is not dose");
  p=PrescriptionFields.parse("Препарат 10 мг по 1 таблетке через 2 часа при боли");if(!p.times.isEmpty()||p.slots!=1)throw new AssertionError("conditional dose");
  p=PrescriptionFields.parse("Drug 10 mg take 1 tablet 2 times a day");if(p.slots!=2||!p.times.isEmpty())throw new AssertionError("no assumed clock");
  p=PrescriptionFields.parse("Drug 10 mg take 1 tablet at 08:00 or 10:00");if(!p.times.isEmpty())throw new AssertionError("alternative times");
  p=PrescriptionFields.parse("Цетрин 10 мг по 1-2 таблетки в 08:00");if(!p.dose.isEmpty())throw new AssertionError("range");
  if(PrescriptionFields.productFit("Цетрин 10 мг по 1 таблетке","10 мг","таблетки")!=2)throw new AssertionError("match");
  if(PrescriptionFields.productFit("Цетрин 10 мг по 1 таблетке","10 мг/мл","капли")>=0)throw new AssertionError("incompatible");
  p=PrescriptionFields.parse("Цетрин\u00a010\u00a0мг\u00a0по\u00a01\u00a0таблетке\u00a0в\u00a008:00");if(!p.dose.equals("1 таблетке")||p.times.size()!=1)throw new AssertionError("PDF whitespace");
  java.util.List<String> grouped=PrescriptionFields.groupLines("Медикаментозная терапия: Примерин (ДЕМО® ТАБ., ПОКР. ОБОЛОЧКОЙ, 10\nМГ), по 1 таб. 2 раз/дн., длительность 5 дн., внутрь (per os)\nДругое средство (ИНОЕ ПОРОШОК Д/ПРИГОТ. СУСП.\n50 Г), по 1 мл. 1 раз/дн.");
  if(grouped.size()!=2)throw new AssertionError("wrapped group count "+grouped.size());
  p=PrescriptionFields.parse(grouped.get(0));
  if(!p.name.equals("ДЕМО")||!p.dose.startsWith("1 таб")||p.slots!=2||!p.times.isEmpty())throw new AssertionError("wrapped fields");
  p=PrescriptionFields.parse(grouped.get(1));
  if(!p.name.equals("ИНОЕ")||!p.dose.startsWith("1 мл"))throw new AssertionError("second group");
  if(PrescriptionFields.durationDays("длительность 2 нед.")!=14||PrescriptionFields.durationDays("длительность 5 дн.")!=5)throw new AssertionError("duration");
  if(!PrescriptionFields.iconKind("ПОРОШОК Д/ПРИГОТ. СУСП.").equals("powder")||!PrescriptionFields.iconKind("ТАБ., ПОКР. ОБОЛОЧКОЙ").equals("tablet"))throw new AssertionError("form icon");
  if(!PrescriptionFields.displayName("ПОЛИСОРБ МП").equals("Полисорб МП"))throw new AssertionError("display name");
  if(PrescriptionFields.slotMarker("source\nПриём 2 из 2")[0]!=2)throw new AssertionError("existing drafts");
  String src="Демо по 1 таб. 2 раз/дн.";
  String a=src+"\nПриём 1 из 2", b=src+"\nIntake 2 of 2", c=src+"\nПриём 1 из 2\nВыбранный препарат: Demo";
  if(!PrescriptionFields.importKey(a,1,2).equals(PrescriptionFields.importKey(c,1,2)))throw new AssertionError("repeat import");
  if(PrescriptionFields.importKey(a,1,2).equals(PrescriptionFields.importKey(b,2,2)))throw new AssertionError("distinct intakes");
  if(!PrescriptionFields.sourceKey(a).equals(PrescriptionFields.sourceKey(b)))throw new AssertionError("group");
  if(PrescriptionFields.exactDraftKey(a,1,2,"Demo","1 таб.","","","",0).equals(PrescriptionFields.exactDraftKey(b,2,2,"Demo","1 таб.","","","",0)))throw new AssertionError("not a duplicate");
  if(PrescriptionFields.exactDraftKey(a,1,2,"Demo","1 таб.","","","",0).equals(PrescriptionFields.exactDraftKey(a,1,2,"Demo","1 таб.","09:00","","",0)))throw new AssertionError("preserve edited time");
  if(!Integer.valueOf(-30).equals(PrescriptionFields.mealOffset("Демо за 30 мин. до еды")))throw new AssertionError("explicit before");
  if(!Integer.valueOf(30).equals(PrescriptionFields.mealOffset("Демо через 30 минут после еды")))throw new AssertionError("explicit after");
  if(PrescriptionFields.mealOffset("Демо после еды")!=null)throw new AssertionError("no assumed interval");
  if(!PrescriptionFields.applyMealOffset("08:00",-30).equals("07:30")||!PrescriptionFields.applyMealOffset("00:10",-30).isEmpty())throw new AssertionError("offset bounds");
  if(!DateTimeEntry.timeMask("1000").equals("10:00")||!DateTimeEntry.parseTime("1000").toString().equals("10:00"))throw new AssertionError("time mask");
  if(!DateTimeEntry.dateMask("22122026",true).equals("22.12.2026"))throw new AssertionError("Russian date");
  if(!DateTimeEntry.dateMask("20261222",false).equals("2026-12-22"))throw new AssertionError("ISO date");
  if(!DateTimeEntry.dateMask("2026-12-22",true).equals("22.12.2026"))throw new AssertionError("ISO paste");
  if(!DateTimeEntry.parseDate("22.12.2026",true).toString().equals("2026-12-22"))throw new AssertionError("saved date");
  try{DateTimeEntry.parseTime("25:40");throw new AssertionError("invalid time accepted");}catch(java.time.DateTimeException expected){}
  try{DateTimeEntry.parseDate("31.02.2026",true);throw new AssertionError("invalid date accepted");}catch(java.time.DateTimeException expected){}
  String date=PrescriptionFields.prescriptionDate("Дата рождения: 01.01.1980\nДата приёма: 22.12.2026");
  if(!date.equals("2026-12-22"))throw new AssertionError("prescription date");
  if(!PrescriptionFields.prescriptionDate("Дата рождения: 01.01.1980").isEmpty())throw new AssertionError("birth date");
  String[] days=PrescriptionFields.suggestedCourseDates("", "", date,5);
  if(!days[0].equals("2026-12-22")||!days[1].equals("2026-12-26"))throw new AssertionError("inclusive course");
  if(!PrescriptionFields.suggestedCourseDates("2026-12-23","",date,14)[1].equals("2027-01-05"))throw new AssertionError("chosen start preserved");
  System.out.println("Prescription field tests passed");
 }
}
