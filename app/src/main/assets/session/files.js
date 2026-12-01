/* Stock object/file streams. One bounded, acknowledged transfer; no file contents retained. */
'use strict';
class GuacFiles {
    constructor(G,client,post) {
        Object.assign(this,{G,client,post,objects:new Map(),entries:new Map(),sequence:0,active:null,directory:null});
        client.onfile=(s,m,n)=>this.offer(s,n);
        client.onfilesystem=(object,name)=>{
            if(this.objects.size>=16)return;
            const id=++this.sequence;this.objects.set(id,{object,name:String(name).slice(0,128)});
            object.onundefine=()=>{this.objects.delete(id);if(this.directory?.id===id)this.directory=null;this.cancel('Remote filesystem is no longer available.');this.list();};this.list();
        };
    }
    list(){this.post('fileSystems',{items:[...this.objects].map(([id,v])=>({id,name:v.name}))});}
    status(message){this.post('fileStatus',{message});}
    timeout(){const a=this.active;if(a){clearTimeout(a.timer);a.timer=setTimeout(()=>this.cancel('File operation timed out.'),60000);}}
    cancel(message='File transfer cancelled. A partial remote upload may remain.') {
        const a=this.active;if(!a)return;this.active=null;clearTimeout(a.timer);
        if(a.stream){if(a.direction==='up')a.stream.sendEnd();else a.stream.sendAck('Cancelled',0x100);}
        this.post('fileDone',{id:a.id,ok:false,message});
    }
    browse(id,path='/') {
        if(this.active){this.status('Finish or cancel the current transfer first.');return;}
        const object=this.objects.get(id)?.object;if(!object)return;
        if(path!=='/'&&!(this.directory?.id===id&&this.entries.get(path)?.directory))return;
        const a=this.active={id:++this.sequence,direction:'index'};this.timeout();
        object.requestInputStream(path,(stream,mime)=>{
            if(this.active!==a){stream.sendAck('Cancelled',0x100);return;}
            a.stream=stream;
            if(mime!==this.G.Object.STREAM_INDEX_MIMETYPE){this.cancel('Server did not offer a directory listing.');return;}
            let text='';const reader=new this.G.StringReader(stream);
            reader.ontext=chunk=>{
                if(this.active!==a)return;
                if(text.length+chunk.length>65536){this.cancel('Directory listing is too large (64 KiB limit).');return;}
                text+=chunk;stream.sendAck('OK',0);this.timeout();
            };
            reader.onend=()=>{
                if(this.active!==a)return;
                try {
                    const data=JSON.parse(text);if(!data||Array.isArray(data)||typeof data!=='object')throw Error();
                    const entries=Object.entries(data);if(entries.length>256)throw Error();
                    this.entries=new Map(entries.filter(([p,m])=>p.length<=1024&&typeof m==='string'&&m.length<=256).map(([p,m])=>[p,{path:p,directory:m===this.G.Object.STREAM_INDEX_MIMETYPE}]));
                    this.directory={id,path};this.active=null;clearTimeout(a.timer);
                    this.post('fileDirectory',{id,path,items:[...this.entries.values()]});this.status('Choose a file to download, or upload to this directory. Server permissions apply.');
                }catch(_){this.cancel('Invalid or oversized directory listing.');}
            };
            stream.sendAck('OK',0);
        });
    }
    download(id,path) {
        if(this.active||this.directory?.id!==id||!this.entries.has(path)||this.entries.get(path).directory)return;
        const object=this.objects.get(id)?.object;if(!object)return;
        const a=this.active={id:++this.sequence,direction:'request'};this.timeout();
        object.requestInputStream(path,(stream)=>{
            if(this.active!==a){stream.sendAck('Cancelled',0x100);return;}
            this.active=null;clearTimeout(a.timer);this.offer(stream,path);
        });
    }
    offer(stream,name) {
        if(this.active){stream.sendAck('Another transfer is active',0x201);return;}
        const a=this.active={id:++this.sequence,direction:'down',stream,accepted:false,pending:false,ended:false};this.timeout();
        stream.onblob=data=>{
            if(this.active!==a)return;
            if(!a.accepted||a.pending||typeof data!=='string'||data.length>87384){this.cancel('Server exceeded the download flow-control limit.');return;}
            a.pending=true;this.timeout();this.post('fileChunk',{id:a.id,data});
        };
        stream.onend=()=>{if(this.active!==a)return;a.ended=true;if(!a.pending)this.completeDownload(a);};
        this.post('fileOffer',{id:a.id,name:String(name).slice(0,1024)});
    }
    completeDownload(a){this.active=null;clearTimeout(a.timer);this.post('fileEnd',{id:a.id});}
    accept(id){const a=this.active;if(a?.id!==id||a.direction!=='down'||a.accepted)return;a.accepted=true;this.timeout();a.stream.sendAck('OK',0);}
    written(id){const a=this.active;if(a?.id!==id||!a.pending)return;a.pending=false;if(a.ended)this.completeDownload(a);else{this.timeout();a.stream.sendAck('OK',0);}}
    upload(id,path,name) {
        if(this.active||this.directory?.id!==id||this.directory.path!==path)return false;
        if(!/^[^/\\\x00-\x1f]{1,128}$/.test(name)||name==='.'||name==='..')return false;
        const target=(path==='/'?'':path.replace(/\/$/,''))+'/'+name;
        // Do not silently overwrite an existing listed entry. The UI always adds a unique suffix.
        if(this.entries.has(target)){this.status('A file with that name already exists.');return false;}
        const object=this.objects.get(id)?.object;if(!object)return false;
        const stream=object.createOutputStream('application/octet-stream',target);
        const a=this.active={id:++this.sequence,stream,direction:'up',waiting:true,reading:false};
        this.post('fileUploadStarted',{id:a.id});this.timeout();
        stream.onack=status=>{
            if(this.active!==a)return;
            if(status.isError()){this.cancel(`Upload rejected (status ${Number(status.code)}). A partial remote file may remain.`);return;}
            if(!a.waiting)return;a.waiting=false;a.reading=true;this.timeout();this.post('fileRead',{id:a.id});
        };return true;
    }
    chunk(id,data,eof) {
        const a=this.active;if(a?.id!==id||a.direction!=='up'||!a.reading)return;
        a.reading=false;
        if(eof){this.active=null;clearTimeout(a.timer);a.stream.sendEnd();this.post('fileDone',{id,ok:true,message:'Upload bytes acknowledged; stream closed. Verify the file on the remote system.'});return;}
        if(typeof data!=='string'||data.length>5504){this.cancel('Invalid upload chunk.');return;}
        a.waiting=true;this.timeout();a.stream.sendBlob(data);
    }
}
globalThis.GuacFiles=GuacFiles;
if(typeof module!=='undefined')module.exports=GuacFiles;
