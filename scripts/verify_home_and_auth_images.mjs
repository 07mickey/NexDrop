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
    console.log('\n--- 1. Testing Login Page (Editorial Poster Layout) ---');
    let tab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/login.html', { method: 'PUT' }).then(r => r.json());
    let ws = new WebSocket(tab.webSocketDebuggerUrl);
    let msgId = 1;
    let callbacks = new Map();

    ws.onmessage = (event) => {
      const data = JSON.parse(event.data);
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
    await new Promise(r => setTimeout(r, 2000));

    let loginEval = await send('Runtime.evaluate', {
      expression: `(() => {
        const poster = document.querySelector('.nd-auth-editorial-poster');
        const img = document.querySelector('.nd-editorial-building-img');
        const giantTitle = document.querySelector('.nd-giant-title');
        const leftMeta = document.querySelector('.nd-editorial-left-meta');
        const insetCard = document.querySelector('.nd-editorial-inset-card');
        const tower = document.querySelector('#authTowerContainer');
        return {
          hasPoster: !!poster,
          hasBuildingImg: !!img,
          naturalWidth: img?.naturalWidth,
          naturalHeight: img?.naturalHeight,
          clientWidth: img?.clientWidth,
          clientHeight: img?.clientHeight,
          giantTitleText: giantTitle?.innerText,
          hasLeftMeta: !!leftMeta,
          hasInsetCard: !!insetCard,
          hasTowerContainer: !!tower
        };
      })()`,
      returnByValue: true
    });

    const loginData = loginEval.result?.result?.value;
    console.log('Login Page Inspection Result:', JSON.stringify(loginData, null, 2));

    let loginShot = await send('Page.captureScreenshot', { format: 'png' });
    if (loginShot.result?.data) {
      fs.writeFileSync('/tmp/nexdrop_login_editorial_poster.png', Buffer.from(loginShot.result.data, 'base64'));
      console.log('Login editorial screenshot saved: /tmp/nexdrop_login_editorial_poster.png');
    }

    if (!loginData.hasPoster) throw new Error('Editorial poster container not found!');
    if (!loginData.hasBuildingImg) throw new Error('Building image not found!');
    if (loginData.clientHeight < 300) throw new Error(`Building height too small: ${loginData.clientHeight}`);
    if (loginData.hasTowerContainer) throw new Error('Wayfinding container still exists!');

    ws.close();

    console.log('\n--- 2. Testing Signup Page (Editorial Poster Layout) ---');
    tab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/signup.html', { method: 'PUT' }).then(r => r.json());
    ws = new WebSocket(tab.webSocketDebuggerUrl);
    msgId = 1;
    callbacks = new Map();

    ws.onmessage = (event) => {
      const data = JSON.parse(event.data);
      if (data.id && callbacks.has(data.id)) {
        callbacks.get(data.id)(data);
        callbacks.delete(data.id);
      }
    };

    const sendSignup = (method, params = {}) => new Promise(res => {
      const id = msgId++;
      callbacks.set(id, res);
      ws.send(JSON.stringify({ id, method, params }));
    });

    await new Promise(r => ws.onopen = r);
    await sendSignup('Runtime.enable');
    await sendSignup('Page.enable');
    await new Promise(r => setTimeout(r, 2000));

    let signupEval = await sendSignup('Runtime.evaluate', {
      expression: `(() => {
        const img = document.querySelector('.nd-editorial-building-img');
        const giantTitle = document.querySelector('.nd-giant-title');
        return {
          hasBuildingImg: !!img,
          clientWidth: img?.clientWidth,
          clientHeight: img?.clientHeight,
          giantTitleText: giantTitle?.innerText
        };
      })()`,
      returnByValue: true
    });

    const signupData = signupEval.result?.result?.value;
    console.log('Signup Page Inspection Result:', JSON.stringify(signupData, null, 2));

    let signupShot = await sendSignup('Page.captureScreenshot', { format: 'png' });
    if (signupShot.result?.data) {
      fs.writeFileSync('/tmp/nexdrop_signup_editorial_poster.png', Buffer.from(signupShot.result.data, 'base64'));
      console.log('Signup editorial screenshot saved: /tmp/nexdrop_signup_editorial_poster.png');
    }

    if (!signupData.hasBuildingImg) throw new Error('Building image not found on signup page!');

    console.log('\n🎉 ALL CHECKS PASSED: EDITORIAL POSTER DESIGN WITH BUILDING FULLY INTEGRATED!');

  } finally {
    chrome.kill();
  }
}

main().catch(err => {
  console.error('Test Failed:', err);
  process.exit(1);
});
