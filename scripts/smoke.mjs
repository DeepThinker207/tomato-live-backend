import {createHmac, randomUUID, randomInt} from 'node:crypto';
import {setTimeout as wait} from 'node:timers/promises';

const base = new URL(process.argv[2] || 'http://localhost:8081');
const secret = process.env.PAYMENT_WEBHOOK_SECRET;
if (!secret) throw Error('Set PAYMENT_WEBHOOK_SECRET');
if (base.protocol !== 'https:' && !['localhost','127.0.0.1'].includes(base.hostname))
  throw Error('Remote targets require HTTPS');

async function api(path, actor, data, extra = {}) {
  const headers = {'Content-Type': 'application/json', ...extra};
  if (actor) headers.Authorization = 'Bearer ' + actor.token;
  const response = await fetch(new URL('/api/' + path, base), {
    method: data ? 'POST' : 'GET', headers, redirect: 'error',
    body: data && JSON.stringify(data), signal: AbortSignal.timeout(10000)
  });
  if (!response.ok) throw Error(path + ' HTTP ' + response.status);
  return response.json();
}

const near = {lat: 20 + randomInt(1000000)/100000, lng: 76 + randomInt(1000000)/100000};
const {riders:[r], restaurants:[shop], customers:[buyer]} = await api('eval/actors', null,
  {riders:1, restaurants:1, customers:1, near, rider_capacity:1});
const rider = 'riders/' + r.id;
await api(rider + '/location', r, {latitude:near.lat, longitude:near.lng});
const order = await api('orders', buyer, {
  restaurantId:shop.id, items:[{itemName:'Dosa', quantity:1, unitPrice:99}]
}, {'Idempotency-Key': randomUUID()});
if (order.status !== 'PAYMENT_PENDING' || order.total !== 99) throw Error('Unexpected new order');
const event = {id:randomUUID(), type:'payment.succeeded', data:{order_id:order.id, amount:order.total}};
const ts = Math.floor(Date.now()/1000);
const mac = createHmac('sha256', secret).update(ts + '.' + JSON.stringify(event)).digest('hex');
await api('payments/webhook', null, event, {'X-Signature':'t=' + ts + ',v1=' + mac});
const path = 'orders/' + order.id;
async function change(actor, status) {
  if ((await api(path + '/status', actor, {status})).status !== status) throw Error(status);
  console.log(status);
}
await change(shop,'ACCEPTED');
await change(shop,'READY');
let offer;
for (let i=0; i<40 && !offer; i++) {
  await wait(500);
  offer = (await api(rider + '/offers', r)).offers.find(o => o.order_id === order.id);
}
if (!offer) throw Error('No matching offer within 40 polls');
await api(rider + '/offers/' + offer.offer_id + '/accept', r, {});
const auth = {Authorization:'Bearer ' + buyer.token, Accept:'text/event-stream'};
const stream = await fetch(new URL('/api/' + path + '/track', base),
  {headers:auth, signal:AbortSignal.timeout(30000), redirect:'error'});
if (!stream.ok) throw Error('Tracking HTTP ' + stream.status);
const reader = stream.body.pipeThrough(new TextDecoderStream()).getReader();
async function until(pattern) {
  let text = '';
  while (!text.includes(pattern)) {
    const chunk = await reader.read();
    if (chunk.done) throw Error('Tracking ended early');
    text += chunk.value;
  }
  return text;
}
const initial = await until('\n\n');
if (!initial.includes('event:snapshot') || !initial.includes(r.id)) throw Error('Missing assignment');
const help = await api('support/ask', buyer, {orderId:order.id, question:'Where is my order?'});
if (help.facts.status !== 'READY' || help.facts.riderId !== r.id ||
    !['FALLBACK','AI_TOOL'].includes(help.source)) throw Error('Ungrounded support response');
console.log('Support', help.source);
await change(r,'PICKED_UP');
await until('PICKED_UP');
await change(r,'DELIVERED');
await until('DELIVERED');
await reader.cancel();
console.log('Tracking PASS');
if ((await api(path, buyer)).status !== 'DELIVERED') throw Error('Customer readback failed');
console.log('PASS', base.origin);
