const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("fs");

const PROJECT_ID = "gen-lang-client-0104297205";
const DATABASE_ID = "ai-studio-android-policedu-d11e543c-dd7c-4ec6-9686-cb3346787965";

let testEnv;

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host: "127.0.0.1",
      port: 8085,
      rules: fs.readFileSync("firestore.rules", "utf8"),
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

test("Officer can create their own profile", async () => {
  const alice = testEnv.authenticatedContext("alice", { email: "alice@police.lk" });
  await assertSucceeds(
    alice.firestore().collection("users").doc("alice").set({
      uid: "alice",
      displayName: "Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "PENDING",
      oicEmail: "oic@police.lk"
    })
  );
});

test("Officer cannot create profile for someone else", async () => {
  const alice = testEnv.authenticatedContext("alice", { email: "alice@police.lk" });
  await assertFails(
    alice.firestore().collection("users").doc("bob").set({
      uid: "bob",
      displayName: "Bob",
      email: "bob@police.lk",
      role: "OFFICER",
      status: "PENDING"
    })
  );
});

test("OIC can approve subordinate", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_user").set({
      uid: "oic_user",
      displayName: "OIC",
      email: "oic@police.lk",
      role: "OIC",
      status: "APPROVED"
    });
    await db.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "PENDING",
      oicEmail: "oic@police.lk"
    });
  });

  const oic = testEnv.authenticatedContext("oic_user", { email: "oic@police.lk" });
  await assertSucceeds(
    oic.firestore().collection("users").doc("alice").update({
      status: "APPROVED"
    })
  );
});

test("OIC cannot change other fields of subordinate", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_user").set({
      uid: "oic_user",
      displayName: "OIC",
      email: "oic@police.lk",
      role: "OIC",
      status: "APPROVED"
    });
    await db.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "PENDING",
      oicEmail: "oic@police.lk"
    });
  });

  const oic = testEnv.authenticatedContext("oic_user", { email: "oic@police.lk" });
  await assertFails(
    oic.firestore().collection("users").doc("alice").update({
      displayName: "Hacker Alice"
    })
  );
});

test("User can update their own fcmToken", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context.firestore().collection("users").doc("alice").set({
      uid: "alice",
      displayName: "Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
  });

  const alice = testEnv.authenticatedContext("alice", { email: "alice@police.lk" });
  await assertSucceeds(
    alice.firestore().collection("users").doc("alice").update({
      fcmToken: "sample_fcm_token_xyz",
      updatedAt: new Date(Date.now() - 1000)
    })
  );
});

test("Unauthenticated user cannot read or create notifications", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("notifications").where("targetType", "==", "ALL").get());
  await assertFails(
    unauthDb.collection("notifications").doc("n1").set({
      title: "Test",
      message: "Hello",
      senderUid: "alice",
      senderName: "Alice",
      senderRole: "OIC",
      targetType: "ALL",
      priority: "NORMAL",
      createdAtMs: Date.now() - 1000,
      createdAt: new Date(Date.now() - 1000)
    })
  );
});

