// Exercise the actual inline client with a deterministic network and a small DOM.
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import assert from 'node:assert/strict'
import { webcrypto } from 'node:crypto'

const root=new URL('../app/src/main/kotlin/com/mynote/app/data/',import.meta.url)
const read=name=>readFileSync(new URL(name,root),'utf8')
const script=read('MirrorEditorScript.kt').split('"""')[1]
const server=read('LocalHttpMirrorServer.kt')
const scripts=[...server.matchAll(/<script>([\s\S]*?)<\/script>/g)]
assert.equal(scripts.length,4)
for(const [,body] of scripts){
  new Function(body.replace(/\$\{JSONObject.quote.*?\}/g,'"id"').replaceAll('${mirrorEditorScript}',script).replaceAll('$initialPage','0'))
}
const nodes=new Map()
const element=()=>({
  replaceChildren(){},replaceWith(){},append(){},parentElement:{after(){},before(){}},
  getContext:()=>({beginPath(){},stroke(){},lineTo(){}}),setPointerCapture(){},
  getBoundingClientRect:()=>({width:200,height:100,left:0,top:0})
})
const getElementById=id=>{
  if(!nodes.has(id))nodes.set(id,element())
  return nodes.get(id)
}
const sent=[]
const scope={window:{addEventListener(){}},setInterval(){},document:{getElementById,createElement:element},
  Image:class {async decode(){}},crypto:webcrypto,AbortSignal,
  async fetch(url,options) {
    if(!options)return {ok:true,json:async()=>({id:'page1',edit:true,count:1,width:400,height:200,threads:[]})}
    sent.push(JSON.parse(options.body))
    if(sent.length===1)throw Error('offline')
    return {ok:true}
  }
}
runInNewContext('let p=0,nb="book";'+script+';this.api={flush,draw,send,queue,canvas}',scope)
const {flush,draw,queue,canvas}=scope.api
await draw()
assert.equal(getElementById('next').disabled,true)
canvas.onpointerdown({clientX:20,clientY:20,isPrimary:true})
canvas.onpointerup({clientX:150,clientY:100,isPrimary:true})
await new Promise(resolve=>setImmediate(resolve))
assert.equal(queue.length,1)
assert.equal(getElementById('retry').hidden,false)
await flush()
assert.equal(queue.length,0)
assert.deepEqual(sent[0],sent[1])
assert.equal(sent[1].pageId,'page1')
assert.deepEqual(JSON.parse(sent[1].payloadJson).points,[{x:40,y:40},{x:300,y:200}])
console.log('4 scripts parsed, non-A4 coordinates and retry after disconnection passed')
