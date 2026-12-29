// Server only. An attestation commits to a particular root and height.
// One Esplora response contains all six headers. A reader never needs
// transaction details or the exact depth beyond the first six blocks.
import {b64,unhex} from './protocol.js';
import {checkedHeaders,identity,required} from './headers.js';
import {checkBlock,matchHeader,providers} from './ots.js';
import {json,NetError,auditError} from './http.js';

const conflict=()=>{throw new NetError(auditError,409);};
async function series(base,proof,last){
  const items=await json(base+'/blocks/'+last,{},6500,32768);
  if(!Array.isArray(items)||items.length<required)return null;
  const hash=items[required-1]?.id;
  try{
    const chain=await checkedHeaders(items,{height:proof.height,hash,reached:required});
    await matchHeader(proof,unhex(chain[0].header),hash);
    return chain;
  }catch{conflict();}
}
async function independentTip(last,expected){
  // Only when one primary index cannot be reached. Send a public height
  // alone. Matching the SIXTH header binds the five validated predecessors.
  const u='https://api.blockcypher.com/v1/btc/main/blocks/'+last+'?txstart=1&limit=1';
  const row=await json(u,{},4500,8192).catch(()=>null);
  if(row?.height!==last||row.chain!=='BTC.main'||!identity(row.hash))return false;
  if(row.hash!==expected)conflict();
  return true;
}
export async function progressHeaders(proof){
  const last=proof.height+required-1;
  if(!Number.isSafeInteger(last)||last>10000000)conflict();
  const results=await Promise.allSettled(providers.map(base=>series(base,proof,last)));
  if(results.some(r=>r.reason?.status===409))conflict();
  const valid=results.filter(r=>r.value).map(r=>r.value);
  if(!valid.length){
    // A calendar may deliver the proof before there are six headers.
    // In that case retain the regular lookup's actual confirmation count.
    const partial=results.some(r=>r.value===null||r.reason?.status===404||r.reason?.status===400);
    if(partial)return checkBlock(proof);
    throw new NetError('暂时无法获取比特币区块头');
  }
  const chain=valid[0];
  if(valid.some(rows=>rows.some((r,i)=>r.header!==chain[i].header)))conflict();
  let sources=valid.length;
  // A short list or not-found answer can mean an earlier tip. Never
  // override that signal, a mismatched chain or a failed proof.
  const down=results.some(r=>r.status==='rejected'&&![400,404,409].includes(r.reason?.status));
  if(sources===1&&down&&await independentTip(last,chain.at(-1).id))sources++;
  return {sources,proof:b64(proof.data),chain,successors:chain.slice(1).map(r=>r.header),
    time:chain[0].time,confirmations:required};
}