test("OIC can broadcast ALL and STATION notifications; officer queries succeed and isolation holds", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_col").set({
      uid: "oic_col",
      displayName: "OIC Colombo",
      email: "oic@police.lk",
      role: "OIC",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("bob").set({
      uid: "bob",
      displayName: "Bob",
      email: "bob@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-KND-9999"
    });
  });

  const oicDb = testEnv.authenticatedContext("oic_col").firestore();
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const bobDb = testEnv.authenticatedContext("bob").firestore();
  const validTime = new Date(Date.now() - 1000);

  // OIC creates ALL notification
  await assertSucceeds(
    oicDb.collection("notifications").doc("n_all").set({
      title: "HQ Notice",
      message: "General briefing at 08:00",
      senderUid: "oic_col",
      senderName: "OIC Colombo",
      senderRole: "OIC",
      targetType: "ALL",
      targetStationCode: "",
      targetUid: "",
      priority: "URGENT",
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  // OIC creates STATION notification
  await assertSucceeds(
    oicDb.collection("notifications").doc("n_station").set({
      title: "Station Parade",
      message: "Colombo unit parade",
      senderUid: "oic_col",
      senderName: "OIC Colombo",
      senderRole: "OIC",
      targetType: "STATION",
      targetStationCode: "OIC-COL-1001",
      targetUid: "",
      priority: "NORMAL",
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  // OIC creates direct USER notification to Alice
  await assertSucceeds(
    oicDb.collection("notifications").doc("n_alice").set({
      title: "Special Duty",
      message: "Report to traffic desk",
      senderUid: "oic_col",
      senderName: "OIC Colombo",
      senderRole: "OIC",
      targetType: "USER",
      targetStationCode: "OIC-COL-1001",
      targetUid: "alice",
      priority: "URGENT",
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  // Officer cannot broadcast ALL
  await assertFails(
    aliceDb.collection("notifications").doc("n_bad").set({
      title: "Spam",
      message: "Unauthorized broadcast",
      senderUid: "alice",
      senderName: "Alice",
      senderRole: "OFFICER",
      targetType: "ALL",
      priority: "NORMAL",
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  // Future timestamp rejected
  await assertFails(
    oicDb.collection("notifications").doc("n_future").set({
      title: "Future",
      message: "Tampered timestamp",
      senderUid: "oic_col",
      senderName: "OIC Colombo",
      senderRole: "OIC",
      targetType: "ALL",
      priority: "NORMAL",
      createdAtMs: Date.now() + 60000,
      createdAt: new Date(Date.now() + 60000)
    })
  );

  // Alice can query ALL, STATION (OIC-COL-1001), and USER (alice)
  await assertSucceeds(aliceDb.collection("notifications").where("targetType", "==", "ALL").get());
  await assertSucceeds(
    aliceDb.collection("notifications")
      .where("targetType", "==", "STATION")
      .where("targetStationCode", "==", "OIC-COL-1001")
      .get()
  );
  await assertSucceeds(aliceDb.collection("notifications").where("targetUid", "==", "alice").get());

  // Bob (in OIC-KND-9999) cannot read Colombo station notification or Alice's direct notification
  await assertFails(bobDb.collection("notifications").doc("n_station").get());
  await assertFails(bobDb.collection("notifications").doc("n_alice").get());
  await assertFails(
    bobDb.collection("notifications")
      .where("targetType", "==", "STATION")
      .where("targetStationCode", "==", "OIC-COL-1001")
      .get()
  );
});

test("Officer can save phoneNumber/address, running chart, and team duty QR session with members", async () => {
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const bobDb = testEnv.authenticatedContext("bob").firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "PC Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001",
      badgeNumber: "81234",
      rank: "PC",
      phoneNumber: "0771234567",
      address: "No 12, Galle Road, Colombo",
      isOnDuty: true
    })
  );

  await assertSucceeds(
    aliceDb.collection("running_chart_records").doc("rc1").set({
      officerId: "alice",
      oicStationCode: "OIC-COL-1001",
      date: "2026-11-17",
      vehicleNumber: "KX-1493",
      startMeter: 1000,
      endMeter: 1050,
      distanceKm: 50,
      kmPerLiter: 12,
      startFuel: 20,
      addedFuel: 0,
      consumedFuel: 4.16,
      remainingFuel: 15.84,
      notes: "Night patrol",
      timestamp: Date.now()
    })
  );

  await assertSucceeds(
    aliceDb.collection("team_duties").doc("sess1").set({
      sessionId: "sess1",
      joinCode: "TEAM99",
      leaderUid: "alice",
      leaderName: "PC Alice",
      leaderBadge: "81234",
      leaderRank: "PC",
      oicStationCode: "OIC-COL-1001",
      dutyNature: "Mobile Patrol",
      ibPage: "45",
      ibParagraph: "2",
      remarks: "Special patrol",
      status: "ACTIVE",
      startedAtMs: Date.now(),
      endedAtMs: 0
    })
  );

  // Bob joins Alice's team duty as a member
  await assertSucceeds(
    bobDb.collection("team_duties").doc("sess1").collection("members").doc("bob").set({
      uid: "bob",
      displayName: "PC Bob",
      rank: "PC",
      badgeNumber: "81235",
      phoneNumber: "0719876543",
      roleInTeam: "MEMBER",
      status: "ACTIVE",
      joinedAtMs: Date.now()
    })
  );

  // Bob cannot end Alice's session
  await assertFails(
    bobDb.collection("team_duties").doc("sess1").update({ status: "ENDED" })
  );

  // Leader Alice can end session for everyone
  await assertSucceeds(
    aliceDb.collection("team_duties").doc("sess1").update({
      status: "ENDED",
      endedAtMs: Date.now()
    })
  );
});

test("Location history breadcrumbs, lastOffDutyLocation, and Emergency SOS alerts enforce ownership and OIC resolve", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_col").set({
      uid: "oic_col",
      displayName: "OIC Colombo",
      email: "oic@police.lk",
      role: "OIC",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "PC Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001",
      isOnDuty: true
    });
    await db.collection("users").doc("bob").set({
      uid: "bob",
      displayName: "PC Bob",
      email: "bob@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001",
      isOnDuty: true
    });
  });

  const oicDb = testEnv.authenticatedContext("oic_col").firestore();
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const bobDb = testEnv.authenticatedContext("bob").firestore();
  const validTime = new Date(Date.now() - 1000);

  // Alice updates lastOffDutyLocation when going off duty
  await assertSucceeds(
    aliceDb.collection("users").doc("alice").update({
      isOnDuty: false,
      lastOffDutyLocation: { lat: 6.9271, lng: 79.8612, timestamp: Date.now() }
    })
  );

  // Alice records GPS trail breadcrumb
  await assertSucceeds(
    aliceDb.collection("location_history").doc("loc1").set({
      officerId: "alice",
      officerName: "PC Alice",
      oicStationCode: "OIC-COL-1001",
      dateKey: "2026-11-17",
      dayStationKey: "OIC-COL-1001_2026-11-17",
      officerDayKey: "alice_2026-11-17",
      lat: 6.9271,
      lng: 79.8612,
      accuracy: 8.5,
      dutyType: "ON_DUTY",
      timestamp: Date.now(),
      createdAt: validTime
    })
  );

  // Bob cannot spoof Alice's location history
  await assertFails(
    bobDb.collection("location_history").doc("loc_spoof").set({
      officerId: "alice",
      officerName: "PC Alice",
      oicStationCode: "OIC-COL-1001",
      dateKey: "2026-11-17",
      dayStationKey: "OIC-COL-1001_2026-11-17",
      officerDayKey: "alice_2026-11-17",
      lat: 6.93,
      lng: 79.86,
      dutyType: "ON_DUTY",
      timestamp: Date.now(),
      createdAt: validTime
    })
  );

  // OIC queries station breadcrumbs
  await assertSucceeds(
    oicDb.collection("location_history").where("dayStationKey", "==", "OIC-COL-1001_2026-11-17").get()
  );

  // Alice sends Emergency SOS
  await assertSucceeds(
    aliceDb.collection("emergency_alerts").doc("sos1").set({
      senderUid: "alice",
      senderName: "PC Alice",
      senderRank: "PC",
      senderBadge: "81234",
      senderRole: "OFFICER",
      senderPhone: "0771234567",
      oicStationCode: "OIC-COL-1001",
      message: "Need immediate backup at Galle Face!",
      lat: 6.9271,
      lng: 79.8612,
      radiusKm: 10,
      status: "ACTIVE",
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  // Bob cannot resolve Alice's SOS (Bob is not OIC or sender)
  await assertFails(
    bobDb.collection("emergency_alerts").doc("sos1").update({ status: "RESOLVED" })
  );

  // OIC can resolve Alice's SOS
  await assertSucceeds(
    oicDb.collection("emergency_alerts").doc("sos1").update({ status: "RESOLVED" })
  );
});

test("OIC can remove station member, Admin Branch can send ALL notification, and station_chats enforces station isolation", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_col").set({
      uid: "oic_col",
      displayName: "OIC Colombo",
      email: "oic@police.lk",
      role: "OIC",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("admin_col").set({
      uid: "admin_col",
      displayName: "Admin Colombo",
      email: "admin@police.lk",
      role: "ADMIN_BRANCH",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "PC Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001",
      isOnDuty: true
    });
    await db.collection("users").doc("kandy_user").set({
      uid: "kandy_user",
      displayName: "PC Kandy",
      email: "kandy@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-KND-9999"
    });
  });

  const oicDb = testEnv.authenticatedContext("oic_col").firestore();
  const adminDb = testEnv.authenticatedContext("admin_col").firestore();
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const kandyDb = testEnv.authenticatedContext("kandy_user").firestore();
  const validTime = new Date(Date.now() - 1000);

  // Admin Branch can broadcast ALL notice
  await assertSucceeds(
    adminDb.collection("notifications").doc("n_admin_all").set({
      title: "Admin Duty Notice",
      message: "Roster updated for next week",
      senderUid: "admin_col",
      senderName: "Admin Colombo",
      senderRole: "ADMIN_BRANCH",
      targetType: "ALL",
      targetStationCode: "",
      targetUid: "",
      priority: "NORMAL",
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  // Officer can update own stealth flags
  await assertSucceeds(
    aliceDb.collection("users").doc("alice").update({
      hiddenFromStationLists: true,
      hiddenOnMap: true,
      pauseLocationLogging: true,
      hideDutyStatus: true
    })
  );

  // Station chat creation & isolation
  await assertSucceeds(
    aliceDb.collection("station_chats").doc("msg1").set({
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      senderName: "PC Alice",
      senderRole: "OFFICER",
      senderRank: "Police Constable (PC)",
      senderBadge: "81234",
      message: "Patrol unit reporting at Galle Road.",
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  await assertSucceeds(
    oicDb.collection("station_chats").where("oicStationCode", "==", "OIC-COL-1001").get()
  );

  // Kandy officer cannot read Colombo station chat
  await assertFails(
    kandyDb.collection("station_chats").doc("msg1").get()
  );
  await assertFails(
    kandyDb.collection("station_chats").where("oicStationCode", "==", "OIC-COL-1001").get()
  );

  // Alice can send a <10MB PDF attachment message + chunk, and same-station Admin/OIC can read it
  const expiresFuture = Date.now() + 2 * 24 * 60 * 60 * 1000;
  await assertSucceeds(
    aliceDb.collection("station_chats").doc("msg_pdf").collection("chunks").doc("0000").set({
      chunkIndex: 0,
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      expiresAtMs: expiresFuture,
      data: "JVBERi0xLjQK"
    })
  );
  await assertSucceeds(
    aliceDb.collection("station_chats").doc("msg_pdf").set({
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      senderName: "PC Alice",
      senderRole: "OFFICER",
      senderRank: "Police Constable (PC)",
      senderBadge: "81234",
      message: "",
      messageType: "PDF",
      attachmentName: "duty_order.pdf",
      attachmentMimeType: "application/pdf",
      attachmentSizeBytes: 204800,
      attachmentDurationMs: 0,
      attachmentChunkCount: 1,
      expiresAtMs: expiresFuture,
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  await assertSucceeds(
    adminDb.collection("station_chats").doc("msg_pdf").collection("chunks").doc("0000").get()
  );
  // Station-scoped chunks list query (matching Kotlin downloadChatAttachmentToCache) succeeds for sender & station members
  await assertSucceeds(
    aliceDb.collection("station_chats").doc("msg_pdf").collection("chunks")
      .where("oicStationCode", "==", "OIC-COL-1001")
      .get()
  );
  await assertSucceeds(
    adminDb.collection("station_chats").doc("msg_pdf").collection("chunks")
      .where("oicStationCode", "==", "OIC-COL-1001")
      .get()
  );
  // Unfiltered chunks list query is rejected by Firestore security rules
  await assertFails(
    adminDb.collection("station_chats").doc("msg_pdf").collection("chunks").get()
  );
  // Cross-station officer cannot read chunks by doc get or filtered list query
  await assertFails(
    kandyDb.collection("station_chats").doc("msg_pdf").collection("chunks").doc("0000").get()
  );
  await assertFails(
    kandyDb.collection("station_chats").doc("msg_pdf").collection("chunks")
      .where("oicStationCode", "==", "OIC-COL-1001")
      .get()
  );

  // Attachment > 10MB (10,485,760 bytes) is rejected
  await assertFails(
    aliceDb.collection("station_chats").doc("msg_too_big").set({
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      senderName: "PC Alice",
      senderRole: "OFFICER",
      message: "",
      messageType: "FILE",
      attachmentName: "huge.bin",
      attachmentMimeType: "application/octet-stream",
      attachmentSizeBytes: 10485761,
      attachmentChunkCount: 30,
      expiresAtMs: expiresFuture,
      createdAtMs: Date.now() - 1000,
      createdAt: validTime
    })
  );

  // Station member (Admin) can query & auto-delete expired (>48h old) message & its chunks, but NOT unexpired messages from Alice
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const expiredAt = Date.now() - 60000;
    await db.collection("station_chats").doc("msg_expired").set({
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      senderName: "PC Alice",
      senderRole: "OFFICER",
      message: "Old chat",
      messageType: "TEXT",
      expiresAtMs: expiredAt,
      createdAtMs: expiredAt - 172800000
    });
    await db.collection("station_chats").doc("msg_expired").collection("chunks").doc("0000").set({
      chunkIndex: 0,
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      expiresAtMs: expiredAt,
      data: "AAAA"
    });
  });

  await assertFails(
    adminDb.collection("station_chats").doc("msg_pdf").delete()
  );
  await assertSucceeds(
    adminDb.collection("station_chats").doc("msg_expired").collection("chunks")
      .where("oicStationCode", "==", "OIC-COL-1001")
      .get()
  );
  await assertSucceeds(
    adminDb.collection("station_chats").doc("msg_expired").collection("chunks").doc("0000").delete()
  );
  await assertSucceeds(
    adminDb.collection("station_chats").doc("msg_expired").delete()
  );

  // OIC can remove Alice from station
  await assertSucceeds(
    oicDb.collection("users").doc("alice").update({
      oicStationCode: "",
      status: "REMOVED",
      isOnDuty: false,
      updatedAt: validTime
    })
  );
});

test("OIC and on-duty subordinate enforce strict privacy and permission-scoped rules on live_monitors", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_col").set({
      uid: "oic_col",
      displayName: "OIC Colombo",
      email: "oic@police.lk",
      role: "OIC",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "PC Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001",
      isOnDuty: true,
      hasCameraPermission: true,
      hasMicPermission: true
    });
    await db.collection("users").doc("bob").set({
      uid: "bob",
      displayName: "PC Bob",
      email: "bob@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001",
      isOnDuty: true
    });
    await db.collection("users").doc("oic_knd").set({
      uid: "oic_knd",
      displayName: "OIC Kandy",
      email: "oicknd@police.lk",
      role: "OIC",
      status: "APPROVED",
      oicStationCode: "OIC-KND-9999"
    });
  });

  const oicDb = testEnv.authenticatedContext("oic_col").firestore();
  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const bobDb = testEnv.authenticatedContext("bob").firestore();
  const kandyOicDb = testEnv.authenticatedContext("oic_knd").firestore();
  const now = Date.now() - 1000;
  const validTime = new Date(now);

  // Alice can sync her runtime permission flags
  await assertSucceeds(
    aliceDb.collection("users").doc("alice").update({
      hasCameraPermission: true,
      hasMicPermission: false
    })
  );

  // Kandy OIC cannot create a live monitor session for Colombo officer Alice
  await assertFails(
    kandyOicDb.collection("live_monitors").doc("lm_cross").set({
      sessionId: "lm_cross",
      oicStationCode: "OIC-COL-1001",
      oicUid: "oic_knd",
      oicName: "OIC Kandy",
      officerUid: "alice",
      officerName: "PC Alice",
      status: "REQUESTED",
      requestedCamera: true,
      requestedAudio: true,
      cameraActive: false,
      micActive: false,
      lensFacing: "BACK",
      createdAtMs: now,
      updatedAtMs: now,
      expiresAtMs: now + 600000,
      createdAt: validTime
    })
  );

  // Non-OIC Bob cannot initiate a live monitor session
  await assertFails(
    bobDb.collection("live_monitors").doc("lm_bob").set({
      sessionId: "lm_bob",
      oicStationCode: "OIC-COL-1001",
      oicUid: "bob",
      oicName: "PC Bob",
      officerUid: "alice",
      officerName: "PC Alice",
      status: "REQUESTED",
      requestedCamera: true,
      requestedAudio: false,
      cameraActive: false,
      micActive: false,
      lensFacing: "BACK",
      createdAtMs: now,
      updatedAtMs: now,
      expiresAtMs: now + 600000,
      createdAt: validTime
    })
  );

  // Colombo OIC creates valid live monitor session for Alice
  await assertSucceeds(
    oicDb.collection("live_monitors").doc("lm_1").set({
      sessionId: "lm_1",
      oicStationCode: "OIC-COL-1001",
      oicUid: "oic_col",
      oicName: "OIC Colombo",
      officerUid: "alice",
      officerName: "PC Alice",
      status: "REQUESTED",
      requestedCamera: true,
      requestedAudio: true,
      cameraActive: false,
      micActive: false,
      lensFacing: "BACK",
      createdAtMs: now,
      updatedAtMs: now,
      expiresAtMs: now + 600000,
      createdAt: validTime
    })
  );

  // Alice accepts and marks stream ACTIVE, then publishes a video slot and audio chunk
  await assertSucceeds(
    aliceDb.collection("live_monitors").doc("lm_1").update({
      status: "ACTIVE",
      cameraActive: true,
      micActive: true,
      updatedAtMs: Date.now()
    })
  );
  await assertSucceeds(
    aliceDb.collection("live_monitors").doc("lm_1").collection("video_slots").doc("slot_0").set({
      slotIndex: 0,
      seq: 1,
      jpegBase64: "/9j/4AAQSkZJRg==",
      width: 480,
      height: 360,
      timestampMs: Date.now(),
      officerUid: "alice",
      oicUid: "oic_col",
      oicStationCode: "OIC-COL-1001"
    })
  );
  await assertSucceeds(
    aliceDb.collection("live_monitors").doc("lm_1").collection("audio_chunks").doc("slot_0").set({
      slotIndex: 0,
      seq: 1,
      adpcmBase64: "AAAA",
      sampleRate: 16000,
      sampleCount: 4000,
      timestampMs: Date.now(),
      officerUid: "alice",
      oicUid: "oic_col",
      oicStationCode: "OIC-COL-1001"
    })
  );

  // OIC can read video slot, audio chunk (both doc get & oicUid-filtered list queries), switch lensFacing, and end session
  await assertSucceeds(
    oicDb.collection("live_monitors").doc("lm_1").collection("video_slots").doc("slot_0").get()
  );
  await assertSucceeds(
    oicDb.collection("live_monitors").doc("lm_1").collection("video_slots")
      .where("oicUid", "==", "oic_col")
      .get()
  );
  await assertSucceeds(
    oicDb.collection("live_monitors").doc("lm_1").collection("audio_chunks").doc("slot_0").get()
  );
  await assertSucceeds(
    oicDb.collection("live_monitors").doc("lm_1").collection("audio_chunks")
      .where("oicUid", "==", "oic_col")
      .get()
  );
  // Unfiltered list queries on video_slots / audio_chunks must be rejected
  await assertFails(
    oicDb.collection("live_monitors").doc("lm_1").collection("video_slots").get()
  );
  await assertFails(
    oicDb.collection("live_monitors").doc("lm_1").collection("audio_chunks").get()
  );
  await assertSucceeds(
    oicDb.collection("live_monitors").doc("lm_1").update({
      lensFacing: "FRONT",
      updatedAtMs: Date.now()
    })
  );

  // Another officer (Bob) CANNOT read Alice's live session, video frame, or audio chunk
  await assertFails(bobDb.collection("live_monitors").doc("lm_1").get());
  await assertFails(bobDb.collection("live_monitors").doc("lm_1").collection("video_slots").doc("slot_0").get());
  await assertFails(
    bobDb.collection("live_monitors").doc("lm_1").collection("video_slots")
      .where("oicUid", "==", "oic_col")
      .get()
  );
  await assertFails(bobDb.collection("live_monitors").doc("lm_1").collection("audio_chunks").doc("slot_0").get());
  await assertFails(
    bobDb.collection("live_monitors").doc("lm_1").collection("audio_chunks")
      .where("oicUid", "==", "oic_col")
      .get()
  );

  // OIC ends the session cleanly
  await assertSucceeds(
    oicDb.collection("live_monitors").doc("lm_1").update({
      status: "ENDED",
      updatedAtMs: Date.now()
    })
  );
});

test("Profile photo, private 1-to-1 chats (<10MB & 48h delete), and group/private calls enforce strict station and participant isolation", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("alice").set({
      uid: "alice",
      displayName: "PC Alice",
      email: "alice@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("bob").set({
      uid: "bob",
      displayName: "PC Bob",
      email: "bob@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("charlie").set({
      uid: "charlie",
      displayName: "PC Charlie",
      email: "charlie@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("kandy_user").set({
      uid: "kandy_user",
      displayName: "PC Kandy",
      email: "kandy@police.lk",
      role: "OFFICER",
      status: "APPROVED",
      oicStationCode: "OIC-KND-9999"
    });
  });

  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const bobDb = testEnv.authenticatedContext("bob").firestore();
  const charlieDb = testEnv.authenticatedContext("charlie").firestore();
  const kandyDb = testEnv.authenticatedContext("kandy_user").firestore();
  const now = Date.now() - 1000;
  const validTime = new Date(now);
  const expiresFuture = now + 2 * 24 * 60 * 60 * 1000;

  // Alice updates own profilePhotoBase64
  await assertSucceeds(
    aliceDb.collection("users").doc("alice").update({
      profilePhotoBase64: "/9j/4AAQSkZJRg==",
      updatedAt: validTime
    })
  );

  // Private 1-to-1 chat between Alice and Bob
  const threadId = "alice__bob";
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(threadId).set({
      threadId,
      participants: ["alice", "bob"],
      oicStationCode: "OIC-COL-1001",
      lastMessage: "Report sent",
      lastSenderUid: "alice",
      lastSenderName: "PC Alice",
      lastMessageAtMs: now,
      updatedAtMs: now
    })
  );
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(threadId).collection("messages").doc("pm1").collection("chunks").doc("0000").set({
      chunkIndex: 0,
      participants: ["alice", "bob"],
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      expiresAtMs: expiresFuture,
      data: "JVBERi0xLjQK"
    })
  );
  await assertSucceeds(
    aliceDb.collection("private_chats").doc(threadId).collection("messages").doc("pm1").set({
      threadId,
      participants: ["alice", "bob"],
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      senderName: "PC Alice",
      senderRole: "OFFICER",
      senderRank: "PC",
      senderBadge: "81234",
      recipientUid: "bob",
      message: "",
      messageType: "FILE",
      attachmentName: "evidence.zip",
      attachmentMimeType: "application/zip",
      attachmentSizeBytes: 512000,
      attachmentDurationMs: 0,
      attachmentChunkCount: 1,
      expiresAtMs: expiresFuture,
      createdAtMs: now,
      createdAt: validTime
    })
  );

  // Bob (recipient) can read thread, messages, and chunks with array-contains participants
  await assertSucceeds(bobDb.collection("private_chats").where("participants", "array-contains", "bob").get());
  await assertSucceeds(
    bobDb.collection("private_chats").doc(threadId).collection("messages")
      .where("participants", "array-contains", "bob")
      .get()
  );
  await assertSucceeds(
    bobDb.collection("private_chats").doc(threadId).collection("messages").doc("pm1").collection("chunks")
      .where("participants", "array-contains", "bob")
      .get()
  );

  // Third user (Charlie) CANNOT read Alice<->Bob private chat!
  await assertFails(charlieDb.collection("private_chats").doc(threadId).get());
  await assertFails(
    charlieDb.collection("private_chats").doc(threadId).collection("messages")
      .where("participants", "array-contains", "bob")
      .get()
  );

  // Station Group Video/Audio Call started by Alice (any officer)
  await assertSucceeds(
    aliceDb.collection("station_calls").doc("call1").set({
      callId: "call1",
      oicStationCode: "OIC-COL-1001",
      callScope: "GROUP",
      callType: "VIDEO",
      initiatorUid: "alice",
      initiatorName: "PC Alice",
      initiatorRole: "OFFICER",
      targetUid: "",
      participantUids: ["alice"],
      activeMemberUids: ["alice"],
      status: "RINGING",
      lowDataMode: true,
      createdAtMs: now,
      updatedAtMs: now,
      expiresAtMs: now + 3600000,
      createdAt: validTime
    })
  );

  // Bob answers group call & publishes participant + audio slot (with 24000 Hz sampleRate) + video slot
  await assertSucceeds(
    bobDb.collection("station_calls").doc("call1").update({
      status: "ACTIVE",
      participantUids: ["alice", "bob"],
      activeMemberUids: ["alice", "bob"],
      updatedAtMs: Date.now()
    })
  );
  await assertSucceeds(
    bobDb.collection("station_calls").doc("call1").collection("participants").doc("bob").set({
      uid: "bob",
      oicStationCode: "OIC-COL-1001",
      displayName: "PC Bob",
      role: "OFFICER",
      rank: "PC",
      badgeNumber: "81235",
      state: "JOINED",
      isMuted: false,
      isCameraOn: true,
      updatedAtMs: Date.now()
    })
  );
  await assertSucceeds(
    bobDb.collection("station_calls").doc("call1").collection("audio_slots").doc("bob_0").set({
      uid: "bob",
      oicStationCode: "OIC-COL-1001",
      slotIndex: 0,
      seq: 1,
      adpcmBase64: "AAAA",
      sampleRate: 24000,
      sampleCount: 4800,
      timestampMs: Date.now()
    })
  );
  await assertSucceeds(
    bobDb.collection("station_calls").doc("call1").collection("video_slots").doc("bob").set({
      uid: "bob",
      oicStationCode: "OIC-COL-1001",
      seq: 1,
      jpegBase64: "/9j/4AAQSkZJRg==",
      width: 360,
      height: 480,
      timestampMs: Date.now()
    })
  );

  // Same-station Charlie can read call, while cross-station Kandy user CANNOT
  await assertSucceeds(
    charlieDb.collection("station_calls").where("oicStationCode", "==", "OIC-COL-1001").get()
  );
  await assertSucceeds(
    charlieDb.collection("station_calls").doc("call1").collection("audio_slots")
      .where("oicStationCode", "==", "OIC-COL-1001")
      .get()
  );
  await assertFails(kandyDb.collection("station_calls").doc("call1").get());
  await assertFails(
    kandyDb.collection("station_calls").doc("call1").collection("video_slots")
      .where("oicStationCode", "==", "OIC-COL-1001")
      .get()
  );
});

