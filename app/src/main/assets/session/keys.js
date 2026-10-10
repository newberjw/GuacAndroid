/* Coordinates toolbar modifiers with physical/IME keys without duplicate down/up events. */
'use strict';
class GuacKeys {
    constructor(send,changed) {this.send=send;this.changed=changed;this.toolbar=new Set();this.physical=new Set();this.mode='sticky';}
    notify() {this.changed([...this.toolbar]);}
    isModifier(key) {return [0xFFE1,0xFFE2,0xFFE3,0xFFE4,0xFFE9,0xFFEA,0xFFEB,0xFFEC].includes(key);}
    toggle(key) {
        if(!this.isModifier(key))return;
        if(this.toolbar.delete(key)) {if(!this.physical.has(key))this.send(0,key);}
        else {if(!this.physical.has(key))this.send(1,key);this.toolbar.add(key);}
        this.notify();
    }
    down(key) {if(this.physical.has(key))return; if(!this.toolbar.has(key))this.send(1,key);this.physical.add(key);}
    up(key) {
        if(!this.physical.delete(key))return;
        if(!this.toolbar.has(key))this.send(0,key);
        if(!this.isModifier(key)&&this.mode==='oneshot')this.clearToolbar();
    }
    tap(key) {this.down(key);this.up(key);}
    clearToolbar() {this.toolbar.forEach(k=>{if(!this.physical.has(k))this.send(0,k);});this.toolbar.clear();this.notify();}
    release() {new Set([...this.toolbar,...this.physical]).forEach(k=>this.send(0,k));this.toolbar.clear();this.physical.clear();this.notify();}
    policy(mode) {this.release();this.mode=mode==='sticky'?'sticky':'oneshot';}
}
globalThis.GuacKeys=GuacKeys;
if(typeof module!=='undefined')module.exports=GuacKeys;
