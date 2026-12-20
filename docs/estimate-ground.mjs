import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const asset=path.join(root,'android/app/src/main/assets/routes.json');
const routes=JSON.parse(fs.readFileSync(asset,'utf8'));
const minutes=t=>Number(t.slice(0,2))*60+Number(t.slice(3,5));
const format=m=>String(Math.floor(m/60)).padStart(2,'0')+':'+String(m%60).padStart(2,'0');
const stats={};
for(const r of routes){
 if(r.type==='metro')continue;
 const groups=new Map();
 for(const s of r.stops){
  delete s.estimatedDeparture;
  const k=JSON.stringify([s.direction,s.day,s.source,s.updated,s.dateKind,s.notes,s.published]);
  if(!groups.has(k))groups.set(k,[]);groups.get(k).push(s);
 }
 for(const g of groups.values()){
  const anchors=g.map((s,i)=>{
   const ts=(s.departure||'').split(', ').filter(Boolean);
   return {i,ts:ts.length>=5&&ts.every(t=>/^([01]\d|2[0-3]):[0-5]\d$/.test(t))?ts.map(minutes):[]};
  }).filter(a=>a.ts.length);
  const segments=[];
  for(let j=1;j<anchors.length;j++){
   const a=anchors[j-1],b=anchors[j],gap=b.i-a.i;
   if(gap<2||a.ts.length!==b.ts.length)continue;
   const diffs=a.ts.map((v,k)=>b.ts[k]-v);
   const max=Math.min(90,gap*4);
   const valid=diffs.filter(d=>d>0&&d<=max).sort((x,y)=>x-y);
   if(valid.length<diffs.length*.9)continue;
   const median=valid[Math.floor(valid.length/2)];
   const deviations=valid.map(d=>Math.abs(d-median)).sort((x,y)=>x-y);
   if(deviations[Math.floor(deviations.length*.8)]>3)continue;
   segments.push({a,b,gap,diffs,max});
  }
  for(let i=1;i<g.length-1;i++){
   if(g[i].departure)continue;
   const candidates=segments.filter(s=>i>=s.a.i&&i<=s.b.i ||
    Math.min(Math.abs(i-s.a.i),Math.abs(i-s.b.i))<=Math.min(4,Math.floor(s.gap/2)))
    .sort((x,y)=>Math.max(x.a.i-i,0,i-x.b.i)-Math.max(y.a.i-i,0,i-y.b.i)||x.gap-y.gap);
   const s=candidates[0];if(!s)continue;
   const estimated=[...new Set(s.a.ts.flatMap((t,k)=>{
    const d=s.diffs[k];if(d<=0||d>s.max)return [];
    const m=Math.round(t+d*(i-s.a.i)/s.gap);
    return m>=0&&m<1440?[format(m)]:[];
   }))].sort();
   if(estimated.length)g[i].estimatedDeparture=estimated.join(', ');
  }
 }
 const t=stats[r.type]??={published:0,estimated:0,missing:0};
 for(const s of r.stops){if(s.departure)t.published++;else if(s.estimatedDeparture)t.estimated++;else t.missing++}
}
const json=JSON.stringify(routes);
fs.writeFileSync(asset,json);
fs.writeFileSync(path.join(root,'server/src/main/resources/routes.json'),json);
fs.writeFileSync(path.join(root,'docs/ground-estimate-report.json'),JSON.stringify(stats,null,2));
console.log(JSON.stringify(stats));

