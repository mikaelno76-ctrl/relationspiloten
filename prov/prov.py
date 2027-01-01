import subprocess,time,json,re,urllib.request,os,sys,traceback
import websocket, server
from server import S
UT='resultat'; os.makedirs(UT,exist_ok=True); logg=open(UT+'/logg.txt','w')
def sag(*a): print(*a,flush=True); print(*a,file=logg,flush=True)
def adb(*a,**k): return subprocess.run(['adb',*a],capture_output=True,text=True,timeout=90).stdout
def sh(c): return adb('shell',c)
def bild(n): open(f'{UT}/{n}.png','wb').write(subprocess.run(['adb','exec-out','screencap','-p'],capture_output=True).stdout)
P='se.relationspiloten.admin'
def tryck(*texter,n=8):
    for _ in range(n):
        sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml')
        for t in texter:
            m=re.search(r'text="%s"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"'%re.escape(t),x)
            if m: a=list(map(int,m.groups())); sh(f'input tap {(a[0]+a[2])//2} {(a[1]+a[3])//2}'); return t
        time.sleep(1.5)
    return 'HITTADE INTE: '+str(re.findall(r'text="([^"]+)"',x))[:600]
def framme(): return re.findall(r'(?:mResumedActivity|topResumedActivity).*?(\S+/\S+)',sh('dumpsys activity activities'))[:2]
class Sida:
    def __init__(s):
        for _ in range(20):
            m=re.search(r'webview_devtools_remote_\d+',sh('cat /proc/net/unix'))
            if m: break
            time.sleep(1)
        adb('forward','tcp:9222','localabstract:'+m.group(0)); time.sleep(.5)
        t=json.load(urllib.request.urlopen('http://127.0.0.1:9222/json')); s.ws=websocket.create_connection(t[0]['webSocketDebuggerUrl'],suppress_origin=True,timeout=30); s.i=0
    def js(s,kod):
        s.i+=1; s.ws.send(json.dumps({'id':s.i,'method':'Runtime.evaluate','params':{'expression':kod,'returnByValue':True,'awaitPromise':True}}))
        while True:
            r=json.loads(s.ws.recv())
            if r.get('id')==s.i: return r['result'].get('result',{}).get('value',r['result'].get('exceptionDetails'))
    def bild(s,n):
        import base64; s.i+=1; s.ws.send(json.dumps({'id':s.i,'method':'Page.captureScreenshot'}))
        while True:
            r=json.loads(s.ws.recv())
            if r.get('id')==s.i: open(f'{UT}/{n}.png','wb').write(base64.b64decode(r['result']['data'])); return
LATSAS='''window.fetch=function(u,o){var n=u.split('/').pop(),b=JSON.parse(o.body);window.anrop=(window.anrop||[]).concat([[n,(b.p_token||'').length]]);
var r={admin_oversikt:{members:[],matches:[],flagged_messages:[],total_messages_count:0},admin_registrerade:{ok:true,antal:9,utan_profil:[{alias:'provkonto',dag:'2027-01-01',pausad:false}]}}[n]||{ok:true};
return Promise.resolve(new Response(JSON.stringify(r),{status:200}))};'''
def oppna():
    sh(f'am start -n {P}/.MainActivity')
    for v in range(10):
        time.sleep(5)
        m=re.search(r'webview_devtools_remote_\d+',sh('cat /proc/net/unix'))
        if m:
            adb('forward','tcp:9222','localabstract:'+m.group(0))
            try:
                if json.load(urllib.request.urlopen('http://127.0.0.1:9222/json')): break
            except Exception: pass
        sh('uiautomator dump /sdcard/u.xml'); x=sh('cat /sdcard/u.xml'); sag('låsruta:',v,re.findall(r'text="([^"]+)"',x)[:8],framme())
        if 'EditText' in x or 'PIN' in x: sh('input text 1234'); time.sleep(1); sh('input keyevent 66')
        elif not framme() or P not in str(framme()): sh('input keyevent 82'); sh(f'am start -n {P}/.MainActivity')
    time.sleep(3); sag('framme:',framme()); return Sida()
def loggain(s):
    s.js(LATSAS); s.js("document.getElementById('key').value='x';document.getElementById('loginBtn').click()"); time.sleep(1.5)
def notiser():
    d=sh('dumpsys notification --noredact'); ut=[]
    for r in re.split(r'NotificationRecord\(',d)[1:]:
        if 'pkg='+P in r:
            a=re.search(r'android\.title=String \((.*)\)',r); b=re.search(r'android\.text=String \((.*)\)',r); k=re.search(r'channel=(\w+)',r)
            if a and b and (k.group(1),a.group(1),b.group(1)) not in ut: ut.append((k.group(1),a.group(1),b.group(1)))
    return ut
