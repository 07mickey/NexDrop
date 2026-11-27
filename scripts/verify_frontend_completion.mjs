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
    '--remote-debugging-port=9234',
    '--use-gl=angle',
    '--use-angle=swiftshader',
    '--no-sandbox',
    '--window-size=1440,900',
    'about:blank'
  ]);

  await sleep(1500);

  const createTab = async (initialUrl = `${BASE_URL}/nexdrop/index.html`) => {
    const tab = await fetch(`http://127.0.0.1:9234/json/new?${initialUrl}`, { method: 'PUT' }).then(r => r.json());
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

    const navigate = async (url) => {
      await send('Page.navigate', { url });
      await sleep(2000);
    };

    return { tab, ws, send, evalJs, screenshot, navigate };
  };

  return { chrome, createTab };
}

async function main() {
  console.log('================================================================');
  console.log('  NEXDROP: FRONTEND COMPLETION & VISUAL QUALITY AUDIT (13 SCREENS)');
  console.log('================================================================\n');

  const { chrome, createTab } = await createBrowserSession();

  try {
    const ts = Date.now();
    const societyName = `Prestige Greenfields ${ts % 10000}`;
    const phone = `+9198${(ts % 100000000).toString().padStart(8, '0')}`;
    const email = `admin.${ts % 10000}@greenfields.in`;

    // -------------------------------------------------------------
    // SCREEN 1: PUBLIC LANDING PAGE
    // -------------------------------------------------------------
    console.log('--- SCREEN 1: Public Landing Page ---');
    const tab1 = await createTab(`${BASE_URL}/nexdrop/index.html`);
    await sleep(2000);
    await tab1.screenshot('01_public_landing_page.png');
    console.log('✔ Captured 01_public_landing_page.png');

    // -------------------------------------------------------------
    // SCREEN 2: SOCIETY REGISTRATION
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 2: Society Self-Registration Page ---');
    const tab2 = await createTab(`${BASE_URL}/nexdrop/register-society.html`);
    await sleep(1500);

    await tab2.evalJs(`
      (() => {
        document.getElementById('societyName').value = '${societyName}';
        document.getElementById('address').value = 'Tower 5, Outer Ring Road';
        document.getElementById('city').value = 'Bengaluru';
        document.getElementById('state').value = 'Karnataka';
        document.getElementById('pincode').value = '560103';
        document.getElementById('unitCount').value = '280';
        document.getElementById('applicantName').value = 'Siddharth Varma';
        document.getElementById('applicantPhone').value = '${phone}';
        document.getElementById('applicantEmail').value = '${email}';
        document.getElementById('additionalNotes').value = '280-unit premium residential society requesting onboarding';
      })()
    `);
    await sleep(400);
    await tab2.screenshot('02_society_registration.png');
    console.log('✔ Captured 02_society_registration.png');

    // -------------------------------------------------------------
    // SCREEN 3: REGISTRATION SUCCESS AND CREDENTIALS
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 3: Registration Success & Temporary Credentials ---');
    const creds = await tab2.evalJs(`
      (async () => {
        const submitBtn = document.getElementById('submitBtn');
        submitBtn.click();
        
        for (let i = 0; i < 40; i++) {
          await new Promise(r => setTimeout(r, 250));
          const successCard = document.getElementById('successCard');
          const loginIdEl = document.getElementById('successLoginId');
          if (successCard && successCard.style.display !== 'none' && loginIdEl && loginIdEl.innerText !== '—' && loginIdEl.innerText.startsWith('ADM-')) {
            return {
              loginId: loginIdEl.innerText.trim(),
              tempPassword: document.getElementById('successTempPassword').innerText.trim(),
              societyCode: document.getElementById('successSocietyCode').innerText.trim(),
              societyName: document.getElementById('successSocietyName').innerText.trim()
            };
          }
        }
        throw new Error('Success card did not display after submission');
      })()
    `);

    console.log(`✔ Provisioned Credentials: LoginID=${creds.loginId}, SocietyCode=${creds.societyCode}`);
    await sleep(500);
    await tab2.screenshot('03_registration_success_and_credentials.png');
    console.log('✔ Captured 03_registration_success_and_credentials.png');

    // -------------------------------------------------------------
    // SCREEN 4: SOCIETY ADMIN DASHBOARD
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 4: Society Admin Dashboard ---');
    const tabAdmin = await createTab(`${BASE_URL}/nexdrop/admin/login.html?loginId=${creds.loginId}`);
    await sleep(1500);

    // Perform login with temporary credentials
    await tabAdmin.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.auth.adminLogin('${creds.loginId}', '${creds.tempPassword}');
      })()
    `);
    await tabAdmin.navigate(`${BASE_URL}/nexdrop/admin/dashboard.html`);
    await sleep(500);

    // Hide mandatory modal temporarily to capture dashboard overview and provisional banner
    await tabAdmin.evalJs(`
      (() => {
        const modal = document.getElementById('passwordChangeModal');
        if (modal) modal.style.display = 'none';
      })()
    `);
    await sleep(400);
    await tabAdmin.screenshot('04_society_admin_dashboard.png');
    console.log('✔ Captured 04_society_admin_dashboard.png');

    // Perform password change to permanent password and re-login to acquire active JWT
    await tabAdmin.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.auth.changeStaffPassword('${creds.tempPassword}', 'PermanentAdmin2026!');
        await NexDropAPI.auth.adminLogin('${creds.loginId}', 'PermanentAdmin2026!');
      })()
    `);
    console.log('✔ Password changed and authenticated with permanent credential');

    // -------------------------------------------------------------
    // SCREEN 5: RESIDENT MANAGEMENT
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 5: Society Admin Resident Management ---');
    await tabAdmin.navigate(`${BASE_URL}/nexdrop/admin/residents.html`);
    await tabAdmin.screenshot('05_society_admin_resident_management.png');
    console.log('✔ Captured 05_society_admin_resident_management.png');

    // -------------------------------------------------------------
    // SCREEN 6: RECEPTIONIST & RUNNER MANAGEMENT
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 6: Receptionist and Runner Management ---');
    await tabAdmin.navigate(`${BASE_URL}/nexdrop/admin/staff-management.html`);
    await tabAdmin.screenshot('06_receptionist_and_runner_management.png');
    console.log('✔ Captured 06_receptionist_and_runner_management.png');

    // -------------------------------------------------------------
    // SCREEN 7: PARCEL MANAGEMENT
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 7: Parcel Management ---');
    await tabAdmin.navigate(`${BASE_URL}/nexdrop/admin/parcels.html`);
    await tabAdmin.screenshot('07_parcel_management.png');
    console.log('✔ Captured 07_parcel_management.png');

    // -------------------------------------------------------------
    // SCREEN 8: SOCIETY ADMIN SUPPORT
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 8: Society Admin Support Desk ---');
    await tabAdmin.navigate(`${BASE_URL}/nexdrop/admin/support.html`);

    // Create a support ticket from this society so it has a live thread
    await tabAdmin.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        try {
          await NexDropAPI.admin.support.createIssue({
            title: 'Smart locker bay 04 latch unresponsive in Tower C',
            category: 'HARDWARE',
            priority: 'HIGH',
            description: 'Locker bay 04 solenoid latch is failing to release when runner inputs collection OTP. Requesting remote diagnostic check.'
          });
        } catch (e) {
          console.warn('Issue creation warning:', e);
        }
      })()
    `);
    await tabAdmin.navigate(`${BASE_URL}/nexdrop/admin/support.html`);
    await tabAdmin.screenshot('08_society_admin_support.png');
    console.log('✔ Captured 08_society_admin_support.png');

    // -------------------------------------------------------------
    // PLATFORM OWNER CONTEXT
    // -------------------------------------------------------------
    const tabPlatform = await createTab(`${BASE_URL}/nexdrop/platform/login.html`);
    await sleep(1500);

    await tabPlatform.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.auth.platformLogin('platform@nexdrop.internal', 'PlatformPassword123!');
      })()
    `);
    await tabPlatform.navigate(`${BASE_URL}/nexdrop/platform/dashboard.html`);
    await sleep(500);

    // -------------------------------------------------------------
    // SCREEN 9: PLATFORM OWNER DASHBOARD
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 9: Platform Owner Dashboard ---');
    await tabPlatform.screenshot('09_platform_owner_dashboard.png');
    console.log('✔ Captured 09_platform_owner_dashboard.png');

    // -------------------------------------------------------------
    // SCREEN 10: PLATFORM OWNER SOCIETY DIRECTORY
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 10: Platform Owner Society Directory ---');
    await tabPlatform.navigate(`${BASE_URL}/nexdrop/platform/societies.html`);

    // Activate PENDING_REVIEW filter pill to show societies awaiting review
    await tabPlatform.evalJs(`
      (() => {
        const pill = document.querySelector('.filter-pill[data-filter="PENDING_REVIEW"]');
        if (pill) pill.click();
      })()
    `);
    await sleep(800);
    await tabPlatform.screenshot('10_platform_owner_society_directory.png');
    console.log('✔ Captured 10_platform_owner_society_directory.png');

    // Extract society ID from table for Screen 11
    const inspectedSocId = await tabPlatform.evalJs(`
      (() => {
        const btn = document.querySelector('button[data-id]');
        return btn ? btn.dataset.id : '1';
      })()
    `);

    // -------------------------------------------------------------
    // SCREEN 11: COMPLETE SOCIETY DETAILS
    // -------------------------------------------------------------
    console.log(`\n--- SCREEN 11: Complete Society Details (ID: ${inspectedSocId}) ---`);
    await tabPlatform.navigate(`${BASE_URL}/nexdrop/platform/society-details.html?id=${inspectedSocId}`);
    await tabPlatform.screenshot('11_complete_society_details.png');
    console.log('✔ Captured 11_complete_society_details.png');

    // -------------------------------------------------------------
    // SCREEN 12: PLATFORM OWNER SUPPORT DESK
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 12: Platform Owner Support Desk ---');
    await tabPlatform.navigate(`${BASE_URL}/nexdrop/platform/support.html`);
    await tabPlatform.screenshot('12_platform_owner_support_desk.png');
    console.log('✔ Captured 12_platform_owner_support_desk.png');

    // -------------------------------------------------------------
    // SCREEN 13: PLATFORM OWNER AUDIT LOGS
    // -------------------------------------------------------------
    console.log('\n--- SCREEN 13: Platform Owner Audit Logs ---');
    await tabPlatform.navigate(`${BASE_URL}/nexdrop/platform/audit-logs.html`);
    await tabPlatform.screenshot('13_platform_owner_audit_logs.png');
    console.log('✔ Captured 13_platform_owner_audit_logs.png');

    console.log('\n================================================================');
    console.log('✔ ALL 13 VISUAL VERIFICATION SCREENSHOTS CAPTURED SUCCESSFULLY!');
    console.log('================================================================');

  } catch (err) {
    console.error('❌ Verification failed:', err);
    process.exit(1);
  } finally {
    chrome.kill();
  }
}

main();
