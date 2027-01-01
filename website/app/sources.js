// 只有公开且允许浏览器跨域访问的接口走实时请求，其余来源读取发布时的目录。
// AppSource.orderLikeUpdateSources：只列有网页数据的来源，GitLab 仅用于旧记录和客户端发布页。
const searchOptions = {
  xiaomi: 'Xiaomi', vivo: 'vivo', oppo: 'OPPO', huawei: '华为', taptap: 'TapTap', google: 'Google Play',
  appchina: '应用汇', tencent: '应用宝', fdroid: 'F-Droid', izzyondroid: 'IzzyOnDroid', meizu: '魅族应用商店',
  GitHub: 'GitHub', lsposed: 'LSPosed', wandoujia: '豌豆荚', kuaibao: '好游快爆',
};
const sources = { ...searchOptions, GitLab: 'GitLab' };
// AppSourceBrand.kt
const sourceColors = {
  xiaomi: '#FF6900', vivo: '#415FFF', oppo: '#00A651', huawei: '#C7000B', taptap: '#28A8FF', google: '#4285F4',
  appchina: '#00A0E9', tencent: '#00A4FF', fdroid: '#1976D2', izzyondroid: '#00897B', meizu: '#0099FF',
  GitHub: '#24292F', lsposed: '#D32F2F', wandoujia: '#66BB44', kuaibao: '#FF6A00', GitLab: '#FC6D26',
};
const sourceOptions = keys => Object.fromEntries(keys.map(key => [key, sources[key]]));
const todayOptions = sourceOptions(['xiaomi', 'vivo', 'oppo', 'taptap', 'appchina', 'tencent', 'meizu', 'wandoujia', 'kuaibao']);
const chartOptions = sourceOptions(['xiaomi', 'oppo', 'huawei', 'taptap', 'google', 'appchina', 'tencent', 'meizu', 'GitHub', 'wandoujia']);
const repositories = { fdroid: 'https://f-droid.org', izzyondroid: 'https://apt.izzysoft.de/fdroid' };
const indexed = Object.keys(searchOptions).filter(key => key !== 'GitHub' && key !== 'lsposed');
const officialSearch = {
  xiaomi: 'https://app.mi.com/search?keywords=', tencent: 'https://sj.qq.com/search?q=',
  taptap: 'https://www.taptap.cn/search/', google: 'https://play.google.com/store/search?c=apps&q=',
  wandoujia: 'https://www.wandoujia.com/search?key=', fdroid: 'https://search.f-droid.org/?q=',
};
function appKey(app) {
  return app.source && app.source !== 'GitHub' ? `${app.source}:${app.repo}` : app.repo;
}
function appPage(app) {
  const id = encodeURIComponent(app.repo);
  switch (app.source) {
    case 'GitLab': return `https://gitlab.com/${app.repo}`;
    case 'tencent': return `https://sj.qq.com/appdetail/${id}`;
    case 'xiaomi': return `https://app.mi.com/details?id=${id}`;
    case 'vivo': return `https://h5.appstore.vivo.com.cn/#/details?pkgName=${id}`;
    case 'huawei': return `https://appgallery.huawei.com/app/C${app.appId}`;
    case 'oppo': return `oppomarket://details?packagename=${id}`;
    case 'meizu': return `https://app.meizu.com/apps/public/detail?package_name=${id}`;
    case 'kuaibao': return `https://www.3839.com/a/${id}.htm`;
    case 'taptap': return `https://www.taptap.cn/app/${id}`;
    case 'google': return `https://play.google.com/store/apps/details?id=${id}`;
    case 'appchina': return `https://m.appchina.com/app/${id}`;
    case 'wandoujia': return `https://www.wandoujia.com/apps/${app.appId}`;
    case 'lsposed': return `https://modules.lsposed.org/module/${id}`;
    case 'fdroid': return `https://f-droid.org/zh_Hans/packages/${id}/`;
    case 'izzyondroid': return `https://apt.izzysoft.de/fdroid/index/apk/${id}`;
    default: return `https://github.com/${app.repo}`;
  }
}
function releasePage(app) {
  return appPage(app) + (app.source === 'GitLab' ? '/-/releases' : app.source === 'GitHub' ? '/releases' : '');
}
async function fetchResponse(url, signal, headers) {
  const timeout = AbortSignal.timeout(15000);
  const response = await fetch(url, { headers, signal: signal ? AbortSignal.any([signal, timeout]) : timeout });
  if (!response.ok) {
    if ([403, 429].includes(response.status)) throw Error('平台暂时限制了请求，请稍后再试。');
    if (response.status === 404) throw Error('未找到项目或发布版本。');
    throw Error(`请求失败（${response.status}）。`);
  }
  return response;
}
async function request(url, signal) {
  return (await fetchResponse(url, signal)).json();
}
function errorText(error) {
  return error.name === 'Error' ? error.message : '网络或平台暂时不可用，请稍后重试。';
}
async function repositoryReadme(app, signal) {
  if (app.source === 'GitHub') {
    try {
      const response = await fetchResponse(`https://api.github.com/repos/${app.repo}/readme`, signal, {
        Accept: 'application/vnd.github.html',
      });
      return await response.text();
    } catch (error) {
      if (signal.aborted) throw error;
    }
  }
  const url = app.source === 'GitHub' ? `https://raw.githubusercontent.com/${app.repo}/HEAD/README.md`
    : `https://gitlab.com/api/v4/projects/${encodeURIComponent(app.repo)}/repository/files/README.md/raw?ref=HEAD`;
  const response = await fetchResponse(url, signal);
  return marked.parse(await response.text());
}
const directories = new Map();
function directory(source) {
  if (!directories.has(source)) {
    directories.set(source, loadDirectory(source).catch(error => {
      directories.delete(source);
      throw error;
    }));
  }
  return directories.get(source);
}
async function loadDirectory(source) {
  if (source === 'lsposed') {
    const items = await request('https://modules.lsposed.org/search.json');
    const apps = items.filter(item => /^[\w.]+$/.test(item.name)).map(item => ({
      source, repo: item.name, name: item.description || item.name, icon: 'icons/lsposed.png',
      summary: item.summary || item.authors,
    }));
    return { apps };
  }
  const data = await request(`stores/${source}.json?v=6`);
  for (const app of data.apps) {
    app.source = source;
    if (app.icon && repositories[source]) app.icon = `${repositories[source]}/repo/${app.icon}`;
  }
  for (const article of data.articles || []) {
    if (article.apps.length !== 1) continue;
    const app = data.apps[article.apps[0]];
    app.summary ||= article.summary;
    // 这些来源的今日正文就是商店应用介绍，其他来源的编辑文章不混入详情。
    if (['wandoujia', 'appchina', 'tencent', 'meizu', 'kuaibao'].includes(source)) {
      app.introduction = article.blocks.find(block => block.html)?.html;
    }
  }
  return data;
}
function isNewer(candidate, current) {
  const numeric = /^v?\d+(?:\.\d+)*$/i;
  if (!numeric.test(candidate) || !numeric.test(current)) return false;
  const a = candidate.replace(/^v/i, '').split('.').map(Number);
  const b = current.replace(/^v/i, '').split('.').map(Number);
  for (let i = 0; i < Math.max(a.length, b.length); i++) {
    const delta = (a[i] || 0) - (b[i] || 0);
    if (delta) return delta > 0;
  }
  return false;
}
function matches(app, keyword, exact) {
  return [app.name, app.repo, !exact && app.publisher, !exact && app.summary].some(value => value && value.toLowerCase().includes(keyword));
}
async function searchSource(source, q, page, exact, signal) {
  const keyword = q.toLowerCase();
  if (source !== 'GitHub') {
    const data = await directory(source);
    const hits = data.apps.filter(app => matches(app, keyword, exact));
    return { items: hits.slice((page - 1) * 20, page * 20), more: hits.length > page * 20 };
  }
  const params = new URLSearchParams({ page, per_page: 12, q });
  const response = await request(`https://api.github.com/search/repositories?${params}`, signal);
  const items = response.items.map(entry => ({
    source, online: true, repo: entry.full_name, avatar: entry.owner.avatar_url,
    summary: entry.description, stars: entry.stargazers_count,
  }));
  return {
    items: exact ? items.filter(app => matches(app, keyword, true)) : items,
    more: items.length === 12 && page * 12 < Math.min(1000, response.total_count),
  };
}

