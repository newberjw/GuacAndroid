/* Local viewing geometry only. All coordinates here are CSS pixels, except remote coordinates. */
'use strict';
class GuacViewport {
    constructor() { this.mode='fit'; this.w=0; this.h=0; this.vw=0; this.vh=0; this.dpr=1; this.scale=1; this.x=0; this.y=0; this.safety={left:0,top:0,right:0,bottom:0}; this.panned=false; }
    safe(left,top,right,bottom) {
        this.safety={left,top,right,bottom};
        // Insets protect reachability, not layout: no canvas shrink or remote resize.
        this.clamp();
    }
    clamp() {
        if(this.typingSession&&this.typingPoint&&!this.typingManual){
            this.x=Math.max(this.vw/2-this.w*this.scale,Math.min(this.vw/2,this.x));
            this.y=Math.max(this.vh/2-this.h*this.scale,Math.min(this.vh/2,this.y));return;
        }
        const s=this.panned?this.safety:{left:0,top:0,right:0,bottom:0};
        const axis=(offset,size,available,before,after)=>{
            before=Math.min(available/3,Math.max(0,before));after=Math.min(available/3,Math.max(0,after));
            return size<=available-before-after ? (available-size)/2 : Math.max(available-after-size,Math.min(before,offset));
        };
        this.x=axis(this.x,this.w*this.scale,this.vw,s.left,s.right);this.y=axis(this.y,this.h*this.scale,this.vh,s.top,s.bottom);
    }
    resize(w,h,vw,vh,dpr) {
        const changed=w!==this.w||h!==this.h||vw!==this.vw||vh!==this.vh||dpr!==this.dpr;
        const center=this.remote(this.vw/2,this.vh/2,false);
        const nx=this.w ? center.x/this.w : .5, ny=this.h ? center.y/this.h : .5;
        const physical=this.scale*this.dpr;
        Object.assign(this,{w,h,vw,vh,dpr});
        if(!w||!h||!vw||!vh)return;
        // Safety overscroll makes cutout/gesture edges reachable during deliberate pan.
        // Do not carry its empty margins into a new desktop or viewport geometry.
        // Identical layout notifications (including overlays) retain the exact view.
        if(changed)this.panned=false;
        this.scale=this.mode==='fit' ? Math.min(vw/w,vh/h) : this.mode==='fill' ? vh/h : this.mode==='actual' ? 1/dpr : physical/dpr;
        this.x=vw/2-nx*w*this.scale; this.y=vh/2-ny*h*this.scale; this.clamp();
    }
    view(mode) { if(!['fit','fill','actual'].includes(mode))return; this.suspendTyping();this.mode=mode; this.panned=false; this.resize(this.w,this.h,this.vw,this.vh,this.dpr); }
    remote(x,y,clamped=true) {
        const rx=(x-this.x)/this.scale, ry=(y-this.y)/this.scale;
        return {x:clamped?Math.max(0,Math.min(this.w-1,rx)):rx,y:clamped?Math.max(0,Math.min(this.h-1,ry)):ry};
    }
    relative(pointer,x,y,speed=1) {
        speed=Number.isFinite(speed)?Math.max(.5,Math.min(4,speed)):1;
        return {x:Math.max(0,Math.min(this.w-1,pointer.x+(x/this.scale-pointer.x)*speed)),
            y:Math.max(0,Math.min(this.h-1,pointer.y+(y/this.scale-pointer.y)*speed))};
    }
    contains(x,y) {const p=this.remote(x,y,false);return p.x>=0&&p.y>=0&&p.x<this.w&&p.y<this.h;}
    zoom(factor,x=this.vw/2,y=this.vh/2) {
        this.suspendTyping();
        const point=this.remote(x,y,false); this.mode='custom';
        this.scale=Math.max(.05,Math.min(8,this.scale*this.dpr*factor))/this.dpr;
        this.x=x-point.x*this.scale;this.y=y-point.y*this.scale;this.clamp();
    }
    beginTyping(){
        if(!this.typingSession){const c=this.remote(this.vw/2,this.vh/2,false);this.typingSession={mode:this.mode,physical:this.scale*this.dpr,nx:c.x/this.w,ny:c.y/this.h};this.typingAdjusted=false;}
        this.typingManual=false;
    }
    centerTyping(point,height=18,magnify=false){
        if(!this.typingSession||this.typingManual||!point)return;
        this.typingPoint={x:Math.max(0,Math.min(this.w,point.x)),y:Math.max(0,Math.min(this.h,point.y))};
        if(magnify)this.scale=Math.max(this.scale,this.typingSession.physical/this.dpr,Math.min(8/this.dpr,24/Math.max(8,height)));
        this.mode='custom';this.x=this.vw/2-this.typingPoint.x*this.scale;this.y=this.vh/2-this.typingPoint.y*this.scale;this.clamp();
    }
    suspendTyping(){if(this.typingSession){this.typingManual=true;this.typingAdjusted=true;}this.typingPoint=null;}
    endTyping(restore=true){
        const saved=this.typingSession,manual=this.typingAdjusted;this.typingSession=null;this.typingPoint=null;this.typingManual=false;this.typingAdjusted=false;
        if(restore&&saved&&!manual){this.mode=saved.mode;this.scale=saved.mode==='fit'?Math.min(this.vw/this.w,this.vh/this.h):saved.mode==='fill'?this.vh/this.h:saved.mode==='actual'?1/this.dpr:saved.physical/this.dpr;this.x=this.vw/2-saved.nx*this.w*this.scale;this.y=this.vh/2-saved.ny*this.h*this.scale;}
        this.panned=false;this.clamp();
    }
    pan(dx,dy) {this.suspendTyping();this.panned=true;this.x+=dx;this.y+=dy;this.clamp();}
    follow(x,y) {
        const margin=Math.min(24,this.vw/8,this.vh/8), px=this.x+x*this.scale, py=this.y+y*this.scale;
        if(px<margin)this.x+=margin-px;else if(px>this.vw-margin)this.x+=this.vw-margin-px;
        if(py<margin)this.y+=margin-py;else if(py>this.vh-margin)this.y+=this.vh-margin-py;
        this.clamp();
    }
}
globalThis.GuacViewport=GuacViewport;
if(typeof module!=='undefined')module.exports=GuacViewport;
