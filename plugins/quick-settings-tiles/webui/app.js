(function(){
const $=id=>document.getElementById(id);
const categories=["all","device","connectivity","display","sound","system","developer","privacy","omni"];
const labels={all:"All",device:"Device",connectivity:"Connectivity",display:"Display",sound:"Sound",system:"System",developer:"Developer",privacy:"Privacy",omni:"OmniShizuku"};
let active="all",query="",busy=false;
const tiles=window.OMNI_TILES||[];
const controls=[
 {id:"wifi",name:"Wi-Fi",read:"settings get global wifi_on",on:"svc wifi enable",off:"svc wifi disable"},
 {id:"mobile",name:"Mobile data",read:"settings get global mobile_data",on:"svc data enable",off:"svc data disable"},
 {id:"airplane",name:"Airplane mode",read:"settings get global airplane_mode_on",on:"settings put global airplane_mode_on 1 && am broadcast -a android.intent.action.AIRPLANE_MODE --ez state true",off:"settings put global airplane_mode_on 0 && am broadcast -a android.intent.action.AIRPLANE_MODE --ez state false"},
 {id:"rotation",name:"Auto-rotate",read:"settings get system accelerometer_rotation",on:"settings put system accelerometer_rotation 1",off:"settings put system accelerometer_rotation 0"},
 {id:"dark",name:"Dark theme",read:"cmd uimode night",on:"cmd uimode night yes",off:"cmd uimode night no"}
];
function bridge(){return window.Shizuku&&typeof window.Shizuku.getModuleInfo==="function"&&typeof window.Shizuku.exec==="function"}
function parse(raw){try{return JSON.parse(raw)}catch(e){return {ok:false,stderr:String(raw)}}}
function setHost(){
 const ok=bridge();$("hostState").textContent=ok?"Host connected":"Host unavailable";
 $("hostState").className="state "+(ok?"state-ok":"state-warn");
 $("bridgeNotice").classList.toggle("connected",ok);
 $("bridgeNotice").innerHTML=ok?"<strong>OmniShizuku bridge connected</strong><p>Module WebUI is running inside the host. Checks execute only when you tap Run.</p>":"<strong>Waiting for OmniShizuku WebUI host</strong><p>Open this page from Modules → OmniShizuku Quick Settings Tiles → WebUI. Enable the module and allow its WebUI shell bridge in the module access settings. Safe mode blocks shell execution.</p>";
 $("runAll").disabled=!ok||busy;
}
function renderFilters(){
 $("filters").innerHTML=categories.map(c=>'<button class="filter '+(active===c?"active":"")+'" data-category="'+c+'">'+labels[c]+'</button>').join("");
 $("filters").querySelectorAll("button").forEach(b=>b.addEventListener("click",()=>{active=b.dataset.category;renderFilters();renderTiles()}));
}
function readControl(c){const r=parse(window.Shizuku.exec(c.read));return (r.stdout||"").trim()}
function renderControls(){
 $("quickControls").innerHTML=controls.map(c=>'<article class="control-card"><div><strong>'+c.name+'</strong><div id="state-'+c.id+'" class="control-state">Tap refresh to read</div></div><button data-control="'+c.id+'" disabled>Toggle</button></article>').join("");
 $("quickControls").querySelectorAll("[data-control]").forEach(b=>b.addEventListener("click",()=>toggleControl(b.dataset.control)));
 refreshControls();
}
function refreshControls(){
 if(!bridge())return;
 controls.forEach(c=>{try{const v=readControl(c);const el=$("state-"+c.id);el.textContent="Current: "+(v||"unknown");el.className="control-state "+((v==="1"||/yes|dark/i.test(v))?"on":"off");}catch(e){$("state-"+c.id).textContent="Unavailable"}});
 $("quickControls").querySelectorAll("button").forEach(b=>b.disabled=!bridge()||busy);
}
function toggleControl(id){
 if(!bridge()||busy)return;
 const c=controls.find(x=>x.id===id);if(!c)return;
 let current="";try{current=readControl(c)}catch(e){}
 const enabled=current==="1"||/yes|dark/i.test(current);
 const next=enabled?"off":"on";
 if(!window.confirm("Turn "+(enabled?"off":"on")+" "+c.name+"? This changes a device setting."))return;
 busy=true;setHost();renderTiles();refreshControls();
 try{
  const result=parse(window.Shizuku.exec(c[next]));
  const outputText=result.stdout||result.stderr||JSON.stringify(result);
  output("Quick control: "+c.name,result.ok===false?"Command failed":"Command sent",outputText);
  window.setTimeout(refreshControls,900);
 }catch(e){output("Quick control: "+c.name,"Bridge error",String(e))}
 finally{busy=false;setHost();renderTiles();refreshControls()}
}
function renderTiles(){
 const filtered=tiles.filter(t=>(active==="all"||t.category===active)&&((t.title+" "+t.description+" "+labels[t.category]).toLowerCase().includes(query)));
 $("resultCount").textContent=filtered.length+" of "+tiles.length+" checks";
 $("tileGrid").innerHTML=filtered.map((t)=>{const i=tiles.indexOf(t);return '<article class="tile"><div><div class="tile-top"><span class="category">'+labels[t.category]+'</span></div><h3>'+escapeHtml(t.title)+'</h3><p>'+escapeHtml(t.description)+'</p></div><button data-run="'+i+'" '+(!bridge()||busy?"disabled":"")+'>Run check</button></article>'}).join("");
 $("tileGrid").querySelectorAll("[data-run]").forEach(b=>b.addEventListener("click",()=>runOne(Number(b.dataset.run))));
}
function escapeHtml(s){return String(s).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]))}
function output(title,meta,text){$("outputTitle").textContent=title;$("outputMeta").textContent=meta;$("output").textContent=text}
function runCommand(command){
 if(command==="__MODULE_INFO__")return JSON.stringify(parse(window.Shizuku.getModuleInfo()),null,2);
 if(command==="__BRIDGE_PERMISSION__"){const info=parse(window.Shizuku.getModuleInfo());return JSON.stringify(info.permissions||{},null,2)}
 return window.Shizuku.exec(command);
}
async function runOne(index){
 if(!bridge()||busy)return;
 const tile=tiles[index];busy=true;setHost();renderTiles();output(tile.title,"Executing read-only command…","Please wait.");
 try{
  const result=parse(runCommand(tile.command));
  const info=result.ok===false?"FAILED":"Completed";
  output(tile.title,info+(result.exitCode!==undefined?" · exit "+result.exitCode:""),result.stdout||result.stderr||JSON.stringify(result,null,2));
  $("lastRun").textContent="Last run: "+new Date().toLocaleTimeString();
 }catch(e){output(tile.title,"Bridge error",String(e))}
 finally{busy=false;setHost();renderTiles();refreshControls()}
}
async function runAll(){
 if(!bridge()||busy)return;
 busy=true;setHost();renderTiles();let rows=[];
 for(let i=0;i<tiles.length;i++){
  const t=tiles[i];try{const r=parse(runCommand(t.command));rows.push("["+t.category+"] "+t.title+": "+(r.stdout||r.stderr||JSON.stringify(r)).trim())}
  catch(e){rows.push("["+t.category+"] "+t.title+": ERROR "+e)}
  output("All device checks",(i+1)+" / "+tiles.length,rows.join("\n\n"));
  await new Promise(resolve=>window.setTimeout(resolve,25));
 }
 busy=false;setHost();renderTiles();refreshControls();$("lastRun").textContent="Last run: "+new Date().toLocaleTimeString();
}
$("search").addEventListener("input",e=>{query=e.target.value.toLowerCase();renderTiles()});
$("runAll").addEventListener("click",runAll);
$("refreshInfo").addEventListener("click",()=>{setHost();renderTiles();refreshControls();if(bridge()){try{const info=parse(window.Shizuku.getModuleInfo());output("Module host information",info.id||"Connected",JSON.stringify(info,null,2))}catch(e){output("Module host information","Error",String(e))}}});
$("clearOutput").addEventListener("click",()=>output("Command output","Cleared","No command has been executed."));
renderFilters();setHost();renderControls();renderTiles();
})();