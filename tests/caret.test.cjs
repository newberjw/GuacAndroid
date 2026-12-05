const test=require('node:test'),assert=require('node:assert/strict');
const Caret=require('../app/src/main/assets/session/caret.js'),View=require('../app/src/main/assets/session/viewport.js');
function frame(rects=[]){const w=400,h=160,data=new Uint8ClampedArray(w*h*4);data.fill(255);for(const r of rects)for(let y=r.y;y<r.y+r.h;y++)for(let x=r.x;x<r.x+r.w;x++){const i=(y*w+x)*4;data[i]=data[i+1]=data[i+2]=r.ink??0;}return{width:w,height:h,data};}
function acquire(d,r){for(let i=0;i<7;i++)d.sample(frame(i%2?[r]:[]),{x:0,y:0},i*400);assert.equal(d.state,'tracking');}

test('moving nonblinking insertion bars amid dense gray text ignore a remote-painted stationary I-beam',()=>{
 for(const inverted of [false,true]){
  const d=new Caret();let tracked=0;
  const text=[];for(let y=70;y<145;y+=24)for(let x=10;x<390;x+=9)text.push({x,y,w:3,h:14,ink:140});
  const pointer=[{x:340,y:20,w:2,h:22},{x:336,y:20,w:10,h:2},{x:336,y:40,w:10,h:2}];
  for(let i=0;i<25;i++){
   const r={x:30+i*9,y:30,w:2,h:18,ink:90},image=frame([...text,...pointer,r]);
   if(inverted)for(let j=0;j<image.data.length;j++)if(j%4!==3)image.data[j]=255-image.data[j];
   const found=d.sample(image,{x:0,y:0},i*120);
   if(found){assert.equal(found.x,r.x);tracked++;}
  }
  assert.ok(tracked>=20,`${tracked}/25; inverted=${inverted}`);
 }
});

test('immediate moving bar acquires without stationary blink cycles',()=>{
 const d=new Caret();let tracked=0;
 for(let i=0;i<25;i++){
  const r={x:30+i*10,y:30,w:2,h:18},found=d.sample(frame([r]),{x:0,y:0},i*120);
  if(d.state==='tracking'){assert.equal(found.x,r.x);tracked++;}
 }
 assert.ok(tracked>=20,`Only ${tracked}/25 moving samples tracked`);
});

test('solid wider bars, blocks and underlines acquire from unique pixel motion without blinking',()=>{
 for(const shape of [{w:6,h:24},{w:12,h:20},{w:12,h:2}])for(const inverted of [false,true]){
  const d=new Caret();let tracked=0;
  for(let i=0;i<25;i++){
   const r={x:30+i*10,y:30,...shape},a=frame([r]);
   if(inverted)for(let j=0;j<a.data.length;j++)if(j%4!==3)a.data[j]=255-a.data[j];
   const found=d.sample(a,{x:0,y:0},i*120);
   if(d.state==='tracking'){assert.equal(found.x+found.w/2,r.x+r.w/2);assert.equal(found.y+found.h/2,r.y+r.h/2);tracked++;}
  }
  assert.ok(tracked>=20,`${JSON.stringify(shape)} inverted=${inverted}: ${tracked}/25`);
 }
});

test('solid rectangular candidates retain ambiguity and reject low contrast',()=>{
 for(const shape of [{w:6,h:24},{w:12,h:20},{w:12,h:2}]){
  const d=new Caret();acquire(d,{x:40,y:30,...shape});
  const found=d.sample(frame([{x:100,y:30,...shape},{x:150,y:30,...shape}]),{x:0,y:0},2520);
  assert.notEqual(d.state,'tracking');assert.equal(found,null);
  const low=new Caret();for(let i=0;i<10;i++)low.sample(frame([{x:30+i*10,y:30,...shape,ink:225}]),{x:0,y:0},i*120);
  assert.notEqual(low.state,'tracking');
 }
});

test('owned solid blocks and underlines survive quiet frames but do not chase unrelated rectangles',()=>{
 for(const shape of [{w:12,h:20},{w:12,h:2}]){
  const d=new Caret();for(let i=0;i<4;i++)d.sample(frame([{x:30+i*10,y:30,...shape,ink:110}]),{x:0,y:0},i*120);
  assert.equal(d.state,'tracking');
  for(let i=0;i<8;i++){
   const r=d.sample(frame([{x:60,y:30,...shape,ink:110},{x:200+i*10,y:80,...shape,ink:110}]),{x:0,y:0},1000+i*250);
   assert.equal(d.state,'tracking');assert.equal(r.x,60);
  }
  const gone=d.sample(frame([{x:350,y:80,...shape,ink:110}]),{x:0,y:0},3200);
  if(gone)assert.equal(gone.x,60,'Blink tolerance cannot transfer ownership to another moving shape');
  d.expire(5000);assert.notEqual(d.state,'tracking');
 }
});

