const test=require('node:test'),assert=require('node:assert/strict'),vm=require('node:vm'),fs=require('node:fs');
const View=require('../app/src/main/assets/session/viewport.js');
function setup(){
 let now=1000,reads=0;const jobs=new Map();let id=0;
 class Caret{reset(){this.target=null;this.state='searching';}remember(){return null;}sample(){reads++;return null;}expire(){}}
 Caret.capture=()=>({});
 const ctx={GuacCaret:Caret,document:{createElement:()=>({})},performance:{now:()=>now},setInterval:()=>0,clearInterval(){},setTimeout(f){jobs.set(++id,f);return id;},clearTimeout(i){jobs.delete(i);}};
 vm.createContext(ctx);vm.runInContext(fs.readFileSync(require.resolve('../app/src/main/assets/session/typing.js'),'utf8'),ctx);
 const g=new View();g.resize(1920,1080,412,700,2.625);g.view('fill');
 const t=new ctx.GuacTyping(g,{},()=>{},()=>{},()=>true);
 return {t,g,reads:()=>reads,step(){now+=400;for(const [i,f]of [...jobs]){jobs.delete(i);f();}t.tick();},view:()=>[g.x,g.y,g.scale],open(){t.arm({x:1800,y:900});t.ime(true);g.resize(1920,1080,412,350,2.625);this.step();}};
}
test('fully off never starts a typing session, reads pixels or moves the resized view',()=>{
 const h=setup();h.t.configure({opening:false,following:false,restore:true});h.open();const before=h.view();
 for(let i=0;i<10;i++){h.t.click({x:100,y:50});h.t.input();h.t.arm(h.t.anchor);h.t.frame();h.step();}
 assert.deepEqual(h.view(),before);assert.equal(h.reads(),0);assert.equal(h.g.typingSession,null);
});
test('opening-only magnifies once, repeated Show Keyboard and new clicks cannot replay the anchor',()=>{
 const h=setup();h.open();assert.ok(h.g.scale>1);h.g.pan(100,100);const before=h.view();
 h.t.arm({x:10,y:10},true);h.t.click({x:1900,y:900});h.step();assert.deepEqual(h.view(),before);assert.equal(h.reads(),0);
});
test('experimental opening magnifies current view instead of an unconfirmed search or click',()=>{
 const h=setup();h.t.configure({opening:true,following:true,restore:true});h.t.arm({x:1900,y:1000});h.t.ime(true);
 const center=h.g.remote(h.g.vw/2,h.g.vh/2);h.step();const after=h.g.remote(h.g.vw/2,h.g.vh/2);
 assert.deepEqual(after,center);assert.ok(h.g.scale>1);assert.equal(h.t.detector.target,null);
});
test('enabling, disabling and repeated resume keep zoom and position; disable cancels queued capture',()=>{
 const h=setup();h.open();h.t.enable(true);h.t.navigation();h.g.pan(150,80);const before=h.view();
 h.t.arm(h.t.anchor,true);h.step();assert.deepEqual(h.view(),before);
 h.t.frame();const reads=h.reads();h.t.configure({opening:false,following:false,restore:false});const disabled=h.view();h.step();assert.equal(h.reads(),reads);assert.deepEqual(h.view(),disabled);
});
test('following without opening assistance centers confirmed pixels without changing chosen zoom',()=>{
 const h=setup();h.t.configure({opening:false,following:true,restore:false});h.open();const scale=h.g.scale;
 h.t.detector.sample=()=>{h.t.detector.state='tracking';return {x:1000,y:500,w:2,h:20};};h.t.frame();h.step();
 assert.equal(h.g.scale,scale);const p=h.g.remote(h.g.vw/2,h.g.vh/2);assert.equal(p.x,1001);assert.equal(p.y,510);
});
test('restore choice survives closure; manual adjustments win over restoring an obsolete saved view',()=>{
 for(const restore of [false,true])for(const manual of [false,true]){
  const h=setup();h.t.configure({opening:true,following:false,restore});h.open();if(manual)h.g.zoom(1.2);const scale=h.g.scale;
  h.t.ime(false);h.step();assert.equal(h.g.typingSession,null);
  if(restore&&!manual)assert.equal(h.g.mode,'fill');else{assert.equal(h.g.mode,'custom');assert.equal(h.g.scale,scale);}
  assert.ok(h.g.x<=0&&h.g.x+h.g.w*h.g.scale>=h.g.vw);
 }
});
test('IME closure cancels pending analysis immediately and rapid reopen keeps the current view',()=>{
 const h=setup();h.t.enable(true);h.open();const before=h.view(),session=h.g.typingSession;
 h.t.frame();const reads=h.reads();h.t.ime(false);assert.equal(h.t.frameTask,null);assert.equal(h.reads(),reads);
 h.t.arm(h.t.anchor,false);assert.equal(h.t.zoomed,true);h.t.ime(true);h.step();assert.equal(h.g.typingSession,session);assert.deepEqual(h.view(),before);
 h.t.ime(false);h.step();assert.equal(h.g.typingSession,null);
});
test('a new opening after fully disabling assistance does not inherit previous IME visibility',()=>{
 const h=setup();h.open();h.t.configure({opening:false,following:false,restore:false});h.t.ime(false);h.step();
 h.t.configure({opening:true,following:false,restore:true});h.t.arm(h.t.anchor);h.step();
 assert.equal(h.t.armed,true);assert.equal(h.t.wasVisible,false);assert.ok(h.g.typingSession);
 h.t.ime(true);h.step();assert.equal(h.t.zoomed,true);
});
test('debug movement reasons are bounded and absent by default',()=>{
 const h=setup();h.open();assert.equal(h.t.movements,undefined);h.t.debug=true;
 for(let i=0;i<40;i++)h.t.trace('caret-follow','confirmed-pixels');assert.equal(h.t.movements.length,32);
 assert.deepEqual(Object.keys(h.t.movements[0]).sort(),['at','reason','scale','source','x','y']);
 h.t.configure({opening:true,following:false,restore:true});assert.equal(h.t.movements,null);
});
test('late settings and keyboard callbacks cannot rearm a disconnected tracker',()=>{
 const h=setup();h.t.enable(true);h.open();h.t.frame();h.t.stop();const reads=h.reads(),before=h.view();
 h.t.configure({opening:true,following:true,restore:true});h.t.arm(h.t.anchor);h.t.ime(true);h.t.input();h.step();
 assert.equal(h.t.armed,false);assert.equal(h.reads(),reads);assert.deepEqual(h.view(),before);
});
test('trackpad plane covers letterboxing at both ends during typing edge allowance; direct remains image-only',()=>{
 const source=fs.readFileSync(require.resolve('../app/src/main/assets/session/session.js'),'utf8');
 const fn=source.slice(source.indexOf('    function planeLayout()'),source.indexOf('    function paint()'));
 for(const mode of ['trackpad','pan','direct'])for(const [x,y]of [[-120,-90],[130,170],[-700,-500]]){
  const geometry={x,y,w:1920,h:1080,scale:.2,vw:412,vh:700},plane={style:{}};vm.runInNewContext(fn+';planeLayout();',{mode,geometry,plane});
  const s=Object.fromEntries(Object.entries(plane.style).map(([k,v])=>[k,parseFloat(v)]));
  if(mode==='direct'){assert.equal(s.left,x);assert.equal(s.width,384);}else{assert.ok(s.left<=0&&s.top<=0);assert.ok(s.left+s.width>=412);assert.ok(s.top+s.height>=700);}
 }
});
