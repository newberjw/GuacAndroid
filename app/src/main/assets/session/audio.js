/* Output-only stock Guacamole PCM; counters contain no recorded content. */
'use strict';
class GuacAudio {
    constructor(G,changed) {
        Object.assign(this,{G,changed,enabled:true,receiving:false,closed:false,offered:0,unsupported:0,chunks:0,bytes:0,ended:0,failed:false,lastReport:0});
        if(G.AudioContextFactory.singleton?.state==='closed')G.AudioContextFactory.singleton=null;
        this.context=G.AudioContextFactory.getAudioContext();
        if(this.context) {
            const context=this.context;
            this.gain=context.createGain();this.gain.connect(context.destination);
            const destination=this.gain;
            this.proxy=new Proxy(context,{get(target,key){
                if(key==='destination')return destination;
                const value=Reflect.get(target,key,target);return typeof value==='function'?value.bind(target):value;
            }});
            G.AudioContextFactory.singleton=this.proxy;
            context.onstatechange=()=>this.report();
        }
    }
    formats(){return this.context?this.G.AudioPlayer.getSupportedTypes():[];}
    report(){
        const state=!this.context?'unavailable':this.closed?'closed':!this.enabled?'muted':this.failed?'failed':
            this.context.state==='suspended'||this.context.state==='interrupted'?'suspended':
            this.receiving?'receiving':this.unsupported?'unsupported':this.offered?'offered':'waiting';
        this.changed(state,{offered:this.offered,unsupported:this.unsupported,chunks:this.chunks,bytes:this.bytes,ended:this.ended,context:this.context?.state||'unavailable'});
        this.lastReport=Date.now();
    }
    mute(enabled){this.enabled=enabled;if(this.gain)this.gain.gain.value=enabled?1:0;if(enabled)this.start();else this.report();}
    start(){if(this.context&&!this.closed)this.context.resume().then(()=>this.report()).catch(()=>{this.failed=true;this.report();});else this.report();}
    player(stream,mime) {
        if(this.closed)return null;
        this.offered++;
        let player;
        try {player=this.G.AudioPlayer.getInstance(stream,mime);} catch(_){this.failed=true;}
        if(player){
            const receive=stream.onblob,end=stream.onend;
            stream.onblob=data=>{
                try {
                    receive?.(data);this.chunks++;this.bytes+=Math.max(0,Math.floor(data.length*3/4)-(data.endsWith('==')?2:data.endsWith('=')?1:0));
                    const first=!this.receiving;this.receiving=true;
                    if(first||Date.now()-this.lastReport>=1000)this.report();
                } catch(_){this.failed=true;this.report();stream.sendAck('Audio playback failed',0x100);}
            };
            stream.onend=()=>{end?.();this.ended++;this.report();};
        } else this.unsupported++;
        this.report();return player;
    }
    close(){
        if(this.closed)return;this.closed=true;if(this.gain)this.gain.gain.value=0;
        if(this.G.AudioContextFactory.singleton===this.proxy)this.G.AudioContextFactory.singleton=null;
        if(this.context){this.context.onstatechange=null;this.context.close().catch(()=>{});}this.report();
    }
}
globalThis.GuacAudio=GuacAudio;
if(typeof module!=='undefined')module.exports=GuacAudio;
