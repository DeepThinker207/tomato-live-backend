import {test} from 'node:test';
import assert from 'node:assert/strict';
import {events} from './sse.mjs';

for (const eol of ['\n', '\r\n']) {
  test('split and coalesced SSE events with ' + JSON.stringify(eol), async () => {
    const wire = [':heartbeat', '', 'event:snapshot', 'data: {"status":', 'data:"READY"}', '',
      'event:status', 'data:{"status":"PICKED_UP"}', '',
      'event:status', 'data:{"status":"DELIVERED"}', '', ''].join(eol);
    for (let cut = 0; cut <= wire.length; cut++) {
      const it = events([wire.slice(0, cut), wire.slice(cut)]);
      for (const status of ['READY', 'PICKED_UP', 'DELIVERED']) {
        assert.deepEqual((await it.next()).value, {
          name: status === 'READY' ? 'snapshot' : 'status', data: {status}
        });
      }
      assert.equal((await it.next()).done, true);
    }
  });
}
