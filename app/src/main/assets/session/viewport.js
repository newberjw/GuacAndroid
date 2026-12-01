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
        if(changed&&this.typingTarget)this.follow(this.typingTarget.x,this.typingTarget.y);
    }
    view(mode) { if(!['fit','fill','actual'].includes(mode))return; this.mode=mode; this.typingTarget=null; this.panned=false; this.resize(this.w,this.h,this.vw,this.vh,this.dpr); }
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
        this.typingTarget=null;
        const point=this.remote(x,y,false); this.mode='custom';
        this.scale=Math.max(.05,Math.min(8,this.scale*this.dpr*factor))/this.dpr;
        this.x=x-point.x*this.scale;this.y=y-point.y*this.scale;this.clamp();
    }
    typing(point) {this.typingTarget=point?{...point}:null;if(point)this.follow(point.x,point.y);}
    pan(dx,dy) {this.typingTarget=null;this.panned=true;this.x+=dx;this.y+=dy;this.clamp();}
    follow(x,y) {
        const margin=Math.min(24,this.vw/8,this.vh/8), px=this.x+x*this.scale, py=this.y+y*this.scale;
        if(px<margin)this.x+=margin-px;else if(px>this.vw-margin)this.x+=this.vw-margin-px;
        if(py<margin)this.y+=margin-py;else if(py>this.vh-margin)this.y+=this.vh-margin-py;
        this.clamp();
    }
}
globalThis.GuacViewport=GuacViewport;
if(typeof module!=='undefined')module.exports=GuacViewport;
