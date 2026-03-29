package lk.ramla.powerlink.service;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import lk.ramla.powerlink.R;
import lk.ramla.powerlink.ui.map.ProvidersMapActivity;

public class PowerAlertManager {

    private static final String CHANNEL_ID = "power_alerts";
    private static final int NOTIF_ID = 9001;

    public static void postPowerCutNotification(Context context, int batteryPct) {
        createChannel(context);

        String batteryText = (batteryPct >= 0)
                ? "Battery at " + batteryPct + "%."
                : "Battery level unknown.";

        String title = "⚡ Power disruption detected";
        String message = batteryText + " Find a nearby equipment provider?";

        Intent mapIntent = new Intent(context, ProvidersMapActivity.class);
        mapIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);

        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) flags |= PendingIntent.FLAG_IMMUTABLE;

        PendingIntent mapPending = PendingIntent.getActivity(context, 0, mapIntent, flags);

        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_power_alert)
                .setContentTitle(title)
                .setContentText(message)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(message))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .setContentIntent(mapPending)
                .addAction(R.drawable.ic_map, "Find Providers", mapPending);

        try {
            NotificationManagerCompat.from(context).notify(NOTIF_ID, builder.build());
        } catch (SecurityException e) {
        }
    }


    private static void createChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Power Alerts",
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription("Alerts when site power is disconnected");
            NotificationManager nm = context.getSystemService(NotificationManager.class);
            if (nm != null) nm.createNotificationChannel(channel);
        }
    }
}
