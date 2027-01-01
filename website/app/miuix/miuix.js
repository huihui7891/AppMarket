/* Miuix Web UI · SPDX-License-Identifier: Apache-2.0 */
(() => {
  const system = matchMedia('(prefers-color-scheme: dark)');

  function setTheme(mode, root = document.querySelector('.miuix')) {
    const theme = mode === 'auto' ? (system.matches ? 'dark' : 'light') : mode;
    if (root.dataset.mode !== mode) root.dataset.mode = mode;
    if (root.dataset.theme !== theme) root.dataset.theme = theme;
  }

  system.addEventListener('change', () => {
    document.querySelectorAll('.miuix[data-mode="auto"]').forEach(root => setTheme('auto', root));
  });

  function updateSlider(input) {
    const group = input.closest('.mx-dual');
    const track = group || input;
    const min = Number(input.min || 0), max = Number(input.max || 100);
    const [low,high] = group ? group.querySelectorAll('input') : [input];
    const points = track.dataset.mxPoints?.split(',').map(Number).filter(p => p >= min && p <= max);
    // Apply magnetic stops during dragging only; arrows must still reach every step.
    if (points && (track.matches(':active') || group?.onpointermove)) {
      let distance = (max-min)*Number(track.dataset.mxMagnet ?? .02);
      const value = input.valueAsNumber;
      for (const point of points) {
        if (Math.abs(point-value) >= distance) continue;
        input.value = point;
        distance = Math.abs(point-value);
      }
    }
    if (group) {
      if (low.valueAsNumber > high.valueAsNumber) input.value = input === low ? high.value : low.value;
      high.setAttribute('aria-valuemin', low.value);
      low.setAttribute('aria-valuemax', high.value);
    }
    const size = Number(track.dataset.mxThumbSize || 28);
    const position = value => {
      const fraction = max > min ? (value-min)/(max-min) : 0;
      return `calc(${fraction*100}% + ${size*(.5-fraction)}px)`;
    };
    const fill = group ? (input === low ? '--mx-start' : '--mx-end') : '--mx-fill';
    if (points && !track.hasAttribute('data-mx-hide-points')) {
      const vertical = track.matches('.mx-vertical');
      const reverse = getComputedStyle(track).direction === 'rtl';
      const radius = (group ? 3.855/28 : 1/7.5)*size;
      const dots = points.map(point => {
        const active = group ? point >= low.valueAsNumber && point <= high.valueAsNumber : point <= input.valueAsNumber;
        const pos = position(reverse ? max+min-point : point);
        const color = active ? 'var(--mx-point-active)' : 'var(--mx-point)';
        return `radial-gradient(circle at ${vertical ? '50% '+pos : pos+' 50%'},${color} ${radius-.25}px,transparent ${radius+.25}px)`;
      });
      track.style.setProperty('--mx-points',dots.join(',') || 'none');
    }
    track.style.setProperty(fill,position(input.valueAsNumber));
    if (input.id) {
      document.querySelectorAll(`output[for="${CSS.escape(input.id)}"]`).forEach(out => {
        out.value = input.value + (out.dataset.unit || '');
      });
    }
  }

  function init(container = document) {
    if (container.matches?.('.miuix[data-mode]')) setTheme(container.dataset.mode,container);
    container.querySelectorAll('.miuix[data-mode]').forEach(root => setTheme(root.dataset.mode,root));
    container.querySelectorAll('.mx-slider').forEach(updateSlider);
    // :placeholder-shown tracks native edits, form resets and programmatic values.
    container.querySelectorAll(':is(.mx-field,.mx-search) > :is(input,textarea):not([placeholder]):has(~ :is(span,.mx-clear))')
      .forEach(input => input.placeholder = ' ');
    container.querySelectorAll('.mx-tabs:not(.mx-scroll), .mx-nav, .mx-rail').forEach(initTrack);
    container.querySelectorAll('.mx-top-bar').forEach(initTopBar);
    container.querySelectorAll('.mx-tabs.mx-scroll.mx-contour,.mx-crumbs').forEach(initStrip);
  }

  function snackbar(message, root = document.querySelector('.miuix'), options = {}) {
    let host = root.matches?.('.mx-snackbar-host') ? root : root.querySelector('.mx-snackbar-host');
    if (!host) {
      host = document.createElement('div');
      host.className = 'mx-snackbar-host';
      host.setAttribute('role','status');
      host.setAttribute('aria-atomic','false');
      root.append(host);
    }
    const bar = options.content ? options.content({visuals:options,dismiss:() => dismiss(),performAction:() => dismiss(0,true)}) : document.createElement('div');
    bar.classList.add('mx-snackbar');
    if (!options.content) {
      const text = document.createElement('span');
      text.textContent = message;
      bar.append(text);
    }
    const {label, run, withDismissAction, duration = 4000} = options;
    let resolve;
    const result = new Promise(done => resolve = done);
    const timer = duration === Infinity ? null : setTimeout(() => dismiss(),duration);
    function dismiss(direction = 0, action = false) {
      if (bar.inert) return;
      bar.inert = true;
      clearTimeout(timer);
      resolve(action ? 'action' : 'dismissed');
      const transform = direction ? `translateX(${direction * 100}%)` : 'translateY(12px)';
      bar.animate({transform,opacity:0},{duration:reduced.matches ? 0 : 180,fill:'forwards'}).finished.then(() => bar.remove());
    }
    if (label && !options.content) {
      const button = document.createElement('button');
      button.className = 'mx-btn mx-primary';
      button.type = 'button';
      button.textContent = label;
      button.onclick = () => {
        if (bar.inert) return;
        dismiss(0,true);
        run?.();
      };
      bar.append(button);
    }
    if (withDismissAction && !options.content) {
      const close = document.createElement('button');
      close.type = 'button';
      close.setAttribute('aria-label','关闭');
      close.textContent = '×';
      close.onclick = () => dismiss();
      bar.append(close);
    }
    bar.onpointerdown = e => {
      if (options.swipe === false || !e.isPrimary || e.button !== 0 || e.target.closest('button')) return;
      bar.setPointerCapture(e.pointerId);
      bar.onpointermove = move => {
        if (move.pointerId === e.pointerId) bar.style.transform = `translateX(${move.clientX-e.clientX}px)`;
      };
      bar.onpointerup = bar.onlostpointercapture = end => {
        if (end.pointerId !== e.pointerId) return;
        bar.onpointermove = bar.onpointerup = bar.onlostpointercapture = null;
        const dx = end.clientX - e.clientX;
        if (end.type === 'pointerup' && Math.abs(dx) >= bar.offsetWidth / 2) dismiss(Math.sign(dx));
        else {
          const from = bar.style.transform;
          bar.style.transform = '';
          if (from && !reduced.matches) bar.animate([{transform:from},{transform:'none'}],160);
        }
      };
    };
    host.prepend(bar);
    return {dismiss:() => dismiss(),performAction:() => dismiss(0,true),result};
  }

  // Keep the native popover's outside-click and Escape behavior.
  document.addEventListener('toggle', event => {
    const tip = event.target;
    if (!tip.matches('.mx-rich[popover]') || event.newState !== 'open') return;
    const anchor = event.source || tip.mxAnchor || document.querySelector(`[popovertarget="${CSS.escape(tip.id)}"]`);
    if (!anchor) return;
    const place = () => {
      const rect = anchor.getBoundingClientRect();
      const width = tip.offsetWidth, height = tip.offsetHeight;
      const rtl = anchor.matches(':dir(rtl)');
      const side = {Start:rtl ? 'Right' : 'Left',End:rtl ? 'Left' : 'Right'}[tip.dataset.position] ?? tip.dataset.position;
      const horizontal = side === 'Left' || side === 'Right';
      const before = horizontal ? rect.left : rect.top;
      const after = horizontal ? innerWidth-rect.right : innerHeight-rect.bottom;
      const needed = (horizontal ? width : height) + 16;
      const flip = side === 'Above' || side === 'Left' ? before >= needed || before > after : after < needed && after < before;
      const left = horizontal ? (flip ? rect.left-width-8 : rect.right+8) : rect.left+(rect.width-width)/2;
      const top = horizontal ? rect.top+(rect.height-height)/2 : (flip ? rect.top-height-8 : rect.bottom+8);
      tip.style.left = Math.max(8, Math.min(innerWidth-width-8,left)) + 'px';
      tip.style.top = Math.max(8, Math.min(innerHeight-height-8,top)) + 'px';
    };
    const events = new AbortController();
    place();
    window.addEventListener('resize',place,{signal:events.signal});
    document.addEventListener('scroll',place,{capture:true,signal:events.signal});
    tip.addEventListener('beforetoggle', () => events.abort(),{once:true});
  },true);

  document.addEventListener('input', event => {
    if (event.target.matches('.mx-slider')) updateSlider(event.target);
  },true);
  // Center only the strip, without moving a surrounding page or pager.
  function centerItem(strip, item, animate) {
    if (strip.scrollWidth <= strip.clientWidth) return;
    const delta = item.getBoundingClientRect().left - strip.getBoundingClientRect().left + (item.offsetWidth-strip.clientWidth)/2;
    strip.scrollBy({left:delta,behavior:animate && !reduced.matches ? 'smooth' : 'instant'});
  }
  const strips = new WeakSet();
  function initStrip(strip) {
    if (strips.has(strip)) return;
    strips.add(strip);
    const crumbs = strip.matches('.mx-crumbs');
    const chip = crumbs ? null : document.createElement('span');
    if (chip) {
      chip.className = 'mx-indicator';
      chip.setAttribute('aria-hidden','true');
      strip.prepend(chip);
    }
    function align(animate) {
      const item = crumbs ? strip.querySelector(':scope > [aria-current]:not([aria-current=false])') : strip.querySelector('input:checked')?.closest('label');
      if (chip) chip.hidden = !item;
      if (!item || !strip.clientWidth) return;
      if (chip) {
        chip.style.transitionDuration = animate ? '' : '0s';
        chip.style.width = item.offsetWidth+'px';
        chip.style.translate = item.offsetLeft+'px';
      }
      centerItem(strip,item,animate);
    }
    new ResizeObserver(() => align(false)).observe(strip);
    if (crumbs) new MutationObserver(() => align(true)).observe(strip,{subtree:true,childList:true,attributeFilter:['aria-current']});
    else {
      strip.addEventListener('change', () => align(true));
      strip.closest('form')?.addEventListener('reset', () => requestAnimationFrame(() => align(false)));
    }
  }
  document.addEventListener('change', ({target}) => {
    if (target.matches('.mx-tabs.mx-scroll:not(.mx-contour) input:checked')) {
      target.closest('label').scrollIntoView({block:'nearest',inline:'nearest'});
    }
  });
  document.addEventListener('reset', event => requestAnimationFrame(() => init(event.target)));

  // GlassMotion: independent leading/trailing edge springs stretch the indicator in flight.
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');
  // Advance a damped spring by elapsed time, keeping velocity across target changes.
  function advanceEdge(edge, dt, threshold = .05) {
    const {position, velocity, target, damping, response} = edge;
    const omega = 2*Math.PI/response;
    const decay = damping*omega;
    const frequency = omega*Math.sqrt(1-damping*damping);
    const c = Math.cos(frequency*dt);
    const s = frequency ? Math.sin(frequency*dt)/frequency : dt;
    const fade = Math.exp(-decay*dt);
    const offset = position-target;
    edge.position = target + fade*(offset*c + (velocity+decay*offset)*s);
    edge.velocity = fade*(velocity*c - (omega*omega*offset+decay*velocity)*s);
    if (Math.abs(edge.position-target) < threshold && Math.abs(edge.velocity) < threshold*20) {
      edge.position = target;
      edge.velocity = 0;
    }
  }

  function initTopBar(bar) {
    const title = bar.nextElementSibling;
    if (bar.dataset.mxReady) return;
    const expandable = title?.matches('.mx-large-title');
    bar.dataset.mxReady = 'true';
    const scroller = bar.closest('.mx-scroll') || document;
    const viewport = scroller === document ? document.documentElement : scroller;
    let height = expandable ? 0 : 32, last;
    function update() {
      if (!height) return;
      const y = scroller === document ? window.scrollY : scroller.scrollTop;
      const progress = Math.min(1,Math.max(0,y / height));
      if (progress === last) return;
      last = progress;
      bar.classList.toggle('mx-scrolled',progress > 0);
      bar.classList.toggle('mx-compact',!expandable || progress >= 1/3);
      bar.style.setProperty('--mx-collapse',progress);
      if (expandable) title.style.setProperty('--mx-title-fade',Math.min(1,progress*3));
    }
    function measure() {
      const size = title.offsetHeight;
      if (!size) return;
      if (size !== height) {
        height = size;
        // A new scrollbar can resize the observed title. Write outside the observer cycle.
        requestAnimationFrame(() => viewport.style.setProperty('--mx-title-height',height+'px'));
      }
      update();
    }
    if (expandable) {
      viewport.classList.add('mx-collapsible');
      new ResizeObserver(measure).observe(title);
    } else update();
    scroller.addEventListener('scroll',update,{passive:true});
  }

  function initTrack(track) {
    if (track.querySelector('.mx-indicator')) return;
    const chip = document.createElement('span');
    chip.className = 'mx-indicator';
    chip.setAttribute('aria-hidden', 'true');
    track.prepend(chip);
    const rail = track.matches('.mx-rail');
    const overhang = track.matches('.mx-nav') ? 5 : 0;
    const left = {}, right = {};
    let frame, lastTime, trackWidth, drag;

    function paint(moving = false) {
      // Only constrain the rendered edges: the free edge can still squeeze and rebound.
      const inset = Math.min(3,trackWidth/2);
      const end = trackWidth-inset;
      const x = Math.max(inset,Math.min(end,left.position));
      const width = Math.max(0,Math.min(end,right.position)-x);
      // Clip a fixed layer so the moving edges do not trigger layout on each frame.
      const style = chip.style;
      if (moving) {
        style.width = '100%';
        style.translate = '';
        style.clipPath = `inset(0 ${trackWidth-x-width}px 0 ${x}px round 999px)`;
        style.transformOrigin = (x+width/2)+'px center';
      } else {
        style.clipPath = style.transformOrigin = '';
        style.width = width+'px';
        style.translate = x+'px';
      }
    }
    function tick(now) {
      const dt = Math.max(0,now-lastTime)/1000;
      lastTime = now;
      advanceEdge(left,dt);
      advanceEdge(right,dt);
      const moving = left.position !== left.target || right.position !== right.target || left.velocity || right.velocity;
      paint(moving);
      frame = moving ? requestAnimationFrame(tick) : null;
    }
    function move(x, end, mode, movingRight = x > left.position) {
      if (mode && x === left.target && end === right.target) return;
      left.target = x;
      right.target = end;
      if (!mode || reduced.matches || left.position == null) {
        cancelAnimationFrame(frame);
        frame = null;
        left.position = x;
        right.position = end;
        left.velocity = right.velocity = 0;
        paint();
        return;
      }
      for (const edge of [left,right]) {
        const leading = movingRight ? edge === right : edge === left;
        edge.damping = mode === 'drag' ? 1 : leading ? .7 : .75;
        edge.response = mode === 'drag' ? .15 : leading ? .4 : .5;
      }
      if (frame == null) {
        lastTime = performance.now();
        frame = requestAnimationFrame(tick);
      }
    }
    function bounds(label, origin, scale) {
      if (rail) return {label,x:label.offsetLeft,end:label.offsetLeft+label.offsetWidth};
      const rect = label.getBoundingClientRect();
      return {label, x:(rect.left-origin)/scale-overhang, end:(rect.right-origin)/scale+overhang};
    }
    function align(mode) {
      const selected = track.querySelector('input:checked')?.closest('label');
      const height = selected?.offsetHeight;
      if (!height) {
        chip.hidden = true;
        return;
      }
      if (chip.hidden) chip.hidden = false;
      if (rail) {
        const top = selected.offsetTop+'px';
        if (mode && !reduced.matches && chip.style.top !== top) {
          chip.animate([{top:getComputedStyle(chip).top},{top}],{id:'mx-rail-y',duration:300,easing:'cubic-bezier(.2,.8,.2,1)'});
        }
        chip.style.top = top;
        chip.style.height = height+'px';
      }
      const rect = track.getBoundingClientRect();
      if (!rect.width) return;
      // The bar can be scaled during a navigation/action handoff. Keep spring targets in layout pixels.
      trackWidth = track.offsetWidth;
      const {x,end} = bounds(selected,rect.left,rect.width/trackWidth);
      move(x,end,mode);
    }
    let motion = [];
    function finishMorph() {
      for (const animation of motion) animation.cancel();
      motion = [];
      track.classList.remove('mx-morphing');
    }
    new ResizeObserver(() => { if (!motion.length) align(); }).observe(track);
    track.closest('form')?.addEventListener('reset', () => requestAnimationFrame(() => align()));
    track.addEventListener('change', e => {
      if (motion.length) finishMorph();
      align(chip.hidden ? null : 'settle');
      if (rail && track.scrollHeight > track.clientHeight) e.target.closest('label')?.scrollIntoView({block:'nearest'});
    });
    if (rail) {
      const toggle = track.querySelector('button[aria-expanded]');
      if (toggle?.getAttribute('aria-expanded') === 'true') track.classList.add('mx-expanded');
      toggle?.setAttribute('aria-expanded',track.classList.contains('mx-expanded'));
      toggle?.addEventListener('click', () => {
        const rows = [...track.querySelectorAll(':scope > label')];
        const group = track.querySelector(':scope > [role=group]');
        const parts = [toggle,...rows,chip];
        if (group) parts.push(group);
        // Read actual positions, including a partially completed flight on a rapid reversal.
        function snapshot() {
          const box = track.getBoundingClientRect();
          // Grid reports auto margins as zero; measure the actual inset from the content edge.
          const parent = track.parentElement;
          const bounds = parent.getBoundingClientRect();
          const style = getComputedStyle(parent);
          const start = track.matches(':dir(rtl)') ? bounds.right-box.right : box.left-bounds.left;
          const margin = start-parseFloat(style.paddingInlineStart)-parseFloat(style.borderInlineStartWidth);
          const slots = parts.map(el => {
            if (!el.offsetHeight) return null;
            const rect = el.getBoundingClientRect();
            return {translate:`${rect.left-box.left}px ${rect.top-box.top}px`, width:rect.width+'px',
              height:rect.height+'px',paddingInlineStart:getComputedStyle(el).paddingInlineStart,opacity:getComputedStyle(el).opacity};
          });
          return {width:box.width+'px',height:box.height+'px',marginInlineStart:margin+'px',slots};
        }
        if (frame != null) paint(); // Snapshot the visible capsule, not its clipping layer.
        const before = !reduced.matches && track.offsetWidth && snapshot();
        finishMorph();
        for (const a of chip.getAnimations()) if (a.id === 'mx-rail-y') a.cancel();
        const expanded = track.classList.toggle('mx-expanded');
        toggle.setAttribute('aria-expanded',expanded);
        track.scrollTop = 0;
        align();
        if (before) {
          const after = snapshot();
          const morph = 'cubic-bezier(.4,0,.2,1)';
          // GlassNavigationRail.kt: the panel rebounds slightly, later rows settle more slowly.
          const rowEase = 'cubic-bezier(.18,.74,.26,1)';
          const duration = expanded ? 350 : 420;
          const play = (el,from,to,ms,easing) => motion.push(el.animate([from,to],{duration:ms,easing,fill:'both'}));
          track.classList.add('mx-morphing');
          if (chip.hidden && before.slots[parts.indexOf(chip)]) chip.hidden = false;
          play(track,{width:before.width,marginInlineStart:before.marginInlineStart},
            {width:after.width,marginInlineStart:after.marginInlineStart},300,morph);
          play(track,{height:before.height},{height:after.height},expanded ? 520 : duration,
            expanded ? 'cubic-bezier(.22,.82,.32,1.08)' : rowEase);
          const selected = track.querySelector('input:checked')?.closest('label');
          const selectedIndex = group?.contains(selected) ? rows.length+1 : rows.indexOf(selected);
          const hidden = slots => ({...slots[rows.length],opacity:0});
          parts.forEach((el,i) => {
            const from = before.slots[i], to = after.slots[i];
            if (!from && !to) return;
            const index = Math.max(0,el === chip ? selectedIndex : i-1);
            // Secondary destinations emerge from the last collapsed tab, not the page origin.
            play(el,from || hidden(before.slots),to || hidden(after.slots),duration*(1+.03*index),rowEase);
          });
          const current = motion;
          Promise.allSettled(current.map(a => a.finished)).then(() => {
            if (motion !== current) return;
            finishMorph();
            align();
          });
        }
        track.dispatchEvent(new CustomEvent('expandedchange',{bubbles:true,detail:expanded}));
      });
    }
    track.addEventListener('pointerdown', e => {
      if (!e.isPrimary || e.button !== 0) return;
      if (motion.length || track.closest('[inert],[hidden]') || (rail && (track.matches('.mx-expanded') || e.target.closest('button')))) return;
      if (!trackWidth) align();
      // Freeze hit regions for this gesture, independent of the stretched capsule.
      const rect = track.getBoundingClientRect();
      const origin = rect.left;
      const scale = rect.width/track.offsetWidth;
      const slots = [...track.querySelectorAll('label')].filter(label => label.offsetWidth).map(label => bounds(label,origin,scale));
      if (!slots.length) return;
      const nearest = x => {
        const distance = slot => Math.abs((slot.x+slot.end)/2 - (x-origin)/scale);
        return slots.reduce((a,b) => distance(a) <= distance(b) ? a : b);
      };
      const first = nearest(e.clientX);
      if (first.label.querySelector('input').disabled) return;
      if (chip.hidden) {
        chip.hidden = false;
        if (rail) {
          chip.style.top = first.label.offsetTop+'px';
          chip.style.height = first.label.offsetHeight+'px';
        }
      }
      track.setPointerCapture(e.pointerId);
      drag = {nearest, first, scale, current:first, start:e.clientX, last:e.clientX};
      track.classList.add('mx-pressed');
      first.label.classList.add('mx-touch');
      move(first.x,first.end,'settle');
    });
    track.addEventListener('pointermove', e => {
      if (!drag || !track.hasPointerCapture(e.pointerId)) return;
      const travel = (e.clientX-drag.start)/drag.scale;
      const delta = (e.clientX-drag.last)/drag.scale;
      drag.last = e.clientX;
      if (Math.abs(travel)<4 && !drag.moved) return;
      drag.moved = true;
      const next = drag.nearest(e.clientX);
      const changed = next !== drag.current;
      if (changed) {
        drag.current.label.classList.remove('mx-touch');
        next.label.classList.add('mx-touch');
        drag.current = next;
      }
      const inset = overhang ? 0 : 3;
      const limit = trackWidth-inset;
      const width = drag.first.end-drag.first.x;
      const x = Math.max(inset,Math.min(limit-width,drag.first.x+travel));
      const end = x+width;
      const trail = changed ? 0 : Math.min(Math.abs(delta)*4,60/devicePixelRatio);
      move(delta > 0 && end < limit ? x-trail : x,
        delta < 0 && x > inset ? end+trail : end, changed ? 'settle' : 'drag', delta > 0);
    });
    function release(e) {
      if (!drag || !e.isPrimary) return;
      const input = drag.nearest(e.clientX).label.querySelector('input');
      drag.current.label.classList.remove('mx-touch');
      drag = null;
      track.classList.remove('mx-pressed');
      if (e.type === 'pointerup' && !track.closest('[inert],[hidden]') && !input.disabled && !input.checked) input.click();
      else align('settle');
    }
    track.addEventListener('pointerup',release);
    track.addEventListener('lostpointercapture',release);
  }

  // GlassPopupSurface: place in the page layer, not inside a clipped glass card.
  const stack = [];
  const closingMenus = new WeakMap();
  // GlassTransformPopup moves a visual copy, leaving the real control in layout.
  function copyContent(anchor, style) {
    const copy = document.createElement('span');
    copy.className = 'mx-popup-copy';
    copy.inert = true;
    Object.assign(copy.style, {
      font: style.font, color: style.color, gap: style.gap, flexDirection: style.flexDirection
    });
    // Fade in only the button surface behind the moving glyphs, never a second set of glyphs.
    const surface = document.createElement('span');
    Object.assign(surface.style, {
      position: 'absolute', inset: 0, zIndex: -1, opacity: 0, borderRadius: style.borderRadius,
      background: style.background, boxShadow: style.boxShadow, backdropFilter: style.backdropFilter
    });
    copy.append(surface);
    for (const node of anchor.childNodes) {
      const child = node.cloneNode(node.localName !== 'mx-symbol');
      if (child instanceof HTMLElement) child.style.fontSize = getComputedStyle(node).fontSize;
      copy.append(child);
    }
    copy.querySelectorAll('[id]').forEach(el => el.removeAttribute('id'));
    return copy;
  }

  function morph(entry, opening) {
    const {menu, rect, left, top, width, height, secondary, value, copy, items, start} = entry;
    // Sample the in-flight geometry and material before replacing its timeline.
    const previous = entry.motion?.[0];
    const initial = previous && entry.sample(previous.currentTime || 0);
    // At the dropdown reveal threshold the visible opacity differs from the fade ramp.
    if (value && initial && initial.alpha < 1) initial.alpha = Number(getComputedStyle(menu).opacity);
    const unseen = !opening && (value ? initial.alpha < 1/256 : !previous.currentTime && !initial.size.position);
    const target = opening ? 1 : 0;
    // Let the slower primary spring settle below one pixel per 1000px of travel.
    const settle = secondary ? (opening ? 400 : 220) : (value ? 480 : 560);
    const duration = reduced.matches || unseen ? 0 : settle;
    const [boundsResponse,centerResponse] = value
      ? (opening ? [.35,.22] : [.22,.35])
      : (opening ? [.4,.25] : [.28,.4]);
    const at = (state, response, ms) => {
      if (ms >= duration) return {position:target,velocity:0};
      const edge = {position:0,velocity:0,...state,target,response,damping:secondary ? .95 : .8};
      advanceEdge(edge,ms/1000,.0001);
      return edge;
    };
    entry.sample = ms => {
      const size = at(initial?.size,secondary ? (opening ? .35 : .2) : boundsResponse,ms);
      if (secondary) return {size};
      const center = at(initial?.center,centerResponse,ms);
      const ramp = (from, delay, length) => from + (target-from)*Math.min(1,Math.max(0,(ms-delay)/length));
      const fade = ramp(initial?.fade || 0,opening ? 0 : 50,80);
      const alpha = copy ? ramp(initial?.alpha || 0,opening ? 50 : 0,80) : ramp(initial?.alpha || 0,0,opening ? 50 : 200);
      const sharpness = opening ? 1 : ramp(initial.sharpness,0,200);
      const cover = ramp(initial?.cover ?? 1,opening ? 0 : 180,opening ? 80 : 160);
      return {size,center,fade,alpha,sharpness,cover};
    };
    const panel = [], content = [], icon = [], source = [];
    const fromWidth = value ? width * .69 : Math.max(1,rect.width);
    const fromHeight = value ? fromWidth * .2 : Math.max(1,rect.height);
    const x = value ? (start ? left+fromWidth/2 : left+width-fromWidth/2) : rect.left+rect.width/2;
    let y = rect.top + rect.height/2;
    if (value) {
      const min = top+fromHeight/2, max = Math.max(min,top+height-fromHeight/2);
      y = rect.top > top && rect.bottom < top+height ? Math.max(min,Math.min(max,y)) : entry.down ? min : max;
    }
    const dx = x - left - width/2, dy = y - top - height/2;
    const blur = 50 / devicePixelRatio;
    // Keep the fast reveal and dissolve boundaries exact, then thin out the settling tail.
    let elapsed = duration;
    const step = ms => {
      if (secondary) return 20;
      if ((value && !opening) || ms < 60 || (copy && (ms === 120 || ms === 130))) return 10;
      return ms < 200 ? 20 : 40;
    };
    for (let ms=0; ms<=duration; ms+=step(ms)) {
      const state = entry.sample(ms);
      const size = Math.max(0,state.size.position);
      if (secondary) {
        // Reveal full-size rows from the padded trigger, including when the panel shifts upward.
        const rest = 1 - Math.min(1,size);
        const inset = (width-rect.width)*rest;
        const bottom = (height-rect.height-2*entry.padding)*rest;
        panel.push({
          transform:`translate(${(start ? rect.left-left : rect.right-left-width)*rest}px,${(rect.top-entry.padding-top)*rest}px)`,
          clipPath:`inset(0 ${start ? inset : 0}px ${bottom}px ${start ? 0 : inset}px round 24px)`
        });
        continue;
      }
      const {fade,alpha,sharpness,cover} = state;
      const center = state.center.position;
      const w = fromWidth + (width-fromWidth)*size;
      const h = value ? w*(.2+(height/width-.2)*size) : fromHeight+(height-fromHeight)*size;
      const sx = w/width, sy = h/height;
      const r = entry.radius + (24-entry.radius)*size;
      const frame = {
        transform:`translate(${dx*(1-center)}px,${dy*(1-center)}px) scale(${sx},${sy})`,
        borderRadius:`${r/sx}px / ${r/sy}px`
      };
      if (!value || opening) frame.offset = duration ? ms/duration : 1;
      if (copy) {
        if (entry.floating && ms%40 === 0) {
          frame.backgroundColor = size >= 1 ? 'var(--mx-glass-tint)' : size === 0 ? entry.anchorTint
            : `color-mix(in srgb, var(--mx-glass-tint) ${size*100}%, ${entry.anchorTint})`;
        }
        frame.opacity = cover * (entry.floating ? 1 : fade);
        if (!opening || initial) source.push({offset:frame.offset, opacity:1-cover});
        // The opening glyphs are fully transparent after the initial dissolve.
        if (!opening || ms <= 80) {
          icon.push({offset:opening ? ms/80 : frame.offset, transform:`translate(${-dx*center}px,${-dy*center}px) scale(${w/fromWidth})`,
            opacity:1-fade, filter:`blur(${blur*fade}px)`});
        }
      } else {
        frame.opacity = value && opening && !initial?.alpha && size <= .1 ? 0 : alpha;
        if (value && !opening) frame.filter = `blur(${30*(1-sharpness)}px)`;
      }
      // Counter the panel's vertical stretch so glyphs scale uniformly.
      if (items) {
        const row = {transform:`scaleY(${sx/sy})`};
        if (copy && (ms === 0 || ms === duration || (opening ? ms === 50 || ms === 130 : ms === 80))) {
          row.opacity = alpha;
          row.filter = `blur(${blur*(1-alpha)}px)`;
        }
        if (frame.offset != null) row.offset = frame.offset;
        content.push(row);
      }
      panel.push(frame);
      if (value && !opening && size <= .0001 && ms > 0) {
        elapsed = ms;
        break;
      }
    }
    entry.motion?.forEach(animation => animation.cancel());
    const timing = {duration:elapsed,fill:opening ? 'backwards' : 'both'};
    entry.motion = [menu.animate(panel,timing)];
    if (items) entry.motion.push(items.animate(content,timing));
    if (copy) {
      entry.motion.push(copy.animate(icon,opening ? {...timing,duration:Math.min(80,elapsed)} : timing));
      if (!opening || initial) entry.motion.push(copy.firstElementChild.animate(source,timing));
    }
    return entry.motion[0];
  }
  function releaseMenu(entry) {
    const {menu,layer,home} = entry;
    entry.motion.forEach(animation => animation.cancel());
    layer.remove();
    if (entry.header) {
      entry.header.nextElementSibling.remove();
      entry.header.remove();
    } else {
      entry.items.replaceWith(...entry.items.childNodes);
    }
    home.replaceWith(menu);
  }
  function dismiss(all = false, restoreFocus = true) {
    if (!stack.length) return;
    const closing = stack.splice(all ? 0 : -1);
    const parent = stack.at(-1);
    if (parent) {
      parent.menu.classList.remove('mx-stacked');
      parent.menu.inert = false;
    }
    for (const entry of closing) {
      const {menu, trigger, anchor, layer} = entry;
      trigger.setAttribute('aria-expanded','false');
      trigger.dispatchEvent(new CustomEvent('expandedchange',{bubbles:true,detail:false}));
      entry.header?.setAttribute('aria-expanded','false');
      menu.classList.remove('mx-stacked');
      menu.inert = true;
      layer.style.pointerEvents = 'none';
      const animation = morph(entry,false);
      entry.finish = () => {
        if (closingMenus.get(menu) !== entry || entry.motion[0] !== animation) return;
        closingMenus.delete(menu);
        if (!entry.header) anchor.classList.remove('mx-source');
        menu.inert = false;
        releaseMenu(entry);
        menu.dispatchEvent(new Event('dismissfinished'));
      };
      closingMenus.set(menu,entry);
      animation.finished.then(entry.finish,entry.finish);
    }
    if (restoreFocus) closing[0].trigger.focus({preventScroll:true});
  }
  // Measure static menus and compile their opening animations without changing focus or expanded state.
  const prepared = new WeakMap();
  window.addEventListener('load', () => {
    const queue = document.querySelectorAll('.miuix [data-mx-open]');
    let index = 0;
    function next() {
      if (index >= queue.length || reduced.matches) return;
      if (window.requestIdleCallback) requestIdleCallback(prepare,{timeout:300});
      else setTimeout(prepare,60);
    }
    function prepare(deadline) {
      // Skip non-menu triggers in the same idle slice, but only measure one popup per frame.
      while (index < queue.length) {
        const trigger = queue[index++];
        if (prepareMenu(trigger) || !deadline?.timeRemaining()) break;
      }
      next();
    }
    function prepareMenu(trigger) {
      const menu = document.getElementById(trigger.dataset.mxOpen);
      if (stack.length || !menu?.matches('.mx-menu') || closingMenus.has(menu) || trigger.matches(':active,:disabled,[aria-disabled=true]') ||
          trigger.closest('dialog,.mx-menu,[inert],[hidden]')) return;
      const rect = trigger.getBoundingClientRect();
      if (!rect.width || !rect.height || ((rect.top >= innerHeight || rect.bottom <= 0 || rect.left >= innerWidth || rect.right <= 0) &&
          !trigger.closest('[data-mx-preload]'))) return;
      const entry = buildMenu(trigger,menu);
      if (entry.copy) entry.content = trigger.innerHTML;
      morph(entry,true);
      releaseMenu(entry);
      prepared.set(trigger,entry);
      return true;
    }
    next();
  },{once:true});

  function openMenu(trigger, menu, bounds) {
    const parent = stack.at(-1);
    const secondary = !!parent?.menu.contains(trigger);
    if (!secondary) dismiss(true,false);
    showMenu(buildMenu(trigger,menu,bounds,secondary && parent));
  }
  function buildMenu(trigger,menu,bounds,parent) {
    const secondary = !!parent;
    const closing = closingMenus.get(menu);
    const value = !bounds && !secondary && !trigger.matches('.mx-btn') && trigger.querySelector('.mx-value');
    const anchor = value || trigger;
    const copyAnchor = !secondary && !value && !bounds;
    const align = secondary ? 'start' : value ? null : trigger.dataset.mxAlign;
    const anchorStyle = getComputedStyle(anchor);
    let press = 1;
    let rect = secondary
      ? new DOMRect(parent.left + trigger.offsetLeft,
          parent.top + trigger.offsetTop - (parent.items || parent.menu).scrollTop,
          trigger.offsetWidth, trigger.offsetHeight)
      : bounds || anchor.getBoundingClientRect();
    // Press feedback affects the first frame, not the resting bounds we collapse back to.
    if (copyAnchor && anchorStyle.transform !== 'none') {
      const matrix = new DOMMatrixReadOnly(anchorStyle.transform);
      if (matrix.a === matrix.d && matrix.a > 0 && matrix.a < 1 && !matrix.b && !matrix.c) {
        press = matrix.a;
        const width = rect.width/press, height = rect.height/press;
        rect = new DOMRect(rect.left+(rect.width-width)/2,rect.top+(rect.height-height)/2,width,height);
      }
    }
    // Only reverse a closing animation if its anchor and placement are still current.
    if (closing?.trigger === trigger && closing.anchor === anchor && closing.secondary === secondary && !!closing.copy === copyAnchor &&
        closing.align === align && closing.viewportWidth === innerWidth && closing.viewportHeight === innerHeight &&
        ['x','y','width','height'].every(key => Math.abs(closing.rect[key]-rect[key]) < 1)) {
      closingMenus.delete(menu);
      menu.inert = false;
      closing.layer.style.pointerEvents = '';
      return closing;
    }
    closing?.finish();
    const anchorTint = anchorStyle.backgroundColor;
    const root = trigger.closest('.miuix');
    const cached = prepared.get(trigger);
    prepared.delete(trigger);
    const ready = cached?.menu === menu && cached.anchor === anchor && cached.theme === root.dataset.theme &&
      !secondary && !bounds && !reduced.matches && (!cached.copy || cached.content === trigger.innerHTML) ? cached : null;
    const home = document.createComment('mx-menu');
    const layer = document.createElement('div');
    layer.className = 'mx-popup-layer';
    let copy, items, header;
    if (copyAnchor) {
      copy = ready?.copy || copyContent(anchor,anchorStyle);
      Object.assign(copy.style,{left:rect.left+'px',top:rect.top+'px',width:rect.width+'px',height:rect.height+'px'});
      layer.append(copy);
    }
    const radius = value ? 4 : Math.min(rect.height/2,parseFloat(anchorStyle.borderRadius) || 4);
    menu.before(home);
    layer.append(menu);
    if (secondary) {
      header = trigger.cloneNode(true);
      header.removeAttribute('id');
      header.removeAttribute('data-mx-open');
      header.removeAttribute('aria-haspopup');
      header.querySelectorAll('[id]').forEach(el => el.removeAttribute('id'));
      header.classList.add('mx-submenu-back');
      header.type = 'button';
      const divider = document.createElement('hr');
      divider.className = 'mx-divider';
      menu.prepend(header,divider);
    } else {
      items = ready?.items || document.createElement('div');
      items.className = 'mx-popup-column';
      items.append(...menu.childNodes);
      menu.append(items);
    }
    menu.style.minWidth = secondary ? parent.width+'px' : '';
    const modal = trigger.closest('dialog[open]');
    if (modal && layer.showPopover) {
      layer.popover = 'manual';
      modal.append(layer);
      layer.showPopover();
    } else (modal || root).append(layer);
    const width = menu.offsetWidth, height = menu.offsetHeight;
    const padding = secondary ? parseFloat(getComputedStyle(menu).paddingTop) : 0;
    const rtl = getComputedStyle(trigger).direction === 'rtl';
    const start = value ? rect.left+rect.width/2 <= innerWidth/2 : align === 'start' ? !rtl : rtl;
    const alignedLeft = align === 'center' ? rect.left+(rect.width-width)/2 : start ? rect.left : rect.right-width;
    const margin = Number(menu.dataset.mxSafeMargin ?? 12);
    const minTop = Math.max(0,Math.min(margin,rect.top));
    const below = innerHeight-margin-rect.top;
    const down = secondary || height <= below || below >= rect.bottom-minTop;
    const left = Math.max(margin,Math.min(innerWidth-width-margin,alignedLeft));
    const top = Math.max(minTop,Math.min(innerHeight-height-margin,down ? rect.top : rect.bottom-height));
    const entry = {menu,trigger,anchor,layer,rect,left,top,width,height,secondary,home,copy,items,header,
      padding,radius,start,down,value,anchorTint,align,rtl,press,theme:root.dataset.theme,viewportWidth:innerWidth,viewportHeight:innerHeight};
    // Scrolling both the panel and its anchor equally leaves all animation offsets intact.
    if (ready && ready.width === width && ready.height === height && ready.start === start && ready.down === down &&
        Math.abs(ready.rect.width-rect.width) < 1 && Math.abs(ready.rect.height-rect.height) < 1 &&
        Math.abs(ready.rect.left-ready.left-(rect.left-left)) < 1 && Math.abs(ready.rect.top-ready.top-(rect.top-top)) < 1) {
      entry.motion = ready.motion;
      entry.sample = ready.sample;
    }
    entry.floating = anchor.matches('.mx-glass,[data-glass],.mx-fab,.mx-top-bar.mx-compact .mx-icon-btn');
    layer.onclick = e => { if (e.target === layer) dismiss(); };
    layer.addEventListener('touchmove', e => {
      if (e.target === layer && e.cancelable) e.preventDefault();
    }, {passive:false});
    return entry;
  }
  function showMenu(entry) {
    const {menu,trigger,anchor,secondary,height} = entry;
    // Read scroll geometry with the panel measurement, before position and state writes.
    const current = entry.header || menu.querySelector('button:enabled[aria-checked=true]') || menu.querySelector('button:enabled');
    const viewport = entry.items || menu;
    if (current && !entry.finish && viewport.scrollHeight > height) {
      const top = current.offsetTop;
      viewport.scrollTop = top+current.offsetHeight > height ? top-height/2 : 0;
    }
    if (secondary) {
      const parent = stack.at(-1).menu;
      parent.classList.add('mx-stacked');
      parent.inert = true;
      entry.header.setAttribute('aria-expanded','true');
    }
    stack.push(entry);
    trigger.setAttribute('aria-expanded','true');
    trigger.dispatchEvent(new CustomEvent('expandedchange',{bubbles:true,detail:true}));
    menu.style.left = entry.left+'px';
    menu.style.top = entry.top+'px';
    if (!secondary && (entry.copy || entry.value)) anchor.classList.add('mx-source');
    current?.focus({preventScroll:true});
    if (entry.motion?.[0].playState === 'idle') entry.motion.forEach(animation => animation.play());
    else morph(entry,true);
    if (entry.press !== 1) {
      for (const el of [menu,entry.copy]) {
        entry.motion.push(el.animate({transform:[`scale(${entry.press})`,'scale(1)']},{duration:80,composite:'add'}));
      }
      entry.press = 1;
    }
  }
  document.addEventListener('close', e => {
    if (stack.length && e.target.contains(stack[0].trigger)) dismiss(true,false);
  },true);
  window.addEventListener('resize', () => dismiss(true));
  document.addEventListener('navigate', ({target}) => {
    if (stack.length && target.contains(stack[0].trigger)) dismiss(true,false);
  });
  document.addEventListener('scroll', e => {
    // A wheel or another independent scroller does not move the popup anchor.
    if (stack.length && e.target.contains(stack[0].trigger)) dismiss(true,false);
  }, true);
  document.addEventListener('keydown', e => {
    const entry = stack.at(-1);
    if (!entry) return;
    if (e.key === 'Escape' || e.key === (entry.rtl ? 'ArrowRight' : 'ArrowLeft')) {
      dismiss();
    } else if (e.key === (entry.rtl ? 'ArrowLeft' : 'ArrowRight')) {
      const current = document.activeElement;
      if (entry.menu.contains(current) && current.dataset.mxOpen) current.click();
    } else if (['Tab','ArrowDown','ArrowUp','Home','End'].includes(e.key)) {
      const buttons = [...entry.menu.querySelectorAll('button:enabled')].filter(b => b.offsetHeight);
      const index = buttons.indexOf(document.activeElement);
      const step = e.key === 'ArrowUp' || e.shiftKey ? -1 : 1;
      const next = e.key === 'Home' ? 0 : e.key === 'End' ? buttons.length-1 : (index+step+buttons.length)%buttons.length;
      buttons[next]?.focus();
    } else return;
    e.preventDefault();
  });

  const choiceTitle = item => item.querySelector('.mx-label')?.textContent.trim() || item.textContent.trim();

  document.addEventListener('submit', event => {
    const item = event.submitter;
    const choices = item?.closest('.mx-choices');
    const opener = choices?.closest('dialog')?.mxOpener;
    if (!opener || event.defaultPrevented || item.matches('[aria-pressed=true]')) return;
    choices.querySelector('[aria-pressed=true]')?.setAttribute('aria-pressed','false');
    item.setAttribute('aria-pressed','true');
    const value = opener.querySelector('.mx-value');
    if (value) value.textContent = choiceTitle(item);
    opener.value = item.value;
    opener.dispatchEvent(new Event('change',{bubbles:true}));
  });

  document.addEventListener('click', event => {
    const target = event.target;
    const opener = target.closest('[data-mx-open], .mx-dropdown > summary');
    if (opener) {
      if (opener.matches(':disabled,[aria-disabled=true]')) return;
      const dialog = opener.mxPopup || (opener.dataset.mxOpen ? document.getElementById(opener.dataset.mxOpen) : opener.nextElementSibling);
      if (dialog?.matches('.mx-menu')) {
        event.preventDefault();
        openMenu(opener,dialog,opener.mxBounds?.());
        return;
      }
      if (!dialog) return;
      // Let showModal remember the menu's visible trigger, not the closing menu item.
      dismiss(true);
      if (dialog.matches('.mx-window')) {
        dialog.classList.remove('mx-minimized');
        dialog.show();
      } else {
        if (dialog.matches('.mx-sheet') && !dialog.querySelector('.mx-handle')) {
          const handle = document.createElement('div');
          handle.className = 'mx-handle';
          (dialog.querySelector(':scope > .mx-sheet-header') || dialog).prepend(handle);
        }
        dialog.returnValue = '';
        dialog.showModal();
        opener.setAttribute('aria-expanded','true');
        opener.dispatchEvent(new CustomEvent('expandedchange',{bubbles:true,detail:true}));
        dialog.addEventListener('close', () => {
          opener.setAttribute('aria-expanded','false');
          opener.dispatchEvent(new CustomEvent('expandedchange',{bubbles:true,detail:false}));
        },{once:true});
        if (dialog.querySelector('.mx-choices')) {
          dialog.mxOpener = opener;
          dialog.querySelector('.mx-choices button[aria-pressed=true]:enabled')?.focus();
        }
        for (const wheel of dialog.querySelectorAll('mx-wheel')) wheel.align?.();
      }
    }
    const item = target.closest('.mx-menu button');
    const entry = stack.at(-1);
    if (item && entry?.menu.contains(item)) {
      const {menu,trigger} = entry;
      if (item === entry.header) return dismiss();
      const radio = item.matches('[role=menuitemradio]');
      let dismissMode = radio ? 'level' : 'all';
      if (item.matches('[role=menuitemcheckbox]')) {
        item.setAttribute('aria-checked',item.getAttribute('aria-checked') !== 'true');
        item.dispatchEvent(new Event('change',{bubbles:true}));
        dismissMode = 'none';
      } else if (radio && item.getAttribute('aria-checked') !== 'true') {
        const group = item.closest('[role=group]') || menu;
        for (const button of group.querySelectorAll('[role=menuitemradio][aria-checked=true]')) {
          if ((button.closest('[role=group]') || menu) === group) button.setAttribute('aria-checked','false');
        }
        item.setAttribute('aria-checked','true');
        const choice = trigger.closest('[data-choice]') || trigger;
        const selected = [...menu.querySelectorAll('[role=menuitemradio][aria-checked=true]')];
        const text = selected.map(choiceTitle).filter(Boolean).join(menu.dataset.mxSeparator ?? ' · ');
        for (const owner of [trigger,entry.header || entry.copy]) {
          const label = owner?.querySelector('.mx-value') || (!owner?.hasAttribute('data-mx-hide-value') && owner?.querySelector('.mx-summary'));
          if (label) label.textContent = text;
        }
        choice.value = item.value || choiceTitle(item);
        choice.dispatchEvent(new Event('change',{bubbles:true}));
      }
      const mode = item.dataset.mxDismiss || menu.dataset.mxDismiss || dismissMode;
      if (mode !== 'none') dismiss(mode === 'all');
    }
    const close = target.closest('[data-mx-close]');
    if (close) {
      event.preventDefault();
      close.closest('dialog')?.close(close.value);
    }
    const clear = target.closest('.mx-clear');
    if (clear) {
      event.preventDefault();
      const input = clear.closest('.mx-search,.mx-field')?.querySelector('input,textarea');
      if (!input || input.disabled || input.readOnly) return;
      input.value = '';
      input.dispatchEvent(new Event('input', {bubbles: true}));
      input.focus();
    }
    if (target.matches('.mx-dialog, .mx-sheet, .mx-search-overlay')) {
      const rect = target.getBoundingClientRect();
      if (target.getAttribute('closedby') && target.getAttribute('closedby') !== 'any') return;
      if (event.clientX < rect.left || event.clientX > rect.right ||
          event.clientY < rect.top || event.clientY > rect.bottom) target.close();
    }
    const step = target.closest('.mx-number [data-step]');
    if (step) {
      const input = step.closest('.mx-number').querySelector('input');
      if (input.disabled || input.readOnly) return;
      const old = input.value;
      input.stepUp(Number(step.dataset.step));
      if (old !== input.value) {
        input.dispatchEvent(new Event('input', { bubbles: true }));
        input.dispatchEvent(new Event('change', { bubbles: true }));
      }
    }
  });

  window.Miuix = { version: '1.0.0rc7', init, setTheme, snackbar, updateSlider, openMenu };
  // Deferred scripts run while interactive. Let glass and controls attach before measuring layout.
  if (document.readyState === 'loading' || (document.readyState === 'interactive' && document.currentScript?.defer && !document.currentScript.async)) {
    // Resolve the theme before deferred glass scripts build their materials.
    if (document.body?.matches('.miuix[data-mode]')) setTheme(document.body.dataset.mode,document.body);
    document.addEventListener('DOMContentLoaded', () => init(), {once:true});
  } else init();
})();
