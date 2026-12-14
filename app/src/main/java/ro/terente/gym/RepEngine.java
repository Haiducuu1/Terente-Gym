package ro.terente.gym;

/** Pure Java engine. Angles are measured in the image plane, not clinical measurements. */
public final class RepEngine {
    public enum Exercise {
        SQUAT("Genuflexiuni", "Din lateral • corpul întreg", 100, 158),
        PUSHUP("Flotări", "Din lateral • umeri până la glezne", 100, 158),
        DEADLIFT("Deadlift", "Din lateral • șolduri și picioare vizibile", 115, 160),
        CURL("Flexii biceps", "Din lateral • brațul întreg", 65, 145),
        LUNGE("Fandări", "Din lateral • piciorul din față vizibil", 105, 155),
        PRESS("Împins deasupra capului", "Din lateral • brațe și trunchi vizibile", 100, 155);
        public final String title, hint;
        final double low, high;
        Exercise(String title, String hint, double low, double high) { this.title=title;this.hint=hint;this.low=low;this.high=high; }
    }
    public record Point(double x,double y,double confidence) {}
    public record Sample(double angle, int score, String tip, boolean valid) {
        static Sample invalid(){return new Sample(0,0,"Așază-te din lateral, complet în cadru.",false);}
    }
    public record Result(int reps,int score,int average,String phase,String tip,boolean counted) {}
    private Exercise exercise;
    private int reps, sum, frames, scoreSum, state, streak, wanted;
    private long lastTime, cycleStart;
    private double smooth=Double.NaN;
    public RepEngine(Exercise e){reset(e);}
    public void reset(Exercise e){exercise=e;reps=sum=0;lastTime=-1;loseTracking();}
    public void loseTracking(){state=streak=wanted=frames=scoreSum=0;cycleStart=0;smooth=Double.NaN;}
    public int reps(){return reps;}
    public int average(){return reps==0?-1:Math.round((float)sum/reps);}
    // States: 0 wait for extension, 1 ready, 2 flexion reached. Three consistent frames required.
    public Result update(Sample sample,long now){
        if(!sample.valid || !Double.isFinite(sample.angle)){
            loseTracking(); return new Result(reps,-1,average(),"CAUT POZIȚIA",sample.tip,false);
        }
        if(lastTime>=0 && now-lastTime>850)loseTracking();lastTime=now;
        if(state==2 && now-cycleStart>15000)loseTracking();
        smooth=Double.isNaN(smooth)?sample.angle:0.55*sample.angle+0.45*smooth;
        int zone=smooth<=exercise.low?1:smooth>=exercise.high?2:0;
        if(zone==0){wanted=streak=0;}else if(zone==wanted){streak++;}else{wanted=zone;streak=1;}
        boolean counted=false;
        if(state!=0 && (zone!=2 || state==2)) {frames++;scoreSum+=sample.score;}
        if(streak>=3){
            if(state==0 && zone==2){state=1;frames=scoreSum=0;}
            else if(state==1 && zone==1){state=2;cycleStart=now;}
            else if(state==2 && zone==2 && now-cycleStart>=200){reps++;sum+=frames==0?sample.score:Math.round((float)scoreSum/frames);state=1;frames=scoreSum=0;counted=true;}
        }
        if(state==1 && zone==2){frames=scoreSum=0;}
        String phase=state==0?"ÎNTINDE ARTICULAȚIA":state==1?"GATA • FLEXIE":"REVINO LA EXTENSIE";
        if(exercise==Exercise.PRESS)phase=state==0?"BRAȚE SUS":state==1?"COBOARĂ CONTROLAT":"ÎMPINGE ÎN SUS";
        return new Result(reps,sample.score,average(),phase,sample.tip,counted);
    }
    public static double angle(Point a,Point b,Point c){
        double ax=a.x-b.x,ay=a.y-b.y,cx=c.x-b.x,cy=c.y-b.y;
        double denom=Math.hypot(ax,ay)*Math.hypot(cx,cy);
        return denom<1e-6?Double.NaN:Math.toDegrees(Math.acos(Math.max(-1,Math.min(1,(ax*cx+ay*cy)/denom))));
    }
    private static double distance(Point a,Point b){return Math.hypot(a.x-b.x,a.y-b.y);}
    private static boolean good(Point...points){for(Point p:points)if(p==null||p.confidence<.60||!Double.isFinite(p.x)||!Double.isFinite(p.y))return false;return true;}
    private static int penalty(double value,double limit,double factor){return (int)Math.round(Math.max(0,value-limit)*factor);}
    // Input order: shoulder, elbow, wrist, hip, knee, ankle. One consistent visible side.
    public static Sample evaluate(Exercise e,Point[] p){
        Point s=p[0],el=p[1],w=p[2],h=p[3],k=p[4],a=p[5];
        double movement, metric; int score=100; String tip="Poziție bună după criteriile urmărite.";
        switch(e){
            case SQUAT, LUNGE -> {
                if(!good(s,h,k,a))return Sample.invalid();movement=angle(h,k,a);
                metric=Math.toDegrees(Math.atan2(Math.abs(s.x-h.x),Math.abs(s.y-h.y)));
                score-=penalty(metric,e==Exercise.SQUAT?55:35,1.8);
                if(score<90)tip="Înclinarea trunchiului este mare în acest cadru.";
            }
            case PUSHUP -> {
                if(!good(s,el,w,h,k,a))return Sample.invalid();movement=angle(s,el,w);
                metric=180-angle(s,h,a); double knee=180-angle(h,k,a);
                if(Math.abs(s.x-a.x)<Math.abs(s.y-a.y)*1.15)return Sample.invalid();
                score-=penalty(metric,12,2)+penalty(knee,15,1.2);
                if(score<90)tip="Încearcă să păstrezi umerii, șoldurile și gleznele aliniate.";
            }
            case DEADLIFT -> {
                if(!good(s,el,w,h,k,a))return Sample.invalid();movement=angle(s,h,k);
                double elbow=angle(s,el,w), knee=angle(h,k,a);
                score-=penalty(180-elbow,20,1.4);
                if(movement>150)score-=penalty(180-knee,20,1.3);
                if(score<90)tip="Verifică extensia brațelor și a picioarelor la final.";
                else tip="Brațele / extensia par OK. Curbura spatelui nu este măsurată.";
            }
            case CURL -> {
                if(!good(s,el,w,h))return Sample.invalid();movement=angle(s,el,w);
                metric=Math.toDegrees(Math.atan2(Math.abs(el.x-s.x),Math.abs(el.y-s.y)));
                score-=penalty(metric,20,2);
                if(score<90)tip="Ține brațul superior mai stabil pe lângă corp.";
            }
            case PRESS -> {
                if(!good(s,el,w,h))return Sample.invalid();movement=angle(s,el,w);
                metric=Math.toDegrees(Math.atan2(Math.abs(s.x-h.x),Math.abs(s.y-h.y)));
                score-=penalty(metric,15,2);
                if(movement>145 && w.y>s.y)return Sample.invalid();
                if(score<90)tip="Evită înclinarea exagerată a trunchiului.";
            }
            default -> {return Sample.invalid();}
        }
        if(!Double.isFinite(movement))return Sample.invalid();
        return new Sample(movement,Math.max(0,Math.min(100,score)),tip,true);
    }
}
