const test=require('node:test'),assert=require('node:assert/strict');
const Audio=require('../app/src/main/assets/session/audio.js');
test('official audio player is retained, mute changes gain without freezing clock, teardown closes once',async()=>{
 let closes=0,resumes=0,decoded=0;const gain={gain:{value:1},connect(){}};
 const context={destination:{},createGain:()=>gain,resume:async()=>{resumes++},close:async()=>{closes++}};
 const G={AudioContextFactory:{getAudioContext:()=>context},AudioPlayer:{getSupportedTypes:()=>['audio/L16'],getInstance:stream=>{stream.onblob=()=>decoded++;return {sync(){}}}}};
 const states=[],audio=new Audio(G,s=>states.push(s));assert.deepEqual(audio.formats(),['audio/L16']);
 assert.equal(G.AudioContextFactory.singleton.destination,gain);
 audio.start();await Promise.resolve();assert.equal(resumes,1);
 const stream={};assert.ok(audio.player(stream,'audio/L16;rate=44100'));stream.onblob('synthetic');assert.equal(decoded,1);assert.equal(states.at(-1),'receiving');
 audio.mute(false);assert.equal(gain.gain.value,0);assert.equal(states.at(-1),'muted');stream.onblob('synthetic');assert.equal(decoded,2);
 audio.mute(true);assert.equal(gain.gain.value,1);audio.close();audio.close();assert.equal(closes,1);assert.equal(gain.gain.value,0);
});
test('unavailable Web Audio advertises no formats and reports accurately',()=>{
 const states=[],audio=new Audio({AudioContextFactory:{getAudioContext:()=>null}},s=>states.push(s));assert.deepEqual(audio.formats(),[]);audio.start();assert.equal(states.at(-1),'unavailable');audio.close();
});

test('audio distinguishes offers, unsupported formats, suspended context, playback failure and actual bytes',async()=>{
 const reports=[];const context={state:'running',destination:{},createGain:()=>({gain:{value:1},connect(){}}),resume:async()=>{},close:async()=>{}};
 const G={AudioContextFactory:{getAudioContext:()=>context},AudioPlayer:{getSupportedTypes:()=>['audio/L16'],getInstance:(s,m)=>{if(m==='unsupported')return null;s.onblob=()=>{};return {};}}};
 const audio=new Audio(G,(s,c)=>reports.push({s,c}));audio.report();assert.equal(reports.at(-1).s,'waiting');
 assert.equal(audio.player({},'unsupported'),null);assert.equal(reports.at(-1).s,'unsupported');
 const stream={sendAck(){}};audio.player(stream,'audio/L16');context.state='suspended';audio.report();assert.equal(reports.at(-1).s,'suspended');
 context.state='running';stream.onblob('YWJj');assert.equal(reports.at(-1).s,'receiving');assert.equal(reports.at(-1).c.bytes,3);assert.equal(reports.at(-1).c.offered,2);
 stream.onend();assert.equal(reports.at(-1).c.ended,1);G.AudioPlayer.getInstance=()=>{throw Error('private diagnostic detail')};audio.player({},'audio/L16');assert.equal(reports.at(-1).s,'failed');assert.ok(!JSON.stringify(reports).includes('private diagnostic detail'));audio.close();assert.equal(G.AudioContextFactory.singleton,null);
});
