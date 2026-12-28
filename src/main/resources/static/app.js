import {icon,thumbnail} from './icons.js';
import {number,money,date,health,salesCard,drawChart} from './charts.js';
import {demoRequest,resetDemo} from './demo.js';

const $=selector=>document.querySelector(selector);
const esc=value=>String(value??'').replaceAll('&','&amp;').replaceAll('<','&lt;').replaceAll('>','&gt;').replaceAll('"','&quot;').replaceAll("'",'&#39;');
const query=values=>new URLSearchParams(Object.entries(values).filter(([,v])=>v!==''&&v!=null));
const content=$('#content'),modal=$('#modal');
const statusName={PLACED:'Placed',CANCELLED:'Cancelled',DRAFT:'Draft'};
let mode=localStorage.getItem('stockroom.mode'),screen,filters,days=14,revision=0,observer,searchTimer,toastTimer;
let currentProduct,currentOrder,cart,choices,lookupRevision=0,busy=false;
const pageSize=10;

async function api(path,method='GET',body){
  if(mode==='demo')return demoRequest(path,method,body);
  const response=await fetch('/api'+path,{
    method,cache:'no-store',headers:body?{'Content-Type':'application/json'}:{},body:JSON.stringify(body)
  });
  if(response.status===204)return null;
  const result=await response.json().catch(()=>null);
  if(!response.ok||!result){
    const fields=Object.entries(result?.fields||{}).map(([k,v])=>k+' '+v);
    throw Error(fields.join('. ')||result?.message||'Unable to reach the inventory API. Check the server and retry.');
  }
  return result;
}
function notify(message){
  clearTimeout(toastTimer);
  $('#toast').textContent=message;$('#toast').classList.add('visible');
  toastTimer=setTimeout(()=>$('#toast').classList.remove('visible'),3500);
}
function stockLabel(n){
  return n===0?['out','Out of stock']:n<=5?['low','Low stock']:['in','In stock'];
}
const badge=(key,label)=>`<span class="badge ${key}">${label}</span>`;
const status=s=>badge(s,statusName[s]);
const orderCode=id=>'#ORD-'+String(id).padStart(4,'0');
function empty(title,detail,action,label){
  return `<div class="empty"><div class="tile blue">${icon('box',23)}</div><h3>${esc(title)}</h3><p>${esc(detail)}</p>
    ${action?`<button data-action="${action}">${label}</button>`:''}</div>`;
}
function pager(result){
  const {page,size,totalElements:n,totalPages}=result;
  return `<div class="pager"><span>${page*size+1}–${Math.min(n,(page+1)*size)} of ${number(n)}</span>
    <div><button aria-label="Previous page" data-action="prev" ${page?'':'disabled'}>${icon('left',16)}</button>
    ${page+1} / ${totalPages}<button aria-label="Next page" data-action="next" ${page+1<totalPages?'':'disabled'}>${icon('right',16)}</button></div></div>`;
}
function orderTable(result,short=false){
  if(!result.content.length)return empty('No orders found',short?'Create a draft to get started.':'Try a different customer or order status.','new','New order');
  return `<div class="scroll"><table><thead><tr><th>Order ID</th><th>Customer</th><th>Date</th>
    ${short?'':'<th>Units</th>'}<th>Status</th><th class="num">Total</th><th></th></tr></thead><tbody>
    ${result.content.map(o=>`<tr data-action="order" data-id="${o.id}">
      <td><button class="link code">${orderCode(o.id)}</button></td><td>${short?'#':'Customer #'}${o.customerId}</td>
      <td class="muted">${date(o.createdAt)}${short?'':', '+new Date(o.createdAt).toLocaleDateString('en-GB',{year:'numeric',timeZone:'Asia/Kolkata'})}</td>
      ${short?'':`<td>${number(o.items.reduce((n,i)=>n+i.quantity,0))}</td>`}
      <td>${status(o.status)}</td><td class="num">${money(o.total)}</td><td>${icon('right',15)}</td></tr>`).join('')}
    </tbody></table></div>${short?'':pager(result)}`;
}
function productLabel(p){
  return `<div class="product">${thumbnail(p.name)}<div><b>${esc(p.name)}</b><small>${esc(p.sku)}</small></div></div>`;
}
function productTable(result){
  if(!result.content.length)return empty('No products found','Add a product or change the search filters.','add','Add product');
  return `<div class="scroll"><table><thead><tr><th>Product</th><th>Unit price</th><th>Units</th>
    <th>Stock value</th><th>Status</th><th></th></tr></thead><tbody>
    ${result.content.map(p=>`<tr data-action="edit" data-id="${p.id}">
      <td>${productLabel(p)}</td><td>${money(p.price)}</td><td>${number(p.stockQuantity)}</td>
      <td>${money(p.price*p.stockQuantity)}</td><td>${badge(...stockLabel(p.stockQuantity))}</td>
      <td><button class="icon" aria-label="Edit ${esc(p.sku)}">${icon('edit',16)}</button></td></tr>`).join('')}</tbody>
    </table></div>${pager(result)}`;
}
function overview(s,recent,low){
  const attention=s.lowStock+s.outOfStock;
  const metrics=[
    ['box','blue','Total products',number(s.products),'products'],
    ['layers','violet','Units in stock',number(s.units),'products'],
    ['rupee','green','Inventory value',money(s.inventoryValue),'products'],
    ['bag','orange','Total orders',number(s.orders),'orders']
  ];
  return `<div class="metrics">${metrics.map(([symbol,color,title,value,route])=>`
    <a class="card metric" href="#${route}"><span class="tile ${color}">${icon(symbol,23)}</span>
      <div><span>${title}</span><strong class="${value.length>10?'compact':''}">${value}</strong></div></a>`).join('')}</div>
    <div class="panels">${salesCard(s.daily)}${health(s)}
    <article class="card recent"><div class="section-head"><h2>Recent orders</h2>
      <a href="#orders" class="link">View all ${icon('arrow',16)}</a></div>${orderTable(recent,true)}</article>
    <article class="card restock"><div class="section-head"><h2>Stock alerts <small>${attention}</small></h2>
      <a href="#products/attention" class="link">View all ${icon('arrow',16)}</a></div>
      ${low.content.length?low.content.map(p=>`<button class="stock-row" data-action="edit" data-id="${p.id}">
        ${productLabel(p)}<span class="alert ${p.stockQuantity?'low':'out'}">${p.stockQuantity?p.stockQuantity+' left':'Out of stock'}</span>
        ${icon('right',15)}</button>`).join(''):empty('No stock alerts','Items with five units or fewer appear here.')}
    </article></div>`;
}
function select(key,label,options){
  return `<label class="select"><select aria-label="${label}" data-filter="${key}">${Object.entries(options)
    .map(([keyVal,title])=>`<option value="${keyVal}" ${filters[key]===keyVal?'selected':''}>${title}</option>`).join('')}</select>${icon('down',16)}</label>`;
}
function route(){
  if(!busy)modal.close();
  clearTimeout(searchTimer);
  // Discard the previous workspace before the next API request starts.
  content.replaceChildren();
  const loading=document.createElement('div');
  loading.className='empty';
  loading.textContent='Loading workspace…';
  content.append(loading);
  const [target,stock]=location.hash.slice(1).split('/');
  screen=['products','orders'].includes(target)?target:'overview';
  const title=({products:'Products',orders:'Orders',overview:'Overview'})[screen];
  document.title='Stockroom · '+title;
  $('h1').textContent=title;
  $('#subtitle').textContent=screen==='overview'?new Date().toLocaleDateString('en-GB',{weekday:'long',day:'numeric',month:'long',year:'numeric',timeZone:'Asia/Kolkata'}):
    screen==='products'?'Manage your catalogue, prices and stock levels.':'Review drafts, place orders and manage cancellations.';
  document.querySelectorAll('nav a').forEach(a=>a.classList.toggle('active',a.hash==='#'+screen));
  filters={page:0,q:'',stock:['attention','in','low','out'].includes(stock)?stock:'all',sort:'id-desc',status:'',customerId:''};
  const isProducts=screen==='products';
  $('#filters').innerHTML=screen==='overview'?'':`<div class="toolbar"><label class="search">${icon('search')}
    <input type="search" id="lookup" maxlength="${isProducts?120:16}" aria-label="${isProducts?'Product search':'Customer ID'}"
    placeholder="${isProducts?'Search by name or SKU':'Filter by customer ID'}" ${isProducts?'':'inputmode="numeric"'}></label>
    ${isProducts?select('stock','Stock level',{all:'All stock levels',in:'In stock',low:'Low stock',out:'Out of stock',attention:'All stock alerts'})+
      select('sort','Sort by',{'id-desc':'Newest first','name-asc':'Name A–Z','price-asc':'Price: low to high','price-desc':'Price: high to low','stockQuantity-asc':'Fewest units','stockQuantity-desc':'Most units'}):
      select('status','Order status',{'':'All statuses',...statusName})}</div>`;
  window.scrollTo(0,0);
  render();
}
async function render(){
  const token=++revision;
  observer?.disconnect();
  content.setAttribute('aria-busy','true');
  $('#workspace').innerHTML=`<span class="dot ${mode}"></span>${mode==='demo'?'Demo data':'Live data'}${icon('down',14)}`;
  $('#foot').textContent=mode==='demo'?'Demo workspace · Saved in this browser only':'Live workspace · PostgreSQL';
  try{
    if(screen==='overview'){
      const [summary,recent,low]=await Promise.all([api('/dashboard?days='+days),api('/dashboard/orders?size=5'),
        api('/products?stock=attention&sort=stockQuantity&size=5')]);
      if(token!==revision)return;
      content.innerHTML=overview(summary,recent,low);
      const el=$('#chart');
      observer=new ResizeObserver(()=>drawChart(el,summary.daily));
      observer.observe(el);
    }else{
      const {q,customerId,status,stock,page}=filters,[sort,direction]=filters.sort.split('-');
      if(customerId&&(!/^\d+$/.test(customerId)||+customerId<1||!Number.isSafeInteger(+customerId)))throw Error('Enter a positive numeric customer ID.');
      const products=screen==='products';
      const result=await api(products?'/products?'+query({q,stock,sort,direction,page,size:pageSize}):
        '/dashboard/orders?'+query({customerId,status,page,size:pageSize}));
      if(token!==revision)return;
      if(page>0&&!result.content.length){filters.page=0;return render()}
      content.innerHTML=`<article class="card list">${products?productTable(result):orderTable(result)}</article>`;
    }
  }catch(error){
    if(token===revision)content.innerHTML=empty('Unable to load data',error.message,'refresh','Try again');
  }finally{if(token===revision)content.removeAttribute('aria-busy')}
}
function show(title,body,kind=''){
  modal.className=kind;
  modal.innerHTML=`<div class="modal-head"><h2 id="modal-title">${title}</h2>
    <button class="icon" aria-label="Close" data-action="close">${icon('close',20)}</button></div>
    ${mode==='demo'&&kind!=='workspace'?'<div class="demo-note">Demo data · Changes stay in this browser</div>':''}
    <div class="form-error" role="alert" hidden></div>${body}`;
  if(!modal.open)modal.showModal();
  modal.scrollTop=0;
  modal.querySelector('[autofocus]')?.focus();
}
function workspace(){
  show('Workspace',`<div class="workspace-options">
    ${[['live','db','Live data','Use your local PostgreSQL database.'],['demo','play','Demo data','Explore sample records in this browser only.']].map(([key,symbol,title,text])=>`
      <button data-action="mode" data-key="${key}" class="${key===mode?'chosen':''}">${icon(symbol,22)}<div><b>${title}</b><small>${text}</small></div>${mode===key?icon('check'):''}</button>`).join('')}
    ${mode==='demo'?'<button class="link" data-action="reset">Reset sample records</button>':''}
    <a href="/docs" target="_blank" rel="noopener" class="link">Swagger API docs ${icon('external',15)}</a></div>`,'workspace');
}
function productForm(p){
  currentProduct=p;
  show(p?'Edit product':'Add product',`<form id="product-form">
    <label>Product name<input name="name" required autofocus maxlength="120" value="${esc(p?.name)}" placeholder="Wireless keyboard"></label>
    <label>SKU<input name="sku" required maxlength="48" pattern="[A-Za-z0-9][A-Za-z0-9_\\-]{0,47}" title="Use letters, numbers, hyphens and underscores" value="${esc(p?.sku)}" placeholder="KB-101"></label>
    <div class="pair"><label>Price (₹)<input name="price" type="number" min="0.01" max="9999999999.99" step="0.01" required value="${p?.price??''}" placeholder="0.00"></label>
    <label>Units in stock<input name="stockQuantity" type="number" min="0" max="2147483647" required value="${p?.stockQuantity??0}"></label></div>
    <label>Description<textarea name="description" maxlength="1000" rows="3" placeholder="Optional details">${esc(p?.description)}</textarea></label>
    <div class="modal-actions">${p?`<button type="button" class="danger icon" data-action="delete" aria-label="Delete product">${icon('trash')}</button>`:''}
    <button type="button" data-action="close">Cancel</button><button class="primary">${p?'Save changes':'Add product'}</button></div></form>`);
}
function confirmAction(title,detail,action,label){
  show(title,`<p class="explain">${esc(detail)}</p><div class="modal-actions">
    <button data-action="close">Go back</button><button class="destructive" data-action="${action}">${label}</button></div>`);
}
function orderDetail(order){
  currentOrder=order;
  show(orderCode(order.id),`<div class="order-meta">${status(order.status)} <span>Customer #${order.customerId} · ${date(order.createdAt)}</span></div>
    <div class="lines">${order.items.map(i=>`<div class="line"><div><b>${esc(i.sku)}</b>
      <small>${i.quantity} × ${money(i.unitPrice)}</small></div><b>${money(i.subtotal)}</b></div>`).join('')}</div>
    <div class="total">Order total <strong>${money(order.total)}</strong></div>
    <p class="explain">${({DRAFT:'Stock is checked and deducted on placement.',PLACED:'Stock has been deducted. Cancelling will return these units.',CANCELLED:'Stock has been restored.'})[order.status]}</p>
    <div class="modal-actions"><button data-action="close">Close</button>
      ${order.status==='DRAFT'?'<button class="primary" data-action="place">Place order</button>':''}
      ${order.status==='PLACED'?'<button class="danger" data-action="cancel">Cancel order</button>':''}</div>`);
}

