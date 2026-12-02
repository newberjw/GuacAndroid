"""Disposable lab only: Gecko's real insertion rectangle, never application text.
No coordinates are provided to production detection. Uses the browser's built-in
Marionette test protocol through docker exec; no port is published or companion installed.
Run with the private lab distro's Python, not on a production browser.
"""
import json, subprocess, selectors, time, sys, select
from x11_reference import XImage

class Browser:
    def __init__(self):
        self.p = subprocess.Popen(['docker','exec','-i','guacandroid_stock_lab-target-1','bash','-c',
            'exec 3<>/dev/tcp/127.0.0.1/2828; cat <&3 & reader=$!; trap \'kill "$reader" 2>/dev/null || true\' EXIT; cat >&3'],stdin=subprocess.PIPE,stdout=subprocess.PIPE,stderr=subprocess.DEVNULL,bufsize=0)
        self.seq=0
        self.receive()
        self.call('WebDriver:NewSession',{'capabilities':{'alwaysMatch':{}}})
        self.call('Marionette:SetContext',{'value':'chrome'})
    def read(self,n):
        b=b''; deadline=time.monotonic()+10
        with selectors.DefaultSelector() as poll:
            poll.register(self.p.stdout,selectors.EVENT_READ)
            while len(b)<n:
                if not poll.select(max(0,deadline-time.monotonic())):raise TimeoutError('Browser reference timed out')
                chunk=self.p.stdout.read(n-len(b))
                if not chunk:raise RuntimeError('Browser reference closed')
                b+=chunk
        return b
    def receive(self):
        size=b''
        while True:
            c=self.read(1)
            if c==b':':break
            size+=c
            if len(size)>10:raise RuntimeError('Invalid reference framing')
        return json.loads(self.read(int(size)))
    def call(self,method,args):
        self.seq+=1;b=json.dumps([0,self.seq,method,args]).encode()
        self.p.stdin.write(str(len(b)).encode()+b':'+b)
        r=self.receive()
        if r[1]!=self.seq or r[2]:raise RuntimeError('Reference command failed: '+str(r[2] and (r[2].get('error'),r[2].get('message'))))
        return r[3]
    def js(self,script):
        return self.call('WebDriver:ExecuteScript',{'script':script,'args':[],'newSandbox':False,'sandbox':'caret-reference'})['value']
    def close(self):
        try:self.call('WebDriver:DeleteSession',{})
        finally:
            self.p.stdin.close()
            try:self.p.wait(timeout=2)
            except subprocess.TimeoutExpired:self.p.terminate()

QUERY="""const w=window,u=w.windowUtils,e=w.document.activeElement;const s=u.sendQueryContentEvent(u.QUERY_SELECTED_TEXT,0,0,0,0);if(!s.succeeded)return {ok:false,selection:false,element:e.localName,focused:w.document.hasFocus()};const q=u.sendQueryContentEvent(u.QUERY_CARET_RECT,s.offset,0,0,0);return q.succeeded?{ok:true,x:q.left+w.mozInnerScreenX,y:q.top+w.mozInnerScreenY,width:q.width,height:q.height,dpr:w.devicePixelRatio,element:e.localName,color:w.getComputedStyle(e).caretColor}:{ok:false,selection:true,element:e.localName};"""
if __name__=='__main__':
    b=Browser()
    try:
        if '--focus' in sys.argv:b.js('window.gURLBar.focus();return true;')
        if '--ordinary' in sys.argv:b.js("window.gURLBar.inputField.style.setProperty('caret-color','auto','important');return true;")
        content_color=None
        if '--content' in sys.argv:
            b.call('Marionette:SetContext',{'value':'content'})
            if '--ordinary' in sys.argv:b.js("for(const e of document.querySelectorAll('input,textarea'))e.style.setProperty('caret-color','auto','important');return true;")
            content_color=b.js('return getComputedStyle(document.activeElement).caretColor;')
            b.call('Marionette:SetContext',{'value':'chrome'})
        duration=float(sys.argv[sys.argv.index('--observe')+1]) if '--observe' in sys.argv else 0
        if not duration:print(json.dumps(b.js(QUERY)))
        else:
            image=XImage()
            end=time.monotonic()+duration;stats={'queries':0,'ok':0,'positionsChanged':0,'sourceVisible':0,'sourceNoColor':0,'sourcePixelMax':0,'movingVisible':0,'movingNoColor':0,'elements':{},'colors':{},'maxQueryMs':0,'maxIntervalMs':0};last=None;previous=0
            while time.monotonic()<end:
                if '--stream' in sys.argv and select.select([sys.stdin],[],[],0)[0]:
                    if sys.stdin.readline().strip() in ('','stop'):break
                now=time.monotonic();v=b.js(QUERY);done=time.monotonic();stats['maxQueryMs']=max(stats['maxQueryMs'],(done-now)*1000)
                if previous:stats['maxIntervalMs']=max(stats['maxIntervalMs'],(now-previous)*1000)
                previous=now;stats['queries']+=1;el=v.get('element','unknown');stats['elements'][el]=stats['elements'].get(el,0)+1
                if v['ok']:
                    if content_color:v['color']=content_color
                    stats['ok']+=1;col=v['color'];stats['colors'][col]=stats['colors'].get(col,0)+1
                    point=(v['x'],v['y'])
                    moved=last is not None and point!=last
                    if moved:stats['positionsChanged']+=1
                    last=point
                    count,rows=image.evidence(max(0,int(v['x'])-3),max(0,int(v['y'])),int(v['width'])+6,int(v['height']))
                    colored=v['color']=='rgb(255, 0, 255)'
                    visible=count>=8 if colored else rows>=v['height']*.65
                    stats['sourcePixelMax']=max(stats['sourcePixelMax'],count)
                    stats['sourceVisible' if visible else 'sourceNoColor']+=1
                    if moved:stats['movingVisible' if visible else 'movingNoColor']+=1
                    if '--stream' in sys.argv:
                        print(json.dumps({'mono':(now+done)*500,'uncertainty':(done-now)*1000,'x':v['x'],'y':v['y'],'w':v['width'],'h':v['height'],'colored':colored,'sourceColorVisible':visible}),flush=True)
                time.sleep(.012 if '--stream' in sys.argv else .05)
            image.close()
            print(json.dumps({'summary':stats} if '--stream' in sys.argv else stats),flush=True)
    finally:b.close()