test("Any station member can publish Warrant/Notice PDFs & images to station_bulletins with station isolation", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_col").set({
      uid: "oic_col", displayName: "OIC Colombo", email: "oic@police.lk",
      role: "OIC", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("alice").set({
      uid: "alice", displayName: "PC Alice", email: "alice@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("bob").set({
      uid: "bob", displayName: "PC Bob", email: "bob@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("kandy_officer").set({
      uid: "kandy_officer", displayName: "PC Kandy", email: "kandy@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-KND-9999"
    });
  });

  const aliceDb = testEnv.authenticatedContext("alice").firestore();
  const bobDb = testEnv.authenticatedContext("bob").firestore();
  const kandyDb = testEnv.authenticatedContext("kandy_officer").firestore();
  const now = Date.now();
  const validTime = new Date(now - 1000);

  // Alice (regular officer) publishes a Warrant with PDF chunk
  await assertSucceeds(
    aliceDb.collection("station_bulletins").doc("b1").collection("chunks").doc("0000").set({
      chunkIndex: 0,
      oicStationCode: "OIC-COL-1001",
      senderUid: "alice",
      data: "JVBERi0xLjQK"
    })
  );
  await assertSucceeds(
    aliceDb.collection("station_bulletins").doc("b1").set({
      oicStationCode: "OIC-COL-1001",
      category: "WARRANT",
      title: "MC Colombo Open Warrant #4412",
      referenceNumber: "MC/4412/2026",
      description: "Suspect wanted for arrest",
      priority: "URGENT",
      warrantStatus: "ACTIVE",
      attachmentType: "PDF",
      attachmentName: "warrant_4412.pdf",
      attachmentMimeType: "application/pdf",
      attachmentSizeBytes: 256000,
      attachmentChunkCount: 1,
      senderUid: "alice",
      senderName: "PC Alice",
      senderRole: "OFFICER",
      senderRank: "PC",
      senderBadge: "81234",
      createdAtMs: now,
      updatedAtMs: now,
      createdAt: validTime
    })
  );

  // Same-station Bob can read bulletin & its chunks, and mark Warrant as EXECUTED
  await assertSucceeds(
    bobDb.collection("station_bulletins").where("oicStationCode", "==", "OIC-COL-1001").get()
  );
  await assertSucceeds(
    bobDb.collection("station_bulletins").doc("b1").collection("chunks")
      .where("oicStationCode", "==", "OIC-COL-1001").get()
  );
  await assertSucceeds(
    bobDb.collection("station_bulletins").doc("b1").update({
      warrantStatus: "EXECUTED",
      updatedAtMs: Date.now()
    })
  );

  // Bob cannot delete Alice's bulletin (only sender or OIC can)
  await assertFails(bobDb.collection("station_bulletins").doc("b1").delete());

  // Cross-station Kandy user CANNOT read or publish to Colombo station_bulletins
  await assertFails(
    kandyDb.collection("station_bulletins").where("oicStationCode", "==", "OIC-COL-1001").get()
  );
  await assertFails(
    kandyDb.collection("station_bulletins").doc("b_evil").set({
      oicStationCode: "OIC-COL-1001",
      category: "IMPORTANT_NOTICE",
      title: "Fake Notice",
      priority: "NORMAL",
      warrantStatus: "INFO",
      attachmentType: "NONE",
      senderUid: "kandy_officer",
      senderName: "PC Kandy",
      senderRole: "OFFICER",
      createdAtMs: now,
      createdAt: validTime
    })
  );
});

