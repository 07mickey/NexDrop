import { spawn } from 'child_process';
import fs from 'fs';
import path from 'path';

const ARTIFACT_DIR = '/Users/manojv/Documents/Codex/2026-11-27/referenced-chatgpt-conversation-this-is-an/outputs';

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

  await new Promise(r => setTimeout(r, 1500));

  try {
    console.log('\n======================================================');
    console.log('  TESTING SOCIETY ADMIN LOGIN AND PASSWORD REQUEST UI  ');
    console.log('======================================================');

    let tab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/admin/login.html', { method: 'PUT' }).then(r => r.json());
    let ws = new WebSocket(tab.webSocketDebuggerUrl);
    let msgId = 1;
    let callbacks = new Map();
    const exceptions = [];

    ws.onmessage = (event) => {
      const data = JSON.parse(event.data);
      if (data.method === 'Runtime.exceptionThrown') {
        exceptions.push(data.params.exceptionDetails);
        console.error('[BROWSER EXCEPTION]', data.params.exceptionDetails);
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
    await new Promise(r => setTimeout(r, 2000));

    // 1. Evaluate Desktop Layout, branding, and request controls.
    let desktopEval = await send('Runtime.evaluate', {
      expression: `(() => {
        const img = document.querySelector('.nd-cinema-building-img');
        const giantBrand = document.querySelector('.nd-cinema-giant-brand');
        const authCard = document.querySelector('.nd-cinema-auth-card');
        const submitBtn = document.getElementById('submitBtn');
        const cardStyle = authCard ? window.getComputedStyle(authCard) : null;
        const btnStyle = submitBtn ? window.getComputedStyle(submitBtn) : null;
        const brandStyle = giantBrand ? window.getComputedStyle(giantBrand) : null;
        const inputIcons = document.querySelectorAll('.nd-input-icon');
        const headerLogo = document.querySelector('.nd-cinema-logo-img');
        const cardLogo = document.querySelector('.nd-card-brand-img');
        const requestLink = document.getElementById('showPasswordRequestBtn');
        
        return {
          windowInnerWidth: window.innerWidth,
          windowInnerHeight: window.innerHeight,
          documentScrollWidth: document.documentElement.scrollWidth,
          hasHorizontalScroll: document.documentElement.scrollWidth > window.innerWidth,
          imageRenderedWidth: img?.clientWidth,
          imageRenderedHeight: img?.clientHeight,
          giantTypographyFontSize: brandStyle?.fontSize,
          authCardBg: cardStyle?.backgroundColor,
          authCardBorderRadius: cardStyle?.borderRadius,
          authCardBoxShadow: cardStyle?.boxShadow,
          btnBg: btnStyle?.backgroundColor,
          inputIconsCount: inputIcons.length,
          hasPasswordRequestLink: !!requestLink,
          headerLogoRendered: !!headerLogo && headerLogo.complete && headerLogo.naturalWidth > 0,
          cardLogoRendered: !!cardLogo && cardLogo.complete && cardLogo.naturalWidth > 0
        };
      })()`,
      returnByValue: true
    });

    const dMetrics = desktopEval.result?.result?.value;
    console.log('White Card & Layout Metrics:\n', JSON.stringify(dMetrics, null, 2));

    // 2. Open the password request panel and verify its fields.
    const requestPanel = await send('Runtime.evaluate', {
      expression: `(() => {
        document.getElementById('showPasswordRequestBtn').click();
        return {
          expanded: document.getElementById('showPasswordRequestBtn').getAttribute('aria-expanded'),
          visible: !document.getElementById('passwordRequestPanel').hidden,
          hasLoginId: !!document.getElementById('requestStaffLoginId'),
          hasRequestButton: !!document.getElementById('submitPasswordRequestBtn')
        };
      })()`,
      returnByValue: true
    });
    console.log('Password assistance request panel:', requestPanel.result?.result?.value);

    // 3. Test Password Visibility Toggle
    let pwdToggle = await send('Runtime.evaluate', {
      expression: `(() => {
        const toggleBtn = document.getElementById('pwdToggleBtn');
        const pwdInput = document.getElementById('passwordInput');
        toggleBtn.click();
        const type1 = pwdInput.type;
        toggleBtn.click();
        const type2 = pwdInput.type;
        return { afterFirstClick: type1, afterSecondClick: type2 };
      })()`,
      returnByValue: true
    });
    console.log('Password Visibility Toggle Test:', pwdToggle.result?.result?.value);

    // 4. Capture Desktop Screenshot
    let desktopShot = await send('Page.captureScreenshot', { format: 'png' });
    if (desktopShot.result?.data) {
      const buffer = Buffer.from(desktopShot.result.data, 'base64');
      fs.writeFileSync('/tmp/nexdrop_login_cinematic_desktop.png', buffer);
      fs.writeFileSync(path.join(ARTIFACT_DIR, 'nexdrop_login_cinematic_desktop.png'), buffer);
    console.log('Society Admin login screenshot saved to /tmp and outputs.');
    }

    // Assertions
    if (dMetrics.imageRenderedHeight < 600) throw new Error('Building image under 600px');
    if (dMetrics.authCardBg !== 'rgb(255, 255, 255)') throw new Error(`Card is not white: ${dMetrics.authCardBg}`);
    if (dMetrics.btnBg !== 'rgb(11, 36, 24)') throw new Error(`Button is not Midnight Evergreen: ${dMetrics.btnBg}`);
    if (!dMetrics.hasPasswordRequestLink) throw new Error('Password assistance request link is missing');
    if (requestPanel.result?.result?.value?.expanded !== 'true' || !requestPanel.result?.result?.value?.hasLoginId) throw new Error('Password assistance request panel did not open correctly');

    await send('Page.navigate', { url: 'http://localhost:5500/nexdrop/platform/login.html' });
    await new Promise(r => setTimeout(r, 1000));
    const platformForm = await send('Runtime.evaluate', {
      expression: `(() => ({
        hasForm: !!document.getElementById('platformLoginForm'),
        identifierRequired: document.getElementById('identifierInput')?.required,
        passwordRequired: document.getElementById('passwordInput')?.required,
        hasSubmit: !!document.getElementById('submitBtn'),
        logoRendered: document.querySelector('.nd-card-brand-img')?.naturalWidth > 0
      }))()`,
      returnByValue: true
    });
    const platformMetrics = platformForm.result?.result?.value;
    if (!platformMetrics?.hasForm || !platformMetrics.identifierRequired || !platformMetrics.passwordRequired || !platformMetrics.logoRendered) {
      throw new Error(`Platform Owner login page is incomplete: ${JSON.stringify(platformMetrics)}`);
    }
    const platformShot = await send('Page.captureScreenshot', { format: 'png' });
    if (platformShot.result?.data) {
      const buffer = Buffer.from(platformShot.result.data, 'base64');
      fs.writeFileSync(path.join(ARTIFACT_DIR, 'nexdrop_platform_owner_login.png'), buffer);
    }
    console.log('Platform Owner login UI and logo verified.');

    ws.close();

    // 5. Mobile Emulation (390x844)
    console.log('\n======================================================');
    console.log('  TESTING MOBILE VIEWPORT (390x844)                   ');
    console.log('======================================================');

    tab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/admin/login.html', { method: 'PUT' }).then(r => r.json());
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

    const sendMobile = (method, params = {}) => new Promise(res => {
      const id = msgId++;
      callbacks.set(id, res);
      ws.send(JSON.stringify({ id, method, params }));
    });

    await new Promise(r => ws.onopen = r);
    await sendMobile('Runtime.enable');
    await sendMobile('Page.enable');

    await sendMobile('Emulation.setDeviceMetricsOverride', {
      width: 390,
      height: 844,
      deviceScaleFactor: 2,
      mobile: true
    });
    await new Promise(r => setTimeout(r, 1500));

    let mobileShot = await sendMobile('Page.captureScreenshot', { format: 'png' });
    if (mobileShot.result?.data) {
      const buffer = Buffer.from(mobileShot.result.data, 'base64');
      fs.writeFileSync('/tmp/nexdrop_login_cinematic_mobile.png', buffer);
      fs.writeFileSync(path.join(ARTIFACT_DIR, 'nexdrop_login_cinematic_mobile.png'), buffer);
      console.log('Mobile screenshot saved to /tmp and artifact dir.');
    }
    ws.close();

    // 6. Test Signup Page
    console.log('\n======================================================');
    console.log('  TESTING SIGNUP PAGE (1440x900)                      ');
    console.log('======================================================');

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
    await new Promise(r => setTimeout(r, 1500));

    let signupShot = await sendSignup('Page.captureScreenshot', { format: 'png' });
    if (signupShot.result?.data) {
      const buffer = Buffer.from(signupShot.result.data, 'base64');
      fs.writeFileSync('/tmp/nexdrop_signup_cinematic_desktop.png', buffer);
      fs.writeFileSync(path.join(ARTIFACT_DIR, 'nexdrop_signup_cinematic_desktop.png'), buffer);
      console.log('Signup screenshot saved to /tmp and artifact dir.');
    }
    ws.close();

    // 7. Test Home Page (1440x900)
    console.log('\n======================================================');
    console.log('  TESTING HOME PAGE LOGO (1440x900)                   ');
    console.log('======================================================');

    tab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/index.html', { method: 'PUT' }).then(r => r.json());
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

    const sendHome = (method, params = {}) => new Promise(res => {
      const id = msgId++;
      callbacks.set(id, res);
      ws.send(JSON.stringify({ id, method, params }));
    });

    await new Promise(r => ws.onopen = r);
    await sendHome('Runtime.enable');
    await sendHome('Page.enable');
    await new Promise(r => setTimeout(r, 1500));

    let homeShot = await sendHome('Page.captureScreenshot', { format: 'png' });
    if (homeShot.result?.data) {
      const buffer = Buffer.from(homeShot.result.data, 'base64');
      fs.writeFileSync('/tmp/nexdrop_home_with_new_logo.png', buffer);
      fs.writeFileSync(path.join(ARTIFACT_DIR, 'nexdrop_home_with_new_logo.png'), buffer);
      console.log('Home page screenshot saved to /tmp and artifact dir.');
    }
    ws.close();

    console.log('\n🎉 ALL CHECKS COMPLETED AND SCREENSHOTS CAPTURED SUCCESSFULLY!');
  } finally {
    chrome.kill();
  }
}

main().catch(err => {
  console.error('Test Execution Error:', err);
  process.exit(1);
});
