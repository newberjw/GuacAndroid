/* Bounded stock clipboard output. Stock VNC sends no ACKs; never promise application paste. */
'use strict';
class GuacClipboard {
    constructor(G,client,keys,ready,report) {Object.assign(this,{G,client,keys,ready,report});this.active=null;}
    cancel(message='Clipboard transfer cancelled; no paste shortcut sent.') {
        const a=this.active;if(!a)return;this.active=null;clearTimeout(a.timer);if(!a.ended)a.writer.sendEnd();this.report(message);
    }
    ack(index,code) {
        const a=this.active;if(!a||a.index!==index)return;
        // Observe late rejection too: Apache releases the output-stream callback at sendEnd().
        if(code>=0x100)this.cancel(`Remote clipboard rejected (status ${Number(code)}); no paste shortcut sent.`);
    }
    send(text,paste) {
        const shortcuts={'ctrl-v':[0xFFE3,0x76],'ctrl-shift-v':[0xFFE3,0xFFE1,0x76],'shift-insert':[0xFFE1,0xFF63]};
        if(!this.ready()){this.report('Clipboard unavailable while the remote session is inactive.');return;}
        if(typeof text!=='string'||text.length>65536){this.report('Clipboard text exceeds the 65,536-character limit.');return;}
        if(!text.length){this.report('Android clipboard text is empty; nothing pasted.');return;}
        if(paste&&!shortcuts[paste]){this.report('Choose a supported paste shortcut.');return;}
        if(paste&&(this.keys.toolbar.size||this.keys.physical.size)){this.report('Release held keys before pasting.');return;}
        if(this.active){this.report('A clipboard transfer is already in progress.');return;}
        const stream=this.client.createClipboardStream('text/plain'),writer=new this.G.ArrayBufferWriter(stream);
        const a=this.active={writer,index:stream.index,acks:0,ended:false,timer:null};
        writer.onack=status=>{if(this.active!==a)return;if(status.isError())this.cancel(`Remote clipboard rejected (status ${Number(status.code)}); no paste shortcut sent.`);else a.acks++;};
        this.report('Transferring clipboard text…');
        // At most 256 KiB total, split by Apache into <=6048-byte protocol blobs.
        // Do not wait per blob: stock VNC does not acknowledge clipboard data at all.
        writer.sendData(new TextEncoder().encode(text));
        a.timer=setTimeout(()=>{
            if(this.active!==a)return;
            if(!this.ready()){this.cancel();return;}
            writer.sendEnd();a.ended=true;
            // Preserve wire order (clipboard/end before keys) and allow known rejections
            // and remote clipboard processing to settle. This is not a delivery receipt.
            a.timer=setTimeout(()=>{
                if(this.active!==a)return;
                if(!this.ready()){this.cancel();return;}
                this.active=null;
                const sent=paste&&this.keys.shortcut(shortcuts[paste]);
                const receipt=a.acks?'Server acknowledged clipboard data.':'Server sent no clipboard acknowledgement.';
                this.report(paste?(sent?`${receipt} Paste shortcut sent; verify the focused application.`:`${receipt} Paste skipped because a key is held.`):`Clipboard submitted. ${receipt}`);
            },250);
        },500);
    }
}
globalThis.GuacClipboard=GuacClipboard;
if(typeof module!=='undefined')module.exports=GuacClipboard;
