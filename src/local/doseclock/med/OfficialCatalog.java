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
 static final String RETAIL_SOURCE="https://grls.rosminzdrav.ru/PriceLims.aspx";
 static Map<String,String[]> lookup(Context context,Set<String> requested)throws IOException{
  Map<String,String[]> result=new HashMap<>();
  if(requested.isEmpty())return result;
  try(InputStream candidate=CatalogUpdate.cache(context).openRead()){
   result.putAll(lookupStream(candidate,requested));
  }catch(IOException unavailable){
   try(InputStream bundled=context.getAssets().open("med-catalog.tsv.gz")){result.putAll(lookupStream(bundled,requested));}
  }
  if(result.size()!=requested.size()){
   Set<String> missing=new HashSet<>(requested);missing.removeAll(result.keySet());
   try(InputStream retail=context.getAssets().open("retail-ean.tsv.gz")){
    result.putAll(lookupStream(retail,missing));
   }catch(IOException unavailable){/* The main catalog remains available. */}
  }
  return result;
 }
 private static Map<String,String[]> lookupStream(InputStream stream,Set<String> requested)throws IOException{
  Map<String,String[]> result=new HashMap<>();
  try(BufferedReader reader=new BufferedReader(new InputStreamReader(new GZIPInputStream(stream),StandardCharsets.UTF_8),32768)){
   for(String line;(line=reader.readLine())!=null;){
    int i=line.indexOf('\t');if(i!=14)continue;String gtin=line.substring(0,i);
    if(requested.contains(gtin)){String[] fields=line.substring(i+1).split("\t",-1);if(fields.length==9||fields.length==10)result.put(gtin,fields);if(result.size()==requested.size())break;}
   }
  }
  return result;
 }
 static List<String[]> searchName(Context context,String name)throws IOException{
  String key=PrescriptionFields.normalized(name);if(key.isEmpty())return Collections.emptyList();
  LinkedHashMap<String,String[]> matches=new LinkedHashMap<>();
  try(InputStream candidate=CatalogUpdate.cache(context).openRead()){
   collectNames(candidate,key,matches);
  }catch(IOException unavailable){
   matches.clear();try(InputStream bundled=context.getAssets().open("med-catalog.tsv.gz")){collectNames(bundled,key,matches);}
  }
  try(InputStream retail=context.getAssets().open("retail-ean.tsv.gz")){collectNames(retail,key,matches);}catch(IOException unavailable){}
  ArrayList<String[]> result=new ArrayList<>(matches.values());
  result.sort((a,b)->(PrescriptionFields.normalized(a[0]).equals(key)?0:1)-(PrescriptionFields.normalized(b[0]).equals(key)?0:1));
  return result.size()>40?new ArrayList<>(result.subList(0,40)):result;
 }
 private static void collectNames(InputStream source,String key,Map<String,String[]> matches)throws IOException{
  try(BufferedReader reader=new BufferedReader(new InputStreamReader(new GZIPInputStream(source),StandardCharsets.UTF_8),32768)){
   for(String line;(line=reader.readLine())!=null;){
    int i=line.indexOf('\t');if(i!=14)continue;String[] f=line.substring(i+1).split("\\t",-1);
    if(f.length!=9&&f.length!=10)continue;
    if(!PrescriptionFields.normalized(f[0]).equals(key)&&!PrescriptionFields.normalized(f[1]).equals(key))continue;
    String unique=PrescriptionFields.normalized(f[0]+"|"+f[2]+"|"+f[3]+"|"+f[4]);
    matches.putIfAbsent(unique,f);
   }
  }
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
