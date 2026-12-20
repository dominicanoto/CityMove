import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..');
const at=p=>path.join(root,p);
const read=p=>JSON.parse(fs.readFileSync(at(p),'utf8').replace(/^\uFEFF/,''));
const asset='android/app/src/main/assets/routes.json';
const routes=read(asset), coords=read('data/ground-stop-coordinates.json');
const norm=s=>String(s??'').toLowerCase().replace(/i/g,'і').replace(/^(станція метро|станція|ст\.\s*м\.?|м\.|вулиця|вул\.|проспект|просп\.|пр\.|бульвар|бул\.)\s*/u,'').replace(/[^\p{L}\p{N}]/gu,'');
function alignment(stops,points){
 const a=stops.map(s=>norm(s.name)),b=points.map(p=>norm(p.name));
 const dp=Array.from({length:a.length+1},()=>new Uint16Array(b.length+1));
 for(let i=a.length-1;i>=0;i--)for(let j=b.length-1;j>=0;j--)
  dp[i][j]=a[i]===b[j]?1+dp[i+1][j+1]:Math.max(dp[i+1][j],dp[i][j+1]);
 let i=0,j=0;const pairs=[];
 while(i<a.length&&j<b.length){
  if(a[i]===b[j]){pairs.push([i,j]);i++;j++}
  else if(dp[i+1][j]>=dp[i][j+1])i++;else j++;
 }
 return {points,pairs,score:pairs.length};
}
let count=0,groups=0;
for(const r of routes.filter(r=>r.type!=='metro')){
 const c=coords.find(c=>c.type===r.type&&c.number.toUpperCase()===r.number.toUpperCase());
 if(!c)continue;
 const groupsMap=new Map();
 for(const s of r.stops){
  delete s.lat;delete s.lng;delete s.coordinateSource;
  const k=JSON.stringify([s.direction,s.day,s.source,s.updated,s.dateKind,s.notes,s.published]);
  if(!groupsMap.has(k))groupsMap.set(k,[]);groupsMap.get(k).push(s);
 }
 for(const stops of groupsMap.values()){
  const candidates=c.directions.map(p=>alignment(stops,p)).sort((a,b)=>b.score-a.score);
  const best=candidates[0];
  if(!best||best.score<3)continue;
  if(candidates[1]?.score===best.score)continue;
  for(const [i,j] of best.pairs){
   const p=best.points[j];
   if(p.lat<49.7||p.lat>50.2||p.lng<35.9||p.lng>36.6)continue;
   Object.assign(stops[i],{lat:p.lat,lng:p.lng,coordinateSource:c.source});count++;
  }
  groups++;
 }
}
const json=JSON.stringify(routes);
fs.writeFileSync(at(asset),json);fs.writeFileSync(at('server/src/main/resources/routes.json'),json);
console.log('Geocoded stop records:',count,'schedule groups:',groups);

