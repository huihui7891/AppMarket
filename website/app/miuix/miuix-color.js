// Apache-2.0 · Miuix color/core/Transforms.kt adapted to JavaScript.
(() => {
  const clamp = x => Math.max(0,Math.min(1,x));
  const gamma = x => x <= .0031308 ? 12.92*x : 1.055*x**(1/2.4)-.055;
  const linear = x => x <= .04045 ? x/12.92 : ((x+.055)/1.055)**2.4;
  function labToLinear(L,a,b) {
    const l = (L+.3963377774*a+.2158037573*b)**3;
    const m = (L-.1055613458*a-.0638541728*b)**3;
    const s = (L-.0894841775*a-1.291485548*b)**3;
    return [4.0767416621*l-3.3077115913*m+.2309699292*s,
      -1.2684380046*l+2.6097574011*m-.3413193965*s,
      -.0041960863*l-.7034186147*m+1.707614701*s];
  }
  function rgbToLab([r,g,b]) {
    const l = Math.cbrt(.4122214708*r+.5363325363*g+.0514459929*b);
    const m = Math.cbrt(.2119034982*r+.6806995451*g+.1073969566*b);
    const s = Math.cbrt(.0883024619*r+.2817188376*g+.6299787005*b);
    return [.2104542553*l+.793617785*m-.0040720468*s,1.9779984951*l-2.428592205*m+.4505937099*s,.0259040371*l+.7827717662*m-.808675766*s];
  }
  const toeInv = x => x*(x+.206)/((1.206/1.03)*(x+.03));
  function toe(x) {
    const k = x*1.206/1.03;
    return (k-.206 + Math.sqrt((k-.206)**2+.12*k))/2;
  }
  function gamut(a,b) {
    // Transforms.computeMaxSaturation: choose the limiting channel first. The
    // red polynomial has multiple roots near blue, so a minimum-RGB bisection
    // can select the wrong cusp there.
    const [k0,k1,k2,k3,k4,wl,wm,ws] = -1.88170328*a-.80936493*b > 1
      ? [1.19086277,1.76576728,.59662641,.75515197,.56771245,4.0767416621,-3.3077115913,.2309699292]
      : 1.81444104*a-1.19445276*b > 1
        ? [.73956515,-.45954404,.08285427,.1254107,.14503204,-1.2684380046,2.6097574011,-.3413193965]
        : [1.35733652,-.00915799,-1.1513021,-.50559606,.00692167,-.0041960863,-.7034186147,1.707614701];
    let sat = k0+k1*a+k2*b+k3*a*a+k4*a*b;
    const kl=.3963377774*a+.2158037573*b, km=-.1055613458*a-.0638541728*b, ks=-.0894841775*a-1.291485548*b;
    const l=1+sat*kl, m=1+sat*km, s=1+sat*ks;
    const f=wl*l**3+wm*m**3+ws*s**3;
    const d=3*(wl*kl*l*l+wm*km*m*m+ws*ks*s*s);
    const dd=6*(wl*kl*kl*l+wm*km*km*m+ws*ks*ks*s);
    sat -= f*d/(d*d-.5*f*dd);
    const peak = Math.cbrt(Math.max(...labToLinear(1,a*sat,b*sat)));
    return [sat/(peak-1),1-.5/sat];
  }
  function scale(a,b,lv,cv) {
    const L=toeInv(lv), C=cv*L/lv;
    return 1/Math.cbrt(Math.max(...labToLinear(L,a*C,b*C)));
  }
  function toRGB(space,[x,y,z]) {
    if (space==='HSV') return [5,3,1].map(n => {
      const k=(n+x/60)%6;
      return z*(1-y*Math.max(0,Math.min(1,k,4-k)));
    });
    if (space==='OkLab') return labToLinear(x,y,z).map(gamma);
    const angle=(space==='OkLch'?z:x)*Math.PI/180;
    const a=Math.cos(angle), b=Math.sin(angle);
    if (space==='OkLch') return labToLinear(x,y*a,y*b).map(gamma);
    if (!z) return [0,0,0];
    const [t,k]=gamut(a,b);
    const factor=.5*y/(.5+t-t*k*y);
    const lv=1-factor, cv=t*factor;
    const L=toeInv(z*lv)*scale(a,b,lv,cv), C=cv*L/lv;
    return labToLinear(L,a*C,b*C).map(gamma);
  }
  function fromRGB(space,rgb) {
    if (space==='HSV') {
      const [r,g,b]=rgb, v=Math.max(...rgb), d=v-Math.min(...rgb);
      const h=!d ? 0 : v===r ? (g-b)/d : v===g ? (b-r)/d+2 : (r-g)/d+4;
      return [(h+6)%6*60,v ? d/v : 0,v];
    }
    const [L,A,B]=rgbToLab(rgb.map(linear));
    if (space==='OkLab') return [L,A,B];
    const c=Math.hypot(A,B), h=(Math.atan2(B,A)*180/Math.PI+360)%360;
    if (space==='OkLch') return [L,c,h];
    if (c<1e-7) return [0,0,toe(L)];
    const a=A/c,b=B/c,[t,k]=gamut(a,b);
    const lv=t*L/(c+L*t),cv=t*c/(c+L*t);
    return [h,clamp((.5+t)*cv/(t*(.5+k*cv))),clamp(toe(L/scale(a,b,lv,cv))/lv)];
  }
  const hex = rgb => '#' + rgb.map(v=>Math.round(clamp(v)*255).toString(16).padStart(2,'0')).join('');
  const channels = {HSV:'HSVA',OkHsv:'HSVA',OkLab:'Labα',OkLch:'LCHA'};
  Miuix.color = {toRGB,fromRGB};
  // Transforms.kt feeds Color components directly into the Lab matrices. Keep the
  // linearised CSS colour API separate so existing seed palettes do not change.
  const degrees = h => (h%360+360)%360;
  const rgb = color => {
    if (!/^#[\da-f]{6}([\da-f]{2})?$/i.test(color)) throw TypeError('Expected #RRGGBB or #RRGGBBAA');
    return color.slice(1).match(/../g).map(n => parseInt(n,16)/255);
  };
  const hueColors = (fn,steps=36) => Array.from({length:steps},(_,i) => fn(i/steps));
  const T = Miuix.Transforms = {
    rgbToOkLab:rgbToLab,okLabToRgb:lab => labToLinear(...lab).map(clamp),
    okLabToOklch:([l,a,b]) => [l,Math.hypot(a,b),degrees(Math.atan2(b,a)*180/Math.PI)],
    oklchToOkLab:([l,c,h]) => [l,c*Math.cos(h*Math.PI/180),c*Math.sin(h*Math.PI/180)],
    normalizeOklch:(l,c,h) => [clamp(l),Math.max(0,Math.min(.4,c)),degrees(h)],
    okLabToColor:(lab,alpha=1) => hex([...T.okLabToRgb(lab),alpha]),
    oklchToColor:(l,c,h,alpha) => T.okLabToColor(T.oklchToOkLab(T.normalizeOklch(l,c,h)),alpha),
    colorToOkLab:color => rgbToLab(rgb(color)),
    colorToOklch:color => T.normalizeOklch(...T.okLabToOklch(T.colorToOkLab(color))),
    colorToHsv:color => fromRGB('HSV',rgb(color).slice(0,3)),
    rgbToHsv:(r,g,b,out=[]) => Object.assign(out,fromRGB('HSV',[r/255,g/255,b/255])),
    srgbToOkhsv:(r,g,b) => {
      const [h,s,v] = fromRGB('OkHsv',[r,g,b]);
      return [h/360,s,v];
    },
    okhsvToSrgb:(h,s,v) => toRGB('OkHsv',[h*360,s,v]).map(clamp),
    colorToOkhsv:color => T.srgbToOkhsv(...rgb(color)),
    okhsvToColor:(h,s,v,alpha=1) => hex([...T.okhsvToSrgb(h,s,v),alpha]),
    generateHsvHueColors:() => hueColors(h => Miuix.Hsv({h:h*360,s:100,v:100}).toColor()),
    generateOkHsvHueColors:() => hueColors(h => T.okhsvToColor(h,1,1)),
    generateOkLchHueColors:(l,c,steps) => hueColors(h => T.oklchToColor(l,c*.4,h*360),steps)
  };
  Miuix.Hsv = ({h,s,v}) => ({h,s,v,toColor:(alpha=1) => hex([...toRGB('HSV',[degrees(h),clamp(s/100),clamp(v/100)]),alpha])});
  Miuix.OkHsv = ({h,s,v}) => ({h,s,v,toColor:alpha => T.okhsvToColor(h,s,v,alpha)});
  Miuix.OkLab = ({l,a,b}) => ({l,a,b,toColor:alpha => T.okLabToColor([clamp(l/100),Math.min(100,Math.max(-100,a))*.004,Math.min(100,Math.max(-100,b))*.004],alpha)});
  Miuix.OkLch = ({l,c,h}) => ({l,c,h,toColor:alpha => T.oklchToColor(l/100,c*.004,h,alpha)});
  Miuix.toHsv = color => {
    const [h,s,v] = T.colorToHsv(color);
    return Miuix.Hsv({h,s:s*100,v:v*100});
  };
  Miuix.toOkLab = color => {
    const [l,a,b] = T.colorToOkLab(color);
    return Miuix.OkLab({l:l*100,a:a*250,b:b*250});
  };
  Miuix.toOkLch = color => {
    const [l,c,h] = T.colorToOklch(color);
    return Miuix.OkLch({l:l*100,c:c*250,h});
  };
  // Browser approximation of seed-based theme roles, shared by light/dark modes.
  Miuix.setSeed = (seed,root = document.querySelector('.miuix')) => {
    if (!seed) {
      root.removeAttribute('data-seed');
      root.style.removeProperty('--mx-seed');
      return;
    }
    if (!/^#[0-9a-f]{6}$/i.test(seed)) throw TypeError('Expected #RRGGBB');
    const [,c,h] = fromRGB('OkLch',seed.slice(1).match(/../g).map(v => parseInt(v,16)/255));
    root.style.setProperty('--mx-seed',`${Math.min(.18,c)} ${h}`);
    root.dataset.seed = seed;
  };

  // ColorPalette.kt: distribute hues around the middle row, then mix toward white/black.
  let paletteId = 0;
  customElements.define('mx-palette', class extends HTMLElement {
    connectedCallback() {
      if (this.childElementCount) return;
      const name = this.getAttribute('name') || `mx-palette-${++paletteId}`;
      const rows = Number(this.getAttribute('rows') ?? 7);
      const hues = Number(this.getAttribute('hue-columns') ?? 12);
      if (![rows,hues].every(n => Number.isInteger(n) && n > 0)) throw RangeError('Expected positive palette dimensions');
      this.gray = !this.hasAttribute('no-gray');
      if (!this.hasAttribute('role')) this.setAttribute('role','radiogroup');
      const columns = hues + Number(this.gray), middle = Math.floor(rows/2);
      this.style.gridTemplateColumns = `repeat(${columns},minmax(0,1fr))`;
      this.style.aspectRatio = `${columns}/${rows}`;
      const base = Array.from({length:hues},(_,i) => toRGB('HSV',[i*360/hues,1,rows === 1 ? 1 : 220/300]));
      for (let row=0; row<rows; row++) {
        const mix = row === middle ? 0 : row < middle ? .75*(middle-row)/middle : .6*(row-middle)/(rows-1-middle);
        for (let col=0; col<columns; col++) {
          const rgb = col === hues ? Array(3).fill(rows === 1 ? 1 : 1-row/(rows-1)) :
            base[col].map(c => c*(1-mix) + (row<middle ? mix : 0));
          const swatch = document.createElement('input');
          swatch.type = 'radio';
          swatch.name = name;
          swatch.value = swatch.style.backgroundColor = hex(rgb);
          swatch.setAttribute('aria-label',swatch.value);
          swatch.rgb = rgb;
          this.append(swatch);
        }
      }
      this.value = this.getAttribute('value') || '#3482ff';
      this.querySelector(':checked').defaultChecked = true;
      this.onpointerdown = e => {
        if (e.button !== 0 || !e.isPrimary) return;
        this.setPointerCapture(e.pointerId);
        this.onpointermove = move => {
          const rect = this.getBoundingClientRect();
          const cell = (v,n) => Math.max(0,Math.min(n-1,Math.floor(v*n)));
          const col = cell((move.clientX-rect.left)/rect.width,columns);
          const row = cell((move.clientY-rect.top)/rect.height,rows);
          const input = this.children[row*columns+(this.matches(':dir(rtl)') ? columns-1-col : col)];
          if (!input.checked) input.click();
        };
        this.onpointermove(e);
        this.onlostpointercapture = () => { this.onpointermove = null; };
      };
    }
    get value() { return this.querySelector(':checked')?.value || ''; }
    set value(value) {
      const target = rgb(value).slice(0,3);
      const gray = fromRGB('HSV',target)[1] < .05;
      let best = Infinity, nearest;
      for (const swatch of this.children) {
        if (this.gray && (swatch.rgb[0] === swatch.rgb[1] && swatch.rgb[1] === swatch.rgb[2]) !== gray) continue;
        const distance = swatch.rgb.reduce((sum,c,i) => sum + (c-target[i])**2,0);
        if (distance < best) { best = distance; nearest = swatch; }
      }
      nearest.checked = true;
    }
  });
  customElements.define('mx-color',class extends HTMLElement {
    connectedCallback() {
      if (this.space) return;
      this.innerHTML = '<div class="mx-actions"><select aria-label="颜色空间"></select><div class="mx-swatch"></div></div><output></output>';
      this.space=this.querySelector('select');
      for (const name in channels) this.space.add(new Option(name,name));
      this.space.value=this.getAttribute('space') || 'HSV';
      const single = this.getAttribute('channel');
      this.space.parentElement.hidden = !!single || this.hasAttribute('no-preview');
      this.querySelector('output').hidden = this.space.parentElement.hidden;
      this.rows=Array.from({length:4},(_,i)=>{
        const label=document.createElement('label');
        label.innerHTML='<span></span><input type="range"><output></output>';
        const key = i===3 ? 'alpha' : channels[this.space.value][i];
        label.hidden = single ? key!==single : i===3 && this.hasAttribute('no-alpha');
        this.append(label);
        return label.querySelector('input');
      });
      this.value=this.getAttribute('value') || '#3482ff';
      // Preserve the requested channel even when another channel makes the colour achromatic.
      if (this.initialChannels) {
        this.coords=this.initialChannels;
        this.rows.forEach((input,i)=>input.value=this.coords[i]);
        this.draw();
      }
      this.space.onchange=()=>this.reset();
      this.addEventListener('input',e=>{
        const i=this.rows.indexOf(e.target);
        if (i<0) return;
        this.coords[i]=e.target.valueAsNumber;
        this.draw();
        this.onColorChanged?.(this.value);
      });
    }
    get value() {return hex([...this.rgb,this.coords[3]]);}
    set value(value) {
      const parts=rgb(value);
      this.rgb=parts.slice(0,3);
      this.coords=[0,0,0,parts[3]??1];
      this.reset();
    }
    reset() {
      const space=this.space.value;
      const lab = this.compose && rgbToLab(this.rgb);
      const coords = lab && space==='OkLab' ? lab : lab && space==='OkLch' ? T.okLabToOklch(lab) : fromRGB(space,this.rgb);
      this.coords=[...coords,this.coords[3]];
      const limit = this.compose ? .3 : .4;
      this.rows.forEach((input,i)=>{
        const channel=channels[space][i];
        input.previousElementSibling.textContent=channel;
        input.setAttribute('aria-label',channel);
        input.min='ab'.includes(channel)?-limit:0;
        input.max=channel==='H'?360:'ab'.includes(channel)?limit:channel==='C'?.4:1;
        input.step=channel==='H'?.1:.001;
        input.value=this.coords[i];
      });
      this.draw();
    }
    convert(coord) {
      if (this.compose && this.space.value==='OkLab') return T.okLabToRgb(coord);
      if (this.compose && this.space.value==='OkLch') return T.okLabToRgb(T.oklchToOkLab(coord));
      return toRGB(this.space.value,coord).map(clamp);
    }
    draw() {
      this.rgb=this.convert(this.coords);
      this.style.setProperty('--color',this.value);
      this.querySelector('output').value=this.value.toUpperCase();
      this.rows.forEach((input,i)=>{
        if (input.parentElement.hidden) return;
        input.nextElementSibling.value=input.value;
        const stops=Array.from({length:25},(_,j)=>{
          const coord=this.coords.slice();
          coord[i]=Number(input.min)+(input.max-input.min)*j/24;
          return hex(i===3?[...this.rgb,coord[3]]:this.convert(coord));
        });
        input.style.backgroundImage=`linear-gradient(to right,${stops.join(',')})`;
      });
    }
  });
})();