test('a solid block beside a partial-height similar-tone glyph fringe remains a complete rectangle',()=>{
 const d=new Caret();let tracked=0;
 for(let i=0;i<25;i++){
  const x=30+i*10,r={x,y:30,w:11,h:23,ink:105};
  const found=d.sample(frame([r,{x:x-1,y:34,w:1,h:15,ink:115}]),{x:0,y:0},i*120);
  if(d.state==='tracking'){assert.equal(found.x+found.w/2,x+5.5);assert.equal(found.h,23);tracked++;}
 }
 assert.ok(tracked>=20,`Only ${tracked}/25 complete blocks tracked next to glyph fringes`);
});

test('a retained description requires fresh motion and never restores a target from coordinates',()=>{
 const d=new Caret();acquire(d,{x:80,y:30,w:2,h:18});
 d.sample(frame([{x:90,y:30,w:2,h:18}]),{x:0,y:0},2500);
 const hint=d.remember();assert.ok(hint);d.resume(hint);assert.equal(d.target,null);
 d.sample(frame([{x:90,y:30,w:2,h:18}]),{x:0,y:0},8000);
 assert.notEqual(d.state,'tracking');
 d.sample(frame([{x:100,y:30,w:2,h:18}]),{x:0,y:0},8120);
 assert.equal(d.state,'tracking');assert.equal(d.target.x,100);
 d.resume(hint);d.sample(frame([{x:180,y:30,w:2,h:18}]),{x:0,y:0},8200);
 d.sample(frame([{x:190,y:30,w:2,h:18}]),{x:0,y:0},8320);
 assert.notEqual(d.state,'tracking','A similarly shaped distant animation needs ordinary acquisition');
 d.resume(hint);
 for(let i=0;i<6;i++)d.sample(frame([{x:90,y:30,w:2,h:18}]),{x:0,y:0},9000+i*120);
 assert.notEqual(d.state,'tracking','A matching static glyph alone is not revalidation');
 d.resume(hint);d.sample(frame([{x:90,y:30,w:2,h:18}]),{x:0,y:0},10000);
 d.sample(frame([{x:100,y:30,w:2,h:18},{x:130,y:30,w:2,h:18}]),{x:0,y:0},10120);
 assert.notEqual(d.state,'tracking','A retained description cannot decide between equal candidates');
});

test('a separate equal-height glyph stem is ambiguous, not automatically the rightmost caret',()=>{
 for(const caretX of [110,140]){
  const d=new Caret();acquire(d,{x:80,y:30,w:2,h:18});
  const found=d.sample(frame([{x:110,y:30,w:2,h:18},{x:140,y:30,w:2,h:18}]),{x:0,y:0},2520);
  // The two possible applications produce identical pixels with opposite answers.
  // The detector cannot be given caretX. Safe ambiguity is the required behavior.
  assert.notEqual(d.state,'tracking');assert.equal(found,null);
 }
});
test('typing can replace the old caret pixels with a shorter newly drawn glyph',()=>{
 const d=new Caret();let tracked=0;
 for(let i=0;i<25;i++){
  const rects=[];for(let j=0;j<i;j++)rects.push({x:30+j*10,y:33,w:2,h:14});
  rects.push({x:30+i*10,y:30,w:2,h:22});
  const found=d.sample(frame(rects),{x:0,y:0},i*120);
  if(d.state==='tracking'){assert.equal(found.x,30+i*10);tracked++;}
 }
 assert.ok(tracked>=20,`Only ${tracked}/25 replacement samples tracked`);
});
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
test('repeated brightness repaints at the same rectangle are not alternating caret blinks',()=>{
 const d=new Caret();for(let i=0;i<6;i++)d.sample(frame([{x:80,y:30,w:2,h:18,ink:i*45}]),{x:0,y:0},i*400);
 assert.notEqual(d.state,'tracking');assert.equal(d.target,null);
});
test('a disappearance expires without repeated sampling of the same display revision',()=>{
 const d=new Caret();acquire(d,{x:80,y:30,w:2,h:18});
 d.sample(frame(),{x:0,y:0},2700);d.expire(4500);
 assert.equal(d.target,null);assert.equal(d.state,'lost');
});
test('a new glyph touching the moving caret must not fragment its full-height stroke',()=>{
 const d=new Caret();acquire(d,{x:80,y:30,w:2,h:18});
 // Fourteen-pixel glyph ink touches the eighteen-pixel caret. The temporal
 // component is wider than a caret and its left neighbor is not clean background.
 const found=d.sample(frame([{x:119,y:32,w:6,h:14},{x:125,y:30,w:2,h:18}]),{x:0,y:0},2500);
 assert.equal(d.state,'tracking');assert.equal(found?.x,125);assert.equal(found?.h,18);
});

