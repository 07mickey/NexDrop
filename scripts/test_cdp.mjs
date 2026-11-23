import { spawn } from 'child_process';

async function main() {
  const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', [
    '--headless=new',
    '--remote-debugging-port=9222',
    '--disable-gpu',
    '--no-sandbox',
    '--window-size=1440,900',
    'about:blank'
  ]);

  await new Promise(r => setTimeout(r, 1000));

  try {
    const newTab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/index.html', { method: 'PUT' }).then(r => r.json());
    const ws = new WebSocket(newTab.webSocketDebuggerUrl);
    let msgId = 1;
    const callbacks = new Map();

    ws.onmessage = (event) => {
      const data = JSON.parse(event.data);
      if (data.method === 'Runtime.consoleAPICalled') {
        console.log(`[CONSOLE ${data.params.type.toUpperCase()}]`, data.params.args.map(a => a.value || a.description).join(' '));
      } else if (data.method === 'Runtime.exceptionThrown') {
        console.error(`[EXCEPTION]`, data.params.exceptionDetails);
      }
      if (data.id && callbacks.has(data.id)) {
        callbacks.get(data.id)(data);
        callbacks.delete(data.id);
      }
    };

    const send = (method, params = {}) => new Promise((resolve) => {
      const id = msgId++;
      callbacks.set(id, resolve);
      ws.send(JSON.stringify({ id, method, params }));
    });

    await new Promise(r => ws.onopen = r);
    await send('Runtime.enable');
    await send('Page.enable');
    await send('Network.enable');

    await new Promise(r => setTimeout(r, 2000));

    const check = await send('Runtime.evaluate', {
      expression: `({
        threeLoaded: typeof THREE !== 'undefined',
        threeVersion: typeof THREE !== 'undefined' ? THREE.REVISION : null,
        heroContainerExists: !!document.getElementById('heroCanvasContainer'),
        heroContainerHTML: document.getElementById('heroCanvasContainer')?.innerHTML,
        scripts: Array.from(document.querySelectorAll('script')).map(s => s.src || 'inline'),
        prefersReducedMotion: window.matchMedia('(prefers-reduced-motion: reduce)').matches
      })`,
      returnByValue: true
    });

    console.log('Diagnostic result:', check.result?.result?.value);

  } finally {
    chrome.kill();
  }
}

main().catch(console.error);
