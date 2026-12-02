/* Experimental pixel-only caret hypothesis detector. Never reads text or exports pixels.
 * Repeated blink geometry is evidence, not proof: a matching animation is indistinguishable.
 * Keep disabled by default. Sampling and both grayscale frames remain in memory only. */
'use strict';
class GuacCaret {
    constructor(){this.reset();}
    reset(){this.previous=null;this.hypotheses=[];this.target=null;this.model=null;this.lastSeen=0;this.state='searching';}
    shape(w,h){return w<=4&&h>=8&&h<=48?'bar':w>=4&&w<=28&&h>=8&&h<=40&&w/h<=1.5?'block':w>=4&&w<=28&&h<=3?'underline':null;}
    sample(image,origin,now) {
        const {width:w,height:h,data}=image,n=w*h;
        if(n>768*384||!w||!h){this.reset();this.state='unavailable';return null;}
        const gray=new Uint8Array(n);for(let p=0,i=0;p<n;p++,i+=4)gray[p]=(data[i]*77+data[i+1]*150+data[i+2]*29)>>8;
        if(!this.previous||this.previous.length!==n||this.ox!==origin.x||this.oy!==origin.y){this.previous=gray;this.ox=origin.x;this.oy=origin.y;return this.target;}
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
            if(v){if(now-v.last>=140){v.hits++;v.last=now;}}
            else this.hypotheses.push({...c,first:now,last:now,hits:1});
        }
        const blinking=this.hypotheses.filter(v=>v.hits>=3&&now-v.first>=350&&now-v.last<900);
        let candidates=[];
        if(blinking.length===1)candidates=[blinking[0]];
        const old=this.target||(this.model&&now-this.lastSeen<3000?this.model:null);
        let visibleBar=false;
        if(old?.kind==='bar'&&this.model){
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
        const oldBlink=old&&components.some(c=>Math.abs(c.x-old.x)<=1&&Math.abs(c.y-old.y)<=1&&Math.abs(c.w-old.w)<=1&&Math.abs(c.h-old.h)<=1);
        if(old&&changed&&!visibleBar&&!oldBlink){candidates=[];this.target=null;this.state='lost';this.hypotheses=[];}
        if(blinking.length>1){candidates=[];this.state='ambiguous';}
        if(candidates.length===1){
            const next=candidates[0];
            if(old&&(Math.abs(next.x-old.x)>2||Math.abs(next.y-old.y)>2))this.hypotheses=this.hypotheses.filter(v=>Math.abs(v.x-next.x)<2&&Math.abs(v.y-next.y)<2);
            this.target={...next};this.lastSeen=now;this.state='tracking';
            const x=Math.max(3,Math.min(w-4,Math.floor(next.x-origin.x+next.w/2))),y=Math.max(0,Math.min(h-1,Math.floor(next.y-origin.y+next.h/2))),p=y*w+x;
            const contrast=(a)=>Math.max(Math.abs(a[p]-a[p-3]),Math.abs(a[p]-a[p+3]));
            const ink=visibleBar?this.model.ink:(contrast(gray)>contrast(this.previous)?gray[p]:this.previous[p]);
            this.model={...next,ink};
        }
        else if(now-this.lastSeen>1400){this.target=null;this.state=blinking.length>1?'ambiguous':'lost';}
        // During a broad repaint/scroll, old coordinates are not a confirmed moving caret.
        if(changed>=12000&&!visibleBar){this.target=null;this.hypotheses=[];this.state='lost';}
        this.previous=gray;return this.target;
    }
}
/* Compose a small ROI of visible layers, including clipping, transforms and alpha.
 * The local mouse cursor is a separate sibling and is deliberately excluded. */
GuacCaret.capture=function(display,roi,canvas) {
    canvas.width=roi.w;canvas.height=roi.h;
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
    try{draw(display.getDefaultLayer(),0);}finally{ctx.restore();}
    return ctx.getImageData(0,0,roi.w,roi.h);
};
globalThis.GuacCaret=GuacCaret;
if(typeof module!=='undefined')module.exports=GuacCaret;
