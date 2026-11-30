import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';

// Run against the isolated synthetic Compose fixture seeded by RN-local.
const origin = new URL(process.argv[2] ?? 'http://127.0.0.1:8080');
assert.equal(origin.protocol, 'http:');
assert.equal(origin.hostname, '127.0.0.1');
assert.equal(origin.pathname, '/');
assert(!origin.username && !origin.password && !origin.search && !origin.hash);
const api = new URL('/api/v1/', origin);
const socketUrl = new URL('/api/v1/ws', origin);
socketUrl.protocol = 'ws:';
const env = readFileSync(new URL('../.env.rn-local', import.meta.url), 'utf8');
const password = env.match(/^APP_SEED_QA_DEMO_DEFAULT_PASSWORD=([^\r\n]+)$/m)?.[1];
assert(password, 'Missing synthetic password configuration.');

async function request(path, { method = 'GET', token, body, status = 200 } = {}) {
  const headers = { Accept: 'application/json' };
  if (token) headers.Authorization = 'Bearer ' + token;
  if (body) headers['Content-Type'] = 'application/json';
  const response = await fetch(new URL(path, api), {
    method,
    headers,
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(10000),
  });
  assert.equal(response.status, status, method + ' ' + path);
  const result = await response.json();
  assert.equal(result.success, true, method + ' ' + path);
  return result.data;
}

async function login(persona, role) {
  const email = persona + '@rn-local.example.test';
  const session = await request('auth/login', {
    method: 'POST',
    body: { email, password },
  });
  assert.equal(session.user.email, email);
  assert.equal(session.user.role, role);
  assert(session.accessToken);
  return session;
}

function frame(command, headers) {
  return [command, ...Object.entries(headers).map(([name, value]) => name + ':' + value), '', '\u0000'].join('\n');
}

function waitForFrame(socket, select) {
  return new Promise((resolve, reject) => {
    function done(error, value) {
      clearTimeout(deadline);
      socket.removeEventListener('message', onMessage);
      socket.removeEventListener('error', closed);
      socket.removeEventListener('close', closed);
      if (error) reject(error);
      else resolve(value);
    }
    function closed() {
      done(new Error('WebSocket terminated before the expected frame.'));
    }
    function onMessage(event) {
      try {
        for (const item of String(event.data).split('\u0000')) {
          const raw = item.trimStart();
          if (raw.startsWith('ERROR\n')) throw new Error('STOMP rejected the request.');
          const value = select(raw);
          if (value) return done(null, value);
        }
      } catch (error) {
        done(error);
      }
    }
    const deadline = setTimeout(() => done(new Error('Timed out waiting for a STOMP frame.')), 10000);
    socket.addEventListener('message', onMessage);
    socket.addEventListener('error', closed);
    socket.addEventListener('close', closed);
  });
}

async function subscribe(token, groupId) {
  const socket = new WebSocket(socketUrl);
  socket.addEventListener('open', () => {
    socket.send(frame('CONNECT', {
      'accept-version': '1.2',
      'heart-beat': '0,0',
      Authorization: 'Bearer ' + token,
    }));
  }, { once: true });
  try {
    await waitForFrame(socket, raw => raw.startsWith('CONNECTED\n'));
    socket.send(frame('SUBSCRIBE', {
      id: 'group-chat-e2e',
      destination: '/topic/group/' + groupId,
      ack: 'auto',
    }));
    return socket;
  } catch (error) {
    socket.close();
    throw error;
  }
}

async function main() {
  const sender = await login('patient', 'USER');
  const listener = await login('moderator', 'USER');
  const admin = await login('admin', 'ADMIN');
  const groupList = 'communities/v2/my?page=0&size=30';
  const [senderGroups, listenerGroups] = await Promise.all([
    request(groupList, { token: sender.accessToken }),
    request(groupList, { token: listener.accessToken }),
  ]);
  const group = senderGroups.content.find(item =>
    item.name === 'Me va Be MediCare' &&
    item.joined &&
    !item.isFrozen &&
    listenerGroups.content.some(other => other.id === item.id && other.joined),
  );
  assert(group, 'The shared group from the synthetic fixture is unavailable.');
  const path = 'communities/' + group.id + '/messages';
  const marker = 'Synthetic RN chat flow ' + randomUUID();
  const created = [];
  let socket;
  async function send(content) {
    const saved = await request(path, {
      method: 'POST',
      token: sender.accessToken,
      body: { content },
      status: 201,
    });
    assert(Number.isSafeInteger(saved._id));
    created.push(saved._id);
    assert.equal(saved.user._id, sender.user.id);
    assert.equal(saved.text, content);
    return saved;
  }
  try {
    socket = await subscribe(listener.accessToken, group.id);
    const pushed = waitForFrame(socket, raw => {
      if (!raw.startsWith('MESSAGE\n')) return undefined;
      const message = JSON.parse(raw.slice(raw.indexOf('\n\n') + 2));
      return message.text === marker ? message : undefined;
    });
    const [first, received] = await Promise.all([send(marker), pushed]);
    assert.equal(received._id, first._id);
    assert.equal(received.user._id, sender.user.id);
    console.log('PASS HTTP save acknowledged and a second account received the same message via STOMP.');
    socket.close();
    const second = await send(marker + ' offline');
    socket = await subscribe(listener.accessToken, group.id);
    const latest = await request(path + '?page=0&size=1', { token: listener.accessToken });
    const previous = await request(path + '?page=1&size=1', { token: listener.accessToken });
    assert.equal(latest.content[0]?._id, second._id);
    assert.equal(previous.content[0]?._id, first._id);
    console.log('PASS Reconnected reader found the missed message and loaded the prior page.');

    await request('communities/messages/' + first._id + '/report', {
      method: 'POST',
      token: listener.accessToken,
      body: { reason: 'Synthetic RN chat moderation check' },
    });
    const queue = await request('admin/reports/v2?status=PENDING&page=0&size=50', { token: admin.accessToken });
    const ticket = queue.content.find(report => report.contentType === 'MESSAGE' && report.messageId === first._id);
    assert(ticket);
    console.log('PASS The report reached ADMIN for the exact message received.');

    await request('admin/messages/' + first._id, { method: 'DELETE', token: admin.accessToken });
    created.splice(created.indexOf(first._id), 1);
    const refreshed = await request(path + '?page=0&size=10', { token: listener.accessToken });
    assert(!refreshed.content.some(message => message._id === first._id));
    assert(refreshed.content.some(message => message._id === second._id));
    console.log('PASS ADMIN removed the reported message, and the reader no longer sees it after refresh.');

    const history = await request('admin/reports/v2?status=RESOLVED&page=0&size=50', {
      token: admin.accessToken,
    });
    assert(history.content.some(report => report.id === ticket.id && report.status === 'RESOLVED'));
    console.log('PASS The same report appears in the resolved moderation history.');
  } finally {
    socket?.close();
    for (const id of created) {
      await request('admin/messages/' + id, { method: 'DELETE', token: admin.accessToken });
    }
  }
}

try {
  await main();
} catch (error) {
  console.error(error.message);
  process.exitCode = 1;
}
