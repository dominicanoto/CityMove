import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const read=p=>JSON.parse(fs.readFileSync(path.join(root,p),'utf8').replace(/^\uFEFF/,''));
const write=(p,x)=>fs.writeFileSync(path.join(root,p),JSON.stringify(x));
const routes=read('data/ground-pre-reconcile.json');
const patterns=new Map(read('android/app/src/main/assets/patterns.json').map(p=>[p.type+':'+p.number,p]));
const rows=read('data/td3-public/sheet-base.json');
const td='https://docs.google.com/spreadsheets/d/1Cb7ve0Trdnv1O0AXWSidY2zf-Vi11CK0VDQodACpS70/edit';
const norm=s=>String(s??'').toLowerCase().replace(/i/g,'і').replace(/ё/g,'е')
 .replace(/^(станція метро|станція|ст\.\s*м\.?|м\.|вулиця|вул\.|проспект|просп\.|просп\s|пр\.|бульвар|бульв\.|бул\.|площа|пл\.|м\/н\s*)\s*/u,'')
 .replace(/(\d+)\s*-(?:й|го)\s*/gu,'$1').replace(/[^\p{L}\p{N}]/gu,'')
 .replace(/захистників/gu,'захисників').replace(/контитуції/gu,'конституції')
 .replace(/мікрорайон$/u,'мкрн').replace(/висадка$/u,'')
 .replace(/лікарняшвидкоїдопомоги/u,'лікарняшвидкоїтаневідкладноїдопомоги');
const lcs=(a,b)=>{
 const dp=Array(b.length+1).fill(0);
 for(const x of a){let prev=0;for(let j=1;j<=b.length;j++){let old=dp[j];dp[j]=x===b[j-1]?prev+1:Math.max(dp[j],dp[j-1]);prev=old}}
 return dp[b.length];
};
const count=g=>new Set(g.filter(s=>s.departure).map(s=>norm(s.name))).size;
const date=s=>{let m=String(s??'').match(/(\d{2})\.(\d{2})\.(\d{4})/);return m?m[3]+m[2]+m[1]:''};
function groups(stops){
 const m=new Map();
 for(const s of stops){
  const k=JSON.stringify([s.direction,s.day,s.source,s.updated,s.dateKind,s.notes,s.published]);
  if(!m.has(k))m.set(k,[]);m.get(k).push(s);
 }
 return [...m.values()];
}
function locate(g,p){
 if(!p)return -1;
 const names=g.map(s=>norm(s.name)),ends=g[0].direction.split(' - ').map(norm);
 const matches=p.directions.map((d,i)=>{
  const a=d.map(norm),over=lcs(names,a);
  const endMatch=(ends.at(-1)===a.at(-1)?1:0)+(ends[0]===a[0]?1:0);
  return {i,over,endMatch,score:over+endMatch*6};
 }).sort((a,b)=>b.score-a.score);
 const m=matches[0];return m&&m.over>=2&&(m.endMatch>0||m.over>=Math.min(names.length,p.directions[m.i].length)*0.7)?m.i:-1;
}
function better(a,b){
 const ca=count(a),cb=count(b);
 if(ca!==cb)return ca>cb;
 return date(a[0].updated)>date(b[0].updated);
}
const report={routes:[],removedDuplicates:0,sheetSelected:[],withTimes:{},notes:'Published times only; missing times remain empty.'};
for(const r of routes.filter(r=>r.type!=='metro')){
 const p=patterns.get(r.type+':'+r.number);
 const selected=new Map();
 function add(g,i,fromSheet=false){
  const dir=i>=0?p.directions[i][0]+' - '+p.directions[i].at(-1):g[0].direction;
  const day=g[0].day;
  const k=JSON.stringify([i>=0?i:norm(dir),day]);
  if(i>=0)g=g.map(s=>({...s,direction:dir}));
  if(!selected.has(k)){selected.set(k,{g,i,fromSheet});return}
  report.removedDuplicates++;
  if(better(g,selected.get(k).g))selected.set(k,{g,i,fromSheet});
 }
 for(const g of groups(r.stops))add(g,locate(g,p));
 if(r.type==='trolleybus'&&p){
  const dirs=new Map();
  for(const row of rows.filter(x=>x.number===r.number)){
   if(!dirs.has(row.direction))dirs.set(row.direction,[]);dirs.get(row.direction).push(row);
  }
  for(const [destination,rs] of dirs){
   const unique=[...new Set(rs.map(x=>norm(x.stop)))];
   const candidates=p.directions.map((d,i)=>{
    const a=d.map(norm),over=new Set(a.filter(x=>unique.includes(x))).size;
    const end=norm(destination)===a.at(-1);
    return {i,over,end,score:over+(end?20:0)};
   }).sort((a,b)=>b.score-a.score);
   const c=candidates[0];
   if(!c?.end||c.over<3||c.over/unique.length<0.45)continue;
   const names=p.directions[c.i],direction=names[0]+' - '+names.at(-1);
   for(const [day,hk,mk] of [['Будні','weekdayHour','weekdayMinutes'],['Вихідні','weekendHour','weekendMinutes']]){
    const times=new Map();
    for(const row of rs){
     if(row[hk]==null||row[mk]==null||row[hk]===''||row[mk]==='')continue;
     const h=Number(row[hk]);if(!Number.isInteger(h)||h<0||h>23)continue;
     const ms=String(row[mk]).replace(/\.0$/,'').split(/\s+/).filter(m=>/^\d{1,2}$/.test(m)&&Number(m)<60);
     const n=norm(row.stop);if(!times.has(n))times.set(n,new Set());
     for(const m of ms)times.get(n).add(String(h).padStart(2,'0')+':'+m.padStart(2,'0'));
    }
    const g=names.map(name=>({name,departure:[...(times.get(norm(name))??[])].sort().join(', '),day,direction,
     source:td,updated:'',dateKind:'',notes:'Таблиця КП «Тролейбусне депо №3». Дату чинності не вказано.',published:true,expanded:true}));
    if(count(g)>0)add(g,c.i,true);
   }
  }
 }
 r.stops=[...selected.values()].flatMap(x=>x.g).map(s=>({...s,expanded:true}));
 if([...selected.values()].some(x=>x.fromSheet))report.sheetSelected.push(r.number);
 const stat=report.withTimes[r.type]??={routes:0,stops:0,timed:0};
 stat.routes++;stat.stops+=r.stops.length;stat.timed+=r.stops.filter(s=>s.departure).length;
}
write('android/app/src/main/assets/routes.json',routes);
write('server/src/main/resources/routes.json',routes);
fs.writeFileSync(path.join(root,'docs/ground-reconcile-report.json'),JSON.stringify(report,null,2));
console.log(JSON.stringify(report));

