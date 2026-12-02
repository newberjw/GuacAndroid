/* Experimental pixel-only caret hypothesis detector. Never reads text or exports pixels.
 * Repeated blink geometry is evidence, not proof: a matching animation is indistinguishable.
 * Keep disabled by default. Sampling and both grayscale frames remain in memory only. */
'use strict';
class GuacCaret {
    constructor(){this.reset();}
    reset(){this.previous=null;this.hypotheses=[];this.target=null;this.model=null;this.resumeModel=null;this.motion=null;this.scroll=null;this.previousBars=[];this.lastSeen=0;this.visibleEvidence=false;this.state='searching';}
    remember(){return this.state==='tracking'&&this.model?{...this.model}:null;}
    resume(description){this.reset();if(description)this.resumeModel={...description};}
    expire(now){if(this.target&&!this.visibleEvidence&&now-this.lastSeen>1400){this.target=null;this.state='lost';}}
    shape(w,h){return w<=4&&h>=8&&h<=48?'bar':w>=4&&w<=28&&h>=8&&h<=40&&w/h<=1.5?'block':w>=4&&w<=28&&h<=3?'underline':null;}
    bars(gray,w,h,origin){
        // Constant vertical ink runs, with exposed end caps. Unlike the old
        // per-row side-contrast rule, an adjacent shorter glyph cannot fragment
        // the run. Background columns are long or have no contrasting end caps.
        const found=[],rectangles=[];let previousRuns=new Map(),previousBlocks=new Map();
        const finish=bar=>{if(bar.w<=4)found.push(bar);};
        const finishBlock=r=>{
            if(this.shape(r.w,r.h)!=='block'||r.x<1||r.x+r.w>=w)return;
            // Top/bottom caps were verified for every full-height column. One
            // exposed side is enough when an antialiased glyph touches the other;
            // do not split the block into shorter horizontal-run fragments.
            let exposed=0;for(let y=r.y;y<r.y+r.h;y++)if(Math.max(Math.abs(r.ink-gray[y*w+r.x-1]),Math.abs(r.ink-gray[y*w+r.x+r.w]))>65)exposed++;
            if(exposed>=r.h*.8)rectangles.push({...r,x:r.x+origin.x,y:r.y+origin.y,kind:'block'});
        };
        for(let x=4;x<w-4;x++){
            const runs=new Map(),blocks=new Map();let start=0,ink=gray[x];
            for(let y=1;y<=h;y++)if(y===h||Math.abs(gray[y*w+x]-ink)>24){
                const height=y-start;
                if(start>0&&y<h&&height>=8&&height<=48){
                    let caps=0;for(const yy of [start,start+1,y-2,y-1]){
                        const p=yy*w+x;if(Math.abs(ink-gray[p-4])>65&&Math.abs(ink-gray[p+4])>65)caps++;
                    }
                    if(caps>=2){
                        const key=start+':'+height,prior=previousRuns.get(key);
                        if(prior&&Math.abs(prior.ink-ink)<=24){prior.w++;runs.set(key,prior);previousRuns.delete(key);}
                        else runs.set(key,{x:x+origin.x,y:start+origin.y,w:1,h:height,ink,kind:'bar'});
                    }
                    if(height<=40&&Math.abs(ink-gray[(start-1)*w+x])>65&&Math.abs(ink-gray[y*w+x])>65){
                        const key=start+':'+height,prior=previousBlocks.get(key);
                        if(prior&&Math.abs(prior.ink-ink)<=24){prior.w++;blocks.set(key,prior);previousBlocks.delete(key);}
                        else blocks.set(key,{x,y:start,w:1,h:height,ink});
                    }
                }
                start=y;ink=gray[y*w+x];
            }
            for(const bar of previousRuns.values())finish(bar);
            for(const r of previousBlocks.values())finishBlock(r);
            // Count only completed narrow candidates, not discarded wide background
            // strokes. A column has at most h/8 active runs; work stays bounded.
            if(found.length+rectangles.length>256)return [];
            previousRuns=runs;previousBlocks=blocks;
        }
        for(const bar of previousRuns.values())finish(bar);
        for(const r of previousBlocks.values())finishBlock(r);
        if(found.length+rectangles.length>256)return [];
        // Short underlines require horizontal extraction. Solid shapes still
        // need unique temporal movement; shape alone never selects a target.
        let rows=new Map();
        const finishRect=r=>{
            const kind=this.shape(r.w,r.h);
            if(kind!=='underline'||r.y<=0||r.y+r.h>=h)return;
            let caps=0;for(let x=r.x;x<r.x+r.w;x++){
                if(Math.abs(r.ink-gray[(r.y-1)*w+x])>65)caps++;
                if(Math.abs(r.ink-gray[(r.y+r.h)*w+x])>65)caps++;
            }
            if(caps>=r.w*1.8)rectangles.push({...r,x:r.x+origin.x,y:r.y+origin.y,kind});
        };
        for(let y=0;y<h;y++){
            const next=new Map();let start=0,ink=gray[y*w];
            for(let x=1;x<=w;x++)if(x===w||Math.abs(gray[y*w+x]-ink)>24){
                const width=x-start;
                if(start>0&&x<w&&width>=4&&width<=28&&Math.abs(ink-gray[y*w+start-1])>65&&Math.abs(ink-gray[y*w+x])>65){
                    const key=start+':'+width,prior=rows.get(key);
                    if(prior&&Math.abs(prior.ink-ink)<=24){prior.h++;next.set(key,prior);rows.delete(key);}
                    else next.set(key,{x:start,y,w:width,h:1,ink});
                }
                start=x;ink=gray[y*w+x];
            }
            for(const r of rows.values())finishRect(r);
            if(rectangles.length+found.length>256)return [];
            rows=next;
        }
        for(const r of rows.values())finishRect(r);
        if(rectangles.length+found.length>256)return [];
        // A medium-width rectangle can also expose a thin central bar. Keep one
        // complete candidate, otherwise the same pixels become false ambiguity.
        return found.filter(b=>!rectangles.some(r=>b.x>=r.x&&b.y===r.y&&b.x+b.w<=r.x+r.w&&b.h===r.h)).concat(rectangles);
    }
    scrollingStroke(gray,diff,w,h,origin,bars,now){
        // A horizontally scrolling field can keep the caret stationary while all
        // text moves. Require unique local pixel translation on BOTH newly drawn
        // and erased ink, around one persistent full stroke. No text/font model,
        // direction preference or application reference enters this calculation.
        const sameScrollStroke=(a,b)=>Math.abs(a.x-b.x)<=1&&Math.abs(a.y-b.y)<=1&&a.h===b.h&&a.w===b.w&&Math.abs(a.ink-b.ink)<=24;
        const priorScroll=this.scroll&&now-this.scroll.at<700?this.scroll:null;
        const stable=bars.filter(b=>this.previousBars.some(a=>sameScrollStroke(a,b))||priorScroll&&sameScrollStroke(priorScroll.bar,b));
        const candidates=[];let evaluated=0;
        for(const b of stable){
            const drawn=[],erased=[],bx=b.x-origin.x,by=b.y-origin.y;
            for(let y=Math.max(1,by+2);y<Math.min(h-1,by+b.h-2);y+=2)for(let x=Math.max(33,bx-72);x<Math.min(w-33,bx+72);x+=2){
                if(Math.abs(x-bx)<6)continue;const p=y*w+x;if(!diff[p])continue;
                if(Math.abs(gray[p]-b.ink)<=24&&drawn.length<128)drawn.push(p);
                if(Math.abs(this.previous[p]-b.ink)<=24&&erased.length<128)erased.push(p);
            }
            if(drawn.length<12||erased.length<12)continue;
            // Static text elsewhere must not consume the translation budget.
            // Refuse an over-budget field rather than choose a truncated winner.
            if(++evaluated>16){this.scroll=null;return null;}
            const scores=[];
            for(let dx=-32;dx<=32;dx++)if(dx){
                const a=drawn.reduce((n,p)=>n+(Math.abs(gray[p]-this.previous[p-dx])<=24),0)/drawn.length;
                const z=erased.reduce((n,p)=>n+(Math.abs(gray[p]-this.previous[p-dx])<=24),0)/erased.length;
                scores.push({dx,score:Math.min(a,z)});
            }
            scores.sort((a,b)=>b.score-a.score);
            if(scores[0].score>=.85&&scores[0].score-scores[1].score>=.12)candidates.push(b);
        }
        if(candidates.length!==1){
            // A quiet/uncertain frame is not another confirming observation. It
            // may bridge a brief blink of the SAME stroke. Reappearance alone does
            // not increment hits: a second unique text translation is still required.
            // Competing candidates or changed overlapping geometry cancel it.
            const prior=this.scroll;
            const conflict=prior&&bars.some(b=>b.h>=prior.bar.h-1&&b.x<prior.bar.x+prior.bar.w&&b.x+b.w>prior.bar.x&&b.y<prior.bar.y+prior.bar.h&&b.y+b.h>prior.bar.y&&!sameScrollStroke(b,prior.bar));
            if(candidates.length>1||!prior||now-prior.at>700||conflict)this.scroll=null;
            return null;
        }
        const b=candidates[0],prior=this.scroll,same=prior&&now-prior.at<700&&Math.abs(prior.bar.x-b.x)<=1&&Math.abs(prior.bar.y-b.y)<=1&&prior.bar.h===b.h;
        this.scroll={bar:b,hits:same?prior.hits+1:1,at:now};
        return this.scroll.hits>=2?b:null;
    }
    sample(image,origin,now) {
        const {width:w,height:h,data}=image,n=w*h;
        if(n>768*384||!w||!h){this.reset();this.state='unavailable';return null;}
        const gray=new Uint8Array(n);for(let p=0,i=0;p<n;p++,i+=4)gray[p]=(data[i]*77+data[i+1]*150+data[i+2]*29)>>8;
        if(!this.previous){this.previous=gray;this.previousBars=this.bars(gray,w,h,origin);this.ox=origin.x;this.oy=origin.y;this.pw=w;this.ph=h;return null;}
        if(this.pw!==w||this.ph!==h||this.ox!==origin.x||this.oy!==origin.y){
            // Rebase only pixels observed in BOTH regions. Newly exposed pixels
            // have no temporal evidence; a moving ROI must never invent a blink.
            const prior=new Uint8Array(gray),x0=Math.max(origin.x,this.ox),y0=Math.max(origin.y,this.oy),x1=Math.min(origin.x+w,this.ox+this.pw),y1=Math.min(origin.y+h,this.oy+this.ph);
            if(x1<=x0||y1<=y0){this.reset();return this.sample(image,origin,now);}
            for(let y=y0;y<y1;y++)prior.set(this.previous.subarray((y-this.oy)*this.pw+x0-this.ox,(y-this.oy)*this.pw+x1-this.ox),(y-origin.y)*w+x0-origin.x);
            const inside=b=>b.x>=x0+4&&b.y>=y0&&b.x+b.w<=x1-4&&b.y+b.h<=y1;
            this.previousBars=this.previousBars.filter(inside);this.hypotheses=this.hypotheses.filter(inside);
            this.previous=prior;this.ox=origin.x;this.oy=origin.y;this.pw=w;this.ph=h;
        }
        const diff=new Uint8Array(n);let changed=0;
        for(let i=0;i<n;i++)if(Math.abs(gray[i]-this.previous[i])>=35){diff[i]=1;changed++;}
        const components=[];
        if(changed>0&&changed<Math.min(12000,n/4)) {
            // Flood fill is bounded by ROI and changed-pixel budget, never full-screen OCR.
            const queue=new Int32Array(changed);
            for(let i=0;i<n;i++)if(diff[i]===1){let head=0,tail=0,minX=i%w,maxX=minX,minY=(i/w)|0,maxY=minY;queue[tail++]=i;diff[i]=2;
                while(head<tail){const p=queue[head++],x=p%w,y=(p/w)|0;minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);
                    for(const q of [x>0?p-1:-1,x+1<w?p+1:-1,y>0?p-w:-1,y+1<h?p+w:-1])if(q>=0&&diff[q]===1){diff[q]=2;queue[tail++]=q;}
                }
                const cw=maxX-minX+1,ch=maxY-minY+1,kind=this.shape(cw,ch);
                if(kind&&tail/(cw*ch)>.7)components.push({x:minX+origin.x,y:minY+origin.y,w:cw,h:ch,kind});
                if(components.length>64)break;
            }
        }
        this.hypotheses=this.hypotheses.filter(v=>now-v.last<1600);
        for(const c of components){let v=this.hypotheses.find(v=>Math.abs(v.x-c.x)<=1&&Math.abs(v.y-c.y)<=1&&Math.abs(v.w-c.w)<=1&&Math.abs(v.h-c.h)<=1);
            // Repainting a similarly shaped glyph repeatedly is not a blink.
            // Require reversal between two coherent stroke/background levels.
            let from=0,to=0,lo=255,hi=0,oldLo=255,oldHi=0;
            for(let y=c.y-origin.y;y<c.y-origin.y+c.h;y++)for(let x=c.x-origin.x;x<c.x-origin.x+c.w;x++){
                const p=y*w+x,a=this.previous[p],b=gray[p];from+=a;to+=b;lo=Math.min(lo,b);hi=Math.max(hi,b);oldLo=Math.min(oldLo,a);oldHi=Math.max(oldHi,a);
            }
            if(hi-lo>32||oldHi-oldLo>32){if(v)v.hits=0;continue;}
            c.coherent=true;
            from/=c.w*c.h;to/=c.w*c.h;
            if(v){if(now-v.last>=140){
                if(Math.abs(v.from-to)<=24&&Math.abs(v.to-from)<=24)v.hits++;
                else {v.hits=1;v.first=now;}
                Object.assign(v,{from,to,last:now});
            }}else this.hypotheses.push({...c,from,to,first:now,last:now,hits:1});
        }
        const bars=this.bars(gray,w,h,origin);
        const geometry=(a,b)=>Math.abs(a.x-b.x)<=1&&Math.abs(a.y-b.y)<=1&&Math.abs(a.w-b.w)<=1&&Math.abs(a.h-b.h)<=1;
        const blinking=this.hypotheses.filter(v=>v.hits>=3&&now-v.first>=350&&now-v.last<900
            &&(components.some(c=>c.coherent&&geometry(c,v))||bars.some(b=>geometry(b,v))));
        let candidates=[];
        if(blinking.length===1)candidates=[blinking[0]];
        const old=this.target||(this.model&&now-this.lastSeen<3000?this.model:null);
        // Text commonly replaces the old caret's pixels. Compare complete stroke
        // geometry, not how much old ink was erased: a shorter glyph at the old
        // position is no longer that caret. Equal-height new stems remain ambiguous.
        const sameStroke=(a,b)=>Math.abs(a.x-b.x)<=1&&Math.abs(a.y-b.y)<=1&&Math.abs(a.h-b.h)<=1&&Math.abs(a.w-b.w)<=1&&Math.abs(a.ink-b.ink)<=24;
        const removed=this.previousBars.filter(a=>!bars.some(b=>sameStroke(a,b)));
        const appeared=bars.filter(b=>!this.previousBars.some(a=>sameStroke(a,b)));
        const links=[];
        linkSearch:for(const a of removed)for(const b of appeared){
            if(Math.abs(a.h-b.h)<=1&&Math.abs(a.w-b.w)<=1&&Math.abs(a.ink-b.ink)<=24&&Math.abs(a.x-b.x)<600&&Math.abs(a.y-b.y)<100)links.push({a,b});
            if(links.length>1)break linkSearch; // Only uniqueness matters.
        }
        let moving=null;
        if(links.length===1){const {a,b}=links[0];
            const same=p=>p&&Math.abs(p.x-a.x)<=1&&Math.abs(p.y-a.y)<=1&&Math.abs(p.h-a.h)<=1;
            const hits=same(this.motion?.bar)?this.motion.hits+1:1;
            this.motion={bar:b,hits,at:now};
            // Initial acquisition needs two successive actual disappear/appear
            // transitions. An established bar can use one. No direction preference,
            // character count or choosing between equal-height new stems.
            // Once a target is owned, an unrelated moving stroke must not take
            // ownership merely by making two transitions elsewhere in the ROI.
            const hint=this.resumeModel;
            const revalidated=hint&&Math.abs(hint.x-a.x)<=2&&Math.abs(hint.y-a.y)<=2&&Math.abs(hint.h-a.h)<=1&&Math.abs(hint.w-a.w)<=1&&Math.abs(hint.ink-a.ink)<=24&&hint.kind===a.kind;
            if(old?same(old):hits>=2||revalidated)moving=b;
        }else if(links.length>1||!this.motion||now-this.motion.at>700)this.motion=null;
        if(!old&&!moving)moving=this.scrollingStroke(gray,diff,w,h,origin,bars,now);
        let visibleBar=false;
        if(moving){candidates=[moving];visibleBar=true;}
        else if(old&&old.kind!=='bar'&&this.model){
            // A solid rectangle may remain visible during a neighbouring repaint.
            // Only the exact established shape can bridge this frame; a different
            // rectangle must prove its movement through the temporal path above.
            const same=bars.filter(b=>sameStroke(b,this.model));
            if(same.length===1){candidates=same;visibleBar=true;}
        }
        else if(old?.kind==='bar'&&this.model){
            // Find a full-height, high-contrast bar that actually changed or remains at the
            // confirmed location. No character counts, mouse images or hidden fixture hints.
            const bars=[],th=this.model.h;
            for(let x=3;x<w-3;x++){let start=-1;
                for(let y=0;y<=h;y++){
                    // A neighboring glyph often touches one side of the caret. Require
                    // the learned solid ink and full height, with contrast on EITHER
                    // side. Requiring two empty sides fragmented real typed carets.
                    const p=y*w+x,v=gray[p],bar=y<h&&Math.abs(v-this.model.ink)<=24&&(Math.abs(v-gray[p-3])>65||Math.abs(v-gray[p+3])>65);
                    if(bar&&start<0)start=y;
                    if(!bar&&start>=0){const hh=y-start;if(Math.abs(hh-th)<=1){let delta=0;for(let yy=start;yy<y;yy++)if(diff[yy*w+x])delta++;
                        const px=x+origin.x,py=start+origin.y;
                        if(delta>hh*.4||(Math.abs(px-old.x)<=3&&Math.abs(py-old.y)<=1))bars.push({x:px,y:py,w:1,h:hh,kind:'bar'});
                    }start=-1;}
                }
            }
            const merged=[];for(const b of bars){const prior=merged.find(v=>v.y===b.y&&Math.abs(v.x+v.w-b.x)<=1);if(prior)prior.w=b.x-prior.x+1;else merged.push(b);}
            const near=merged.filter(v=>v.w<=4&&Math.abs(v.y-old.y)<100&&Math.abs(v.x-old.x)<600);
            if(near.length===1){candidates=near;visibleBar=true;}
            else if(near.length>1){candidates=[];this.state='ambiguous';}
        }
        // A repaint that is neither the established blink nor a unique visible bar
        // invalidates old coordinates immediately. Do not label a stale click/caret
        // as tracking while waiting for another blink cycle to acquire a new target.
        const oldBlink=old&&components.some(c=>c.coherent&&Math.abs(c.x-old.x)<=1&&Math.abs(c.y-old.y)<=1&&Math.abs(c.w-old.w)<=1&&Math.abs(c.h-old.h)<=1);
        if(old&&changed&&!visibleBar&&!oldBlink){candidates=[];this.target=null;this.state='lost';this.hypotheses=[];}
        if(blinking.length>1){candidates=[];this.state='ambiguous';}
        if(candidates.length===1){
            const next=candidates[0];
            if(old&&(Math.abs(next.x-old.x)>2||Math.abs(next.y-old.y)>2))this.hypotheses=this.hypotheses.filter(v=>Math.abs(v.x-next.x)<2&&Math.abs(v.y-next.y)<2);
            this.target={...next};this.lastSeen=now;this.state='tracking';this.resumeModel=null;
            const x=Math.max(3,Math.min(w-4,Math.floor(next.x-origin.x+next.w/2))),y=Math.max(0,Math.min(h-1,Math.floor(next.y-origin.y+next.h/2))),p=y*w+x;
            const left=Math.max(0,Math.floor(next.x-origin.x)-1),right=Math.min(w-1,Math.ceil(next.x-origin.x+next.w));
            const top=Math.max(0,Math.floor(next.y-origin.y)-1),bottom=Math.min(h-1,Math.ceil(next.y-origin.y+next.h));
            const contrast=(a)=>Math.max(Math.abs(a[p]-a[y*w+left]),Math.abs(a[p]-a[y*w+right]),Math.abs(a[p]-a[top*w+x]),Math.abs(a[p]-a[bottom*w+x]));
            const ink=moving?moving.ink:visibleBar?this.model.ink:(contrast(gray)>contrast(this.previous)?gray[p]:this.previous[p]);
            this.model={...next,ink};
        }
        else if(now-this.lastSeen>1400){this.target=null;this.state=blinking.length>1?'ambiguous':'lost';}
        // During a broad repaint/scroll, old coordinates are not a confirmed moving caret.
        if(changed>=12000&&!visibleBar){this.target=null;this.hypotheses=[];this.state='lost';}
        this.visibleEvidence=!!this.target&&bars.some(b=>Math.abs(b.x-this.target.x)<=1&&Math.abs(b.y-this.target.y)<=1&&Math.abs(b.h-this.target.h)<=1);
        this.previousBars=bars;this.previous=gray;return this.target;
    }
}
/* Compose a small ROI of visible layers, including clipping, transforms and alpha.
 * The local mouse cursor is a separate sibling and is deliberately excluded. */
