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