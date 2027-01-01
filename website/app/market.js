(() => {
  'use strict';
  const $ = selector => document.querySelector(selector);
  const navSlot = $('.mx-bar-slot');
  const bottomNav = navSlot.querySelector('nav');
  let mainNav = bottomNav;
  const stack = $('mx-stack');
  const pager = $('mx-pager');
  const detailPage = $('#detail');
  const articlePage = $('#today-detail');
  const count = new Intl.NumberFormat('en', { notation: 'compact', maximumFractionDigits: 1 });
  const localApps = [
    ['localsend/localsend', 'LocalSend', '跨平台局域网文件传输'],
    ['immich-app/immich', 'Immich', '把手机相册备份到私人服务器'],
    ['siyuan-note/siyuan', '思源笔记', '用双向链接整理笔记和知识库'],
    ['TeamNewPipe/NewPipe', 'NewPipe', '轻量视频播放器，支持后台播放'],
    ['rustdesk/rustdesk', 'RustDesk', '从手机远程访问电脑桌面'],
    ['ankidroid/Anki-Android', 'AnkiDroid', '用间隔重复记住单词和知识点'],
    ['thunderbird/thunderbird-android', 'Thunderbird', '在一个收件箱管理多个邮箱'],
  ];

  function load(key, fallback) {
    try { return JSON.parse(localStorage.getItem('appmarket.' + key)) ?? fallback; }
    catch { return fallback; }
  }
  function store(key, value) {
    try { localStorage.setItem('appmarket.' + key, JSON.stringify(value)); }
    catch { Miuix.snackbar('浏览器未允许保存，刷新页面后更改会丢失'); }
  }
  const wide = matchMedia('(min-width: 600px)');
  const rail = Miuix.GlassNavigationRail({
    expanded: load('navRailExpanded', false),
    items: Array.from(bottomNav.querySelectorAll('label'), label => ({
      label: label.textContent, controls: label.querySelector('input').value,
      icon: label.querySelector('mx-symbol').cloneNode(),
    })),
  });
  rail.setAttribute('aria-label', '主导航');
  for (const input of rail.querySelectorAll('input')) input.value = input.getAttribute('aria-controls');
  rail.addEventListener('expandedchange', event => store('navRailExpanded', event.detail));
  function layoutNavigation() {
    const next = wide.matches ? rail : bottomNav;
    if (next === mainNav) return;
    const current = mainNav.querySelector(':checked').value;
    next.querySelector(`input[value="${current}"]`).checked = true;
    next.inert = mainNav.inert;
    mainNav.replaceWith(next);
    mainNav = next;
    Miuix.init(navSlot);
  }
  wide.addEventListener('change', layoutNavigation);
  const favorites = new Map(load('favorites', []));
  let downloads = load('downloads', []);
  for (const app of favorites.values()) app.source ||= 'GitHub';
  for (const file of downloads) file.source ||= file.url.startsWith('https://gitlab.com/') ? 'GitLab' : 'GitHub';
  const apps = new Map(favorites);
  for (const app of catalog.apps) apps.set(app.repo, { ...app, source: 'GitHub', hasInstaller: true });
  for (const [repo, name, summary] of localApps) {
    apps.set(repo, { ...apps.get(repo), source: 'GitHub', repo, name, summary, icon: `icons/${repo.split('/')[0]}.png` });
  }
  apps.set('GitLab:FengGuan/AppMarket', {
    repo: 'FengGuan/AppMarket', name: 'AppMarket', source: 'GitLab', icon: 'logo.svg',
    summary: '聚合多个应用商店，统一搜索和下载 Android 应用。',
  });

  function element(tag, className, text) {
    const node = document.createElement(tag);
    if (className) node.className = className;
    if (text != null) node.textContent = text;
    return node;
  }
  function panel(node) {
    node.classList.add('mx-panel', 'mx-edge');
    node.dataset.shadow = 'regular';
  }
  document.querySelectorAll('main .mx-card').forEach(panel);
  function glassPanel(tag, className = '', text) {
    const node = element(tag, `mx-card ${className}`.trim(), text);
    panel(node);
    return node;
  }

  function symbol(name) {
    const node = document.createElement('mx-symbol');
    node.setAttribute('name', name);
    return node;
  }
  function icon(app) {
    const box = element('span', 'icon mx-squircle', (app.name || app.repo.split('/').at(-1))[0].toUpperCase());
    const src = app.icon || app.avatar;
    if (src && /^(?:https:\/\/|icons\/|logo\.svg$)/.test(src)) {
      const img = new Image();
      img.loading = 'lazy';
      img.referrerPolicy = 'no-referrer';
      img.alt = '';
      const fallback = box.textContent;
      img.onerror = () => { box.textContent = fallback; };
      const url = new URL(src, document.baseURI);
      if (url.hostname === 'avatars.githubusercontent.com') url.searchParams.set('s', 128);
      img.src = url.href;
      box.replaceChildren(img);
    }
    return box;
  }
  function formatSize(bytes) {
    const mb = bytes / 1048576;
    return mb < 1000 ? `${mb.toFixed(1)}MB` : `${(Math.floor(mb / 1024 * 10) / 10).toFixed(1)}GB`;
  }
  function onHold(button, action) {
    button.dataset.longpress = '';
    button.addEventListener('longpress', action);
    button.oncontextmenu = event => {
      event.preventDefault();
      if (event.pointerType !== 'touch') action();
    };
  }
  function loading() {
    const box = element('div', 'loading');
    box.setAttribute('role', 'status');
    box.setAttribute('aria-label', '加载中');
    box.append(element('span', 'mx-spinner'));
    return box;
  }
  function publisher(app) {
    return app.publisher || (['taptap', 'kuaibao'].includes(app.source) ? app.category : app.repo);
  }
  function card(id, rank, showSource = false) {
    const app = apps.get(id);
    const panel = glassPanel('div', 'app');
    panel.dataset.press = 'sink';
    const text = element('span', 'mx-grow');
    const title = element('span', 'app-title');
    const github = app.source === 'GitHub';
    title.append(element('b', 'mx-headline1', github ? app.repo : app.name || app.repo));
    if (showSource) {
      title.append(element('span', 'tag mx-footnote2', sources[app.source]));
    }
    text.append(title, element('small', 'mx-body2', github ? app.summary || app.repo : publisher(app)));
    const meta = element('small', 'meta');
    if (github) {
      if (app.stars != null) meta.append(symbol('Favorites'), ` ${count.format(app.stars)} `);
      if (app.date) meta.append(symbol('Recent'), ` ${app.date}`);
    } else meta.textContent = [app.version, app.size && formatSize(app.size)].filter(Boolean).join(' ');
    if (meta.childNodes.length) text.append(meta);
    appActions(panel, id, 'get', icon(app), text);
    if (!rank) return panel;
    const row = element('div', 'ranked');
    row.append(element('span', 'rank', rank), panel);
    return row;
  }

  const pages = { today: '今日', charts: '榜单', search: '搜索', settings: '设置' };
  const categories = {
    sources: ['来源设置', '选择今日、榜单和搜索的内容来源'],
    'search-settings': ['搜索', '搜索结果过滤与搜索历史'],
    'download-settings': ['下载', '浏览器下载与下载历史'],
    theme: ['主题', '外观与导航行为'], general: ['通用', '收藏与备份、关于'],
  };
  const titles = { ...pages, ...Object.fromEntries(Object.entries(categories).map(([id, row]) => [id, row[0]])),
    about: '关于', downloads: '下载历史', saved: '应用收藏', detail: '应用详情', 'today-detail': '今日推荐' };
  const defaults = {
    today: 'xiaomi', charts: 'xiaomi', searchSources: Object.keys(searchOptions),
    home: 'today', theme: 'auto', black: true, cardGlass: true, useSeed: false, seedColor: '', badges: 'brand',
    preview: false, history: true, exact: false, multiple: true, newer: true,
    record: true, bottom: 'float',
  };
  let activePage, temporarySource, searchController;
  let articleId;
  let games = true;
  let savedSource = 'all';
  const allSources = { all: '全部来源', ...sources };
  const choices = { today: todayOptions, charts: chartOptions, home: pages,
    theme: { auto: '跟随系统', light: '浅色', dark: '深色' },
    badges: { off: '关闭', plain: '普通', brand: '品牌卡片' },
    bottom: { float: '悬浮玻璃', bar: '固定底栏' } };
  function readSettings(incoming, strict = false) {
    const next = {};
    if (typeof incoming.badges === 'boolean') incoming = { ...incoming, badges: incoming.badges ? 'plain' : 'off' };
    if (!('cardGlass' in incoming)) incoming = { ...incoming, cardGlass: defaults.cardGlass };
    if (incoming.appCharts && Object.hasOwn(chartOptions, incoming.appCharts)) incoming = { ...incoming, charts: incoming.appCharts };
    // 旧版四色配置没有启用标记，不能据此自动开启取色。
    if ('accent' in incoming) incoming = { useSeed: false, seedColor: '', ...incoming };
    for (const [key, fallback] of Object.entries(defaults)) {
      const value = incoming[key];
      const valid = typeof value === typeof fallback &&
        (key !== 'seedColor' || !value || /^#[0-9a-f]{6}$/i.test(value)) &&
        (!choices[key] || Object.hasOwn(choices[key], value));
      if (strict && !valid) {
        const legacy = (['today', 'charts'].includes(key) && typeof value === 'string' && Object.hasOwn(sources, value)) || (key === 'home' && value === 'updates');
        if (!legacy) throw Error();
      }
      next[key] = valid ? value : fallback;
    }
    const selected = next.searchSources;
    if (!Array.isArray(selected) || !selected.length || new Set(selected).size !== selected.length ||
        selected.some(key => typeof key !== 'string' || !Object.hasOwn(sources, key))) {
      if (strict) throw Error();
      next.searchSources = defaults.searchSources;
    }
    next.searchSources = next.searchSources.filter(key => Object.hasOwn(searchOptions, key));
    if (!next.searchSources.length) next.searchSources = defaults.searchSources;
    // 旧版以勾选数组的顺序表示优先级。取消勾选不应丢掉已排好的顺序。
    const priority = Array.isArray(incoming.searchPriority) ? incoming.searchPriority : next.searchSources;
    next.searchPriority = [...new Set([...priority.filter(key => defaults.searchSources.includes(key)), ...defaults.searchSources])];
    return next;
  }
  const prefs = readSettings({ theme: load('theme', 'auto'), ...load('settings', {}) });
  function applySettings() {
    Miuix.setTheme(prefs.theme);
    const root = document.body;
    Miuix.setSeed(prefs.useSeed ? prefs.seedColor : null, root);
    accent.hidden = !prefs.useSeed;
    accentValue.textContent = prefs.seedColor || '默认';
    root.classList.toggle('amoled', prefs.black);
    root.classList.toggle('card-glass', prefs.cardGlass);
    bottomNav.className = prefs.bottom === 'bar' ? 'mx-navigation' : 'mx-nav';
    root.dataset.badges = prefs.badges;
  }
  function preference(key, value) {
    if (prefs[key] === value) return;
    prefs[key] = value;
    store('settings', prefs);
    applySettings();
    if (key === 'bottom' && value === 'float') Miuix.init(document.body);
    if (key === 'searchSources') temporarySource = null;
    if (key === 'history') renderRecent();
    if (['exact', 'multiple', 'newer', 'searchSources', 'searchPriority'].includes(key) && searchController) search(false);
    if (!choices[key]) return;
    const index = Object.keys(choices[key]).indexOf(value);
    for (const button of document.querySelectorAll(`[data-pref="${key}"]`)) {
      if (+button.value === index) continue;
      button.value = index;
      button.querySelector('.mx-value').textContent = choices[key][value];
      for (const item of button.mxPopup.querySelectorAll('[role=menuitemradio]')) {
        item.setAttribute('aria-checked', +item.value === index);
      }
    }
  }
  function dropdown(options, value, onChange, title, summary) {
    const keys = Object.keys(options);
    const button = Miuix.GlassDropdownPreference({
      title, summary, items: Object.values(options), selectedIndex: keys.indexOf(value),
    });
    if (!title) button.mxPopup.setAttribute('aria-label', '切换来源');
    button.onchange = () => onChange(keys[button.value]);
    return button;
  }
  function group(page, title, ...rows) {
    const box = glassPanel('div');
    if (title) $(page).append(element('h2', 'mx-subtitle', title));
    box.append(...rows);
    $(page).append(box);
  }
  function row(title, action, description) {
    const button = element(typeof action === 'string' ? 'a' : 'button', 'mx-row mx-arrow');
    const label = element('span', 'mx-grow', title);
    if (description) label.append(element('small', 'mx-summary', description));
    button.append(label);
    if (typeof action === 'string') button.href = '#/' + action;
    else button.onclick = action;
    return button;
  }
  function toggle(key, title, summary) {
    return Miuix.SwitchPreference({ title, summary, checked: prefs[key], onCheckedChange: value => preference(key, value) });
  }
  function setting(key, title, summary) {
    const button = dropdown(choices[key], prefs[key], value => preference(key, value), title, summary);
    button.dataset.pref = key;
    return button;
  }
  function sourceSummary() {
    if (prefs.searchSources.length === 1) return sources[prefs.searchSources[0]];
    return prefs.searchSources.length === defaults.searchSources.length ? '全部' : '聚合';
  }
  function configuredSources() {
    return prefs.searchPriority.filter(key => prefs.searchSources.includes(key));
  }
  function initSearchSources() {
    const selection = Miuix.GlassDropdownPreference({
      title: '搜索来源', summary: '搜索页使用的来源，可多选并发搜索',
      onDismissRequest() {
        const selected = items.filter(item => item.getAttribute('aria-checked') === 'true').map(item => item.value);
        if (!selected.length) {
          for (const item of items) item.setAttribute('aria-checked', prefs.searchSources.includes(item.value));
        } else if (selected.length !== prefs.searchSources.length || selected.some(key => !prefs.searchSources.includes(key))) {
          preference('searchSources', selected);
          refresh();
        }
      },
    });
    const items = defaults.searchSources.map(key => {
      const item = Miuix.GlassPopupItem({ text: sources[key], value: key, selected: prefs.searchSources.includes(key) });
      item.setAttribute('role', 'menuitemcheckbox');
      return item;
    });
    selection.mxPopup.append(...items);
    const list = element('div');
    const priority = Miuix.GlassDropdownPreference({
      title: '搜索来源优先级', summary: '同一应用被多个来源收录时，优先展示排在前面的来源',
      collapseOnSelection: false,
      onDismissRequest() {
        const order = Array.from(list.children, item => item.value);
        const current = configuredSources();
        if (order.every((key, i) => key === current[i])) return;
        preference('searchPriority', order.concat(prefs.searchPriority.filter(key => !order.includes(key))));
        priority.querySelector('.mx-value').textContent = sources[order[0]];
      },
    });
    priority.mxPopup.id = priority.dataset.mxOpen = 'priority';
    priority.mxPopup.append(list);
    function refresh() {
      selection.querySelector('.mx-value').textContent = sourceSummary();
      priority.hidden = prefs.searchSources.length < 2;
      const order = configuredSources();
      priority.querySelector('.mx-value').textContent = sources[order[0]];
      list.replaceChildren(...order.map(key => {
        const item = Miuix.GlassPopupItem({ text: sources[key], value: key });
        const handle = element('span', 'handle', '≡');
        handle.setAttribute('aria-hidden', 'true');
        item.append(handle);
        item.title = '长按或按住右侧 ≡ 拖动排序，也可用 Alt + ↑ / ↓';
        return item;
      }));
    }
    refresh();
    enablePriorityDrag(list);
    $('#sources .mx-card').append(selection, priority);
  }
  function enablePriorityDrag(list) {
    list.onkeydown = event => {
      if (!event.altKey || !['ArrowUp', 'ArrowDown'].includes(event.key)) return;
      event.preventDefault();
      event.stopPropagation();
      const item = event.target;
      if (event.key === 'ArrowUp') item.previousElementSibling?.before(item);
      else item.nextElementSibling?.after(item);
      item.focus();
    };
    list.oncontextmenu = event => event.preventDefault();
    list.addEventListener('touchmove', event => {
      if (event.cancelable && list.querySelector('.dragging')) event.preventDefault();
    }, { passive: false });
    list.onpointerdown = event => {
      const item = event.target.closest('button');
      if (!item || event.button || !event.isPrimary) return;
      const viewport = list.parentElement;
      const start = event.clientY;
      const height = item.offsetHeight;
      const index = [...list.children].indexOf(item);
      const scroll = viewport.scrollTop;
      const begin = () => item.classList.add('dragging');
      const timer = event.target.closest('.handle') ? begin() : setTimeout(begin, 400);
      list.setPointerCapture(event.pointerId);
      list.onpointermove = move => {
        if (move.pointerId !== event.pointerId) return;
        const dy = move.clientY - start;
        if (!item.classList.contains('dragging')) {
          if (Math.abs(dy) > 6) clearTimeout(timer);
          return;
        }
        const bounds = viewport.getBoundingClientRect();
        if (move.clientY < bounds.top + 24) viewport.scrollTop -= 12;
        if (move.clientY > bounds.bottom - 24) viewport.scrollTop += 12;
        const offset = dy + viewport.scrollTop - scroll;
        const to = Math.max(0, Math.min(list.children.length - 1, index + Math.round(offset / height)));
        const target = list.children[to];
        if (target !== item) {
          if (target.offsetTop < item.offsetTop) target.before(item);
          else target.after(item);
        }
        item.style.translate = `0 ${offset - (to - index) * height}px`;
      };
      list.onlostpointercapture = () => {
        clearTimeout(timer);
        item.classList.remove('dragging');
        item.style.translate = '';
        list.onpointermove = list.onlostpointercapture = null;
      };
    };
  }
  const accentValue = element('span', 'mx-value');
  const accent = Miuix.ArrowPreference({ title: '强调色', endActions: accentValue });
  accent.dataset.mxOpen = 'color-picker';
  function initColorPicker() {
    const dialog = $('#color-picker');
    const preview = $('#color-preview');
    const panel = $('#sv');
    const hue = dialog.querySelector('mx-color');
    const presets = dialog.querySelector('.mx-palette');
    let h, s, v;
    function draw() {
      const color = Miuix.Hsv({ h, s, v }).toColor().slice(0, 7).toUpperCase();
      preview.value = color;
      preview.style.setProperty('--color', color);
      panel.style.setProperty('--hue', `hsl(${h} 100% 50%)`);
      panel.style.setProperty('--s', s + '%');
      panel.style.setProperty('--v', v + '%');
      for (const input of presets.children) input.checked = input.value === color;
    }
    function pick(color) {
      ({ h, s, v } = Miuix.toHsv(color));
      hue.value = Miuix.Hsv({ h, s: 100, v: 100 }).toColor();
      draw();
    }
    for (const color of ['#5B7CFF', '#32ADE6', '#00C8BE', '#34C759', '#7ED321', '#F7B500',
                         '#FF9500', '#F65E5E', '#FF2D55', '#AF52C2', '#5856D6', '#8E8E93']) {
      const input = element('input');
      input.type = 'radio';
      input.name = 'preset';
      input.value = color;
      input.setAttribute('aria-label', color);
      input.style.setProperty('--swatch', color);
      input.onchange = () => pick(color);
      presets.append(input);
    }
    hue.oninput = event => { h = event.target.valueAsNumber; draw(); };
    hue.querySelector('label:not([hidden]) input').setAttribute('aria-label', '色相');
    const clamp = n => Math.max(0, Math.min(100, n));
    panel.onpointerdown = panel.onpointermove = event => {
      if (event.type === 'pointerdown') panel.setPointerCapture(event.pointerId);
      else if (!panel.hasPointerCapture(event.pointerId)) return;
      const rect = panel.getBoundingClientRect();
      s = clamp(100 * (event.clientX - rect.left) / rect.width);
      v = clamp(100 * (rect.bottom - event.clientY) / rect.height);
      draw();
    };
    panel.onkeydown = event => {
      if (!event.key.startsWith('Arrow')) return;
      event.preventDefault();
      s = clamp(s + (event.key === 'ArrowRight') - (event.key === 'ArrowLeft'));
      v = clamp(v + (event.key === 'ArrowUp') - (event.key === 'ArrowDown'));
      draw();
    };
    accent.onclick = () => pick(prefs.seedColor || getComputedStyle(document.body).getPropertyValue('--mx-primary').trim());
    dialog.querySelector('form').onsubmit = event => {
      const action = event.submitter?.value;
      if (action === 'ok' || action === 'default') preference('seedColor', action === 'ok' ? preview.value : '');
    };
  }
  function initSettings() {
    group('#settings', '', ...Object.entries(categories).map(([key, [name, desc]]) => row(name, key, desc)));
    group('#sources', '', setting('today', '今日来源', '用于今日页的内容'), setting('charts', '榜单来源', '游戏与应用榜单的来源'));
    initSearchSources();
    $('#sources').append(element('p', 'hint', 'GitHub 与 LSPosed 联网查询，其余来源检索发布时的商店目录。'));
    group('#search-settings', '', toggle('newer', '优先显示较新版本', '合并同一应用时优先选择较高版本，无法比较时按来源优先级选择'),
      toggle('multiple', '显示同应用的多个来源', '关闭后合并不同商店中包名相同的结果'),
      toggle('exact', '精确搜索', '仅保留名称或包名命中的结果'), toggle('history', '记录搜索历史'),
      row('清空搜索历史', clearSearch));
    const records = row('下载历史', 'downloads', '按日期查看每次发起的下载');
    group('#download-settings', '', toggle('preview', '显示预览版', '在项目详情中列出预发布版本'), toggle('record', '保存下载历史'), records);
    $('#download-settings').append(element('p', 'hint', '下载交给浏览器处理，安装请在设备上打开已下载的 APK。'));
    group('#theme', '启动页', setting('home', '首页'));
    group('#theme', '外观', setting('theme', '深色模式'), toggle('black', '深色使用纯黑背景'),
      toggle('cardGlass', '卡片柔光玻璃'), setting('badges', '来源显示'), toggle('useSeed', '使用自定义取色', '网页版仅支持手动选色'), accent);
    group('#theme', '底栏', setting('bottom', '底栏样式'));
    group('#general', '收藏与备份', row('应用收藏', 'saved'), row('备份配置', () => saveJson('settings', prefs)),
      row('恢复配置', () => readFile('settings')));
    group('#general', '应用与设备', row('关于', 'about', '项目地址与开放源代码许可'));
    $('#general').append(element('p', 'hint', '设置、收藏与历史记录仅保存在当前浏览器。配置备份不包含收藏和历史。'));
  }
  function quick(page) {
    const bar = $(`[data-quick=${page}]`);
    const choice = page === 'search' ? temporarySource || (prefs.searchSources.length > 1 ? 'multi' : prefs.searchSources[0])
      : page === 'saved' ? savedSource : prefs[page];
    const options = page === 'search' && prefs.searchSources.length > 1 ? { multi: sourceSummary(), ...searchOptions }
      : page === 'saved' ? allSources : choices[page] || searchOptions;
    const button = dropdown(options, choice, value => {
      if (page === 'search') {
        temporarySource = value === 'multi' ? null : value;
        search(false);
      } else if (page === 'saved') {
        savedSource = value;
        renderSaved();
      } else {
        preference(page, value);
        renderFeed(page);
      }
    });
    if (choices[page]) button.dataset.pref = page;
    bar.replaceChildren(button);
  }

  function rememberApp(app) {
    const id = appKey(app);
    if (!app.online || !apps.has(id)) apps.set(id, app);
    return id;
  }
  // 与客户端 ImageColors.kt 一致：24×24 采样、每通道 4 位分桶，主色亮度固定为 45%。
  function coverColor(image) {
    const canvas = document.createElement('canvas');
    canvas.width = canvas.height = 24;
    const ctx = canvas.getContext('2d');
    ctx.drawImage(image, 0, 0, 24, 24);
    const pixels = ctx.getImageData(0, 0, 24, 24).data;
    const buckets = new Map();
    for (let i = 0; i < pixels.length; i += 4) {
      const r = pixels[i], g = pixels[i + 1], b = pixels[i + 2];
      if (pixels[i + 3] < 128 || Math.max(r, g, b) < 24 || Math.min(r, g, b) > 240) continue;
      const key = ((r & 240) << 4) | (g & 240) | (b >> 4);
      if (!buckets.has(key)) buckets.set(key, { n: 0, r: 0, g: 0, b: 0 });
      const bucket = buckets.get(key);
      bucket.n++;
      bucket.r += r;
      bucket.g += g;
      bucket.b += b;
    }
    let best;
    for (const entry of buckets.values()) if (!best || entry.n > best.n) best = entry;
    if (!best) return 'var(--mx-primary)';
    const rgb = [best.r, best.g, best.b].map(v => Math.floor(v / best.n));
    const lightness = (Math.max(...rgb) + Math.min(...rgb)) / 2;
    const scale = 0.45 * 255 / Math.min(lightness, 255 - lightness);
    return `rgb(${rgb.map(v => (v - lightness) * scale + 0.45 * 255).join(' ')})`;
  }
  function coverImage(owner, source, url, eager, onError) {
    const image = new Image();
    image.alt = '';
    image.loading = eager ? 'eager' : 'lazy';
    // 小米、好游快爆的封面不允许跨域取色，直接显示，避免先失败再下载。
    if (!['xiaomi', 'kuaibao'].includes(source)) image.crossOrigin = 'anonymous';
    image.referrerPolicy = 'no-referrer';
    const spinner = element('span', 'mx-spinner');
    image.onload = () => {
      spinner.remove();
      if (image.crossOrigin) owner.style.setProperty('--cover-color', coverColor(image));
    };
    image.onerror = () => {
      if (image.crossOrigin) {
        image.removeAttribute('crossorigin');
        image.src = url;
      } else {
        spinner.remove();
        image.remove();
        onError();
      }
    };
    image.src = url;
    return [image, spinner];
  }
  const downloadsCount = new Intl.NumberFormat('zh-CN', { notation: 'compact', maximumFractionDigits: 1 });
  function awardLabel(award, title, app) {
    return title && title.trim() !== app?.name?.trim() ? `${award} · ${title.trim()}` : award;
  }
  function featureApp(app, title) {
    const row = element('span', 'feature-app');
    const info = element('span', 'mx-grow');
    if (app) {
      const summary = [app.category, app.downloads && `${downloadsCount.format(app.downloads)}次安装`].filter(Boolean).join(' | ');
      info.append(element('b', 'mx-headline1', app.name), element('small', 'mx-body2', summary || app.publisher || app.repo));
      row.append(icon(app));
    } else info.append(element('b', 'mx-headline1', title));
    row.append(info);
    return row;
  }
  function feature(article, index, source, app) {
    const button = glassPanel('button', 'feature');
    if (source === 'xiaomi') button.classList.add('full-cover');
    button.dataset.today = `${source}:${article.id}`;
    button.dataset.press = 'sink';
    const cover = element('span', 'cover');
    cover.append(...coverImage(button, source, article.cover || app?.icon, index === 0, () => cover.remove()));
    const editorial = element('span', 'editorial');
    if (article.award) editorial.append(element('small', 'mx-body2', awardLabel(article.award, article.title, app)));
    editorial.append(element('strong', 'mx-title3', article.summary || article.title));
    if (!article.hideText) cover.append(editorial);
    const row = featureApp(article.apps.length === 1 ? app : null, article.title);
    if (source === 'xiaomi') row.classList.add('mx-glass');
    button.append(cover, row);
    return button;
  }
  const feedRequests = {};
  const chartGroups = {};
  function chartTabs(target, options, active, select) {
    target.hidden = options.length < 2;
    target.replaceChildren();
    if (target.hidden) return;
    for (const name of options) {
      const label = element('label', '', name.split('/').at(-1));
      const input = element('input');
      input.type = 'radio';
      input.name = target.id;
      input.checked = name === active;
      input.onchange = () => select(name);
      label.prepend(input);
      target.append(label);
    }
    const selected = target.querySelector(':checked').parentElement;
    const center = selected.offsetLeft + selected.offsetWidth / 2;
    if (target.id === 'chart-kind') target.style.setProperty('--indicator', `${center - 14}px`);
    else target.scrollLeft = center - target.clientWidth / 2;
  }
  function showChartKind(git) {
    const kinds = git ? ['发现', '排行榜'] : ['游戏榜', '软件榜'];
    chartTabs($('#chart-kind'), kinds, kinds[games ? 0 : 1], name => {
      games = name === kinds[0];
      renderFeed('charts');
    });
  }
  async function renderFeed(page, group) {
    const today = page === 'today';
    const source = prefs[page];
    // MarketSourceRepositoryImpl：TapTap 只有游戏榜，应用分区走小米目录。
    const useXiaomi = !today && !games && source === 'taptap';
    const git = source === 'GitHub';
    const target = today ? $('#feed') : $('#ranking');
    target.dataset.source = source;
    feedRequests[page]?.abort();
    const controller = feedRequests[page] = new AbortController();
    target.replaceChildren();
    if (!today) {
      $('#next-chart').hidden = true;
      $('#chart-date').textContent = '';
      if (!group) {
        showChartKind(git);
        $('#groups').hidden = true;
      }
    }
    const message = element('p', 'hint');
    target.append(loading());
    try {
      const data = git ? catalog : await directory(useXiaomi ? 'xiaomi' : source);
      if (controller.signal.aborted) return;
      if (today) {
        if (!data.articles?.length) throw Error('该来源暂无推荐。');
        target.replaceChildren(...data.articles.map((article, i) => feature(article, i, source, data.apps[article.apps[0]])));
        return;
      }
      const section = git ? (games ? '发现' : '排行榜') : (games ? '游戏' : '应用');
      const index = git ? data.charts : data.groups;
      const groups = Object.keys(index).filter(name => name.split('/')[0] === section);
      const key = source + '/' + section;
      group ||= chartGroups[key];
      if (!groups.includes(group)) group = groups[0];
      const rows = (index[group] || []).map(id => git ? apps.get(id) : data.apps[id]);
      chartGroups[key] = group;
      chartTabs($('#groups'), groups, group, name => renderFeed('charts', name));
      $('#chart-date').textContent = [git ? 'Komi Android 榜单' : useXiaomi ? '小米应用榜' : '', data.date].filter(Boolean).join(' · ');
      if (!rows.length) { message.textContent = '未找到结果'; target.replaceChildren(message); return; }
      target.replaceChildren();
      const more = $('#next-chart');
      function append() {
        const start = target.childElementCount;
        for (const app of rows.slice(start, start + 50)) target.append(card(rememberApp(app), target.childElementCount + 1));
        more.hidden = target.childElementCount >= rows.length;
      }
      more.onclick = append;
      append();
    } catch (error) {
      if (controller.signal.aborted) return;
      target.replaceChildren(message);
      message.textContent = errorText(error);
      const retry = element('button', 'mx-btn mx-flat', '重新加载');
      retry.onclick = () => renderFeed(page, group);
      message.append(retry);
    }
  }

  const query = $('input[type=search]');
  const results = $('#results');
  const status = $('#status');
  const more = $('#more');
  let recent = load('recent', []);
  function renderRecent() {
    const section = $('#search-history');
    section.hidden = !!query.value.trim() || !prefs.history || !recent.length;
    if (section.hidden) return $('#recent').replaceChildren();
    $('#recent').replaceChildren(...recent.map(word => {
      const chip = element('span', 'mx-btn mx-glass');
      const label = element('button', '', word);
      label.onclick = () => { query.value = word; search(); };
      const remove = element('button', 'remove-word');
      remove.setAttribute('aria-label', `删除历史记录：${word}`);
      remove.append(symbol('Close1'));
      remove.hidden = true;
      remove.onclick = () => {
        recent = recent.filter(item => item !== word);
        store('recent', recent);
        renderRecent();
      };
      onHold(label, () => {
        const previous = $('#recent .remove-word:not([hidden])');
        if (previous) previous.hidden = true;
        remove.hidden = false;
      });
      label.onkeydown = event => { if (event.key === 'Delete') remove.click(); };
      chip.append(label, remove);
      return chip;
    }));
  }
  function clearSearch() {
    confirmAction('确定清空全部搜索历史？', '清除当前浏览器中的全部搜索记录。', () => {
      recent = [];
      store('recent', recent);
      renderRecent();
    });
  }
  function searchSources() {
    return temporarySource ? [temporarySource] : configuredSources();
  }
  function resetSearch() {
    searchController?.abort();
    searchController = null;
    more.hidden = true;
    renderRecent();
    $('#official').replaceChildren();
    results.replaceChildren();
    status.textContent = '';
  }
  function search(record = true) {
    resetSearch();
    const q = query.value.trim();
    if (!q) return;
    if (record && prefs.history) {
      recent = [q, ...recent.filter(word => word !== q)].slice(0, 20);
      store('recent', recent);
    }
    const controller = searchController = new AbortController();
    const keys = searchSources();
    const found = new Map(keys.map(key => [key, []]));
    if (found.has('GitHub')) {
      const keyword = q.toLowerCase();
      const local = [...apps.values()].filter(app => app.source === 'GitHub' && !app.online && matches(app, keyword, prefs.exact));
      found.set('GitHub', local.map(app => app.repo));
    }
    const failed = new Set();
    const next = new Map(keys.map(key => [key, 1]));
    const snapshots = keys.filter(key => indexed.includes(key));
    for (const key of snapshots) {
      if (!officialSearch[key]) continue;
      const link = element('a', 'mx-btn', `在${sources[key]}搜索`);
      link.href = officialSearch[key] + encodeURIComponent(q);
      link.target = '_blank';
      link.rel = 'noopener';
      $('#official').append(link);
    }
    function render(pending) {
      const rows = new Map();
      for (const id of Array.from(found.values()).flat()) {
        const app = apps.get(id);
        const key = !prefs.multiple && indexed.includes(app.source) && !['taptap', 'kuaibao'].includes(app.source) ? app.repo.toLowerCase() : id;
        const previous = apps.get(rows.get(key));
        if (!previous || (prefs.newer && isNewer(app.version, previous.version))) rows.set(key, id);
      }
      results.replaceChildren(...Array.from(rows.values(), id => card(id, null, keys.length > 1)));
      if (pending && !rows.size) results.append(loading());
      const messages = !pending && !rows.size ? ['未找到结果'] : [];
      if (snapshots.length && !pending) messages.push(`${snapshots.length === 1 ? sources[snapshots[0]] : snapshots.length + ' 个来源'}仅检索站内目录`);
      if (failed.size) messages.push(`${[...failed].map(key => sources[key]).join('、')}加载失败，请重试`);
      status.textContent = messages.join(' · ');
      more.hidden = pending || !next.size;
    }
    function append() {
      let pending = next.size;
      render(pending);
      next.forEach(async (page, key) => {
        try {
          const data = await searchSource(key, q, page, prefs.exact, controller.signal);
          if (controller.signal.aborted) return;
          found.get(key).push(...data.items.map(rememberApp));
          if (data.more) next.set(key, page + 1);
          else next.delete(key);
          failed.delete(key);
        } catch {
          if (controller.signal.aborted) return;
          failed.add(key);
          next.delete(key);
        }
        render(--pending);
      });
    }
    more.onclick = append;
    append();
  }
  query.oninput = () => { if (query.value.trim()) renderRecent(); else resetSearch(); };
  $('#search form').onsubmit = event => { event.preventDefault(); search(); query.blur(); };
  $('#cancel-search').onclick = () => {
    query.value = '';
    resetSearch();
    document.activeElement.blur();
  };
  $('#clear-search').onclick = clearSearch;

  function confirmAction(title, text, action) {
    const dialog = $('#confirm');
    $('#question').textContent = title;
    $('#explain').textContent = text;
    dialog.returnValue = '';
    dialog.onclose = () => { if (dialog.returnValue === 'ok') action(); };
    dialog.showModal();
  }
  function saveJson(type, data) {
    const url = URL.createObjectURL(new Blob([JSON.stringify(data, null, 2)], { type: 'application/json' }));
    const link = element('a');
    link.href = url;
    link.download = `AppMarket-${type}.json`;
    link.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  }
  function restoreSettings(text) {
    const next = readSettings(JSON.parse(text), true);
    confirmAction('恢复配置？', `将覆盖网页端偏好设置。搜索来源：${next.searchSources.map(key => sources[key]).join('、')}。不更改收藏与历史。`, () => {
      store('settings', next);
      location.reload();
    });
  }
  function readFile(type) {
    const file = $('#file');
    file.value = '';
    file.onchange = async () => {
      if (!file.files.length) return;
      try {
        const text = await file.files[0].text();
        if (type === 'settings') restoreSettings(text);
        else importFavorites(text);
      } catch { Miuix.snackbar('无法导入，请检查 JSON 文件'); }
    };
    file.click();
  }
  function favoriteEntry(app) {
    const project = ['GitHub', 'GitLab'].includes(app.source);
    return { source: app.source.toUpperCase(), appId: app.appId || 0,
      packageName: project ? 'github-repo:' + app.repo : ['taptap', 'kuaibao'].includes(app.source) ? '' : app.repo,
      displayName: app.name || app.repo.split('/').at(-1) };
  }
  function importFavorites(text) {
    const data = JSON.parse(text);
    if (!Array.isArray(data)) throw Error();
    const additions = new Map();
    for (const item of data) {
      const source = Object.keys(sources).find(key => key.toUpperCase() === item?.source);
      if (!source || typeof item.packageName !== 'string' || typeof item.displayName !== 'string') continue;
      const appId = Number.isSafeInteger(item.appId) && item.appId > 0 ? item.appId : 0;
      const repo = ['taptap', 'kuaibao'].includes(source) ? String(appId) : item.packageName.replace(/^github-repo:/, '');
      if (source === 'GitHub' || source === 'GitLab') {
        if (!/^[\w-][\w.-]*(\/[\w-][\w.-]*)+$/.test(repo)) continue;
      } else if (!/^[\w.]+$/.test(repo) || (['taptap', 'kuaibao', 'huawei', 'wandoujia'].includes(source) && !appId)) continue;
      const app = { source, repo, appId, name: item.displayName || repo };
      const id = appKey(app);
      if (!favorites.has(id)) additions.set(id, apps.get(id) || app);
    }
    if (!additions.size) return Miuix.snackbar('没有可新增的收藏，已跳过重复或不支持的条目');
    for (const [id, app] of [...additions].reverse()) {
      favorites.set(id, app);
      apps.set(id, app);
    }
    saveFavorites();
    Miuix.snackbar(`新增 ${additions.size} 项，跳过 ${data.length - additions.size} 项`);
  }
  let selection = '';
  function saveFavorites() {
    store('favorites', [...favorites]);
    if (activePage === 'saved') renderSaved();
  }
  function selectedSaved() {
    return Array.from(document.querySelectorAll('#favorites input:checked'), el => el.value);
  }
  function savedTitle() {
    const title = selection ? `${titles.saved} (${selectedSaved().length})` : titles.saved;
    $('#saved h1').textContent = $('#saved .mx-compact-title').textContent = title;
    $('#all-saved').checked = !!selection && !$('#favorites input:not(:checked)');
  }
  function recordText(title, subtitle, source) {
    const label = element('span', 'mx-grow');
    const name = element('span', 'app-title');
    name.append(element('b', 'mx-headline1', title));
    const detail = element('span', 'subtitle');
    const badge = element('span', 'tag', sources[source]);
    badge.style.setProperty('--brand', sourceColors[source]);
    (prefs.badges === 'brand' ? detail : name).append(badge);
    detail.append(element('small', 'mx-body2', subtitle));
    label.append(name, detail);
    return label;
  }
  function renderSaved(heldId) {
    const list = $('#favorites');
    list.replaceChildren();
    $('#selection').hidden = !selection;
    $('#saved .quick').hidden = $('#favorite-actions').hidden = !!selection;
    $('#confirm-selection').textContent = selection === 'remove' ? '移除' : '导出';
    for (const id of [...favorites.keys()].reverse()) {
      const app = apps.get(id);
      if (savedSource !== 'all' && savedSource !== app.source) continue;
      const button = element('button', 'record');
      const name = app.name || app.repo.split('/').at(-1);
      button.append(icon(app), recordText(name, app.repo, app.source));
      const wrapper = element('div', 'mx-row');
      wrapper.append(button);
      if (selection) {
        const box = element('input', 'mx-check');
        box.type = 'checkbox';
        box.value = id;
        box.checked = id === heldId;
        box.setAttribute('aria-label', name);
        box.onchange = savedTitle;
        button.onclick = () => box.click();
        wrapper.append(box);
      } else {
        button.dataset.app = id;
        onHold(button, () => { selection = 'remove'; renderSaved(id); });
      }
      list.append(wrapper);
    }
    savedTitle();
    $('#saved .empty').hidden = !!list.childElementCount;
    $('#saved .empty').textContent = favorites.size ? '当前来源暂无收藏' : '暂未收藏应用';
  }
  $('#favorite-menu').onclick = async event => {
    const action = event.target.closest('button')?.value;
    if (!action) return;
    if (action === 'import') return readFile('favorites');
    if (action === 'paste') {
      try { importFavorites(await navigator.clipboard.readText()); }
      catch { Miuix.snackbar('请允许读取剪贴板，并检查收藏 JSON'); }
      return;
    }
    if (!$('#favorites').childElementCount) return Miuix.snackbar('当前来源暂无收藏');
    selection = action;
    renderSaved();
  };
  $('#all-saved').onchange = event => {
    for (const box of document.querySelectorAll('#favorites input')) box.checked = event.target.checked;
    savedTitle();
  };
  $('#cancel-selection').onclick = () => { selection = ''; renderSaved(); };
  $('#confirm-selection').onclick = async () => {
    const ids = selectedSaved();
    if (!ids.length) return Miuix.snackbar('请至少选择一个应用');
    if (selection === 'remove') {
      confirmAction('取消收藏？', `将移除选中的 ${ids.length} 个应用。`, () => {
        ids.forEach(id => favorites.delete(id));
        selection = '';
        saveFavorites();
      });
      return;
    }
    const entries = ids.map(id => favoriteEntry(apps.get(id)));
    if (selection === 'copy') {
      try { await navigator.clipboard.writeText(JSON.stringify(entries)); Miuix.snackbar('收藏已复制'); }
      catch { return Miuix.snackbar('无法访问剪贴板，请改用文件导出'); }
    } else saveJson('favorites', entries);
    selection = '';
    renderSaved();
  };

  const release = $('#release');
  const save = $('#save');
  const selector = $('#versions');
  let currentId, releaseController;
  function showStar() {
    const saved = favorites.has(currentId);
    save.setAttribute('aria-pressed', saved);
    save.setAttribute('aria-label', saved ? '取消收藏' : '收藏');
  }
  save.onclick = () => {
    if (favorites.has(currentId)) favorites.delete(currentId);
    else favorites.set(currentId, apps.get(currentId));
    saveFavorites();
    showStar();
  };
  const appMore = $('#app-more');
  $('#other-store').onclick = () => {
    const { source, repo } = apps.get(currentId);
    if (/Android/i.test(navigator.userAgent)) location.href = `market://details?id=${encodeURIComponent(repo)}`;
    else window.open(appPage({ source: source === 'tencent' ? 'xiaomi' : 'tencent', repo }), '_blank', 'noopener,noreferrer');
  };
  $('#version-history').onclick = () => {
    if (selector.hidden) {
      const pkg = apps.get(currentId).repo;
      window.open(`https://www.wandoujia.com/apps/${encodeURIComponent(pkg)}/history`, '_blank', 'noopener,noreferrer');
      return;
    }
    selector.scrollIntoView({ block: 'center' });
    selector.focus();
  };
  $('#share').onclick = async () => {
    const app = apps.get(currentId);
    const url = appPage(app);
    try {
      if (navigator.share) await navigator.share({ title: app.name || app.repo, url });
      else { await navigator.clipboard.writeText(url); Miuix.snackbar('已复制链接'); }
    } catch (error) {
      if (error.name !== 'AbortError') Miuix.snackbar('请长按项目链接复制');
    }
  };
  function downloadAnchor(app, file, className, text) {
    const link = element('a', className, text);
    link.target = '_blank';
    link.rel = 'noopener noreferrer';
    link.href = file.url;
    link.onclick = () => {
      if (!prefs.record) return;
      const { source, repo, appId, name, icon, avatar } = app;
      downloads.unshift({ ...file, source, repo, appId, displayName: name, icon: icon || avatar, timestamp: Date.now() });
      downloads.length = Math.min(downloads.length, 50);
      store('downloads', downloads);
    };
    return link;
  }
  function apkButton(app, className) {
    if (!app.downloadUrl?.startsWith('https://')) return null;
    const name = `${app.repo}.apk`;
    const link = downloadAnchor(app, { name, url: app.downloadUrl, version: app.version, size: app.size }, className, '下载');
    link.download = name;
    return link;
  }
  function appActions(row, id, style, ...content) {
    const app = apps.get(id);
    const details = element('button', 'app-details');
    details.dataset.app = id;
    details.append(...content);
    row.append(details);
    const link = apkButton(app, `${style} download`);
    if (link) row.append(link);
    else {
      const downloadable = app.apk || app.hasInstaller;
      details.append(element('span', downloadable ? `${style} download` : style, downloadable ? '下载' : '查看'));
    }
  }
  function downloadLink(app, file, version, caption, action = symbol('Download')) {
    const link = downloadAnchor(app, { ...file, version }, 'mx-row');
    const label = element('span', 'mx-grow', file.name);
    label.append(element('small', 'mx-summary', caption));
    link.append(label, action);
    return link;
  }
  function showDownloads() {
    const historyList = $('#history');
    historyList.replaceChildren();
    $('#clear').hidden = !downloads.length;
    if (!downloads.length) return historyList.append(element('p', 'empty', '暂无下载记录'));
    const today = new Date();
    const yesterday = new Date();
    yesterday.setDate(today.getDate() - 1);
    let lastDay, list;
    for (const file of downloads) {
      const date = file.timestamp ? new Date(file.timestamp) : null;
      const day = date?.toDateString();
      if (!list || day !== lastDay) {
        const title = !date ? '更早' : day === today.toDateString() ? '今天' : day === yesterday.toDateString() ? '昨天'
          : date.toLocaleDateString('zh-CN', { dateStyle: 'long' });
        list = glassPanel('div');
        historyList.append(element('h2', 'mx-subtitle', title), list);
        lastDay = day;
      }
      const known = apps.get(appKey(file));
      const name = file.displayName || known?.name || file.name;
      const version = file.version && 'v' + file.version.replace(/^v/i, '');
      const size = file.size > 0 && formatSize(file.size);
      const subtitle = [version, size].filter(Boolean).join(' · ') || file.repo;
      const button = element('button', 'record');
      const status = element('span', 'mx-body2', '已发起下载');
      if (date) status.append(element('time', '', date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit' })));
      button.append(icon({ name, icon: file.icon || known?.icon }), recordText(name, subtitle, file.source), status);
      button.dataset.mxOpen = 'download-detail';
      button.onclick = () => {
        $('#download-title').textContent = name;
        const fields = $('#download-fields');
        fields.replaceChildren();
        const rows = [[file.repo.includes('/') ? '仓库' : '包名', file.repo], ['操作类型', '下载'], ['状态', '已发起下载'],
          ['版本名称', version], ['大小', size], ['时间', date?.toLocaleString('zh-CN')], ['下载方式', '浏览器']];
        for (const [label, value] of rows) {
          if (!value) continue;
          const line = element('div', 'info-line', label);
          line.append(element('span', '', value));
          fields.append(line);
        }
        const source = element('button', 'info-line', '来源');
        source.append(element('span', '', `${sources[file.source]} · 查看应用详情 ›`));
        source.onclick = async () => {
          $('#download-detail').close();
          const { repo, source, appId } = file;
          let app = known;
          if (!app && indexed.includes(source)) {
            try { app = (await directory(source)).apps.find(item => item.repo === repo); }
            catch (error) { return Miuix.snackbar(errorText(error)); }
          }
          if (activePage !== 'downloads') return;
          app ||= { repo, source, appId, name, icon: file.icon };
          openPage('#/detail/' + encodeURIComponent(appKey(app)), app);
        };
        fields.append(source);
      };
      list.append(button);
    }
  }
  $('#clear').onclick = () => confirmAction('清空下载历史', '所有下载记录都会被删除，不可恢复。不会删除设备上的文件。', () => {
    downloads = [];
    store('downloads', downloads);
    showDownloads();
  });
  // 顶栏与正文共享页面的滚动容器，出入栈时保留各自的位置和折叠状态。
  function initPages() {
    const template = $('#page-toolbar').content.firstElementChild;
    const actions = $('#page-actions');
    for (const page of stack.querySelectorAll(':scope > [data-page=main] > mx-pager > section, :scope > section[data-page]')) {
      const bar = template.cloneNode(true);
      const end = bar.querySelector('.mx-top-actions');
      const title = titles[page.id] || '';
      bar.querySelector('.mx-compact-title').textContent = title;
      if (page.parentElement === pager) {
        bar.querySelector('[data-back]').remove();
      } else if (page.id === 'saved') end.append($('#favorite-actions'));
      else if (page.id === 'downloads') end.append($('#clear'));
      else if (page === detailPage) end.append(save, translate, $('#repo-link'));
      const large = page === articlePage ? element('div', 'mx-large-title') : element('h1', 'mx-large-title', title);
      const content = element('div', 'page-content');
      content.append(...page.childNodes);
      page.classList.add('mx-scroll');
      page.append(bar, large, content);
    }
    actions.remove();
  }

  // 与客户端一样，合并行内文字，按段落和图片分块，忽略来源插入的空白占位。
  function articleText(html, body) {
    const content = richContent(html);
    for (const br of content.querySelectorAll('br')) br.replaceWith('\n');
    function append(node) {
      if (node.nodeName === 'IMG') return body.append(node);
      if (node.querySelector?.('div,p,h1,h2,h3,h4,h5,h6,li,img')) {
        for (const child of [...node.childNodes]) append(child);
        return;
      }
      const text = node.textContent.split('\n').map(line => line.trim()).filter(Boolean).join('\n');
      if (!text) return;
      const heading = node.matches?.('h1,h2,h3,h4,h5,h6,p:has(> :is(b,strong):only-child)') || /^[^。！？!?；;\n]{2,24}$/.test(text);
      body.append(element(heading ? 'h3' : 'p', '', text));
    }
    append(content);
  }
  async function showTodayArticle(id, scroll) {
    const target = $('#today-article');
    const hero = $('#today-detail .mx-large-title');
    hero.replaceChildren();
    const source = id.split(':', 1)[0];
    delete target.dataset.id;
    target.replaceChildren(element('p', 'hint', '正在加载文章…'));
    try {
      const data = await directory(source);
      if (articleId !== id) return;
      const article = data.articles.find(item => `${source}:${item.id}` === id);
      if (!article) throw Error('这篇推荐已不在当前目录中。');
      const title = article.title || article.summary || '今日推荐';
      const single = article.apps.length === 1 ? data.apps[article.apps[0]] : null;
      const group = article.apps.length > 1;
      const award = article.award || '今日推荐';
      const label = awardLabel(award, article.title, single);
      const heading = element('h2', '', title);
      heading.hidden = true;
      heading.id = 'today-article-title';
      articlePage.querySelector('.mx-compact-title').textContent = label;
      document.title = `AppMarket · ${title}`;
      const header = element('div', 'article-header');
      const cover = element('div', 'article-cover');
      const url = contentUrl(article.header || article.cover);
      if (url) cover.append(...coverImage(header, source, url, true, () => cover.classList.add('missing')));
      else cover.classList.add('missing');
      const caption = element('div', 'article-caption');
      if (group) {
        cover.classList.add('group');
        caption.append(element('strong', 'mx-title3', title));
        if (article.summary) caption.append(element('span', 'mx-body2', article.summary));
        const icons = element('div', 'article-icons');
        icons.append(...article.apps.map(i => icon(data.apps[i])));
        caption.append(icons);
      } else {
        if (article.award) caption.append(element('small', 'mx-footnote1', label));
        caption.append(element('strong', 'mx-title2', article.summary || title));
        if (article.hideText) cover.classList.add('artwork');
      }
      cover.append(caption);
      header.append(cover);
      if (single) {
        const bar = element('div', 'article-app mx-press');
        appActions(bar, rememberApp(single), 'mx-btn mx-body2', featureApp(single));
        header.append(bar);
      }
      const body = glassPanel('div', 'article-body');
      hero.append(header);
      target.replaceChildren(heading, body);
      const shown = new Set(single ? article.apps : []);
      function appRow(i) {
        if (shown.has(i)) return;
        shown.add(i);
        body.append(card(rememberApp(data.apps[i])));
      }
      for (const block of article.blocks) {
        if (block.app != null) appRow(block.app);
        else if (block.image && block.image !== url && contentUrl(block.image)) {
          const image = new Image();
          image.alt = '';
          image.loading = 'lazy';
          image.referrerPolicy = 'no-referrer';
          image.onerror = () => image.remove();
          image.src = block.image;
          body.append(image);
        } else if (block.html) articleText(block.html, body);
      }
      // 与 withoutBoundaryImages 一致，去掉正文首尾装饰图，保留中间图片。
      const images = body.querySelectorAll(':scope > img');
      images[0]?.remove();
      images[images.length - 1]?.remove();
      article.apps.forEach(appRow);
      if (!body.childElementCount && single) body.append(card(rememberApp(single)));
      if (!body.childElementCount) body.append(element('p', 'hint', '该来源暂未提供图文正文。'));
      target.dataset.id = id;
      articlePage.scrollTop = scroll;
    } catch (error) {
      if (articleId === id) target.replaceChildren(element('p', 'hint', errorText(error)));
    }
  }

  const proseTags = new Set(('A B BLOCKQUOTE BR CODE DEL DETAILS DIV EM H1 H2 H3 H4 H5 H6 HR I IMG KBD LI OL P PRE ' +
    'S SMALL SPAN STRONG SUB SUMMARY SUP TABLE TBODY TD TFOOT TH THEAD TR UL').split(' '));
  function contentUrl(value, app, image) {
    if (!value) return;
    let base;
    if (app) {
      const project = appPage(app);
      const lab = app.source === 'GitLab';
      if (!image && value.startsWith('#')) return project + value;
      base = image ? (lab ? `${project}/-/raw/HEAD/` : `https://raw.githubusercontent.com/${app.repo}/HEAD/`)
        : `${project}/${lab ? '-/' : ''}blob/HEAD/`;
      value = value.replace(/^\/(?!\/)/, '');
    }
    try {
      const url = new URL(value, base);
      if (['https:', 'http:'].includes(url.protocol)) return url.href;
    } catch { /* 忽略来源中损坏的链接 */ }
  }
  // 在惰性模板内处理来源 HTML，保留排版，不继承外部样式、事件和页面标识。
  function richContent(html, app) {
    const template = document.createElement('template');
    template.innerHTML = html;
    const root = template.content;
    for (const node of root.querySelectorAll('script,style,iframe,object,svg,math,template,.anchor')) node.remove();
    for (const input of root.querySelectorAll('input[type=checkbox]')) input.replaceWith(input.checked ? '☑ ' : '☐ ');
    for (const node of root.querySelectorAll('*')) {
      const tag = node.tagName;
      if (!proseTags.has(tag)) {
        node.replaceWith(...node.childNodes);
        continue;
      }
      const image = tag === 'IMG';
      const src = node.getAttribute(image ? 'src' : 'href');
      const alert = node.matches('div.markdown-alert,blockquote') && (
        node.className.match(/\bmarkdown-alert-(note|tip|important|warning|caution)\b/i) ||
        node.firstElementChild?.textContent.match(/^\[!(note|tip|important|warning|caution)\](?:\n|$)/i));
      for (const attr of [...node.attributes]) {
        if ((tag === 'OL' && attr.name === 'start') || (tag === 'LI' && attr.name === 'value')) continue;
        if (!['alt', 'title', 'colspan', 'rowspan', 'width'].includes(attr.name)) node.removeAttribute(attr.name);
      }
      if (alert) {
        const kind = alert[1].toLowerCase();
        node.dataset.alert = kind;
        const title = node.firstElementChild;
        if (alert[0].startsWith('[')) {
          title.firstChild.textContent = title.firstChild.textContent.slice(alert[0].length);
          if (!title.textContent.trim() && !title.querySelector('img')) title.remove();
        } else if (title?.classList.contains('markdown-alert-title')) title.remove();
        node.prepend(element('p', 'alert-title', kind[0].toUpperCase() + kind.slice(1)));
      }
      if (image || tag === 'A') {
        const url = contentUrl(src, app, image);
        if (image) {
          if (!url) { node.remove(); continue; }
          node.loading = 'lazy';
          node.referrerPolicy = 'no-referrer';
          node.src = url;
        } else if (url) {
          node.href = url;
          node.target = '_blank';
          node.rel = 'noopener noreferrer';
        }
      }
    }
    return root;
  }
  function renderVersion(app, version) {
    release.replaceChildren();
    if (!version) {
      if (!indexed.includes(app.source)) release.append(element('p', 'hint', '近期发布中未找到可直连的 APK，请查看项目发布页。'));
      return;
    }
    if (selector.hidden) release.append(element('h3', '', [version.tag, version.date].filter(Boolean).join(' · ')));
    if (version.files.length) {
      const files = glassPanel('div');
      for (const asset of version.files) {
        const size = asset.size ? formatSize(asset.size) : '';
        files.append(downloadLink(app, asset, version.tag, [asset.arch, size, version.date || version.tag].filter(Boolean).join(' · ')));
      }
      release.append(files, element('p', 'hint', '选择与设备匹配的 APK，安装前请确认发布者可信。'));
    }
    if (version.notes) {
      const changes = element('details');
      changes.append(element('summary', '', '版本说明'));
      changes.append(element('p', '', version.notes));
      release.append(changes);
    }
  }

  const repoPages = $('#repo-pages');
  const readme = $('#readme article');
  const releases = $('#repo-releases');
  const tabs = Miuix.GlassSegmentedTabRow({
    tabs: [...repoPages.children].map(page => ({ label: page.getAttribute('aria-label'), controls: page.id })),
  });
  tabs.setAttribute('aria-label', '仓库详情页签');
  repoPages.before(tabs);

  // Miuix 根据 aria-controls 双向同步胶囊和 Pager。详情滚动区域只由当前页撑开。
  const offsets = new Map();
  let repoPage = $('#readme');
  // 平移内容而不是吸附目标，避免长 README 滚动后无法滑回。
  repoPages.addEventListener('scroll', () => {
    const other = repoPages.querySelector(':scope > [inert]');
    other.style.setProperty('--page-offset', `${detailPage.scrollTop - (offsets.get(other) || 0)}px`);
  });
  repoPages.addEventListener('navigate', event => {
    if (event.detail === repoPage.id || activePage !== 'detail') return;
    offsets.set(repoPage, detailPage.scrollTop);
    repoPage.inert = true;
    repoPage = document.getElementById(event.detail);
    repoPage.inert = false;
    detailPage.scrollTop = offsets.get(repoPage) || 0;
    translationStatus();
  });

  function releaseCard(app, version, latest) {
    const card = glassPanel('article');
    const heading = element('div', 'heading');
    heading.append(element('h2', 'mx-title3', 'v' + version.tag.replace(/^v/, '')));
    if (app.source === 'GitHub') {
      const preview = !latest && /beta|alpha|rc|nightly|preview|dev/i.test(version.tag);
      const badge = element('span', 'release-badge mx-footnote1', preview ? 'Pre-release' : 'Latest');
      badge.classList.toggle('preview', preview);
      heading.append(badge);
    }
    if (version.date) {
      const [year, month, day] = version.date.split('-').map(Number);
      const date = element('time', 'mx-footnote1', latest ? `${year}年${month}月${day}日` : `${year}\n${month}\n${day}`);
      date.dateTime = version.date;
      heading.append(date);
    }
    card.append(heading);
    if (version.notes?.trim()) {
      if (latest) card.append(element('h3', 'mx-title3', "What's Changed"));
      const notes = element('div', 'prose');
      notes.append(richContent(marked.parse(version.notes), app));
      card.append(notes);
    }
    card.append(element('hr'));
    const size = file => file.size ? formatSize(file.size) : '--';
    const attachment = file => downloadLink(app, file, version.tag, size(file),
      element('span', 'mx-btn mx-primary', '下载'));
    const files = version.files;
    if (latest && files.length > 1) {
      const slot = element('div');
      slot.append(attachment(files[0]));
      card.append(slot, Miuix.GlassDropdownPreference({
        title: '附件', items: files.map(file => `${file.name} · ${size(file)}`), selectedIndex: 0,
        onSelectedIndexChange: index => slot.replaceChildren(attachment(files[index])),
      }));
    } else card.append(...files.map(attachment));
    return card;
  }

  async function loadReleases(app, signal) {
    releases.replaceChildren(element('p', 'hint', '正在获取版本…'));
    let list = [];
    try {
      list = await versions(app, prefs, signal);
      if (signal.aborted) return;
      releases.replaceChildren(list.length ? releaseCard(app, list[0], true) : element('p', 'hint', '近期发布中未找到可直连的 APK，请查看项目发布页。'));
    } catch (error) {
      if (signal.aborted) return;
      releases.replaceChildren(element('p', 'hint', errorText(error)));
    }
    if (app.source !== 'GitHub' && list.length < 2) return;
    const older = element('div', 'older');
    older.hidden = true;
    const toggle = element('button', 'mx-btn mx-glass', '显示历史版本');
    toggle.setAttribute('aria-expanded', false);
    releases.append(older, toggle);
    async function loadHistory() {
      older.replaceChildren(element('p', 'hint', '正在获取版本…'));
      try {
        const history = app.source === 'GitHub' ? await versions(app, prefs, signal, true) : list;
        if (signal.aborted) return;
        const latestUrl = list[0]?.files[0].url;
        const previous = history.filter(item => !item.files.some(file => file.url === latestUrl));
        older.replaceChildren(...previous.map(item => releaseCard(app, item, false)));
        if (!previous.length) older.append(element('p', 'hint', '暂无更早版本'));
      } catch {
        if (signal.aborted) return;
        const retry = glassPanel('button', '', '历史版本没取到（GitHub 接口偶发失败）· 点此重试');
        retry.onclick = loadHistory;
        older.replaceChildren(retry);
      }
    }
    toggle.onclick = () => {
      older.hidden = !older.hidden;
      toggle.setAttribute('aria-expanded', !older.hidden);
      toggle.textContent = older.hidden ? '显示历史版本' : '收起历史版本';
      if (!older.childElementCount) loadHistory();
    };
  }
  async function loadReadme(app, signal) {
    readme.replaceChildren(element('p', 'hint', '正在获取 README…'));
    try {
      const html = await repositoryReadme(app, signal);
      if (!signal.aborted) readme.replaceChildren(richContent(html, app));
    } catch (error) {
      if (!signal.aborted) readme.replaceChildren(element('p', 'hint', `README 暂不可用。${errorText(error)}`));
    }
  }
  const translate = $('#translate');
  const originals = new Map();
  let translatedPage;
  const info = $('#info');
  const translationPage = () => info.hidden ? repoPage : info;
  function translationStatus() {
    const label = translate.disabled ? '翻译中' : translatedPage === translationPage() ? '已翻译' : '';
    translate.setAttribute('aria-label', label || '翻译');
    translate.querySelector('small').textContent = label;
  }
  translate.onclick = async () => {
    const page = translationPage();
    const restore = translatedPage === page;
    for (const [node, text] of originals) node.data = text;
    originals.clear();
    translatedPage = null;
    translationStatus();
    if (restore) return;
    const nodes = [];
    for (const block of [...page.querySelectorAll('.prose, .introduction')].slice(0, 7)) {
      const walker = document.createTreeWalker(block, NodeFilter.SHOW_TEXT);
      while (walker.nextNode()) {
        const node = walker.currentNode;
        if (!node.parentElement.closest('pre,code,.hint') && /\p{L}/u.test(node.data)) nodes.push(node);
      }
    }
    if (!nodes.length) return Miuix.snackbar('还没有可翻译的内容');
    const { signal } = releaseController;
    translate.disabled = true;
    translationStatus();
    // 对应 TranslationSource.translateSegs：只替换文本节点，单段失败时保留原文。
    let next = 0;
    async function worker() {
      while (!signal.aborted && next < nodes.length) {
        const node = nodes[next++];
        const text = node.data.trim();
        const query = new URLSearchParams({ client: 'gtx', sl: 'auto', tl: document.documentElement.lang, dt: 't', q: text });
        try {
          const data = await request(`https://translate.googleapis.com/translate_a/single?${query}`, signal);
          const result = data[0].map(segment => segment[0]).join('');
          if (!signal.aborted && result.trim()) {
            originals.set(node, node.data);
            node.data = node.data.replace(text, () => result);
          }
        } catch { /* 其余段落继续翻译 */ }
      }
    }
    await Promise.all(Array.from({ length: 4 }, worker));
    if (signal.aborted) return;
    translate.disabled = false;
    if (originals.size) translatedPage = page;
    else Miuix.snackbar('翻译失败');
    translationStatus();
  };

  const viewer = $('#screenshot-viewer');
  const previewPages = viewer.firstElementChild;
  previewPages.addEventListener('navigate', () => {
    // 先显示缓存的缩略图，原图加载成功再替换。
    const page = previewPages.currentPage;
    if (!page.dataset.full) return;
    const full = new Image();
    full.referrerPolicy = 'no-referrer';
    full.onload = () => { page.src = full.src; };
    full.src = page.dataset.full;
    delete page.dataset.full;
  });
  function openScreenshot(strip, shots, index) {
    const pages = previewPages;
    pages.replaceChildren(...shots.map((shot, i) => {
      const page = strip.children[i].firstElementChild.cloneNode();
      if (shot.full) page.dataset.full = shot.full;
      return page;
    }));
    if (history.state.preview == null) history.pushState({ ...history.state, preview: index }, '');
    viewer.showModal();
    pages.select(pages.children[index], 'instant');
    pages.sync();
    let closing = false;
    let motion;
    function animate() {
      const page = pages.currentPage;
      const thumb = strip.children[[...pages.children].indexOf(page)].firstElementChild;
      const card = thumb.getBoundingClientRect();
      const bounds = viewer.getBoundingClientRect();
      const image = (page.naturalWidth ? page : thumb).cloneNode();
      image.loading = 'eager';
      const ratio = page.naturalWidth / page.naturalHeight || card.width / card.height;
      const width = Math.min(bounds.width, bounds.height * ratio);
      const height = width / ratio;
      const left = (bounds.width - width) / 2;
      const top = (bounds.height - height) / 2;
      Object.assign(image.style, { left: left + 'px', top: top + 'px', width: width + 'px', height: height + 'px' });
      viewer.append(image);
      const x = Math.max(-card.width, Math.min(bounds.width, card.left - bounds.left));
      const small = {
        transform: `translate(${x - left}px, ${card.top - bounds.top - top}px) scale(${card.width / width}, ${card.height / height})`,
        borderRadius: `${16 * width / card.width}px / ${16 * height / card.height}px`,
      };
      const timing = { duration: matchMedia('(prefers-reduced-motion: reduce)').matches ? 0 : 400,
        easing: 'cubic-bezier(.4,0,.2,1)', fill: 'both' };
      const frames = [small, { transform: 'none', borderRadius: '0' }];
      const colors = ['transparent', 'black'];
      const zoom = image.animate(closing ? frames.reverse() : frames, timing);
      const fade = viewer.animate({ backgroundColor: closing ? colors.reverse() : colors }, timing);
      motion = [zoom, fade];
      zoom.onfinish = () => {
        if (closing) viewer.close();
        image.remove();
        fade.cancel();
        motion = null;
      };
    }
    viewer.onclick = viewer.oncancel = event => {
      event.preventDefault();
      if (closing) return;
      closing = true;
      if (history.state?.preview != null) history.back();
      if (motion) motion.forEach(animation => animation.reverse());
      else {
        pages.sync();
        animate();
      }
    };
    viewer.onclose = () => {
      viewer.onclick = viewer.oncancel = viewer.onclose = null;
      motion?.forEach(animation => animation.cancel());
      viewer.querySelector(':scope > img')?.remove();
      pages.replaceChildren();
    };
    animate();
  }
  window.addEventListener('popstate', ({ state }) => {
    if (viewer.open && state?.preview == null) viewer.click();
    else if (!viewer.open && state?.preview != null) $('.screenshots')?.children[state.preview]?.click();
  });
  function screenshots(shots) {
    const strip = element('div', 'screenshots');
    for (const [index, shot] of shots.entries()) {
      const button = element('button', 'mx-squircle');
      const image = new Image();
      image.alt = `预览图 ${index + 1}`;
      image.loading = 'lazy';
      image.referrerPolicy = 'no-referrer';
      image.src = shot.url;
      button.append(image);
      button.onclick = () => openScreenshot(strip, shots, index);
      strip.append(button);
    }
    return strip;
  }
  function storeText(html) {
    const content = richContent(html);
    for (const br of content.querySelectorAll('br')) br.replaceWith('\n');
    for (const p of content.querySelectorAll('p')) p.after('\n\n');
    for (const li of content.querySelectorAll('li')) li.prepend('\n· ');
    return content.textContent.replace(/\n{3,}/g, '\n\n').trim();
  }
  async function showDetail(id, isRepository) {
    currentId = id;
    showStar();
    const entry = apps.get(id);
    const app = { ...entry, ...entry.detail };
    const controller = releaseController = new AbortController();
    $('#repository').hidden = !isRepository;
    info.hidden = $('#release-panel').hidden = isRepository;
    originals.clear();
    translatedPage = null;
    translate.disabled = false;
    translationStatus();
    if (isRepository) {
      $('#repo-link').href = appPage(app);
      offsets.clear();
      repoPage = $('#readme');
      for (const page of repoPages.children) page.inert = page !== repoPage;
      tabs.querySelector('input').checked = true;
      repoPages.select(repoPage, 'instant');
      loadReadme(app, controller.signal);
      return loadReleases(app, controller.signal);
    }
    const title = element('span', 'mx-title2', app.name || app.repo.split('/').at(-1));
    title.id = 'app-name';
    const label = element('span', 'mx-grow');
    let action = apkButton(app, 'mx-btn mx-primary');
    if (!action) {
      action = element('a', 'mx-btn mx-primary', `在${sources[app.source]}查看`);
      action.href = appPage(app);
      action.target = '_blank';
      action.rel = 'noopener noreferrer';
    }
    const actions = element('span', 'app-actions');
    actions.append(action, appMore);
    const pkg = /^[a-zA-Z]\w*(?:\.\w+)+$/.test(app.repo) ? app.repo : '';
    $('#other-store').hidden = !pkg || app.source === 'meizu';
    $('#version-history').hidden = !pkg || !indexed.includes(app.source) || !!repositories[app.source];
    label.append(title, element('small', 'mx-body2', publisher(app)), actions);
    detailPage.querySelector('.mx-large-title').replaceChildren(icon(app), label);

    info.replaceChildren();
    const stats = element('div', 'stats');
    function stat(value, name, star = false) {
      if (stats.childElementCount) stats.append(element('i'));
      const cell = element('span', '', value);
      if (star) cell.append(save.querySelector('svg').cloneNode(true));
      if (name) cell.append(element('small', '', name));
      stats.append(cell);
    }
    if (app.rating || app.reviews) {
      const score = app.rating ? (Math.round(app.rating * 10) / 10).toFixed(1) : '';
      stat(score, app.reviews ? `${downloadsCount.format(app.reviews)}条评价` : '', !!score);
    }
    if (app.reservations != null) stat(downloadsCount.format(app.reservations), '预约人数');
    else if (app.downloads != null) stat(downloadsCount.format(app.downloads), '下载次数');
    stat(app.size ? formatSize(app.size) : '--', '大小');
    if (app.age) stat(app.age, '年龄分级');
    info.append(stats);
    function section(name, content) {
      const block = element('div');
      block.append(element('h2', 'mx-subtitle', name), content);
      info.append(block);
    }
    if (app.screenshots?.length) section('预览', screenshots(app.screenshots));
    const introduction = app.introduction ? storeText(app.introduction) : app.summary;
    translate.hidden = !introduction;
    if (introduction) section('应用介绍', glassPanel('div', 'mx-paragraph introduction', introduction));
    const fields = glassPanel('div');
    const date = app.updated ? new Date(app.updated).toLocaleDateString('zh-CN', { dateStyle: 'long' }) : app.date;
    const rows = [['包名', pkg], ['版本名称', app.version], ['版本代号', app.versionCode],
      ['更新时间', date], ['备案号', app.registration], ['开源许可', app.license]];
    if (!app.detail) rows.push(['分类', app.category], ['来源', sources[app.source]]);
    for (const [name, value] of rows) {
      if (!value) continue;
      const line = element('div', 'info-line', name);
      line.append(element('span', 'mx-body2', value));
      fields.append(line);
    }
    const privacy = contentUrl(app.privacy);
    if (privacy) {
      const line = element('div', 'info-line', '隐私政策');
      const link = element('a', 'mx-body2', '点击打开');
      link.href = privacy;
      link.target = '_blank';
      link.rel = 'noopener noreferrer';
      line.append(link);
      fields.append(line);
    }
    if (fields.childElementCount) section('应用信息', fields);
    if (app.source === 'oppo') info.append(element('p', 'hint', '需安装 OPPO 软件商店。如无法打开，请在商店内搜索应用名称。'));
    const link = $('#releases');
    link.parentElement.hidden = indexed.includes(app.source);
    selector.hidden = true;
    if (indexed.includes(app.source) && !repositories[app.source]) {
      $('#release-panel').hidden = true;
      return;
    }
    link.href = releasePage(app);
    release.replaceChildren(element('p', 'hint', '正在获取版本…'));
    try {
      const list = await versions(app, prefs, controller.signal);
      if (controller.signal.aborted) return;
      $('#version-history').hidden = selector.hidden = list.length < 2;
      selector.replaceChildren(...list.map(item => new Option([item.tag, item.date].filter(Boolean).join(' · '))));
      selector.onchange = () => renderVersion(app, list[selector.selectedIndex]);
      renderVersion(app, list[0]);
    } catch (error) {
      if (!controller.signal.aborted) release.replaceChildren(element('p', 'hint', errorText(error)));
    }
  }
  function openPage(url, app) {
    history.replaceState({ ...history.state, scroll: stack.history.at(-1).scrollTop }, '');
    history.pushState({ parent: activePage, app }, '', url);
    navigate();
  }
  document.body.addEventListener('click', event => {
    const card = event.target.closest('[data-today],[data-app]');
    if (card) {
      const { today, app } = card.dataset;
      return openPage((today ? '#/today/' : '#/detail/') + encodeURIComponent(today || app), apps.get(app));
    }
    const link = event.target.closest('a[href^="#/"]');
    if (!link || event.ctrlKey || event.metaKey || event.shiftKey) return;
    event.preventDefault();
    openPage(link.href);
  });

  function navigate() {
    if (viewer.open) viewer.close();
    const [, path, group] = location.hash.split('/');
    const initial = !activePage;
    const state = history.state;
    const app = state?.app;
    articleId = null;
    if (path === 'today' && group) {
      const id = new URLSearchParams('id=' + group).get('id');
      if (Object.hasOwn(todayOptions, id.split(':', 1)[0])) articleId = id;
    }
    const isDetail = path === 'detail' && app && group === encodeURIComponent(appKey(app));
    const page = !['detail', 'today-detail'].includes(path) && Object.hasOwn(titles, path) ? path : prefs.home;
    const origin = isDetail ? state.parent : page;
    const restoreScroll = state?.scroll || 0;
    releaseController?.abort();
    activePage = isDetail ? 'detail' : articleId ? 'today-detail' : origin;
    const subpage = !Object.hasOwn(pages, activePage);
    const pathStack = ['main'];
    if (origin === 'downloads') pathStack.push('download-settings');
    if (['about', 'saved'].includes(origin)) pathStack.push('general');
    if (!Object.hasOwn(pages, origin)) pathStack.push(origin);
    if (isDetail) pathStack.push('detail');
    else if (articleId) pathStack.push('today-detail');
    const revealMain = stack.firstElementChild.hidden;
    mainNav.inert = subpage;
    if (!subpage || initial) {
      const tab = origin === 'today-detail' ? 'today' : Object.hasOwn(pages, origin) ? origin : 'settings';
      for (const section of pager.children) section.inert = section.id !== tab;
      if (initial) pager.select(document.getElementById(tab), 'instant');
      const next = mainNav.querySelector(`input[value="${tab}"]`);
      if (!next.checked) {
        next.checked = true;
        next.dispatchEvent(new Event('change', { bubbles: true }));
      }
    }
    stack.restore({ mxPages: pathStack });
    if (revealMain && !subpage) pager.select(document.getElementById(activePage), 'instant');
    const article = $('#today-article');
    const cachedArticle = articleId && article.dataset.id === articleId;
    const title = isDetail ? app.name || app.repo.split('/').at(-1)
      : cachedArticle ? $('#today-article-title').textContent : titles[activePage];
    document.title = `AppMarket · ${title}`;
    if (isDetail) {
      const isRepository = ['GitHub', 'GitLab'].includes(app.source);
      translate.hidden = false;
      $('#repo-link').hidden = !isRepository;
      detailPage.querySelector('h1').textContent = isRepository ? title : titles.detail;
      detailPage.querySelector('.mx-compact-title').textContent = title;
      showDetail(rememberApp(app), isRepository);
    } else if (articleId) {
      if (!cachedArticle) showTodayArticle(articleId, restoreScroll);
    } else {
      if (activePage === 'today' || activePage === 'charts') {
        const feed = activePage === 'today' ? $('#feed') : $('#ranking');
        const source = prefs[activePage];
        if (feed.dataset.source !== source || group) renderFeed(activePage, group);
      }
      if (activePage === 'downloads') showDownloads();
      if (activePage === 'saved') { selection = ''; renderSaved(); }
      if (activePage === 'search') { quick('search'); renderRecent(); }
    }
    if (subpage) stack.history.at(-1).scrollTop = restoreScroll;
  }
  navSlot.onchange = event => {
    const tab = event.target.value;
    if (!Object.hasOwn(pages, activePage) || activePage === tab) return;
    history.pushState(null, '', '#/' + tab);
    navigate();
  };
  stack.onBackRequest = (progress = 0) => {
    if (activePage === 'saved' && selection) return $('#cancel-selection').click();
    if (stack.pendingBack != null) return;
    if (history.state?.parent) return stack.goBack(1, progress);
    // 直接打开深链接时没有站内历史，按同一页面栈返回上一级。
    const parent = stack.history.at(-2).id || (activePage === 'today-detail' ? 'today' : 'settings');
    stack.pendingBack = progress;
    history.replaceState(null, '', '#/' + parent);
    navigate();
  };
  history.scrollRestoration = 'manual';
  window.addEventListener('hashchange', navigate);
  applySettings();
  initColorPicker();
  initSettings();
  initPages();
  layoutNavigation();
  Miuix.init(document.body);
  for (const page of ['today', 'charts', 'saved']) quick(page);
  navigate();
  stack.dataset.transition = 'slide';
})();
