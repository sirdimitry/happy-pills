package local.doseclock.med;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.zip.*;

final class CabinetTransfer {
 static final int JSON_LIMIT=4*1024*1024, PHOTO_LIMIT=6*1024*1024;
 static final long TOTAL_LIMIT=128L*1024*1024;
 static final int PACK_LIMIT=500;
 static final String[] PROFILE={"trade","strength","form","maker","volume"};
 static final class Pack {
  String name,unit,expiry,photo,gtin,color,form,category,bottle;
  int full,left,shape=-1;
  boolean estimated;
  JSONObject profile;
 }
 static final class Draft implements AutoCloseable {
  final List<Pack> packs=new ArrayList<>();
  final Map<String,File> photos=new HashMap<>();
  @Override public void close(){for(File file:photos.values())file.delete();photos.clear();}
 }
 static Draft read(InputStream raw,File cache)throws Exception{
  if(raw==null)throw new IOException();
  Draft out=new Draft();
  try(BufferedInputStream in=new BufferedInputStream(raw)){
   in.mark(4);boolean zip=in.read()=='P'&&in.read()=='K';in.reset();
   byte[] json=null;
   if(zip){
    long total=0;Set<String> seen=new HashSet<>();
    try(ZipInputStream archive=new ZipInputStream(in)){
     for(ZipEntry e;(e=archive.getNextEntry())!=null;){
      String name=e.getName();
      if(seen.size()>=PACK_LIMIT+3||!seen.add(name))throw new IOException("entries");
      if(e.isDirectory()){
       if(!"photos/".equals(name))throw new IOException("directory");
       if(archive.read()!=-1)throw new IOException("directory data");
      }else if("cabinet.json".equals(name)){
       json=readBytes(archive,JSON_LIMIT);total+=json.length;
      }else{
       if(!photoName(name))throw new IOException("photo");
       byte[] image=readBytes(archive,PHOTO_LIMIT);total+=image.length;
       if(total>TOTAL_LIMIT)throw new IOException("size");
       File tmp=File.createTempFile("cabinet-import-", ".image", cache);
       out.photos.put(name,tmp);
       try(FileOutputStream dst=new FileOutputStream(tmp)){dst.write(image);}
       BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
       BitmapFactory.decodeFile(tmp.getPath(),opts);
       if(opts.outWidth<1||opts.outHeight<1||(long)opts.outWidth*opts.outHeight>50000000L||
          !Arrays.asList("image/jpeg","image/png","image/webp").contains(opts.outMimeType))throw new IOException("image");
      }
      if(total>TOTAL_LIMIT)throw new IOException("size");
      archive.closeEntry();
     }
    }
   }else json=readBytes(in,JSON_LIMIT);
   if(json==null)throw new IOException("cabinet.json");
   JSONTokener tokens=new JSONTokener(new String(json,StandardCharsets.UTF_8));
   Object root=tokens.nextValue();
   if(!(root instanceof JSONObject)||tokens.nextClean()!=0)throw new JSONException("root");
   JSONObject doc=(JSONObject)root;
   Object version=doc.opt("version");
   if(!"happy-pills-cabinet".equals(doc.opt("format"))||!(version instanceof Number)||((Number)version).doubleValue()!=1)throw new JSONException("format");
   JSONArray medicines=doc.getJSONArray("medicines");
   if(medicines.length()>250)throw new JSONException("size");
   for(int i=0;i<medicines.length();i++){
    JSONObject med=medicines.getJSONObject(i);
    String name=clean(med,"name",150);
    if(name.isEmpty())throw new JSONException("name");
    JSONArray packages=med.getJSONArray("packages");
    for(int j=0;j<packages.length();j++){
     if(out.packs.size()>=PACK_LIMIT)throw new JSONException("size");
     JSONObject p=packages.getJSONObject(j);
     Pack x=new Pack();x.name=name;
     if(med.has("pill_color"))x.color=MedicineAppearance.normalizeColor(clean(med,"pill_color",40));
     if(med.has("bottle_color"))x.bottle=MedicineAppearance.normalizeColor(clean(med,"bottle_color",40));
     if(med.has("med_form"))x.form=MedicineAppearance.normalizeForm(clean(med,"med_form",40));
     if(med.has("med_category"))x.category=MedicineAppearance.normalizeCategory(clean(med,"med_category",40));
     if(med.has("shape")&&!med.isNull("shape")){Object rawShape=med.opt("shape");if(!(rawShape instanceof Number)||((Number)rawShape).doubleValue()!=((Number)rawShape).intValue()||((Number)rawShape).intValue()<0||((Number)rawShape).intValue()>8)throw new JSONException("shape");x.shape=((Number)rawShape).intValue();}
     x.unit=clean(p,"unit",12);
     if(!StockMeasure.PCS.equals(x.unit)&&!StockMeasure.measured(x.unit))throw new JSONException("unit");
     x.full=quantity(p,"full",x.unit);x.left=quantity(p,"remaining",x.unit);
     if(x.full==0||x.full>=0&&x.left>x.full)throw new JSONException("quantity");
     x.expiry=clean(p,"expiry",10);
     if(!x.expiry.isEmpty()){
      if(x.expiry.matches("[0-9]{4}-[0-9]{2}"))YearMonth.parse(x.expiry);
      else if(x.expiry.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"))LocalDate.parse(x.expiry);
      else throw new JSONException("expiry");
      if(Integer.parseInt(x.expiry.substring(0,4))<1900)throw new JSONException("expiry");
     }
     x.estimated=p.optBoolean("estimated",false);
     x.gtin=clean(p,"gtin",14);
     if(!x.gtin.isEmpty()&&!x.gtin.matches("[0-9]{8,14}"))throw new JSONException("gtin");
     x.photo=clean(p,"photo",150);
     if(!x.photo.isEmpty()&&(!photoName(x.photo)||!out.photos.containsKey(x.photo)))throw new JSONException("missing photo");
     x.profile=new JSONObject();
     for(String field:PROFILE){String value=clean(p,field,440);if(!value.isEmpty())x.profile.put(field,value);}
     out.packs.add(x);
    }
   }
   return out;
  }catch(Exception e){out.close();throw e;}
 }
 static boolean photoName(String name){return name.matches("photos/[A-Za-z0-9_-]{1,120}\\.(?:jpg|jpeg|png|webp)");}
 static byte[] readBytes(InputStream f,int limit)throws IOException{
  ByteArrayOutputStream data=new ByteArrayOutputStream();
  byte[] buf=new byte[8192];
  for(int n;(n=f.read(buf))!=-1;){if(n>limit-data.size())throw new IOException("size");data.write(buf,0,n);}
  return data.toByteArray();
 }
 static String clean(JSONObject o,String key,int max)throws JSONException{
  Object v=o.opt(key);if(v==null||v==JSONObject.NULL)return "";
  if(!(v instanceof String))throw new JSONException(key);
  String s=((String)v).trim();
  if(s.length()>max||s.matches("(?s).*\\p{C}.*"))throw new JSONException(key);
  return s;
 }
 static int quantity(JSONObject o,String key,String unit)throws JSONException{
  Object v=o.opt(key);if(v==null||v==JSONObject.NULL||"".equals(v))return -1;
  if(!(v instanceof Number))throw new JSONException(key);
  try{
   int n=new java.math.BigDecimal(v.toString()).movePointRight(StockMeasure.scaled(unit)?3:0).intValueExact();
   if(n<0||n>StockMeasure.max(unit))throw new IllegalArgumentException(key);
   return n;
  }catch(RuntimeException b){throw new JSONException(key);}
 }
 static void copyImage(File source,File dest)throws IOException{
  BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
  BitmapFactory.decodeFile(source.getPath(),opts);opts.inSampleSize=1;
  while(Math.max(opts.outWidth,opts.outHeight)/opts.inSampleSize>2500)opts.inSampleSize*=2;
  opts.inJustDecodeBounds=false;
  Bitmap b=BitmapFactory.decodeFile(source.getPath(),opts);
  if(b==null)throw new IOException("image");
  try(OutputStream s=new FileOutputStream(dest)){if(!b.compress(Bitmap.CompressFormat.JPEG,91,s))throw new IOException("image");}
  finally{b.recycle();}
 }
 private CabinetTransfer(){}
}
