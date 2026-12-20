import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const at=p=>path.join(root,p);
const read=p=>JSON.parse(fs.readFileSync(at(p),'utf8').replace(/^\uFEFF/,''));
const write=(p,v)=>fs.writeFileSync(at(p),JSON.stringify(v));
const asset='android/app/src/main/assets/routes.json';
const baseline='data/ground-before-user-fix.json';
if(!fs.existsSync(at(baseline)))fs.copyFileSync(at(asset),at(baseline));
const routes=read(baseline), patterns=read('android/app/src/main/assets/patterns.json');
const manifest=read('data/transportkh-snapshot/manifest.json');
const norm=s=>String(s??'').toLowerCase().replace(/i/g,'і').replace(/залізничний вокзал/g,'вокзал')
 .replace(/^(станція метро|станція|ст\.\s*м\.?|м\.|вулиця|вул\.|проспект|просп\.|пр\.|бульвар|бул\.)\s*/u,'')
 .replace(/[^\p{L}\p{N}]/gu,'');
const number=s=>String(s).replace(/e$/i,'е').toUpperCase();
const days={'ЩОДЕННО':'Щоденно','БУДНІ ДНІ':'Будні','ВИХІДНІ ДНІ':'Вихідні','СУБОТА':'Субота','НЕДІЛЯ':'Неділя','ПОНЕДІЛОК - СУБОТА':'Пн–Сб'};
const times=hours=>(hours??[]).flatMap(h=>(h.minutes??[]).map(m=>String(h.hour).padStart(2,'0')+':'+String(m).padStart(2,'0')))
 .filter(t=>/^([01]\d|2[0-3]):[0-5]\d[\p{L}*]*$/u.test(t)).join(', ');
const existing=new Set(routes.map(r=>r.type+':'+number(r.number)));
let id=9000000000,added=[];
for(const page of manifest.pages.filter(p=>p.status==='saved'&&p.kind!=='metro')){
 const data=read('data/transportkh-snapshot/'+page.file);
 const n=number(data.routeNumber), key=page.kind+':'+n;
 if(existing.has(key))continue;
 const stops=[];
 const pattern=patterns.find(p=>p.type===page.kind&&number(p.number)===n);
 for(const g of data.schedules??[]){
  const day=days[String(g.name).toUpperCase()];
  if(!day||g.terminals?.length!==2)continue;
  const date=String(g.notes??'').match(/\d{2}\.\d{2}\.\d{4}/)?.[0]??'';
  for(let i=0;i<2;i++){
   const t=g.terminals[i],end=g.terminals[1-i].name,direction=t.name+' - '+end;
   const raw=[{name:t.name,departure:times(t.times)},...(t.intermediates??[]).map(x=>({name:x.name,departure:times(x.times)}))];
   if(norm(raw.at(-1).name)!==norm(end))raw.push({name:end,departure:''});
   let sequence=raw;
   if(pattern){
    const candidates=pattern.directions.map(names=>({names,score:names.filter(x=>raw.some(y=>norm(x)===norm(y.name))).length+
     (norm(names[0])===norm(t.name)?8:0)+(norm(names.at(-1))===norm(end)?8:0)})).sort((a,b)=>b.score-a.score);
    const names=candidates[0]?.names;
    if(names&&names.filter(x=>raw.some(y=>norm(x)===norm(y.name))).length>=2)
      sequence=names.map(name=>({name,departure:raw.find(x=>norm(x.name)===norm(name))?.departure??''}));
   }
   stops.push(...sequence.map(s=>({...s,day,direction,source:page.url,updated:date,dateKind:date?'Графік від':'',notes:g.notes??'',published:true,expanded:!!pattern})));
  }
 }
 if(!stops.length)continue;
 routes.push({id:id++,type:page.kind,number:n.toLowerCase(),name:stops[0].direction,stops});
 existing.add(key);added.push(key);
}
// Merge alternate spellings of the two directions. Short turns are retained separately in the archive.
const mappings={
 'bus:20':[0,1,1],'bus:21':[0,1,-1,-1],'bus:22':[0,1,0],
 'bus:29':[0,1,1],'bus:41':[0,1,1],'bus:58':[0,1,-1,-1],
 'bus:60':[0,1,0],'bus:83':[0,1,0],'bus:92':[0,1,1],
 'bus:99':[0,1,0,1],'bus:107':[0,1,0],'bus:206':[0,1,0],
 'bus:228':[0,1,1,0],'bus:275':[0,1,1],'trolleybus:56':[0,1,1]
};
const archived=[];
for(const r of routes){
 if(r.type==='metro')continue;
 const map=mappings[r.type+':'+r.number];if(!map)continue;
 const dirs=[...new Set(r.stops.map(s=>s.direction))];
 if(dirs.length!==map.length)throw Error('Unexpected directions '+r.type+':'+r.number);
 const labels=[dirs[map.indexOf(0)],dirs[map.indexOf(1)]];
 r.stops=r.stops.flatMap(s=>{
  const group=map[dirs.indexOf(s.direction)];
  if(group<0){archived.push({route:r.type+':'+r.number,stop:s});return []}
  return [{...s,direction:labels[group]}];
 });
}

// The 16А is a loop. Split the published stop list at the shared terminus.
const loop=patterns.find(p=>p.type==='tram'&&p.number==='16А')?.directions[0];
const tram=routes.find(r=>r.type==='tram'&&r.number==='16А');
if(loop&&tram){
 const pivot=loop.findIndex(n=>norm(n)===norm('Журавлівський гідропарк'));
 if(pivot<1)throw Error('16А terminus not found');
 const groups=new Map();
 for(const s of tram.stops){
  const k=JSON.stringify([s.direction,s.day,s.source,s.updated,s.dateKind,s.notes,s.published]);
  if(!groups.has(k))groups.set(k,[]);groups.get(k).push(s);
 }
 tram.stops=[...groups.values()].flatMap(g=>{
  const forward=g[0].direction.startsWith('Салтівська');
  const names=forward?loop.slice(0,pivot+1):loop.slice(pivot);
  const clean=n=>norm(n).replace(/висадка$/u,'');
  return names.map(name=>{
   const found=g.find(s=>clean(s.name)===clean(name));
   return {...g[0],name,departure:found?.departure??'',expanded:true};
  });
 });
}

write(asset,routes);write('server/src/main/resources/routes.json',routes);
write('data/ground-short-turns.json',archived);
console.log('Added:',added.join(', '),'Archived short-turn stop records:',archived.length);

