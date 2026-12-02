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
        this.schedule();
    }
    schedule(){
        if(this.frameTask!=null||this.stopped)return;
        const epoch=this.epoch;
        const due=Math.max((this.sampleTime||0)+33,this.analysisAfter||0,(this.lastInput||0)+8);
        this.frameTask=setTimeout(()=>{this.frameTask=null;if(epoch===this.epoch)this.tick();},Math.max(0,due-performance.now()));
    }
    status(state){if(this.state!==state){this.state=state;this.notify(state,this.experimental);}}
    arm(point){
        if(this.stopped)return;
        const g=this.geometry;
        const same=point&&this.anchor&&point.x===this.anchor.x&&point.y===this.anchor.y;
        // Retain a search location, never evidence. Closing/reopening must not
        // drag a multiline search back to the historical click. A new click wins.
        const seed=same&&this.searchPoint?this.searchPoint:point;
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
    navigation(){
        if(!this.geometry.typingSession)return;
        if(!this.navigationPaused){
            // Keep an UNTRUSTED shape description, not pixels or a live target.
            // A pan does not move the remote field. Never replace its search area
            // with the panned viewport or mouse position. Fresh motion is required.
            const description=this.detector.remember(),size=this.geometry.w+','+this.geometry.h,now=performance.now();
            const remembered=this.lastConfirmed&&this.lastConfirmed.size===size&&now-this.lastConfirmed.at<30000?this.lastConfirmed:null;
            const hint=description?{description,size,at:now}:remembered;
            this.clear(true);this.resumeHint=hint;this.navigationPaused=true;
        }
        this.geometry.suspendTyping();this.pendingCenter=false;this.zoomed=true;this.status('paused');
    }
    input(){
        if(!this.visible||!this.armed||!this.experimental)return;
        if(this.touching){this.resumePending=true;return;}
        // A key gives tracking permission, not a position. Only fresh pixel evidence
        // may reclaim the view. Never recenter the historical click on text input.
        if(this.geometry.typingManual){
            this.navigation();
            const hint=this.resumeHint,now=performance.now(),size=this.geometry.w+','+this.geometry.h;
            this.geometry.typingManual=false;this.zoomed=true;this.caretZoomed=true;this.clear(true);
            if(hint&&hint.size===size&&now-hint.at<30000)this.detector.resume(hint.description);
            // Read a fresh baseline without restoring a target. The subsequent
            // completed update must prove motion; the old image alone cannot.
            // Scheduling (not synchronous capture inside input) lets key delivery go first.
            this.status('searching');this.schedule();
        }
        const now=performance.now();
        if(!this.detector.lastSeen&&now-(this.lastInput||0)>700)this.searchStarted=now;
        this.lastInput=now;
        this.pendingCenter=false;
    }
    enable(value){this.experimental=value;this.clear();this.notify(this.state,value);if(this.visible)this.arm(this.anchor);}
    clear(retainDescription=false){this.epoch=(this.epoch||0)+1;clearTimeout(this.frameTask);this.frameTask=null;this.detector.reset();if(!retainDescription)this.lastConfirmed=null;this.navigationPaused=false;this.resumeHint=null;this.searchStarted=performance.now();this.roi=null;this.recoveryPoint=null;this.recoveryStep=0;this.recoveryChanged=null;this.recoveryRevision=-1;this.sampled=-1;this.canvas.width=this.canvas.height=0;}
    pause(){if(!this.geometry.typingSession)return;this.geometry.typingManual=true;this.geometry.typingPoint=null;this.clear();this.status('paused');}
    close(){this.closedManual=this.geometry.typingManual;this.armed=false;this.resumePending=false;this.clear();this.geometry.endTyping();this.paint();this.status('closed');}
    stop(){this.stopped=true;clearInterval(this.timer);clearTimeout(this.frameTask);this.detector.reset();this.canvas.width=this.canvas.height=0;}
    tick(){
        if(!this.armed||performance.now()<this.settled)return;
        if(!this.visible){if(this.wasVisible){this.wasVisible=false;this.close();}return;}
        this.wasVisible=true;
        if(!this.ready()){this.clear();this.status('paused');return;}
        const g=this.geometry;if(g.typingManual){this.navigation();return;}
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
            const remembered=this.lastConfirmed&&now-this.lastConfirmed.at<30000?this.lastConfirmed:null;
            if(this.recoveryPoint||outside||remembered){
                // Old click + last location alone can leave the rest of a long
                // field permanently unsearched. Visit bounded neighbouring
                // regions at the last observed text line, one read at a time.
                // These are search locations only: never pan without acquisition.
                const b=this.searchPoint||this.anchor;
                const points=remembered?[this.anchor,{x:b.x+r.w,y:b.y},{x:b.x-r.w,y:b.y},b]:[this.anchor,b];
                const origins=new Set(),plan=points.filter(p=>{
                    const x=Math.max(0,Math.min(g.w-r.w,Math.floor(p.x-r.w/2))),y=Math.max(0,Math.min(g.h-r.h,Math.floor(p.y-r.h/2))),key=x+','+y;
                    if(origins.has(key))return false;origins.add(key);return true;
                });
                this.recoveryPoint={...plan[(this.recoveryStep||0)%plan.length]};this.recoveryStep=(this.recoveryStep||0)+1;this.recoveryChanged=now;this.recoveryRevision=this.revision||0;
                this.detector.reset();this.searchStarted=now;this.roi=null;this.sampled=-1;this.status('searching');
            }
        }
        // Analyze completed display revisions, not repeated snapshots of the same
        // image. Coalesce high frame rates to a bounded 30 samples/second.
        const revision=this.revision||0;
        if(this.sampled!==revision&&(now<(this.analysisAfter||0)||now-(this.lastInput||0)<8)){this.schedule();return;}
        if(this.sampled===revision||performance.now()-(this.sampleTime||0)<33){this.detector.expire(performance.now());this.status(this.detector.state);return;}
        this.sampled=revision;this.sampleTime=performance.now();
        // A retained description also bounds the SEARCH, not the answer. Throwing
        // it away expands back across old text, which can exhaust the candidate
        // budget before the actual caret is evaluated after a long pan.
        const narrow=this.detector.resumeModel||this.detector.model&&performance.now()-this.detector.lastSeen<3000||this.lastConfirmed&&now-this.lastConfirmed.at<30000;
        const p=this.detector.target||this.recoveryPoint||this.searchPoint||this.anchor,w=Math.min(768,g.w),h=Math.min(narrow?192:384,g.h);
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
        const analysisStart=performance.now();
        try{
            const target=this.detector.sample(GuacCaret.capture(this.display,this.roi,this.canvas),this.roi,performance.now());
            if(target&&this.detector.state==='tracking'){
                const expected=this.recoveryPoint&&this.lastConfirmed&&now-this.lastConfirmed.at<30000?this.lastConfirmed.description:null,actual=this.detector.model;
                // Searching another part of the line is not permission to adopt
                // an unrelated animation with a different shape or ink. A field
                // click clears this expectation and permits a different style.
                if(expected&&(!actual||actual.kind!==expected.kind||Math.abs(actual.h-expected.h)>1||Math.abs(actual.w-expected.w)>1||Math.abs(actual.ink-expected.ink)>24)){
                    this.detector.reset();this.status('searching');return;
                }
                this.recoveryPoint=null;this.recoveryStep=0;this.recoveryChanged=null;this.searchPoint={x:target.x+target.w/2,y:target.y+target.h/2};
                if(this.detector.visibleEvidence)this.lastConfirmed={description:{...this.detector.model},size:this.remoteSize,at:performance.now()};
                g.centerTyping(this.searchPoint,target.h,!this.caretZoomed);this.caretZoomed=true;this.paintIfChanged();
            }
            this.status(this.detector.state);
        }catch(_){this.detector.reset();this.status('unavailable');}
        finally{
            // A synchronous GPU read cannot be interrupted. After a slow analysis,
            // leave room for input/rendering before another read. Keep only the
            // latest completed revision; never queue work for obsolete frames.
            const elapsed=performance.now()-analysisStart;
            this.analysisAfter=performance.now()+(elapsed>100?400:elapsed>33?Math.min(150,elapsed*2):0);
        }
    }
    paintIfChanged(){const g=this.geometry,key=[g.x,g.y,g.scale,g.vw,g.vh].join(',');if(key!==this.lastPaint){this.lastPaint=key;this.paint();}}
}
globalThis.GuacTyping=GuacTyping;
