package local.doseclock.med;
import java.util.*;
public final class CatalogClassificationTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static String[] rec(String inn,String form,String desc,String count,String size,String type){return new String[]{"Demo",inn,"",""+form,"","REG",desc,count,size,type};}
 public static void main(String[] args){
  String[] c=rec("ЦЕТИРИЗИН","ТАБЛЕТКИ","","2","10","БЛИСТЕР");
  String[] a=rec("АМOКСИЦИЛЛИН","ТАБЛЕТКИ","","2","10","БЛИСТЕР");
  String[] b=rec("АМOКСИЦИЛЛИН","ТАБЛЕТКИ","","2","10","БЛИСТЕР");b[1]="АМОКСИЦИЛЛИН";
  check(MedicineClassification.category(c).equals("antihistamine"),"exact cetirizine");
  check(MedicineClassification.unique(Arrays.asList(c,c)).equals("antihistamine"),"one category despite duplicate source");
  check(MedicineClassification.unique(Arrays.asList(c,b)).equals("unknown"),"conflict");
  check(MedicineClassification.category(a).equals("unknown"),"unknown, no approximate INN");
  String[] packet=rec("СМЕКТИТ ДИОКТАЭДРИЧЕСКИЙ","ПОРОШОК ДЛЯ ПРИГОТОВЛЕНИЯ СУСПЕНЗИИ","","10","3.760","ПАКЕТИК");
  check(CatalogPack.isSachet(packet)&&CatalogPack.count(packet)==10&&CatalogPack.volume(packet).isEmpty(),"sachet count, never mass");
  check(!CatalogPack.isSachet(c)&&CatalogPack.count(c)==20,"tablets remain tablets");
  String[] conflicting=rec("","ГЕЛЬ","20 пакетиков","10","10","ПАКЕТИК");
  check(CatalogPack.count(conflicting)==-1,"conflicting pack sizes");
  String[] old=Arrays.copyOf(packet,9);check(!CatalogPack.isSachet(old)&&CatalogPack.count(old)==-1,"old cache safely unknown");
  System.out.println("PASS: exact group, source dedup, uncertainty, sachet quantity and legacy records");
 }
}
