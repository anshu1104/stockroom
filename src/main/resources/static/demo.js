// A browser-only practice workspace. No network requests or writes to PostgreSQL.
const key = 'stockroom.demo.v1';
const dateKey = d => new Date(+d + 19800000).toISOString().slice(0,10);
const day = 86400000;
function seed() {
  const inventory = [
    ['Studio Headphones','HP',4999,0],['Smart Watch S2','SW',3499,2],
    ['Mechanical Keyboard','KB',2499,3],['Wireless Mouse','MS',899,4],
    ['Air Earbuds','EB',1999,5],['Travel Camera','CM',8999,0],
    ['USB-C Hub','HB',1299,24],['Laptop Stand','LS',1599,35],
    ['Braided Cable','CB',499,132],['Desk Lamp','DL',1199,31],['Desk Mat','DM',699,69],
    ['Power Bank','PB',1799,40],['Phone Case','PC',399,67],['Mini Speaker','SP',1399,28],
    ['Portable SSD','SD',5999,13],['Webcam HD','WC',2399,16],['Phone Stand','PS',349,78],
    ['Wall Charger','AC',1199,35],['Camera Tripod','TP',1999,27],['Laptop Sleeve','SL',899,31],
    ['Microphone','MC',2999,12],['USB Adapter','UA',299,91],['Monitor Arm','MA',2799,20],
    ['Gaming Mouse','GM',1599,33]
  ];
  const products=inventory.map(([name,code,price,stockQuantity],i)=>({
    id:i+1, sku:code+'-'+(101+i), name, price, stockQuantity, description:'', version:0
  }));
  const orders=[];
  const quantities=[2,4,3,5,3,6,7,4,5,3,6,4,7,3,4,6,4,6,8,5,7,9,8,5,6,10,8,11,10,8];
  for(let t=0;t<quantities.length;t++){
    const daysAgo=quantities.length-1-t;
    for(let j=0;j<quantities[t];j++){
      const i=orders.length, p=products[(i*7+t+1)%products.length];
      const quantity=1+(i%3===0?1:0), total=p.price*quantity;
      const status= i%11===3 ? 'CANCELLED' : i%7===4 ? 'DRAFT' : 'PLACED';
      const time=Date.now()-daysAgo*day-(quantities[t]-1-j)*6*60000;
      orders.unshift({id:1001+i,customerId:100+(i*13)%43,status,createdAt:new Date(time).toISOString(),
        total,items:[{productId:p.id,sku:p.sku,quantity,unitPrice:p.price,subtotal:total}]});
    }
  }
  return {products,orders,nextProduct:products.length+1,nextOrder:1001+orders.length};
}
export function resetDemo(){localStorage.removeItem(key)}
export function demoRequest(path,method,body){
  const {pathname,searchParams:params}=new URL(path,'https://demo.invalid');
  const saved=localStorage.getItem(key);
  const data=saved?JSON.parse(saved):seed();
  if(!saved)localStorage.setItem(key,JSON.stringify(data));
  const save=result=>{localStorage.setItem(key,JSON.stringify(data));return result};
  const {products,orders}=data;
  function pageOf(rows){
    const page=Number(params.get('page')),size=Number(params.get('size')||20);
    return {page,size,content:rows.slice(page*size,(page+1)*size),totalElements:rows.length,totalPages:Math.ceil(rows.length/size)};
  }
  if(pathname==='/dashboard'){
    const days=Number(params.get('days')||14);
    const daily=Array.from({length:days},(_,i)=>{
      const date=dateKey(Date.now()-(days-1-i)*day);
      const placed=orders.filter(o=>o.status==='PLACED' && dateKey(Date.parse(o.createdAt))===date);
      return {date,count:placed.length,amount:placed.reduce((sum,o)=>sum+o.total,0)};
    });
    return {daily,products:products.length,orders:orders.length,drafts:orders.filter(o=>o.status==='DRAFT').length,
      units:products.reduce((n,p)=>n+p.stockQuantity,0),inventoryValue:products.reduce((n,p)=>n+p.price*p.stockQuantity,0),
      lowStock:products.filter(p=>p.stockQuantity>0&&p.stockQuantity<=5).length,outOfStock:products.filter(p=>!p.stockQuantity).length};
  }
  if(pathname==='/dashboard/orders')return pageOf(orders.filter(o=>
    (!params.has('status')||params.get('status')===o.status)&&(!params.has('customerId')||+params.get('customerId')===o.customerId)));
  const [,kind,id,action]=pathname.split('/');
  const product=id=>products.find(p=>p.id===+id);
  if(kind==='products'){
    const current=product(id);
    if(id&&!current)throw Error('Product not found.');
    if(method==='GET'){
      if(id)return current;
      const term=(params.get('q')||'').toLowerCase(), sort=params.get('sort')||'id';
      const rows=products.filter(p=>{
        const n=p.stockQuantity;
        return (p.sku+' '+p.name).toLowerCase().includes(term)&&
          ({out:n===0,low:n>0&&n<=5,in:n>5,attention:n<=5}[params.get('stock')]??true);
      });
      const direction=params.get('direction')==='desc'?-1:1;
      return pageOf(rows.sort((a,b)=>direction*(typeof a[sort]==='string'?a[sort].localeCompare(b[sort]):a[sort]-b[sort])||a.id-b.id));
    }
    if(method==='DELETE'){
      if(orders.some(o=>o.items.some(i=>i.productId===+id)))throw Error('Order history references this product.');
      products.splice(products.indexOf(current),1);
      return save(null);
    }
    body.sku=body.sku.toUpperCase();
    if(products.some(p=>p!==current&&p.sku===body.sku))throw Error('This SKU already exists.');
    if(current){
      if(+params.get('version')!==current.version)throw Error('Product changed. Reopen it and try again.');
      return save(Object.assign(current,body,{version:current.version+1}));
    }
    const p={...body,id:data.nextProduct++,version:0};
    products.push(p);
    return save(p);
  }
  if(kind==='orders'&&!id){
    const items=body.items.map(({productId,quantity})=>{
      const p=product(productId);
      if(!p)throw Error('Product unavailable. Please refresh.');
      return {productId,quantity,sku:p.sku,unitPrice:p.price,subtotal:Math.round(p.price*100)*quantity/100};
    });
    const order={id:data.nextOrder++,status:'DRAFT',customerId:body.customerId,items,
      createdAt:new Date().toISOString(),total:items.reduce((n,i)=>n+Math.round(i.subtotal*100),0)/100};
    orders.unshift(order);
    return save(order);
  }
  const order=orders.find(o=>o.id===+id);
  if(!order)throw Error('Order not found.');
  if(method==='GET')return order;
  const place=action==='place';
  if(order.status!==(place?'DRAFT':'PLACED'))throw Error('Order status changed. Please refresh.');
  for(const item of order.items){
    const p=product(item.productId);
    if(place&&p.stockQuantity<item.quantity)throw Error(p.sku+' has only '+p.stockQuantity+' available.');
    p.stockQuantity+=place?-item.quantity:item.quantity;
    p.version++;
  }
  order.status=place?'PLACED':'CANCELLED';
  return save(order);
}