test("Station vehicles: Admin Branch & OIC can manage, same-station officer can read only, cross-station denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("admin_col").set({
      uid: "admin_col", displayName: "Admin Branch", email: "admin@police.lk",
      role: "ADMIN_BRANCH", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("oic_col").set({
      uid: "oic_col", displayName: "OIC Colombo", email: "oic@police.lk",
      role: "OIC", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("officer_col").set({
      uid: "officer_col", displayName: "PC Colombo", email: "pc@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("admin_knd").set({
      uid: "admin_knd", displayName: "Admin Kandy", email: "adminknd@police.lk",
      role: "ADMIN_BRANCH", status: "APPROVED", oicStationCode: "OIC-KND-9999"
    });
  });

  const adminColDb = testEnv.authenticatedContext("admin_col").firestore();
  const oicColDb = testEnv.authenticatedContext("oic_col").firestore();
  const officerColDb = testEnv.authenticatedContext("officer_col").firestore();
  const adminKndDb = testEnv.authenticatedContext("admin_knd").firestore();
  const nowTs = new Date(Date.now() - 1000);

  // Same-station officer can get/listen even before doc exists
  await assertSucceeds(officerColDb.collection("station_vehicles").doc("OIC-COL-1001").get());

  // Regular officer cannot write station_vehicles
  await assertFails(
    officerColDb.collection("station_vehicles").doc("OIC-COL-1001").set({
      oicStationCode: "OIC-COL-1001",
      stationVehicles: ["WP-CAB-1234"],
      updatedAt: nowTs
    })
  );

  // Admin Branch can add/update station vehicles
  await assertSucceeds(
    adminColDb.collection("station_vehicles").doc("OIC-COL-1001").set({
      oicStationCode: "OIC-COL-1001",
      stationVehicles: ["WP-CAB-1234", "WP-PA-5678"],
      updatedAt: nowTs
    })
  );

  // Same-station officer can read added vehicles
  await assertSucceeds(officerColDb.collection("station_vehicles").doc("OIC-COL-1001").get());

  // OIC can update station vehicles
  await assertSucceeds(
    oicColDb.collection("station_vehicles").doc("OIC-COL-1001").set({
      oicStationCode: "OIC-COL-1001",
      stationVehicles: ["WP-CAB-1234", "WP-PA-5678", "SP-KA-9999"],
      updatedAt: nowTs
    })
  );

  // Mismatched station code in payload fails
  await assertFails(
    adminColDb.collection("station_vehicles").doc("OIC-COL-1001").set({
      oicStationCode: "OIC-KND-9999",
      stationVehicles: ["WP-CAB-1234"],
      updatedAt: nowTs
    })
  );

  // Cross-station Admin Branch cannot read or write Colombo station_vehicles
  await assertFails(adminKndDb.collection("station_vehicles").doc("OIC-COL-1001").get());
  await assertFails(
    adminKndDb.collection("station_vehicles").doc("OIC-COL-1001").set({
      oicStationCode: "OIC-COL-1001",
      stationVehicles: ["HACKED-01"],
      updatedAt: nowTs
    })
  );
});

