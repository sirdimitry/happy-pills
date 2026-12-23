package local.doseclock.med;

import ai.onnxruntime.*;
import android.content.res.AssetManager;
import android.graphics.*;
import java.util.*;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;

final class NeuralPackOcr {
 private static final float[] MEAN={.485f,.456f,.406f}, STD={.229f,.224f,.225f};
 private static byte[] read(AssetManager assets,String name) throws IOException {
  try(InputStream in=assets.open(name);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buffer=new byte[32768]; int count;
   while((count=in.read(buffer))!=-1)out.write(buffer,0,count);
   return out.toByteArray();
  }
 }
 // v6 Tiny is the fast detector and Latin recognizer. v6 has no Cyrillic;
 // v5 East-Slavic remains a separate recognizer, never a character-by-character merge.
 static PhotoPack run(AssetManager assets,Bitmap original) throws IOException,OrtException {
  OrtEnvironment env=OrtEnvironment.getEnvironment();
  try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
   options.setIntraOpNumThreads(2); options.setInterOpNumThreads(1);
   options.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR);
   try(OrtSession det=env.createSession(read(assets,"pack-tiny-det.onnx"),options);
       OrtSession latin=env.createSession(read(assets,"pack-tiny-rec.onnx"),options);
       OrtSession east=env.createSession(read(assets,"pack-eslav-rec.onnx"),options)){
    String[] latinAlphabet=dictionary(assets,"pack-tiny-dict.txt");
    String[] eastAlphabet=dictionary(assets,"pack-eslav-dict.txt");
    int ow=original.getWidth(),oh=original.getHeight();
    double scale=Math.min(1.0,1920.0/Math.max(ow,oh));
    if(Math.min(ow,oh)*scale<736)scale=Math.min(736.0/Math.min(ow,oh),1920.0/Math.max(ow,oh));
    // Bound the image tensor and probability map on older devices.
    scale=Math.min(scale,Math.sqrt(1500000.0/(ow*(double)oh)));
    int w=Math.max(32,32*(int)Math.round(ow*scale/32)),h=Math.max(32,32*(int)Math.round(oh*scale/32));
    float[] input=tensor(original,w,h,w,true);
    ArrayList<Box> boxes;
    try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(input),new long[]{1,3,h,w});
        OrtSession.Result result=det.run(Collections.singletonMap(det.getInputNames().iterator().next(),t))){
     float[][] map=((float[][][][])result.get(0).getValue())[0][0];
     boxes=boxes(map);
     if(map[0].length!=w||map.length!=h)
      throw new IOException("Unexpected detector output dimensions");
    }
    PackPhotoOcr.Acc result=new PackPhotoOcr.Acc();
    int n=0;long stop=android.os.SystemClock.elapsedRealtime()+18000;
    for(Box box:boxes){
     if(Thread.currentThread().isInterrupted()||n++>=32||android.os.SystemClock.elapsedRealtime()>stop)break;
     Bitmap line=crop(original,box,w,h);
     if(line==null)continue;
     try{
      int rw=Math.max(4,Math.min(960,(int)Math.ceil(48.*line.getWidth()/line.getHeight()))),width=Math.max(320,((rw+7)/8)*8);
      float[] pixels=tensor(line,rw,48,width,false);
      Line l=recognize(env,latin,pixels,width,latinAlphabet);
      Line e=recognize(env,east,pixels,width,eastAlphabet);
      // Numeric facts come from complete, confident readings, not visual similarity
      // or filling in a spelling from another script. Conflicting readings remain ambiguous.
      addFields(result,l);addFields(result,e);
      // Suppress Latin look-alikes of a clearly Cyrillic title; keep best real
      // alternative, but a title is only a suggested spelling until confirmation.
      boolean cyrillic=e.cyrillic()>=2&&e.confidence>=.70f;
      if(cyrillic){result.line(e.text,e.confidence*100,box.height/h);}
      else{
       Line best=l.confidence>=e.confidence?l:e;
       if(best.confidence>=.78f)result.line(best.text,best.confidence*100,box.height/h);
       Line other=best==l?e:l;
       if(other.confidence>=.78f&&!other.text.equalsIgnoreCase(best.text))
        result.line(other.text,other.confidence*100,box.height/h);
      }
     }finally{line.recycle();}
    }
    return result.finish(true);
   }
  }
 }
 private static String[] dictionary(AssetManager assets,String file)throws IOException{
  ArrayList<String> words=new ArrayList<>();words.add("");
  try(BufferedReader r=new BufferedReader(new InputStreamReader(assets.open(file),StandardCharsets.UTF_8))){
   String word;while((word=r.readLine())!=null)words.add(word);
  }
  words.add(" ");return words.toArray(new String[0]);
 }
 private static final class Line {
  final String text;final float confidence,minDigit;final float[] evidence;
  Line(String text,float confidence,float minDigit,float[] evidence){this.text=text;this.confidence=confidence;this.minDigit=minDigit;this.evidence=evidence;}
  int cyrillic(){int n=0;for(int i=0;i<text.length();i++)if(Character.UnicodeScript.of(text.charAt(i))==Character.UnicodeScript.CYRILLIC)n++;return n;}
  boolean confidentStrength(String value){
   int i=text.toLowerCase(Locale.ROOT).indexOf(value.toLowerCase(Locale.ROOT));
   if(i<0||i+value.length()>evidence.length)return false;
   for(int j=0;j<value.length();j++)if(Character.isLetter(value.charAt(j))&&evidence[i+j]<.80f)return false;
   return true;
  }
 }
 private static Line recognize(OrtEnvironment env,OrtSession session,float[] pixels,int width,String[] alphabet)throws OrtException{
  try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(pixels),new long[]{1,3,48,width});
      OrtSession.Result output=session.run(Collections.singletonMap(session.getInputNames().iterator().next(),t))){
   float[][] steps=((float[][][])output.get(0).getValue())[0];
   StringBuilder txt=new StringBuilder();ArrayList<Float> confidenceByChar=new ArrayList<>();
   int prev=0,chars=0;float confidence=0,minDigit=1;
   for(float[] scores:steps){
    if(scores.length!=alphabet.length)return new Line("",0,0,new float[0]);
    int best=0;for(int z=1;z<scores.length;z++)if(scores[z]>scores[best])best=z;
    if(best!=0&&best!=prev){
     String c=alphabet[best];float score=scores[best];txt.append(c);confidence+=score;chars++;
     for(int j=0;j<c.length();j++){confidenceByChar.add(score);if(Character.isDigit(c.charAt(j)))minDigit=Math.min(minDigit,score);}
    }
    prev=best;
   }
   String raw=txt.toString();int first=0,last=raw.length();
   while(first<last&&Character.isWhitespace(raw.charAt(first)))first++;
   while(last>first&&Character.isWhitespace(raw.charAt(last-1)))last--;
   float[] evidence=new float[last-first];for(int i=first;i<last;i++)evidence[i-first]=confidenceByChar.get(i);
   return new Line(raw.substring(first,last),chars==0?0:confidence/chars,minDigit,evidence);
  }
 }
 private static void addFields(PackPhotoOcr.Acc result,Line line){
  if(line.confidence<.80f||line.minDigit<.90f)return;
  PhotoPack parsed=PhotoPack.recognizedLine(line.text);
  // Units must be visibly recognized with sufficient confidence; "Mг" or no
  // printed unit is not repaired from medical knowledge.
  if(!parsed.fields[1].isEmpty()&&!line.confidentStrength(parsed.fields[1]))parsed.fields[1]="";
  result.accept(parsed);
 }
 private static float[] tensor(Bitmap source,int w,int h,int stride,boolean det){
  Bitmap scaled=Bitmap.createScaledBitmap(source,w,h,true);
  try{
   int[] px=new int[w*h];scaled.getPixels(px,0,w,0,0,w,h);
   float[] data=new float[3*stride*h];
   for(int y=0;y<h;y++)for(int x=0;x<w;x++){
    int c=px[y*w+x],p=y*stride+x;
    for(int k=0;k<3;k++){
     float b=((c>>(k*8))&255)/255f;
     data[p+k*stride*h]=det?(b-MEAN[k])/STD[k]:2f*b-1f;
    }
   }
   return data;
  }finally{if(scaled!=source)scaled.recycle();}
 }
 private static final class Box {
  final float cx,cy,c,s,x0,x1,y0,y1,height; final int area;
  Box(float cx,float cy,float c,float s,float x0,float x1,float y0,float y1,int area){
   this.cx=cx;this.cy=cy;this.c=c;this.s=s;this.x0=x0;this.x1=x1;this.y0=y0;this.y1=y1;this.height=y1-y0;this.area=area;
  }
 }
 private static ArrayList<Box> boxes(float[][] p){
  int w=p[0].length,h=p.length;boolean[] visited=new boolean[w*h],mask=new boolean[w*h];int[] queue=new int[w*h];
  // Official PP-OCRv6 detector thresholds, with conservative one-pixel dilation.
  for(int y=0;y<h;y++)for(int x=0;x<w;x++)if(p[y][x]>.20f){
   int i=y*w+x;mask[i]=true;
   if(x+1<w)mask[i+1]=true;if(y+1<h)mask[i+w]=true;
   if(y+1<h&&x+1<w)mask[i+w+1]=true;
  }
  ArrayList<Box> out=new ArrayList<>();
  for(int i=0;i<visited.length;i++){
   if(visited[i]||!mask[i])continue;
   queue[0]=i;visited[i]=true;int tail=1;
   double sx=0,sy=0,xx=0,yy=0,xy=0,prob=0;
   for(int front=0;front<tail;front++){
    int a=queue[front],x=a%w,y=a/w;sx+=x;sy+=y;xx+=x*x;yy+=y*y;xy+=x*y;prob+=p[y][x];
    for(int j=Math.max(0,y-1);j<=Math.min(h-1,y+1);j++)
     for(int k=Math.max(0,x-1);k<=Math.min(w-1,x+1);k++){
      int b=j*w+k;if(!visited[b]&&mask[b]){visited[b]=true;queue[tail++]=b;}
     }
   }
   if(tail<12||prob/tail<.40||tail>w*h/4)continue;
   float x=(float)(sx/tail),y=(float)(sy/tail);
   double angle=.5*Math.atan2(2*(xy-sx*sy/tail),xx-yy-(sx*sx-sy*sy)/tail);
   float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
   float x0=0,x1=0,y0=0,y1=0;
   for(int k=0;k<tail;k++){
    float dx=queue[k]%w-x,dy=queue[k]/w-y,rx=dx*c+dy*s,ry=-dx*s+dy*c;
    x0=Math.min(x0,rx);x1=Math.max(x1,rx);y0=Math.min(y0,ry);y1=Math.max(y1,ry);
   }
   float bw=x1-x0+1,bh=y1-y0+1;if(Math.min(bw,bh)<3||bw<5)continue;
   float pad=1.4f*bw*bh/(2*(bw+bh));
   out.add(new Box(x,y,c,s,x0-pad,x1+pad,y0-pad,y1+pad,tail));
  }
  out.sort((a,b)->Integer.compare(b.area,a.area));return out;
 }
 private static Bitmap crop(Bitmap original,Box b,int w,int h){
  float fx=(float)original.getWidth()/w,fy=(float)original.getHeight()/h;
  float[] from=new float[8];float[] x={b.x0,b.x1,b.x1,b.x0},y={b.y0,b.y0,b.y1,b.y1};
  for(int k=0;k<4;k++){
   from[2*k]=(b.cx+x[k]*b.c-y[k]*b.s)*fx;from[2*k+1]=(b.cy+x[k]*b.s+y[k]*b.c)*fy;
  }
  int cw=(int)Math.ceil(Math.hypot((b.x1-b.x0)*b.c*fx,(b.x1-b.x0)*b.s*fy));
  int ch=(int)Math.ceil(Math.hypot(b.height*b.s*fx,b.height*b.c*fy));
  if(cw<10||ch<6||cw/(float)ch>40||ch/(float)cw>8)return null;
  float shrink=Math.min(1,Math.min(1600f/cw,800f/ch));cw=Math.max(8,Math.round(cw*shrink));ch=Math.max(8,Math.round(ch*shrink));
  Matrix m=new Matrix();
  if(!m.setPolyToPoly(from,0,new float[]{0,0,cw,0,cw,ch,0,ch},0,4))return null;
  Bitmap bmap=Bitmap.createBitmap(cw,ch,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(bmap);canvas.drawColor(Color.WHITE);
  canvas.drawBitmap(original,m,new Paint(Paint.FILTER_BITMAP_FLAG));return bmap;
 }
 private NeuralPackOcr(){}
}
