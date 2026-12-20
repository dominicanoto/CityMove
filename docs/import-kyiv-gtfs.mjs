import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const at=p=>path.join(root,p);
function csv(text){
 text=text.replace(/^\uFEFF/,'');const rows=[];let row=[],field='',quoted=false;
 for(let i=0;i<text.length;i++){
  const c=text[i];
  if(c==='"'){if(quoted&&text[i+1]==='"'){field+='"';i++}else quoted=!quoted}
  else if(c===','&&!quoted){row.push(field);field=''}
  else if((c==='\n'||c==='\r')&&!quoted){
   if(c==='\r'&&text[i+1]==='\n')i++;
   row.push(field);field='';if(row.some(Boolean))rows.push(row);row=[];
  }else field+=c;
 }
 if(field||row.length){row.push(field);rows.push(row)}
 const head=rows.shift();return rows.map(r=>Object.fromEntries(head.map((h,i)=>[h,r[i]??''])));
}
const read=n=>csv(fs.readFileSync(at('data/kyiv/gtfs/'+n+'.txt'),'utf8'));
const routes=read('routes'),trips=read('trips'),stops=read('stops'),times=read('stop_times'),cal=read('calendar'),exceptions=read('calendar_dates'),info=read('feed_info')[0];
const stopMap=new Map(stops.map(s=>[s.stop_id,s]));
const timesByTrip=new Map(),tripsByRoute=new Map();
for(const t of times){if(!timesByTrip.has(t.trip_id))timesByTrip.set(t.trip_id,[]);timesByTrip.get(t.trip_id).push(t)}
for(const t of trips){if(!tripsByRoute.has(t.route_id))tripsByRoute.set(t.route_id,[]);tripsByRoute.get(t.route_id).push(t)}
const weekdays=['monday','tuesday','wednesday','thursday','friday','saturday','sunday'];
const calendars={start:info.feed_start_date,end:info.feed_end_date,services:{}};
for(const c of cal)calendars.services[c.service_id]={mask:weekdays.reduce((m,d,i)=>m|((c[d]==='1'?1:0)<<i),0),start:c.start_date,end:c.end_date,exceptions:{}};
for(const e of exceptions){
 const c=calendars.services[e.service_id]??={mask:0,start:'',end:'',exceptions:{}};
 c.exceptions[e.date]=Number(e.exception_type);
}
const used=new Set();
function id(key){
 let h=2166136261;for(const c of key)h=Math.imul(h^c.codePointAt(0),16777619)>>>0;
 let n=20000000000+h;while(used.has(n))n++;used.add(n);return n;
}
const types={'0':'tram','3':'bus','11':'trolleybus','1':'metro'};
const source='https://data.kyivcity.gov.ua/dataset/rozklad-rukhu-miskoho-elektrychnoho-ta-avtomobilnoho-transportu-dep-transport';
const date=info.feed_version.replace(/^(\d{4})(\d{2})(\d{2})$/,'$3.$2.$1');
const output=[];
for(const r of routes){
 const type=types[r.route_type];if(!type)continue;
 const patterns=new Map();
 for(const trip of tripsByRoute.get(r.route_id)??[]){
  const tt=[...(timesByTrip.get(trip.trip_id)??[])].sort((a,b)=>+a.stop_sequence-+b.stop_sequence);
  if(tt.length<2||tt.some(t=>!stopMap.has(t.stop_id)))continue;
  const key=tt.map(t=>t.stop_id).join(',');
  if(!patterns.has(key))patterns.set(key,{ids:tt.map(t=>t.stop_id),trips:[]});
  patterns.get(key).trips.push({trip,tt});
 }
 const groups=[...patterns.values()];
 const ends=g=>[stopMap.get(g.ids[0]).stop_name,stopMap.get(g.ids.at(-1)).stop_name];
 const records=[];
 for(const g of groups){
  const [first,last]=ends(g);
  let direction=first+' - '+last;
  const same=groups.filter(x=>ends(x).join('\u0000')===[first,last].join('\u0000'));
  if(same.length>1){
   const via=g.ids.slice(1,-1).map(x=>stopMap.get(x).stop_name);
   let distinguishing=via.find(n=>same.every(x=>x===g||!x.ids.slice(1,-1).some(id=>stopMap.get(id).stop_name===n)));
   direction+=' · через '+(distinguishing??via.join(', '));
  }
  for(let i=0;i<g.ids.length;i++){
   const stop=stopMap.get(g.ids[i]);
   const tripTimes=g.trips.map(({trip,tt})=>({tripId:trip.trip_id,serviceId:trip.service_id,
    arrival:tt[i].arrival_time,departure:tt[i].departure_time}));
   records.push({name:stop.stop_name,departure:'',day:'Щоденно',direction,source,updated:date,dateKind:'Версія GTFS',
    notes:'КП «Київпастранс». Контрольні точки GTFS.',published:true,expanded:true,
    lat:Number(stop.stop_lat),lng:Number(stop.stop_lon),hasPublishedTimes:tripTimes.length>0,tripTimes});
  }
 }
 output.push({id:id(r.route_id),type,number:r.route_short_name||r.route_id,name:r.route_long_name||r.route_short_name,stops:records});
}
const asset='android/app/src/main/assets/routes.json';
const current=JSON.parse(fs.readFileSync(at(asset),'utf8').replace(/^\uFEFF/,''));
const all=current.filter(r=>r.id<20000000000).concat(output);
const json=JSON.stringify(all);
const compact=all.map(r=>r.id>=20000000000&&r.id<25000000000?{...r,stops:r.stops.map(({tripTimes,...s})=>s)}:r);
fs.mkdirSync(at('android/app/src/main/assets/kyiv-schedules'),{recursive:true});
for(const r of output)fs.writeFileSync(at('android/app/src/main/assets/kyiv-schedules/'+r.id+'.json'),JSON.stringify(r.stops));
fs.writeFileSync(at(asset),JSON.stringify(compact));
fs.writeFileSync(at('server/src/main/resources/routes.json'),json);
fs.writeFileSync(at('android/app/src/main/assets/kyiv-calendars.json'),JSON.stringify(calendars));
fs.writeFileSync(at('data/kyiv/import-summary.json'),JSON.stringify({source,feed:info,routes:output.length,
 routesWithStops:output.filter(r=>r.stops.length).length,patterns:output.reduce((n,r)=>n+new Set(r.stops.map(s=>s.direction)).size,0),
 trips:trips.length,stopTimes:times.length},null,2));
console.log('Kyiv routes:',output.length,'with stops:',output.filter(r=>r.stops.length).length,'total JSON bytes:',Buffer.byteLength(json),
 'largest route bytes:',Math.max(...output.map(r=>Buffer.byteLength(JSON.stringify(r.stops)))));

