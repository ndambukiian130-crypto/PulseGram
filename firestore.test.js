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
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("calls").where("participantIds", "array-contains", ALICE_UID).get());
  await assertFails(unauthDb.collection("posts").where("discoverable", "==", true).get());
});

test("Private profile isolates email PII & FCM token; public_profiles supports bannerBase64 & atomic follow", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      username: "alice",
      bannerBase64: "bannerdata",
      fcmToken: "token_xyz",
      ghostMode: false,
      biometricLock: false,
      darkTheme: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's private user doc (email & fcmToken protected)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice",
      emailHash: "abc123hash",
      bannerBase64: "bannerdata",
      ghostMode: false,
      online: true,
      lastSeenLabel: "Online",
      followersCount: 0,
      followingCount: 0,
      discoverable: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Open directory listing is strictly denied; exact username + direct UID get succeed
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice").set({
      userId: ALICE_UID,
      updatedAt: now,
    })
  );
  await assertFails(bobDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(bobDb.collection("public_profiles").get());
  await assertSucceeds(bobDb.collection("usernames").doc("alice").get());
  await assertSucceeds(bobDb.collection("public_profiles").doc(ALICE_UID).get());

  // Atomic follow batch succeeds
  const batch = bobDb.batch();
  batch.set(bobDb.collection("public_profiles").doc(ALICE_UID).collection("followers").doc(BOB_UID), {
    followerUid: BOB_UID,
    targetUid: ALICE_UID,
    createdAt: new Date(Date.now() - 1000),
  });
  batch.update(bobDb.collection("public_profiles").doc(ALICE_UID), {
    followersCount: 1,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(batch.commit());

  // Non-atomic spoofed followersCount update fails
  await assertFails(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      followersCount: 999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Voice note messages & group chat isolation work cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_1").set({
      isGroup: true,
      groupName: "Weekend Shoot",
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID],
      lastMessage: "Group created",
      lastMessageStatus: "sent",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(charlieDb.collection("chats").doc("grp_1").get());

  await assertSucceeds(
    bobDb.collection("chats").doc("grp_1").collection("messages").doc("m_voice").set({
      chatId: "grp_1",
      senderId: BOB_UID,
      senderName: "Bob",
      participantIds: [ALICE_UID, BOB_UID],
      text: "",
      audioBase64: "GkXfo59ChoEBQveBAULygQRC84EIQoKEd2VibUKHgQRChYECGFOAZwH/////////FUmpZpkq17GDD0JATYCGQ2lip7g==",
      audioDurationSec: 4,
      status: "sent",
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("1-on-1 DM lookup before create, message write order, queries, reactions, seen ticks, and unsend work cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const dmId = `dm_${ALICE_UID}_${BOB_UID}`;
  const now = new Date(Date.now() - 5000);

  // Reading non-existent DM doc prior to creation succeeds for signed-in user
  await assertSucceeds(aliceDb.collection("chats").doc(dmId).get());

  // Creating parent chat first
  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).set({
      isGroup: false,
      groupName: "",
      groupAvatarBase64: "",
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID, BOB_UID],
      lastMessage: "",
      lastMessageSenderId: "",
      lastMessageStatus: "sent",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Outsider cannot read existing DM
  await assertFails(charlieDb.collection("chats").doc(dmId).get());

  // Alice writes first message
  const msgRef = aliceDb.collection("chats").doc(dmId).collection("messages").doc("m_1");
  await assertSucceeds(
    msgRef.set({
      chatId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      participantIds: [ALICE_UID, BOB_UID],
      text: "Hey Bob!",
      status: "sent",
      reactions: {},
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can query messages with participantIds filter; Charlie cannot
  await assertSucceeds(
    bobDb.collection("chats").doc(dmId).collection("messages")
      .where("participantIds", "array-contains", BOB_UID)
      .get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(dmId).collection("messages")
      .where("participantIds", "array-contains", CHARLIE_UID)
      .get()
  );

  // Bob can mark seen and react, but cannot unsend Alice's message
  await assertSucceeds(
    bobDb.collection("chats").doc(dmId).collection("messages").doc("m_1").update({
      status: "seen",
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(dmId).collection("messages").doc("m_1").update({
      reactions: { [BOB_UID]: "❤️" },
      updatedAt: new Date(Date.now() - 1500),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(dmId).collection("messages").doc("m_1").update({
      deleted: true,
      text: "This message was unsent",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice can unsend her own message
  await assertSucceeds(
    msgRef.update({
      deleted: true,
      text: "This message was unsent",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Unique usernames, blocked list isolation, write-only reports, and seenBy receipts work cleanly", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 4000);

  // Alice reserves @alice_dev
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_dev").set({
      userId: ALICE_UID,
      updatedAt: now,
    })
  );
  // Bob can check availability via get, cannot steal or list
  await assertSucceeds(bobDb.collection("usernames").doc("alice_dev").get());
  await assertFails(bobDb.collection("usernames").get());
  await assertFails(
    bobDb.collection("usernames").doc("alice_dev").set({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner-only blocked list
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked").doc(BOB_UID).set({
      userId: ALICE_UID,
      blockedUid: BOB_UID,
      displayName: "Bob",
      username: "bob",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("blocked").get());

  // Write-only report
  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      targetType: "user",
      targetId: BOB_UID,
      reason: "Spam",
      createdAt: now,
    })
  );
  await assertFails(aliceDb.collection("reports").doc("rep_1").get());
  await assertFails(bobDb.collection("reports").get());

  // seenBy map update allowed for participants
  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_seen").set({
      isGroup: true,
      groupName: "Beta",
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID],
      lastMessage: "Hi",
      lastMessageStatus: "sent",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("grp_seen").collection("messages").doc("m_s1").set({
      chatId: "grp_seen",
      senderId: ALICE_UID,
      senderName: "Alice",
      participantIds: [ALICE_UID, BOB_UID],
      text: "Hello",
      status: "sent",
      seenBy: {},
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("grp_seen").collection("messages").doc("m_s1").update({
      status: "seen",
      seenBy: { [BOB_UID]: Date.now() },
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("WebRTC call signaling restricts access to call participants", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("calls").doc("call_1").set({
      callerId: ALICE_UID,
      callerName: "Alice",
      calleeId: BOB_UID,
      calleeName: "Bob",
      participantIds: [ALICE_UID, BOB_UID],
      callType: "video",
      status: "ringing",
      offerSdp: "v=0\r\no=- 123 2 IN IP4 127.0.0.1\r\n",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot read or join the call
  await assertFails(charlieDb.collection("calls").doc("call_1").get());
  await assertFails(
    charlieDb.collection("calls").doc("call_1").collection("candidates").doc("c_1").set({
      participantIds: [ALICE_UID, BOB_UID],
      senderId: CHARLIE_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 123 1.2.3.4 9000 typ host",
      createdAt: now,
    })
  );

  // Bob can answer & send ICE candidate
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").update({
      answerSdp: "v=0\r\no=- 456 2 IN IP4 127.0.0.1\r\n",
      status: "connected",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("call_1").collection("candidates").doc("c_bob").set({
      participantIds: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 123 1.2.3.4 9000 typ host",
      createdAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cursor-based ordered message and feed queries enforce participant & discoverable rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const dmId = `dm_${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID, BOB_UID],
      lastMessage: "msg3",
      lastMessageStatus: "sent",
      createdAt: new Date(Date.now() - 10000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  for (let i = 1; i <= 3; i++) {
    await assertSucceeds(
      aliceDb.collection("chats").doc(dmId).collection("messages").doc(`m_${i}`).set({
        chatId: dmId,
        senderId: ALICE_UID,
        senderName: "Alice",
        participantIds: [ALICE_UID, BOB_UID],
        text: `Message ${i}`,
        status: "sent",
        deleted: false,
        createdAt: new Date(Date.now() - (5000 - i * 1000)),
        updatedAt: new Date(Date.now() - (5000 - i * 1000)),
      })
    );
  }

  // Ordered descending page + startAfter cursor succeeds for participant Bob
  const page1Snap = await assertSucceeds(
    bobDb.collection("chats").doc(dmId).collection("messages")
      .orderBy("createdAt", "desc")
      .limit(2)
      .get()
  );
  const lastMsgCursor = page1Snap.docs[page1Snap.docs.length - 1];
  await assertSucceeds(
    bobDb.collection("chats").doc(dmId).collection("messages")
      .orderBy("createdAt", "desc")
      .startAfter(lastMsgCursor)
      .limit(2)
      .get()
  );

  // Non-participant Charlie cannot run ordered message query
  await assertFails(
    charlieDb.collection("chats").doc(dmId).collection("messages")
      .orderBy("createdAt", "desc")
      .limit(2)
      .get()
  );

  // Public posts support cursor pagination
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorHandle: "alice",
      imageBase64: "img1",
      caption: "First",
      likedByUids: [],
      likesCount: 0,
      commentsCount: 0,
      visibility: "public",
      discoverable: true,
      createdAt: new Date(Date.now() - 4000),
      updatedAt: new Date(Date.now() - 4000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_2").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorHandle: "alice",
      imageBase64: "img2",
      caption: "Second",
      likedByUids: [],
      likesCount: 0,
      commentsCount: 0,
      visibility: "public",
      discoverable: true,
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  const postPage1 = await assertSucceeds(
    bobDb.collection("posts")
      .where("visibility", "==", "public")
      .orderBy("createdAt", "desc")
      .limit(1)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("posts")
      .where("visibility", "==", "public")
      .orderBy("createdAt", "desc")
      .startAfter(postPage1.docs[0])
      .limit(1)
      .get()
  );
});

test("Disappearing ephemeral timers, disappearing voice/text messages, and starring enforce participant rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const dmId = `dm_${ALICE_UID}_${BOB_UID}_eph`;
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID, BOB_UID],
      ephemeralTtlSec: 300,
      lastMessage: "pgenc:v1:sealed",
      lastMessageStatus: "sent",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Participant Bob can update ephemeralTtlSec cleanly; outsider Charlie or negative TTL fails
  await assertSucceeds(
    bobDb.collection("chats").doc(dmId).update({
      ephemeralTtlSec: 30,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    charlieDb.collection("chats").doc(dmId).update({
      ephemeralTtlSec: 60,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("chats").doc(dmId).update({
      ephemeralTtlSec: -5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Encrypted disappearing voice note message with disappearAfterSec + expiresAtMs
  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("msg_eph_voice").set({
      chatId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      participantIds: [ALICE_UID, BOB_UID],
      text: "",
      audioBase64: "pgenc:v1:AAAA",
      audioDurationSec: 4,
      status: "sent",
      reactions: {},
      seenBy: {},
      starredBy: {},
      disappearAfterSec: 30,
      expiresAtMs: Date.now() + 30000,
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Participant Bob can star/unstar the message; outsider Charlie cannot
  await assertSucceeds(
    bobDb.collection("chats").doc(dmId).collection("messages").doc("msg_eph_voice").update({
      starredBy: { [BOB_UID]: Date.now() },
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    charlieDb.collection("chats").doc(dmId).collection("messages").doc("msg_eph_voice").update({
      starredBy: { [CHARLIE_UID]: Date.now() },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Participant Bob can purge/delete expired ephemeral message
  await assertSucceeds(
    bobDb.collection("chats").doc(dmId).collection("messages").doc("msg_eph_voice").delete()
  );
});

test("Story poll stickers enforce valid options, per-user votes, and block vote spoofing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Seed Alice, Bob, and Charlie profiles and mutual follow edges so Bob and Charlie can view/vote on Alice's status
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice",
      ghostMode: false,
      online: true,
      lastSeenLabel: "Online",
      followersCount: 0,
      followingCount: 0,
      discoverable: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("public_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob",
      ghostMode: false,
      online: true,
      lastSeenLabel: "Online",
      followersCount: 0,
      followingCount: 0,
      discoverable: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    charlieDb.collection("public_profiles").doc(CHARLIE_UID).set({
      userId: CHARLIE_UID,
      displayName: "Charlie",
      username: "charlie",
      ghostMode: false,
      online: true,
      lastSeenLabel: "Online",
      followersCount: 0,
      followingCount: 0,
      discoverable: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  const bobFollowBatch = bobDb.batch();
  bobFollowBatch.set(bobDb.collection("public_profiles").doc(ALICE_UID).collection("followers").doc(BOB_UID), {
    followerUid: BOB_UID,
    targetUid: ALICE_UID,
    createdAt: now,
  });
  bobFollowBatch.update(bobDb.collection("public_profiles").doc(ALICE_UID), {
    followersCount: 1,
    updatedAt: now,
  });
  await assertSucceeds(bobFollowBatch.commit());

  const aliceFollowBobBatch = aliceDb.batch();
  aliceFollowBobBatch.set(aliceDb.collection("public_profiles").doc(BOB_UID).collection("followers").doc(ALICE_UID), {
    followerUid: ALICE_UID,
    targetUid: BOB_UID,
    createdAt: now,
  });
  aliceFollowBobBatch.update(aliceDb.collection("public_profiles").doc(BOB_UID), {
    followersCount: 1,
    updatedAt: now,
  });
  await assertSucceeds(aliceFollowBobBatch.commit());

  const charlieFollowBatch = charlieDb.batch();
  charlieFollowBatch.set(charlieDb.collection("public_profiles").doc(ALICE_UID).collection("followers").doc(CHARLIE_UID), {
    followerUid: CHARLIE_UID,
    targetUid: ALICE_UID,
    createdAt: now,
  });
  charlieFollowBatch.update(charlieDb.collection("public_profiles").doc(ALICE_UID), {
    followersCount: 2,
    updatedAt: now,
  });
  await assertSucceeds(charlieFollowBatch.commit());

  const aliceFollowCharlieBatch = aliceDb.batch();
  aliceFollowCharlieBatch.set(aliceDb.collection("public_profiles").doc(CHARLIE_UID).collection("followers").doc(ALICE_UID), {
    followerUid: ALICE_UID,
    targetUid: CHARLIE_UID,
    createdAt: now,
  });
  aliceFollowCharlieBatch.update(aliceDb.collection("public_profiles").doc(CHARLIE_UID), {
    followersCount: 1,
    updatedAt: now,
  });
  await assertSucceeds(aliceFollowCharlieBatch.commit());

  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_poll_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorHandle: "alice",
      textStatus: true,
      textContent: "Weekend plan?",
      gradientIndex: 1,
      fontStyleIndex: 0,
      imageBase64: "",
      caption: "",
      viewerIds: [],
      viewerNames: [],
      viewerTimestamps: {},
      reactions: {},
      pollQuestion: "Where should we go?",
      pollOptions: ["Beach", "Mountains", "Coffee"],
      pollVotes: {},
      discoverable: false,
      expiresAtMs: Date.now() + 86400000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob casts a valid vote for option 0
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_poll_1").update({
      pollVotes: { [BOB_UID]: 0 },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob switches his own vote to option 2
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_poll_1").update({
      pollVotes: { [BOB_UID]: 2 },
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Charlie adds his vote without altering Bob's vote
  await assertSucceeds(
    charlieDb.collection("statuses").doc("st_poll_1").update({
      pollVotes: { [BOB_UID]: 2, [CHARLIE_UID]: 1 },
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Charlie cannot spoof or overwrite Bob's vote
  await assertFails(
    charlieDb.collection("statuses").doc("st_poll_1").update({
      pollVotes: { [BOB_UID]: 1, [CHARLIE_UID]: 1 },
      updatedAt: new Date(Date.now() - 700),
    })
  );

  // Out-of-range option index fails
  await assertFails(
    bobDb.collection("statuses").doc("st_poll_1").update({
      pollVotes: { [BOB_UID]: 9, [CHARLIE_UID]: 1 },
      updatedAt: new Date(Date.now() - 600),
    })
  );

  // Tampering with pollOptions on update fails
  await assertFails(
    bobDb.collection("statuses").doc("st_poll_1").update({
      pollOptions: ["Hacked", "Option"],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob retracts his own vote
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_poll_1").update({
      pollVotes: { [CHARLIE_UID]: 1 },
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("Live location messages enforce coordinate bounds and sender-only live updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const dmId = `dm_${ALICE_UID}_${BOB_UID}_loc`;
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).set({
      isGroup: false,
      participantIds: [ALICE_UID, BOB_UID],
      adminIds: [ALICE_UID, BOB_UID],
      lastMessage: "Live location",
      lastMessageStatus: "sent",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("msg_loc_1").set({
      chatId: dmId,
      senderId: ALICE_UID,
      senderName: "Alice",
      participantIds: [ALICE_UID, BOB_UID],
      text: "Live location",
      messageType: "location",
      locationLat: -1.2921,
      locationLng: 36.8219,
      locationAccuracyM: 12.5,
      locationLabel: "Meeting point",
      locationLiveUntilMs: Date.now() + 900000,
      locationUpdatedAtMs: Date.now(),
      locationActive: true,
      status: "sent",
      reactions: {},
      seenBy: {},
      starredBy: {},
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Sender Alice updates live coordinates
  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("msg_loc_1").update({
      locationLat: -1.2935,
      locationLng: 36.8230,
      locationAccuracyM: 8.0,
      locationUpdatedAtMs: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Recipient Bob cannot spoof Alice's live coordinates
  await assertFails(
    bobDb.collection("chats").doc(dmId).collection("messages").doc("msg_loc_1").update({
      locationLat: 0.0,
      locationLng: 0.0,
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Invalid latitude out of range fails
  await assertFails(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("msg_loc_1").update({
      locationLat: 120.0,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Sender Alice stops live sharing
  await assertSucceeds(
    aliceDb.collection("chats").doc(dmId).collection("messages").doc("msg_loc_1").update({
      locationActive: false,
      locationLiveUntilMs: 0,
      locationUpdatedAtMs: Date.now(),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Nested comment replies, rootCommentId threads, and comment voting enforce rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("posts").doc("post_thread_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorHandle: "alice",
      imageBase64: "img_data",
      caption: "Sunset photo",
      likedByUids: [],
      likesCount: 0,
      commentsCount: 0,
      discoverable: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice creates a top-level comment
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_thread_1").collection("comments").doc("c_root").set({
      postId: "post_thread_1",
      authorId: ALICE_UID,
      authorName: "Alice",
      authorHandle: "alice",
      text: "Great view!",
      likesCount: 0,
      dislikesCount: 0,
      likedByUids: [],
      dislikedByUids: [],
      discoverable: true,
      createdAt: now,
    })
  );

  // Bob posts a nested reply referencing c_root
  await assertSucceeds(
    bobDb.collection("posts").doc("post_thread_1").collection("comments").doc("c_reply_1").set({
      postId: "post_thread_1",
      authorId: BOB_UID,
      authorName: "Bob",
      authorHandle: "bob",
      text: "Agreed, love the colors!",
      replyToCommentId: "c_root",
      replyToAuthorName: "alice",
      rootCommentId: "c_root",
      likesCount: 0,
      dislikesCount: 0,
      likedByUids: [],
      dislikedByUids: [],
      discoverable: true,
      createdAt: new Date(Date.now() - 2000),
    })
  );

  // Alice posts a reply-to-reply inside the same thread
  await assertSucceeds(
    aliceDb.collection("posts").doc("post_thread_1").collection("comments").doc("c_reply_2").set({
      postId: "post_thread_1",
      authorId: ALICE_UID,
      authorName: "Alice",
      authorHandle: "alice",
      text: "Thanks Bob!",
      replyToCommentId: "c_reply_1",
      replyToAuthorName: "bob",
      rootCommentId: "c_root",
      likesCount: 0,
      dislikesCount: 0,
      likedByUids: [],
      dislikedByUids: [],
      discoverable: true,
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Bob can like Alice's reply with consistent counts
  await assertSucceeds(
    bobDb.collection("posts").doc("post_thread_1").collection("comments").doc("c_reply_2").update({
      likesCount: 1,
      dislikesCount: 0,
      likedByUids: [BOB_UID],
      dislikedByUids: [],
    })
  );

  // Bob cannot edit Alice's comment text
  await assertFails(
    bobDb.collection("posts").doc("post_thread_1").collection("comments").doc("c_reply_2").update({
      text: "Tampered text",
    })
  );

  // Bob cannot spoof mismatched likesCount
  await assertFails(
    bobDb.collection("posts").doc("post_thread_1").collection("comments").doc("c_root").update({
      likesCount: 99,
      dislikesCount: 0,
      likedByUids: [BOB_UID],
      dislikedByUids: [],
    })
  );
});

test("Saved post tags allow owner-only updates and enforce max 10 tags", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Alice saves a post with initial tags
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_posts").doc("post_fav_1").set({
      userId: ALICE_UID,
      postId: "post_fav_1",
      tags: ["travel", "favorites"],
      createdAt: now,
    })
  );

  // Alice updates tags
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_posts").doc("post_fav_1").update({
      tags: ["travel", "sunset", "favorites"],
    })
  );

  // Bob cannot update Alice's saved post tags
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saved_posts").doc("post_fav_1").update({
      tags: ["hacked"],
    })
  );

  // Alice cannot exceed 10 tags
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_posts").doc("post_fav_1").update({
      tags: ["t1", "t2", "t3", "t4", "t5", "t6", "t7", "t8", "t9", "t10", "t11"],
    })
  );
});

test("Activity notifications enforce actor authenticity, no self-notify, and owner-only read/update/delete", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const notifRefForBob = bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_like_1");

  await assertSucceeds(
    notifRefForBob.set({
      recipientUid: ALICE_UID,
      actorUid: BOB_UID,
      actorName: "Bob",
      actorHandle: "bob_dev",
      type: "like",
      targetId: "post_123",
      targetSnippet: "Loved your sunset shot!",
      read: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_self").set({
      recipientUid: ALICE_UID,
      actorUid: ALICE_UID,
      actorName: "Alice",
      type: "like",
      read: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_spoof").set({
      recipientUid: ALICE_UID,
      actorUid: BOB_UID,
      actorName: "Bob",
      type: "follow",
      read: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_bad_read").set({
      recipientUid: ALICE_UID,
      actorUid: BOB_UID,
      actorName: "Bob",
      type: "comment",
      read: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").get()
  );
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_like_1").get()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications")
      .orderBy("createdAt", "desc")
      .limit(50)
      .get()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_like_1").update({
      read: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    notifRefForBob.update({ read: true, updatedAt: new Date(Date.now() - 500) })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("n_like_1").delete()
  );
});

test("Privacy rules: no profile enumeration, mutual-friend statuses, and 4-level post visibility", async () => {
  const DAVE_UID = "dave_999";
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const daveDb = testEnv.authenticatedContext(DAVE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  // 1. Alice and Bob set up profiles + Alice reserves username
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      username: "alice_priv",
      ghostMode: false,
      online: true,
      lastSeenLabel: "Online",
      followersCount: 0,
      followingCount: 0,
      discoverable: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("public_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      username: "bob_priv",
      ghostMode: false,
      online: true,
      lastSeenLabel: "Online",
      followersCount: 0,
      followingCount: 0,
      discoverable: false,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_priv").set({
      userId: ALICE_UID,
      updatedAt: now,
    })
  );

  // Enumeration denied, exact username lookup + direct profile get allowed
  await assertFails(charlieDb.collection("public_profiles").get());
  await assertFails(charlieDb.collection("public_profiles").where("discoverable", "==", true).get());
  const unameSnap = await assertSucceeds(bobDb.collection("usernames").doc("alice_priv").get());
  await assertSucceeds(bobDb.collection("public_profiles").doc(unameSnap.data().userId).get());

  // Bob follows Alice (one-way so far)
  const followBatch = bobDb.batch();
  followBatch.set(bobDb.collection("public_profiles").doc(ALICE_UID).collection("followers").doc(BOB_UID), {
    followerUid: BOB_UID,
    targetUid: ALICE_UID,
    createdAt: now,
  });
  followBatch.update(bobDb.collection("public_profiles").doc(ALICE_UID), {
    followersCount: 1,
    updatedAt: now,
  });
  await assertSucceeds(followBatch.commit());

  // 2. Mutual-friend 24h status
  await assertSucceeds(
    aliceDb.collection("statuses").doc("st_priv_1").set({
      authorId: ALICE_UID,
      authorName: "Alice",
      authorHandle: "alice_priv",
      textStatus: true,
      textContent: "Mutual friends only update!",
      gradientIndex: 0,
      fontStyleIndex: 0,
      imageBase64: "",
      caption: "",
      viewerIds: [],
      viewerNames: [],
      viewerTimestamps: {},
      reactions: {},
      discoverable: false,
      expiresAtMs: Date.now() + 86400000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Author can read; one-way follower Bob and stranger Charlie are DENIED
  await assertSucceeds(aliceDb.collection("statuses").doc("st_priv_1").get());
  await assertFails(bobDb.collection("statuses").doc("st_priv_1").get());
  await assertFails(bobDb.collection("statuses").where("authorId", "==", ALICE_UID).get());
  await assertFails(
    bobDb.collection("statuses").doc("st_priv_1").update({
      reactions: { [BOB_UID]: "👍" },
      updatedAt: new Date(Date.now() - 600),
    })
  );
  await assertFails(charlieDb.collection("statuses").doc("st_priv_1").get());
  await assertFails(charlieDb.collection("statuses").where("authorId", "==", ALICE_UID).get());
  await assertFails(
    charlieDb.collection("statuses").doc("st_priv_1").update({
      reactions: { [CHARLIE_UID]: "🔥" },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice follows Bob back -> mutual friends now!
  const aliceFollowBackBatch = aliceDb.batch();
  aliceFollowBackBatch.set(aliceDb.collection("public_profiles").doc(BOB_UID).collection("followers").doc(ALICE_UID), {
    followerUid: ALICE_UID,
    targetUid: BOB_UID,
    createdAt: now,
  });
  aliceFollowBackBatch.update(aliceDb.collection("public_profiles").doc(BOB_UID), {
    followersCount: 1,
    updatedAt: now,
  });
  await assertSucceeds(aliceFollowBackBatch.commit());

  await assertSucceeds(bobDb.collection("statuses").doc("st_priv_1").get());
  await assertSucceeds(bobDb.collection("statuses").where("authorId", "==", ALICE_UID).get());
  await assertSucceeds(
    bobDb.collection("statuses").doc("st_priv_1").update({
      reactions: { [BOB_UID]: "❤️" },
      updatedAt: new Date(Date.now() - 400),
    })
  );
  // Non-mutual Charlie remains denied
  await assertFails(charlieDb.collection("statuses").doc("st_priv_1").get());

  // 3. Feed post visibility: only_me, friends, friends_of_friends, public
  const basePost = {
    authorId: ALICE_UID,
    authorName: "Alice",
    authorHandle: "alice_priv",
    imageBase64: "img_data",
    likedByUids: [],
    likesCount: 0,
    commentsCount: 0,
    createdAt: now,
    updatedAt: now,
  };
  await assertSucceeds(
    aliceDb.collection("posts").doc("p_only_me").set({
      ...basePost,
      caption: "Private diary",
      visibility: "only_me",
      discoverable: false,
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("p_friends").set({
      ...basePost,
      caption: "Friends only",
      visibility: "friends",
      discoverable: false,
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("p_fof").set({
      ...basePost,
      caption: "Friends of friends update",
      visibility: "friends_of_friends",
      fofAudienceUids: [BOB_UID, CHARLIE_UID],
      discoverable: false,
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("p_public").set({
      ...basePost,
      caption: "Public post",
      visibility: "public",
      discoverable: true,
    })
  );

  // only_me: author yes, follower Bob no, stranger Charlie no
  await assertSucceeds(aliceDb.collection("posts").doc("p_only_me").get());
  await assertFails(bobDb.collection("posts").doc("p_only_me").get());
  await assertFails(charlieDb.collection("posts").doc("p_only_me").get());

  // friends: author yes, follower Bob yes (get + query), stranger Charlie no
  await assertSucceeds(aliceDb.collection("posts").doc("p_friends").get());
  await assertSucceeds(bobDb.collection("posts").doc("p_friends").get());
  await assertSucceeds(
    bobDb.collection("posts")
      .where("authorId", "==", ALICE_UID)
      .where("visibility", "==", "friends")
      .get()
  );
  await assertFails(charlieDb.collection("posts").doc("p_friends").get());
  await assertFails(
    charlieDb.collection("posts")
      .where("authorId", "==", ALICE_UID)
      .where("visibility", "==", "friends")
      .get()
  );

  // friends_of_friends: author, direct follower Bob, and FoF-listed Charlie allowed; stranger Dave denied
  await assertSucceeds(aliceDb.collection("posts").doc("p_fof").get());
  await assertSucceeds(bobDb.collection("posts").doc("p_fof").get());
  await assertSucceeds(
    bobDb.collection("posts")
      .where("authorId", "==", ALICE_UID)
      .where("visibility", "==", "friends_of_friends")
      .get()
  );
  await assertSucceeds(charlieDb.collection("posts").doc("p_fof").get());
  await assertSucceeds(
    charlieDb.collection("posts")
      .where("visibility", "==", "friends_of_friends")
      .where("fofAudienceUids", "array-contains", CHARLIE_UID)
      .get()
  );
  await assertFails(daveDb.collection("posts").doc("p_fof").get());
  await assertFails(
    daveDb.collection("posts")
      .where("authorId", "==", ALICE_UID)
      .where("visibility", "==", "friends_of_friends")
      .get()
  );

  // public: everyone signed-in can read
  await assertSucceeds(daveDb.collection("posts").doc("p_public").get());
  await assertSucceeds(
    daveDb.collection("posts").where("visibility", "==", "public").get()
  );

  // Author can update visibility + discoverable + fofAudienceUids; non-author cannot
  await assertSucceeds(
    aliceDb.collection("posts").doc("p_friends").update({
      visibility: "friends_of_friends",
      discoverable: false,
      fofAudienceUids: [BOB_UID, CHARLIE_UID],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    aliceDb.collection("posts").doc("p_friends").update({
      visibility: "public",
      discoverable: true,
      fofAudienceUids: [],
      updatedAt: new Date(Date.now() - 450),
    })
  );
  await assertFails(
    bobDb.collection("posts").doc("p_public").update({
      visibility: "only_me",
      discoverable: false,
      updatedAt: new Date(Date.now() - 400),
    })
  );
});




