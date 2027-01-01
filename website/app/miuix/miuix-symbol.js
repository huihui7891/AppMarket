// Copyright 2026, compose-miuix-ui contributors · Apache-2.0
// Web port of VariableSymbol.kt and SymbolOutline.kt. Coordinates are decoded on demand.
(() => {
  const cache = new WeakMap();
  function decode(symbol, variable) {
    const cached = cache.get(symbol);
    if (cached && (!variable || cached.variable)) return cached;
    const raw = atob(symbol.outline);
    let pos = 0;
    function uint() {
      let value = 0, shift = 0, byte;
      do {
        byte = raw.charCodeAt(pos++);
        value |= (byte & 127) << shift;
        shift += 7;
      } while (byte & 128);
      return value;
    }
    function signed() {
      const n = uint();
      return (n >>> 1) ^ -(n & 1);
    }
    const contours = uint(), count = uint();
    const lengths = Array.from({length: contours}, uint);
    const flags = pos;
    pos += Math.ceil(count / 8);
    let x = 0, y = 0;
    const points = Array.from({length: count}, (_, i) => ({
      x: x += signed(), y: y += signed(), on: !!(raw.charCodeAt(flags + (i >> 3)) & (1 << (i & 7)))
    }));
    // Validate both variation streams, but don't allocate delta arrays at the default weight.
    if (variable) {
      for (const key of ['min', 'max']) {
        for (const point of points) point[key] = [signed(), signed()];
      }
    } else {
      for (let i = 0; i < 4*count; i++) uint();
    }
    if (pos !== raw.length || lengths.reduce((a,b) => a+b, 0) !== count) throw Error('Invalid Miuix outline');
    let start = 0;
    const paths = lengths.map(length => points.slice(start, start += length));
    const outline = {paths, variable};
    cache.set(symbol, outline);
    return outline;
  }

  function pathData(paths, key, factor) {
    const mid = (a,b) => [(a[0]+b[0])/2, (a[1]+b[1])/2];
    const path = [];
    for (const contour of paths) {
      if (contour.length < 2) continue;
      const points = factor
        ? contour.map(p => [p.x + p[key][0]*factor, 1040 - p.y - p[key][1]*factor, p.on])
        : contour.map(p => [p.x, 1040 - p.y, p.on]);
      const last = points.at(-1);
      const start = points[0][2] ? points.shift() : last[2] ? points.pop() : mid(last, points[0]);
      path.push('M', start[0], start[1]);
      let control;
      for (const point of points) {
        if (control) {
          const end = point[2] ? point : mid(control, point);
          path.push('Q', control[0], control[1], end[0], end[1]);
        } else if (point[2]) path.push('L', point[0], point[1]);
        control = point[2] ? null : point;
      }
      if (control) path.push('Q', control[0], control[1], start[0], start[1]);
      path.push('Z');
    }
    return path.join(' ');
  }

  function symbol(name, weight = 330) {
    if (!Object.hasOwn(Miuix.symbols, name)) throw RangeError(`Unknown symbol: ${name}`);
    const item = Miuix.symbols[name];
    weight = Math.min(700, Math.max(150, Number(weight) || 330));
    const outline = decode(item, weight !== 330);
    // Keep one weight per outline, never a shared mutable SVG node.
    if (outline.weight !== weight) {
      const light = weight < 330;
      const factor = Math.abs(weight - 330) / (light ? 180 : 370);
      const delta = light ? item.advanceWidthDeltaMin : item.advanceWidthDeltaMax;
      outline.width = (item.advanceWidth ?? 1330) + factor * (delta ?? 0);
      outline.d = pathData(outline.paths, light ? 'min' : 'max', factor);
      outline.weight = weight;
    }
    const ns = 'http://www.w3.org/2000/svg';
    const svg = document.createElementNS(ns, 'svg');
    svg.setAttribute('viewBox', `0 0 ${outline.width} 1330`);
    svg.setAttribute('width', '1em');
    svg.setAttribute('height', '1em');
    svg.setAttribute('aria-hidden', 'true');
    svg.setAttribute('fill', `var(--mx-symbol-color, ${item.color || 'currentColor'})`);
    const shape = document.createElementNS(ns, 'path');
    shape.setAttribute('d', outline.d);
    svg.append(shape);
    return svg;
  }
  Miuix.symbol = symbol;
  customElements.define('mx-symbol', class extends HTMLElement {
    static observedAttributes = ['name', 'weight'];
    connectedCallback() {
      const name = this.getAttribute('name');
      const weight = this.getAttribute('weight');
      // Reparenting a popup reconnects its icons without changing their outlines.
      if (this.renderedName === name && this.renderedWeight === weight) return;
      this.replaceChildren(...(name ? [symbol(name, weight)] : []));
      this.renderedName = name;
      this.renderedWeight = weight;
    }
    attributeChangedCallback() { if (this.isConnected) this.connectedCallback(); }
  });
})();
