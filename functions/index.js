/**
 * PowerLink — Firebase Cloud Functions  (FIXED)
 *
 * Key fixes applied:
 *   1. onBookingStatusChanged was using the v1 SDK (functions.firestore.document().onUpdate)
 *      while onBookingCreated used the v2 SDK (onDocumentCreated). Mixing v1 and v2 in one
 *      file causes v1 handlers to be silently skipped on deploy. Both now use v2.
 *
 *   2. Every sendPush() call now includes a `target_role` field in the FCM data payload.
 *      The Android PowerLinkMessagingService reads this value and only shows the
 *      notification if the currently signed-in account's role matches. This prevents
 *      the wrong notification from popping up when testing on a single device.
 */

const admin = require("firebase-admin");
admin.initializeApp();

const db        = admin.firestore();
const messaging = admin.messaging();

// ✅ Both functions now use v2 — no more silent-skip on mixed SDK files
const { onDocumentCreated, onDocumentUpdated } = require("firebase-functions/v2/firestore");

// ---------------------------------------------------------------------------
// Helper: send a single FCM message with a target_role in the data payload.
//
// targetRole — "user" or "provider"
// The Android app will compare this against the currently signed-in account's
// role and drop the notification silently if they don't match.
// ---------------------------------------------------------------------------
async function sendPush(token, title, body, targetRole) {
  if (!token) {
    console.log("sendPush: no token, skipping");
    return;
  }
  try {
    await messaging.send({
      token,
      notification: { title, body },
      data: {
        target_role: targetRole,   // NEW — role-based filtering on device
        title,
        body,
      },
    });
    console.log(`Push sent to ${targetRole} — title: "${title}"`);
  } catch (err) {
    console.error("FCM send error:", err.message);
  }
}

// ---------------------------------------------------------------------------
// 1. New booking created → notify the PROVIDER
//    target_role = "provider"
// ---------------------------------------------------------------------------
exports.onBookingCreated = onDocumentCreated(
  "bookings/{bookingId}",
  async (event) => {
    const booking = event.data.data();
    if (!booking || !booking.providerId) return;

    const providerDoc = await db.collection("providers").doc(booking.providerId).get();
    if (!providerDoc.exists) return;

    const token = providerDoc.data().fcmToken;
    await sendPush(
      token,
      "New Booking Request! 🔔",
      `${booking.userEmail || "A user"} booked ${booking.equipmentName || "your equipment"}`,
      "provider"   // ← target_role
    );
  }
);

// ---------------------------------------------------------------------------
// 2. Booking status changed → notify the right party
//    ✅ FIXED: now uses onDocumentUpdated (v2) instead of functions.firestore
//              .document().onUpdate() (v1) — this was the root cause of the
//              "mark as delivered" notification never reaching the user.
// ---------------------------------------------------------------------------
exports.onBookingStatusChanged = onDocumentUpdated(
  "bookings/{bookingId}",
  async (event) => {
    const before = event.data.before.data();
    const after  = event.data.after.data();

    if (!before || !after) return;
    if (before.status === after.status) return;

    const newStatus = after.status;

    // --- Transitions that notify the USER ---
    if (newStatus === "confirmed") {
      const userDoc = await db.collection("users").doc(after.userId).get();
      if (!userDoc.exists) return;
      await sendPush(
        userDoc.data().fcmToken,
        "Booking Confirmed ✅",
        `Your booking for ${after.equipmentName || "equipment"} has been confirmed!`,
        "user"   // ← target_role
      );
      return;
    }

    if (newStatus === "delivered") {
      const userDoc = await db.collection("users").doc(after.userId).get();
      if (!userDoc.exists) return;
      await sendPush(
        userDoc.data().fcmToken,
        "Equipment On Its Way! 🚚",
        `${after.equipmentName || "Your equipment"} has been marked as delivered.`,
        "user"   // ← target_role
      );
      return;
    }

    if (newStatus === "completed") {
      const userDoc = await db.collection("users").doc(after.userId).get();
      if (!userDoc.exists) return;
      await sendPush(
        userDoc.data().fcmToken,
        "Booking Completed 🎉",
        `Your rental of ${after.equipmentName || "equipment"} is now complete.`,
        "user"   // ← target_role
      );
      return;
    }

    if (newStatus === "cancelled") {
      // Notify user their booking was cancelled
      const userDoc = await db.collection("users").doc(after.userId).get();
      if (userDoc.exists) {
        await sendPush(
          userDoc.data().fcmToken,
          "Booking Cancelled ❌",
          `Your booking for ${after.equipmentName || "equipment"} was cancelled.`,
          "user"   // ← target_role
        );
      }
      // If a confirmed booking was cancelled, also notify the provider
      if (before.status === "confirmed") {
        const providerDoc = await db.collection("providers").doc(after.providerId).get();
        if (providerDoc.exists) {
          await sendPush(
            providerDoc.data().fcmToken,
            "Booking Cancelled by User",
            `${after.userEmail || "A user"} cancelled their booking for ${after.equipmentName}`,
            "provider"   // ← target_role
          );
        }
      }
    }
  }
);

