import fs from 'node:fs';
import path from 'node:path';
import assert from 'node:assert/strict';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const read=p=>JSON.parse(fs.readFileSync(path.join(root,p),'utf8').replace(/^\uFEFF/,''));
const routes=read('android/app/src/main/assets/routes.json');
const server=read('server/src/main/resources/routes.json');
const baseline=read('data/ground-baseline.json');
const calendar=read('android/app/src/main/assets/kyiv-calendars.json');
const summary=read('data/kyiv/import-summary.json');
const compactServer=server.map(r=>r.id>=20000000000&&r.id<25000000000?{...r,stops:r.stops.map(({tripTimes,...s})=>s)}:r);
assert.deepEqual(routes,compactServer);
assert.equal(new Set(routes.map(r=>r.id)).size,routes.length);
assert.deepEqual(routes.filter(r=>r.id<20000000000&&r.type==='metro'),baseline.filter(r=>r.type==='metro'));
const surface=routes.filter(r=>r.id>=20000000000&&r.id<25000000000);
const metro=routes.filter(r=>r.id>=25000000000&&r.id<=25000000002);
assert.equal(surface.length,summary.routes);
assert.equal(surface.filter(r=>r.stops.length).length,summary.routesWithStops);
assert.equal(metro.length,3);
assert.ok(metro.every(r=>r.stops.length&&r.stops.every(s=>s.firstLastOnly&&s.headways?.length===18)));
let timings=0;
for(const route of surface){
 const path=`android/app/src/main/assets/kyiv-schedules/${route.id}.json`;
 const detailed=JSON.parse(fs.readFileSync(path,'utf8'));
 assert.equal(detailed.length,route.stops.length);
 for(let i=0;i<route.stops.length;i++) assert.equal(route.stops[i].hasPublishedTimes,detailed[i].tripTimes?.length>0);
 for(const s of detailed){
  assert.ok(s.name&&s.direction);
  assert.ok(Array.isArray(s.tripTimes)&&s.tripTimes.length);
  for(const t of s.tripTimes){
   assert.ok(calendar.services[t.serviceId], 'Unknown service '+t.serviceId);
   for(const v of [t.arrival,t.departure]) if(v) assert.match(v,/^\d{2}:[0-5]\d:[0-5]\d$/);
   timings++;
  }
 }
}
assert.equal(timings,summary.stopTimes);
console.log('Validated Kyiv: '+surface.length+' surface routes, '+metro.length+' metro lines, '+timings+' stop times. Kharkiv metro unchanged.');
