import { spawn } from 'child_process';

async function inspectPage(url) {
  const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', [
    '--headless=new',
    '--remote-debugging-port=9222',
    '--enable-webgl',
    '--ignore-gpu-blocklist',
    '--use-gl=angle',
    '--use-angle=swiftshader',
    '--window-size=1440,900',
    'about:blank'
  ]);

  await new Promise(r => setTimeout(r, 1200));

  try {
    const tab = await fetch(`http://127.0.0.1:9222/json/new?${encodeURIComponent(url)}`, { method: 'PUT' }).then(r => r.json());
    const ws = new WebSocket(tab.webSocketDebuggerUrl);
    let msgId = 1;
    const callbacks = new Map();
    const logs = [];
    const exceptions = [];

    ws.onmessage = (event) => {
      const data = JSON.parse(event.data);
      if (data.method === 'Runtime.consoleAPICalled') {
        logs.push({ type: data.params.type, text: data.params.args.map(a => a.value || a.description).join(' ') });
      } else if (data.method === 'Runtime.exceptionThrown') {
        exceptions.push(data.params.exceptionDetails?.exception?.description || data.params.exceptionDetails?.text);
      }
      if (data.id && callbacks.has(data.id)) {
        callbacks.get(data.id)(data);
        callbacks.delete(data.id);
      }
    };

    const send = (method, params = {}) => new Promise(res => {
      const id = msgId++;
      callbacks.set(id, res);
      ws.send(JSON.stringify({ id, method, params }));
    });

    await new Promise(r => ws.onopen = r);
    await send('Runtime.enable');
    await send('Page.enable');

    await new Promise(r => setTimeout(r, 2500));

    const metrics = await send('Runtime.evaluate', {
      expression: `(() => {
        const docW = document.documentElement.scrollWidth;
        const winW = window.innerWidth;
        const hasHOverflow = docW > winW;
        return {
          title: document.title,
          hasHOverflow,
          docW,
          winW,
          canvasCount: document.querySelectorAll('canvas').length,
          canvasRect: document.querySelector('canvas')?.getBoundingClientRect(),
          demoGuideExists: !!document.getElementById('nexdropDemoGuideModal'),
          demoGuideOpen: document.getElementById('nexdropDemoGuideModal')?.classList.contains('open')
        };
      })()`,
      returnByValue: true
    });

    return {
      url,
      logs,
      exceptions,
      metrics: metrics.result?.result?.value
    };

  } finally {
    chrome.kill();
  }
}

async function run() {
  const pages = [
    'http://localhost:5500/nexdrop/index.html',
    'http://localhost:5500/nexdrop/reception/dashboard.html',
    'http://localhost:5500/nexdrop/resident/dashboard.html',
    'http://localhost:5500/nexdrop/delivery/dashboard.html',
    'http://localhost:5500/nexdrop/admin/dashboard.html'
  ];

  for (const page of pages) {
    console.log(`\n=========================================\nInspecting: ${page}`);
    try {
      const res = await inspectPage(page);
      console.log('Metrics:', res.metrics);
      if (res.exceptions.length > 0) {
        console.error('EXCEPTIONS:', res.exceptions);
      } else {
        console.log('No unhandled exceptions.');
      }
      if (res.logs.some(l => l.type === 'error' || l.type === 'warn')) {
        console.log('Logs (warnings/errors):', res.logs.filter(l => l.type === 'error' || l.type === 'warn'));
      }
    } catch (e) {
      console.error('Failed to inspect:', e.message);
    }
  }
}

run();
