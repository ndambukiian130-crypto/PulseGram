# PulseGram Zero-Trust Security Rules

PulseGram uses real multi-user Firestore collections protected by `firestore.rules` (designed for Firebase Spark $0 tier):

1. **Private User Records (`/users/{userId}`)**: Owner-only `get` (no `list`) isolates raw `email`, `fcmToken`, `biometricLock`, `ghostMode`, and `darkTheme`, alongside private `/following` and `/saved_posts` subcollections.
2. **Discoverable Public Profiles (`/public_profiles/{profileId}`)**: Exposes zero raw emails (`emailHash` uses SHA-256 for exact email discovery), supports compressed `avatarBase64` & `bannerBase64`, enforces `discoverable == true` on queries, and protects `followersCount` with atomic `existsAfter` verification against `/followers/{followerId}`.
3. **1-on-1 & Group Chats (`/chats/{chatId}` & `/messages/{messageId}`)**: Strictly restricted to UIDs present in `participantIds`. Supports compressed photos and size-capped AAC voice notes (`audioBase64` / `audioUrl`, `audioDurationSec`). Only `adminIds` can rename groups or add/remove other members; any member can leave a group cleanly.
4. **WebRTC 1-on-1 Call Signaling (`/calls/{callId}` & `/candidates/{candidateId}`)**: Strictly restricted to the two UIDs in `participantIds` (`callerId` and `calleeId`), preventing unauthorized eavesdropping on SDP offers/answers or ICE candidates.
5. **Shared Feed Posts (`/posts/{postId}`) & 24h Statuses (`/statuses/{statusId}`)**: Signed-in users can create their own content, like/comment on posts, and record status views (skipped automatically when Ghost Mode is ON), while only the original `authorId` can delete their posts or statuses.
