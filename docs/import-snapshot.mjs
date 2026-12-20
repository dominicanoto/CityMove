import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "..");
const snap = path.join(root, "data/transportkh-snapshot");
const read = p => JSON.parse(fs.readFileSync(p, "utf8").replace(/^\uFEFF/, ""));
const write = (p, v) => fs.writeFileSync(p, JSON.stringify(v));
const manifest = read(path.join(snap, "manifest.json"));
const asset = path.join(root, "android/app/src/main/assets/routes.json");
const old = read(path.join(snap, "citymove-existing/routes.json"));
const patterns = read(path.join(root, "android/app/src/main/assets/patterns.json"));
const patternMap = new Map(patterns.map(p => [p.type + ":" + p.number.toUpperCase(), p]));
const norm = s => String(s ?? "").toLocaleLowerCase("uk")
  .replace(/^(станція метро|станція|ст\.\s*м\.|вулиця|вул\.|проспект|просп\.|пр\.|бульвар|бул\.|площа|пл\.)\s*/u, "")
  .replace(/i/gu, "і").replace(/(\d+)-й/gu, "$1").replace(/[^\p{L}\p{N}]/gu, "");
const routeKey = (type, n) => type + ":" + String(n).replace(/^[МM](?=\d)/u, "").toUpperCase().trim();
const dateOf = s => {
  const m = String(s ?? "").match(/(\d{2})\.(\d{2})\.(\d{4})/);
  return m ? m[3] + "-" + m[2] + "-" + m[1] : "";
};
const oldMap = new Map(old.map(r => [routeKey(r.type, r.number), r]));
const usedIds = new Set(old.map(r => r.id));
function newId(key) {
  let h = 2166136261;
  for (const c of key) h = Math.imul(h ^ c.codePointAt(0), 16777619) >>> 0;
  let id = 700000 + h;
  while (usedIds.has(id)) id++;
  usedIds.add(id); return id;
}
function times(hours) {
  return (hours ?? []).flatMap(h => (h.minutes ?? []).map(m =>
    String(h.hour).padStart(2, "0") + ":" + String(m).padStart(2, "0")))
    .filter(t => /^\d{2}:\d{2}[A-Za-zА-Яа-я*]*$/u.test(t));
}
function day(name) {
  return ({"БУДНІ ДНІ":"Будні","ВИХІДНІ ДНІ":"Вихідні","ЩОДЕННО":"Щоденно",
    "СУБОТА":"Субота","НЕДІЛЯ":"Неділя"})[String(name).toUpperCase()] || "";
}
// Align published stops to the separately sourced stop sequence, retaining all published times.
function align(stops, pattern) {
  if (!pattern?.directions?.length || stops.length < 2) return stops;
  const score = p => (norm(p[0]) === norm(stops[0].name) ? 8 : 0) +
    (norm(p.at(-1)) === norm(stops.at(-1).name) ? 8 : 0) +
    stops.filter(s => p.some(n => norm(n) === norm(s.name))).length;
  const p = [...pattern.directions].sort((a,b) => score(b)-score(a))[0];
  if (score(p) < 18) return stops;
  const a = p.map(norm), b = stops.map(s => norm(s.name));
  const dp = Array.from({length:a.length+1}, () => Array(b.length+1).fill(0));
  for(let i=a.length-1;i>=0;i--) for(let j=b.length-1;j>=0;j--)
    dp[i][j] = a[i] === b[j] ? 1+dp[i+1][j+1] : Math.max(dp[i+1][j],dp[i][j+1]);
  const out=[]; let i=0,j=0;
  while(i<a.length || j<b.length) {
    if(i<a.length && j<b.length && a[i] === b[j]) {out.push(stops[j]); i++;j++;}
    else if(i<a.length && (j===b.length || dp[i+1][j] >= dp[i][j+1])) {out.push({name:p[i++], time:[]});}
    else {out.push(stops[j++]);}
  }
  return out;
}
const report = {surfaceUpdated:[],surfaceSkipped:[],metroUpdated:[],metroSkipped:[]};
for (const page of manifest.pages.filter(p => p.kind !== "metro" && p.status === "saved")) {
  const data = read(path.join(snap, page.file));
  const key=routeKey(page.kind,data.routeNumber), previous=oldMap.get(key);
  const groups=data.schedules ?? [];
  const dates=groups.map(g => dateOf(g.notes));
  const oldDates=(previous?.stops ?? []).map(s => dateOf(s.updated)).filter(Boolean);
  const latestOld=oldDates.sort().at(-1) ?? "";
  if(!groups.length || groups.some(g => !day(g.name) || g.terminals?.length !== 2 ||
      norm(g.terminals[0]?.name) === norm(g.terminals[1]?.name)) ||
      dates.some(d => !d || d < "2026-01-01" || d < latestOld)) {
    report.surfaceSkipped.push(key); continue;
  }
  const stops=[];
  groups.forEach((g, gi) => g.terminals.forEach((t, ti) => {
    const other=g.terminals[1-ti].name, direction=t.name+" - "+other;
    const list=[{name:t.name,time:times(t.times)}, ...(t.intermediates ?? []).map(s=>({name:s.name,time:times(s.times)}))];
    if(norm(list.at(-1).name)!==norm(other)) list.push({name:other,time:[]});
    const aligned=align(list,patternMap.get(key));
    for(const s of aligned) stops.push({name:s.name,departure:s.time.join(", "),day:day(g.name),
      direction,source:page.url,updated:dates[gi].split("-").reverse().join("."),
      dateKind:"Графік від",notes:g.notes ?? "",published:true});
  }));
  const route={id:previous?.id ?? newId(key),type:page.kind,number:previous?.number ?? data.routeNumber,
    name:previous?.name ?? groups[0].terminals.map(t=>t.name).join(" - "),stops};
  oldMap.set(key,route); report.surfaceUpdated.push(key);
}
const official=read(path.join(snap,"metro-official/manifest.json"));
const stations=official.pages.filter(p=>p.status==="saved").map(p=>read(path.join(snap,"metro-official",p.file)));
const lines=[["red","1","Холодна гора","Індустріальна"],["blue","2","Історичний музей","Салтівська"],
  ["green","3","Метробудівників","Перемога"]];
