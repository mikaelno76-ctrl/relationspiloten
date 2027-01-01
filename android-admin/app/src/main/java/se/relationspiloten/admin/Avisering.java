package se.relationspiloten.admin;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.os.PowerManager;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

/**
 * Aviseringar. Appen frågar Supabase ungefär var femtonde minut om något har hänt.
 * Den frågar med en egen slumpad token, aldrig med Master Admin-nyckeln, och får bara antal tillbaka.
 * Inga alias visas, eftersom telefonen ofta sitter synlig för passagerare.
 */
final class Avisering {
 private static final int JOBB=1;
 private static final long KVART=15*60*1000L;
 private static final String MEDLEM="medlem", AVENTYR="aventyr", SPEL="spel";
 private Avisering(){}

 private static SharedPreferences minne(Context c){return c.getSharedPreferences("avisering",Context.MODE_PRIVATE);}
 static boolean pa(Context c){return minne(c).getString("token",null)!=null;}

 static String nyToken(){
  byte[] b=new byte[32];new SecureRandom().nextBytes(b);
  StringBuilder s=new StringBuilder();for(byte x:b)s.append(String.format("%02x",x));return s.toString();
 }

 static synchronized void slaPa(Context c,String token){
  minne(c).edit().clear().putString("token",token).commit();
  kanaler(c);schemalagg(c);
 }

 static synchronized void slaAv(Context c){
  c.getSystemService(JobScheduler.class).cancel(JOBB);
  String token=minne(c).getString("token",null);minne(c).edit().clear().commit();
  // Be servern glömma telefonen också. Går det inte nu glöms den av sig själv efter 60 dagar.
  if(token!=null)new Thread(()->{try{anropa("avisering_av",new JSONObject().put("p_token",token));}catch(IOException|JSONException e){/* inget nät */}}).start();
 }

