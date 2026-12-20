import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const at=p=>path.join(root,p);
const read=p=>JSON.parse(fs.readFileSync(at(p),'utf8').replace(/^\uFEFF/,''));
const write=(p,v)=>fs.writeFileSync(at(p),JSON.stringify(v));
const asset='android/app/src/main/assets/routes.json';
const baseline=read('data/ground-baseline.json');
const patterns=new Map(read('android/app/src/main/assets/patterns.json').map(p=>[p.type+':'+p.number,p]));
const manifest=read('data/transportkh-snapshot/manifest.json');
const sheet=read('data/td3-public/sheet-base.json');
const tdUrl='https://docs.google.com/spreadsheets/d/1Cb7ve0Trdnv1O0AXWSidY2zf-Vi11CK0VDQodACpS70/edit';
const norm=s=>String(s??'').toLowerCase().replace(/ё/g,'е').replace(/i/g,'і').replace(/залізничний вокзал/g,'вокзал').replace(/мкрн\.?/g,'мікрорайон')
 .replace(/^(станція метро|станція|ст\.\s*м\.?|м\.|вулиця|вул\.|проспект|просп\.|пр\.|бульвар|бул\.|площа|пл\.)\s*/u,'')
 .replace(/(\d+)\s*-?\s*й/gu,'$1').replace(/[^\p{L}\p{N}]/gu,'')
 .replace(/захисникiв/gu,'захисників').replace(/захистників/gu,'захисників').replace(/контитуції/gu,'конституції');
const key=(t,n)=>t+':'+String(n).toUpperCase();
const date=s=>{let m=String(s??'').match(/(\d{2})\.(\d{2})\.(\d{4})/);return m?m[3]+m[2]+m[1]:''};
const days={'ЩОДЕННО':'Щоденно','БУДНІ ДНІ':'Будні','ВИХІДНІ ДНІ':'Вихідні','СУБОТА':'Субота','НЕДІЛЯ':'Неділя','ПОНЕДІЛОК - СУБОТА':'Пн–Сб'};
const timeList=hours=>(hours??[]).flatMap(h=>(h.minutes??[]).map(m=>String(h.hour).padStart(2,'0')+':'+String(m).padStart(2,'0')))
 .filter(t=>/^([01]\d|2[0-3]):[0-5]\d[\p{L}*]*$/u.test(t)).join(', ');
