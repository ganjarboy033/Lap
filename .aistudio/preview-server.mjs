import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';

const root = process.cwd();
const androidSrcRoot = path.join(root, 'app', 'src', 'main');
const apkPath = path.join(root, 'app', 'build', 'outputs', 'apk', 'debug', 'app-debug.apk');
const port = Number.parseInt(process.env.NEXORA_PREVIEW_PORT || '3000', 10) || 3000;

function collectFiles(dir, base = root) {
  if (!fs.existsSync(dir)) return [];
  const entries = fs.readdirSync(dir, { withFileTypes: true });
  const results = [];
  for (const entry of entries) {
    const full = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...collectFiles(full, base));
    } else if (!entry.name.startsWith('.')) {
      results.push(path.relative(base, full));
    }
  }
  return results.sort();
}

// Cache file list at startup to prevent heavy synchronous disk I/O blocking HTTP requests
const cachedFiles = collectFiles(androidSrcRoot);
const hasTdlibSource = fs.existsSync(path.join(root, 'third_party', 'tdlib', 'td', 'generate', 'scheme', 'td_api.tl'));

function escapeHtml(text) {
  return String(text)
    .replaceAll('&', '&amp;')
    .replaceAll('<', '&lt;')
    .replaceAll('>', '&gt;')
    .replaceAll('"', '&quot;')
    .replaceAll("'", '&#39;');
}

function getApkMeta() {
  if (!fs.existsSync(apkPath)) {
    return { ready: false, sizeMb: '0.00', mtime: '' };
  }
  try {
    const st = fs.statSync(apkPath);
    return {
      ready: true,
      sizeMb: (st.size / (1024 * 1024)).toFixed(2),
      mtime: st.mtime.toISOString(),
    };
  } catch {
    return { ready: false, sizeMb: '0.00', mtime: '' };
  }
}

const server = http.createServer((req, res) => {
  const urlPath = (req.url || '/').split('?')[0];

  if (urlPath === '/health' || urlPath === '/healthz') {
    const apk = getApkMeta();
    res.writeHead(200, { 'Content-Type': 'application/json; charset=utf-8' });
    res.end(JSON.stringify({
      status: 'ok',
      app: 'NEXORA CLOUD',
      packageId: 'com.kruzenlab.nexoracloud',
      runtime: 'android-kotlin-compose',
      apkReady: apk.ready,
      apkSizeMb: apk.sizeMb,
    }));
    return;
  }

  if (urlPath === '/app-debug.apk') {
    if (!fs.existsSync(apkPath)) {
      res.writeHead(404, { 'Content-Type': 'text/plain; charset=utf-8' });
      res.end('app-debug.apk has not been built yet.');
      return;
    }
    const stat = fs.statSync(apkPath);
    res.writeHead(200, {
      'Content-Type': 'application/vnd.android.package-archive',
      'Content-Length': stat.size,
      'Content-Disposition': 'attachment; filename="nexora-cloud-debug.apk"',
    });
    fs.createReadStream(apkPath).pipe(res);
    return;
  }

  const apk = getApkMeta();
  const html = `<!doctype html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>NEXORA CLOUD — Native Android Workspace</title>
  <style>
    body { font-family: system-ui, -apple-system, sans-serif; margin: 0; background: #0d0e13; color: #e3e2e9; padding: 28px 18px; }
    .wrap { max-width: 860px; margin: 0 auto; }
    .card { background: #181922; border: 1px solid #2e3040; border-radius: 18px; padding: 22px; margin-bottom: 16px; }
    h1 { margin: 0 0 4px; font-size: 24px; color: #c5cdff; letter-spacing: 0.02em; }
    .sub { font-size: 12px; color: #9ea3b8; letter-spacing: 0.08em; text-transform: uppercase; margin-bottom: 14px; }
    .grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(180px, 1fr)); gap: 10px; margin: 14px 0; }
    .stat { background: #111219; border: 1px solid #272936; border-radius: 12px; padding: 12px 14px; }
    .stat-k { font-size: 11px; color: #8c92aa; text-transform: uppercase; letter-spacing: 0.06em; }
    .stat-v { font-size: 15px; font-weight: 600; color: #eceeff; margin-top: 4px; }
    .btn { display: inline-block; background: #6b79f6; color: #fff; text-decoration: none; font-weight: 600; font-size: 14px; padding: 10px 18px; border-radius: 12px; margin-top: 8px; }
    .btn:hover { background: #5a68e6; }
    p { line-height: 1.55; color: #c6c5d0; font-size: 14px; margin: 8px 0; }
    code { background: #111219; padding: 2px 6px; border-radius: 6px; color: #dee1ff; font-size: 12.5px; }
    ul { margin: 8px 0 0; padding-left: 18px; color: #c6c5d0; font-family: monospace; font-size: 12px; line-height: 1.65; max-height: 360px; overflow: auto; }
  </style>
</head>
<body>
  <div class="wrap">
    <div class="card">
      <h1>NEXORA CLOUD</h1>
      <div class="sub">DEV BAGJA · KRUZENLAB · com.kruzenlab.nexoracloud · Native Android</div>
      <p>Standalone Jetpack Compose + SQLite + WorkManager + SAF + Telegram TDLib Android workspace.</p>
      <div class="grid">
        <div class="stat">
          <div class="stat-k">Debug APK</div>
          <div class="stat-v">${apk.ready ? `Ready (${apk.sizeMb} MB)` : 'Not built yet'}</div>
        </div>
        <div class="stat">
          <div class="stat-k">TDLib Source Tree</div>
          <div class="stat-v">${hasTdlibSource ? 'Imported (third_party/tdlib)' : 'Missing'}</div>
        </div>
        <div class="stat">
          <div class="stat-k">Kotlin / XML Sources</div>
          <div class="stat-v">${cachedFiles.length} files</div>
        </div>
      </div>
      ${apk.ready ? `<a class="btn" href="/app-debug.apk">Download app-debug.apk (${apk.sizeMb} MB)</a>` : ''}
      <p style="margin-top:12px;">Commands: <code>./gradlew assembleDebug</code> · CI Workflow: <code>.github/workflows/build.yml</code></p>
    </div>
    <div class="card">
      <strong>Android Project Sources (${cachedFiles.length} files)</strong>
      <ul>${cachedFiles.map((f) => `<li>${escapeHtml(f)}</li>`).join('')}</ul>
    </div>
  </div>
</body>
</html>`;

  res.writeHead(200, {
    'Content-Type': 'text/html; charset=utf-8',
    'Cache-Control': 'no-store',
  });
  res.end(html);
});

server.on('error', (err) => {
  console.error('Preview server error:', err);
  process.exit(1);
});

server.listen(port, () => {
  console.log(`NEXORA CLOUD Android workspace server listening on port ${port}`);
});

for (const sig of ['SIGINT', 'SIGTERM']) {
  process.on(sig, () => {
    server.close(() => process.exit(0));
  });
}
