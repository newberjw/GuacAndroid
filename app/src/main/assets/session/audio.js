/* Output-only stock Guacamole audio. The official player decodes and schedules PCM. */
'use strict';
class GuacAudio {
    constructor(G,changed) {
        this.G=G;this.changed=changed;this.enabled=true;this.receiving=false;this.closed=false;
        this.context=G.AudioContextFactory.getAudioContext();
        if(this.context) {
            const context=this.context;
            this.gain=context.createGain();this.gain.connect(context.destination);
            // Apache permits a supplied AudioContext. Interpose only its output destination
            // so mute does not suspend the clock or accumulate stale queued audio.
            const destination=this.gain;
            G.AudioContextFactory.singleton=new Proxy(context,{get(target,key){
                if(key==='destination')return destination;
                const value=Reflect.get(target,key,target);return typeof value==='function'?value.bind(target):value;
            }});
        }
    }
    formats(){return this.context?this.G.AudioPlayer.getSupportedTypes():[];}
    report(){this.changed(!this.context?'unavailable':!this.enabled?'muted':this.receiving?'receiving':'waiting');}
    mute(enabled){this.enabled=enabled;if(this.gain)this.gain.gain.value=enabled?1:0;this.report();}
    start(){if(this.context&&!this.closed)this.context.resume().then(()=>this.report()).catch(()=>this.changed('blocked'));else this.report();}
    player(stream,mime) {
        if(this.closed)return null;
        const player=this.G.AudioPlayer.getInstance(stream,mime);
        if(player){const receive=stream.onblob;stream.onblob=data=>{
            receive?.(data);if(!this.receiving){this.receiving=true;this.report();}
        };}
        return player;
    }
    close(){if(this.closed)return;this.closed=true;if(this.gain)this.gain.gain.value=0;if(this.context)this.context.close().catch(()=>{});}
}
globalThis.GuacAudio=GuacAudio;
if(typeof module!=='undefined')module.exports=GuacAudio;
