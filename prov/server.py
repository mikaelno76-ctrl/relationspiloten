# Låtsad Supabase för provet i emulatorn
import json, threading, http.server, datetime
S={'medlemmar':0,'profiler':0,'spel':[],'kand':True,'logg':[]}
class H(http.server.BaseHTTPRequestHandler):
    def do_POST(s):
        b=json.loads(s.rfile.read(int(s.headers['content-length']))); n=s.path.split('/')[-1]
        S['logg'].append((n,(b.get('p_token') or '')[:6],b.get('p_sedan'),s.headers.get('apikey','')[:14]))
        nu=datetime.datetime.now(datetime.timezone.utc).isoformat()
        if n=='avisering_hamta': u={'ok':True,'nu':nu,'medlemmar':S['medlemmar'] if b.get('p_sedan') else 0,'profiler':S['profiler'] if b.get('p_sedan') else 0,'spel':S['spel']} if S['kand'] else {'ok':False,'error':'token'}
        else: u={'ok':True}
        d=json.dumps(u).encode(); s.send_response(200); s.send_header('content-type','application/json'); s.send_header('content-length',str(len(d))); s.end_headers(); s.wfile.write(d)
    def log_message(s,*a): pass
def start(): h=http.server.ThreadingHTTPServer(('0.0.0.0',8099),H); threading.Thread(target=h.serve_forever,daemon=True).start()
