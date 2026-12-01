const test=require('node:test'),assert=require('node:assert/strict');
const View=require('../app/src/main/assets/session/viewport.js');
const Keys=require('../app/src/main/assets/session/keys.js');
const close=(a,b)=>assert.ok(Math.abs(a-b)<.0001,`${a} != ${b}`);
test('real geometry changes clear safety overscroll but unchanged layouts preserve pan',()=>{
    const v=new View(),vw=1440/3.5,vh=3200/3.5;
    v.resize(1920,1080,vw,vh,3.5);v.safe(30,60,30,32);v.view('fill');
    v.pan(-1e4,-1e4);close(v.y,-32);
    const before=[v.x,v.y,v.scale];
    v.resize(1920,1080,vw,vh,3.5);assert.deepEqual([v.x,v.y,v.scale],before,'overlay/layout notification must not move the view');
    v.resize(1440,3200,vw,vh,3.5);close(v.y,0);close(v.x,0);
    close(v.y+v.h*v.scale,vh);
    v.pan(1e4,1e4);close(v.y,60);
    v.resize(1440,3200,vw,3008/3.5,3.5);close(v.y,0);
    v.resize(1440,3008,vw,3008/3.5,3.5);close(v.y,0);
    v.resize(1440,3008,vh,vw,3.5);close(v.y,0);
});
test('immersive canvas remains full size while deliberate pan clears cutouts and gesture edges',()=>{
    for(const [w,h,vw,vh,dpr] of [[1080,2400,360,800,3],[1920,1080,411,914,2.625],[2400,1080,914,411,2.625]]) {
        const v=new View();v.resize(w,h,vw,vh,dpr);v.safe(24,64,24,32);
        for(const mode of ['fit','fill','actual']) {
            v.view(mode);const before=[v.scale,v.vw,v.vh];
            v.safe(24,64,24,32);assert.deepEqual([v.scale,v.vw,v.vh],before);
            for(const [rx,ry] of [[0,0],[w-1,0],[0,h-1],[w-1,h-1]]) {
                v.pan(rx===0?1e6:-1e6,ry===0?1e6:-1e6);
                const x=v.x+rx*v.scale,y=v.y+ry*v.scale;
                assert.ok(x>=24-1&&x<=vw-24+1&&y>=64-1&&y<=vh-32+1,'edge reachable clear of system areas');
                const remote=v.remote(x,y);close(remote.x,rx);close(remote.y,ry);
            }
            v.view('fit');close(v.x,(vw-w*v.scale)/2);close(v.y,(vh-h*v.scale)/2);
        }
    }
});
for(const [vw,vh,dpr] of [[411,838,2.625],[838,359,2.625],[360,440,3]])for(const [w,h] of [[1920,1080],[1280,720],[Math.round(vw*dpr),Math.round(vh*dpr)]]) {
    test(`geometry ${w}x${h} in ${vw}x${vh} at ${dpr} density`,()=>{
        const v=new View();v.resize(w,h,vw,vh,dpr);
        close(v.x,(vw-w*v.scale)/2);close(v.y,(vh-h*v.scale)/2);
        assert.ok(w*v.scale<=vw+.001&&h*v.scale<=vh+.001);
        for(const mode of ['fit','fill','actual']) {
            v.view(mode);
            if(mode==='fill')close(h*v.scale,vh);
            if(mode==='actual')close(v.scale*dpr,1);
            for(const [rx,ry] of [[0,0],[w-1,0],[0,h-1],[w-1,h-1]]) {
                v.pan(1e6,1e6);if(rx>w/2)v.pan(-1e6,0);if(ry>h/2)v.pan(0,-1e6);
                const x=v.x+rx*v.scale,y=v.y+ry*v.scale;
                assert.ok(x>=-.01&&x<=vw+.01&&y>=-.01&&y<=vh+.01,'corner reachable');
                const p=v.remote(x,y);close(p.x,rx);close(p.y,ry);
            }
        }
        v.view('fill');v.zoom(2);v.x=(vw-w*v.scale)/2;v.y=(vh-h*v.scale)/2;const anchor=v.remote(vw*.4,vh*.4,false);
        v.zoom(1.4,vw*.4,vh*.4);const after=v.remote(vw*.4,vh*.4,false);
        close(anchor.x,after.x);close(anchor.y,after.y);
        const zoom=v.scale*dpr,center=v.remote(vw/2,vh/2,false);
        v.resize(w,h,vh,vw,dpr);close(v.scale*dpr,zoom);
        const rotated=v.remote(vh/2,vw/2,false);close(rotated.x,center.x);close(rotated.y,center.y);
    });
}
test('remote resolution changes retain normalized view focus and custom zoom',()=>{
    const v=new View();v.resize(1920,1080,400,800,3);v.view('fill');v.zoom(2);v.pan(-100,-40);
    const p=v.remote(200,400,false),scale=v.scale;v.resize(1280,720,400,800,3);
    close(v.scale,scale);const q=v.remote(200,400,false);close(p.x/1920,q.x/1280);close(p.y/1080,q.y/720);
});
test('one-shot combinations release after one key, sticky combinations remain, and physical keys coordinate',()=>{
    const events=[],held=[];const k=new Keys((d,key)=>events.push([d,key]),keys=>held.push(keys));
    k.policy('oneshot');k.toggle(0xFFE3);k.tap(99);assert.deepEqual(events,[[1,0xFFE3],[1,99],[0,99],[0,0xFFE3]]);
    events.length=0;k.toggle(0xFFE9);k.tap(0xFF09);assert.deepEqual(events,[[1,0xFFE9],[1,0xFF09],[0,0xFF09],[0,0xFFE9]]);
    k.policy('sticky');events.length=0;k.toggle(0xFFE3);k.tap(99);k.tap(118);assert.deepEqual(held.at(-1),[0xFFE3]);k.toggle(0xFFE3);assert.deepEqual(events.at(-1),[0,0xFFE3]);
    k.policy('oneshot');events.length=0;k.toggle(0xFFE3);k.toggle(0xFFE9);k.tap(0xFFFF);
    assert.deepEqual(events,[[1,0xFFE3],[1,0xFFE9],[1,0xFFFF],[0,0xFFFF],[0,0xFFE3],[0,0xFFE9]]);
    events.length=0;k.down(0xFFE3);k.down(0xFFE3);k.toggle(0xFFE3);k.up(0xFFE3);k.release();k.up(0xFFE3);
    assert.deepEqual(events,[[1,0xFFE3],[0,0xFFE3]]);
});

