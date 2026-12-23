package local.doseclock.med;

import android.animation.ValueAnimator;
import android.os.Build;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.Interpolator;
import android.view.animation.PathInterpolator;

/** Native, bounded motion and semantic haptics. No animation owns app state. */
final class MotionFeedback {
    static final Interpolator ENTER = new PathInterpolator(.18f,.76f,.22f,1f);
    static final Interpolator EXIT = new PathInterpolator(.4f,0f,.7f,1f);
    static final Interpolator SPRING = new PathInterpolator(.18f,.95f,.32f,1.10f);
    static final int PRESS_MS=84, RELEASE_MS=185, PAGE_MS=285, SWIPE_MS=300, REVEAL_MS=255, RECEIPT_MS=310;
    static final float BUTTON=.935f, ROW=.965f, ICON=.89f, NAV=.92f;

    static boolean enabled(){return ValueAnimator.areAnimatorsEnabled();}
    static void tap(View v){v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);}
    static void tick(View v){v.performHapticFeedback(Build.VERSION.SDK_INT>=34?HapticFeedbackConstants.SEGMENT_TICK:HapticFeedbackConstants.CLOCK_TICK);}
    static void confirm(View v){v.performHapticFeedback(Build.VERSION.SDK_INT>=30?HapticFeedbackConstants.CONFIRM:HapticFeedbackConstants.KEYBOARD_TAP);}
    static void reject(View v){v.performHapticFeedback(Build.VERSION.SDK_INT>=30?HapticFeedbackConstants.REJECT:HapticFeedbackConstants.CLOCK_TICK);}
    static void press(View v,float scale){
        v.animate().cancel();
        if(!enabled()){v.setScaleX(1f);v.setScaleY(1f);return;}
        v.setScaleX(Math.min(v.getScaleX(),.985f));v.setScaleY(Math.min(v.getScaleY(),.985f));
        v.animate().scaleX(scale).scaleY(scale).setDuration(PRESS_MS).setInterpolator(ENTER).start();
    }
    static void release(View v,boolean spring){
        v.animate().cancel();
        if(!enabled()){v.setScaleX(1);v.setScaleY(1);return;}
        v.animate().scaleX(1f).scaleY(1f).setDuration(RELEASE_MS).setInterpolator(spring?SPRING:ENTER).start();
    }
    static void bind(View v,float shrink){
        v.setOnTouchListener(new View.OnTouchListener(){
            boolean down;
            @Override public boolean onTouch(View view,MotionEvent event){
                int a=event.getActionMasked();
                if(a==MotionEvent.ACTION_DOWN){
                    down=view.isEnabled()&&view.isClickable();
                    if(down)press(view,shrink);
                }else if(a==MotionEvent.ACTION_MOVE&&down){
                    float x=event.getX(),y=event.getY();
                    if(x<0||y<0||x>view.getWidth()||y>view.getHeight()){down=false;release(view,false);}
                }else if(a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL||a==MotionEvent.ACTION_POINTER_DOWN){
                    boolean was=down;down=false;
                    if(was)release(view,a==MotionEvent.ACTION_UP);
                }
                return false; // Preserve native click, scrolling, keyboard and accessibility.
            }
        });
        v.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener(){
            public void onViewAttachedToWindow(View w){}
            public void onViewDetachedFromWindow(View w){w.animate().cancel();w.setScaleX(1);w.setScaleY(1);}
        });
    }
    static void appear(View v,float x,float y){
        if(!enabled()||v==null)return;
        v.animate().cancel();v.setAlpha(.62f);v.setTranslationX(x);v.setTranslationY(y);
        v.animate().alpha(1).translationX(0).translationY(0).setDuration(PAGE_MS).setInterpolator(ENTER).start();
    }
    static void pulse(View v){
        if(!enabled()||v==null||!v.isAttachedToWindow())return;
        v.animate().cancel();v.setScaleX(.91f);v.setScaleY(.91f);v.setAlpha(.88f);
        v.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(235).setInterpolator(SPRING).start();
    }
    static void committed(View v){
        confirm(v);
        if(!enabled()||!v.isAttachedToWindow())return;
        v.animate().cancel();v.setScaleX(.92f);v.setScaleY(.92f);
        v.animate().scaleX(1).scaleY(1).setDuration(RECEIPT_MS).setInterpolator(SPRING).start();
    }
    private MotionFeedback(){}
}
