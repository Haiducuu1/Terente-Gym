package ro.terente.gym;
public class RepEngineTest {
  static long time;
  static void hold(RepEngine e,double angle,int frames){for(int i=0;i<frames;i++){time+=100;e.update(new RepEngine.Sample(angle,90,"OK",true),time);}}
  static void check(boolean value,String label){if(!value)throw new AssertionError(label);}
  public static void main(String[] args){
    for(RepEngine.Exercise x:RepEngine.Exercise.values()){
      time=0;RepEngine e=new RepEngine(x);
      hold(e,45,12);hold(e,175,12);check(e.reps()==0,"initial flexion ignored: "+x);
      hold(e,45,12);hold(e,175,12);check(e.reps()==1,"complete rep: "+x);check(e.average()==90,"score: "+x);
      hold(e,175,20);check(e.reps()==1,"no duplicates: "+x);
      hold(e,(x.low+x.high)/2,15);hold(e,175,12);check(e.reps()==1,"partial ignored: "+x);
      hold(e,45,12);e.update(RepEngine.Sample.invalid(),time+=100);hold(e,175,12);check(e.reps()==1,"tracking gap: "+x);
      hold(e,45,12);hold(e,175,12);check(e.reps()==2,"resume: "+x);
      e.reset(x);check(e.reps()==0&&e.average()==-1,"reset: "+x);
      check(!RepEngine.evaluate(x,new RepEngine.Point[6]).valid(),"missing pose: "+x);
      System.out.println("PASS "+x);
    }
    var a=new RepEngine.Point(0,0,1);var b=new RepEngine.Point(1,0,1);var c=new RepEngine.Point(1,1,1);
    check(Math.abs(RepEngine.angle(a,b,c)-90)<.001,"angle");
    System.out.println("All engine tests passed.");
  }
}