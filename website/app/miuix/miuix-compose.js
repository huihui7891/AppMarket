// Miuix Web · DOM bindings for Miuix 0.9.5-rc07 · SPDX-License-Identifier: Apache-2.0
(() => {
  'use strict';
  const M = window.Miuix;
  let serial = 0;
  const uid = () => `mx-compose-${++serial}`;
  const px = n => typeof n === 'number' ? `${n}px` : n;
  const value = v => typeof v === 'function' ? v() : v;
  const padding = p => {
    if (typeof p !== 'object') return px(p);
    const v = p.vertical ?? p.height ?? p.all ?? 0, h = p.horizontal ?? p.width ?? p.all ?? 0;
    return [p.top ?? v,p.end ?? h,p.bottom ?? v,p.start ?? h].map(px).join(' ');
  };
  function append(parent, ...children) {
    for (let child of children) {
      child = value(child);
      if (Array.isArray(child)) append(parent,...child);
      else if (child != null && typeof child !== 'boolean') parent.append(child);
    }
    return parent;
  }
  function element(tag, classes, ...children) {
    const el = document.createElement(tag);
    if (classes) el.className = classes;
    if (tag === 'button') el.type = 'button';
    return append(el,...children);
  }
  const span = (classes,...children) => element('span',classes,...children);
  const div = (classes,...children) => element('div',classes,...children);
  function attr(el, name, v) {
    if (v != null) el.setAttribute(name,v);
  }
  function css(el, name, v) {
    if (v != null && !(name.startsWith('--') && String(v).startsWith(`var(${name},`))) el.style.setProperty(name,v);
  }
  function configure(el, p) {
    attr(el,'id',p.id);
    attr(el,'aria-label',p.contentDescription ?? p.onClickLabel);
    if (p.enabled === false) {
      if ('disabled' in el) el.disabled = true;
      else { el.inert = true; attr(el,'aria-disabled',true); }
    }
    if (p.visible === false) el.hidden = true;
    if (p.holdDownState) el.dataset.hold = '';
    for (const key of ['minWidth','minHeight','maxWidth','maxHeight','width','height']) {
      if (p[key] != null) el.style[key] = px(p[key]);
    }
    if (p.size != null) {
      el.style.width = el.style.height = px(p.size);
      if (el.matches('.mx-fab,.mx-icon-btn')) el.style.minWidth = el.style.minHeight = px(p.size);
    }
    if (p.cornerRadius != null) el.style.borderRadius = px(p.cornerRadius);
    if (p.shape) {
      if (p.shape.logical) {
        const corners = ['borderStartStartRadius','borderStartEndRadius','borderEndEndRadius','borderEndStartRadius'];
        corners.forEach((key,i) => el.style[key] = p.shape.logical[i]);
      } else el.style.borderRadius = p.shape.radius;
      if (p.shape.squircle) el.classList.add('mx-squircle');
    }
    if (p.insideMargin != null) el.style.padding = padding(p.insideMargin);
    if (p.outSidePadding != null) el.style.margin = padding(p.outSidePadding);
    if (p.shading === false) el.dataset.shading = 'off';
    css(el,'--mx-surface-alpha',p.surfaceAlpha ?? p.alpha);
    if (p.onClick && p.enabled !== false) el.addEventListener('click',p.onClick);
    if (p.onLongPress && p.enabled !== false) {
      el.dataset.longpress = '';
      el.addEventListener('longpress',p.onLongPress);
    }
    if (p.pressFeedbackType) el.dataset.press = p.pressFeedbackType.toLowerCase();
    if (p.material) el.dataset.material = p.material;
    if (typeof p.style === 'string' && el.matches('.mx-glass,.mx-panel,.mx-menu,.mx-nav,.mx-tabs')) el.dataset.glass = p.style;
    if (p.shadow) el.dataset.shadow = p.shadow.toLowerCase();
    css(el,'--mx-stroke',px(p.stroke));
    if (p.className) el.classList.add(...p.className.split(/\s+/));
    if (typeof p.surface === 'function') p.surface(el);
    if (typeof p.modifier === 'function') p.modifier(el);
    else Object.assign(el.style,p.modifier);
    return el;
  }
  function mount(parent, ...content) {
    append(parent,...content);
    M.init(parent);
    for (const el of parent.querySelectorAll('[data-mx-show]')) {
      delete el.dataset.mxShow;
      if (el.matches('.mx-window')) el.show();
      else if (el.matches('dialog')) el.showModal();
      else if (el.matches('[popover]')) el.showPopover();
      else el.openPopup();
    }
    return parent;
  }
  const enumeration = names => Object.fromEntries(names.split(' ').map(key => [key,key]));
  const location = enumeration('Start End');
  const named = data => Object.fromEntries(Object.keys(data).map(k => [k,k]));
  const forTheme = (isDark,light,dark) => isDark ? dark : light;
  const material = type => dark => type+(dark ? 'Dark' : 'Light');
  let icons, symbols;
  const MiuixIcons = {get Symbol() {
    if (symbols !== M.symbols) { symbols = M.symbols; icons = named(symbols); }
    return icons;
  }};
  Object.assign(M,{mount, CheckboxLocation:location, RadioButtonLocation:location,
    GlassDialogButtonRole:enumeration('Normal Primary Destructive'),
    NavigationBarDisplayMode:enumeration('IconAndText IconOnly IconWithSelectedLabel'),
    ColorSpace:enumeration('HSV OKHSV OKLAB OKLCH'),
    ColorSchemeMode:enumeration('System Light Dark MonetSystem MonetLight MonetDark'),
    PressFeedbackType:enumeration('None Sink Tilt'), FabPosition:enumeration('Start Center End EndOverlay'),
    ToolbarPosition:enumeration('TopStart CenterStart BottomStart TopEnd CenterEnd BottomEnd TopCenter BottomCenter'),
    MiuixIcons,GlassShadows:{...enumeration('Low Regular High Float'),ExtraHigh:'extra-high'},
    getRoundedCorner:() => parseFloat(getComputedStyle(document.documentElement).borderRadius) || 0
  });
  Object.defineProperties(M,{
    GlassStyles:{get:() => ({...named(M.glassPresets.styles),forTheme})},
    GlassMaterials:{get:() => ({...named(M.glassPresets.materials),forTheme,puredThinGlass:material('PuredThinGlass'),
      popupViewGlass:material('PopupViewGlass'),dialogGlass:material('DialogGlass'),actionBarMask:material('ActionBarMask')})}
  });

  // Theme roles from Colors.kt, in CSS RRGGBBAA order.
  const roles = {
    primary: ['#3482ff','#277af7'],
    onPrimary: ['#ffffff','#ffffff'],
    primaryVariant: ['#3482ff','#0073dd'],
    onPrimaryVariant: ['#aecdff','#99c7f1'],
    error: ['#e94634','#f12522'],
    onError: ['#ffffff','#ffffff'],
    errorContainer: ['#fdf6f4','#2e0603'],
    onErrorContainer: ['#410002','#ffdad6'],
    disabledPrimary: ['#c2d9ff','#253e64'],
    disabledOnPrimary: ['#f3f8ff','#677993'],
    disabledPrimaryButton: ['#c2d9ff','#253e64'],
    disabledOnPrimaryButton: ['#ffffff','#677893'],
    disabledPrimarySlider: ['#b8cff5','#44587c'],
    primaryContainer: ['#5d9bff','#338fe4'],
    onPrimaryContainer: ['#ffffff','#ffffff'],
    secondary: ['#e6e6e6','#505050'],
    onSecondary: ['#ffffff','#ffffff'],
    secondaryVariant: ['#f0f0f0','#434343'],
    onSecondaryVariant: ['#303030','#d9d9d9'],
    disabledSecondary: ['#f0f0f0','#3f3f3f'],
    disabledOnSecondary: ['#fcfcfc','#797979'],
    disabledSecondaryVariant: ['#f2f2f2','#404040'],
    disabledOnSecondaryVariant: ['#b2b2b2','#707170'],
    secondaryContainer: ['#f0f0f0','#434343'],
    onSecondaryContainer: ['#a9a9a9','#7c7c7c'],
    secondaryContainerVariant: ['#f0f0f0','#4f4f4f'],
    onSecondaryContainerVariant: ['#a8a8a8','#959595'],
    tertiaryContainer: ['#eaf2ff','#2b3b54'],
    onTertiaryContainer: ['#3482ff','#4788ff'],
    tertiaryContainerVariant: ['#eaf2ff','#505050'],
    background: ['#ffffff','#242424'],
    onBackground: ['#000000','#ffffffe6'],
    onBackgroundVariant: ['#8c93b0','#787e96'],
    surface: ['#f7f7f7','#000000'],
    onSurface: ['#000000','#f2f2f2'],
    surfaceVariant: ['#ffffff','#242424'],
    onSurfaceSecondary: ['#000000cc','#ffffffcc'],
    onSurfaceVariantSummary: ['#00000099','#ffffff80'],
    onSurfaceVariantActions: ['#00000066','#ffffff66'],
    disabledOnSurface: ['#b2b2b2','#666666'],
    surfaceContainer: ['#ffffff','#242424'],
    onSurfaceContainer: ['#000000','#ffffffe6'],
    onSurfaceContainerVariant: ['#959595','#737373'],
    surfaceContainerHigh: ['#f0f0f0','#292929'],
    onSurfaceContainerHigh: ['#a2a2a2','#666666'],
    surfaceContainerHighest: ['#e8e8e8','#2d2d2d'],
    onSurfaceContainerHighest: ['#000000','#e9e9e9'],
    outline: ['#d9d9d9','#404040'],
    dividerLine: ['#e0e0e0','#393939'],
    windowDimming: ['#0000004d','#00000099'],
    sliderKeyPoint: ['#a3b3cd4d','#7a8aa64d'],
    sliderKeyPointForeground: ['#6eb5ff','#5daaff'],
    sliderBackground: ['#0000000f','#ffffff26'],
  };
  const tokens = {background:'card',onBackground:'text',onBackgroundVariant:'subtitle',
    secondaryVariant:'muted',onSecondaryVariant:'on-muted',disabledOnSecondaryVariant:'disabled-text',
    onSurfaceVariantSummary:'summary',onSurfaceVariantActions:'hint',onSurfaceContainerVariant:'menu-summary',
    tertiaryContainer:'tint',onTertiaryContainer:'selected',disabledPrimarySlider:'disabled-slider',
    dividerLine:'line',windowDimming:'dim',sliderBackground:'track',sliderKeyPoint:'point',sliderKeyPointForeground:'point-active'};
  const token = k => '--mx-' + (tokens[k] || k.replace(/[A-Z]/g,c => '-'+c.toLowerCase()));
  const scheme = (index,p) => Object.assign(Object.fromEntries(Object.entries(roles).map(([k,pair]) => [k,pair[index]])),p);
  const lightColorScheme = p => scheme(0,p), darkColorScheme = p => scheme(1,p);
  const styles = {main:17,paragraph:17,body1:16,body2:14,button:17,footnote1:13,footnote2:11,headline1:17,headline2:16,subtitle:14,title1:32,title2:24,title3:20,title4:18};
  function defaultTextStyles(p) {
    const result = Object.fromEntries(Object.entries(styles).map(([k,size]) => [k,{fontSize:px(size)}]));
    result.subtitle.fontWeight = 700;
    result.paragraph.lineHeight = '1.2';
    return Object.assign(result,p);
  }
  class ThemeController {
    constructor({colorSchemeMode='System',lightColors=lightColorScheme(),darkColors=darkColorScheme(),keyColor,isDark}={}) {
      Object.assign(this,{lightColors,darkColors,keyColor,isDark});
      this.colorSchemeMode = colorSchemeMode;
    }
    get theme() {
      if (this.mode.endsWith('System')) return this.isDark == null ? 'auto' : this.isDark ? 'dark' : 'light';
      return this.mode.endsWith('Dark') ? 'dark' : 'light';
    }
    currentColors() {
      if (this.mode.startsWith('Monet') && this.keyColor) return MiuixTheme.colorScheme;
      const dark = this.theme === 'auto' ? matchMedia('(prefers-color-scheme: dark)').matches : this.theme === 'dark';
      return dark ? this.darkColors : this.lightColors;
    }
    get colorSchemeMode() { return this.mode; }
    set colorSchemeMode(mode) {
      this.mode = mode;
      if (this.root) this.apply(this.root);
    }
    apply(root) {
      this.root = root;
      M.setTheme(this.theme,root);
      for (const [k,[light,dark]] of Object.entries(roles)) {
        const l = this.lightColors?.[k] ?? light, d = this.darkColors?.[k] ?? dark;
        // Keep the CSS defaults (including seed overrides) for unchanged roles.
        if (l !== light || d !== dark || !getCssRole(k)) css(root,token(k),`light-dark(${l},${d})`);
      }
      if (this.keyColor) M.setSeed(this.mode.startsWith('Monet') ? this.keyColor : null,root);
    }
  }
  const getCssRole = k => k in tokens || ['primary','secondary','error','surface','disabledPrimary','disabledSecondary','disabledOnPrimary','disabledOnSecondary'].includes(k);
  function MiuixTheme(p={}) {
    const root = configure(div('miuix'),p);
    const controller = p.controller ?? new ThemeController(p);
    controller.apply(root);
    if (p.colors) {
      const dark = p.colors.surface === roles.surface[1];
      M.setTheme(dark ? 'dark' : 'light',root);
      for (const [key,color] of Object.entries(p.colors)) css(root,token(key),color);
    }
    return append(root,typeof p.content === 'function' ? p.content({colorScheme:MiuixTheme.colorScheme,textStyles:p.textStyles ?? MiuixTheme.textStyles}) : p.content);
  }
  MiuixTheme.colorScheme = Object.fromEntries(Object.keys(roles).map(k => [k,`var(${token(k)},light-dark(${roles[k]}))`]));
  MiuixTheme.textStyles = defaultTextStyles();
  Object.assign(M,{MiuixTheme,lightColorScheme,darkColorScheme,defaultTextStyles,ThemeController});

  M.BgEffectBackground = ({dynamicBackground=false,effectBackground=true,isFullSize=false,alpha=1,bgModifier,content,...p}={}) => {
    const el = element('mx-bg-effect');
    el.dynamicBackground = dynamicBackground;
    el.effectBackground = effectBackground;
    el.isFullSize = isFullSize;
    el.alpha = alpha;
    if (bgModifier) configure(el.canvas,{modifier:bgModifier});
    return configure(append(el,content),p);
  };

  function textStyle(el,p) {
    Object.assign(el.style,p.style,p.textStyle);
    for (const k of ['fontWeight','fontFamily','fontStyle','textAlign','textDecoration','color']) if (p[k] != null) el.style[k] = p[k];
    for (const k of ['fontSize','lineHeight','letterSpacing']) if (p[k] != null) el.style[k] = px(p[k]);
    if (p.softWrap === false) el.style.whiteSpace = 'nowrap';
    if (p.maxLines) Object.assign(el.style,{display:'-webkit-box',webkitBoxOrient:'vertical',webkitLineClamp:p.maxLines,overflow:'hidden'});
    return el;
  }
  function Text(p) {
    if (typeof p !== 'object') return span('',p);
    return configure(textStyle(span('',p.text),p),p);
  }
  function Icon(p) {
    if (typeof p === 'string') p = {imageVector:p};
    const el = element(p.bitmap ? 'img' : 'mx-symbol',p.bitmap ? 'mx-icon' : '');
    if (p.bitmap) { el.src = p.bitmap; el.alt = p.contentDescription || ''; }
    else {
      attr(el,'name',p.imageVector ?? p.name);
      attr(el,'weight',p.weight);
      attr(el,p.contentDescription ? 'role' : 'aria-hidden',p.contentDescription ? 'img' : true);
      css(el,'font-size',px(p.size));
    }
    css(el,'color',p.tint);
    return configure(el,p);
  }
  const icon = i => typeof i === 'string' ? Icon(i) : value(i);
  function box(p,classes,button=false) {
    const el = element(button || p.onClick || p.onLongPress ? 'button' : 'div',classes,p.content ?? p.text);
    const c = p.colors || {};
    const disabled = p.enabled === false;
    css(el,'background-color',(disabled ? c.disabledColor : c.color) ?? c.backgroundColor ?? p.backgroundColor ?? p.containerColor ?? p.color ?? p.fill);
    css(el,'color',(disabled ? c.disabledContentColor ?? c.disabledTextColor : c.contentColor ?? c.textColor) ?? p.contentColor);
    Object.assign(el.style,p.textStyle);
    if (p.border) el.style.border = p.border;
    return configure(el,p);
  }
  function divider(p,vertical) {
    const el = element('hr','mx-divider'+(vertical ? ' mx-vertical' : ''));
    css(el,'border-color',p.color);
    css(el,vertical ? 'border-inline-start-width' : 'border-top-width',px(p.thickness));
    return configure(el,p);
  }
  const primaryColors = p => ({color:'var(--mx-primary)',contentColor:'var(--mx-on-primary,white)',disabledColor:'var(--mx-disabled-primary-button,var(--mx-disabled-primary))',disabledContentColor:'var(--mx-disabled-on-primary-button,white)',...p});
  const colors = (p={}) => ({...p});
  const ButtonDefaults = {MinWidth:58,MinHeight:40,CornerRadius:16,InsideMargin:{horizontal:16,vertical:13},
    buttonColors:colors,textButtonColors:colors,buttonColorsPrimary:primaryColors,
    textButtonColorsPrimary:p => ({...primaryColors(),contentColor:undefined,textColor:'var(--mx-on-primary,white)',...p})};
  const motionSpring = (damping,response) => Object.freeze({type:'spring',damping,response});
  const motionTween = (duration,easing='linear',delay=0) => Object.freeze({type:'tween',duration,delay,easing});
  const GlassMotion = {
    springOf:motionSpring,tween:motionTween,
    popupProgressSpring:spec => ({...spec,visibilityThreshold:.0015}),
    navIndicator:() => motionSpring(.7,.4),navIndicatorTrail:() => motionSpring(.75,.5),navDragFollow:() => motionSpring(1,.15),
    edgeSpring:leading => leading ? GlassMotion.navIndicator() : GlassMotion.navIndicatorTrail(),
    navPressEnter:() => motionSpring(1,.2),navPressExit:() => motionSpring(.95,.35),popupPressExit:() => motionSpring(1,.15),
    navShowHide:() => motionSpring(1,.3),navigationBarScale:() => motionSpring(1,.3),default:() => motionSpring(.95,.35),
    secondaryPopup:expanding => motionSpring(.95,expanding ? .35 : .2),secondaryPopupMask:expanding => motionSpring(.95,expanding ? .35 : .2),
    barExpand:() => motionSpring(1,.3),barCollapse:() => motionSpring(1,.15),barTrack:() => motionSpring(1,.6),
    headerBandFade:() => motionTween(100),topBarButtonFloat:() => motionTween(350),
    popupEnter:() => motionSpring(.8,.28),popupExit:() => motionSpring(.95,.2),dialogEnter:() => motionSpring(.95,.35),dialogExit:() => motionSpring(.95,.15),
    pressDown:() => motionSpring(.99,.15),pressUp:() => motionSpring(.99,.3),scaleIn:() => motionSpring(.6,.35),scaleOut:() => motionSpring(.75,.2),
    navContent:() => motionTween(150,'cubic-bezier(.33,0,.67,1)'),navContentFloat:() => motionTween(150,'cubic-bezier(.33,0,.67,1)'),
    fadeIn:() => motionTween(80),fadeOut:() => motionTween(150),popupMorph:() => motionSpring(.82,.33),
    popupMorphFade:entering => motionTween(entering ? 200 : 150),popupMorphBlur:() => motionTween(200),
    transformBounds:entering => motionSpring(.8,entering ? .4 : .28),transformCenter:entering => motionSpring(.8,entering ? .25 : .4),
    transformIconMaterial:entering => motionTween(80,'linear',entering ? 0 : 50),transformContentMaterial:entering => motionTween(80,'linear',entering ? 50 : 0),
    arcBounds:entering => motionSpring(.8,entering ? .35 : .22),arcPosition:entering => motionSpring(.8,entering ? .22 : .35),
    arcFade:entering => motionTween(entering ? 50 : 200),arcBlur:entering => entering ? {type:'snap'} : motionTween(200),
    actionBarFade:() => motionTween(150),actionBarSlide:() => motionSpring(.82,.3)
  };
  Object.assign(GlassMotion,{TRANSFORM_MATERIAL_MS:80,TRANSFORM_MATERIAL_DELAY_MS:50,TRANSFORM_BLUR_PX:50,
    TRANSFORM_VISIBILITY_THRESHOLD:.0015,POPUP_START_WIDTH:.15,POPUP_START_RATIO:.2,POPUP_START_CORNER_DP:4,POPUP_MORPH_BLUR_PX:40,
    ARC_START_WIDTH:.69,ARC_START_RATIO:.2,ARC_EXIT_BLUR_DP:30,ARC_VISIBLE_FRACTION:.1,POPUP_ENTER_SCALE:.2,POPUP_EXIT_SCALE:.5,
    PRESS_SCALE_MIN:.9,PRESS_INSET_DP:10,ACTION_BAR_OFFSET_DP:15,NAV_HIDE_SCALE:.6,NAV_HIDE_BLUR_DP:18,NAV_SHOW_DELAY_MS:100,
    POPUP_MASK_MIN_VISIBLE_CHANGE:1/256});
  const role = MiuixTheme.colorScheme;
  const componentColor = color => p => ({color,disabledColor:role.disabledOnSecondaryVariant,...p});
  const fieldDefaults = {CornerRadius:16,InsideMargin:{width:16,height:16},textFieldColors:colors};
  Object.assign(M,{
    GlassMotion,
    ArrowPreferenceDefaults:{endActionColors:p => ({color:role.onSurfaceVariantActions,disabledColor:role.disabledOnSecondaryVariant,...p})},
    BottomSheetDefaults:{cornerRadius:28,maxWidth:640,outsideMargin:{width:0,height:0},insideMargin:{width:24,height:0},backgroundColor:() => role.surfaceContainerHigh,dragHandleColor:() => `color-mix(in srgb, ${role.onSurfaceVariantSummary} 20%, transparent)`},
    BreadcrumbBarDefaults:{InsideMargin:{horizontal:12,vertical:8},ItemHeight:32,ItemHorizontalPadding:10,ItemMaxWidth:160,breadcrumbBarColors:colors},
    CascadingPopupDefaults:{PrimaryShrunkScale:.95,arrowRotation:direction => String(direction).toLowerCase() === 'rtl' ? 90 : -90,expandSpring:(expanding=true) => GlassMotion.springOf(expanding?.99:.95,expanding?.45:.2),arrowSpring:(expanding=true) => GlassMotion.springOf(.95,expanding?.2:.3)},
    DialogDefaults:{titleColor:() => role.onBackground,summaryColor:() => role.onSurfaceSecondary,backgroundColor:() => role.surfaceContainerHigh,outsideMargin:{width:0,height:0}},
    FloatingToolbarDefaults:{CornerRadius:50,OutSidePadding:{horizontal:12,vertical:8},defaultColor:() => role.surfaceContainer},
    ListPopupDefaults:{MinWidth:200,MinPopupHeight:50,FractionAnimationSpec:GlassMotion.springOf(.82,.32),AlphaEnterAnimationSpec:GlassMotion.tween(200),AlphaExitAnimationSpec:GlassMotion.tween(150),DimEnterAnimationSpec:GlassMotion.tween(300),DimExitAnimationSpec:GlassMotion.tween(150),ResetAnimationSpec:GlassMotion.springOf(.82,.32)},
    PullToRefreshDefaults:{color:'gray',circleSize:20,refreshTexts:['Pull down to refresh','Release to refresh','Refreshing...','Refreshed successfully'],refreshTextStyle:{fontSize:'14px',fontWeight:'700'}},
    TopAppBarDefaults:{TitlePadding:26,TitleControlSpacing:12,NavigationIconPadding:16,ActionIconPadding:16,CollapsedHeight:52,SmallTopAppBarCenterHeight:50,LargeTitleBottomPadding:4,SubtitleBottomPadding:8},
    SquircleDefaults:{Extension:1.1,ExtensionMin:1,ExtensionMax:1.2},
    BasicComponentDefaults:{InsideMargin:16,titleColor:componentColor(role.onBackground),summaryColor:componentColor(role.onSurfaceVariantSummary)},
    BadgeDefaults:{Size:6,LargeSize:16},SearchBarDefaults:{InsideMargin:{width:12,height:0},InputFieldMinHeight:45,InputFieldFontSize:17},
    SurfaceDefaults:{Shape:GlassShape(0),ShadowElevation:0},
    NavigationBarDefaults:{ItemHeight:56,IconSize:26,LabelFontSize:12,navigationBarItemColors:colors},
    FloatingNavigationBarDefaults:{ItemSpacing:12,IconSize:28},
    NavigationRailDefaults:{MinWidth:80,IconSize:28,ItemVerticalPadding:12,LabelFontSize:12,ExpandedLabelFontSize:16},
    SmallTitleDefaults:{InsideMargin:{horizontal:28,vertical:8}},DividerDefaults:{Thickness:.75},
    CardDefaults:{CornerRadius:16,InsideMargin:0,defaultColors:p => ({color:role.surfaceContainer,contentColor:role.onSurfaceContainer,...p})},
    GlassCardDefaults:{CornerRadius:20,InsideMargin:0,colors},
    IconButtonDefaults:{MinWidth:40,MinHeight:40,CornerRadius:40},FloatingActionButtonDefaults:{MinWidth:60,MinHeight:60},
    GlassFloatingActionButtonDefaults:{Size:56},GlassFloatingToolbarDefaults:{CornerRadius:50},
    RadioButtonPreferenceDefaults:{radioButtonPreferenceColors:colors},
    SwitchDefaults:{switchColors:colors},CheckboxDefaults:{checkboxColors:colors},RadioButtonDefaults:{radioButtonColors:colors},
    SliderDefaults:{MinHeight:28,sliderColors:colors},NumberPickerDefaults:{ItemHeight:42,colors},
    TextFieldDefaults:fieldDefaults,GlassTextFieldDefaults:fieldDefaults,
    ProgressIndicatorDefaults:{DefaultLinearProgressIndicatorHeight:6,DefaultCircularProgressIndicatorStrokeWidth:4,
      DefaultCircularProgressIndicatorSize:30,DefaultInfiniteProgressIndicatorStrokeWidth:2,
      DefaultInfiniteProgressIndicatorOrbitingDotSize:2,DefaultInfiniteProgressIndicatorSize:20,progressIndicatorColors:colors},
    TabRowDefaults:{TabRowHeight:42,TabRowWithContourHeight:45,TabRowCornerRadius:12,TabRowWithContourCornerRadius:8,
      TabRowMinWidth:76,TabRowWithContourMinWidth:62,TabRowMaxWidth:98,TabRowWithContourMaxWidth:84,tabRowColors:colors},
    GlassTabRowDefaults:{Height:40,NeutralHeight:35,TabGap:12,TabPaddingHorizontal:16,TabPaddingVertical:6,MinTabWidth:76,primaryColors:colors,neutralColors:() => ({neutral:true})},
    GlassSegmentedTabRowDefaults:{Height:40,TrackPadding:3,TabGap:8,TabPaddingHorizontal:16,shape:height => ({radius:(height ?? 40)/2})},GlassTopAppBarDefaults:{ButtonSize:44,HorizontalPadding:12,TitleBlurRadius:8,
      ProgressiveBlurRadius:20,ProgressiveBlurOverhang:18,RampStart:0,RampDistance:32,BandOverhang:10},
    GlassNavigationBarDefaults:{Height:54,IconSize:25,LabelSize:11,LargeLabelSize:16,ActionSpacing:12,MaxWidth:344,MaxItemWidth:82,
      ContentPaddingVertical:6,ContentPaddingHorizontal:8,LabelSpacing:0,IndicatorPaddingVertical:3,IndicatorOverhang:5,PressedAlpha:.6},
    GlassNavigationRailDefaults:{ExpandedWidth:250,Margin:12,CollapsedHeight:44,CollapsedTop:4,MinTopInset:8,ExpandContentDescription:'Expand navigation rail',CollapseContentDescription:'Collapse navigation rail'},
    GlassSearchOverlayDefaults:{BarHeight:44,HorizontalPadding:12,VerticalPadding:4,ProgressiveBlurOverhang:18},
    GlassDropdownDefaults:{CornerRadius:24,StartCornerRadius:4},DropdownDefaults:{dropdownColors:colors,dialogDropdownColors:colors},
    SpinnerDefaults:{spinnerColors:colors,dialogSpinnerColors:colors},
    GlassPopupDefaults:{MinWidth:200,MaxWidth:288,MaxHeight:416,SafeMargin:12,ContentPaddingVertical:8,CornerRadius:24,
      DropdownCornerRadius:24,ItemMinHeight:44,ItemPaddingHorizontal:20,ItemPaddingVertical:10,ItemIconSize:24,ItemIconGap:8,
      DividerPaddingHorizontal:20,DividerPaddingVertical:7.75,DividerThickness:.5,ItemTickSize:16,ItemArrowSize:32,ItemPressInset:7,ItemPressRadius:15},
    GlassPopupSizing:p => ({minWidth:200,maxWidth:288,maxHeight:416,safeMargin:12,...p}),
    GlassPopupVisuals:p => ({...p}),GlassDialogDefaults:{ScrimColor:'#00000033'},
    GlassDialogButtonDefaults:{CornerRadius:16,MinWidth:0,MinHeight:50,InsideMargin:{horizontal:24},
      buttonColors:role => role === 'Primary' ? primaryColors() : role === 'Destructive' ? {contentColor:'var(--mx-error)'} : {}},
    GlassBottomSheetDefaults:{ScrimColor:'#00000033',InsideMargin:{width:12,height:0},ButtonSize:44,ProgressiveBlurRadius:20,ProgressiveBlurOverhang:18}
  });
  Object.assign(M,{Text,Icon,ButtonDefaults,
    SmallTitle:p => configure(textStyle(element('h2','mx-subtitle',p.text),{color:p.textColor}),p),
    HorizontalDivider:(p={}) => divider(p,false), VerticalDivider:(p={}) => divider(p,true),
    Surface:p => box(p,'mx-surface'),Card:p => box(p,'mx-card'),GlassCard:p => box(p,'mx-card mx-glass'),
    Button:p => box(p,'mx-btn',true),TextButton:p => box(p,'mx-btn',true),
    Badge:(p={}) => box(p,'mx-badge'),BadgedBox:p => configure(span('mx-badged',p.content,p.badge),p),
    GlassDialogButton:p => box(p,'mx-dialog-btn'+({Primary:' mx-primary',Destructive:' mx-danger'}[p.role] || ''),true),
    GlassDefaults:{CornerRadius:24,Extension:1.1,SourceDensity:3,NoiseCoefficient:.0045},
    BlurDefaults:{BlurRadius:20,MaxBlurRadius:100,NoiseCoefficient:.0045,ProgressiveNoiseCoefficient:0,
      blurColors:(p={}) => ({blendColors:[],brightness:0,contrast:1,saturation:1,...p})},
    rememberLayerBackdrop:() => ({}),
    glassSurface:(p={}) => glassSurface({...p.visuals,cornerRadius:p.cornerRadius}),
    glassDialogSurface:glassSurface,glassBottomSheetSurface:glassSurface
  });
  for (const [name,cls] of Object.entries({IconButton:'mx-icon-btn',FloatingActionButton:'mx-fab',FloatingToolbar:'mx-tools'})) {
    for (const prefix of ['','Glass']) M[prefix+name] = p => {
      if (prefix && name === 'IconButton') p = {size:44,...p};
      return box(p,cls+(prefix ? ' mx-glass' : ''),name !== 'FloatingToolbar');
    };
  }

  function row(p,control,first=false,classes='') {
    const label = control?.matches('input:not([type=range]):not([inert])');
    const clickable = (p.onClick && !control) || classes;
    const tag = label ? 'label' : clickable ? 'button' : 'div';
    const el = element(tag,'mx-row'+classes);
    if (first) append(el,control);
    append(el,p.startAction);
    if (p.title != null || p.summary != null || p.content != null) {
      const title = span('mx-grow',p.content ?? p.title);
      const color = c => typeof c === 'string' ? c : p.enabled === false ? c?.disabledColor : c?.color;
      css(title,'color',color(p.titleColor));
      if (p.summary != null) {
        const summary = span('mx-summary',p.summary);
        css(summary,'color',color(p.summaryColor));
        title.append(summary);
      }
      if (control?.type === 'radio' && p.colors) {
        const prop = p.enabled === false ? 'disabledColor' : 'color';
        for (const key of ['title','summary']) {
          css(el,'--mx-radio-'+key,p.colors[key+'Color']?.[prop]);
          css(el,'--mx-radio-selected-'+key,p.colors[key === 'title' ? 'selectedTitleColor' : 'selectedSummaryColor']?.[prop]);
        }
      }
      el.append(title);
    }
    append(el,p.endActions);
    if (!first) append(el,control);
    if (p.bottomAction != null) el.append(div('mx-row-bottom',p.bottomAction));
    attr(el,'role',p.role);
    return configure(el,p);
  }
  function toggle(p,type) {
    const radio = type === 'radio';
    const el = element('input','mx-'+type);
    el.type = radio ? 'radio' : 'checkbox';
    if (type === 'switch') el.setAttribute('role','switch');
    el.defaultChecked = radio ? !!p.selected : p.checked ?? p.state === 'On';
    el.indeterminate = p.state === 'Indeterminate';
    attr(el,'name',p.name);
    attr(el,'value',p.value);
    if (!(radio || p.state != null ? p.onClick : p.onCheckedChange)) {
      el.inert = true;
      el.addEventListener('click',e => e.preventDefault());
    }
    if (p.onCheckedChange) el.addEventListener('change',() => p.onCheckedChange(el.checked));
    const c = p.colors || {};
    css(el,'--mx-primary',c.checkedTrackColor ?? c.checkedBackgroundColor ?? c.selectedColor);
    css(el,'--mx-secondary',c.uncheckedTrackColor ?? c.uncheckedBackgroundColor);
    css(el,'--mx-disabled-primary',c.disabledCheckedTrackColor ?? c.disabledCheckedBackgroundColor ?? c.disabledSelectedColor);
    css(el,'--mx-disabled-secondary',c.disabledUncheckedTrackColor ?? c.disabledUncheckedBackgroundColor);
    css(el,'--mx-switch-on',c.checkedThumbColor ?? c.checkedForegroundColor);
    css(el,'--mx-switch-off',c.uncheckedThumbColor);
    css(el,'--mx-disabled-on-primary',c.disabledCheckedThumbColor ?? c.disabledCheckedForegroundColor);
    css(el,'--mx-disabled-on-secondary',c.disabledUncheckedThumbColor);
    return configure(el,p);
  }
  M.BasicComponent = p => row(p);
  M.ArrowPreference = p => row(p,null,false,' mx-arrow');
  for (const [name,type] of Object.entries({Switch:'switch',Checkbox:'check',RadioButton:'radio'})) {
    const key = name[0].toLowerCase()+name.slice(1);
    M[name] = p => toggle(p,type);
    M[name+'Preference'] = p => {
      const {id,modifier,className,onClick,...input} = p;
      const control = toggle({...input,colors:p[key+'Colors'],onClick},type);
      return row({...p,onClick:null},control,type !== 'switch' && p[key+'Location'] !== 'End');
    };
  }

  function slider(p,range=false,vertical=false) {
    const {steps=0,valueRange:[min,max]=[0,1],colors:c={}} = p;
    if (!(min < max) || !Number.isInteger(steps) || steps < 0) throw RangeError('Expected min < max and nonnegative integer steps');
    const interval = (max-min)/(steps+1);
    const inputs = (range ? p.value : [p.value]).map((n,i) => {
      const input = element('input','mx-slider'+(vertical ? ' mx-vertical' : ''));
      input.type = 'range';
      input.min = min;
      input.max = max;
      input.step = steps ? interval : 'any';
      input.defaultValue = n;
      input.disabled = p.enabled === false;
      attr(input,'id',Array.isArray(p.inputId) ? p.inputId[i] : p.inputId);
      attr(input,'name',Array.isArray(p.name) ? p.name[i] : p.name);
      if (p.title || p.contentDescription) attr(input,'aria-label',(p.contentDescription ?? p.title)+(range ? (i ? ' max' : ' min') : ''));
      return input;
    });
    if (range && inputs[0].valueAsNumber > inputs[1].valueAsNumber) inputs[0].defaultValue = inputs[1].value;
    const track = range ? div('mx-dual',inputs) : inputs[0];
    const size = vertical ? p.width : p.height;
    if (size != null) {
      track.dataset.mxThumbSize = size;
      css(track,'--mx-thumb-size',px(size));
    }
    if (p.reverseDirection) {
      if (vertical) {
        track.style.direction = 'ltr';
        css(track,'--mx-bar-direction','bottom');
      }
      else track.classList.add('mx-reverse');
    }
    const points = p.keyPoints ?? (p.showKeyPoints ? Array.from({length:steps},(_,i) => min+(i+1)*interval) : []);
    if (points.length) {
      track.dataset.mxPoints = points.join(',');
      if (!p.showKeyPoints) track.dataset.mxHidePoints = '';
    }
    if (p.magnetThreshold != null) track.dataset.mxMagnet = p.magnetThreshold;
    for (const el of new Set([track,...inputs])) {
      css(el,'--mx-bar-color',p.enabled === false ? c.disabledForegroundColor : c.foregroundColor);
      css(el,'--mx-bar-track',p.enabled === false ? c.disabledBackgroundColor : c.backgroundColor);
      css(el,'--mx-bar-thumb',p.enabled === false ? c.disabledThumbColor : c.thumbColor);
      css(el,'--mx-point',c.keyPointColor);
      css(el,'--mx-point-active',c.keyPointForegroundColor);
    }
    const current = () => range ? inputs.map(i => i.valueAsNumber) : track.valueAsNumber;
    const formatValue = n => typeof p.valueText === 'function' ? p.valueText(n) : n;
    if (p.output) p.output.value = formatValue(current());
    track.addEventListener('input',() => {
      const n = current();
      if (p.output) p.output.value = formatValue(n);
      p.onValueChange?.(n);
    });
    if (p.onValueChangeFinished) track.addEventListener('change',() => p.onValueChangeFinished());
    return configure(track,p);
  }
  function sliderRow(p,range) {
    const {onClick,valueText,sliderHeight,sliderColors,modifier,id,className,...props} = p;
    const dynamic = typeof valueText === 'function';
    const output = valueText == null ? null : element('output','',dynamic ? null : valueText);
    const control = slider({...props,height:sliderHeight,colors:sliderColors,output:dynamic && output,valueText},range);
    const el = row({...p,onClick:null,endActions:[output,p.endActions]},control);
    if (onClick) {
      el.classList.add('mx-arrow');
      if (p.enabled !== false) {
        el.tabIndex = 0;
        attr(el,'role','button');
        el.addEventListener('click',e => { if (!control.contains(e.target)) onClick(e); });
        el.addEventListener('keydown',e => {
          if (e.target !== el || !['Enter',' '].includes(e.key)) return;
          e.preventDefault();
          if (!e.repeat) el.click();
        });
      }
    }
    return el;
  }
  function NumberPicker(p) {
    const el = element('mx-wheel');
    const [min,max] = p.range ?? [0,10];
    attr(el,'min',min); attr(el,'max',max); attr(el,'value',p.value);
    attr(el,'rows',p.visibleItemCount); attr(el,'item-height',p.itemHeight);
    el.toggleAttribute('wrap',!!p.wrapAround);
    el.toggleAttribute('disabled',p.enabled === false);
    el.label = p.label;
    const c = p.colors ?? {};
    css(el,'--mx-text',p.enabled === false ? c.disabledSelectedTextColor : c.selectedTextColor);
    css(el,'color',p.enabled === false ? c.disabledUnselectedTextColor : c.unselectedTextColor);
    el.addEventListener('change',() => p.onValueChange?.(el.value));
    return configure(el,p);
  }
  Object.assign(M,{NumberPicker,Slider:p => slider(p),RangeSlider:p => slider(p,true),VerticalSlider:p => slider(p,false,true),
    SliderPreference:p => sliderRow(p,false),RangeSliderPreference:p => sliderRow(p,true)});

  const keyboardModes = {Number:'numeric',NumberPassword:'numeric',Decimal:'decimal',Phone:'tel',Uri:'url',Email:'email'};
  function field(p,classes,search=false) {
    const el = div(classes,p.leadingIcon);
    const {keyboardType,inputMode,imeAction} = p.keyboardOptions ?? {};
    const limits = p.lineLimits;
    const visual = p.visualTransformation;
    const password = /^(number)?password$/i.test(keyboardType) || /^password(visualtransformation)?$/i.test(visual?.type ?? visual);
    const single = search || password || p.singleLine || limits === 'SingleLine' || limits?.singleLine;
    const input = element(single ? 'input' : 'textarea');
    if (password) input.type = 'password';
    else if (search) input.type = 'search';
    else if (!single) {
      const min = limits?.minHeightInLines ?? p.minLines ?? 1;
      const max = limits?.maxHeightInLines ?? p.maxLines;
      input.rows = min;
      input.style.minHeight = `${min}lh`;
      if (max) input.style.maxHeight = `${max}lh`;
      input.style.fieldSizing = 'content';
    }
    input.defaultValue = p.state?.text ?? p.query ?? p.value ?? '';
    input.disabled = p.enabled === false;
    input.readOnly = !!p.readOnly;
    attr(input,'name',p.name);
    attr(input,'inputmode',inputMode ?? keyboardModes[keyboardType]);
    const action = (imeAction ?? (search ? 'Search' : 'Done')).toLowerCase();
    if (imeAction || search) attr(input,'enterkeyhint',action);
    Object.assign(input.style,p.textStyle);
    const label = value(p.label);
    const placeholder = search || p.useLabelAsPlaceholder;
    const labelText = typeof label === 'string' ? label : label?.textContent;
    input.placeholder = placeholder && labelText ? labelText : ' ';
    attr(input,'aria-label',p.contentDescription ?? labelText);
    if (search) css(el,'background-color',p.color);
    css(input,'caret-color',p.cursorBrush);
    const format = p.outputTransformation ?? visual;
    // Keep the native editor, selection and form value raw. Format only its unfocused preview.
    let preview;
    if (!password && typeof format === 'function') {
      preview = element('div','mx-field-preview',format(input.value));
      attr(preview,'aria-hidden',true);
      Object.assign(preview.style,p.textStyle);
    }
    input.addEventListener('input',e => {
      if (p.inputTransformation) {
        if (e.isComposing) return;
        const next = p.inputTransformation(input.value);
        if (next !== input.value) input.value = next;
      }
      if (p.state) p.state.text = input.value;
      if (preview) preview.textContent = format(input.value);
      (search ? p.onQueryChange : p.onValueChange)?.(input.value);
    });
    input.addEventListener('keydown',e => {
      if (e.key !== 'Enter' || e.isComposing) return;
      const key = 'on'+action[0].toUpperCase()+action.slice(1);
      const handler = p.onKeyboardAction ?? p.keyboardActions?.[key];
      if (search && p.onSearch) { e.preventDefault(); p.onSearch(input.value); }
      else if (handler) { e.preventDefault(); handler(e); }
    });
    if (search) {
      attr(input,'aria-expanded',!!p.expanded);
      if (p.onExpandedChange) input.addEventListener('focus',() => p.onExpandedChange(true));
    }
    const floating = !placeholder && label != null ? span('',label) : null;
    if (floating) css(floating,'color',p.colors?.labelColor);
    css(el,'background-color',p.colors?.backgroundColor);
    css(el,'--mx-primary',p.colors?.borderColor);
    if (preview) preview.addEventListener('click',() => input.focus());
    append(el,input,floating,preview,p.trailingIcon);
    return configure(el,p);
  }
  function SearchBar(p) {
    const input = value(p.inputField) ?? M.InputField({...p,onExpandedChange:null});
    const results = div('mx-results',p.content);
    results.id = uid();
    results.hidden = !p.expanded;
    const editor = input.querySelector('input');
    attr(editor,'aria-controls',results.id);
    attr(editor,'aria-expanded',!!p.expanded);
    const el = div('mx-search-bar',input,p.outsideEndAction,results);
    el.addEventListener('expandedchange',e => { if (e.target === el) p.onExpandedChange?.(e.detail); });
    return configure(el,p);
  }
  function progress(p,kind) {
    const linear = kind === 'progress';
    const el = element(linear ? 'progress' : 'span','mx-'+kind);
    const n = value(p.progress);
    if (n != null) {
      if (linear) el.value = n;
      else {
        const percent = Math.max(0,Math.min(1,n))*100;
        css(el,'--mx-progress',percent+'%');
        attr(el,'aria-valuenow',percent);
      }
    } else if (kind === 'ring') el.classList.add('mx-indeterminate');
    if (!linear) attr(el,'role','progressbar');
    css(el,'--mx-primary',p.color ?? p.colors?.foregroundColor);
    css(el,'--mx-track',p.colors?.backgroundColor);
    if (kind === 'spinner') css(el,'border-width',px(p.strokeWidth));
    if (kind === 'ring' && p.strokeWidth) el.style.mask = `radial-gradient(closest-side,transparent calc(100% - ${px(p.strokeWidth)}),black calc(100% - ${px(p.strokeWidth)} + 1px))`;
    return configure(el,p);
  }
  Object.assign(M,{PasswordVisualTransformation:() => 'Password',
    TextFieldLineLimits:{SingleLine:'SingleLine',MultiLine:(p={}) => ({...p}),Default:{}},
    TextField:p => field(p,'mx-field'),GlassTextField:p => field(p,'mx-field mx-glass'),
    InputField:p => field(p,'mx-search mx-glass',true),SearchBar,
    SearchClearButton:(p={}) => configure(element('button','mx-clear','×'),{contentDescription:'清除',...p}),
    LinearProgressIndicator:(p={}) => progress(p,'progress'),CircularProgressIndicator:(p={}) => progress(p,'ring'),
    InfiniteProgressIndicator:(p={}) => progress(p,'spinner')});

  const spaces = {Hsv:'HSV',OkHsv:'OkHsv',OkLab:'OkLab',OkLch:'OkLch'};
  function picker(p,space,channel) {
    const el = element('mx-color');
    el.compose = true;
    attr(el,'space',space); attr(el,'channel',channel); attr(el,'value',p.color);
    el.toggleAttribute('no-preview',p.showPreview === false);
    el.onColorChanged = p.onColorChanged;
    return configure(el,p);
  }
  M.ColorPicker = p => picker(p,Object.values(spaces).find(s => s.toUpperCase() === p.colorSpace) ?? 'HSV');
  M.ColorPalette = p => {
    const el = element('mx-palette');
    attr(el,'rows',p.rows); attr(el,'hue-columns',p.hueColumns); attr(el,'value',p.color);
    el.toggleAttribute('no-gray',p.includeGrayColumn === false);
    const preview = div('mx-palette-preview');
    preview.style.backgroundColor = p.color;
    el.addEventListener('input',() => { preview.style.backgroundColor = el.value; p.onColorChanged?.(el.value); });
    return configure(p.showPreview === false ? el : div('',preview,el),p);
  };
  for (const [prefix,space] of Object.entries(spaces)) {
    M[prefix+'ColorPicker'] = p => picker(p,space);
    const channels = space === 'OkLab' ? 'Lab' : space === 'OkLch' ? 'LCH' : 'HSV';
    const names = {L:'Lightness',a:'AChannel',b:'BChannel',C:'Chroma',H:'Hue',S:'Saturation',V:'Value',alpha:'Alpha'};
    const keys = [...channels,'alpha'];
    const scale = k => k === 'H' ? 360 : k === 'C' ? .4 : 1;
    keys.forEach((key,i) => {
      M[prefix+names[key]+'Slider'] = p => {
        const callback = p['on'+names[key].replace('Channel','')+'Changed'];
        const el = picker({},space,key);
        el.initialChannels = keys.map(k => {
          const field = space === 'HSV' || k === 'alpha' ? names[k] : k.toUpperCase();
          const n = p['current'+field] ?? ('Hab'.includes(k) ? 0 : 1);
          return space === 'HSV' ? n : n*scale(k);
        });
        el.onColorChanged = () => callback?.(el.coords[i]/scale(key));
        return el;
      };
    });
  }

  // Slots are built before layout. CSS lengths track measured bars without rebuilding their contents.
  function slotHeight(root,slot,edge,fallback) {
    if (!slot) return fallback;
    const prop = '--mx-slot-'+edge;
    new ResizeObserver(() => css(root,prop,px(slot.offsetHeight))).observe(slot);
    return `var(${prop},${px(fallback)})`;
  }
  function dialog(p,kind) {
    const sheet = kind === 'sheet';
    const el = element('dialog',`mx-${kind} mx-glass`);
    if (p.show || p.expanded) el.dataset.mxShow = '';
    if (p.allowDismiss === false) {
      attr(el,'closedby','none');
      el.addEventListener('cancel',e => e.preventDefault());
    }
    if (p.enableWindowDim === false) el.dataset.dim = 'off';
    if (p.largeScreen != null) el.dataset.placement = p.largeScreen ? 'center' : 'bottom';
    css(el,'--mx-scrim',p.dimColor);
    css(el,sheet ? '--mx-sheet-width' : '--mx-dialog-width',px(p.sheetMaxWidth ?? p.maxWidth));
    css(el,'background-color',p.containerColor ?? p.backgroundColor);
    const title = p.title == null ? null : element('h2','',p.title);
    if (title) {
      title.id = uid();
      attr(el,'aria-labelledby',title.id);
      css(title,'color',p.titleColor);
    }
    if (sheet) {
      el.toggleAttribute('data-nested-scroll',p.enableNestedScroll !== false);
      const handle = div('mx-handle');
      css(handle,'--mx-line',p.dragHandleColor);
      const bar = title || p.startAction || p.endAction ? div('mx-bar',p.startAction,title,p.endAction) : null;
      const header = element('header','mx-sheet-header'+(p.progressiveBlur ? ' mx-progressive-blur' : ''),handle,bar,p.headerBottomContent);
      const offset = p.scrollOffset ?? (() => el.scrollTop);
      if (p.headerBackground) header.prepend(div('mx-header-background',p.headerBackground(offset,() => header.offsetHeight)));
      el.append(header);
      if (p.defaultWindowInsetsPadding === false) el.style.paddingBottom = '0';
      if (p.insideMargin != null) {
        el.style.paddingInline = px(p.insideMargin.width);
        el.style.paddingBlockStart = px(p.insideMargin.height);
        css(header,'--mx-header-inset',px(p.insideMargin.width));
      }
      const overlay = p.overlayHeader ?? p.progressiveBlur;
      const top = overlay ? slotHeight(el,header,'top',24) : 0;
      const body = typeof p.content === 'function' ? p.content({start:0,top,end:0,bottom:0}) : p.content;
      if (p.bodyModifier || overlay) {
        const view = configure(div('mx-sheet-body',body),{modifier:p.bodyModifier?.(offset)});
        if (overlay) view.style.marginTop = `calc(-1 * ${top})`;
        el.append(view);
      } else append(el,body);
      if (p.backgroundModifier) configure(el,{modifier:p.backgroundModifier(offset)});
    } else if (kind === 'search-overlay') {
      const results = div('mx-results');
      const render = query => {
        results.replaceChildren();
        append(results,p.content(query));
        if (results.isConnected) M.init(results);
      };
      const search = M.InputField({state:p.queryState,query:p.query,label:p.label ?? 'Search',onSearch:p.onSearch,
        onQueryChange:query => {
          p.onQueryChange?.(query);
          if (typeof p.content === 'function') render(query);
        },leadingIcon:icon(p.searchIcon) ?? (M.symbols ? Icon('Search') : null),trailingIcon:M.SearchClearButton()});
      const editor = search.querySelector('input');
      editor.autofocus = true;
      const close = M.GlassIconButton({contentDescription:'关闭',content:icon(p.closeIcon) ?? '×',onClick:() => el.close()});
      const actions = configure(div('mx-actions',search,close),{modifier:p.horizontalInsetsModifier});
      for (const button of [search,close]) {
        configure(button,{style:p.style,material:p.material,stroke:p.stroke,shadow:p.shadow});
        if (p.blurEnabled === false) button.style.backdropFilter = 'none';
      }
      if (p.searchTopPadding != null) actions.style.paddingTop = px(value(p.searchTopPadding));
      el.append(actions,results);
      if (typeof p.content === 'function') render(editor.value);
      else append(results,p.content);
      attr(el,'data-threshold',p.scrollMaterialThreshold);
    } else {
      append(el,title);
      if (p.summary != null) {
        const summary = element('p','',p.summary);
        css(summary,'color',p.summaryColor);
        summary.id = uid();
        attr(el,'aria-describedby',summary.id);
        el.append(summary);
      }
    }
    if (kind === 'dialog') append(el,p.content);
    if (p.outsideMargin) {
      const {width=0,height=0} = p.outsideMargin;
      css(el,'max-width',`calc(100% - 2 * ${px(width)})`);
      if (sheet) css(el,'margin-bottom',px(height));
      else css(el,'--mx-bottom',`calc(${px(height)} + env(safe-area-inset-bottom))`);
    }
    el.addEventListener('close',async () => {
      (p.onDismissRequest ?? p.onDismiss)?.();
      if (!p.onDismissFinished) return;
      await Promise.allSettled(el.getAnimations().map(a => a.finished));
      if (!el.open) p.onDismissFinished();
    });
    return configure(el,{...p,maxWidth:undefined,insideMargin:sheet ? null : p.insideMargin});
  }
  M.BottomSheetOverlayLayout = p => dialog(p,'sheet');
  M.GlassSearchOverlay = p => dialog(p,'search-overlay');
  for (const prefix of ['Glass','Overlay','Window']) {
    M[prefix+'Dialog'] = p => dialog(p,'dialog');
    M[prefix+'BottomSheet'] = p => dialog(prefix === 'Glass' ? p : {insideMargin:M.BottomSheetDefaults.insideMargin,...p},'sheet');
  }

  function popupItem(p) {
    const item = {...p.item,...p};
    const title = span('mx-label',item.text);
    const body = item.summary == null ? title : span('mx-grow',title,span('mx-summary',item.summary));
    const el = element('button','',icon(item.icon),body);
    attr(el,'role',item.selected == null ? 'menuitem' : 'menuitemradio');
    attr(el,'aria-checked',item.selected);
    attr(el,'value',item.value);
    if (item.showArrow) attr(el,'aria-haspopup','menu');
    css(el,'--mx-menu-content',item.contentColor);
    css(el,'--mx-primary',item.selectedContentColor);
    css(el,'--mx-menu-summary',item.summaryColor);
    css(el,'--mx-menu-pressed',item.pressedColor);
    if (item.arrowRotation != null) css(el,'--mx-arrow-rotation',value(item.arrowRotation)+'deg');
    return configure(el,item);
  }
  const entryList = p => p.entries ?? [p.entry ?? {items:p.items ?? []}];
  const asItem = i => typeof i === 'string' ? {text:i} : i;
  function linkPopup(trigger,menu,p) {
    trigger.mxPopup = menu;
    trigger.dataset.mxOpen = menu.id;
    attr(trigger,'aria-expanded',false);
    attr(trigger,'aria-haspopup','menu');
    attr(trigger,'data-mx-align',(p.horizontalAlignment ?? p.alignment)?.toLowerCase());
    trigger.mxBounds = () => value(p.anchorBounds);
    trigger.addEventListener('expandedchange',e => {
      if (e.target !== trigger || trigger.mxPopup !== menu) return;
      if (p.anchor?.content) p.anchor.content.style.visibility = e.detail ? 'hidden' : '';
      p.onExpandedChange?.(e.detail);
      if (!e.detail) (p.onDismissRequest ?? p.onDismiss)?.();
    });
  }
  function popup(p={},preference=false) {
    const el = div('mx-menu');
    const c = p.dropdownColors ?? p.spinnerColors ?? {};
    css(el,'--mx-menu-content',c.contentColor);
    css(el,'--mx-primary',c.selectedContentColor);
    css(el,'--mx-menu-summary',c.summaryColor);
    css(el,'--mx-menu-selected-bg',c.selectedContainerColor);
    css(el,'--mx-menu-selected-summary',c.selectedSummaryColor);
    css(el,'background-color',c.containerColor ?? p.visuals?.containerColor);
    el.id = p.id ?? uid();
    attr(el,'role','menu');
    attr(el,'aria-label',p.title);
    const sizing = p.sizing ?? p;
    css(el,'--mx-menu-min',px(sizing.minWidth));
    css(el,'--mx-menu-max',px(sizing.maxWidth));
    css(el,'--mx-menu-height',px(sizing.maxHeight));
    if (sizing.safeMargin != null) {
      el.dataset.mxSafeMargin = sizing.safeMargin;
      css(el,'--mx-menu-insets',px(2*sizing.safeMargin));
    }
    if (p.contentPadding != null) el.style.padding = padding(p.contentPadding);
    const entries = entryList(p);
    const collapse = p.collapseOnSelection ?? entries.length <= 1;
    if (!collapse) el.dataset.mxDismiss = 'none';
    if (entries.length > 1) el.dataset.mxSeparator = '\n';
    if (p.onDismissFinished) el.addEventListener('dismissfinished',p.onDismissFinished);
    entries.filter(entry => entry.items.length).forEach((entry,groupIndex) => {
      const group = div('');
      attr(group,'role','group');
      const selectable = preference || p.selectedIndex != null || entry.items.some(i => i.selected);
      entry.items.forEach((raw,index) => {
        const item = asItem(raw);
        const nested = item.children?.length > 0;
        const selected = nested || !selectable ? undefined : p.selectedIndex != null ? p.selectedIndex === index : !!item.selected;
        const button = popupItem({...item,value:index,selected,enabled:entry.enabled !== false && item.enabled !== false,
          onClick:nested ? null : e => {
            item.onClick?.(e);
            if (button.getAttribute('aria-checked') !== 'true') p.onSelectedIndexChange?.(index);
          }});
        if (nested) {
          const child = popup({items:item.children,collapseOnSelection:collapse,title:item.text});
          if (collapse) child.dataset.mxDismiss = 'all';
          linkPopup(button,child,{});
        }
        group.append(button);
      });
      if (groupIndex) el.append(M.HorizontalDivider());
      el.append(group);
    });
    append(el,p.content);
    el.openPopup = (anchor=p.anchor?.element ?? (p.anchor instanceof Element ? p.anchor : null),bounds=value(p.anchorBounds)) => {
      anchor ??= bounds ? null : el.previousElementSibling;
      if (!anchor && bounds) {
        // A virtual rectangle must not turn the entire parent into a clickable trigger.
        anchor = element('span');
        anchor.hidden = true;
        el.before(anchor);
        el.addEventListener('dismissfinished',() => anchor.remove(),{once:true});
      }
      if (!anchor) throw TypeError('A mounted popup anchor is required');
      if (anchor.mxPopup !== el) linkPopup(anchor,el,p);
      M.openMenu(anchor,el,bounds);
    };
    if (p.show) el.dataset.mxShow = '';
    return configure(el,{...p.visuals,surface:p.surface,modifier:p.popupModifier ?? p.modifier,cornerRadius:p.cornerRadius ?? p.visuals?.cornerRadius});
  }
  function dropdown(p,mode) {
    const entries = entryList(p);
    const items = entries.flatMap(group => group.items.map(asItem));
    const initial = p.selectedIndex ?? items.findIndex(i => i.selected);
    const showValue = p.showValue !== false && mode === 'preference';
    const current = p.selectedIndex != null ? items[initial]?.text : items.filter(i => i.selected).map(i => i.text).filter(Boolean).join('\n');
    const anchor = value(p.anchorContent ?? (mode === 'icon' ? p.content : null));
    const trigger = mode === 'icon' ? (anchor instanceof HTMLButtonElement ? anchor : M.GlassIconButton({...p,content:anchor})) :
      row({...p,content:null,endActions:showValue ? span('mx-value',current) : null},null,false,' mx-dropdown-trigger');
    if (!showValue) trigger.dataset.mxHideValue = '';
    else if (entries.length > 1) trigger.querySelector('.mx-value').style.whiteSpace = 'pre-line';
    trigger.value = initial;
    if (p.dialogButtonString != null) {
      const choices = div('mx-choices');
      const cancel = M.GlassDialogButton({content:p.dialogButtonString});
      cancel.dataset.mxClose = '';
      const panel = M.GlassDialog({title:p.title,modifier:p.popupModifier,onDismissFinished:p.onDismissFinished,
        onDismissRequest:p.onDismissRequest ?? p.onDismiss,content:[choices,div('mx-actions',cancel)]});
      entries.forEach(group => {
        const list = div('');
        group.items.forEach((raw,index) => {
          const item = asItem(raw);
          const choice = row({...item,title:item.text,startAction:icon(item.icon),enabled:group.enabled !== false && item.enabled !== false,
            onClick:() => {
              if (choice.getAttribute('aria-pressed') !== 'true') {
                list.querySelector('[aria-pressed=true]')?.setAttribute('aria-pressed',false);
                choice.setAttribute('aria-pressed',true);
                trigger.value = index;
                if (showValue) trigger.querySelector('.mx-value').textContent = [...choices.querySelectorAll('[aria-pressed=true]')].map(b => b.value).filter(Boolean).join('\n');
                trigger.dispatchEvent(new Event('change',{bubbles:true}));
                p.onSelectedIndexChange?.(index);
              }
              item.onClick?.();
              if (p.collapseOnSelection ?? entries.length <= 1) panel.close();
            }});
          choice.value = item.text;
          attr(choice,'aria-pressed',p.selectedIndex != null ? index === initial : !!item.selected);
          list.append(choice);
        });
        choices.append(list);
      });
      trigger.mxPopup = panel;
      trigger.addEventListener('click',() => {
        if (!panel.isConnected) trigger.after(panel);
        panel.showModal();
        attr(trigger,'aria-expanded',true);
        p.onExpandedChange?.(true);
      });
      panel.addEventListener('close',() => { attr(trigger,'aria-expanded',false); p.onExpandedChange?.(false); });
      attr(trigger,'aria-haspopup','dialog');
      attr(trigger,'aria-expanded',false);
    } else {
      const menu = popup({...p,id:null,show:false,content:p.anchorContent ? p.content : null,modifier:null},mode === 'preference');
      if (p.anchor && !(p.anchor instanceof Element)) p.anchor.element = trigger;
      linkPopup(trigger,menu,p);
      if (p.show) { trigger.dataset.mxShow = ''; trigger.openPopup = () => menu.openPopup(trigger); }
    }
    return trigger;
  }
  function dropdownDialog(p) {
    const trigger = dropdown({...p,dialogButtonString:p.dialogButtonString ?? '取消'},'preference');
    const el = trigger.mxPopup;
    if (p.show) el.dataset.mxShow = '';
    return el;
  }
  function dropdownImpl(p) {
    const item = p.item ?? p.entry ?? p;
    return popupItem({...item,enabled:p.enabled ?? item.enabled,selected:p.isSelected,showArrow:p.hasSubmenu,onClick:() => p.onSelectedIndexChange?.(p.index)});
  }
  Object.assign(M,{GlassPopupItem:popupItem,GlassPopup:popup,GlassDropdownPopup:popup,GlassSecondaryPopup:popup,
    GlassTransformPopup:p => p.anchorContent ? dropdown(p,'icon') : popup(p),
    GlassIconDropdownMenu:p => dropdown(p,'icon'),GlassDropdownPreference:p => dropdown(p,'preference'),
    DropdownItem:asItem,SpinnerEntry:asItem,DropdownEntry:p => Array.isArray(p) ? {items:p} : {...p},
    DropdownArrowEndAction:(p={}) => configure(span('mx-select'),p),DropdownImpl:dropdownImpl,SpinnerItemImpl:dropdownImpl,
    ListPopupColumn:p => div('mx-popup-column',p.content), ListPopupContent:p => configure(div('mx-popup-surface',p.content),p),
    rememberInertPopupModifier:interactive => el => { el.inert = !interactive; },
    ProvidePopupContentInteractive:({interactive,content}) => {
      const group = div('',content);
      group.style.display = 'contents';
      M.rememberInertPopupModifier(interactive)(group);
      return group;
    },
    rememberGlassPopupAnchor:element => ({element})});
  for (const prefix of ['Overlay','Window']) {
    for (const key of ['ListPopup','CascadingListPopup','DropdownPopup']) M[prefix+key] = popup;
    M[prefix+'DropdownDialog'] = dropdownDialog;
    for (const key of ['SpinnerPreference','DropdownPreference']) M[prefix+key] = p => dropdown(p,'preference');
    M[prefix+'DropdownMenu'] = p => dropdown(p,'menu');
    for (const key of ['IconDropdownMenu','IconCascadingDropdownMenu']) M[prefix+key] = p => dropdown(p,'icon');
  }

  function topBar(p) {
    const bar = element('header','mx-top-bar');
    const title = div('mx-compact-title',p.title,p.subtitle && element('small','',p.subtitle));
    css(title,'color',p.titleColor);
    css(bar,'--mx-summary',p.subtitleColor);
    css(bar,'--mx-band-overhang',px(p.bandOverhang));
    css(bar,'background-color',p.color);
    css(bar,'--mx-band-brush',p.bandBrush);
    css(bar,'--mx-bar-alpha',value(p.backgroundAlpha));
    css(bar,'--mx-title-alpha',value(p.titleAlpha));
    if (p.defaultWindowInsetsPadding === false) Object.assign(bar.style,{paddingTop:'0',minHeight:'52px'});
    if (p.contentModifier) configure(bar,{modifier:p.contentModifier});
    if (p.progressiveBlur === false) bar.classList.add('mx-no-blur');
    if (p.navigationIcon) bar.append(div('mx-top-start',p.navigationIcon));
    bar.append(title);
    if (p.actions) bar.append(div('mx-top-actions',p.actions));
    if (p.alternateNavigationIcon) bar.append(div('mx-top-start mx-alternate',p.alternateNavigationIcon));
    if (p.alternateActions) bar.append(div('mx-top-actions mx-alternate',p.alternateActions));
    if (p.bottomContent) bar.append(div('mx-top-bottom',p.bottomContent));
    bar.toggleAttribute('data-alternate',!!p.showAlternateButtons);
    if (p.scrollBehavior) p.scrollBehavior.state.bar = bar;
    for (const b of bar.querySelectorAll('.mx-icon-btn')) {
      if (p.buttonSize != null) configure(b,{size:p.buttonSize});
      configure(b,{shape:p.buttonShape,shadow:p.buttonShadow,material:p.material,style:p.style,alpha:p.alpha,stroke:p.stroke});
      css(b,'background-color',p.fill);
    }
    configure(bar,p);
    if (p.expandable === false) return bar;
    attr(title,'aria-hidden',true);
    const large = element('h1','mx-large-title',p.largeTitle ?? p.title,p.subtitle && span('mx-summary',p.subtitle));
    css(large,'color',p.largeTitleColor);
    css(large,'--mx-title-alpha',value(p.titleAlpha));
    css(large,'--mx-title-blur',px(p.titleBlurRadius));
    return append(document.createDocumentFragment(),bar,large);
  }
  function rememberTopAppBarState(p={}) {
    return {
      get collapsedFraction() { return Number(this.bar?.style.getPropertyValue('--mx-collapse') || 0); },
      get contentOffset() { return -(this.bar?.closest('.mx-scroll')?.scrollTop ?? window.scrollY); },
      get heightOffsetLimit() { return p.initialHeightOffsetLimit ?? -(this.bar?.nextElementSibling?.offsetHeight || 0); },
      get heightOffset() { return this.collapsedFraction*this.heightOffsetLimit; }
    };
  }
  function Scaffold(p) {
    const root = div('mx-scaffold');
    css(root,'background-color',p.containerColor);
    const main = div('mx-scroll',p.topBar);
    const bottom = p.bottomBar && div('mx-scaffold-bottom',p.bottomBar);
    if (typeof p.content === 'function') {
      const insets = p.contentWindowInsets ?? {start:'env(safe-area-inset-left)',end:'env(safe-area-inset-right)',
        top:'env(safe-area-inset-top)',bottom:'env(safe-area-inset-bottom)'};
      const {start=0,end=0,top=0,bottom:base=0} = insets;
      append(main,p.content({start,end,top:slotHeight(root,main.firstElementChild,'top',top),
        bottom:slotHeight(root,bottom,'bottom',base)}));
    } else append(main,p.content);
    main.style.gridRow = '2';
    root.append(main);
    if (bottom) root.append(bottom);
    function floating(slot,pos) {
      const el = value(slot);
      if (!el) return;
      el.dataset.position = pos.replace(/^(Top|Bottom)|Overlay$/g,'').toLowerCase();
      if (pos === 'EndOverlay') el.style.bottom = '12px';
      if (pos === 'CenterStart' || pos === 'CenterEnd') {
        el.dataset.position = pos.slice(6).toLowerCase();
        Object.assign(el.style,{top:'50%',bottom:'auto',translate:'0 -50%'});
      }
      if (pos.startsWith('Top')) Object.assign(el.style,{top:'64px',bottom:'auto'});
      root.append(el);
    }
    floating(p.floatingActionButton,p.floatingActionButtonPosition ?? 'End');
    floating(p.floatingToolbar,p.floatingToolbarPosition ?? 'BottomCenter');
    return configure(append(root,p.snackbarHost,p.popupHost),p);
  }
  function railState(initial) {
    let expanded = initial;
    return {
      get expanded() { return this.rail ? this.rail.classList.contains('mx-expanded') : expanded; },
      set expanded(next) {
        expanded = next;
        if (this.rail && this.expanded !== next) this.rail.querySelector('button[aria-expanded]').click();
      },
      get currentValue() { return this.expanded ? 'Expanded' : 'Collapsed'; },
      expand() { this.expanded = true; },collapse() { this.expanded = false; },toggle() { this.expanded = !this.expanded; }
    };
  }
  function navItem(p) {
    const input = element('input');
    input.type = 'radio';
    input.defaultChecked = !!p.selected;
    input.disabled = p.enabled === false;
    attr(input,'aria-controls',p.controls);
    attr(input,'aria-label',p.contentDescription);
    if (p.onClick) input.addEventListener('click',p.onClick);
    const image = icon(p.icon);
    const label = element('label','',input,p.badge ? M.BadgedBox({content:image,badge:p.badge}) : image,p.label == null ? null : span('mx-label',p.label));
    label.mxColors = p.colors;
    return configure(label,{modifier:p.modifier});
  }
  function track(p,classes) {
    const el = element('nav',classes);
    const rail = el.matches('.mx-rail');
    const tabs = el.matches('.mx-tabs');
    const action = el.matches('.mx-action-bar');
    const name = p.name || uid();
    attr(el,'role',action ? 'group' : 'radiogroup');
    if (p.mode) el.dataset.display = {IconOnly:'icons',IconWithSelectedLabel:'selected',IconAndText:'all'}[p.mode];
    css(el,'--mx-indicator',p.indicatorColor);
    css(el,'--mx-bar-press',p.indicatorPressedColor);
    css(el,'--mx-rail-width',px(p.expandedWidth));
    css(el,'background-color',p.trackColor ?? p.color ?? p.colors?.backgroundColor);
    if (action) {
      css(el,'color',p.contentColor);
      css(el,'--mx-bar-press',p.indicatorColor);
    }
    if (p.capsuleMaxWidth != null) el.style.width = `min(100%,${px(p.capsuleMaxWidth)})`;
    if (p.showDivider === false) el.style.borderTop = 'none';
    if (p.defaultWindowInsetsPadding === false) el.style.paddingBottom = '0';
    if (p.colors?.neutral) el.classList.add('mx-neutral');
    css(el,'gap',px(p.tabGap ?? p.itemSpacing));
    if (tabs && p.contentPadding != null) el.style.padding = padding(p.contentPadding);
    if (rail) {
      const toggle = element('button','mx-icon-btn mx-flat',M.symbols ? [Icon('SidebarExpand'),Icon('TopNavigation')] : '☰');
      toggle.hidden = p.showToggle === false;
      const expanded = p.state?.expanded ?? p.expanded ?? el.matches('.mx-glass');
      attr(toggle,'aria-expanded',expanded);
      el.classList.toggle('mx-expanded',expanded);
      const describe = open => attr(toggle,'aria-label',open ? p.collapseContentDescription ?? '收起侧栏' : p.expandContentDescription ?? '展开侧栏');
      describe(expanded);
      el.addEventListener('expandedchange',e => describe(e.detail));
      if (p.state) p.state.rail = el;
      append(el,toggle,p.header);
    }
    const items = p.tabs ?? p.items ?? [];
    const selected = p.selectedIndex ?? p.selectedTabIndex ?? 0;
    const group = div('');
    attr(group,'role','group');
    [...items,...(p.secondaryItems ?? [])].forEach((raw,index) => {
      const item = typeof raw === 'string' ? {label:raw} : raw;
      if (action) {
        const button = element('button','',icon(item.icon),item.label);
        attr(button,'aria-label',item.contentDescription);
        button.disabled = item.enabled === false;
        button.onclick = () => p.onAction?.(index);
        el.append(button);
        return;
      }
      const label = navItem({...item,selected:index === selected});
      if (tabs && el.matches('.mx-scroll')) {
        if (p.basicTabs) {
          const key = el.matches('.mx-contour') ? 'TabRowWithContour' : 'TabRow';
          const defaults = M.TabRowDefaults;
          configure(label,{minWidth:p.minWidth ?? defaults[key+'MinWidth'],maxWidth:p.maxWidth ?? defaults[key+'MaxWidth'],
            height:p.height ?? defaults[key+'Height'],cornerRadius:p.cornerRadius ?? defaults[key+'CornerRadius']});
        } else {
          configure(label,{style:p.style,material:p.material,surfaceAlpha:p.surfaceAlpha,alpha:p.alpha,
            stroke:p.stroke,shadow:p.shadow,className:'mx-glass',minHeight:p.height});
          if (el.matches('.mx-equal')) {
            Object.assign(label.style,{flex:'1 1 0',minWidth:'0',paddingInline:'0'});
            Object.assign(label.querySelector('.mx-label').style,{overflow:'hidden',textOverflow:'ellipsis'});
          } else css(label,'min-width',px(p.minTabWidth));
        }
      }
      (index < items.length ? el : group).append(label);
    });
    if (group.childElementCount) el.append(group);
    append(el,p.content);
    const inputs = [...el.querySelectorAll('input[type=radio]')];
    const paint = input => {
      const label = input.closest('label');
      const c = label.mxColors ?? p.colors ?? {};
      const color = input.checked ? p.selectedColor ?? p.selectedContentColor ?? c.selectedContentColor : p.unselectedColor ?? p.contentColor ?? c.unselectedContentColor ?? c.contentColor;
      const background = input.checked ? c.selectedContainerColor ?? c.selectedBackgroundColor : c.containerColor;
      label.style.color = color ?? '';
      label.style.backgroundColor = background ?? '';
    };
    inputs.forEach((input,i) => {
      input.name = name;
      input.value = i;
      paint(input);
    });
    el.addEventListener('change',e => {
      const i = inputs.indexOf(e.target);
      if (i < 0) return;
      inputs.forEach(paint);
      (p.onSelect ?? p.onTabSelected)?.(i);
    });
    if (tabs && el.matches('.mx-scroll')) {
      if (!p.basicTabs && p.contentPadding == null) el.style.padding = '0';
      configure(el,p.basicTabs ? {...p,minWidth:null,maxWidth:null,height:null,cornerRadius:null} :
        {...p,style:null,material:null,stroke:null,shadow:null});
    } else configure(el,p);
    return p.trailingAction ? div('mx-nav-group',el,p.trailingAction) : el;
  }
  function BreadcrumbBar(p) {
    const el = element('nav','mx-crumbs');
    p.items.forEach((item,index) => {
      const b = element('button','',item.text ?? item.path ?? item);
      if (index === (p.highlightIndex ?? p.items.length-1)) attr(b,'aria-current','page');
      b.disabled = p.enabled === false;
      css(b,'max-width',px(p.itemMaxWidth));
      b.onclick = () => p.onItemClick?.(index);
      el.append(b);
    });
    return configure(el,p);
  }
  Object.assign(M,{Scaffold,GlassTopAppBar:p => topBar({progressiveBlur:false,bandOverhang:10,buttonSize:44,...p}),TopAppBar:topBar,TopAppBarLayout:topBar,SmallTopAppBar:p => topBar({...p,expandable:false}),
    rememberTopAppBarState,MiuixScrollBehavior:({state=rememberTopAppBarState()}={}) => ({state}),
    NavigationBarItem:navItem,FloatingNavigationBarItem:navItem,NavigationRailItem:navItem,
    NavigationItem:p => ({...p}),GlassNavigationItem:p => ({...p}),
    NavigationRailValue:enumeration('Collapsed Expanded'),
    rememberNavigationRailState:({initialValue}={}) => railState(initialValue === 'Expanded'),
    rememberGlassNavigationRailState:({initialExpanded=true}={}) => railState(initialExpanded),
    BreadcrumbBar,BreadcrumbItem:p => ({text:p.path,...p}),joinToPath:(items,separator='/') => items.map(i => i.path).join(separator)});
  for (const [name,classes] of Object.entries({GlassNavigationBar:'mx-nav',GlassActionBar:'mx-action-bar mx-glass',GlassNavigationRail:'mx-rail mx-glass',
    NavigationBar:'mx-navigation',FloatingNavigationBar:'mx-navigation mx-floating',NavigationRail:'mx-rail',
    TabRow:'mx-tabs mx-scroll',TabRowWithContour:'mx-tabs mx-scroll mx-contour',GlassTabRow:'mx-tabs mx-scroll mx-equal',
    GlassScrollableTabRow:'mx-tabs mx-scroll',GlassSegmentedTabRow:'mx-tabs'})) M[name] = p => track(name.startsWith('TabRow') ? {...p,basicTabs:true} : p,classes);

  class NavController {
    constructor(backStack=[]) { this.backStack = backStack; }
    push(key,source) {
      if (!this.stack?.history) { this.backStack.push(key); return true; }
      source ??= this.stack.history.at(-1).querySelector(`[data-mx-route="${CSS.escape(key.type ?? key)}"]`);
      return this.stack.push(key,source);
    }
    pop() {
      if (this.stack?.history) return this.stack.back();
      if (this.backStack.length < 2) return false;
      this.backStack.pop();
      return true;
    }
    replace(key) {
      if (this.stack?.history) return this.stack.replace(key);
      this.backStack.splice(-1,1,key);
      return true;
    }
    popUntil(predicate) {
      if (this.stack?.history) return this.stack.popUntil(predicate);
      const match = typeof predicate === 'function' ? predicate : key => key === predicate;
      const size = this.backStack.length;
      while (this.backStack.length > 1 && !match(this.backStack.at(-1))) this.backStack.pop();
      return size !== this.backStack.length;
    }
  }
  function NavDisplay(p) {
    const stack = element('mx-stack');
    const controller = p.navController ?? new NavController(p.backStack);
    const path = controller.backStack;
    const routes = new Map();
    const entry = (type,options,content) => {
      if (content != null) options = {...options,content};
      else if (options?.content == null || options instanceof Node) options = {content:options};
      routes.set(type,options);
    };
    if (typeof p.content === 'function') p.content({entry});
    else for (const [key,content] of Object.entries(p.content)) entry(key,content);
    const describe = key => {
      const route = routes.get(key.type ?? key);
      if (!route) throw RangeError(`Unregistered route: ${key.type ?? key}`);
      const id = route.contentKey?.(key) ?? (typeof key === 'object' ? JSON.stringify(key) : key);
      return {route,id:String(id)};
    };
    function validate(keys) {
      if (!keys.length) throw RangeError('NavDisplay requires an initial page');
      const ids = keys.map(key => describe(key).id);
      if (new Set(ids).size !== ids.length) throw RangeError('NavDisplay requires unique content keys');
    }
    validate(path);
    stack.createPage = (key,active) => {
      const {route,id} = describe(key);
      if (active.some(page => page.dataset.page === id)) throw RangeError(`Duplicate content key: ${id}`);
      const {content,transition,swipeDismiss} = route;
      if (content instanceof Node && active.some(page => page.contains(content))) throw TypeError('Use a content function for multiple route instances');
      const metadata = {...route.metadata};
      const prefix = 'top.yukonga.miuix.kmp.nav.';
      if (transition != null) metadata[prefix+'transition'] = transition;
      if (swipeDismiss != null) metadata[prefix+'swipeDismiss'] = swipeDismiss;
      const page = div('mx-scroll',typeof content === 'function' ? content(key,metadata) : content);
      page.navKey = key;
      page.metadata = metadata;
      page.dataset.page = id;
      attr(page,'data-transition',metadata[prefix+'transition']);
      attr(page,'data-swipe',metadata[prefix+'swipeDismiss']);
      stack.append(page);
      M.init(page);
      return page;
    };
    stack.restorePages = (keys=path) => {
      validate(keys);
      return keys.map(key => stack.history.find(page => page.dataset.page === describe(key).id) ?? stack.createPage(key,[]));
    };
    stack.toggleAttribute('fullscreen',!!p.fullscreen);
    stack.toggleAttribute('browser-history',!!p.browserHistory);
    attr(stack,'data-transition',p.transition);
    const effects = p.effects ?? {};
    attr(stack,'data-dim',effects.dimAmount);
    stack.toggleAttribute('data-block-input',!!effects.blockInputDuringTransition);
    css(stack,'--mx-backdrop',effects.backdropColor);
    css(stack,'--mx-nav-radius',effects.enableCornerClip === false ? '0px' : px(effects.cornerClipRadius));
    controller.stack = stack;
    stack.onBackRequest = p.onBack;
    stack.initialPages = path;
    stack.addEventListener('navigate',e => {
      if (e.target !== stack) return;
      path.splice(0,path.length,...stack.history.map(page => page.navKey));
      const current = stack.history.at(-1);
      p.onNavigate?.(current.navKey,current.metadata);
    });
    return configure(stack,p);
  }
  const navBackStackOf = (...keys) => keys;
  Object.assign(M,{NavController,NavDisplay,navBackStackOf,rememberNavBackStack:navBackStackOf,
    rememberNavController:(...keys) => new NavController(keys),NavTransitions:{MiuixDefault:'slide',Modal:'modal',Expansion:'expand',None:'none'},
    NavSwipeDirection:{LeftToRight:'right',RightToLeft:'left',TopToBottom:'down',BottomToTop:'up',None:'none'},
    NavDisplayEffects:p => ({...p})});

  function rememberPullToRefreshState({refreshThreshold=.25}={}) {
    return {refreshThreshold,pullProgress:0,
      get isRefreshing() { return this.view?.getAttribute('aria-busy') === 'true'; },
      refresh() { this.view.refresh(); },done() { this.view.done?.(); }
    };
  }
  function PullToRefresh(p) {
    const el = element('mx-refresh','',p.content);
    const state = p.pullToRefreshState ?? rememberPullToRefreshState();
    state.view = el;
    el.refreshFraction = state.refreshThreshold;
    attr(el,'threshold',p.threshold);
    if (p.isRefreshing) {
      attr(el,'aria-busy',true);
      el.done = () => el.removeAttribute('aria-busy');
    }
    el.addEventListener('pullprogress',e => { state.pullProgress = e.detail; p.onPullProgress?.(e.detail); });
    el.addEventListener('refresh',e => p.onRefresh?.(e.detail.done));
    return configure(el,p);
  }
  function rememberScrollBarAdapter(p) {
    return p instanceof Element ? {scrollState:p} : p;
  }
  function scrollBar(p,horizontal) {
    const adapter = rememberScrollBarAdapter(p.adapter ?? p.state ?? {});
    const view = adapter.scrollState ?? value(p.content);
    const el = element('mx-scrollbar','',view instanceof Element ? view : div('',view));
    el.toggleAttribute('horizontal',horizontal);
    el.toggleAttribute('persistent',p.isFadeEnabled === false);
    el.toggleAttribute('reverse',!!(p.reverseLayout ?? adapter.reverseLayout));
    el.toggleAttribute('passive',p.interactive === false);
    el.trackPadding = typeof p.trackPadding === 'object' ? p.trackPadding[horizontal ? 'horizontal' : 'vertical'] ?? p.trackPadding.all : p.trackPadding;
    el.thumbMinLength = p.thumbMinLength;
    const inset = (14-(p.thumbWidth ?? 3.64))/2;
    css(el,'--mx-thumb-pad',px(inset));
    css(el,'--mx-scroll-end',px((p.endPadding ?? 3.46)-inset));
    css(el,'--mx-thumb-radius',px(p.cornerRadius));
    css(el,'--mx-hint',p.colors?.thumbColor);
    css(el,'--mx-scroll-track',p.colors?.trackColor);
    return configure(el,{...p,cornerRadius:null});
  }
  class SnackbarHostState {
    constructor() { this.entries = []; }
    oldestSnackbarData() { return this.entries[0]; }
    newestSnackbarData() { return this.entries.at(-1); }
    async showSnackbar(message,actionLabel,withDismissAction=false,duration=4000) {
      const visuals = typeof message === 'object' ? message : {message,actionLabel,withDismissAction,duration};
      const bar = M.snackbar(visuals.message,this.host,{...visuals,label:visuals.actionLabel,swipe:this.swipe,content:this.content});
      const data = {visuals,dismiss:bar.dismiss,performAction:bar.performAction};
      this.entries.push(data);
      const result = await bar.result;
      this.entries.splice(this.entries.indexOf(data),1);
      return result === 'action' ? 'ActionPerformed' : 'Dismissed';
    }
  }
  function SnackbarHost(p) {
    const host = div('mx-snackbar-host');
    attr(host,'role','status');
    attr(host,'aria-atomic',false);
    p.state.host = host;
    p.state.swipe = p.canSwipeToDismiss;
    p.state.content = p.content;
    return configure(host,p);
  }
  function Snackbar(p) {
    const data = p.data, v = data.visuals, c = p.colors ?? {};
    const bar = div('mx-snackbar',span('',v.message));
    css(bar,'background-color',c.containerColor);
    css(bar,'color',c.contentColor);
    if (v.actionLabel) bar.append(M.Button({className:'mx-primary',content:v.actionLabel,onClick:() => data.performAction(),
      backgroundColor:c.actionContainerColor,contentColor:c.actionContentColor}));
    if (v.withDismissAction) {
      const close = configure(element('button','','×'),{contentDescription:'关闭',onClick:() => data.dismiss()});
      css(close,'color',c.dismissActionContentColor);
      bar.append(close);
    }
    return configure(bar,p);
  }
  function rememberTooltipState({initialIsVisible=false,isPersistent=false}={}) {
    return {initialIsVisible,isPersistent,
      get isVisible() { return !!this.tip?.matches(':popover-open'); },
      show() { this.tip.showPopover(); },dismiss() { this.tip.hidePopover(); }
    };
  }
  function RichTooltip(p) {
    const el = div('mx-rich',p.title && element('strong','',p.title),element('p','',p.text),p.action);
    css(el,'background-color',p.colors?.containerColor);
    css(el,'color',p.colors?.titleContentColor);
    css(el,'--mx-summary',p.colors?.contentColor);
    return configure(el,p);
  }
  function TooltipBox(p,rich=false) {
    const trigger = configure(value(p.content),{modifier:p.modifier});
    const state = p.state ?? rememberTooltipState({isPersistent:rich});
    const action = p.actionText && M.TextButton({className:'mx-flat',text:p.actionText,onClick:() => { p.onActionClick?.(); state.dismiss(); }});
    const tip = value(p.tooltip) ?? (rich ? RichTooltip({title:p.title,text:p.text,colors:p.colors,action}) :
      M.PlainTooltip({content:p.text,containerColor:p.containerColor,contentColor:p.contentColor}));
    tip.popover = 'auto';
    attr(tip,'data-position',p.positioning ?? p.positionProvider?.positioning);
    attr(tip,'role','tooltip');
    tip.id ||= uid();
    tip.mxAnchor = trigger;
    state.tip = tip;
    if (state.initialIsVisible) tip.dataset.mxShow = '';
    if (p.enabled !== false && p.enableUserInput !== false) {
      attr(trigger,'aria-describedby',tip.id);
      if (rich || state.isPersistent) trigger.addEventListener('click',() => tip.togglePopover());
      else {
        for (const type of ['pointerenter','focus']) trigger.addEventListener(type,() => state.show());
        for (const type of ['pointerleave','blur']) trigger.addEventListener(type,() => state.dismiss());
      }
    }
    return append(document.createDocumentFragment(),trigger,tip);
  }
  Object.assign(M,{PullToRefresh,rememberPullToRefreshState,rememberScrollBarAdapter,
    ScrollBarDefaults:{ThumbWidth:3.64,EndPadding:3.46,ThumbMinLength:36,ThumbAlpha:.1,scrollBarColors:colors},
    TooltipAnchorPosition:enumeration('Above Below Left Right Start End'),
    TooltipDefaults:{PlainTooltipMaxWidth:200,PlainTooltipCornerRadius:12,RichTooltipMaxWidth:320,RichTooltipCornerRadius:16,richTooltipColors:colors},
    SnackbarDefaults:{CornerRadius:16,InsideMargin:12,ActionCornerRadius:50,snackbarColors:colors},
    VerticalScrollBar:p => scrollBar(p,false),HorizontalScrollBar:p => scrollBar(p,true),
    SnackbarHostState,SnackbarHost,Snackbar,SnackbarDuration:{Short:4000,Long:10000,Indefinite:Infinity,Custom:ms => ms},
    SnackbarResult:enumeration('ActionPerformed Dismissed'),rememberTooltipState,TooltipBox,RichTooltipBox:p => TooltipBox(p,true),
    PlainTooltip:p => box(p,'mx-rich mx-plain-tip'),RichTooltip});

  function captionButton(p,action,label) {
    const b = configure(element('button','',p.content ?? label),p);
    if (!p.onClick && action) b.dataset.window = action;
    if (action && !p.contentDescription) attr(b,'aria-label',action);
    return b;
  }
  function MiuixWindow(p) {
    const win = element('dialog','mx-window');
    const properties = M.MiuixWindowProperties(p.properties);
    const state = p.state;
    const size = state?.size, position = state?.position;
    css(win,'width',px(size?.width));
    css(win,'height',px(size?.height));
    if (position?.x != null && position.y != null) {
      Object.assign(win.style,{inset:'auto',left:px(position.x),top:px(position.y),margin:'0'});
    }
    win.classList.toggle('mx-maximized',state?.placement === 'Maximized');
    win.classList.toggle('mx-minimized',!!state?.isMinimized);
    if (p.transparent) win.style.backgroundColor = 'transparent';
    if (p.alwaysOnTop) win.style.zIndex = '1000';
    if (p.visible !== false) win.dataset.mxShow = '';
    if (p.resizable === false) win.style.resize = 'none';
    if (properties.moveable === false) win.dataset.fixed = '';
    css(win,'min-width',px(properties.minSize?.width));
    css(win,'min-height',px(properties.minSize?.height));
    append(win,typeof p.content === 'function' ? p.content(win) : p.content);
    if (p.title != null) attr(win,'aria-label',p.title);
    if (!win.querySelector(':scope > .mx-caption') && properties.captionBarHeight !== 0) {
      win.prepend(M.MiuixCaptionBar({content:span('mx-grow',p.title ?? 'Untitled')}));
    }
    const caption = win.querySelector(':scope > .mx-caption');
    if (caption) {
      css(caption,'height',px(properties.captionBarHeight));
      if (properties.captionButtonsVisible !== false && !caption.querySelector('button')) {
        if (properties.minimizeButtonEnabled !== false) caption.append(M.MiuixCaptionButtonMinimize());
        if (properties.maximizeOrRestoreButtonEnabled !== false) caption.append(M.MiuixCaptionButtonMaximize());
        caption.append(M.MiuixCaptionButtonClose());
      }
    }
    for (const button of caption?.querySelectorAll('button') ?? []) css(button,'height',px(properties.captionButtonHeight));
    if (p.onCloseRequest) win.addEventListener('close',() => p.onCloseRequest());
    for (const type of ['keydown','keyup']) {
      for (const [handler,capture] of [[p.onPreviewKeyEvent,true],[p.onKeyEvent,false]]) {
        if (handler) win.addEventListener(type,e => {
          if (handler(e)) { e.preventDefault(); e.stopPropagation(); }
        },capture);
      }
    }
    if (state || p.onVisibleChange) {
      const sync = () => {
        if (!state || !win.open) return;
        state.isMinimized = win.classList.contains('mx-minimized');
        state.placement = win.classList.contains('mx-maximized') ? 'Maximized' : 'Floating';
        if (state.isMinimized || state.placement !== 'Floating') return;
        const {width,height,x,y} = win.getBoundingClientRect();
        state.size = {width,height};
        state.position = {x,y};
      };
      const resize = state && new ResizeObserver(sync);
      if (state) win.addEventListener('lostpointercapture',sync);
      new MutationObserver(records => {
        if (records.some(r => r.attributeName === 'open')) {
          if (win.open) resize?.observe(win);
          else resize?.disconnect();
          p.onVisibleChange?.(win,win.open);
        }
        sync();
      }).observe(win,{attributes:true,attributeFilter:['open','class']});
    }
    if (p.onResizeEdgeChange && p.resizable !== false) {
      win.addEventListener('pointerdown',e => {
        if (e.target !== win || win.matches('.mx-minimized,.mx-maximized')) return;
        const rect = win.getBoundingClientRect(), rtl = win.matches(':dir(rtl)');
        if (rect.bottom-e.clientY > 16 || (rtl ? e.clientX-rect.left : rect.right-e.clientX) > 16) return;
        p.onResizeEdgeChange(win,rtl ? 'BottomLeft' : 'BottomRight');
        const events = new AbortController();
        for (const type of ['pointerup','pointercancel']) window.addEventListener(type,() => {
          events.abort();
          p.onResizeEdgeChange(win,'None');
        },{signal:events.signal});
      });
    }
    configure(win,{...p,visible:undefined});
    p.init?.(win);
    return win;
  }
  Object.assign(M,{MiuixWindow,MiuixDialogWindow:MiuixWindow,
    WindowResizeEdge:enumeration('None Left Top Right Bottom TopLeft TopRight BottomLeft BottomRight'),
    MiuixWindowProperties:(p={}) => ({captionBarHeight:32,captionButtonHeight:32,captionButtonsVisible:true,minimizeButtonEnabled:true,maximizeOrRestoreButtonEnabled:true,moveable:true,...p}),
    MiuixCaptionBar:p => box(p,'mx-caption'),WindowDraggableArea:(p={}) => box(p,'mx-caption'),
    MiuixCaptionButton:p => captionButton(p),MiuixCaptionButtonClose:(p={}) => captionButton(p,'close','×'),
    MiuixCaptionButtonMinimize:(p={}) => captionButton(p,'minimize','−'),
    MiuixCaptionButtonMaximize:(p={}) => captionButton(p,'maximize',p.maximized ? '❐' : '□')});

  // Modifiers operate on the actual element, not on a second rendering tree.
  function glassSurface(p={}) {
    return el => {
      if (p.enabled === false) return;
      el.classList.add('mx-glass');
      css(el,'background-color',p.containerColor ?? p.tint);
      configure(el,p);
    };
  }
  function blur(p={},progressive=false) {
    return el => {
      if (p.enabled === false) return;
      if (p.shape) configure(el,{shape:p.shape});
      if (p.backdrop && p.contentBlendMode === 'DstIn') {
        el.classList.add('mx-blur-text');
        el.mxTexture = p;
        return;
      }
      el.classList.add(progressive ? 'mx-progressive-blur' : 'mx-blur');
      const radius = typeof p === 'number' ? p : p.blurRadius ?? p.blurRadiusX ?? M.BlurDefaults.BlurRadius;
      css(el,'--mx-blur',px(radius));
    };
  }
  const Modifier = {
    then:(...modifiers) => el => modifiers.forEach(mod => mod(el)),
    padding:insideMargin => el => { el.style.padding = padding(insideMargin); },
    size:size => el => { el.style.width = el.style.height = px(size); },
    fillMaxWidth:() => el => { el.style.width = '100%'; },
    fillMaxSize:() => el => { el.style.width = el.style.height = '100%'; },
    layerBackdrop:backdrop => el => { el.mxBackdrop = backdrop; },
    glass:glassSurface,
    glassPanel:(p={}) => el => { el.classList.add('mx-panel'); glassSurface(p)(el); },
    glassShadow:p => el => configure(el,typeof p === 'string' ? {shadow:p} : p),
    glassPress:(p={}) => el => { if (p.enabled !== false) el.classList.add('mx-press'); },
    glassPopupAnchor:anchor => el => { (anchor.anchor ?? anchor).element = el; },
    glassPopupAnchorRow:anchor => el => { anchor.element = el; },
    glassPopupAnchorContent:anchor => el => { anchor.content = el; },
    glassPopupAnchorValue:anchor => el => { anchor.value = el; el.classList.add('mx-value'); },
    glassSearchBarTransition:({expanded,blurEnabled=true,barAlpha}) => el => {
      if (!matchMedia('(prefers-reduced-motion: reduce)').matches) el.style.transition = 'opacity .15s, scale .15s, filter .15s';
      el.style.opacity = value(barAlpha) ?? (expanded ? 0 : 1);
      el.style.scale = expanded ? '.9' : '1';
      el.style.filter = expanded && blurEnabled ? 'blur(8px)' : 'none';
      el.inert = expanded;
    },
    drawCheckerboard:({cellSizeDp=3,lightColor='#ccc',darkColor='#aaa'}={}) => el => {
      el.style.backgroundImage = `conic-gradient(${darkColor} 25%,${lightColor} 0 50%,${darkColor} 0 75%,${lightColor} 0)`;
      el.style.backgroundSize = `${px(2*cellSizeDp)} ${px(2*cellSizeDp)}`;
    },
    textureBlur:blur,textureEffect:() => el => el.classList.add('mx-texture'),
    progressiveTextureBlur:p => blur(p,true),progressiveTextureBlurBand:p => blur(p,true),
    edgeStroke:() => el => el.classList.add('mx-edge'),
    pressable:p => el => configure(el,p),
    overScrollOutOfBound:({isVertical=true,onOffsetChanged,isEnabled=true}={}) => el => {
      if (!value(isEnabled)) return;
      el.dataset.overscroll = isVertical ? 'vertical' : 'horizontal';
      if (onOffsetChanged) el.addEventListener('overscroll',e => onOffsetChanged(e.detail));
    },
    overScrollVertical:p => Modifier.overScrollOutOfBound({...p,isVertical:true}),
    overScrollHorizontal:p => Modifier.overScrollOutOfBound({...p,isVertical:false}),
    navSwipeDismiss:p => el => {
      const direction = p.direction ?? p;
      el.dataset.swipe = p.enabled === false ? 'none' : M.NavSwipeDirection[direction] ?? direction.toLowerCase();
    },
    navTransitionSource:p => el => { el.dataset.mxRoute = p.route ?? p; },
    squircleClip:p => el => { squircle(el,p); el.style.overflow = 'clip'; },
    squircleBackground:p => el => { squircle(el,p); css(el,'background-color',p.color); },
    squircleBorder:p => el => { squircle(el,p); el.style.border = `${px(p.width)} solid ${p.color}`; }
  };
  Modifier.squircleSurface = p => el => { Modifier.squircleBackground(p)(el); el.style.overflow = 'clip'; };
  for (const key of ['Clip','Background','Surface']) Modifier['absoluteSquircle'+key] = Modifier['squircle'+key];
  function GlassShape(radius) {
    if (typeof radius !== 'object') return {radius:px(radius)};
    if (radius.cornerRadius != null) return GlassShape(radius.cornerRadius);
    const {topStart,topEnd,bottomEnd,bottomStart,topLeft,topRight,bottomRight,bottomLeft} = radius;
    if (topStart != null) return {logical:[topStart,topEnd,bottomEnd,bottomStart].map(px)};
    return {radius:[topLeft,topRight,bottomRight,bottomLeft].map(px).join(' ')};
  }
  function squircle(el,p) {
    configure(el,{shape:{...GlassShape(p),squircle:true}});
  }
  Object.assign(M,{Modifier,GlassShape,GlassCapsule:() => GlassShape(9999),
    navigationBarBottomPadding:(enabled=true) => el => { if (enabled) el.style.paddingBottom = 'env(safe-area-inset-bottom)'; },
    rememberGlassSearchBarAlpha:expanded => ({get value() { return value(expanded) ? 0 : 1; }}),
    rememberNavSystemCornerRadius:M.getRoundedCorner,
    withSquircleCorners:(shape,enabled=true) => ({...shape,squircle:enabled}),
    rememberSquircleShape:shape => M.withSquircleCorners(shape),
    sanitizeSquircleCornerDp:n => n > 0 ? Math.min(n,1048576) : 0,
    isSquircleEnabled:() => CSS.supports('corner-shape','squircle'),
    glassPressScale:(side,density=1) => side > 0 ? Math.max(.9,1-10*density/side) : 1,
    folmeSpring:({damping,response,visibilityThreshold}) => ({dampingRatio:damping,stiffness:(2*Math.PI/response)**2,visibilityThreshold}),
    AccelerateEasing:(factor=1) => ({transform:t => t**(2*factor)}),DecelerateEasing:(factor=1) => ({transform:t => 1-(1-t)**(2*factor)})});
})();
