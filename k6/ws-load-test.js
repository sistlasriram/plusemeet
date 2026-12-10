import http from 'k6/http';
import ws from 'k6/ws';
import { check, sleep } from 'k6';
import { Counter, Trend } from 'k6/metrics';

const messagesSent = new Counter('stomp_messages_sent');
const connectLatency = new Trend('ws_connect_ms');

export const options = {
  stages: [
    { duration: '30s', target: 1000 },
    { duration: '60s', target: 5000 },
    { duration: '60s', target: 5000 },
    { duration: '30s', target: 0 },
  ],
  thresholds: {
    ws_connect_ms: ['p(95)<500'],
    checks: ['rate>0.99'],
  },
};

const BASE_HTTP = __ENV.BASE_HTTP || 'http://localhost:8088';
const BASE_WS = __ENV.BASE_WS || 'ws://localhost:8088/ws-native';
const JWT_TOKEN = __ENV.JWT_TOKEN || '';
const CHAT_ID = __ENV.CHAT_ID || '';

export default function () {
  if (!JWT_TOKEN) {
    const res = http.get(`${BASE_HTTP}/actuator/health`);
    check(res, { 'health 200': (r) => r.status === 200 });
    sleep(1);
    return;
  }

  const start = Date.now();
  const res = ws.connect(BASE_WS, {}, function (socket) {
    connectLatency.add(Date.now() - start);

    socket.on('open', function () {
      const connectFrame =
        `CONNECT\naccept-version:1.2\nAuthorization:Bearer ${JWT_TOKEN}\n\n\0`;
      socket.send(connectFrame);
    });

    socket.on('message', function (data) {
      if (data.startsWith('CONNECTED')) {
        socket.send('SUBSCRIBE\nid:sub-0\ndestination:/user/queue/messages\n\n\0');
        if (CHAT_ID) {
          const body = JSON.stringify({
            chatId: CHAT_ID,
            content: `k6 load message vu=${__VU} iter=${__ITER}`,
            type: 'TEXT',
            clientMessageId: `k6-${__VU}-${__ITER}-${Date.now()}`,
          });
          socket.send(`SEND\ndestination:/app/chat.send\ncontent-type:application/json\n\n${body}\0`);
          messagesSent.add(1);
        }
      }
    });

    socket.setTimeout(function () {
      socket.close();
    }, 10000);
  });

  check(res, { 'ws handshake 101': (r) => r && r.status === 101 });
}
