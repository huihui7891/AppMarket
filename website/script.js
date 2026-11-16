/* AppMarket 落地页 · 交互脚本（无依赖） */
(function () {
  'use strict';

  /* ---------- 主题切换（记忆到 localStorage） ---------- */
  var root = document.documentElement;
  var stored = null;
  try { stored = localStorage.getItem('appmarket-theme'); } catch (e) { /* 隐私模式忽略 */ }
  if (stored === 'light' || stored === 'dark') {
    root.setAttribute('data-theme', stored);
  } else if (window.matchMedia && window.matchMedia('(prefers-color-scheme: light)').matches) {
    root.setAttribute('data-theme', 'light');
  }

  var toggle = document.getElementById('theme-toggle');
  if (toggle) {
    toggle.addEventListener('click', function () {
      var next = root.getAttribute('data-theme') === 'light' ? 'dark' : 'light';
      root.setAttribute('data-theme', next);
      try { localStorage.setItem('appmarket-theme', next); } catch (e) { /* 忽略 */ }
    });
  }

  /* ---------- 滚动出现动画 ---------- */
  var targets = document.querySelectorAll('.reveal');
  if ('IntersectionObserver' in window) {
    var io = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (entry.isIntersecting) {
          entry.target.classList.add('visible');
          io.unobserve(entry.target);
        }
      });
    }, { rootMargin: '0px 0px -8% 0px', threshold: 0.08 });
    targets.forEach(function (el) { io.observe(el); });
  } else {
    targets.forEach(function (el) { el.classList.add('visible'); });
  }

  /* ---------- 年份 ---------- */
  var year = document.getElementById('year');
  if (year) year.textContent = String(new Date().getFullYear());

  /* ---------- 下载按钮：替换成真实 Releases 直链即可 ---------- */
  var apk = document.getElementById('download-apk');
  if (apk) {
    apk.addEventListener('click', function (event) {
      if (apk.getAttribute('href') === '#') {
        event.preventDefault();
        window.alert('下载链接待配置：把 index.html 里 #download-apk 的 href 换成 Releases 里的 APK 直链即可。');
      }
    });
  }
  /* ---------- 更新日志：默认只显示开发中 + 当前版本，其余折叠 ---------- */
  var timeline = document.querySelector('.timeline');
  var tlToggle = document.querySelector('.tl-toggle');

  /* 折叠/展开后立刻点亮视口内的内容，避免下方先留白再淡入 */
  function revealInViewport() {
    var rest = document.querySelectorAll('.reveal:not(.visible)');
    var vh = window.innerHeight || 0;
    for (var i = 0; i < rest.length; i++) {
      var rect = rest[i].getBoundingClientRect();
      if (rect.top < vh && rect.bottom > 0) {
        rest[i].classList.add('no-anim', 'visible');
      }
    }
  }

  if (timeline && tlToggle) {
    tlToggle.addEventListener('click', function () {
      var willExpand = !timeline.classList.contains('expanded');
      var startH = timeline.offsetHeight;
      var extras = timeline.querySelectorAll('li.tl-extra');
      var finished = false;

      function finish() {
        if (finished) return;
        finished = true;
        timeline.classList.remove('is-animating', 'is-collapsing', 'is-expanding');
        timeline.style.height = '';
        root.classList.remove('no-smooth');
        revealInViewport();
      }

      /* 过渡期间关掉平滑滚动，否则滚动锚定补偿会让画面“慢慢爬上去” */
      root.classList.add('no-smooth');

      if (willExpand) {
        timeline.classList.add('is-expanding');
        timeline.classList.toggle('expanded', true);
      } else {
        /* 收起：额外条目继续显示并同步淡出，目标高度直接减掉它们的高度，
           这样淡出与高度收缩在同一帧开始、同一时长结束，谁都不等谁 */
        var hiddenH = 0;
        for (var i = 0; i < extras.length; i++) hiddenH += extras[i].offsetHeight;
        timeline.classList.add('is-collapsing');
        timeline.classList.remove('expanded');
        timeline.style.height = startH + 'px';
        timeline.classList.add('is-animating');
        void timeline.offsetHeight;
        timeline.style.height = Math.max(startH - hiddenH, 0) + 'px';
        tlToggle.textContent = tlToggle.dataset.openLabel;
        tlToggle.setAttribute('aria-expanded', 'false');
      }

      var endH = willExpand
        ? (function () {
            timeline.style.height = '';
            var h = timeline.offsetHeight;
            return h;
          })()
        : timeline.offsetHeight;

      if (!startH || startH === endH) { finish(); return; }

      if (willExpand) {
        timeline.style.height = startH + 'px';
        timeline.classList.add('is-animating');
        void timeline.offsetHeight;
        timeline.style.height = endH + 'px';
        tlToggle.textContent = tlToggle.dataset.closeLabel;
        tlToggle.setAttribute('aria-expanded', 'true');
      }

      timeline.addEventListener('transitionend', function onEnd(ev) {
        if (ev.propertyName !== 'height') return;
        timeline.removeEventListener('transitionend', onEnd);
        finish();
      });
      setTimeout(finish, 320);
    });
  }

  /* ---------- 更新日志 / 版本信息：访问时实时从 GitLab API 拉取 ---------- */
  var GITLAB_RELEASES_API =
    'https://gitlab.com/api/v4/projects/88215952/releases?per_page=30';
  var MAX_VERSIONS = 8;
  var ALWAYS_VISIBLE = 1;

  /** 把 Release 说明的 Markdown 拆成 {groups:[{title,items}], notes:[]}。 */
  function mdGroups(text) {
    var groups = [];
    var notes = [];
    var cur = null;
    var lines = String(text || '').split('\n');
    for (var i = 0; i < lines.length; i++) {
      var line = lines[i].trim();
      if (!line) continue;
      if (line.indexOf('####') === 0) continue;
      if (line.indexOf('###') === 0) {
        var title = line.slice(3).trim();
        cur = { title: /^更新日志[:：]?$/.test(title) ? '' : title, items: [] };
        groups.push(cur);
      } else if (line.indexOf('##') === 0) {
        continue;
      } else if (line.indexOf('- ') === 0 || line.indexOf('* ') === 0) {
        if (!cur) { cur = { title: '', items: [] }; groups.push(cur); }
        cur.items.push(line.slice(2).trim());
      } else if (/^(?:\d+[.、)]|\(\d+\))\s*\S/.test(line)) {
        if (!cur) { cur = { title: '', items: [] }; groups.push(cur); }
        cur.items.push(line);
      } else if (line.charAt(0) === '>') {
        var note = line.replace(/^>+/, '').trim();
        if (note) notes.push(note);
      } else {
        notes.push(line);
      }
    }
    return { groups: groups.filter(function (g) { return g.items.length; }), notes: notes };
  }

  /** 去掉 Markdown 行内标记，用纯文本呈现（textContent 渲染，天然防注入）。 */
  function plain(text) {
    return String(text === undefined || text === null ? '' : text)
      .replace(/\*\*([^*]+)\*\*/g, '$1')
      .replace(/`([^`]+)`/g, '$1');
  }

  function el(tag, cls, text) {
    var node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text !== undefined && text !== null) node.textContent = text;
    return node;
  }

  function buildBody(parsed) {
    var frag = document.createDocumentFragment();
    parsed.groups.forEach(function (g) {
      var ul = el('ul');
      g.items.forEach(function (t) { ul.appendChild(el('li', null, plain(t))); });
      if (g.title) {
        var holder = el('div', 'tl-group');
        holder.appendChild(el('span', 'tl-tag', g.title));
        holder.appendChild(ul);
        frag.appendChild(holder);
      } else {
        frag.appendChild(ul);
      }
    });
    parsed.notes.forEach(function (n) { frag.appendChild(el('p', 'tl-note', plain(n))); });
    return frag;
  }

  function buildEntry(ver, dateText, parsed, isDev, extra) {
    var li = el('li', extra ? 'tl-extra' : 'reveal visible');
    li.appendChild(el('div', 'tl-dot' + (isDev ? ' dev' : '')));
    var body = el('div', 'tl-body');
    var head = el('div', 'tl-head');
    head.appendChild(el('span', 'tl-ver', ver));
    head.appendChild(el('span', 'tl-date' + (isDev ? ' dev' : ''), dateText));
    body.appendChild(head);
    var content = buildBody(parsed);
    if (content.childNodes.length) body.appendChild(content);
    li.appendChild(body);
    return li;
  }

  function byNewest(a, b) {
    return String(b.released_at || '').localeCompare(String(a.released_at || ''));
  }

  function renderChangelog(releases) {
    var list = document.getElementById('changelog-timeline') || document.querySelector('.timeline');
    if (!list) return;

    var upcoming = releases.filter(function (r) { return r && r.upcoming_release; }).sort(byNewest);
    var stable = releases.filter(function (r) {
      return r && !r.upcoming_release && r.tag_name;
    }).sort(byNewest).slice(0, MAX_VERSIONS);

    var frag = document.createDocumentFragment();
    if (upcoming.length) {
      frag.appendChild(buildEntry(
        String(upcoming[0].tag_name || '').replace(/^v/, ''), '开发中',
        mdGroups(upcoming[0].description), true, false));
    }
    stable.forEach(function (r, index) {
      frag.appendChild(buildEntry(
        String(r.tag_name || '').replace(/^v/, ''),
        String(r.released_at || r.created_at || '').slice(0, 10),
        mdGroups(r.description), false, index >= ALWAYS_VISIBLE));
    });

    while (list.firstChild) list.removeChild(list.firstChild);
    list.classList.remove('expanded');
    list.appendChild(frag);

    var toggle = document.querySelector('.tl-toggle');
    var extra = Math.max(stable.length - ALWAYS_VISIBLE, 0);
    if (toggle) {
      toggle.dataset.openLabel = '展开更多版本（' + extra + '）';
      toggle.textContent = toggle.dataset.openLabel;
      toggle.setAttribute('aria-expanded', 'false');
      toggle.style.display = extra > 0 ? '' : 'none';
    }
  }

  function renderDownload(releases) {
    var stable = releases.filter(function (r) {
      return r && !r.upcoming_release && r.tag_name;
    }).sort(byNewest);
    if (!stable.length) return;
    var release = stable[0];
    var tag = String(release.tag_name).replace(/^v/, '');
    var apk = null;
    var links = (release.assets && release.assets.links) || [];
    for (var i = 0; i < links.length; i++) {
      if (/\.apk$/i.test(links[i].url || '')) { apk = links[i]; break; }
    }
    var code = '';
    if (apk) {
      var m = /\((\d+)\)/.exec(apk.name || '');
      if (m) code = ' (' + m[1] + ')';
    }
    var meta = document.querySelector('[data-download-meta]') || document.querySelector('.download-meta');
    if (meta) {
      meta.textContent = '版本 ' + tag + code + ' · arm64-v8a / armeabi-v7a';
    }
    var btn = document.getElementById('download-apk');
    if (btn && apk && apk.url) btn.setAttribute('href', apk.url);
  }

  var changelogStatus = document.querySelector('[data-changelog-status]');

  function showChangelogError() {
    if (changelogStatus) {
      changelogStatus.className = 'changelog-status error';
      changelogStatus.textContent =
        '读取 GitLab 发布记录失败（网络不可用，或 GitLab 接口被限流）。可刷新重试，或点下方链接直接查看。';
    }
    var meta = document.querySelector('[data-download-meta]');
    if (meta) meta.textContent = '版本信息见 GitLab 发布页';
  }

  if (window.fetch) {
    fetch(GITLAB_RELEASES_API, { headers: { Accept: 'application/json' } })
      .then(function (resp) {
        if (!resp.ok) throw new Error('HTTP ' + resp.status);
        return resp.json();
      })
      .then(function (data) {
        if (!Array.isArray(data) || !data.length) throw new Error('empty');
        renderChangelog(data);
        renderDownload(data);
        if (changelogStatus) changelogStatus.style.display = 'none';
      })
      .catch(showChangelogError);
  } else {
    showChangelogError();
  }
})();