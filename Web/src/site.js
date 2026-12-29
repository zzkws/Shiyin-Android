// A signed publication request is accepted only at the app endpoint.
// A reader sends one opaque capability. The two response schemas below
// deliberately never include a document, key, hash, proof or public API URL.
import {verify} from '@noble/ed25519';
import {readRecord,utf8,decode,hex,unhex,sha,b64,bytes,concat} from './protocol.js';
import {findBitcoinPath,evaluate} from './ots.js';
import {progressHeaders} from './progress-headers.js';

const policy={'cache-control':'private, no-store','referrer-policy':'no-referrer',
  'x-content-type-options':'nosniff','cross-origin-resource-policy':'same-origin',
  'x-robots-tag':'noindex, nofollow, noarchive','permissions-policy':'camera=(), microphone=(), geolocation=()',
  'content-security-policy':"default-src 'none'; script-src 'self'; style-src 'self'; img-src 'self'; connect-src 'self'; worker-src 'self'; base-uri 'none'; object-src 'none'; form-action 'none'; frame-ancestors 'none'"};
const fail=(status=400)=>new Response(null,{status,headers:policy});
const reply=data=>Response.json(data,{headers:policy});
const allowedCode=s=>typeof s==='string'&&/^[A-Za-z0-9_-]{43}$/.test(s);
async function input(req,limit){
  if(!req.body||Number(req.headers.get('content-length'))>limit)throw Error();
  const r=req.body.getReader(),buffer=new Uint8Array(limit);
  let i=0;
  try{
    for(;;){
      const {done,value}=await r.read();
      if(done)break;
      if(i+value.length>limit)throw Error();
      buffer.set(value,i);i+=value.length;
    }
  }finally{await r.cancel().catch(()=>{});}
  const d=JSON.parse(decode(buffer.slice(0,i)));
  if(!d||typeof d!=='object'||Array.isArray(d))throw Error();
  return d;
}

