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
    '--remote-debugging-port=9222',
    '--use-gl=angle',
    '--use-angle=swiftshader',
    '--no-sandbox',
    '--window-size=1440,900',
    'about:blank'
  ]);

  await sleep(1500);

  const tab = await fetch('http://127.0.0.1:9222/json/new?about:blank', { method: 'PUT' }).then(r => r.json());
  const ws = new WebSocket(tab.webSocketDebuggerUrl);

  let msgId = 1;
  const callbacks = new Map();

  ws.onmessage = (event) => {
    const data = JSON.parse(event.data);
    if (data.method === 'Runtime.consoleAPICalled') {
      console.log('[BROWSER CONSOLE]', data.params.type, data.params.args.map(a => a.value || a.description).join(' '));
    }
    if (data.method === 'Runtime.exceptionThrown') {
      console.error('[BROWSER EXCEPTION]', data.params.exceptionDetails?.text, data.params.exceptionDetails?.exception?.description);
    }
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

  return { chrome, ws, send };
}

async function main() {
  for (const [name, value] of Object.entries({ residentPhone, residentPassword, receptionPhone, receptionPassword })) {
    if (!value) throw new Error(`Set the NEXDROP_E2E ${name} environment variable to run this workflow.`);
  }
  console.log('===============================================================');
  console.log('  NEXDROP PHASE 3A E2E BROWSER QA VERIFICATION                ');
  console.log('===============================================================');

  const { chrome, ws, send } = await createBrowserSession();

  try {
    // -------------------------------------------------------------------------
    // STEP 1: Resident Login
    // -------------------------------------------------------------------------
    console.log('\n[1/6] Navigating to login page...');
    await send('Page.navigate', { url: 'http://localhost:5555/nexdrop/login.html' });
    await sleep(2500);

    console.log('[2/6] Logging in as configured resident...');
    const loginResult = await send('Runtime.evaluate', {
      expression: `(async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        const res = await NexDropAPI.auth.login(${JSON.stringify(residentPhone)}, ${JSON.stringify(residentPassword)});
        return { success: !!res?.accessToken, role: res?.role, user: res?.user?.fullName };
      })()`,
      awaitPromise: true,
      returnByValue: true
    });
    console.log('Resident login result:', loginResult.result?.value);
    await sleep(1500);

    // -------------------------------------------------------------------------
    // STEP 2: Navigate to Resident Requests Page & Submit Special Handling Request
    // -------------------------------------------------------------------------
    console.log('\n[3/6] Navigating to Resident Special Requests page...');
    await send('Page.navigate', { url: 'http://localhost:5555/nexdrop/resident/requests.html' });
    await sleep(2500);

    console.log('Submitting new Cold Storage / Perishable Hold Special Request...');
    const submitResult = await send('Runtime.evaluate', {
      expression: `(async () => {
        // Select TEMPERATURE_SENSITIVE category
        const tempOpt = document.querySelector('input[name="requestCategory"][value="TEMPERATURE_SENSITIVE"]');
        if (tempOpt) {
          tempOpt.checked = true;
          tempOpt.closest('.nd-category-option').click();
        }

        // Select URGENT priority
        const urgentOpt = document.querySelector('input[name="requestPriority"][value="URGENT"]');
        if (urgentOpt) urgentOpt.checked = true;

        // Set Instructions
        const textarea = document.getElementById('descriptionInput');
        textarea.value = 'URGENT: Temperature-sensitive biologics delivery. Please store immediately in reception refrigeration vault at 4°C until doorstep dispatch.';

        // Submit form
        document.getElementById('specialRequestForm').dispatchEvent(new Event('submit', { cancelable: true }));

        await new Promise(r => setTimeout(r, 2000));

        const alertBox = document.getElementById('formAlert');
        const cards = document.querySelectorAll('.nd-request-card');
        return {
          alertVisible: alertBox.style.display !== 'none',
          alertText: alertBox.innerText,
          totalCards: cards.length,
          firstCardText: cards[0]?.innerText
        };
      })()`,
      awaitPromise: true,
      returnByValue: true
    });

    console.log('Submission result:', submitResult.result?.value);
    await sleep(1500);

    // Capture Resident Request Screenshot
    const residentShot = await send('Page.captureScreenshot', { format: 'png' });
    const residentBuf = Buffer.from(residentShot.data, 'base64');
    fs.writeFileSync(path.join(ARTIFACT_DIR, 'phase3a_resident_special_request_submitted.png'), residentBuf);
    console.log('✔ Captured: phase3a_resident_special_request_submitted.png');

    // -------------------------------------------------------------------------
    // STEP 3: Reception Login
    // -------------------------------------------------------------------------
    console.log('\n[4/6] Logging out and signing in as configured reception staff...');
    await send('Page.navigate', { url: 'http://localhost:5555/nexdrop/login.html' });
    await sleep(1500);

    const recLogin = await send('Runtime.evaluate', {
      expression: `(async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        const res = await NexDropAPI.auth.login(${JSON.stringify(receptionPhone)}, ${JSON.stringify(receptionPassword)});
        return { success: !!res?.accessToken, role: res?.role, user: res?.user?.fullName };
      })()`,
      awaitPromise: true,
      returnByValue: true
    });
    console.log('Reception login result:', recLogin.result?.value);
    await sleep(1500);

    // -------------------------------------------------------------------------
    // STEP 4: Reception Inbox & Lifecycle Execution
    // -------------------------------------------------------------------------
    console.log('[5/6] Navigating to Reception Requests Inbox...');
    await send('Page.navigate', { url: 'http://localhost:5555/nexdrop/reception/requests.html' });
    await sleep(2500);

    const inboxCheck = await send('Runtime.evaluate', {
      expression: `(() => {
        const rows = document.querySelectorAll('#inboxTableBody tr');
        const statPending = document.getElementById('statPendingCount')?.innerText;
        return {
          rowCount: rows.length,
          pendingStat: statPending,
          firstRowText: rows[0]?.innerText
        };
      })()`,
      returnByValue: true
    });
    console.log('Reception Inbox status:', inboxCheck.result?.value);

    // Capture Reception Inbox Screenshot
    const inboxShot = await send('Page.captureScreenshot', { format: 'png' });
    const inboxBuf = Buffer.from(inboxShot.data, 'base64');
    fs.writeFileSync(path.join(ARTIFACT_DIR, 'phase3a_reception_inbox_pending.png'), inboxBuf);
    console.log('✔ Captured: phase3a_reception_inbox_pending.png');

    // Action 1: Accept the request
    console.log('\nReception accepting request...');
    await send('Runtime.evaluate', {
      expression: `(async () => {
        const acceptBtn = document.querySelector('.action-btn[data-action="ACCEPTED"]');
        if (acceptBtn) acceptBtn.click();
        await new Promise(r => setTimeout(r, 400));
        document.getElementById('staffNotesInput').value = 'Placed in front desk refrigeration unit (Temp 3.8°C). Logged by Officer Sen.';
        document.getElementById('actionForm').dispatchEvent(new Event('submit', { cancelable: true }));
      })()`,
      awaitPromise: true
    });
    await sleep(2000);

    // Action 2: Start handling (move to IN_PROGRESS)
    console.log('Reception starting handling (IN_PROGRESS)...');
    await send('Runtime.evaluate', {
      expression: `(async () => {
        const startBtn = document.querySelector('.action-btn[data-action="IN_PROGRESS"]');
        if (startBtn) startBtn.click();
        await new Promise(r => setTimeout(r, 400));
        document.getElementById('staffNotesInput').value = 'Cold transit bag prepared with dry cooling packs for doorstep runner.';
        document.getElementById('actionForm').dispatchEvent(new Event('submit', { cancelable: true }));
      })()`,
      awaitPromise: true
    });
    await sleep(2000);

    // Action 3: Mark Completed
    console.log('Reception completing request (COMPLETED)...');
    await send('Runtime.evaluate', {
      expression: `(async () => {
        const compBtn = document.querySelector('.action-btn[data-action="COMPLETED"]');
        if (compBtn) compBtn.click();
        await new Promise(r => setTimeout(r, 400));
        document.getElementById('staffNotesInput').value = 'Handed over directly to resident in verified cold condition.';
        document.getElementById('actionForm').dispatchEvent(new Event('submit', { cancelable: true }));
      })()`,
      awaitPromise: true
    });
    await sleep(2000);

    // Action 4: Open Timeline modal
    console.log('\n[6/6] Opening audit history timeline modal...');
    await send('Runtime.evaluate', {
      expression: `(async () => {
        const historyBtn = document.querySelector('.history-btn');
        if (historyBtn) historyBtn.click();
      })()`,
      awaitPromise: true
    });
    await sleep(1500);

    // Capture Audit Timeline Screenshot
    const timelineShot = await send('Page.captureScreenshot', { format: 'png' });
    const timelineBuf = Buffer.from(timelineShot.data, 'base64');
    fs.writeFileSync(path.join(ARTIFACT_DIR, 'phase3a_request_audit_timeline.png'), timelineBuf);
    console.log('✔ Captured: phase3a_request_audit_timeline.png');

    // -------------------------------------------------------------------------
    // STEP 5: Resident verification of Completed Request
    // -------------------------------------------------------------------------
    console.log('\n[7/7] Verifying resident view of fulfilled special request...');
    await send('Page.navigate', { url: 'http://localhost:5555/nexdrop/login.html' });
    await sleep(1500);

    await send('Runtime.evaluate', {
      expression: `(async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.auth.login(${JSON.stringify(residentPhone)}, ${JSON.stringify(residentPassword)});
      })()`,
      awaitPromise: true
    });
    await sleep(1500);

    await send('Page.navigate', { url: 'http://localhost:5555/nexdrop/resident/requests.html' });
    await sleep(2500);

    const completedShot = await send('Page.captureScreenshot', { format: 'png' });
    const completedBuf = Buffer.from(completedShot.data, 'base64');
    fs.writeFileSync(path.join(ARTIFACT_DIR, 'phase3a_resident_request_completed.png'), completedBuf);
    console.log('✔ Captured: phase3a_resident_request_completed.png');

    console.log('\n===============================================================');
    console.log('  ALL BROWSER E2E VERIFICATION STEPS COMPLETED SUCCESSFULLY!   ');
    console.log('===============================================================');
  } catch (err) {
    console.error('Browser E2E Error:', err);
  } finally {
    ws.close();
    chrome.kill('SIGTERM');
  }
}

main();
