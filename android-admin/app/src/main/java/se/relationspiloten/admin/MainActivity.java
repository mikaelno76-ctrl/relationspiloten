package se.relationspiloten.admin;
import android.app.Activity;
import android.app.KeyguardManager;
import android.os.Bundle;
import android.webkit.*;
import android.view.WindowManager;
import android.hardware.biometrics.BiometricPrompt;
import android.os.CancellationSignal;
import androidx.webkit.WebViewAssetLoader;
public class MainActivity extends Activity {
 private WebView web;
 private boolean unlocked=false;
 private CancellationSignal signal;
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
 web=new WebView(this);setContentView(web);
 WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(false);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
 WebViewAssetLoader loader=new WebViewAssetLoader.Builder().addPathHandler("/assets/",new WebViewAssetLoader.AssetsPathHandler(this)).build();
 web.setWebViewClient(new WebViewClient(){
 @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){return loader.shouldInterceptRequest(r.getUrl());}
 @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return true;}
 });
 web.loadUrl("https://appassets.androidplatform.net/assets/index.html");
 }
 @Override protected void onStop(){super.onStop();if(unlocked)finish();}
 @Override protected void onDestroy(){if(signal!=null)signal.cancel();if(web!=null){web.destroy();web=null;}super.onDestroy();}
}