function match(names,dirs){
 const b=names.map(norm);
 return dirs.map((d,i)=>{
  const a=d.map(norm), pos=b.map(n=>a.indexOf(n)).filter(n=>n>=0);
  const forward=pos.slice(1).filter((n,j)=>n>pos[j]).length;
  const back=pos.slice(1).filter((n,j)=>n<pos[j]).length;
  const ends=(b[0]===a[0]?5:0)+(b.at(-1)===a.at(-1)?5:0);
  return {i,count:new Set(pos).size,score:pos.length+3*(forward-back)+ends};
 }).sort((a,b)=>b.score-a.score)[0];
}
// Merge the published sequence and the independently sourced stop sequence.
function align(stops,names){
 const a=names.map(norm),b=stops.map(s=>norm(s.name));
 const dp=Array.from({length:a.length+1},()=>Array(b.length+1).fill(0));
 for(let i=a.length-1;i>=0;i--)for(let j=b.length-1;j>=0;j--)
  dp[i][j]=a[i]===b[j]?1+dp[i+1][j+1]:Math.max(dp[i+1][j],dp[i][j+1]);
 let i=0,j=0,out=[];const template=stops[0];
 while(i<a.length||j<b.length){
  if(i<a.length&&j<b.length&&a[i]===b[j]){out.push({...stops[j],name:names[i]});i++;j++}
  else if(i<a.length&&(j===b.length||dp[i+1][j]>=dp[i][j+1])){
   out.push({...template,name:names[i++],departure:''});
  }else out.push(stops[j++]);
 }
 return out;
}
function expand(stops,pattern){
 if(!pattern?.directions?.length||!stops.length)return {stops,index:-1};
 const m=match(stops.map(s=>s.name),pattern.directions);
 if(!m||m.count<2||m.score<3)return {stops,index:-1};
 return {stops:align(stops,pattern.directions[m.i]),index:m.i};
}
function group(stops){
 const g=new Map();
 for(const s of stops){const k=JSON.stringify([s.direction,s.day,s.source,s.updated,s.dateKind,s.notes,s.published]);
  if(!g.has(k))g.set(k,[]);g.get(k).push(s)}
 return [...g.values()];
}
const timed=g=>new Set(g.filter(s=>s.departure).map(s=>norm(s.name))).size;
const routes=structuredClone(baseline);
const report={routes:{},unmatched:[],notes:['Час відправлення показано лише за наявності у джерелі. Порожні значення не є прогнозами.']};
for(const r of routes.filter(r=>r.type!=='metro')){
 const p=patterns.get(key(r.type,r.number));
 const groups=group(r.stops).map(g=>{
  const e=expand(g,p);return {stops:e.stops,index:e.index};
 });
 const pages=manifest.pages.filter(x=>x.kind===r.type&&x.status==='saved');
 for(const page of pages){
  const data=read('data/transportkh-snapshot/'+page.file);
  if(String(data.routeNumber).toUpperCase()!==String(r.number).toUpperCase())continue;
  for(const g of data.schedules??[]){
   const day=days[String(g.name).toUpperCase()];
   if(!day||g.terminals?.length!==2)continue;
   const d=date(g.notes);
   for(let ti=0;ti<2;ti++){
    const t=g.terminals[ti],end=g.terminals[1-ti].name,direction=t.name+' - '+end;
    const updated=d?d.slice(6,8)+'.'+d.slice(4,6)+'.'+d.slice(0,4):'';
    const s=[{name:t.name,departure:timeList(t.times)},...(t.intermediates??[]).map(x=>({name:x.name,departure:timeList(x.times)}))];
    if(norm(s.at(-1).name)!==norm(end))s.push({name:end,departure:''});
    const full=s.map(x=>({...x,day,direction,source:page.url,updated,dateKind:'Графік від',notes:g.notes??'',published:true}));
    const e=expand(full,p);
    const old=groups.findIndex(z=>{
     if(z.stops[0].day!==day)return false;
     if(e.index>=0)return z.index===e.index;
     const ends=String(z.stops[0].direction).split(' - ').map(norm);
     return ends.length===2&&ends[0]===norm(t.name)&&ends[1]===norm(end);
    });
    if(old<0){if(e.index>=0 || !groups.some(z=>z.stops[0].day===day))groups.push(e);continue}
    const previous=groups[old].stops;
    const oldDate=date(previous[0].updated);
    // Prefer a newer dated publication. An older one can fill a sparse schedule only when dated 2026.
    if((d>oldDate&&d>='20250101')||(d>='20260101'&&timed(e.stops)>timed(previous)&&(d>=oldDate||previous[0].dateKind==='Оновлення публікації')))
     groups[old]=e;
   }
  }
 }
 if(r.type==='trolleybus'&&p){
  const byDirection=new Map();
  for(const row of sheet.filter(x=>x.number===r.number)){
   if(!byDirection.has(row.direction))byDirection.set(row.direction,[]);
   byDirection.get(row.direction).push(row);
  }
  for(const [destination,rows] of byDirection){
   const dest=norm(destination);
   const candidates=p.directions.map((names,i)=>({names,i,match:names.filter(n=>rows.some(r=>norm(r.stop)===norm(n))).length,
     end:norm(names.at(-1))===dest})).sort((a,b)=>(b.match+(b.end?8:0))-(a.match+(a.end?8:0)));
   const c=candidates[0],unique=new Set(rows.map(x=>norm(x.stop))).size;
   if(!c||!c.end||c.match<4||c.match/unique<0.6)continue;
   for(const [day,hk,mk] of [['Будні','weekdayHour','weekdayMinutes'],['Вихідні','weekendHour','weekendMinutes']]){
    const times=new Map();
    for(const row of rows){
     if(!row[hk]||!row[mk])continue;
     const h=Number(row[hk]);if(!Number.isInteger(h)||h<0||h>23)continue;
     const mins=String(row[mk]).replace(/\.0$/,'').split(/\s+/).filter(m=>/^\d{1,2}$/.test(m)&&Number(m)<60);
     const n=norm(row.stop);if(!times.has(n))times.set(n,new Set());
     for(const m of mins)times.get(n).add(String(h).padStart(2,'0')+':'+m.padStart(2,'0'));
    }
    const direction=c.names[0]+' - '+c.names.at(-1);
    const stops=c.names.map(name=>({name,departure:[...(times.get(norm(name))??[])].sort().join(', '),day,direction,
     source:tdUrl,updated:'',dateKind:'',notes:'Публічна таблиця тролейбусного депо №3. Дату набрання чинності не вказано.',published:true}));
    const idx=groups.findIndex(g=>g.index===c.i&&g.stops[0].day===day);
    if(timed(stops)>0&&(idx<0||timed(stops)>timed(groups[idx].stops))){
     if(idx<0)groups.push({index:c.i,stops});else groups[idx]={index:c.i,stops};
    }
   }
  }
 }
 if(p)for(let i=0;i<p.directions.length;i++){
  if(!groups.some(g=>g.index===i)){
   const names=p.directions[i],direction=names[0]+' - '+names.at(-1);
   groups.push({index:i,stops:names.map(name=>({name,departure:'',day:'Немає',direction,source:p.source,
    updated:'',dateKind:'',notes:'Час відправлення не опубліковано.',published:true}))});
  }
 }
 r.stops=groups.flatMap(g=>g.stops).map(s=>({...s,expanded:true}));
 const timedCount=r.stops.filter(s=>s.departure).length;
 const emptyCount=r.stops.length-timedCount;
 const stat=report.routes[r.type]??={routes:0,stopEntries:0,withTimes:0,withoutTimes:0};
 stat.routes++;stat.stopEntries+=r.stops.length;stat.withTimes+=timedCount;stat.withoutTimes+=emptyCount;
 if(!p)report.unmatched.push(key(r.type,r.number));
}
const metro=x=>JSON.stringify(x.filter(r=>r.type==='metro'));
if(metro(routes)!==metro(baseline))throw Error('Metro changed');
write(asset,routes);write('server/src/main/resources/routes.json',routes);
fs.writeFileSync(at('docs/ground-schedules-report.json'),JSON.stringify(report,null,2));
console.log(JSON.stringify(report));



