import {readFileSync, existsSync} from 'node:fs';
import test from 'node:test';
import assert from 'node:assert/strict';

for (const file of ['README.md','ARCHITECTURE.md','WALKTHROUGH.md','PERFORMANCE.md']) {
  test(file + ' references and code fences', () => {
    const doc = readFileSync(file,'utf8');
    assert.equal((doc.match(/^```/gm) ?? []).length % 2, 0);
    for (const [,link] of doc.matchAll(/\]\(([^)]+)\)/g)) {
      if (!link.startsWith('https://') && !link.startsWith('http://')) {
        assert.ok(existsSync(link.split('#')[0]),link);
      }
    }
    for (const [,json] of doc.matchAll(/```json\r?\n([\s\S]*?)```/g)) JSON.parse(json);
  });
}

test('walkthrough references actual Java files and methods',()=>{
  const guide = readFileSync('WALKTHROUGH.md','utf8');
  const references = [...guide.matchAll(/`([\w/]+\.java)`, `(\w+)`/g)];
  assert.ok(references.length >= 11);
  for (const [,file,method] of references) {
    const source = readFileSync('src/main/java/com/deepesh/tomatolive/'+file,'utf8');
    assert.ok(source.includes(method+'('),file+' '+method);
  }
});
