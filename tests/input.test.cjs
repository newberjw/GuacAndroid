// Deterministic helper tests. These are NOT a substitute for a real Guacamole session.
const test = require('node:test');
const assert = require('node:assert/strict');
const vm = require('node:vm');
const fs = require('node:fs');
const path = require('node:path');
function environment() {
    let time = 1000, sequence = 0;
    const timers = new Map();
    const ctx = {console, TextEncoder, Uint8Array, ArrayBuffer, navigator:{platform:'Linux'}, document:{body:{scrollLeft:0,scrollTop:0,offsetLeft:0,offsetTop:0},documentElement:{scrollLeft:0,scrollTop:0}}, Date:class extends Date {constructor(){super(time);} static now(){return time;}}};
    ctx.btoa=value=>Buffer.from(value,'binary').toString('base64');ctx.atob=value=>Buffer.from(value,'base64').toString('binary');ctx.window = ctx;ctx.performance={now:()=>time};
    ctx.devicePixelRatio=2.625;
    ctx.setTimeout=(f,delay)=>{timers.set(++sequence,{f,at:time+delay});return sequence;};
    ctx.clearTimeout=id=>timers.delete(id);
    ctx.setInterval=(f,delay)=>{const id=++sequence;const repeat=()=>{f();if(timers.has(id))timers.set(id,{f:repeat,at:time+delay,interval:true});};timers.set(id,{f:repeat,at:time+delay,interval:true});return id;};
    ctx.clearInterval=id=>timers.delete(id);
    vm.createContext(ctx);
    vm.runInContext(fs.readFileSync(path.join(__dirname,'../app/src/main/assets/session/guacamole-1.6.0.js'),'utf8'),ctx);
    for(const name of ['viewport','caret','typing','keys','clipboard','files','audio','scroll','progress'])vm.runInContext(fs.readFileSync(path.join(__dirname,'../app/src/main/assets/session/'+name+'.js'),'utf8'),ctx);
    function advance(ms){time+=ms;for(const [id,t] of timers){if(t.at<=time){if(!t.interval)timers.delete(id);t.f();}}}
    function element(width=1000,height=800){const handlers={};return {get offsetWidth(){return parseFloat(this.style.width)||width;},get offsetHeight(){return parseFloat(this.style.height)||height;},offsetLeft:0,offsetTop:0,offsetParent:ctx.document.body,style:{},addEventListener(n,f,capture=false){(handlers[n]??=[]).push({f,capture});},dispatch(n,touches){const e={touches,preventDefault(){},stopPropagation(){}};(handlers[n]||[]).slice().sort((a,b)=>Number(b.capture)-Number(a.capture)).forEach(({f})=>f(e));}};}
    return {G:ctx.Guacamole,advance,element,ctx};
}
test('official parser preserves Unicode and split frame boundaries',()=>{
    const {G}=environment();const parser=new G.Parser();let got;
    parser.oninstruction=(op,args)=>got={op,args:Array.from(args)};
    const raw=G.Parser.toInstruction(['clipboard','0','text/plain']);
    for(const char of raw)parser.receive(char);
    assert.deepEqual(got,{op:'clipboard',args:['0','text/plain']});
    const unicode=G.Parser.toInstruction(['name','Desktop α']);parser.receive(unicode.slice(0,7));parser.receive(unicode.slice(7));
    assert.equal(got.args[0],'Desktop α');
});
test('official touchpad emits one click per tap and releases after timeout',()=>{
    const {G,element,advance}=environment(),el=element(),pad=new G.Mouse.Touchpad(el),events=[];
    pad.onEach(['mousedown','mouseup'],e=>events.push([e.type,e.state.left]));
    el.dispatch('touchstart',[{clientX:100,clientY:100}]);advance(40);el.dispatch('touchend',[]);advance(300);
    assert.deepEqual(events,[['mousedown',true],['mouseup',false]]);
});
test('official double tap emits two clicks without an extra handler',()=>{
    const {G,element,advance}=environment(),el=element(),pad=new G.Mouse.Touchpad(el),events=[];
    pad.onEach(['mousedown','mouseup'],e=>events.push(e.type));
    for(let i=0;i<2;i++){el.dispatch('touchstart',[{clientX:100,clientY:100}]);advance(40);el.dispatch('touchend',[]);advance(60);}
    advance(300);
    assert.deepEqual(events,['mousedown','mouseup','mousedown','mouseup']);
});
test('relative motion is bounded and reset releases held mouse buttons',()=>{
    const {G,element,advance}=environment(),el=element(500,400),pad=new G.Mouse.Touchpad(el);
    el.dispatch('touchstart',[{clientX:10,clientY:10}]);advance(100);el.dispatch('touchmove',[{clientX:10000,clientY:10000}]);
    assert.equal(pad.currentState.x,499);assert.equal(pad.currentState.y,399);
    pad.press('left');pad.press('right');pad.reset();assert.equal(pad.currentState.left,false);assert.equal(pad.currentState.right,false);
});
test('official position helper accounts for pan before display scaling',()=>{
    const {G,element,ctx}=environment();const el=element();
    el.offsetParent={offsetLeft:0,offsetTop:0,scrollLeft:160,scrollTop:80,offsetParent:ctx.document.body};
    const p=G.Position.fromClientPosition(el,100,50);
    assert.equal(p.x/0.5,520);assert.equal(p.y/0.5,260);
});
test('two-finger movement produces scroll and two-finger tap right-clicks',()=>{
    const {G,element,advance}=environment(),el=element(),pad=new G.Mouse.Touchpad(el),events=[];
    pad.onEach(['mousedown'],e=>events.push({right:e.state.right,down:e.state.down}));
    el.dispatch('touchstart',[{clientX:10,clientY:10},{clientX:30,clientY:10}]);advance(50);el.dispatch('touchend',[]);advance(300);
    assert.equal(events[0].right,true);
    el.dispatch('touchstart',[{clientX:10,clientY:10},{clientX:30,clientY:10}]);advance(100);el.dispatch('touchmove',[{clientX:10,clientY:100},{clientX:30,clientY:100}]);
    assert.equal(events.at(-1).down,true);
});

