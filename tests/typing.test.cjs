const test=require('node:test'),assert=require('node:assert/strict'),vm=require('node:vm'),fs=require('node:fs');
function harness(){
 let now=500,reads=0,expired=0;const tasks=new Map();let next=0;
 class Caret{constructor(){this.reset();}reset(){this.state='searching';this.target=null;}sample(){reads++;return null;}expire(){expired++;}}
 Caret.capture=()=>({});
 const context={GuacCaret:Caret,document:{createElement:()=>({})},performance:{now:()=>now},setInterval:()=>0,clearInterval(){},setTimeout(fn,ms){const id=++next;tasks.set(id,{fn,at:now+ms});return id;},clearTimeout(id){tasks.delete(id);}};
 vm.createContext(context);vm.runInContext(fs.readFileSync(require.resolve('../app/src/main/assets/session/typing.js'),'utf8'),context);
 const geometry={w:1920,h:1080,typingManual:false,centerTyping(){},beginTyping(){},endTyping(){},suspendTyping(){this.typingManual=true;},typingSession:{}};
 const t=new context.GuacTyping(geometry,{},()=>{},()=>{},()=>true);
 Object.assign(t,{armed:true,visible:true,experimental:true,zoomed:true,anchor:{x:200,y:100},settled:0});
 return {t,geometry,reads:()=>reads,expired:()=>expired,advance(ms){now+=ms;for(const [id,task] of [...tasks])if(task.at<=now){tasks.delete(id);task.fn();}}};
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
