package ro.terente.gym;

import android.Manifest;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.speech.tts.TextToSpeech;
import android.view.*;
import android.widget.*;
import androidx.activity.ComponentActivity;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.camera.core.*;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.camera.view.transform.*;
import androidx.core.content.ContextCompat;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.pose.*;
import com.google.mlkit.vision.pose.accurate.AccuratePoseDetectorOptions;
import java.util.*;
import java.text.SimpleDateFormat;
import org.json.*;

public class MainActivity extends ComponentActivity {
    private static final int BG=0xff101411, PANEL=0xff1a211b, MUTED=0xffa4b0a5, WHITE=0xfff3f6ed, LIME=0xffc6fa64, AMBER=0xffffc173;
    private PreviewView preview;
    private Skeleton overlay;
    private TextView reps, score, avg, phase, tip, cameraStatus, hint, history, start, flip, sound;
    private LinearLayout exerciseRow;
    private RepEngine.Exercise exercise=RepEngine.Exercise.SQUAT;
    private final RepEngine engine=new RepEngine(exercise);
    private PoseDetector detector;
    private ProcessCameraProvider provider;
    private ImageAnalysis analysis;
    private boolean front=false, running=false, voice=false, voiceReady=false, busy=false, destroyed=false, startAfterBind=false;
    private int generation=0, cameraGeneration=0, side=-1;
    private long lastFrame=0;
    private TextToSpeech tts;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private static final int[][] SIDES={{11,13,15,23,25,27},{12,14,16,24,26,28}};
    private final androidx.activity.result.ActivityResultLauncher<String> permission=registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted->{if(granted)bindCamera();else {startAfterBind=false;cameraStatus.setText("Permisiune cameră refuzată • apasă START");}});
    private final Runnable watchdog=new Runnable(){public void run(){if(destroyed)return;if(running && SystemClock.elapsedRealtime()-lastFrame>1200){engine.loseTracking();render(engine.update(RepEngine.Sample.invalid(),SystemClock.elapsedRealtime()));overlay.clear();}handler.postDelayed(this,500);}};

    @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);buildUi();
        detector=PoseDetection.getClient(new AccuratePoseDetectorOptions.Builder().setDetectorMode(AccuratePoseDetectorOptions.STREAM_MODE).build());
        tts=new TextToSpeech(this,status->{if(status==TextToSpeech.SUCCESS && tts!=null){int r=tts.setLanguage(Locale.forLanguageTag("ro-RO"));voiceReady=r>=TextToSpeech.LANG_AVAILABLE;}});
        handler.postDelayed(watchdog,500);
        if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED)preview.post(this::bindCamera);
        else cameraStatus.setText("Apasă START pentru acces la cameră");
    }
    private int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    private GradientDrawable border(int color,int radius,int line){GradientDrawable d=bg(color,radius);d.setStroke(dp(1),line);return d;}
    private TextView label(String t,int size,int color,boolean bold){TextView v=new TextView(this);v.setText(t);v.setTextColor(color);v.setTextSize(size);v.setIncludeFontPadding(false);if(bold)v.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return v;}
    private LinearLayout column(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.VERTICAL);return v;}
    private LinearLayout row(){LinearLayout v=new LinearLayout(this);v.setOrientation(LinearLayout.HORIZONTAL);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private void gap(LinearLayout p,int n){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(n)));}
    private void add(LinearLayout p,View v){p.addView(v,new LinearLayout.LayoutParams(-1,-2));}
    private TextView button(String s,boolean primary,Runnable action){TextView v=label(s,13,primary?BG:WHITE,true);v.setGravity(Gravity.CENTER);v.setPadding(dp(13),dp(13),dp(13),dp(13));v.setMinHeight(dp(48));v.setBackground(bg(primary?LIME:0xff29332b,15));v.setClickable(true);v.setFocusable(true);v.setOnClickListener(w->action.run());return v;}
    private void share(LinearLayout r,View v,int margin){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(0,0,dp(margin),0);r.addView(v,p);}
    private void buildUi(){
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);scroll.setBackgroundColor(BG);scroll.setClipToPadding(false);
        LinearLayout root=column();root.setPadding(dp(18),dp(14),dp(18),dp(28));scroll.addView(root);setContentView(scroll);
        LinearLayout header=row();TextView mark=label("TG",20,BG,true);mark.setGravity(Gravity.CENTER);mark.setBackground(bg(LIME,13));header.addView(mark,new LinearLayout.LayoutParams(dp(46),dp(46)));LinearLayout brand=column();brand.setPadding(dp(12),0,0,0);brand.addView(label("TERENTE GYM",23,WHITE,true));brand.addView(label("MOTION LAB  /  BETA",10,MUTED,true));header.addView(brand,new LinearLayout.LayoutParams(0,-2,1));TextView beta=label("● LIVE",12,LIME,true);header.addView(beta);add(root,header);
        gap(root,20);add(root,label("ANTRENAMENT INTELIGENT",11,LIME,true));gap(root,5);add(root,label("Fiecare rep contează.",25,WHITE,true));gap(root,16);
        add(root,label("01  /  ALEGE EXERCIȚIUL",11,MUTED,true));gap(root,8);
        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);exerciseRow=row();hs.addView(exerciseRow);add(root,hs);refreshExercises();gap(root,9);hint=label(exercise.hint,12,MUTED,false);add(root,hint);gap(root,12);
        FrameLayout camera=new FrameLayout(this);camera.setBackground(bg(0xff080c09,20));camera.setClipToOutline(true);preview=new PreviewView(this);preview.setImplementationMode(PreviewView.ImplementationMode.COMPATIBLE);preview.setScaleType(PreviewView.ScaleType.FIT_CENTER);camera.addView(preview,new FrameLayout.LayoutParams(-1,-1));overlay=new Skeleton();camera.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
        cameraStatus=label("Camera se pregătește",11,WHITE,true);cameraStatus.setPadding(dp(10),dp(8),dp(10),dp(8));cameraStatus.setBackground(bg(0xdd101411,10));FrameLayout.LayoutParams cp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.START);cp.setMargins(dp(10),dp(10),dp(10),0);camera.addView(cameraStatus,cp);
        phase=label("START CÂND EȘTI GATA",12,LIME,true);phase.setGravity(Gravity.CENTER);phase.setPadding(dp(10),dp(10),dp(10),dp(10));phase.setBackground(bg(0xdd101411,10));FrameLayout.LayoutParams pp=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);pp.setMargins(dp(10),0,dp(10),dp(10));camera.addView(phase,pp);
        root.addView(camera,new LinearLayout.LayoutParams(-1,dp(330)));gap(root,10);
        LinearLayout actions=row();start=button("▶ START",true,this::toggle);share(actions,start,8);flip=button("↻ Cameră",false,this::flipCamera);share(actions,flip,8);sound=button("Voce: OFF",false,this::toggleSound);share(actions,sound,0);add(root,actions);gap(root,17);
        add(root,label("02  /  ANALIZĂ ÎN TIMP REAL",11,MUTED,true));gap(root,8);
        LinearLayout metrics=row();reps=metric(metrics,"REPETĂRI","0",LIME,8);score=metric(metrics,"FORMĂ LIVE","—",WHITE,0);add(root,metrics);gap(root,8);
        LinearLayout feedback=column();feedback.setPadding(dp(16),dp(14),dp(16),dp(14));feedback.setBackground(border(PANEL,18,0xff344236));avg=label("MEDIA SETULUI  —",12,LIME,true);add(feedback,avg);gap(feedback,8);tip=label("Așază telefonul stabil, din lateral. Apasă START.",15,WHITE,false);add(feedback,tip);gap(feedback,8);add(feedback,label("Scor estimativ, nu evaluare medicală sau garanție de siguranță.",11,MUTED,false));add(root,feedback);gap(root,10);
        LinearLayout set=row();share(set,button("Salvează setul",false,this::saveSet),8);share(set,button("Resetează",false,this::resetSet),0);add(root,set);gap(root,20);
        add(root,label("03  /  ISTORIC LOCAL",11,MUTED,true));gap(root,8);history=label("",14,WHITE,false);history.setLineSpacing(dp(7),1);history.setBackground(bg(PANEL,16));history.setPadding(dp(16),dp(14),dp(16),dp(14));add(root,history);refreshHistory();gap(root,14);add(root,label("Procesare pe telefon • fără înregistrare video • un singur sportiv în cadru",11,MUTED,false));
    }
    private TextView metric(LinearLayout r,String caption,String value,int color,int margin){LinearLayout card=column();card.setPadding(dp(16),dp(15),dp(16),dp(15));card.setBackground(bg(PANEL,18));card.addView(label(caption,11,MUTED,true));gap(card,8);TextView number=label(value,37,color,true);card.addView(number);share(r,card,margin);return number;}
    private void refreshExercises(){exerciseRow.removeAllViews();for(RepEngine.Exercise e:RepEngine.Exercise.values()){TextView chip=button(e.title,e==exercise,()->choose(e));LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.setMargins(0,0,dp(7),0);exerciseRow.addView(chip,p);}}
    private void choose(RepEngine.Exercise e){if(e==exercise)return;if(engine.reps()>0){new android.app.AlertDialog.Builder(this).setTitle("Schimbi exercițiul?").setMessage("Setul curent are repetări. Salvează-l sau resetează-l.").setPositiveButton("Salvează",(d,w)->{saveSet();select(e);}).setNeutralButton("Resetează",(d,w)->select(e)).setNegativeButton("Anulează",null).show();}else select(e);}
    private void select(RepEngine.Exercise e){startAfterBind=false;exercise=e;running=false;generation++;side=-1;engine.reset(e);refreshExercises();hint.setText(e.hint);resetDisplay();}
    private void resetDisplay(){start.setText("▶ START");reps.setText("0");score.setText("—");avg.setText("MEDIA SETULUI  —");phase.setText("START CÂND EȘTI GATA");tip.setText("Așază telefonul stabil, din lateral. Apasă START.");overlay.clear();}
    private void resetSet(){startAfterBind=false;running=false;generation++;side=-1;engine.reset(exercise);resetDisplay();}
    private void toggle(){if(running){running=false;generation++;engine.loseTracking();start.setText("▶ CONTINUĂ");phase.setText("PAUZĂ");score.setText("—");overlay.clear();return;}if(ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){startAfterBind=true;permission.launch(Manifest.permission.CAMERA);return;}if(analysis==null){startAfterBind=true;bindCamera();return;}generation++;side=-1;engine.loseTracking();running=true;lastFrame=SystemClock.elapsedRealtime();start.setText("Ⅱ PAUZĂ");phase.setText("CAUT POZIȚIA");}
    private void flipCamera(){front=!front;generation++;side=-1;engine.loseTracking();overlay.clear();bindCamera();}
    private void toggleSound(){if(!voiceReady){Toast.makeText(this,"Vocea română nu este disponibilă în motorul TTS.",Toast.LENGTH_LONG).show();return;}voice=!voice;sound.setText(voice?"Voce: ON":"Voce: OFF");}
    private void bindCamera(){if(destroyed||ContextCompat.checkSelfPermission(this,Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;int token=++cameraGeneration;cameraStatus.setText("Pornesc camera…");analysis=null;
        var future=ProcessCameraProvider.getInstance(this);future.addListener(()->{if(destroyed||token!=cameraGeneration)return;try{provider=future.get();provider.unbindAll();
            CameraSelector sel=front?CameraSelector.DEFAULT_FRONT_CAMERA:CameraSelector.DEFAULT_BACK_CAMERA;
            if(!provider.hasCamera(sel)){CameraSelector other=front?CameraSelector.DEFAULT_BACK_CAMERA:CameraSelector.DEFAULT_FRONT_CAMERA;if(!provider.hasCamera(other))throw new IllegalStateException("No camera");front=!front;sel=other;}
            Preview pv=new Preview.Builder().build();pv.setSurfaceProvider(preview.getSurfaceProvider());
            ImageAnalysis ia=new ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build();
            ia.setAnalyzer(ContextCompat.getMainExecutor(this),proxy->analyze(proxy,token));
            ViewPort vp=preview.getViewPort();if(vp!=null){UseCaseGroup group=new UseCaseGroup.Builder().setViewPort(vp).addUseCase(pv).addUseCase(ia).build();provider.bindToLifecycle(this,sel,group);}else provider.bindToLifecycle(this,sel,pv,ia);
            analysis=ia;cameraStatus.setText(front?"● CAMERA FAȚĂ":"● CAMERA SPATE");if(startAfterBind){startAfterBind=false;if(getLifecycle().getCurrentState().isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)&&!running)toggle();}
        }catch(Exception e){cameraStatus.setText("Camera nu a pornit • încearcă din nou");analysis=null;startAfterBind=false;}},ContextCompat.getMainExecutor(this));
    }
    @androidx.camera.core.ExperimentalGetImage
    private void analyze(ImageProxy proxy,int cameraToken){
        if(!running||busy||destroyed||cameraToken!=cameraGeneration||proxy.getImage()==null){proxy.close();return;}
        busy=true;int token=generation;try{
            ImageProxyTransformFactory factory=new ImageProxyTransformFactory();factory.setUsingRotationDegrees(true);OutputTransform source=factory.getOutputTransform(proxy);
            InputImage input=InputImage.fromMediaImage(proxy.getImage(),proxy.getImageInfo().getRotationDegrees());
            detector.process(input).addOnSuccessListener(pose->{if(destroyed||!running||generation!=token||cameraToken!=cameraGeneration)return;lastFrame=SystemClock.elapsedRealtime();processPose(pose,source);}).addOnFailureListener(err->{if(!destroyed&&running&&generation==token){engine.loseTracking();phase.setText("DETECȚIE INDISPONIBILĂ");score.setText("—");overlay.clear();}}).addOnCompleteListener(t->{proxy.close();busy=false;});
        }catch(Exception e){proxy.close();busy=false;}
    }
    private RepEngine.Point[] points(Pose pose,int index){RepEngine.Point[] p=new RepEngine.Point[6];for(int i=0;i<6;i++){PoseLandmark l=pose.getPoseLandmark(SIDES[index][i]);if(l!=null){PointF v=l.getPosition();p[i]=new RepEngine.Point(v.x,v.y,l.getInFrameLikelihood());}}return p;}
    private double quality(RepEngine.Point[] p){int[] needed=switch(exercise){case SQUAT,LUNGE->new int[]{0,3,4,5};case CURL,PRESS->new int[]{0,1,2,3};default->new int[]{0,1,2,3,4,5};};double q=1;for(int i:needed)q=Math.min(q,p[i]==null?0:p[i].confidence());return q;}
    private void processPose(Pose pose,OutputTransform source){RepEngine.Point[][] p={points(pose,0),points(pose,1)};int best=quality(p[0])>=quality(p[1])?0:1;
        if(side<0)side=best;else if(quality(p[side])<.6 && quality(p[best])>=.6){side=best;engine.loseTracking();}
        RepEngine.Sample sample=RepEngine.evaluate(exercise,p[side]);RepEngine.Result result=engine.update(sample,SystemClock.elapsedRealtime());render(result);
        OutputTransform target=preview.getOutputTransform();if(target!=null){try{CoordinateTransform transform=new CoordinateTransform(source,target);overlay.setPose(pose,transform,sample.valid()&&sample.score()>=80?LIME:AMBER);}catch(Exception e){overlay.clear();}}else overlay.clear();
        if(result.counted()&&voice&&voiceReady){tts.speak("Repetarea "+result.reps()+". Scor mediu "+result.average()+" din o sută.",TextToSpeech.QUEUE_FLUSH,null,"rep"+result.reps());}
    }
    private void render(RepEngine.Result r){reps.setText(String.valueOf(r.reps()));score.setText(r.score()<0?"—":r.score()+"%");score.setTextColor(r.score()<0?MUTED:r.score()>=80?LIME:AMBER);avg.setText("MEDIA SETULUI  "+(r.average()<0?"—":r.average()+"%"));phase.setText(r.phase());tip.setText(r.tip());}
    private void saveSet(){if(engine.reps()==0){Toast.makeText(this,"Nu există repetări de salvat.",Toast.LENGTH_SHORT).show();return;}try{JSONArray old=getHistory();JSONArray next=new JSONArray();JSONObject item=new JSONObject();item.put("exercise",exercise.title);item.put("reps",engine.reps());item.put("score",engine.average());item.put("date",new SimpleDateFormat("dd.MM HH:mm",Locale.ROOT).format(new Date()));next.put(item);for(int i=0;i<Math.min(49,old.length());i++)next.put(old.get(i));getPreferences(MODE_PRIVATE).edit().putString("sets",next.toString()).apply();refreshHistory();resetSet();Toast.makeText(this,"Set salvat",Toast.LENGTH_SHORT).show();}catch(JSONException e){Toast.makeText(this,"Setul nu a putut fi salvat",Toast.LENGTH_SHORT).show();}}
    private JSONArray getHistory(){try{return new JSONArray(getPreferences(MODE_PRIVATE).getString("sets","[]"));}catch(JSONException e){return new JSONArray();}}
    private void refreshHistory(){JSONArray a=getHistory();StringBuilder b=new StringBuilder();for(int i=0;i<Math.min(8,a.length());i++){JSONObject o=a.optJSONObject(i);if(o==null)continue;if(b.length()>0)b.append("\n\n");b.append(o.optString("exercise")).append("  •  ").append(o.optInt("reps")).append(" rep  /  ").append(o.optInt("score")).append("%\n").append(o.optString("date"));}history.setText(b.length()==0?"Niciun set salvat încă.":b.toString());}
    @Override protected void onStop(){super.onStop();if(running){running=false;generation++;engine.loseTracking();start.setText("▶ CONTINUĂ");phase.setText("PAUZĂ");score.setText("—");overlay.clear();}}
    @Override protected void onDestroy(){destroyed=true;generation++;cameraGeneration++;handler.removeCallbacksAndMessages(null);if(provider!=null)provider.unbindAll();if(detector!=null)detector.close();if(tts!=null){tts.stop();tts.shutdown();}super.onDestroy();}
    private class Skeleton extends View{
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private final float[] xy=new float[66];private final boolean[] visible=new boolean[33];private int color=LIME;
        private final int[][] bones={{11,12},{11,13},{13,15},{12,14},{14,16},{11,23},{12,24},{23,24},{23,25},{25,27},{24,26},{26,28},{27,29},{29,31},{28,30},{30,32}};
        Skeleton(){super(MainActivity.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void clear(){Arrays.fill(visible,false);invalidate();}
        void setPose(Pose pose,CoordinateTransform t,int c){Arrays.fill(visible,false);color=c;for(PoseLandmark l:pose.getAllPoseLandmarks()){int i=l.getLandmarkType();if(i<0||i>=33||l.getInFrameLikelihood()<.6)continue;PointF p=l.getPosition();xy[2*i]=p.x;xy[2*i+1]=p.y;visible[i]=true;}t.mapPoints(xy);invalidate();}
        @Override protected void onDraw(Canvas c){super.onDraw(c);paint.setColor(color);paint.setStrokeWidth(dp(3));paint.setStrokeCap(Paint.Cap.ROUND);for(int[] b:bones)if(visible[b[0]]&&visible[b[1]])c.drawLine(xy[2*b[0]],xy[2*b[0]+1],xy[2*b[1]],xy[2*b[1]+1],paint);for(int i=11;i<33;i++)if(visible[i]){paint.setColor(BG);c.drawCircle(xy[2*i],xy[2*i+1],dp(5),paint);paint.setColor(color);c.drawCircle(xy[2*i],xy[2*i+1],dp(3),paint);}}
    }
}