// Local, bounded client-test fixture. NOT a Guacamole server or proof of server compatibility.
// Only synthetic credentials are accepted. No HTTP bodies or protocol payloads are logged.
const http=require('node:http'),crypto=require('node:crypto'),fs=require('node:fs'),vm=require('node:vm'),path=require('node:path');
const ctx={Uint8Array,ArrayBuffer,navigator:{},document:{}};ctx.window=ctx;vm.createContext(ctx);
vm.runInContext(fs.readFileSync(path.join(__dirname,'../app/src/main/assets/session/guacamole-1.6.0.js'),'utf8'),ctx);
const G=ctx.Guacamole,sockets=new Set(),geometryMode=process.argv.includes('--geometry');
const tokens=new Set();
const state={fileBytes:0,fileName:"",fileCancelled:false,uploadBytes:0,uploadHash:"",authMode:"normal",earlyInputClosures:0,syncSent:0,syncAcks:0,argumentsReceived:0,loginAttempts:0,opens:0,active:0,maxActive:0,logins:0,logouts:0,expired:false,forbidden:false,lastConnection:null,audioFormats:[],audioAcks:0,toneRequests:0,resizes:[],mouse:[],keys:[]};
const remember=(list,value)=>{list.push(value);if(list.length>300)list.shift();};
function instruction(...parts){return G.Parser.toInstruction(parts.map(String));}
function frame(text){const data=Buffer.from(text),head=data.length<126?Buffer.from([0x81,data.length]):Buffer.from([0x81,126,data.length>>8,data.length&255]);return Buffer.concat([head,data]);}
let discoveryCloseOnce=false,discoveryHeads=0;
const handler=(req,res)=>{
  const url=new URL(req.url,'http://fixture');res.setHeader('Content-Type','application/json');
  if(url.pathname.startsWith('/fixture/auth-mode/')&&req.method==='POST'){state.authMode=url.pathname.split('/').pop();res.end('{}');return;}
  if(url.pathname==='/fixture/require'&&req.method==='POST'){for(const s of sockets)s.requireCredentials?.();res.end('{}');return;}
  if(url.pathname==='/fixture/discovery-close'&&req.method==='POST'){discoveryCloseOnce=true;res.end('{}');return;}
  if(url.pathname==='/fixture/discovery-count'){res.end(JSON.stringify({heads:discoveryHeads}));return;}
  if(req.method==='HEAD'&&url.pathname==='/'){discoveryHeads++;if(discoveryCloseOnce){discoveryCloseOnce=false;req.socket.destroy();return;}res.end();return;}
  if(url.pathname==='/fixture/drop'&&req.method==='POST'){for(const s of sockets)s.destroy();res.end('{}');return;}
  if(url.pathname==='/fixture/filesystem'&&req.method==='POST'){for(const s of sockets)s.filesystem?.();res.end('{}');return;}
  if(url.pathname==='/fixture/file'&&req.method==='POST'){for(const s of sockets)s.file?.();res.end('{}');return;}
  if(url.pathname==='/fixture/tone'&&req.method==='POST'){state.toneRequests++;for(const s of sockets)s.tone?.();res.end('{}');return;}
  if(url.pathname==='/fixture/reset'&&req.method==='POST'){state.resizes=[];state.mouse=[];state.keys=[];res.end('{}');return;}
  if(url.pathname==='/fixture/state'){res.end(JSON.stringify(state));return;}
  if(url.pathname==='/fixture/expire'&&req.method==='POST'){state.expired=true;tokens.clear();res.end('{}');return;}
  if(url.pathname==='/fixture/forbid'&&req.method==='POST'){state.forbidden=!state.forbidden;res.end('{}');return;}
  if(req.method==='HEAD'&&url.pathname==='/api/session'){res.writeHead(tokens.has(url.searchParams.get('token'))?200:403);res.end();return;}
  if(req.method==='DELETE'){state.logouts++;tokens.delete(decodeURIComponent(url.pathname.split('/').pop()));res.writeHead(204);res.end();return;}
  if(url.pathname.endsWith('/api/tokens')){
    state.loginAttempts++;
    if(state.authMode==='unavailable'){req.socket.destroy();return;}
    if(state.authMode==='invalid'){res.writeHead(403);res.end(JSON.stringify({type:'INVALID_CREDENTIALS'}));return;}
    if(state.authMode==='mfa'){res.writeHead(403);res.end(JSON.stringify({type:'INSUFFICIENT_CREDENTIALS',expected:[{name:'otp',type:'TEXT'}]}));return;}
    let body='';req.on('data' ,data=>{body+=data;if(body.length>8192)req.destroy();});
    req.on('end',()=>{const form=new URLSearchParams(body);
      if(form.get('username')!=='fixture-user'||form.get('password')!=='fixture-password'){res.writeHead(403);res.end(JSON.stringify({type:'INVALID_CREDENTIALS'}));return;}
      const accept=()=>{state.logins++;state.expired=false;const token='fixture-token-'+state.logins;tokens.add(token);
        res.end(JSON.stringify({authToken:token,username:'fixture-user',availableDataSources:geometryMode?['fixture','second','empty']:['fixture']}));};
      if(state.authMode==='delayed')setTimeout(accept,900);else accept();
    });
  }
  else if(url.pathname.endsWith('/tree')) {
    const source=url.pathname.split('/data/')[1]?.split('/')[0];
    if(!tokens.has(url.searchParams.get('token')) || (state.forbidden&&source==='fixture')){res.writeHead(403);res.end(JSON.stringify({type:'PERMISSION_DENIED'}));return;}
    const connection=(id,name)=>({identifier:id,name,protocol:'rdp'});
    res.end(JSON.stringify({identifier:'ROOT',name:'ROOT',childConnectionGroups:geometryMode&&source==='fixture'?[{identifier:'work',name:'Work',childConnectionGroups:[],childConnections:[connection('2','Nested desktop')]}]:[],
      childConnections:source==='empty'?[]:[connection('1',geometryMode?(source==='second'?'Second desktop':'Geometry desktop'):'Credential fixture')]}));
  }
  else{res.writeHead(404);res.end('{}');}
};
const server=process.env.FIXTURE_TLS_KEY&&process.env.FIXTURE_TLS_CERT
  ? require('node:https').createServer({key:fs.readFileSync(process.env.FIXTURE_TLS_KEY),cert:fs.readFileSync(process.env.FIXTURE_TLS_CERT)},handler)
  : http.createServer(handler);
