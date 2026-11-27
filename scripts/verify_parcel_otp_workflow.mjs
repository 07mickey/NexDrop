import { spawn } from 'child_process';
import fs from 'fs';
import path from 'path';

const ARTIFACT_DIR = '/Users/manojv/.gemini/antigravity/brain/16cfdd6a-b01c-4a7d-9599-7554323d189c';
const residentPhone = process.env.NEXDROP_E2E_RESIDENT_PHONE;
const residentPassword = process.env.NEXDROP_E2E_RESIDENT_PASSWORD;
const receptionPhone = process.env.NEXDROP_E2E_RECEPTION_PHONE;
const receptionPassword = process.env.NEXDROP_E2E_RECEPTION_PASSWORD;

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

async function createBrowserSession() {
  const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', [
    '--headless=new',
    '--remote-debugging-port=9225',
    '--use-gl=angle',
    '--use-angle=swiftshader',
    '--no-sandbox',
    '--window-size=1440,900',
    'about:blank'
  ]);

  await sleep(1500);

  const createTab = async (url = 'about:blank') => {
    const tab = await fetch(`http://127.0.0.1:9225/json/new?${url}`, { method: 'PUT' }).then(r => r.json());
    const ws = new WebSocket(tab.webSocketDebuggerUrl);

    let msgId = 1;
    const callbacks = new Map();

    ws.onmessage = (event) => {
      const data = JSON.parse(event.data);
      if (data.id && callbacks.has(data.id)) {
        callbacks.get(data.id)(data);
        callbacks.delete(data.id);
      }
    };

    const send = (method, params = {}) => new Promise((resolve, reject) => {
      const id = msgId++;
      callbacks.set(id, (res) => {
        if (res.error) reject(res.error);
        else resolve(res.result);
      });
      ws.send(JSON.stringify({ id, method, params }));
    });

    await new Promise(r => ws.onopen = r);
    await send('Runtime.enable');
    await send('Page.enable');
    await send('Network.enable');

    return { tab, ws, send };
  };

  return { chrome, createTab };
}

