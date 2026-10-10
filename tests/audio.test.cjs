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
