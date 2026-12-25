import {createHmac, randomUUID} from 'node:crypto';

export function signedPayment(order, secret) {
  const event = {id:randomUUID(), type:'payment.succeeded', data:{order_id:order.id, amount:order.total}};
  const ts = Math.floor(Date.now()/1000);
  const mac = createHmac('sha256', secret).update(ts + '.' + JSON.stringify(event)).digest('hex');
  return {event, headers:{'X-Signature':'t=' + ts + ',v1=' + mac}};
}
