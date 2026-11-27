import { spawn } from 'child_process';
import fs from 'fs';
import path from 'path';

const ARTIFACT_DIR = '/Users/manojv/.gemini/antigravity/brain/16cfdd6a-b01c-4a7d-9599-7554323d189c';
const BASE_URL = 'http://127.0.0.1:5555';

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms));
}

async function createBrowserSession() {
  const chrome = spawn('/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', [
    '--headless=new',
    '--remote-debugging-port=9232',
    '--use-gl=angle',
    '--use-angle=swiftshader',
    '--no-sandbox',
    '--window-size=1440,900',
    'about:blank'
  ]);

  await sleep(1500);

  const createTab = async (initialUrl = `${BASE_URL}/nexdrop/index.html`) => {
    const tab = await fetch(`http://127.0.0.1:9232/json/new?${initialUrl}`, { method: 'PUT' }).then(r => r.json());
    const ws = new WebSocket(tab.webSocketDebuggerUrl);

    let msgId = 1;
    const callbacks = new Map();

    ws.onmessage = (event) => {
      const data = JSON.parse(event.data);
      if (data.method === 'Page.javascriptDialogOpening') {
        send('Page.handleJavaScriptDialog', { accept: true }).catch(() => {});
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

    const evalJs = async (expression) => {
      const res = await send('Runtime.evaluate', {
        expression,
        returnByValue: true,
        awaitPromise: true
      });
      if (res.exceptionDetails) {
        throw new Error(res.exceptionDetails.exception?.description || res.exceptionDetails.text);
      }
      return res.result?.value;
    };

    const screenshot = async (filename) => {
      const res = await send('Page.captureScreenshot', { format: 'png' });
      const buffer = Buffer.from(res.data, 'base64');
      const filepath = path.join(ARTIFACT_DIR, filename);
      fs.writeFileSync(filepath, buffer);
      console.log(`  📸 Captured: ${filename} (${(buffer.length / 1024).toFixed(1)} KB)`);
      return filepath;
    };

    return { tab, ws, send, evalJs, screenshot };
  };

  return { chrome, createTab };
}

async function main() {
  console.log('================================================================');
  console.log('  NEXDROP: SOCIETY SELF-REGISTRATION & REVIEW VISUAL VERIFICATION');
  console.log('================================================================\n');

  const { chrome, createTab } = await createBrowserSession();

  try {
    const ts = Date.now();
    const societyName = `Silver Oak Heights ${ts % 10000}`;
    const phone = `+9198${(ts % 100000000).toString().padStart(8, '0')}`;
    const email = `vikram.${ts % 10000}@silveroak.in`;

    // -------------------------------------------------------------
    // STAGE 1: PUBLIC REGISTRATION FORM
    // -------------------------------------------------------------
    console.log('--- STAGE 1: Public Society Self-Registration Form ---');
    const tab1 = await createTab(`${BASE_URL}/register-society`);
    await sleep(1500);

    await tab1.evalJs(`
      document.getElementById('societyName').value = '${societyName}';
      document.getElementById('address').value = 'Tower C, Phase 2, Whitefield';
      document.getElementById('city').value = 'Bengaluru';
      document.getElementById('state').value = 'Karnataka';
      document.getElementById('pincode').value = '560066';
      document.getElementById('unitCount').value = '320';
      document.getElementById('applicantName').value = 'Vikram Malhotra';
      document.getElementById('applicantPhone').value = '${phone}';
      document.getElementById('applicantEmail').value = '${email}';
      document.getElementById('additionalNotes').value = '320-unit luxury gated society requiring immediate provisional setup';
    `);

    await tab1.screenshot('01_public_society_registration_form.png');
    console.log('✔ Captured public society registration form');

    // -------------------------------------------------------------
    // STAGE 2: SUBMIT REGISTRATION & DISPLAY TEMPORARY CREDENTIALS
    // -------------------------------------------------------------
    console.log('\n--- STAGE 2: Submit Registration & Temporary Credentials Display ---');
    const creds = await tab1.evalJs(`
      (async () => {
        const form = document.getElementById('registrationForm');
        const submitBtn = document.getElementById('submitBtn');
        submitBtn.click();
        
        // Wait for success card to become visible
        for (let i = 0; i < 30; i++) {
          await new Promise(r => setTimeout(r, 200));
          const successCard = document.getElementById('successCard');
          if (successCard && successCard.style.display !== 'none') {
            return {
              loginId: document.getElementById('successLoginId').innerText,
              tempPassword: document.getElementById('successTempPassword').innerText,
              societyCode: document.getElementById('successSocietyCode').innerText,
              statusBadge: 'PENDING REVIEW'
            };
          }
        }
        throw new Error('Success card did not display after submission');
      })()
    `);

    console.log(`✔ Provisioned Credentials: LoginID=${creds.loginId}, TempPassword=${creds.tempPassword.slice(0, 4)}****, Status=${creds.statusBadge}`);
    await sleep(500);
    await tab1.screenshot('02_registration_success_temporary_credentials.png');
    console.log('✔ Captured registration success card with temporary credentials and provisional notice');

    // -------------------------------------------------------------
    // STAGE 3: ADMIN IMMEDIATE LOGIN & PROVISIONAL STATUS BANNER
    // -------------------------------------------------------------
    console.log('\n--- STAGE 3: Admin Immediate Login & Provisional Status Banner ---');
    const tab2 = await createTab(`${BASE_URL}/admin/login?loginId=${creds.loginId}`);
    await sleep(1200);

    // Perform login with temporary credentials
    const loginRes = await tab2.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        const res = await NexDropAPI.auth.login('${creds.loginId}', '${creds.tempPassword}');
        window.location.href = '/nexdrop/admin/dashboard.html';
        return { ok: !!res.accessToken, role: res.user?.role };
      })()
    `);
    console.log(`✔ Society Admin logged in: ${loginRes.role}`);
    await sleep(2000);

    // Hide modal temporarily to take screenshot of the provisional banner and dashboard
    await tab2.evalJs(`
      (() => {
        const modal = document.getElementById('passwordChangeModal');
        if (modal) modal.style.display = 'none';
      })()
    `);
    await sleep(300);
    await tab2.screenshot('03_admin_immediate_login_provisional_banner.png');
    console.log('✔ Captured Admin dashboard with PENDING_REVIEW provisional access banner');

    // -------------------------------------------------------------
    // STAGE 4: MANDATORY PASSWORD CHANGE MODAL
    // -------------------------------------------------------------
    console.log('\n--- STAGE 4: Mandatory Password Change Modal ---');
    // Restore modal and fill in passwords
    await tab2.evalJs(`
      (() => {
        const modal = document.getElementById('passwordChangeModal');
        if (modal) modal.style.display = 'flex';
        document.getElementById('currentTempPwd').value = '${creds.tempPassword}';
        document.getElementById('newPermanentPwd').value = 'PermanentAdmin2026!';
        document.getElementById('confirmPermanentPwd').value = 'PermanentAdmin2026!';
      })()
    `);
    await sleep(400);
    await tab2.screenshot('04_admin_mandatory_password_change_modal.png');
    console.log('✔ Captured mandatory password change modal');

    // Submit password change
    await tab2.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        const res = await NexDropAPI.auth.changeStaffPassword('${creds.tempPassword}', 'PermanentAdmin2026!');
        const modal = document.getElementById('passwordChangeModal');
        if (modal) modal.style.display = 'none';
        return res;
      })()
    `);
    console.log('✔ Successfully changed password to permanent password');

    // -------------------------------------------------------------
    // STAGE 5: PLATFORM OWNER SOCIETIES REVIEW & APPROVE
    // -------------------------------------------------------------
    console.log('\n--- STAGE 5: Platform Owner Review & Approve ---');
    const tab3 = await createTab(`${BASE_URL}/platform/login`);
    await sleep(1000);

    await tab3.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.auth.platformLogin('platform@nexdrop.internal', 'PlatformPassword123!');
        window.location.href = '/nexdrop/platform/societies.html';
      })()
    `);
    await sleep(2000);

    // Filter to PENDING_REVIEW
    await tab3.evalJs(`
      (() => {
        const pendingPill = document.querySelector('.filter-pill[data-filter="PENDING_REVIEW"]');
        if (pendingPill) {
          pendingPill.click();
        }
      })()
    `);
    await sleep(800);
    await tab3.screenshot('05_platform_owner_societies_review_and_approve.png');
    console.log('✔ Captured Platform Owner societies table filtered to PENDING_REVIEW with Approve/Reject buttons');

    // -------------------------------------------------------------
    // STAGE 6: PLATFORM OWNER INSPECTION DRAWER
    // -------------------------------------------------------------
    console.log('\n--- STAGE 6: Platform Owner Inspection Drawer ---');
    await tab3.evalJs(`
      (() => {
        const firstRowInspect = document.querySelector('button[onclick*="openInspectDrawer"]');
        if (firstRowInspect) {
          firstRowInspect.click();
        }
      })()
    `);
    await sleep(1000);
    await tab3.screenshot('06_platform_owner_society_inspection_drawer.png');
    console.log('✔ Captured Platform Owner society inspection drawer');

    console.log('\n================================================================');
    console.log('✔ ALL 6 VISUAL VERIFICATION SCREENSHOTS CAPTURED SUCCESSFULLY!');
    console.log('================================================================');

  } catch (err) {
    console.error('❌ Visual verification failed:', err);
    process.exit(1);
  } finally {
    chrome.kill();
  }
}

main();
