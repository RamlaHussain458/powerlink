package lk.ramla.powerlink.model;

import com.google.firebase.Timestamp;

/**
 * AppNotification — persisted to Firestore under users/{uid}/notifications/
 *
 * type values: "booking", "power_alert", "sos", "fcm"
 */
public class AppNotification {

    private String    notificationId;
    private String    type;          // "booking" | "power_alert" | "sos" | "fcm"
    private String    title;
    private String    message;
    private boolean   read;
    private Timestamp createdAt;

    // Required by Firestore deserialisation
    public AppNotification() {}

    public AppNotification(String notificationId, String type,
                           String title, String message) {
        this.notificationId = notificationId;
        this.type           = type;
        this.title          = title;
        this.message        = message;
        this.read           = false;
        this.createdAt      = Timestamp.now();
    }

    public String    getNotificationId()                       { return notificationId; }
    public void      setNotificationId(String notificationId)  { this.notificationId = notificationId; }
    public String    getType()                                 { return type; }
    public void      setType(String type)                      { this.type = type; }
    public String    getTitle()                                { return title; }
    public void      setTitle(String title)                    { this.title = title; }
    public String    getMessage()                              { return message; }
    public void      setMessage(String message)                { this.message = message; }
    public boolean   isRead()                                  { return read; }
    public void      setRead(boolean read)                     { this.read = read; }
    public Timestamp getCreatedAt()                            { return createdAt; }
    public void      setCreatedAt(Timestamp createdAt)         { this.createdAt = createdAt; }
}
