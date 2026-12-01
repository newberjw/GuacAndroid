/* Coordinates toolbar modifiers with physical/IME keys without duplicate down/up events. */
'use strict';
class GuacKeys {
    constructor(send,changed) {this.send=send;this.changed=changed;this.toolbar=new Set();this.physical=new Set();this.mode='sticky';}
    notify() {this.changed([...new Set([...this.toolbar,...this.physical].filter(k=>this.isModifier(k)))]);}
    isModifier(key) {return [0xFFE1,0xFFE2,0xFFE3,0xFFE4,0xFFE9,0xFFEA,0xFFEB,0xFFEC].includes(key);}
    toggle(key) {
        if(!this.isModifier(key))return;
        if(this.toolbar.delete(key)) {if(!this.physical.has(key))this.send(0,key);}
        else {if(!this.physical.has(key))this.send(1,key);this.toolbar.add(key);}
        this.notify();
    }
    down(key) {if(this.physical.has(key))return; if(!this.toolbar.has(key))this.send(1,key);this.physical.add(key);if(this.isModifier(key))this.notify();}
    up(key) {
        if(!this.physical.delete(key))return;
        if(!this.toolbar.has(key))this.send(0,key);
        if(this.isModifier(key))this.notify();
        if(!this.isModifier(key)&&this.mode==='oneshot')this.clearToolbar();
    }
    tap(key) {if(this.physical.has(key)||this.toolbar.has(key))return;this.down(key);this.up(key);}
    modifierTap(key) {if(this.toolbar.has(key))this.toggle(key);else if(this.isModifier(key))this.tap(key);}
    shortcut(keys) {
        // Never release/re-press a user's physical key or silently alter a latched chord.
        if(this.toolbar.size||this.physical.size)return false;
        keys.forEach(k=>this.down(k));[...keys].reverse().forEach(k=>this.up(k));return true;
    }
    clearToolbar() {this.toolbar.forEach(k=>{if(!this.physical.has(k))this.send(0,k);});this.toolbar.clear();this.notify();}
    release() {new Set([...this.toolbar,...this.physical]).forEach(k=>this.send(0,k));this.toolbar.clear();this.physical.clear();this.notify();}
    policy(mode) {this.release();this.mode=mode==='sticky'?'sticky':'oneshot';}
}
globalThis.GuacKeys=GuacKeys;
if(typeof module!=='undefined')module.exports=GuacKeys;
