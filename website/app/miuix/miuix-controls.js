// Miuix WebUI · Apache-2.0
(() => {
  const emit = (el, type, detail) => el.dispatchEvent(new CustomEvent(type, {bubbles: true, detail}));
  const clamp = (n, max) => Math.max(0, Math.min(n, max));

  // Keep native click, label and keyboard activation; only take over horizontal drags.
  document.addEventListener('pointerdown', e => {
    const input = e.target.closest('.mx-switch:enabled');
    if (!input || !e.isPrimary || e.button !== 0) return;
    const sign = getComputedStyle(input).direction === 'rtl' ? -1 : 1;
    let initial, offset, dragging = false;
    input.setPointerCapture(e.pointerId);
    input.onpointermove = move => {
      const dx = (move.clientX - e.clientX) * sign;
      if (!dragging) {
        if (Math.abs(dx) < 4) return;
        // A new drag can catch the thumb before the previous spring settles.
        const transform = getComputedStyle(input,'::before').transform;
        initial = transform === 'none' ? (input.checked ? 21 : 0) : clamp(new DOMMatrixReadOnly(transform).m41 * sign,21);
        dragging = true;
        input.classList.add('mx-dragging');
      }
      offset = clamp(initial + dx,21);
      input.style.setProperty('--mx-drag',offset * sign + 'px');
    };
    input.onpointerup = input.onlostpointercapture = end => {
      input.onpointermove = input.onpointerup = input.onlostpointercapture = null;
      if (!dragging) return;
      input.classList.remove('mx-dragging');
      input.style.removeProperty('--mx-drag');
      if (end.type !== 'pointerup') return;
      // The following native click should toggle only if the thumb crossed halfway.
      if ((offset >= 10.5) === input.checked) {
        const suppress = event => event.preventDefault();
        input.addEventListener('click',suppress,{once:true});
        setTimeout(() => input.removeEventListener('click',suppress),0);
      }
    };
  });

  // The two native inputs retain their keyboard controls and form names.
  document.addEventListener('pointerdown', event => {
    const group = event.target.closest('.mx-dual');
    if (!group || event.button !== 0 || !event.isPrimary) return;
    const [low, high] = group.querySelectorAll('input');
    const rect = group.getBoundingClientRect();
    const min = Number(low.min || 0), max = Number(low.max || 100);
    const rtl = getComputedStyle(group).direction === 'rtl';
    const size = Number(group.dataset.mxThumbSize || 28);
    const valueAt = e => {
      const distance = rtl ? rect.right - e.clientX : e.clientX - rect.left;
      return min + clamp((distance - size/2) / (rect.width - size), 1) * (max - min);
    };
    const mid = (low.valueAsNumber + high.valueAsNumber) / 2;
    const input = valueAt(event) < mid ? low : high;
    if (input.matches(':disabled')) return;
    event.preventDefault();
    group.setPointerCapture(event.pointerId);
    input.classList.add('mx-dragging');
    input.focus({preventScroll:true});
    const initial = input.value;
    group.onpointermove = e => {
      const before = input.value;
      input.value = input === low ? Math.min(high.valueAsNumber,valueAt(e)) : Math.max(low.valueAsNumber,valueAt(e));
      if (input.value !== before) emit(input, 'input');
    };
    group.onpointermove(event);
    group.onlostpointercapture = () => {
      input.classList.remove('mx-dragging');
      group.onpointermove = null;
      if (input.value !== initial) emit(input, 'change');
    };
  });

  customElements.define('mx-wheel', class extends HTMLElement {
    static observedAttributes = ['disabled'];
    attributeChangedCallback() { this.inert = this.hasAttribute('disabled'); }
    connectedCallback() {
      if (this.list) return this.resize.observe(this.list);
      this.list = document.createElement('div');
      this.list.tabIndex = 0;
      this.list.setAttribute('role','listbox');
      this.list.setAttribute('aria-label',this.getAttribute('aria-label') || '选择数值');
      this.min = Number(this.getAttribute('min') || 0);
      this.count = Number(this.getAttribute('max') || 59) - this.min + 1;
      const rows = Number(this.getAttribute('rows') || 5);
      if (!Number.isInteger(this.count) || this.count < 1 || !Number.isInteger(rows) || rows < 3 || rows % 2 !== 1) {
        throw RangeError('Expected a non-empty integer range and an odd row count of at least 3');
      }
      this.itemHeight = Number(this.getAttribute('item-height') ?? 42);
      if (!(this.itemHeight > 0 && Number.isFinite(this.itemHeight))) throw RangeError('Expected positive item-height');
      this.halfSpan = rows/2;
      this.style.setProperty('--wheel-item',this.itemHeight+'px');
      this.style.setProperty('--wheel-pad', (rows-1)*this.itemHeight/2+'px');
      // Only the centre cycle is exposed to assistive technologies.
      const wrap = this.hasAttribute('wrap') && this.count > 1;
      this.base = wrap ? Math.ceil(rows / this.count) * this.count : 0;
      const digits = Number(this.getAttribute('digits'));
      const labels = this.getAttribute('labels')?.split('|');
      for (let i=0; i<this.count+2*this.base; i++) {
        const option = document.createElement('button');
        const index = i % this.count;
        option.type = 'button';
        option.tabIndex = -1;
        option.setAttribute('role','option');
        if (i < this.base || i >= this.base+this.count) option.setAttribute('aria-hidden','true');
        option.textContent = this.label?.(index+this.min) ?? labels?.[index] ?? String(index+this.min).padStart(digits,'0');
        option.onclick = () => this.select(index);
        this.list.append(option);
      }
      this.append(this.list);
      this.list.onkeydown = e => {
        const steps = {ArrowDown:1, ArrowUp:-1, PageDown:rows-1, PageUp:1-rows};
        let index = this.index + steps[e.key];
        if (e.key === 'Home') index = 0;
        else if (e.key === 'End') index = this.count-1;
        else if (!Number.isFinite(index)) return;
        else if (wrap) index = ((index % this.count)+this.count) % this.count;
        e.preventDefault();
        this.select(index);
      };
      this.list.onscroll = () => {
        if (!this.list.clientHeight) return;
        const position = this.list.scrollTop / this.itemHeight;
        const row = clamp(Math.round(position),this.list.childElementCount-1);
        this.paint(position);
        this.select(row % this.count,false,true,row);
        if (wrap) {
          clearTimeout(this.settle);
          if (row < this.base || row >= this.base+this.count) this.settle = setTimeout(() => this.align(),150);
        }
      };
      this.select(Number(this.getAttribute('value') ?? this.min)-this.min,false,false);
      this.resize = new ResizeObserver(() => this.align());
      this.resize.observe(this.list);
    }
    disconnectedCallback() {
      this.resize?.disconnect();
      clearTimeout(this.settle);
    }
    // NumberPicker.kt: update only the visible rows, including partially clipped ones.
    paint(position) {
      const items = this.list.children;
      const end = Math.min(items.length,Math.ceil(position+this.halfSpan));
      for (let i=Math.max(0,Math.floor(position-this.halfSpan)); i<end; i++) {
        const d = Math.min(1,Math.abs(i-position)/this.halfSpan);
        items[i].style.opacity = (1-d)*(1-d*.5);
        items[i].style.scale = 1-.2*d;
      }
    }
    align() { this.select(this.index,true,false); }
    get value() { return this.index + this.min; }
    set value(v) { this.select(Number(v)-this.min,true,false); }
    select(index, scroll = true, notify = true, row) {
      index = clamp(Math.round(index),this.count-1);
      const centre = this.base+index;
      if (scroll) {
        this.list.scrollTop = centre*this.itemHeight;
        this.paint(centre);
      }
      if (this.selected === this.list.children[row ?? centre]) return;
      this.selected?.classList.remove('mx-centre');
      this.selected = this.list.children[row ?? centre];
      this.selected.classList.add('mx-centre');
      if (index === this.index) return;
      if (this.index != null) this.list.children[this.base+this.index].setAttribute('aria-selected','false');
      this.index = index;
      this.list.children[centre].setAttribute('aria-selected','true');
      if (notify) emit(this,'change',this.value);
    }
  });

  customElements.define('mx-scrollbar', class extends HTMLElement {
    connectedCallback() {
      const view = this.firstElementChild;
      const horizontal = this.hasAttribute('horizontal');
      const thumb = this.thumb ||= document.createElement('div');
      thumb.className = 'mx-thumb';
      thumb.setAttribute('aria-hidden','true');
      this.append(thumb);
      const offset = horizontal ? 'scrollLeft' : 'scrollTop';
      const axis = horizontal ? 'clientX' : 'clientY';
      let ratio;
      const sync = () => {
        const size = horizontal ? view.clientWidth : view.clientHeight;
        const total = horizontal ? view.scrollWidth : view.scrollHeight;
        const pad = this.trackPadding ?? 4;
        const track = size-2*pad;
        thumb.hidden = total <= size || track <= 0;
        if (thumb.hidden) return;
        const len = Math.min(track,Math.max(this.thumbMinLength ?? 36,track*size/total));
        const reverse = this.hasAttribute('reverse');
        ratio = (track-len)/(total-size)*(reverse ? -1 : 1);
        const sign = horizontal && view.matches(':dir(rtl)') ? -1 : 1;
        const pos = view[offset]*ratio + (reverse ? sign*(track-len) : 0);
        thumb.style[horizontal ? 'insetInlineStart' : 'insetBlockStart'] = pad+'px';
        thumb.style[horizontal ? 'width' : 'height'] = len+'px';
        thumb.style.transform = `translate${horizontal ? 'X' : 'Y'}(${pos}px)`;
        thumb.classList.add('mx-visible');
        clearTimeout(this.fade);
        if (!this.hasAttribute('persistent')) this.fade = setTimeout(() => thumb.classList.remove('mx-visible'),1000);
      };
      thumb.onpointerdown = e => {
        if (!e.isPrimary || e.button || !ratio || this.hasAttribute('passive')) return;
        thumb.setPointerCapture(e.pointerId);
        const start = view[offset];
        thumb.onpointermove = move => {
          if (move.pointerId === e.pointerId) view[offset] = start+(move[axis]-e[axis])/ratio;
        };
        thumb.onlostpointercapture = () => { thumb.onpointermove = null; };
      };
      this.resize = new ResizeObserver(sync);
      this.resize.observe(view);
      this.content = new MutationObserver(sync);
      this.content.observe(view,{subtree:true,childList:true,characterData:true});
      this.events = new AbortController();
      view.addEventListener('scroll',sync,{signal:this.events.signal});
      view.addEventListener('load',sync,{capture:true,signal:this.events.signal});
    }
    disconnectedCallback() {
      this.events.abort();
      this.resize.disconnect();
      this.content.disconnect();
      clearTimeout(this.fade);
    }
  });

  customElements.define('mx-refresh', class extends HTMLElement {
    connectedCallback() {
      let threshold = Number(this.getAttribute('threshold') ?? 112);
      if (!(threshold > 0 && Number.isFinite(threshold))) throw RangeError('Expected positive threshold');
      let start;
      this.ontouchstart = e => {
        if (e.touches.length !== 1 || this.hasAttribute('disabled')) return this.ontouchcancel();
        if (this.refreshFraction && !this.hasAttribute('threshold')) threshold = this.clientHeight*this.refreshFraction || 112;
        if (this.scrollTop <= 0 && this.getAttribute('aria-busy') !== 'true') start = e.touches[0].clientY;
      };
      this.ontouchmove = e => {
        if (start == null) return;
        const delta = e.touches[0].clientY - start;
        if (delta <= 0 || this.scrollTop > 0) return this.ontouchcancel();
        if (e.cancelable) e.preventDefault();
        this.setAttribute('data-pulling','');
        this.style.setProperty('--pull', Math.min(90, delta / 2) + 'px');
        this.toggleAttribute('data-ready', delta >= threshold);
        emit(this,'pullprogress',clamp(delta / threshold,1));
      };
      this.ontouchcancel = () => {
        start = undefined;
        if (this.hasAttribute('data-pulling')) emit(this,'pullprogress',0);
        this.removeAttribute('data-pulling');
        this.removeAttribute('data-ready');
        this.style.removeProperty('--pull');
      };
      this.ontouchend = () => {
        if (this.hasAttribute('data-ready')) this.refresh();
        this.ontouchcancel();
      };
    }
    refresh() {
      if (this.hasAttribute('disabled') || this.getAttribute('aria-busy') === 'true') return;
      clearTimeout(this.complete);
      this.removeAttribute('data-complete');
      this.setAttribute('aria-busy','true');
      const done = () => {
        if (this.done !== done) return;
        this.done = null;
        this.removeAttribute('aria-busy');
        this.setAttribute('data-complete','');
        this.complete = setTimeout(() => this.removeAttribute('data-complete'),500);
      };
      this.done = done;
      emit(this,'refresh',{done});
    }
  });

  // NavSettleEasing(response=.8, damping=.95), sampled at 5% intervals.
  const navCurve = 'linear(0,.0603,.1897,.338,.4794,.6023,.7032,.7829,.844,.8897,.9232,.9474,.9645,.9764,.9846,.9901,.9938,.9962,.9978,.9987,1)';
  // PagerNavigationSpringSpec: stiffness 322.2, damping 32.31 / (2 * sqrt(322.2)).
  const pagerCurve = 'linear(0,.0388,.1295,.2438,.3635,.4779,.5811,.6704,.7454,.8069,.856,.8947,.9245,.947,.9638,.9761,.9849,.991,.9952,.998,1)';
  const easing = 'cubic-bezier(.2,.8,.2,1)';
  // NavDriver's critically damped release, with velocity limited to avoid overshoot.
  function settleCurve(velocity) {
    if (!CSS.supports('animation-timing-function',navCurve)) return easing;
    const omega = Math.sqrt(300);
    const slope = omega - Math.min(omega,Math.max(0,velocity));
    const samples = [0];
    for (let i=1; i<20; i++) {
      const t = i/40;
      samples.push(1-(1+slope*t)*Math.exp(-omega*t));
    }
    return `linear(${samples.join(',')},1)`;
  }
  const pageKey = page => page.navKey ?? page.dataset.page;
  customElements.define('mx-stack', class extends HTMLElement {
    connectedCallback() {
      if (this.history) return;
      this.fullscreen = this.hasAttribute('fullscreen');
      this.coverBlur = this.querySelector(':scope > .mx-progressive-blur');
      this.browserHistory = this.hasAttribute('browser-history');
      this.history = [];
      this.restore((this.browserHistory && history.state?.mxPages) ? history.state : {mxPages:this.initialPages});
      this.onclick = e => {
        const link = e.target.closest('[data-go],[data-replace],[data-back]');
        if (!link || link.closest('mx-stack') !== this) return;
        if (link.dataset.back) this.popUntil(link.dataset.back);
        else if (link.hasAttribute('data-back')) this.requestBack();
        else if (link.dataset.replace) this.replace(link.dataset.replace);
        else this.push(link.dataset.go,link);
      };
      this.onpointerdown = e => {
        if (this.history.length < 2 || this.pendingBack != null || !e.isPrimary || e.button) return;
        if (this.finishMotion && this.hasAttribute('data-block-input')) return;
        if (e.target.closest('input,button,textarea,select,mx-stack,mx-pager,.mx-tabs,.mx-rail,.mx-nav,.mx-navigation,.mx-dual') !== this) return;
        const page = this.history.at(-1), previous = this.history.at(-2);
        const motion = this.motion(page,true);
        const swipe = page.dataset.swipe ?? this.dataset.swipe;
        if (motion === 'none' || swipe === 'none' || (!swipe && motion === 'modal')) return;
        const {vertical,sign,slide} = this.direction(motion,swipe);
        const rect = this.getBoundingClientRect();
        const size = vertical ? rect.height : rect.width;
        const axis = vertical ? 'clientY' : 'clientX';
        // Vertical dismiss owns only its handle; page scrolling must remain native.
        const edgeDistance = sign > 0 ? e.clientX-rect.left : rect.right-e.clientX;
        if (vertical ? !e.target.closest('.mx-swipe-handle') : edgeDistance > 26) return;
        this.finishMotion?.();
        this.setPointerCapture(e.pointerId);
        previous.hidden = false;
        previous.inert = true;
        page.style.zIndex = 1;
        page.classList.add('mx-moving');
        let progress = 0, velocity = 0, last = e.timeStamp;
        this.finishMotion = () => {
          this.onpointermove = this.onpointerup = this.onlostpointercapture = null;
          page.style.transform = page.style.zIndex = previous.style.transform = previous.style.opacity = '';
          if (this.coverBlur) this.coverBlur.style.opacity = '';
          page.classList.remove('mx-moving');
          previous.hidden = true;
          previous.inert = false;
          this.finishMotion = null;
        };
        this.onpointermove = move => {
          if (move.pointerId !== e.pointerId) return;
          const next = clamp((move[axis]-e[axis])*sign/size,1);
          if (move.timeStamp > last) velocity = (next-progress)*1000/(move.timeStamp-last);
          progress = next;
          last = move.timeStamp;
          page.style.transform = slide(progress);
          if (motion !== 'modal') {
            previous.style.transform = slide((progress-1)/4);
            previous.style.opacity = this.coverOpacity(1-progress);
            if (this.coverBlur) this.coverBlur.style.opacity = Math.min(1,5*(1-progress));
          }
        };
        this.onpointermove(e);
        this.onpointerup = this.onlostpointercapture = end => {
          if (end.pointerId !== e.pointerId) return;
          this.onpointermove = this.onpointerup = this.onlostpointercapture = null;
          if (end.timeStamp-last > 100) velocity = 0;
          const commit = Math.abs(velocity) >= 1 ? velocity > 0 : progress >= .5;
          if (end.type === 'pointerup' && commit) {
            this.releaseVelocity = velocity;
            if (this.requestBack(progress)) return;
          }
          if (!progress || matchMedia('(prefers-reduced-motion: reduce)').matches) return this.finishMotion();
          const timing = {duration:220,easing:settleCurve(-velocity/progress),fill:'both'};
          const animations = [page.animate({transform:'none'},timing)];
          if (motion !== 'modal') animations.push(previous.animate({transform:slide(-.25),opacity:this.coverOpacity(1)},timing));
          if (this.coverBlur && motion !== 'modal') animations.push(this.coverBlur.animate({opacity:1},timing));
          this.settle(animations,this.finishMotion);
        };
      };
    }
    motion(page,back) {
      return (back && (page.dataset.popTransition || this.dataset.popTransition)) || page.dataset.transition || this.dataset.transition;
    }
    direction(motion,swipe) {
      const vertical = swipe === 'up' || swipe === 'down' || (motion === 'modal' && swipe !== 'left' && swipe !== 'right');
      const reverse = vertical ? swipe === 'up' : swipe === 'left' || (swipe !== 'right' && this.matches(':dir(rtl)'));
      const sign = reverse ? -1 : 1;
      const slide = progress => `translate${vertical ? 'Y' : 'X'}(${sign*100*progress}%)`;
      return {vertical,sign,slide};
    }
    settle(animations, finish) {
      const slide = animations.at(-1);
      this.finishMotion = slide.onfinish = () => {
        slide.onfinish = null;
        for (const animation of animations) animation.cancel();
        finish();
        this.finishMotion = null;
      };
    }
    coverOpacity(depth) {
      // Fold NavDisplay's dim scrim into the covered page over the black backdrop.
      const dim = Number(this.dataset.dim ?? (this.fullscreen ? .5 : 0));
      return (1-.1*depth) * (1-clamp(dim,1)*depth);
    }
    restore(state) {
      const pages = [...this.children].filter(p => p.hasAttribute('data-page'));
      const path = this.restorePages ? this.restorePages(state?.mxPages) :
        state?.mxPages?.map(name => pages.find(p => p.dataset.page === name));
      const from = this.history.at(-1);
      this.history = path?.length && path.every(Boolean) ? path : [pages[0]];
      const progress = this.pendingBack || 0;
      this.pendingBack = null;
      if (from !== this.history.at(-1)) this.show(from,!!from && !this.history.includes(from),progress);
    }
    push(name, source) {
      if (this.pendingBack != null) return false;
      const page = this.createPage ? this.createPage(name,this.history) : [...this.children].find(p => p.dataset.page === name);
      const from = this.history.at(-1);
      if (!page || page === from) return false;
      const index = this.history.indexOf(page);
      if (this.browserHistory) {
        if (index >= 0) return this.goBack(this.history.length-1-index,0);
        history.pushState({...history.state,mxPages:[...this.history.map(pageKey),name]},'');
      }
      if (index < 0) page.mxSource = source;
      else this.history.length = index;
      this.history.push(page);
      this.show(from,index >= 0);
      return true;
    }
    replace(name) {
      if (this.pendingBack != null) return false;
      const page = this.createPage ? this.createPage(name,this.history.slice(0,-1)) : [...this.children].find(p => p.dataset.page === name);
      if (!page || this.history.includes(page)) return false;
      const from = this.history.at(-1);
      const next = [...this.history.slice(0,-1),page];
      if (this.browserHistory) history.replaceState({...history.state,mxPages:next.map(pageKey)},'');
      page.mxSource = from.mxSource;
      this.history = next;
      this.show(from,false);
      return true;
    }
    popUntil(name) {
      if (this.history.length < 2 || this.pendingBack != null) return false;
      const match = typeof name === 'function' ? name : key => key === name;
      let index = this.history.length-1;
      while (index && !match(pageKey(this.history[index]))) index--;
      if (index === this.history.length-1) return false;
      if (this.browserHistory) return this.goBack(this.history.length-1-index,0);
      const from = this.history.at(-1);
      this.history.length = index+1;
      this.show(from,true);
      return true;
    }
    goBack(levels, progress) {
      this.pendingBack = progress;
      history.go(-levels);
      return true;
    }
    requestBack(progress = 0) {
      if (!this.onBackRequest) return this.back(progress);
      if (this.history.length < 2) return false;
      const current = this.history.at(-1);
      this.onBackRequest(progress);
      return this.pendingBack != null || this.history.at(-1) !== current;
    }
    back(progress = 0) {
      if (this.history.length < 2 || this.pendingBack != null) return false;
      if (this.browserHistory) return this.goBack(1,progress);
      this.show(this.history.pop(),true,progress);
      return true;
    }
    show(from, back, progress = 0) {
      // A quick back tap can reverse the entry before it has reached the edge.
      if (back && this.entering?.effect.target === from) progress = 1-this.entering.effect.getComputedTiming().progress;
      this.finishMotion?.();
      const velocity = this.releaseVelocity || 0;
      this.releaseVelocity = 0;
      const current = this.history.at(-1);
      const top = back ? from : current, under = back ? current : from;
      const motion = this.motion(top,back);
      for (const page of [...this.children]) {
        if (!page.hasAttribute('data-page')) continue;
        page.hidden = page !== current;
        if (this.createPage && page !== from && !this.history.includes(page)) page.remove();
      }
      const release = () => { if (this.createPage && from && !this.history.includes(from)) from.remove(); };
      if (from && progress < 1 && motion !== 'none' && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
        from.hidden = false;
        from.inert = true;
        top.style.zIndex = 1;
        top.classList.add('mx-moving');
        const {slide} = this.direction(motion,top.dataset.swipe ?? this.dataset.swipe);
        const rest = 1-progress;
        const side = {transform:slide(1)};
        const normal = {transform:'none',opacity:1};
        const nav = this.fullscreen && !progress;
        const duration = Number(top.dataset.duration ?? this.dataset.duration ?? (nav ? 500 : 320));
        const curve = progress ? settleCurve(velocity / rest)
          : nav && CSS.supports('animation-timing-function',navCurve) ? navCurve : easing;
        const play = (page,frames) => page.animate(back ? frames.reverse() : frames,{
          duration:Math.round(Math.max(0,duration)*rest),
          easing:curve,fill:'both'
        });
        const animations = [];
        if (motion === 'expand' && top.mxSource?.offsetWidth && !progress) {
          const a = top.mxSource.getBoundingClientRect(), b = top.getBoundingClientRect();
          side.transform = `translate(${a.x-b.x+(a.width-b.width)/2}px,${a.y-b.y+(a.height-b.height)/2}px) scale(${a.width/b.width},${a.height/b.height})`;
          side.opacity = .35;
          side.borderRadius = getComputedStyle(top.mxSource).borderRadius;
          normal.borderRadius = getComputedStyle(top).borderRadius;
        } else if (motion !== 'modal') {
          const covered = {transform:slide(-.25*rest),opacity:this.coverOpacity(rest)};
          animations.push(play(under,[normal,covered]));
          if (this.coverBlur) {
            // TransitionPage reaches full blur at one fifth of the covered depth.
            const frames = [{opacity:0},{opacity:Math.min(1,5*rest)}];
            if (rest > .2) frames.splice(1,0,{opacity:1,offset:back ? 1-.2/rest : .2/rest});
            animations.push(play(this.coverBlur,frames));
          }
        }
        const start = progress ? {transform:slide(progress)} : normal;
        animations.push(play(top,[side,start]));
        if (!back) this.entering = animations.at(-1);
        this.settle(animations,() => {
          this.entering = null;
          from.hidden = true;
          from.inert = false;
          top.style.zIndex = '';
          top.classList.remove('mx-moving');
          release();
        });
      } else release();
      if (back && top.mxSource && current.contains(top.mxSource)) top.mxSource.focus({preventScroll:true});
      else if (this.fullscreen && from) current.querySelector('.mx-top-bar [data-back]')?.focus({preventScroll:true});
      emit(this,'navigate',current.dataset.page);
    }
  });

  window.addEventListener('popstate', e => document.querySelector('mx-stack[browser-history]')?.restore(e.state));

  // Pager: let the browser arbitrate swipes against vertically scrolling children.
  customElements.define('mx-pager', class extends HTMLElement {
    connectedCallback() {
      this.onscroll = () => { if (!this.motion) this.sync(); };
      this.onpointerdown = () => this.stopMotion();
      const selected = [...this.children].find(page => page.id && document.querySelector(`input:checked[aria-controls="${CSS.escape(page.id)}"]`));
      // A fresh pager starts at the first page. Measuring it here forces layout during upgrade.
      if (selected && (this.initialized || selected !== this.firstElementChild)) this.select(selected,'instant');
      this.initialized = true;
    }
    disconnectedCallback() { this.stopMotion(); }
    stopMotion() {
      if (!this.motion) return;
      this.motion[0].onfinish = null;
      for (const animation of this.motion) animation.cancel();
      this.motion = null;
      this.style.scrollSnapType = '';
    }
    springAnimateToPage(target) {
      const page = this.children[target];
      if (!page || !this.clientWidth || target === Math.round(Math.abs(this.scrollLeft)/this.clientWidth)) return;
      // Commit selection now. Animate from the visible offset, even during a retarget.
      const offset = page.getBoundingClientRect().left-this.getBoundingClientRect().left;
      this.select(page,'instant');
      this.sync();
      if (matchMedia('(prefers-reduced-motion: reduce)').matches || Math.abs(offset)<1) return;
      this.style.scrollSnapType = 'none';
      const timing = {duration:260,easing:CSS.supports('animation-timing-function',pagerCurve) ? pagerCurve : easing};
      this.motion = [...this.children].map(item => item.animate({translate:[`${offset}px`,'0px']},timing));
      // Re-snap at the current width if the viewport resized during the animation.
      this.motion[0].onfinish = () => this.select(page,'instant');
    }
    select(page,behavior = 'auto') {
      this.stopMotion();
      const index = [...this.children].indexOf(page);
      const sign = this.matches(':dir(rtl)') ? -1 : 1;
      this.scrollTo({left:sign*index*this.clientWidth,behavior});
    }
    sync() {
      const index = Math.round(Math.abs(this.scrollLeft)/this.clientWidth);
      const page = this.children[index];
      if (!page || page === this.currentPage) return;
      this.currentPage = page;
      emit(this,'navigate',page.id);
    }
  });

  // Navigation bars can drive pages without duplicating a router.
  document.addEventListener('change', ({target}) => {
    if (!target.matches(':is(.mx-nav,.mx-navigation,.mx-rail,.mx-tabs) input[type=radio][aria-controls]:checked')) return;
    const page = document.getElementById(target.getAttribute('aria-controls'));
    const parent = page?.parentElement;
    if (parent?.matches('mx-stack')) parent.push(page.dataset.page,target);
    if (parent?.matches('mx-pager')) parent.springAnimateToPage([...parent.children].indexOf(page));
  });
  document.addEventListener('navigate', ({target,detail}) => {
    if (!target.matches('mx-stack,mx-pager')) return;
    const id = target.matches('mx-pager') ? detail : target.history.at(-1).id;
    if (!id) return;
    const selector = `:is(.mx-nav,.mx-navigation,.mx-rail,.mx-tabs) input[type=radio][aria-controls="${CSS.escape(id)}"]`;
    for (const radio of document.querySelectorAll(selector)) {
      if (!radio.checked) {
        radio.checked = true;
        emit(radio,'change');
      }
    }
  });

  // Inline SearchBar: the application supplies the results, just like the overlay.
  function expandSearch(box, expanded) {
    const input = box.querySelector('input');
    const results = box.querySelector('.mx-results');
    if (results.hidden === !expanded) return;
    results.hidden = !expanded;
    input.setAttribute('aria-expanded',expanded);
    emit(box,'expandedchange',expanded);
  }
  document.addEventListener('focus', e => {
    const box = e.target.closest('.mx-search-bar');
    if (box) expandSearch(box,true);
  },true);
  document.addEventListener('focusout', e => {
    const box = e.target.closest('.mx-search-bar');
    if (box && !box.contains(e.relatedTarget)) expandSearch(box,false);
  });
  document.addEventListener('keydown', e => {
    const box = e.target.closest('.mx-search-bar,.mx-search-overlay');
    if (!box || e.isComposing || e.defaultPrevented) return;
    if (e.key === 'Escape' && box.matches('.mx-search-bar')) {
      e.preventDefault();
      expandSearch(box,false);
      e.target.blur();
    } else if (e.key === 'Enter' && e.target.matches('input')) {
      e.preventDefault();
      emit(box,'mx-search',e.target.value);
    }
  });

  document.addEventListener('keydown', e => {
    if (e.key !== 'Escape' || e.defaultPrevented || e.isComposing || e.repeat) return;
    if (document.querySelector('dialog[open]') || (CSS.supports('selector(:popover-open)') && document.querySelector(':popover-open'))) return;
    let local = e.target.closest('mx-stack') || document.querySelector('mx-stack[fullscreen]');
    while (local) {
      if (local.requestBack()) return e.preventDefault();
      local = local.parentElement.closest('mx-stack');
    }
  });

  function suppressLongClick(event) {
    if (event.detail) {
      event.preventDefault();
      event.stopImmediatePropagation();
    }
  }
  document.addEventListener('pointerdown', e => {
    const card = e.target.closest('.mx-press,[data-press],[data-longpress]');
    if (!card || !e.isPrimary || e.button || card.matches(':disabled,[aria-disabled=true]')) return;
    if (card.dataset.press === 'tilt') {
      const rect = card.getBoundingClientRect();
      card.style.setProperty('--mx-tilt-x',(0.5-(e.clientY-rect.y)/rect.height)*16+'deg');
      card.style.setProperty('--mx-tilt-y',((e.clientX-rect.x)/rect.width-0.5)*16+'deg');
    } else if (!card.dataset.press) {
      const side = Math.min(card.offsetHeight,card.offsetWidth);
      card.style.setProperty('--mx-press-scale',side ? Math.max(.9,1-10/side) : 1);
    }
    if (!card.hasAttribute('data-longpress')) return;
    card.removeEventListener('click',suppressLongClick,true);
    const events = new AbortController();
    const stop = () => { clearTimeout(timer); events.abort(); };
    const timer = setTimeout(() => {
      stop();
      if (!card.isConnected || card.closest('[hidden],[inert],:disabled')) return;
      card.addEventListener('click',suppressLongClick,{capture:true,once:true});
      emit(card,'longpress');
    },500);
    window.addEventListener('pointermove', move => {
      if (Math.hypot(move.clientX-e.clientX,move.clientY-e.clientY)>8) stop();
    },{signal:events.signal});
    for (const type of ['pointerup','pointercancel','blur']) window.addEventListener(type,stop,{signal:events.signal});
  });

  function releaseSheet(sheet,distance,elapsed,commit) {
    sheet.style.transform = '';
    if (commit && (distance > Math.min(150,sheet.offsetHeight/2) || distance/Math.max(1,elapsed) > .8)) {
      sheet.close();
    } else if (distance && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
      sheet.animate([{transform:`translateY(${distance}px)`},{transform:'none'}],{duration:250,easing:'ease-out'});
    }
  }
  document.addEventListener('pointerdown', e => {
    const sheet = e.target.closest('.mx-handle,.mx-sheet h2')?.closest('.mx-sheet');
    if (!sheet || sheet.getAttribute('closedby') === 'none' || e.button || !e.isPrimary) return;
    sheet.setPointerCapture(e.pointerId);
    let distance = 0;
    sheet.onpointermove = move => {
      distance = Math.max(0,move.clientY-e.clientY);
      sheet.style.transform = `translateY(${distance}px)`;
    };
    sheet.onpointerup = sheet.onlostpointercapture = end => {
      sheet.onpointermove = sheet.onpointerup = sheet.onlostpointercapture = null;
      releaseSheet(sheet,distance,end.timeStamp-e.timeStamp,end.type === 'pointerup');
    };
  });

  // Only take a pull that starts at a boundary. All other touches scroll natively.
  document.addEventListener('touchstart', e => {
    const view = e.target.closest('[data-overscroll],.mx-sheet[data-nested-scroll]');
    if (!view || e.touches.length !== 1 || e.target.closest('input,textarea,select,mx-wheel,mx-refresh,.mx-handle,.mx-sheet h2')) return;
    const sheet = view.matches('.mx-sheet');
    const horizontal = !sheet && view.dataset.overscroll === 'horizontal';
    const rtl = horizontal && view.matches(':dir(rtl)');
    const offset = horizontal ? 'scrollLeft' : 'scrollTop';
    const size = horizontal ? view.clientWidth : view.clientHeight;
    const max = (horizontal ? view.scrollWidth : view.scrollHeight)-size;
    const position = Math.abs(view[offset]);
    if (sheet && (view.getAttribute('closedby') === 'none' || position > 0)) return;
    if (!size || (position > 0 && position < max-1)) return;
    for (let el = e.target; el !== view; el = el.parentElement) {
      if (el[offset] || el.matches('mx-scrollbar') || (!sheet && el.matches('.mx-scroll'))) return;
    }
    const start = e.touches[0], events = new AbortController();
    const signal = events.signal;
    let distance = 0;
    function end(event) {
      events.abort();
      if (sheet) releaseSheet(view,distance,event.timeStamp-e.timeStamp,event.type === 'touchend');
      else if (distance) {
        const translate = view.style.translate;
        view.style.translate = '';
        if (!matchMedia('(prefers-reduced-motion: reduce)').matches) view.animate([{translate},{translate:'none'}],{duration:320,easing});
        emit(view,'overscroll',0);
      }
    }
    view.addEventListener('touchmove', move => {
      const dx = move.touches[0].clientX-start.clientX, dy = move.touches[0].clientY-start.clientY;
      const delta = horizontal ? dx : dy;
      const leading = rtl ? delta < 0 : delta > 0;
      if (move.touches.length !== 1 || !move.cancelable || Math.abs(delta) < Math.abs(horizontal ? dy : dx) ||
          (leading ? position > 0 : sheet || position < max-1)) return end(move);
      move.preventDefault();
      if (sheet) {
        distance = delta;
        view.style.transform = `translateY(${distance}px)`;
      } else {
        distance = delta/(2+3*Math.abs(delta)/size);
        view.style.translate = horizontal ? `${distance}px` : `0 ${distance}px`;
        emit(view,'overscroll',distance);
      }
    },{passive:false,signal});
    view.addEventListener('touchend',end,{signal});
    view.addEventListener('touchcancel',end,{signal});
  },{passive:true});

  document.addEventListener('scroll', ({target}) => {
    const overlay = target.closest?.('.mx-search-overlay');
    if (overlay) overlay.classList.toggle('mx-scrolled',target.scrollTop > Number(overlay.dataset.threshold ?? .5));
    if (target.parentElement?.matches('.mx-scaffold')) {
      target.parentElement.querySelector('.mx-large')?.classList.toggle('mx-collapsed', target.scrollTop > 36);
    }
  }, true);
  function fitWindow(win) {
    if (!win.style.left || win.matches('.mx-maximized,.mx-minimized')) return;
    const rect = win.getBoundingClientRect();
    win.style.left = clamp(rect.left,innerWidth-rect.width)+'px';
    win.style.top = clamp(rect.top,innerHeight-rect.height)+'px';
  }
  const windowSize = new ResizeObserver(entries => {
    for (const {target} of entries) if (target.open) fitWindow(target);
  });
  window.addEventListener('resize', () => document.querySelectorAll('.mx-window[open]').forEach(fitWindow));
  document.addEventListener('click', ({target}) => {
    const button = target.closest('[data-window]');
    if (!button) return;
    const win = button.closest('.mx-window');
    if (!win) return;
    switch (button.dataset.window) {
      case 'close': win.close(); break;
      case 'minimize': win.classList.toggle('mx-minimized'); break;
      case 'maximize':
        if (win.classList.contains('mx-minimized')) {
          win.classList.remove('mx-minimized');
          win.classList.add('mx-maximized');
        } else win.classList.toggle('mx-maximized');
        break;
    }
  });
  document.addEventListener('pointerdown', e => {
    const bar = e.target.closest('.mx-caption');
    if (!bar || !e.isPrimary || e.button || e.target.closest('button')) return;
    const win = bar.closest('.mx-window');
    if (!win || win.hasAttribute('data-fixed') || win.matches('.mx-maximized,.mx-minimized')) return;
    bar.setPointerCapture(e.pointerId);
    windowSize.observe(win);
    const rect = win.getBoundingClientRect();
    bar.onpointermove = move => {
      win.style.margin = '0';
      win.style.inset = 'auto';
      win.style.left = clamp(rect.left + move.clientX - e.clientX, innerWidth - rect.width) + 'px';
      win.style.top = clamp(rect.top + move.clientY - e.clientY, innerHeight - rect.height) + 'px';
    };
    bar.onlostpointercapture = () => bar.onpointermove = null;
  });
})();
