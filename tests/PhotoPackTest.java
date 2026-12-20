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
  System.out.println("PASS: named fields, separate net weight, ambiguity and dates");
 }
}