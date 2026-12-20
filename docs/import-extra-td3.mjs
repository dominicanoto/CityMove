import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const at=p=>path.join(root,p);
const read=p=>JSON.parse(fs.readFileSync(at(p),'utf8').replace(/^\uFEFF/,''));
const asset='android/app/src/main/assets/routes.json';
const routes=read(asset), rows=read('data/td3-public/sheet-base.json');
const patterns=read('android/app/src/main/assets/patterns.json');
const url='https://docs.google.com/spreadsheets/d/1Cb7ve0Trdnv1O0AXWSidY2zf-Vi11CK0VDQodACpS70/edit';
const norm=s=>String(s??'').toLowerCase().replace(/i/g,'і').replace(/контитуції/g,'конституції')
 .replace(/захистників/g,'захисників').replace(/сободи/g,'свободи').replace(/людвіга/g,'людвіга')
 .replace(/^(станція метро|станція|ст\.\s*м\.?|м\.|вулиця|вул\.|проспект|просп\.|пр\.|бульвар|бул\.)\s*/u,'')
 .replace(/[^\p{L}\p{N}]/gu,'').replace(/висадка$/u,'');
function minutes(row,h,m){
 const hour=Number(row[h]);
 if(!row[h]||!row[m]||!Number.isInteger(hour)||hour<0||hour>23)return [];
 return String(row[m]).replace(/\.0$/,'').trim().split(/\s+/).filter(x=>/^\d{1,2}$/.test(x)&&Number(x)<60)
  .map(x=>String(hour).padStart(2,'0')+':'+x.padStart(2,'0'));
}
function lcs(a,b){
 const d=Array.from({length:a.length+1},()=>new Uint16Array(b.length+1));
 for(let i=a.length-1;i>=0;i--)for(let j=b.length-1;j>=0;j--)
  d[i][j]=a[i]===b[j]?1+d[i+1][j+1]:Math.max(d[i+1][j],d[i][j+1]);
 return d[0][0];
}
let added=[];
for(const r of routes.filter(x=>x.type==='trolleybus')){
 const rr=rows.filter(x=>x.number===r.number), p=patterns.find(x=>x.type===r.type&&x.number===r.number);
 if(!rr.length||!p)continue;
 for(const dest of [...new Set(rr.map(x=>x.direction))]){
  const subset=rr.filter(x=>x.direction===dest);
  const sourceNames=[...new Set(subset.map(x=>norm(x.stop)))];
  const dir=p.directions.find(d=>norm(d.at(-1))===norm(dest));
  if(!dir)continue;
  const match=dir.filter(n=>sourceNames.includes(norm(n))).length;
  if(match<4||match/sourceNames.length<0.55)continue;
  const oldDirs=[...new Set(r.stops.map(s=>s.direction))].map(d=>({
   d,score:lcs(r.stops.filter(s=>s.direction===d&&s.day===r.stops.find(x=>x.direction===d)?.day).map(s=>norm(s.name)),dir.map(norm))
  })).sort((a,b)=>b.score-a.score);
  if(!oldDirs[0]||oldDirs[0].score<4||oldDirs[0].score===oldDirs[1]?.score)continue;
  const direction=oldDirs[0].d;
  for(const [day,h,m] of [['Будні','weekdayHour','weekdayMinutes'],['Вихідні','weekendHour','weekendMinutes']]){
   if(r.stops.some(s=>s.direction===direction&&s.day===day&&s.source===url))continue;
   const byStop=new Map();
   for(const row of subset){
    const k=norm(row.stop), ts=minutes(row,h,m);
    if(!byStop.has(k))byStop.set(k,new Set());
    ts.forEach(t=>byStop.get(k).add(t));
   }
   const timed=dir.filter(n=>byStop.get(norm(n))?.size).length;
   if(timed<4)continue;
   const stops=dir.map(name=>({name,departure:[...(byStop.get(norm(name))??[])].sort().join(', '),
    day,direction,source:url,updated:'',dateKind:'',published:true,expanded:true,
    notes:'Таблиця тролейбусного депо №3. Дату чинності не вказано. Перевірте актуальність графіка.'}));
   r.stops.push(...stops);
   added.push({number:r.number,direction,day,timed});
  }
 }
}
const json=JSON.stringify(routes);
fs.writeFileSync(at(asset),json);fs.writeFileSync(at('server/src/main/resources/routes.json'),json);
fs.writeFileSync(at('docs/td3-extra-report.json'),JSON.stringify(added,null,2));
console.log('Additional depot schedules:',added.length,'routes:',new Set(added.map(x=>x.number)).size);

