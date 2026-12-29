// Generated fixtures hold no private keys. Exercise the normal Site request
// handler with an in-memory SQLite DB. No online Site or calendar is touched.
import {readFileSync} from 'node:fs';
import {DatabaseSync} from 'node:sqlite';
import assert from 'node:assert/strict';
import {extractLetter, readBackup} from '../../Web/src/letter.js';
import service from '../../Web/dist/server/index.js';
const read = file => readFileSync(new URL('../app/build/interop/' + file, import.meta.url), 'utf8');
const {r:original,local} = await extractLetter(read('android.html'));
assert.equal(original.title, '春日之约');
assert.equal(local.chain.length, 6);
assert.equal(local.height, 981536);
const {r:signed} = await readBackup(JSON.parse(read('android.json')));
assert.equal(signed.by, '印章测试');
assert.equal(signed.title, '春日之约');
assert.match(signed.text, /<春天>&🌱/);
const db = new DatabaseSync(':memory:');
db.exec(readFileSync(new URL('../../Web/drizzle/0000_progress_shares.sql',import.meta.url),'utf8'));
const env = { DB: { prepare(sql) {
    const statement = db.prepare(sql);
    return {bind(...args) {
        const values = Object.fromEntries(args.map((v,i) => ['?' + (i+1),v]));
        return {run:async () => statement.run(values), first:async () => statement.get(values)};
    }};
}}};
const origin = 'https://test.example';
function post(action,body,native = true) {
    const headers = {'Content-Type':'application/json',...(native ? {'X-Shiyin-Client':'Android/1'} : {origin})};
    return service.fetch(new Request(origin+'/api/'+action,{method:'POST',body,headers}),env);
}
const created = await post('share',read('share.json'));
assert.equal(created.status,200);
const code = await created.json();
assert.deepEqual(Object.keys(code),['code']);
const summary = await (await post('summary',JSON.stringify(code),false)).json();
assert.deepEqual(Object.keys(summary).sort(),['by','receivedAt','signedAt','text','title']);
assert.equal(summary.title,'春日之约');
const stop = await post('stop',read('stop.json'));
assert.equal(stop.status,200);
assert.deepEqual(await stop.json(),{...code,stopped:true});
assert.equal((await post('summary',JSON.stringify(code),false)).status,404);
assert.equal((await post('share',read('share.json'))).status,410);
db.close();
console.log('Android → Web · 标题与签名、六区块 HTML、进度授权、只读摘要与停用均通过');

