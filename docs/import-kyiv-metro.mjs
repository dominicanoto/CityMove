import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
const root=path.resolve(path.dirname(fileURLToPath(import.meta.url)),'..'),at=p=>path.join(root,p);
const read=p=>JSON.parse(fs.readFileSync(at(p),'utf8').replace(/^\uFEFF/,''));
const attrs=n=>read('data/kyiv/metro-'+n+'.json').features.map(f=>f.attributes);
const edges=attrs(5),times=attrs(20),intervals=attrs(19),stations=read('data/kyiv/metro-4.json').features;
const lines=['Святошинсько-Броварська','Оболонсько-Теремківська','Сирецько-Печерська'];
const source='https://data.kyivcity.gov.ua/dataset/rozklad-rukhu-miskoho-elektrychnoho-ta-avtomobilnoho-transportu-dep-transport/resource/b7429519-c76d-4a10-a898-896fddf2f37e';
const routes=lines.map((line,index)=>{
 const records=[];
 for(const dir of ['Прямий','Зворотній']){
  const e=edges.filter(x=>x.num_route===line&&x.napryamok===dir).sort((a,b)=>a.order_-b.order_);
  if(!e.length)continue;
  if(e.some((x,i)=>i>0&&e[i-1].to_code1!==x.from_code1))throw Error('Disconnected line '+line+' '+dir);
  const codes=[e[0].from_code1,...e.map(x=>x.to_code1)];
  const direction=e[0].from_stop_+' - '+e.at(-1).to_stop_;
  for(const code of codes){
   const s=times.find(x=>x.code1===code&&x.line===line&&x.napryamok===dir);
   const station=stations.find(f=>f.attributes.code1===code);
   const lineIntervals=intervals.filter(x=>x.line===line).sort((a,b)=>a.timeperiod.localeCompare(b.timeperiod)).map(x=>({
    period:x.timeperiod,
    weekdays:dir==='Прямий'?x.st_weekday:x.rv_weekday,
    weekends:dir==='Прямий'?x.st_holiday:x.rv_holiday
   }));
   const t=[s?.first_trn1,s?.last_trn1].filter(x=>typeof x==='string'&&/^\d{2}:\d{2}$/.test(x));
   records.push({name:s?.name??station?.attributes.name??code,departure:t.join(', '),day:'Дні не вказано',direction,
    source,updated:'',dateKind:'',published:true,expanded:true,firstLastOnly:true,firstTime:s?.first_trn1??"",lastTime:s?.last_trn1??"",
    headways:lineIntervals,
    notes:'Київський метрополітен. Опубліковано перший/останній поїзд та інтервал руху за годинами; окремі часи кожного поїзда не надано.',
    ...(station?.geometry?{lat:station.geometry.y,lng:station.geometry.x}:{})});
  }
 }
 return {id:25000000000+index,type:'metro',number:'М'+(index+1),name:line,stops:records};
});
const serverAsset='server/src/main/resources/routes.json';
const all=read(serverAsset).filter(r=>r.id<25000000000||r.id>25000000002).concat(routes);
const json=JSON.stringify(all);
const compact=all.map(r=>r.id>=20000000000&&r.id<25000000000?{...r,stops:r.stops.map(({tripTimes,...s})=>s)}:r);
const asset='android/app/src/main/assets/routes.json';
fs.writeFileSync(at(asset),JSON.stringify(compact));fs.writeFileSync(at(serverAsset),json);
console.log('Kyiv metro lines:',routes.length,'directional station records:',routes.reduce((n,r)=>n+r.stops.length,0));