function sessionFixture() {
    const {G,ctx,element,advance}=environment(),keys=[],events={},messages=[],sizes=[],argumentsSent=[];
    const viewport={clientWidth:1000,clientHeight:800,getBoundingClientRect:()=>({left:0,top:0}),appendChild(child){stage.child=child;}};
    const stage={style:{},appendChild(child){this.child=child;}};
    ctx.document.getElementById=id=>id==='viewport'?viewport:stage;
    ctx.document.createElement=()=>Object.assign(element(),{remove(){}});
    ctx.document.addEventListener=(name,handler)=>events[name]=handler;
    ctx.addEventListener=(name,handler)=>events[name]=handler;
    ctx.GuacBridge={postMessage:raw=>messages.push(JSON.parse(raw))};
    ctx.btoa=value=>Buffer.from(value,'binary').toString('base64');
    const display={getWidth:()=>1000,getHeight:()=>800,getElement:()=>element(),scale(){},showCursor(){},flush(done){done();}};
    let tunnel,client,opens=0,mouseEvents=0;const mouseStates=[];
    G.WebSocketTunnel=function(){tunnel=this;};
    G.Client=function(){
        client=this;
        this.getDisplay=()=>display;
        this.sendKeyEvent=(down,key)=>keys.push([down,key]);
        this.sendMouseState=state=>{mouseEvents++;mouseStates.push({...state});display.cursorX=Math.floor(state.x);display.cursorY=Math.floor(state.y);};
        this.sendSize=(w,h)=>sizes.push([w,h]);
        this.connect=()=>{opens++;this.onstatechange(3);display.onresize();this.onsync?.();};
        this.createArgumentValueStream=(mime,name)=>{
            const entry={mime,name,text:'',ended:false};argumentsSent.push(entry);
            return {sendBlob:value=>entry.text+=Buffer.from(value,'base64').toString('utf8'),sendEnd:()=>entry.ended=true};
        };
    };
    vm.runInContext(fs.readFileSync(path.join(__dirname,'../app/src/main/assets/session/session.js'),'utf8'),ctx);
    ctx.command({type:'configure',automatic:true,width:1280,height:720});advance(400);advance(400);
    return {G,ctx,keys,events,messages,sizes,viewport,stage,advance,client,tunnel,argumentsSent,mouseStates,opens:()=>opens,mouseEvents:()=>mouseEvents};
}

