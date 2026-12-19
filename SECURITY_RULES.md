# PulseGram Security Rules Reference

PulseGram enforces zero-trust owner-isolated access control in `firestore.rules` (deployed to the provisioned Cloud Firestore Enterprise database).

## Core Guarantees
1. **Default Deny Catch-All**: `match /{document=**} { allow read, write: if false; }` blocks any unconfigured path.
2. **Strict Authentication**: Every read and write requires `request.auth != null` (Google Sign-In via Jetpack Credential Manager) and `request.auth.uid == userId`.
3. **PII Isolation**: User email and preferences live solely inside `/users/{userId}` with `allow list: if false;` and owner-only `get`.
4. **Schema & Bounds Validation**: Every `create` and `update` invokes `isValid[Entity](request.resource.data)` enforcing strict key allowlists (`hasAll`/`hasOnly`), field types, string size caps, enum allowlists (`sent | delivered | seen`), non-negative counters, and `createdAt <= request.time`.
5. **Immutable Audit Fields & Action-Based Updates**: `userId`, `chatId`, `postId`, and `createdAt` cannot be mutated after creation; updates restrict `affectedKeys().hasOnly(...)` to exact action transitions (e.g., liking a post, marking a message seen, reacting with an emoji, or marking a status viewed).

## Testing Locally
```bash
FIRESTORE_EMULATOR_HOST="127.0.0.1:8085" node --test firestore.test.js
```