// ===========================================================================
// ACCOUNT CLEAN-UP  (admin panel: delete accounts, remove orphaned profiles)
// ===========================================================================
const { onCall, HttpsError } = require("firebase-functions/v2/https");
// Auth triggers only exist in the v1 SDK; it can live alongside the v2 functions above.
const functionsV1 = require("firebase-functions/v1");

/**
 * Removes everything that belongs to one account in Firestore + Storage:
 *   users/{uid}, providers/{uid} (including equipment + verification documents
 *   subcollections), and the provider's Storage folders.
 * Bookings are kept on purpose as booking history.
 */
async function purgeAccountData(uid) {
  await db.recursiveDelete(db.collection("users").doc(uid));
  await db.recursiveDelete(db.collection("providers").doc(uid));

  const bucket = admin.storage().bucket();
  for (const prefix of [`provider_documents/${uid}/`, `equipment/${uid}/`,
                        `provider_profiles/${uid}`, `user_profiles/${uid}`]) {
    try {
      await bucket.deleteFiles({ prefix });
    } catch (err) {
      console.error(`Storage cleanup failed for ${prefix}:`, err.message);
    }
  }
}

async function assertAdmin(request) {
  if (!request.auth) {
    throw new HttpsError("unauthenticated", "Sign in first.");
  }
  const snap = await db.collection("users").doc(request.auth.uid).get();
  if (!snap.exists || snap.data().role !== "admin") {
    throw new HttpsError("permission-denied", "Admins only.");
  }
}

// When an account is deleted from Firebase Authentication (console or SDK),
// automatically remove its Firestore profile + files too.
exports.onAuthUserDeleted = functionsV1.auth.user().onDelete(async (user) => {
  await purgeAccountData(user.uid);
  console.log(`Cleaned up data for deleted auth user ${user.uid}`);
});

// Admin panel "Delete" button: removes the Auth account AND the Firestore data.
exports.adminDeleteAccount = onCall(async (request) => {
  await assertAdmin(request);
  const uid = request.data && request.data.uid;
  if (!uid || typeof uid !== "string") {
    throw new HttpsError("invalid-argument", "uid is required.");
  }
  if (uid === request.auth.uid) {
    throw new HttpsError("failed-precondition", "You cannot delete your own account.");
  }
  const target = await db.collection("users").doc(uid).get();
  if (target.exists && target.data().role === "admin") {
    throw new HttpsError("failed-precondition", "Admin accounts cannot be deleted here.");
  }
  try {
    await admin.auth().deleteUser(uid);
  } catch (err) {
    if (err.code !== "auth/user-not-found") throw new HttpsError("internal", err.message);
  }
  // The onDelete trigger also fires, but purge directly so it works even when
  // the Auth account was already gone.
  await purgeAccountData(uid);
  return { ok: true };
});

// Finds users/providers documents whose Auth account no longer exists.
// { dryRun: true } only lists them; { dryRun: false } deletes them.
exports.cleanupOrphanedAccounts = onCall(async (request) => {
  await assertAdmin(request);
  const dryRun = !(request.data && request.data.dryRun === false);

  // Every uid that still exists in Firebase Authentication
  const authUids = new Set();
  let pageToken;
  do {
    const page = await admin.auth().listUsers(1000, pageToken);
    page.users.forEach((u) => authUids.add(u.uid));
    pageToken = page.pageToken;
  } while (pageToken);

  const orphans = [];
  for (const col of ["users", "providers"]) {
    const snap = await db.collection(col).get();
    snap.forEach((d) => {
      const data = d.data();
      if (authUids.has(d.id)) return;
      if (col === "users" && data.role === "admin") return; // never touch admins
      orphans.push({
        uid: d.id,
        collection: col,
        name: data.businessName || data.name || "",
        email: data.email || "",
      });
    });
  }

  if (!dryRun) {
    for (const o of orphans) await purgeAccountData(o.uid);
  }
  return { dryRun, count: orphans.length, orphans };
});