test('settled IME magnifies and centers the selected area without remote input or reconnect; close restores view',()=>{
    const f=sessionFixture(),{ctx,viewport,events,advance,messages}=f;
    ctx.command({type:'click'});const clicks=f.mouseEvents();
    const before=messages.filter(v=>v.type==='geometry').at(-1);
    ctx.command({type:'typingFocus'});ctx.command({type:'typingIme',visible:true});
    viewport.clientHeight=420;events.resize();advance(100);
    assert.notEqual(messages.filter(v=>v.type==='typingStatus').at(-1)?.state,'anchor','insets must settle');
    advance(300);
    const after=messages.filter(v=>v.type==='geometry').at(-1);
    assert.ok(after.scale>before.scale);assert.ok(Math.abs(after.x+500*after.scale/ctx.devicePixelRatio-500)<.01);assert.ok(Math.abs(after.y+400*after.scale/ctx.devicePixelRatio-210)<.01);
    assert.equal(messages.filter(v=>v.type==='typingStatus').at(-1).state,'anchor');
    // One layout release is allowed; typing magnification adds no click/keypress.
    assert.equal(f.mouseEvents(),clicks+1);assert.equal(f.opens(),1);
    ctx.command({type:'typingIme',visible:false});viewport.clientHeight=800;events.resize();advance(400);
    const closed=messages.filter(v=>v.type==='geometry').at(-1);assert.equal(closed.view,'fit');assert.equal(closed.scale,before.scale);
    ctx.command({type:'typingFocus'});ctx.command({type:'typingIme',visible:true});advance(400);
    ctx.command({type:'foreground',visible:false});ctx.command({type:'typingIme',visible:false});advance(400);
    assert.equal(messages.filter(v=>v.type==='geometry').at(-1).view,'fit','background keyboard dismissal is not a deliberate manual view adjustment');
});
test('session glue keeps keyboard modifiers across IME resize but releases on mode change and cancellation',()=>{
    const {ctx,keys,events,messages,viewport}=sessionFixture();
    ctx.command({type:'keyDown',key:0xFFE3});
    viewport.clientHeight=400;events.resize();events.blur();
    assert.deepEqual(keys,[[1,0xFFE3]],'opening native IME must retain the latched Ctrl');
    assert.equal(messages.at(-1).type,'pointerReleased');
    ctx.command({type:'mode',mode:'direct'});
    assert.deepEqual(keys.at(-1),[0,0xFFE3]);
    ctx.command({type:'keyDown',key:0xFFE9});
    ctx.command({type:'release'});
    assert.deepEqual(keys.at(-1),[0,0xFFE9]);
});

test('keyboard-open navigation retains reachable pointer and never snaps back to the click anchor',()=>{
 for(const experimental of [false,true]){
 const {ctx,viewport,events,advance,stage,messages,mouseStates}=sessionFixture();
 ctx.command({type:'typingExperimental',enabled:experimental});
 ctx.command({type:'click'});ctx.command({type:'typingFocus'});ctx.command({type:'typingIme',visible:true});viewport.clientHeight=420;events.resize();advance(400);
 const plane=stage.child;
 plane.dispatch('touchstart',[{clientX:100,clientY:100}]);advance(100);
 plane.dispatch('touchmove',[{clientX:900,clientY:350}]);advance(100);plane.dispatch('touchend',[]);advance(800);
 const point=mouseStates.at(-1),g=messages.filter(m=>m.type==='geometry').at(-1),s=g.scale/ctx.devicePixelRatio;
 assert.ok(point.x>900,'remote pointer must actually move');
 assert.ok(g.x+point.x*s>=0&&g.x+point.x*s<=viewport.clientWidth,'pointer must remain visible above the keyboard');
 assert.ok(g.y+point.y*s>=0&&g.y+point.y*s<=viewport.clientHeight,'pointer must remain vertically reachable');
 const before=[g.x,g.y];advance(1200);const after=messages.filter(m=>m.type==='geometry').at(-1);assert.deepEqual([after.x,after.y],before,'old click anchor must not reclaim the view');
 ctx.command({type:'text',text:'synthetic input'});advance(800);
 const typed=messages.filter(m=>m.type==='geometry').at(-1);assert.deepEqual([typed.x,typed.y],before,'typing without confirmed pixels must not move the view');
 ctx.command({type:'click'});advance(400);const clicked=mouseStates.filter(m=>m.left).at(-1);assert.equal(clicked.x,point.x);assert.equal(clicked.y,point.y);
 }
});

