package com.mynote.app.data

internal const val mirrorEditorScript = """
const el=id=>document.getElementById(id), canvas=el('cv'), ctx=canvas.getContext('2d');
let image=el('im');
const tools=document.createElement('div');
image.parentElement.before(tools);
tools.innerHTML='<button id="type" hidden>文字入力</button> <span id="status" role="status"></span> <button hidden id="retry">未送信を再送</button>';
const threads=document.createElement('div');
image.parentElement.after(threads);
let page=null, generation=0, points=null, queue=[], sending=false, loading=false;
const note=s=>el('status').textContent=s;
const path=()=>'?notebookId='+encodeURIComponent(nb)+'&page='+p;
function action(label,fn,parent){
  const button=document.createElement('button');
  button.textContent=label;button.onclick=fn;parent.append(button);
}
function renderThreads(){
  threads.replaceChildren();
  for(const t of page.threads){
    const row=document.createElement('p');
    row.textContent=(t.done?'解決済み · ':'')+[t.text,...t.replies].join(' → ');
    if(page.edit||page.comment) action('返信',()=>comment(t.id),row);
    if(page.edit) action(t.done?'再開':'解決',()=>send('RESOLVE_COMMENT',{threadId:t.id,resolved:!t.done,x:0,y:0}),row);
    threads.append(row);
  }
}
async function draw(auto=false){
  if(!nb||auto&&(points||queue.length||loading))return;
  const gen=++generation, url=path();
  loading=true;
  if(!auto){points=null;page=null;image.hidden=true;canvas.hidden=true;threads.replaceChildren()}
  try {
    const res=await fetch('/api/page.json'+url);
    if(gen!==generation)return;
    if(!res.ok){
      if(res.status===404&&p>0){p=0;return draw()}
      throw Error()
    }
    const data=await res.json();
    const src='/api/page.png'+url+'&id='+encodeURIComponent(data.id)+'&t='+Date.now();
    const buffer=new Image();buffer.src=src;await buffer.decode();
    if(gen!==generation||points||queue.length)return;
    page=data;
    buffer.id='im';image.replaceWith(buffer);image=buffer;
    canvas.hidden=!data.edit;
    canvas.width=image.clientWidth;canvas.height=image.clientHeight;
    el('pi').textContent=(p+1)+' / '+data.count;
    el('next').disabled=p+1>=data.count;
    el('type').hidden=!data.edit;el('guestComment').hidden=!data.edit&&!data.comment;
    note(data.edit?'編集可':data.comment?'コメントのみ':'閲覧専用');
    renderThreads();
  }catch(e){
    if(gen===generation&&!queue.length){page=null;canvas.hidden=true;image.hidden=true;threads.replaceChildren();note('再接続中です。共有期限と接続許可を確認してください')}
  }finally{if(gen===generation)loading=false}
}
function send(kind,payload){
  if(!page)return;
  queue.push({url:'/api/collab/ops'+path(),body:JSON.stringify({id:crypto.randomUUID(),author:'Web',pageIndex:p,pageId:page.id,kind,payloadJson:JSON.stringify(payload)})});
  flush();
}
async function flush(){
  if(sending||!queue.length)return;
  sending=true;el('retry').hidden=true;
  try{
    while(queue.length){
      note('保存中 · '+queue.length);
      const item=queue[0];
      const res=await fetch(item.url,{method:'POST',headers:{'Content-Type':'application/json'},body:item.body,signal:AbortSignal.timeout(15000)});
      if(!res.ok)throw Error();
      queue.shift();
    }
    note('保存しました');draw(true);
  }catch(e){
    note('未送信 '+queue.length+' 件 · このタブを閉じず、接続と編集許可を確認してください');
    el('retry').hidden=false;
  }finally{sending=false}
}
el('retry').onclick=flush;
window.addEventListener('online',flush);
window.addEventListener('beforeunload',event=>{if(queue.length){event.preventDefault();event.returnValue=''}});
setInterval(()=>draw(true),3500);
function comment(threadId=''){
  if(!page)return;
  const text=prompt(threadId?'返信':'コメント');
  if(text&&text.length>4096)return alert('コメントは4096文字までです');
  if(text&&text.trim())send(threadId?'REPLY_COMMENT':'ADD_COMMENT',{threadId,x:page.width/4,y:page.height/4,text});
}
el('type').onclick=()=>{
  if(!page)return;
  const text=prompt('文字入力');
  if(text&&text.length>10000)return alert('文字入力は10000文字までです');
  if(text)send('ADD_TEXT',{x:page.width/4,y:page.height/3,text});
};
function point(e){
  const r=canvas.getBoundingClientRect(),x=Math.min(1,Math.max(0,(e.clientX-r.left)/r.width)),y=Math.min(1,Math.max(0,(e.clientY-r.top)/r.height));
  ctx.lineTo(x*canvas.width,y*canvas.height);ctx.stroke();points.push({x:x*page.width,y:y*page.height});
}
canvas.onpointerdown=e=>{
  if(!page||!page.edit||points||!e.isPrimary)return;
  canvas.setPointerCapture(e.pointerId);points=[];ctx.beginPath();ctx.strokeStyle='#0f766e';ctx.lineWidth=2.8*canvas.width/page.width;point(e);
};
canvas.onpointermove=e=>{if(points&&e.isPrimary&&points.length<19999)point(e)};
canvas.onpointercancel=()=>{points=null;draw(true)};
canvas.onpointerup=e=>{
  if(!points||!e.isPrimary)return;
  point(e);send('ADD_STROKE_POINTS',{points,colorHex:0xFF0F766E,sizeDp:2.8});points=null;
};
"""