async function versions(app, prefs, signal, history = false) {
  const { source, repo } = app;
  if (indexed.includes(source)) {
    const data = await directory(source);
    const current = data.apps.find(item => item.repo === repo);
    if (!current?.version) return [];
    const byVersion = new Map();
    for (const item of [current, ...(current.others || [])]) {
      const tag = item.version;
      if (!byVersion.has(tag)) byVersion.set(tag, { tag, date: item.date || data.date, files: [] });
      if (item.apk && repositories[source]) {
        byVersion.get(tag).files.push({ name: item.apk, size: item.size, arch: item.arch,
          url: `${repositories[source]}/repo/${encodeURIComponent(item.apk)}` });
      }
    }
    return [...byVersion.values()];
  }
  const lab = source === 'GitLab';
  const module = source === 'lsposed';
  const github = source === 'GitHub';
  const endpoint = module ? `https://modules.lsposed.org/module/${encodeURIComponent(repo)}.json`
    : lab ? `https://gitlab.com/api/v4/projects/${encodeURIComponent(repo)}/releases?per_page=20`
    : `https://api.github.com/repos/${repo}/releases` + (history ? '?per_page=100' : prefs.preview ? '?per_page=1' : '/latest');
  const data = await request(endpoint, signal);
  const releases = module ? data.releases : Array.isArray(data) ? data : [data];
  const prefix = lab ? 'https://gitlab.com/' : module ? `https://github.com/Xposed-Modules-Repo/${repo}/releases/download/`
    : appPage(app) + '/releases/download/';
  const result = [];
  for (const item of releases) {
    if (item.draft || item.isDraft || item.upcoming_release) continue;
    const tag = item.tag_name || item.tagName;
    const prerelease = item.prerelease || item.isPrerelease || (lab && /(?:alpha|beta|rc|nightly|snapshot)[.\d-]*$/i.test(tag));
    if (!history && !prefs.preview && prerelease) continue;
    const files = [];
    for (const asset of module ? item.releaseAssets : lab ? item.assets.links : item.assets) {
      if (github && asset.state && asset.state !== 'uploaded') continue;
      const url = module ? asset.originalDownloadUrl : lab ? asset.url : asset.browser_download_url;
      if (!/\.apk$/i.test(asset.name) || !url?.toLowerCase().startsWith(prefix.toLowerCase())) continue;
      files.push({ name: asset.name, size: asset.size, url });
    }
    if (files.length) result.push({ tag, date: (item.released_at || item.published_at || item.publishedAt || '').slice(0, 10),
      notes: item.body || item.description, files });
  }
  return result;
}
