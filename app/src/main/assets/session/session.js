/* GuacAndroid glue. Official guacamole-1.6.0.js is bundled unchanged. */
'use strict';
(() => {
    const post = (type, data = {}) => GuacBridge.postMessage(JSON.stringify({type, ...data}));
    // Diagnostic metadata only. Never include exception messages, protocol data or input values.
    window.addEventListener('error', e => post('scriptWarning',{line:Number(e.lineno)||0,column:Number(e.colno)||0,
        source:e.filename?.endsWith('/session.js')?'glue':e.filename?.endsWith('/guacamole-1.6.0.js')?'guacamole':'other'}));
    window.addEventListener('unhandledrejection', () => post('scriptWarning',{line:0,column:0,source:'promise'}));
    let socket = null;
    // The only socket the bundled page can create is this session's native-owned tunnel.
    // No remote URL, token, credential, filesystem or generic HTTP method crosses the bridge.
    window.WebSocket = class {
        constructor(url, protocol) {
            if (url !== 'wss://guacandroid.invalid/tunnel?' || protocol !== 'guacamole' || socket)
                throw new Error('Invalid tunnel request');
            socket = this;
            const size = desiredSize();
            post('open', {...size, dpi:96,audio:audio.formats()});
        }
        send(data) { post('send', {data}); }
        close() { post('close'); }
    };
    window.transportEvent = (event) => {
        if (!socket) return;
        if (event.type === 'open') socket.onopen?.({});
        if (event.type === 'message') socket.onmessage?.({data:event.data});
        if (event.type === 'close' || event.type === 'error') {
            if (event.type === 'error') post('status', {state:'error', message:event.data});
            socket.onclose?.({code:event.code || 1006, reason:event.type === 'close' ? event.data : ''});
        }
    };
    const viewport = document.getElementById('viewport'), stage = document.getElementById('stage');
    const geometry=new GuacViewport();
    const tunnel = new Guacamole.WebSocketTunnel('wss://guacandroid.invalid/tunnel');
    const client = new Guacamole.Client(tunnel), display = client.getDisplay();
    const files=new GuacFiles(Guacamole,client,post);
    const audio=new GuacAudio(Guacamole,(state,counts)=>post('audio',{state,...counts}));
    client.onaudio=(stream,mime)=>audio.player(stream,mime);
    document.getElementById('screen').appendChild(display.getElement());
    let pointerSpeed=1, foreground=true, audioEnabled=true;
    let mode = 'trackpad', helper = null, mouse = null, plane = null;
    const keys=new GuacKeys((down,key)=>{if(inputReady()){if(down&&(key<0xFFE1||key>0xFFEE)&&key!==0xFE03&&key!==0xFF7E)typing.input();client.sendKeyEvent(down,key);}}, held=>post('modifiers',{held}));
    let dragging = false, activeInput = 0, connected = false, pointer = {x:0,y:0};
    let lastClick=null;
    const typing=new GuacTyping(geometry,display,paint,(state,experimental)=>post('typingStatus',{state,experimental}),()=>foreground&&inputReady());
    const inputMetrics={starts:0,moves:0,ends:0,cancels:0,forwarded:0,blocked:0,invalid:0,motionChanges:0,cursorUpdates:0,serverMouse:0,serverMouseMatches:0,lastBlock:'none'};
    // Observe only mouse-event counts, retaining Apache's sole protocol handler unchanged.
    const handleInstruction=tunnel.oninstruction;
    tunnel.oninstruction=(opcode,args)=>{
        if(opcode==='mouse') {
            inputMetrics.serverMouse++;
            if(Number(args[0])===Math.floor(pointer.x)&&Number(args[1])===Math.floor(pointer.y))inputMetrics.serverMouseMatches++;
        }
        handleInstruction?.(opcode,args);
        if(opcode==='ack')clipboard.ack(Number(args[0]),Number(args[2]));
    };
    // Explicit diagnostics only: states/counts, never coordinates, key values or credentials.
    window.inputDiagnostics=()=>{
        const r=plane?.getBoundingClientRect?.();
        return {...inputMetrics,mode,epoch:activeInput,ready:inputReady(),connected,rendered:progress.rendered,
            required:progress.required,terminal:progress.terminal,foreground,hidden:document.hidden===true,
            pointerFinite:Number.isFinite(pointer.x)&&Number.isFinite(pointer.y),
            cursorMatchesPointer:display.cursorX===Math.floor(pointer.x)&&display.cursorY===Math.floor(pointer.y),
            planeWidth:Math.round(r?.width||0),planeHeight:Math.round(r?.height||0),
            hit:!!plane&&document.elementFromPoint?.(geometry.vw/2,geometry.vh/2)===plane};
    };
    window.typingDiagnostics=()=>typing.debug?{state:typing.state,movements:(typing.movements||[]).map(m=>({...m}))}:null;
    let configuration = null, started = false, resizeTimer = null, resizeCheck = null, requested = null, required = [];
    const scrolling=new GuacScroll(direction=>{
        if(!inputReady()||!foreground)return;
        typing.navigation();
        const state=new Guacamole.Mouse.State(pointer.x,pointer.y,false,false,false,direction<0,direction>0);
        client.sendMouseState(state);state.up=state.down=false;client.sendMouseState(state);
    });
    function publish(state, message = '', code = 0) { post('status', {state, message, code}); }
    const progress=new GuacProgress(publish,()=>{release();client.disconnect();});
    // A transport/first sync can precede VNC authentication. No input or live size
    // requests may touch its remote display until an actual frame is available.
    function inputReady(){return connected && progress.rendered && !progress.required && !progress.terminal;}
    client.onsync=()=>{const ticket=progress.epoch;display.flush(()=>{
        const wasReady=progress.rendered;
        progress.frame(ticket,display.getWidth(),display.getHeight());
        typing.frame();
        if(!wasReady && progress.rendered)queueSize();
    });};
    client.onstatechange = state => {
        connected = state === 3;
        progress.state(state);
        if(connected) { audio.start(); queueSize(); } // CONNECTED does not answer a pending required/argv challenge.
        if(state >= 4) { typing.stop();files.cancel('Session ended; file transfer cancelled.');clipboard.cancel();audio.close();release(); required=[]; clearTimeout(resizeTimer); clearTimeout(resizeCheck); post('requiredDone'); }
    };
    function statusMessage(code) {
        const messages = {
            0x201:'Guacamole is busy.',
            0x202:'The upstream connection timed out.',
            0x203:'The upstream remote server reported an error.',
            0x204:'The requested connection was not found.',
            0x205:'The requested resource is already in use.',
            0x207:'The remote server could not be reached. Check that the saved target is running and reachable by guacd.',
            0x208:'The remote server is unavailable.',
            0x209:'Another session conflicted with this remote session.',
            0x20A:'The remote session timed out.',
            0x301:'Access was denied. Sign in again if authentication expired.',
            0x303:'The server forbids this operation. Check connection permissions and remote authentication.'
        };
        return (messages[code] || 'The Guacamole session ended with an error.') + ` (status ${code})`;
    }
    client.onerror = error => {release();progress.fail(statusMessage(error.code), error.code);};
    tunnel.onerror = error => {release();progress.fail(statusMessage(error.code), error.code);};
    tunnel.onstatechange = state => {
        if (state === Guacamole.Tunnel.State.UNSTABLE) progress.unstable();
        else if(state === Guacamole.Tunnel.State.OPEN && connected) progress.recovered();
        else if(state === Guacamole.Tunnel.State.CLOSED && !progress.terminal) {
            required=[];post('requiredDone');
            progress.fail(progress.rendered ? 'The remote tunnel closed. Reconnect explicitly.'
                : 'The remote tunnel closed before the desktop was ready. Reconnect explicitly.');
        }
    };
    client.onrequired = fields => {
        required = fields.slice(0,16);
        release(); progress.credentials();
        post('required', {fields:required});
    };
    function viewportSize() {
        // clientWidth/clientHeight round down at fractional Android density. Use the actual
        // CSS rectangle for both local geometry and requested physical remote resolution.
        const r=viewport.getBoundingClientRect();
        return {width:r.width ?? viewport.clientWidth,height:r.height ?? viewport.clientHeight};
    }
    function desiredSize() {
        const c=configuration || {automatic:true};
        const bounds=viewportSize();
        return {
            width:Math.round(Math.min(4096,Math.max(320,c.automatic ? bounds.width*devicePixelRatio : c.width))),
            height:Math.round(Math.min(4096,Math.max(240,c.automatic ? bounds.height*devicePixelRatio : c.height)))
        };
    }
    function sizeMatches() { return requested && Math.abs(display.getWidth()-requested.width)<=4 && Math.abs(display.getHeight()-requested.height)<=4; }
    function resolution(state) { if(requested) post('resolution', {...requested,automatic:configuration.automatic,state}); }
    function queueSize() {
        if(!foreground)return;
        clearTimeout(resizeTimer);
        resizeTimer=setTimeout(() => {
            if(!foreground || !configuration || !viewport.clientWidth || !viewport.clientHeight) return;
            if(!started) { started=true; client.connect(''); return; }
            if(!inputReady()) return;
            const next=desiredSize();
            if(requested && requested.width===next.width && requested.height===next.height) return;
            requested=next;
            client.sendSize(next.width,next.height);
            clearTimeout(resizeCheck);
            resolution(sizeMatches() ? 'applied' : 'waiting');
            resizeCheck=setTimeout(() => resolution(sizeMatches() ? 'applied' : 'unsupported'),5000);
        },350);
    }
    function release(releaseKeys = true, cancelScroll = true) {
        if(cancelScroll)scrolling.cancel();
        if (releaseKeys) keys.release();
        dragging = false;
        if (helper) ['left','middle','right','up','down'].forEach(b => helper.currentState[b] = false);
        if (mouse) ['left','middle','right','up','down'].forEach(b => mouse.currentState[b] = false);
        if(inputReady())client.sendMouseState(new Guacamole.Mouse.State(pointer.x,pointer.y,false,false,false,false,false));
        post(releaseKeys ? 'released' : 'pointerReleased');
    }
    function planeLayout() {
        if(!plane)return;
        // Direct touch covers only the image; trackpad/pan also work over letterboxing.
        const direct=mode==='direct', pan=mode==='pan';
        plane.style.left=(direct?geometry.x:pan?0:Math.min(0,geometry.x))+'px';
        plane.style.top=(direct?geometry.y:pan?0:Math.min(0,geometry.y))+'px';
        plane.style.width=(direct?geometry.w*geometry.scale:pan?geometry.vw:Math.max(geometry.vw,geometry.x+geometry.w*geometry.scale)-Math.min(0,geometry.x))+'px';
        plane.style.height=(direct?geometry.h*geometry.scale:pan?geometry.vh:Math.max(geometry.vh,geometry.y+geometry.h*geometry.scale)-Math.min(0,geometry.y))+'px';
    }
    function paint() {
        if(!geometry.w||!geometry.h)return;
        // CSS layout zoom avoids an oversized unscaled compositing layer on high-density
        // Android WebViews. Apache still owns every canvas/layer and protocol operation.
        // All input uses our explicit inverse geometry, not Display.getScale().
        display.scale(1);
        display.getElement().style.zoom=geometry.scale;
        // Local typing zoom must not reinterpret the touchpad's retained pointer at
        // its previous scale. This changes helper coordinates, never remote input.
        if(helper){helper.currentState.x=pointer.x*geometry.scale;helper.currentState.y=pointer.y*geometry.scale;}
        stage.style.width=(geometry.w*geometry.scale)+'px'; stage.style.height=(geometry.h*geometry.scale)+'px';
        stage.style.left=geometry.x+'px';stage.style.top=geometry.y+'px';
        planeLayout();
        post('geometry',{width:geometry.w,height:geometry.h,scale:geometry.scale*devicePixelRatio,view:geometry.mode,vw:geometry.vw,vh:geometry.vh,x:geometry.x,y:geometry.y,dpr:devicePixelRatio});
        publishBounds();
    }
    let previousBounds='';
    function publishBounds() {
        const rect=element=>{
            const r=element?.getBoundingClientRect?.();
            return r ? {x:r.x,y:r.y,width:r.width,height:r.height} : {};
        };
        const canvas=display.getDefaultLayer?.().getCanvas?.();
        const bounds={viewport:rect(viewport),display:rect(display.getElement()),canvas:rect(canvas),
            backingWidth:canvas?.width||0,backingHeight:canvas?.height||0,
            visualWidth:window.visualViewport?.width||0,visualHeight:window.visualViewport?.height||0,
            scrollX:window.scrollX||0,scrollY:window.scrollY||0};
        const serialized=JSON.stringify(bounds);
        if(serialized!==previousBounds){previousBounds=serialized;post('bounds',bounds);}
    }
    function inspectDisplay() {
        // Explicit debug action only. Export geometry and alpha coverage, never pixel colors.
        const layer=display.getDefaultLayer?.(),canvas=layer?.getCanvas?.();
        if(!canvas)return;
        const clips=[];let node=canvas.parentElement;
        while(node&&node!==viewport&&clips.length<6){const r=node.getBoundingClientRect();clips.push({width:r.width,height:r.height});node=node.parentElement;}
        const coverage=[];const height=Math.min(canvas.height,display.getHeight());
        try {
            for(const x of [0,Math.floor(display.getWidth()/2),display.getWidth()-1]) {
                const bytes=canvas.getContext('2d').getImageData(x,0,1,height).data;
                let last=-1,opaque=0;for(let y=0;y<height;y++){if(bytes[y*4+3])last=y;if(bytes[y*4+3]===255)opaque++;}
                coverage.push({last,opaque});
            }
        } catch(_) { /* Numeric unavailable status only. */ }
        post('paintCoverage',{height,coverage,clips,scaling:'layout-zoom'});
    }
    function setupInput(releaseKeys = true, continueScroll = false) {
        release(releaseKeys,!continueScroll);
        const epoch=++activeInput;
        plane?.remove(); helper=mouse=null;
        plane=document.createElement('div');plane.className='input-plane';viewport.appendChild(plane);planeLayout();
        typing.gesture(false);
        plane.addEventListener('touchstart',()=>typing.gesture(true),true);
        plane.addEventListener('touchend',e=>{if(!e.touches.length)typing.gesture(false);},true);
        plane.addEventListener('touchcancel',()=>typing.gesture(false),true);
        plane.addEventListener('mousedown',()=>typing.gesture(true),true);
        plane.addEventListener('mouseup',()=>typing.gesture(false),true);
        for(const [event,counter] of [['touchstart','starts'],['touchmove','moves'],['touchend','ends'],['touchcancel','cancels']])
            plane.addEventListener(event,()=>inputMetrics[counter]++,true);
        if(mode==='pan') {
            let gesture=null;
            const point=e=>{
                const r=viewport.getBoundingClientRect(),a=e.touches[0],b=e.touches[1];
                if(!a)return null;
                return {x:(b?(a.clientX+b.clientX)/2:a.clientX)-r.left,y:(b?(a.clientY+b.clientY)/2:a.clientY)-r.top,
                    distance:b?Math.hypot(a.clientX-b.clientX,a.clientY-b.clientY):0,count:e.touches.length};
            };
            plane.addEventListener('touchstart',e=>{e.preventDefault();gesture=point(e);});
            plane.addEventListener('touchmove',e=>{
                e.preventDefault();const next=point(e);
                if(next&&gesture&&next.count===gesture.count) {
                    if(next.distance&&gesture.distance)geometry.zoom(next.distance/gesture.distance,gesture.x,gesture.y);
                    geometry.pan(next.x-gesture.x,next.y-gesture.y);paint();
                }
                gesture=next;
            });
            plane.addEventListener('touchend',e=>{e.preventDefault();gesture=point(e);});
            plane.addEventListener('touchcancel',e=>{e.preventDefault();gesture=null;});
            return; // Pan/pinch cannot overlap the official helpers' remote scrolling/clicking.
        }
        // Apache retains tap/drag/right-click. Classify intent before its listeners,
        // suppress helper wheels, and use one paced accumulator for touch scrolling.
        // Thresholds are CSS pixels (Android dp), independent of remote zoom/density.
        let touchIntent=null, pinchStart=null, pinchLast=null, suppressTouchMouse=false;
        const touchPoint=e=>{
            const [a,b]=e.touches;if(!a||!b)return null;
            const r=viewport.getBoundingClientRect();
            return {x:(a.clientX+b.clientX)/2-r.left,y:(a.clientY+b.clientY)/2-r.top,
                distance:Math.hypot(a.clientX-b.clientX,a.clientY-b.clientY)};
        };
        if(mode==='trackpad'||mode==='direct') {
            plane.addEventListener('touchstart',e=>{
                scrolling.cancel();
                if(e.touches.length===2 && !touchIntent) {
                    touchIntent='pending';pinchStart=pinchLast=touchPoint(e);
                    if(mode==='trackpad') {
                        // Supported Apache settings, only for this two-thumb gesture.
                        // Keep single taps/double taps at their upstream timing.
                        release(false);helper.clickTimingThreshold=550;helper.clickMoveThreshold=12;
                    }
                }
                if(e.touches.length>2 && touchIntent)touchIntent='cancelled';
            },true);
            plane.addEventListener('touchmove',e=>{
                if(!touchIntent)return;
                suppressTouchMouse=touchIntent==='pending';
                if(e.touches.length!==2)return;
                const next=touchPoint(e);
                if(touchIntent==='pending') {
                    const span=Math.abs(next.distance-pinchStart.distance);
                    const travel=Math.hypot(next.x-pinchStart.x,next.y-pinchStart.y);
                    if(mode==='trackpad' && pinchStart.distance>0 && span>=Math.max(12,pinchStart.distance*.08) && span>travel*1.25) {
                        touchIntent='pinch';release(false); // Includes tap-drag and explicit drag lock.
                    }
                    else if(Math.abs(next.y-pinchStart.y)>=8 && (mode==='direct'||Math.abs(next.y-pinchStart.y)>span*.75)) {
                        touchIntent='scroll';release(false);scrolling.begin();
                    } // Latch until all fingers lift; jitter cannot turn scrolling into zoom.
                }
                suppressTouchMouse=touchIntent==='pending'||touchIntent==='pinch'||touchIntent==='scroll';
                if(touchIntent==='scroll'){scrolling.move(next.y-pinchLast.y);pinchLast=next;}
                if(touchIntent==='pinch') {
                    if(pinchLast.distance>0 && next.distance>0) {
                        geometry.zoom(next.distance/pinchLast.distance,pinchLast.x,pinchLast.y);
                        geometry.pan(next.x-pinchLast.x,next.y-pinchLast.y);paint();
                    }
                    pinchLast=next;
                }
            },true);
            plane.addEventListener('touchend',()=>{
                // An undecided short gesture is still Apache's two-finger right-click.
                suppressTouchMouse=touchIntent==='pinch'||touchIntent==='scroll'||touchIntent==='cancelled';
            },true);
        }
        helper=mode==='direct'?new Guacamole.Mouse.Touchscreen(plane):new Guacamole.Mouse.Touchpad(plane);
        helper.currentState.x=pointer.x*geometry.scale;helper.currentState.y=pointer.y*geometry.scale;
        mouse=new Guacamole.Mouse(plane);
        function forward(event,relative) {
            const block=epoch!==activeInput?'retired':!inputReady()?'not-ready':!foreground?'background':
                suppressTouchMouse||touchIntent==='pinch'||touchIntent==='scroll'||touchIntent==='cancelled'?'gesture':'none';
            if(block!=='none'){inputMetrics.blocked++;inputMetrics.lastBlock=block;return;}
            const state=event.state;
            // Apache Touchpad measures elapsed whole milliseconds. A same-tick move can
            // yield 0/0 (NaN) or 0*Infinity. Never let that poison our retained pointer.
            // Restore the helper in its own coordinate space; subsequent motion recovers.
            // Preserve button-up/down at the last valid point instead of losing a release.
            if(!Number.isFinite(state.x)||!Number.isFinite(state.y)) {
                inputMetrics.invalid++;
                state.x=pointer.x*geometry.scale+(relative||mode==='direct'?0:geometry.x-Math.min(0,geometry.x));
                state.y=pointer.y*geometry.scale+(relative||mode==='direct'?0:geometry.y-Math.min(0,geometry.y));
                if(event.type==='mousemove')return;
            }
            inputMetrics.forwarded++;
            const x=state.x+(relative||mode==='direct'?0:Math.min(0,geometry.x)-geometry.x);
            const y=state.y+(relative||mode==='direct'?0:Math.min(0,geometry.y)-geometry.y);
            const beforeX=Math.floor(pointer.x),beforeY=Math.floor(pointer.y);
            // Explicit remote coordinates: do not ask Client to scale them a second time.
            pointer=relative?geometry.relative(pointer,x,y,pointerSpeed):{x:Math.max(0,Math.min(geometry.w-1,x/geometry.scale)),y:Math.max(0,Math.min(geometry.h-1,y/geometry.scale))};
            if(relative){helper.currentState.x=pointer.x*geometry.scale;helper.currentState.y=pointer.y*geometry.scale;}
            const moved=Math.floor(pointer.x)!==beforeX||Math.floor(pointer.y)!==beforeY;
            if(moved){inputMetrics.motionChanges++;typing.navigation();}
            if(state.up||state.down)typing.navigation();
            if(event.type==='mousedown'&&state.left){lastClick={...pointer};typing.click(lastClick);}
            client.sendMouseState(new Guacamole.Mouse.State(pointer.x,pointer.y,state.left||dragging,state.middle,state.right,state.up,state.down));
            if(moved&&display.cursorX===Math.floor(pointer.x)&&display.cursorY===Math.floor(pointer.y))inputMetrics.cursorUpdates++;
            display.showCursor(true);
            if(relative&&moved){geometry.follow(pointer.x,pointer.y);paint();}
        }
        helper.onEach(['mousedown','mousemove','mouseup'],e=>{if(!e.state.up&&!e.state.down)forward(e,mode==='trackpad');});
        mouse.onEach(['mousedown','mousemove','mouseup'],e=>forward(e,false));
        plane.addEventListener('touchend',e=>{
            if(e.touches.length)return; // Swallow the trailing finger after a pinch, too.
            if(touchIntent==='scroll'){scrolling.end();setupInput(false,true);}
            else if(touchIntent==='pinch'||touchIntent==='cancelled'||(mode==='trackpad'&&touchIntent==='pending'))setupInput(false); // Release the two-thumb click immediately; retire its timer.
            touchIntent=null;pinchStart=pinchLast=null;suppressTouchMouse=false;
        });
        plane.addEventListener('touchcancel',()=>{if(epoch===activeInput)setupInput();});
        plane.addEventListener('contextmenu',e=>e.preventDefault());
    }
    function layout() {
        if(!foreground)return;
        if(!display.getWidth()||!display.getHeight())return;
        const first=!geometry.w;
        const bounds=viewportSize();
        geometry.resize(display.getWidth(),display.getHeight(),bounds.width,bounds.height,devicePixelRatio);
        if(first)pointer={x:geometry.w/2,y:geometry.h/2};
        pointer.x=Math.min(pointer.x,geometry.w-1);pointer.y=Math.min(pointer.y,geometry.h-1);
        release(false);paint();typing.settle();
        if(helper){helper.currentState.x=pointer.x*geometry.scale;helper.currentState.y=pointer.y*geometry.scale;}
        if(sizeMatches()){clearTimeout(resizeCheck);resolution('applied');}
    }
    display.onresize=layout;
    let layoutFrame=null;
    function requestLayout() {
        if(!foreground)return;
        if(layoutFrame!==null)return;
        const apply=()=>{layoutFrame=null;layout();queueSize();};
        if(window.requestAnimationFrame)layoutFrame=window.requestAnimationFrame(apply);else apply();
    }
    window.addEventListener('resize',requestLayout);
    window.visualViewport?.addEventListener('resize',requestLayout);
    if(window.ResizeObserver)new ResizeObserver(requestLayout).observe(viewport);
    window.addEventListener('blur',()=>setupInput(false));
    document.addEventListener('visibilitychange',()=>{if(document.hidden)release();});
    const tap=key=>keys.tap(key);
    client.onclipboard = (stream, mimetype) => {
        if (mimetype.split(';')[0] !== 'text/plain') { stream.sendAck('Plain text only', 0x100); return; }
        let text = '', overflow = false;
        const reader = new Guacamole.StringReader(stream);
        reader.ontext = chunk => {
            if (text.length + chunk.length > 65536) { overflow = true; stream.sendAck('Too large', 0x31D); }
            else if (!overflow) { text += chunk; stream.sendAck('OK', 0); }
        };
        reader.onend = () => { if(!overflow) post('clipboard', {text}); };
        stream.sendAck('OK', 0);
    };
    const clipboard=new GuacClipboard(Guacamole,client,keys,()=>foreground&&inputReady(),message=>post('clipboardStatus',{message}));
    window.command = command => {
        if((!foreground || !inputReady()) && ['key','modifier','modifierTap','keyDown','keyUp','text','cad','click','drag','scroll','clipboard'].includes(command.type))return;
        if(!foreground && ['pan','zoom'].includes(command.type))return;
        switch(command.type) {
            case 'fileBrowse': files.browse(command.id,command.path);break;
            case 'fileDownload': files.download(command.id,command.path);break;
            case 'fileAccept': files.accept(command.id);break;
            case 'fileWritten': files.written(command.id);break;
            case 'fileCancel': files.cancel();break;
            case 'fileUpload': if(!files.upload(command.id,command.path,command.name))post('fileDone',{id:0,ok:false,message:'Upload unavailable for this directory or another transfer is active.'});break;
            case 'fileUploadChunk': files.chunk(command.id,command.data,command.eof===true);break;
            case 'foreground': foreground=command.visible===true; if(!foreground){typing.pause();clipboard.cancel();release();clearTimeout(resizeTimer);} else requestLayout(); audio.mute(audioEnabled&&foreground);break;
            case 'scrollSpeed': scrolling.sensitivity(Number(command.value));break;
            case 'viewportChanged': requestLayout();break;
            case 'configure':
                configuration={automatic:command.automatic!==false,width:Number(command.width)||1280,height:Number(command.height)||720};
                requested=null; queueSize(); break;
            case 'arguments': {
                const values=command.values || {}, names=required.slice();
                if(progress.terminal || !names.length || names.some(n=>!['username','password','domain'].includes(n) || typeof values[n] !== 'string' || values[n].length>4096)) break;
                required=[]; post('requiredDone'); progress.wait('Waiting for the remote display…');
                names.forEach(name=>{
                    const writer=new Guacamole.StringWriter(client.createArgumentValueStream('text/plain',name));
                    writer.onack=status=>{if(status.isError()) progress.fail(`Remote sign-in fields were rejected (status ${status.code}).`,status.code);};
                    writer.sendText(values[name]); writer.sendEnd(); delete values[name];
                });
                break;
            }
            case 'release': release(); setupInput(); break;
            case 'safeArea': geometry.safe(...['left','top','right','bottom'].map(k=>Math.max(0,Number(command[k])||0)/devicePixelRatio));paint();break;
            case 'mode': mode = ['direct','pan'].includes(command.mode) ? command.mode : 'trackpad'; setupInput(); break;
            case 'key': tap(command.key); break;
            case 'modifier': keys.toggle(command.key); break;
            case 'modifierTap': keys.modifierTap(command.key); break;
            case 'typingFocus': typing.arm(lastClick,command.alreadyVisible===true);break;
            case 'typingIme': typing.ime(command.visible===true);break;
            case 'typingSettings': typing.configure(command);break;
            case 'typingExperimental': typing.enable(command.enabled===true);break;
            case 'modifierMode': keys.policy(command.mode); break;
            case 'audio': audioEnabled=command.enabled!==false;audio.mute(audioEnabled&&foreground);break;
            case 'pointerSpeed': pointerSpeed=Number.isFinite(command.value)?Math.max(.5,Math.min(4,command.value)):1;break;
            case 'inspectDisplay': inspectDisplay();break;
            case 'pointerRelease': setupInput(false); break;
            case 'keyDown': keys.down(command.key); break;
            case 'keyUp': keys.up(command.key); break;
            case 'text':
                for(const char of command.text) { const cp=char.codePointAt(0); tap(cp===10 ? 0xFF0D : cp===9 ? 0xFF09 : cp<=255 ? cp : 0x01000000|cp); } break;
            case 'cad': release(); [0xFFE3,0xFFE9,0xFFFF].forEach(k=>client.sendKeyEvent(1,k)); [0xFFFF,0xFFE9,0xFFE3].forEach(k=>client.sendKeyEvent(0,k)); break;
            case 'click': {
                scrolling.cancel();
                if(!command.right){lastClick={...pointer};typing.click(lastClick);}
                const s=new Guacamole.Mouse.State(pointer.x,pointer.y,false,false,command.right===true,false,false);
                s.left=!command.right; client.sendMouseState(s); s.left=s.right=false; client.sendMouseState(s); break;
            }
            case 'drag': typing.navigation();dragging=!dragging; client.sendMouseState(new Guacamole.Mouse.State(pointer.x,pointer.y,dragging,false,false,false,false)); break;
            case 'scroll': {
                typing.navigation();
                scrolling.cancel();
                const s=new Guacamole.Mouse.State(pointer.x,pointer.y,false,false,false,command.up,!command.up);
                client.sendMouseState(s); s.up=s.down=false; client.sendMouseState(s); break;
            }
            case 'fit': geometry.view('fit');paint();setupInput(false);break;
            case 'fill': geometry.view('fill');paint();setupInput(false);break;
            case 'one': geometry.view('actual');paint();setupInput(false);break;
            case 'zoom': geometry.zoom(command.factor);paint();setupInput(false);break;
            case 'pan': geometry.pan(-command.x*geometry.vw*.4,-command.y*geometry.vh*.4);paint();break;
            case 'clipboard': clipboard.send(command.text,command.paste); break;
            case 'disconnect': typing.stop();files.cancel();clipboard.cancel();audio.close();release(); clearTimeout(resizeTimer); clearTimeout(resizeCheck); required=[]; client.disconnect(); break;
        }
    };
    setupInput();
    post('ready');
    // Native configuration arrives after the origin-checked bridge's ready event.
})();