server.on('upgrade',(req,socket)=>{
  const fileDelay=Math.max(0,Math.min(200,Number(process.env.FIXTURE_FILE_ACK_DELAY_MS)||0));
  const fileReply=fn=>{if(fileDelay)setTimeout(()=>{if(!socket.destroyed)fn();},fileDelay);else fn();};
  if(req.headers['sec-websocket-protocol']!=='guacamole'){socket.destroy();return;}
  if(!tokens.has(new URL(req.url,'http://fixture').searchParams.get('token'))){socket.end('HTTP/1.1 403 Forbidden\r\nContent-Type: application/json\r\nContent-Length: 0\r\n\r\n');return;}
  sockets.add(socket);state.opens++;state.active=sockets.size;state.maxActive=Math.max(state.maxActive,state.active);const accept=crypto.createHash('sha1').update(req.headers['sec-websocket-key']+'258EAFA5-E914-47DA-95CA-C5AB0DC85B11').digest('base64');
  socket.write('HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Protocol: guacamole\r\nSec-WebSocket-Accept: '+accept+'\r\n\r\n');
  const url=new URL(req.url,'http://fixture');state.audioFormats=url.searchParams.getAll('GUAC_AUDIO');state.lastConnection={source:url.searchParams.get('GUAC_DATA_SOURCE'),id:url.searchParams.get('GUAC_ID')};let width=Number(url.searchParams.get('GUAC_WIDTH')),height=Number(url.searchParams.get('GUAC_HEIGHT'));
  const vnc=url.searchParams.get('GUAC_ID')?.startsWith('vnc-'),interactive=['vnc-interactive','vnc-before-sync','vnc-repeat'].includes(url.searchParams.get('GUAC_ID'));
  let repeatedChallenge=false;
  if(vnc){width=1920;height=1200;} // Fixed laptop-like geometry; VNC peer does not support resize.
  const parser=new G.Parser(),streams=new Map(),credentials={};let authenticated=false,buffer=Buffer.alloc(0);
  const send=(...parts)=>{if(parts[0]==="sync")state.syncSent++;return socket.write(frame(instruction(...parts)));};
  socket.requireCredentials=()=>{authenticated=false;credentials.username=credentials.password='';send('required','username','password');};
  socket.tone=()=>{if(!state.audioFormats.includes('audio/L16'))return;
    send('audio',31,'audio/L16;rate=44100,channels=1');
    const pcm=Buffer.alloc(4410*2);for(let i=0;i<4410;i++)pcm.writeInt16LE(Math.round(1200*Math.sin(i*2*Math.PI*440/44100)),i*2);
    for(let i=0;i<4;i++)send('blob',31,pcm.toString('base64'));send('end',31);send('sync',Date.now());
  };
  let fileOffset=0,fileActive=false,listing=false,uploadStream=null,uploadDigest=null;
  socket.filesystem=()=>send('filesystem',1,'Synthetic drive');
  socket.file=()=>{fileOffset=0;fileActive=true;state.fileBytes=0;state.fileCancelled=false;state.fileName='guacandroid-fixture-'+Date.now()+'.bin';send('file',40,'application/octet-stream','../../'+state.fileName);};
  const rect=(x,y,w,h,r,g,b)=>{send('rect',0,x,y,w,h);send('cfill',14,0,r,g,b,255);};
  const draw=()=>{send('size',0,width,height);rect(0,0,width,height,28,64,90);
    if(vnc){send('img',17,14,0,'image/png',0,0);send('blob',17,'iVBORw0KGgoAAAANSUhEUgAAABAAAAAQCAIAAACQkWg2AAAAI0lEQVR4nGNMubSFgRTARJJqhlENxAEmItXBwagGYgDJoQQADOYCCtYVPUIAAAAASUVORK5CYII=');send('end',17);}
    if(geometryMode){
      for(let x=0;x<width;x+=160)rect(x,0,1,height,75,102,120);
      for(let y=0;y<height;y+=120)rect(0,y,width,1,75,102,120);
      rect(0,0,64,64,230,80,80);rect(width-64,0,64,64,90,210,140);
      rect(0,height-48,width,48,36,42,51);rect(0,height-48,64,48,70,130,240);rect(width-64,height-48,64,48,240,205,60);
      rect(width/2-1,0,2,height,190,215,225);rect(0,height/2-1,width,2,190,215,225);
    }
    send('sync',Date.now());
  };
  parser.oninstruction=(op,args)=>{
    if(op===''){socket.write(frame(instruction('',...args)));return;}
    if(interactive&&!authenticated&&['mouse','key','size'].includes(op)){state.earlyInputClosures++;socket.end(Buffer.from([0x88,2,3,232]));return;}
    if(op==='argv'&&['username','password','domain'].includes(args[2])){streams.set(args[0],{name:args[2],value:''});send('ack',args[0],'OK',0);}
    if(op==='blob'&&streams.has(args[0])){const s=streams.get(args[0]);s.value+=Buffer.from(args[1],'base64').toString('utf8');send('ack',args[0],'OK',0);}
    if(op==='end'&&streams.has(args[0])){const s=streams.get(args[0]);state.argumentsReceived++;credentials[s.name]=s.value;streams.delete(args[0]);
      if((interactive&&credentials.password==='dummy-vnc-password')||(!interactive&&credentials.username==='fixture-user'&&credentials.password==='fixture-password')){
        credentials.username=credentials.password='';authenticated=true;console.log('PASS: synthetic required/argv credential exchange');
        if(url.searchParams.get('GUAC_ID')==='vnc-repeat'&&!repeatedChallenge){repeatedChallenge=true;authenticated=false;send('required','password');return;}
        setTimeout(()=>{if(!socket.destroyed)draw();},300);
      } else if(interactive&&s.name==='password'){credentials.password='';send('error','Synthetic VNC authentication rejected',769);send('disconnect');}
    }
    if(op==='get'&&args[0]==='1'&&args[1]==='/'){listing=true;send('body',1,41,'application/vnd.glyptodon.guacamole.stream-index+json','/');}
    if(op==='ack'&&args[0]==='41'&&Number(args[2])===0&&listing){listing=false;send('blob',41,Buffer.from('{}').toString('base64'));send('end',41);}
    if(op==='put'&&args[0]==='1'){uploadStream=args[1];uploadDigest=crypto.createHash('sha256');state.uploadBytes=0;state.uploadHash='';send('ack',uploadStream,'OK',0);}
    if(op==='blob'&&args[0]===uploadStream){const bytes=Buffer.from(args[1],'base64');state.uploadBytes+=bytes.length;if(state.uploadBytes>2*1024*1024){send('ack',uploadStream,'Limit',0x31D);uploadStream=null;}else{uploadDigest.update(bytes);const id=uploadStream;fileReply(()=>{if(uploadStream===id)send('ack',id,'OK',0);});}}
    if(op==='end'&&args[0]===uploadStream){state.uploadHash=uploadDigest.digest('hex');uploadStream=null;uploadDigest=null;}
    if(op==='ack'&&args[0]==='40'&&fileActive){
      if(Number(args[2])!==0){state.fileCancelled=true;fileActive=false;}
      else if(fileOffset<2*1024*1024){fileReply(()=>{if(!fileActive)return;const chunk=Buffer.alloc(4096);for(let i=0;i<chunk.length;i++)chunk[i]=(fileOffset+i)%251;send('blob',40,chunk.toString('base64'));fileOffset+=chunk.length;state.fileBytes=fileOffset;});}
      else{send('end',40);fileActive=false;}
    }
    if(op==='sync')state.syncAcks++;
    if(op==='ack'&&args[0]==='31'&&Number(args[2])===0)state.audioAcks++;
    if(op==='mouse')remember(state.mouse,args.map(Number));
    if(op==='key')remember(state.keys,args.map(Number));
    if(op==='size'&&authenticated&&!vnc){remember(state.resizes,args.map(Number));width=Math.max(320,Math.min(4096,Number(args[0])));height=Math.max(240,Math.min(4096,Number(args[1])));console.log('Resize requested: '+width+'x'+height);draw();}
    if(op==='disconnect')socket.end(Buffer.from([0x88,2,3,232]));
  };
  socket.on('data',chunk=>{buffer=Buffer.concat([buffer,chunk]);while(buffer.length>=2){
    const opcode=buffer[0]&15,masked=buffer[1]&128;let length=buffer[1]&127,offset=2;
    if(length===126){if(buffer.length<4)return;length=buffer.readUInt16BE(2);offset=4;}
    if(length===127||length>1000000){socket.destroy();return;}
    if(buffer.length<offset+(masked?4:0)+length)return;
    const mask=masked?buffer.subarray(offset,offset+4):null;offset+=masked?4:0;const data=Buffer.from(buffer.subarray(offset,offset+length));buffer=buffer.subarray(offset+length);
    if(mask)for(let i=0;i<data.length;i++)data[i]^=mask[i%4];
    if(opcode===8){socket.end(Buffer.from([0x88,2,3,232]));return;}if(opcode===1)parser.receive(data.toString('utf8'));
  }});
  socket.on('error',()=>{});socket.on('close',()=>{sockets.delete(socket);state.active=sockets.size;clearInterval(timer);});
  send('',crypto.randomUUID());if(interactive){send('required','password');if(url.searchParams.get('GUAC_ID')!=='vnc-before-sync')send('sync',Date.now());}else if(geometryMode){authenticated=true;draw();console.log('Geometry fixture connected');}else{send('required','username','password');console.log('Credential prompt sent');}
  const timer=setInterval(()=>{if(authenticated)send('sync',Date.now());},1000);
});
server.listen(8786,'127.0.0.1',()=>console.log('Client protocol fixture ready on loopback port 8786; expires after 15 minutes.'));
function stop(){for(const s of sockets)s.destroy();server.close();}
setTimeout(stop,15*60*1000).unref();process.on('SIGINT',stop);process.on('SIGTERM',stop);
