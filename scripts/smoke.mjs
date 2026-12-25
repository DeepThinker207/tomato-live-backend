import {createHmac, randomUUID, randomInt} from 'node:crypto';
import {setTimeout as wait} from 'node:timers/promises';
import http from 'node:http';
import https from 'node:https';
import {once} from 'node:events';
import {events} from './sse.mjs';

const base = new URL(process.argv[2] || 'http://localhost:8081');
const secret = process.env.PAYMENT_WEBHOOK_SECRET;
if (!secret) throw Error('Set PAYMENT_WEBHOOK_SECRET');
if (base.protocol !== 'https:' && !['localhost','127.0.0.1'].includes(base.hostname))
  throw Error('Remote targets require HTTPS');

async function api(path, actor, data, extra = {}) {
  const headers = {'Content-Type': 'application/json', ...extra};
  if (actor) headers.Authorization = 'Bearer ' + actor.token;
  const method = data ? 'POST' : 'GET';
  const label = method + ' /api/' + path;
  const start = Date.now();
  const signal = AbortSignal.timeout(10000);
  console.log('REQUEST', label);
  try {
    const response = await fetch(new URL('/api/' + path, base), {
      method, headers, redirect: 'error', body: data && JSON.stringify(data), signal
    });
    console.log(label, response.status, Date.now() - start + 'ms');
    if (!response.ok) {
      await response.body?.cancel();
      throw Error(label + ' HTTP ' + response.status);
    }
    return await response.json();
  } catch (error) {
    if (signal.aborted) throw Error(label + ' timed out after ' + (Date.now() - start) + 'ms');
    throw error;
  }
}

const near = {lat: 20 + randomInt(1000000)/100000, lng: 76 + randomInt(1000000)/100000};
const {riders:[r], restaurants:[shop], customers:[buyer]} = await api('eval/actors', null,
  {riders:1, restaurants:1, customers:1, near, rider_capacity:1});
const rider = 'riders/' + r.id;
await api(rider + '/location', r, {latitude:near.lat, longitude:near.lng});
const order = await api('orders', buyer, {
  restaurantId:shop.id, deliveryLatitude:near.lat + 0.03, deliveryLongitude:near.lng,
  items:[{itemName:'Dosa', quantity:1, unitPrice:99}]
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
const trackUrl = new URL('/api/' + path + '/track', base);
const label = 'GET ' + trackUrl.pathname;
const started = Date.now();
const signal = AbortSignal.timeout(30000);
console.log('REQUEST', label);
// Keep long-lived SSE out of fetch's shared HTTP/2 pool on Node 26.
const transport = base.protocol === 'https:' ? https : http;
const request = transport.get(trackUrl, {agent:false, headers:auth, signal});
let stream, reader;
// once(request, 'response') only handles request errors until headers arrive.
request.on('error', error => stream?.destroy(error));
async function nextEvent(name, status) {
  for (;;) {
    const {value, done} = await reader.next();
    if (done) throw Error(label + ' ended before ' + (status ?? name));
    if (value.name !== name) continue;
    if (status && value.data.status !== status) {
      throw Error(label + ' expected ' + status + ' event');
    }
    console.log('SSE', name, status ?? '', Date.now() - started + 'ms');
    return value.data;
  }
}
try {
  [stream] = await once(request, 'response');
  console.log(label, stream.statusCode, Date.now() - started + 'ms');
  if (stream.statusCode !== 200 || !stream.headers['content-type']?.startsWith('text/event-stream')) {
    throw Error(label + ' expected SSE, HTTP ' + stream.statusCode);
  }
  stream.setEncoding('utf8');
  reader = events(stream);
  const initial = await nextEvent('snapshot');
  if (initial.orderId !== order.id || initial.status !== 'READY' ||
      initial.paymentStatus !== 'SUCCEEDED' || initial.riderId !== r.id) {
    throw Error('Unexpected tracking snapshot');
  }
  if (!(initial.deliveryEtaSeconds > 0)) throw Error('Missing delivery ETA');
  console.log('INITIAL SNAPSHOT PARSED');
  const help = await api('support/ask', buyer, {orderId:order.id, question:'Where is my order?'});
  if (help.facts.orderId !== order.id || help.facts.status !== 'READY' || help.facts.riderId !== r.id ||
      help.facts.deliveryEtaSeconds !== initial.deliveryEtaSeconds ||
      !['FALLBACK','AI_TOOL'].includes(help.source)) throw Error('Ungrounded support response');
  console.log('Support', help.source);
  for (const status of ['PICKED_UP', 'DELIVERED']) {
    await change(r, status);
    await nextEvent('status', status);
    const snapshot = await nextEvent('snapshot', status);
    if (status === 'PICKED_UP') {
      await api(rider + '/location', r, {latitude:near.lat + 0.02, longitude:near.lng});
      const moved = await nextEvent('snapshot', status);
      if (moved.pickupEtaSeconds !== null || !(moved.deliveryEtaSeconds > 0 &&
          moved.deliveryEtaSeconds < snapshot.deliveryEtaSeconds)) throw Error('ETA did not decrease');
      console.log('Delivery ETA seconds', snapshot.deliveryEtaSeconds, moved.deliveryEtaSeconds);
    } else if (snapshot.deliveryEtaSeconds !== 0) throw Error('Expected completed ETA');
  }
} catch (error) {
  if (signal.aborted) throw Error(label + ' timed out after ' + (Date.now() - started) + 'ms');
  throw error;
} finally {
  stream?.destroy();
  request.destroy();
  await reader?.return();
}
console.log('Tracking PASS');
if ((await api(path, buyer)).status !== 'DELIVERED') throw Error('Customer readback failed');
console.log('PASS', base.origin);
