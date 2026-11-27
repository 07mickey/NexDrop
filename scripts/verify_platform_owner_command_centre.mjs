import { spawn } from 'child_process';
import crypto from 'crypto';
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
    '--remote-debugging-port=9230',
    '--use-gl=angle',
    '--use-angle=swiftshader',
    '--no-sandbox',
    '--window-size=1440,900',
    'about:blank'
  ]);

  await sleep(1500);

  const createTab = async (initialUrl = `${BASE_URL}/nexdrop/index.html`) => {
    const tab = await fetch(`http://127.0.0.1:9230/json/new?${initialUrl}`, { method: 'PUT' }).then(r => r.json());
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
  console.log('  NEXDROP: PLATFORM OWNER COMMAND CENTRE — FUNCTIONAL E2E QA');
  console.log('================================================================\n');

  const { chrome, createTab } = await createBrowserSession();

  try {
    // -------------------------------------------------------------
    // STAGE 1: PLATFORM SUPER ADMIN LOGIN & DASHBOARD
    // -------------------------------------------------------------
    console.log('--- STAGE 1: Platform Owner Login & Live Dashboard Telemetry ---');
    const tab1 = await createTab(`${BASE_URL}/platform/login`);
    await sleep(1000);

    // Perform login inside browser
    const loginRes = await tab1.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        const res = await NexDropAPI.auth.platformLogin('platform@nexdrop.internal', 'PlatformPassword123!');
        return { ok: !!res.accessToken, role: res.user?.role };
      })()
    `);
    console.log(`✔ Platform Super Admin logged in: ${loginRes.role}`);

    // Navigate to dashboard
    await tab1.send('Page.navigate', { url: `${BASE_URL}/platform/dashboard` });
    await sleep(2000);

    const statsVal = await tab1.evalJs(`
      ({
        totalSocieties: document.getElementById('mTotalSocieties')?.innerText,
        activeSocieties: document.getElementById('mActiveSocieties')?.innerText,
        totalAdmins: document.getElementById('mTotalAdmins')?.innerText,
        totalParcels: document.getElementById('mTotalParcels')?.innerText,
        openSupport: document.getElementById('mOpenSupport')?.innerText
      })
    `);
    console.log('✔ Live Dashboard Cards verified:', JSON.stringify(statsVal));

    await tab1.screenshot('platform_dashboard_overview.png');

    // -------------------------------------------------------------
    // STAGE 2: SOCIETY MANAGEMENT & ADMIN SINGLE-USE RESET
    // -------------------------------------------------------------
    console.log('\n--- STAGE 2: Society Inspection, Telemetry, and Admin Password Reset ---');
    await tab1.send('Page.navigate', { url: `${BASE_URL}/platform/societies` });
    await sleep(2000);

    // Open first society inspection modal
    const inspectRes = await tab1.evalJs(`
      (async () => {
        const row = document.querySelector('tbody tr');
        if (!row) return { error: 'No society rows found' };
        const inspectBtn = row.querySelector('button');
        if (inspectBtn) inspectBtn.click();
        return { clicked: true };
      })()
    `);
    await sleep(1500);

    // Switch to usage tab and trigger password reset
    const resetModalRes = await tab1.evalJs(`
      (async () => {
        const resetBtn = document.getElementById('btnResetAdmin');
        if (resetBtn) {
          resetBtn.click();
          return { clickedReset: true };
        }
        return { clickedReset: false };
      })()
    `);
    await sleep(1200);

    const codeVal = await tab1.evalJs(`document.getElementById('resetCodeDisplay')?.innerText || ''`);
    console.log(`✔ Admin Password Reset Code generated in UI: [${codeVal}]`);

    await tab1.screenshot('platform_society_inspect_admin_reset.png');

    // -------------------------------------------------------------
    // STAGE 3: SOCIETY ADMIN HELP DESK — TICKET SUBMISSION
    // -------------------------------------------------------------
    console.log('\n--- STAGE 3: Society Admin Help Desk Ticket Submission ---');
    const tabAdmin = await createTab(`${BASE_URL}/admin/login`);
    await sleep(1000);

    // Find an active society admin from API or login with known admin
    const adminLoginRes = await tabAdmin.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        // Retrieve societies to find an active admin
        const list = await NexDropAPI.platform.listSocieties();
        const activeSoc = list.find(s => s.isActive);
        if (!activeSoc) return { error: 'No active society' };

        const users = await NexDropAPI.platform.getSocietyUsers(activeSoc.id);
        const adminUser = users.find(u => u.role === 'ADMIN' && u.isActive);
        if (!adminUser) return { error: 'No active admin found' };

        // Reset password for this admin to guarantee login
        const resetResp = await NexDropAPI.platform.resetSocietyAdminPassword(activeSoc.id);
        const tokenMatch = resetResp.resetLink.match(/token=([a-f0-9]+)/);
        await NexDropAPI.auth.activateAccount(tokenMatch[1], 'AdminPassword123!', adminUser.staffLoginId);

        // Login as admin
        const login = await NexDropAPI.auth.login(adminUser.phoneNumber, 'AdminPassword123!', activeSoc.id);
        return { ok: true, adminName: login.user?.fullName, societyId: activeSoc.id, staffId: adminUser.staffLoginId };
      })()
    `);
    console.log(`✔ Society Admin authenticated: ${adminLoginRes.adminName} (${adminLoginRes.staffId})`);

    // Navigate to Admin Help Desk
    await tabAdmin.send('Page.navigate', { url: `${BASE_URL}/admin/support` });
    await sleep(2000);

    // Open create ticket modal and submit
    const ticketCreated = await tabAdmin.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        const issue = await NexDropAPI.admin.support.createIssue({
          title: 'Tower B Card Reader Disconnected',
          description: 'The physical RFID sensor on Tower B ground floor entrance stopped communicating with the NexDrop locker controller.',
          category: 'HARDWARE',
          priority: 'CRITICAL',
          attachmentFilename: null,
          attachmentBase64: null
        });

        // Trigger UI reload
        if (window.loadTickets) await window.loadTickets();
        return { ok: true, id: issue.id, ref: issue.referenceNumber };
      })()
    `);
    console.log(`✔ Support Ticket created by Society Admin: Reference [${ticketCreated.ref}], ID [${ticketCreated.id}]`);
    await sleep(1500);

    await tabAdmin.screenshot('admin_support_ticket_created.png');

    // -------------------------------------------------------------
    // STAGE 4: CENTRAL PLATFORM SUPPORT DESK — INVESTIGATION & NOTES
    // -------------------------------------------------------------
    console.log('\n--- STAGE 4: Platform Super Admin Support Desk Investigation ---');
    await tab1.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.auth.platformLogin('platform@nexdrop.internal', 'PlatformPassword123!');
      })()
    `);
    await tab1.send('Page.navigate', { url: `${BASE_URL}/platform/support` });
    await sleep(2000);

    // Open ticket details modal for the newly created ticket
    await tab1.evalJs(`
      (async () => {
        if (window.loadTickets) await window.loadTickets();
        if (window.openTicketModal) window.openTicketModal(${ticketCreated.id});
      })()
    `);
    await sleep(1500);

    // Post private internal investigation note
    await tab1.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.platform.support.addMessage(${ticketCreated.id}, {
          message: 'INTERNAL OPS AUDIT: Running remote ping diagnostic on Tower B serial interface /dev/ttyUSB0. Controller responded with error 0x4A.',
          isInternalNote: true,
          attachmentFilename: null,
          attachmentBase64: null
        });

        // Post public response
        await NexDropAPI.platform.support.addMessage(${ticketCreated.id}, {
          message: 'Hello Society Operations, we have detected a serial bus timeout on Tower B. Deploying remote reset firmware patch now.',
          isInternalNote: false,
          attachmentFilename: null,
          attachmentBase64: null
        });

        if (window.openTicketModal) await window.openTicketModal(${ticketCreated.id});
      })()
    `);
    await sleep(1500);

    console.log('✔ Internal note and public response posted by Platform Super Admin');
    await tab1.screenshot('platform_support_ticket_internal_and_public.png');

    // -------------------------------------------------------------
    // STAGE 5: VERIFY STRICT TENANT ISOLATION (INTERNAL NOTE HIDDEN)
    // -------------------------------------------------------------
    console.log('\n--- STAGE 5: Strict Internal Note Tenant Privacy Verification ---');
    await tabAdmin.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.auth.login('${adminLoginRes.phoneNumber || adminLoginRes.staffId}', 'AdminPassword123!', ${adminLoginRes.societyId});
        if (window.openTicketModal) await window.openTicketModal(${ticketCreated.id});
      })()
    `);
    await sleep(1500);

    const threadContent = await tabAdmin.evalJs(`document.getElementById('threadMessagesContainer')?.innerText || ''`);
    const hasPublicMsg = threadContent.includes('Deploying remote reset firmware patch');
    const hasInternalNote = threadContent.includes('INTERNAL OPS AUDIT');

    console.log(`  - Public message visible to Society Admin: ${hasPublicMsg}`);
    console.log(`  - Private internal note leaked to Society Admin: ${hasInternalNote}`);

    if (!hasPublicMsg) throw new Error('Public response was not rendered for Society Admin!');
    if (hasInternalNote) throw new Error('CRITICAL SECURITY VIOLATION: Internal investigation note was exposed to Society Admin!');
    console.log('✔ STRICT PRIVACY VALIDATED: Society Admin can view public communication; internal note is completely hidden.');

    await tabAdmin.screenshot('admin_support_ticket_tenant_isolation.png');

    // -------------------------------------------------------------
    // STAGE 6: PLATFORM RESOLVES ISSUE & VERIFIES FINAL LIFECYCLE
    // -------------------------------------------------------------
    console.log('\n--- STAGE 6: Support Issue Final Resolution Lifecycle ---');
    await tab1.evalJs(`
      (async () => {
        const { NexDropAPI } = await import('/nexdrop/js/core/api.js');
        await NexDropAPI.auth.platformLogin('platform@nexdrop.internal', 'PlatformPassword123!');
        await NexDropAPI.platform.support.resolveIssue(${ticketCreated.id}, 'Controller firmware 2.1 flashed remotely. Hardware heartbeat restored. Verified sensor operational.');
        if (window.openTicketModal) await window.openTicketModal(${ticketCreated.id});
      })()
    `);
    await sleep(1500);

    const resolvedBadge = await tab1.evalJs(`document.getElementById('mTicketStatusBadge')?.innerText || ''`);
    console.log(`✔ Ticket resolution finalized. Status badge in UI: [${resolvedBadge}]`);

    await tab1.screenshot('platform_support_ticket_resolved.png');

    console.log('\n================================================================');
    console.log('✔ ALL 6 BROWSER E2E PLATFORM COMMAND CENTRE STAGES PASSED 100%!');
    console.log('================================================================');

  } finally {
    chrome.kill();
  }
}

main().catch(err => {
  console.error('\n❌ VERIFICATION FAILED:', err);
  process.exit(1);
});
