package local.doseclock.med;

import android.content.Context;
import android.graphics.*;
import android.view.*;

final class PackageCropView extends View {
 private final Bitmap image;
 private final RectF display=new RectF();
 private final RectF area=new RectF();
 private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
 private final float scale;
 private int handle=-1;
 private float lastX,lastY;
 PackageCropView(Context context,Bitmap image,RectF selection){
  super(context); this.image=image;scale=getResources().getDisplayMetrics().density;
  area.set(selection==null?new RectF(.06f,.06f,.94f,.94f):selection);
  setContentDescription(getContext().getString(local.doseclock.med.next.R.string.crop_hint));
  setFocusable(true);
 }
 RectF selection(){return new RectF(area);}
 void reset(){area.set(0,0,1,1);invalidate();}
 @Override protected void onDraw(Canvas c){
  super.onDraw(c);
  float inset=18*scale,s=Math.min((getWidth()-2*inset)/image.getWidth(),(getHeight()-2*inset)/image.getHeight());
  if(s<=0)return;
  float w=s*image.getWidth(),h=s*image.getHeight(),x=(getWidth()-w)/2,y=(getHeight()-h)/2;
  display.set(x,y,x+w,y+h); p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE);
  c.drawBitmap(image,null,display,p);
  float l=x+w*area.left,r=x+w*area.right,t=y+h*area.top,b=y+h*area.bottom;
  p.setColor(0xa0000000); c.drawRect(x,y,x+w,t,p); c.drawRect(x,b,x+w,y+h,p); c.drawRect(x,t,l,b,p); c.drawRect(r,t,x+w,b,p);
  p.setStrokeWidth(2*scale);p.setColor(Color.WHITE);p.setStyle(Paint.Style.STROKE);c.drawRect(l,t,r,b,p);
  p.setStyle(Paint.Style.FILL);
  for(float xx:new float[]{l,r}) for(float yy:new float[]{t,b}){
   p.setColor(0xff514478);c.drawCircle(xx,yy,7*scale,p);p.setColor(Color.WHITE);c.drawCircle(xx,yy,3*scale,p);
  }
 }
 private float clamp(float x,float min,float max){return Math.max(min,Math.min(x,max));}
 @Override public boolean onTouchEvent(android.view.MotionEvent e){
  if(display.isEmpty())return false;
  float x=(e.getX()-display.left)/display.width(),y=(e.getY()-display.top)/display.height();
  switch(e.getActionMasked()){
   case MotionEvent.ACTION_DOWN:
    float best=26*26*scale*scale;
    for(int i=0;i<4;i++){float dx=(x-((i&1)==0?area.left:area.right))*display.width(),dy=(y-(i<2?area.top:area.bottom))*display.height(),d=dx*dx+dy*dy;
     if(d<=best){handle=i;best=d;}}
    if(handle<0&&area.contains(x,y))handle=4;
    if(handle<0)return false;lastX=x;lastY=y;
    if(getParent()!=null)getParent().requestDisallowInterceptTouchEvent(true);return true;
   case MotionEvent.ACTION_MOVE:
    if(handle<0)return false;
    float dx=x-lastX,dy=y-lastY;
    if(handle==4)area.offset(clamp(dx,-area.left,1-area.right),clamp(dy,-area.top,1-area.bottom));
    else {
     if((handle&1)==0)area.left=clamp(area.left+dx,0,area.right-.08f);else area.right=clamp(area.right+dx,area.left+.08f,1);
     if(handle<2)area.top=clamp(area.top+dy,0,area.bottom-.08f);else area.bottom=clamp(area.bottom+dy,area.top+.08f,1);
    }
    lastX=x;lastY=y;invalidate();return true;
   case MotionEvent.ACTION_UP:
   case MotionEvent.ACTION_CANCEL:
    if(handle<0)return false;handle=-1;performClick();return true;
  }
  return true;
 }
 @Override public boolean performClick(){super.performClick();return true;}
}
