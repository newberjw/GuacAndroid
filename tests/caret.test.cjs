const test=require('node:test'),assert=require('node:assert/strict');
const Caret=require('../app/src/main/assets/session/caret.js'),View=require('../app/src/main/assets/session/viewport.js');
function frame(rects=[]){const w=400,h=160,data=new Uint8ClampedArray(w*h*4);data.fill(255);for(const r of rects)for(let y=r.y;y<r.y+r.h;y++)for(let x=r.x;x<r.x+r.w;x++){const i=(y*w+x)*4;data[i]=data[i+1]=data[i+2]=0;}return{width:w,height:h,data};}
function acquire(d,r){for(let i=0;i<7;i++)d.sample(frame(i%2?[r]:[]),{x:0,y:0},i*400);assert.equal(d.state,'tracking');}
test('pixel-only acquisition and moving bar centering without character-count or mouse input',()=>{
 const d=new Caret(),r={x:80,y:30,w:2,h:18};acquire(d,r);const v=new View();v.resize(1920,1080,400,330,3);v.beginTyping();
 for(const [i,p] of [{x:125,y:30},{x:200,y:30},{x:12,y:55},{x:100,y:55}].entries()){
  const expected={...r,...p};const found=d.sample(frame([expected]),{x:0,y:0},2500+i*180);assert.ok(found);assert.equal(found.x,expected.x);assert.equal(found.y,expected.y);
  v.centerTyping({x:found.x+found.w/2,y:found.y+found.h/2},found.h,true);
  assert.ok(Math.abs(v.x+(expected.x+expected.w/2)*v.scale-200)<.01);assert.ok(Math.abs(v.y+(expected.y+expected.h/2)*v.scale-165)<.01);
 }
});
test('block and underline blink acquisition; broad scrolling loses target',()=>{for(const r of [{x:80,y:30,w:10,h:18},{x:80,y:30,w:10,h:2}]){const d=new Caret();acquire(d,r);assert.ok(d.target);d.sample(frame([{x:0,y:0,w:400,h:100}]),{x:0,y:0},2600);assert.equal(d.target,null);assert.equal(d.state,'lost');}});
test('multiple blinking objects are ambiguous; no-caret and expired target never claim tracking',()=>{
 const d=new Caret();for(let i=0;i<8;i++)d.sample(frame(i%2?[{x:40,y:20,w:2,h:18},{x:160,y:20,w:2,h:18}]:[]),{x:0,y:0},i*400);assert.equal(d.state,'ambiguous');assert.equal(d.target,null);
 d.reset();for(let i=0;i<20;i++)d.sample(frame(),{x:0,y:0},i*200);assert.notEqual(d.state,'tracking');
});
test('a caret-shaped animation is indistinguishable: documented reason to keep detector opt-in',()=>{
 const animation=new Caret();acquire(animation,{x:80,y:30,w:2,h:18});assert.equal(animation.state,'tracking');
});
test('a new glyph touching the moving caret must not fragment its full-height stroke',()=>{
 const d=new Caret();acquire(d,{x:80,y:30,w:2,h:18});
 // Fourteen-pixel glyph ink touches the eighteen-pixel caret. The temporal
 // component is wider than a caret and its left neighbor is not clean background.
 const found=d.sample(frame([{x:119,y:32,w:6,h:14},{x:125,y:30,w:2,h:18}]),{x:0,y:0},2500);
 assert.equal(d.state,'tracking');assert.equal(found?.x,125);assert.equal(found?.h,18);
});
test('bounded compositor includes nested visible layers and transforms, excludes mouse sibling, rejects unsupported groups',()=>{
 const drawn=[],matrices=[],clips=[];
 const ctx={globalAlpha:1,clearRect(){},save(){},restore(){},translate(){},transform(...m){matrices.push(m)},beginPath(){},rect(...r){clips.push(r)},clip(){},drawImage(c){drawn.push(c)},getImageData(){return frame()}};
 const layer=(id)=>({width:100,height:100,alpha:255,matrix:[1,0,0,1,0,0],children:{},getCanvas:()=>id,getElement:()=>({compareDocumentPosition:()=>4})});
 const root=layer('root'),child=layer('child'),cursor=layer('mouse');child.matrix=[0,1,-1,0,50,0];root.children[1]=child;
 const display={getDefaultLayer:()=>root,getCursorLayer:()=>cursor},canvas={getContext:()=>ctx};
 Caret.capture(display,{x:0,y:0,w:100,h:100},canvas);assert.deepEqual(drawn,['root','child']);assert.deepEqual(matrices[1],child.matrix);assert.equal(clips.length,2);
 root.alpha=128;assert.throws(()=>Caret.capture(display,{x:0,y:0,w:100,h:100},canvas),/Translucent group/);
});
