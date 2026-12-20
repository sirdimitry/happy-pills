package local.doseclock.med;
import java.util.Arrays;
import com.google.zxing.*;
import com.google.zxing.common.BitMatrix;
public final class CabinetInputTest {
 static void check(boolean b,String why){if(!b)throw new AssertionError(why);}
 static String[] rec(String form,String desc,String a,String b){return new String[]{"Demo","","5 мг",form,"","",desc,a,b};}
 static PackCodes.Result fromCode(String code,BarcodeFormat format)throws Exception{
  int w=800,h=600;
  BitMatrix mark=new MultiFormatWriter().encode(code,format,format==BarcodeFormat.DATA_MATRIX?160:440,format==BarcodeFormat.DATA_MATRIX?160:100);
  byte[] frame=new byte[w*h];Arrays.fill(frame,(byte)255);
  int left=(w-mark.getWidth())/2,top=(h-mark.getHeight())/2;
  for(int y=0;y<mark.getHeight();y++)for(int x=0;x<mark.getWidth();x++)if(mark.get(x,y))frame[(top+y)*w+left+x]=0;
  return PackCodes.decodePreview(frame,w,h);
 }
 public static void main(String[] args)throws Exception{
  check(CatalogPack.count(rec("КАПСУЛЫ","Demo","3","10"))==30,"multiple blisters");
  check(CatalogPack.count(rec("ТАБЛЕТКИ","Demo, 20 таблеток, 500 мг","4","5"))==20,"explicit count");
  check(CatalogPack.count(rec("ТАБЛЕТКИ","Demo №30","1","20"))==-1,"conflict");
  check(CatalogPack.count(rec("ТАБЛЕТКИ","unspecified","","20"))==-1,"no number of primary packs");
  check(CatalogPack.count(rec("СИРОП","Demo, 100 мл","1","100"))==-1,"volume is not unit count");
  check("100 мл".equals(CatalogPack.volume(rec("СИРОП","Demo, 100 мл","1","100"))),"volume");
  check("10 г".equals(CatalogPack.volume(rec("МАЗЬ","Demo, 0,25 %, 10 г","1","10.000"))),"weight");
  check(CatalogPack.volume(rec("СИРОП","Demo, 100 мг/5 мл","","")).isEmpty(),"concentration is not package size");
  String reference="03760001040425";
  check(reference.equals(fromCode("3760001040425",BarcodeFormat.EAN_13).gtin),"EAN-13 live-frame path");
  PackCodes.Result dm=fromCode("01"+reference+"17281031",BarcodeFormat.DATA_MATRIX);
  check(reference.equals(dm.gtin)&&"2028-10-31".equals(dm.expiry),"Data Matrix live-frame GTIN and expiry");
  System.out.println("PASS: pack sizes, ambiguity, units, EAN-13, Data Matrix, expiry");
 }
}