test('auto resize follows keyboard and rotation, debounces and never reconnects',()=>{
    const {ctx,viewport,sizes,events,advance,opens}=sessionFixture();
    assert.deepEqual(sizes[0],[2625,2100]);
    viewport.clientHeight=400;events.resize();viewport.clientHeight=350;events.resize();advance(400);
    assert.deepEqual(sizes.at(-1),[2625,919]);
    viewport.clientWidth=800;viewport.clientHeight=1000;events.resize();advance(400);
    assert.deepEqual(sizes.at(-1),[2100,2625]);
    ctx.command({type:'configure',automatic:false,width:1920,height:1080});advance(400);
    const count=sizes.length;
    viewport.clientHeight=400;events.resize();advance(400);
    assert.equal(sizes.length,count,'custom desktop must not shrink with keyboard');
    assert.deepEqual(sizes.at(-1),[1920,1080]);assert.equal(opens(),1);
});

test('fractional CSS bounds fill physical pixels and native/visual changes converge without reconnect',()=>{
    const {ctx,viewport,sizes,events,advance,opens,messages}=sessionFixture();
    ctx.devicePixelRatio=3.5;
    let width=1440/3.5,height=3200/3.5;
    viewport.getBoundingClientRect=()=>({x:0,y:0,left:0,top:0,width,height});
    // Legacy rounded client dimensions reproduce the 1438 x 3168-like requests in the report.
    viewport.clientWidth=Math.floor(width);viewport.clientHeight=Math.floor(height);
    ctx.command({type:'viewportChanged'});advance(400);
    assert.deepEqual(sizes.at(-1),[1440,3200]);
    const g=messages.filter(m=>m.type==='geometry').at(-1);
    assert.equal(g.vw*3.5,1440);assert.equal(g.vh*3.5,3200);
    height=3008/3.5;events.resize();ctx.command({type:'viewportChanged'});advance(400);
    assert.deepEqual(sizes.at(-1),[1440,3008]);
    ctx.command({type:'configure',automatic:false,width:1920,height:1080});advance(400);
    const count=sizes.length;height=3200/3.5;ctx.command({type:'viewportChanged'});advance(400);
    assert.equal(sizes.length,count);assert.equal(opens(),1);
});
test('required credentials use official argv streams and cannot change unrelated connection parameters',()=>{
    const {ctx,client,argumentsSent,messages}=sessionFixture();
    client.onrequired(['username','password']);
    assert.equal(messages.at(-1).type,'required');
    const values={username:'fixture-user',password:'fixture-password',hostname:'not-allowed'};
    ctx.command({type:'arguments',values});
    assert.deepEqual(argumentsSent.map(a=>[a.name,a.text,a.ended]),[['username','fixture-user',true],['password','fixture-password',true]]);
    assert.equal(values.password,undefined,'submitted fields must not remain in the command object');
    ctx.command({type:'arguments',values:{password:'duplicate'}});assert.equal(argumentsSent.length,2);
    client.onrequired(['hostname']);ctx.command({type:'arguments',values:{hostname:'not-allowed'}});
    assert.equal(argumentsSent.length,2);
});
test('panning is separate from remote mouse input and trackpad can be restored',()=>{
    const {ctx,stage,viewport,mouseEvents}=sessionFixture();
    ctx.command({type:'zoom',factor:2});ctx.command({type:'mode',mode:'pan'});const before=mouseEvents();
    stage.child.dispatch('touchstart',[{clientX:200,clientY:200}]);
    stage.child.dispatch('touchmove',[{clientX:100,clientY:150}]);stage.child.dispatch('touchend',[]);
    assert.equal(stage.style.left,'-600px');assert.equal(stage.style.top,'-450px');assert.equal(mouseEvents(),before);
    ctx.command({type:'mode',mode:'trackpad'});assert.notEqual(stage.child,undefined);
});
test('temporary tunnel instability recovers and script diagnostics do not declare a disconnect',()=>{
    const {G,tunnel,messages,events}=sessionFixture();
    tunnel.onstatechange(G.Tunnel.State.UNSTABLE);assert.equal(messages.at(-1).state,'unstable');
    tunnel.onstatechange(G.Tunnel.State.OPEN);assert.equal(messages.at(-1).state,'connected');
    events.error({filename:'https://appassets.androidplatform.net/session/session.js',lineno:99,colno:3,message:'must not leak'});
    assert.deepEqual(messages.at(-1),{type:'scriptWarning',line:99,column:3,source:'glue'});
    assert.equal(messages.filter(m=>m.type==='status').at(-1).state,'connected');
});

