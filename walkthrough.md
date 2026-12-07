# Security Summary

**Reviewed Files**: 14
**Issues Resolved**: 6

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Unlimited App PIN Attempts | `app/src/main/java/com/example/core/crypto/CryptoManager.kt` | 228 | `verifyPin` accepted unlimited guesses without persistent lockout delays. | Medium | Fixed | Added persistent failed-attempt counter and exponential lockout backoff (30s–300s) after 5 wrong tries, reset on valid PIN or biometric unlock. |
| Unlimited 15-Digit Pairing Tries | `app/src/main/java/com/example/core/p2p/P2pSessionManager.kt` | 487 | `verifyAndConfirmPartnerCode` permitted repeated brute-force guesses on a pending handshake prompt. | Medium | Fixed | Tracked per-handshake `sasFailedAttempts` and automatically rejected the session and closed the transport after 5 mismatches. |
| Unbounded File & Base64 Reads | `app/src/main/java/com/example/data/backup/BackupAndTransferManager.kt` | 272 | Restoring backups or chat `.txt` imports read entire streams and Base64 strings without upper bounds, risking out-of-memory crashes. | Medium | Fixed | Added `readBoundedBytes` caps (128 MB archive, 16 MB TXT import) and rejected restored media Base64 payloads exceeding 35 MB before decoding. |
| Unbounded URI Stream Copy & Unchecked Media Read | `app/src/main/java/com/example/ui/BaynanaViewModel.kt` | 720 | Copying large picked files and uploading memory/album items read streams or files without validating size bounds first. | Medium | Fixed | Enforced a 64 MB copy cap in `copyUriToInternalFile` and validated file existence and <= 20 MB bounds before `readBytes()` in memory/album sync. |
| Blocking Audio Recorder Calls on Main Thread | `app/src/main/java/com/example/ui/BaynanaViewModel.kt` | 619 | Starting and stopping voice note recording executed synchronously on the main thread without synchronization. | Low | Fixed | Synchronized state transitions with `recordingLock` and dispatched start/stop recorder operations to `Dispatchers.IO`. |
| Missing Release Shrinker Keep Rules | `app/proguard-rules.pro` | 1 | Empty keep rules could strip Moshi adapters and Room entities/DAOs if minification is enabled for release builds. | Low | Fixed | Added explicit keep rules for Moshi `@JsonClass` models, `KotlinJsonAdapterFactory`, Room `RoomDatabase`/entities, CameraX, ZXing, and Baynana data/P2P classes. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Browser Access Pairing & Session Auth | `app/src/main/java/com/example/core/web/LocalWebPortalServer.kt` | Opt-in only (`webAccessEnabled = false` by default); starts only when unlocked; requires manual phone confirmation + one-time 5-digit `SecureRandom` code (3-minute TTL, max 5 tries) before issuing an in-memory 256-bit Bearer token. |
| Browser DOM Injection Defense | `app/src/main/java/com/example/core/web/LocalWebPortalServer.kt` | Strict Content-Security-Policy (`object-src 'none'; frame-ancestors 'none'`) and pure DOM `createElement`/`textContent` rendering without `innerHTML`. |
| Scheduled Love Letter Embargo | `app/src/main/java/com/example/core/web/LocalWebPortalServer.kt` | Partner scheduled love letters with `deliverAt > now` have their body redacted (`""`) in `/api/state` until unlock time. |
| Media Path Traversal Protection | `app/src/main/java/com/example/core/web/LocalWebPortalServer.kt` | `/api/media` resolves database record paths and verifies `file.canonicalPath` stays inside `context.filesDir` before serving bytes. |
| End-to-End Transport & Backup Cryptography | `app/src/main/java/com/example/core/crypto/CryptoManager.kt` | ECDH identity keypair wrapped with Android Keystore AES-GCM and cascade-encrypted sync/backup envelopes with authenticated integrity checks. |

## PoC Verification

### Unauthenticated Browser Portal Access, Brute-Force & Path Traversal
#### Summary
| Field | Value |
|---|---|
| Issue Type | Broken Access Control & Path Traversal Checks |
| Impact | High |
| Affected File | `app/src/main/java/com/example/core/web/LocalWebPortalServer.kt:336` |
| Test Scenario | `GET /api/state` without token, 5 wrong guesses against `POST /api/auth/verify`, and `GET /api/media?type=chat&id=../../etc/passwd` with a valid Bearer token |

#### How It Was Fixed
Every `/api/*` endpoint (except `/api/auth/*`) validates a 256-bit Bearer session token issued only after explicit user confirmation on the phone plus a 5-digit one-time `SecureRandom` code, redacts locked future letters, and confines media paths to `context.filesDir`.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Unauthenticated `GET /api/state` hits `routeRequest` (`LocalWebPortalServer.kt:336`) | Rejected with `401 Unauthorized` |
| 2 | 5 incorrect `POST /api/auth/verify` codes increment `failedAttempts` (`LocalWebPortalServer.kt:456`) | Challenge destroyed (`403 TOO_MANY_ATTEMPTS`) |
| 3 | Authenticated `GET /api/state` with locked future partner letter (`LocalWebPortalServer.kt:588`) | Partner letter body redacted to `""` |
| 4 | Authenticated `GET /api/media?type=chat&id=../../etc/passwd` (`LocalWebPortalServer.kt:645`) | Rejected with `404 Media not found` |

#### Conclusion
**Fix Verified** - Verified by `WebPortalAndSecurityTest.webPortal_requiresApprovalAnd5DigitPin_servesDesktopMode_andEnforcesAccessControls`.

### App Lock PIN Brute-Force Throttling
#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Rate Limiting on Local Authentication |
| Impact | Medium |
| Affected File | `app/src/main/java/com/example/core/crypto/CryptoManager.kt:228` |
| Test Scenario | Submit 5 wrong PIN guesses and then immediately submit the valid PIN `2468` |

#### How It Was Fixed
`CryptoManager.verifyPin` now checks `getPinLockoutRemainingMs()`, counts consecutive mismatches in private preferences, and activates an exponential lockout window (starting at 30 seconds) once 5 failures accumulate.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | 5 wrong calls to `verifyPin("0000")` increment `pin_failed_count` (`CryptoManager.kt:242`) | Lockout deadline persisted (`pin_lockout_until > now`) |
| 2 | Subsequent call `verifyPin("2468")` checks `getPinLockoutRemainingMs() > 0L` (`CryptoManager.kt:230`) | Rejected immediately (`false`) until cooldown expires |

#### Conclusion
**Fix Verified** - Verified by `WebPortalAndSecurityTest.cryptoManager_enforcesPersistentPinLockoutAfterFiveFailures`.
