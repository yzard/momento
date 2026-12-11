import { spawn } from 'node:child_process';
import { once } from 'node:events';
import { writeFile, mkdtemp } from 'node:fs/promises';
import { join } from 'node:path';

const [url, out, w, h] = process.argv.slice(2);
const profile = await mkdtemp(join('/tmp/momento-shots-tmp', 'chrome-prof-'));
const chrome = spawn('google-chrome-stable', [
  '--headless=new', '--disable-gpu', '--no-first-run', '--disable-extensions',
  '--disable-background-networking', '--disable-dev-shm-usage', '--disable-crash-reporter',
  '--hide-scrollbars', '--remote-debugging-pipe',
  '--force-device-scale-factor=2', `--window-size=${w},${h}`,
  `--user-data-dir=${profile}`,
], { stdio: ['ignore', 'ignore', 'inherit', 'pipe', 'pipe'] });

let id = 0, buffer = '', requests = new Map();
chrome.stdio[4].setEncoding('utf8');
chrome.stdio[4].on('data', (data) => {
  buffer += data;
  let end;
  while ((end = buffer.indexOf('\0')) >= 0) {
    const reply = JSON.parse(buffer.slice(0, end));
    buffer = buffer.slice(end + 1);
    if (reply.id && requests.has(reply.id)) {
      const [resolve, reject] = requests.get(reply.id);
      requests.delete(reply.id);
      reply.error ? reject(new Error(JSON.stringify(reply.error))) : resolve(reply.result);
    }
  }
});
function send(method, params = {}, sessionId) {
  return new Promise((resolve, reject) => {
    const key = ++id;
    requests.set(key, [resolve, reject]);
    chrome.stdio[3].write(JSON.stringify({ id: key, method, params, sessionId }) + '\0');
  });
}

const origin = new URL(url).origin;
try {
  const { targetId } = await send('Target.createTarget', { url: 'about:blank' });
  const { sessionId } = await send('Target.attachToTarget', { targetId, flatten: true });
  const s = sessionId;
  await send('Emulation.setDeviceMetricsOverride', {
    width: Number(w), height: Number(h), deviceScaleFactor: 2, mobile: Number(w) < 800,
  }, s);
  await send('Browser.grantPermissions', { origin, permissions: ['geolocation'] });
  await send('Emulation.setGeolocationOverride', {
    latitude: 40.7484, longitude: -73.9857, accuracy: 80,
  }, s);
  await send('Page.enable', {}, s);
  await send('Page.navigate', { url }, s);
  const deadline = Date.now() + 8000;
  let title = '';
  while (Date.now() < deadline) {
    const ev = await send('Runtime.evaluate', { expression: 'document.title', returnByValue: true }, s);
    title = String(ev.result?.value ?? '');
    if (title.includes('ready') || title.includes('denied') || title.includes('unavailable')) break;
    await new Promise((r) => setTimeout(r, 250));
  }
  console.log(out, title);
  await new Promise((r) => setTimeout(r, title.includes('Map') ? 1800 : 400));
  const shot = await send('Page.captureScreenshot', { format: 'png', fromSurface: true }, s);
  await writeFile(out, Buffer.from(shot.data, 'base64'));
  console.log('wrote', out);
  await send('Browser.close').catch(() => {});
} finally {
  chrome.kill();
  await once(chrome, 'exit').catch(() => {});
}
