// Apache-2.0 · Web rendering of Miuix GlassStyles and GlassMaterials
(() => {
  const {styles, materials} = Miuix.glassPresets;
  const ns = 'http://www.w3.org/2000/svg';
  const filters = document.createElementNS(ns, 'svg');
  filters.style.cssText = 'position:absolute;width:0;height:0;pointer-events:none';
  filters.setAttribute('aria-hidden','true');
  document.body.append(filters);
  const supportsRefraction = CSS.supports('backdrop-filter','url(#mx)');
  const shared = new Map();
  const visible = new Set();
  const applied = new WeakMap();
  let uid = 0;
  function node(parent, tag, attrs) {
    const el = document.createElementNS(ns, tag);
    for (const [key, val] of Object.entries(attrs)) el.setAttribute(key, val);
    parent.append(el);
    return el;
  }

  // Encode the surface normal at a rounded edge in R/G for feDisplacementMap.
  function normals(width, height, radii, edge) {
    const canvas = document.createElement('canvas');
    const scale = Math.min(1, 420 / Math.max(width, height));
    const w = canvas.width = Math.ceil(width * scale), h = canvas.height = Math.ceil(height * scale);
    const ctx = canvas.getContext('2d');
    const data = ctx.createImageData(w, h);
    const corners = radii.map(radius => Math.min(w / 2, h / 2, radius * scale));
    const band = Math.max(1, Math.min(w / 2, h / 2, edge.width * scale / 3));
    // Outside the rounded ends, all middle rows (and columns) have identical normals.
    const cap = Math.ceil(Math.max(band,...corners));
    const pixels = new Uint32Array(data.data.buffer);
    for (let y = 0; y < h; y++) {
      if (y > cap && y < h-cap) {
        pixels.copyWithin(y*w,cap*w,(cap+1)*w);
        continue;
      }
      for (let x = 0; x < w; x++) {
        if (x > cap && x < w-cap) {
          pixels.fill(pixels[y*w+cap],y*w+x,y*w+w-cap);
          x = w-cap;
        }
        const dx = x + .5 - w / 2, dy = y + .5 - h / 2;
        const r = corners[(dy >= 0 ? 2 : 0) + (dx >= 0 ? 1 : 0)];
        const a = Math.abs(dx) - w / 2 + r, b = Math.abs(dy) - h / 2 + r;
        const d = a > 0 && b > 0 ? Math.hypot(a,b) : Math.max(0,a,b);
        const inset = r - d - Math.min(Math.max(a,b), 0);
        const i = (y * w + x) * 4;
        data.data[i+3] = 255;
        if (inset >= band) {
          data.data[i] = data.data[i+1] = 128;
          continue;
        }
        const power = 124 * (1 - Math.max(inset, 0) / band) ** Math.max(.5, edge.pow / 2);
        data.data[i] = 128 - Math.sign(dx) * power * (d ? Math.max(a,0)/d : +(a > b));
        data.data[i+1] = 128 - Math.sign(dy) * power * (d ? Math.max(b,0)/d : +(b >= a));
      }
    }
    ctx.putImageData(data,0,0);
    return canvas.toDataURL();
  }

  // TiltLight: move the light in normalized coordinates, not the content.
  function setTilt(el,roll = 0,pitch = 0) {
    if (!applied.has(el)) glass(el);
    const current = applied.get(el);
    current.roll = roll;
    current.pitch = pitch;
    const {directionX,directionY} = current.style.light;
    const angle = Math.atan2(directionX+.1*roll,-directionY+.1*pitch);
    el.style.setProperty('--mx-light-angle',angle+'rad');
  }
  function glass(el) {
    const dark = el.closest('.miuix')?.dataset.theme === 'dark';
    const preset = el.dataset.glass || (dark ? 'CommonMediumRegularDark' : 'CommonMediumRegularLowLight');
    const type = el.dataset.material || (el.matches('dialog,.mx-dialog-surface,.mx-sheet-surface') ? 'DialogGlass' : el.matches('.mx-menu,.mx-rich,.mx-popup-surface') ? 'PopupViewGlass' : el.matches('.mx-bar') ? 'ActionBarMask' : 'PuredThinGlass');
    const mat = materials[type] || materials[type + (dark ? 'Dark' : 'Light')];
    // A menu is reparented on every open/close. Reuse its material while inputs match.
    const style = styles[preset];
    const previous = applied.get(el);
    const tracked = el.matches(':is(.mx-panel,[data-glass]):not(.mx-menu,[aria-haspopup=menu])');
    const refract = supportsRefraction && tracked && el.hasAttribute('data-glass') && el.dataset.shading !== 'off';
    if (!style || !mat) throw RangeError(`Unknown Miuix glass preset: ${!style ? preset : type}`);
    if (previous?.style === style && previous.material === mat && previous.tracked === tracked && previous.refract === refract) {
      if (refract && visible.has(el)) updateRefraction(el);
      return;
    }
    const state = previous || {};
    if (tracked !== !!state.tracked) {
      if (tracked) viewport.observe(el);
      else untrack(el);
    }
    Object.assign(state, {style, material:mat, tracked, refract});
    applied.set(el, state);
    const {blend, inner, reflect, light} = style;
    const tint = inner.tint.map(n => Math.round(n * 255)).join(' ');
    const layers = mat.layers.map(([color]) => `linear-gradient(${color},${color})`).reverse();
    const modes = {PlusDarker:'darken',SoftLight:'soft-light',HardLight:'hard-light',ColorBurn:'color-burn',SrcOver:'normal'};
    const blends = mat.layers.map(([,mode]) => modes[mode] || mode.toLowerCase()).reverse();
    const set = (k,v) => el.style.setProperty('--mx-' + k, v);
    set('layers', layers.join(','));
    set('blends', blends.join(','));
    if (!el.matches('.mx-menu')) set('glass-tint', `rgb(${tint} / ${Math.min(.74,inner.tintStrength * inner.alpha * .45)})`);
    set('shine', Math.min(.95,(light.intensity + reflect.strength) * .26));
    if (el.matches('.mx-edge')) setTilt(el,previous?.roll,previous?.pitch);
    set('saturation', Math.max(0, 1 + (blend.saturation - 1) * blend.amount));
    set('brightness', Math.max(.2,1 + (blend.brightness - blend.darker) * blend.amount));
    set('blur', mat.blur + 'px');
    if (tracked) syncPanel(el);
  }

  // Filters are immutable: resizing one panel must not change any of its peers.
  function release(el, state) {
    const entry = state.filter;
    if (!entry) return;
    if (--entry.users === 0) {
      entry.filter.remove();
      shared.delete(entry.key);
    }
    state.filter = null;
    el.style.removeProperty('--mx-refract');
  }
  function updateRefraction(el) {
    const state = applied.get(el);
    if (!state?.refract || !visible.has(el) || scrolling?.contains(el)) return;
    const {edge, refract} = state.style;
    const w = el.offsetWidth, h = el.offsetHeight;
    if (!w || !h) return;
    const css = getComputedStyle(el);
    const radii = [css.borderTopLeftRadius,css.borderTopRightRadius,css.borderBottomLeftRadius,css.borderBottomRightRadius]
      .map(corner => parseFloat(corner) * (corner.endsWith('%') ? Math.min(w,h) / 100 : 1));
    const scale = Math.min(w,h,edge.thickness) / 3 * (1 - 1 / refract.ior);
    const key = [w,h,...radii,edge.width,edge.pow,scale].join(':');
    if (state.filter?.key === key) return;
    release(el, state);
    let entry = shared.get(key);
    if (!entry) {
      const filter = node(filters, 'filter', {id:'mx-refraction-' + ++uid, x:0,y:0,width:1,height:1,'color-interpolation-filters':'sRGB'});
      node(filter,'feImage',{width:'100%',height:'100%',preserveAspectRatio:'none',result:'normal',href:normals(w,h,radii,edge)});
      node(filter,'feDisplacementMap',{in:'SourceGraphic',in2:'normal',xChannelSelector:'R',yChannelSelector:'G',scale});
      entry = {key, filter, users:0};
      shared.set(key, entry);
    }
    entry.users++;
    state.filter = entry;
    el.style.setProperty('--mx-refract', `url(#${entry.filter.id})`);
  }
  const resize = new ResizeObserver(entries => entries.forEach(({target}) => updateRefraction(target)));
  let scrolling, scrollTimer;
  function syncPanel(el) {
    const state = applied.get(el);
    const inView = visible.has(el);
    const paused = !inView || !!scrolling?.contains(el);
    el.classList.toggle('mx-glass-paused', paused);
    resize.unobserve(el);
    if (!inView || !state.refract) release(el, state);
    else if (!paused) resize.observe(el);
  }
  const viewport = new IntersectionObserver(entries => {
    for (const {target, isIntersecting} of entries) {
      if (!applied.get(target)?.tracked) continue;
      if (isIntersecting) visible.add(target);
      else visible.delete(target);
      syncPanel(target);
    }
  }, {root:document, rootMargin:'96px'});

  // Switch once per scroll burst, not once per frame or for unrelated scrollers.
  document.addEventListener('scroll', ({target}) => {
    if (target !== scrolling) {
      if (visible.size < 2 || [...visible].filter(el => target.contains(el)).length < 2) return;
      scrolling = target;
      visible.forEach(syncPanel);
    }
    clearTimeout(scrollTimer);
    scrollTimer = setTimeout(() => {
      scrolling = null;
      visible.forEach(syncPanel);
    }, 140);
  }, {capture:true, passive:true});

  function untrack(el) {
    viewport.unobserve(el);
    resize.unobserve(el);
    visible.delete(el);
    el.classList.remove('mx-glass-paused');
    release(el, applied.get(el));
  }
  function remove(el) {
    if (applied.get(el)?.tracked) untrack(el);
    applied.delete(el);
  }
  const selector = '.mx-glass,[data-glass],.mx-tabs:not(.mx-scroll),.mx-nav,.mx-menu';
  function scan(root, fn) {
    if (!(root instanceof Element)) return;
    if (root.matches(selector)) fn(root);
    root.querySelectorAll(selector).forEach(fn);
  }
  scan(document.body, glass);
  new MutationObserver(records => {
    for (const record of records) {
      if (record.type === 'attributes') {
        if (record.attributeName === 'data-theme') scan(record.target, glass);
        else if (record.target.matches(selector)) glass(record.target);
        else remove(record.target);
      } else {
        record.removedNodes.forEach(n => { if (!n.isConnected) scan(n, remove); });
        record.addedNodes.forEach(n => { if (n.isConnected) scan(n, glass); });
      }
    }
  }).observe(document.body,{subtree:true,childList:true,attributeFilter:['data-theme','data-glass','data-material','data-shading']});
  Miuix.glass = glass;
  Miuix.setTilt = setTilt;
})();
