import {randomUUID} from 'node:crypto';
import {setTimeout as wait} from 'node:timers/promises';
import {parseArgs} from 'node:util';
import {pathToFileURL} from 'node:url';
import {signedPayment} from './payment.mjs';

const defaults = {riders:100, orders:200, restaurants:4, customers:20, capacity:2,
  duration:180, concurrency:12, 'ping-ms':5000, 'poll-ms':2000, seed:42, expire:0, 'spread-ms':0};

export function options(args) {
  const config = Object.fromEntries(Object.keys(defaults).map(k => [k,{type:'string'}]));
  const {values} = parseArgs({args, options:{...config,'base-url':{type:'string'}}});
  const base = new URL(values['base-url'] ?? 'http://localhost:8081');
  if (base.protocol !== 'https:' && !(base.protocol === 'http:' &&
      ['localhost','127.0.0.1'].includes(base.hostname))) throw Error('HTTPS required');
  const result = {base};
  for (const [key,value] of Object.entries(defaults)) {
    const n = Number(values[key] ?? value);
    const max = {orders:10000, capacity:20, concurrency:100, duration:3600,
      'ping-ms':60000,'poll-ms':30000,seed:2147483647,expire:10000,'spread-ms':3600000}[key] ?? 200;
    const min = key === 'ping-ms' || key === 'poll-ms' ? 250 : value === 0 ? 0 : 1;
    if (!Number.isSafeInteger(n) || n < min || n > max) throw Error('Invalid --' + key);
    result[key] = n;
  }
  return result;
}

export function ledger(capacity) {
  const assigned = new Map(), active = new Map(), latencies = [];
  let duplicates = 0, violations = 0;
  return {
    accept(order, rider, ms) {
      if (assigned.has(order)) { duplicates++; return; }
      assigned.set(order,rider);
      latencies.push(ms);
      active.set(rider,(active.get(rider) ?? 0) + 1);
      if (active.get(rider) > capacity) violations++;
    },
    release(order) {
      const rider = assigned.get(order);
      if (!rider) throw Error('Unexpected release');
      active.set(rider,active.get(rider)-1);
      assigned.set(order,null);
    },
    report() {
      const sorted = [...latencies].sort((a,b) => a-b);
      const percentile = p => sorted[Math.ceil(sorted.length*p)-1] ?? null;
      return {assigned:assigned.size,duplicateAssignments:duplicates,capacityViolations:violations,
        assignmentMs:{average:sorted.length ? Math.round(sorted.reduce((a,b)=>a+b)/sorted.length) : null,
          p50:percentile(.5),p95:percentile(.95),p99:percentile(.99)}};
    }
  };
}

