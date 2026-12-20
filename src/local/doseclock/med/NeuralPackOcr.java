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
 static PhotoPack run(AssetManager assets,Bitmap original) throws IOException,OrtException {
  OrtEnvironment env=OrtEnvironment.getEnvironment();
  try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
   options.setIntraOpNumThreads(2); options.setInterOpNumThreads(1);
   options.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR);
   try(OrtSession det=env.createSession(read(assets,"pack-det.onnx"),options);
       OrtSession rec=env.createSession(read(assets,"pack-rec.onnx"),options)){
    String[] alphabet=new String(read(assets,"pack-cyrillic.txt"),StandardCharsets.UTF_8).split("\n",-1);
    float scale=960f/Math.max(original.getWidth(),original.getHeight());
    int w=Math.max(32,32*Math.round(original.getWidth()*scale/32)),h=Math.max(32,32*Math.round(original.getHeight()*scale/32));
    float[] input=tensor(original,w,h,w,true);
    ArrayList<Box> boxes;
    try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(input),new long[]{1,3,h,w});
        OrtSession.Result result=det.run(Collections.singletonMap(det.getInputNames().iterator().next(),t))){
     boxes=boxes(((float[][][][])result.get(0).getValue())[0][0]);
    }
    PackPhotoOcr.Acc result=new PackPhotoOcr.Acc();
    int n=0;
    for(Box box:boxes){
     if(Thread.currentThread().isInterrupted()||n++>=32)break;
     Bitmap line=crop(original,box,w,h);
     if(line==null)continue;
     try{
      int rw=Math.max(4,Math.min(960,(int)Math.ceil(48.*line.getWidth()/line.getHeight()))),width=Math.max(320,rw);
      float[] pixels=tensor(line,rw,48,width,false);
      try(OnnxTensor t=OnnxTensor.createTensor(env,FloatBuffer.wrap(pixels),new long[]{1,3,48,width});
          OrtSession.Result output=rec.run(Collections.singletonMap(rec.getInputNames().iterator().next(),t))){
       float[][] steps=((float[][][])output.get(0).getValue())[0];
       StringBuilder txt=new StringBuilder(); int prev=0,chars=0;float confidence=0,minDigit=1;
       for(float[] scores:steps){
        int best=0;for(int z=1;z<scores.length;z++)if(scores[z]>scores[best])best=z;
        if(best!=0&&best!=prev&&best<alphabet.length){
         String c=alphabet[best];txt.append(c);confidence+=scores[best];chars++;
         if(c.matches("[0-9]"))minDigit=Math.min(minDigit,scores[best]);
        }
        prev=best;
       }
       if(chars==0)continue;
       float avg=confidence/chars; String raw=txt.toString().trim();
       if(avg>=.80f&&minDigit>=.90f)result.accept(PhotoPack.parse(raw));
       if(avg>=.78f)result.line(raw,avg*100,box.height/h);
      }
     }finally{line.recycle();}
    }
    return result.finish(true);
   }
  }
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
  int w=p[0].length,h=p.length;boolean[] visited=new boolean[w*h];int[] queue=new int[w*h];
  ArrayList<Box> out=new ArrayList<>();
  for(int i=0;i<visited.length;i++){
   if(visited[i]||p[i/w][i%w]<=.30f)continue;
   queue[0]=i;visited[i]=true;int tail=1;
   double sx=0,sy=0,xx=0,yy=0,xy=0,prob=0;
   for(int front=0;front<tail;front++){
    int a=queue[front],x=a%w,y=a/w;sx+=x;sy+=y;xx+=x*x;yy+=y*y;xy+=x*y;prob+=p[y][x];
    for(int j=Math.max(0,y-1);j<=Math.min(h-1,y+1);j++)
     for(int k=Math.max(0,x-1);k<=Math.min(w-1,x+1);k++){
      int b=j*w+k;if(!visited[b]&&p[j][k]>.30f){visited[b]=true;queue[tail++]=b;}
     }
   }
   if(tail<24||prob/tail<.49||tail>w*h/4)continue;
   float x=(float)(sx/tail),y=(float)(sy/tail);
   double angle=.5*Math.atan2(2*(xy-sx*sy/tail),xx-yy-(sx*sx-sy*sy)/tail);
   float c=(float)Math.cos(angle),s=(float)Math.sin(angle);
   float x0=0,x1=0,y0=0,y1=0;
   for(int k=0;k<tail;k++){
    float dx=queue[k]%w-x,dy=queue[k]/w-y,rx=dx*c+dy*s,ry=-dx*s+dy*c;
    x0=Math.min(x0,rx);x1=Math.max(x1,rx);y0=Math.min(y0,ry);y1=Math.max(y1,ry);
   }
   float bw=x1-x0,bh=y1-y0;if(Math.min(bw,bh)<3||bw<9)continue;
   float pad=1.5f*bw*bh/(2*(bw+bh));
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
  if(cw<5||ch<4)return null;
  float shrink=Math.min(1,960f/Math.max(cw,ch));cw=Math.max(5,Math.round(cw*shrink));ch=Math.max(4,Math.round(ch*shrink));
  Matrix m=new Matrix();
  if(!m.setPolyToPoly(from,0,new float[]{0,0,cw,0,cw,ch,0,ch},0,4))return null;
  Bitmap bmap=Bitmap.createBitmap(cw,ch,Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(bmap);canvas.drawColor(Color.WHITE);
  canvas.drawBitmap(original,m,new Paint(Paint.FILTER_BITMAP_FLAG));return bmap;
 }
 private NeuralPackOcr(){}
}