test("Duty record supports optional vehicleNumber field", async () => {
  const officerDb = testEnv.authenticatedContext("officer_col").firestore();
  const now = Date.now();
  await assertSucceeds(
    officerDb.collection("duty_records").doc("rec_veh_1").set({
      officerId: "officer_col",
      oicEmail: "oic@police.lk",
      oicStationCode: "OIC-COL-1001",
      type: "ON_DUTY",
      timestamp: now,
      ibPage: "45",
      ibParagraph: "12",
      dutyNature: "Mobile Patrol",
      remarks: "Night patrol",
      photoPath: "",
      scenePhotoPath: "",
      dutyDurationMinutes: 0,
      vehicleNumber: "WP-CAB-1234",
      createdAt: new Date(now - 1000)
    })
  );
});

test("Master Control: wrong passkey fails, Ishan1993 unlocks cross-station control, reads denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("normal_pc").set({
      uid: "normal_pc", displayName: "PC Normal", email: "pc@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("kandy_oic").set({
      uid: "kandy_oic", displayName: "OIC Kandy", email: "oicknd@police.lk",
      role: "OIC", status: "APPROVED", oicStationCode: "OIC-KND-9999"
    });
    await db.collection("station_vehicles").doc("OIC-KND-9999").set({
      oicStationCode: "OIC-KND-9999",
      stationVehicles: ["CP-KD-1111"]
    });
  });

  const pcDb = testEnv.authenticatedContext("normal_pc").firestore();
  const recentTs = new Date(Date.now() - 1000);

  // Wrong passkey cannot create master session or edit cross-station user
  await assertFails(
    pcDb.collection("master_control_sessions").doc("normal_pc").set({
      uid: "normal_pc",
      passkey: "WrongPass123",
      updatedAt: recentTs
    })
  );
  // Stale backdated updatedAt is rejected
  await assertFails(
    pcDb.collection("master_control_sessions").doc("normal_pc").set({
      uid: "normal_pc",
      passkey: "Ishan1993",
      updatedAt: new Date(Date.now() - 15 * 60 * 1000)
    })
  );
  await assertFails(
    pcDb.collection("users").doc("kandy_oic").update({
      role: "OFFICER",
      status: "APPROVED",
      uid: "kandy_oic",
      displayName: "OIC Kandy",
      email: "oicknd@police.lk"
    })
  );

  // Valid passkey Ishan1993 unlocks master session with server-window timestamp
  await assertSucceeds(
    pcDb.collection("master_control_sessions").doc("normal_pc").set({
      uid: "normal_pc",
      passkey: "Ishan1993",
      updatedAt: recentTs
    })
  );

  // Network reads on master_control_sessions remain strictly denied
  await assertFails(pcDb.collection("master_control_sessions").doc("normal_pc").get());

  // Unlocked master session can manage any user across stations & read any station_vehicles
  await assertSucceeds(
    pcDb.collection("users").doc("kandy_oic").update({
      uid: "kandy_oic",
      displayName: "OIC Kandy Updated",
      email: "oicknd@police.lk",
      role: "ADMIN_BRANCH",
      status: "APPROVED",
      oicStationCode: "OIC-GAL-2002"
    })
  );
  await assertSucceeds(pcDb.collection("station_vehicles").doc("OIC-KND-9999").get());
  await assertSucceeds(
    pcDb.collection("station_vehicles").doc("OIC-KND-9999").set({
      oicStationCode: "OIC-KND-9999",
      stationVehicles: ["CP-KD-1111", "CP-KD-2222"]
    })
  );
});