async function run(o) {
  const secret = process.env.PAYMENT_WEBHOOK_SECRET;
  if (!secret) throw Error('Set PAYMENT_WEBHOOK_SECRET');
  let seed = o.seed;
  const random = () => (seed = (Math.imul(1664525,seed)+1013904223) >>> 0)/2**32;
  const near = {lat:20+random()*10,lng:72+random()*10};
  const stats = {submitted:0,created:0,paid:0,delivered:0,failedRequests:0,retries:0,expiredOffers:0};
  const errors = {}, ready = new Map(), skipped = new Map(), ignored = new Set();
  const book = ledger(o.capacity);
  const start = Date.now(), end = start + o.duration*1000;
  const pause = ms => wait(Math.max(0,Math.min(ms,end-Date.now())));
  let busy = 0;
  const queue = [];
  async function api(path,actor,data,extra={},retry=false) {
    if (busy >= o.concurrency) await new Promise(resolve => queue.push(resolve));
    else busy++;
    try {
      for (let attempt=0; ; attempt++) {
        if (Date.now() >= end) throw Error('deadline');
        const headers = {'Content-Type':'application/json',...extra};
        if (actor) headers.Authorization = 'Bearer '+actor.token;
        let status = 0;
        try {
          const response = await fetch(new URL('/api/'+path,o.base), {method:data?'POST':'GET',
            headers,body:JSON.stringify(data),redirect:'error',
            signal:AbortSignal.timeout(Math.max(1,Math.min(15000,end-Date.now())))});
          status = response.status;
          if (response.ok) return await response.json();
          await response.body?.cancel();
          throw Error('HTTP');
        } catch {
          stats.failedRequests++;
          const code = status || 'transport';
          errors[code] = (errors[code] ?? 0)+1;
          if (!retry || attempt || (status && status < 500)) throw Error('request failed');
          stats.retries++;
          await pause(200);
        }
      }
    } finally {
      if (queue.length) queue.shift()();
      else busy--;
    }
  }
  const {riders,restaurants,customers} = await api('eval/actors',null,
    {riders:o.riders,restaurants:o.restaurants,customers:o.customers,near,rider_capacity:o.capacity});
  const riderPath = r => 'riders/'+r.id;
  const transition = (id,actor,status) => api('orders/'+id+'/status',actor,{status});
  const positions = riders.map((r,i) => ({r,i,phase:random()*6.28,step:0}));
  function ping(p) {
    const angle = p.phase + p.step++*.04;
    return api(riderPath(p.r)+'/location',p.r,
      {latitude:near.lat+.006*Math.cos(angle),longitude:near.lng+.006*Math.sin(angle)});
  }
  await Promise.all(positions.map(ping));
  const launch = Date.now();
  let next = 0;
  async function producer() {
    while (next < o.orders && Date.now()<end) {
      const i = next++;
      await pause(launch+Math.floor(o['spread-ms']*i/o.orders)-Date.now());
      if (Date.now()>=end) break;
      const shop = restaurants[i%restaurants.length], buyer = customers[i%customers.length];
      stats.submitted++;
      try {
        const order = await api('orders',buyer,{restaurantId:shop.id,
          deliveryLatitude:near.lat+.01+(i%10)*.001,deliveryLongitude:near.lng+.01,
          items:[{itemName:'Dosa',quantity:1,unitPrice:99}]},{'Idempotency-Key':randomUUID()},true);
        stats.created++;
        const payment = signedPayment(order,secret);
        await api('payments/webhook',null,payment.event,payment.headers,true);
        stats.paid++;
        await transition(order.id,shop,'ACCEPTED');
        await transition(order.id,shop,'READY');
        ready.set(order.id,Date.now());
      } catch { /* Count failed attempts in api. Continue independent orders. */ }
    }
  }
  let producing = true;
  const running = () => Date.now()<end && (producing || ready.size>stats.delivered);
  async function handle(r,offer) {
    const {order_id:id,offer_id:key} = offer;
    if (!ready.has(id) || ignored.has(key)) return;
    if (!skipped.has(id) && skipped.size<o.expire) {
      skipped.set(id,key);
      ignored.add(key);
      return;
    }
    if (skipped.get(id) && skipped.get(id)!==key) {
      stats.expiredOffers++;
      skipped.set(id,null);
    }
    const accepted = await api(riderPath(r)+'/offers/'+key+'/accept',r,{});
    if (accepted.order_id!==id || accepted.rider_id!==r.id) throw Error('Assignment mismatch');
    book.accept(id,r.id,Date.now()-ready.get(id));
    await pause(800);
    await transition(id,r,'PICKED_UP');
    await pause(1800);
    await transition(id,r,'DELIVERED');
    book.release(id);
    stats.delivered++;
  }
  async function repeat(interval,fn) {
    while (running()) {
      const tick = Date.now();
      try { await fn(); } catch (error) {
        if (!['request failed','deadline'].includes(error.message)) throw error;
      }
      await pause(tick+interval-Date.now());
    }
  }
  const production = Promise.all(Array.from({length:o.concurrency},producer))
    .finally(()=>{producing=false;});
  await Promise.all([production,...positions.flatMap(p => [
    repeat(o['ping-ms'],()=>ping(p)),
    repeat(o['poll-ms'],async()=>{
      const {offers} = await api(riderPath(p.r)+'/offers',p.r,undefined,{},true);
      await Promise.all(offers.map(offer=>handle(p.r,offer).catch(error=>{
        if (!['request failed','deadline'].includes(error.message)) throw error;
      })));
    })
  ])]);
  const seconds = (Date.now()-start)/1000;
  const summary = {...stats,...book.report(),errors,seconds,deliveredPerSecond:stats.delivered/seconds};
  console.log(JSON.stringify(summary,null,2));
  if (summary.delivered!==o.orders || summary.duplicateAssignments || summary.capacityViolations ||
      summary.expiredOffers<o.expire) process.exitCode=1;
}

if (process.argv[1] && import.meta.url===pathToFileURL(process.argv[1]).href) {
  run(options(process.argv.slice(2))).catch(error=>{
    console.error('Simulator stopped:',error.message);
    process.exitCode=1;
  });
}