function touchPair(x,y,span=100) {return [{clientX:x-span/2,clientY:y},{clientX:x+span/2,clientY:y}];}
function presses(states) {return states.filter(s=>s.left||s.right||s.middle||s.up||s.down);}
test('trackpad pinch zooms around its midpoint without clicks, scrolling, remote resizing or reconnect',()=>{
    const f=sessionFixture(),{stage,advance,mouseStates,sizes}=f,plane=stage.child;
    const count=sizes.length,start=mouseStates.length;
    plane.dispatch('touchstart',touchPair(500,400));advance(50);
    plane.dispatch('touchmove',touchPair(500,400,200));
    assert.equal(stage.style.width,'2000px');assert.equal(stage.style.left,'-500px');assert.equal(stage.style.top,'-400px');
    plane.dispatch('touchmove',touchPair(550,430,240));
    assert.equal(stage.style.width,'2400px');assert.equal(stage.style.left,'-650px');assert.equal(stage.style.top,'-530px');
    plane.dispatch('touchend',[{clientX:670,clientY:430}]);advance(30);
    plane.dispatch('touchmove',[{clientX:700,clientY:520}]);plane.dispatch('touchend',[]);advance(400);
    assert.deepEqual(presses(mouseStates.slice(start)),[]);assert.equal(sizes.length,count);assert.equal(f.opens(),1);
    assert.notEqual(stage.child,plane,'finished pinch retires old official touchpad timers');
    const prior=mouseStates.length;
    stage.child.dispatch('touchstart',[{clientX:100,clientY:100}]);advance(100);
    stage.child.dispatch('touchmove',[{clientX:120,clientY:100}]);
    assert.equal(mouseStates.length,prior+1);assert.ok(mouseStates.at(-1).x>500&&mouseStates.at(-1).x<530,'relative motion uses new inverse scale');
    stage.child.dispatch('touchend',[]);advance(300);
});
test('two-finger trackpad scroll stays scrolling despite span jitter; tap still right-clicks once',()=>{
    const {stage,advance,mouseStates}=sessionFixture(),plane=stage.child;
    const width=stage.style.width,start=mouseStates.length;
    plane.dispatch('touchstart',touchPair(400,300));advance(40);
    plane.dispatch('touchmove',touchPair(400,320,104));advance(20);
    plane.dispatch('touchmove',touchPair(400,370,120));advance(20);
    plane.dispatch('touchmove',touchPair(400,440,180));advance(20);
    plane.dispatch('touchend',[{clientX:310,clientY:440}]);plane.dispatch('touchend',[]);advance(300);
    assert.equal(stage.style.width,width);
    const sent=presses(mouseStates.slice(start));assert.ok(sent.length>=2);assert.ok(sent.every(s=>s.down&&!s.left&&!s.right));
    const tapStart=mouseStates.length;
    stage.child.dispatch('touchstart',[{clientX:350,clientY:300}]);advance(10);
    stage.child.dispatch('touchstart',touchPair(400,300));advance(30);
    stage.child.dispatch('touchmove',touchPair(401,301,102));
    stage.child.dispatch('touchend',[{clientX:350,clientY:300}]);advance(10);stage.child.dispatch('touchend',[]);advance(300);
    const taps=presses(mouseStates.slice(tapStart));assert.equal(taps.length,1);assert.equal(taps[0].right,true);assert.equal(mouseStates.at(-1).right,false);
    assert.equal(stage.style.width,width);
});
test('vertical and anchored pinches cannot leak scroll or tap; zoom out and cancellation release drag',()=>{
    const f=sessionFixture(),{stage,advance,mouseStates,ctx}=f;
    ctx.command({type:'drag'});const start=mouseStates.length,plane=stage.child;
    plane.dispatch('touchstart',[{clientX:500,clientY:200},{clientX:500,clientY:400}]);advance(50);
    // One finger anchored, one moving: centroid also moves but separation is dominant.
    plane.dispatch('touchmove',[{clientX:500,clientY:200},{clientX:500,clientY:600}]);
    assert.equal(stage.style.width,'2000px');assert.deepEqual(presses(mouseStates.slice(start)),[]);
    plane.dispatch('touchmove',[{clientX:500,clientY:250},{clientX:500,clientY:450}]);
    assert.equal(stage.style.width,'1000px');plane.dispatch('touchcancel',[]);advance(400);
    assert.notEqual(stage.child,plane);assert.deepEqual(presses(mouseStates.slice(start)),[]);
    const next=mouseStates.length;stage.child.dispatch('touchstart',[{clientX:400,clientY:300}]);advance(30);stage.child.dispatch('touchend',[]);advance(300);
    assert.equal(presses(mouseStates.slice(next)).length,1);assert.equal(mouseStates.at(-1).left,false);
});
test('undecided horizontal movement is not converted into a right click and quick pinch timers stay retired',()=>{
    const {stage,advance,mouseStates}=sessionFixture();let start=mouseStates.length,plane=stage.child;
    plane.dispatch('touchstart',touchPair(300,300));advance(40);
    plane.dispatch('touchmove',touchPair(380,300));plane.dispatch('touchend',[]);advance(300);
    assert.deepEqual(presses(mouseStates.slice(start)),[]);
    plane.dispatch('touchstart',touchPair(300,300));advance(20);plane.dispatch('touchend',[]); // Right click awaiting delayed release.
    start=mouseStates.length;advance(20);plane.dispatch('touchstart',touchPair(300,300));advance(20);
    plane.dispatch('touchmove',touchPair(300,300,180));plane.dispatch('touchend',[]);advance(400);
    assert.deepEqual(presses(mouseStates.slice(start)),[]);assert.equal(mouseStates.at(-1).right,false);
});