async function main() {
  for (const [name, value] of Object.entries({ residentPhone, residentPassword, receptionPhone, receptionPassword })) {
    if (!value) throw new Error(`Set the NEXDROP_E2E ${name} environment variable to run this workflow.`);
  }
  console.log('================================================================');
  console.log(' NEXDROP: INITIAL ONE-TIME OTP REVEAL & SUBSEQUENT GRANT WORKFLOW');
  console.log('================================================================');

  const session = await createBrowserSession();

  try {
    // 1. Authenticate via Backend API
    console.log('\n--- [Step 1] Authenticating Test Fixture Accounts ---');
    let activeSocietyId = 672;
    try {
      const socRes = await fetch('http://127.0.0.1:5555/api/v1/societies').then(r => r.json());
      if (Array.isArray(socRes) && socRes.length > 0) {
        activeSocietyId = socRes[socRes.length - 1].id;
      }
    } catch (e) {
      console.warn('Could not list societies, fallback to', activeSocietyId);
    }
    console.log('Using active Society ID:', activeSocietyId);

    const residentLoginRes = await fetch('http://127.0.0.1:5555/api/v1/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        phoneNumber: residentPhone,
        password: residentPassword,
        societyId: activeSocietyId
      })
    }).then(r => r.json());

    const residentToken = residentLoginRes.accessToken;
    const residentUser = residentLoginRes.user;
    console.log(`✔ Resident authenticated: ${residentUser.fullName} (ID: ${residentUser.id})`);

    const receptionLoginRes = await fetch('http://127.0.0.1:5555/api/v1/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        phoneNumber: receptionPhone,
        password: receptionPassword,
        societyId: activeSocietyId
      })
    }).then(r => r.json());

    const receptionToken = receptionLoginRes.accessToken;
    const receptionUser = receptionLoginRes.user;
    console.log(`✔ Reception staff authenticated: ${receptionUser.fullName} (ID: ${receptionUser.id})`);

    // 2. Open Resident Tab & Pre-Register Form
    console.log('\n--- [Step 2] Resident Pre-Registers Parcel with Delivery OTP ---');
    const residentTab = await session.createTab();

    await residentTab.send('Runtime.evaluate', {
      expression: `
        localStorage.setItem('nexdrop_access_token', '${residentToken}');
        localStorage.setItem('nexdrop_user_profile', JSON.stringify(${JSON.stringify(residentUser)}));
        location.href = 'http://127.0.0.1:5555/nexdrop/resident/pre-register.html';
      `
    });
    await sleep(2000);

    const trackingNum = `AMZ-INIT-${Date.now().toString().slice(-5)}`;

    // Fill form: Amazon, Mechanical Keyboard, OTP 849201
    await residentTab.send('Runtime.evaluate', {
      expression: `
        document.getElementById('courierSelect').value = 'Amazon Logistics';
        document.getElementById('itemDescriptionInput').value = 'Keychron Q1 Pro Mechanical Keyboard';
        document.getElementById('trackingInput').value = '${trackingNum}';
        document.getElementById('instructionsInput').value = 'Hold in vault rack A until 7 PM';
        document.getElementById('toggleOtpYes').click();
        document.getElementById('otpValueInput').value = '849201';
      `
    });
    await sleep(500);

    const shot1 = await residentTab.send('Page.captureScreenshot', { format: 'png' });
    const shot1Path = path.join(ARTIFACT_DIR, 'parcel_otp_resident_pre_register_form.png');
    fs.writeFileSync(shot1Path, Buffer.from(shot1.data, 'base64'));
    console.log(`✔ Captured Screenshot 1: ${shot1Path}`);

    // Submit form
    await residentTab.send('Runtime.evaluate', {
      expression: `document.getElementById('submitPreRegBtn').click();`
    });
    await sleep(2500);

    // 3. Open Reception Tab -> Directory shows Reveal OTP (One-Time) directly!
    console.log('\n--- [Step 3] Reception Views Directory: Initial One-Time Reveal Available Directly ---');
    const receptionTab = await session.createTab();

    await receptionTab.send('Runtime.evaluate', {
      expression: `
        localStorage.setItem('nexdrop_access_token', '${receptionToken}');
        localStorage.setItem('nexdrop_user_profile', JSON.stringify(${JSON.stringify(receptionUser)}));
        location.href = 'http://127.0.0.1:5555/nexdrop/reception/parcels.html';
      `
    });
    await sleep(2000);

    const shot2 = await receptionTab.send('Page.captureScreenshot', { format: 'png' });
    const shot2Path = path.join(ARTIFACT_DIR, 'parcel_otp_reception_initial_available.png');
    fs.writeFileSync(shot2Path, Buffer.from(shot2.data, 'base64'));
    console.log(`✔ Captured Screenshot 2: ${shot2Path}`);

    // 4. Reception Clicks Initial Reveal OTP Directly
    console.log('\n--- [Step 4] Reception Staff Clicks Initial Reveal (No Prior Approval Required) ---');
    await receptionTab.send('Runtime.evaluate', {
      expression: `
        const revealBtns = Array.from(document.querySelectorAll('button')).filter(b => b.innerText.includes('Reveal OTP'));
        if (revealBtns.length > 0) revealBtns[0].click();
      `
    });
    await sleep(2000);

    const shot3 = await receptionTab.send('Page.captureScreenshot', { format: 'png' });
    const shot3Path = path.join(ARTIFACT_DIR, 'parcel_otp_reception_one_time_revealed_modal.png');
    fs.writeFileSync(shot3Path, Buffer.from(shot3.data, 'base64'));
    console.log(`✔ Captured Screenshot 3: ${shot3Path}`);

    // 5. Reception Closes Modal -> Entitlement is permanently consumed!
    console.log('\n--- [Step 5] Modal Closed -> Initial Reveal Consumed, Request Again Available ---');
    await receptionTab.send('Runtime.evaluate', {
      expression: `document.getElementById('closeRevealModalBtn').click();`
    });
    await sleep(1500);
    await receptionTab.send('Runtime.evaluate', { expression: `location.reload();` });
    await sleep(2000);

    const shot4 = await receptionTab.send('Page.captureScreenshot', { format: 'png' });
    const shot4Path = path.join(ARTIFACT_DIR, 'parcel_otp_reception_consumed_state.png');
    fs.writeFileSync(shot4Path, Buffer.from(shot4.data, 'base64'));
    console.log(`✔ Captured Screenshot 4: ${shot4Path}`);

    // 6. Reception Requests Access Again (Subsequent Reveal Requires Resident Approval)
    console.log('\n--- [Step 6] Reception Requests Repeat Access ---');
    await receptionTab.send('Runtime.evaluate', {
      expression: `
        const reqAgainBtns = Array.from(document.querySelectorAll('button')).filter(b => b.innerText.includes('Request Access Again'));
        if (reqAgainBtns.length > 0) reqAgainBtns[0].click();
      `
    });
    await sleep(2000);

    const shot5 = await receptionTab.send('Page.captureScreenshot', { format: 'png' });
    const shot5Path = path.join(ARTIFACT_DIR, 'parcel_otp_reception_requested_pending.png');
    fs.writeFileSync(shot5Path, Buffer.from(shot5.data, 'base64'));
    console.log(`✔ Captured Screenshot 5: ${shot5Path}`);

    // 7. Resident Portal -> Sees Viewing Notice & Incoming Repeat Request
    console.log('\n--- [Step 7] Resident Views Portal -> Approves Subsequent Access Request ---');
    await residentTab.send('Runtime.evaluate', {
      expression: `location.href = 'http://127.0.0.1:5555/nexdrop/resident/parcels.html';`
    });
    await sleep(2000);

    const shot6 = await residentTab.send('Page.captureScreenshot', { format: 'png' });
    const shot6Path = path.join(ARTIFACT_DIR, 'parcel_otp_resident_approval_banner.png');
    fs.writeFileSync(shot6Path, Buffer.from(shot6.data, 'base64'));
    console.log(`✔ Captured Screenshot 6: ${shot6Path}`);

    // Resident clicks Approve
    await residentTab.send('Runtime.evaluate', {
      expression: `
        const approveBtn = Array.from(document.querySelectorAll('button')).find(b => b.innerText.includes('Approve'));
        if (approveBtn) approveBtn.click();
      `
    });
    await sleep(2000);

    const shot7 = await residentTab.send('Page.captureScreenshot', { format: 'png' });
    const shot7Path = path.join(ARTIFACT_DIR, 'parcel_otp_resident_approved_state.png');
    fs.writeFileSync(shot7Path, Buffer.from(shot7.data, 'base64'));
    console.log(`✔ Captured Screenshot 7: ${shot7Path}`);

    // 8. Reception Reloads & Reveals with Approved Repeat Grant
    console.log('\n--- [Step 8] Reception Reveals Subsequent OTP with Approved Grant ---');
    await receptionTab.send('Runtime.evaluate', { expression: `location.reload();` });
    await sleep(2000);

    await receptionTab.send('Runtime.evaluate', {
      expression: `
        const revealBtn = Array.from(document.querySelectorAll('button')).find(b => b.innerText.includes('Reveal OTP'));
        if (revealBtn) revealBtn.click();
      `
    });
    await sleep(2000);

    const shot8 = await receptionTab.send('Page.captureScreenshot', { format: 'png' });
    const shot8Path = path.join(ARTIFACT_DIR, 'parcel_otp_reception_repeat_revealed_modal.png');
    fs.writeFileSync(shot8Path, Buffer.from(shot8.data, 'base64'));
    console.log(`✔ Captured Screenshot 8: ${shot8Path}`);

    console.log('\n================================================================');
    console.log(' ALL 8 BROWSER WORKFLOW SCREENSHOTS SUCCESSFULLY CAPTURED!     ');
    console.log('================================================================');

  } catch (err) {
    console.error('Workflow error:', err);
  } finally {
    session.chrome.kill();
    process.exit(0);
  }
}

main();
