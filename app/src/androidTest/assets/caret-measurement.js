/* TEST ONLY. Never bundled in the application; no pixels/text are exported. */
(() => {
    const t=window.__typing,d=t.display,canvas=document.createElement('canvas');
    const ordinaryTerminal=window.__ordinaryTerminal===true,oracleBounds=window.__oracleBounds;
    const out={phase:'idle',groups:{},ticks:{n:0,total:0,max:0},inputs:{n:0,totalInterval:0,maxInterval:0},frameIntervals:{n:0,total:0,max:0}};
    let lastInput=0,lastFrame=0,active=true,references=[],pending=[],remoteStamp=0,cached=null;
    const inputTimes=[],deliveryEvents=new Map(),renderFrames=[];
    let clockOffset=null,clockUncertainty=Infinity,imagesSinceFrame=0,deliveryBase=0;
    function delivery(values,start,end){
        const v=values.at(-1);if(!v?.perf)return;
        // Bound clock alignment by the fresh query round trip; retain uncertainty instead
        // of presenting clock alignment as exact end-to-end latency.
        const bound=(end-start)/2+v.uncertainty/2+(v.freshQuery?0:50);
        if(bound<clockUncertainty){clockUncertainty=bound;clockOffset=(start+end)/2-v.wall;}
        for(const event of v.events)if(event.sequence>deliveryBase){const id=event.sequence-deliveryBase,prior=deliveryEvents.get(id);if(!prior)deliveryEvents.set(id,{...event,local:(start+end)/2-Date.now()+performance.now()+event.input-v.wall,mono:v.mono+event.input-v.wall,uncertainty:bound});else if(event.raf!=null)prior.raf=event.raf;}
    }
    function aligned(){
        const latest=references.at(-1)?.mono||0;
        pending=pending.filter(p=>{
            if(latest<p.stamp+15){if(performance.now()-p.now<700)return true;p.s.referenceTimeout=(p.s.referenceTimeout||0)+1;return false;}
            const before=references.filter(r=>r.mono<=p.stamp).at(-1),after=references.find(r=>r.mono>=p.stamp+5);
            const group=references.filter(r=>before&&after&&r.mono>=before.mono&&r.mono<=after.mono);
            const stable=before&&after&&p.stamp-before.mono<30&&after.mono-p.stamp<30&&group.every(r=>r.x===before.x&&r.y===before.y&&r.h===before.h&&r.w===before.w&&r.uncertainty<20);
            if(!stable){p.s.referenceTransition=(p.s.referenceTransition||0)+1;return false;}
            const r=before,a=p.image.data,w=p.image.width,h=p.image.height;
            p.s.detectorStates??={};const stateKey=[p.state,p.trace.modelHeight,p.trace.motionHits,p.trace.scrollHits,p.trace.blinkHits].join(':');p.s.detectorStates[stateKey]=(p.s.detectorStates[stateKey]||0)+1;
            if(!group.every(r=>r.sourceColorVisible)){p.s.referenceSourceAbsent=(p.s.referenceSourceAbsent||0)+1;return false;}
            if(r.x<4||r.y<0||r.x+r.w+4>=w||r.y+r.h>=h){p.s.referenceOutside=(p.s.referenceOutside||0)+1;return false;}
            let rows=0,strict=0;
            for(let y=Math.floor(r.y);y<r.y+r.h;y++){let on=false;for(let x=Math.floor(r.x)-1;x<r.x+r.w+1;x++){const i=(y*w+x)*4,gray=k=>(a[k]*77+a[k+1]*150+a[k+2]*29)>>8;if(r.colored?Math.min(a[i]-a[i+1],a[i+2]-a[i+1])>20:Math.max(Math.abs(gray(i)-gray(i-12)),Math.abs(gray(i)-gray(i+12)))>45)on=true;if(a[i]>180&&a[i+1]<80&&a[i+2]>180)strict++;}if(on)rows++;}
            if(rows<r.h*.65){p.s.referenceRenderAbsent=(p.s.referenceRenderAbsent||0)+1;return false;}
            const rw=Math.ceil(r.w)+20,rh=Math.ceil(r.h)+10,ox=Math.floor(r.x)-10,oy=Math.floor(r.y)-5,gray=new Uint8Array(rw*rh);
            for(let y=0;y<rh;y++)for(let x=0;x<rw;x++){const i=((oy+y)*w+ox+x)*4;gray[y*rw+x]=(a[i]*77+a[i+1]*150+a[i+2]*29)>>8;}
            const bars=t.detector.bars(gray,rw,rh,{x:ox,y:oy});
            const recognized=bars.some(b=>Math.abs(b.x+b.w/2-r.x-r.w/2)<=2&&Math.abs(b.y-r.y)<=2&&Math.abs(b.h-r.h)<=2);
            p.s.strokeRecognized=(p.s.strokeRecognized||0)+(recognized?1:0);
            p.s.strokeHeights??={};for(const b of bars)if(Math.abs(b.x+b.w/2-r.x-r.w/2)<=2)p.s.strokeHeights[b.h]=(p.s.strokeHeights[b.h]||0)+1;
            if(p.roi&&(r.x<p.roi.x||r.y<p.roi.y||r.x+r.w>p.roi.x+p.roi.w||r.y+r.h>p.roi.y+p.roi.h))p.s.outsideSearch=(p.s.outsideSearch||0)+1;
            const g=p.g,x=g.x+(r.x+r.w/2)*g.scale,y=g.y+(r.y+r.h/2)*g.scale,e=Math.hypot(x-g.vw/2,y-g.vh/2),s=p.s;
            s.referenceMatched=(s.referenceMatched||0)+1;s.referenceCentered=(s.referenceCentered||0)+(e<=2?1:0);s.referenceOffscreen=(s.referenceOffscreen||0)+(x<0||x>g.vw||y<0||y>g.vh?1:0);s.referenceMaxError=Math.max(s.referenceMaxError||0,e);s.referenceErrors??=[];s.referenceErrors.push(e);
            // Observed recovery bounds, not an assumed timer cadence. Missing
            // reference intervals remain flagged instead of becoming successes.
            const centered=e<=2&&p.state==='tracking'&&p.target;
            if(!centered){
                s.drift??={lo:s.lastMeasured??p.now,hi:p.now,last:p.now,n:0,gap:false};
                s.drift.gap||=s.lastMeasured!=null&&p.now-s.lastMeasured>250;
                s.drift.last=p.now;s.drift.n++;
            }else if(s.drift){
                const a=s.drift;s.centerRecoveries??=[];
                s.centerRecoveries.push({lowerMs:Math.max(0,a.last-a.hi),upperMs:p.now-a.lo,observedSamples:a.n,gap:a.gap||(s.lastMeasured!=null&&p.now-s.lastMeasured>250)});
                delete s.drift;
            }
            s.lastMeasured=p.now;
            if(r.colored&&strict<r.h*.65)s.referenceColorDistorted=(s.referenceColorDistorted||0)+1;
            const position=r.x+','+r.y;
            if(s.lastPosition!==position){s.measuredMoves=(s.measuredMoves||0)+1;s.centeredMoves=(s.centeredMoves||0)+(e<=2?1:0);s.lastPosition=position;}
            if(e<=2&&s.firstCenteredMs==null){s.firstCenteredMs=p.now-s.started;s.firstCenteredFromPhaseMs=p.now-(out.phaseStarts?.[p.phase]??s.started);}
            if(e<=2){s.renderToCenteredMs??=[];s.renderToCenteredMs.push(p.renderAge);}
            if(p.target){const dx=p.target.x+p.target.w/2-r.x-r.w/2,dy=p.target.y+p.target.h/2-r.y-r.h/2,error=Math.hypot(dx,dy);s.targetErrorMax=Math.max(s.targetErrorMax||0,error);if(error>4){s.targetMismatch=(s.targetMismatch||0)+1;out.mismatches??=[];if((p.source==='after-frame'||error>100)&&out.mismatches.length<64)out.mismatches.push({phase:p.phase,source:p.source,dx,dy,age:p.renderAge,state:p.state,...p.trace});}}
            if(p.state==='tracking'&&e>8)s.trackingOffCenter=(s.trackingOffCenter||0)+1;
            if(p.state==='tracking'&&p.target){s.referenceTracking=(s.referenceTracking||0)+1;if(e<=2){s.referenceTrackedCentered=(s.referenceTrackedCentered||0)+1;if(s.firstTrackedCenteredMs==null){s.firstTrackedCenteredMs=p.now-s.started;s.firstTrackedCenteredFromPhaseMs=p.now-(out.phaseStarts?.[p.phase]??s.started);}}}
            return false;
        });
    }
    const tick=GuacTyping.prototype.tick,flush=d.flush,drawStream=d.drawStream,detect=GuacCaret.prototype.sample,findBars=GuacCaret.prototype.bars,capture=GuacCaret.capture,center=t.geometry.centerTyping,paint=t.paint;
    const costs={},phaseCosts={};
    const cost=(name,elapsed)=>{const v=out[name]??={n:0,total:0,max:0};v.n++;v.total+=elapsed;v.max=Math.max(v.max,elapsed);const a=costs[name]??=[];if(a.length<4096)a.push(elapsed);const group=phaseCosts[out.phase]??={},values=group[name]??=[];if(values.length<4096)values.push(elapsed);};
    const captureCanvas=document.createElement('canvas');
    // Test-only strategy comparison, never a production preference or reference input.
    function cropCapture(display,roi,canvas){
        const root=display.getDefaultLayer();
        if(root.alpha!==255||root.x||root.y||Object.keys(root.children).length||!root.matrix.every((v,i)=>v===[1,0,0,1,0,0][i]))return capture(display,roi,canvas);
        if(captureCanvas.width!==roi.w)captureCanvas.width=roi.w;
        if(captureCanvas.height!==roi.h)captureCanvas.height=roi.h;
        const c=captureCanvas.getContext('2d',{willReadFrequently:true});
        c.globalCompositeOperation='copy';c.drawImage(root.getCanvas(),roi.x,roi.y,roi.w,roi.h,0,0,roi.w,roi.h);
        return c.getImageData(0,0,roi.w,roi.h);
    }
        const transportEvent=window.transportEvent;let lastTransport=0;const transportBins={};
    window.transportEvent=function(event){if(event.type==='message'){const now=performance.now();if(lastTransport)cost('webTransportGaps',now-lastTransport);lastTransport=now;out.webTransportMessages=(out.webTransportMessages||0)+1;const bin=Math.floor(Date.now()/100);transportBins[bin]=(transportBins[bin]||0)+1;}return transportEvent.apply(this,arguments);};
    let due=performance.now()+20;
    const responsiveness=setInterval(()=>{const now=performance.now();cost('eventLoopDelay',Math.max(0,now-due));due=now+20;},20);
    let productionTick=false,lastDetection=0,trace={};
    const scrolling=GuacCaret.prototype.scrollingStroke;
    if(scrolling&&window.__probeMode!=='none')GuacCaret.prototype.scrollingStroke=function(gray,diff,w,h,origin,bars,now){const stable=bars.filter(b=>this.previousBars.some(a=>Math.abs(a.x-b.x)<=1&&Math.abs(a.y-b.y)<=1&&a.h===b.h&&a.w===b.w&&Math.abs(a.ink-b.ink)<=24)).length;const value=scrolling.apply(this,arguments);out.scrollPhases??={};const s=out.scrollPhases[out.phase]??={calls:0,manyStaticStrokes:0,acquired:0,maxStable:0};s.calls++;if(stable>16)s.manyStaticStrokes++;if(value)s.acquired++;s.maxStable=Math.max(s.maxStable,stable);return value;};
    const pixelRead=CanvasRenderingContext2D.prototype.getImageData,drawImage=CanvasRenderingContext2D.prototype.drawImage,frame=GuacTyping.prototype.frame;
    CanvasRenderingContext2D.prototype.getImageData=function(...args){const start=performance.now();try{return pixelRead.apply(this,args);}finally{if(productionTick)cost('readback',performance.now()-start);}};
    CanvasRenderingContext2D.prototype.drawImage=function(...args){const start=performance.now();try{return drawImage.apply(this,args);}finally{if(productionTick)cost('compositing',performance.now()-start);}};
    GuacTyping.prototype.frame=function(...args){out.completedFrames=(out.completedFrames||0)+1;if(this.frameTask!=null)out.coalescedFrames=(out.coalescedFrames||0)+1;return frame.apply(this,args);};
    GuacCaret.capture=function(...args){const start=performance.now();try{return (productionTick&&window.__captureMode==='crop'?cropCapture:capture).apply(this,args);}finally{if(productionTick){cost('productionCapture',performance.now()-start);out.capturePixels=(out.capturePixels||0)+args[1].w*args[1].h;}}};
    t.geometry.centerTyping=function(...args){const start=performance.now();try{return center.apply(this,args);}finally{cost('viewUpdates',performance.now()-start);}};
    t.paint=function(...args){const start=performance.now();try{return paint.apply(this,args);}finally{cost('viewPaint',performance.now()-start);}};
    out.barCounts={};
    GuacCaret.prototype.bars=function(...args){const value=findBars.apply(this,args);if(args[1]>400){out.barCounts[value.length]=(out.barCounts[value.length]||0)+1;}return value;};
    out.analysis={n:0,total:0,max:0};out.states={loss:0,tracking:0};
    GuacCaret.prototype.sample=function(...args){const start=performance.now(),prior=this.state,old=this.target&&{...this.target};if(lastDetection)cost('detectionIntervals',start-lastDetection);lastDetection=start;try{return detect.apply(this,args);}finally{const elapsed=performance.now()-start;cost('analysis',elapsed);trace={prior,moveX:old&&this.target?this.target.x-old.x:null,moveY:old&&this.target?this.target.y-old.y:null,motionHits:this.motion?.hits||0,scrollHits:this.scroll?.hits||0,modelHeight:this.model?.h||0,blinkHits:Math.max(0,...this.hypotheses.map(h=>h.hits)),height:this.target?.h||0};if(prior!==this.state){if(this.state==='tracking')out.states.tracking++;if(prior==='tracking')out.states.loss++;}}};
    out.formats={};d.drawStream=function(layer,x,y,stream,mime){imagesSinceFrame++;out.formats[mime]=(out.formats[mime]||0)+1;return drawStream.apply(this,arguments);};
    GuacTyping.prototype.tick=function(...args){const start=performance.now(),g=this.geometry,before=g.x+','+g.y+','+g.scale;productionTick=true;try{return tick.apply(this,args);}finally{productionTick=false;cost('ticks',performance.now()-start);if(this.state==='tracking'&&before!==g.x+','+g.y+','+g.scale)sample('tracker');}};
    function sample(source){
        if(!active||window.__probeMode==='none')return;
        const now=performance.now(),key=out.phase+'-'+source;
        const s=out.groups[key]??={started:now,n:0,intervalTotal:0,intervalMax:0,captureTotal:0,captureMax:0,scanTotal:0,scanMax:0,noColor:0,fragmented:0,ambiguous:0,visible:0,centered:0,offscreen:0,maxError:0,tracking:0,colorPixelMax:0,maxColoredHeight:0,maxColoredWidth:0};
        if(s.last){s.intervalTotal+=now-s.last;s.intervalMax=Math.max(s.intervalMax,now-s.last);}s.last=now;s.n++;
        const w=d.getWidth(),h=window.__probeMode==='roi'?Math.min(d.getHeight(),230):d.getHeight();
        // A completed revision is immutable until the next flush. Reuse its RAM
        // image for delayed/timer geometry checks instead of three GPU readbacks.
        if(!cached||cached.stamp!==remoteStamp){cached={stamp:remoteStamp,image:GuacCaret.capture(d,{x:0,y:0,w,h},canvas)};s.readbacks=(s.readbacks||0)+1;}
        const image=cached.image,captured=performance.now(),a=image.data;
        // Independent color components, row-major scan. The production tracker
        // receives neither this mask nor its results or test color.
        const points=[];let x0=w,y0=h,x1=-1,y1=-1,loose=0;
        for(let i=0;i<a.length;i+=4)if(a[i]-a[i+1]>20&&a[i+2]-a[i+1]>20&&a[i+3]>200)loose++;
        if(loose)s.loosePresent=(s.loosePresent||0)+1;s.loosePixelMax=Math.max(s.loosePixelMax||0,loose);
        for(let i=0;i<a.length;i+=4)if(ordinaryTerminal?(i/4%w>=oracleBounds.x&&i/4%w<oracleBounds.x+oracleBounds.w&&Math.floor(i/4/w)>=oracleBounds.y&&Math.floor(i/4/w)<oracleBounds.y+oracleBounds.h&&a[i]>225&&a[i+1]>225&&a[i+2]>225):a[i]>180&&a[i+1]<80&&a[i+2]>180&&a[i+3]>200){
            const p=i/4,x=p%w,y=(p/w)|0;points.push(p);x0=Math.min(x0,x);x1=Math.max(x1,x);y0=Math.min(y0,y);y1=Math.max(y1,y);
        }
        s.colorPixelMax=Math.max(s.colorPixelMax,points.length);s.maxColoredHeight=Math.max(s.maxColoredHeight,y1-y0+1);s.maxColoredWidth=Math.max(s.maxColoredWidth,x1-x0+1);
        const mask=new Set(points),bars=[];
        if(mask.size<=(ordinaryTerminal?20000:4096))for(const p of points){if(!mask.delete(p))continue;const queue=[p];let lx=w,ly=h,rx=-1,ry=-1;
            for(let j=0;j<queue.length;j++){const q=queue[j],x=q%w,y=(q/w)|0;lx=Math.min(lx,x);rx=Math.max(rx,x);ly=Math.min(ly,y);ry=Math.max(ry,y);
                for(const n of [x?q-1:-1,x+1<w?q+1:-1,q-w,q+w])if(mask.delete(n))queue.push(n);
            }
            const bw=rx-lx+1,bh=ry-ly+1,kind=window.__oracleShape||'bar';
            if(kind==='block'?bw>=4&&bw<=28&&bh>=(ordinaryTerminal?23:8)&&bh<=(ordinaryTerminal?23:40):kind==='underline'?bw>=4&&bw<=28&&bh<=3:bw<=4&&bh>=8&&bh<=48)bars.push({x:(lx+rx+1)/2,y:(ly+ry+1)/2,w:bw,h:bh,left:lx,top:ly,fill:queue.length/(bw*bh)});
        }
        if(!points.length)s.noColor++;else if(!bars.length)s.fragmented++;else if(bars.length>1)s.ambiguous++;
        if(bars.length===1){s.visible++;const g=t.geometry,b=bars[0],x=g.x+b.x*g.scale,y=g.y+b.y*g.scale,e=Math.hypot(x-g.vw/2,y-g.vh/2);s.maxError=Math.max(s.maxError,e);if(e<=2)s.centered++;if(x<0||x>g.vw||y<0||y>g.vh)s.offscreen++;}
                if(bars.length===1){
            const b=bars[0],rw=b.w+10,rh=b.h+10,ox=b.left-5,oy=b.top-5;
            s.solidReference=(s.solidReference||0)+(b.fill>=.85?1:0);s.hollowReference=(s.hollowReference||0)+(b.fill<.5?1:0);s.minReferenceFill=Math.min(s.minReferenceFill??1,b.fill);s.colorShapes??={};const key=b.w+','+b.h;s.colorShapes[key]=(s.colorShapes[key]||0)+1;
            if(ox>=0&&oy>=0&&ox+rw<w&&oy+rh<h){s.colorStrokeEvaluated=(s.colorStrokeEvaluated||0)+1;
                const gray=new Uint8Array(rw*rh);for(let y=0;y<rh;y++)for(let x=0;x<rw;x++){const i=((oy+y)*w+ox+x)*4;gray[y*rw+x]=(a[i]*77+a[i+1]*150+a[i+2]*29)>>8;}
                                let oneSide=0,bothSides=0,uniformColumns=0;
                for(let y=5;y<5+b.h;y++){const ink=gray[y*rw+5+Math.floor(b.w/2)],left=Math.abs(ink-gray[y*rw+4])>65,right=Math.abs(ink-gray[y*rw+5+b.w])>65;if(left||right)oneSide++;if(left&&right)bothSides++;}
                for(let x=5;x<5+b.w;x++){let lo=255,hi=0;for(let y=5;y<5+b.h;y++){const v=gray[y*rw+x];lo=Math.min(lo,v);hi=Math.max(hi,v);}if(hi-lo<=24)uniformColumns++;}
                s.boundaryCases??={};const boundary=[b.w,b.h,uniformColumns,oneSide,bothSides].join(':');s.boundaryCases[boundary]=(s.boundaryCases[boundary]||0)+1;
                const shapes=t.detector.bars(gray,rw,rh,{x:ox,y:oy});
                if(shapes.some(v=>Math.abs(v.x+v.w/2-b.x)<=2&&Math.abs(v.y+v.h/2-b.y)<=2))s.colorStrokeRecognized=(s.colorStrokeRecognized||0)+1;
            }
            const target=t.detector.target;s.colorTargetKinds??={};const kind=[t.state,target?.kind,target?.w,target?.h].join(':');s.colorTargetKinds[kind]=(s.colorTargetKinds[kind]||0)+1;
            if(target){const error=Math.hypot(target.x+target.w/2-b.x,target.y+target.h/2-b.y);s.colorTargetErrorMax=Math.max(s.colorTargetErrorMax||0,error);if(error>4)s.colorTargetMismatch=(s.colorTargetMismatch||0)+1;}
        }
        const g=t.geometry;pending.push({image,stamp:remoteStamp,now,source,phase:out.phase,renderAge:now-lastFrame,s,state:t.state,trace:{...trace},target:t.detector.target&&{...t.detector.target},roi:t.roi&&{...t.roi},g:{x:g.x,y:g.y,scale:g.scale,vw:g.vw,vh:g.vh}});if(pending.length>24){const p=pending.shift();p.s.referenceOverflow=(p.s.referenceOverflow||0)+1;}aligned();
        if(t.state==='tracking')s.tracking++;
        const capture=captured-now,scan=performance.now()-captured;s.captureTotal+=capture;s.captureMax=Math.max(s.captureMax,capture);s.scanTotal+=scan;s.scanMax=Math.max(s.scanMax,scan);
    }
    d.flush=function(callback,timestamp,frames){const queued=performance.now();return flush.call(this,function(){cost('displayFlushWait',performance.now()-queued);callback?.();if(timestamp!==undefined){remoteStamp=timestamp;const now=performance.now();if(renderFrames.length<2048)renderFrames.push({stamp:timestamp,local:performance.now(),changed:imagesSinceFrame>0});imagesSinceFrame=0;if(lastFrame){out.frameIntervals.n++;out.frameIntervals.total+=now-lastFrame;out.frameIntervals.max=Math.max(out.frameIntervals.max,now-lastFrame);}lastFrame=now;sample('completed');setTimeout(()=>sample('after-frame'),45);}},timestamp,frames);};
    const timer=setInterval(()=>sample('timer'),100);
    window.__probe={delivery,deliveryReady:()=>clockOffset!==null,beginDelivery(){deliveryBase+=deliveryEvents.size;deliveryEvents.clear();inputTimes.length=0;},reference(values){references=values.slice(-250);aligned();},phase(value){out.phase=value;out.phaseStarts??={};out.phaseStarts[value]=performance.now();},input(queuedAt){inputTimes.push({queued:queuedAt||Date.now(),web:performance.now()});if(queuedAt)cost('nativeToWebQueue',Math.max(0,Date.now()-queuedAt));const now=performance.now();if(lastInput){cost('inputInterval',now-lastInput);out.inputs.totalInterval+=now-lastInput;out.inputs.maxInterval=Math.max(out.inputs.maxInterval,now-lastInput);}lastInput=now;out.inputs.n++;},stop(){active=false;const root=d.getDefaultLayer(),roi=t.roi;if(roi&&root.alpha===255&&!root.x&&!root.y&&!Object.keys(root.children).length&&root.matrix.every((v,i)=>v===[1,0,0,1,0,0][i])){const actual=capture(d,roi,canvas).data,expected=root.getCanvas().getContext('2d').getImageData(roi.x,roi.y,roi.w,roi.h).data;out.captureParity={bytes:actual.length,identical:actual.length===expected.length&&actual.every((v,i)=>v===expected[i])};}out.delivery={inputCount:inputTimes.length,eventCount:deliveryEvents.size,clockUncertaintyMs:Number.isFinite(clockUncertainty)?clockUncertainty:null,matched:0};if(clockOffset!==null&&inputTimes.length===deliveryEvents.size){for(let i=0;i<inputTimes.length;i++){const e=deliveryEvents.get(i+1);if(!e)continue;cost('webToRemoteInputEstimate',e.local-inputTimes[i].web);cost('deliveryClockBound',e.uncertainty);if(e.raf!=null)cost('remoteInputToAnimationFrame',e.raf-e.input);const next=renderFrames.find(f=>f.changed&&f.stamp>=e.mono);if(next){cost('remoteInputToNextStreamFrameEstimate',next.stamp-e.mono);cost('remoteFrameToDisplayEstimate',next.local-(e.local+next.stamp-e.mono));}out.delivery.matched++;}}clearInterval(timer);clearInterval(responsiveness);captureCanvas.width=captureCanvas.height=0;for(const [name,values] of Object.entries(costs)){values.sort((a,b)=>a-b);out[name].median=values[Math.floor(values.length*.5)]??null;out[name].p95=values[Math.min(values.length-1,Math.floor(values.length*.95))]??null;out[name].p99=values[Math.min(values.length-1,Math.floor(values.length*.99))]??null;}out.phaseTimings={};for(const [phase,group] of Object.entries(phaseCosts)){const dest=out.phaseTimings[phase]={};for(const [name,values] of Object.entries(group)){values.sort((a,b)=>a-b);dest[name]={n:values.length,total:values.reduce((a,b)=>a+b,0),median:values[Math.floor(values.length*.5)],p95:values[Math.min(values.length-1,Math.floor(values.length*.95))],p99:values[Math.min(values.length-1,Math.floor(values.length*.99))],max:values.at(-1)};}}out.webTransportBins100ms=transportBins;window.transportEvent=transportEvent;out.captureStrategy=window.__captureMode||'default';out.trackingEnabled=t.experimental;d.flush=flush;d.drawStream=drawStream;GuacTyping.prototype.tick=tick;GuacTyping.prototype.frame=frame;GuacCaret.prototype.sample=detect;GuacCaret.prototype.bars=findBars;if(scrolling)GuacCaret.prototype.scrollingStroke=scrolling;GuacCaret.capture=capture;t.geometry.centerTyping=center;t.paint=paint;CanvasRenderingContext2D.prototype.getImageData=pixelRead;CanvasRenderingContext2D.prototype.drawImage=drawImage;cached=null;canvas.width=canvas.height=0;references=[];pending=[];for(const s of Object.values(out.groups)){delete s.last;delete s.lastPosition;delete s.started;delete s.drift;delete s.lastMeasured};return out;}};
    return JSON.stringify({ok:true});
})()
