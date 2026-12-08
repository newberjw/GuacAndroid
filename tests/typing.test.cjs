const test=require('node:test'),assert=require('node:assert/strict'),vm=require('node:vm'),fs=require('node:fs');
function harness(){
 let now=500,reads=0,expired=0,sampleCost=0;const tasks=new Map();let next=0;
 class Caret{constructor(){this.reset();}reset(){this.state='searching';this.target=this.model=this.resumeModel=null;}remember(){return this.state==='tracking'&&this.visibleEvidence?this.model:null;}resume(model){this.reset();this.resumeModel=model;}sample(){reads++;now+=sampleCost;return null;}expire(){expired++;}}
 Caret.capture=()=>({});
 const context={GuacCaret:Caret,document:{createElement:()=>({})},performance:{now:()=>now},setInterval:()=>0,clearInterval(){},setTimeout(fn,ms){const id=++next;tasks.set(id,{fn,at:now+ms});return id;},clearTimeout(id){tasks.delete(id);}};
 vm.createContext(context);vm.runInContext(fs.readFileSync(require.resolve('../app/src/main/assets/session/typing.js'),'utf8'),context);
 const geometry={w:1920,h:1080,vw:400,vh:300,typingManual:false,remote(x,y){return{x,y};},centerTyping(){},beginTyping(){this.typingSession??={};this.typingManual=false;},endTyping(){this.typingSession=null;this.typingManual=false;},suspendTyping(){this.typingManual=true;},typingSession:{}};
 const t=new context.GuacTyping(geometry,{},()=>{},()=>{},()=>true);
 Object.assign(t,{armed:true,visible:true,experimental:true,zoomed:true,anchor:{x:200,y:100},settled:0});
 return {t,geometry,reads:()=>reads,expired:()=>expired,cost(ms){sampleCost=ms;},advance(ms){now+=ms;for(const [id,task] of [...tasks])if(task.at<=now){tasks.delete(id);task.fn();}}};
}
test('completed frames trigger analysis; unchanged polling ticks do not reread pixels',()=>{
 const h=harness();h.t.frame();h.advance(40);assert.equal(h.reads(),1);
 for(let i=0;i<10;i++){h.advance(120);h.t.tick();}assert.equal(h.reads(),1);assert.ok(h.expired()>0);
 h.t.frame();h.advance(40);assert.equal(h.reads(),2);
});
test('display bursts coalesce and stopping cancels pending frame work',()=>{
 const h=harness();for(let i=0;i<100;i++)h.t.frame();h.advance(40);assert.equal(h.reads(),1);
 h.t.frame();h.t.stop();h.advance(100);assert.equal(h.reads(),1);
});
test('completed frames cannot reclaim view during deliberate navigation or active gestures',()=>{
 const h=harness();h.t.navigation();h.t.frame();h.advance(40);assert.equal(h.reads(),0);assert.equal(h.t.state,'paused');
 h.t.gesture(true);h.t.input();h.t.frame();h.advance(40);assert.equal(h.reads(),0);
 h.t.gesture(false);h.t.frame();h.advance(40);assert.equal(h.reads(),1);assert.equal(h.t.state,'searching');
});
test('reopen retains only a search seed from the moving caret, not its evidence or old click',()=>{
 const h=harness(),t=h.t;t.anchor={x:80,y:40};t.searchPoint={x:500,y:700};t.detector.target={x:500,y:700};
 t.close();t.arm({x:80,y:40});assert.equal(t.searchPoint.y,700);assert.equal(t.detector.target,null);
 t.click({x:300,y:200});assert.equal(t.searchPoint.y,200);assert.equal(t.detector.target,null);
});
test('new field and close invalidate queued frame work and retained height models',()=>{
 const h=harness();h.t.detector.model={h:29};h.t.frame();h.t.click({x:300,y:200});h.advance(40);assert.equal(h.reads(),0);assert.equal(h.t.detector.model,null);
 h.t.frame();h.t.close();h.advance(500);assert.equal(h.reads(),0);
});
test('narrowing capture height cannot exclude the beginning of a horizontally scrolling field',()=>{
 const h=harness(),t=h.t;t.tick();assert.equal(t.roi.x,0);
 t.detector.target={x:500,y:100,w:2,h:29};t.detector.model={h:29};t.detector.lastSeen=500;
 t.frame();h.advance(40);assert.equal(t.roi.h,192);assert.equal(t.roi.x,0);
 t.searchPoint={x:500,y:114};t.anchor={x:100,y:100};t.close();t.arm({x:100,y:100});t.ime(true);h.advance(300);t.tick();
 assert.equal(t.roi.x,116);assert.equal(t.detector.target,null);
});
test('a focused IME restored after rotation re-arms fresh detection without a second button command',()=>{
 const h=harness(),t=h.t;t.wasVisible=true;t.ime(false);h.advance(300);t.tick();assert.equal(t.armed,false);
 t.ime(true);assert.equal(t.armed,true);assert.equal(t.detector.target,null);h.advance(300);t.frame();h.advance(40);assert.equal(h.reads(),1);
 t.navigation();t.ime(false);h.advance(300);t.tick();t.ime(true);assert.equal(h.geometry.typingManual,true);
 t.frame();h.advance(300);assert.equal(h.reads(),1);assert.equal(t.state,'paused');
});