test("Notification attachments and chunks respect station isolation and expiry deletion", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_col").set({
      uid: "oic_col", displayName: "OIC Colombo", email: "oic@police.lk",
      role: "OIC", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("pc_col").set({
      uid: "pc_col", displayName: "PC Colombo", email: "pccol@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("pc_knd").set({
      uid: "pc_knd", displayName: "PC Kandy", email: "pcknd@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-KND-9999"
    });
  });

  const oicColDb = testEnv.authenticatedContext("oic_col").firestore();
  const pcColDb = testEnv.authenticatedContext("pc_col").firestore();
  const pcKndDb = testEnv.authenticatedContext("pc_knd").firestore();
  const now = Date.now();
  const pastTs = new Date(now - 1000);

  await assertSucceeds(
    oicColDb.collection("notifications").doc("n_pdf_1").collection("chunks").doc("0000").set({
      chunkIndex: 0,
      senderUid: "oic_col",
      targetType: "STATION",
      targetStationCode: "OIC-COL-1001",
      targetUid: "",
      data: "JVBERi0xLjQgc2FtcGxl"
    })
  );
  await assertSucceeds(
    oicColDb.collection("notifications").doc("n_pdf_1").set({
      title: "Circular PDF",
      message: "Read attached circular",
      senderUid: "oic_col",
      senderName: "OIC Colombo",
      senderRole: "OIC",
      targetType: "STATION",
      targetStationCode: "OIC-COL-1001",
      targetUid: "",
      priority: "URGENT",
      attachmentType: "PDF",
      attachmentName: "circular.pdf",
      attachmentMimeType: "application/pdf",
      attachmentSizeBytes: 1024,
      attachmentChunkCount: 1,
      expiresAtMs: now + 48 * 3600 * 1000,
      createdAtMs: now - 1000,
      createdAt: pastTs
    })
  );

  // Same-station officer can read chunk; cross-station cannot
  await assertSucceeds(
    pcColDb.collection("notifications").doc("n_pdf_1").collection("chunks")
      .where("targetType", "==", "STATION")
      .where("targetStationCode", "==", "OIC-COL-1001")
      .get()
  );
  await assertFails(
    pcKndDb.collection("notifications").doc("n_pdf_1").collection("chunks").doc("0000").get()
  );
  // Officer cannot upload ALL chunk
  await assertFails(
    pcColDb.collection("notifications").doc("n_bad").collection("chunks").doc("0000").set({
      chunkIndex: 0,
      senderUid: "pc_col",
      targetType: "ALL",
      targetStationCode: "",
      targetUid: "",
      data: "abc"
    })
  );
});

