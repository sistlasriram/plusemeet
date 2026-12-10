# End-to-End Encryption (E2EE) Architecture & Trade-Offs

## How PulseMeet E2EE Works
1. **Key Generation (Client-Only Private Keys):** Each browser generates an **ECDH P-256** key pair via the Web Crypto API and persists it exclusively in **IndexedDB** (`pulsemeet_e2ee_v1`).
2. **Public Key Exchange:** The public key (JWK) is published to `PUT /api/users/me/e2ee-key` and retrieved by peers from `GET /api/users/{userId}/e2ee-key`.
3. **Passphrase-Backed Encrypted Multi-Device Key Backup:** Users can wrap their private + public JWK locally using **PBKDF2-SHA256 (250,000 iterations)** + **AES-GCM 256** with a random 16-byte salt and 12-byte IV, storing only the encrypted envelope at `PUT /api/users/me/e2ee-backup` (`GET /api/users/me/e2ee-backup`). On a new device, entering the recovery passphrase unwraps the ECDH key pair into IndexedDB and immediately re-decrypts direct chat history.
4. **Message Encryption:** Before sending over STOMP, the sender derives an **AES-GCM 256-bit** key via ECDH and encrypts the message with a fresh 12-byte random IV. Only Base64 ciphertext and `encryptionIv` leave the browser; MongoDB stores `encrypted: true`, ciphertext, and `[Encrypted message]` as the chat snapshot preview.

## Explicit Engineering Trade-Offs
- **Server-Side Full-Text Search:** Because the server only sees AES-GCM ciphertext, MongoDB `$text` search and server-side Open Graph link previews cannot inspect encrypted messages. Clients can search decrypted messages locally in memory/IndexedDB.
- **Zero-Knowledge Recovery:** Because PulseMeet never stores or sees the user's recovery passphrase, forgetting the passphrase means the encrypted cloud backup cannot be decrypted by support or the server.
- **Scope:** E2EE is scoped to `DIRECT` (1-to-1) chats; group chats use transport TLS + server-side sanitization so group moderation, search, and AI summaries remain available.
