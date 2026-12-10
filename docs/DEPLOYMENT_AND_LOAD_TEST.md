# Scaling, Load Testing & Deployment Guide

## 1. Horizontal Scaling Behind Nginx (Sticky-Free WebSockets)
Run 2 backend replicas behind Nginx + Redis Pub/Sub + Prometheus + Grafana:
```bash
docker compose -f docker-compose.scale.yml up --build -d
```
- Nginx listens on `http://localhost:8088` using `least_conn` (no sticky `ip_hash`).
- Every STOMP message/event is published to Redis Pub/Sub channel `pulsemeet:chat:messages` via `RedisMessageRelay`, so killing `backend-1` does not stop deliveries to users connected on `backend-2`.
- Prometheus (`http://localhost:9090`) scrapes `/actuator/prometheus`; import `infra/grafana/pulsemeet-dashboard.json` into Grafana (`http://localhost:3001`).

## 2. k6 Load Test (5,000 Concurrent WebSocket Users)
```bash
k6 run -e BASE_HTTP=http://localhost:8088 -e BASE_WS=ws://localhost:8088/ws-native -e JWT_TOKEN=<jwt> -e CHAT_ID=<chatId> k6/ws-load-test.js
```
Target SLOs configured in `k6/ws-load-test.js`:
- `ws_connect_ms` p95 < 500 ms
- Handshake & health check pass rate > 99%

## 3. Production Deployment (AWS / Render / Railway)
1. **Stateful Services:** Provision MongoDB Atlas (`MONGODB_URI`), managed Redis (`REDIS_HOST`, `REDIS_PORT`, `REDIS_PASSWORD`), S3/Cloudinary (`CLOUDINARY_*`), and coturn/LiveKit (`TURN_SHARED_SECRET`, `LIVEKIT_URL`, `LIVEKIT_API_KEY`, `LIVEKIT_API_SECRET`).
2. **Backend:** Deploy `backend/Dockerfile` with `SPRING_PROFILES_ACTIVE=prod`, strong 64+ char `JWT_SECRET`, and `APP_CORS_ALLOWED_ORIGINS` locked to your HTTPS frontend origin.
3. **Frontend:** Build `frontend/` (`VITE_API_BASE_URL=https://api.yourdomain.com/api`, `VITE_WS_URL=https://api.yourdomain.com/ws`) and host on CloudFront/Vercel/Render static site with HTTPS enforced.