// A fresh grant nonce prevents a re-share from recreating a stopped link.
// First-edition grants remain valid so a pending page need not be replaced.
// Only the owner holds the grant. Readers receive a derived code instead.
function signedGrant(id,key,grant){
  if(typeof grant!=='string'||grant.length>109||key.length!==32||!/^[0-9a-f]{64}$/.test(id))throw Error();
  const parts=grant.split('.');
  if(parts.length<1||parts.length>2)throw Error();
  const raw=bytes(parts.at(-1),64);
  if(parts.length===2&&bytes(parts[0],16).length!==16)throw Error();
  const body=parts.length===1?'SHIYIN-SHARE/1\nDocument: '+id+'\n':
    'SHIYIN-SHARE/2\nDocument: '+id+'\nNonce: '+parts[0]+'\n';
  if(raw.length!==64||!verify(raw,utf8(body),key,{zip215:false}))throw Error();
}
const viewCode=async grant=>b64(await sha(utf8('SHIYIN-VIEW/1\nGrant: '+grant+'\n')));
export async function acceptGrant(d){
  if(Object.keys(d).sort().join(',')!=='doc,grant,proof,receiptNote,stamp'||
    Object.values(d).some(v=>typeof v!=='string')||!(d.stamp||d.proof))throw Error();
  const r=await readRecord({v:1,doc:d.doc,tx:'',ar:'',stamps:d.stamp?[d.stamp]:[],proof:d.proof,
    ...(d.receiptNote?{receiptNote:d.receiptNote}:{})});
  if(!r.by||r.mode!=='link')throw Error();
  signedGrant(r.id,r.publicKey,d.grant);
  if(d.stamp){
    const paths=await evaluate(bytes(d.stamp,4096),unhex(r.id));
    if(paths.length!==1||paths[0].kind!=='pending')throw Error();
  }
  if(d.proof){
    const paths=await evaluate(bytes(d.proof),unhex(r.id));
    if(!paths.some(x=>x.kind==='block'))throw Error();
  }
  const code=await viewCode(d.grant);
  return {code,privateData:{...(r.title?{title:r.title}:{}),text:r.text,by:r.by,signedAt:r.time,receivedAt:r.receiptAt,
    id:r.id,stamps:r.stamps,proof:r.proof}};
}
async function locker(code){
  if(!allowedCode(code))throw Error();
  const secret=bytes(code,32);
  if(secret.length!==32)throw Error();
  const lookup=hex(await sha(secret));
  const key=await crypto.subtle.importKey('raw',secret,'AES-GCM',false,['encrypt','decrypt']);
  const config=iv=>({name:'AES-GCM',iv,additionalData:utf8('SHIYIN-PROGRESS/1\n'+lookup)});
  return {lookup,async lock(record){
    const iv=crypto.getRandomValues(new Uint8Array(12));
    const ciphertext=await crypto.subtle.encrypt(config(iv),key,utf8(JSON.stringify(record)));
    return b64(concat(iv,new Uint8Array(ciphertext)));
  },async open(data){
    const body=bytes(data,64000);
    return JSON.parse(decode(new Uint8Array(await crypto.subtle.decrypt(config(body.slice(0,12)),key,body.slice(12)))));
  }};
}
const insert='INSERT INTO progress_shares (lookup,payload) VALUES (?1,?2) ON CONFLICT(lookup) DO NOTHING';
const select='SELECT payload FROM progress_shares WHERE lookup=?1';
const replace='UPDATE progress_shares SET payload=?1 WHERE lookup=?2 AND payload=?3';
// Empty payloads retain only a digest. Late progress updates cannot restore
// a removed share, even if they finish after its owner has turned it off.
const stopSQL="INSERT INTO progress_shares (lookup,payload) VALUES (?1,'') ON CONFLICT(lookup) DO UPDATE SET payload=''";
async function stop(request,db){
  let code;
  try{
    const d=await input(request,560);
    if(Object.keys(d).sort().join(',')!=='grant,id,key,stop'||Object.values(d).some(v=>typeof v!=='string'))throw Error();
    const key=bytes(d.key,32);
    signedGrant(d.id,key,d.grant);
    const body=utf8('SHIYIN-REVOKE/1\nDocument: '+d.id+'\nGrant: '+d.grant+'\n');
    const sig=bytes(d.stop,64);
    if(sig.length!==64||!verify(sig,body,key,{zip215:false}))throw Error();
    code=await viewCode(d.grant);
  }catch{return fail(400);}
  const {lookup}=await locker(code);
  await db.prepare(stopSQL).bind(lookup).run();
  return reply({code,stopped:true});
}
async function issue(request,db){
  let item;
  try{item=await acceptGrant(await input(request,56000));}catch{return fail(400);}
  const {code,privateData}=item;
  const {lookup,lock,open}=await locker(code);
  const sealed=await lock(privateData);
  await db.prepare(insert).bind(lookup,sealed).run();
  const row=await db.prepare(select).bind(lookup).first();
  if(!row)return fail(503);
  if(!row.payload)return fail(410);
  if(privateData.proof&&row.payload!==sealed){
    // An explicitly re-shared completed proof lets the same link keep
    // working after a calendar goes away. Only store a verified upgrade.
    const original=await open(row.payload);
    if(!original.proof&&original.id===privateData.id){
      const report=await progress(privateData);
      if(report.stage==='done')await db.prepare(replace).bind(sealed,lookup,row.payload).run();
    }
  }
  return reply({code});
}
function summary(r){
  return {...(r.title?{title:r.title}:{}),text:r.text,by:r.by,signedAt:r.signedAt,receivedAt:r.receivedAt};
}
export async function progress(r,upgrade=async()=>{}){
  let q=null,b=null,problem=false,conflict=false;
  try{
    const proof=await findBitcoinPath(r,s=>{
      if(s.phase==='batch')q=s.batch;
      if(s.phase==='batchUnknown'){problem=true;conflict=s.conflict;}
    });
    if(proof)b=await progressHeaders(proof);
  }catch(e){problem=true;conflict=e.status===409;}
  const passed=!!(b?.proof&&b.sources>=2&&b.confirmations>=6&&b.chain?.length===6&&b.successors?.length===5);
  if(passed&&!r.proof)await upgrade({...r,proof:b.proof}).catch(()=>{});
  // Like iOS, let an available index report provisional batch progress
  // if there is no conflicting response. Only a verified two-source
  // proof above can result in a completed page or a recorded time.
  const current=problem?null:b||q;
  const count=Number.isSafeInteger(current?.confirmations)?Math.min(current.confirmations,6):null;
  const stage=conflict?'conflict':problem?'unavailable':passed?'done':
    count===6?'checking':count>0?'confirming':count===0?'submitted':'waiting';
  return {stage,count,recordedAt:passed?b.time:null,checkedAt:Date.now()};
}
async function read(request,db,details){
  let box;
  try{
    const d=await input(request,100);
    if(Object.keys(d).length!==1)throw Error();
    box=await locker(d.code);
  }catch{return fail(400);}
  const {lookup,open,lock}=box;
  const row=await db.prepare(select).bind(lookup).first();
  if(!row?.payload)return fail(404);
  const original=await open(row.payload);
  if(!details)return reply(summary(original));
  const status=await progress(original,async upgraded=>{
    await db.prepare(replace).bind(await lock(upgraded),lookup,row.payload).run();
  });
  return reply(status);
}
async function api(request,env,url){
  if(request.method!=='POST')return fail(405);
  if(url.search||request.headers.get('content-type')!=='application/json')return fail(400);
  const issuing=url.pathname==='/api/share',stopping=url.pathname==='/api/stop';
  if(issuing||stopping){
    const client=request.headers.get('x-shiyin-client');
    if(request.headers.has('origin')||!['iOS/1','Android/1'].includes(client))return fail(403);
  }else if(request.headers.get('origin')!==url.origin)return fail(403);
  if(!env?.DB)return fail(503);
  try{
    if(issuing)return await issue(request,env.DB);
    if(stopping)return await stop(request,env.DB);
    return await read(request,env.DB,url.pathname==='/api/progress');
  }catch{return fail(503);}
}
const aliases=new Map([['/','/index.html'],['/s','/index.html'],['/s/','/index.html']]);
export function serve(request,assets,env){
  const url=new URL(request.url);
  if(['/api/share','/api/summary','/api/progress','/api/stop'].includes(url.pathname))return api(request,env,url);
  const path=aliases.get(url.pathname)||url.pathname;
  if(!Object.hasOwn(assets,path))return fail(404);
  if(request.method!=='GET'&&request.method!=='HEAD')return fail(405);
  const [mime,base64,payload]=assets[path];
  const body=request.method==='HEAD'?null:base64?Uint8Array.from(atob(payload),c=>c.charCodeAt(0)):payload;
  return new Response(body,{headers:{...policy,'content-type':mime}});
}

// The separate browser endpoint has its own same-origin check and database.
export {issue,stop,read};
