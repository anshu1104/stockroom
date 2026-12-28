const paths = {
  grid: '<rect x="3" y="3" width="7" height="7" rx="1.4"/><rect x="14" y="3" width="7" height="7" rx="1.4"/><rect x="3" y="14" width="7" height="7" rx="1.4"/><rect x="14" y="14" width="7" height="7" rx="1.4"/>',
  box: '<path d="m12 2 9 5v10l-9 5-9-5V7zM3 7l9 5 9-5m-9 5v10M7.5 4.5l9 5"/>',
  bag: '<path d="M4 7h16l1 13a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1zM8 9V6a4 4 0 0 1 8 0v3"/>',
  layers: '<path d="m12 2 10 5-10 5L2 7zM2 12l10 5 10-5M2 17l10 5 10-5"/>',
  rupee: '<path d="M6 4h12M6 9h12M6 4h4a5 5 0 0 1 0 10H6l8 7"/>',
  refresh:'<path d="M21 3v6h-6M3 21v-6h6M21 9a9.5 9.5 0 0 0-17-3M3 15a9.5 9.5 0 0 0 17 3"/>',
  alert:'<path d="M10.3 4a2 2 0 0 1 3.4 0l8.2 14a2 2 0 0 1-1.7 3H3.8a2 2 0 0 1-1.7-3zM12 10v4m0 3v.1"/>',
  plus:'<path d="M5 12h14M12 5v14"/>', close:'<path d="m6 6 12 12M6 18 18 6"/>',
  down:'<path d="m6 9 6 6 6-6"/>', right:'<path d="m9 6 6 6-6 6"/>',
  left:'<path d="m15 6-6 6 6 6"/>', arrow:'<path d="M4 12h16m-6-6 6 6-6 6"/>',
  external:'<path d="M6 18 18 6M7 6h11v11"/>', check:'<path d="m4 12 5 5L20 6"/>',
  calendar:'<rect x="3" y="5" width="18" height="16" rx="3"/><path d="M7 3v4m10-4v4M3 10h18"/>',
  search:'<circle cx="10.5" cy="10.5" r="7.5"/><path d="m16 16 5 5"/>',
  trash:'<path d="M3 6h18M9 6V3h6v3M5 6l1 15h12l1-15M10 10v7m4-7v7"/>',
  edit:'<path d="m4 16 12-12a2 2 0 0 1 3 0l1 1a2 2 0 0 1 0 3L8 20l-5 1zM14 6l4 4"/>',
  info:'<circle cx="12" cy="12" r="9"/><path d="M12 16v-5m0-3v-.1"/>',
  db:'<ellipse cx="12" cy="5" rx="8" ry="3"/><path d="M4 5v14a8 3 0 0 0 16 0V5M4 12a8 3 0 0 0 16 0"/>',
  play:'<circle cx="12" cy="12" r="9"/><path d="m10 8 6 4-6 4z"/>',
  sort:'<path d="M7 20V4L3 8m4-4 4 4m6-4v16l4-4m-4 4-4-4"/>',
  trend:'<path d="m3 17 6-6 4 4 8-9m-6 0h6v6"/>'
};
export const icon = (name, size = 18) =>
  '<svg width="'+size+'" height="'+size+'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-linecap="round" stroke-linejoin="round" stroke-width="1.8" aria-hidden="true">'+paths[name]+'</svg>';

// Small product illustrations are selected locally. No product data leaves the browser.
export function thumbnail(name) {
  const types = [
    [/headphone|headset/i, '#e5e8f0', '<path d="M8 23v-6a12 12 0 0 1 24 0v6" fill="none" stroke="#353844" stroke-width="4"/><g fill="#5f6778" stroke="#242936" stroke-width="2"><rect x="5" y="17" width="10" height="16" rx="4" transform="rotate(-13 10 25)"/><rect x="25" y="17" width="10" height="16" rx="4" transform="rotate(13 30 25)"/></g>'],
    [/watch|band/i,'#ffe9d5','<g transform="rotate(24 20 20)"><rect x="13" y="1" width="14" height="38" rx="5" fill="#d87a37"/><rect x="9" y="9" width="22" height="22" rx="6" fill="#272632" stroke="#999" stroke-width="2"/><circle cx="20" cy="20" r="7" stroke="#ff8748" stroke-width="2" fill="none" stroke-dasharray="33 12"/><path d="M20 15v5l4 2" stroke="white" fill="none"/></g>'],
    [/keyboard/i,'#e3edf8','<g transform="rotate(-18 20 20)"><rect x="2" y="11" width="36" height="20" rx="3" fill="#373c4d"/><path d="M6 15h28M6 19h28M6 23h28M12 27h15" stroke="#b9c9e1" stroke-width="2.6" stroke-dasharray="3 1"/></g>'],
    [/mouse/i,'#e6e1fb','<g transform="rotate(28 20 20)"><rect x="9" y="3" width="22" height="34" rx="11" fill="#555973"/><path d="M20 3v13M9 17h22" stroke="#252946"/><rect x="18" y="8" width="4" height="7" rx="2" fill="#bac1ea"/></g>'],
    [/buds|earphones/i,'#dfedeb','<rect x="5" y="15" width="30" height="21" rx="8" fill="#fff" stroke="#b2c1cb"/><path d="M5 22h30" stroke="#a3aebb"/><path d="M14 15V9h-4m16 6V9h4" fill="none" stroke="#fff" stroke-linecap="round" stroke-width="7"/><path d="M10 9h2m16 0h2" stroke="#42495a" stroke-width="3"/>'],
    [/camera/i,'#e1e6eb','<rect x="3" y="10" width="34" height="23" rx="4" fill="#41485a"/><path d="M12 11l3-5h10l3 5" fill="#333"/><circle cx="20" cy="22" r="9" fill="#202638" stroke="#98a5ad" stroke-width="2"/><circle cx="18" cy="20" r="3" fill="#7799d1"/>']
  ];
  const match = types.find(([pattern]) => pattern.test(name));
  return match ? '<svg class="thumb" aria-hidden="true" viewBox="-4 -4 48 48" style="background:'+match[1]+'">'+match[2]+'</svg>'
    : '<span class="thumb">'+icon('box',21)+'</span>';
}
