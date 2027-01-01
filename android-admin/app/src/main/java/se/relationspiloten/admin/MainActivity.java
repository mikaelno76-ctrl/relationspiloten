package se.relationspiloten.admin;
import android.app.Activity;
import android.app.KeyguardManager;
import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.webkit.*;
import android.view.WindowManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.CancellationSignal;
import androidx.webkit.WebViewAssetLoader;
public class MainActivity extends Activity {
 private WebView web;
 private boolean unlocked=false;
 private CancellationSignal signal;
 private boolean fragar=false; // en av telefonens egna frågerutor ligger framför appen
 @Override public void onCreate(Bundle b) {
 super.onCreate(b);
 getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
 KeyguardManager km=getSystemService(KeyguardManager.class);
 if(!km.isDeviceSecure()){new android.app.AlertDialog.Builder(this).setMessage("Aktivera skärmlås i Android först.").setPositiveButton("Stäng",(d,w)->finish()).setCancelable(false).show();return;}
 signal=new CancellationSignal();
 new BiometricPrompt.Builder(this).setTitle("Relationspiloten Admin").setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG | android.hardware.biometrics.BiometricManager.Authenticators.DEVICE_CREDENTIAL).build().authenticate(signal,getMainExecutor(),new BiometricPrompt.AuthenticationCallback(){
 @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r){unlocked=true;openAdmin();}
 @Override public void onAuthenticationError(int code,CharSequence msg){finish();}
 });
 }
 private void openAdmin(){
 if(BuildConfig.PROV)WebView.setWebContentsDebuggingEnabled(true);
 web=new WebView(this);setContentView(web);
 WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(false);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
 WebViewAssetLoader loader=new WebViewAssetLoader.Builder().addPathHandler("/assets/",new WebViewAssetLoader.AssetsPathHandler(this)).build();
 web.setWebViewClient(new WebViewClient(){
 @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return loader.shouldInterceptRequest(r.getUrl());}
 @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
 });
 web.addJavascriptInterface(new Bro(),"AdminApp"); // sidan är appens egen fil, och ingen annan sida kan laddas
 Avisering.schemalagg(this);new Thread(()->Avisering.kolla(getApplicationContext())).start();
 web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
 }
 /** Det adminsidan får be appen om. */
 private class Bro {
 @JavascriptInterface public String status(){return Avisering.status(MainActivity.this).toString();}
 @JavascriptInterface public String nyToken(){return Avisering.nyToken();}
 @JavascriptInterface public void pa(String token){
 if(token==null||!token.matches("[0-9a-f]{64}"))return;
 Avisering.slaPa(getApplicationContext(),token);new Thread(()->Avisering.kolla(getApplicationContext())).start();
 runOnUiThread(MainActivity.this::fragaOmLov);
 }
 @JavascriptInterface public void av(){Avisering.slaAv(getApplicationContext());}
 @JavascriptInterface public void prov(){Avisering.prov(getApplicationContext());}
 @JavascriptInterface public void batteri(){runOnUiThread(MainActivity.this::fragaOmBatteri);}
 @JavascriptInterface public void installningar(){runOnUiThread(()->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName())));}
 }
 private void fragaOmLov(){
 if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){fragar=true;requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},1);}
 else fragaOmBatteri();
 }
 @Override public void onRequestPermissionsResult(int kod,String[] namn,int[] svar){super.onRequestPermissionsResult(kod,namn,svar);if(kod==1){fragar=false;fragaOmBatteri();}}
 @Override protected void onActivityResult(int kod,int svar,Intent i){super.onActivityResult(kod,svar,i);if(kod==2){fragar=false;ritaOm();}}
 /** Android söver appar som inte används. Utan det här undantaget tystnar aviseringarna just när man slutat titta. */
 private void fragaOmBatteri(){
 if(getSystemService(PowerManager.class).isIgnoringBatteryOptimizations(getPackageName())){ritaOm();return;}
 fragar=true;
 try{startActivityForResult(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,Uri.parse("package:"+getPackageName())),2);}
 catch(ActivityNotFoundException e){fragar=false;ritaOm();}
 }
 private void ritaOm(){if(web!=null)web.evaluateJavascript("window.renderAvis&&renderAvis()",null);}
 @Override protected void onResume(){super.onResume();ritaOm();}
 @Override protected void onStop(){super.onStop();if(unlocked&&!fragar)finish();}
 @Override protected void onDestroy(){if(signal!=null)signal.cancel();if(web!=null){web.destroy();web=null;}super.onDestroy();}
}