test('an unrelated moving stroke cannot steal an established stationary caret',()=>{
 const d=new Caret(),caret={x:30,y:30,w:2,h:18};acquire(d,caret);
 for(let i=0;i<6;i++){
  const target=d.sample(frame([caret,{x:180+i*10,y:90,w:2,h:18}]),{x:0,y:0},2500+i*180);
  if(d.state==='tracking')assert.equal(target.x,caret.x);
 }
});

test('historical blink evidence cannot reacquire a stroke absent from the current frame',()=>{
 const d=new Caret(),r={x:80,y:30,w:2,h:18};acquire(d,r);
 // The latest acquired sample is the OFF half of the blink. Simulate expiration
 // of ownership while its hypothesis is still within the old 900 ms window.
 d.target=d.model=null;d.state='lost';
 const found=d.sample(frame([{...r,x:130}]),{x:0,y:0},2500);
 assert.equal(found,null);assert.notEqual(d.state,'tracking');
});

test('region shrink and translation preserve overlapping temporal evidence without inventing motion',()=>{
 const d=new Caret(),r={x:180,y:60,w:2,h:18};acquire(d,r);
 const crop=(image,x,y,w,h)=>{const data=new Uint8ClampedArray(w*h*4);for(let j=0;j<h;j++)data.set(image.data.subarray(((j+y)*image.width+x)*4,((j+y)*image.width+x+w)*4),j*w*4);return {width:w,height:h,data};};
 for(let i=0;i<8;i++){
  const p={...r,x:180+i*10},origin={x:100+i*3,y:30};
  const target=d.sample(crop(frame([p]),origin.x,origin.y,240,96),origin,2520+i*120);
  assert.equal(d.state,'tracking');assert.equal(target.x,p.x);
 }
});

test('scroll acquisition requires unique background translation around one stationary stroke',()=>{
 const make=(offset,duplicate=false,staticText=false,visible=true)=>{
  const rects=visible?[{x:270,y:30,w:2,h:22}]:[];if(duplicate)rects.push({x:240,y:30,w:2,h:22});
  // Irregular synthetic glyph strokes translated as pixels, independent of the
  // detector. No coordinate or shift is passed to production detection.
  for(let i=0;i<40;i++){const x=35+i*11+(i*i%7)-offset;if(x>20&&x<350)rects.push({x,y:34+(i%3),w:2+i%4,h:12-i%5});}
  if(staticText)for(let i=0;i<30;i++)rects.push({x:20+i*11,y:90,w:2,h:18});
  return frame(rects);
 };
 const d=new Caret();let found=0;
 for(let i=0;i<8;i++){const target=d.sample(make(i*7),{x:0,y:0},i*120);if(d.state==='tracking'){assert.equal(target.x,270);found++;}}
 assert.ok(found>=4,`Only ${found} scrolling samples acquired`);
 const ambiguous=new Caret();for(let i=0;i<8;i++)ambiguous.sample(make(i*7,true),{x:0,y:0},i*120);
 assert.notEqual(ambiguous.state,'tracking');
 const quiet=new Caret();let verified=0;
 for(let i=0;i<12;i++){const target=quiet.sample(make(Math.floor(i/2)*7,false,true),{x:0,y:0},i*120);if(quiet.state==='tracking'){assert.equal(target.x,270);verified++;}}
 assert.ok(verified>=4,'Static text and intervening quiet frames consumed acquisition evidence');
 const flicker=new Caret();let acquired=false;
 for(const [i,[offset,visible]] of [[0,true],[7,true],[7,false],[7,true],[14,true]].entries()){
  flicker.sample(make(offset,false,false,visible),{x:0,y:0},i*120);acquired||=flicker.state==='tracking';
 }
 assert.ok(acquired,'A brief blink discarded the first independent translation');
 const single=new Caret();for(const [i,[offset,visible]] of [[0,true],[7,true],[7,false],[7,true],[7,true]].entries())single.sample(make(offset,false,false,visible),{x:0,y:0},i*120);
 assert.notEqual(single.state,'tracking','Reappearance alone is not another translation');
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
test('a plain root copies only the ROI to a private readback surface without reading the renderer',()=>{
 const data=frame(),calls=[],source={getContext(){throw Error('Renderer context must remain untouched');}},root={width:400,height:160,x:0,y:0,alpha:255,children:{},matrix:[1,0,0,1,0,0],getCanvas:()=>source};
 const ctx={save(){},restore(){calls.push('restore');},drawImage(...args){calls.push(args);},getImageData(...args){calls.push(args);return data;}};
 const canvas={getContext(type,options){assert.equal(type,'2d');assert.equal(options.willReadFrequently,true);return ctx;}};
 const result=Caret.capture({getDefaultLayer:()=>root},{x:20,y:30,w:80,h:40},canvas);
 assert.equal(result,data);assert.deepEqual(calls,[[source,20,30,80,40,0,0,80,40],'restore',[0,0,80,40]]);
 assert.equal(canvas.width,80);assert.equal(canvas.height,40);
});
