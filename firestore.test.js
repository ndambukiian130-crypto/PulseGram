const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any PulseGram data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("chats").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile: owner create, partial update, cross-user denial, and ghost-field denial", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Rivera",
      username: "alice_rivera",
      email: "alice@example.com",
      bio: "Visual storyteller",
      about: "Available",
      followersCount: 120,
      followingCount: 45,
      darkTheme: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial profile update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice R.",
      bio: "Updated bio",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Shadow update with ghost field fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Immutable createdAt mutation fails
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read & write fails (protects private email PII)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ bio: "Hijacked" }));
});

test("Contacts, Chats, and Messages: owner-scoped CRUD, reactions, seen updates, and negative bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("contacts").doc("maya_lin").set({
      userId: ALICE_UID,
      name: "Maya Lin",
      username: "maya.captures",
      bio: "Street photographer",
      about: "In Tokyo",
      avatarKey: "emerald",
      following: true,
      online: true,
      lastSeenText: "Online",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_maya").set({
      userId: ALICE_UID,
      peerId: "maya_lin",
      peerName: "Maya Lin",
      peerHandle: "maya.captures",
      peerAvatarKey: "emerald",
      peerOnline: true,
      peerLastSeenText: "Online",
      peerTyping: false,
      lastMessage: "Hey!",
      lastMessageStatus: "seen",
      lastMessageFromMe: false,
      unreadCount: 1,
      lastMessageAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_maya").collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      chatId: "chat_maya",
      senderId: ALICE_UID,
      text: "Love those neon shots!",
      status: "sent",
      deleted: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update reaction & seen status
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_maya").collection("messages").doc("msg_1").update({
      reaction: "❤️",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_maya").collection("messages").doc("msg_1").update({
      status: "seen",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid status enum or extra @DocumentId id key
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_maya").collection("messages").doc("msg_bad").set({
      id: "msg_bad",
      userId: ALICE_UID,
      chatId: "chat_maya",
      senderId: ALICE_UID,
      text: "Bad",
      status: "invalid_status",
      deleted: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user list and read rejected
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("chats").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("chats").doc("chat_maya").collection("messages").get());
});

test("Feed Posts, Comments, and 24h Statuses: owner create, like/save/view updates, and future timestamp rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("posts").doc("post_1").set({
      userId: ALICE_UID,
      authorId: "maya_lin",
      authorName: "Maya Lin",
      authorHandle: "maya.captures",
      authorAvatarKey: "emerald",
      drawableKey: "tokyo_neon",
      caption: "Rainy midnight glow in Shibuya",
      location: "Tokyo, Japan",
      likesCount: 42,
      likedByMe: false,
      savedByMe: false,
      commentsCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Like toggle update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("posts").doc("post_1").update({
      likesCount: 43,
      likedByMe: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Comment creation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("posts").doc("post_1").collection("comments").doc("c_1").set({
      userId: ALICE_UID,
      postId: "post_1",
      authorId: ALICE_UID,
      authorName: "Alice Rivera",
      authorHandle: "alice_rivera",
      text: "Unreal reflections!",
      createdAt: created,
    })
  );

  // 24h Status creation & mark viewed update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("statuses").doc("st_1").set({
      userId: ALICE_UID,
      authorId: ALICE_UID,
      authorName: "Alice Rivera",
      authorHandle: "alice_rivera",
      authorAvatarKey: "coral",
      textStatus: true,
      textContent: "Shipping PulseGram on Android!",
      gradientIndex: 1,
      fontStyleIndex: 0,
      viewedByMe: true,
      viewerNames: ["Maya Lin", "Liam Vance"],
      expiresAtMs: Date.now() + 86400000,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("statuses").doc("st_1").update({
      viewedByMe: true,
      viewerNames: ["Maya Lin", "Liam Vance", "Sofia Patel"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future tampered createdAt timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("statuses").doc("st_future").set({
      userId: ALICE_UID,
      authorId: ALICE_UID,
      authorName: "Alice",
      authorHandle: "alice",
      textStatus: true,
      textContent: "Future",
      gradientIndex: 0,
      fontStyleIndex: 0,
      viewedByMe: true,
      viewerNames: [],
      expiresAtMs: Date.now() + 86400000,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
