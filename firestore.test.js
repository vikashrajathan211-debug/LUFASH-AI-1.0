const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validCreationPayload(uid, timestamp = new Date(Date.now() - 1000)) {
  return {
    userId: uid,
    title: "Neon Rain Runner",
    prompt: "Cinematic tracking shot of a cybernetic runner through neon rain.",
    negativePrompt: "blur, watermark",
    mode: "TEXT_TO_VIDEO",
    durationSeconds: 8,
    aspectRatio: "16:9",
    resolution: "1080p",
    quality: "CINEMATIC",
    engineName: "Lufash 1.0",
    videoUrl: "https://example.com/video.mp4",
    localFileName: "video_123.mp4",
    thumbnailUrl: "",
    cameraMovement: "Tracking Shot",
    lightingStyle: "Neon Rain",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

function validJobPayload(uid, timestamp = new Date(Date.now() - 1000)) {
  return {
    userId: uid,
    mode: "FIRST_LAST_FRAME",
    prompt: "Smooth transition from dusk skyline to neon dawn.",
    durationSeconds: 6,
    aspectRatio: "9:16",
    resolution: "720p",
    quality: "STANDARD",
    engineName: "Lufash 1.0",
    status: "WAITING",
    progress: 0,
    operationName: "",
    videoUrl: "",
    errorMessage: "",
    createdAt: timestamp,
    updatedAt: timestamp,
  };
}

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

test("Unauthenticated guest user: cannot read or write creations or jobs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/creations`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/jobs`).get());
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/creations`).doc("c1").set(validCreationPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection(`users/${ALICE_UID}/jobs`).doc("j1").set(validJobPayload(ALICE_UID))
  );
});

test("Authenticated owner: valid creation CRUD and partial update succeed; ghost id rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/creations`).doc("creation_1").set(validCreationPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/creations`).get()
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/creations`).doc("creation_1").update({
      title: "Updated Neon Title",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/creations`).doc("creation_1").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' written into payload
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/creations`).doc("creation_2").set({
      id: "creation_2",
      ...validCreationPayload(ALICE_UID, created),
    })
  );
});

test("Cross-user isolation: Bob cannot read, create, update, or delete Alice's creations or jobs", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection(`users/${ALICE_UID}/creations`).doc("alice_c1").set(validCreationPayload(ALICE_UID));
    await db.collection(`users/${ALICE_UID}/jobs`).doc("alice_j1").set(validJobPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection(`users/${ALICE_UID}/creations`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/creations`).doc("alice_c1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/creations`).doc("alice_c1").delete());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/jobs`).doc("alice_j1").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/jobs`).doc("bob_spoof").set(validJobPayload(BOB_UID)));
});

test("VideoGenerationJob: status progression and terminal state lock enforced", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/jobs`).doc("job_1").set(validJobPayload(ALICE_UID, created))
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/jobs`).doc("job_1").update({
      status: "COMPLETED",
      progress: 100,
      videoUrl: "https://example.com/final.mp4",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: once COMPLETED or FAILED, further updates must be rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/jobs`).doc("job_1").update({
      status: "PROCESSING",
      progress: 50,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp must be rejected
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/jobs`).doc("job_future").set(
      validJobPayload(ALICE_UID, new Date(Date.now() + 60000))
    )
  );
});
