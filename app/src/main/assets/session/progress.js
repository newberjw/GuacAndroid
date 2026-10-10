/* UI readiness, not remote OS login detection. Apache still owns protocol/rendering. */
(function(root) {
    'use strict';
    class GuacProgress {
        constructor(publish, timeout, schedule=(fn,ms)=>setTimeout(fn,ms), cancel=id=>clearTimeout(id)) {
            this.publish=publish;this.timeout=timeout;this.schedule=schedule;this.cancel=cancel;
            this.epoch=0;this.protocol=false;this.rendered=false;this.required=false;this.terminal=false;this.timer=null;
        }
        clear(){if(this.timer!==null)this.cancel(this.timer);this.timer=null;}
        wait(message='') {
            if(this.terminal)return;
            this.clear();this.epoch++;this.rendered=false;this.required=false;
            this.publish('waiting',message);
            this.timer=this.schedule(()=>{this.fail('The remote session did not become ready in time. Reconnect explicitly.');this.timeout();},45000);
        }
        state(state) {
            if(this.terminal)return;
            if(state===1){this.wait();return;}
            if(state===3){this.protocol=true;return;}
            if(state>=4){this.clear();this.epoch++;this.terminal=true;this.publish('disconnected');}
        }
        credentials(){if(this.terminal)return;this.clear();this.epoch++;this.required=true;this.rendered=false;this.publish('credentials','Remote sign-in is required.');}
        frame(ticket,width,height) {
            if(this.terminal || this.required || ticket!==this.epoch || !this.protocol || width<=0 || height<=0)return;
            if(this.rendered)return;this.clear();this.rendered=true;this.publish('connected');
        }
        unstable(){if(!this.terminal)this.publish('unstable','Waiting for the network…');}
        recovered(){if(!this.terminal && this.rendered && !this.required)this.publish('connected');}
        fail(message,code=0){if(this.terminal)return;this.clear();this.epoch++;this.terminal=true;this.publish('error',message,code);}
    }
    root.GuacProgress=GuacProgress;
})(typeof window==='undefined'?globalThis:window);
