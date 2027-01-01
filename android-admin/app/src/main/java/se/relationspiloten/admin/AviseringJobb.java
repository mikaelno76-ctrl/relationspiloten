package se.relationspiloten.admin;
import android.app.job.*;
/** Körs av Android ungefär var femtonde minut när telefonen har nät. */
public class AviseringJobb extends JobService {
 @Override public boolean onStartJob(JobParameters p){
  new Thread(()->{try{Avisering.kolla(getApplicationContext());}finally{jobFinished(p,false);}}).start();
  return true;
 }
 @Override public boolean onStopJob(JobParameters p){return true;}
}
