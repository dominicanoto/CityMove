import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const dir=path.join(root,'data/kyiv/gtfs');
function csv(text){
 text=text.replace(/^\uFEFF/,''); const rows=[];let row=[],field='',quoted=false;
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
const read=n=>csv(fs.readFileSync(path.join(dir,n+'.txt'),'utf8'));
const routes=read('routes'),trips=read('trips'),stops=read('stops'),times=read('stop_times'),cal=read('calendar'),exceptions=read('calendar_dates'),info=read('feed_info')[0];
const stats={routes:routes.length,trips:trips.length,stops:stops.length,stopTimes:times.length,services:cal.length,
 types:Object.fromEntries([...new Set(routes.map(r=>r.route_type))].map(t=>[t,routes.filter(r=>r.route_type===t).length])),
 feed:info,calendarStart:[...new Set(cal.map(c=>c.start_date))].sort()[0],calendarEnd:[...new Set(cal.map(c=>c.end_date))].sort().at(-1),
 exceptions:exceptions.length,largestRouteTrips:Math.max(...routes.map(r=>trips.filter(t=>t.route_id===r.route_id).length))};
console.log(JSON.stringify(stats,null,2));

const byTrip=new Map();for(const t of times){if(!byTrip.has(t.trip_id))byTrip.set(t.trip_id,[]);byTrip.get(t.trip_id).push(t)}
const byRoute=new Map();for(const t of trips){if(!byRoute.has(t.route_id))byRoute.set(t.route_id,new Set());byRoute.get(t.route_id).add((t.direction_id||'')+'|'+(byTrip.get(t.trip_id)||[]).sort((a,b)=>+a.stop_sequence-+b.stop_sequence).map(x=>x.stop_id).join(','))}
console.log('patterns', [...byRoute.values()].reduce((s,x)=>s+x.size,0),'max',Math.max(...[...byRoute.values()].map(x=>x.size)));
console.log('routes with no trips',routes.filter(r=>!byRoute.has(r.route_id)).length,'trip lengths', [...byTrip.values()].reduce((s,x)=>(s[x.length]=(s[x.length]||0)+1,s),{}));
console.log('time min/max', times.map(x=>x.departure_time).sort().at(0),times.map(x=>x.departure_time).sort().at(-1));