 /** Lägger in den återkommande kollen om den saknas. Den överlever omstart av telefonen. */
 static void schemalagg(Context c){
  JobScheduler js=c.getSystemService(JobScheduler.class);
  if(!pa(c)||js.getPendingJob(JOBB)!=null)return;
  js.schedule(new JobInfo.Builder(JOBB,new ComponentName(c,AviseringJobb.class))
   .setPeriodic(KVART).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true).build());
 }

 static JSONObject status(Context c){
  SharedPreferences m=minne(c);JSONObject o=new JSONObject();
  try{
   o.put("pa",pa(c)).put("tillatet",c.getSystemService(NotificationManager.class).areNotificationsEnabled())
    .put("batteri",c.getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(c.getPackageName()))
    .put("senast",m.getLong("senast",0)).put("fel",m.getString("fel",""));
  }catch(JSONException e){/* kan inte hända med fasta namn */}
  return o;
 }

 /** Hämtar det som hänt sedan sist och visar det. Körs aldrig på huvudtråden. */
 static synchronized void kolla(Context c){
  SharedPreferences m=minne(c);String token=m.getString("token",null);
  if(token==null)return;
  try{
   String sedan=m.getString("nu",null);
   JSONObject fraga=new JSONObject().put("p_token",token);
   if(sedan!=null)fraga.put("p_sedan",sedan);
   JSONObject svar=anropa("avisering_hamta",fraga);
   if(!svar.optBoolean("ok")){
    if("token".equals(svar.optString("error"))){
     // Servern känner inte igen telefonen längre. Säg till i stället för att tystna.
     c.getSystemService(JobScheduler.class).cancel(JOBB);
     m.edit().clear().putString("fel","Aviseringarna hade slutat fungera. Slå på dem igen.").commit();
     visa(c,MEDLEM,"Aviseringarna har stannat","Öppna appen och slå på dem igen.");
    }
    return;
   }
   boolean forsta=sedan==null;            // första gången lär den sig bara läget
   JSONObject gamla=new JSONObject(m.getString("spel","{}")),nya=new JSONObject();
   int medlemmar=svar.optInt("medlemmar"),profiler=svar.optInt("profiler");
   if(!forsta&&medlemmar>0)visa(c,MEDLEM,"💞 Ny medlem i Relationspiloten",medlemmar==1?"Någon har registrerat sig.":medlemmar+" personer har registrerat sig.");
   if(!forsta&&profiler>0)visa(c,AVENTYR,"🧭 Spelat klart äventyret",profiler==1?"Någon har spelat till slutet och sparat sin profil.":profiler+" personer har spelat till slutet och sparat sina profiler.");
   JSONArray spel=svar.optJSONArray("spel");
   for(int i=0;spel!=null&&i<spel.length();i++){
    JSONObject s=spel.getJSONObject(i);String k=s.getString("dag")+"|"+s.getString("spel");
    int n=s.getInt("n"),fler=n-gamla.optInt(k,0);nya.put(k,n);
    if(!forsta&&fler>0)visa(c,SPEL,"🎮 Spelat till slutet",(fler==1?"Någon":fler+" personer")+" har "+s.getString("vad")+".");
   }
   m.edit().putString("nu",svar.getString("nu")).putString("spel",nya.toString()).putLong("senast",System.currentTimeMillis()).remove("fel").commit();
  }catch(IOException|JSONException e){/* inget nät eller konstigt svar: nästa kvart frågar den om samma tid igen */}
 }

 private static JSONObject anropa(String namn,JSONObject fraga) throws IOException,JSONException{
  HttpURLConnection h=(HttpURLConnection)new URL(BuildConfig.SUPABASE+"/rest/v1/rpc/"+namn).openConnection();
  try{
   h.setRequestMethod("POST");h.setConnectTimeout(15000);h.setReadTimeout(15000);h.setDoOutput(true);
   h.setRequestProperty("Content-Type","application/json");h.setRequestProperty("apikey",BuildConfig.SUPABASE_NYCKEL);
   try(OutputStream o=h.getOutputStream()){o.write(fraga.toString().getBytes(StandardCharsets.UTF_8));}
   if(h.getResponseCode()!=200)throw new IOException("Svar "+h.getResponseCode());
   ByteArrayOutputStream b=new ByteArrayOutputStream();
   try(InputStream in=h.getInputStream()){byte[] d=new byte[4096];int n;while((n=in.read(d))>0&&b.size()<200000)b.write(d,0,n);}
   return new JSONObject(b.toString("UTF-8"));
  }finally{h.disconnect();}
 }

 /** En kanal per sort, så att man kan tysta en av dem i telefonens inställningar. */
 private static void kanaler(Context c){
  NotificationManager nm=c.getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel(MEDLEM,"Ny medlem i Relationspiloten",NotificationManager.IMPORTANCE_HIGH));
  nm.createNotificationChannel(new NotificationChannel(AVENTYR,"Någon har spelat klart äventyret",NotificationManager.IMPORTANCE_HIGH));
  nm.createNotificationChannel(new NotificationChannel(SPEL,"Någon har spelat ett spel till slutet",NotificationManager.IMPORTANCE_DEFAULT));
 }

 static void prov(Context c){visa(c,MEDLEM,"💞 Så här ser det ut","Det här är en provavisering. Ingen ny medlem den här gången.");}

 private static void visa(Context c,String kanal,String rubrik,String text){
  kanaler(c);
  SharedPreferences m=minne(c);int id=m.getInt("id",100)+1;m.edit().putInt("id",id).commit();
  PendingIntent oppna=PendingIntent.getActivity(c,0,new Intent(c,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE);
  c.getSystemService(NotificationManager.class).notify(id,new Notification.Builder(c,kanal).setSmallIcon(R.drawable.ic_avisering).setColor(0xFF2DD4BF)
   .setContentTitle(rubrik).setContentText(text).setStyle(new Notification.BigTextStyle().bigText(text))
   .setContentIntent(oppna).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PUBLIC).build());
 }
}
