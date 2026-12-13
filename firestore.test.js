const { test, describe, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "gen-lang-client-0179571330";
const ADMIN_EMAIL = "prithwirajb211@gmail.com";
const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

let testEnv;

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

describe("Nexus AI Firestore Security Rules", () => {
  before(async () => {
    const rules = fs.readFileSync("./firestore.rules", "utf8");
    testEnv = await initializeTestEnvironment({
      projectId: PROJECT_ID,
      firestore: {
        host: emulatorHost,
        port: emulatorPort,
        rules,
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

  // -------------------------------------------------------------------------
  // 1. Live Cloud Admin Config (`app_config/ai_settings`) & Admin Enrollment
  // -------------------------------------------------------------------------
  describe("app_config/ai_settings & admins/{uid}", () => {
    test("denies unauthenticated read and write", async () => {
      const unauthDb = testEnv.unauthenticatedContext().firestore();
      const ref = unauthDb.doc("app_config/ai_settings");
      await assertFails(ref.get());
      await assertFails(
        ref.set({
          customSystemPrompt: "Be helpful.",
          apiKeys: [],
          updatedBy: "anon",
          createdAt: pastDate(),
          updatedAt: pastDate(),
        })
      );
      await assertFails(
        unauthDb.doc("admins/anon").set({
          role: "admin",
          passcode: "PK2009",
          createdAt: pastDate(),
        })
      );
    });

    test("allows verified bootstrap admin to create and update model-free app_config/ai_settings", async () => {
      const adminDb = testEnv
        .authenticatedContext("admin-uid", {
          email: ADMIN_EMAIL,
          email_verified: true,
        })
        .firestore();
      const ref = adminDb.doc("app_config/ai_settings");
      const created = pastDate(5000);

      await assertSucceeds(
        ref.set({
          customSystemPrompt: "You are MAXA AI.",
          apiKeys: [
            {
              id: "k1",
              keyValue: "AIzaSyTestKey1234567890",
              active: true,
              status: "untested",
              usageCount: 0,
              errorCount: 0,
              lastUsedAt: 0,
              createdAt: 1700000000000,
            },
          ],
          updatedBy: "admin-uid",
          createdAt: created,
          updatedAt: created,
        })
      );

      await assertSucceeds(
        ref.update({
          customSystemPrompt: "You are MAXA AI, updated.",
          apiKeys: [],
          updatedBy: "admin-uid",
          updatedAt: pastDate(1000),
        })
      );
    });

    test("allows signed-in user who enrolls with exact PK2009 passcode to publish app_config/ai_settings", async () => {
      const userDb = testEnv
        .authenticatedContext("operator-1", {
          email: "operator@example.com",
          email_verified: true,
        })
        .firestore();

      // Wrong passcode fails
      await assertFails(
        userDb.doc("admins/operator-1").set({
          role: "admin",
          passcode: "WRONG123",
          createdAt: pastDate(),
        })
      );

      // Enrolling another user fails
      await assertFails(
        userDb.doc("admins/someone-else").set({
          role: "admin",
          passcode: "PK2009",
          createdAt: pastDate(),
        })
      );

      // Direct write to app_config/ai_settings BEFORE enrolling fails
      await assertFails(
        userDb.doc("app_config/ai_settings").set({
          customSystemPrompt: "Before unlock",
          apiKeys: [],
          updatedBy: "operator-1",
          createdAt: pastDate(),
          updatedAt: pastDate(),
        })
      );

      // Enrolling own UID with exact PK2009 passcode succeeds
      await assertSucceeds(
        userDb.doc("admins/operator-1").set({
          role: "admin",
          passcode: "PK2009",
          createdAt: pastDate(),
        })
      );

      // Immediately after enrollment, publishing app_config/ai_settings succeeds
      const created = pastDate(4000);
      await assertSucceeds(
        userDb.doc("app_config/ai_settings").set({
          customSystemPrompt: "Published by unlocked Admin",
          apiKeys: [],
          updatedBy: "operator-1",
          createdAt: created,
          updatedAt: created,
        })
      );
    });

    test("blocks unverified admin email spoofing and regular non-enrolled user writes", async () => {
      const spoofedAdminDb = testEnv
        .authenticatedContext("spoof-uid", {
          email: ADMIN_EMAIL,
          email_verified: false,
        })
        .firestore();
      const regularUserDb = testEnv
        .authenticatedContext("user-1", {
          email: "player@example.com",
          email_verified: true,
        })
        .firestore();

      await assertFails(
        spoofedAdminDb.doc("app_config/ai_settings").set({
          customSystemPrompt: "Spoof",
          apiKeys: [],
          updatedBy: "spoof-uid",
          createdAt: pastDate(),
          updatedAt: pastDate(),
        })
      );

      await assertFails(
        regularUserDb.doc("app_config/ai_settings").set({
          customSystemPrompt: "Hacked",
          apiKeys: [],
          updatedBy: "user-1",
          createdAt: pastDate(),
          updatedAt: pastDate(),
        })
      );
    });

    test("allows signed-in users to get app_config/ai_settings and admin to update legacy doc with selectedModel", async () => {
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        await ctx.firestore().doc("app_config/ai_settings").set({
          selectedModel: "legacy-model",
          customSystemPrompt: "You are MAXA AI.",
          apiKeys: [],
          updatedBy: "admin-uid",
          createdAt: pastDate(5000),
          updatedAt: pastDate(5000),
        });
      });

      const userDb = testEnv.authenticatedContext("user-1").firestore();
      await assertSucceeds(userDb.doc("app_config/ai_settings").get());
      await assertFails(userDb.collection("app_config").get());

      const adminDb = testEnv
        .authenticatedContext("admin-uid", {
          email: ADMIN_EMAIL,
          email_verified: true,
        })
        .firestore();
      await assertSucceeds(
        adminDb.doc("app_config/ai_settings").update({
          customSystemPrompt: "Updated without selectedModel",
          apiKeys: [],
          updatedBy: "admin-uid",
          updatedAt: pastDate(1000),
        })
      );
    });

    test("rejects shadow/ghost fields and future timestamps on app_config/ai_settings", async () => {
      const adminDb = testEnv
        .authenticatedContext("admin-uid", {
          email: ADMIN_EMAIL,
          email_verified: true,
        })
        .firestore();
      const ref = adminDb.doc("app_config/ai_settings");

      // Ghost field
      await assertFails(
        ref.set({
          customSystemPrompt: "Test",
          apiKeys: [],
          updatedBy: "admin-uid",
          createdAt: pastDate(),
          updatedAt: pastDate(),
          evilExtraField: true,
        })
      );

      // Future timestamp
      const futureTs = new Date(Date.now() + 3600_000);
      await assertFails(
        ref.set({
          customSystemPrompt: "Test",
          apiKeys: [],
          updatedBy: "admin-uid",
          createdAt: futureTs,
          updatedAt: futureTs,
        })
      );
    });
  });

  // -------------------------------------------------------------------------
  // 2. Private User Profiles & Cloud Chat History (`users/{uid}/chats`)
  // -------------------------------------------------------------------------
  describe("users/{uid} and cloud chat history", () => {
    test("allows owner CRUD on profile, chats, and messages matching Kotlin queries", async () => {
      const aliceDb = testEnv.authenticatedContext("alice").firestore();
      const created = pastDate(5000);

      // Profile
      const profileRef = aliceDb.doc("users/alice");
      await assertSucceeds(
        profileRef.set({
          userId: "alice",
          displayName: "Alice",
          photoUrl: "https://example.com/alice.png",
          createdAt: created,
          updatedAt: created,
        })
      );
      await assertSucceeds(profileRef.get());

      // Chat Session
      const chatRef = aliceDb.doc("users/alice/chats/chat-1");
      await assertSucceeds(
        chatRef.set({
          title: "Kotlin Help",
          modeId: "code_debug",
          createdAt: created,
          updatedAt: created,
        })
      );
      await assertSucceeds(
        chatRef.update({
          title: "Kotlin Coroutines Help",
          updatedAt: pastDate(1000),
        })
      );

      // Kotlin-aligned sessions list query
      await assertSucceeds(
        aliceDb.collection("users/alice/chats").orderBy("updatedAt", "desc").get()
      );

      // Chat Message
      const msgRef = aliceDb.doc("users/alice/chats/chat-1/messages/msg-1");
      await assertSucceeds(
        msgRef.set({
          sessionId: "chat-1",
          role: "user",
          content: "Explain StateFlow",
          hasError: false,
          createdAt: created,
          updatedAt: created,
        })
      );
      await assertSucceeds(
        msgRef.update({
          content: "Explain StateFlow vs SharedFlow",
          hasError: false,
          updatedAt: pastDate(1000),
        })
      );

      // Kotlin-aligned messages list query
      await assertSucceeds(
        aliceDb
          .collection("users/alice/chats/chat-1/messages")
          .orderBy("createdAt", "asc")
          .get()
      );

      await assertSucceeds(msgRef.delete());
      await assertSucceeds(chatRef.delete());
    });

    test("blocks cross-user access and user enumeration", async () => {
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        const db = ctx.firestore();
        await db.doc("users/alice").set({
          userId: "alice",
          displayName: "Alice",
          createdAt: pastDate(5000),
          updatedAt: pastDate(5000),
        });
        await db.doc("users/alice/chats/chat-1").set({
          title: "Private Secret",
          modeId: "general",
          createdAt: pastDate(5000),
          updatedAt: pastDate(5000),
        });
      });

      const bobDb = testEnv.authenticatedContext("bob").firestore();
      await assertFails(bobDb.doc("users/alice").get());
      await assertFails(bobDb.collection("users").get());
      await assertFails(bobDb.collection("users/alice/chats").get());
      await assertFails(bobDb.doc("users/alice/chats/chat-1").delete());
    });

    test("blocks immutable createdAt tampering on chat update", async () => {
      const aliceDb = testEnv.authenticatedContext("alice").firestore();
      const chatRef = aliceDb.doc("users/alice/chats/chat-1");
      const created = pastDate(5000);

      await assertSucceeds(
        chatRef.set({
          title: "Initial",
          modeId: "general",
          createdAt: created,
          updatedAt: created,
        })
      );
      await assertFails(
        chatRef.update({
          title: "Tampered",
          createdAt: pastDate(1000),
          updatedAt: pastDate(1000),
        })
      );
    });
  });

  // -------------------------------------------------------------------------
  // 3. Persistent Personal Memory (`users/{uid}/user_memory/{memoryId}`)
  // -------------------------------------------------------------------------
  describe("users/{uid}/user_memory/{memoryId}", () => {
    test("allows owner CRUD and updatedAt desc list query", async () => {
      const aliceDb = testEnv.authenticatedContext("alice").firestore();
      const created = pastDate(5000);
      const memRef = aliceDb.doc("users/alice/user_memory/mem-1");

      await assertSucceeds(
        memRef.set({
          userId: "alice",
          category: "name",
          fact: "User's name is Alice",
          createdAt: created,
          updatedAt: created,
        })
      );

      await assertSucceeds(memRef.get());
      await assertSucceeds(
        aliceDb
          .collection("users/alice/user_memory")
          .orderBy("updatedAt", "desc")
          .get()
      );

      await assertSucceeds(
        memRef.update({
          fact: "User prefers being called Ali",
          updatedAt: pastDate(1000),
        })
      );

      await assertSucceeds(memRef.delete());
    });

    test("blocks cross-user access and invalid categories or spoofed userId", async () => {
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        await ctx.firestore().doc("users/alice/user_memory/mem-1").set({
          userId: "alice",
          category: "goal",
          fact: "Preparing for JEE exams",
          createdAt: pastDate(5000),
          updatedAt: pastDate(5000),
        });
      });

      const bobDb = testEnv.authenticatedContext("bob").firestore();
      await assertFails(bobDb.doc("users/alice/user_memory/mem-1").get());
      await assertFails(bobDb.collection("users/alice/user_memory").get());
      await assertFails(bobDb.doc("users/alice/user_memory/mem-1").delete());

      const aliceDb = testEnv.authenticatedContext("alice").firestore();
      // Invalid category
      await assertFails(
        aliceDb.doc("users/alice/user_memory/mem-bad-cat").set({
          userId: "alice",
          category: "secret_admin",
          fact: "Invalid category test",
          createdAt: pastDate(),
          updatedAt: pastDate(),
        })
      );
      // Mismatched userId
      await assertFails(
        aliceDb.doc("users/alice/user_memory/mem-bad-uid").set({
          userId: "bob",
          category: "fact",
          fact: "Spoofed owner",
          createdAt: pastDate(),
          updatedAt: pastDate(),
        })
      );
    });
  });
});
