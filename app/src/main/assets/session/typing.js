/* Local, transient typing view. Pixel following is explicitly experimental and opt-in. */
'use strict';
class GuacTyping {
    constructor(geometry,display,paint,notify,ready){
        Object.assign(this,{geometry,display,paint,notify,ready});this.detector=new GuacCaret();
        this.canvas=document.createElement('canvas');this.experimental=false;this.visible=false;this.anchor=null;this.searchStarted=performance.now();
        this.timer=setInterval(()=>this.tick(),120);this.status('closed');
    }
    frame(){
        if(this.stopped)return;
        this.revision=(this.revision||0)+1;
        if(!this.armed||!this.visible||!this.experimental)return;
        if(this.frameTask!=null)return;
        const epoch=this.epoch;
        this.frameTask=setTimeout(()=>{this.frameTask=null;if(epoch===this.epoch)this.tick();},Math.max(0,33-(performance.now()-(this.sampleTime||0))));
    }
    status(state){if(this.state!==state){this.state=state;this.notify(state,this.experimental);}}
    arm(point){
        if(this.stopped)return;
        const g=this.geometry;
        const manual=g.typingSession&&g.typingManual;
        const same=point&&this.anchor&&point.x===this.anchor.x&&point.y===this.anchor.y;
        // Retain a search location, never evidence. Closing/reopening must not
        // drag a multiline search back to the historical click. A new click wins.
        const seed=manual?g.remote(g.vw/2,g.vh/2):same&&this.searchPoint?this.searchPoint:point;
        this.anchor=point?{...point}:null;this.searchPoint=seed?{...seed}:null;
        g.beginTyping();this.clear();this.resumePending=false;this.caretZoomed=false;this.zoomed=false;this.pendingCenter=true;this.armed=true;this.settle();
    }
    ime(visible){
        if(this.stopped||visible===this.visible)return;this.visible=visible;
        // Android can hide and restore the focused IME during rotation without
        // another Show Keyboard command. Re-arm from fresh evidence on return.
        if(visible&&!this.armed&&this.anchor){const manual=this.closedManual;this.arm(this.anchor);if(manual)this.navigation();}
        this.settle();
    }
    settle(){this.settled=performance.now()+280;if(!this.geometry.typingManual)this.pendingCenter=true;}
    click(point){this.anchor={...point};this.searchPoint={...point};this.clear();this.resumePending=false;this.caretZoomed=false;if(this.visible){this.geometry.beginTyping();this.pendingCenter=true;this.settle();}}
    gesture(active){this.touching=active;if(!active&&this.resumePending){this.resumePending=false;this.input();}}
    navigation(){if(!this.geometry.typingSession)return;this.geometry.suspendTyping();this.pendingCenter=false;this.zoomed=true;this.status('paused');}
    input(){
        if(!this.visible||!this.armed||!this.experimental)return;
        if(this.touching){this.resumePending=true;return;}
        // A key gives tracking permission, not a position. Only fresh pixel evidence
        // may reclaim the view. Never recenter the historical click on text input.
        if(this.geometry.typingManual){this.geometry.typingManual=false;this.zoomed=true;this.clear();this.status('searching');}
        const now=performance.now();
        if(!this.detector.lastSeen&&now-(this.lastInput||0)>700)this.searchStarted=now;
        this.lastInput=now;
        this.pendingCenter=false;
    }
    enable(value){this.experimental=value;this.clear();this.notify(this.state,value);if(this.visible)this.arm(this.anchor);}
    clear(){this.epoch=(this.epoch||0)+1;clearTimeout(this.frameTask);this.frameTask=null;this.detector.reset();this.searchStarted=performance.now();this.roi=null;this.recoveryPoint=null;this.recoveryChanged=null;this.recoveryRevision=-1;this.sampled=-1;this.canvas.width=this.canvas.height=0;}
    pause(){if(!this.geometry.typingSession)return;this.geometry.typingManual=true;this.geometry.typingPoint=null;this.clear();this.status('paused');}
    close(){this.closedManual=this.geometry.typingManual;this.armed=false;this.resumePending=false;this.clear();this.geometry.endTyping();this.paint();this.status('closed');}
    stop(){this.stopped=true;clearInterval(this.timer);clearTimeout(this.frameTask);this.detector.reset();this.canvas.width=this.canvas.height=0;}
    tick(){
        if(!this.armed||performance.now()<this.settled)return;
        if(!this.visible){if(this.wasVisible){this.wasVisible=false;this.close();}return;}
        this.wasVisible=true;
        if(!this.ready()){this.clear();this.status('paused');return;}
        const g=this.geometry;if(g.typingManual){this.clear();this.status('paused');return;}
        if(this.touching)return;
        const size=g.w+','+g.h;if(size!==this.remoteSize){this.remoteSize=size;this.roi=null;this.clear();}
        if(!this.anchor){this.status('no-target');return;}
        if(!this.zoomed){g.centerTyping(this.searchPoint||this.anchor,18,true);this.zoomed=true;this.paint();}
        if(!this.experimental){if(this.pendingCenter){g.centerTyping(this.anchor);this.paintIfChanged();this.pendingCenter=false;}this.status('anchor');return;}
        // Home/clearing a long field may move the caret completely outside the
        // last tracked region. Retry the original field area only after evidence
        // has been absent, with a bounded dwell at each location. A click is a
        // SEARCH seed, never a replacement target. Discard temporal evidence on
        // switching; no viewport update occurs until fresh pixels acquire a caret.
        const now=performance.now(),r=this.roi;
        const lastEvidence=this.detector.lastSeen||this.searchStarted;
        // A fresh detector has no lastSeen timestamp. Zero must not look like
        // long-lost evidence after reopening/rotation: allow acquisition first.
        // Retry only during input; an idle rotation must not relocate the search.
        if(r&&now-(this.lastInput||0)<700&&!this.detector.visibleEvidence&&now-lastEvidence>(this.detector.lastSeen?700:1800)
            &&this.recoveryRevision!==(this.revision||0)
            &&(this.recoveryChanged==null||now-this.recoveryChanged>1800)){
            const outside=this.anchor.x<r.x||this.anchor.x>=r.x+r.w||this.anchor.y<r.y||this.anchor.y>=r.y+r.h;
            if(this.recoveryPoint||outside){
                this.recoveryPoint=this.recoveryPoint?null:{...this.anchor};this.recoveryChanged=now;this.recoveryRevision=this.revision||0;
                this.detector.reset();this.searchStarted=now;this.roi=null;this.sampled=-1;this.status('searching');
            }
        }
        // Analyze completed display revisions, not repeated snapshots of the same
        // image. Coalesce high frame rates to a bounded 30 samples/second.
        const revision=this.revision||0;
        if(this.sampled===revision||performance.now()-(this.sampleTime||0)<33){this.detector.expire(performance.now());this.status(this.detector.state);return;}
        this.sampled=revision;this.sampleTime=performance.now();
        const p=this.detector.target||this.recoveryPoint||this.searchPoint||this.anchor,w=Math.min(768,g.w),h=Math.min(this.detector.model&&performance.now()-this.detector.lastSeen<3000?192:384,g.h);
        // Keep sampling origin fixed while a candidate remains in this region. Moving the
        // viewport does not move the remote pixels and cannot create a false blink.
        const prior=this.roi;
        // Resize each axis independently: reducing capture height must not shift
        // the horizontal window and cut off the beginning of the active field.
        // Reopening searches around the latest observed area. Averaging it with
        // an old click biases the region backwards and can exclude continued
        // entry in a long field. The separate recovery pass covers the old area.
        const x=prior&&prior.w===w&&p.x>=prior.x+30&&p.x<=prior.x+w-30?prior.x:Math.max(0,Math.min(g.w-w,Math.floor(p.x-w/2)));
        const y=prior&&prior.h===h&&p.y>=prior.y+64&&p.y<=prior.y+h-64?prior.y:Math.max(0,Math.min(g.h-h,Math.floor(p.y-h/2)));
        this.roi={x,y,w,h};
        try{
            const target=this.detector.sample(GuacCaret.capture(this.display,this.roi,this.canvas),this.roi,performance.now());
            if(target&&this.detector.state==='tracking'){this.recoveryPoint=null;this.recoveryChanged=null;this.searchPoint={x:target.x+target.w/2,y:target.y+target.h/2};g.centerTyping(this.searchPoint,target.h,!this.caretZoomed);this.caretZoomed=true;this.paintIfChanged();}
            this.status(this.detector.state);
        }catch(_){this.detector.reset();this.status('unavailable');}
    }
    paintIfChanged(){const g=this.geometry,key=[g.x,g.y,g.scale,g.vw,g.vh].join(',');if(key!==this.lastPaint){this.lastPaint=key;this.paint();}}
}
globalThis.GuacTyping=GuacTyping;