test("Warrants/Wanted (30d), Field Inspections, Saved Duty Locations, and Station Vehicle Photos + CollectionGroup", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc("oic_col").set({
      uid: "oic_col", displayName: "OIC Colombo", email: "oic@police.lk",
      role: "OIC", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("pc_col").set({
      uid: "pc_col", displayName: "PC Colombo", email: "pccol@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-COL-1001"
    });
    await db.collection("users").doc("pc_knd").set({
      uid: "pc_knd", displayName: "PC Kandy", email: "pcknd@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-KND-9999"
    });
    await db.collection("users").doc("master_pc").set({
      uid: "master_pc", displayName: "Master User", email: "master@police.lk",
      role: "OFFICER", status: "APPROVED", oicStationCode: "OIC-GAL-2002"
    });
  });

  const oicColDb = testEnv.authenticatedContext("oic_col").firestore();
  const pcColDb = testEnv.authenticatedContext("pc_col").firestore();
  const pcKndDb = testEnv.authenticatedContext("pc_knd").firestore();
  const masterDb = testEnv.authenticatedContext("master_pc").firestore();
  const now = Date.now();
  const pastTs = new Date(now - 1000);
  const thirtyDaysMs = 30 * 24 * 3600 * 1000;

  // Warrants/Wanted creation & status update
  await assertSucceeds(
    oicColDb.collection("warrants_wanted").doc("w1").set({
      oicStationCode: "OIC-COL-1001",
      category: "WANTED_VEHICLE",
      title: "Wanted Van",
      targetName: "K. Perera",
      idNumber: "199012345678",
      vehicleNumber: "WP-CAB-9988",
      description: "Suspected vehicle",
      aiExtractedSummary: "White van WP-CAB-9988",
      aiVisualTraits: "White van",
      photoBase64: "abc123",
      createdByUid: "oic_col",
      createdByName: "OIC Colombo",
      createdByRole: "OIC",
      status: "ACTIVE",
      createdAtMs: now - 1000,
      expiresAtMs: now + thirtyDaysMs,
      createdAt: pastTs
    })
  );
  // Any signed-in officer can read active warrants
  await assertSucceeds(pcKndDb.collection("warrants_wanted").where("status", "==", "ACTIVE").get());
  // Cross-station officer cannot update or delete Colombo warrant
  await assertFails(pcKndDb.collection("warrants_wanted").doc("w1").update({ status: "EXECUTED" }));
  await assertFails(pcKndDb.collection("warrants_wanted").doc("w1").delete());
  // Creator OIC can update status
  await assertSucceeds(oicColDb.collection("warrants_wanted").doc("w1").update({ status: "EXECUTED" }));

  // Field inspections: officer creates, same-station OIC reads, cross-station officer denied
  await assertSucceeds(
    pcColDb.collection("field_inspections").doc("fi1").set({
      oicStationCode: "OIC-COL-1001",
      officerUid: "pc_col",
      officerName: "PC Colombo",
      officerRank: "PC",
      officerBadge: "12345",
      inspectionType: "VEHICLE",
      capturedPhotoBase64: "xyz",
      extractedIdNumber: "",
      extractedName: "",
      extractedAddress: "No 12, Galle Road, Colombo 03",
      extractedVehicleNumber: "WP-CAB-9988",
      vehicleTypeModel: "Scooter - Yellow/Black",
      aiDetailsSummary: "Matched white van",
      databaseMatchSummary: "Matched station vehicle registry & warrant w1",
      bestMatchWarrantId: "w1",
      bestMatchTitle: "Wanted Van",
      bestMatchPercentage: 88,
      isWantedMatch: true,
      matchReason: "Plate matched",
      lat: 6.9271,
      lng: 79.8612,
      createdAtMs: now - 1000,
      expiresAtMs: now + thirtyDaysMs,
      createdAt: pastTs
    })
  );
  await assertFails(
    pcColDb.collection("field_inspections").doc("fi_bad_addr").set({
      oicStationCode: "OIC-COL-1001",
      officerUid: "pc_col",
      inspectionType: "ID_OR_PERSON",
      extractedAddress: "A".repeat(301),
      bestMatchPercentage: 10,
      isWantedMatch: false,
      createdAtMs: now - 1000,
      expiresAtMs: now + thirtyDaysMs,
      createdAt: pastTs
    })
  );
  await assertSucceeds(
    oicColDb.collection("field_inspections").where("oicStationCode", "==", "OIC-COL-1001").get()
  );
  await assertFails(pcKndDb.collection("field_inspections").doc("fi1").get());

  // Saved Duty Locations: owner CRUD only
  await assertSucceeds(
    pcColDb.collection("saved_duty_locations").doc("loc_1").set({
      officerUid: "pc_col",
      oicStationCode: "OIC-COL-1001",
      name: "Galle Face Checkpoint",
      note: "Evening barrier",
      lat: 6.9271,
      lng: 79.8612,
      createdAtMs: now - 1000,
      createdAt: pastTs
    })
  );
  await assertSucceeds(
    pcColDb.collection("saved_duty_locations").where("officerUid", "==", "pc_col").get()
  );
  await assertFails(pcKndDb.collection("saved_duty_locations").doc("loc_1").get());
  await assertFails(pcKndDb.collection("saved_duty_locations").doc("loc_1").delete());

  // Station vehicle photos: OIC creates, station officer reads, normal officer cannot write
  await assertSucceeds(
    oicColDb.collection("station_vehicles").doc("OIC-COL-1001").collection("photos").doc("WP-CAB-1234").set({
      oicStationCode: "OIC-COL-1001",
      vehicleNumber: "WP-CAB-1234",
      photoBase64: "imgbase64",
      uploadedByUid: "oic_col",
      uploadedByName: "OIC Colombo",
      createdAtMs: now,
      updatedAtMs: now
    })
  );
  await assertSucceeds(
    pcColDb.collection("station_vehicles").doc("OIC-COL-1001").collection("photos").get()
  );
  await assertFails(
    pcColDb.collection("station_vehicles").doc("OIC-COL-1001").collection("photos").doc("WP-CAB-1234").set({
      oicStationCode: "OIC-COL-1001",
      vehicleNumber: "WP-CAB-1234",
      photoBase64: "hacked",
      uploadedByUid: "pc_col",
      uploadedByName: "PC Colombo",
      createdAtMs: now,
      updatedAtMs: now
    })
  );

  // Master Control collectionGroup("photos") + global collections read
  await assertFails(masterDb.collectionGroup("photos").get());
  await assertSucceeds(
    masterDb.collection("master_control_sessions").doc("master_pc").set({
      uid: "master_pc",
      passkey: "Ishan1993",
      updatedAt: pastTs
    })
  );
  await assertSucceeds(masterDb.collectionGroup("photos").get());
  await assertSucceeds(masterDb.collection("field_inspections").get());
  await assertSucceeds(masterDb.collection("warrants_wanted").get());
});