test('lost scrolling-field evidence retries the original field region without centering a guess',()=>{
 const h=harness(),t=h.t;let centers=0;h.geometry.centerTyping=()=>centers++;
 t.anchor={x:100,y:620};t.searchPoint={x:1500,y:620};t.tick();assert.ok(t.roi.x>700);
 t.detector.state='lost';t.detector.lastSeen=500;t.detector.visibleEvidence=false;
 h.advance(800);t.input();t.frame();h.advance(40);
 assert.equal(t.roi.x,0);assert.equal(centers,0);assert.equal(t.detector.target,null);
 t.click({x:1400,y:200});h.advance(300);t.frame();h.advance(40);
 assert.ok(t.roi.x>700);assert.equal(t.recoveryPoint,null);
});

test('recovery reads are bounded and cannot replace visible evidence or manual ownership',()=>{
 const h=harness(),t=h.t;t.anchor={x:100,y:620};t.searchPoint={x:1500,y:620};t.tick();
 t.detector.lastSeen=500;t.detector.visibleEvidence=true;h.advance(2000);t.input();t.tick();
 assert.ok(t.roi.x>700);assert.equal(h.reads(),1);
 t.detector.visibleEvidence=false;t.tick();h.advance(10);assert.equal(t.roi.x,0);assert.equal(h.reads(),2);
 for(let i=0;i<10;i++){h.advance(100);t.tick();}assert.equal(h.reads(),2);
 h.advance(4000);t.tick();assert.equal(h.reads(),2,'Do not rescan the same completed image indefinitely');
 t.navigation();h.advance(2000);t.frame();h.advance(40);assert.equal(h.reads(),2);assert.equal(t.state,'paused');
});

test('slow synchronous analysis yields future work and coalesces frames without an obsolete backlog',()=>{
 const h=harness();h.cost(826);h.t.frame();h.advance(40);assert.equal(h.reads(),1);
 h.cost(0);for(let i=0;i<100;i++)h.t.frame();h.advance(100);assert.equal(h.reads(),1);
 h.advance(301);assert.equal(h.reads(),2);assert.equal(h.t.sampled,h.t.revision);
 h.t.frame();h.t.click({x:300,y:200});h.advance(100);assert.equal(h.reads(),2,'A field change cancels the old scheduled work');
});

test('fresh reopen evidence gets an acquisition window before any old-field retry',()=>{
 const h=harness(),t=h.t;t.anchor={x:100,y:620};t.searchPoint={x:1500,y:620};
 t.close();h.advance(10000);t.arm({x:100,y:620});t.ime(true);h.advance(300);t.tick();
 assert.ok(t.roi.x>700);h.advance(500);t.frame();h.advance(40);assert.ok(t.roi.x>700);
 h.advance(3000);t.frame();h.advance(40);assert.ok(t.roi.x>700);
 t.input();h.advance(300);t.frame();h.advance(40);assert.ok(t.roi.x>700);
 assert.equal(t.recoveryPoint,null);assert.equal(t.detector.target,null);
});

