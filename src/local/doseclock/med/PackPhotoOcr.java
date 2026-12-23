package local.doseclock.med;

import android.graphics.*;
import com.googlecode.tesseract.android.*;
import java.util.*;

final class PackPhotoOcr {
 private static final int LINE=2;
 private static final class Candidate {
  final String text;final float score;int seen=1;
  Candidate(String text,float score){this.text=text;this.score=score;}
 }
 static final class Acc {
  final Set<Integer> quantities=new LinkedHashSet<>();
  final LinkedHashMap<String,Candidate> candidates=new LinkedHashMap<>();
  final Set<String> names=new LinkedHashSet<>(),strengths=new LinkedHashSet<>(),volumes=new LinkedHashSet<>();
  boolean strengthConflict=false;
  void accept(PhotoPack p){
   strengthConflict|=p.strengthConflict;
   quantities.addAll(p.quantities);if(!p.fields[0].isEmpty())names.add(p.fields[0]);
   if(!p.fields[1].isEmpty())strengths.add(p.fields[1]);if(!p.fields[4].isEmpty())volumes.add(p.fields[4]);
  }
  void line(String raw,float confidence,float size){
   String t=PhotoPack.titleFromLine(raw);if(t.isEmpty()||confidence<39f)return;
   String k=t.toLowerCase(Locale.ROOT);
   float letters=0,upper=0;for(int i=0;i<t.length();i++)if(Character.isLetter(t.charAt(i))){letters++;if(Character.isUpperCase(t.charAt(i)))upper++;}
   float score=confidence*.55f+Math.min(size,.16f)*260f+((letters>0&&upper/letters>.8f)?8f:0f);
   Candidate old=candidates.get(k);Candidate next=new Candidate(t,score);
   if(old==null)candidates.put(k,next);
   else if(score>old.score){next.seen=old.seen+1;candidates.put(k,next);}else old.seen++;
  }
  String unique(Set<String> s){return s.size()==1?s.iterator().next():"";}
  PhotoPack finish(){return finish(false);}
  PhotoPack finish(boolean neural){
   ArrayList<Candidate> list=new ArrayList<>(candidates.values());
   list.sort((a,b)->Float.compare(b.score+Math.min(3,b.seen)*2f,a.score+Math.min(3,a.seen)*2f));
   String[] visible=list.stream().filter(x->x.score>=35f).limit(5).map(x->x.text).toArray(String[]::new);
   String name=unique(names);
   if(name.isEmpty()&&names.isEmpty()&&!list.isEmpty()){
    Candidate a=list.get(0);float second=list.size()>1?list.get(1).score:0;
    if(a.score>=74&&(a.seen>=2||neural)&&a.score>=second+9)name=a.text;
   }
   boolean conflict=strengthConflict||PhotoPack.conflictingStrengths(strengths);
   return new PhotoPack(visible,new String[]{name,conflict?"":PhotoPack.uniqueStrength(strengths),"","",unique(volumes)},quantities,conflict);
  }
 }
 static PhotoPack runLatin(TessBaseAPI tess,Bitmap photo){
  Acc a=new Acc();
  Bitmap whole=prepare(photo,0,0,1,1,1250,false);
  try{pass(tess,whole,11,1,a,true);}finally{whole.recycle();}
  for(float[] patch:new float[][]{
   {.10f,.32f,.89f,.60f,11},{.12f,.33f,.76f,.58f,7},
   {.12f,.35f,.76f,.57f,7},{.03f,.25f,.96f,.55f,11},
   {.05f,.43f,.95f,.71f,11}}){
   if(Thread.currentThread().isInterrupted())break;
   Bitmap tile=prepare(photo,patch[0],patch[1],patch[2],patch[3],1200,false);
   try{pass(tess,tile,(int)patch[4],patch[3]-patch[1],a,true);}finally{tile.recycle();}
  }
  a.candidates.values().removeIf(x->!PhotoPack.latinTitle(x.text));
  return a.finish();
 }
 static PhotoPack run(TessBaseAPI tess,Bitmap photo){
  Acc a=new Acc();
  Bitmap whole=prepare(photo,0,0,1,1,1150,false);
  try{pass(tess,whole,11,1,a,true);pass(tess,whole,6,1,a,false);}finally{whole.recycle();}
  // Dark lettering on a graphic often disappears in a whole-label OCR pass.
  // Search overlapping horizontal regions, and read small corner legends at a separate scale.
  for(float[] patch:new float[][]{
   {.03f,.30f,.97f,.61f,7}, {.03f,.47f,.97f,.72f,7}, {.03f,.59f,.97f,.87f,7},
   {.55f,.70f,1f,1f,11}, {0f,.72f,.55f,1f,11}, {.57f,.78f,.98f,.97f,7}}){
   if(Thread.currentThread().isInterrupted())break;
   boolean title=patch[1]<.66f;float height=patch[3]-patch[1];
   Bitmap tile=prepare(photo,patch[0],patch[1],patch[2],patch[3],title?1050:900,title);
   try{pass(tess,tile,(int)patch[4],height,a,title);}finally{tile.recycle();}
  }
  return a.finish();
 }
 private static void pass(TessBaseAPI tess,Bitmap b,int seg,float height,Acc acc,boolean title){
  tess.setPageSegMode(seg);tess.setImage(b);
  String text=tess.getUTF8Text();acc.accept(PhotoPack.parse(text));
  if(!title||text==null||text.trim().isEmpty())return;
  ResultIterator iterator=tess.getResultIterator();if(iterator==null)return;
  try{
   iterator.begin();do{
    Rect bounds=iterator.getBoundingRect(LINE);
    if(bounds!=null){float relative=(float)bounds.height()/Math.max(1,b.getHeight()-36)*height;
     if(relative>.024f&&relative<.32f)acc.line(iterator.getUTF8Text(LINE),iterator.confidence(LINE),relative);
    }
   }while(iterator.next(LINE));
  }catch(RuntimeException invalid){}finally{iterator.delete();}
 }
 private static Bitmap prepare(Bitmap b,float l,float t,float r,float bot,int target,boolean darkInk){
  int x=(int)(l*b.getWidth()),y=(int)(t*b.getHeight()),w=Math.max(1,(int)(r*b.getWidth())-x),h=Math.max(1,(int)(bot*b.getHeight())-y);
  float scale=Math.min(3.2f,Math.min((float)target/w,1350f/h));
  int aw=Math.max(1,Math.round(w*scale)),ah=Math.max(1,Math.round(h*scale)),pad=18;
  Bitmap area=Bitmap.createBitmap(aw+pad*2,ah+pad*2,Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(area);c.drawColor(Color.WHITE);
  c.drawBitmap(b,new Rect(x,y,x+w,y+h),new Rect(pad,pad,pad+aw,pad+ah),new Paint(Paint.FILTER_BITMAP_FLAG));
  int[] px=new int[aw*ah],hist=new int[256];area.getPixels(px,0,aw,pad,pad,aw,ah);
  for(int i=0;i<px.length;i++){
   int z=px[i],q=(Color.red(z)*30+Color.green(z)*59+Color.blue(z)*11)/100;
   px[i]=q;hist[q]++;
  }
  int black=percent(hist,px.length,5),white=percent(hist,px.length,darkInk?61:94);
  if(white-black<45)white=Math.min(255,black+45);int span=Math.max(1,white-black);
  for(int i=0;i<px.length;i++){
   int q=Math.max(0,Math.min(255,(px[i]-black)*255/span));
   if(darkInk)q=q>112?255:q<70?0:q;
   px[i]=Color.rgb(q,q,q);
  }
  area.setPixels(px,0,aw,pad,pad,aw,ah);return area;
 }
 private static int percent(int[] bins,int count,int pct){
  int step=Math.max(1,count*pct/100),n=0;
  for(int i=0;i<bins.length;i++){n+=bins[i];if(n>=step)return i;}
  return 255;
 }
 private PackPhotoOcr(){}
}