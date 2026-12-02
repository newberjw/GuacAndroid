// Test-only local reference transport. No pixels, strings, passwords or disk logs.
// Production app/session code never accesses this endpoint.
const https=require('node:https'),fs=require('node:fs'),cp=require('node:child_process'),path=require('node:path');
const runtime=process.env.LOCALAPPDATA+'\\GuacAndroidDev\\LabSecrets\\';
let points=[],summary=null,failed=false,closing=false,referenceErrors=0,referenceExit=null,performanceWaiters=[];
const script=cp.execFileSync('wsl.exe',['-d','GuacAndroidLab','-u','root','--exec','wslpath','-a','-u',path.join(__dirname,process.env.CARET_PERFORMANCE==='true'?'performance-reference.py':'firefox-reference.py').replaceAll('\\','/')],{windowsHide:true,encoding:'utf8',timeout:5000}).trim();
const child=cp.spawn('wsl.exe',['-d','GuacAndroidLab','-u','root','--exec','python3',
 script,process.env.CARET_REFERENCE_APP==='textarea'?'--content':'--focus','--observe','150','--stream',...(process.env.CARET_REFERENCE_THEME==='ordinary'?['--ordinary']:[])],{windowsHide:true,stdio:['pipe','pipe','pipe']});
let pending='',ready=false;child.stdout.on('data',chunk=>{pending+=chunk;let pos;while((pos=pending.indexOf('\n'))>=0){const line=pending.slice(0,pos);pending=pending.slice(pos+1);try{const v=JSON.parse(line);if(v.summary)summary=v.summary;else{if(v.perf)points=[];points.push(v);points=points.filter(p=>v.mono-p.mono<3000).slice(-250);if(!ready){ready=true;process.stdout.write('reference-ready\n');}if(v.perf)for(const response of performanceWaiters.splice(0))response.end(JSON.stringify({points,failed,referenceErrors,referenceExit}));}}catch{failed=true;}}});
child.stderr.on('data',chunk=>{referenceErrors+=chunk.length;failed=true;process.stderr.write(chunk);});
child.on('exit',code=>{referenceExit=code;if(!closing&&code!==0)failed=true;});
const server=https.createServer({key:fs.readFileSync(runtime+'tls.key'),cert:fs.readFileSync(runtime+'tls.crt')},(req,res)=>{
 if(req.method==='POST'&&req.url==='/stop'){res.end('stopped');close();return;}
 if(req.method!=='GET'||req.url!=='/reference'){res.writeHead(404);res.end();return;}
 res.setHeader('Content-Type','application/json');res.setHeader('Cache-Control','no-store');if(process.env.CARET_PERFORMANCE==='true'&&!failed){performanceWaiters.push(res);res.on('close',()=>{performanceWaiters=performanceWaiters.filter(r=>r!==res);});child.stdin.write('sample\n');}else res.end(JSON.stringify({points,summary,failed,referenceErrors,referenceExit}));
});server.listen(8786,'127.0.0.1');
function close(){if(closing)return;closing=true;points=[];child.stdin.end('stop\n');server.close();}
process.on('SIGTERM',close);setTimeout(close,155000).unref();
process.stdin.on('data',()=>close());
