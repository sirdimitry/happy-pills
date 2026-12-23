package local.doseclock.med;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.List;
import java.util.concurrent.*;
import local.doseclock.med.next.R;

@SuppressWarnings("deprecation")
public final class CodeCamera extends Activity implements SurfaceHolder.Callback {
 static final int PHOTO=1, MANUAL=2, GALLERY=3;
 private static final int CAMERA_PERMISSION=51;
 private Camera camera;
 private int generation;
 private boolean surface,resumed,done;
 private TextView status,torch;
 private SurfaceView preview;private View scanOverlay;
 private final ExecutorService worker=Executors.newSingleThreadExecutor();
 @Override protected void attachBaseContext(Context base){super.attachBaseContext(Copy.appearance(base));}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  getWindow().getDecorView().setSystemUiVisibility(0);getWindow().setStatusBarColor(0xff171823);getWindow().setNavigationBarColor(0xff171823);
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xff171823);
  root.setPadding(dp(16),dp(10),dp(16),dp(10));
  TextView title=label(R.string.cab_scan,22);title.setTypeface(null,android.graphics.Typeface.BOLD);root.addView(title);
  status=label(R.string.cab_camera_guide,14);root.addView(status);
  FrameLayout viewport=new FrameLayout(this);viewport.setBackgroundColor(Color.BLACK);
  LinearLayout.LayoutParams area=new LinearLayout.LayoutParams(-1,0,1);area.setMargins(0,dp(8),0,dp(6));root.addView(viewport,area);
  preview=new SurfaceView(this);viewport.addView(preview,new FrameLayout.LayoutParams(-1,-1));preview.getHolder().addCallback(this);
  scanOverlay=new View(this){
   final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
   @Override protected void onDraw(Canvas c){
    p.setColor(0xffe6dcff);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));
    float w=getWidth(),h=getHeight(),half=Math.min(w*.41f,h*.38f);
    c.drawRoundRect(w/2-half,h/2-half,w/2+half,h/2+half,dp(7),dp(7),p);
    // A scanner sweep only means the live camera is searching, not recognition progress.
    if(camera!=null&&resumed&&!done&&MotionFeedback.enabled()){
     float phase=(android.os.SystemClock.elapsedRealtime()%1800L)/1800f;
     float f=phase<.5f?phase*2f:(1f-phase)*2f;
     float y=h/2-half+dp(8)+(2*half-dp(16))*f;
     p.setStrokeWidth(dp(1.5f));p.setColor(0x99d5c6fc);
     c.drawLine(w/2-half+dp(7),y,w/2+half-dp(7),y,p);
     postInvalidateOnAnimation();
    }
   }
  };
  scanOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  viewport.addView(scanOverlay,new FrameLayout.LayoutParams(-1,-1));
  LinearLayout actions=new LinearLayout(this);
  root.addView(actions);
  torch=action(R.string.cab_torch,()->toggleTorch());torch.setVisibility(View.GONE);
  actions.addView(action(R.string.cab_photo,()->result(PHOTO,null)),new LinearLayout.LayoutParams(0,-2,1));
  LinearLayout.LayoutParams second=new LinearLayout.LayoutParams(0,-2,1);second.setMarginStart(dp(8));
  actions.addView(action(R.string.cab_manual,()->result(MANUAL,null)),second);
  LinearLayout optional=new LinearLayout(this);
  optional.addView(action(R.string.cab_gallery,()->result(GALLERY,null)),new LinearLayout.LayoutParams(0,-2,1));
  LinearLayout.LayoutParams light=new LinearLayout.LayoutParams(0,-2,1);light.setMarginStart(dp(8));optional.addView(torch,light);
  LinearLayout.LayoutParams lower=new LinearLayout.LayoutParams(-1,-2);lower.topMargin=dp(6);root.addView(optional,lower);
  setContentView(root);
  if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
   requestPermissions(new String[]{Manifest.permission.CAMERA},CAMERA_PERMISSION);
 }
 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private TextView label(int res,int size){TextView v=new TextView(this);v.setText(res);v.setTextColor(0xfff1eff9);v.setTextSize(size);return v;}
 private TextView action(int res,Runnable press){
  TextView v=label(res,14);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(48));v.setPadding(dp(8),dp(4),dp(8),dp(4));v.setFocusable(true);
  GradientDrawable bg=new GradientDrawable();bg.setColor(0xff302c47);bg.setCornerRadius(dp(12));
  v.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(0x50c9bff1),bg,null));
  v.setOnClickListener(w->{MotionFeedback.tap(w);press.run();});MotionFeedback.bind(v,MotionFeedback.BUTTON);return v;
 }
 private void result(int mode,PackCodes.Result code){
  if(done)return;done=true;
  Bundle fields=new Bundle();fields.putInt("scan_mode",mode);fields.putString("suggested",getIntent().getStringExtra("suggested"));
  if(code!=null)code.save(fields);setResult(RESULT_OK,new Intent().putExtras(fields));finish();
 }
 @Override public void onRequestPermissionsResult(int req,String[] p,int[] g){
  super.onRequestPermissionsResult(req,p,g);
  if(req!=CAMERA_PERMISSION)return;
  if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)startCamera();else status.setText(R.string.cab_camera_permission);
 }
 @Override protected void onResume(){super.onResume();resumed=true;startCamera();}
 @Override protected void onPause(){resumed=false;closeCamera();super.onPause();}
 @Override protected void onDestroy(){worker.shutdownNow();super.onDestroy();}
 @Override public void surfaceCreated(SurfaceHolder h){surface=true;startCamera();}
 @Override public void surfaceChanged(SurfaceHolder h,int format,int width,int height){startCamera();}
 @Override public void surfaceDestroyed(SurfaceHolder h){surface=false;closeCamera();}
 private void startCamera(){
  if(!surface||!resumed||done||camera!=null||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
  try{
   int id=-1;Camera.CameraInfo cameraInfo=new Camera.CameraInfo();
   for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,cameraInfo);if(cameraInfo.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}}
   if(id<0)throw new IllegalStateException();
   camera=Camera.open(id);
   Camera.Parameters p=camera.getParameters();
   List<String> focus=p.getSupportedFocusModes();
   if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
   Camera.Size best=null;
   for(Camera.Size x:p.getSupportedPreviewSizes())if(x.width<=1600&&x.height<=1200&&(best==null||x.width*x.height>best.width*best.height))best=x;
   if(best!=null)p.setPreviewSize(best.width,best.height);
   p.setPreviewFormat(ImageFormat.NV21);camera.setParameters(p);
   int rotation=getWindowManager().getDefaultDisplay().getRotation();
   int degrees=rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:rotation==Surface.ROTATION_270?270:0;
   camera.setDisplayOrientation((cameraInfo.orientation-degrees+360)%360);
   camera.setPreviewDisplay(preview.getHolder());camera.startPreview();if(scanOverlay!=null)scanOverlay.invalidate();
   status.setText(R.string.cab_camera_guide);
   List<String> modes=p.getSupportedFlashModes();
   torch.setVisibility(modes!=null&&modes.contains(Camera.Parameters.FLASH_MODE_TORCH)?View.VISIBLE:View.GONE);
   next(camera,generation);
  }catch(Exception noCamera){closeCamera();status.setText(R.string.cab_camera_unavailable);}
 }
 private void next(Camera from,int tag){
  if(done||!resumed||camera!=from||tag!=generation)return;
  try{from.setOneShotPreviewCallback((data,current)->{
   if(done||!resumed||tag!=generation||camera!=current)return;
   try{
    Camera.Size size=current.getParameters().getPreviewSize();
    int width=size.width,height=size.height;byte[] image=data.clone();
    worker.execute(()->{
     PackCodes.Result decoded=null;try{decoded=PackCodes.decodePreview(image,width,height);}catch(RuntimeException invalid){}
     final PackCodes.Result code=decoded;
     runOnUiThread(()->{
      if(done||camera!=from||tag!=generation||!resumed)return;
      if(code!=null&&!code.gtin.isEmpty()&&!code.conflict){MotionFeedback.confirm(status);result(0,code);}
      else preview.postDelayed(()->next(from,tag),125);
     });
    });
   }catch(RuntimeException bad){preview.postDelayed(()->next(from,tag),175);}
  });}catch(RuntimeException bad){status.setText(R.string.cab_camera_unavailable);}
 }
 private void toggleTorch(){
  if(camera==null)return;try{
   Camera.Parameters p=camera.getParameters();
   boolean enable=!Camera.Parameters.FLASH_MODE_TORCH.equals(p.getFlashMode());
   p.setFlashMode(enable?Camera.Parameters.FLASH_MODE_TORCH:Camera.Parameters.FLASH_MODE_OFF);camera.setParameters(p);torch.setSelected(enable);
  }catch(RuntimeException invalid){}
 }
 private void closeCamera(){generation++;if(camera!=null){Camera previous=camera;camera=null;if(scanOverlay!=null)scanOverlay.invalidate();try{previous.setPreviewCallback(null);previous.stopPreview();}catch(RuntimeException ignored){}previous.release();}}
}