test('manual navigation retains only an expiring description and resumes with new display evidence at chosen zoom',()=>{
 const h=harness(),t=h.t;t.remoteSize='1920,1080';t.searchPoint={x:1600,y:700};t.detector.model={x:1600,y:700,w:2,h:24,ink:0,kind:'bar'};
 t.detector.state='tracking';t.detector.visibleEvidence=true;t.detector.target=t.detector.model;
 t.navigation();assert.equal(t.detector.target,null);const hint=t.resumeHint;assert.ok(hint);
 h.advance(10000);t.navigation();t.tick();assert.equal(t.resumeHint,hint);assert.equal(t.searchPoint.x,1600);
 t.input();assert.equal(t.detector.target,null);assert.equal(t.detector.resumeModel.h,24);assert.equal(t.caretZoomed,true);
 t.tick();assert.equal(h.reads(),0,'Key delivery goes first');
 h.advance(10);assert.equal(h.reads(),1);assert.equal(t.detector.target,null,'The fresh baseline is not proof of a caret');
 t.frame();h.advance(40);assert.equal(h.reads(),2);assert.ok(t.roi.x>1000);assert.equal(t.roi.h,192,'Resume must not expand across a crowded old field');
});

test('pan or zoom controls suspend geometry before the next tracker tick without losing the resumable description',()=>{
 for(const tickFirst of [false,true]){
  const h=harness(),t=h.t;t.remoteSize='1920,1080';t.detector.state='tracking';t.detector.visibleEvidence=true;t.detector.model={x:900,y:100,w:2,h:22,ink:0,kind:'bar'};
  h.geometry.suspendTyping();if(tickFirst)t.tick();t.input();
  assert.equal(t.detector.resumeModel.h,22);assert.equal(t.detector.target,null);assert.equal(t.caretZoomed,true);
 }
});

test('field changes, resize, close and long pauses invalidate the retained shape',()=>{
 for(const action of ['click','resize','close','timeout']){
  const h=harness(),t=h.t;t.remoteSize='1920,1080';t.detector.model={w:2,h:24,ink:0,kind:'bar'};t.detector.state='tracking';t.detector.visibleEvidence=true;t.navigation();
  if(action==='click')t.click({x:300,y:200});
  if(action==='resize')h.geometry.w=1080;
  if(action==='close'){t.close();t.arm(t.anchor);}
  if(action==='timeout')h.advance(30001);
  t.input();assert.equal(t.detector.resumeModel,null,action);
 }
});

test('lost evidence searches a neighbouring part of the same line without moving the view to that seed',()=>{
 const h=harness(),t=h.t;t.remoteSize='1920,1080';t.anchor={x:100,y:620};t.searchPoint={x:800,y:620};
 t.lastConfirmed={description:{x:799,y:609,w:2,h:22,ink:0,kind:'bar'},size:t.remoteSize,at:500};
 let centers=0;h.geometry.centerTyping=()=>centers++;t.tick();assert.equal(t.roi.h,192);
 for(let i=0;i<2;i++){for(let j=0;j<19;j++){h.advance(100);t.input();}t.frame();h.advance(40);}
 assert.equal(t.roi.x,1152,'The right-hand end must not remain permanently unsearched');
 assert.equal(centers,0);assert.equal(t.detector.target,null);
 t.navigation();h.advance(10000);t.input();assert.ok(t.detector.resumeModel,'Search loss must not erase the untrusted same-field description');
 t.click({x:200,y:200});assert.equal(t.lastConfirmed,null);
});

test('a neighbouring-region recovery cannot adopt a different animated shape',()=>{
 const h=harness(),t=h.t;t.remoteSize='1920,1080';t.searchPoint={x:800,y:620};t.recoveryPoint={x:1500,y:620};
 t.lastConfirmed={description:{x:799,y:609,w:2,h:22,ink:0,kind:'bar'},size:t.remoteSize,at:500};
 t.detector.sample=()=>{t.detector.state='tracking';t.detector.model={x:1500,y:620,w:12,h:12,ink:0,kind:'block'};t.detector.visibleEvidence=true;return t.detector.model;};
 let centers=0;h.geometry.centerTyping=()=>centers++;t.tick();assert.equal(centers,0);assert.equal(t.state,'searching');assert.equal(t.searchPoint.x,800);
});
