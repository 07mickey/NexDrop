import { spawn } from 'child_process';
import fs from 'fs';
import path from 'path';

const ARTIFACT_DIR = '/Users/manojv/.gemini/antigravity/brain/16cfdd6a-b01c-4a7d-9599-7554323d189c';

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
    console.log('  TESTING CINEMATIC LOGIN WITH IMAGE 2 WHITE CARD UI  ');
    console.log('======================================================');

    let tab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/login.html', { method: 'PUT' }).then(r => r.json());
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

    // 1. Evaluate Desktop Layout & Visual Styling of the New White Card (Image 2)
    let desktopEval = await send('Runtime.evaluate', {
      expression: `(() => {
        const img = document.querySelector('.nd-cinema-building-img');
        const giantBrand = document.querySelector('.nd-cinema-giant-brand');
        const authCard = document.querySelector('.nd-cinema-auth-card');
        const submitBtn = document.getElementById('submitBtn');
        const googleBtn = document.getElementById('googleDemoBtn');
        const cardStyle = authCard ? window.getComputedStyle(authCard) : null;
        const btnStyle = submitBtn ? window.getComputedStyle(submitBtn) : null;
        const brandStyle = giantBrand ? window.getComputedStyle(giantBrand) : null;
        const rolePills = document.querySelectorAll('.nd-role-pill-btn');
        const inputIcons = document.querySelectorAll('.nd-input-icon');
        const headerLogo = document.querySelector('.nd-cinema-logo-img');
        const cardLogo = document.querySelector('.nd-card-brand-img');
        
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
          rolePillsCount: rolePills.length,
          inputIconsCount: inputIcons.length,
          hasGoogleBtn: !!googleBtn,
          headerLogoRendered: !!headerLogo && headerLogo.complete && headerLogo.naturalWidth > 0,
          cardLogoRendered: !!cardLogo && cardLogo.complete && cardLogo.naturalWidth > 0
        };
      })()`,
      returnByValue: true
    });

    const dMetrics = desktopEval.result?.result?.value;
    console.log('White Card & Layout Metrics:\n', JSON.stringify(dMetrics, null, 2));

    // 2. Test Role Switching Pills
    let roleSwitch = await send('Runtime.evaluate', {
      expression: `(() => {
        const receptionBtn = document.querySelector('.nd-role-pill-btn[data-role="RECEPTION"]');
        receptionBtn.click();
        const phone = document.getElementById('phoneInput').value;
        const btnText = document.getElementById('submitBtn').innerText;
        const isSelected = receptionBtn.classList.contains('selected');
        
        // Switch to Resident
        const residentBtn = document.querySelector('.nd-role-pill-btn[data-role="RESIDENT"]');
        residentBtn.click();
        const residentPhone = document.getElementById('phoneInput').value;
        const residentBtnText = document.getElementById('submitBtn').innerText;

        return { receptionPhone: phone, isSelected, residentPhone, residentBtnText };
      })()`,
      returnByValue: true
    });
    console.log('Role Switching Test:', roleSwitch.result?.result?.value);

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
      console.log('Desktop screenshot saved to /tmp and artifact dir.');
    }

    // Assertions
    if (dMetrics.imageRenderedHeight < 600) throw new Error('Building image under 600px');
    if (dMetrics.authCardBg !== 'rgb(255, 255, 255)') throw new Error(`Card is not white: ${dMetrics.authCardBg}`);
    if (dMetrics.btnBg !== 'rgb(11, 36, 24)') throw new Error(`Button is not Midnight Evergreen: ${dMetrics.btnBg}`);
    if (dMetrics.rolePillsCount !== 4) throw new Error(`Expected 4 role pills, got ${dMetrics.rolePillsCount}`);

    ws.close();

    // 5. Mobile Emulation (390x844)
    console.log('\n======================================================');
    console.log('  TESTING MOBILE VIEWPORT (390x844)                   ');
    console.log('======================================================');

    tab = await fetch('http://127.0.0.1:9222/json/new?http://localhost:5500/nexdrop/login.html', { method: 'PUT' }).then(r => r.json());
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
