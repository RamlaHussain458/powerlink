package lk.ramla.powerlink.utils;

import android.content.Context;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import lk.ramla.powerlink.R;


public final class PLToast {

    public static final int SHORT = Toast.LENGTH_SHORT;
    public static final int LONG = Toast.LENGTH_LONG;

    private PLToast() {
    }

    public static void show(Context context, String message, int duration) {
        if (context == null || message == null) return;
        try {
            LayoutInflater inflater = LayoutInflater.from(context.getApplicationContext());
            View view = inflater.inflate(R.layout.toast_custom, null);

            TextView tv = view.findViewById(R.id.tv_toast_message);
            if (tv != null) tv.setText(message);

            Toast toast = new Toast(context.getApplicationContext());
            toast.setDuration(duration);
            toast.setView(view);
            toast.setGravity(Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL, 0, 180);
            toast.show();
        } catch (Exception e) {
            // Fallback to system toast so nothing ever breaks silently
            Toast.makeText(context.getApplicationContext(), message, duration).show();
        }
    }
}
