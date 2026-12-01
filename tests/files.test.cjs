const test=require('node:test'),assert=require('node:assert/strict');
const Files=require('../app/src/main/assets/session/files.js');
function setup(){const messages=[],client={},G={Object:{STREAM_INDEX_MIMETYPE:'index'},StringReader:function(s){s.text=t=>this.ontext(t);s.end=()=>this.onend();}},files=new Files(G,client,(t,v)=>messages.push({type:t,...v}));return {files,client,messages};}
const input=()=>({acks:[],sendAck(m,c){this.acks.push(c);}});
test('download waits for user consent and native write before acknowledging each bounded blob',()=>{
 const {files,client,messages}=setup(),stream=input();client.onfile(stream,'octet','../../example.bin');const id=files.active.id;
 assert.equal(stream.acks.length,0);files.accept(id);assert.deepEqual(stream.acks,[0]);stream.onblob('YWJj');assert.equal(stream.acks.length,1);
 assert.equal(messages.at(-1).type,'fileChunk');stream.onend();assert.ok(files.active);files.written(id);assert.equal(files.active,null);assert.equal(messages.at(-1).type,'fileEnd');
});
test('unsolicited/excess chunks and cancellation fail closed without retaining contents',()=>{
 for(const kind of ['unaccepted','oversized','overlap','cancel']){
  const {files,client,messages}=setup(),stream=input();client.onfile(stream,'octet','x');const id=files.active.id;
  if(kind!=='unaccepted')files.accept(id);
  if(kind==='cancel')files.cancel();else {stream.onblob(kind==='oversized'?'A'.repeat(87385):'YWJj');if(kind==='overlap')stream.onblob('ZA==');}
  assert.equal(files.active,null);assert.equal(messages.at(-1).ok,false);assert.notEqual(stream.acks.at(-1),0);
 }
});
test('filesystem listing is bounded and only advertised paths may be downloaded',()=>{
 const {files,client,messages}=setup();let callback,requests=0;
 const object={requestInputStream(p,cb){requests++;callback=cb;}};client.onfilesystem(object,'Drive');const id=[...files.objects.keys()][0];
 files.browse(id);const listing=input();callback(listing,'index');listing.text(JSON.stringify({'/small.txt':'text/plain','/sub':'index'}));listing.end();
 assert.equal(files.entries.size,2);files.download(id,'/unadvertised');assert.equal(requests,1);
 files.download(id,'/small.txt');const stream=input();callback(stream,'text/plain');assert.equal(messages.at(-1).type,'fileOffer');files.cancel();
 files.browse(id);const big=input();callback(big,'index');big.text('x'.repeat(65537));assert.equal(files.active,null);assert.equal(messages.at(-1).ok,false);
});
test('upload reads one chunk per ACK, sends end only after final ACK and rejects overwrite',()=>{
 const {files,client,messages}=setup();let callback;const blobs=[],stream={sendBlob:b=>blobs.push(b),sendEnd:()=>blobs.push('end')};
 const object={requestInputStream(p,cb){callback=cb;},createOutputStream:()=>stream};client.onfilesystem(object,'Drive');const id=[...files.objects.keys()][0];
 files.browse(id);const listing=input();callback(listing,'index');listing.text('{"/existing":"text/plain"}');listing.end();
 assert.equal(files.upload(id,'/','existing'),false);assert.equal(files.upload(id,'/','../bad'),false);
 assert.equal(files.upload(id,'/','unique.bin'),true);const transfer=files.active.id;assert.equal(messages.at(-1).type,'fileUploadStarted');
 stream.onack({isError:()=>false});assert.equal(messages.at(-1).type,'fileRead');files.chunk(transfer,'YWJj',false);assert.deepEqual(blobs,['YWJj']);
 files.chunk(transfer,'',true);assert.equal(files.active.id,transfer);stream.onack({isError:()=>false});files.chunk(transfer,'',true);
 assert.deepEqual(blobs,['YWJj','end']);assert.equal(messages.at(-1).ok,true);
});