function newOrder(){
  cart=new Map();
  show('New order',`<form id="order-form">
    <label>Customer ID<input type="number" autofocus required min="1" max="9007199254740991" name="customerId" placeholder="e.g. 42"></label>
    <label>Add products<input id="find-item" type="search" maxlength="120" placeholder="Search by name or SKU"></label>
    <div class="choices" id="choices"></div>
    <div class="lines" id="cart"></div>
    <div class="total">Estimated total <strong id="estimate">₹0</strong></div>
    <p class="explain">Review the final price before placing your draft. Stock stays available until then.</p>
    <div class="modal-actions"><button type="button" data-action="close">Cancel</button><button class="primary" id="draft" disabled>Create draft</button></div></form>`,'wide');
  findItems();
}
async function findItems(){
  const token=++lookupRevision;
  const list=$('#choices');
  if(!list)return;
  try{
    const result=await api('/products?'+query({q:$('#find-item').value.trim(),size:20,sort:'name'}));
    if(token!==lookupRevision||!list.isConnected)return;
    choices=result.content;
    list.innerHTML=choices.map(p=>`<button type="button" data-action="pick" data-id="${p.id}" ${p.stockQuantity?'':'disabled'}>
      ${productLabel(p)}<span>${money(p.price)}<small>${p.stockQuantity} available</small></span>${icon('plus',17)}</button>`).join('')||
      '<p class="explain">No products found. Check your search or add a product first.</p>';
  }catch(error){list.textContent=error.message}
}
function updateTotal(){
  const rows=[...cart.values()];
  const total=rows.reduce((sum,{p,qty})=>sum+Math.round(p.price*100)*qty,0);
  $('#estimate').textContent=money(total/100);
  $('#draft').disabled=!cart.size||rows.some(({qty})=>qty<1||qty>1000000||!Number.isInteger(qty));
}
function drawCart(){
  $('#cart').innerHTML=[...cart.values()].map(({p,qty})=>`<div class="line">
    <div><b>${esc(p.name)}</b><small>${money(p.price)} each · ${p.stockQuantity} available</small></div>
    <input aria-label="Quantity for ${esc(p.sku)}" type="number" min="1" max="1000000" required data-qty="${p.id}" value="${qty}">
    <button type="button" class="icon" data-action="remove" aria-label="Remove ${esc(p.sku)}" data-id="${p.id}">${icon('close',16)}</button></div>`).join('');
  updateTotal();
}
async function submitForm(form){
  const data=Object.fromEntries(new FormData(form));
  if(form.id==='product-form'){
    data.name=data.name.trim();
    if(!data.name)throw Error('Enter a product name.');
    if(!/^[a-zA-Z0-9][a-zA-Z0-9_-]{0,47}$/.test(data.sku))throw Error('Use letters, numbers, hyphens and underscores in the SKU.');
    data.price=+data.price;data.stockQuantity=+data.stockQuantity;
    const p=currentProduct;
    await api(p?`/products/${p.id}?version=${p.version}`:'/products',p?'PUT':'POST',data);
    modal.close();
    notify(p?'Product updated':'Product added');
    await render();
  }else{
    const items=[...cart.values()].map(({p,qty})=>({productId:p.id,quantity:qty}));
    if(!items.length)throw Error('Select at least one product.');
    const order=await api('/orders','POST',{customerId:+data.customerId,items});
    orderDetail(order);
    notify('Draft created');
    await render();
  }
}
async function run(operation){
  if(busy)return;
  busy=true;
  const errorBox=$('.form-error');
  if(errorBox)errorBox.hidden=true;
  modal.setAttribute('aria-busy','true');
  try{await operation()}catch(error){
    const box=$('.form-error');
    if(modal.open&&box){
      box.hidden=false;box.textContent=error.message;modal.scrollTop=0;
    }else notify(error.message);
  }finally{busy=false;modal.removeAttribute('aria-busy')}
}
async function act({action,id,key}){
  switch(action){
    case 'workspace':return workspace();
    case 'mode':
      mode=key;localStorage.setItem('stockroom.mode',mode);
      modal.close();return route();
    case 'reset':return confirmAction('Reset demo workspace?','Your local demo changes will be replaced by the original sample records. Live data will stay untouched.','reset-demo','Reset demo');
    case 'reset-demo':resetDemo();modal.close();return route();
    case 'thresholds':return show('Stock health','<p class="explain">In stock means 6 or more units. Low stock means 1–5 units. Out of stock means zero. Select a row in the legend to see those products.</p>');
    case 'stock':location.hash='products/'+key;return;
    case 'refresh':return render();
    case 'close':modal.close();return;
    case 'prev':case 'next':
      filters.page+=action==='prev'?-1:1;await render();window.scrollTo(0,0);return;
    case 'add':return productForm();
    case 'edit':return productForm(await api('/products/'+id));
    case 'delete':return confirmAction('Delete product?',`Remove ${currentProduct.name} (${currentProduct.sku}) from your catalogue? Products used in orders cannot be deleted.`,'remove-product','Delete product');
    case 'remove-product':
      await api('/products/'+currentProduct.id,'DELETE');modal.close();notify('Product deleted');return render();
    case 'new':return newOrder();
    case 'order':return orderDetail(await api('/orders/'+id));
    case 'pick':{
      const p=choices.find(p=>p.id===+id),row=cart.get(p.id);
      if(!row&&cart.size>=100)throw Error('Only 100 distinct products are allowed per order.');
      cart.set(p.id,{p,qty:(row?.qty||0)+1});drawCart();return;
    }
    case 'remove':cart.delete(+id);drawCart();return;
    case 'cancel':return confirmAction('Cancel '+orderCode(currentOrder.id)+'?','All units in this order will return to stock. This cannot be undone.','restore','Cancel order');
    case 'place':case 'restore':{
      const cmd=action==='place'?'place':'cancel';
      const result=await api(`/orders/${currentOrder.id}/${cmd}`,'POST');
      orderDetail(result);
      notify(cmd==='place'?'Order placed · Stock deducted':'Order cancelled · Stock restored');
      return render();
    }
  }
}
document.addEventListener('submit',e=>{e.preventDefault();run(()=>submitForm(e.target))});
document.addEventListener('click',e=>{
  const button=e.target.closest('[data-action]');
  if(button)run(()=>act(button.dataset));
});
document.addEventListener('change',e=>{
  if(e.target.id==='period'){days=+e.target.value;render()}
  if(e.target.dataset.filter){
    filters[e.target.dataset.filter]=e.target.value;filters.page=0;render();
  }
});
let itemTimer;
document.addEventListener('input',({target})=>{
  if(target.id==='lookup'){
    clearTimeout(searchTimer);
    filters[screen==='orders'?'customerId':'q']=target.value.trim();
    filters.page=0;searchTimer=setTimeout(render,220);
  }
  if(target.id==='find-item'){
    clearTimeout(itemTimer);itemTimer=setTimeout(findItems,180);
  }
  if(target.dataset.qty){
    cart.get(+target.dataset.qty).qty=Number(target.value);updateTotal();
  }
});
modal.addEventListener('cancel',e=>{if(busy)e.preventDefault()});
modal.addEventListener('click',e=>{if(e.target===modal&&!busy){
  const r=modal.getBoundingClientRect();
  if(e.clientX<r.left||e.clientX>r.right||e.clientY<r.top||e.clientY>r.bottom)modal.close();
}});
document.querySelectorAll('[data-icon]').forEach(el=>{el.outerHTML=icon(el.dataset.icon)});
async function start(){
  if(!['live','demo'].includes(mode)){
    mode='live';
    try{
      const stats=await api('/dashboard?days=1');
      if(!stats.products&&!stats.orders)mode='demo';
    }catch{/* Live mode will display a connection error and a retry control. */}
  }
  window.addEventListener('hashchange',route);
  route();
}
start();