GuacCaret.capture=function(display,roi,canvas) {
    const root=display.getDefaultLayer();
    if(root.alpha===255&&!(root.x||root.y)&&!Object.keys(root.children).length
        &&root.matrix.every((v,i)=>v===[1,0,0,1,0,0][i])
        &&roi.x>=0&&roi.y>=0&&roi.x+roi.w<=root.width&&roi.y+roi.h<=root.height){
        // Read only a cropped copy, never the renderer's large backing surface.
        // Direct getImageData on that canvas synchronizes expensive GPU work and
        // can change its acceleration behavior. Keep the official renderer intact
        // and give this small, private surface the readback hint at creation.
        if(canvas.width!==roi.w)canvas.width=roi.w;
        if(canvas.height!==roi.h)canvas.height=roi.h;
        const ctx=canvas.getContext('2d',{willReadFrequently:true});
        ctx.save();ctx.globalCompositeOperation='copy';
        try{ctx.drawImage(root.getCanvas(),roi.x,roi.y,roi.w,roi.h,0,0,roi.w,roi.h);}
        finally{ctx.restore();}
        return ctx.getImageData(0,0,roi.w,roi.h);
    }
    if(canvas.width!==roi.w)canvas.width=roi.w;
    if(canvas.height!==roi.h)canvas.height=roi.h;
    const ctx=canvas.getContext('2d',{willReadFrequently:true});ctx.clearRect(0,0,roi.w,roi.h);ctx.save();ctx.translate(-roi.x,-roi.y);
    let count=0;
    function draw(layer,depth){
        if(++count>64||depth>16)throw Error('Layer budget');
        if(!layer.width||!layer.height||!layer.alpha)return;
        // CSS group opacity needs an intermediate group surface. Refuse this rare
        // composition instead of analyzing pixels that differ from the visible image.
        if(layer.alpha!==255&&Object.keys(layer.children).length)throw Error('Translucent group');
        ctx.save();ctx.translate(layer.x||0,layer.y||0);ctx.transform(...layer.matrix);ctx.globalAlpha*=layer.alpha/255;
        ctx.beginPath();ctx.rect(0,0,layer.width,layer.height);ctx.clip();ctx.drawImage(layer.getCanvas(),0,0);
        const children=Object.values(layer.children).sort((a,b)=>a.z-b.z||((a.getElement().compareDocumentPosition(b.getElement())&4)?-1:1));
        children.forEach(c=>draw(c,depth+1));ctx.restore();
    }
    try{draw(root,0);}finally{ctx.restore();}
    return ctx.getImageData(0,0,roi.w,roi.h);
};
globalThis.GuacCaret=GuacCaret;
if(typeof module!=='undefined')module.exports=GuacCaret;
