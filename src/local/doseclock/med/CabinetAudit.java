package local.doseclock.med;

import android.app.*;
import android.app.job.*;
import android.content.*;
import android.graphics.*;
import android.os.Build;
import local.doseclock.med.next.R;
import static android.graphics.Paint.Style.*;

public final class CabinetAudit extends JobService {
 static final int ID=51133, NOTICE=98980;static final String CHANNEL="cabinet_review", OPEN="local.doseclock.med.next.OPEN_CABINET";
 static final String NOTE="audit_note";static final int COUNT=10;static final String ENABLED="monthly_audit";static final long MONTH=30L*86400000;
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("cabinet_review",MODE_PRIVATE);}
 static boolean enabled(Context c){return prefs(c).getBoolean(ENABLED,true);}
 static void schedule(Context c){
  JobScheduler js=c.getSystemService(JobScheduler.class);if(js==null)return;
  if(!enabled(c)){js.cancel(ID);c.getSystemService(NotificationManager.class).cancel(NOTICE);return;}
  if(js.getPendingJob(ID)==null)js.schedule(new JobInfo.Builder(ID,new ComponentName(c,CabinetAudit.class)).setPersisted(true).setPeriodic(MONTH).build());
 }
 @Override public boolean onStartJob(JobParameters p){if(enabled(this))announce(this);return false;}
 @Override public boolean onStopJob(JobParameters p){return false;}
 static void announce(Context c){
  NotificationManager n=c.getSystemService(NotificationManager.class);
  if(!n.areNotificationsEnabled())return;
  NotificationChannel channel=new NotificationChannel(CHANNEL,Copy.text(c,R.string.audit_title),NotificationManager.IMPORTANCE_DEFAULT);
  channel.setDescription(Copy.text(c,R.string.audit_body));n.createNotificationChannel(channel);
  if(n.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)return;
  int i=Math.floorMod(prefs(c).getInt("next_note",0),COUNT);
  String text=caption(c,i);
  Bitmap icon=art(i,true),picture=art(i,false);
  Intent intent=new Intent(c,Main.class).setAction(OPEN).putExtra(NOTE,i).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent open=PendingIntent.getActivity(c,NOTICE,intent,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  Notification.Builder b=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.pill_face_notice).setLargeIcon(icon)
   .setContentTitle(Copy.text(c,R.string.audit_title)).setContentText(text).setContentIntent(open).setAutoCancel(true)
   .setCategory(Notification.CATEGORY_REMINDER).setVisibility(Notification.VISIBILITY_PRIVATE);
  b.setStyle(new Notification.BigPictureStyle().bigPicture(picture).setSummaryText(text));
  n.notify(NOTICE,b.build());prefs(c).edit().putInt("next_note",(i+1)%COUNT).apply();
 }
 static String caption(Context c,int i){return Copy.appearance(c).getResources().getStringArray(R.array.audit_lines)[i];}
 static Bitmap art(int i,boolean square){
  Bitmap out=Bitmap.createBitmap(square?160:560,square?160:300,Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(out);float scale=square?1.33f:2.22f;c.translate(out.getWidth()/2f,out.getHeight()/2f);c.scale(scale,scale);
  int[] bg={0xffe6defd,0xffdce9ff,0xffffead3,0xffe2e4ff,0xffffdfe9,0xffede0fa,0xffe1e9fa,0xffeee0ff,0xffffe2ec,0xffdceff0};
  int[] colors={0xff754abd,0xff445caa,0xffa6532d,0xff5d50af,0xff983e70,0xff6d458b,0xff3d6287,0xff6e49ac,0xff9f4663,0xff30777b};
  int ink=0xff25213a,white=0xfffffaff,m=colors[i],accent=bg[i];Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
  c.drawColor(accent);fill(p,0x24ffffff);c.drawCircle(-28,-26,45,p);c.drawCircle(49,26,34,p);
  for(int z=0;z<5;z++){fill(p,m&0x55ffffff);c.drawCircle(-52+z*24,(z%2==0?47:-45),2.4f,p);}
  fill(p,0x2226213c);c.drawOval(-40,33,26,42,p);
  c.save();c.translate(-13,0);c.rotate(new int[]{-25,-18,-26,-12,-29,-16,-23,-17,-22,-12}[i]);
  Path shell=new Path();shell.addRoundRect(-30,-16,30,16,16,16,Path.Direction.CW);
  fill(p,white);c.drawPath(shell,p);
  c.save();c.clipPath(shell);fill(p,m);c.drawRect(1,-18,32,20,p);c.restore();
  stroke(p,ink,2.1f);c.drawPath(shell,p);c.drawLine(1,-16,1,16,p);
  fill(p,ink);c.drawCircle(-17,-2,1.9f,p);stroke(p,ink,1.6f);c.drawLine(-10,-2,-6,-2,p);c.drawArc(-17,0,-6,9,14,145,false,p);
  stroke(p,white,1.4f);c.drawArc(14,-12,25,-1,255,67,false,p);
  c.restore();
  stroke(p,ink,1.9f);c.drawLine(12,6,25,11,p);c.drawLine(-31,11,-38,22,p);
  final float x=35,y=9;c.save();c.translate(x,y);
  fill(p,white);
  switch(i){
   case 0:
    c.drawCircle(-2,-5,9,p);stroke(p,m,3);c.drawCircle(-2,-5,9,p);c.drawLine(5,2,13,10,p);break;
   case 1:
    c.drawRoundRect(-9,-16,11,12,3,3,p);stroke(p,m,2);c.drawRoundRect(-9,-16,11,12,3,3,p);c.drawLine(-6,-3,-3,0,p);c.drawLine(-3,0,6,-8,p);c.drawLine(-5,5,7,5,p);break;
   case 2:
    c.drawCircle(0,-6,11,p);stroke(p,m,2);c.drawCircle(0,-6,11,p);c.drawLine(0,-6,0,-12,p);c.drawLine(0,-6,5,-4,p);break;
   case 3:
    c.drawRoundRect(-10,-11,11,10,3,3,p);stroke(p,m,2);c.drawRoundRect(-10,-11,11,10,3,3,p);c.drawLine(-10,-4,11,-4,p);c.drawLine(-4,-13,-4,-8,p);c.drawLine(5,-13,5,-8,p);break;
   case 4:
    c.drawRoundRect(-9,-13,9,14,3,3,p);stroke(p,m,2);c.drawRoundRect(-9,-13,9,14,3,3,p);c.drawLine(-9,-6,9,-6,p);c.drawLine(-4,7,4,7,p);fill(p,m);for(int a=-3;a<=3;a+=6)for(int b=-1;b<5;b+=4)c.drawCircle(a,b,1.3f,p);break;
   case 5:
    c.drawRoundRect(-11,-9,10,9,3,3,p);stroke(p,m,2);c.drawRoundRect(-11,-9,10,9,3,3,p);c.drawArc(6,-6,16,5,265,185,false,p);c.drawLine(-6,-14,-4,-17,p);c.drawLine(1,-14,3,-17,p);break;
   case 6:
    c.drawRoundRect(-12,-7,11,9,3,3,p);stroke(p,m,2);c.drawRoundRect(-12,-7,11,9,3,3,p);c.drawRoundRect(-6,-12,4,-7,2,2,p);c.drawLine(-4,1,3,1,p);c.drawLine(-.5f,-3,-.5f,5,p);break;
   case 7:
    c.drawRoundRect(-11,-9,11,9,1,1,p);stroke(p,m,1.9f);c.drawRoundRect(-11,-9,11,9,1,1,p);c.drawLine(-11,-9,0,0,p);c.drawLine(0,0,11,-9,p);break;
   case 8:
    c.rotate(-18);c.drawRoundRect(-11,-5,12,5,2,2,p);stroke(p,m,1.8f);c.drawRoundRect(-11,-5,12,5,2,2,p);for(int a=-7;a<=8;a+=4)c.drawLine(a,-4,a,0,p);break;
   default:
    fill(p,m);Path star=new Path();for(int a=0;a<8;a++){double angle=a*Math.PI/4;float r=(a%2==0?13:4),u=(float)(r*Math.cos(angle)),v=(float)(r*Math.sin(angle));if(a==0)star.moveTo(u,v);else star.lineTo(u,v);}star.close();c.drawPath(star,p);break;
  }
  c.restore();return out;
 }
 private static void fill(Paint p,int col){p.setStyle(FILL);p.setColor(col);}
 private static void stroke(Paint p,int col,float w){p.setStyle(STROKE);p.setColor(col);p.setStrokeWidth(w);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
}