def jobb(): sag('jobb:',sh(f'cmd jobscheduler run -f {P} 1').strip()); time.sleep(6)
try:
    server.start(); sag('install',adb('install','-r','app.apk').strip()); sh('settings put global hide_error_dialogs 1'); time.sleep(60); sag('pin',sh('locksettings set-pin 1234').strip()); sh('settings put system screen_off_timeout 1800000')
    sag('android',sh('getprop ro.build.version.release').strip())
    s=oppna(); s.js('1'); sag('bro:',s.js('typeof AdminApp+" "+AdminApp.status()')); loggain(s); s.bild('1-avstangt'); sag('kort:',s.js("document.getElementById('avis').innerText"))
    S['spel']=[{'dag':'2027-01-01','spel':'ua','n':3,'vad':'spelat en hel resa i Språngskiktet'}]
    s.js("document.querySelector('#avis .btn').click()"); time.sleep(3); bild('2-fraga-aviseringar'); sag('tryck 1:',tryck('Allow','Tillåt')); time.sleep(3); bild('3-fraga-batteri'); sag('framme före batterifrågan:',framme(),[x[-160:] for x in adb('logcat','-d','-b','crash').splitlines()][:12],[x[30:230] for x in adb('logcat','-d','-s','ActivityTaskManager').splitlines() if 'START' in x][-4:]); sag('tryck 2:',tryck('Allow','Tillåt')); time.sleep(3)
    sag('framme efter frågorna:',framme()); sag('kort:',s.js("document.getElementById('avis').innerText")); sag('status:',s.js('AdminApp.status()')); sag('anrop:',s.js('JSON.stringify(window.anrop)')); s.bild('4-pa')
    sag('batteriundantag:',P in sh('dumpsys deviceidle whitelist')); sag('notiser efter start (ska vara tomt):',notiser()); sag('server:',S['logg'])
    d=sh('dumpsys jobscheduler '+P); sag('schema:',re.findall(r'PERIODIC: \S+ \S+|PERSISTED|Standby bucket: \S+|Network type: [^\n]{0,40}',d)[:6])
    s.js("Array.from(document.querySelectorAll('#avis .btn')).filter(b=>b.textContent=='Skicka ett prov')[0].click()"); time.sleep(2); sag('prov:',notiser())
    sh('input keyevent HOME'); time.sleep(2); sag('framme efter hem:',framme())
    S.update(medlemmar=1,profiler=1); S['spel']=[{'dag':'2027-01-01','spel':'ua','n':4,'vad':'spelat en hel resa i Språngskiktet'},{'dag':'2027-01-01','spel':'salt','n':2,'vad':'spelat Brickan på Grand till slutet'}]
    jobb(); sag('efter händelser:'); [sag('  ',x) for x in notiser()]
    sh('cmd statusbar expand-notifications'); time.sleep(2); bild('5-notiser'); sh('cmd statusbar collapse')
    fore=len(notiser()); S.update(medlemmar=0,profiler=0); jobb(); sag('inget nytt ger inget nytt:',len(notiser())==fore)
    sh('cmd notification post x y z'); S['kand']=False; jobb(); sag('okänd token:',[x for x in notiser() if 'stannat' in x[1]]); S['kand']=True
    s=oppna(); loggain(s); sag('kort efter stopp:',s.js("document.getElementById('avis').innerText")); s.bild('6-stannat')
    s.js("document.querySelector('#avis .btn').click()"); time.sleep(3); sag('på igen utan nya frågor:',framme(),s.js("document.getElementById('avis').innerText"))
    s.js("Array.from(document.querySelectorAll('#avis .btn')).filter(b=>b.textContent=='Stäng av')[0].click()"); time.sleep(3); sag('av:',s.js('AdminApp.status()')); sag('server sist:',S['logg'][-1]); sag('jobb kvar:',sh(f'cmd jobscheduler run -f {P} 1').strip())
    sag('krascher:',[x for x in adb('logcat','-d','-b','crash').splitlines() if 'relationspiloten' in x][:10])
except Exception: sag(traceback.format_exc()[-300:]); bild('fel'); [sag(x[19:260]) for x in adb('logcat','-d','-b','events').splitlines() if P in x and re.search('wm_|am_',x)][-40:]; sag(adb('logcat','-d','-t','200','*:E')[-3000:])
logg.close()
