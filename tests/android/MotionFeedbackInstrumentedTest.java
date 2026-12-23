package local.doseclock.med;

import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.util.concurrent.atomic.*;
import org.json.*;
import local.doseclock.med.next.R;

/** Native motion contract test. Runs only in the isolated QA package. */
public final class MotionFeedbackInstrumentedTest extends Instrumentation {
    public void onCreate(Bundle args){super.onCreate(args);start();}
    static void require(boolean ok,String what){if(!ok)throw new AssertionError(what);}
    private static View find(View v,String text){
        if(v instanceof TextView && v.isClickable() && text.contentEquals(((TextView)v).getText()))return v;
        if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View hit=find(group.getChildAt(i),text);if(hit!=null)return hit;}}
        return null;
    }
    private void onUi(Runnable r){AtomicReference<Throwable> error=new AtomicReference<>();runOnMainSync(()->{try{r.run();}catch(Throwable e){error.set(e);}});if(error.get()!=null)throw new AssertionError(error.get());}
    private void pause(long millis){SystemClock.sleep(millis);waitForIdleSync();}
    private void touch(View v,int action,long down){
        MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,Math.max(1,v.getWidth()/2f),Math.max(1,v.getHeight()/2f),0);
        v.dispatchTouchEvent(e);e.recycle();
    }
    @Override public void onStart(){
        Bundle out=new Bundle();StringBuilder log=new StringBuilder();int failures=0;
        try{
            Context c=getTargetContext();require(c.getPackageName().endsWith(".qamotion"),"QA package guard");
            LocalDate original=LocalDate.now();
            JSONArray rows=new JSONArray().put(Main.item(930001,"Motion QA sample","1 tablet","22:00","","",true,1,"Synthetic only"));
            Main.prefs(c).edit().clear().putString("rows",rows.toString()).putBoolean("delivery_enabled",false).putString("ui_language","en").commit();
            Main app=(Main)startActivitySync(new Intent(Intent.ACTION_MAIN).setClassName(c,"local.doseclock.med.Main").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            pause(500);
            boolean enabled=MotionFeedback.enabled();
            log.append("animatorsEnabled=").append(enabled).append("\n");
            AtomicReference<TextView> button=new AtomicReference<>();AtomicInteger clicks=new AtomicInteger();
            onUi(()->{TextView b=app.btn("Motion test button",true,clicks::incrementAndGet);app.add(app.page,b,4);button.set(b);});
            pause(100);long down=SystemClock.uptimeMillis();
            onUi(()->touch(button.get(),MotionEvent.ACTION_DOWN,down));
            pause(80);
            onUi(()->{
                float scale=button.get().getScaleX();log.append("press scale=").append(scale).append("\n");
                require(enabled?scale<.98f:Math.abs(scale-1f)<.001f,"real press shrink/reduced-motion immediate");
                require(clicks.get()==0,"no commit on down");
                touch(button.get(),MotionEvent.ACTION_UP,down);
            });
            pause(280);
            onUi(()->{require(clicks.get()==1,"single click");require(Math.abs(button.get().getScaleX()-1f)<.01f,"release identity");});
            long cancel=SystemClock.uptimeMillis();onUi(()->{touch(button.get(),MotionEvent.ACTION_DOWN,cancel);touch(button.get(),MotionEvent.ACTION_CANCEL,cancel);});
            pause(260);
            onUi(()->{require(clicks.get()==1,"cancel must not click");require(Math.abs(button.get().getScaleX()-1f)<.01f,"cancel identity");});
            log.append("PASS press/release/cancel\n");
            onUi(()->{app.openMainTab(1,false);require(app.all&&!app.stockTab,"target tab first");require(enabled?app.tabSlide!=null:app.tabSlide==null,"tab motion or immediate");
              float initial=app.currentPageView().getTranslationX();require(enabled?initial>0:Math.abs(initial)<.01f,"tab initial position");
              if(enabled){app.tabSlide.setCurrentPlayTime(85);float mid=app.currentPageView().getTranslationX();
                log.append("tab initial=").append(initial).append(" mid=").append(mid).append("\n");
                require(mid>0&&mid<initial,"interpolated tab position");}
            });
            pause(350);
            onUi(()->{require(app.tabSlide==null&&Math.abs(app.currentPageView().getTranslationX())<.01f,"tab settled");app.openMainTab(2,true);});
            pause(380);
            onUi(()->{require(app.stockTab&&app.tabSlide==null,"cabinet settled");app.openMainTab(0,false);});
            pause(380);
            onUi(()->{app.openMainTab(1,false);app.openMainTab(2,false);app.openMainTab(0,false);});
            pause(450);
            onUi(()->require(app.tabSlide==null&&!app.all&&!app.stockTab&&Math.abs(app.currentPageView().getTranslationX())<.01f,"rapid tab retargets cleanly"));
            log.append("PASS sequential and rapid tab motions\n");
            onUi(()->{
                require(!app.stockTab&&!app.all,"schedule restored");
                app.moveCards(-app.dp(90));require(enabled?app.previewPanel!=null:app.previewPanel==null,"finger preview");
                if(enabled)require(app.dayPanel.getTranslationX()<0,"finger follows");
                app.finishTurn(1,true);
            });
            pause(420);
            onUi(()->{
                require(app.selected.equals(original.plusDays(1))&&!app.sliding&&app.previewPanel==null,"next day committed, settled");
                app.moveCards(app.dp(40));app.finishTurn(0,true);
            });
            pause(280);
            onUi(()->{
                require(app.selected.equals(original.plusDays(1))&&!app.sliding&&app.previewPanel==null&&Math.abs(app.dayPanel.getTranslationX())<.01f,"cancel swipe restores current day");
                app.finishTurn(-1,true);
            });
            pause(420);
            onUi(()->require(app.selected.equals(original)&&!app.sliding,"back to original day"));
            log.append("PASS day swipe, cancel, reverse\n");
            onUi(()->{
                AlertDialog d=app.pillDialog().setTitle("Motion QA").setMessage("Synthetic dialog").setPositiveButton("OK",null).create();d.show();
                int animation=d.getWindow().getAttributes().windowAnimations;log.append("dialog style=").append(animation).append("\n");require(animation==(enabled?R.style.HappyMotionDialog:R.style.HappyMotionNone),"dialog motion policy");d.dismiss();
                View intake=find(app.page,app.label(R.string.hp_mark_taken_232));require(intake!=null,"intake action");
                intake.performClick();intake.performClick();
                require(Main.prefs(app).getBoolean(Main.mark(930001,original),false),"committed mark");
                if(enabled){require(!intake.isClickable(),"receipt locks same button");require(((TextView)intake).getText().toString().contains("\u2713"),"receipt visible");}
            });
            pause(500);
            onUi(()->{
                require(Main.prefs(app).getBoolean(Main.mark(930001,original),false),"commit stable");
                View list=find(app.page,app.label(R.string.hp_taken_225)+"1  \u25be");
                // Look by explicit description, avoiding locale-dependent punctuation.
                if(list==null)list=findCompleted(app.page,app.label(R.string.hp_expand_226));
                require(list!=null,"completed section present");list.performClick();
                View undo=find(app.page,app.label(R.string.hp_undo_231));require(undo!=null,"undo available");undo.performClick();
            });
            pause(500);
            onUi(()->require(!Main.prefs(app).getBoolean(Main.mark(930001,original),false),"undo restored test ledger"));
            log.append("PASS dialog policy, committed receipt, rapid duplicate protection, undo\n");
            onUi(app::finish);
        }catch(Throwable failure){failures++;log.append("FAIL ").append(android.util.Log.getStackTraceString(failure)).append('\n');}
        out.putString("stream",log.toString());out.putInt("failures",failures);
        finish(failures==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,out);
    }
    static View findCompleted(View v,String suffix){
        if(v.isClickable()&&v.getContentDescription()!=null&&v.getContentDescription().toString().endsWith(suffix))return v;
        if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View z=findCompleted(g.getChildAt(i),suffix);if(z!=null)return z;}}
        return null;
    }
}