for(const [line,num,start,end] of lines) {
  const key=routeKey("metro",num), previous=oldMap.get(key);
  const lineStations=stations.filter(s=>s.line===line);
  const unique=[...new Map(lineStations.map(s=>[norm(s.title.replace(/^Станція\s*«|».*$/gu,"")),s])).values()];
  const stationMap=new Map(unique.map(s=>[norm(s.title.replace(/^Станція\s*«|».*$/gu,"")),s]));
  const firstDirection=previous?.stops?.[0]?.direction;
  const ordered=(previous?.stops ?? []).filter(s=>s.direction===firstDirection && s.day===previous.stops[0].day)
    .map(s=>s.name);
  const order=[...new Map(ordered.map(n=>[norm(n),n])).values()];
  if(order.length !== stationMap.size || order.some(n=>!stationMap.has(norm(n)))) {
    report.metroSkipped.push(key); continue;
  }
  const stops=[];
  for(const serviceDay of ["weekday","weekend"]) for(const reverse of [false,true]) {
    const names=reverse?[...order].reverse():order, target=reverse?start:end;
    const direction=reverse?end+" - "+start:start+" - "+end;
    for(const n of names) {
      const station=stationMap.get(norm(n));
      const record=lineStations.find(s=>s.day===serviceDay &&
        norm(s.title.replace(/^Станція\s*«|».*$/gu,""))===norm(n));
      const heading=record?.directions?.find(d=>norm(d.heading.split("«")[1]?.split("»")[0])===norm(target));
      stops.push({name:n,departure:times(heading?.rows).join(", "),day:serviceDay==="weekday"?"Будні":"Вихідні",
        direction,source:"https://www.metro.kharkiv.ua/hkrafiky-krukhu-poizdiv/",
        updated:new Date(official.collectedAtUtc).toLocaleDateString("uk-UA",{timeZone:"Europe/Kyiv"}),dateKind:"Знімок від",notes:"Офіційний графік метрополітену.",published:true});
    }
  }
  oldMap.set(key,{...previous,stops}); report.metroUpdated.push(key);
}
const result=[...oldMap.values()].sort((a,b)=>a.id-b.id);
write(asset,result);
write(path.join(root,"server/src/main/resources/routes.json"),result);
fs.writeFileSync(path.join(root,"docs/schedule-import-report.json"),JSON.stringify(report,null,2));
console.log(JSON.stringify({routes:result.length,surfaceUpdated:report.surfaceUpdated.length,
  surfaceSkipped:report.surfaceSkipped.length,metroUpdated:report.metroUpdated,metroSkipped:report.metroSkipped}));
