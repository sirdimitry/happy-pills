package local.doseclock.med;

import android.content.Context;
import android.graphics.Bitmap;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.GZIPInputStream;

final class OfficialCatalog {
 static final String REGISTER="https://grls.minzdrav.gov.ru/grls.aspx";
 static final String DATASET="https://xn--80aaani3am7aog.xn--80ajghhoc2aj1c8b.xn--p1ai/bi/opendata/7731376812-MDLPGtins";
 static Map<String,String[]> lookup(Context context,Set<String> requested)throws IOException{
  Map<String,String[]> result=new HashMap<>();
  if(requested.isEmpty())return result;
  try(InputStream candidate=CatalogUpdate.cache(context).openRead()){
   return lookupStream(candidate,requested);
  }catch(IOException unavailable){}
  try(InputStream bundled=context.getAssets().open("med-catalog.tsv.gz")){return lookupStream(bundled,requested);}
 }
 private static Map<String,String[]> lookupStream(InputStream stream,Set<String> requested)throws IOException{
  Map<String,String[]> result=new HashMap<>();
  try(BufferedReader reader=new BufferedReader(new InputStreamReader(new GZIPInputStream(stream),StandardCharsets.UTF_8),32768)){
   for(String line;(line=reader.readLine())!=null;){
    int i=line.indexOf('\t');if(i!=14)continue;String gtin=line.substring(0,i);
    if(requested.contains(gtin)){String[] fields=line.substring(i+1).split("\t",-1);if(fields.length==9)result.put(gtin,fields);if(result.size()==requested.size())break;}
   }
  }
  return result;
 }
 static Bitmap barcode(String gtin){
  if(gtin==null||gtin.length()!=14||!gtin.equals(PackCodes.normalize(gtin)))return null;
  try{
   BarcodeFormat type=gtin.startsWith("000000")?BarcodeFormat.EAN_8:gtin.startsWith("0")?BarcodeFormat.EAN_13:BarcodeFormat.ITF;
   String value=type==BarcodeFormat.EAN_8?gtin.substring(6):type==BarcodeFormat.EAN_13?gtin.substring(1):gtin;
   BitMatrix pixels=new MultiFormatWriter().encode(value,type,640,152);
   int w=pixels.getWidth(),h=pixels.getHeight(),top=20,v=h+40;
   int[] argb=new int[w*v];Arrays.fill(argb,0xffffffff);
   for(int x=0;x<w;x++)if(pixels.get(x,0))for(int y=top;y<h+top;y++)argb[y*w+x]=0xff000000;
   return Bitmap.createBitmap(argb,w,v,Bitmap.Config.ARGB_8888);
  }catch(Exception invalid){return null;}
 }
}
