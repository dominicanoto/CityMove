import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import assert from 'node:assert/strict';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const read=p=>JSON.parse(fs.readFileSync(path.join(root,p),'utf8').replace(/^\uFEFF/,''));
const a=read('android/app/src/main/assets/routes.json');
const b=read('server/src/main/resources/routes.json');
const old=read('data/ground-baseline.json');
const compactServer=b.map(r=>r.id>=20000000000&&r.id<25000000000?{...r,stops:r.stops.map(({tripTimes,...s})=>s)}:r);
assert.deepEqual(a,compactServer);
assert.deepEqual(a.filter(r=>r.id<20000000000&&r.type==='metro'),old.filter(r=>r.type==='metro'));
assert.equal(new Set(a.map(r=>r.id)).size,a.length);
for(const r of a.filter(r=>r.id<20000000000)){
 assert.ok(r.stops.length,r.type+':'+r.number);
 for(const s of r.stops){
  assert.ok(s.name&&s.direction&&s.day);
  for(const t of (s.departure||'').split(', ').filter(Boolean))
   assert.match(t,/^([01]\d|2[0-3]):[0-5]\d[\p{L}*]*$/u);
 }
}
console.log('Validated '+a.length+' routes; metro unchanged.');

