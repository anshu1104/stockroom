// Exercise the browser-only data store without a browser or database connection.
// Run with Node.js 22. No third-party packages required.
import {test, beforeEach} from 'node:test';
import assert from 'node:assert/strict';
import {demoRequest as request, resetDemo} from '../src/main/resources/static/demo.js';
const store = new Map();
globalThis.localStorage = {
  getItem:key => store.get(key),
  setItem:(key,value)=>store.set(key,value),
  removeItem:key=>store.delete(key)
};
beforeEach(resetDemo);
const get = path => request(path, 'GET');
const post = (path,body) => request(path, 'POST',body);
const stock = id => get('/products/'+id).stockQuantity;

test('demo quantities and placement are reversible exactly once',()=>{
  const order=post('/orders',{customerId:42,items:[{productId:2,quantity:2},{productId:3,quantity:1}]});
  assert.equal(order.total,9497);
  const action='/orders/'+order.id;
  assert.equal(stock(2),2);
  assert.equal(post(action+'/place').status,'PLACED');
  assert.equal(stock(2),0);
  assert.equal(stock(3),2);
  assert.throws(()=>post(action+'/place'));
  post(action+'/cancel');
  assert.throws(()=>post(action+'/cancel'));
  assert.equal(stock(2),2);
  assert.equal(stock(3),3);
});
test('short supply cannot partially decrement the first product',()=>{
  const order=post('/orders',{customerId:42,items:[{productId:3,quantity:2},{productId:2,quantity:3}]});
  assert.throws(()=>post('/orders/'+order.id+'/place'));
  assert.equal(stock(3),3);
  assert.equal(get('/orders/'+order.id).status,'DRAFT');
});
test('the demo catalogue supports editing, conflict checks, search and deletion',()=>{
  const input={name:'Test product',sku:'sku-47',price:249.99,stockQuantity:30};
  const p=post('/products',input);
  assert.throws(()=>post('/products',input));
  const url='/products/'+p.id;
  request(url+'?version=0','PUT',{...input,stockQuantity:3});
  assert.throws(()=>request(url+'?version=0','PUT',input));
  assert.equal(get('/products?q=sku-47&stock=low').content[0].id,p.id);
  request(url,'DELETE');
  assert.equal(get('/products?q=sku-47').totalElements,0);
});
test('overview, pagination and reset stay consistent',()=>{
  const base=get('/dashboard?days=7');
  assert.equal(base.daily.length,7);
  assert.equal(get('/products?stock=attention').totalElements,base.lowStock+base.outOfStock);
  assert.equal(get('/dashboard/orders?status=DRAFT').totalElements,base.drafts);
  assert.equal(get('/dashboard/orders?page=1&size=5').content.length,5);
  post('/orders',{customerId:999,items:[{productId:2,quantity:1}]});
  assert.equal(get('/dashboard/orders?customerId=999').totalElements,1);
  resetDemo();
  assert.equal(get('/dashboard').orders,base.orders);
});