// VNC may ask for a password before the first sync marks the protocol connected.
test('pending VNC password survives the first protocol connected event',()=>{
    const {ctx,client,argumentsSent,messages}=sessionFixture();
    client.onstatechange(2);client.onrequired(['password']);
    const start=messages.length;client.onstatechange(3);
    assert.equal(messages.slice(start).some(m=>m.type==='requiredDone'),false);
    ctx.command({type:'arguments',values:{password:'dummy-vnc-password'}});
    assert.deepEqual(argumentsSent.map(a=>[a.name,a.text,a.ended]),[['password','dummy-vnc-password',true]]);
    client.onsync();assert.equal(messages.filter(m=>m.type==='status').at(-1).state,'connected');
});

// Initial VNC required/argv occurs before guacd has allocated its display.
test('credential dialog and focus cleanup send no input or resize before a ready frame',()=>{
    const f=sessionFixture(),{client,ctx,events,mouseStates,keys,sizes,advance}=f;
    client.onstatechange(2);const before=[mouseStates.length,keys.length,sizes.length];
    client.onrequired(['password']);
    events.blur();ctx.command({type:'release'});ctx.command({type:'mode',mode:'direct'});
    for(const command of [{type:'key',key:65},{type:'modifier',key:0xFFE3},{type:'click'},{type:'drag'},{type:'scroll',down:true},{type:'cad'}])ctx.command(command);
    client.onstatechange(3);advance(400); // Early sync is not proof of display readiness.
    ctx.command({type:'release'});
    assert.deepEqual([mouseStates.length,keys.length,sizes.length],before);
    ctx.command({type:'arguments',values:{password:'dummy-vnc-password'}});client.onsync();advance(400);
    ctx.command({type:'click'});assert.equal(mouseStates.length,before[0]+2);
});

