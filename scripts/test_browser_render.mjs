import { spawn } from 'child_process';
import fs from 'fs';

async function main() {
  const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', [
    '--headless=new',
    '--remote-debugging-port=9222',
    '--use-gl=angle',
    '--use-angle=swiftshader',
    '--no-sandbox',
    '--window-size=1440,900',
    'about:blank'
  ]);

  await new Promise(r => setTimeout(r, 1200));

  try {
    const tab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/index.html', { method: 'PUT' }).then(r => r.json());
    const ws = new WebSocket(tab.webSocketDebuggerUrl);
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

    const send = (method, params = {}) => new Promise(res => {
      const id = msgId++;
      callbacks.set(id, res);
      ws.send(JSON.stringify({ id, method, params }));
    });

    await new Promise(r => ws.onopen = r);
    await send('Runtime.enable');
    await send('Page.enable');

    await new Promise(r => setTimeout(r, 2500));

    const evalData = await send('Runtime.evaluate', {
      expression: `(() => {
        const c = document.querySelector('#heroCanvasContainer canvas');
        const container = document.getElementById('heroCanvasContainer');
        return {
          hasCanvas: !!c,
          canvasWidth: c?.width,
          canvasHeight: c?.height,
          containerWidth: container?.clientWidth,
          containerHeight: container?.clientHeight,
          hudCount: document.querySelectorAll('.nd-3d-hud').length,
          errors: window.__errors || []
        };
      })()`,
      returnByValue: true
    });

    console.log('Page State:', evalData.result?.result?.value);

    const shot = await send('Page.captureScreenshot', { format: 'png' });
    if (shot.result?.data) {
      fs.writeFileSync('/tmp/nexdrop_hero_shot.png', Buffer.from(shot.result.data, 'base64'));
      console.log('Screenshot saved to /tmp/nexdrop_hero_shot.png');
    }

  } finally {
    chrome.kill();
  }
}

main().catch(console.error);
