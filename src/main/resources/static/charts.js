import {icon} from './icons.js';

const indian = new Intl.NumberFormat('en-IN');
export const number = x => indian.format(x);
export const money = x => '₹'+Number(x).toLocaleString('en-IN',{maximumFractionDigits:2});
export const date = value => new Date(value).toLocaleDateString('en-GB',{month:'short',day:'numeric',timeZone:'Asia/Kolkata'});

export function health({products,lowStock,outOfStock}){
  const segments=[['In stock',products-lowStock-outOfStock,'#405cef','in'],
    ['Low stock',lowStock,'#f6ad3d','low'],['Out of stock',outOfStock,'#ef6874','out']];
  let offset=0;
  const arcs=segments.filter(s=>s[1]).map(([,n,color])=>{
    const span=n/products*100, gap=n===products?0:Math.min(.7,span*.2);
    const arc=`<circle cx="60" cy="60" r="49" pathLength="100" fill="none" stroke="${color}"
      stroke-width="15" stroke-dasharray="${span-gap} 100" stroke-dashoffset="${-offset}" />`;
    offset+=span;
    return arc;
  });
  return `<article class="card health">
    <div class="section-head"><h2>Stock health</h2><button aria-label="Stock thresholds" data-action="thresholds" class="icon small">${icon('info',17)}</button></div>
    <div class="distribution">
      <div class="ring"><svg viewBox="0 0 120 120" aria-hidden="true">
        ${arcs.join('')||'<circle cx="60" cy="60" r="49" fill="none" stroke="#edf0f7" stroke-width="15"/>'}
      </svg><div><b>${number(products)}</b><span>Products</span></div></div>
      <div class="legend">${segments.map(([label,n,color,key])=>`<button data-action="stock" data-key="${key}">
        <span class="dot" style="background:${color}"></span>${label}<strong>${number(n)}</strong>
        <span>${products?Math.round(100*n/products):0}%</span></button>`).join('')}</div>
    </div></article>`;
}

export function salesCard(daily){
  const total=daily.reduce((sum,d)=>sum+d.amount,0);
  const count=daily.reduce((sum,d)=>sum+d.count,0);
  return `<article class="card sales"><div class="section-head"><h2>Order value</h2>
    <label class="period">${icon('calendar',15)}<select aria-label="Chart period" id="period">
    ${[7,14,30].map(d=>`<option value="${d}" ${d===daily.length?'selected':''}>Last ${d} days</option>`).join('')}
    </select>${icon('down',15)}</label></div>
    <div class="amount"><strong>${money(total)}</strong><span>${number(count)} placed order${count===1?'':'s'}</span></div>
    <div id="chart" tabindex="0" role="img" aria-label="Daily value of placed orders by creation date. Use arrow keys for details."></div></article>`;
}

export function drawChart(el, daily){
  const w=el.clientWidth,h=el.clientHeight;
  if(!w||!h)return;
  const max=Math.max(100,...daily.map(d=>d.amount));
  const magnitude=10**Math.floor(Math.log10(max/4));
  const step=Math.ceil(max/4/magnitude)*magnitude;
  const compact=n=>n>=10000000?n/10000000+'Cr':n>=100000?n/100000+'L':n>=1000?n/1000+'k':n;
  const left=48,right=w-12,top=12,bottom=h-30;
  const points=daily.map((d,i)=>[left+(right-left)*i/(daily.length-1),bottom-d.amount/(step*4)*(bottom-top)]);
  const ticks=Array.from({length:5},(_,i)=>{
    const y=bottom-(bottom-top)*i/4;
    return `<path d="M${left} ${y}H${right}" stroke="#e5e9f2" stroke-dasharray="4 4"/>
      <text x="1" y="${y+4}">₹${compact(step*i)}</text>`;
  });
  const labels=new Set();
  const intervals=Math.min(daily.length-1,Math.max(2,Math.min(6,Math.floor((w-left)/65))));
  for(let i=0;i<=intervals;i++)labels.add(Math.round(i*(daily.length-1)/intervals));
  const dates=[...labels].map(i=>`<text x="${i===daily.length-1?w-1:points[i][0]}" y="${h-4}"
    text-anchor="${i===daily.length-1?'end':'middle'}">${date(daily[i].date)}</text>`);
  let path='M'+points[0].join(' ');
  for(let i=1;i<points.length;i++){
    const [x0,y0]=points[i-1],[x,y]=points[i], dx=(x-x0)*.42;
    path+=` C${x0+dx} ${y0},${x-dx} ${y},${x} ${y}`;
  }
  el.innerHTML=`<svg width="100%" height="100%" aria-hidden="true"><defs>
    <linearGradient id="fade" x1="0" x2="0" y1="0" y2="1">
      <stop stop-color="#536ffa" stop-opacity=".28"/><stop offset="1" stop-color="#536ffa" stop-opacity=".015"/>
    </linearGradient></defs>${ticks.join('')}${dates.join('')}
    <path d="${path}V${bottom}H${left}Z" fill="url(#fade)"/>
    <path d="${path}" stroke="#405cef" stroke-width="3" stroke-linecap="round" fill="none"/>
    <g id="cursor"></g></svg><div class="tip" hidden></div>`;
  let active=daily.length-1;
  const tip=el.querySelector('.tip');
  function show(index,open=true){
    active=Math.max(0,Math.min(index,daily.length-1));
    const [x,y]=points[active],d=daily[active];
    el.querySelector('#cursor').innerHTML=(open?`<path d="M${x} ${top}V${bottom}" stroke="#94a3ff" stroke-dasharray="3 3"/>`:'')+
      `<circle cx="${x}" cy="${y}" r="9" fill="#415bf2" opacity=".15"/><circle cx="${x}" cy="${y}" r="5" fill="#405cef" stroke="white" stroke-width="2"/>`;
    tip.hidden=!open;
    tip.innerHTML=`${date(d.date)} · ${d.count} order${d.count===1?'':'s'}<b>${money(d.amount)}</b>`;
    tip.style.left=Math.max(0,Math.min(w-tip.offsetWidth,x-tip.offsetWidth/2))+'px';
    tip.style.top=(y>75?y-70:y+12)+'px';
  }
  const reset=()=>show(daily.length-1,false);
  el.onpointermove=el.onpointerdown=e=>show(Math.round((e.clientX-el.getBoundingClientRect().left-left)/(right-left)*(daily.length-1)));
  el.onpointerleave=el.onblur=reset;
  el.onfocus=()=>show(active);
  el.onkeydown=e=>{if(['ArrowLeft','ArrowRight'].includes(e.key)){e.preventDefault();show(active+(e.key==='ArrowLeft'?-1:1))}};
  reset();
}
