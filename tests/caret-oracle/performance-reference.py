"""Disposable browser timing only: no text, coordinates, pixels or production hooks."""
import importlib.util, json, select, sys, time
from pathlib import Path
spec=importlib.util.spec_from_file_location('caret_reference',Path(__file__).with_name('firefox-reference.py'))
module=importlib.util.module_from_spec(spec);spec.loader.exec_module(module)
browser=module.Browser()
try:
    browser.js("""if(window.__guacPerf)window.removeEventListener('input',window.__guacPerf.handler,true);
    const p=window.__guacPerf={events:[],sequence:0};p.handler=e=>{if(!e.isTrusted)return;
    const row={sequence:++p.sequence,input:performance.timeOrigin+performance.now(),raf:null};p.events.push(row);
    if(p.events.length>512)p.events.shift();window.requestAnimationFrame(()=>row.raf=performance.timeOrigin+performance.now());};
    window.addEventListener('input',p.handler,true);return true;""")
    end=time.monotonic()+150
    first=True
    while time.monotonic()<end:
        if not first:
            if not select.select([sys.stdin],[],[],1)[0]:continue
            if sys.stdin.readline().strip() in ('','stop'):break
        first=False
        before=time.monotonic()
        value=browser.js('return {wall:performance.timeOrigin+performance.now(),events:window.__guacPerf.events.slice(-64)};')
        after=time.monotonic()
        print(json.dumps({'perf':True,'freshQuery':True,'mono':(before+after)*500,'uncertainty':(after-before)*1000,**value}),flush=True)
finally:
    try:browser.js("if(window.__guacPerf){window.removeEventListener('input',window.__guacPerf.handler,true);delete window.__guacPerf;}return true;")
    finally:browser.close()
