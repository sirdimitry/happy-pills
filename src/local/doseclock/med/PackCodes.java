
package local.doseclock.med;

import android.graphics.Bitmap;
import android.content.Context;
import local.doseclock.med.next.R;
import android.os.Bundle;
import com.google.zxing.*;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.common.GlobalHistogramBinarizer;
import java.time.*;
import java.util.*;

final class PackCodes {
 static final class Result {
  String gtin="",serial="",expiry="";
  boolean ean,dm,qr,conflict;
  boolean recognized(){return conflict||ean||dm||qr;}
  String display(Context c){
   if(conflict)return c.getString(R.string.code_conflict);
   if(!ean&&!dm)return qr?c.getString(R.string.qr_read):"";
   String name=ean&&dm?c.getString(R.string.barcode_and_dm):dm?"Data Matrix":c.getString(R.string.barcode);
   return name+(gtin.isEmpty()?c.getString(R.string.recognized):" · "+gtin)+c.getString(R.string.code_review);
  }
  void save(Bundle b){b.putString("code_gtin",gtin);b.putString("code_serial",serial);b.putString("code_expiry",expiry);b.putBoolean("code_ean",ean);b.putBoolean("code_dm",dm);b.putBoolean("code_qr",qr);b.putBoolean("code_conflict",conflict);}
  static Result restore(Bundle b){if(!b.containsKey("code_gtin"))return null;Result r=new Result();r.gtin=b.getString("code_gtin","");r.serial=b.getString("code_serial","");r.expiry=b.getString("code_expiry","");r.ean=b.getBoolean("code_ean");r.dm=b.getBoolean("code_dm");r.qr=b.getBoolean("code_qr");r.conflict=b.getBoolean("code_conflict");return r;}
 }
 static Result decode(Bitmap bitmap){
  Result out=new Result();
  int w=bitmap.getWidth(),h=bitmap.getHeight();
  int[] pixels=new int[w*h];bitmap.getPixels(pixels,0,w,0,0,w,h);
  RGBLuminanceSource image=new RGBLuminanceSource(w,h,pixels);
  com.google.zxing.Result e=read(image,Arrays.asList(BarcodeFormat.EAN_13,BarcodeFormat.EAN_8,BarcodeFormat.UPC_A,BarcodeFormat.UPC_E));
  com.google.zxing.Result d=read(image,Collections.singletonList(BarcodeFormat.DATA_MATRIX));
  if(d==null)d=locateMatrix(image);
  if(e==null&&d==null)out.qr=read(image,Collections.singletonList(BarcodeFormat.QR_CODE))!=null;
  return decoded(out,e,d);
 }
 static Result decodePreview(byte[] data,int w,int h){
  int size=Math.min(w,h)*4/5;
  if(size<80||data.length<w*h)return new Result();
  LuminanceSource frame=new PlanarYUVLuminanceSource(data,w,h,(w-size)/2,(h-size)/2,size,size,false);
  Map<DecodeHintType,Object> matrix=map(Collections.singletonList(BarcodeFormat.DATA_MATRIX));
  Map<DecodeHintType,Object> bars=map(Arrays.asList(BarcodeFormat.EAN_13,BarcodeFormat.EAN_8,BarcodeFormat.UPC_A,BarcodeFormat.UPC_E));
  // Try the GS1 mark before the linear barcode so an in-frame expiry is not discarded.
  com.google.zxing.Result d=readBoth(frame,matrix);
  if(d==null)d=readBoth(rotate(frame),matrix);
  com.google.zxing.Result e=readBoth(frame,bars);
  if(e==null)e=readBoth(rotate(frame),bars);
  if(e==null&&d==null){
   LuminanceSource full=new PlanarYUVLuminanceSource(data,w,h,0,0,w,h,false);
   e=readBoth(full,bars);
   if(e==null)e=readBoth(rotate(full),bars);
  }
  return decoded(new Result(),e,d);
 }
 private static Result decoded(Result out,com.google.zxing.Result e,com.google.zxing.Result d){
  if(e!=null){out.ean=true;String n=e.getText();
   if(e.getBarcodeFormat()==BarcodeFormat.UPC_E)n=com.google.zxing.oned.UPCEReader.convertUPCEtoUPCA(n);
   out.gtin=normalize(n);
  }
  if(d!=null){out.dm=true;String code=d.getText();
   if(code.startsWith("]d2"))code=code.substring(3);
   if(code.startsWith(String.valueOf((char)29)))code=code.substring(1);
   if(code.length()>=16&&code.startsWith("01")){
    String gtin=normalize(code.substring(2,16));
    if(!gtin.isEmpty()){
     out.conflict=!out.gtin.isEmpty()&&!out.gtin.equals(gtin);out.gtin=gtin;
     if(code.startsWith("21",16)){int end=code.indexOf(29,18);if(end>18&&end-18<=20)out.serial=gtin+":"+code.substring(18,end);}
     for(String part:code.substring(16).split(String.valueOf((char)29))){
      if(part.startsWith("17")&&part.length()>=8)out.expiry=expiry(part.substring(2,8));
     }
    }
   }
  }return out;
 }
 static String normalize(String n){
  if(!n.matches("[0-9]{8}|[0-9]{12,14}"))return "";
  int sum=0;for(int i=n.length()-2;i>=0;i--)sum+=(n.charAt(i)-'0')*((n.length()-i)%2==0?3:1);
  if((10-sum%10)%10!=n.charAt(n.length()-1)-'0')return "";
  return ("00000000000000"+n).substring(n.length());
 }
 static String expiry(String data){
  try{if(!data.matches("[0-9]{6}"))return "";int y=2000+Integer.parseInt(data.substring(0,2)),m=Integer.parseInt(data.substring(2,4)),d=Integer.parseInt(data.substring(4,6));if(d==0)return YearMonth.of(y,m).toString();return LocalDate.of(y,m,d).toString();}catch(RuntimeException invalid){return "";}
 }
 private static com.google.zxing.Result locateMatrix(RGBLuminanceSource image){
  final Map<DecodeHintType,Object> hints=map(Collections.singletonList(BarcodeFormat.DATA_MATRIX));
  int w=image.getWidth(),h=image.getHeight(),small=Math.min(w,h);
  ArrayList<LuminanceSource> search=new ArrayList<>();
  // The detector starts near the middle of its input; overlap smaller inputs
  // so a displaced symbol ends up close to the middle of at least one.
  if(small>=120){
   for(int span:new int[]{small*2/3,small*2/5}){
    for(int y:new int[]{2,1,3,0,4})for(int x:new int[]{2,1,3,0,4}){
     int l=(w-span)*x/4,t=(h-span)*y/4;
     LuminanceSource tile=image.crop(l,t,span,span);
     com.google.zxing.Result r=readBoth(tile,hints);if(r!=null)return r;
     search.add(tile);
    }
   }
  }
  search.add(0,image);
  for(LuminanceSource tile:search){
   // On dotted marks, connect the tiny gaps between ink dots before looking
   // for the L border. Try several bounded radii without changing the saved image.
   int tw=tile.getWidth(),th=tile.getHeight(),max=Math.max(tw,th);
   int sw=Math.min(tw,Math.max(1,tw*448/max)),sh=Math.min(th,Math.max(1,th*448/max));
   byte[] original=tile.getMatrix(),gray=new byte[sw*sh];
   for(int y=0;y<sh;y++)for(int x=0;x<sw;x++)gray[y*sw+x]=original[(y*th/sh)*tw+x*tw/sw];
   byte[] horizontal=new byte[gray.length],expanded=new byte[gray.length];
   for(int radius:new int[]{1,2,3,4}){
    for(int y=0;y<sh;y++)for(int x=0;x<sw;x++){
     int p=y*sw+x,v=gray[p]&255;
     for(int k=Math.max(0,x-radius);k<=Math.min(sw-1,x+radius);k++)v=Math.min(v,gray[y*sw+k]&255);
     horizontal[p]=(byte)v;
    }
    for(int y=0;y<sh;y++)for(int x=0;x<sw;x++){
     int p=y*sw+x,v=horizontal[p]&255;
     for(int k=Math.max(0,y-radius);k<=Math.min(sh-1,y+radius);k++)v=Math.min(v,horizontal[k*sw+x]&255);
     expanded[p]=(byte)v;
    }
    LuminanceSource candidate=new PlanarYUVLuminanceSource(expanded,sw,sh,0,0,sw,sh,false);
    com.google.zxing.Result r=readBoth(candidate,hints);if(r!=null)return r;
   }
  }
  return null;
 }
 private static Map<DecodeHintType,Object> map(List<BarcodeFormat> formats){
  Map<DecodeHintType,Object> hints=new EnumMap<>(DecodeHintType.class);
  hints.put(DecodeHintType.POSSIBLE_FORMATS,formats);hints.put(DecodeHintType.TRY_HARDER,true);hints.put(DecodeHintType.ALSO_INVERTED,true);return hints;
 }
 private static com.google.zxing.Result read(RGBLuminanceSource source,List<BarcodeFormat> formats){
  Map<DecodeHintType,Object> hints=map(formats);
  LuminanceSource current=source;
  for(int i=0;i<4;i++){com.google.zxing.Result r=readBoth(current,hints);if(r!=null)return r;if(i<3)current=rotate(current);}
  return null;
 }
 private static com.google.zxing.Result readBoth(LuminanceSource source,Map<DecodeHintType,Object> hints){
  try{return new MultiFormatReader().decode(new BinaryBitmap(new HybridBinarizer(source)),hints);}catch(NotFoundException e){}
  try{return new MultiFormatReader().decode(new BinaryBitmap(new GlobalHistogramBinarizer(source)),hints);}catch(NotFoundException e){}
  return null;
 }
 private static LuminanceSource rotate(LuminanceSource source){
  // RGBLuminanceSource itself does not support rotation. Keep the fallback local
  // so a missed linear barcode never aborts the Data Matrix/QR attempts.
  int w=source.getWidth(),h=source.getHeight();byte[] before=source.getMatrix(),after=new byte[w*h];
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)after[(w-1-x)*h+y]=before[y*w+x];
  return new PlanarYUVLuminanceSource(after,h,w,0,0,h,w,false);
 }
}