test('clean tunnel closure during a password challenge ends the prompt immediately',()=>{
    const {G,client,tunnel,messages,ctx,argumentsSent}=sessionFixture();
    client.onstatechange(2);client.onrequired(['password']);
    tunnel.onstatechange(G.Tunnel.State.CLOSED);
    assert.equal(messages.filter(m=>m.type==='status').at(-1).state,'error');
    ctx.command({type:'arguments',values:{password:'must-not-send'}});
    assert.equal(argumentsSent.length,0);
});

test('explicit input diagnostics report only safe states and event counts',()=>{
    const {ctx,client,stage,advance}=sessionFixture();
    client.onrequired(['password']);
    stage.child.dispatch('touchstart',[{clientX:100,clientY:100}]);advance(100);
    stage.child.dispatch('touchmove',[{clientX:150,clientY:100}]);
    let state=ctx.inputDiagnostics();assert.equal(state.ready,false);assert.equal(state.lastBlock,'not-ready');assert.ok(state.blocked>0);
    ctx.command({type:'arguments',values:{password:'sensitive-dummy-password'}});client.onsync();
    stage.child.dispatch('touchmove',[{clientX:200,clientY:100}]);stage.child.dispatch('touchend',[]);
    state=ctx.inputDiagnostics();assert.equal(state.ready,true);assert.ok(state.forwarded>0);assert.equal(state.starts,1);assert.equal(state.moves,2);
    assert.equal(state.mode,'trackpad');assert.ok(!JSON.stringify(state).includes('sensitive-dummy-password'));
    assert.ok(!Object.keys(state).some(k=>['x','y','password','text','key','token'].includes(k)));
});

test('stationary touchmove in the touchstart millisecond cannot poison remote coordinates',()=>{
    const {stage,advance,mouseStates}=sessionFixture(),plane=stage.child;
    plane.dispatch('touchstart',[{clientX:100,clientY:100}]);
    plane.dispatch('touchmove',[{clientX:100,clientY:100}]); // Same clock tick: official helper calculates 0/0 velocity.
    advance(16);plane.dispatch('touchmove',[{clientX:120,clientY:110}]);
    assert.ok(mouseStates.every(s=>Number.isFinite(s.x)&&Number.isFinite(s.y)),'Non-finite coordinates escaped into the official Client');
    assert.ok(mouseStates.at(-1).x>500&&mouseStates.at(-1).y>400,'A later valid movement must recover');
    plane.dispatch('touchend',[]);advance(300);
});

test('zero-duration movement on one axis preserves pointer, clicks, and a following gesture',()=>{
    const {stage,advance,mouseStates}=sessionFixture(),plane=stage.child;
    plane.dispatch('touchstart',[{clientX:100,clientY:100}]);
    plane.dispatch('touchmove',[{clientX:120,clientY:100}]); // Infinity velocity: stationary axis becomes NaN.
    advance(20);plane.dispatch('touchmove',[{clientX:140,clientY:110}]);plane.dispatch('touchend',[]);advance(300);
    plane.dispatch('touchstart',[{clientX:200,clientY:200}]);advance(40);plane.dispatch('touchend',[]);advance(300);
    assert.ok(mouseStates.every(s=>Number.isFinite(s.x)&&Number.isFinite(s.y)));
    assert.ok(mouseStates.at(-1).y>400,'The stationary axis must recover, not stay at zero');
    assert.equal(presses(mouseStates).length,1);assert.equal(mouseStates.at(-1).left,false);
});

test('pointer-path diagnostics distinguish changed output and server cursor updates without values',()=>{
    const {ctx,stage,advance,tunnel}=sessionFixture(),plane=stage.child;
    plane.dispatch('touchstart',[{clientX:100,clientY:100}]);advance(20);
    plane.dispatch('touchmove',[{clientX:140,clientY:110}]);
    let d=ctx.inputDiagnostics();assert.ok(d.motionChanges>0);assert.equal(d.cursorUpdates,d.motionChanges);assert.equal(d.cursorMatchesPointer,true);
    tunnel.oninstruction('mouse',['0','0']);d=ctx.inputDiagnostics();assert.equal(d.serverMouse,1);assert.equal(d.serverMouseMatches,0);
    assert.ok(!Object.keys(d).some(k=>['x','y','password','text','key','token'].includes(k)));
});

