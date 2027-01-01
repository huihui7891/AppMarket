// Adapted from Miuix 0.9.5-rc07 BgEffectPainter, BgEffectConfig and OS2BgFrag.
// Copyright 2026, compose-miuix-ui contributors · SPDX-License-Identifier: Apache-2.0
(() => {
  const M = window.Miuix;
  let supported;
  M.isRuntimeShaderSupported = () => supported ??= !!document.createElement('canvas').getContext('webgl2');
  const light = [.57,.76,.98,1, .98,.85,.68,1, .98,.75,.93,1, .73,.70,.98,1];
  const dark = [0,.31,.58,1, .53,.29,.15,1, .46,.06,.27,1, .16,.12,.45,1];
  const phone = {
    light: {points:[.67,.42,1, .69,.75,1, .14,.71,.95, .14,.27,.8], colors:light},
    dark: {points:[.63,.50,.88, .69,.75,.80, .17,.66,.81, .14,.24,.72], colors:dark}
  };
  const pad = {
    light: {points:[.67,.37,.88, .54,.66,1, .37,.71,.68, .28,.26,.62],
      colors:[.57,.76,.98,1, .98,.85,.68,1, .98,.75,.93,.95, .73,.70,.98,.90]},
    dark: {points:[.55,.42,1, .56,.75,1, .40,.59,.71, .43,.09,.75], colors:dark}
  };
  const split = matchMedia('(min-width: 840px), (min-width: 600px) and (aspect-ratio > 5/6)');
  const reduced = matchMedia('(prefers-reduced-motion: reduce)');

  const vertex = `#version 300 es
    void main() {
      vec2 p = vec2(gl_VertexID == 1 ? 3.0 : -1.0, gl_VertexID == 2 ? 3.0 : -1.0);
      gl_Position = vec4(p, 0.0, 1.0);
    }`;
  const fragment = `#version 300 es
    precision highp float;
    uniform vec2 resolution, bound, offsets;
    uniform float time, opacity;
    uniform vec3 points[4];
    uniform vec4 colors[4];
    out vec4 result;

    vec3 rgb2hsv(vec3 c) {
      vec4 k = vec4(0.0, -1.0/3.0, 2.0/3.0, -1.0);
      vec4 p = mix(vec4(c.bg,k.wz), vec4(c.gb,k.xy), step(c.b,c.g));
      vec4 q = mix(vec4(p.xyw,c.r), vec4(c.r,p.yzx), step(p.x,c.r));
      float d = q.x - min(q.w,q.y);
      return vec3(abs(q.z + (q.w - q.y) / (6.0*d + 1e-10)), d/(q.x + 1e-10), q.x);
    }
    vec3 hsv2rgb(vec3 c) {
      vec3 p = abs(fract(c.xxx + vec3(1.0,2.0/3.0,1.0/3.0))*6.0 - 3.0);
      return c.z * mix(vec3(1.0),clamp(p - 1.0,0.0,1.0),c.y);
    }
    float hash(vec2 p) {
      vec3 p3 = fract(p.xyx * 0.13);
      p3 += dot(p3, p3.yzx + 3.333);
      return fract((p3.x + p3.y) * p3.z);
    }
    float perlin(vec2 x) {
      vec2 i = floor(x), u = smoothstep(0.0, 1.0, fract(x));
      return mix(mix(hash(i), hash(i + vec2(1,0)), u.x),
                 mix(hash(i + vec2(0,1)), hash(i + vec2(1,1)), u.x), u.y);
    }
    void main() {
      // WebGL already measures y from the bottom. Only the grain uses top-down coordinates.
      vec2 uv = gl_FragCoord.xy / resolution;
      vec2 pos = vec2(uv.x, (uv.y - bound.x) / bound.y);
      vec4 color = vec4(0.0);
      for (int i = 0; i < 4; i++) {
        float weight = 1.0 - smoothstep(0.0, points[i].z, distance(pos, points[i].xy));
        color = mix(color, vec4(colors[i].rgb * colors[i].a, colors[i].a), weight);
      }
      if (color.a == 0.0) { result = vec4(0.0); return; }
      float noise = smoothstep(0.0, 1.0, perlin(uv * 1.5 - time));
      vec3 hsv = rgb2hsv(color.rgb / color.a);
      hsv.y = mix(hsv.y, 0.0, noise * offsets.x);
      color.rgb = hsv2rgb(hsv) + noise * offsets.y;
      vec2 pixel = vec2(gl_FragCoord.x, resolution.y - gl_FragCoord.y);
      float grain = fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715))));
      color += (10.0 / 255.0) * grain - (5.0 / 255.0);
      result = vec4(color.rgb * color.a, color.a) * opacity;
    }`;

  function link(gl,sourceCode) {
    const program = gl.createProgram();
    for (const [type,source] of [[gl.VERTEX_SHADER,vertex],[gl.FRAGMENT_SHADER,sourceCode]]) {
      const shader = gl.createShader(type);
      gl.shaderSource(shader,source);
      gl.compileShader(shader);
      gl.attachShader(program,shader);
      gl.deleteShader(shader);
    }
    gl.linkProgram(program);
    if (!gl.getProgramParameter(program,gl.LINK_STATUS)) {
      console.warn('Miuix BgEffectBackground:',gl.getProgramInfoLog(program));
      gl.deleteProgram(program);
      return null;
    }
    return program;
  }

  function painter(canvas) {
    const gl = canvas.getContext('webgl2',{antialias:false,depth:false});
    supported = !!gl;
    if (!gl) return null;
    const program = link(gl,fragment);
    if (!program) return null;
    const uniform = name => gl.getUniformLocation(program,name);
    const time = uniform('time'), opacity = uniform('opacity'), points = uniform('points'), animated = new Float32Array(12);
    const resolution = uniform('resolution'), bound = uniform('bound');
    const offsets = uniform('offsets'), colors = uniform('colors');
    let previous, foreground;
    return {
      configure(preset,full,labels) {
        gl.useProgram(program);
        const {width,height} = canvas;
        const ratio = full ? .8 : .5;
        const span = width > height ? width / height : ratio;
        gl.uniform2f(resolution,width,height);
        gl.uniform2f(bound,1 - (ratio + span) / 2,span);
        if (previous !== preset) {
          gl.uniform2f(offsets,preset === pad.light ? 0 : .2,preset.colors === dark ? -.1 : .1);
          gl.uniform4fv(colors,preset.colors);
          previous = preset;
        }
        if (labels.length && foreground === undefined) foreground = textureBlur(gl);
        foreground?.configure(labels,preset.colors === dark);
        if (foreground) for (const el of labels) el.setAttribute('data-mx-masked','');
      },
      draw(t,src,alpha) {
        gl.useProgram(program);
        gl.viewport(0,0,canvas.width,canvas.height);
        for (let i = 0; i < 12; i += 3) {
          animated[i] = src[i] + Math.sin(t + src[i+1]) * .1;
          animated[i+1] = src[i+1] + Math.cos(t + animated[i]) * .1;
          animated[i+2] = src[i+2];
        }
        gl.uniform3fv(points,animated);
        gl.uniform1f(time,t);
        gl.uniform1f(opacity,alpha);
        gl.drawArrays(gl.TRIANGLES,0,3);
        foreground?.draw();
      }
    };
  }

  // TextureEffect DstIn: filter only the recorded background, never the overlaid controls.
  const textureFragment = `#version 300 es
    precision highp float;
    uniform sampler2D source, glyph;
    uniform vec2 resolution, origin, sigma;
    uniform vec3 surface;
    uniform vec4 controls, layers[8];
    uniform int modes[8], count;
    out vec4 result;

    // D65 Lab: remapping L while preserving a,b shifts all three f(XYZ) coordinates equally.
    vec3 labColor(vec3 c, vec2 range) {
      vec3 linear = mix(c/12.92,pow((c+.055)/1.055,vec3(2.4)),greaterThan(c,vec3(.04045)));
      vec3 white = vec3(.95047,1.,1.08883);
      vec3 xyz = mat3(.4124,.2126,.0193, .3576,.7152,.1192, .1805,.0722,.9505)*linear/white;
      vec3 f = mix(7.787*xyz+16./116.,pow(xyz,vec3(1./3.)),greaterThan(xyz,vec3(.008856)));
      float l = 116.*f.y-16.;
      f += (mix(range.x*100.,range.y*100.,l/100.)-l)/116.;
      xyz = white*mix((f-16./116.)/7.787,f*f*f,greaterThan(f*f*f,vec3(.008856)));
      linear = clamp(mat3(3.2406,-.9689,.0557, -1.5372,1.8758,-.204, -.4986,.0415,1.057)*xyz,0.,1.);
      return mix(12.92*linear,1.055*pow(linear,vec3(1./2.4))-.055,greaterThan(linear,vec3(.0031308)));
    }
    vec3 overlay(vec3 d, vec3 s) {
      return mix(2.*s*d,1.-2.*(1.-s)*(1.-d),step(.5,d));
    }
    vec3 blend(vec3 d, vec4 layer, int mode) {
      vec3 s = layer.rgb, b = s;
      float a = layer.a;
      if (mode == 15) b = overlay(d,s);
      if (mode == 18) b = min(d/max(1.-s,vec3(.00001)),1.);
      if (mode == 19) b = 1.-min((1.-d)/max(s,vec3(.00001)),1.);
      if (mode == 20) b = overlay(s,d);
      if (mode == 21) {
        vec3 g = mix(((16.*d-12.)*d+4.)*d,sqrt(d),step(.25,d));
        b = d+(2.*s-1.)*mix(d*(1.-d),g-d,step(.5,s));
      }
      if (mode == 28) {
        vec3 k = vec3(.3,.59,.11);
        float l = dot(s,k);
        vec3 delta = d-dot(d,k);
        float lo = min(delta.r,min(delta.g,delta.b)), hi = max(delta.r,max(delta.g,delta.b));
        b = l + delta*min(1.,min(l/max(-lo,.00001),(1.-l)/max(hi,.00001)));
      }
      if (mode == 100) b = clamp(d+2.*s-1.,0.,1.);
      if (mode == 106) b = labColor(d,s.rg);
      if (mode == 120) return max(d-(1.-s*a)*a,0.);
      if (mode == 121) return min(d+s*a,1.);
      return mix(d,b,a);
    }
    void main() {
      vec2 pixel = gl_FragCoord.xy;
      vec2 st = (pixel-origin)/vec2(textureSize(glyph,0));
      float mask = texture(glyph,vec2(st.x,1.-st.y)).a;
      if (mask == 0.) discard;
      // Paired linear samples of a Gaussian kernel, sigma = 0.45 * radius.
      const float x[7] = float[7](-5.202,-3.294,-1.407,0.,1.407,3.294,5.202);
      const float w[7] = float[7](.01099,.09185,.29732,.19968,.29732,.09185,.01099);
      vec4 sampleColor = vec4(0.);
      for (int i=0;i<7;i++) for (int j=0;j<7;j++) {
        sampleColor += texture(source,(pixel+vec2(x[i],x[j])*sigma*.5)/resolution)*w[i]*w[j];
      }
      vec3 c = sampleColor.rgb + (1.-sampleColor.a)*surface;
      float brightness = controls.x;
      c = sqrt(mix(c*c,vec3(step(0.,brightness)),abs(brightness)));
      c = (c-.5)*controls.y+.5;
      c = clamp(mix(vec3(dot(c,vec3(.2126,.7152,.0722))),c,controls.z),0.,1.);
      for (int i=0;i<8;i++) {
        if (i>=count) break;
        c = blend(c,layers[i],modes[i]);
      }
      vec3 p = fract(vec3(pixel.x,resolution.y-pixel.y,pixel.x)*vec3(.1031,.1030,.0973));
      p += dot(p,p.yxz+33.33);
      vec2 h = fract((p.xx+p.yz)*p.zy);
      c = clamp(c+(h.x+h.y-1.)*controls.w,0.,1.);
      result = vec4(c*mask,mask);
    }`;

  const blendModes = {SrcOver:3,Overlay:15,ColorDodge:18,ColorBurn:19,HardLight:20,SoftLight:21,
    Luminosity:28,LinearLight:100,Lab:106,PlusDarker:120,PlusLighter:121};
  function textureBlur(gl) {
    const program = link(gl,textureFragment);
    if (!program) return null;
    gl.useProgram(program);
    const uniform = name => gl.getUniformLocation(program,name);
    gl.uniform1i(uniform('glyph'),1);
    const origin = uniform('origin'), sigma = uniform('sigma'), controls = uniform('controls');
    const count = uniform('count'), layers = uniform('layers'), modes = uniform('modes');
    function texture() {
      const id = gl.createTexture();
      gl.bindTexture(gl.TEXTURE_2D,id);
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_MIN_FILTER,gl.LINEAR);
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_S,gl.CLAMP_TO_EDGE);
      gl.texParameteri(gl.TEXTURE_2D,gl.TEXTURE_WRAP_T,gl.CLAMP_TO_EDGE);
      return id;
    }
    const source = texture(), buffer = gl.createFramebuffer();
    const mask = document.createElement('canvas').getContext('2d');
    let width, height, items = [];
    return {
      configure(labels,isDark) {
        gl.useProgram(program);
        const rect = gl.canvas.getBoundingClientRect();
        const scale = gl.canvas.width / rect.width;
        let stepX = Infinity, stepY = Infinity;
        gl.activeTexture(gl.TEXTURE1);
        while (items.length > labels.length) gl.deleteTexture(items.pop().glyph);
        labels.forEach((el,i) => {
          const p = el.mxTexture, r = el.getBoundingClientRect(), style = getComputedStyle(el);
          const item = items[i] ??= {glyph:texture()};
          const x = Math.round((r.left-rect.left)*scale), y = Math.round((rect.bottom-r.bottom)*scale);
          const w = Math.round(r.width*scale), h = Math.round(r.height*scale);
          item.rect = [x,y,w,h];
          const font = `${style.fontStyle} ${style.fontWeight} ${style.fontSize} ${style.fontFamily}`;
          const key = [w,h,style.opacity,style.textAlign,font,el.textContent].join(':');
          if (key !== item.key) {
            item.key = key;
            mask.canvas.width = w;
            mask.canvas.height = h;
            mask.scale(w/el.clientWidth,h/el.clientHeight);
            mask.globalAlpha = Number(style.opacity);
            mask.font = font;
            mask.textAlign = style.textAlign;
            mask.textBaseline = 'middle';
            const left = style.textAlign === 'center' ? el.clientWidth/2 : style.textAlign === 'right' ? el.clientWidth : 0;
            const lines = el.textContent.split('\n');
            lines.forEach((line,n) => mask.fillText(line,left,el.clientHeight*(n+.5)/lines.length));
            gl.bindTexture(gl.TEXTURE_2D,item.glyph);
            gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,mask.canvas);
          }
          const radius = p.blurRadius ?? p.blurRadiusX ?? 20;
          item.sigma = [radius,p.blurRadius ?? p.blurRadiusY ?? radius].map(n => Math.min(100,Math.max(0,n))*.45*devicePixelRatio);
          stepX = Math.min(stepX,item.sigma[0]/2);
          stepY = Math.min(stepY,item.sigma[1]/2);
          const c = typeof p.colors === 'function' ? p.colors(isDark) : p.colors ?? {};
          item.controls = [c.brightness ?? 0,c.contrast ?? 1,c.saturation ?? 1,p.noiseCoefficient ?? .0045];
          const entries = (c.blendColors ?? []).slice(0,8);
          item.modes = entries.map(({mode}) => blendModes[mode] ?? mode ?? 3);
          item.layers = entries.flatMap(({color}) => (color.length === 7 ? color+'ff' : color).slice(1).match(/../g).map(h => parseInt(h,16)/255));
        });
        gl.activeTexture(gl.TEXTURE0);
        if (!items.length) return;
        const w = Math.ceil(gl.canvas.width/Math.max(1,stepX)), h = Math.ceil(gl.canvas.height/Math.max(1,stepY));
        if (w !== width || h !== height) {
          width = w;
          height = h;
          gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA8,width,height,0,gl.RGBA,gl.UNSIGNED_BYTE,null);
          gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER,buffer);
          gl.framebufferTexture2D(gl.DRAW_FRAMEBUFFER,gl.COLOR_ATTACHMENT0,gl.TEXTURE_2D,source,0);
          gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER,null);
        }
        gl.uniform2f(uniform('resolution'),gl.canvas.width,gl.canvas.height);
        const surface = getComputedStyle(gl.canvas.parentElement).backgroundColor;
        if (surface !== this.surface) {
          this.surface = surface;
          mask.canvas.width = mask.canvas.height = 1;
          mask.fillStyle = surface;
          mask.fillRect(0,0,1,1);
          gl.uniform3fv(uniform('surface'),Array.from(mask.getImageData(0,0,1,1).data.slice(0,3),n => n/255));
        }
      },
      draw() {
        if (!items.length) return;
        gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER,buffer);
        gl.blitFramebuffer(0,0,gl.canvas.width,gl.canvas.height,0,0,width,height,gl.COLOR_BUFFER_BIT,gl.LINEAR);
        gl.bindFramebuffer(gl.DRAW_FRAMEBUFFER,null);
        gl.useProgram(program);
        gl.enable(gl.BLEND);
        gl.blendFunc(gl.ONE,gl.ONE_MINUS_SRC_ALPHA);
        gl.activeTexture(gl.TEXTURE1);
        for (const item of items) {
          gl.bindTexture(gl.TEXTURE_2D,item.glyph);
          gl.viewport(...item.rect);
          gl.uniform2f(origin,item.rect[0],item.rect[1]);
          gl.uniform2fv(sigma,item.sigma);
          gl.uniform4fv(controls,item.controls);
          gl.uniform1i(count,item.modes.length);
          if (item.modes.length) {
            gl.uniform1iv(modes,item.modes);
            gl.uniform4fv(layers,item.layers);
          }
          gl.drawArrays(gl.TRIANGLES,0,3);
        }
        gl.activeTexture(gl.TEXTURE0);
        gl.disable(gl.BLEND);
      }
    };
  }

  class Background extends HTMLElement {
    static observedAttributes = ['dynamic','disabled','full-size','alpha'];
    get dynamicBackground() { return this.hasAttribute('dynamic'); }
    set dynamicBackground(v) { this.toggleAttribute('dynamic',v); }
    get effectBackground() { return !this.hasAttribute('disabled'); }
    set effectBackground(v) { this.toggleAttribute('disabled',!v); }
    get isFullSize() { return this.hasAttribute('full-size'); }
    set isFullSize(v) { this.toggleAttribute('full-size',v); }
    get alpha() { return this.getAlpha ?? Number(this.getAttribute('alpha') ?? 1); }
    set alpha(v) {
      if (typeof v === 'function') {
        this.getAlpha = v;
        this.refresh();
      } else this.setAttribute('alpha',v);
    }
    labels = [];
    canvas = document.createElement('canvas');
    elapsed = 0;
    resize = new ResizeObserver(() => this.refresh());
    theme = new MutationObserver(() => this.refresh());
    viewport = new IntersectionObserver(entries => {
      this.inView = entries.at(-1).isIntersecting;
      this.refresh();
    });
    constructor() {
      super();
      this.canvas.className = 'mx-bg-layer';
      this.canvas.setAttribute('aria-hidden','true');
      this.canvas.addEventListener('webglcontextlost',event => {
        event.preventDefault();
        this.renderer = null;
        this.stop();
        this.unmask();
      });
      this.canvas.addEventListener('webglcontextrestored',() => {
        this.renderer = undefined;
        this.refresh();
      });
    }
    connectedCallback() {
      this.prepend(this.canvas);
      this.root = this.closest('.miuix') || document.documentElement;
      this.theme.observe(this.root,{attributes:true,attributeFilter:['data-theme','data-seed']});
      this.resize.observe(this.canvas);
      if (this.canvas.mxBackdrop) {
        this.watchContent();
        this.content = new MutationObserver(() => { this.watchContent(); this.refresh(); });
        this.content.observe(this,{subtree:true,childList:true,characterData:true});
      }
      this.viewport.observe(this);
      split.addEventListener('change',this.refresh);
      reduced.addEventListener('change',this.refresh);
      document.addEventListener('visibilitychange',this.refresh);
    }
    disconnectedCallback() {
      this.stop();
      this.inView = false;
      this.unmask();
      this.theme.disconnect();
      this.content?.disconnect();
      this.resize.disconnect();
      this.viewport.disconnect();
      split.removeEventListener('change',this.refresh);
      reduced.removeEventListener('change',this.refresh);
      document.removeEventListener('visibilitychange',this.refresh);
    }
    watchContent() {
      this.unmask();
      for (const el of this.labels) this.resize.unobserve(el);
      this.canvas.style.removeProperty('opacity');
      this.labels = [...this.querySelectorAll('.mx-blur-text')].filter(el => el.mxTexture?.backdrop === this.canvas.mxBackdrop);
      for (const el of this.labels) this.resize.observe(el);
    }
    unmask() {
      for (const el of this.labels) el.removeAttribute('data-mx-masked');
    }
    attributeChangedCallback(name) {
      if (name === 'alpha') this.getAlpha = null;
      this.refresh();
    }
    stop() {
      cancelAnimationFrame(this.frame);
      this.last = null;
    }
    refresh = () => {
      this.stop();
      if (!this.isConnected || !this.inView || document.hidden) return;
      const canvas = this.canvas;
      canvas.hidden = !this.effectBackground;
      if (canvas.hidden) return this.unmask();
      if (!canvas.clientWidth || !canvas.clientHeight) return;
      if (this.renderer === undefined) this.renderer = painter(canvas);
      if (!this.renderer) return;
      const w = Math.round(canvas.clientWidth * devicePixelRatio), h = Math.round(canvas.clientHeight * devicePixelRatio);
      if (canvas.width !== w) canvas.width = w;
      if (canvas.height !== h) canvas.height = h;
      this.preset = (split.matches ? pad : phone)[this.root.dataset.theme === 'dark' ? 'dark' : 'light'];
      const visible = this.labels.filter(el => el.clientWidth && el.clientHeight && el.style.opacity !== '0');
      this.renderer.configure(this.preset,this.isFullSize,visible);
      this.lastAlpha = null;
      this.tick(performance.now());
    };
    tick = now => {
      const playing = this.dynamicBackground && !reduced.matches;
      const alpha = Math.min(1,Math.max(0,this.getAlpha ? this.getAlpha() : this.alpha));
      if (this.getAlpha || (playing && alpha > 0)) this.frame = requestAnimationFrame(this.tick);
      if (this.last != null && now - this.last < 1000/60) return;
      if (this.lastAlpha === alpha && (!playing || !alpha)) return;
      if (this.last != null && playing && alpha && this.lastAlpha > 0) this.elapsed += (now - this.last) / 1000;
      const masked = this.labels.length > 0;
      if (!masked && this.lastAlpha !== alpha) this.canvas.style.opacity = alpha;
      if (!alpha && !masked) {
        this.lastAlpha = 0;
        return;
      }
      if (this.lastAlpha == null || this.lastAlpha === 0 || masked || playing) {
        this.renderer.draw(this.elapsed,this.preset.points,masked ? alpha : 1);
      }
      this.last = now;
      this.lastAlpha = alpha;
    };
  }
  customElements.define('mx-bg-effect',Background);
})();