test('relative pointer speed changes deltas once at every viewing scale and clamps edges',()=>{
    const v=new View();
    for(const scale of [.2,1,3]) {v.resize(1920,1080,400,800,3);v.scale=scale;
        for(const speed of [.5,1,2,4]) {const p=v.relative({x:400,y:300},420*scale,290*scale,speed);close(p.x,400+20*speed);close(p.y,300-10*speed);}
        const p=v.relative({x:1900,y:5},2000*scale,-20*scale,4);assert.equal(p.x,1919);assert.equal(p.y,0);
    }
});

test('typing magnifies and centers every desktop edge, restores modes, and respects manual interruption',()=>{
 for(const mode of ['fit','fill','actual','custom'])for(const point of [{x:1,y:1},{x:1919,y:1079},{x:1,y:1079},{x:1919,y:1}]){
  const v=new View();v.resize(1920,1080,411,840,3);if(mode==='custom')v.zoom(15);else v.view(mode);
  const before=v.scale;v.beginTyping();v.resize(1920,1080,411,350,3);v.centerTyping(point,18,true);
  assert.ok(v.scale>=before);assert.ok(v.scale*18>=24);close(v.x+point.x*v.scale,411/2);close(v.y+point.y*v.scale,350/2);
  v.resize(1920,1080,840,320,3);v.centerTyping(point);close(v.x+point.x*v.scale,420);close(v.y+point.y*v.scale,160);
  v.resize(1920,1080,411,840,3);v.endTyping();assert.equal(v.mode,mode);close(v.scale,before);
  v.beginTyping();v.centerTyping(point,18,true);v.pan(-25,-30);const adjusted=[v.x,v.y,v.scale];v.centerTyping({x:900,y:400});assert.deepEqual([v.x,v.y,v.scale],adjusted);v.endTyping();close(v.scale,adjusted[2]);assert.equal(v.typingPoint,null);
 }
});
test('modifier taps are ordinary pairs; latch, unlatch and physical overlap never duplicate releases',()=>{
 const events=[],k=new Keys((d,v)=>events.push([d,v]),()=>{});
 k.modifierTap(0xFFE3);assert.deepEqual(events,[[1,0xFFE3],[0,0xFFE3]]);
 events.length=0;k.toggle(0xFFE3);k.down(0xFFE3);k.tap(0xFFE3);k.modifierTap(0xFFE3);
 assert.deepEqual(events,[[1,0xFFE3]]);k.up(0xFFE3);assert.deepEqual(events.at(-1),[0,0xFFE3]);
 k.toggle(0xFFE3);assert.equal(k.shortcut([0xFFE1,0xFF63]),false);k.release();
 assert.equal(k.shortcut([0xFFE3,0xFFE1,0x76]),true);assert.deepEqual(events.slice(-6),[[1,0xFFE3],[1,0xFFE1],[1,0x76],[0,0x76],[0,0xFFE1],[0,0xFFE3]]);
 k.release();assert.equal(k.physical.size,0);
});
