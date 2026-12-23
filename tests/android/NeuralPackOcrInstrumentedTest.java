package local.doseclock.med;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.os.*;
import java.io.*;
import java.util.*;

public final class NeuralPackOcrInstrumentedTest extends Instrumentation {
 public void onCreate(Bundle bundle){super.onCreate(bundle);start();}
 static boolean name(PhotoPack p,String expected){if(expected.equalsIgnoreCase(p.fields[0]))return true;for(String s:p.lines)if(expected.equalsIgnoreCase(s))return true;return false;}
 static boolean strength(PhotoPack p,String expected){return p.fields[1].replace(" ","").equalsIgnoreCase(expected.replace(" ",""));}
 static void check(boolean c,String message){if(!c)throw new AssertionError(message);}
 static String detail(PhotoPack p){return "name="+p.fields[0]+", suggestions="+Arrays.toString(p.lines)+", strength="+p.fields[1]+", count="+p.count+", countCandidates="+p.quantities+", strengthConflict="+p.strengthConflict;}
 public void onStart(){
  Bundle report=new Bundle();StringBuilder log=new StringBuilder();int failures=0;
  try{
   Context target=getTargetContext();
   String[] classes={"AppReleaseTest","CabinetInputTest","CatalogClassificationTest","CourseTest","MedicineRecapJsonTest","MedicineRecapTest","PackOrderTest","PhotoPackTest","PrescriptionFieldsTest","QuickIntakeTest"};
   for(String n:classes){try{Class.forName("local.doseclock.med."+n).getMethod("main",String[].class).invoke(null,(Object)new String[0]);log.append("PASS ").append(n).append('\n');}catch(Throwable e){failures++;log.append("FAIL ").append(n).append(": ").append(android.util.Log.getStackTraceString(e)).append('\n');}}
   Main app=(Main)startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(target,"local.doseclock.med.Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
   String[][] cases={
    {"cetrine.jpg","CETRINE","20","10 \u043c\u0433"},
    {"20_0.png","\u0410\u043c\u043e\u043a\u0441\u0438\u0446\u0438\u043b\u043b\u0438\u043d","20","1000 \u043c\u0433"},
    {"14_3.png","\u041a\u043b\u0430\u0440\u0438\u0442\u0440\u043e\u043c\u0438\u0446\u0438\u043d","14","500 \u043c\u0433"},
    {"112_2.png","\u0412\u0438\u0441\u043c\u0443\u0442","112","120 \u043c\u0433"},
    {"30_0.png","\u041c\u0435\u0442\u0435\u043e\u0441\u043f\u0430\u0437\u043c\u0438\u043b","30","60 \u043c\u0433 + 300 \u043c\u0433"},
    {"dose500.png","\u0410\u043c\u043e\u043a\u0441\u0438\u0446\u0438\u043b\u043b\u0438\u043d","20","500 \u043c\u0433"}
   };
   for(String[] c:cases){
    File f=new File(target.getCacheDir(),"qa-"+c[0]);
    try{
     try(InputStream in=getContext().getAssets().open(c[0]);OutputStream out=new FileOutputStream(f)){byte[] b=new byte[32768];for(int n;(n=in.read(b))>0;)out.write(b,0,n);}
     Bitmap bmp=BitmapFactory.decodeFile(f.getPath());check(bmp!=null,"fixture decode");
     PhotoPack raw;long t=SystemClock.elapsedRealtime();try{raw=NeuralPackOcr.run(target.getAssets(),bmp);}finally{bmp.recycle();}
     long rawMs=SystemClock.elapsedRealtime()-t;t=SystemClock.elapsedRealtime();
     PhotoPack merged=app.readCabinetPhoto(f);long mergedMs=SystemClock.elapsedRealtime()-t;
     log.append(c[0]).append(" raw ").append(rawMs).append("ms ").append(detail(raw)).append('\n');
     log.append(c[0]).append(" merged ").append(mergedMs).append("ms ").append(detail(merged)).append('\n');
     // A visibly recognized strict strength may be absent, but may never be wrong.
     check(raw.fields[1].isEmpty()||strength(raw,c[3]),"wrong raw strength "+c[0]);
     check(merged.fields[1].isEmpty()||strength(merged,c[3]),"wrong merged strength "+c[0]);
     check(name(raw,c[1]),"raw name missing "+c[0]);check(raw.count==Integer.parseInt(c[2]),"raw quantity missing/wrong "+c[0]);
     check(name(merged,c[1]),"merged name missing "+c[0]);
     // If the independent engines genuinely disagree, the only safe result is no
     // default quantity. Record it separately; never count abstention as accuracy.
     if(merged.count==-1&&merged.quantities.size()>1&&merged.quantities.contains(Integer.parseInt(c[2])))
      log.append("SAFE ABSTENTION merged quantity conflict ").append(c[0]).append('\n');
     else check(merged.count==Integer.parseInt(c[2]),"merged quantity missing/wrong "+c[0]);
     log.append("PASS OCR ").append(c[0]).append('\n');
    }catch(Throwable bad){failures++;log.append("FAIL OCR ").append(c[0]).append(": ").append(android.util.Log.getStackTraceString(bad)).append('\n');}
    finally{f.delete();}
   }
   try(InputStream in=getContext().getAssets().open("masked.png")){
    Bitmap b=BitmapFactory.decodeStream(in);PhotoPack masked;try{masked=NeuralPackOcr.run(target.getAssets(),b);}finally{b.recycle();}
    log.append("masked ").append(detail(masked)).append('\n');
    check(masked.count==-1&&masked.fields[1].isEmpty(),"masked unit must not be inferred");log.append("PASS masked unit\n");
   }catch(Throwable bad){failures++;log.append("FAIL masked unit ").append(android.util.Log.getStackTraceString(bad)).append('\n');}
  }catch(Throwable bad){failures++;log.append("FATAL ").append(android.util.Log.getStackTraceString(bad)).append('\n');}
  report.putString("result",log.toString());report.putInt("failures",failures);
  finish(failures==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,report);
 }
}
