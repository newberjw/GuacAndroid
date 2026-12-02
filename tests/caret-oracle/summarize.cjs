// Numeric summaries only; input files are private instrumentation reports.
const fs=require('node:fs'),path=require('node:path');
const percentile=(values,p)=>values?.length?[...values].sort((a,b)=>a-b)[Math.floor((values.length-1)*p)]:null;
const timing=v=>v?{count:v.n,total:v.total,mean:v.n?v.total/v.n:null,median:v.median??null,p95:v.p95??null,p99:v.p99??null,max:v.max}:null;
const output={};
for(const file of process.argv.slice(2)){
 const lines=fs.readFileSync(file,'utf8').split(/\r?\n/),line=lines.find(v=>v.startsWith('measurement '));
 if(!line)throw Error('Missing numeric measurement');
 const a=JSON.parse(line.slice(12)),groups={};
 for(const [phase,g] of Object.entries(a.groups))if(phase.endsWith('-after-frame'))groups[phase]={
  sampled:g.n,measurable:g.referenceMatched||0,inconclusive:g.n-(g.referenceMatched||0),
  centered:g.referenceCentered||0,trackedCentered:g.referenceTrackedCentered??null,
  offscreen:g.referenceOffscreen||0,movingPositions:g.measuredMoves||0,centeredPositions:g.centeredMoves||0,
  firstCenteredMs:g.firstCenteredMs??null,firstTrackedCenteredMs:g.firstTrackedCenteredMs??null,
  firstCenteredFromPhaseMs:g.firstCenteredFromPhaseMs??null,firstTrackedCenteredFromPhaseMs:g.firstTrackedCenteredFromPhaseMs??null,
  errorCss:{median:percentile(g.referenceErrors,.5),p95:percentile(g.referenceErrors,.95),max:g.referenceMaxError??null},
  conditionalUpdateLatencyMs:{median:percentile(g.renderToCenteredMs,.5),p95:percentile(g.renderToCenteredMs,.95),max:percentile(g.renderToCenteredMs,1)},
  observedRecoveryBounds:g.centerRecoveries||[],targetMismatches:g.targetMismatch||0,targetErrorRemoteMax:g.targetErrorMax||0,
  intervalMeanMs:g.n>1?g.intervalTotal/(g.n-1):null,intervalMaxMs:g.intervalMax,
  outsideSearch:g.outsideSearch||0,sourceAbsent:g.referenceSourceAbsent||0,renderAbsent:g.referenceRenderAbsent||0,
  colorReference:{measurable:g.visible,centered:g.centered,offscreen:g.offscreen,ambiguous:g.ambiguous,absent:g.noColor,fragmented:g.fragmented,
   shapeEvaluated:g.colorStrokeEvaluated??null,shapeRecognized:g.colorStrokeRecognized??null,solid:g.solidReference??null,hollow:g.hollowReference??null,
   targetMismatch:g.colorTargetMismatch||0,targetErrorRemoteMax:g.colorTargetErrorMax??null},
 };
 output[path.basename(file)]={groups,ticks:timing(a.ticks),capture:timing(a.productionCapture),readback:timing(a.readback),compositing:timing(a.compositing),detection:timing(a.analysis),viewGeometry:timing(a.viewUpdates),viewPaint:timing(a.viewPaint),
  eventLoop:timing(a.eventLoopDelay),nativeQueue:timing(a.nativeToWebQueue),inputIntervals:timing(a.inputInterval),flushWait:timing(a.displayFlushWait),delivery:a.delivery??null,remoteInput:timing(a.webToRemoteInputEstimate),remoteRaf:timing(a.remoteInputToAnimationFrame),remoteToStream:timing(a.remoteInputToNextStreamFrameEstimate),streamToDisplay:timing(a.remoteFrameToDisplayEstimate),captureParity:a.captureParity??null,trackingEnabled:a.trackingEnabled??null,completedFrames:a.completedFrames,coalescedFrames:a.coalescedFrames||0,detectionIntervals:timing(a.detectionIntervals),
  input:{count:a.inputs.n,meanInterval:a.inputs.totalInterval/(a.inputs.n-1),maxInterval:a.inputs.maxInterval},states:a.states,referenceErrors:a.referenceErrors||{},
  activeTimings:a.phaseTimings?.typing??null,nativeInputQueue:timing(a.nativeInputQueue),nativeInputCommit:timing(a.nativeInputCommit),
  nativeTransport:a.nativeTransport?{messages:a.nativeTransport.messages,characters:a.nativeTransport.characters,arrivalGaps:timing(a.nativeTransport.arrivalGaps),mainQueue:timing(a.nativeTransport.mainQueue)}:null,
  rotationIme:lines.filter(v=>v.startsWith('rotationIme ')).map(v=>JSON.parse(v.slice(12)))};
}
process.stdout.write(JSON.stringify(output,null,2)+'\n');