test('two-thumb staggered contact/release tolerates 500 ms without a left click or held right button',()=>{
 const {stage,advance,mouseStates}=sessionFixture();const p=stage.child;
 const a={clientX:100,clientY:100},b={clientX:170,clientY:100};mouseStates.length=0;
 p.dispatch('touchstart',[a]);advance(180);p.dispatch('touchstart',[a,b]);advance(170);
 p.dispatch('touchend',[b]);advance(150);p.dispatch('touchend',[]);advance(700);
 assert.equal(mouseStates.filter(s=>s.right).length,1);assert.ok(mouseStates.every(s=>!s.left&&!s.up&&!s.down));assert.equal(mouseStates.at(-1).right,false);
});
test('two-thumb timeout, movement and cancellation never fall back to left click',()=>{
 for(const kind of ['timeout','move','cancel']) {
  const {stage,advance,mouseStates}=sessionFixture();const p=stage.child,a={clientX:100,clientY:100},b={clientX:170,clientY:100};mouseStates.length=0;
  p.dispatch('touchstart',[a]);advance(100);p.dispatch('touchstart',[a,b]);advance(kind==='timeout'?600:40);
  if(kind==='move')p.dispatch('touchmove',[{...a,clientX:125},{...b,clientX:195}]);
  p.dispatch(kind==='cancel'?'touchcancel':'touchend',[]);advance(700);
  assert.ok(mouseStates.every(s=>!s.left&&!s.right));
 }
});
test('clipboard sends bounded UTF-8 blobs then a paste chord after stream end, with or without ACKs',()=>{
 for(const acknowledged of [false,true]){
  const {G,ctx,advance}=environment(),sent=[],reports=[],keys=[];let stream;
  const client={createClipboardStream:()=>stream={index:0,sendBlob:b=>sent.push(b),sendEnd:()=>sent.push('end')}};
  const k=new ctx.GuacKeys((d,v)=>keys.push([d,v]),()=>{}),clip=new ctx.GuacClipboard(G,client,k,()=>true,s=>reports.push(s));
  const text='abc 😀\n'.repeat(1000);clip.send(text,'ctrl-v');assert.equal(keys.length,0);
  if(acknowledged)stream.onack(new G.Status(0,'OK'));
  advance(500);assert.equal(sent.at(-1),'end');assert.equal(keys.length,0);advance(250);
  assert.equal(Buffer.concat(sent.slice(0,-1).map(b=>Buffer.from(b,'base64'))).toString('utf8'),text);
  assert.ok(sent.slice(0,-1).every(b=>Buffer.from(b,'base64').length<=6048));
  assert.deepEqual(keys,[[1,0xFFE3],[1,0x76],[0,0x76],[0,0xFFE3]]);assert.match(reports.at(-1),/Paste shortcut sent/);
  assert.equal(reports.at(-1).includes('no clipboard acknowledgement'),!acknowledged);
 }
});
test('clipboard early/late rejection, held keys and background never send a paste shortcut',()=>{
 for(const kind of ['reject','late-reject','held','background']) {
  const {G,ctx,advance}=environment(),sent=[],reports=[],keys=[];let stream,ready=true;
  const client={createClipboardStream:()=>stream={index:0,sendBlob:b=>sent.push(b),sendEnd:()=>sent.push('end')}};
  const k=new ctx.GuacKeys((d,v)=>keys.push([d,v]),()=>{}),clip=new ctx.GuacClipboard(G,client,k,()=>ready,s=>reports.push(s));
  if(kind==='held')k.toggle(0xFFE9);keys.length=0;clip.send('synthetic','ctrl-v');
  if(kind==='reject')stream.onack(new G.Status(0x100,'private server message'));
  if(kind==='background')ready=false;
  advance(500);if(kind==='late-reject')clip.ack(0,0x100);advance(250);
  assert.equal(keys.length,0);assert.ok(!reports.join().includes('private server message'));
 }
});
