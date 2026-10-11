/* Guacamole wheel events remain discrete. Accumulate CSS-pixel motion and pace output. */
(function(root){
'use strict';
class GuacScroll {
    constructor(wheel,clock=()=>performance.now(),schedule=(f,ms)=>setTimeout(f,ms),cancel=id=>clearTimeout(id)) {
        this.wheel=wheel;this.clock=clock;this.schedule=schedule;this.clearTimer=cancel;this.speed=1;this.timer=null;this.cancel();
    }
    sensitivity(value){this.cancel();this.speed=Number.isFinite(value)?Math.max(.25,Math.min(3,value)):1;}
    cancel(){if(this.timer!==null)this.clearTimer(this.timer);this.timer=null;this.pending=0;this.velocity=0;this.travel=0;this.active=false;this.until=0;this.last=0;this.emitted=-Infinity;}
    begin(){this.cancel();this.active=true;this.last=this.clock();}
    move(delta){
        if(!this.active||!Number.isFinite(delta))return;
        const now=this.clock(),dt=Math.max(8,Math.min(80,now-this.last));this.last=now;
        if(delta*this.pending<0)this.pending=0;
        this.velocity=.55*this.velocity+.45*Math.max(-1.5,Math.min(1.5,delta*this.speed/dt));
        this.travel+=Math.abs(delta);this.pending=Math.max(-128,Math.min(128,this.pending+delta*this.speed));this.queue();
    }
    end(){
        if(!this.active)return;this.active=false;
        if(this.clock()-this.last<80 && this.travel>30 && Math.abs(this.velocity)>.3)this.until=this.clock()+220;
        else {this.velocity=0;this.until=this.clock()+160;}
        this.queue();
    }
    queue(){if(this.timer===null&&(Math.abs(this.pending)>=32||(!this.active&&this.until>this.clock())))this.timer=this.schedule(()=>this.tick(),40);}
    tick(){
        this.timer=null;const now=this.clock();
        if(!this.active && this.until>now){this.pending=Math.max(-128,Math.min(128,this.pending+this.velocity*40));this.velocity*=.62;}
        if(Math.abs(this.pending)>=32){const direction=Math.sign(this.pending);this.pending-=direction*32;this.wheel(direction);this.emitted=now;}
        if(!this.active && now>=this.until){this.pending=0;this.velocity=0;return;}
        this.queue();
    }
}
root.GuacScroll=GuacScroll;
})(typeof window==='undefined'?globalThis:window);
