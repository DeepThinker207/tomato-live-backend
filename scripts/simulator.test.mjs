import test from 'node:test';
import assert from 'node:assert/strict';
import {ledger, options} from './simulator.mjs';

test('localhost defaults and bounded overrides',()=>{
  assert.equal(options([]).base.origin,'http://localhost:8081');
  assert.equal(options(['--riders','100','--orders','200']).orders,200);
  for (const args of [['--duration','0'],['--riders','201'],['--concurrency','Infinity'],
      ['--ping-ms','-1'],['--base-url','http://example.org']]) assert.throws(()=>options(args));
});

test('distinct assignment timing and exact capacity release',()=>{
  const b=ledger(1);
  b.accept('a','r',100);
  b.release('a');
  b.accept('b','r',20);
  b.accept('b','x',30);
  assert.deepEqual(b.report(),{assigned:2,duplicateAssignments:1,capacityViolations:0,
    assignmentMs:{average:60,p50:20,p95:100,p99:100}});
  b.accept('c','r',80);
  assert.equal(b.report().capacityViolations,1);
  assert.throws(()=>b.release('a'));
});
